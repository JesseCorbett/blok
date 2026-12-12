package dev.blok.style

import dev.blok.BlokInternal
import kotlinx.serialization.Serializable
import kotlin.math.abs

/**
 * Open CSS length token algebra supporting predefined design-system constants as well as
 * computed and custom implementations while strictly omitting layout footguns (`vw`, `vh`).
 *
 * Applications select from [Space], [Px], [Rem], [Percent], [Ch], [Dvh], [Cqi], [Clamp], or
 * [Calc] when configuring `:blok-primitives` layout dimensions and spacing.
 */
interface LengthToken {
    /**
     * Serialized CSS `<length>` or `<length-percentage>` value emitted by the framework renderer.
     */
    @BlokInternal
    val cssValue: String
}

/**
 * Design-system spacing scale backed by `--blok-space-*` CSS custom properties with `rem` fallbacks.
 */
object Space {
    /** Zero spacing (`0`). */
    val None: LengthToken = SpaceLength("0")

    /** Extra-small spacing (`--blok-space-1`, fallback `0.25rem`). */
    val Xs: LengthToken = SpaceLength("var(--blok-space-1, 0.25rem)")

    /** Small spacing (`--blok-space-2`, fallback `0.5rem`). */
    val Sm: LengthToken = SpaceLength("var(--blok-space-2, 0.5rem)")

    /** Medium spacing (`--blok-space-3`, fallback `0.75rem`). */
    val Md: LengthToken = SpaceLength("var(--blok-space-3, 0.75rem)")

    /** Large spacing (`--blok-space-4`, fallback `1rem`). */
    val Lg: LengthToken = SpaceLength("var(--blok-space-4, 1rem)")

    /** Extra-large spacing (`--blok-space-5`, fallback `1.5rem`). */
    val Xl: LengthToken = SpaceLength("var(--blok-space-5, 1.5rem)")

    /** Double-extra-large spacing (`--blok-space-6`, fallback `2rem`). */
    val Xxl: LengthToken = SpaceLength("var(--blok-space-6, 2rem)")

    private data class SpaceLength(private val raw: String) : LengthToken {
        @BlokInternal
        override val cssValue: String
            get() = raw
    }
}

/**
 * Non-negative CSS pixel length (`px`).
 *
 * @property value Non-negative length in CSS pixels.
 * @throws IllegalArgumentException if [value] is negative.
 */
@Serializable
data class Px(val value: Int) : LengthToken {
    init {
        require(value >= 0) { "Px length must be >= 0, got $value" }
    }

    /** Serialized CSS pixel length string (e.g., `"16px"`). */
    @BlokInternal
    override val cssValue: String
        get() = "${value}px"
}

/**
 * Non-negative root-em CSS length (`rem`), scaling with the document root font size.
 *
 * @property value Finite, non-negative length in `rem` units.
 * @throws IllegalArgumentException if [value] is non-finite or negative.
 */
@Serializable
data class Rem(val value: Double) : LengthToken {
    init {
        require(value.isFinite() && value >= 0.0) { "Rem length must be finite and >= 0, got $value" }
    }

    /** Serialized CSS `rem` length string (e.g., `"1.5rem"`). */
    @BlokInternal
    override val cssValue: String
        get() = "${formatCssNumber(value)}rem"
}

/**
 * Finite CSS percentage length (`%`) relative to the containing block.
 *
 * @property value Finite percentage value.
 * @throws IllegalArgumentException if [value] is non-finite.
 */
@Serializable
data class Percent(val value: Double) : LengthToken {
    init {
        require(value.isFinite()) { "Percent length must be finite, got $value" }
    }

    /** Serialized CSS percentage string (e.g., `"100%"`). */
    @BlokInternal
    override val cssValue: String
        get() = "${formatCssNumber(value)}%"
}

/**
 * Non-negative character-advance CSS length (`ch`), ideal for readable prose line lengths.
 *
 * @property value Finite, non-negative width in `ch` units.
 * @throws IllegalArgumentException if [value] is non-finite or negative.
 */
@Serializable
data class Ch(val value: Double) : LengthToken {
    init {
        require(value.isFinite() && value >= 0.0) { "Ch length must be finite and >= 0, got $value" }
    }

