package dev.blok.spec

import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.ReadScope
import dev.blok.chronicle.SimulationVerdict
import dev.blok.contract.ProjectionId
import dev.blok.style.ContrastAuditEntry
import dev.blok.style.SurfaceContext
import dev.blok.style.TargetDensity
import dev.blok.style.ThemeSpec
import dev.blok.style.contrastLc
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import dev.blok.topology.ActionTriggerNode
import dev.blok.topology.BadgeNode
import dev.blok.topology.CodeSnippetNode
import dev.blok.topology.ConditionalNode
import dev.blok.topology.DialogInvokerNode
import dev.blok.topology.DocumentRootNode
import dev.blok.topology.FooterLandmarkNode
import dev.blok.topology.HeaderLandmarkNode
import dev.blok.topology.KeyedListNode
import dev.blok.topology.KeyboardModel
import dev.blok.topology.LayoutContainerNode
import dev.blok.topology.MainLandmarkNode
import dev.blok.topology.MetricCardNode
import dev.blok.topology.ModalDialogNode
import dev.blok.topology.PopoverInvokerNode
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
import kotlinx.serialization.Serializable

@Serializable
enum class AuditSeverity {
    Error,
    Warning,
    Info,
}

@Serializable
data class AuditViolation(
    val ruleId: String,
    val nodeId: String,
    val message: String,
    val severity: AuditSeverity = AuditSeverity.Error,
)

@Serializable
data class EvaluatedSemanticNode(
    val id: String,
    val kind: String,
    val role: String,
    val label: String? = null,
    val accessibleName: String? = null,
    val valueText: String? = null,
    val headingRank: Int? = null,
    val disabled: Boolean = false,
    val guardReason: String? = null,
    val predictedImpact: String? = null,
    val tone: String? = null,
    val minTargetPx: Int? = null,
    val children: List<EvaluatedSemanticNode> = emptyList(),
    val keyboardModel: String? = null,
)

@Serializable
data class SemanticAuditReport(
    val passed: Boolean,
    val totalNodes: Int,
    val interactiveNodes: Int,
    val violations: List<AuditViolation>,
    val contrastChecks: List<ContrastAuditEntry>,
)

typealias AuditReport = SemanticAuditReport

/**
 * Evaluates a [DocumentRootNode] at the current [Chronicle] revision and proves
 * structural accessibility, WCAG Label-in-Name, disambiguated action names,
 * heading sequence, form label contracts, target sizes, and OKLCH contrast ratios.
 */
object SemanticAuditor {

    fun evaluateTree(
        root: DocumentRootNode,
        chronicle: Chronicle,
        targetDensity: TargetDensity = TargetDensity.Standard,
    ): EvaluatedSemanticNode {
        return chronicle.readNow {
            val docChildren = mutableListOf<EvaluatedSemanticNode>()
            root.header?.let { h ->
                docChildren.add(
                    EvaluatedSemanticNode(
                        id = h.id.value,
                        kind = "HeaderLandmark",
                        role = "banner",
                        children = h.children.flatMap { evalNode(it, targetDensity) },
                    ),
                )
            }
            docChildren.add(
                EvaluatedSemanticNode(
                    id = root.main.id.value,
                    kind = "MainLandmark",
                    role = "main",
                    label = root.main.title.value,
                    headingRank = 1,
                    children = root.main.children.flatMap { evalNode(it, targetDensity) },
                ),
            )
            root.footer?.let { f ->
                docChildren.add(
                    EvaluatedSemanticNode(
                        id = f.id.value,
                        kind = "FooterLandmark",
                        role = "contentinfo",
                        children = f.children.flatMap { evalNode(it, targetDensity) },
                    ),
                )
            }
            for (dialog in root.dialogs) {
                val isOpen = dialog.openWhen?.value ?: false
                docChildren.add(
                    EvaluatedSemanticNode(
                        id = dialog.id.value,
                        kind = "ModalDialog",
                        role = "dialog",
                        label = dialog.title.value,
                        accessibleName = dialog.title.value,
                        valueText = if (isOpen) "open" else "closed",
                        children = if (isOpen) dialog.children.flatMap { evalNode(it, targetDensity) } else emptyList(),
                    ),
                )
            }
            for (popover in root.popovers) {
                docChildren.add(
                    EvaluatedSemanticNode(
                        id = popover.id.value,
                        kind = "PopoverSurface",
                        role = "region",
                        accessibleName = popover.accessibleLabel,
                        children = popover.children.flatMap { evalNode(it, targetDensity) },
                    ),
                )
            }
            EvaluatedSemanticNode(
                id = root.id.value,
                kind = "Document",
                role = "document",
                label = root.title.value,
                valueText = root.themeMode.value.name,
                children = docChildren,
            )
        }
    }

