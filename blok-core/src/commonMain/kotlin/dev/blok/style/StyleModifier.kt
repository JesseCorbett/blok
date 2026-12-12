package dev.blok.style

import dev.blok.BlokInternal
import kotlinx.serialization.Serializable

/**
 * Constrained design-system spacing tokens backed by synthesized CSS custom properties.
 *
 * @property cssVar Internal CSS custom property reference emitted by renderers.
 */
@Serializable
enum class SpaceToken(
    @property:BlokInternal
    val cssVar: String,
) {
    /** Zero spacing (`0`). */
    None("0"),

    /** Extra-small spacing (`--blok-space-1`). */
    Xs("var(--blok-space-1)"),

    /** Small spacing (`--blok-space-2`). */
    Sm("var(--blok-space-2)"),

    /** Medium spacing (`--blok-space-3`). */
    Md("var(--blok-space-3)"),

    /** Large spacing (`--blok-space-4`). */
    Lg("var(--blok-space-4)"),

    /** Extra-large spacing (`--blok-space-5`). */
    Xl("var(--blok-space-5)"),

    /** Double-extra-large spacing (`--blok-space-6`). */
    Xxl("var(--blok-space-6)"),
}

/**
 * Constrained surface elevation tiers mapped to OKLCH-verified theme tokens.
 */
@Serializable
enum class SurfaceElevation {
    /** Base page canvas background tier. */
    Canvas,

    /** Primary raised container surface tier. */
    Surface1,

    /** Secondary nested surface tier. */
    Surface2,

    /** Highest floating overlay/dialog surface tier. */
    Elevated;

    /**
     * Serialized `data-blok-elev` attribute value emitted by the framework renderer.
     */
    @BlokInternal
    val attrValue: String
        get() = when (this) {
            Canvas -> "canvas"
            Surface1 -> "surface-1"
            Surface2 -> "surface-2"
            Elevated -> "elevated"
        }

    /**
     * Internal CSS custom property reference backing this elevation tier.
     */
    @BlokInternal
    val cssVar: String
        get() = when (this) {
            Canvas -> "var(--blok-canvas)"
            Surface1 -> "var(--blok-surface-1)"
            Surface2 -> "var(--blok-surface-2)"
            Elevated -> "var(--blok-elevated)"
        }
}

/**
 * Closed, token-governed layout, surface, motion, interactive-state, and responsive modifier for
 * semantic containers and islands. Exposes only design-token choices—never arbitrary CSS strings,
 * raw `vw`/`vh` viewport units, or `overflow: hidden`.
 *
 * @property padding Optional inner spacing override from [SpaceToken].
 * @property gap Optional child spacing override from [SpaceToken].
 * @property elevation Optional surface elevation override from [SurfaceElevation].
 * @property colSpan Optional grid column span (`>= 1`).
 * @property density Optional minimum interactive target density override from [TargetDensity].
 * @property containerName Optional non-blank CSS container query name (`container-type: inline-size`).
 * @property transition Optional [TransitionSpec] for compositor-safe interactive property transitions.
 * @property animation Optional [AnimationSpec] for preset or custom keyframe animations.
 * @property scrollMotion Optional [ScrollMotionSpec] for scroll-driven `scroll()`/`view()` animations.
 * @property viewTransitionName Optional CSS `view-transition-name` identifier (`^[a-zA-Z][a-zA-Z0-9_-]*$`, != `"none"`).
 * @property groupName Optional ancestor group name (`data-blok-group`) targeted by [InteractiveState.GroupHover]
 *   and [InteractiveState.GroupFocusWithin].
 * @property stateRules Interactive pseudo-class / ancestor-group [StateStyleRule] overrides.
 * @property mediaRules Responsive `@media` [MediaStyleRule] overrides.
 * @property containerRules Responsive `@container` [ContainerStyleRule] overrides.
 * @property baseOverride Optional unconditional [StyleOverride] applying sizing, flex, positioning,
 *   display, borders, ring/blur, typography, custom OKLCH tones, and 2-stop gradients via scoped CSS.
 * @throws IllegalArgumentException if [colSpan] is `< 1`, [containerName] is blank, or
 *   [viewTransitionName] / [groupName] is not a valid CSS identifier.
 */
