package dev.blok.style

import dev.blok.BlokInternal
import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.constSignal
import dev.blok.topology.ConditionalNode
import dev.blok.topology.DocumentRootNode
import dev.blok.topology.KeyedListNode
import dev.blok.topology.PrimitiveElementNode
import dev.blok.topology.RawHtmlNode
import dev.blok.topology.SemanticIslandNode
import dev.blok.topology.SemanticNode
import dev.blok.topology.SvgNode
import kotlinx.serialization.json.Json
import kotlin.math.max

/**
 * Internal scoped stylesheet compiler transforming [StyleModifier] motion, interactive state,
 * `@media`, and `@container` declarations into deterministic `@layer blok.motion` and
 * `@layer blok.responsive` CSS keyed by `data-blok-s="b_<hash>"`.
 */
@OptIn(BlokInternal::class)
@BlokInternal
object ScopedStyleCollector {

    private val canonicalJson = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    private const val FNV_OFFSET_BASIS: ULong = 0xcbf29ce484222325UL
    private const val FNV_PRIME: ULong = 0x100000001b3UL

    /**
     * Computes a deterministic, platform-independent 64-bit FNV-1a lowercase hex hash for
     * [modifier] over its canonical JSON representation (identical across JVM, JS, and WasmJS).
     *
     * Never uses `Any.hashCode()`.
     *
     * @param modifier [StyleModifier] to hash.
     * @return 16-character lowercase hexadecimal string.
     */
    fun styleScopeHash(modifier: StyleModifier): String {
        val encoded = canonicalJson.encodeToString(StyleModifier.serializer(), modifier)
        val bytes = encoded.encodeToByteArray()
        var hash = FNV_OFFSET_BASIS
        for (b in bytes) {
            hash = hash xor (b.toUByte().toULong())
            hash *= FNV_PRIME
        }
        return hash.toString(16).padStart(16, '0')
    }

    /**
     * Compiles all scoped `@keyframes`, `@layer blok.motion`, and `@layer blok.responsive` rules
     * required for a single [modifier] against [theme].
     *
     * Returns an empty string when [StyleModifier.hasScopedRules] is `false`.
     *
     * @param modifier Target [StyleModifier].
     * @param theme Active [ThemeSpec] providing motion timings and [BreakpointSpec] thresholds.
     * @return Standalone CSS stylesheet fragment, or `""` when no scoped rules are needed.
     */
    fun compileModifier(modifier: StyleModifier, theme: ThemeSpec): String {
        if (!modifier.hasScopedRules) return ""
        val keyframeBlocks = linkedMapOf<String, String>()
        val motionRules = StringBuilder()
        val responsiveRules = StringBuilder()
        appendModifierRules(
            modifier = modifier,
            theme = theme,
            keyframeBlocks = keyframeBlocks,
            motionRules = motionRules,
            responsiveRules = responsiveRules,
        )
        return assembleStylesheet(keyframeBlocks.values, motionRules.toString(), responsiveRules.toString())
    }