    private fun dev.blok.chronicle.ReadScope.evalNode(
        node: SemanticNode,
        targetDensity: TargetDensity,
    ): List<EvaluatedSemanticNode> {
        return when (node) {
            is DocumentRootNode -> emptyList()
            is dev.blok.topology.HeaderLandmarkNode -> emptyList()
            is dev.blok.topology.MainLandmarkNode -> emptyList()
            is dev.blok.topology.FooterLandmarkNode -> emptyList()
            is ModalDialogNode -> emptyList()
            is PopoverNode -> emptyList()
            is SectionNode -> listOf(
                EvaluatedSemanticNode(
                    id = node.id.value,
                    kind = "Section",
                    role = "section",
                    label = node.heading.value,
                    headingRank = node.headingLevel,
                    children = node.children.flatMap { evalNode(it, targetDensity) },
                ),
            )
            is LayoutContainerNode -> listOf(
                EvaluatedSemanticNode(
                    id = node.id.value,
                    kind = "Layout:${node.kind.name}",
                    role = if (node.kind == dev.blok.topology.LayoutKind.SearchLandmark) "search" else "group",
                    children = node.children.flatMap { evalNode(it, targetDensity) },
                ),
            )
            is SubgridCardNode -> listOf(
                EvaluatedSemanticNode(
                    id = node.id.value,
                    kind = "SubgridCard",
                    role = "article",
                    label = node.title.value,
                    headingRank = node.headingLevel,
                    tone = node.tone.value.name,
                    children = (node.headerBadges + node.body + node.actions).flatMap { evalNode(it, targetDensity) },
                ),
            )
            is KeyedListNode<*> -> {
                @Suppress("UNCHECKED_CAST")
                val typed = node as KeyedListNode<Any?>
                val list = typed.items.value
                val rendered = list.map { item ->
                    val key = typed.keyOf(item)
                    val built = typed.renderItem(key, dev.blok.chronicle.constSignal(item))
                    evalNode(built, targetDensity)
                }.flatten()
                listOf(
                    EvaluatedSemanticNode(
                        id = node.id.value,
                        kind = "KeyedList",
                        role = "list",
                        valueText = "${list.size} items",
                        children = rendered,
                    ),
                )
            }
            is TextNode -> listOf(
                EvaluatedSemanticNode(
                    id = node.id.value,
                    kind = "Text",
                    role = "text",
                    valueText = node.text.value,
                ),
            )
            is BadgeNode -> listOf(
                EvaluatedSemanticNode(
                    id = node.id.value,
                    kind = "Badge",
                    role = "status",
                    valueText = node.text.value,
                    tone = node.tone.value.name,
                ),
            )
            is MetricCardNode -> listOf(
                EvaluatedSemanticNode(
                    id = node.id.value,
                    kind = "MetricReadout",
                    role = "group",
                    label = node.label,
                    valueText = node.value.value,
                    tone = node.tone.value.name,
                ),
            )
            is ProgressMeterNode -> listOf(
                EvaluatedSemanticNode(
                    id = node.id.value,
                    kind = "ProgressMeter",
                    role = "progressbar",
                    label = node.label,
                    accessibleName = node.label,
                    valueText = node.valueText.value,
                    tone = node.tone.value.name,
                ),
            )
            is CodeSnippetNode -> listOf(
                EvaluatedSemanticNode(
                    id = node.id.value,
                    kind = "CodeSnippet",
                    role = "region",
                    label = node.caption,
                    accessibleName = node.caption,
                    valueText = node.code.value,
                ),
            )
            is ActionTriggerNode<*> -> {
                val verdict = node.guard.value
                val lbl = node.label.value
                val accName = node.accessibleName.value
                listOf(
                    EvaluatedSemanticNode(
                        id = node.id.value,
                        kind = "ActionTrigger",
                        role = "button",
                        label = lbl,
                        accessibleName = accName,
                        disabled = !verdict.isAllowed,
                        guardReason = (verdict as? SimulationVerdict.Blocked)?.primaryReason,
                        predictedImpact = (verdict as? SimulationVerdict.Allowed)?.summary,
                        tone = node.tone.value.name,
                        minTargetPx = targetDensity.minTargetPx,
                    ),
                )
            }
            is DialogInvokerNode -> listOf(
                EvaluatedSemanticNode(
                    id = node.id.value,
                    kind = "DialogInvoker",
                    role = "button",
                    label = node.label.value,
                    accessibleName = node.accessibleName.value,
                    tone = node.tone.value.name,
                    minTargetPx = targetDensity.minTargetPx,
                ),
            )
            is PopoverInvokerNode -> listOf(
                EvaluatedSemanticNode(
                    id = node.id.value,
                    kind = "PopoverInvoker",
                    role = "button",
                    label = node.label.value,
                    accessibleName = node.accessibleName.value,
                    tone = node.tone.value.name,
                    minTargetPx = targetDensity.minTargetPx,
                ),
            )
            is TextFieldNode<*> -> listOf(
                EvaluatedSemanticNode(
                    id = node.id.value,
                    kind = "TextField",
                    role = if (node.isSearch) "searchbox" else "textbox",
                    label = node.label,
                    accessibleName = node.label,
                    valueText = node.value.value,
                    minTargetPx = targetDensity.minTargetPx,
                ),
            )
            is RangeFieldNode<*> -> listOf(
                EvaluatedSemanticNode(
                    id = node.id.value,
                    kind = "RangeField",
                    role = "slider",
                    label = node.label,
                    accessibleName = node.label,
                    valueText = node.value.value.toString(),
                    minTargetPx = targetDensity.minTargetPx,
                ),
            )
            is SegmentedChoiceNode<*, *> -> {
                val selected = node.selected.value
                listOf(
                    EvaluatedSemanticNode(
                        id = node.id.value,
                        kind = "SegmentedChoice",
                        role = "group",
                        label = node.groupLabel,
                        accessibleName = node.groupLabel,
                        children = node.options.map { opt ->
                            EvaluatedSemanticNode(
                                id = "${node.id.value}.${opt.label.lowercase().replace(" ", "-")}",
                                kind = "ChoiceOption",
                                role = "button",
                                label = opt.label,
                                accessibleName = opt.accessibleName,
                                valueText = if (opt.value == selected) "pressed" else "unpressed",
                                minTargetPx = targetDensity.minTargetPx,
                            )
                        },
                    ),
                )
            }
            is ConditionalNode -> {
                if (node.condition.value) node.content.flatMap { evalNode(it, targetDensity) } else emptyList()
            }
            is SemanticIslandNode<*> -> listOf(
                EvaluatedSemanticNode(
                    id = node.id.value,
                    kind = "SemanticIsland:${node.manifest.islandType}",
                    role = node.manifest.role,
                    accessibleName = node.manifest.accessibleName.value,
                    valueText = node.summaryText.value,
                    tone = node.manifest.tone.value.name,
                    minTargetPx = node.manifest.minTargetPx,
                    children = node.children.flatMap { evalNode(it, targetDensity) },
                    keyboardModel = node.manifest.keyboardModel.name,
                ),
            )
            is PrimitiveElementNode -> {
                val resolvedText = node.text?.value ?: node.inputValue?.value
                val resolvedAccName = resolvePrimitiveAccessibleName(node)
                val inferredRole = node.role ?: inferPrimitiveRole(node)
                listOf(
                    EvaluatedSemanticNode(
                        id = node.id.value,
                        kind = "Primitive:${node.tag}",
                        role = inferredRole,
                        label = resolvedText,
                        accessibleName = resolvedAccName,
                        valueText = resolvedText,
                        disabled = node.disabled?.value ?: false,
                        minTargetPx = if (isPrimitiveInteractive(node)) targetDensity.minTargetPx else null,
                        children = node.children.flatMap { evalNode(it, targetDensity) },
                    ),
                )
            }
            is SvgNode -> listOf(
                EvaluatedSemanticNode(
                    id = node.id.value,
                    kind = "Svg",
                    role = if (node.accessibleLabel.isNullOrBlank()) "presentation" else "img",
                    accessibleName = node.accessibleLabel,
                    children = node.children.flatMap { evalNode(it, targetDensity) },
                ),
            )
            is RawHtmlNode -> listOf(
                EvaluatedSemanticNode(
                    id = node.id.value,
                    kind = "RawHtml",
                    role = "region",
                    children = node.children.flatMap { evalNode(it, targetDensity) },
                ),
            )
        }
    }