@Serializable
data class StyleModifier(
    val padding: SpaceToken? = null,
    val gap: SpaceToken? = null,
    val elevation: SurfaceElevation? = null,
    val colSpan: Int? = null,
    val density: TargetDensity? = null,
    val containerName: String? = null,
    val transition: TransitionSpec? = null,
    val animation: AnimationSpec? = null,
    val scrollMotion: ScrollMotionSpec? = null,
    val viewTransitionName: String? = null,
    val groupName: String? = null,
    val stateRules: List<StateStyleRule> = emptyList(),
    val mediaRules: List<MediaStyleRule> = emptyList(),
    val containerRules: List<ContainerStyleRule> = emptyList(),
    val baseOverride: StyleOverride = StyleOverride.Empty,
) {
    init {
        colSpan?.let { span ->
            require(span >= 1) { "StyleModifier.colSpan must be >= 1, got $span" }
        }
        containerName?.let { name ->
            require(name.isNotBlank()) { "StyleModifier.containerName must not be blank" }
        }
        viewTransitionName?.let { name ->
            requireValidCssIdent(name, "StyleModifier.viewTransitionName")
        }
        groupName?.let { name ->
            requireValidCssIdent(name, "StyleModifier.groupName")
        }
    }

    /**
     * Returns `true` when every modifier property and rule list is unset/empty, allowing renderers
     * to skip emitting redundant attributes and inline custom properties.
     */
    @OptIn(BlokInternal::class)
    @BlokInternal
    val isEmpty: Boolean
        get() = padding == null &&
            gap == null &&
            elevation == null &&
            colSpan == null &&
            density == null &&
            containerName == null &&
            transition == null &&
            animation == null &&
            scrollMotion == null &&
            viewTransitionName == null &&
            groupName == null &&
            stateRules.isEmpty() &&
            mediaRules.isEmpty() &&
            containerRules.isEmpty() &&
            baseOverride.isEmpty

    /**
     * Returns `true` when this modifier requires scoped stylesheet emission in [ScopedStyleCollector]
     * (`data-blok-s="b_<hash>"`). Uncustomized [MotionPreset] animations without other scoped rules
     * are served directly by [CssSynthesizer]'s `[data-blok-motion]` rules.
     */
    @OptIn(BlokInternal::class)
    @BlokInternal
    val hasScopedRules: Boolean
        get() = padding != null ||
            gap != null ||
            elevation != null ||
            colSpan != null ||
            density != null ||
            transition != null ||
            (animation != null && !animation.isUncustomizedPreset()) ||
            scrollMotion != null ||
            stateRules.isNotEmpty() ||
            mediaRules.isNotEmpty() ||
            containerRules.isNotEmpty() ||
            !baseOverride.isEmpty

    /**
     * Returns a copy of this modifier with [padding] set to [token].
     *
     * @param token Design-system spacing token for container padding.
     * @return Updated [StyleModifier].
     */
    fun padding(token: SpaceToken): StyleModifier = copy(padding = token)

    /**
     * Returns a copy of this modifier with [gap] set to [token].
     *
     * @param token Design-system spacing token for spacing between child elements.
     * @return Updated [StyleModifier].
     */
    fun gap(token: SpaceToken): StyleModifier = copy(gap = token)

    /**
     * Returns a copy of this modifier with [elevation] set to [level].
     *
     * @param level Semantic surface elevation tier.
     * @return Updated [StyleModifier].
     */
    fun elevation(level: SurfaceElevation): StyleModifier = copy(elevation = level)

    /**
     * Returns a copy of this modifier with [colSpan] set to [span].
     *
     * @param span Positive number of grid columns to span (`>= 1`).
     * @return Updated [StyleModifier].
     * @throws IllegalArgumentException if [span] is `< 1`.
     */
    fun colSpan(span: Int): StyleModifier = copy(colSpan = span)

    /**
     * Returns a copy of this modifier with [density] set to [target].
     *
     * @param target Interactive hit-target density preset.
     * @return Updated [StyleModifier].
     */
    fun density(target: TargetDensity): StyleModifier = copy(density = target)

    /**
     * Returns a copy of this modifier declaring a named inline-size CSS container query host.
     *
     * @param name Non-blank CSS container name.
     * @return Updated [StyleModifier].
     * @throws IllegalArgumentException if [name] is blank.
     */
    fun container(name: String): StyleModifier = copy(containerName = name)

    /**
     * Returns a copy of this modifier with [transition] configured to [spec].
     *
     * @param spec Declarative [TransitionSpec].
     * @return Updated [StyleModifier].
     */
    fun transition(spec: TransitionSpec): StyleModifier = copy(transition = spec)

    /**
     * Returns a copy of this modifier with a custom [TransitionSpec] over [properties].
     *
     * @param properties Safe [TransitionProperty] groups (defaults to [TransitionProperty.Interactive]).
     * @param duration Duration token.
     * @param easing Easing token.
     * @param delay Initial delay token.
     * @param reducedMotion Degradation policy under `prefers-reduced-motion: reduce`.
     * @return Updated [StyleModifier].
     */
    fun transition(
        vararg properties: TransitionProperty,
        duration: DurationToken = DurationToken.Normal,
        easing: EasingToken = EasingToken.Standard,
        delay: DurationToken = DurationToken.Instant,
        reducedMotion: ReducedMotionPolicy = ReducedMotionPolicy.PreserveNonSpatial,
    ): StyleModifier = copy(
        transition = TransitionSpec(
            properties = if (properties.isEmpty()) listOf(TransitionProperty.Interactive) else properties.toList(),
            duration = duration,
            easing = easing,
            delay = delay,
            reducedMotion = reducedMotion,
        ),
    )

    /**
     * Returns a copy of this modifier with [animation] configured to [spec].
     *
     * @param spec Declarative [AnimationSpec].
     * @return Updated [StyleModifier].
     */
    fun animate(spec: AnimationSpec): StyleModifier = copy(animation = spec)

    /**
     * Returns a copy of this modifier animated by built-in [MotionPreset] [preset].
     *
     * @param preset Built-in [MotionPreset].
     * @param duration Override duration token (defaults to preset's duration).
     * @param easing Override easing token (defaults to preset's easing).
     * @param delay Initial delay token.
     * @param iterations Repetition count (defaults to preset's count).
     * @param direction Playback direction.
     * @param fillMode Style retention mode.
     * @param reducedMotion Degradation policy under `prefers-reduced-motion: reduce`.
     * @param isStatusOrLoading Explicit flag marking infinite animations as status/loading indicators.
     * @return Updated [StyleModifier].
     */
    @OptIn(BlokInternal::class)
    fun animate(
        preset: MotionPreset,
        duration: DurationToken = preset.defaultDuration,
        easing: EasingToken = preset.defaultEasing,
        delay: DurationToken = DurationToken.Instant,
        iterations: IterationCount = preset.defaultIterations,
        direction: AnimationDirection = AnimationDirection.Normal,
        fillMode: AnimationFillMode = preset.defaultFillMode,
        reducedMotion: ReducedMotionPolicy = ReducedMotionPolicy.FadeOnly,
        isStatusOrLoading: Boolean = false,
    ): StyleModifier = copy(
        animation = AnimationSpec.Preset(
            preset = preset,
            duration = duration,
            easing = easing,
            delay = delay,
            iterations = iterations,
            direction = direction,
            fillMode = fillMode,
            reducedMotion = reducedMotion,
            isStatusOrLoading = isStatusOrLoading,
        ),
    )

    /**
     * Returns a copy of this modifier animated by a custom validated [KeyframeSpec].
     *
     * @param keyframe Validated [KeyframeSpec] built via [keyframes].
     * @param duration Animation duration token.
     * @param easing Animation timing function token.
     * @param delay Initial delay token.
     * @param iterations Repetition count.
     * @param direction Playback direction.
     * @param fillMode Style retention mode.
     * @param reducedMotion Degradation policy under `prefers-reduced-motion: reduce`.
     * @param isStatusOrLoading Explicit flag marking infinite animations as status/loading indicators.
     * @return Updated [StyleModifier].
     */
    fun animate(
        keyframe: KeyframeSpec,
        duration: DurationToken = DurationToken.Normal,
        easing: EasingToken = EasingToken.Standard,
        delay: DurationToken = DurationToken.Instant,
        iterations: IterationCount = IterationCount.Times(1),
        direction: AnimationDirection = AnimationDirection.Normal,
        fillMode: AnimationFillMode = AnimationFillMode.Both,
        reducedMotion: ReducedMotionPolicy = ReducedMotionPolicy.FadeOnly,
        isStatusOrLoading: Boolean = false,
    ): StyleModifier = copy(
        animation = AnimationSpec.Custom(
            keyframe = keyframe,
            duration = duration,
            easing = easing,
            delay = delay,
            iterations = iterations,
            direction = direction,
            fillMode = fillMode,
            reducedMotion = reducedMotion,
            isStatusOrLoading = isStatusOrLoading,
        ),
    )

    /**
     * Returns a copy of this modifier with [scrollMotion] configured to [spec].
     *
     * @param spec Scroll-driven [ScrollMotionSpec].
     * @return Updated [StyleModifier].
     */
    fun scrollMotion(spec: ScrollMotionSpec): StyleModifier = copy(scrollMotion = spec)

    /**
     * Returns a copy of this modifier configured with a scroll-driven reveal animation.
     *
     * @param preset Built-in [ScrollMotionPreset].
     * @param timeline Timeline source (`View()` or `Scroll()`).
     * @param range Timeline range (`Entry`, `Cover`, `Contain`, `Exit`).
     * @param reducedMotion Degradation policy under `prefers-reduced-motion: reduce`.
     * @return Updated [StyleModifier].
     */
    fun scrollReveal(
        preset: ScrollMotionPreset = ScrollMotionPreset.RevealFade,
        timeline: ScrollTimelineSpec = ScrollTimelineSpec.View(),
        range: ScrollRangeSpec = ScrollRangeSpec.Entry,
        reducedMotion: ReducedMotionPolicy = ReducedMotionPolicy.Disable,
    ): StyleModifier = copy(
        scrollMotion = ScrollMotionSpec(
            preset = preset,
            timeline = timeline,
            range = range,
            reducedMotion = reducedMotion,
        ),
    )

    /**
     * Returns a copy of this modifier declaring a CSS `view-transition-name`.
     *
     * @param name Valid non-`'none'` CSS identifier (`^[a-zA-Z][a-zA-Z0-9_-]*$`).
     * @return Updated [StyleModifier].
     * @throws IllegalArgumentException if [name] is not a valid identifier or equals `"none"`.
     */
    fun viewTransition(name: String): StyleModifier = copy(viewTransitionName = name)

    /**
     * Returns a copy of this modifier declaring an ancestor group identifier (`data-blok-group`)
     * for descendant [onGroupHover] and [onGroupFocusWithin] rules.
     *
     * @param name Valid non-`'none'` CSS identifier (`^[a-zA-Z][a-zA-Z0-9_-]*$`).
     * @return Updated [StyleModifier].
     * @throws IllegalArgumentException if [name] is not a valid identifier or equals `"none"`.
     */
    fun group(name: String): StyleModifier = copy(groupName = name)

    /**
     * Appends an interactive `:hover` [StyleOverride] rule.
     *
     * @param block Override configuration block.
     * @return Updated [StyleModifier].
     */
    fun onHover(block: StyleOverrideBuilder.() -> Unit): StyleModifier =
        addStateRule(InteractiveState.Hover, block)

    /**
     * Appends an interactive `:focus-visible` [StyleOverride] rule.
     *
     * @param block Override configuration block.
     * @return Updated [StyleModifier].
     */
    fun onFocusVisible(block: StyleOverrideBuilder.() -> Unit): StyleModifier =
        addStateRule(InteractiveState.FocusVisible, block)

    /**
     * Appends an interactive `:active` [StyleOverride] rule.
     *
     * @param block Override configuration block.
     * @return Updated [StyleModifier].
     */
    fun onActive(block: StyleOverrideBuilder.() -> Unit): StyleModifier =
        addStateRule(InteractiveState.Active, block)

    /**
     * Appends an interactive `:focus-within` [StyleOverride] rule.
     *
     * @param block Override configuration block.
     * @return Updated [StyleModifier].
     */
    fun onFocusWithin(block: StyleOverrideBuilder.() -> Unit): StyleModifier =
        addStateRule(InteractiveState.FocusWithin, block)

    /**
     * Appends a descendant group-hover [StyleOverride] rule targeting an ancestor declaring
     * `.group(groupName)`.
     *
     * @param groupName Declared ancestor group identifier.
     * @param block Override configuration block.
     * @return Updated [StyleModifier].
     */
    fun onGroupHover(groupName: String, block: StyleOverrideBuilder.() -> Unit): StyleModifier =
        addStateRule(InteractiveState.GroupHover(groupName), block)

    /**
     * Appends a descendant group-focus-within [StyleOverride] rule targeting an ancestor declaring
     * `.group(groupName)`.
     *
     * @param groupName Declared ancestor group identifier.
     * @param block Override configuration block.
     * @return Updated [StyleModifier].
     */
    fun onGroupFocusWithin(groupName: String, block: StyleOverrideBuilder.() -> Unit): StyleModifier =
        addStateRule(InteractiveState.GroupFocusWithin(groupName), block)

    /**
     * Appends a responsive `@media` [StyleOverride] rule evaluated against [query].
     *
     * @param query Typed [MediaQuery] condition.
     * @param block Override configuration block.
     * @return Updated [StyleModifier].
     */
    fun atMedia(query: MediaQuery, block: StyleOverrideBuilder.() -> Unit): StyleModifier =
        copy(mediaRules = mediaRules + MediaStyleRule(query, StyleOverrideBuilder().apply(block).build()))

    /**
     * Appends a mobile-first `@media (min-width: ...)` [StyleOverride] rule active when viewport
     * width is at least [breakpoint] (inclusive).
     *
     * @param breakpoint Minimum [Breakpoint] threshold.
     * @param block Override configuration block.
     * @return Updated [StyleModifier].
     */
    fun atBreakpoint(breakpoint: Breakpoint, block: StyleOverrideBuilder.() -> Unit): StyleModifier =
        atMedia(MediaQuery.MinWidth(breakpoint), block)

    /**
     * Appends an exclusive `@media (max-width: ...)` [StyleOverride] rule active strictly below
     * [breakpoint] (`viewportWidthRem < threshold(breakpoint)`), guaranteeing zero overlap with
     * [atBreakpoint].
     *
     * @param breakpoint Exclusive upper-bound [Breakpoint] threshold.
     * @param block Override configuration block.
     * @return Updated [StyleModifier].
     */
    fun belowBreakpoint(breakpoint: Breakpoint, block: StyleOverrideBuilder.() -> Unit): StyleModifier =
        atMedia(MediaQuery.MaxWidth(breakpoint), block)

    /**
     * Appends a responsive `@container` inline-size [StyleOverride] rule.
     *
     * @param query Typed [ContainerQuery] condition.
     * @param containerName Optional named container declared via [container].
     * @param block Override configuration block.
     * @return Updated [StyleModifier].
     */
    fun atContainer(
        query: ContainerQuery,
        containerName: String? = null,
        block: StyleOverrideBuilder.() -> Unit,
    ): StyleModifier = copy(
        containerRules = containerRules + ContainerStyleRule(
            query = query,
            containerName = containerName,
            override = StyleOverrideBuilder().apply(block).build(),
        ),
    )

    private fun addStateRule(
        state: InteractiveState,
        block: StyleOverrideBuilder.() -> Unit,
    ): StyleModifier = copy(
        stateRules = stateRules + StateStyleRule(state, StyleOverrideBuilder().apply(block).build()),
    )

    private fun withBase(transform: StyleOverride.() -> StyleOverride): StyleModifier =
        copy(baseOverride = baseOverride.transform())

    /**
     * Merges a batch of unconditional base [StyleOverride] declarations configured via [block].
     *
     * @param block Override configuration block.
     * @return Updated [StyleModifier].
     */
    fun base(block: StyleOverrideBuilder.() -> Unit): StyleModifier =
        copy(baseOverride = baseOverride.merge(StyleOverrideBuilder().apply(block).build()))

    /** Applies a named OKLCH [CustomToneSpec] registered in `ThemeSpec.customTones`. */
    fun customTone(name: String): StyleModifier = withBase { copy(customTone = name) }

    /** Sets a direct OKLCH background color override. */
    fun customBg(color: Oklch): StyleModifier = withBase { copy(customBg = color) }

    /** Sets a direct OKLCH foreground color override. */
    fun customFg(color: Oklch): StyleModifier = withBase { copy(customFg = color) }

    /** Sets a direct OKLCH border color override. */
    fun customBorderColor(color: Oklch): StyleModifier = withBase { copy(borderColor = color) }

    /** Sets a direct OKLCH border color override (alias for [customBorderColor]). */
    fun borderColor(color: Oklch): StyleModifier = withBase { copy(borderColor = color) }

    /** Sets a direct OKLCH accent color override (`accent-color` / `--blok-surface-accent`). */
    fun customAccent(color: Oklch): StyleModifier = withBase { copy(customAccent = color) }

    /** Sets a 2-stop OKLCH `linear-gradient` background image. */
    fun linearGradient(start: Oklch, end: Oklch, angleDeg: Int = 180): StyleModifier =
        withBase { copy(linearGradient = LinearGradientSpec(start = start, end = end, angleDeg = angleDeg)) }

    /** Sets logical `inline-size` (rejects raw `vw`/`vh`). */
    fun inlineSize(value: String): StyleModifier = withBase { copy(inlineSize = value) }

    /** Sets logical `min-inline-size` (rejects raw `vw`/`vh`). */
    fun minInlineSize(value: String): StyleModifier = withBase { copy(minInlineSize = value) }

    /** Sets logical `max-inline-size` (rejects raw `vw`/`vh`). */
    fun maxInlineSize(value: String): StyleModifier = withBase { copy(maxInlineSize = value) }

    /** Sets logical `block-size` (use `dvh`, never raw `vh`). */
    fun blockSize(value: String): StyleModifier = withBase { copy(blockSize = value) }

    /** Sets logical `min-block-size` (rejects raw `vw`/`vh`). */
    fun minBlockSize(value: String): StyleModifier = withBase { copy(minBlockSize = value) }

    /** Sets logical `max-block-size` (rejects raw `vw`/`vh`). */
    fun maxBlockSize(value: String): StyleModifier = withBase { copy(maxBlockSize = value) }

    /** Sets CSS `flex` shorthand (e.g., `"1 1 auto"` or `"1"`). */
    fun flex(value: String): StyleModifier = withBase { copy(flex = value) }

    /** Sets CSS `flex-grow` (`>= 0`). */
    fun flexGrow(value: Int): StyleModifier = withBase { copy(flexGrow = value) }

    /** Sets CSS `flex-shrink` (`>= 0`). */
    fun flexShrink(value: Int): StyleModifier = withBase { copy(flexShrink = value) }

    /** Sets CSS `flex-wrap` (`true` -> `wrap`, `false` -> `nowrap`). */
    fun flexWrap(wrap: Boolean = true): StyleModifier = withBase { copy(flexWrap = wrap) }

    /** Sets CSS `align-self` alignment value. */
    fun alignSelf(value: String): StyleModifier = withBase { copy(alignSelf = value) }

    /** Sets logical `margin-inline-start` (e.g., `"auto"`). */
    fun marginInlineStart(value: String): StyleModifier = withBase { copy(marginInlineStart = value) }

    /** Sets logical `margin-inline` (e.g., `"auto"` for horizontal centering). */
    fun marginInline(value: String): StyleModifier = withBase { copy(marginInline = value) }

    /** Enables or disables `overflow: clip` (never `overflow: hidden`). */
    fun overflowClip(clip: Boolean = true): StyleModifier = withBase { copy(overflowClip = clip) }

    /** Enables or disables block-axis auto scrolling (`overflow-block: auto; overscroll-behavior: contain; min-block-size: 0`). */
    fun overflowBlockAuto(auto: Boolean = true): StyleModifier = withBase { copy(overflowBlockAuto = auto) }

    /** Sets CSS `position` scheme. */
    fun position(value: CssPosition): StyleModifier = withBase { copy(position = value) }

    /** Sets logical `inset-block-start`. */
    fun insetBlockStart(value: String): StyleModifier = withBase { copy(insetBlockStart = value) }

    /** Sets logical `inset-block-end`. */
    fun insetBlockEnd(value: String): StyleModifier = withBase { copy(insetBlockEnd = value) }

    /** Sets logical `inset-inline-start`. */
    fun insetInlineStart(value: String): StyleModifier = withBase { copy(insetInlineStart = value) }

    /** Sets logical `inset-inline-end`. */
    fun insetInlineEnd(value: String): StyleModifier = withBase { copy(insetInlineEnd = value) }

    /** Sets CSS `z-index`. */
    fun zIndex(value: Int): StyleModifier = withBase { copy(zIndex = value) }

    /** Sets CSS `display` mode. */
    fun display(value: CssDisplay): StyleModifier = withBase { copy(display = value) }

    /** Sets CSS flex/grid `order`. */
    fun order(value: Int): StyleModifier = withBase { copy(order = value) }

    /** Sets CSS `border-style`. */
    fun borderStyle(value: CssBorderStyle): StyleModifier = withBase { copy(borderStyle = value) }

    /** Sets CSS `border-width`. */
    fun borderWidth(value: String): StyleModifier = withBase { copy(borderWidth = value) }

    /** Sets logical `border-inline-start-width`. */
    fun borderInlineStartWidth(value: String): StyleModifier = withBase { copy(borderInlineStartWidth = value) }

    /** Sets logical `border-inline-start-color`. */
    fun borderInlineStartColor(color: Oklch): StyleModifier = withBase { copy(borderInlineStartColor = color) }

    /** Sets logical `border-inline-end-width`. */
    fun borderInlineEndWidth(value: String): StyleModifier = withBase { copy(borderInlineEndWidth = value) }

    /** Sets logical `border-block-end-width`. */
    fun borderBlockEndWidth(value: String): StyleModifier = withBase { copy(borderBlockEndWidth = value) }

    /** Sets outer selection/focus ring width rendered via `box-shadow`. */
    fun ringWidth(value: String): StyleModifier = withBase { copy(ringWidth = value) }

    /** Sets OKLCH color for the outer ring rendered by [ringWidth]. */
    fun ringColor(color: Oklch): StyleModifier = withBase { copy(ringColor = color) }

    /** Sets `backdrop-filter: blur(...)` length. */
    fun backdropBlur(value: String): StyleModifier = withBase { copy(backdropBlur = value) }

    /** Sets CSS `font-size` length. */
    fun fontSize(value: String): StyleModifier = withBase { copy(fontSize = value) }

    /** Sets numeric CSS `font-weight` (`100..900`). */
    fun fontWeight(value: Int): StyleModifier = withBase { copy(fontWeight = value) }

    /** Sets CSS `letter-spacing` length. */
    fun letterSpacing(value: String): StyleModifier = withBase { copy(letterSpacing = value) }

    /** Sets CSS `text-transform`. */
    fun textTransform(value: CssTextTransform): StyleModifier = withBase { copy(textTransform = value) }

    /** Sets CSS `text-decoration`. */
    fun textDecoration(value: CssTextDecoration): StyleModifier = withBase { copy(textDecoration = value) }

    /** Clamps text to at most [lines] visible lines using `-webkit-line-clamp` and `overflow: clip`. */
    fun lineClamp(lines: Int): StyleModifier = withBase { copy(lineClamp = lines) }

    /** Sets border radius from [RadiusScale]. */
    fun radius(value: RadiusScale): StyleModifier = withBase { copy(radius = value) }

    /** Sets elevation drop shadow from [ShadowToken]. */
    fun shadow(value: ShadowToken): StyleModifier = withBase { copy(shadow = value) }

    /** Sets element opacity in `0.0..1.0`. */
    fun opacity(value: Double): StyleModifier = withBase { copy(opacity = value) }

    /** Sets logical text alignment from [TextAlign]. */
    fun textAlign(value: TextAlign): StyleModifier = withBase { copy(textAlign = value) }

    /** Sets semantic [SurfaceTone] override. */
    fun surfaceTone(value: SurfaceTone): StyleModifier = withBase { copy(surfaceTone = value) }

    /** Sets inline-axis translation offset. */
    fun translateInline(value: MotionOffset): StyleModifier = withBase { copy(translateInline = value) }

    /** Sets block-axis translation offset. */
    fun translateBlock(value: MotionOffset): StyleModifier = withBase { copy(translateBlock = value) }

    /**
     * Composes two modifiers, preferring non-null properties from [other] over `this` and
     * concatenating state, media, and container override rules in cascade order.
     *
     * @param other Higher-precedence modifier layered on top of `this`.
     * @return Combined [StyleModifier].
     */
    infix fun then(other: StyleModifier): StyleModifier = StyleModifier(
        padding = other.padding ?: this.padding,
        gap = other.gap ?: this.gap,
        elevation = other.elevation ?: this.elevation,
        colSpan = other.colSpan ?: this.colSpan,
        density = other.density ?: this.density,
        containerName = other.containerName ?: this.containerName,
        transition = other.transition ?: this.transition,
        animation = other.animation ?: this.animation,
        scrollMotion = other.scrollMotion ?: this.scrollMotion,
        viewTransitionName = other.viewTransitionName ?: this.viewTransitionName,
        groupName = other.groupName ?: this.groupName,
        stateRules = this.stateRules + other.stateRules,
        mediaRules = this.mediaRules + other.mediaRules,
        containerRules = this.containerRules + other.containerRules,
        baseOverride = this.baseOverride.merge(other.baseOverride),
    )

    companion object {
        /**
         * Neutral identity [StyleModifier] with no overrides configured.
         */
        val Empty: StyleModifier = StyleModifier()
    }
}