    /** Serialized CSS `ch` length string (e.g., `"65ch"`). */
    @BlokInternal
    override val cssValue: String
        get() = "${formatCssNumber(value)}ch"
}

/**
 * Non-negative dynamic viewport height length (`dvh`), safe against mobile browser chrome resizing
 * where raw `vh` units cause overflow.
 *
 * @property value Finite, non-negative dynamic viewport height percentage (`0.0` to `100.0` typical).
 * @throws IllegalArgumentException if [value] is non-finite or negative.
 */
@Serializable
data class Dvh(val value: Double) : LengthToken {
    init {
        require(value.isFinite() && value >= 0.0) { "Dvh length must be finite and >= 0, got $value" }
    }

    /** Serialized CSS `dvh` length string (e.g., `"100dvh"`). */
    @BlokInternal
    override val cssValue: String
        get() = "${formatCssNumber(value)}dvh"
}

/**
 * Non-negative container query inline-size length (`cqi`), sized relative to the nearest
 * inline-size query container.
 *
 * @property value Finite, non-negative container query inline-size percentage.
 * @throws IllegalArgumentException if [value] is non-finite or negative.
 */
@Serializable
data class Cqi(val value: Double) : LengthToken {
    init {
        require(value.isFinite() && value >= 0.0) { "Cqi length must be finite and >= 0, got $value" }
    }

    /** Serialized CSS `cqi` length string (e.g., `"50cqi"`). */
    @BlokInternal
    override val cssValue: String
        get() = "${formatCssNumber(value)}cqi"
}

/**
 * CSS `clamp(min, preferred, max)` fluid length token bounded between [min] and [max].
 *
 * @property min Lower bound length.
 * @property preferred Ideal fluid length evaluated between [min] and [max].
 * @property max Upper bound length.
 */
data class Clamp(
    val min: LengthToken,
    val preferred: LengthToken,
    val max: LengthToken,
) : LengthToken {
    /** Serialized CSS `clamp(...)` expression. */
    @BlokInternal
    override val cssValue: String
        get() = "clamp(${min.cssValue}, ${preferred.cssValue}, ${max.cssValue})"
}

/**
 * Validated CSS `calc(...)` expression that rejects raw `vw` and `vh` viewport units
 * (while permitting dynamic viewport units such as `dvh` or container query units such as `cqi`).
 *
 * @property expression Inner CSS math expression passed inside `calc(...)`.
 * @throws IllegalArgumentException if [expression] is blank or contains raw `vw`/`vh` units.
 */
data class Calc(val expression: String) : LengthToken {
    init {
        require(expression.isNotBlank()) { "Calc expression must not be blank" }
        require(!FORBIDDEN_VIEWPORT_UNIT_REGEX.containsMatchIn(expression)) {
            "Calc expression must not use raw 'vw' or 'vh' units (use dvh or cqi instead): '$expression'"
        }
    }

    /** Serialized CSS `calc(...)` expression. */
    @BlokInternal
    override val cssValue: String
        get() = "calc($expression)"

    private companion object {
        val FORBIDDEN_VIEWPORT_UNIT_REGEX = Regex(
            pattern = "(?:^|[^a-zA-Z])(vw|vh)(?:$|[^a-zA-Z])",
            option = RegexOption.IGNORE_CASE,
        )
    }
}

/**
 * Open CSS Grid track-sizing token algebra used for `grid-template-columns` and
 * `grid-template-rows` definitions in `:blok-primitives`.
 */
interface TrackSize {
    /**
     * Serialized CSS Grid track-sizing expression emitted by the framework renderer.
     */
    @BlokInternal
    val cssValue: String
}

/**
 * Flexible CSS Grid fraction track (`fr`).
 *
 * @property value Finite, strictly positive flex factor.
 * @throws IllegalArgumentException if [value] is non-finite or `<= 0.0`.
 */
data class Fr(val value: Double) : TrackSize {
    init {
        require(value.isFinite() && value > 0.0) { "Fr track weight must be finite and > 0, got $value" }
    }

    /** Serialized CSS `fr` track string (e.g., `"1fr"`). */
    @BlokInternal
    override val cssValue: String
        get() = "${formatCssNumber(value)}fr"
}