    private fun ReadScope.resolvePrimitiveAccessibleName(node: PrimitiveElementNode): String? {
        node.accessibleLabel?.takeIf { it.isNotBlank() }?.let { return it }
        node.staticAttrs["aria-label"]?.takeIf { it.isNotBlank() }?.let { return it }
        node.dynamicAttrs["aria-label"]?.value?.takeIf { it.isNotBlank() }?.let { return it }
        node.staticAttrs["aria-labelledby"]?.takeIf { it.isNotBlank() }?.let { return it }
        node.text?.value?.takeIf { it.isNotBlank() }?.let { return it }
        return findFirstDescendantText(node.children)
    }

    private fun ReadScope.findFirstDescendantText(nodes: List<SemanticNode>): String? {
        for (child in nodes) {
            when (child) {
                is TextNode -> child.text.value.takeIf { it.isNotBlank() }?.let { return it }
                is PrimitiveElementNode -> {
                    child.text?.value?.takeIf { it.isNotBlank() }?.let { return it }
                    findFirstDescendantText(child.children)?.let { return it }
                }
                else -> Unit
            }
        }
        return null
    }

    private fun isPrimitiveInteractive(node: PrimitiveElementNode): Boolean {
        if (node.interactive || node.onClick != null || node.onInput != null || node.onChange != null) {
            return true
        }
        return when (node.tag.lowercase()) {
            "button", "input", "select", "textarea" -> true
            "a" -> "href" in node.staticAttrs || "href" in node.dynamicAttrs
            else -> false
        }
    }

