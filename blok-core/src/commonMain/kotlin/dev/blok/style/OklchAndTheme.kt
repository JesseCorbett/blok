package dev.blok.style

import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Polarity mode selecting either the dark or light [ThemePalette] of a [ThemeSpec].
 */
@Serializable
enum class ThemeMode {
    /** Dark surfaces with high-contrast light ink. */
    Dark,

    /** Light surfaces with high-contrast dark ink. */
    Light,
}

/**
 * Semantic status and accent tones synthesized into contrast-verified [TonePair] entries in a
 * [ThemePalette].
 */
@Serializable
enum class Tone {
    /** Default neutral UI chrome and secondary status tone. */
    Neutral,

    /** Soft tinted primary brand highlight tone. */
    Accent,

    /** Soft tinted informational callout and status tone, distinct from [Accent]. */
    Info,

    /** Positive, healthy, or completed status tone. */
    Success,

    /** Caution, degraded, or attention-required status tone. */
    Warning,

    /** Error, blocked, or destructive action tone. */
    Danger,

    /** Agent/Cortex telemetry and observability highlight tone. */
    Cortex,
}

/**
 * Interactive hit-target density preset enforcing minimum touch/pointer target dimensions
 * via `--blok-target-min` and headless [dev.blok.spec.SemanticAuditor] checks.
 *
 * @property minTargetPx Minimum interactive target width and height in CSS pixels.
 */
@Serializable
enum class TargetDensity(val minTargetPx: Int) {
    /** Dense desktop data-grid and toolbar ergonomics (`28px` minimum). */
    Compact(28),

    /** Balanced default desktop/web ergonomics (`36px` minimum). */
    Standard(36),

    /** Touch-friendly WCAG/mobile ergonomics (`44px` minimum). */
    Comfortable(44),
}

/**
 * Font-size- and role-aware W3 APCA (`|Lc|`) contrast thresholds enforced by
 * [dev.blok.spec.SemanticAuditor] when auditing [SurfaceContext] pairs.
 *
 * @property minAbsLc Minimum required absolute APCA lightness contrast (`|Lc|`).
 */
@Serializable
enum class ApcaContrastTier(val minAbsLc: Double) {
    /** Primary body copy, captions, and monospace code (`|Lc| >= 75.0`). */
    BodyText(75.0),

    /** Secondary text, labels, lead copy, `h3`–`h6` headings, and tinted tone UI controls/badges (`|Lc| >= 60.0`). */
    UiControlOrHeading(60.0),

    /** Large display headings `h1` and `h2` (`|Lc| >= 45.0`). */
    LargeHeading(45.0),

    /** Non-text surfaces, containers, dividers, icons, and borders (`|Lc| >= 30.0`). */
    NonText(30.0),
}

/**
 * Multi-seed OKLCH color profile parameterizing neutral tinting, surface contrast steps,
 * brand hue, and semantic status hues for [ThemeSpec.synthesize].
 *
 * @property brandHue OKLCH hue angle in degrees (`0.0..360.0`) for [Tone.Accent] and solid primary CTAs.
 * @property neutralHue OKLCH hue angle in degrees (`0.0..360.0`) tinting canvas, surfaces, and borders.
 * @property neutralChromaScale Scalar in `[0.0, 1.0]` controlling neutral chroma intensity (`0.0` = pure achromatic gray).
 * @property surfaceContrastStep Perceptual OKLCH lightness step between adjacent neutral surface tiers (`0.015..0.12`).
 * @property infoHue OKLCH hue angle for [Tone.Info] informational surfaces, distinct from [brandHue].
 * @property successHue OKLCH hue angle for [Tone.Success] positive status surfaces.
 * @property warningHue OKLCH hue angle for [Tone.Warning] caution status surfaces.
 * @property dangerHue OKLCH hue angle for [Tone.Danger] error/destructive surfaces.
 * @property cortexHue OKLCH hue angle for [Tone.Cortex] agent telemetry surfaces.
 * @throws IllegalArgumentException if any numeric parameter is non-finite or outside its safe range.
 */
@Serializable
data class ColorProfile(
    val brandHue: Double = 250.0,
    val neutralHue: Double = brandHue,
    val neutralChromaScale: Double = 1.0,
    val surfaceContrastStep: Double = 0.045,
    val infoHue: Double = 225.0,
    val successHue: Double = 150.0,
    val warningHue: Double = 75.0,
    val dangerHue: Double = 25.0,
    val cortexHue: Double = 305.0,
) {
    init {
        require(brandHue.isFinite()) { "ColorProfile.brandHue must be finite, got $brandHue" }
        require(neutralHue.isFinite()) { "ColorProfile.neutralHue must be finite, got $neutralHue" }
        require(neutralChromaScale.isFinite() && neutralChromaScale in 0.0..1.0) {
            "ColorProfile.neutralChromaScale must be in 0.0..1.0, got $neutralChromaScale"
        }
        require(surfaceContrastStep.isFinite() && surfaceContrastStep in 0.015..0.12) {
            "ColorProfile.surfaceContrastStep must be in 0.015..0.12, got $surfaceContrastStep"
        }
        require(infoHue.isFinite()) { "ColorProfile.infoHue must be finite, got $infoHue" }
        require(successHue.isFinite()) { "ColorProfile.successHue must be finite, got $successHue" }
        require(warningHue.isFinite()) { "ColorProfile.warningHue must be finite, got $warningHue" }
        require(dangerHue.isFinite()) { "ColorProfile.dangerHue must be finite, got $dangerHue" }
        require(cortexHue.isFinite()) { "ColorProfile.cortexHue must be finite, got $cortexHue" }
    }
}

/**
 * Modular typographic scale ratio driving synthesized `--blok-text-*` fluid scale tokens.
 *
 * @property ratio Multiplicative step ratio between consecutive type scale tiers.
 */
@Serializable
enum class TypeScale(val ratio: Double) {
    /** Compact `1.200` scale suited to dense operational consoles and tables. */
    MinorThird(1.2),

    /** Balanced `1.250` scale suited to general web applications. */
    MajorThird(1.25),

    /** Expressive `1.333` scale suited to editorial publications and documentation. */
    PerfectFourth(1.333),

    /** High-contrast `1.414` scale suited to bold display hierarchies. */
    AugmentedFourth(1.414),
}

/**
 * Design-system typography specification driving `--blok-font-*`, fluid `--blok-text-*` scale
 * tokens (using `rem`/`cqi` with zero raw `vw`), heading weights, tracking, and prose measure.
 *
 * @property fontSans Primary sans-serif CSS font stack (`--blok-font-sans`).
 * @property fontDisplay Display/heading CSS font stack (`--blok-font-display`).
 * @property fontMono Monospace CSS font stack (`--blok-font-mono`).
 * @property baseSizeRem Base body size in `rem`; strictly enforced to `>= 0.875` (`14px` floor).
 * @property scale Modular [TypeScale] ratio for fluid heading and display steps.
 * @property headingWeight Numeric CSS font-weight (`400..900`) for display headings.
 * @property headingTracking CSS `letter-spacing` applied to headings (e.g., `"-0.02em"`).
 * @property lineMeasureCh Optimal prose line measure in `ch` (`40..100`).
 * @throws IllegalArgumentException if [baseSizeRem] is below `0.875`, stacks are blank, or ranges are invalid.
 */
@Serializable
data class TypographySpec(
    val fontSans: String = """ui-sans-serif, system-ui, -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif""",
    val fontDisplay: String = fontSans,
    val fontMono: String = "ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace",
    val baseSizeRem: Double = 1.0,
    val scale: TypeScale = TypeScale.MajorThird,
    val headingWeight: Int = 700,
    val headingTracking: String = "-0.02em",
    val lineMeasureCh: Int = 68,
) {
    init {
        require(fontSans.isNotBlank()) { "TypographySpec.fontSans must not be blank" }
        require(fontDisplay.isNotBlank()) { "TypographySpec.fontDisplay must not be blank" }
        require(fontMono.isNotBlank()) { "TypographySpec.fontMono must not be blank" }
        require(baseSizeRem.isFinite() && baseSizeRem >= 0.875) {
            "TypographySpec.baseSizeRem must be >= 0.875 (14px floor), got $baseSizeRem"
        }
        require(headingWeight in 400..900) {
            "TypographySpec.headingWeight must be in 400..900, got $headingWeight"
        }
        require(headingTracking.isNotBlank()) { "TypographySpec.headingTracking must not be blank" }
        require(lineMeasureCh in 40..100) {
            "TypographySpec.lineMeasureCh must be in 40..100, got $lineMeasureCh"
        }
    }
}

/**
 * Corner geometry profile synthesizing `--blok-radius-xs`..`--blok-radius-xl`,
 * `--blok-radius-control`, and `--blok-radius-surface`.
 *
 * @property radiusXsRem Extra-small radius in `rem`.
 * @property radiusSmRem Small radius in `rem`.
 * @property radiusMdRem Medium radius in `rem`.
 * @property radiusLgRem Large radius in `rem`.
 * @property radiusXlRem Extra-large radius in `rem`.
 * @property pillControls When `true`, controls adopt full capsule (`9999px`) corners with adapted
 *   inline padding and focus-ring offset so labels never collide with curved edges.
 */
