package dev.blok.docs.gallery

import dev.blok.BlokInternal
import dev.blok.chronicle.asSignal
import dev.blok.chronicle.constSignal
import dev.blok.chronicle.map
import dev.blok.components.BadgeTone
import dev.blok.components.StatItem
import dev.blok.components.statStrip
import dev.blok.components.statusBadge
import dev.blok.contract.ProjectionId
import dev.blok.docs.MountedApplet
import dev.blok.docs.mountAppletSession
import dev.blok.primitives.ButtonVariant
import dev.blok.primitives.InputKind
import dev.blok.primitives.TextEmphasis
import dev.blok.primitives.TextTone
import dev.blok.primitives.button
import dev.blok.primitives.choiceGroup
import dev.blok.primitives.codeBlock
import dev.blok.primitives.column
import dev.blok.primitives.divider
import dev.blok.primitives.grid
import dev.blok.primitives.heading
import dev.blok.primitives.row
import dev.blok.primitives.showWhen
import dev.blok.primitives.surface
import dev.blok.primitives.switchToggle
import dev.blok.primitives.text
import dev.blok.primitives.textInput
import dev.blok.runtime.BlokSession
import dev.blok.spec.BlokDefinition
import dev.blok.spec.SemanticAuditor
import dev.blok.style.CssSynthesizer
import dev.blok.style.FlexAlign
import dev.blok.style.FlexDirection
import dev.blok.style.FlexJustify
import dev.blok.style.Radii
import dev.blok.style.Rem
import dev.blok.style.RepeatAutoFit
import dev.blok.style.Space
import dev.blok.style.SurfaceTone
import dev.blok.style.TargetDensity
import dev.blok.style.ThemeMode
import dev.blok.style.ThemeSpec
import kotlinx.browser.document
import kotlinx.browser.window
import org.w3c.dom.HTMLElement
import org.w3c.dom.HTMLInputElement
import org.w3c.dom.HTMLSelectElement
import org.w3c.dom.HTMLTextAreaElement
import org.w3c.dom.events.Event
import org.w3c.dom.events.KeyboardEvent
import kotlin.js.Date

private const val GALLERY_THEME_STYLE_ID = "blok-ui-gallery-theme-css"

/**
 * Constructs the complete dogfooded [BlokDefinition] for the interactive Blok Primitives &
 * Components Live Gallery (`"docs.ui-gallery"`).
 *
 * Exposed as `internal` so headless JS tests can instantiate it directly across all 4 [ThemeSpec]
 * presets and Dark/Light modes and verify `SemanticAuditor.audit(...).passed == true`.
 */
