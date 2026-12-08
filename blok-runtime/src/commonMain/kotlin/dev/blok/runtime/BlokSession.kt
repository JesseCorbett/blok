package dev.blok.runtime

import dev.blok.chronicle.CausalProofNode
import dev.blok.chronicle.CellDelta
import dev.blok.chronicle.RevisionId
import dev.blok.chronicle.SimulationVerdict
import dev.blok.chronicle.TransactionOutcome
import dev.blok.contract.ProjectionId
import dev.blok.spec.BlokDefinition
import dev.blok.spec.BlokInstance
import dev.blok.spec.ChaosExplorer
import dev.blok.spec.ChaosReport
import dev.blok.spec.EvaluatedSemanticNode
import dev.blok.spec.SemanticAuditor
import dev.blok.topology.ActionTriggerNode
import dev.blok.topology.BadgeNode
import dev.blok.topology.ConditionalNode
import dev.blok.topology.DialogInvokerNode
import dev.blok.topology.DocumentRootNode
import dev.blok.topology.KeyedListNode
import dev.blok.topology.LayoutContainerNode
import dev.blok.topology.MetricCardNode
import dev.blok.topology.ModalDialogNode
import dev.blok.topology.PopoverNode
import dev.blok.topology.PrimitiveElementNode
import dev.blok.topology.ProgressMeterNode
import dev.blok.topology.RangeFieldNode
import dev.blok.topology.RawHtmlNode
import dev.blok.topology.SectionNode
import dev.blok.topology.SegmentedChoiceNode
import dev.blok.topology.SemanticIslandNode
import dev.blok.topology.SemanticNode
import dev.blok.topology.SubgridCardNode
import dev.blok.topology.SvgNode
import dev.blok.topology.TextFieldNode
import dev.blok.topology.TextNode

/**
 * Unified headless and browser-backing session for a mounted [BlokDefinition].
 * Powers JVM sub-millisecond verification, `window.__BLOK_AGENT__`, the in-browser
 * Agent Cortex HUD, and the Ktor Agent Control Plane identically.
 */