/**
 * Projects token-governed fields from this [StyleModifier] onto the `data-blok-*` attribute map
 * and CSS logical inline-style map of a semantic element node.
 *
 * Emits `data-blok-group`, `view-transition-name` + `data-blok-vt`, `data-blok-motion` (for
 * uncustomized presets), and `data-blok-s="b_<hash>"` (when scoped CSS rules are present).
 * No-ops when [StyleModifier.isEmpty] is `true`.
 *
 * @param attrs Mutable static HTML attribute map receiving `data-blok-*` markers.
 * @param styles Mutable inline CSS declaration map receiving logical properties and CSS variables.
 */
@OptIn(BlokInternal::class)
@BlokInternal
fun StyleModifier.applyTo(
    attrs: MutableMap<String, String>,
    styles: MutableMap<String, String>,
) {
    if (isEmpty) return
    padding?.let { pad ->
        attrs["data-blok-pad"] = pad.name.lowercase()
        styles["--blok-pad"] = pad.cssVar
        styles["padding-block"] = pad.cssVar
        styles["padding-inline"] = pad.cssVar
    }
    gap?.let { g ->
        attrs["data-blok-gap"] = g.name.lowercase()
        styles["--blok-gap"] = g.cssVar
        styles["gap"] = g.cssVar
    }
    elevation?.let { elev ->
        attrs["data-blok-elev"] = elev.attrValue
    }
    colSpan?.let { span ->
        attrs["data-blok-col-span"] = span.toString()
        styles["--blok-col-span"] = span.toString()
        styles["grid-column"] = "span $span"
    }
    density?.let { dens ->
        attrs["data-blok-density"] = dens.name.lowercase()
        styles["--blok-target-min"] = "${dens.minTargetPx}px"
    }
    containerName?.let { name ->
        attrs["data-blok-container"] = name
        styles["container-type"] = "inline-size"
        styles["container-name"] = name
    }
    groupName?.let { name ->
        attrs["data-blok-group"] = name
    }
    viewTransitionName?.let { name ->
        attrs["data-blok-vt"] = name
        styles["view-transition-name"] = name
    }
    animation?.let { anim ->
        if (anim is AnimationSpec.Preset && anim.isUncustomizedPreset()) {
            attrs["data-blok-motion"] = anim.preset.kebabName
        }
    }
    baseOverride.customTone?.let { toneName ->
        attrs["data-blok-custom-tone"] = toneName
    }
    if (hasScopedRules) {
        attrs["data-blok-s"] = "b_${ScopedStyleCollector.styleScopeHash(this)}"
    }
}