/**
 * Fixed-size CSS Grid track backed by a [LengthToken].
 *
 * @property length Explicit track length.
 */
data class Fixed(val length: LengthToken) : TrackSize {
    /** Serialized CSS track length delegated to [LengthToken.cssValue]. */
    @BlokInternal
    override val cssValue: String
        get() = length.cssValue
}

/**
 * Bounded CSS Grid `minmax(min, max)` track.
 *
 * @property min Minimum track length.
 * @property max Maximum track size.
 */
data class MinMax(val min: LengthToken, val max: TrackSize) : TrackSize {
    /** Serialized CSS `minmax(...)` track expression. */
    @BlokInternal
    override val cssValue: String
        get() = "minmax(${min.cssValue}, ${max.cssValue})"
}

/**
 * Intrinsic `auto` CSS Grid track sizing.
 */
data object Auto : TrackSize {
    /** Serialized CSS keyword `"auto"`. */
    @BlokInternal
    override val cssValue: String = "auto"
}

/**
 * Intrinsic `min-content` CSS Grid track sizing.
 */
data object MinContent : TrackSize {
    /** Serialized CSS keyword `"min-content"`. */
    @BlokInternal
    override val cssValue: String = "min-content"
}

/**
 * Intrinsic `max-content` CSS Grid track sizing.
 */
data object MaxContent : TrackSize {
    /** Serialized CSS keyword `"max-content"`. */
    @BlokInternal
    override val cssValue: String = "max-content"
}

/**
 * CSS Grid `fit-content(max)` track clamped to [max].
 *
 * @property max Maximum allowed track length.
 */
data class FitContent(val max: LengthToken) : TrackSize {
    /** Serialized CSS `fit-content(...)` expression. */
    @BlokInternal
    override val cssValue: String
        get() = "fit-content(${max.cssValue})"
}

/**
 * Responsive CSS Grid `repeat(auto-fit, minmax(min(100%, minTrack), 1fr))` track list that
 * collapses empty tracks and prevents horizontal overflow on narrow containers.
 *
 * @property minTrack Minimum desired column width before wrapping onto fewer columns.
 */
data class RepeatAutoFit(val minTrack: LengthToken) : TrackSize {
    /** Serialized overflow-safe `repeat(auto-fit, ...)` track expression. */
    @BlokInternal
    override val cssValue: String
        get() = "repeat(auto-fit, minmax(min(100%, ${minTrack.cssValue}), 1fr))"
}

/**
 * Responsive CSS Grid `repeat(auto-fill, minmax(min(100%, minTrack), 1fr))` track list that
 * preserves empty track slots and prevents horizontal overflow on narrow containers.
 *
 * @property minTrack Minimum desired column width before reducing column count.
 */
data class RepeatAutoFill(val minTrack: LengthToken) : TrackSize {
    /** Serialized overflow-safe `repeat(auto-fill, ...)` track expression. */
    @BlokInternal
    override val cssValue: String
        get() = "repeat(auto-fill, minmax(min(100%, ${minTrack.cssValue}), 1fr))"
}

/**
 * Open border-radius token interface supporting predefined [Radii] constants and custom tokens.
 */
interface RadiusToken {
    /**
     * Serialized CSS `border-radius` value emitted by the framework renderer.
     */
    @BlokInternal
    val cssValue: String
}

/**
 * Design-system border-radius scale backed by `--blok-radius-*` CSS custom properties.
 */
object Radii {
    /** Square corners (`0`). */
    val None: RadiusToken = RadiusValue("0")

    /** Extra-small corner radius (`--blok-radius-xs`, fallback `0.25rem`). */
    val Xs: RadiusToken = RadiusValue("var(--blok-radius-xs, 0.25rem)")

    /** Small corner radius (`--blok-radius-sm`, fallback `0.375rem`). */
    val Sm: RadiusToken = RadiusValue("var(--blok-radius-sm, 0.375rem)")

    /** Medium corner radius (`--blok-radius-md`, fallback `0.625rem`). */
    val Md: RadiusToken = RadiusValue("var(--blok-radius-md, 0.625rem)")

    /** Large corner radius (`--blok-radius-lg`, fallback `0.875rem`). */
    val Lg: RadiusToken = RadiusValue("var(--blok-radius-lg, 0.875rem)")