class BlokSession<Store, I : Any, E : Any>(
    val definition: BlokDefinition<Store, I, E>,
    val instance: BlokInstance<Store, I, E> = definition.instantiate(),
) {
    val chronicle get() = instance.chronicle
    val store: Store get() = instance.store
    val root: DocumentRootNode get() = instance.root

    /**
     * Currently active topology projection identifier for this session.
     */
    val activeProjectionId: ProjectionId get() = instance.activeProjectionId

    /**
     * All projection identifiers declared by the underlying [BlokDefinition].
     */
    val availableProjections: Set<ProjectionId> get() = instance.availableProjections

    /**
     * Switches the active UI projection without mutating [Chronicle] state or revision history,
     * returning the newly constructed [DocumentRootNode] and notifying live mounts.
     */
    fun switchProjection(projectionId: ProjectionId): DocumentRootNode =
        instance.switchProjection(projectionId)

    fun snapshot(
        source: String = "headless",
        sessionId: String = "default",
        measuredTargets: Map<String, TargetRectDto> = emptyMap(),
    ): AgentSnapshot {
        val tree = SemanticAuditor.evaluateTree(root, chronicle, definition.theme.targetDensity)
        val measuredPairs = measuredTargets.mapValues { (_, rect) -> rect.width to rect.height }
        val audit = SemanticAuditor.audit(root, chronicle, definition.theme, measuredTargets = measuredPairs)
        val currentViolations = chronicle.auditCurrentInvariants().associateBy { it.invariantId }
        val invStatuses = chronicle.registeredInvariants.map { inv ->
            val v = currentViolations[inv.id]
            InvariantStatusDto(
                id = inv.id,
                description = inv.description,
                passed = v == null,
                violationMessage = v?.message,
            )
        }
        val catalog = chronicle.readNow {
            definition.intentDescriptors.map { desc ->
                IntentCatalogEntryDto(
                    name = desc.name,
                    summary = desc.summary,
                    samplePayloads = desc.sampleIntents(this, store)
                        .take(3)
                        .map { definition.intentCodec.encodePayload(it) },
                )
            }
        }
        val mode = chronicle.readNow { root.themeMode.value.name }
        return AgentSnapshot(
            blokId = definition.id,
            source = source,
            revision = chronicle.currentRevision.value,
            timelineId = chronicle.timelineId.value,
            themeMode = mode,
            totalBindingPatches = chronicle.totalBindingPatches,
            rejectedTransactions = chronicle.rejectedTransactionCount,
            cells = chronicle.inspectCells(),
            invariants = invStatuses,
            audit = audit,
            history = chronicle.history,
            intentCatalog = catalog,
            semanticTree = tree,
            sessionId = sessionId,
            measuredTargets = measuredTargets,
            activeProjection = activeProjectionId.value,
            availableProjections = availableProjections.map { it.value },
        )
    }

    fun dispatch(intent: I): DispatchResponseDto {
        val intentName = definition.intentCodec.intentName(intent)
        return when (val outcome = instance.dispatch(intent)) {
            is TransactionOutcome.Committed -> DispatchResponseDto(
                accepted = true,
                revision = outcome.entry.revision.value,
                intentName = intentName,
                bindingPatches = outcome.entry.bindingPatches,
                mutatedCells = outcome.entry.mutatedCells,
            )
            is TransactionOutcome.Rejected -> DispatchResponseDto(
                accepted = false,
                revision = chronicle.currentRevision.value,
                intentName = intentName,
                violations = outcome.violations,
            )
        }
    }

    fun dispatchEnvelope(request: DispatchRequestDto): DispatchResponseDto {
        val decoded = definition.intentCodec.decode(request.intentName, request.payloadJson)
        return dispatch(decoded)
    }

    fun triggerNode(nodeId: String): DispatchResponseDto {
        val found = findSemanticNode(nodeId)
        return when (found) {
            is ActionTriggerNode<*> -> {
                @Suppress("UNCHECKED_CAST")
                val typed = found as ActionTriggerNode<I>
                dispatch(typed.produceIntent())
            }
            is DialogInvokerNode -> {
                @Suppress("UNCHECKED_CAST")
                val intent = found.onInvokeIntent?.invoke() as? I
                if (intent != null) dispatch(intent)
                else DispatchResponseDto(
                    accepted = true,
                    revision = chronicle.currentRevision.value,
                    intentName = "DialogInvoker($nodeId)",
                )
            }
            is PrimitiveElementNode -> {
                @Suppress("UNCHECKED_CAST")
                val intent = found.onClick?.invoke() as? I
                if (intent != null) dispatch(intent)
                else DispatchResponseDto(
                    accepted = found.onClick != null,
                    revision = chronicle.currentRevision.value,
                    intentName = "PrimitiveClick($nodeId)",
                )
            }
            else -> DispatchResponseDto(
                accepted = false,
                revision = chronicle.currentRevision.value,
                intentName = "UnknownNode($nodeId)",
            )
        }
    }

    fun inputNode(nodeId: String, rawValue: String): DispatchResponseDto {
        val found = findSemanticNode(nodeId)
        return when (found) {
            is TextFieldNode<*> -> {
                @Suppress("UNCHECKED_CAST")
                val typed = found as TextFieldNode<I>
                dispatch(typed.onInputIntent(rawValue))
            }
            is RangeFieldNode<*> -> {
                @Suppress("UNCHECKED_CAST")
                val typed = found as RangeFieldNode<I>
                val parsed = rawValue.toIntOrNull() ?: return DispatchResponseDto(
                    accepted = false,
                    revision = chronicle.currentRevision.value,
                    intentName = "InvalidRangeInput($rawValue)",
                )
                dispatch(typed.onChangeIntent(parsed))
            }
            is PrimitiveElementNode -> {
                val callback = found.onInput ?: found.onChange
                @Suppress("UNCHECKED_CAST")
                val intent = callback?.invoke(rawValue) as? I
                if (intent != null) dispatch(intent)
                else DispatchResponseDto(
                    accepted = callback != null,
                    revision = chronicle.currentRevision.value,
                    intentName = "PrimitiveInput($nodeId)",
                )
            }
            else -> DispatchResponseDto(
                accepted = false,
                revision = chronicle.currentRevision.value,
                intentName = "UnknownInputNode($nodeId)",
            )
        }
    }

    /**
     * Backward causal provenance proof answering "Why is nodeId in its current state?"
     */
    fun explain(nodeId: String): NodeExplanationDto {
        val evalTree = SemanticAuditor.evaluateTree(root, chronicle)
        val evalNode = findEvaluatedNode(evalTree, nodeId)
        val rawNode = findSemanticNode(nodeId)

        if (evalNode == null && rawNode == null) {
            return NodeExplanationDto(
                found = false,
                nodeId = nodeId,
                summary = "Node '$nodeId' was not found in the active semantic topology.",
            )
        }

        val proofs = mutableListOf<CausalProofNode>()
        when (rawNode) {
            is ActionTriggerNode<*> -> {
                proofs.add(chronicle.explainSignal(rawNode.guard))
            }
            is MetricCardNode -> {
                proofs.add(chronicle.explainSignal(rawNode.value))
                rawNode.deltaHint?.let { proofs.add(chronicle.explainSignal(it)) }
            }
            is ProgressMeterNode -> {
                proofs.add(chronicle.explainSignal(rawNode.current))
                proofs.add(chronicle.explainSignal(rawNode.max))
            }
            is BadgeNode -> {
                proofs.add(chronicle.explainSignal(rawNode.text))
            }
            is TextNode -> {
                proofs.add(chronicle.explainSignal(rawNode.text))
            }
            is TextFieldNode<*> -> {
                proofs.add(chronicle.explainSignal(rawNode.value))
            }
            is RangeFieldNode<*> -> {
                proofs.add(chronicle.explainSignal(rawNode.value))
            }
            is SegmentedChoiceNode<*, *> -> {
                proofs.add(chronicle.explainSignal(rawNode.selected))
            }
            else -> Unit
        }

        val summary = when {
            evalNode?.disabled == true && evalNode.guardReason != null ->
                "Node '$nodeId' is BLOCKED by SimulatedGuard: ${evalNode.guardReason}"
            evalNode?.predictedImpact != null ->
                "Node '$nodeId' is ENABLED. Predicted impact: ${evalNode.predictedImpact}"
            evalNode != null ->
                "Node '$nodeId' (${evalNode.kind}) value='${evalNode.valueText ?: evalNode.label ?: ""}'"
            else -> "Node '$nodeId' found in topology."
        }

        return NodeExplanationDto(
            found = true,
            nodeId = nodeId,
            kind = evalNode?.kind,
            role = evalNode?.role,
            accessibleName = evalNode?.accessibleName,
            disabled = evalNode?.disabled ?: false,
            guardReason = evalNode?.guardReason,
            predictedImpact = evalNode?.predictedImpact,
            causalProofs = proofs,
            summary = summary,
        )
    }

    /**
     * Speculative multi-step MVCC simulation on a forked branch.
     * Mutates ZERO live state and returns exact cell & semantic UI diffs!
     */
    fun simulate(request: SimulateRequestDto): SimulateResponseDto {
        val baseRev = chronicle.currentRevision.value
        val beforeCells = chronicle.inspectCells().associateBy { it.cellId }
        val beforeNodes = flattenNodes(SemanticAuditor.evaluateTree(root, chronicle)).associateBy { it.id }

        val forkedSession = BlokSession(definition, instance.fork("speculative"))
        val stepResponses = mutableListOf<DispatchResponseDto>()
        var allAccepted = true

        for (intentReq in request.intents) {
            val res = forkedSession.dispatchEnvelope(intentReq)
            stepResponses.add(res)
            if (!res.accepted) allAccepted = false
        }

        val afterCells = forkedSession.chronicle.inspectCells().associateBy { it.cellId }
        val afterTree = SemanticAuditor.evaluateTree(forkedSession.root, forkedSession.chronicle)
        val afterNodes = flattenNodes(afterTree).associateBy { it.id }
        val afterAudit = SemanticAuditor.audit(forkedSession.root, forkedSession.chronicle, definition.theme)

        val netDeltas = mutableListOf<CellDelta>()
        for ((cellId, afterInfo) in afterCells) {
            val beforeInfo = beforeCells[cellId]
            if (beforeInfo?.valueRepr != afterInfo.valueRepr) {
                netDeltas.add(
                    CellDelta(
                        cellId = cellId,
                        before = beforeInfo?.valueRepr ?: "<none>",
                        after = afterInfo.valueRepr,
                    ),
                )
            }
        }

        val newlyUnlocked = mutableListOf<String>()
        val newlyBlocked = mutableListOf<String>()
        val changedNodes = mutableListOf<String>()

        for ((id, afterNode) in afterNodes) {
            val beforeNode = beforeNodes[id]
            if (beforeNode == null) {
                changedNodes.add("+$id")
            } else {
                if (beforeNode.disabled && !afterNode.disabled) newlyUnlocked.add(id)
                if (!beforeNode.disabled && afterNode.disabled) newlyBlocked.add(id)
                if (beforeNode.valueText != afterNode.valueText || beforeNode.label != afterNode.label) {
                    changedNodes.add(id)
                }
            }
        }

        return SimulateResponseDto(
            allAccepted = allAccepted,
            baseRevision = baseRev,
            steps = stepResponses,
            netCellDeltas = netDeltas,
            semanticDiff = SemanticDiffDto(
                newlyUnlockedActions = newlyUnlocked,
                newlyBlockedActions = newlyBlocked,
                changedNodes = changedNodes,
            ),
            auditPassedAfter = afterAudit.passed,
        )
    }

    fun timeTravel(
        revision: Long,
        source: String = "headless",
        sessionId: String = "default",
        measuredTargets: Map<String, TargetRectDto> = emptyMap(),
    ): AgentSnapshot {
        chronicle.timeTravel(RevisionId(revision))
        return snapshot(source = source, sessionId = sessionId, measuredTargets = measuredTargets)
    }

    fun runChaos(request: ChaosRequestDto = ChaosRequestDto()): ChaosReport {
        return ChaosExplorer.explore(
            definition = definition,
            timelines = request.timelines,
            stepsPerTimeline = request.stepsPerTimeline,
            seed = request.seed,
        )
    }

    fun listActionNodeIds(): List<String> {
        val tree = SemanticAuditor.evaluateTree(root, chronicle)
        return flattenNodes(tree)
            .filter { it.kind == "ActionTrigger" || it.kind == "MetricReadout" }
            .map { it.id }
    }

    private fun findSemanticNode(targetId: String): SemanticNode? {
        fun search(node: SemanticNode): SemanticNode? {
            if (node.id.value == targetId) return node
            return when (node) {
                is DocumentRootNode -> {
                    val candidates = buildList {
                        node.header?.let { addAll(it.children) }
                        addAll(node.main.children)
                        node.footer?.let { addAll(it.children) }
                        addAll(node.dialogs)
                        addAll(node.popovers)
                    }
                    candidates.firstNotNullOfOrNull { search(it) }
                }
                is SectionNode -> node.children.firstNotNullOfOrNull { search(it) }
                is LayoutContainerNode -> node.children.firstNotNullOfOrNull { search(it) }
                is SubgridCardNode -> (node.headerBadges + node.body + node.actions).firstNotNullOfOrNull { search(it) }
                is ModalDialogNode -> node.children.firstNotNullOfOrNull { search(it) }
                is PopoverNode -> node.children.firstNotNullOfOrNull { search(it) }
                is ConditionalNode -> {
                    if (chronicle.readNow { node.condition.value }) {
                        node.content.firstNotNullOfOrNull { search(it) }
                    } else {
                        null
                    }
                }
                is KeyedListNode<*> -> {
                    @Suppress("UNCHECKED_CAST")
                    val typed = node as KeyedListNode<Any?>
                    val items = chronicle.readNow { typed.items.value }
                    items.firstNotNullOfOrNull { item ->
                        val key = typed.keyOf(item)
                        search(typed.renderItem(key, dev.blok.chronicle.constSignal(item)))
                    }
                }
                is PrimitiveElementNode -> node.children.firstNotNullOfOrNull { search(it) }
                is SvgNode -> node.children.firstNotNullOfOrNull { search(it) }
                is RawHtmlNode -> node.children.firstNotNullOfOrNull { search(it) }
                is SemanticIslandNode<*> -> node.children.firstNotNullOfOrNull { search(it) }
                else -> null
            }
        }
        return search(root)
    }

    private fun findEvaluatedNode(rootEval: EvaluatedSemanticNode, targetId: String): EvaluatedSemanticNode? {
        if (rootEval.id == targetId) return rootEval
        for (child in rootEval.children) {
            val found = findEvaluatedNode(child, targetId)
            if (found != null) return found
        }
        return null
    }

    private fun flattenNodes(rootEval: EvaluatedSemanticNode): List<EvaluatedSemanticNode> {
        val out = mutableListOf<EvaluatedSemanticNode>()
        fun walk(n: EvaluatedSemanticNode) {
            out.add(n)
            n.children.forEach(::walk)
        }
        walk(rootEval)
        return out
    }
}