@Serializable
enum class ShapeProfile(
    val radiusXsRem: Double,
    val radiusSmRem: Double,
    val radiusMdRem: Double,
    val radiusLgRem: Double,
    val radiusXlRem: Double,
    val pillControls: Boolean = false,
) {
    /** Architectural `0px` square corners across surfaces and controls. */
    Sharp(0.0, 0.0, 0.0, 0.0, 0.0),

    /** Subtle `4/6/8px` corners suited to technical consoles and editorial grids. */
    Crisp(0.125, 0.25, 0.375, 0.5, 0.75),

    /** Balanced `6/10/14px` corners (Blok default). */
    Rounded(0.25, 0.375, 0.625, 0.875, 1.125),

    /** Generous `12/18/24px` corners suited to approachable consumer surfaces. */
    Soft(0.5, 0.75, 1.125, 1.5, 2.0),

    /** Rounded surfaces paired with full capsule (`9999px`) interactive controls. */
    PillControls(0.375, 0.5, 0.75, 1.125, 1.5, pillControls = true),
}

/**
 * Spatial rhythm and layout container specification synthesizing `--blok-space-1`..`--blok-space-8`,
 * `--blok-page-max-inline`, `--blok-prose-max-inline`, and `--blok-sidebar-inline`.
 *
 * Scaling [densityScale] adjusts layout spacing cohesively without ever shrinking `--blok-target-min`
 * below WCAG 2.5.8 `24px` (`44px` on `pointer: coarse`).
 *
 * @property baseUnitRem Fundamental spacing unit in `rem` (`0.125..0.5`, default `0.25`).
 * @property densityScale Spacing rhythm multiplier (`0.75..1.5`, default `1.0`).
 * @property pageMaxInline Maximum inline width for `.blok-main` page containers (`>= 30rem`).
 * @property proseMaxInline Maximum inline measure for readable prose blocks (`>= 35ch`).
 * @property sidebarInline Default inline width for sidebar layouts (`>= 10rem`).
 * @throws IllegalArgumentException if any spacing parameter is out of safe bounds.
 */
@Serializable
data class SpacingSpec(
    val baseUnitRem: Double = 0.25,
    val densityScale: Double = 1.0,
    val pageMaxInline: Rem = Rem(88.0),
    val proseMaxInline: Ch = Ch(68.0),
    val sidebarInline: Rem = Rem(16.0),
) {
    init {
        require(baseUnitRem.isFinite() && baseUnitRem in 0.125..0.5) {
            "SpacingSpec.baseUnitRem must be in 0.125..0.5, got $baseUnitRem"
        }
        require(densityScale.isFinite() && densityScale in 0.75..1.5) {
            "SpacingSpec.densityScale must be in 0.75..1.5, got $densityScale"
        }
        require(pageMaxInline.value >= 30.0) {
            "SpacingSpec.pageMaxInline must be >= 30rem, got ${pageMaxInline.value}rem"
        }
        require(proseMaxInline.value >= 35.0) {
            "SpacingSpec.proseMaxInline must be >= 35ch, got ${proseMaxInline.value}ch"
        }
        require(sidebarInline.value >= 10.0) {
            "SpacingSpec.sidebarInline must be >= 10rem, got ${sidebarInline.value}rem"
        }
    }
}

/**
 * Surface elevation and border treatment policy governing OKLCH-tinted shadow synthesis and
 * border contrast guarantees.
 *
 * When [FlatBordered] or [HighContrastBordered] is selected, [ThemeSpec.synthesize] and
 * [ThemeSpec.auditAllTokenContrasts] strictly enforce `>= 3.0:1` WCAG border contrast on
 * `borderSubtle` because shadows are not used to carry boundary perception.
 *
 * @property defaultBorderWidthPx Default border thickness in CSS pixels (`1` or `2`).
 */
@Serializable
enum class SurfaceStyle(val defaultBorderWidthPx: Int) {
    /** Flat surfaces bounded by `>= 3.0:1` contrast borders and zero drop shadows. */
    FlatBordered(1),

    /** Surfaces combining subtle borders with soft OKLCH-tinted drop shadows. */
    SubtleShadow(1),

    /** Layered depth surfaces with richer OKLCH-tinted elevation shadows. */
    LayeredElevated(1),

    /** High-visibility `2px` borders (`>= 3.0:1` contrast) for kiosks and high-contrast environments. */
    HighContrastBordered(2),
}

/**
 * Motion timing and View Transitions specification synthesizing `--blok-duration-*` and
 * `--blok-ease-*`, automatically zeroed under `@media (prefers-reduced-motion: reduce)`.
 *
 * @property fastMs Micro-interaction duration in milliseconds (hover, focus, toggle).
 * @property normalMs Standard UI transition duration in milliseconds.
 * @property emphasizedMs Larger layout or overlay transition duration in milliseconds.
 * @property slowMs Deliberate or ambient motion duration in milliseconds.
 * @property easingStandard CSS timing function string (`--blok-ease-standard`).
 * @property easingEnter CSS decelerating timing function for entering elements (`--blok-ease-enter`).
 * @property easingExit CSS accelerating timing function for exiting elements (`--blok-ease-exit`).
 * @property easingSpring CSS overshoot spring timing function for expressive reveals (`--blok-ease-spring`).
 * @property enableViewTransitions Whether CSS View Transitions animations are enabled when motion is allowed.
 * @throws IllegalArgumentException if any duration is negative or any easing string is blank.
 */
@Serializable
data class MotionSpec(
    val fastMs: Int = 100,
    val normalMs: Int = 180,
    val emphasizedMs: Int = 280,
    val slowMs: Int = 420,
    val easingStandard: String = "cubic-bezier(0.2, 0, 0, 1)",
    val easingEnter: String = "cubic-bezier(0, 0, 0.2, 1)",
    val easingExit: String = "cubic-bezier(0.4, 0, 1, 1)",
    val easingSpring: String = "cubic-bezier(0.34, 1.56, 0.64, 1)",
    val enableViewTransitions: Boolean = true,
) {
    init {
        require(fastMs >= 0) { "MotionSpec.fastMs must be >= 0, got $fastMs" }
        require(normalMs >= 0) { "MotionSpec.normalMs must be >= 0, got $normalMs" }
        require(emphasizedMs >= 0) { "MotionSpec.emphasizedMs must be >= 0, got $emphasizedMs" }
        require(slowMs >= 0) { "MotionSpec.slowMs must be >= 0, got $slowMs" }
        require(easingStandard.isNotBlank()) { "MotionSpec.easingStandard must not be blank" }
        require(easingEnter.isNotBlank()) { "MotionSpec.easingEnter must not be blank" }
        require(easingExit.isNotBlank()) { "MotionSpec.easingExit must not be blank" }
        require(easingSpring.isNotBlank()) { "MotionSpec.easingSpring must not be blank" }
    }
}

/**
 * Semantic responsive viewport breakpoint tiers mapped to monotonic [Rem] thresholds in
 * [BreakpointSpec].
 */
@Serializable
enum class Breakpoint {
    /** Small viewport threshold (`>= 40rem` / `640px` at 16px root). */
    Sm,

    /** Medium viewport threshold (`>= 48rem` / `768px` at 16px root). */
    Md,

    /** Large viewport threshold (`>= 64rem` / `1024px` at 16px root). */
    Lg,

    /** Extra-large viewport threshold (`>= 80rem` / `1280px` at 16px root). */
    Xl,

    /** Double-extra-large viewport threshold (`>= 96rem` / `1536px` at 16px root). */
    Xxl,
}

/**
 * Monotonic viewport breakpoint thresholds in `rem` used by `@media` compilation and headless
 * [MediaSignals] evaluation.
 *
 * Enforces `0 < sm < md < lg < xl < xxl`.
 *
 * @property sm Threshold for [Breakpoint.Sm] (defaults to `40rem`).
 * @property md Threshold for [Breakpoint.Md] (defaults to `48rem`).
 * @property lg Threshold for [Breakpoint.Lg] (defaults to `64rem`).
 * @property xl Threshold for [Breakpoint.Xl] (defaults to `80rem`).
 * @property xxl Threshold for [Breakpoint.Xxl] (defaults to `96rem`).
 * @throws IllegalArgumentException if thresholds are not strictly positive and monotonically increasing.
 */
@Serializable
data class BreakpointSpec(
    val sm: Rem = Rem(40.0),
    val md: Rem = Rem(48.0),
    val lg: Rem = Rem(64.0),
    val xl: Rem = Rem(80.0),
    val xxl: Rem = Rem(96.0),
) {
    init {
        require(sm.value > 0.0) { "BreakpointSpec.sm must be > 0, got ${sm.value}rem" }
        require(sm.value < md.value) {
            "BreakpointSpec thresholds must strictly increase: sm=${sm.value}rem >= md=${md.value}rem"
        }
        require(md.value < lg.value) {
            "BreakpointSpec thresholds must strictly increase: md=${md.value}rem >= lg=${lg.value}rem"
        }
        require(lg.value < xl.value) {
            "BreakpointSpec thresholds must strictly increase: lg=${lg.value}rem >= xl=${xl.value}rem"
        }
        require(xl.value < xxl.value) {
            "BreakpointSpec thresholds must strictly increase: xl=${xl.value}rem >= xxl=${xxl.value}rem"
        }
    }

    /**
     * Returns the configured `rem` threshold for [bp].
     *
     * @param bp Target [Breakpoint] tier.
     * @return Minimum `rem` threshold corresponding to [bp].
     */
    fun threshold(bp: Breakpoint): Rem = when (bp) {
        Breakpoint.Sm -> sm
        Breakpoint.Md -> md
        Breakpoint.Lg -> lg
        Breakpoint.Xl -> xl
        Breakpoint.Xxl -> xxl
    }
}