    /** Extra-large corner radius (`--blok-radius-xl`, fallback `1.125rem`). */
    val Xl: RadiusToken = RadiusValue("var(--blok-radius-xl, 1.125rem)")

    /** Interactive control corner radius adapting to [ShapeProfile] (`--blok-radius-control`, fallback `0.625rem`). */
    val Control: RadiusToken = RadiusValue("var(--blok-radius-control, var(--blok-radius-md, 0.625rem))")

    /** Card/panel surface corner radius adapting to [ShapeProfile] (`--blok-radius-surface`, fallback `0.875rem`). */
    val Surface: RadiusToken = RadiusValue("var(--blok-radius-surface, var(--blok-radius-lg, 0.875rem))")

    /** Full capsule/pill corner radius (`9999px`). */
    val Pill: RadiusToken = RadiusValue("9999px")

    private data class RadiusValue(private val raw: String) : RadiusToken {
        @BlokInternal
        override val cssValue: String
            get() = raw
    }
}

/**
 * Constrained overflow policy omitting `hidden` to prevent accidental focus/scroll clipping
 * and broken `position: sticky` ancestors.
 *
 * @property cssValue Serialized CSS `overflow` keyword emitted by the framework renderer.
 */
enum class OverflowPolicy(
    @property:BlokInternal
    val cssValue: String,
) {
    /** Content is not clipped and may render outside the box (`overflow: visible`). */
    Visible("visible"),

    /** Content is clipped to the box without creating a scroll container (`overflow: clip`). */
    Clip("clip"),

    /** Scrollbars appear automatically when content overflows (`overflow: auto`). */
    ScrollAuto("auto"),
}

/**
 * Cross-axis flex alignment values for row and column layout primitives.
 *
 * @property cssValue Serialized CSS `align-items` keyword emitted by the framework renderer.
 */
@Serializable
enum class FlexAlign(
    @property:BlokInternal
    val cssValue: String,
) {
    /** Align items to the start of the cross axis (`flex-start`). */
    Start("flex-start"),

    /** Center items along the cross axis (`center`). */
    Center("center"),

    /** Align items to the end of the cross axis (`flex-end`). */
    End("flex-end"),

    /** Stretch items to fill the cross axis (`stretch`). */
    Stretch("stretch"),

    /** Align items along their text baselines (`baseline`). */
    Baseline("baseline"),
}

/**
 * Main-axis flex justification values for row and column layout primitives.
 *
 * @property cssValue Serialized CSS `justify-content` keyword emitted by the framework renderer.
 */
@Serializable
enum class FlexJustify(
    @property:BlokInternal
    val cssValue: String,
) {
    /** Pack items toward the start of the main axis (`flex-start`). */
    Start("flex-start"),

    /** Center items along the main axis (`center`). */
    Center("center"),

    /** Pack items toward the end of the main axis (`flex-end`). */
    End("flex-end"),

    /** Distribute items evenly with the first and last flush to the edges (`space-between`). */
    Between("space-between"),

    /** Distribute items evenly with half-sized space on the outer edges (`space-around`). */
    Around("space-around"),

    /** Distribute items with equal space between every pair and outer edges (`space-evenly`). */
    Evenly("space-evenly"),
}

/**
 * Main-axis direction for flex layout primitives.
 *
 * @property cssValue Serialized CSS `flex-direction` keyword emitted by the framework renderer.
 */
@Serializable
enum class FlexDirection(
    @property:BlokInternal
    val cssValue: String,
) {
    /** Horizontal inline flow (`row`). */
    Row("row"),

    /** Vertical block flow (`column`). */
    Column("column"),
}

/**
 * Replaced-media fitting mode mapped to CSS `object-fit` for image and video primitives.
 *
 * @property cssValue Serialized CSS `object-fit` keyword emitted by the framework renderer.
 */
enum class MediaFit(
    @property:BlokInternal
    val cssValue: String,
) {
    /** Scale media to fit completely inside the box while preserving aspect ratio (`contain`). */
    Contain("contain"),

    /** Scale media to fill the box completely while preserving aspect ratio, cropping overflow (`cover`). */
    Cover("cover"),

    /** Choose the smaller of `none` or `contain` (`scale-down`). */
    ScaleDown("scale-down"),
}