    /**
     * Walks the entire [SemanticNode] subtree rooted at [root]—including **both** active and
     * inactive [ConditionalNode.content] branches, [PrimitiveElementNode], [SvgNode],
     * [RawHtmlNode], [SemanticIslandNode], and current [KeyedListNode] items—and synthesizes
     * a deduplicated CSS stylesheet covering every scoped modifier encountered.
     *
     * @param root Root [SemanticNode] (typically [DocumentRootNode]).
     * @param theme Active [ThemeSpec] providing motion timings and [BreakpointSpec] thresholds.
     * @param chronicle Optional [Chronicle] used to read current [KeyedListNode.items] inside
     *   [Chronicle.readNow]; falls back to `currentUntracked()` when `null`.
     * @return Deduplicated CSS string containing `@keyframes`, `@layer blok.motion`, and `@layer blok.responsive`.
     */
    fun collectForTree(
        root: SemanticNode,
        theme: ThemeSpec,
        chronicle: Chronicle? = null,
    ): String {
        val seenHashes = linkedSetOf<String>()
        val modifiers = mutableListOf<StyleModifier>()

        fun collectFromModifier(modifier: StyleModifier) {
            if (!modifier.hasScopedRules) return
            val hash = styleScopeHash(modifier)
            if (seenHashes.add(hash)) {
                modifiers.add(modifier)
            }
        }

        fun visit(node: SemanticNode) {
            when (node) {
                is DocumentRootNode -> node.children.forEach(::visit)
                is ConditionalNode -> {
                    // Always walk BOTH active and inactive branches so styles exist prior to toggle
                    node.content.forEach(::visit)
                }
                is KeyedListNode<*> -> {
                    @Suppress("UNCHECKED_CAST")
                    val typed = node as KeyedListNode<Any?>
                    val items = if (chronicle != null) {
                        chronicle.readNow { typed.items.value }
                    } else {
                        typed.items.currentUntracked()
                    }
                    for (item in items) {
                        val key = typed.keyOf(item)
                        val itemNode = typed.renderItem(key, constSignal(item))
                        visit(itemNode)
                    }
                }
                is PrimitiveElementNode -> {
                    collectFromModifier(node.modifier)
                    node.children.forEach(::visit)
                }
                is SvgNode -> {
                    collectFromModifier(node.modifier)
                    node.children.forEach(::visit)
                }
                is RawHtmlNode -> {
                    collectFromModifier(node.modifier)
                    node.children.forEach(::visit)
                }
                is SemanticIslandNode<*> -> {
                    collectFromModifier(node.modifier)
                    node.children.forEach(::visit)
                }
            }
        }

        visit(root)
        if (modifiers.isEmpty()) return ""

        val keyframeBlocks = linkedMapOf<String, String>()
        val motionRules = StringBuilder()
        val responsiveRules = StringBuilder()
        for (mod in modifiers) {
            appendModifierRules(
                modifier = mod,
                theme = theme,
                keyframeBlocks = keyframeBlocks,
                motionRules = motionRules,
                responsiveRules = responsiveRules,
            )
        }
        return assembleStylesheet(keyframeBlocks.values, motionRules.toString(), responsiveRules.toString())
    }

    /**
     * Collects deduplicated scoped CSS rules for [node] and its subtree, used by browser mounts
     * (`SurgicalDomMount`) when dynamically mounting new list items or subtrees.
     *
     * @param node Subtree root [SemanticNode].
     * @param theme Active [ThemeSpec].
     * @return Deduplicated CSS string for [node] and its descendants.
     */
    fun collectForNode(node: SemanticNode, theme: ThemeSpec): String =
        collectForTree(node, theme, chronicle = null)

    private fun assembleStylesheet(
        keyframes: Collection<String>,
        motionCss: String,
        responsiveCss: String,
    ): String {
        val sb = StringBuilder()
        for (kf in keyframes) {
            sb.appendLine(kf)
        }
        if (motionCss.isNotBlank()) {
            sb.appendLine("@layer blok.motion {")
            sb.append(motionCss)
            sb.appendLine("}")
        }
        if (responsiveCss.isNotBlank()) {
            sb.appendLine("@layer blok.responsive {")
            sb.append(responsiveCss)
            sb.appendLine("}")
        }
        return sb.toString().trimEnd()
    }

    private fun appendModifierRules(
        modifier: StyleModifier,
        theme: ThemeSpec,
        keyframeBlocks: MutableMap<String, String>,
        motionRules: StringBuilder,
        responsiveRules: StringBuilder,
    ) {
        val selector = "[data-blok-s=\"b_${styleScopeHash(modifier)}\"]"

        modifier.transition?.let { tr ->
            appendTransitionRule(selector, tr, theme.motion, motionRules)
        }

        modifier.animation?.let { anim ->
            if (anim is AnimationSpec.Custom && anim.keyframe.name !in keyframeBlocks) {
                keyframeBlocks[anim.keyframe.name] = compileKeyframe(anim.keyframe)
            }
            if (!anim.isUncustomizedPreset()) {
                appendAnimationRule(selector, anim, theme.motion, motionRules)
            }
        }

        modifier.scrollMotion?.let { scroll ->
            appendScrollMotionRule(selector, scroll, motionRules)
        }

        for (stateRule in modifier.stateRules) {
            appendStateRule(selector, stateRule, motionRules)
        }

        for (mediaRule in modifier.mediaRules) {
            appendMediaRule(selector, mediaRule, theme.breakpoints, responsiveRules)
        }

        for (containerRule in modifier.containerRules) {
            appendContainerRule(selector, containerRule, responsiveRules)
        }
    }