/**
 * Perceptual OKLCH interactive state delta and keyboard focus-ring specification.
 *
 * Hover and active surface tokens are computed by shifting OKLCH lightness `L` by
 * `+delta` in [ThemeMode.Dark] and `-delta` in [ThemeMode.Light], then re-verifying ink
 * contrast so every interactive state remains WCAG and APCA legible without CSS filter hacks.
 *
 * @property hoverLightnessDelta OKLCH `L` shift magnitude on `:hover` (`0.01..0.15`).
 * @property activeLightnessDelta OKLCH `L` shift magnitude on `:active` (`0.02..0.22`).
 * @property focusRingWidthPx Keyboard `:focus-visible` outline width in CSS pixels (`2..6`).
 * @property focusRingOffsetPx Keyboard `:focus-visible` outline offset in CSS pixels (`1..6`).
 * @throws IllegalArgumentException if any delta or pixel dimension is outside safe bounds.
 */
@Serializable
data class InteractionSpec(
    val hoverLightnessDelta: Double = 0.035,
    val activeLightnessDelta: Double = 0.065,
    val focusRingWidthPx: Int = 3,
    val focusRingOffsetPx: Int = 3,
) {
    init {
        require(hoverLightnessDelta.isFinite() && hoverLightnessDelta in 0.01..0.15) {
            "InteractionSpec.hoverLightnessDelta must be in 0.01..0.15, got $hoverLightnessDelta"
        }
        require(activeLightnessDelta.isFinite() && activeLightnessDelta in 0.02..0.22) {
            "InteractionSpec.activeLightnessDelta must be in 0.02..0.22, got $activeLightnessDelta"
        }
        require(focusRingWidthPx in 2..6) {
            "InteractionSpec.focusRingWidthPx must be in 2..6, got $focusRingWidthPx"
        }
        require(focusRingOffsetPx in 1..6) {
            "InteractionSpec.focusRingOffsetPx must be in 1..6, got $focusRingOffsetPx"
        }
    }
}

/**
 * Normalized gamma-encoded sRGB color with channels in `[0.0, 1.0]`.
 *
 * @property r Red channel in `[0.0, 1.0]`.
 * @property g Green channel in `[0.0, 1.0]`.
 * @property b Blue channel in `[0.0, 1.0]`.
 */
@Serializable
data class Srgb(
    val r: Double,
    val g: Double,
    val b: Double,
) {
    /**
     * Computes WCAG 2.1 relative luminance in `[0.0, 1.0]` by linearizing each sRGB channel.
     *
     * @return Relative luminance `Y` per WCAG 2.1.
     */
    fun relativeLuminance(): Double {
        val lr = srgbChannelToLinear(r)
        val lg = srgbChannelToLinear(g)
        val lb = srgbChannelToLinear(b)
        return 0.2126 * lr + 0.7152 * lg + 0.0722 * lb
    }

    /**
     * Formats this color as a lowercase 6-digit CSS hexadecimal color string (e.g., `"#1a2b3c"`).
     *
     * @return Hex color string prefixed with `#`.
     */
    fun toHex(): String {
        val ri = (r.coerceIn(0.0, 1.0) * 255.0).roundToInt()
        val gi = (g.coerceIn(0.0, 1.0) * 255.0).roundToInt()
        val bi = (b.coerceIn(0.0, 1.0) * 255.0).roundToInt()
        return "#${hex2(ri)}${hex2(gi)}${hex2(bi)}"
    }

    companion object {
        private fun srgbChannelToLinear(c: Double): Double {
            val clamped = c.coerceIn(0.0, 1.0)
            return if (clamped <= 0.04045) clamped / 12.92 else ((clamped + 0.055) / 1.055).pow(2.4)
        }

        private fun hex2(v: Int): String {
            val digits = "0123456789abcdef"
            val c = v.coerceIn(0, 255)
            return "${digits[c shr 4]}${digits[c and 0xF]}"
        }
    }
}

/**
 * Perceptual OKLCH color with exact pure-Kotlin conversion to sRGB, WCAG 2.1 contrast ratio,
 * and APCA perceptual lightness contrast (`Lc`).
 *
 * @property l Perceptual lightness in `[0.0, 1.0]`.
 * @property c Chroma (saturation intensity), typically in `[0.0, 0.4]`.
 * @property h Hue angle in degrees (`0.0..360.0`).
 * @property alpha Opacity in `[0.0, 1.0]`; defaults to `1.0` (opaque).
 */
