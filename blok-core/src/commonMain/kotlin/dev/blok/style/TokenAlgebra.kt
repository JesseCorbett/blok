package dev.blok.style

import kotlin.math.abs

/**
 * Open CSS length token algebra supporting predefined design-system constants as well as
 * computed and custom implementations while strictly omitting layout footguns (`vw`, `vh`).
 */
interface LengthToken {
    val cssValue: String
}

/**
 * Design-system spacing scale backed by `--blok-space-*` CSS custom properties with `rem` fallbacks.
 */
object Space {
    val None: LengthToken = SpaceLength("0")
    val Xs: LengthToken = SpaceLength("var(--blok-space-1, 0.25rem)")
    val Sm: LengthToken = SpaceLength("var(--blok-space-2, 0.5rem)")
    val Md: LengthToken = SpaceLength("var(--blok-space-3, 0.75rem)")
    val Lg: LengthToken = SpaceLength("var(--blok-space-4, 1rem)")
    val Xl: LengthToken = SpaceLength("var(--blok-space-5, 1.5rem)")
    val Xxl: LengthToken = SpaceLength("var(--blok-space-6, 2rem)")

    private data class SpaceLength(override val cssValue: String) : LengthToken
}

data class Px(val value: Int) : LengthToken {
    init {
        require(value >= 0) { "Px length must be >= 0, got $value" }
    }

    override val cssValue: String
        get() = "${value}px"
}

data class Rem(val value: Double) : LengthToken {
    init {
        require(value.isFinite() && value >= 0.0) { "Rem length must be finite and >= 0, got $value" }
    }

    override val cssValue: String
        get() = "${formatCssNumber(value)}rem"
}

data class Percent(val value: Double) : LengthToken {
    init {
        require(value.isFinite()) { "Percent length must be finite, got $value" }
    }

    override val cssValue: String
        get() = "${formatCssNumber(value)}%"
}

data class Ch(val value: Double) : LengthToken {
    init {
        require(value.isFinite() && value >= 0.0) { "Ch length must be finite and >= 0, got $value" }
    }

    override val cssValue: String
        get() = "${formatCssNumber(value)}ch"
}

data class Dvh(val value: Double) : LengthToken {
    init {
        require(value.isFinite() && value >= 0.0) { "Dvh length must be finite and >= 0, got $value" }
    }

    override val cssValue: String
        get() = "${formatCssNumber(value)}dvh"
}

data class Cqi(val value: Double) : LengthToken {
    init {
        require(value.isFinite() && value >= 0.0) { "Cqi length must be finite and >= 0, got $value" }
    }

    override val cssValue: String
        get() = "${formatCssNumber(value)}cqi"
}

data class Clamp(
    val min: LengthToken,
    val preferred: LengthToken,
    val max: LengthToken,
) : LengthToken {
    override val cssValue: String
        get() = "clamp(${min.cssValue}, ${preferred.cssValue}, ${max.cssValue})"
}

/**
 * Validated CSS `calc(...)` expression that rejects raw `vw` and `vh` viewport units
 * (while permitting dynamic viewport units such as `dvh` or container query units such as `cqi`).
 */
data class Calc(val expression: String) : LengthToken {
    init {
        require(expression.isNotBlank()) { "Calc expression must not be blank" }
        require(!FORBIDDEN_VIEWPORT_UNIT_REGEX.containsMatchIn(expression)) {
            "Calc expression must not use raw 'vw' or 'vh' units (use dvh or cqi instead): '$expression'"
        }
    }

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
 * Open CSS Grid track-sizing token algebra.
 */
interface TrackSize {
    val cssValue: String
}

data class Fr(val value: Double) : TrackSize {
    init {
        require(value.isFinite() && value > 0.0) { "Fr track weight must be finite and > 0, got $value" }
    }