/**
 * Mandatory accessibility alternative-text contract for media primitives, forcing callers to
 * either supply a meaningful [Description] or explicitly declare the media [Decorative].
 */
sealed interface AltText {
    /**
     * Meaningful alternative text announced by assistive technologies.
     *
     * @property text Human-readable description of the media content.
     */
    data class Description(val text: String) : AltText

    /**
     * Explicitly marks media as purely decorative (`alt=""` / `aria-hidden="true"`).
     */
    data object Decorative : AltText
}

/**
 * Semantic stacking tiers replacing arbitrary raw numeric `z-index` literals.
 *
 * @property cssLayerName Logical layer identifier used in data attributes and synthesized styles.
 * @property zRank Deterministic integer `z-index` rank assigned to the tier.
 */
enum class SurfaceLayer(
    @property:BlokInternal
    val cssLayerName: String,
    @property:BlokInternal
    val zRank: Int,
) {
    /** Default document flow layer (`z-index: 0`). */
    Base("base", 0),

    /** Slightly lifted cards and interactive panels (`z-index: 1`). */
    Raised("raised", 1),

    /** Sticky headers, toolbars, and pinned table headers (`z-index: 10`). */
    Sticky("sticky", 10),

    /** Floating drawers, backdrops, and persistent overlays (`z-index: 20`). */
    Overlay("overlay", 20),

    /** Transient popovers, menus, and tooltips (`z-index: 30`). */
    Popover("popover", 30),

    /** Blocking modal dialogs and critical confirmations (`z-index: 40`). */
    Modal("modal", 40),
}

/**
 * Semantic surface tones derived from a [BlokTheme] palette for contrast-tracked containers.
 */
@Serializable
enum class SurfaceTone {
    /** Root page canvas background. */
    Canvas,

    /** Primary card/section surface tier. */
    Surface1,

    /** Secondary nested surface tier (inputs, inset panels). */
    Surface2,

    /** Highest floating surface tier (dialogs, popovers, drawers). */
    Elevated,

    /** Neutral semantic status tone. */
    Neutral,

    /** Soft tinted primary brand/accent semantic tone. */
    Accent,

    /** High-impact solid brand call-to-action surface with contrast-verified ink. */
    BrandSolid,

    /** Soft tinted informational callout and status tone, distinct from [Accent]. */
    Info,

    /** Positive/healthy semantic status tone. */
    Success,

    /** Caution/attention semantic status tone. */
    Warning,

    /** Error/destructive semantic status tone. */
    Danger,

    /** Agent/Cortex telemetry semantic tone. */
    Cortex,
}

/**
 * Resolved CSS custom property expressions for a [SurfaceTone].
 *
 * @property bg Background CSS expression.
 * @property fg Primary foreground ink CSS expression.
 * @property fgSecondary Contrast-safe secondary ink CSS expression on this surface.
 * @property accent Surface accent / progress fill CSS expression.
 * @property border Surface border color CSS expression.
 */
@BlokInternal
data class SurfaceCssTokens(
    val bg: String,
    val fg: String,
    val fgSecondary: String,
    val accent: String,
    val border: String,
)

/**
 * Returns `true` when secondary/caption copy on this [SurfaceTone] must use primary surface ink
 * (`--blok-surface-fg`) rather than muted `--blok-ink-secondary` to preserve WCAG/APCA contrast.
 */
@BlokInternal
fun SurfaceTone.usesPrimaryForSecondaryText(): Boolean = when (this) {
    SurfaceTone.Canvas,
    SurfaceTone.Surface1,
    SurfaceTone.Surface2,
    SurfaceTone.Elevated,
    SurfaceTone.Neutral,
    -> false
    SurfaceTone.Accent,
    SurfaceTone.BrandSolid,
    SurfaceTone.Info,
    SurfaceTone.Success,
    SurfaceTone.Warning,
    SurfaceTone.Danger,
    SurfaceTone.Cortex,
    -> true
}

/**
 * Resolves the canonical CSS custom property expressions for this [SurfaceTone].
 */