@Serializable
data class Oklch(
    val l: Double,
    val c: Double,
    val h: Double,
    val alpha: Double = 1.0,
) {
    /**
     * Converts OKLCH to sRGB using CSS Color 4 chroma-reduction gamut mapping
     * (binary search on chroma `c` down toward 0 when raw linear RGB falls outside `[0.0, 1.0]`),
     * preserving perceptual lightness `L` and hue `h` rather than clipping channels naively.
     *
     * @return Gamut-mapped [Srgb] representation.
     */
    fun toSrgb(): Srgb {
        val targetL = l.coerceIn(0.0, 1.0)
        if (targetL <= 0.0) return Srgb(0.0, 0.0, 0.0)
        if (targetL >= 1.0) return Srgb(1.0, 1.0, 1.0)

        val safeC = max(0.0, c)
        var (linR, linG, linB) = oklchToLinearRgb(targetL, safeC, h)
        if (safeC > 0.0 && !inLinearGamut(linR, linG, linB)) {
            var lo = 0.0
            var hi = safeC
            val neutral = (targetL * targetL * targetL).coerceIn(0.0, 1.0)
            var bestR = neutral
            var bestG = neutral
            var bestB = neutral
            repeat(40) {
                val mid = (lo + hi) * 0.5
                val (mr, mg, mb) = oklchToLinearRgb(targetL, mid, h)
                if (inLinearGamut(mr, mg, mb)) {
                    lo = mid
                    bestR = mr
                    bestG = mg
                    bestB = mb
                } else {
                    hi = mid
                }
            }
            linR = bestR
            linG = bestG
            linB = bestB
        }

        return Srgb(
            r = linearToSrgb(linR),
            g = linearToSrgb(linG),
            b = linearToSrgb(linB),
        )
    }

    /**
     * Computes the WCAG 2.1 relative luminance of this color after gamut-mapped sRGB conversion.
     *
     * @return Relative luminance in `[0.0, 1.0]`.
     */
    fun relativeLuminance(): Double = toSrgb().relativeLuminance()

    /**
     * Computes the symmetric WCAG 2.1 contrast ratio between `this` and [other] in `[1.0, 21.0]`.
     *
     * @param other Color to compare against.
     * @return WCAG 2.1 contrast ratio (e.g., `4.5` for AA body text, `7.0` for AAA).
     */
    fun contrastRatio(other: Oklch): Double {
        val l1 = relativeLuminance()
        val l2 = other.relativeLuminance()
        val hi = max(l1, l2)
        val lo = min(l1, l2)
        return (hi + 0.05) / (lo + 0.05)
    }

    /**
     * Computes pure-Kotlin APCA (W3 0.0.98G-4g) perceptual lightness contrast `Lc`,
     * treating `this` as foreground/text against [against] as background.
     * Positive `Lc` indicates dark text on light background; negative indicates light on dark.
     *
     * @param against Background [Oklch] color.
     * @return Signed APCA `Lc` contrast score (approximately `-108.0` to `+106.0`).
     */
    fun apcaContrast(against: Oklch): Double {
        val fg = toSrgb()
        val bg = against.toSrgb()

        val yTxtRaw = 0.2126729 * fg.r.coerceIn(0.0, 1.0).pow(2.4) +
            0.7151522 * fg.g.coerceIn(0.0, 1.0).pow(2.4) +
            0.0721750 * fg.b.coerceIn(0.0, 1.0).pow(2.4)
        val yBgRaw = 0.2126729 * bg.r.coerceIn(0.0, 1.0).pow(2.4) +
            0.7151522 * bg.g.coerceIn(0.0, 1.0).pow(2.4) +
            0.0721750 * bg.b.coerceIn(0.0, 1.0).pow(2.4)

        val yTxt = apcaSoftClamp(yTxtRaw)
        val yBg = apcaSoftClamp(yBgRaw)
        if (abs(yBg - yTxt) < 0.0005) return 0.0

        val sapc: Double
        val outputContrast: Double
        if (yBg > yTxt) {
            sapc = (yBg.pow(0.56) - yTxt.pow(0.57)) * 1.14
            outputContrast = if (sapc < 0.1) 0.0 else sapc - 0.027
        } else {
            sapc = (yBg.pow(0.65) - yTxt.pow(0.62)) * 1.14
            outputContrast = if (sapc > -0.1) 0.0 else sapc + 0.027
        }
        return outputContrast * 100.0
    }

    /**
     * Algebraically solves for a perceptual lightness `L` that guarantees
     * `contrastRatio(against) >= minRatio`, preserving perceptual hue while adapting chroma near
     * sRGB gamut poles.
     *
     * @param against Background or reference [Oklch] color to contrast against.
     * @param minRatio Minimum required WCAG 2.1 contrast ratio (defaults to `4.5` for AA text).
     * @return `this` if contrast is already satisfied, otherwise an adjusted [Oklch] meeting [minRatio].
     */
    fun ensureContrast(against: Oklch, minRatio: Double = 4.5): Oklch {
        if (contrastRatio(against) >= minRatio) return this

        val moveLighter = against.relativeLuminance() < 0.18
        var lo = if (moveLighter) max(l, against.l).coerceIn(0.0, 1.0) else 0.0
        var hi = if (moveLighter) 1.0 else min(l, against.l).coerceIn(0.0, 1.0)
        var best = if (moveLighter) copy(l = 0.99, c = min(c, 0.02)) else copy(l = 0.05, c = min(c, 0.02))

        repeat(48) {
            val mid = (lo + hi) / 2.0
            val gamutScale = 1.0 - abs(mid - 0.5) * 1.15
            val candidate = copy(l = mid, c = c * gamutScale.coerceIn(0.08, 1.0))
            if (candidate.contrastRatio(against) >= minRatio) {
                best = candidate
                if (moveLighter) hi = mid else lo = mid
            } else {
                if (moveLighter) lo = mid else hi = mid
            }
        }
        if (best.contrastRatio(against) >= minRatio) return best

        val softFallback = if (moveLighter) Oklch(0.985, 0.005, h, alpha) else Oklch(0.11, 0.01, h, alpha)
        if (softFallback.contrastRatio(against) >= minRatio) return softFallback
        return if (moveLighter) Oklch(1.0, 0.0, h, alpha) else Oklch(0.0, 0.0, h, alpha)
    }

    /**
     * Algebraically solves for a perceptual lightness `L` that guarantees
     * `abs(apcaContrast(against)) >= minAbsLc`, preserving perceptual hue while adapting chroma
     * near sRGB gamut poles and choosing the higher-contrast APCA polarity against [against].
     *
     * @param against Background [Oklch] color to contrast against.
     * @param minAbsLc Minimum required absolute APCA lightness contrast `|Lc|` (defaults to `60.0`).
     * @return `this` if APCA contrast is already satisfied, otherwise an adjusted [Oklch] meeting [minAbsLc].
     * @throws IllegalArgumentException if [minAbsLc] is non-finite or negative.
     */
    fun ensureApcaContrast(against: Oklch, minAbsLc: Double = 60.0): Oklch {
        require(minAbsLc.isFinite() && minAbsLc >= 0.0) {
            "minAbsLc must be finite and >= 0.0, got $minAbsLc"
        }
        if (abs(apcaContrast(against)) >= minAbsLc) return this

        val lightPole = Oklch(1.0, 0.0, h, alpha)
        val darkPole = Oklch(0.0, 0.0, h, alpha)
        val moveLighter = abs(lightPole.apcaContrast(against)) >= abs(darkPole.apcaContrast(against))

        var lo = if (moveLighter) max(l, against.l).coerceIn(0.0, 1.0) else 0.0
        var hi = if (moveLighter) 1.0 else min(l, against.l).coerceIn(0.0, 1.0)
        var best = if (moveLighter) Oklch(0.99, min(c, 0.01), h, alpha) else Oklch(0.05, min(c, 0.01), h, alpha)

        repeat(48) {
            val mid = (lo + hi) / 2.0
            val gamutScale = 1.0 - abs(mid - 0.5) * 1.15
            val candidate = copy(l = mid, c = c * gamutScale.coerceIn(0.08, 1.0))
            if (abs(candidate.apcaContrast(against)) >= minAbsLc) {
                best = candidate
                if (moveLighter) hi = mid else lo = mid
            } else {
                if (moveLighter) lo = mid else hi = mid
            }
        }
        if (abs(best.apcaContrast(against)) >= minAbsLc) return best

        val softFallback = if (moveLighter) Oklch(0.99, 0.005, h, alpha) else Oklch(0.05, 0.005, h, alpha)
        if (abs(softFallback.apcaContrast(against)) >= minAbsLc) return softFallback
        return if (moveLighter) lightPole else darkPole
    }

    /**
     * Formats this color as a CSS Color 4 `oklch(...)` functional notation string.
     *
     * @return CSS `oklch(L% C H)` or `oklch(L% C H / A)` string.
     */
    fun toCss(): String {
        val lPct = ((l.coerceIn(0.0, 1.0) * 1000.0).roundToInt() / 10.0)
        val cFmt = ((c.coerceIn(0.0, 0.4) * 10000.0).roundToInt() / 10000.0)
        val hFmt = ((h * 10.0).roundToInt() / 10.0)
        return if (alpha < 0.999) {
            val aFmt = ((alpha.coerceIn(0.0, 1.0) * 1000.0).roundToInt() / 1000.0)
            "oklch($lPct% $cFmt $hFmt / $aFmt)"
        } else {
            "oklch($lPct% $cFmt $hFmt)"
        }
    }

    companion object {
        private fun oklchToLinearRgb(l: Double, c: Double, h: Double): Triple<Double, Double, Double> {
            val hRad = h * PI / 180.0
            val a = c * cos(hRad)
            val b = c * sin(hRad)

            val lPrime = l + 0.3963377774 * a + 0.2158037573 * b
            val mPrime = l - 0.1055613458 * a - 0.0638541728 * b
            val sPrime = l - 0.0894841775 * a - 1.2914855480 * b

            val l3 = lPrime * lPrime * lPrime
            val m3 = mPrime * mPrime * mPrime
            val s3 = sPrime * sPrime * sPrime

            val linR = +4.0767416621 * l3 - 3.3077115913 * m3 + 0.2309699292 * s3
            val linG = -1.2684380046 * l3 + 2.6097574011 * m3 - 0.3413193965 * s3
            val linB = -0.0041960863 * l3 - 0.7034186147 * m3 + 1.7076147010 * s3
            return Triple(linR, linG, linB)
        }

        private fun inLinearGamut(r: Double, g: Double, b: Double): Boolean =
            r in 0.0..1.0 && g in 0.0..1.0 && b in 0.0..1.0

        private fun apcaSoftClamp(y: Double): Double =
            if (y > 0.022) y else y + (0.022 - y).pow(1.414)

        private fun linearToSrgb(x: Double): Double {
            val c = x.coerceIn(0.0, 1.0)
            return if (c <= 0.0031308) 12.92 * c else 1.055 * c.pow(1.0 / 2.4) - 0.055
        }
    }
}

/**
 * Contrast-paired color set for a semantic [Tone] (badge, button, banner, or tinted surface),
 * including perceptual OKLCH `:hover` and `:active` surface tokens proven legible against [ink].
 *
 * @property surface Resting background OKLCH color of the tinted surface.
 * @property ink Foreground text/icon OKLCH color verified against [surface], [surfaceHover], and [surfaceActive].
 * @property border Accent/outline OKLCH color defining the boundary of the surface.
 * @property surfaceHover Perceptual OKLCH `:hover` surface shifted `+delta` in Dark or `-delta` in Light.
 * @property surfaceActive Perceptual OKLCH `:active` surface shifted `+delta` in Dark or `-delta` in Light.
 */
@Serializable
data class TonePair(
    val surface: Oklch,
    val ink: Oklch,
    val border: Oklch,
    val surfaceHover: Oklch = surface,
    val surfaceActive: Oklch = surface,
)

/**
 * Complete OKLCH color palette for a single [ThemeMode] (dark or light), including perceptual
 * hover/active surface tokens, muted ink, and solid primary CTA fill tokens.
 *
 * @property mode Polarity mode ([ThemeMode.Dark] or [ThemeMode.Light]) represented by this palette.
 * @property canvas Base viewport/document background color.
 * @property surface1 Primary container surface color (cards, sections, toolbars).
 * @property surface2 Secondary nested surface color (inputs, inset strips, wells).
 * @property elevated Highest overlay surface color (dialogs, popovers, drawers).
 * @property borderSubtle Low-emphasis hairline divider and card border color (enforced `>= 3:1` in bordered styles).
 * @property borderStrong High-emphasis control border color meeting UI contrast thresholds.
 * @property inkPrimary Primary body and heading text color (`>= 4.5:1` WCAG and `|Lc| >= 75` APCA).
 * @property inkSecondary Secondary metadata, hint, and label text color (`>= 4.5:1` WCAG and `|Lc| >= 60` APCA).
 * @property focusRing Keyboard `:focus-visible` outline color meeting `>= 3:1` contrast.
 * @property tones Map of every semantic [Tone] (including [Tone.Info]) to its contrast-verified [TonePair].
 * @property inkMuted Muted supporting ink verified `>= 4.5:1` WCAG and `|Lc| >= 60` APCA on primary surfaces.
 * @property brandSolidSurface Vibrant solid primary CTA background surface.
 * @property brandSolidInk High-contrast ink paired with [brandSolidSurface] across resting, hover, and active states.
 * @property brandSolidSurfaceHover Perceptual OKLCH `:hover` state for [brandSolidSurface].
 * @property brandSolidSurfaceActive Perceptual OKLCH `:active` state for [brandSolidSurface].
 * @property surface1Hover Perceptual OKLCH `:hover` state for [surface1].
 * @property surface1Active Perceptual OKLCH `:active` state for [surface1].
 * @property surface2Hover Perceptual OKLCH `:hover` state for [surface2].
 * @property surface2Active Perceptual OKLCH `:active` state for [surface2].
 */
