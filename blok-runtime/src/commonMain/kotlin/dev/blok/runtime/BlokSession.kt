@file:OptIn(BlokInternal::class)

package dev.blok.runtime

import dev.blok.BlokInternal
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
import dev.blok.style.MediaEnvironment
import dev.blok.style.MediaSignals
import dev.blok.topology.ConditionalNode
import dev.blok.topology.DocumentRootNode
import dev.blok.topology.KeyedListNode
import dev.blok.topology.PrimitiveElementNode
import dev.blok.topology.RawHtmlNode
import dev.blok.topology.SemanticIslandNode
import dev.blok.topology.SemanticNode
import dev.blok.topology.SvgNode

/**
 * Functional hook intercepting interactive UI dispatches on a [BlokSession], enabling layers
 * such as full-stack MVCC WebSocket synchronization (`WindowAgentBridge.dispatchWithSync`)
 * to classify intents by [dev.blok.runtime.sync.IntentAuthority] and route authoritative
 * mutations over `/agent/ws`.
 *
 * @param I Typed domain intent hierarchy.
 */
fun interface IntentDispatcher<I : Any> {
    /**
     * Executes or routes a user-initiated interactive [intent] and returns the immediate
     * [DispatchResponseDto].
     *
     * @param intent Typed domain intent emitted by a UI interaction.
     * @return [DispatchResponseDto] reflecting the local or optimistic commit outcome.
     */
    fun dispatch(intent: I): DispatchResponseDto
}

/**
 * Unified headless and browser-backing session for a mounted [BlokDefinition].
 *
 * Powers JVM sub-millisecond verification, `window.__BLOK_AGENT__`, the in-browser
 * Agent Cortex HUD, and the Ktor Agent Control Plane identically.
 *
 * @param Store Domain store type holding reactive state cells and computed signals.
 * @param I Typed intent union accepted by the [BlokDefinition]'s transition function.
 * @param E Typed async effect union emitted by transitions.
 * @property definition Blueprint definition describing state, invariants, theme, and UI projections.
 * @property instance Live instantiated runtime pairing the store, [dev.blok.chronicle.Chronicle], and active topology.
 */