@BlokInternal
fun SurfaceTone.cssTokens(): SurfaceCssTokens = when (this) {
    SurfaceTone.Canvas -> SurfaceCssTokens(
        bg = "var(--blok-canvas)",
        fg = "var(--blok-ink-primary)",
        fgSecondary = "var(--blok-ink-secondary)",
        accent = "var(--blok-focus-ring)",
        border = "var(--blok-border-subtle)",
    )
    SurfaceTone.Surface1 -> SurfaceCssTokens(
        bg = "var(--blok-surface-1)",
        fg = "var(--blok-ink-primary)",
        fgSecondary = "var(--blok-ink-secondary)",
        accent = "var(--blok-focus-ring)",
        border = "var(--blok-border-subtle)",
    )
    SurfaceTone.Surface2 -> SurfaceCssTokens(
        bg = "var(--blok-surface-2)",
        fg = "var(--blok-ink-primary)",
        fgSecondary = "var(--blok-ink-secondary)",
        accent = "var(--blok-focus-ring)",
        border = "var(--blok-border-subtle)",
    )
    SurfaceTone.Elevated -> SurfaceCssTokens(
        bg = "var(--blok-elevated)",
        fg = "var(--blok-ink-primary)",
        fgSecondary = "var(--blok-ink-secondary)",
        accent = "var(--blok-focus-ring)",
        border = "var(--blok-border-subtle)",
    )
    SurfaceTone.Neutral -> SurfaceCssTokens(
        bg = "var(--blok-tone-neutral-surface)",
        fg = "var(--blok-tone-neutral-ink)",
        fgSecondary = "var(--blok-ink-secondary)",
        accent = "var(--blok-tone-neutral-border)",
        border = "var(--blok-tone-neutral-border)",
    )
    SurfaceTone.BrandSolid -> SurfaceCssTokens(
        bg = "var(--blok-brand-solid-surface)",
        fg = "var(--blok-brand-solid-ink)",
        fgSecondary = "var(--blok-brand-solid-ink)",
        accent = "var(--blok-focus-ring)",
        border = "var(--blok-brand-solid-surface)",
    )
    SurfaceTone.Accent,
    SurfaceTone.Info,
    SurfaceTone.Success,
    SurfaceTone.Warning,
    SurfaceTone.Danger,
    SurfaceTone.Cortex,
    -> {
        val key = name.lowercase()
        SurfaceCssTokens(
            bg = "var(--blok-tone-$key-surface)",
            fg = "var(--blok-tone-$key-ink)",
            fgSecondary = "var(--blok-tone-$key-ink)",
            accent = "var(--blok-tone-$key-border)",
            border = "var(--blok-tone-$key-border)",
        )
    }
}

/**
 * Public alias for [ThemeSpec] used across the token algebra and topology APIs.
 */
typealias BlokTheme = ThemeSpec

/**
 * Resolved OKLCH surface color context carried down a [dev.blok.topology.TopologyScope]
 * for automatic foreground/background contrast verification.
 *
 * @property tone Semantic surface tone resolved from the active [BlokTheme].
 * @property background Resolved OKLCH background color for this surface.
 * @property foreground Resolved OKLCH primary text/ink color guaranteed legible on [background].
 * @property accent Resolved OKLCH accent/border color paired with this surface.
 * @property layer Semantic stacking tier assigned to this surface.
 */
data class SurfaceContext(
    val tone: SurfaceTone,
    val background: Oklch,
    val foreground: Oklch,
    val accent: Oklch,
    val layer: SurfaceLayer = SurfaceLayer.Base,
)

/**
 * Resolves a [SurfaceContext] for the requested [tone], stacking [layer], and color [mode]
 * from this [BlokTheme].
 *
 * @param tone Semantic surface tone to resolve.
 * @param layer Semantic stacking tier for the resulting context.
 * @param mode Theme color mode ([ThemeMode.Dark] or [ThemeMode.Light]) to look up.
 * @return Resolved [SurfaceContext] carrying OKLCH background, foreground, and accent colors.
 */