@Serializable
data class ThemePalette(
    val mode: ThemeMode,
    val canvas: Oklch,
    val surface1: Oklch,
    val surface2: Oklch,
    val elevated: Oklch,
    val borderSubtle: Oklch,
    val borderStrong: Oklch,
    val inkPrimary: Oklch,
    val inkSecondary: Oklch,
    val focusRing: Oklch,
    val tones: Map<Tone, TonePair>,
    val inkMuted: Oklch = inkSecondary,
    val brandSolidSurface: Oklch = tones[Tone.Accent]?.surface ?: surface2,
    val brandSolidInk: Oklch = tones[Tone.Accent]?.ink ?: inkPrimary,
    val brandSolidSurfaceHover: Oklch = brandSolidSurface,
    val brandSolidSurfaceActive: Oklch = brandSolidSurface,
    val surface1Hover: Oklch = surface1,
    val surface1Active: Oklch = surface1,
    val surface2Hover: Oklch = surface2,
    val surface2Active: Oklch = surface2,
)

/**
 * Result of auditing a single foreground/background token pair inside a [ThemeSpec].
 *
 * @property mode Theme mode ([ThemeMode.Dark] or [ThemeMode.Light]) where the pair was audited.
 * @property pairName Stable diagnostic name identifying the foreground/background pair.
 * @property foregroundHex Gamut-mapped sRGB hex string of the foreground color.
 * @property backgroundHex Gamut-mapped sRGB hex string of the background color.
 * @property ratio Measured WCAG 2.1 contrast ratio rounded to two decimal places.
 * @property requiredRatio Minimum WCAG 2.1 contrast ratio required to pass.
 * @property passed `true` when [ratio] meets [requiredRatio] and `abs(apcaLc)` meets [requiredApcaLc].
 * @property apcaLc Measured signed APCA `Lc` perceptual contrast rounded to one decimal place.
 * @property requiredApcaLc Minimum absolute APCA `|Lc|` contrast required to pass.
 */
@Serializable
data class ContrastAuditEntry(
    val mode: ThemeMode,
    val pairName: String,
    val foregroundHex: String,
    val backgroundHex: String,
    val ratio: Double,
    val requiredRatio: Double,
    val passed: Boolean,
    val apcaLc: Double = 0.0,
    val requiredApcaLc: Double = 0.0,
)

/**
 * Product-specific OKLCH custom tone palette entry registered on [ThemeSpec.customTones]
 * (for example, pastel note themes, notebook color badges, cycling tag chip palettes, or brand
 * gradient CTAs).
 *
 * All custom tones are audited by [ThemeSpec.auditAllTokenContrasts] against WCAG 2.1 (`>= 4.5:1`)
 * and APCA (`|Lc| >= 60`) contrast thresholds, and synthesized by `CssSynthesizer` into
 * `--blok-ct-<name>-bg`, `--blok-ct-<name>-fg`, `--blok-ct-<name>-border`, `--blok-ct-<name>-accent`,
 * and optional `--blok-ct-<name>-bg-end` / `--blok-ct-<name>-bg-image` CSS custom properties.
 *
 * @property bg Primary resting OKLCH background color (and gradient start stop when [bgGradientEnd] is set).
 * @property fg Foreground text/icon OKLCH color verified legible against [bg] (and [bgGradientEnd] when set).
 * @property border Border/divider OKLCH color paired with this tone.
 * @property accent Accent/highlight/progress-fill OKLCH color paired with this tone.
 * @property bgGradientEnd Optional second OKLCH gradient stop producing a 2-stop CSS `linear-gradient`.
 * @property gradientAngleDeg Angle in degrees for the 2-stop `linear-gradient` (defaults to `180`, top-to-bottom).
 */
@Serializable
data class CustomToneSpec(
    val bg: Oklch,
    val fg: Oklch,
    val border: Oklch,
    val accent: Oklch,
    val bgGradientEnd: Oklch? = null,
    val gradientAngleDeg: Int = 180,
)

/**
 * Complete dual-mode design-system theme specification uniting contrast-verified [dark] and
 * [light] OKLCH [ThemePalette]s with full typography, corner shape, spatial rhythm, elevation,
 * motion, interaction delta, touch-target density, and optional named [customTones] specifications.
 *
 * Construct custom themes via [ThemeSpec.synthesize] or one of the built-in archetype presets
 * ([ThemeSpec.precision], [ThemeSpec.editorial], [ThemeSpec.saasClean], [ThemeSpec.touchKiosk]),
 * then verify accessibility headlessly via [auditAllTokenContrasts].
 *
 * @property name Human-readable theme identifier.
 * @property dark Dark-mode [ThemePalette].
 * @property light Light-mode [ThemePalette].
 * @property targetDensity Default minimum interactive hit-target density preset.
 * @property colors Multi-seed [ColorProfile] used to synthesize the palettes and OKLCH shadows.
 * @property typography [TypographySpec] governing font stacks, modular fluid scale, and measure.
 * @property shape [ShapeProfile] governing corner radii and capsule control adaptation.
 * @property spacing [SpacingSpec] governing spacing steps and container inline max widths.
 * @property surfaceStyle [SurfaceStyle] governing border contrast guarantees and OKLCH shadows.
 * @property borderWidthPx Base border thickness in CSS pixels (`1` or `2`).
 * @property motion [MotionSpec] governing transition durations, easing, and View Transitions.
 * @property interaction [InteractionSpec] governing hover/active lightness shifts and focus rings.
 * @property breakpoints [BreakpointSpec] governing responsive viewport breakpoint thresholds.
 * @property customTones Optional named OKLCH [CustomToneSpec] palettes keyed by valid CSS identifiers
 *   (emitted as `--blok-ct-<name>-*` custom properties and audited for contrast).
 * @throws IllegalArgumentException if [borderWidthPx] is not in `1..2` or any key in [customTones]
 *   is not a valid CSS identifier.
 */