    private fun inferPrimitiveRole(node: PrimitiveElementNode): String = when (node.tag.lowercase()) {
        "button" -> "button"
        "a" -> if ("href" in node.staticAttrs || "href" in node.dynamicAttrs) "link" else "generic"
        "input" -> when (node.staticAttrs["type"]?.lowercase()) {
            "checkbox" -> "checkbox"
            "radio" -> "radio"
            "range" -> "slider"
            "search" -> "searchbox"
            else -> "textbox"
        }
        "select" -> "combobox"
        "textarea" -> "textbox"
        "img" -> "img"
        "dialog" -> "dialog"
        else -> "generic"
    }

    fun audit(
        root: DocumentRootNode,
        chronicle: Chronicle,
        theme: ThemeSpec,
        measuredTargets: Map<String, Pair<Double, Double>> = emptyMap(),
    ): SemanticAuditReport {
        val tree = evaluateTree(root, chronicle, theme.targetDensity)
        val violations = mutableListOf<AuditViolation>()
        var totalNodes = 0
        var interactiveNodes = 0
        var mainCount = 0
        val seenButtonsByScope = mutableMapOf<String, MutableMap<String, String>>()

        fun walk(
            node: EvaluatedSemanticNode,
            lastHeadingRank: Int,
            insideDialog: Boolean,
            scopeId: String,
        ) {
            totalNodes++
            if (node.kind == "MainLandmark") mainCount++

            val nodeScopeId = when (node.kind) {
                "ModalDialog" -> "dialog:${node.id}"
                "PopoverSurface" -> "popover:${node.id}"
                else -> scopeId
            }

            var currentHeading = lastHeadingRank
            val rank = node.headingRank
            if (rank != null && !insideDialog) {
                if (rank > currentHeading + 1 && currentHeading > 0) {
                    violations.add(
                        AuditViolation(
                            ruleId = "a11y.heading-sequence",
                            nodeId = node.id,
                            message = "Skipped heading level from H$currentHeading to H$rank.",
                        ),
                    )
                }
                currentHeading = rank
            }

            val isIsland = node.kind.startsWith("SemanticIsland:")
            if (isIsland) {
                if (node.role.isBlank()) {
                    violations.add(
                        AuditViolation(
                            ruleId = "a11y.island-contract",
                            nodeId = node.id,
                            message = "SemanticIsland '${node.id}' must declare a non-blank ARIA role.",
                        ),
                    )
                }
                val interactiveIslandRoles = setOf(
                    "button",
                    "slider",
                    "tablist",
                    "listbox",
                    "grid",
                    "application",
                    "textbox",
                    "searchbox",
                    "combobox",
                    "checkbox",
                    "radio",
                    "switch",
                    "tab",
                    "menuitem",
                    "tree",
                    "treegrid",
                )
                if (node.role.trim().lowercase() in interactiveIslandRoles &&
                    node.keyboardModel == KeyboardModel.None.name
                ) {
                    violations.add(
                        AuditViolation(
                            ruleId = "a11y.island-contract",
                            nodeId = node.id,
                            message = "Interactive SemanticIsland '${node.id}' (role='${node.role}') cannot use KeyboardModel.None.",
                        ),
                    )
                }
            }

            val isPrimitive = node.kind.startsWith("Primitive:")
            val isStandardInteractive = !isPrimitive && node.role in setOf("button", "textbox", "searchbox", "slider")
            val isInteractive = isStandardInteractive ||
                (isIsland && node.keyboardModel != null && node.keyboardModel != KeyboardModel.None.name)
            if (isInteractive || isIsland) {
                if (isInteractive) interactiveNodes++
                val acc = node.accessibleName?.trim().orEmpty()
                if (acc.isBlank()) {
                    violations.add(
                        AuditViolation(
                            ruleId = "a11y.accessible-names",
                            nodeId = node.id,
                            message = "${if (isIsland) "SemanticIsland" else "Interactive node"} '${node.id}' (${node.role}) has a blank accessible name.",
                        ),
                    )
                }
                val visibleLabel = node.label?.trim().orEmpty()
                if (visibleLabel.isNotEmpty() && !acc.contains(visibleLabel, ignoreCase = true)) {
                    violations.add(
                        AuditViolation(
                            ruleId = "a11y.label-in-name",
                            nodeId = node.id,
                            message = "WCAG 2.5.3 Label in Name violation: visible label '$visibleLabel' is not contained in accessibleName '$acc'.",
                        ),
                    )
                }
                val measured = measuredTargets[node.id]
                if (measured != null) {
                    val minSide = min(measured.first, measured.second)
                    if (minSide < 24.0) {
                        violations.add(
                            AuditViolation(
                                ruleId = "visual.target-size",
                                nodeId = node.id,
                                message = "Measured interactive target size ${measured.first}x${measured.second}px (min=${minSide}px) is below WCAG 2.5.8 minimum 24px.",
                            ),
                        )
                    }
                } else {
                    val targetPx = node.minTargetPx ?: theme.targetDensity.minTargetPx
                    if (targetPx < 24) {
                        violations.add(
                            AuditViolation(
                                ruleId = "visual.target-size",
                                nodeId = node.id,
                                message = "Interactive target size ${targetPx}px is below WCAG 2.5.8 minimum 24px.",
                            ),
                        )
                    }
                }
                if (node.role == "button" && acc.isNotBlank()) {
                    val seenInScope = seenButtonsByScope.getOrPut(nodeScopeId) { mutableMapOf() }
                    val existing = seenInScope[acc.lowercase()]
                    if (existing != null && existing != node.id) {
                        violations.add(
                            AuditViolation(
                                ruleId = "a11y.disambiguated-actions",
                                nodeId = node.id,
                                message = "Ambiguous accessible button name '$acc' shared between '$existing' and '${node.id}' in scope '$nodeScopeId'.",
                            ),
                        )
                    } else {
                        seenInScope[acc.lowercase()] = node.id
                    }
                }
            }

            val childInDialog = insideDialog || node.kind == "ModalDialog"
            for (child in node.children) {
                walk(child, currentHeading, childInDialog, nodeScopeId)
            }
        }

        walk(tree, lastHeadingRank = 0, insideDialog = false, scopeId = "main")

        if (mainCount != 1) {
            violations.add(
                AuditViolation(
                    ruleId = "a11y.single-main",
                    nodeId = root.id.value,
                    message = "Expected exactly 1 <main> landmark, found $mainCount.",
                ),
            )
        }

        val contrastChecks = theme.auditAllTokenContrasts()
        for (check in contrastChecks) {
            if (!check.passed) {
                violations.add(
                    AuditViolation(
                        ruleId = "visual.oklch-contrast",
                        nodeId = "${check.mode.name}.${check.pairName}",
                        message = "Contrast ratio ${check.ratio}:1 (${check.foregroundHex} on ${check.backgroundHex}) is below required ${check.requiredRatio}:1.",
                    ),
                )
            }
        }

        chronicle.readNow {
            fun checkSurfaceContrast(nodeId: String, surface: SurfaceContext?) {
                if (surface == null) return
                val lc = surface.contrastLc()
                if (abs(lc) < 30.0) {
                    val roundedLc = (lc * 10.0).roundToInt() / 10.0
                    violations.add(
                        AuditViolation(
                            ruleId = "primitive.contrast",
                            nodeId = nodeId,
                            message = "SurfaceContext APCA contrast Lc=$roundedLc on tone ${surface.tone} is below minimum |Lc| 30.0.",
                            severity = AuditSeverity.Error,
                        ),
                    )
                }
            }

            fun auditRawNode(node: SemanticNode) {
                when (node) {
                    is DocumentRootNode -> {
                        node.header?.let { auditRawNode(it) }
                        auditRawNode(node.main)
                        node.footer?.let { auditRawNode(it) }
                        node.dialogs.forEach { auditRawNode(it) }
                        node.popovers.forEach { auditRawNode(it) }
                    }
                    is HeaderLandmarkNode -> node.children.forEach { auditRawNode(it) }
                    is MainLandmarkNode -> node.children.forEach { auditRawNode(it) }
                    is FooterLandmarkNode -> node.children.forEach { auditRawNode(it) }
                    is SectionNode -> node.children.forEach { auditRawNode(it) }
                    is LayoutContainerNode -> node.children.forEach { auditRawNode(it) }
                    is SubgridCardNode -> {
                        node.headerBadges.forEach { auditRawNode(it) }
                        node.body.forEach { auditRawNode(it) }
                        node.actions.forEach { auditRawNode(it) }
                    }
                    is ModalDialogNode -> node.children.forEach { auditRawNode(it) }
                    is PopoverNode -> node.children.forEach { auditRawNode(it) }
                    is ConditionalNode -> {
                        if (node.condition.value) {
                            node.content.forEach { auditRawNode(it) }
                        }
                    }
                    is KeyedListNode<*> -> {
                        @Suppress("UNCHECKED_CAST")
                        val typed = node as KeyedListNode<Any?>
                        for (item in typed.items.value) {
                            val key = typed.keyOf(item)
                            auditRawNode(typed.renderItem(key, dev.blok.chronicle.constSignal(item)))
                        }
                    }
                    is SemanticIslandNode<*> -> node.children.forEach { auditRawNode(it) }
                    is PrimitiveElementNode -> {
                        if (isPrimitiveInteractive(node)) {
                            interactiveNodes++
                            if (resolvePrimitiveAccessibleName(node).isNullOrBlank()) {
                                violations.add(
                                    AuditViolation(
                                        ruleId = "primitive.a11y-label",
                                        nodeId = node.id.value,
                                        message = "Interactive primitive <${node.tag}> '${node.id.value}' must have non-blank text or accessible label.",
                                        severity = AuditSeverity.Error,
                                    ),
                                )
                            }
                        }
                        if (node.tag.equals("img", ignoreCase = true)) {
                            val ariaHidden = (node.dynamicAttrs["aria-hidden"]?.value
                                ?: node.staticAttrs["aria-hidden"])
                                ?.equals("true", ignoreCase = true) == true
                            val hasDynamicAlt = node.dynamicAttrs["alt"]?.value != null
                            val hasStaticAlt = "alt" in node.staticAttrs
                            val altValue = node.dynamicAttrs["alt"]?.value ?: node.staticAttrs["alt"]
                            val validAlt = (hasDynamicAlt || hasStaticAlt) &&
                                (altValue == "" || altValue?.isNotBlank() == true)
                            if (!ariaHidden && !validAlt) {
                                violations.add(
                                    AuditViolation(
                                        ruleId = "primitive.img-alt",
                                        nodeId = node.id.value,
                                        message = "Primitive <img> '${node.id.value}' must declare non-empty alt, explicit decorative alt=\"\", or aria-hidden=\"true\".",
                                        severity = AuditSeverity.Error,
                                    ),
                                )
                            }
                        }
                        checkSurfaceContrast(node.id.value, node.surfaceContext)
                        node.children.forEach { auditRawNode(it) }
                    }
                    is SvgNode -> {
                        checkSurfaceContrast(node.id.value, node.surfaceContext)
                        node.children.forEach { auditRawNode(it) }
                    }
                    is RawHtmlNode -> {
                        checkSurfaceContrast(node.id.value, node.surfaceContext)
                        node.children.forEach { auditRawNode(it) }
                    }
                    else -> Unit
                }
            }

            auditRawNode(root)
        }

        root.contract?.let { contract ->
            for ((handleId, handle) in contract.handles) {
                val bindings = root.boundHandles[handleId].orEmpty()
                if (handle.required && bindings.isEmpty()) {
                    violations.add(
                        AuditViolation(
                            ruleId = "contract.unbound",
                            nodeId = handleId.value,
                            message = "Required contract handle '${handleId.value}' is not bound in projection '${root.projectionId.value}'.",
                            severity = AuditSeverity.Error,
                        ),
                    )
                }
                if (!handle.allowMultipleBindings && bindings.size > 1) {
                    violations.add(
                        AuditViolation(
                            ruleId = "contract.duplicate",
                            nodeId = handleId.value,
                            message = "Contract handle '${handleId.value}' does not allow multiple bindings, but was bound ${bindings.size} times (${bindings.joinToString { it.value }}).",
                            severity = AuditSeverity.Error,
                        ),
                    )
                }
            }
        }

        return SemanticAuditReport(
            passed = violations.isEmpty(),
            totalNodes = totalNodes,
            interactiveNodes = interactiveNodes,
            violations = violations,
            contrastChecks = contrastChecks,
        )
    }

    fun auditAllProjections(instance: BlokInstance<*, *, *>): Map<ProjectionId, AuditReport> {
        val results = linkedMapOf<ProjectionId, AuditReport>()
        for (projectionId in instance.availableProjections) {
            val doc = instance.buildDocument(projectionId)
            results[projectionId] = audit(doc, instance.chronicle, instance.definition.theme)
        }
        return results
    }
}