    override val cssValue: String
        get() = "${formatCssNumber(value)}fr"
}

data class Fixed(val length: LengthToken) : TrackSize {
    override val cssValue: String
        get() = length.cssValue
}

data class MinMax(val min: LengthToken, val max: TrackSize) : TrackSize {
    override val cssValue: String
        get() = "minmax(${min.cssValue}, ${max.cssValue})"
}

data object Auto : TrackSize {
    override val cssValue: String = "auto"
}

data object MinContent : TrackSize {
    override val cssValue: String = "min-content"
}

data object MaxContent : TrackSize {
    override val cssValue: String = "max-content"
}

data class FitContent(val max: LengthToken) : TrackSize {
    override val cssValue: String
        get() = "fit-content(${max.cssValue})"
}

data class RepeatAutoFit(val minTrack: LengthToken) : TrackSize {
    override val cssValue: String
        get() = "repeat(auto-fit, minmax(min(100%, ${minTrack.cssValue}), 1fr))"
}

data class RepeatAutoFill(val minTrack: LengthToken) : TrackSize {
    override val cssValue: String
        get() = "repeat(auto-fill, minmax(min(100%, ${minTrack.cssValue}), 1fr))"
}

/**
 * Open border-radius token interface.
 */
interface RadiusToken {
    val cssValue: String
}

object Radii {
    val None: RadiusToken = RadiusValue("0")
    val Sm: RadiusToken = RadiusValue("var(--blok-radius-sm, 0.375rem)")
    val Md: RadiusToken = RadiusValue("var(--blok-radius-md, 0.625rem)")
    val Lg: RadiusToken = RadiusValue("var(--blok-radius-lg, 0.875rem)")
    val Pill: RadiusToken = RadiusValue("9999px")

    private data class RadiusValue(override val cssValue: String) : RadiusToken
}

/**
 * Constrained overflow policy omitting `hidden` to prevent accidental focus/scroll clipping.
 */
enum class OverflowPolicy(val cssValue: String) {
    Visible("visible"),
    Clip("clip"),
    ScrollAuto("auto"),
}

enum class FlexAlign(val cssValue: String) {
    Start("flex-start"),
    Center("center"),
    End("flex-end"),
    Stretch("stretch"),
    Baseline("baseline"),
}

enum class FlexJustify(val cssValue: String) {
    Start("flex-start"),
    Center("center"),
    End("flex-end"),
    Between("space-between"),
    Around("space-around"),
    Evenly("space-evenly"),
}

enum class FlexDirection(val cssValue: String) {
    Row("row"),
    Column("column"),
}

enum class MediaFit(val cssValue: String) {
    Contain("contain"),
    Cover("cover"),
    ScaleDown("scale-down"),
}

sealed interface AltText {
    data class Description(val text: String) : AltText
    data object Decorative : AltText
}

/**
 * Semantic stacking tiers replacing arbitrary raw numeric `z-index` literals.
 */
enum class SurfaceLayer(val cssLayerName: String, val zRank: Int) {
    Base("base", 0),
    Raised("raised", 1),
    Sticky("sticky", 10),
    Overlay("overlay", 20),
    Popover("popover", 30),
    Modal("modal", 40),
}

/**
 * Semantic surface tones derived from a [BlokTheme] palette.
 */
enum class SurfaceTone {
    Canvas,
    Surface1,
    Surface2,
    Elevated,
    Neutral,
    Accent,
    Success,
    Warning,
    Danger,
    Cortex,
}

typealias BlokTheme = ThemeSpec

/**
 * Resolved OKLCH surface color context carried down a [dev.blok.topology.TopologyScope]
 * for automatic foreground/background contrast verification.
 */
data class SurfaceContext(
    val tone: SurfaceTone,
    val background: Oklch,
    val foreground: Oklch,
    val accent: Oklch,
    val layer: SurfaceLayer = SurfaceLayer.Base,
)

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
 * Computes signed APCA `Lc` contrast for [textColor] against this surface's [SurfaceContext.background].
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