@Serializable
data class ThemeSpec(
    val name: String,
    val dark: ThemePalette,
    val light: ThemePalette,
    val targetDensity: TargetDensity = TargetDensity.Standard,
    val colors: ColorProfile = ColorProfile(),
    val typography: TypographySpec = TypographySpec(),
    val shape: ShapeProfile = ShapeProfile.Rounded,
    val spacing: SpacingSpec = SpacingSpec(),
    val surfaceStyle: SurfaceStyle = SurfaceStyle.SubtleShadow,
    val borderWidthPx: Int = surfaceStyle.defaultBorderWidthPx,
    val motion: MotionSpec = MotionSpec(),
    val interaction: InteractionSpec = InteractionSpec(),
    val breakpoints: BreakpointSpec = BreakpointSpec(),
    val customTones: Map<String, CustomToneSpec> = emptyMap(),
) {
    init {
        require(borderWidthPx in 1..2) {
            "ThemeSpec.borderWidthPx must be in 1..2, got $borderWidthPx"
        }
        for (toneName in customTones.keys) {
            requireValidCssIdent(toneName, "ThemeSpec.customTones key")
        }
    }

    /**
     * Looks up a named [CustomToneSpec] registered in [customTones], or returns `null` if absent.
     *
     * @param name Custom tone identifier.
     * @return Matching [CustomToneSpec], or `null`.
     */
    fun customToneOrNull(name: String): CustomToneSpec? = customTones[name]

    /**
     * Returns the [ThemePalette] corresponding to [mode].
     *
     * @param mode Target color mode.
     * @return [dark] for [ThemeMode.Dark], or [light] for [ThemeMode.Light].
     */
    fun paletteFor(mode: ThemeMode): ThemePalette = when (mode) {
        ThemeMode.Dark -> dark
        ThemeMode.Light -> light
    }

    /**
     * Audits every canonical foreground/background, solid CTA, hover/active surface, focus-ring,
     * border, and semantic tone pair across both [dark] and [light] palettes against WCAG 2.1
     * and APCA contrast criteria.
     *
     * @return Complete list of [ContrastAuditEntry] records for inspection or test assertions.
     */
    fun auditAllTokenContrasts(): List<ContrastAuditEntry> {
        val entries = mutableListOf<ContrastAuditEntry>()
        val requireStrictBorders =
            surfaceStyle == SurfaceStyle.FlatBordered || surfaceStyle == SurfaceStyle.HighContrastBordered
        for (palette in listOf(dark, light)) {
            entries.add(checkPair(palette.mode, "inkPrimary/canvas", palette.inkPrimary, palette.canvas, 4.5, 75.0))
            entries.add(checkPair(palette.mode, "inkPrimary/surface1", palette.inkPrimary, palette.surface1, 4.5, 75.0))
            entries.add(checkPair(palette.mode, "inkPrimary/surface1Hover", palette.inkPrimary, palette.surface1Hover, 4.5, 75.0))
            entries.add(checkPair(palette.mode, "inkPrimary/surface1Active", palette.inkPrimary, palette.surface1Active, 4.5, 75.0))
            entries.add(checkPair(palette.mode, "inkPrimary/surface2", palette.inkPrimary, palette.surface2, 4.5, 75.0))
            entries.add(checkPair(palette.mode, "inkPrimary/surface2Hover", palette.inkPrimary, palette.surface2Hover, 4.5, 75.0))
            entries.add(checkPair(palette.mode, "inkPrimary/surface2Active", palette.inkPrimary, palette.surface2Active, 4.5, 75.0))
            entries.add(checkPair(palette.mode, "inkPrimary/elevated", palette.inkPrimary, palette.elevated, 4.5, 75.0))

            entries.add(checkPair(palette.mode, "inkSecondary/surface1", palette.inkSecondary, palette.surface1, 4.5, 60.0))
            entries.add(checkPair(palette.mode, "inkSecondary/surface2", palette.inkSecondary, palette.surface2, 4.5, 60.0))
            entries.add(checkPair(palette.mode, "inkMuted/surface1", palette.inkMuted, palette.surface1, 4.5, 60.0))
            entries.add(checkPair(palette.mode, "inkMuted/canvas", palette.inkMuted, palette.canvas, 4.5, 60.0))

            entries.add(checkPair(palette.mode, "brandSolid.ink/surface", palette.brandSolidInk, palette.brandSolidSurface, 4.5, 60.0))
            entries.add(checkPair(palette.mode, "brandSolid.ink/surfaceHover", palette.brandSolidInk, palette.brandSolidSurfaceHover, 4.5, 60.0))
            entries.add(checkPair(palette.mode, "brandSolid.ink/surfaceActive", palette.brandSolidInk, palette.brandSolidSurfaceActive, 4.5, 60.0))

            entries.add(checkPair(palette.mode, "focusRing/canvas", palette.focusRing, palette.canvas, 3.0, 30.0))
            entries.add(checkPair(palette.mode, "focusRing/surface1", palette.focusRing, palette.surface1, 3.0, 30.0))
            entries.add(checkPair(palette.mode, "borderStrong/surface1", palette.borderStrong, palette.surface1, 3.0, 30.0))
            if (requireStrictBorders) {
                entries.add(checkPair(palette.mode, "borderSubtle/surface1", palette.borderSubtle, palette.surface1, 3.0, 30.0))
            } else {
                entries.add(checkPair(palette.mode, "borderSubtle/surface1", palette.borderSubtle, palette.surface1, 1.0, 30.0))
            }

            for ((tone, pair) in palette.tones) {
                entries.add(checkPair(palette.mode, "tone.${tone.name}.ink/surface", pair.ink, pair.surface, 4.5, 60.0))
                entries.add(checkPair(palette.mode, "tone.${tone.name}.ink/surfaceHover", pair.ink, pair.surfaceHover, 4.5, 60.0))
                entries.add(checkPair(palette.mode, "tone.${tone.name}.ink/surfaceActive", pair.ink, pair.surfaceActive, 4.5, 60.0))
                entries.add(checkPair(palette.mode, "tone.${tone.name}.border/surface1", pair.border, palette.surface1, 3.0, 30.0))
            }
        }
        for ((toneName, spec) in customTones) {
            val auditMode = if (spec.bg.l >= 0.5) ThemeMode.Light else ThemeMode.Dark
            entries.add(checkPair(auditMode, "customTone.$toneName.fg/bg", spec.fg, spec.bg, 4.5, 60.0))
            spec.bgGradientEnd?.let { endBg ->
                entries.add(checkPair(auditMode, "customTone.$toneName.fg/bgGradientEnd", spec.fg, endBg, 4.5, 60.0))
            }
        }
        return entries
    }

    private fun checkPair(
        mode: ThemeMode,
        name: String,
        fg: Oklch,
        bg: Oklch,
        minRatio: Double,
        minAbsLc: Double = 0.0,
    ): ContrastAuditEntry {
        val rawRatio = fg.contrastRatio(bg)
        val rawApca = fg.apcaContrast(bg)
        val ratio = ((rawRatio * 100.0).roundToInt() / 100.0)
        val apcaLc = ((rawApca * 10.0).roundToInt() / 10.0)
        return ContrastAuditEntry(
            mode = mode,
            pairName = name,
            foregroundHex = fg.toSrgb().toHex(),
            backgroundHex = bg.toSrgb().toHex(),
            ratio = ratio,
            requiredRatio = minRatio,
            passed = rawRatio >= minRatio && abs(rawApca) >= minAbsLc,
            apcaLc = apcaLc,
            requiredApcaLc = minAbsLc,
        )
    }

    companion object {
        /**
         * Backward-compatible factory deriving a contrast-proven Dark & Light OKLCH [ThemeSpec]
         * from primary brand and Cortex seed hues.
         *
         * @param name Human-readable theme name.
         * @param brandHue OKLCH hue angle in degrees (`0.0..360.0`) for neutral tinting, [Tone.Accent], and solid CTA tokens.
         * @param cortexHue OKLCH hue angle in degrees (`0.0..360.0`) for [Tone.Cortex] telemetry surfaces.
         * @param targetDensity Minimum interactive target density preset for the theme.
         * @return Synthesized dual-mode [ThemeSpec].
         */
        fun synthesize(
            name: String = "Blok Precision",
            brandHue: Double = 250.0,
            cortexHue: Double = 305.0,
            targetDensity: TargetDensity = TargetDensity.Standard,
        ): ThemeSpec = synthesize(
            name = name,
            colors = ColorProfile(
                brandHue = brandHue,
                neutralHue = brandHue,
                cortexHue = cortexHue,
            ),
            targetDensity = targetDensity,
        )

        /**
         * Full multi-dimensional design-system factory synthesizing Dark & Light OKLCH palettes
         * verified against both WCAG 2.1 ([Oklch.ensureContrast]) and W3 APCA
         * ([Oklch.ensureApcaContrast]) across all neutral surfaces, hover/active state tokens,
         * solid brand CTAs, borders, and semantic tones (including distinct [Tone.Info]).
         *
         * @param name Human-readable theme name.
         * @param colors Multi-seed [ColorProfile] driving neutral chroma, surface step, and semantic hues.
         * @param typography [TypographySpec] driving font stacks, fluid type scale, and measure.
         * @param shape [ShapeProfile] driving corner radii and capsule control adaptation.
         * @param spacing [SpacingSpec] driving spacing steps and container widths.
         * @param surfaceStyle [SurfaceStyle] driving border contrast floors and OKLCH-tinted shadows.
         * @param motion [MotionSpec] driving transition durations, easing, and View Transitions.
         * @param interaction [InteractionSpec] driving hover/active lightness shifts and focus rings.
         * @param targetDensity Minimum interactive target density preset (`>= 24px` floor enforced).
         * @param borderWidthPx Base border width in pixels (`1..2`, defaulting to [SurfaceStyle.defaultBorderWidthPx]).
         * @param breakpoints [BreakpointSpec] governing responsive viewport breakpoint thresholds.
         * @param customTones Optional named OKLCH [CustomToneSpec] palettes synthesized into `--blok-ct-*` tokens.
         * @return Verified dual-mode [ThemeSpec].
         */
        fun synthesize(
            name: String = "Blok Precision",
            colors: ColorProfile = ColorProfile(),
            typography: TypographySpec = TypographySpec(),
            shape: ShapeProfile = ShapeProfile.Rounded,
            spacing: SpacingSpec = SpacingSpec(),
            surfaceStyle: SurfaceStyle = SurfaceStyle.SubtleShadow,
            motion: MotionSpec = MotionSpec(),
            interaction: InteractionSpec = InteractionSpec(),
            targetDensity: TargetDensity = TargetDensity.Standard,
            borderWidthPx: Int = surfaceStyle.defaultBorderWidthPx,
            breakpoints: BreakpointSpec = BreakpointSpec(),
            customTones: Map<String, CustomToneSpec> = emptyMap(),
        ): ThemeSpec {
            val dark = buildPalette(ThemeMode.Dark, colors, surfaceStyle, interaction)
            val light = buildPalette(ThemeMode.Light, colors, surfaceStyle, interaction)
            return ThemeSpec(
                name = name,
                dark = dark,
                light = light,
                targetDensity = targetDensity,
                colors = colors,
                typography = typography,
                shape = shape,
                spacing = spacing,
                surfaceStyle = surfaceStyle,
                borderWidthPx = borderWidthPx,
                motion = motion,
                interaction = interaction,
                breakpoints = breakpoints,
                customTones = customTones,
            )
        }

        /**
         * Technical operations archetype preset: crisp brand-tinted slate neutrals, bordered
         * flat cards (`>= 3:1` borders), compact modular headings, and rapid micro-interactions.
         *
         * @param name Human-readable theme name.
         * @param brandHue Brand OKLCH hue angle (defaults to `250.0` technical cobalt).
         * @param cortexHue Agent/Cortex OKLCH hue angle (defaults to `305.0`).
         * @param targetDensity Interactive target density preset (defaults to [TargetDensity.Standard]).
         * @return Synthesized Precision [ThemeSpec].
         */
        fun precision(
            name: String = "Blok Precision",
            brandHue: Double = 250.0,
            cortexHue: Double = 305.0,
            targetDensity: TargetDensity = TargetDensity.Standard,
        ): ThemeSpec = synthesize(
            name = name,
            colors = ColorProfile(
                brandHue = brandHue,
                neutralHue = brandHue,
                neutralChromaScale = 1.0,
                surfaceContrastStep = 0.045,
                infoHue = 225.0,
                cortexHue = cortexHue,
            ),
            typography = TypographySpec(
                scale = TypeScale.MinorThird,
                headingWeight = 700,
                headingTracking = "-0.02em",
                lineMeasureCh = 68,
            ),
            shape = ShapeProfile.Rounded,
            spacing = SpacingSpec(
                baseUnitRem = 0.25,
                densityScale = 1.0,
                pageMaxInline = Rem(88.0),
                proseMaxInline = Ch(68.0),
                sidebarInline = Rem(16.0),
            ),
            surfaceStyle = SurfaceStyle.FlatBordered,
            motion = MotionSpec(fastMs = 100, normalMs = 160, emphasizedMs = 240),
            interaction = InteractionSpec(),
            targetDensity = targetDensity,
        )

        /**
         * Editorial publication archetype preset: warm paper-tinted neutrals, serif display
         * headings on a [TypeScale.PerfectFourth] scale, crisp architectural corners, and a
         * generous reading measure.
         *
         * @param name Human-readable theme name.
         * @param brandHue Accent ink OKLCH hue angle (defaults to `28.0` warm terracotta).
         * @param neutralHue Paper neutral OKLCH hue angle (defaults to `75.0` warm parchment).
         * @param targetDensity Interactive target density preset (defaults to [TargetDensity.Standard]).
         * @return Synthesized Editorial [ThemeSpec].
         */
        fun editorial(
            name: String = "Blok Editorial",
            brandHue: Double = 28.0,
            neutralHue: Double = 75.0,
            targetDensity: TargetDensity = TargetDensity.Standard,
        ): ThemeSpec = synthesize(
            name = name,
            colors = ColorProfile(
                brandHue = brandHue,
                neutralHue = neutralHue,
                neutralChromaScale = 0.35,
                surfaceContrastStep = 0.04,
                infoHue = 225.0,
                cortexHue = 305.0,
            ),
            typography = TypographySpec(
                fontSans = """"Inter", ui-sans-serif, system-ui, -apple-system, sans-serif""",
                fontDisplay = """"Newsreader", "Iowan Old Style", "Palatino Linotype", Georgia, serif""",
                baseSizeRem = 1.0625,
                scale = TypeScale.PerfectFourth,
                headingWeight = 600,
                headingTracking = "-0.015em",
                lineMeasureCh = 72,
            ),
            shape = ShapeProfile.Crisp,
            spacing = SpacingSpec(
                baseUnitRem = 0.25,
                densityScale = 1.1,
                pageMaxInline = Rem(76.0),
                proseMaxInline = Ch(72.0),
                sidebarInline = Rem(15.0),
            ),
            surfaceStyle = SurfaceStyle.FlatBordered,
            motion = MotionSpec(fastMs = 120, normalMs = 220, emphasizedMs = 340),
            interaction = InteractionSpec(hoverLightnessDelta = 0.03, activeLightnessDelta = 0.055),
            targetDensity = targetDensity,
        )

        /**
         * Clean SaaS product archetype preset: pure achromatic neutrals (`neutralChromaScale = 0.0`),
         * high-chroma solid brand CTAs, rounded corners, and subtle OKLCH-tinted elevation shadows.
         *
         * @param name Human-readable theme name.
         * @param brandHue Brand CTA OKLCH hue angle (defaults to `258.0` vibrant indigo).
         * @param infoHue Informational callout OKLCH hue angle (defaults to `220.0`).
         * @param targetDensity Interactive target density preset (defaults to [TargetDensity.Standard]).
         * @return Synthesized SaaS Clean [ThemeSpec].
         */
        fun saasClean(
            name: String = "Blok SaaS Clean",
            brandHue: Double = 258.0,
            infoHue: Double = 220.0,
            targetDensity: TargetDensity = TargetDensity.Standard,
        ): ThemeSpec = synthesize(
            name = name,
            colors = ColorProfile(
                brandHue = brandHue,
                neutralHue = brandHue,
                neutralChromaScale = 0.0,
                surfaceContrastStep = 0.045,
                infoHue = infoHue,
                cortexHue = 300.0,
            ),
            typography = TypographySpec(
                fontSans = """"Inter", ui-sans-serif, system-ui, -apple-system, sans-serif""",
                fontDisplay = """"Plus Jakarta Sans", "Inter", ui-sans-serif, system-ui, sans-serif""",
                baseSizeRem = 1.0,
                scale = TypeScale.MajorThird,
                headingWeight = 700,
                headingTracking = "-0.025em",
                lineMeasureCh = 66,
            ),
            shape = ShapeProfile.Rounded,
            spacing = SpacingSpec(
                baseUnitRem = 0.25,
                densityScale = 1.0,
                pageMaxInline = Rem(84.0),
                proseMaxInline = Ch(66.0),
                sidebarInline = Rem(16.0),
            ),
            surfaceStyle = SurfaceStyle.SubtleShadow,
            motion = MotionSpec(fastMs = 100, normalMs = 180, emphasizedMs = 280),
            interaction = InteractionSpec(),
            targetDensity = targetDensity,
        )

        /**
         * Touch kiosk and high-visibility archetype preset: [TargetDensity.Comfortable] (`44px`
         * minimum targets), [ShapeProfile.PillControls] capsule controls, and
         * [SurfaceStyle.HighContrastBordered] (`2px`, `>= 3:1` borders).
         *
         * @param name Human-readable theme name.
         * @param brandHue Brand OKLCH hue angle (defaults to `230.0` high-visibility cobalt).
         * @param cortexHue Agent/Cortex OKLCH hue angle (defaults to `305.0`).
         * @return Synthesized Touch Kiosk [ThemeSpec].
         */
        fun touchKiosk(
            name: String = "Blok Touch Kiosk",
            brandHue: Double = 230.0,
            cortexHue: Double = 305.0,
        ): ThemeSpec = synthesize(
            name = name,
            colors = ColorProfile(
                brandHue = brandHue,
                neutralHue = brandHue,
                neutralChromaScale = 0.25,
                surfaceContrastStep = 0.055,
                infoHue = 210.0,
                cortexHue = cortexHue,
            ),
            typography = TypographySpec(
                baseSizeRem = 1.125,
                scale = TypeScale.MajorThird,
                headingWeight = 700,
                headingTracking = "-0.01em",
                lineMeasureCh = 60,
            ),
            shape = ShapeProfile.PillControls,
            spacing = SpacingSpec(
                baseUnitRem = 0.25,
                densityScale = 1.2,
                pageMaxInline = Rem(80.0),
                proseMaxInline = Ch(60.0),
                sidebarInline = Rem(18.0),
            ),
            surfaceStyle = SurfaceStyle.HighContrastBordered,
            borderWidthPx = 2,
            motion = MotionSpec(fastMs = 90, normalMs = 150, emphasizedMs = 220),
            interaction = InteractionSpec(
                hoverLightnessDelta = 0.045,
                activeLightnessDelta = 0.08,
                focusRingWidthPx = 4,
                focusRingOffsetPx = 4,
            ),
            targetDensity = TargetDensity.Comfortable,
        )

        private fun buildPalette(
            mode: ThemeMode,
            colors: ColorProfile,
            surfaceStyle: SurfaceStyle,
            interaction: InteractionSpec,
        ): ThemePalette {
            val isDark = mode == ThemeMode.Dark
            val nHue = colors.neutralHue
            val nScale = colors.neutralChromaScale
            val step = colors.surfaceContrastStep
            val hoverDelta = interaction.hoverLightnessDelta
            val activeDelta = interaction.activeLightnessDelta

            val canvas = if (isDark) {
                Oklch(0.155, 0.015 * nScale, nHue)
            } else {
                Oklch(0.975, 0.008 * nScale, nHue)
            }
            val surface1 = if (isDark) {
                Oklch((0.155 + step).coerceIn(0.17, 0.28), 0.018 * nScale, nHue)
            } else {
                Oklch(0.995, 0.004 * nScale, nHue)
            }
            val surface2 = if (isDark) {
                Oklch((0.155 + step * 2.0).coerceIn(0.20, 0.34), 0.022 * nScale, nHue)
            } else {
                Oklch((0.995 - step).coerceIn(0.86, 0.96), 0.010 * nScale, nHue)
            }
            val elevated = if (isDark) {
                Oklch((0.155 + step * 2.8).coerceIn(0.22, 0.38), 0.024 * nScale, nHue)
            } else {
                Oklch(1.0, 0.002 * nScale, nHue)
            }

            val surface1Hover = shiftSurface(surface1, isDark, hoverDelta)
            val surface1Active = shiftSurface(surface1, isDark, activeDelta)
            val surface2Hover = shiftSurface(surface2, isDark, hoverDelta)
            val surface2Active = shiftSurface(surface2, isDark, activeDelta)

            val requireStrictBorders =
                surfaceStyle == SurfaceStyle.FlatBordered || surfaceStyle == SurfaceStyle.HighContrastBordered
            val borderSubtleSeed = if (isDark) {
                Oklch(0.42, 0.025 * nScale, nHue)
            } else {
                Oklch(0.79, 0.015 * nScale, nHue)
            }
            val borderSubtle = if (requireStrictBorders) {
                borderSubtleSeed.ensureBothContrasts(surface1, minWcag = 3.0, minAbsLc = 30.0)
            } else {
                borderSubtleSeed.ensureApcaContrast(surface1, minAbsLc = 30.0)
            }
            val borderStrongSeed = if (isDark) {
                Oklch(max(0.66, borderSubtle.l + 0.06).coerceAtMost(0.85), 0.04 * nScale, nHue)
            } else {
                Oklch(min(0.55, borderSubtle.l - 0.12).coerceAtLeast(0.25), 0.03 * nScale, nHue)
            }
            val borderStrong = borderStrongSeed.ensureBothContrasts(surface1, minWcag = 3.2, minAbsLc = 38.0)

            val neutralSurfaces = listOf(
                canvas,
                surface1,
                surface1Hover,
                surface1Active,
                surface2,
                surface2Hover,
                surface2Active,
                elevated,
            )
            var inkPrimary = if (isDark) {
                Oklch(0.95, 0.01 * nScale, nHue)
            } else {
                Oklch(0.18, 0.02 * nScale, nHue)
            }
            for (bg in neutralSurfaces) {
                inkPrimary = inkPrimary.ensureBothContrasts(bg, minWcag = 7.0, minAbsLc = 75.0)
            }

            var inkSecondary = if (isDark) {
                Oklch(0.79, 0.02 * nScale, nHue)
            } else {
                Oklch(0.38, 0.025 * nScale, nHue)
            }
            for (bg in listOf(canvas, surface1, surface1Hover, surface2, surface2Hover)) {
                inkSecondary = inkSecondary.ensureBothContrasts(bg, minWcag = 4.8, minAbsLc = 60.0)
            }

            var inkMuted = if (isDark) {
                Oklch(0.73, 0.015 * nScale, nHue)
            } else {
                Oklch(0.44, 0.018 * nScale, nHue)
            }
            for (bg in listOf(canvas, surface1, surface2)) {
                inkMuted = inkMuted.ensureBothContrasts(bg, minWcag = 4.5, minAbsLc = 60.0)
            }

            val focusRing = (if (isDark) Oklch(0.76, 0.17, 200.0) else Oklch(0.48, 0.19, 255.0))
                .ensureBothContrasts(surface1, minWcag = 4.5, minAbsLc = 35.0)
                .ensureBothContrasts(canvas, minWcag = 3.5, minAbsLc = 30.0)

            // Vibrant solid primary CTA surface + hover/active + contrast-proven ink
            val solidBaseL = if (isDark) {
                min(0.48, 0.54 - activeDelta).coerceIn(0.32, 0.48)
            } else {
                0.49
            }
            var brandSolidSurface = Oklch(solidBaseL, 0.17, colors.brandHue)
            var brandSolidHover = shiftSurface(brandSolidSurface, isDark, hoverDelta)
            var brandSolidActive = shiftSurface(brandSolidSurface, isDark, activeDelta)
            var brandSolidInk = solveBrandSolidInk(
                brandHue = colors.brandHue,
                resting = brandSolidSurface,
                hover = brandSolidHover,
                active = brandSolidActive,
            )
            if (!passesBrandSolidStates(brandSolidInk, brandSolidSurface, brandSolidHover, brandSolidActive)) {
                brandSolidSurface = Oklch(0.40, 0.16, colors.brandHue)
                brandSolidHover = shiftSurface(brandSolidSurface, isDark, min(hoverDelta, 0.04))
                brandSolidActive = shiftSurface(brandSolidSurface, isDark, min(activeDelta, 0.07))
                brandSolidInk = solveBrandSolidInk(
                    brandHue = colors.brandHue,
                    resting = brandSolidSurface,
                    hover = brandSolidHover,
                    active = brandSolidActive,
                )
            }

            fun tonePair(hue: Double, chroma: Double): TonePair {
                val surf = if (isDark) {
                    Oklch(0.27, chroma * 0.55, hue)
                } else {
                    Oklch(0.92, chroma * 0.45, hue)
                }
                val surfHover = shiftSurface(surf, isDark, hoverDelta)
                val surfActive = shiftSurface(surf, isDark, activeDelta)
                val inkSeed = if (isDark) {
                    Oklch(0.90, chroma * 0.55, hue)
                } else {
                    Oklch(0.30, chroma * 0.85, hue)
                }
                // Solve against resting (|Lc| >= 75 for body copy in banners/cards) plus hover/active (>= 60).
                val ink = inkSeed
                    .ensureBothContrasts(surf, minWcag = 5.0, minAbsLc = 75.0)
                    .ensureBothContrasts(surfHover, minWcag = 4.5, minAbsLc = 60.0)
                    .ensureBothContrasts(surfActive, minWcag = 4.5, minAbsLc = 60.0)
                val border = Oklch(0.55, chroma * 0.8, hue)
                    .ensureBothContrasts(surface1, minWcag = 3.0, minAbsLc = 30.0)
                return TonePair(
                    surface = surf,
                    ink = ink,
                    border = border,
                    surfaceHover = surfHover,
                    surfaceActive = surfActive,
                )
            }

            val neutralInk = inkPrimary
                .ensureBothContrasts(surface2, minWcag = 5.0, minAbsLc = 75.0)
                .ensureBothContrasts(surface2Hover, minWcag = 4.5, minAbsLc = 60.0)
                .ensureBothContrasts(surface2Active, minWcag = 4.5, minAbsLc = 60.0)

            val tones = mapOf(
                Tone.Neutral to TonePair(
                    surface = surface2,
                    ink = neutralInk,
                    border = borderStrong,
                    surfaceHover = surface2Hover,
                    surfaceActive = surface2Active,
                ),
                Tone.Accent to tonePair(colors.brandHue, 0.16),
                Tone.Info to tonePair(colors.infoHue, 0.15),
                Tone.Success to tonePair(colors.successHue, 0.15),
                Tone.Warning to tonePair(colors.warningHue, 0.14),
                Tone.Danger to tonePair(colors.dangerHue, 0.18),
                Tone.Cortex to tonePair(colors.cortexHue, 0.17),
            )

            return ThemePalette(
                mode = mode,
                canvas = canvas,
                surface1 = surface1,
                surface2 = surface2,
                elevated = elevated,
                borderSubtle = borderSubtle,
                borderStrong = borderStrong,
                inkPrimary = inkPrimary,
                inkSecondary = inkSecondary,
                focusRing = focusRing,
                tones = tones,
                inkMuted = inkMuted,
                brandSolidSurface = brandSolidSurface,
                brandSolidInk = brandSolidInk,
                brandSolidSurfaceHover = brandSolidHover,
                brandSolidSurfaceActive = brandSolidActive,
                surface1Hover = surface1Hover,
                surface1Active = surface1Active,
                surface2Hover = surface2Hover,
                surface2Active = surface2Active,
            )
        }

        private fun shiftSurface(base: Oklch, isDark: Boolean, delta: Double): Oklch {
            val shiftedL = if (isDark) base.l + delta else base.l - delta
            return base.copy(l = shiftedL.coerceIn(0.0, 1.0))
        }

        private fun Oklch.ensureBothContrasts(
            against: Oklch,
            minWcag: Double,
            minAbsLc: Double,
        ): Oklch = this
            .ensureContrast(against, minWcag)
            .ensureApcaContrast(against, minAbsLc)
            .ensureContrast(against, minWcag)

        private fun solveBrandSolidInk(
            brandHue: Double,
            resting: Oklch,
            hover: Oklch,
            active: Oklch,
        ): Oklch {
            val states = listOf(resting, hover, active)
            var lightCandidate = Oklch(0.985, 0.006, brandHue)
            var darkCandidate = Oklch(0.14, 0.015, brandHue)
            for (bg in states) {
                lightCandidate = lightCandidate.ensureBothContrasts(bg, minWcag = 4.5, minAbsLc = 60.0)
                darkCandidate = darkCandidate.ensureBothContrasts(bg, minWcag = 4.5, minAbsLc = 60.0)
            }
            val lightMinWcag = states.minOf { lightCandidate.contrastRatio(it) }
            val darkMinWcag = states.minOf { darkCandidate.contrastRatio(it) }
            val lightMinLc = states.minOf { abs(lightCandidate.apcaContrast(it)) }
            val darkMinLc = states.minOf { abs(darkCandidate.apcaContrast(it)) }

            val lightPasses = lightMinWcag >= 4.5 && lightMinLc >= 60.0
            val darkPasses = darkMinWcag >= 4.5 && darkMinLc >= 60.0
            return when {
                lightPasses && !darkPasses -> lightCandidate
                darkPasses && !lightPasses -> darkCandidate
                lightMinWcag >= darkMinWcag -> lightCandidate
                else -> darkCandidate
            }
        }

        private fun passesBrandSolidStates(
            ink: Oklch,
            resting: Oklch,
            hover: Oklch,
            active: Oklch,
        ): Boolean = listOf(resting, hover, active).all { bg ->
            ink.contrastRatio(bg) >= 4.5 && abs(ink.apcaContrast(bg)) >= 60.0
        }
    }
}
