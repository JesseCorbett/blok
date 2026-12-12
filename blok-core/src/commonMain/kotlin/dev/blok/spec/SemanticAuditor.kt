@file:OptIn(BlokInternal::class)

package dev.blok.spec

import dev.blok.BlokInternal
import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.NodeId
import dev.blok.chronicle.ReadScope
import dev.blok.chronicle.SimulationVerdict
import dev.blok.contract.BlokContract
import dev.blok.contract.HandleId
import dev.blok.contract.ProjectionId
import dev.blok.style.ApcaContrastTier
import dev.blok.style.ContrastAuditEntry
import dev.blok.style.InteractiveState
import dev.blok.style.IterationCount
import dev.blok.style.StyleModifier
import dev.blok.style.SurfaceContext
import dev.blok.style.SurfaceTone
import dev.blok.style.TargetDensity
import dev.blok.style.ThemeSpec
import dev.blok.style.contrastLc
import dev.blok.topology.ConditionalNode
import dev.blok.topology.DocumentRootNode
import dev.blok.topology.KeyedListNode
import dev.blok.topology.KeyboardModel
import dev.blok.topology.MountedContractScope
import dev.blok.topology.PrimitiveElementNode
import dev.blok.topology.RawHtmlBinding
import dev.blok.topology.RawHtmlNode
import dev.blok.topology.SemanticIslandNode
import dev.blok.topology.SemanticNode
import dev.blok.topology.SvgNode
import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Severity classification for an [AuditViolation] emitted by [SemanticAuditor].
 */
@Serializable
enum class AuditSeverity {
    /** Blocking violation that causes [SemanticAuditReport.passed] to fail. */
    Error,

    /** Non-fatal advisory diagnostic highlighting a potential accessibility or visual issue. */
    Warning,

    /** Informational audit note for inspection and tooling. */
    Info,
}

/**
 * Single accessibility, contract, or visual contrast violation detected by [SemanticAuditor].
 *
 * @property ruleId Stable dotted rule identifier (e.g. `"a11y.heading-sequence"`, `"contract.unbound"`,
 *   `"visual.oklch-contrast"`, `"primitive.img-alt"`).
 * @property nodeId Semantic node ID, handle ID, or theme token pair associated with the violation.
 * @property message Human-readable explanation of the failure and how to resolve it.
 * @property severity Severity level of this violation; defaults to [AuditSeverity.Error].
 */
@Serializable
data class AuditViolation(
    val ruleId: String,
    val nodeId: String,
    val message: String,
    val severity: AuditSeverity = AuditSeverity.Error,
)

/**
 * Point-in-time evaluated snapshot of a [SemanticNode] at a specific [Chronicle] revision.
 *
 * Used by [SemanticAuditor], headless tests, and MCP inspection tools to examine resolved labels,
 * ARIA roles, simulated guard verdicts, target sizes, and subtree structure without a browser DOM.
 *
 * @property id Stable node identifier.
 * @property kind Node kind descriptor (e.g. `"Document"`, `"Primitive:button"`, `"KeyedList"`, `"SemanticIsland:<type>"`).
 * @property role Explicit or inferred ARIA role.
 * @property label Resolved visible text or document title, if any.
 * @property accessibleName Computed accessible name resolved from ARIA attributes or descendant text.
 * @property valueText Resolved value text, summary text, or current theme mode.
 * @property headingRank Heading level (`1..6`) for `h1`–`h6` elements, or `null` for non-headings.
 * @property disabled `true` if explicitly disabled or blocked by a simulated domain guard.
 * @property guardReason Primary rejection reason when a simulated guard evaluates to [SimulationVerdict.Blocked].
 * @property predictedImpact Summary of predicted impact when a simulated guard evaluates to [SimulationVerdict.Allowed].
 * @property tone Resolved surface tone name, if applicable.
 * @property minTargetPx Declared minimum interactive touch-target size in CSS pixels, if applicable.
 * @property children Evaluated child nodes in render order.
 * @property keyboardModel Declared [KeyboardModel] name for `SemanticIsland` nodes, or `null` otherwise.
 */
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

/**
 * Complete audit result produced by [SemanticAuditor.audit].
 *
 * @property passed `true` when [violations] contains no [AuditSeverity.Error] entries
 *   (advisory [AuditSeverity.Warning] and [AuditSeverity.Info] entries may still be present).
 * @property totalNodes Total number of evaluated nodes traversed in the active document tree.
 * @property interactiveNodes Number of interactive primitive and island nodes inspected.
 * @property violations List of all detected [AuditViolation]s across a11y, contract, and contrast rules.
 * @property contrastChecks Full list of theme token contrast pairs verified against WCAG/OKLCH thresholds.
 */
@Serializable
data class SemanticAuditReport(
    val passed: Boolean,
    val totalNodes: Int,
    val interactiveNodes: Int,
    val violations: List<AuditViolation>,
    val contrastChecks: List<ContrastAuditEntry>,
)