    private fun appendTransitionRule(
        selector: String,
        tr: TransitionSpec,
        motion: MotionSpec,
        out: StringBuilder,
    ) {
        val allProps = tr.properties.flatMap { it.cssProperties }.distinct()
        val delayDecl = if (tr.delay != DurationToken.Instant) "    transition-delay: ${tr.delay.cssValue};\n" else ""

        out.appendLine("  @media (prefers-reduced-motion: no-preference) {")
        out.appendLine("    $selector {")
        out.appendLine("      transition-property: ${allProps.joinToString(", ")};")
        out.appendLine("      transition-duration: ${tr.duration.cssValue};")
        out.appendLine("      transition-timing-function: ${tr.easing.cssValue};")
        if (delayDecl.isNotEmpty()) out.append("  $delayDecl")
        out.appendLine("    }")
        out.appendLine("  }")

        out.appendLine("  @media (prefers-reduced-motion: reduce) {")
        out.appendLine("    $selector {")
        when (tr.reducedMotion) {
            ReducedMotionPolicy.Disable -> {
                out.appendLine("      transition-property: none;")
                out.appendLine("      transition-duration: 0ms;")
            }
            ReducedMotionPolicy.FadeOnly -> {
                val hasOpacity = "opacity" in allProps
                if (hasOpacity) {
                    out.appendLine("      transition-property: opacity;")
                    out.appendLine("      transition-duration: ${tr.duration.resolveMs(motion)}ms;")
                    out.appendLine("      transition-timing-function: ${tr.easing.cssValue};")
                } else {
                    out.appendLine("      transition-property: none;")
                    out.appendLine("      transition-duration: 0ms;")
                }
            }
            ReducedMotionPolicy.PreserveNonSpatial -> {
                val nonSpatialProps = tr.properties
                    .filter { !it.isSpatial }
                    .flatMap { it.cssProperties }
                    .ifEmpty {
                        allProps.filterNot { it in SPATIAL_CSS_PROPERTIES }
                    }
                    .distinct()
                if (nonSpatialProps.isEmpty()) {
                    out.appendLine("      transition-property: none;")
                    out.appendLine("      transition-duration: 0ms;")
                } else {
                    out.appendLine("      transition-property: ${nonSpatialProps.joinToString(", ")};")
                    out.appendLine("      transition-duration: ${tr.duration.resolveMs(motion)}ms;")
                    out.appendLine("      transition-timing-function: ${tr.easing.cssValue};")
                }
            }
            ReducedMotionPolicy.SlowDown -> {
                val slowedMs = max(tr.duration.resolveMs(motion) * 2, motion.slowMs)
                out.appendLine("      transition-property: ${allProps.joinToString(", ")};")
                out.appendLine("      transition-duration: ${slowedMs}ms;")
                out.appendLine("      transition-timing-function: ${tr.easing.cssValue};")
            }
        }
        out.appendLine("    }")
        out.appendLine("  }")
    }

