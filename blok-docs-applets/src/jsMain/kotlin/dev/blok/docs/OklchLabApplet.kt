package dev.blok.docs

import dev.blok.chronicle.Cell
import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.Computed
import dev.blok.chronicle.asSignal
import dev.blok.chronicle.constSignal
import dev.blok.components.BadgeTone
import dev.blok.components.metricCard
import dev.blok.components.statusBadge
import dev.blok.contract.ActionHandle
import dev.blok.contract.BlokContract
import dev.blok.contract.ProjectionId
import dev.blok.contract.RangeFieldHandle
import dev.blok.contract.ReadoutHandle
import dev.blok.html.rawHtml
import dev.blok.primitives.ButtonVariant
import dev.blok.primitives.TextEmphasis
import dev.blok.primitives.TextTone
import dev.blok.primitives.button
import dev.blok.primitives.column
import dev.blok.primitives.heading
import dev.blok.primitives.rangeInput
import dev.blok.primitives.row
import dev.blok.primitives.surface
import dev.blok.primitives.text
import dev.blok.primitives.grid
import dev.blok.runtime.BlokSession
import dev.blok.spec.AutoIntentCatalogBuilder
import dev.blok.spec.AutoIntentCodec
import dev.blok.spec.BlokDefinition
import dev.blok.spec.BlokStore
import dev.blok.style.FlexAlign
import dev.blok.style.FlexJustify
import dev.blok.style.Oklch
import dev.blok.style.Rem
import dev.blok.style.RepeatAutoFit
import dev.blok.style.Space
import dev.blok.style.SurfaceTone
import dev.blok.style.ThemeMode
import kotlinx.html.div
import kotlinx.html.p
import kotlinx.html.pre
import kotlinx.html.code
import kotlinx.html.strong
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.w3c.dom.HTMLElement
import kotlin.math.abs
import kotlin.math.roundToInt

@Serializable
sealed interface OklchIntent {
    @Serializable
    @SerialName("SetSurfaceL")
    data class SetSurfaceL(val value: Int) : OklchIntent

    @Serializable
    @SerialName("SetSurfaceC")
    data class SetSurfaceC(val value: Int) : OklchIntent

    @Serializable
    @SerialName("SetSurfaceH")
    data class SetSurfaceH(val value: Int) : OklchIntent

    @Serializable
    @SerialName("SetInkL")
    data class SetInkL(val value: Int) : OklchIntent

    @Serializable
    @SerialName("SetInkC")
    data class SetInkC(val value: Int) : OklchIntent

    @Serializable
    @SerialName("SetInkH")
    data class SetInkH(val value: Int) : OklchIntent

    @Serializable
    @SerialName("PresetDarkIndigo")
    data object PresetDarkIndigo : OklchIntent

    @Serializable
    @SerialName("PresetLightPaper")
    data object PresetLightPaper : OklchIntent

    @Serializable
    @SerialName("PresetLowContrast")
    data object PresetLowContrast : OklchIntent

    @Serializable
    @SerialName("AutoFixContrast")
    data object AutoFixContrast : OklchIntent

    @Serializable
    @SerialName("SetThemeMode")
    data class SetThemeMode(val mode: ThemeMode) : OklchIntent
}