/**
 * Short alias for [SemanticAuditReport].
 */
typealias AuditReport = SemanticAuditReport

/**
 * Evaluates a [DocumentRootNode] at the current [Chronicle] revision and proves
 * structural accessibility, contract handle completeness, island keyboard contracts,
 * heading sequence, target sizes, and OKLCH/APCA contrast ratios.
 */
object SemanticAuditor {

    /**
     * Materializes a serializable [EvaluatedSemanticNode] tree from [root] by evaluating all
     * reactive signals, conditionals, keyed lists, and simulated guards at the current [chronicle] revision.
     *
     * @param root The Semantic IR [DocumentRootNode] to evaluate.
     * @param chronicle The [Chronicle] providing current signal values inside [Chronicle.readNow].
     * @param targetDensity Touch-target density used to populate [EvaluatedSemanticNode.minTargetPx]
     *   on interactive primitives.
     * @return Root [EvaluatedSemanticNode] snapshot of the active tree.
     */
    @BlokInternal
    fun evaluateTree(
        root: DocumentRootNode,
        chronicle: Chronicle,
        targetDensity: TargetDensity = TargetDensity.Standard,
    ): EvaluatedSemanticNode {
        return chronicle.readNow {
            EvaluatedSemanticNode(
                id = root.id.value,
                kind = "Document",
                role = "document",
                label = root.title.value,
                valueText = root.themeMode.value.name,
                children = root.children.flatMap { evalNode(it, targetDensity) },
            )
        }
    }