fun BlokTheme.contextFor(
    tone: SurfaceTone,
    layer: SurfaceLayer = SurfaceLayer.Base,
    mode: ThemeMode = ThemeMode.Dark,
): SurfaceContext {
    val palette = paletteFor(mode)
    val defaultAccent = palette.tones[Tone.Accent]?.border ?: palette.focusRing
    return when (tone) {
        SurfaceTone.Canvas -> SurfaceContext(
            tone = tone,
            background = palette.canvas,
            foreground = palette.inkPrimary,
            accent = defaultAccent,
            layer = layer,
        )
        SurfaceTone.Surface1 -> SurfaceContext(
            tone = tone,
            background = palette.surface1,
            foreground = palette.inkPrimary,
            accent = defaultAccent,
            layer = layer,
        )
        SurfaceTone.Surface2 -> SurfaceContext(
            tone = tone,
            background = palette.surface2,
            foreground = palette.inkPrimary,
            accent = defaultAccent,
            layer = layer,
        )
        SurfaceTone.Elevated -> SurfaceContext(
            tone = tone,
            background = palette.elevated,
            foreground = palette.inkPrimary,
            accent = defaultAccent,
            layer = layer,
        )
        SurfaceTone.Neutral -> toneSurfaceContext(tone, palette.tones.getValue(Tone.Neutral), layer)
        SurfaceTone.Accent -> toneSurfaceContext(tone, palette.tones.getValue(Tone.Accent), layer)
        SurfaceTone.BrandSolid -> SurfaceContext(
            tone = tone,
            background = palette.brandSolidSurface,
            foreground = palette.brandSolidInk,
            accent = palette.focusRing,
            layer = layer,
        )
        SurfaceTone.Info -> toneSurfaceContext(
            tone,
            palette.tones[Tone.Info] ?: palette.tones.getValue(Tone.Accent),
            layer,
        )
        SurfaceTone.Success -> toneSurfaceContext(tone, palette.tones.getValue(Tone.Success), layer)
        SurfaceTone.Warning -> toneSurfaceContext(tone, palette.tones.getValue(Tone.Warning), layer)
        SurfaceTone.Danger -> toneSurfaceContext(tone, palette.tones.getValue(Tone.Danger), layer)
        SurfaceTone.Cortex -> toneSurfaceContext(tone, palette.tones.getValue(Tone.Cortex), layer)
    }
}

private fun toneSurfaceContext(
    tone: SurfaceTone,
    pair: TonePair,
    layer: SurfaceLayer,
): SurfaceContext = SurfaceContext(
    tone = tone,
    background = pair.surface,
    foreground = pair.ink,
    accent = pair.border,
    layer = layer,
)

/**
 * Resolves a [SurfaceContext] for a named [CustomToneSpec] registered in [BlokTheme.customTones],
 * preserving exact OKLCH background, foreground, and accent colors for headless contrast auditing.
 *
 * @param name Custom tone identifier declared in [BlokTheme.customTones].
 * @param layer Semantic stacking tier for the resulting context.
 * @return Resolved [SurfaceContext] backed by the custom tone's OKLCH colors.
 * @throws IllegalArgumentException if [name] is not registered in [BlokTheme.customTones].
 */
fun BlokTheme.contextForCustomTone(
    name: String,
    layer: SurfaceLayer = SurfaceLayer.Base,
): SurfaceContext {
    val spec = customTones[name]
        ?: throw IllegalArgumentException("Unknown custom tone '$name' in theme '${this.name}'. Registered: ${customTones.keys}")
    return SurfaceContext(
        tone = SurfaceTone.Neutral,
        background = spec.bg,
        foreground = spec.fg,
        accent = spec.accent,
        layer = layer,
    )
}

/**
 * Computes signed APCA `Lc` perceptual lightness contrast for [textColor] against this surface's
 * [SurfaceContext.background].
 *
 * Positive values indicate dark text on a light background; negative values indicate light text
 * on a dark background.
 *
 * @param textColor Foreground OKLCH color to evaluate; defaults to [SurfaceContext.foreground].
 * @return Signed APCA `Lc` contrast value.
 */
fun SurfaceContext.contrastLc(textColor: Oklch = foreground): Double =
    textColor.apcaContrast(background)

private fun formatCssNumber(value: Double): String {
    if (value == 0.0) return "0"
    val asLong = value.toLong()
    return if (value == asLong.toDouble() && abs(value) < 1e15) {
        asLong.toString()
    } else {
        value.toString()
    }
}