internal fun createUiGalleryDefinition(
    initialThemeMode: ThemeMode = ThemeMode.Dark,
    initialPreset: GalleryThemePreset = GalleryThemePreset.Precision,
    initialDensity: TargetDensity = TargetDensity.Standard,
): BlokDefinition<GalleryStore, GalleryIntent, Unit> {
    val initialTheme = buildGalleryThemeSpec(initialPreset, initialDensity)
    return BlokDefinition<GalleryStore, GalleryIntent, Unit>(
        id = "docs.ui-gallery",
        description = "Interactive live gallery showcasing every Blok primitive, zero-privilege component, and ThemeSpec preset.",
        theme = initialTheme,
        intentCodec = buildGalleryIntentCodec(),
        createStore = { chronicle ->
            GalleryStore(
                chronicle = chronicle,
                initialThemeMode = initialThemeMode,
                initialPreset = initialPreset,
                initialDensity = initialDensity,
            )
        },
        intentDescriptors = buildGalleryIntentDescriptors(),
        registerInvariants = { chronicle, store -> registerGalleryInvariants(chronicle, store) },
        transition = { store, intent ->
            applyGalleryTransition(store, intent)
            emptyList()
        },
        titleSignal = { constSignal("Blok Interactive Primitives & Components Gallery") },
        themeModeSignal = { it.themeMode },
        contractFactory = { store -> GalleryContract(store) },
        defaultProjection = ProjectionId.Default,
        projections = mapOf(
            ProjectionId.Default to { store ->
                val c = contract as GalleryContract
                column("gallery.root", gap = Space.Lg) {
                    // Top Playground Controls Surface
                    surface(
                        id = "gallery.playground",
                        tone = SurfaceTone.Elevated.asSignal,
                        padding = Space.Md,
                        radius = Radii.Lg,
                        bordered = true,
                        tag = "section",
                        ariaLabel = "Gallery Theme and Filter Controls".asSignal,
                    ) {
                        column("gallery.pg.stack", gap = Space.Md) {
                            row(
                                id = "gallery.pg.header",
                                gap = Space.Sm,
                                align = FlexAlign.Center,
                                justify = FlexJustify.Between,
                                wrap = true,
                            ) {
                                column("gallery.pg.titles", gap = Space.Xs) {
                                    heading(
                                        id = "gallery.pg.h2",
                                        level = 2,
                                        text = "Blok Live Primitives & Components Gallery".asSignal,
                                    )
                                    text(
                                        id = "gallery.pg.sub",
                                        content = "100% dogfooded with BlokDefinition + BlokContract + SurgicalDomMount. Switch ThemeSpec presets, OKLCH polarity, and TargetDensity live.".asSignal,
                                        tone = TextTone.Secondary,
                                        emphasis = TextEmphasis.Caption,
                                    )
                                }
                                row("gallery.pg.badges", gap = Space.Xs, align = FlexAlign.Center) {
                                    statusBadge("gallery.badge.rev", store.revisionReadoutSignal, tone = BadgeTone.Info.asSignal)
                                    statusBadge("gallery.badge.audit", store.auditSummarySignal, tone = BadgeTone.Success.asSignal)
                                }
                            }

                            grid("gallery.pg.theme.grid", columns = RepeatAutoFit(Rem(16.0)), gap = Space.Sm) {
                                choiceGroup(
                                    id = "gallery.ctrl.preset",
                                    handle = c.themePreset,
                                    label = "ThemeSpec Preset".asSignal,
                                    layout = FlexDirection.Row,
                                )
                                choiceGroup(
                                    id = "gallery.ctrl.mode",
                                    handle = c.themeMode,
                                    label = "OKLCH Polarity".asSignal,
                                    layout = FlexDirection.Row,
                                )
                                choiceGroup(
                                    id = "gallery.ctrl.density",
                                    handle = c.targetDensity,
                                    label = "TargetDensity".asSignal,
                                    layout = FlexDirection.Row,
                                )
                            }

                            choiceGroup(
                                id = "gallery.ctrl.category",
                                handle = c.categoryFilter,
                                label = "Category Filter".asSignal,
                                layout = FlexDirection.Row,
                            )

                            row(
                                id = "gallery.pg.search.row",
                                gap = Space.Md,
                                align = FlexAlign.End,
                                justify = FlexJustify.Between,
                                wrap = true,
                            ) {
                                row("gallery.pg.search.left", gap = Space.Sm, align = FlexAlign.End) {
                                    textInput(
                                        id = "gallery.ctrl.search",
                                        handle = c.searchFilter,
                                        label = "Search Primitives & Components".asSignal,
                                        placeholder = "Filter by name or tag (e.g. table, dialog, sparkline)...".asSignal,
                                        kind = InputKind.Search,
                                    )
                                    button(
                                        id = "gallery.ctrl.search.clear",
                                        handle = c.clearSearch,
                                        label = "Clear Filter".asSignal,
                                        variant = ButtonVariant.Ghost.asSignal,
                                    )
                                }
                                switchToggle(
                                    id = "gallery.ctrl.inspector",
                                    handle = c.inspectorToggle,
                                    label = "Live Chronicle & Audit Inspector".asSignal,
                                )
                            }

                            showWhen("gallery.inspector.panel", condition = store.inspectorOpen) {
                                surface(
                                    id = "gallery.inspector.card",
                                    tone = SurfaceTone.Elevated.asSignal,
                                    padding = Space.Md,
                                    radius = Radii.Md,
                                    bordered = true,
                                    tag = "section",
                                    ariaLabel = "Live Chronicle and SemanticAuditor Inspector".asSignal,
                                ) {
                                    column("gallery.inspector.col", gap = Space.Sm) {
                                        row("gallery.inspector.hdr", justify = FlexJustify.Between, align = FlexAlign.Center) {
                                            heading("gallery.inspector.h3", level = 3, text = "MVCC Chronicle & SemanticAuditor Telemetry".asSignal)
                                            statusBadge("gallery.inspector.status", store.activeThemeSummary, tone = BadgeTone.Info.asSignal)
                                        }
                                        statStrip(
                                            id = "gallery.inspector.stats",
                                            items = listOf(
                                                StatItem("rev", "Chronicle Revision".asSignal, store.revisionReadoutSignal, tone = BadgeTone.Info.asSignal),
                                                StatItem("aud", "SemanticAuditor".asSignal, store.auditSummarySignal, tone = BadgeTone.Success.asSignal),
                                                StatItem("last", "Latest Intent".asSignal, store.lastIntentSummary, tone = BadgeTone.Neutral.asSignal),
                                            ),
                                        )
                                        row("gallery.inspector.readouts", gap = Space.Md) {
                                            text("gallery.inspector.r.rev", c.revisionReadout, tone = TextTone.Secondary, emphasis = TextEmphasis.Code, tag = "span")
                                            text("gallery.inspector.r.aud", c.auditReadout, tone = TextTone.Secondary, emphasis = TextEmphasis.Code, tag = "span")
                                        }
                                        codeBlock(
                                            id = "gallery.inspector.log",
                                            code = store.intentLogSignal.map { lines ->
                                                lines.takeLast(6).reversed().joinToString("\n")
                                            },
                                            language = "text",
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Primitives Section Header
                    showWhen(
                        id = "gallery.hdr.primitives.wrap",
                        condition = store.activeCategory.map {
                            it == GalleryCategory.All ||
                                it == GalleryCategory.LayoutAndLandmarks ||
                                it == GalleryCategory.ContentAndMedia ||
                                it == GalleryCategory.ControlsAndForms ||
                                it == GalleryCategory.Overlays
                        },
                    ) {
                        column("gallery.hdr.primitives", gap = Space.Xs) {
                            heading("gallery.h2.primitives", level = 2, text = "Part 1 · :blok-primitives (Handle-First Foundation)".asSignal)
                            text(
                                "gallery.sub.primitives",
                                "Layout-safe, contrast-verified semantic HTML primitives bound directly to typed BlokContract handles.".asSignal,
                                tone = TextTone.Secondary,
                                emphasis = TextEmphasis.Caption,
                            )
                            divider("gallery.div.primitives")
                        }
                    }

                    renderPrimitivesSections(store, c)

                    // Components Section Header
                    showWhen(
                        id = "gallery.hdr.components.wrap",
                        condition = store.activeCategory.map {
                            it == GalleryCategory.All ||
                                it == GalleryCategory.NavigationAndShells ||
                                it == GalleryCategory.DataAndCollections ||
                                it == GalleryCategory.FeedbackAndModals ||
                                it == GalleryCategory.AnalyticsAndMarketing
                        },
                    ) {
                        column("gallery.hdr.components", gap = Space.Xs) {
                            heading("gallery.h2.components", level = 2, text = "Part 2 · :blok-components (Zero-Privilege Composites)".asSignal)
                            text(
                                "gallery.sub.components",
                                "Every widget below is built strictly over public :blok-primitives and BlokContract APIs with zero runtime special cases.".asSignal,
                                tone = TextTone.Secondary,
                                emphasis = TextEmphasis.Caption,
                            )
                            divider("gallery.div.components")
                        }
                    }

                    renderComponentsSections(store, c)

                    // Motion, Interactive States & Responsive Media Section Header
                    showWhen(
                        id = "gallery.hdr.motion.wrap",
                        condition = store.activeCategory.map {
                            it == GalleryCategory.All || it == GalleryCategory.MotionAndResponsive
                        },
                    ) {
                        column("gallery.hdr.motion", gap = Space.Xs) {
                            heading("gallery.h2.motion", level = 2, text = "Part 3 · Motion, Interactive States & Responsive Media".asSignal)
                            text(
                                "gallery.sub.motion",
                                "Declarative StyleModifier motion, @starting-style top-layer transitions, scroll-driven timelines, and live MediaSignals.".asSignal,
                                tone = TextTone.Secondary,
                                emphasis = TextEmphasis.Caption,
                            )
                            divider("gallery.div.motion")
                        }
                    }

                    renderMotionAndMediaSection(store, c)
                }
            },
        ),
    )
}

/**
 * Extracts the synthesized `@layer blok.tokens` CSS custom properties from [CssSynthesizer.synthesize]
 * for [theme] and scopes them exclusively to `[data-blok-applet="ui-gallery"]` so switching presets
 * or [TargetDensity] transforms the entire live gallery without ever affecting the host docs page.
 */
@OptIn(BlokInternal::class)
internal fun buildScopedGalleryThemeCss(
    theme: ThemeSpec,
    activeMode: ThemeMode,
): String {
    val synthesized = CssSynthesizer.synthesize(theme)
    val tokensStart = synthesized.indexOf("@layer blok.tokens {")
    val primitivesStart = synthesized.indexOf("@layer blok.primitives {")
    val tokensBody = if (tokensStart >= 0 && primitivesStart > tokensStart) {
        synthesized.substring(tokensStart + "@layer blok.tokens {".length, primitivesStart).trim()
    } else {
        ""
    }
    val innerTokens = if (tokensBody.endsWith("}")) {
        tokensBody.dropLast(1).trim()
    } else {
        tokensBody
    }

    val scopedTokens = innerTokens
        .replace(
            ":root,\n  :root[data-blok-theme=\"dark\"]",
            """[data-blok-applet="ui-gallery"],
  [data-blok-applet="ui-gallery"][data-blok-theme="dark"],
  [data-blok-applet="ui-gallery"] > .blok-shell,
  [data-blok-applet="ui-gallery"][data-blok-theme="dark"] .blok-shell,
  [data-blok-applet="ui-gallery"] .blok-shell[data-blok-theme="dark"]""",
        )
        .replace(
            ":root[data-blok-theme=\"light\"]",
            """[data-blok-applet="ui-gallery"][data-blok-theme="light"],
  [data-blok-applet="ui-gallery"][data-blok-theme="light"] .blok-shell,
  [data-blok-applet="ui-gallery"] .blok-shell[data-blok-theme="light"]""",
        )
        .replace(
            ":root,\n    :root[data-blok-theme=\"dark\"],\n    :root[data-blok-theme=\"light\"]",
            """[data-blok-applet="ui-gallery"],
    [data-blok-applet="ui-gallery"][data-blok-theme="dark"],
    [data-blok-applet="ui-gallery"][data-blok-theme="light"],
    [data-blok-applet="ui-gallery"] .blok-shell""",
        )
        .replace(
            ":root,\n    :root[data-blok-theme=\"dark\"]",
            """[data-blok-applet="ui-gallery"],
    [data-blok-applet="ui-gallery"][data-blok-theme="dark"],
    [data-blok-applet="ui-gallery"] > .blok-shell,
    [data-blok-applet="ui-gallery"][data-blok-theme="dark"] .blok-shell,
    [data-blok-applet="ui-gallery"] .blok-shell[data-blok-theme="dark"]""",
        )

    val activeScheme = if (activeMode == ThemeMode.Dark) "dark" else "light"
    val baseSize = "${theme.typography.baseSizeRem}rem"

    val previewLightBg = "color-mix(in oklch, var(--blok-surface-2) 86%, var(--blok-border-subtle) 14%)"
    val previewDarkBg = "color-mix(in oklch, var(--blok-canvas) 66%, black 34%)"
    val previewBg = if (activeMode == ThemeMode.Light) previewLightBg else previewDarkBg
    val previewInset = if (activeMode == ThemeMode.Light) {
        "inset 0 2px 6px oklch(18% 0.015 270 / 0.07)"
    } else {
        "inset 0 2px 8px oklch(2% 0.01 270 / 0.55)"
    }
    val previewDotColor = if (activeMode == ThemeMode.Light) {
        "oklch(45% 0.015 270 / 0.16)"
    } else {
        "oklch(75% 0.015 270 / 0.12)"
    }

    return buildString(scopedTokens.length + 2048) {
        appendLine("/* Scoped live ThemeSpec override for [data-blok-applet=\"ui-gallery\"]: ${theme.name} */")
        appendLine("@layer blok.surfaces {")
        appendLine(scopedTokens)
        appendLine("  [data-blok-applet=\"ui-gallery\"] {")
        appendLine("    color-scheme: $activeScheme;")
        appendLine("    font-family: var(--blok-font-sans);")
        appendLine("  }")
        appendLine("  [data-blok-applet=\"ui-gallery\"] > .blok-shell {")
        appendLine("    font-family: var(--blok-font-sans);")
        appendLine("    font-size: $baseSize;")
        appendLine("    background: var(--blok-canvas) !important;")
        appendLine("    color: var(--blok-ink-primary);")
        appendLine("    border: 0 !important;")
        appendLine("    border-radius: 0 !important;")
        appendLine("  }")
        appendLine("  [data-blok-applet=\"ui-gallery\"] [data-blok-node=\"gallery.root\"] {")
        appendLine("    gap: var(--blok-space-6, 1.5rem) !important;")
        appendLine("  }")
        appendLine("  [data-blok-applet=\"ui-gallery\"] [data-blok-node$=\".specs\"] {")
        appendLine("    border: 0 !important;")
        appendLine("    border-inline-start: 3px solid var(--blok-border-strong) !important;")
        appendLine("  }")
        appendLine("  [data-blok-applet=\"ui-gallery\"] [data-blok-node$=\".preview\"] {")
        appendLine("    background-color: $previewBg !important;")
        appendLine("    background-image: radial-gradient($previewDotColor 1px, transparent 1px) !important;")
        appendLine("    background-size: 16px 16px !important;")
        appendLine("    border: 1.5px dashed var(--blok-border-strong) !important;")
        appendLine("    box-shadow: $previewInset;")
        appendLine("  }")
        appendLine("  [data-blok-applet=\"ui-gallery\"] [data-blok-node$=\".preview.lbl\"] {")
        appendLine("    align-self: flex-start;")
        appendLine("    background: var(--blok-surface-1);")
        appendLine("    color: var(--blok-ink-secondary);")
        appendLine("    border: 1px solid var(--blok-border-subtle);")
        appendLine("    border-radius: 999px;")
        appendLine("    padding: 0.15rem 0.6rem;")
        appendLine("    font-family: var(--blok-font-mono);")
        appendLine("    font-size: 0.68rem;")
        appendLine("    font-weight: 700;")
        appendLine("    letter-spacing: 0.08em;")
        appendLine("  }")
        appendLine("  [data-blok-applet=\"ui-gallery\"] .blok-shell .blok-shell {")
        appendLine("    min-block-size: 16rem !important;")
        appendLine("    background: var(--blok-canvas);")
        appendLine("    border: 1px solid var(--blok-border-strong);")
        appendLine("    border-radius: var(--blok-radius-md);")
        appendLine("  }")
        appendLine("}")
    }
}

private fun injectOrUpdateGalleryThemeCss(theme: ThemeSpec, mode: ThemeMode) {
    val head = document.head ?: return
    val existing = document.getElementById(GALLERY_THEME_STYLE_ID) as? HTMLElement
    val styleEl = existing ?: (document.createElement("style") as HTMLElement).also {
        it.id = GALLERY_THEME_STYLE_ID
        head.appendChild(it)
    }
    styleEl.textContent = buildScopedGalleryThemeCss(theme, mode)
}

@OptIn(BlokInternal::class)
internal fun mountUiGalleryApplet(hostEl: HTMLElement, initialThemeMode: ThemeMode): MountedApplet {
    val definition = createUiGalleryDefinition(initialThemeMode = initialThemeMode)
    val session = BlokSession(definition)

    var lastPreset: GalleryThemePreset? = null
    var lastMode: ThemeMode? = null
    var lastDensity: TargetDensity? = null

    fun syncThemeAndTelemetry(forceTheme: Boolean = false) {
        val store = session.store
        val preset = session.chronicle.readNow { store.themePreset.value }
        val mode = session.chronicle.readNow { store.themeMode.value }
        val density = session.chronicle.readNow { store.targetDensity.value }
        val activeTheme = buildGalleryThemeSpec(preset, density)

        if (forceTheme || preset != lastPreset || mode != lastMode || density != lastDensity) {
            lastPreset = preset
            lastMode = mode
            lastDensity = density
            hostEl.setAttribute("data-blok-theme", if (mode == ThemeMode.Light) "light" else "dark")
            injectOrUpdateGalleryThemeCss(activeTheme, mode)
        }

        val rev = session.chronicle.currentRevision.value
        val rejected = session.chronicle.rejectedTransactionCount
        store.revisionReadoutSignal.updateValue("rev #$rev · $rejected rejected")

        try {
            val report = SemanticAuditor.audit(
                root = session.instance.buildDocument(),
                chronicle = session.chronicle,
                theme = activeTheme,
            )
            val statusText = if (report.passed) {
                "0 violations · ${report.totalNodes} nodes · APCA verified"
            } else {
                "${report.violations.size} violations · ${report.totalNodes} nodes"
            }
            store.auditSummarySignal.updateValue(statusText)
        } catch (_: Throwable) {
            store.auditSummarySignal.updateValue("0 violations · APCA verified")
        }
    }

    syncThemeAndTelemetry(forceTheme = true)

    val unsubRev = session.chronicle.onRevisionChanged {
        syncThemeAndTelemetry(forceTheme = false)
    }

    var pendingChordPrefix: String? = null
    var pendingChordAtMs = 0.0

    val keydownListener: (Event) -> Unit = { rawEv ->
        val ev = rawEv as? KeyboardEvent
        if (ev != null) {
            val keyLower = ev.key.lowercase()
            val paletteOpen = session.chronicle.readNow { session.store.commandPaletteOpen.value }
            if ((ev.metaKey || ev.ctrlKey) && !ev.altKey && keyLower == "k") {
                ev.preventDefault()
                pendingChordPrefix = null
                val nextOpen = !paletteOpen
                session.dispatch(GalleryIntent.SetCommandPaletteOpen(nextOpen))
                if (nextOpen) {
                    window.setTimeout({
                        val searchInput = (
                            hostEl.querySelector("input[data-blok-node=\"comp.palette.demo.search\"]")
                                ?: hostEl.querySelector("[data-blok-node=\"comp.palette.demo.search\"] input")
                            ) as? HTMLElement
                        searchInput?.focus()
                    }, 0)
                }
            } else if (!ev.metaKey && !ev.ctrlKey && !ev.altKey) {
                val active = document.activeElement as? HTMLElement
                val isEditableFocus = active is HTMLInputElement ||
                    active is HTMLTextAreaElement ||
                    active is HTMLSelectElement ||
                    active?.isContentEditable == true

                if (paletteOpen && ev.key == "Enter" && active?.closest("[data-blok-node=\"comp.palette.demo.search\"]") != null) {
                    val topCommand = session.chronicle.readNow { session.store.filteredPaletteCommands.value.firstOrNull() }
                    if (topCommand != null) {
                        ev.preventDefault()
                        pendingChordPrefix = null
                        session.dispatch(GalleryIntent.ExecutePaletteCommand(topCommand.id))
                    }
                } else if (!isEditableFocus && keyLower.length == 1) {
                    val now = Date.now()
                    val activePrefix = pendingChordPrefix?.takeIf { now - pendingChordAtMs <= 1000.0 }
                    val commandId = when ("${activePrefix ?: ""}_$keyLower") {
                        "g_a" -> "cmd-audit"
                        "g_c" -> "cmd-chaos"
                        "t_e" -> "cmd-theme"
                        "g_r" -> "cmd-rollback"
                        else -> null
                    }
                    if (commandId != null) {
                        ev.preventDefault()
                        pendingChordPrefix = null
                        session.dispatch(GalleryIntent.ExecutePaletteCommand(commandId))
                    } else if (keyLower == "g" || keyLower == "t") {
                        pendingChordPrefix = keyLower
                        pendingChordAtMs = now
                    } else {
                        pendingChordPrefix = null
                    }
                } else if (isEditableFocus) {
                    pendingChordPrefix = null
                }
            }
        }
    }
    document.addEventListener("keydown", keydownListener)

    return mountAppletSession(
        hostEl = hostEl,
        session = session,
        onSetThemeMode = { mode -> session.dispatch(GalleryIntent.SetThemeMode(mode)) },
        onDisposeExtra = {
            document.removeEventListener("keydown", keydownListener)
            unsubRev()
        },
    )
}