class BlokSession<Store, I : Any, E : Any>(
    val definition: BlokDefinition<Store, I, E>,
    val instance: BlokInstance<Store, I, E> = definition.instantiate(),
) {
    /**
     * Underlying MVCC [dev.blok.chronicle.Chronicle] managing atomic transactions, invariants, and revision history.
     */
    val chronicle get() = instance.chronicle

    /**
     * Domain store instance bound to [chronicle].
     */
    val store: Store get() = instance.store

    /**
     * Active [DocumentRootNode] representing the currently selected UI projection.
     */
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
     * Reactive [MediaSignals] bound to this session's [chronicle], exposing viewport breakpoints,
     * user accessibility/color preferences, and reactive `matches(...)` media-query signals.
     */
    val media: MediaSignals get() = instance.media

    /**
     * Updates [media] to [environment] (clearing any browser `matchMedia` overrides) and
     * surgically patches dependent reactive bindings without creating an MVCC history revision.
     *
     * @param environment New [MediaEnvironment] snapshot.
     */
    fun updateMediaEnvironment(environment: MediaEnvironment) =
        instance.updateMediaEnvironment(environment)

    /**
     * Switches the active UI projection without mutating [dev.blok.chronicle.Chronicle] state or revision history,
     * returning the newly constructed [DocumentRootNode] and notifying live mounts.
     *
     * @param projectionId Identifier of the target projection declared on [definition].
     * @return The newly built [DocumentRootNode] for [projectionId].
     */
    fun switchProjection(projectionId: ProjectionId): DocumentRootNode =
        instance.switchProjection(projectionId)

    /**
     * Captures a full serializable [AgentSnapshot] of the session's current state, invariants,
     * accessibility/OKLCH audit report, intent catalog, revision history, and evaluated semantic tree.
     *
     * @param source Label identifying the snapshot caller (e.g., `"headless"`, `"jvm-ssr"`, `"browser-live"`, `"mcp"`).
     * @param sessionId Identifier of the logical or browser tab session.
     * @param measuredTargets Optional live browser bounding-box measurements keyed by semantic node ID.
     * @return Complete [AgentSnapshot] at the current MVCC revision.
     */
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

    private var interactiveDispatcher: IntentDispatcher<I>? = null

    /**
     * Installs (or clears when `null`) an [IntentDispatcher] invoked by [dispatchInteractive] for
     * user-driven UI events (DOM clicks, inputs, range changes, choice selections, dialog/popover
     * closes, rawHtml slots, and island callbacks).
     *
     * Passing `null` restores direct execution via [dispatch].
     *
     * @param dispatcher Custom [IntentDispatcher] hook (for example, `WindowAgentBridge::dispatchWithSync`), or `null` to reset.
     */
    fun setIntentDispatcher(dispatcher: IntentDispatcher<I>?) {
        interactiveDispatcher = dispatcher
    }

    /**
     * Dispatches a user-initiated interactive [intent] through the [IntentDispatcher] registered
     * via [setIntentDispatcher], or directly through [dispatch] when no custom dispatcher is installed.
     *
     * Interactive DOM listeners in `SurgicalDomMount` route through this method so browser events
     * automatically participate in full-stack MVCC sync (`IntentAuthority.Local` vs. optimistic
     * `IntentAuthority.Authoritative` WebSocket sync).
     *
     * @param intent Typed domain intent emitted by an interactive control.
     * @return [DispatchResponseDto] detailing the immediate local or optimistic commit outcome.
     */
    fun dispatchInteractive(intent: I): DispatchResponseDto {
        val hook = interactiveDispatcher
        return if (hook != null) hook.dispatch(intent) else dispatch(intent)
    }

    /**
     * Dispatches a typed domain [intent] through the session's MVCC transaction pipeline.
     *
     * @param intent Typed domain intent to execute.
     * @return [DispatchResponseDto] detailing commit acceptance, resulting revision, cell deltas, or invariant violations.
     */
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

    /**
     * Decodes a serialized [DispatchRequestDto] using the definition's `IntentCodec` and dispatches it.
     *
     * @param request Serialized intent name and JSON payload envelope.
     * @return [DispatchResponseDto] describing the transaction outcome.
     */
    fun dispatchEnvelope(request: DispatchRequestDto): DispatchResponseDto {
        val decoded = definition.intentCodec.decode(request.intentName, request.payloadJson)
        return dispatch(decoded)
    }

    /**
     * Simulates activating (clicking) the semantic node identified by [nodeId] by invoking its
     * bound `onClick` handler and dispatching any resulting intent.
     *
     * @param nodeId Semantic node identifier to trigger.
     * @return [DispatchResponseDto] for the resulting intent, or a rejected/synthetic response if no matching clickable node exists.
     */
    fun triggerNode(nodeId: String): DispatchResponseDto {
        val found = findSemanticNode(nodeId)
        return when (found) {
            is PrimitiveElementNode -> {
                @Suppress("UNCHECKED_CAST")
                val intent: I? = when {
                    found.onClick != null -> found.onClick?.invoke() as? I
                    found.onSubmit != null -> found.onSubmit?.invoke() as? I
                    found.onCheckedChange != null -> {
                        val current = found.checked?.let { sig -> chronicle.readNow { sig.value } } ?: false
                        found.onCheckedChange?.invoke(!current) as? I
                    }
                    found.onEnter != null -> found.onEnter?.invoke() as? I
                    else -> null
                }
                if (intent != null) dispatchInteractive(intent)
                else DispatchResponseDto(
                    accepted = found.onClick != null || found.onSubmit != null || found.onCheckedChange != null || found.onEnter != null,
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

    /**
     * Simulates entering [rawValue] into the semantic input node identified by [nodeId] by invoking
     * its `onInput` (or fallback `onChange`) handler and dispatching any resulting intent.
     *
     * @param nodeId Semantic node identifier of the target input control.
     * @param rawValue Raw string value to supply to the input handler.
     * @return [DispatchResponseDto] for the resulting intent, or a rejected/synthetic response if no matching input node exists.
     */
    fun inputNode(nodeId: String, rawValue: String): DispatchResponseDto {
        val found = findSemanticNode(nodeId)
        return when (found) {
            is PrimitiveElementNode -> {
                val isReadOnly = found.readOnly?.let { sig -> chronicle.readNow { sig.value } } == true
                if (isReadOnly) {
                    return DispatchResponseDto(
                        accepted = false,
                        revision = chronicle.currentRevision.value,
                        intentName = "ReadOnlyInput($nodeId)",
                    )
                }
                val callback = found.onInput ?: found.onChange
                @Suppress("UNCHECKED_CAST")
                val intent = callback?.invoke(rawValue) as? I
                if (intent != null) dispatchInteractive(intent)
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
     * Simulates pressing `Enter` on the semantic input node identified by [nodeId] by invoking its
     * bound `onEnter` handler (unless disabled or read-only) and dispatching any resulting intent.
     *
     * @param nodeId Semantic node identifier of the target input control.
     * @return [DispatchResponseDto] for the resulting intent, or a rejected response if no matching `onEnter` handler exists.
     */
    fun pressEnterNode(nodeId: String): DispatchResponseDto {
        val found = findSemanticNode(nodeId)
        return when (found) {
            is PrimitiveElementNode -> {
                val isReadOnly = found.readOnly?.let { sig -> chronicle.readNow { sig.value } } == true
                val isDisabled = found.disabled?.let { sig -> chronicle.readNow { sig.value } } == true
                if (isReadOnly || isDisabled || found.onEnter == null) {
                    return DispatchResponseDto(
                        accepted = false,
                        revision = chronicle.currentRevision.value,
                        intentName = "EnterBlocked($nodeId)",
                    )
                }
                @Suppress("UNCHECKED_CAST")
                val intent = found.onEnter?.invoke() as? I
                if (intent != null) dispatchInteractive(intent)
                else DispatchResponseDto(
                    accepted = true,
                    revision = chronicle.currentRevision.value,
                    intentName = "PrimitiveEnter($nodeId)",
                )
            }
            else -> DispatchResponseDto(
                accepted = false,
                revision = chronicle.currentRevision.value,
                intentName = "UnknownEnterNode($nodeId)",
            )
        }
    }

    /**
     * Computes a backward causal provenance proof answering "Why is [nodeId] in its current state?"
     *
     * Inspects the node's `SimulatedGuard`, text, input value, disabled signals, or island summary
     * and traces their reactive dependency DAGs back to originating Chronicle cells and revisions.
     *
     * @param nodeId Target semantic node identifier to explain.
     * @return [NodeExplanationDto] containing guard diagnostics, predicted impact, and causal proof trees.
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
            is PrimitiveElementNode -> {
                rawNode.guard?.let { proofs.add(chronicle.explainSignal(it)) }
                rawNode.text?.let { proofs.add(chronicle.explainSignal(it)) }
                rawNode.inputValue?.let { proofs.add(chronicle.explainSignal(it)) }
                rawNode.checked?.let { proofs.add(chronicle.explainSignal(it)) }
                rawNode.disabled?.let { proofs.add(chronicle.explainSignal(it)) }
            }
            is SemanticIslandNode<*> -> {
                proofs.add(chronicle.explainSignal(rawNode.summaryText))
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
     * Executes a speculative multi-step MVCC simulation on a forked branch.
     *
     * Mutates zero live state and returns exact cell deltas, semantic UI diffs (newly unlocked or
     * blocked actions and changed nodes), and a post-simulation audit verdict.
     *
     * @param request Ordered list of serialized intents to simulate.
     * @return [SimulateResponseDto] summarizing per-step outcomes, net state deltas, and semantic UI diffs.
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

    /**
     * Rewinds or jumps the session's [dev.blok.chronicle.Chronicle] to a retained historical MVCC
     * [revision] and returns a fresh [AgentSnapshot] of the restored state.
     *
     * @param revision Target MVCC revision number to restore.
     * @param source Snapshot origin label.
     * @param sessionId Identifier of the logical or browser tab session.
     * @param measuredTargets Optional live browser target measurements to include in the snapshot audit.
     * @return [AgentSnapshot] captured immediately after time-traveling.
     */
    fun timeTravel(
        revision: Long,
        source: String = "headless",
        sessionId: String = "default",
        measuredTargets: Map<String, TargetRectDto> = emptyMap(),
    ): AgentSnapshot {
        chronicle.timeTravel(RevisionId(revision))
        return snapshot(source = source, sessionId = sessionId, measuredTargets = measuredTargets)
    }

    /**
     * Runs a deterministic multi-timeline [ChaosExplorer] fuzzing burst against [definition]
     * to verify domain invariants and accessibility compliance across randomized intent sequences.
     *
     * @param request Exploration parameters specifying timeline count, steps per timeline, and PRNG seed.
     * @return [ChaosReport] detailing explored timelines, step counts, throughput, and any detected violations.
     */
    fun runChaos(request: ChaosRequestDto = ChaosRequestDto()): ChaosReport {
        return ChaosExplorer.explore(
            definition = definition,
            timelines = request.timelines,
            stepsPerTimeline = request.stepsPerTimeline,
            seed = request.seed,
        )
    }

    /**
     * Lists the semantic node IDs of all currently rendered interactive action controls
     * (roles `"button"`, `"slider"`, and `"textbox"`) in the active topology.
     *
     * @return Ordered list of interactive semantic node IDs.
     */
    fun listActionNodeIds(): List<String> {
        val tree = SemanticAuditor.evaluateTree(root, chronicle)
        return flattenNodes(tree)
            .filter { it.role == "button" || it.role == "slider" || it.role == "textbox" }
            .map { it.id }
    }

    private fun findSemanticNode(targetId: String): SemanticNode? {
        fun search(node: SemanticNode): SemanticNode? {
            if (node.id.value == targetId) return node
            return when (node) {
                is DocumentRootNode -> node.children.firstNotNullOfOrNull { search(it) }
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
