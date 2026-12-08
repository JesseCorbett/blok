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

    /** Primary brand highlight and interactive call-to-action tone. */
    Accent,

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
        var lo = if (moveLighter) l.coerceIn(0.0, 1.0) else 0.0
        var hi = if (moveLighter) 1.0 else l.coerceIn(0.0, 1.0)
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
        return if (best.contrastRatio(against) >= minRatio) {
            best
        } else {
            if (moveLighter) Oklch(0.985, 0.005, h, alpha) else Oklch(0.11, 0.01, h, alpha)
        }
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
 * Contrast-paired color triad for a semantic [Tone] (badge, button, banner, or tinted surface).
 *
 * @property surface Background OKLCH color of the tinted surface.
 * @property ink Foreground text/icon OKLCH color paired against [surface].
 * @property border Accent/outline OKLCH color defining the boundary of the surface.
 */
@Serializable
data class TonePair(
    val surface: Oklch,
    val ink: Oklch,
    val border: Oklch,
)

/**
 * Complete OKLCH color palette for a single [ThemeMode] (dark or light).
 *
 * @property mode Polarity mode ([ThemeMode.Dark] or [ThemeMode.Light]) represented by this palette.
 * @property canvas Base viewport/document background color.
 * @property surface1 Primary container surface color (cards, sections, toolbars).
 * @property surface2 Secondary nested surface color (inputs, inset strips, wells).
 * @property elevated Highest overlay surface color (dialogs, popovers, drawers).
 * @property borderSubtle Low-emphasis hairline divider and card border color.
 * @property borderStrong High-emphasis control border color meeting UI contrast thresholds.
 * @property inkPrimary Primary body and heading text color.
 * @property inkSecondary Secondary metadata, hint, and muted label text color.
 * @property focusRing Keyboard `:focus-visible` outline color meeting >= 3:1 contrast.
 * @property tones Map of every semantic [Tone] to its contrast-verified [TonePair].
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
 * @property passed `true` when [ratio] is greater than or equal to [requiredRatio].
 * @property apcaLc Measured signed APCA `Lc` perceptual contrast rounded to one decimal place.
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
)

/**
 * Complete dual-mode design-system theme specification containing contrast-verified [dark] and
 * [light] [ThemePalette]s and a default [targetDensity].
 *
 * Construct custom themes via [ThemeSpec.synthesize] or directly with hand-tuned OKLCH palettes,
 * then verify accessibility headlessly via [auditAllTokenContrasts].
 *
 * @property name Human-readable theme identifier.
 * @property dark Dark-mode [ThemePalette].
 * @property light Light-mode [ThemePalette].
 * @property targetDensity Default minimum interactive hit-target density preset.
 */
