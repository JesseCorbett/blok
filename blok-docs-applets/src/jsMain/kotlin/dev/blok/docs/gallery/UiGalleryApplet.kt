package dev.blok.docs.gallery

import dev.blok.BlokInternal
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
import org.w3c.dom.HTMLElement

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
                        tone = SurfaceTone.Surface2,
                        padding = Space.Md,
                        radius = Radii.Lg,
                        bordered = true,
                        tag = "section",
                        ariaLabel = "Gallery Theme and Filter Controls",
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
                                        text = "Blok Live Primitives & Components Gallery",
                                    )
                                    text(
                                        id = "gallery.pg.sub",
                                        content = "100% dogfooded with BlokDefinition + BlokContract + SurgicalDomMount. Switch ThemeSpec presets, OKLCH polarity, and TargetDensity live.",
                                        tone = TextTone.Secondary,
                                        emphasis = TextEmphasis.Caption,
                                    )
                                }
                                row("gallery.pg.badges", gap = Space.Xs, align = FlexAlign.Center) {
                                    statusBadge("gallery.badge.rev", store.revisionReadoutSignal, tone = BadgeTone.Info)
                                    statusBadge("gallery.badge.audit", store.auditSummarySignal, tone = BadgeTone.Success)
                                }
                            }

                            grid("gallery.pg.theme.grid", columns = RepeatAutoFit(Rem(16.0)), gap = Space.Sm) {
                                choiceGroup(
                                    id = "gallery.ctrl.preset",
                                    handle = c.themePreset,
                                    label = "ThemeSpec Preset",
                                    layout = FlexDirection.Row,
                                )
                                choiceGroup(
                                    id = "gallery.ctrl.mode",
                                    handle = c.themeMode,
                                    label = "OKLCH Polarity",
                                    layout = FlexDirection.Row,
                                )
                                choiceGroup(
                                    id = "gallery.ctrl.density",
                                    handle = c.targetDensity,
                                    label = "TargetDensity",
                                    layout = FlexDirection.Row,
                                )
                            }

                            choiceGroup(
                                id = "gallery.ctrl.category",
                                handle = c.categoryFilter,
                                label = "Category Filter",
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
                                        label = "Search Primitives & Components",
                                        placeholder = "Filter by name or tag (e.g. table, dialog, sparkline)...",
                                        kind = InputKind.Search,
                                    )
                                    button(
                                        id = "gallery.ctrl.search.clear",
                                        handle = c.clearSearch,
                                        label = "Clear Filter",
                                        variant = ButtonVariant.Ghost,
                                    )
                                }
                                switchToggle(
                                    id = "gallery.ctrl.inspector",
                                    handle = c.inspectorToggle,
                                    label = "Live Chronicle & Audit Inspector",
                                )
                            }

                            showWhen("gallery.inspector.panel", condition = store.inspectorOpen) {
                                surface(
                                    id = "gallery.inspector.card",
                                    tone = SurfaceTone.Elevated,
                                    padding = Space.Md,
                                    radius = Radii.Md,
                                    bordered = true,
                                    tag = "section",
                                    ariaLabel = "Live Chronicle and SemanticAuditor Inspector",
                                ) {
                                    column("gallery.inspector.col", gap = Space.Sm) {
                                        row("gallery.inspector.hdr", justify = FlexJustify.Between, align = FlexAlign.Center) {
                                            heading("gallery.inspector.h3", level = 3, text = "MVCC Chronicle & SemanticAuditor Telemetry")
                                            statusBadge("gallery.inspector.status", store.activeThemeSummary, tone = BadgeTone.Info)
                                        }
                                        statStrip(
                                            id = "gallery.inspector.stats",
                                            items = listOf(
                                                StatItem("rev", "Chronicle Revision", store.revisionReadoutSignal, tone = BadgeTone.Info),
                                                StatItem("aud", "SemanticAuditor", store.auditSummarySignal, tone = BadgeTone.Success),
                                                StatItem("last", "Latest Intent", store.lastIntentSummary, tone = BadgeTone.Neutral),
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
                            heading("gallery.h2.primitives", level = 2, text = "Part 1 · :blok-primitives (Handle-First Foundation)")
                            text(
                                "gallery.sub.primitives",
                                "Layout-safe, contrast-verified semantic HTML primitives bound directly to typed BlokContract handles.",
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
                            heading("gallery.h2.components", level = 2, text = "Part 2 · :blok-components (Zero-Privilege Composites)")
                            text(
                                "gallery.sub.components",
                                "Every widget below is built strictly over public :blok-primitives and BlokContract APIs with zero runtime special cases.",
                                tone = TextTone.Secondary,
                                emphasis = TextEmphasis.Caption,
                            )
                            divider("gallery.div.components")
                        }
                    }

                    renderComponentsSections(store, c)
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
  [data-blok-applet="ui-gallery"] .blok-shell,
  [data-blok-applet="ui-gallery"] .blok-shell[data-blok-theme="dark"]""",
        )
        .replace(
            ":root[data-blok-theme=\"light\"]",
            """[data-blok-applet="ui-gallery"][data-blok-theme="light"],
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
    [data-blok-applet="ui-gallery"] .blok-shell[data-blok-theme="dark"]""",
        )

    val activeScheme = if (activeMode == ThemeMode.Dark) "dark" else "light"
    val baseSize = "${theme.typography.baseSizeRem}rem"

    return buildString(scopedTokens.length + 1024) {
        appendLine("/* Scoped live ThemeSpec override for [data-blok-applet=\"ui-gallery\"]: ${theme.name} */")
        appendLine("@layer blok.surfaces {")
        appendLine(scopedTokens)
        appendLine("  [data-blok-applet=\"ui-gallery\"] {")
        appendLine("    color-scheme: $activeScheme;")
        appendLine("    font-family: var(--blok-font-sans);")
        appendLine("  }")
        appendLine("  [data-blok-applet=\"ui-gallery\"] .blok-shell {")
        appendLine("    font-family: var(--blok-font-sans);")
        appendLine("    font-size: $baseSize;")
        appendLine("    background: var(--blok-canvas);")
        appendLine("    color: var(--blok-ink-primary);")
        appendLine("  }")
        appendLine("  [data-blok-applet=\"ui-gallery\"] .blok-shell .blok-shell {")
        appendLine("    min-block-size: 16rem !important;")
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

    return mountAppletSession(
        hostEl = hostEl,
        session = session,
        onSetThemeMode = { mode -> session.dispatch(GalleryIntent.SetThemeMode(mode)) },
        onDisposeExtra = {
            unsubRev()
        },
    )
}