    private fun appendAnimationRule(
        selector: String,
        anim: AnimationSpec,
        motion: MotionSpec,
        out: StringBuilder,
    ) {
        val kfName = when (anim) {
            is AnimationSpec.Preset -> "blok-${anim.preset.kebabName}"
            is AnimationSpec.Custom -> anim.keyframe.name
        }
        val isSpatial = when (anim) {
            is AnimationSpec.Preset -> anim.preset.isSpatial
            is AnimationSpec.Custom -> anim.keyframe.frames.any { it.isSpatial }
        }

        out.appendLine("  @media (prefers-reduced-motion: no-preference) {")
        out.appendLine("    $selector {")
        out.appendLine("      animation-name: $kfName;")
        out.appendLine("      animation-duration: ${anim.duration.cssValue};")
        out.appendLine("      animation-timing-function: ${anim.easing.cssValue};")
        if (anim.delay != DurationToken.Instant) {
            out.appendLine("      animation-delay: ${anim.delay.cssValue};")
        }
        out.appendLine("      animation-iteration-count: ${anim.iterations.cssValue};")
        out.appendLine("      animation-direction: ${anim.direction.cssValue};")
        out.appendLine("      animation-fill-mode: ${anim.fillMode.cssValue};")
        out.appendLine("    }")
        out.appendLine("  }")

        out.appendLine("  @media (prefers-reduced-motion: reduce) {")
        out.appendLine("    $selector {")
        when (anim.reducedMotion) {
            ReducedMotionPolicy.Disable -> {
                out.appendLine("      animation: none;")
            }
            ReducedMotionPolicy.FadeOnly -> {
                if (anim.iterations == IterationCount.Infinite) {
                    out.appendLine("      animation: none;")
                } else {
                    out.appendLine("      animation-name: blok-fade-in;")
                    out.appendLine("      animation-duration: ${anim.duration.resolveMs(motion)}ms;")
                    out.appendLine("      animation-timing-function: ${motion.easingStandard};")
                    out.appendLine("      animation-iteration-count: ${anim.iterations.cssValue};")
                    out.appendLine("      animation-fill-mode: ${anim.fillMode.cssValue};")
                }
            }
            ReducedMotionPolicy.PreserveNonSpatial -> {
                if (isSpatial) {
                    out.appendLine("      animation: none;")
                } else {
                    out.appendLine("      animation-name: $kfName;")
                    out.appendLine("      animation-duration: ${anim.duration.resolveMs(motion)}ms;")
                    out.appendLine("      animation-timing-function: ${anim.easing.cssValue};")
                    out.appendLine("      animation-iteration-count: ${anim.iterations.cssValue};")
                    out.appendLine("      animation-direction: ${anim.direction.cssValue};")
                    out.appendLine("      animation-fill-mode: ${anim.fillMode.cssValue};")
                }
            }
            ReducedMotionPolicy.SlowDown -> {
                val slowedMs = max(anim.duration.resolveMs(motion) * 2, motion.slowMs)
                out.appendLine("      animation-name: $kfName;")
                out.appendLine("      animation-duration: ${slowedMs}ms;")
                out.appendLine("      animation-timing-function: ${anim.easing.cssValue};")
                out.appendLine("      animation-iteration-count: ${anim.iterations.cssValue};")
                out.appendLine("      animation-direction: ${anim.direction.cssValue};")
                out.appendLine("      animation-fill-mode: ${anim.fillMode.cssValue};")
            }
        }
        out.appendLine("    }")
        out.appendLine("  }")
    }

    private fun appendScrollMotionRule(
        selector: String,
        scroll: ScrollMotionSpec,
        out: StringBuilder,
    ) {
        out.appendLine("  @media (prefers-reduced-motion: no-preference) {")
        out.appendLine("    @supports (animation-timeline: view()) {")
        out.appendLine("      $selector {")
        out.appendLine("        animation-name: blok-scroll-${scroll.preset.kebabName};")
        out.appendLine("        animation-fill-mode: both;")
        out.appendLine("        animation-timeline: ${scroll.timeline.cssValue};")
        if (scroll.timeline is ScrollTimelineSpec.View) {
            out.appendLine("        animation-range: ${scroll.range.cssValue};")
        }
        out.appendLine("      }")
        out.appendLine("    }")
        out.appendLine("  }")
    }