@Serializable
data class ThemeSpec(
    val name: String,
    val dark: ThemePalette,
    val light: ThemePalette,
    val targetDensity: TargetDensity = TargetDensity.Standard,
) {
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
     * Audits every canonical foreground/background and focus-ring token pair across both [dark]
     * and [light] palettes against WCAG 2.1 and APCA contrast criteria.
     *
     * @return Complete list of [ContrastAuditEntry] records for inspection or test assertions.
     */
    fun auditAllTokenContrasts(): List<ContrastAuditEntry> {
        val entries = mutableListOf<ContrastAuditEntry>()
        for (palette in listOf(dark, light)) {
            entries.add(checkPair(palette.mode, "inkPrimary/canvas", palette.inkPrimary, palette.canvas, 4.5))
            entries.add(checkPair(palette.mode, "inkPrimary/surface1", palette.inkPrimary, palette.surface1, 4.5))
            entries.add(checkPair(palette.mode, "inkPrimary/surface2", palette.inkPrimary, palette.surface2, 4.5))
            entries.add(checkPair(palette.mode, "inkSecondary/surface1", palette.inkSecondary, palette.surface1, 4.5))
            entries.add(checkPair(palette.mode, "inkSecondary/surface2", palette.inkSecondary, palette.surface2, 4.5))
            entries.add(checkPair(palette.mode, "focusRing/canvas", palette.focusRing, palette.canvas, 3.0))
            entries.add(checkPair(palette.mode, "focusRing/surface1", palette.focusRing, palette.surface1, 3.0))
            for ((tone, pair) in palette.tones) {
                entries.add(checkPair(palette.mode, "tone.${tone.name}.ink/surface", pair.ink, pair.surface, 4.5))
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
    ): ContrastAuditEntry {
        val ratio = ((fg.contrastRatio(bg) * 100.0).roundToInt() / 100.0)
        val apcaLc = ((fg.apcaContrast(bg) * 10.0).roundToInt() / 10.0)
        return ContrastAuditEntry(
            mode = mode,
            pairName = name,
            foregroundHex = fg.toSrgb().toHex(),
            backgroundHex = bg.toSrgb().toHex(),
            ratio = ratio,
            requiredRatio = minRatio,
            passed = ratio >= minRatio,
            apcaLc = apcaLc,
        )
    }

    companion object {
        /**
         * Derives a mathematically contrast-proven Dark & Light OKLCH [ThemeSpec] from seed hues,
         * solving lightness via [Oklch.ensureContrast] so all standard text, focus-ring, and
         * semantic tone pairs pass WCAG 2.1 contrast thresholds.
         *
         * @param name Human-readable theme name.
         * @param brandHue OKLCH hue angle in degrees (`0.0..360.0`) for neutral tinting and [Tone.Accent].
         * @param cortexHue OKLCH hue angle in degrees (`0.0..360.0`) for [Tone.Cortex] telemetry surfaces.
         * @param targetDensity Minimum interactive target density preset for the theme.
         * @return Synthesized dual-mode [ThemeSpec].
         */
        fun synthesize(
            name: String = "Blok Precision",
            brandHue: Double = 250.0,
            cortexHue: Double = 305.0,
            targetDensity: TargetDensity = TargetDensity.Standard,
        ): ThemeSpec {
            val dark = buildPalette(ThemeMode.Dark, brandHue, cortexHue)
            val light = buildPalette(ThemeMode.Light, brandHue, cortexHue)
            return ThemeSpec(name = name, dark = dark, light = light, targetDensity = targetDensity)
        }

        private fun buildPalette(mode: ThemeMode, brandHue: Double, cortexHue: Double): ThemePalette {
            val isDark = mode == ThemeMode.Dark
            val canvas = if (isDark) Oklch(0.155, 0.015, brandHue) else Oklch(0.975, 0.008, brandHue)
            val surface1 = if (isDark) Oklch(0.205, 0.018, brandHue) else Oklch(0.995, 0.004, brandHue)
            val surface2 = if (isDark) Oklch(0.250, 0.022, brandHue) else Oklch(0.945, 0.010, brandHue)
            val elevated = if (isDark) Oklch(0.285, 0.024, brandHue) else Oklch(1.0, 0.002, brandHue)

            val borderSubtle = if (isDark) Oklch(0.35, 0.025, brandHue) else Oklch(0.84, 0.015, brandHue)
            val borderStrong = (if (isDark) Oklch(0.56, 0.04, brandHue) else Oklch(0.52, 0.03, brandHue))
                .ensureContrast(surface1, 3.0)

            val inkPrimary = (if (isDark) Oklch(0.95, 0.01, brandHue) else Oklch(0.18, 0.02, brandHue))
                .ensureContrast(surface2, 7.0)
            val inkSecondary = (if (isDark) Oklch(0.79, 0.02, brandHue) else Oklch(0.38, 0.025, brandHue))
                .ensureContrast(surface2, 4.8)
            val focusRing = (if (isDark) Oklch(0.76, 0.17, 200.0) else Oklch(0.48, 0.19, 255.0))
                .ensureContrast(surface1, 4.5)
                .ensureContrast(canvas, 3.5)

            fun tonePair(hue: Double, chroma: Double): TonePair {
                val surf = if (isDark) Oklch(0.27, chroma * 0.55, hue) else Oklch(0.92, chroma * 0.45, hue)
                val inkSeed = if (isDark) Oklch(0.88, chroma * 0.6, hue) else Oklch(0.32, chroma * 0.85, hue)
                val ink = inkSeed.ensureContrast(surf, 5.0)
                val border = (if (isDark) Oklch(0.55, chroma * 0.8, hue) else Oklch(0.55, chroma * 0.8, hue))
                    .ensureContrast(surface1, 3.0)
                return TonePair(surface = surf, ink = ink, border = border)
            }

            val tones = mapOf(
                Tone.Neutral to TonePair(
                    surface = surface2,
                    ink = inkPrimary.ensureContrast(surface2, 5.0),
                    border = borderStrong,
                ),
                Tone.Accent to tonePair(brandHue, 0.16),
                Tone.Success to tonePair(150.0, 0.15),
                Tone.Warning to tonePair(75.0, 0.14),
                Tone.Danger to tonePair(25.0, 0.18),
                Tone.Cortex to tonePair(cortexHue, 0.17),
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
            )
        }
    }
}