class OklchLabStore(
    chronicle: Chronicle,
    initialThemeMode: ThemeMode,
) : BlokStore(chronicle, "oklch") {
    val themeMode: Cell<ThemeMode> by cell(initialThemeMode)
    val surfaceL: Cell<Int> by cell(if (initialThemeMode == ThemeMode.Dark) 21 else 98)
    val surfaceC: Cell<Int> by cell(if (initialThemeMode == ThemeMode.Dark) 3 else 1)
    val surfaceH: Cell<Int> by cell(250)

    val inkL: Cell<Int> by cell(if (initialThemeMode == ThemeMode.Dark) 95 else 18)
    val inkC: Cell<Int> by cell(2)
    val inkH: Cell<Int> by cell(250)

    val surfaceOklch: Computed<Oklch> by computed {
        Oklch(surfaceL.value / 100.0, surfaceC.value / 100.0, surfaceH.value.toDouble())
    }
    val inkOklch: Computed<Oklch> by computed {
        Oklch(inkL.value / 100.0, inkC.value / 100.0, inkH.value.toDouble())
    }
    val surfaceHex: Computed<String> by computed { surfaceOklch.value.toSrgb().toHex() }
    val inkHex: Computed<String> by computed { inkOklch.value.toSrgb().toHex() }

    val apcaLc: Computed<Double> by computed { inkOklch.value.apcaContrast(surfaceOklch.value) }
    val wcagRatio: Computed<Double> by computed { inkOklch.value.contrastRatio(surfaceOklch.value) }

    val apcaScoreDisplay: Computed<String> by computed {
        val lc = apcaLc.value
        "Lc ${formatFixed(lc, 1)}"
    }
    val wcagDisplay: Computed<String> by computed {
        val ratio = wcagRatio.value
        "${formatFixed(ratio, 2)}:1"
    }
    val contrastVerdictText: Computed<String> by computed {
        val absLc = abs(apcaLc.value)
        val ratio = wcagRatio.value
        val apcaGrade = when {
            absLc >= 75.0 -> "APCA AAA"
            absLc >= 60.0 -> "APCA AA Body"
            absLc >= 45.0 -> "APCA Large"
            absLc >= 30.0 -> "APCA UI Only"
            else -> "APCA FAIL"
        }
        val wcagGrade = when {
            ratio >= 7.0 -> "WCAG AAA"
            ratio >= 4.5 -> "WCAG AA"
            ratio >= 3.0 -> "WCAG Large"
            else -> "WCAG FAIL"
        }
        "$apcaGrade · $wcagGrade"
    }
    val swatchInlineStyle: Computed<String?> by computed {
        val bg = surfaceHex.value
        val fg = inkHex.value
        "background-color:$bg;color:$fg;border:2px solid $fg;border-radius:0.625rem;padding:1rem;display:flex;flex-direction:column;gap:0.4rem;"
    }
    val swatchHeadingText: Computed<String> by computed {
        "OKLCH Gamut-Clamped Preview (${surfaceHex.value} / ${inkHex.value})"
    }
    val swatchBodyText: Computed<String> by computed {
        "Ink ${inkOklch.value.toCss()} on Surface ${surfaceOklch.value.toCss()} — Lc ${formatFixed(apcaLc.value, 1)} (${formatFixed(wcagRatio.value, 2)}:1)"
    }
    val cssTokenSnippet: Computed<String> by computed {
        val s = surfaceOklch.value
        val i = inkOklch.value
        buildString {
            appendLine(":root {")
            appendLine("  --blok-surface-preview: ${s.toCss()}; /* sRGB ${surfaceHex.value} */")
            appendLine("  --blok-ink-preview: ${i.toCss()};     /* sRGB ${inkHex.value} */")
            appendLine("  /* APCA Lc = ${formatFixed(apcaLc.value, 1)} | WCAG = ${formatFixed(wcagRatio.value, 2)}:1 */")
            append("}")
        }
    }
}

class OklchLabContract(store: OklchLabStore) : BlokContract() {
    val surfL: RangeFieldHandle<OklchIntent> = rangeField<OklchIntent>(
        id = "oklch.surface.l",
        value = store.surfaceL,
        min = 0,
        max = 100,
        step = 1,
        description = "Surface Lightness percentage",
        onChange = { OklchIntent.SetSurfaceL(it) },
    )
    val surfC: RangeFieldHandle<OklchIntent> = rangeField<OklchIntent>(
        id = "oklch.surface.c",
        value = store.surfaceC,
        min = 0,
        max = 37,
        step = 1,
        description = "Surface Chroma (x0.01)",
        onChange = { OklchIntent.SetSurfaceC(it) },
    )
    val surfH: RangeFieldHandle<OklchIntent> = rangeField<OklchIntent>(
        id = "oklch.surface.h",
        value = store.surfaceH,
        min = 0,
        max = 360,
        step = 5,
        description = "Surface Hue degrees",
        onChange = { OklchIntent.SetSurfaceH(it) },
    )
    val inkL: RangeFieldHandle<OklchIntent> = rangeField<OklchIntent>(
        id = "oklch.ink.l",
        value = store.inkL,
        min = 0,
        max = 100,
        step = 1,
        description = "Ink Lightness percentage",
        onChange = { OklchIntent.SetInkL(it) },
    )
    val inkC: RangeFieldHandle<OklchIntent> = rangeField<OklchIntent>(
        id = "oklch.ink.c",
        value = store.inkC,
        min = 0,
        max = 37,
        step = 1,
        description = "Ink Chroma (x0.01)",
        onChange = { OklchIntent.SetInkC(it) },
    )
    val inkH: RangeFieldHandle<OklchIntent> = rangeField<OklchIntent>(
        id = "oklch.ink.h",
        value = store.inkH,
        min = 0,
        max = 360,
        step = 5,
        description = "Ink Hue degrees",
        onChange = { OklchIntent.SetInkH(it) },
    )
    val presetDark: ActionHandle<OklchIntent> = action<OklchIntent>(
        id = "oklch.preset.dark",
        description = "Load Dark Indigo preset",
        intent = { OklchIntent.PresetDarkIndigo },
    )
    val presetLight: ActionHandle<OklchIntent> = action<OklchIntent>(
        id = "oklch.preset.light",
        description = "Load Light Paper preset",
        intent = { OklchIntent.PresetLightPaper },
    )
    val presetFail: ActionHandle<OklchIntent> = action<OklchIntent>(
        id = "oklch.preset.fail",
        description = "Load low contrast failure pair",
        intent = { OklchIntent.PresetLowContrast },
    )
    val autoFix: ActionHandle<OklchIntent> = action<OklchIntent>(
        id = "oklch.autofix",
        description = "Solve ink lightness via Oklch.ensureContrast",
        intent = { OklchIntent.AutoFixContrast },
    )
    val cssReadout: ReadoutHandle<String> = readout(
        id = "oklch.readout.css",
        value = store.cssTokenSnippet,
        description = "Generated OKLCH CSS custom properties",
    )
}

