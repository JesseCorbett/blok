package dev.blok.docs

import dev.blok.BlokInternal
import dev.blok.runtime.BlokSession
import dev.blok.runtime.browser.SurgicalDomMount
import dev.blok.runtime.browser.asDomElement
import dev.blok.runtime.browser.platformDomAdapter
import dev.blok.runtime.flight.RuntimeMode
import dev.blok.style.ColorProfile
import dev.blok.style.CssSynthesizer
import dev.blok.style.ShapeProfile
import dev.blok.style.SurfaceStyle
import dev.blok.style.TargetDensity
import dev.blok.style.ThemeMode
import dev.blok.style.ThemePalette
import dev.blok.style.ThemeSpec
import dev.blok.style.TypeScale
import dev.blok.style.TypographySpec
import org.w3c.dom.HTMLElement
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

internal val DocsAppletTheme: ThemeSpec = ThemeSpec.synthesize(
    name = "Blok Signal",
    colors = ColorProfile(
        brandHue = 30.0,
        neutralHue = 270.0,
        neutralChromaScale = 0.75,
        surfaceContrastStep = 0.048,
        infoHue = 252.0,
        cortexHue = 290.0,
    ),
    typography = TypographySpec(
        scale = TypeScale.MinorThird,
        headingWeight = 700,
        headingTracking = "-0.025em",
        lineMeasureCh = 68,
    ),
    shape = ShapeProfile.Rounded,
    surfaceStyle = SurfaceStyle.FlatBordered,
    targetDensity = TargetDensity.Standard,
)

internal interface MountedApplet {
    fun setThemeMode(mode: ThemeMode)
    fun dispose()
}

internal fun <Store, I : Any, E : Any> mountAppletSession(
    hostEl: HTMLElement,
    session: BlokSession<Store, I, E>,
    onSetThemeMode: (ThemeMode) -> Unit,
    onDisposeExtra: () -> Unit = {},
): MountedApplet {
    val dom = platformDomAdapter()
    val hostDom = hostEl.asDomElement()
    val mount = SurgicalDomMount(
        session = session,
        host = hostDom,
        dom = dom,
        manageDocumentGlobals = false,
        themeHostElement = hostDom,
    )
    mount.mount(onToggleCortex = null, runtimeMode = RuntimeMode.Production)
    return object : MountedApplet {
        override fun setThemeMode(mode: ThemeMode) {
            onSetThemeMode(mode)
        }

        override fun dispose() {
            onDisposeExtra()
            mount.dispose()
        }
    }
}