    private fun ReadScope.evalNode(
        node: SemanticNode,
        targetDensity: TargetDensity,
    ): List<EvaluatedSemanticNode> {
        return when (node) {
            is DocumentRootNode -> node.children.flatMap { evalNode(it, targetDensity) }
            is KeyedListNode<*> -> {
                @Suppress("UNCHECKED_CAST")
                val typed = node as KeyedListNode<Any?>
                val list = typed.items.value
                val rendered = list.flatMap { item ->
                    val key = typed.keyOf(item)
                    val built = typed.renderItem(key, dev.blok.chronicle.constSignal(item))
                    evalNode(built, targetDensity)
                }
                listOf(
                    EvaluatedSemanticNode(
                        id = node.id.value,
                        kind = "KeyedList",
                        role = if (typed.containerTag.equals("tbody", ignoreCase = true)) "rowgroup" else "list",
                        valueText = "${list.size} items",
                        children = rendered,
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
                val inferredRole = node.role ?: inferPrimitiveRole(node)
                val resolvedValueText = if (node.tag.equals("meter", ignoreCase = true) || inferredRole.equals("progressbar", ignoreCase = true)) {
                    node.dynamicAttrs["aria-valuetext"]?.value
                        ?: node.staticAttrs["aria-valuetext"]
                        ?: node.dynamicAttrs["aria-valuenow"]?.value
                        ?: node.staticAttrs["aria-valuenow"]
                        ?: node.dynamicAttrs["value"]?.value
                        ?: node.staticAttrs["value"]
                        ?: resolvedText
                } else {
                    resolvedText
                }
                val resolvedAccName = resolvePrimitiveAccessibleName(node)
                val verdict = node.guard?.value
                val isDisabled = (node.disabled?.value ?: false) || (verdict != null && !verdict.isAllowed)
                val headingRank = parseHeadingRank(node.tag)
                val effectiveSurface = node.dynamicSurfaceContext?.value ?: node.surfaceContext
                val effectiveMinTargetPx = if (isPrimitiveInteractive(node)) {
                    node.minTargetPx ?: targetDensity.minTargetPx
                } else {
                    null
                }
                listOf(
                    EvaluatedSemanticNode(
                        id = node.id.value,
                        kind = "Primitive:${node.tag}",
                        role = inferredRole,
                        label = resolvedText,
                        accessibleName = resolvedAccName,
                        valueText = resolvedValueText,
                        headingRank = headingRank,
                        disabled = isDisabled,
                        guardReason = (verdict as? SimulationVerdict.Blocked)?.primaryReason,
                        predictedImpact = (verdict as? SimulationVerdict.Allowed)?.summary,
                        tone = effectiveSurface?.tone?.name,
                        minTargetPx = effectiveMinTargetPx,
                        children = node.children.flatMap { evalNode(it, targetDensity) },
                    ),
                )
            }
            is SvgNode -> {
                val effectiveLabel = node.dynamicAccessibleLabel?.value ?: node.accessibleLabel
                listOf(
                    EvaluatedSemanticNode(
                        id = node.id.value,
                        kind = "Svg",
                        role = if (effectiveLabel.isNullOrBlank()) "presentation" else "img",
                        accessibleName = effectiveLabel?.takeIf { it.isNotBlank() },
                        children = node.children.flatMap { evalNode(it, targetDensity) },
                    ),
                )
            }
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

    private fun parseHeadingRank(tag: String): Int? = when (tag.lowercase()) {
        "h1" -> 1
        "h2" -> 2
        "h3" -> 3
        "h4" -> 4
        "h5" -> 5
        "h6" -> 6
        else -> null
    }

    private fun ReadScope.resolvePrimitiveAccessibleName(node: PrimitiveElementNode): String? {
        node.dynamicAttrs["aria-label"]?.value?.takeIf { it.isNotBlank() }?.let { return it }
        node.staticAttrs["aria-label"]?.takeIf { it.isNotBlank() }?.let { return it }
        node.accessibleLabel?.takeIf { it.isNotBlank() }?.let { return it }
        node.dynamicAttrs["aria-labelledby"]?.value?.takeIf { it.isNotBlank() }?.let { return it }
        node.staticAttrs["aria-labelledby"]?.takeIf { it.isNotBlank() }?.let { return it }
        if (node.tag.equals("img", ignoreCase = true)) {
            node.dynamicAttrs["alt"]?.value?.takeIf { it.isNotBlank() }?.let { return it }
            node.staticAttrs["alt"]?.takeIf { it.isNotBlank() }?.let { return it }
        }
        node.text?.value?.takeIf { it.isNotBlank() }?.let { return it }
        return findFirstDescendantText(node.children)
    }

    private fun ReadScope.resolveExplicitLandmarkLabel(node: PrimitiveElementNode): String? {
        node.dynamicAttrs["aria-label"]?.value?.trim()?.takeIf { it.isNotBlank() }?.let { return it }
        node.staticAttrs["aria-label"]?.trim()?.takeIf { it.isNotBlank() }?.let { return it }
        node.dynamicAttrs["aria-labelledby"]?.value?.trim()?.takeIf { it.isNotBlank() }?.let { return it }
        node.staticAttrs["aria-labelledby"]?.trim()?.takeIf { it.isNotBlank() }?.let { return it }
        node.accessibleLabel?.trim()?.takeIf { it.isNotBlank() }?.let { return it }
        return null
    }

    private fun ReadScope.hasExplicitSectionName(node: PrimitiveElementNode): Boolean =
        resolveExplicitLandmarkLabel(node) != null

    private fun ReadScope.findFirstDescendantText(nodes: List<SemanticNode>): String? {
        for (child in nodes) {
            if (child is PrimitiveElementNode) {
                child.text?.value?.takeIf { it.isNotBlank() }?.let { return it }
                findFirstDescendantText(child.children)?.let { return it }
            }
        }
        return null
    }

    private fun isPrimitiveInteractive(node: PrimitiveElementNode): Boolean {
        if (
            node.interactive ||
            node.onClick != null ||
            node.onInput != null ||
            node.onChange != null ||
            node.onSubmit != null ||
            node.onCheckedChange != null ||
            node.onFilesSelected != null ||
            node.onEnter != null
        ) {
            return true
        }
        return when (node.tag.lowercase()) {
            "button", "input", "select", "textarea" -> true
            "a" -> "href" in node.staticAttrs || "href" in node.dynamicAttrs
            else -> false
        }
    }

    private fun ReadScope.inferPrimitiveRole(node: PrimitiveElementNode): String = when (node.tag.lowercase()) {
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
        "h1", "h2", "h3", "h4", "h5", "h6" -> "heading"
        "img" -> "img"
        "picture" -> "group"
        "dialog" -> "dialog"
        "main" -> "main"
        "header" -> "banner"
        "footer" -> "contentinfo"
        "nav" -> "navigation"
        "aside" -> "complementary"
        "article" -> "article"
        "section" -> if (hasExplicitSectionName(node)) "region" else "generic"
        "table" -> "table"
        "thead", "tbody", "tfoot" -> "rowgroup"
        "tr" -> "row"
        "th" -> when (node.staticAttrs["scope"]?.lowercase()) {
            "row", "rowgroup" -> "rowheader"
            else -> "columnheader"
        }
        "td" -> "cell"
        "caption" -> "caption"
        "ul", "ol", "dl" -> "list"
        "li" -> "listitem"
        "dt" -> "term"
        "dd" -> "definition"
        "meter" -> "meter"
        else -> "generic"
    }

    /**
     * Audits [root] at the current [chronicle] revision against Blok's structural, accessibility,
     * visual contrast, and bijective contract rules.
     *
     * Verified rules include:
     * - `a11y.heading-sequence` — no skipped heading ranks outside dialogs.
     * - `a11y.island-contract` & `a11y.accessible-names` — non-blank roles, names, and keyboard models on islands.
     * - `a11y.disambiguated-actions` — unique accessible button names within each interactive scope.
     * - `a11y.single-main` — at most one `<main>` landmark per document.
     * - `a11y.nav-distinct-labels` — when multiple `<nav>` (`role="navigation"`) landmarks exist in a
     *   document, every `<nav>` must carry a non-blank, distinct `aria-label` or `aria-labelledby`.
     * - `visual.target-size` — WCAG 2.5.8 minimum `24px` touch target (using [measuredTargets] when supplied).
     * - `visual.oklch-contrast` & `primitive.contrast` — WCAG token contrast ratios and font-size-aware
     *   APCA thresholds (`|Lc| >= 75` primary body/caption, `>= 60` secondary/UI/h3–h6, `>= 45` h1–h2, `>= 30` non-text).
     * - `primitive.a11y-label` & `primitive.img-alt` — non-blank interactive labels and valid `<img>`
     *   alt attributes (including fallback `<img>` elements inside `<picture>`).
     * - `contract.unbound`, `contract.duplicate`, & `contract.unregistered-interactive` — strict
     *   bijective binding across root, keyed item (`ItemC`), and mounted SubBlok [BlokContract]s.
     * - `motion.flash-frequency` — forbids repeating animations (`Infinite` or `Times >= 3`) with
     *   effective duration `< 340ms` (WCAG 2.3.1 Three Flashes threshold).
     * - `motion.infinite-without-pause` — warns when an `Infinite` animation lacks
     *   `isStatusOrLoading = true` and is outside `aria-busy="true"`, `role="status"`,
     *   `role="progressbar"`, or `aria-hidden="true"`.
     * - `motion.duplicate-view-transition` — forbids duplicate active `view-transition-name` values.
     * - `motion.invalid-group-reference` — warns when `GroupHover` / `GroupFocusWithin` references
     *   an undeclared ancestor group.
     *
     * @param root The Semantic IR [DocumentRootNode] to verify.
     * @param chronicle The [Chronicle] providing reactive signal state.
     * @param theme The [ThemeSpec] supplying token contrast pairs and [TargetDensity].
     * @param measuredTargets Optional map from node ID to measured `(widthPx, heightPx)` dimensions
     *   collected from a live browser layout pass.
     * @return A [SemanticAuditReport] summarizing pass/fail status, node counts, and all violations.
     */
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
            if (node.role == "main") mainCount++

            val nodeScopeId = when {
                node.role == "dialog" -> "dialog:${node.id}"
                node.kind == "Primitive:popover" || node.role == "region" && node.id.startsWith("pop.") -> "popover:${node.id}"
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
                    "button", "slider", "tablist", "listbox", "grid", "application",
                    "textbox", "searchbox", "combobox", "checkbox", "radio", "switch",
                    "tab", "menuitem", "tree", "treegrid",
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
                val acc = node.accessibleName?.trim().orEmpty()
                if (acc.isBlank()) {
                    violations.add(
                        AuditViolation(
                            ruleId = "a11y.accessible-names",
                            nodeId = node.id,
                            message = "SemanticIsland '${node.id}' (${node.role}) has a blank accessible name.",
                        ),
                    )
                }
                if (node.keyboardModel != null && node.keyboardModel != KeyboardModel.None.name) {
                    interactiveNodes++
                }
            }

            if (node.role == "button" && !isIsland) {
                val acc = node.accessibleName?.trim().orEmpty()
                if (acc.isNotBlank()) {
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
            } else if (node.minTargetPx != null && node.minTargetPx < 24) {
                violations.add(
                    AuditViolation(
                        ruleId = "visual.target-size",
                        nodeId = node.id,
                        message = "Interactive target size ${node.minTargetPx}px is below WCAG 2.5.8 minimum 24px.",
                    ),
                )
            }

            val childInDialog = insideDialog || node.role == "dialog"
            for (child in node.children) {
                val childScope = if (node.kind == "KeyedList") "list-item:${child.id}" else nodeScopeId
                walk(child, currentHeading, childInDialog, childScope)
            }
        }

        walk(tree, lastHeadingRank = 0, insideDialog = false, scopeId = "main")

        if (mainCount > 1) {
            violations.add(
                AuditViolation(
                    ruleId = "a11y.single-main",
                    nodeId = root.id.value,
                    message = "Expected at most 1 <main> landmark, found $mainCount.",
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
                        message = "Contrast ${check.ratio}:1 / APCA Lc=${check.apcaLc} (${check.foregroundHex} on ${check.backgroundHex}) is below required ${check.requiredRatio}:1 / |Lc| >= ${check.requiredApcaLc}.",
                    ),
                )
            }
        }

        fun auditContractBindings(
            contract: BlokContract,
            boundHandles: Map<HandleId, List<NodeId>>,
            scopeLabel: String,
        ) {
            for ((handleId, handle) in contract.handles) {
                val bindings = boundHandles[handleId].orEmpty()
                if (handle.required && bindings.isEmpty()) {
                    violations.add(
                        AuditViolation(
                            ruleId = "contract.unbound",
                            nodeId = handleId.value,
                            message = "Required contract handle '${handleId.value}' is not bound in scope '$scopeLabel'.",
                            severity = AuditSeverity.Error,
                        ),
                    )
                }
                if (!handle.allowMultipleBindings && bindings.size > 1) {
                    violations.add(
                        AuditViolation(
                            ruleId = "contract.duplicate",
                            nodeId = handleId.value,
                            message = "Contract handle '${handleId.value}' does not allow multiple bindings, but was bound ${bindings.size} times (${bindings.joinToString { it.value }}) in scope '$scopeLabel'.",
                            severity = AuditSeverity.Error,
                        ),
                    )
                }
            }
        }

        fun indexMountedScopes(scopes: List<MountedContractScope>): Map<NodeId, MountedContractScope> {
            val map = linkedMapOf<NodeId, MountedContractScope>()
            for (scope in scopes) {
                for (rootId in scope.rootNodeIds) {
                    map[rootId] = scope
                }
            }
            return map
        }

        fun auditMountedScopesRecursive(scopes: List<MountedContractScope>, projectionName: String) {
            for (mounted in scopes) {
                auditContractBindings(
                    contract = mounted.contract,
                    boundHandles = mounted.boundHandles,
                    scopeLabel = "$projectionName:${mounted.scopeId}",
                )
                auditMountedScopesRecursive(mounted.nestedScopes, projectionName)
            }
        }

        chronicle.readNow {
            val navLandmarks = mutableListOf<Pair<String, String?>>()
            val seenViewTransitionNames = linkedMapOf<String, String>()

            fun auditNodeMotion(
                nodeId: String,
                modifier: StyleModifier,
                activeGroups: Set<String>,
                insideStatusOrHidden: Boolean,
            ) {
                modifier.animation?.let { anim ->
                    val isRepeating = when (val count = anim.iterations) {
                        IterationCount.Infinite -> true
                        is IterationCount.Times -> count.count >= 3
                    }
                    val effectiveMs = anim.duration.resolveMs(theme.motion)
                    if (isRepeating && effectiveMs < 340) {
                        violations.add(
                            AuditViolation(
                                ruleId = "motion.flash-frequency",
                                nodeId = nodeId,
                                message = "Repeating animation on '$nodeId' has effective duration ${effectiveMs}ms (< 340ms WCAG 2.3.1 threshold).",
                                severity = AuditSeverity.Error,
                            ),
                        )
                    }
                    if (anim.iterations == IterationCount.Infinite &&
                        !anim.isStatusOrLoading &&
                        !insideStatusOrHidden
                    ) {
                        violations.add(
                            AuditViolation(
                                ruleId = "motion.infinite-without-pause",
                                nodeId = nodeId,
                                message = "Infinite animation on '$nodeId' is not marked isStatusOrLoading=true and is not inside aria-busy=\"true\", role=\"status\", role=\"progressbar\", or aria-hidden=\"true\".",
                                severity = AuditSeverity.Warning,
                            ),
                        )
                    }
                }
                modifier.viewTransitionName?.let { vtName ->
                    val existingNodeId = seenViewTransitionNames[vtName]
                    if (existingNodeId != null && existingNodeId != nodeId) {
                        violations.add(
                            AuditViolation(
                                ruleId = "motion.duplicate-view-transition",
                                nodeId = nodeId,
                                message = "Duplicate active viewTransitionName '$vtName' on '$nodeId' (already declared on '$existingNodeId').",
                                severity = AuditSeverity.Error,
                            ),
                        )
                    } else {
                        seenViewTransitionNames[vtName] = nodeId
                    }
                }
                for (rule in modifier.stateRules) {
                    val referencedGroup = when (val state = rule.state) {
                        is InteractiveState.GroupHover -> state.groupName
                        is InteractiveState.GroupFocusWithin -> state.groupName
                        else -> null
                    }
                    if (referencedGroup != null && referencedGroup !in activeGroups) {
                        violations.add(
                            AuditViolation(
                                ruleId = "motion.invalid-group-reference",
                                nodeId = nodeId,
                                message = "State rule on '$nodeId' references undeclared ancestor group '$referencedGroup'.",
                                severity = AuditSeverity.Warning,
                            ),
                        )
                    }
                }
            }

            fun resolveContrastTier(node: PrimitiveElementNode): ApcaContrastTier {
                node.contrastTier?.let { return it }
                return when (node.tag.lowercase()) {
                    "h1", "h2" -> ApcaContrastTier.LargeHeading
                    "h3", "h4", "h5", "h6" -> ApcaContrastTier.UiControlOrHeading
                    "button", "input", "select", "textarea", "label", "legend", "summary", "th", "dt", "caption" ->
                        ApcaContrastTier.UiControlOrHeading
                    else -> when {
                        isPrimitiveInteractive(node) -> ApcaContrastTier.UiControlOrHeading
                        node.text != null -> {
                            val effectiveSurface = node.dynamicSurfaceContext?.value ?: node.surfaceContext
                            val tone = effectiveSurface?.tone
                            val isTintedTone = tone != null && tone !in setOf(
                                SurfaceTone.Canvas,
                                SurfaceTone.Surface1,
                                SurfaceTone.Surface2,
                                SurfaceTone.Elevated,
                                SurfaceTone.Neutral,
                            )
                            if (isTintedTone || "blok-badge" in node.classes) {
                                ApcaContrastTier.UiControlOrHeading
                            } else {
                                ApcaContrastTier.BodyText
                            }
                        }
                        else -> ApcaContrastTier.NonText
                    }
                }
            }

            fun checkSurfaceContrast(
                nodeId: String,
                surface: SurfaceContext?,
                tier: ApcaContrastTier = ApcaContrastTier.NonText,
            ) {
                if (surface == null) return
                val lc = surface.contrastLc()
                val requiredLc = tier.minAbsLc
                if (abs(lc) < requiredLc) {
                    val roundedLc = (lc * 10.0).roundToInt() / 10.0
                    violations.add(
                        AuditViolation(
                            ruleId = "primitive.contrast",
                            nodeId = nodeId,
                            message = "SurfaceContext APCA contrast Lc=$roundedLc on tone ${surface.tone} is below minimum |Lc| $requiredLc for tier ${tier.name}.",
                            severity = AuditSeverity.Error,
                        ),
                    )
                }
            }

            fun auditRawNode(
                node: SemanticNode,
                activeContract: BlokContract?,
                mountedByRootId: Map<NodeId, MountedContractScope>,
                activeGroups: Set<String> = emptySet(),
                insideStatusOrHidden: Boolean = false,
            ) {
                val matchedScope = mountedByRootId[node.id]
                val effectiveContract = matchedScope?.contract ?: activeContract
                val effectiveMounted = if (matchedScope != null) {
                    indexMountedScopes(matchedScope.nestedScopes)
                } else {
                    mountedByRootId
                }

                when (node) {
                    is DocumentRootNode -> {
                        val docContract = node.contract ?: effectiveContract
                        val docMounted = if (node.mountedContractScopes.isNotEmpty()) {
                            indexMountedScopes(node.mountedContractScopes)
                        } else {
                            effectiveMounted
                        }
                        node.children.forEach {
                            auditRawNode(it, docContract, docMounted, activeGroups, insideStatusOrHidden)
                        }
                    }
                    is ConditionalNode -> {
                        if (node.condition.value) {
                            node.content.forEach {
                                auditRawNode(it, effectiveContract, effectiveMounted, activeGroups, insideStatusOrHidden)
                            }
                        }
                    }
                    is KeyedListNode<*> -> {
                        auditNodeMotion(node.id.value, node.modifier, activeGroups, insideStatusOrHidden)
                        val listGroups = node.modifier.groupName?.let { activeGroups + it } ?: activeGroups
                        @Suppress("UNCHECKED_CAST")
                        val typed = node as KeyedListNode<Any?>
                        for (item in typed.items.value) {
                            val key = typed.keyOf(item)
                            val itemAudit = typed.itemContractAudit?.invoke(key, dev.blok.chronicle.constSignal(item))
                            if (itemAudit != null) {
                                auditContractBindings(
                                    contract = itemAudit.itemContract,
                                    boundHandles = itemAudit.boundHandles,
                                    scopeLabel = "${root.projectionId.value}:${node.id.value}[$key]",
                                )
                                auditMountedScopesRecursive(itemAudit.mountedScopes, root.projectionId.value)
                                auditRawNode(
                                    node = itemAudit.rootNode,
                                    activeContract = itemAudit.itemContract,
                                    mountedByRootId = indexMountedScopes(itemAudit.mountedScopes),
                                    activeGroups = listGroups,
                                    insideStatusOrHidden = insideStatusOrHidden,
                                )
                            } else {
                                auditRawNode(
                                    node = typed.renderItem(key, dev.blok.chronicle.constSignal(item)),
                                    activeContract = effectiveContract,
                                    mountedByRootId = effectiveMounted,
                                    activeGroups = listGroups,
                                    insideStatusOrHidden = insideStatusOrHidden,
                                )
                            }
                        }
                    }
                    is SemanticIslandNode<*> -> {
                        val islandRole = node.manifest.role.trim().lowercase()
                        if (islandRole == "navigation") {
                            navLandmarks.add(
                                node.id.value to node.manifest.accessibleName.value.trim().takeIf { it.isNotBlank() },
                            )
                        }
                        val nextStatusOrHidden = insideStatusOrHidden || islandRole == "status" || islandRole == "progressbar"
                        val effectiveIslandMod = node.dynamicModifier?.value?.let { dyn ->
                            if (node.modifier.isEmpty) dyn else node.modifier then dyn
                        } ?: node.modifier
                        auditNodeMotion(node.id.value, effectiveIslandMod, activeGroups, nextStatusOrHidden)
                        val nextGroups = effectiveIslandMod.groupName?.let { activeGroups + it } ?: activeGroups
                        node.children.forEach {
                            auditRawNode(it, effectiveContract, effectiveMounted, nextGroups, nextStatusOrHidden)
                        }
                    }
                    is PrimitiveElementNode -> {
                        val lowerTag = node.tag.lowercase()
                        val effectiveRole = node.role?.trim()?.lowercase()
                            ?: node.dynamicAttrs["role"]?.value?.trim()?.lowercase()
                            ?: node.staticAttrs["role"]?.trim()?.lowercase()
                            ?: inferPrimitiveRole(node)
                        if (effectiveRole == "navigation") {
                            navLandmarks.add(node.id.value to resolveExplicitLandmarkLabel(node))
                        }
                        val ariaBusy = (node.dynamicAttrs["aria-busy"]?.value ?: node.staticAttrs["aria-busy"])
                            ?.equals("true", ignoreCase = true) == true
                        val ariaHidden = (node.dynamicAttrs["aria-hidden"]?.value ?: node.staticAttrs["aria-hidden"])
                            ?.equals("true", ignoreCase = true) == true
                        val nextStatusOrHidden = insideStatusOrHidden ||
                            ariaBusy ||
                            ariaHidden ||
                            effectiveRole == "status" ||
                            effectiveRole == "progressbar"
                        val effectiveMod = node.dynamicModifier?.value?.let { dyn ->
                            if (node.modifier.isEmpty) dyn else node.modifier then dyn
                        } ?: node.modifier
                        auditNodeMotion(node.id.value, effectiveMod, activeGroups, nextStatusOrHidden)
                        val nextGroups = effectiveMod.groupName?.let { activeGroups + it } ?: activeGroups
                        val isPureDisclosureChrome = lowerTag in setOf("details", "summary") &&
                            node.onClick == null && node.onInput == null && node.onChange == null && node.onClose == null
                        val isNonMutatingExternalLink = lowerTag == "a" &&
                            node.staticAttrs["data-blok-external"] == "true" &&
                            node.onClick == null && node.onInput == null && node.onChange == null && node.onClose == null
                        val primitiveInteractive = isPrimitiveInteractive(node)
                        if (primitiveInteractive) {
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
                        if (effectiveContract != null && !isPureDisclosureChrome && !isNonMutatingExternalLink && (primitiveInteractive || node.onClose != null)) {
                            val boundId = node.boundHandleId
                            if (boundId == null) {
                                violations.add(
                                    AuditViolation(
                                        ruleId = "contract.unregistered-interactive",
                                        nodeId = node.id.value,
                                        message = "Interactive primitive <${node.tag}> '${node.id.value}' must bind a registered ContractHandle on the active BlokContract.",
                                        severity = AuditSeverity.Error,
                                    ),
                                )
                            } else if (boundId !in effectiveContract.handles) {
                                violations.add(
                                    AuditViolation(
                                        ruleId = "contract.unregistered-interactive",
                                        nodeId = node.id.value,
                                        message = "Interactive primitive <${node.tag}> '${node.id.value}' references handle '${boundId.value}' which is not registered on the active BlokContract.",
                                        severity = AuditSeverity.Error,
                                    ),
                                )
                            }
                            for (secondaryId in node.secondaryBoundHandleIds) {
                                if (secondaryId !in effectiveContract.handles) {
                                    violations.add(
                                        AuditViolation(
                                            ruleId = "contract.unregistered-interactive",
                                            nodeId = node.id.value,
                                            message = "Interactive primitive <${node.tag}> '${node.id.value}' references secondary handle '${secondaryId.value}' which is not registered on the active BlokContract.",
                                            severity = AuditSeverity.Error,
                                        ),
                                    )
                                }
                            }
                        }
                        if (lowerTag == "picture") {
                            val hasFallbackImg = node.children.any {
                                it is PrimitiveElementNode && it.tag.equals("img", ignoreCase = true)
                            }
                            if (!hasFallbackImg) {
                                violations.add(
                                    AuditViolation(
                                        ruleId = "primitive.img-alt",
                                        nodeId = node.id.value,
                                        message = "Primitive <picture> '${node.id.value}' must contain a fallback <img> child with valid alt text.",
                                        severity = AuditSeverity.Error,
                                    ),
                                )
                            }
                        }
                        if (lowerTag == "img") {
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
                        val effectiveSurface = node.dynamicSurfaceContext?.value ?: node.surfaceContext
                        checkSurfaceContrast(node.id.value, effectiveSurface, resolveContrastTier(node))
                        node.children.forEach {
                            auditRawNode(it, effectiveContract, effectiveMounted, nextGroups, nextStatusOrHidden)
                        }
                    }
                    is SvgNode -> {
                        val effectiveSvgMod = node.dynamicModifier?.value?.let { dyn ->
                            if (node.modifier.isEmpty) dyn else node.modifier then dyn
                        } ?: node.modifier
                        auditNodeMotion(node.id.value, effectiveSvgMod, activeGroups, insideStatusOrHidden)
                        val nextGroups = effectiveSvgMod.groupName?.let { activeGroups + it } ?: activeGroups
                        checkSurfaceContrast(node.id.value, node.surfaceContext, ApcaContrastTier.NonText)
                        node.children.forEach {
                            auditRawNode(it, effectiveContract, effectiveMounted, nextGroups, insideStatusOrHidden)
                        }
                    }
                    is RawHtmlNode -> {
                        val effectiveRawMod = node.dynamicModifier?.value?.let { dyn ->
                            if (node.modifier.isEmpty) dyn else node.modifier then dyn
                        } ?: node.modifier
                        auditNodeMotion(node.id.value, effectiveRawMod, activeGroups, insideStatusOrHidden)
                        val nextGroups = effectiveRawMod.groupName?.let { activeGroups + it } ?: activeGroups
                        if (effectiveContract != null) {
                            for (binding in node.bindings) {
                                val interactiveBinding: Pair<String, HandleId?>? = when (binding) {
                                    is RawHtmlBinding.ActionBinding -> "ActionBinding" to binding.handleId
                                    is RawHtmlBinding.InputBinding -> "InputBinding" to binding.handleId
                                    is RawHtmlBinding.ChoiceBinding<*> -> "ChoiceBinding" to binding.handleId
                                    else -> null
                                }
                                if (interactiveBinding != null) {
                                    val (kind, handleId) = interactiveBinding
                                    if (handleId == null) {
                                        violations.add(
                                            AuditViolation(
                                                ruleId = "contract.unregistered-interactive",
                                                nodeId = "${node.id.value}#${binding.slotKey}",
                                                message = "Interactive $kind on slot '${binding.slotKey}' inside RawHtmlNode '${node.id.value}' must bind a registered ContractHandle.",
                                                severity = AuditSeverity.Error,
                                            ),
                                        )
                                    } else if (handleId !in effectiveContract.handles) {
                                        violations.add(
                                            AuditViolation(
                                                ruleId = "contract.unregistered-interactive",
                                                nodeId = "${node.id.value}#${binding.slotKey}",
                                                message = "Interactive $kind on slot '${binding.slotKey}' inside RawHtmlNode '${node.id.value}' references unregistered handle '${handleId.value}'.",
                                                severity = AuditSeverity.Error,
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                        checkSurfaceContrast(node.id.value, node.surfaceContext, ApcaContrastTier.NonText)
                        node.children.forEach {
                            auditRawNode(it, effectiveContract, effectiveMounted, nextGroups, insideStatusOrHidden)
                        }
                    }
                }
            }

            auditRawNode(
                node = root,
                activeContract = root.contract,
                mountedByRootId = indexMountedScopes(root.mountedContractScopes),
            )

            if (navLandmarks.size > 1) {
                val seenNavLabels = linkedMapOf<String, String>()
                for ((navId, explicitLabel) in navLandmarks) {
                    if (explicitLabel.isNullOrBlank()) {
                        violations.add(
                            AuditViolation(
                                ruleId = "a11y.nav-distinct-labels",
                                nodeId = navId,
                                message = "Multiple <nav> landmarks exist (${navLandmarks.size}); navigation landmark '$navId' must declare a non-blank aria-label or aria-labelledby.",
                                severity = AuditSeverity.Error,
                            ),
                        )
                    } else {
                        val normalized = explicitLabel.lowercase()
                        val existingId = seenNavLabels[normalized]
                        if (existingId != null && existingId != navId) {
                            violations.add(
                                AuditViolation(
                                    ruleId = "a11y.nav-distinct-labels",
                                    nodeId = navId,
                                    message = "Navigation landmark '$navId' shares duplicate label '$explicitLabel' with '$existingId'; when multiple <nav> landmarks exist, each must have a distinct aria-label or aria-labelledby.",
                                    severity = AuditSeverity.Error,
                                ),
                            )
                        } else {
                            seenNavLabels[normalized] = navId
                        }
                    }
                }
            }
        }

        root.contract?.let { contract ->
            auditContractBindings(contract, root.boundHandles, root.projectionId.value)
        }
        auditMountedScopesRecursive(root.mountedContractScopes, root.projectionId.value)

        return SemanticAuditReport(
            passed = violations.none { it.severity == AuditSeverity.Error },
            totalNodes = totalNodes,
            interactiveNodes = interactiveNodes,
            violations = violations,
            contrastChecks = contrastChecks,
        )
    }

    /**
     * Audits every projection declared on [instance.definition] at [instance]'s current [Chronicle]
     * state without switching [BlokInstance.activeProjectionId].
     *
     * @param instance Live [BlokInstance] whose projections should all be verified.
     * @return Insertion-ordered map from each [ProjectionId] to its [AuditReport].
     */
    fun auditAllProjections(instance: BlokInstance<*, *, *>): Map<ProjectionId, AuditReport> {
        val results = linkedMapOf<ProjectionId, AuditReport>()
        for (projectionId in instance.availableProjections) {
            val doc = instance.buildDocument(projectionId)
            results[projectionId] = audit(doc, instance.chronicle, instance.definition.theme)
        }
        return results
    }
}