    private fun appendStateRule(
        selector: String,
        rule: StateStyleRule,
        out: StringBuilder,
    ) {
        val targetSelector = when (val state = rule.state) {
            InteractiveState.Hover -> "$selector:hover:not(:disabled):not([aria-disabled=\"true\"])"
            InteractiveState.FocusVisible -> "$selector:focus-visible"
            InteractiveState.Active -> "$selector:active:not(:disabled):not([aria-disabled=\"true\"])"
            InteractiveState.FocusWithin -> "$selector:focus-within"
            is InteractiveState.GroupHover -> "[data-blok-group=\"${state.groupName}\"]:hover :is($selector)"
            is InteractiveState.GroupFocusWithin -> "[data-blok-group=\"${state.groupName}\"]:focus-within :is($selector)"
        }
        val (nonSpatial, spatial) = compileOverrideDeclarations(rule.override, important = false)
        if (nonSpatial.isNotEmpty()) {
            out.appendLine("  $targetSelector {")
            for (decl in nonSpatial) {
                out.appendLine("    $decl")
            }
            out.appendLine("  }")
        }
        if (spatial.isNotEmpty()) {
            out.appendLine("  @media (prefers-reduced-motion: no-preference) {")
            out.appendLine("    $targetSelector {")
            for (decl in spatial) {
                out.appendLine("      $decl")
            }
            out.appendLine("    }")
            out.appendLine("  }")
        }
    }

    private fun appendMediaRule(
        selector: String,
        rule: MediaStyleRule,
        breakpoints: BreakpointSpec,
        out: StringBuilder,
    ) {
        val (nonSpatial, spatial) = compileOverrideDeclarations(rule.override, important = true)
        val allDecls = nonSpatial + spatial
        if (allDecls.isEmpty()) return
        out.appendLine("  @media ${rule.query.toCss(breakpoints)} {")
        out.appendLine("    $selector {")
        for (decl in allDecls) {
            out.appendLine("      $decl")
        }
        out.appendLine("    }")
        out.appendLine("  }")
    }

    private fun appendContainerRule(
        selector: String,
        rule: ContainerStyleRule,
        out: StringBuilder,
    ) {
        val (nonSpatial, spatial) = compileOverrideDeclarations(rule.override, important = true)
        val allDecls = nonSpatial + spatial
        if (allDecls.isEmpty()) return
        val namePrefix = rule.containerName?.let { "$it " } ?: ""
        out.appendLine("  @container $namePrefix${rule.query.toCss()} {")
        out.appendLine("    $selector {")
        for (decl in allDecls) {
            out.appendLine("      $decl")
        }
        out.appendLine("    }")
        out.appendLine("  }")
    }