@OptIn(BlokInternal::class)
internal fun buildEmbeddedAppletCss(theme: ThemeSpec, activeMode: ThemeMode): String {
    val baseCss = CssSynthesizer.synthesize(theme)
    val darkVars = emitScopedPaletteVars(theme.dark)
    val lightVars = emitScopedPaletteVars(theme.light)
    val activeVars = if (activeMode == ThemeMode.Dark) darkVars else lightVars
    val activeScheme = if (activeMode == ThemeMode.Dark) "dark" else "light"
    return buildString(baseCss.length + 2048) {
        appendLine(baseCss)
        appendLine()
        appendLine("@layer blok.surfaces {")
        appendLine("  [data-blok-applet] {")
        appendLine("    display: block;")
        appendLine("    inline-size: 100%;")
        appendLine("    min-inline-size: 0;")
        appendLine("    color-scheme: $activeScheme;")
        appendLine(activeVars)
        appendLine("  }")
        appendLine("  [data-blok-applet] .blok-shell {")
        appendLine("    min-block-size: auto;")
        appendLine("    display: block;")
        appendLine("    background: var(--blok-canvas);")
        appendLine("    color: var(--blok-ink-primary);")
        appendLine("    border: 1px solid var(--blok-border-subtle);")
        appendLine("    border-radius: var(--blok-radius-lg, 0.875rem);")
        appendLine("    overflow-x: clip;")
        appendLine("  }")
        appendLine("  [data-blok-applet] .blok-main {")
        appendLine("    padding-inline: var(--blok-space-4, 1rem);")
        appendLine("    padding-block: var(--blok-space-4, 1rem);")
        appendLine("    gap: var(--blok-space-4, 1rem);")
        appendLine("  }")
        appendLine("  [data-blok-applet] .blok-h1 {")
        appendLine("    font-size: clamp(1.15rem, 1.8vw, 1.4rem);")
        appendLine("    line-height: 1.25;")
        appendLine("  }")
        appendLine("  [data-blok-applet] .blok-shell[data-blok-theme=\"dark\"] {")
        appendLine("    color-scheme: dark;")
        appendLine(darkVars)
        appendLine("  }")
        appendLine("  [data-blok-applet] .blok-shell[data-blok-theme=\"light\"] {")
        appendLine("    color-scheme: light;")
        appendLine(lightVars)
        appendLine("  }")
        appendLine("  [data-blok-applet] .blok-applet-toolbar {")
        appendLine("    display: flex;")
        appendLine("    flex-wrap: wrap;")
        appendLine("    align-items: safe center;")
        appendLine("    justify-content: space-between;")
        appendLine("    gap: var(--blok-space-3, 0.75rem);")
        appendLine("    padding-inline: var(--blok-space-4, 1rem);")
        appendLine("    padding-block: var(--blok-space-3, 0.75rem);")
        appendLine("    background: var(--blok-surface-1);")
        appendLine("    border: 1px solid var(--blok-border-subtle);")
        appendLine("    border-block-end: 0;")
        appendLine("    border-start-start-radius: var(--blok-radius-lg, 0.875rem);")
        appendLine("    border-start-end-radius: var(--blok-radius-lg, 0.875rem);")
        appendLine("  }")
        appendLine("  [data-blok-applet] .blok-applet-stage .blok-shell {")
        appendLine("    border-start-start-radius: 0;")
        appendLine("    border-start-end-radius: 0;")
        appendLine("  }")
        appendLine("  [data-blok-applet=\"markup-playground\"] [data-blok-root=\"docs.markup-playground.preview\"] .blok-h1 {")
        appendLine("    display: none;")
        appendLine("  }")
        appendLine("}")
    }
}

private fun emitScopedPaletteVars(p: ThemePalette): String {
    val sb = StringBuilder()
    sb.appendLine("    --blok-canvas: ${p.canvas.toCss()};")
    sb.appendLine("    --blok-surface-1: ${p.surface1.toCss()};")
    sb.appendLine("    --blok-surface-2: ${p.surface2.toCss()};")
    sb.appendLine("    --blok-elevated: ${p.elevated.toCss()};")
    sb.appendLine("    --blok-border-subtle: ${p.borderSubtle.toCss()};")
    sb.appendLine("    --blok-border-strong: ${p.borderStrong.toCss()};")
    sb.appendLine("    --blok-ink-primary: ${p.inkPrimary.toCss()};")
    sb.appendLine("    --blok-ink-secondary: ${p.inkSecondary.toCss()};")
    sb.appendLine("    --blok-focus-ring: ${p.focusRing.toCss()};")
    for ((tone, pair) in p.tones) {
        val key = tone.name.lowercase()
        sb.appendLine("    --blok-tone-$key-surface: ${pair.surface.toCss()};")
        sb.appendLine("    --blok-tone-$key-ink: ${pair.ink.toCss()};")
        sb.appendLine("    --blok-tone-$key-border: ${pair.border.toCss()};")
    }
    return sb.toString().trimEnd()
}

internal fun formatFixed(value: Double, decimals: Int): String {
    val factor = 10.0.pow(decimals)
    val scaled = (value * factor).roundToInt()
    val sign = if (scaled < 0) "-" else ""
    val absScaled = abs(scaled)
    val intFactor = factor.roundToInt()
    val whole = absScaled / intFactor
    val frac = absScaled % intFactor
    return if (decimals <= 0) {
        "$sign$whole"
    } else {
        val fracStr = frac.toString().padStart(decimals, '0')
        "$sign$whole.$fracStr"
    }
}