internal fun mountOklchLabApplet(hostEl: HTMLElement, initialThemeMode: ThemeMode): MountedApplet {
    val definition = createOklchLabDefinition(initialThemeMode)
    val session = BlokSession(definition)
    return mountAppletSession(
        hostEl = hostEl,
        session = session,
        onSetThemeMode = { mode -> session.dispatch(OklchIntent.SetThemeMode(mode)) },
    )
}

private fun createOklchLabDefinition(initialThemeMode: ThemeMode): BlokDefinition<OklchLabStore, OklchIntent, Unit> {
    val codec = AutoIntentCodec(OklchIntent.serializer())
    val descriptors = AutoIntentCatalogBuilder<OklchLabStore, OklchIntent>(OklchIntent.serializer())
        .provide<OklchIntent.SetSurfaceL>("Set surface L") { listOf(OklchIntent.SetSurfaceL(25)) }
        .provide<OklchIntent.SetSurfaceC>("Set surface C") { listOf(OklchIntent.SetSurfaceC(4)) }
        .provide<OklchIntent.SetSurfaceH>("Set surface H") { listOf(OklchIntent.SetSurfaceH(250)) }
        .provide<OklchIntent.SetInkL>("Set ink L") { listOf(OklchIntent.SetInkL(94)) }
        .provide<OklchIntent.SetInkC>("Set ink C") { listOf(OklchIntent.SetInkC(2)) }
        .provide<OklchIntent.SetInkH>("Set ink H") { listOf(OklchIntent.SetInkH(250)) }
        .buildAndVerifyComplete()

    return BlokDefinition<OklchLabStore, OklchIntent, Unit>(
        id = "docs.oklch-lab",
        description = "Interactive OKLCH gamut-clamped color & APCA perceptual contrast laboratory.",
        theme = DocsAppletTheme,
        intentCodec = codec,
        createStore = { chronicle -> OklchLabStore(chronicle, initialThemeMode) },
        intentDescriptors = descriptors,
        registerInvariants = { _, _ -> },
        transition = { store, intent ->
            when (intent) {
                is OklchIntent.SetSurfaceL -> store.surfaceL.set(intent.value.coerceIn(0, 100))
                is OklchIntent.SetSurfaceC -> store.surfaceC.set(intent.value.coerceIn(0, 37))
                is OklchIntent.SetSurfaceH -> store.surfaceH.set(intent.value.coerceIn(0, 360))
                is OklchIntent.SetInkL -> store.inkL.set(intent.value.coerceIn(0, 100))
                is OklchIntent.SetInkC -> store.inkC.set(intent.value.coerceIn(0, 37))
                is OklchIntent.SetInkH -> store.inkH.set(intent.value.coerceIn(0, 360))
                OklchIntent.PresetDarkIndigo -> {
                    store.surfaceL.set(21); store.surfaceC.set(3); store.surfaceH.set(250)
                    store.inkL.set(95); store.inkC.set(2); store.inkH.set(250)
                }
                OklchIntent.PresetLightPaper -> {
                    store.surfaceL.set(98); store.surfaceC.set(1); store.surfaceH.set(250)
                    store.inkL.set(18); store.inkC.set(2); store.inkH.set(250)
                }
                OklchIntent.PresetLowContrast -> {
                    store.surfaceL.set(45); store.surfaceC.set(8); store.surfaceH.set(260)
                    store.inkL.set(58); store.inkC.set(6); store.inkH.set(260)
                }
                OklchIntent.AutoFixContrast -> {
                    val surf = Oklch(store.surfaceL.value / 100.0, store.surfaceC.value / 100.0, store.surfaceH.value.toDouble())
                    val ink = Oklch(store.inkL.value / 100.0, store.inkC.value / 100.0, store.inkH.value.toDouble())
                    val fixed = ink.ensureContrast(against = surf, minRatio = 7.0)
                    store.inkL.set((fixed.l * 100.0).roundToInt().coerceIn(0, 100))
                    store.inkC.set((fixed.c * 100.0).roundToInt().coerceIn(0, 37))
                    store.inkH.set(fixed.h.roundToInt().coerceIn(0, 360))
                }
                is OklchIntent.SetThemeMode -> store.themeMode.set(intent.mode)
            }
            emptyList()
        },
        titleSignal = { constSignal("OKLCH & APCA Contrast Lab") },
        themeModeSignal = { it.themeMode },
        contractFactory = { OklchLabContract(it) },
        projections = mapOf(
            ProjectionId.Default to { store ->
                val c = contract as OklchLabContract
                column("oklch.root", gap = Space.Md) {
                    row("oklch.top", justify = FlexJustify.Between, align = FlexAlign.Center) {
                        text(
                            "oklch.subtitle",
                            "Pure-Kotlin CSS Color 4 chroma-reduction gamut mapping + W3 APCA Lc".asSignal,
                            tone = TextTone.Secondary,
                            emphasis = TextEmphasis.Caption,
                        )
                        statusBadge("oklch.verdict.badge", store.contrastVerdictText, tone = BadgeTone.Info.asSignal)
                    }

                    grid("oklch.metrics", columns = RepeatAutoFit(Rem(11.0)), gap = Space.Sm) {
                        metricCard(
                            id = "oklch.card.apca",
                            label = "APCA Contrast".asSignal,
                            value = store.apcaScoreDisplay,
                            detail = constSignal("Target |Lc| >= 60 body / 75 AAA"),
                            tone = SurfaceTone.Surface1.asSignal,
                        )
                        metricCard(
                            id = "oklch.card.wcag",
                            label = "WCAG 2.1 Ratio".asSignal,
                            value = store.wcagDisplay,
                            detail = constSignal("Target >= 4.5:1 AA / 7.0:1 AAA"),
                            tone = SurfaceTone.Surface1.asSignal,
                        )
                        metricCard(
                            id = "oklch.card.gamut",
                            label = "Gamut sRGB Hex".asSignal,
                            value = store.inkHex,
                            detail = store.surfaceHex,
                            tone = SurfaceTone.Surface1.asSignal,
                        )
                    }

                    grid("oklch.sliders", columns = RepeatAutoFit(Rem(15.0)), gap = Space.Md) {
                        surface("oklch.surface.panel", tone = SurfaceTone.Surface1.asSignal, padding = Space.Md) {
                            column("oklch.surface.col", gap = Space.Sm) {
                                heading("oklch.surface.title", level = 2, text = "Surface OKLCH".asSignal)
                                rangeInput("oklch.rng.sl", c.surfL, label = "Surface Lightness (L%)".asSignal, valueSuffix = "%".asSignal)
                                rangeInput("oklch.rng.sc", c.surfC, label = "Surface Chroma (x0.01)".asSignal)
                                rangeInput("oklch.rng.sh", c.surfH, label = "Surface Hue (deg)".asSignal, valueSuffix = "°".asSignal)
                            }
                        }
                        surface("oklch.ink.panel", tone = SurfaceTone.Surface1.asSignal, padding = Space.Md) {
                            column("oklch.ink.col", gap = Space.Sm) {
                                heading("oklch.ink.title", level = 2, text = "Ink OKLCH".asSignal)
                                rangeInput("oklch.rng.il", c.inkL, label = "Ink Lightness (L%)".asSignal, valueSuffix = "%".asSignal)
                                rangeInput("oklch.rng.ic", c.inkC, label = "Ink Chroma (x0.01)".asSignal)
                                rangeInput("oklch.rng.ih", c.inkH, label = "Ink Hue (deg)".asSignal, valueSuffix = "°".asSignal)
                            }
                        }
                    }

                    row("oklch.presets", gap = Space.Sm) {
                        button("oklch.btn.dark", c.presetDark, "Dark Indigo".asSignal, variant = ButtonVariant.Secondary.asSignal)
                        button("oklch.btn.light", c.presetLight, "Light Paper".asSignal, variant = ButtonVariant.Secondary.asSignal)
                        button("oklch.btn.fail", c.presetFail, "Low Contrast Pair".asSignal, variant = ButtonVariant.Danger.asSignal)
                        button("oklch.btn.fix", c.autoFix, "Auto-Fix (ensureContrast 7:1)".asSignal, variant = ButtonVariant.Primary.asSignal)
                    }

                    surface("oklch.preview.frame", tone = SurfaceTone.Surface2.asSignal, padding = Space.Md) {
                        column("oklch.preview.col", gap = Space.Sm) {
                            heading("oklch.preview.title", level = 2, text = "Live Surface Swatch & CSS Token Readout".asSignal)
                            rawHtml("oklch.swatch.and.css") {
                                div {
                                    div {
                                        bindAttr("style", store.swatchInlineStyle)
                                        strong {
                                            bindText(store.swatchHeadingText)
                                        }
                                        p {
                                            bindText(store.swatchBodyText)
                                        }
                                    }
                                    pre("blok-code-block") {
                                        code {
                                            bindReadout(c.cssReadout)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
        ),
    )
}