    private fun compileOverrideDeclarations(
        override: StyleOverride,
        important: Boolean,
    ): Pair<List<String>, List<String>> {
        val imp = if (important) " !important" else ""
        val nonSpatial = mutableListOf<String>()
        val spatial = mutableListOf<String>()

        override.padding?.let { pad ->
            nonSpatial.add("--blok-pad: ${pad.cssVar}$imp;")
            nonSpatial.add("padding-block: ${pad.cssVar}$imp;")
            nonSpatial.add("padding-inline: ${pad.cssVar}$imp;")
        }
        override.gap?.let { g ->
            nonSpatial.add("--blok-gap: ${g.cssVar}$imp;")
            nonSpatial.add("gap: ${g.cssVar}$imp;")
        }
        override.elevation?.let { elev ->
            nonSpatial.add("--blok-elev-bg: ${elev.cssVar}$imp;")
            nonSpatial.add("background: ${elev.cssVar}$imp;")
        }
        override.colSpan?.let { span ->
            nonSpatial.add("--blok-col-span: $span$imp;")
            nonSpatial.add("grid-column: span $span$imp;")
        }
        override.density?.let { dens ->
            nonSpatial.add("--blok-target-min: ${dens.minTargetPx}px$imp;")
        }
        override.visible?.let { vis ->
            if (!vis) {
                nonSpatial.add("display: none$imp;")
            } else {
                nonSpatial.add("display: revert$imp;")
            }
        }
        override.flexDirection?.let { fd ->
            nonSpatial.add("flex-direction: ${fd.cssValue}$imp;")
        }
        override.flexAlign?.let { fa ->
            nonSpatial.add("align-items: ${fa.cssValue}$imp;")
        }
        override.flexJustify?.let { fj ->
            nonSpatial.add("justify-content: ${fj.cssValue}$imp;")
        }
        override.flexWrap?.let { fw ->
            nonSpatial.add("flex-wrap: ${if (fw) "wrap" else "nowrap"}$imp;")
        }
        override.gridColumns?.let { cols ->
            nonSpatial.add("grid-template-columns: ${cols.joinToString(" ") { it.cssValue }}$imp;")
        }
        override.order?.let { ord ->
            nonSpatial.add("order: $ord$imp;")
        }
        override.maxInlineRem?.let { maxRem ->
            nonSpatial.add("max-inline-size: ${formatMotionNumber(maxRem)}rem$imp;")
        }
        override.textAlign?.let { ta ->
            nonSpatial.add("text-align: ${ta.cssValue}$imp;")
        }
        override.opacity?.let { op ->
            nonSpatial.add("opacity: ${formatMotionNumber(op)}$imp;")
        }
        override.shadow?.let { sh ->
            nonSpatial.add("box-shadow: ${sh.cssValue}$imp;")
        }
        override.radius?.let { rad ->
            nonSpatial.add("border-radius: ${rad.cssValue}$imp;")
        }
        override.surfaceTone?.let { tone ->
            val tokens = tone.cssTokens()
            nonSpatial.add("--blok-surface-bg: ${tokens.bg}$imp;")
            nonSpatial.add("--blok-surface-fg: ${tokens.fg}$imp;")
            nonSpatial.add("--blok-surface-fg-secondary: ${tokens.fgSecondary}$imp;")
            nonSpatial.add("--blok-surface-accent: ${tokens.accent}$imp;")
            nonSpatial.add("background-color: ${tokens.bg}$imp;")
            nonSpatial.add("color: ${tokens.fg}$imp;")
            nonSpatial.add("border-color: ${tokens.border}$imp;")
        }

        if (override.translateInline != null || override.translateBlock != null) {
            val inlineVal = override.translateInline?.cssValue ?: "0"
            val blockVal = override.translateBlock?.cssValue ?: "0"
            spatial.add("translate: $inlineVal $blockVal$imp;")
        }
        override.scale?.let { s ->
            spatial.add("scale: ${formatMotionNumber(s)}$imp;")
        }
        override.rotateDeg?.let { deg ->
            spatial.add("rotate: ${formatMotionNumber(deg)}deg$imp;")
        }

        return nonSpatial to spatial
    }

    private fun compileKeyframe(spec: KeyframeSpec): String {
        val sb = StringBuilder()
        sb.appendLine("@keyframes ${spec.name} {")
        for (frame in spec.frames) {
            sb.appendLine("  ${frame.percent}% {")
            frame.opacity?.let { sb.appendLine("    opacity: ${formatMotionNumber(it)};") }
            if (frame.translateInline != null || frame.translateBlock != null) {
                val x = frame.translateInline?.cssValue ?: "0"
                val y = frame.translateBlock?.cssValue ?: "0"
                sb.appendLine("    translate: $x $y;")
            }
            frame.scale?.let { sb.appendLine("    scale: ${formatMotionNumber(it)};") }
            frame.rotateDeg?.let { sb.appendLine("    rotate: ${formatMotionNumber(it)}deg;") }
            frame.clipPath?.let { sb.appendLine("    clip-path: ${it.cssValue};") }
            frame.shadow?.let { sb.appendLine("    box-shadow: ${it.cssValue};") }
            frame.toneSurface?.let { sb.appendLine("    background-color: ${it.cssTokens().bg};") }
            sb.appendLine("  }")
        }
        sb.append("}")
        return sb.toString()
    }

    private val SPATIAL_CSS_PROPERTIES = setOf("transform", "translate", "scale", "rotate", "clip-path")
}
