package dev.blok.showcase.projections.desktop

import dev.blok.chronicle.constSignal
import dev.blok.components.AccordionItem
import dev.blok.components.BadgeTone
import dev.blok.components.StatItem
import dev.blok.components.accordionGroup
import dev.blok.components.metricCard
import dev.blok.components.progressBar
import dev.blok.components.statStrip
import dev.blok.html.rawHtml
import dev.blok.primitives.ButtonVariant
import dev.blok.primitives.TextTone
import dev.blok.primitives.codeBlock
import dev.blok.primitives.column
import dev.blok.primitives.containerBox
import dev.blok.primitives.grid
import dev.blok.primitives.heading
import dev.blok.primitives.row
import dev.blok.primitives.surface
import dev.blok.primitives.svg
import dev.blok.primitives.text
import dev.blok.showcase.contract.AegisContract
import dev.blok.showcase.model.AegisIntent
import dev.blok.showcase.state.AegisStore
import dev.blok.style.FlexAlign
import dev.blok.style.Percent
import dev.blok.style.Px
import dev.blok.style.Radii
import dev.blok.style.Rem
import dev.blok.style.RepeatAutoFit
import dev.blok.style.Space
import dev.blok.style.SpaceToken
import dev.blok.style.StyleModifier
import dev.blok.style.SurfaceElevation
import dev.blok.style.SurfaceTone
import dev.blok.style.Tone
import dev.blok.topology.IslandIsolation
import dev.blok.topology.KeyboardModel
import dev.blok.topology.SemanticIslandManifest
import dev.blok.topology.TopologyScope
import kotlinx.html.div
import kotlinx.html.span

/**
 * Section 1 (H2): Live cluster telemetry, `:blok-components` KPIs, `:blok-kotlinx-html`
 * ribbon, reactive commonMain SVG sparkline, token budget presets, and Open Shadow DOM
 * `token-allocation-chart` [dev.blok.topology.SemanticIslandNode].
 */
internal fun TopologyScope.buildTelemetrySection(
    store: AegisStore,
    contract: AegisContract,
) {
    val chronicle = store.chronicle
    surface(
        id = "sec.telemetry",
        tone = SurfaceTone.Canvas,
        padding = Space.Md,
        radius = Radii.Md,
        bordered = false,
        tag = "section",
        ariaLabel = "Cluster Economics and Telemetry",
    ) {
        column(id = "sec.telemetry.col", gap = Space.Md) {
            heading(id = "sec.telemetry.h2", level = 2, text = "Cluster Economics & Telemetry")
            text(
                id = "sec.telemetry.sub",
                content = "Fine-grained Chronicle cells, Handle-First components, reactive commonMain SVG sparkline, and Open Shadow DOM SemanticIsland.",
                tone = TextTone.Secondary,
            )

            // :blok-kotlinx-html compact telemetry ribbon bound directly to AegisContract ReadoutHandles
            rawHtml(
                id = "raw.telemetry-ribbon",
                classes = listOf("blok-panel"),
            ) {
                div(classes = "blok-row") {
                    span(classes = "blok-badge") {
                        attributes["data-tone"] = "cortex"
                        bindReadout(contract.statusReadout)
                    }
                    span(classes = "blok-text-mono") {
                        bindReadout(contract.budgetReadout)
                    }
                    span(classes = "blok-subtitle") {
                        bindReadout(contract.activeWorkstreamsReadout)
                    }
                    span(classes = "blok-text-mono") {
                        bindReadout(contract.scanStatusReadout)
                    }
                }
            }

            grid(
                id = "grid.metrics",
                columns = RepeatAutoFit(Rem(14.0)),
                gap = Space.Md,
            ) {
                metricCard(
                    id = "metric.active-agents",
                    label = "Synthesizing Agents",
                    value = chronicle.computed("ui.activeAgentsVal") { "${store.activeSynthesizingCount.value} / 3" },
                    detail = constSignal("Invariant [wip.concurrency] cap = 3"),
                    tone = SurfaceTone.Surface1,
                    badgeText = constSignal("WIP LIMIT"),
                    badgeTone = BadgeTone.Info,
                )
                metricCard(
                    id = "metric.allocated-tokens",
                    label = "Allocated Token Budget",
                    value = chronicle.computed("ui.allocVal") { "${store.allocatedTokens.value / 1000}k / ${store.maxTokenBudget.value / 1000}k" },
                    detail = chronicle.computed("ui.allocDelta") { "${store.remainingTokens.value} tokens remaining" },
                    tone = SurfaceTone.Surface1,
                    badgeText = constSignal("BUDGET"),
                    badgeTone = BadgeTone.Success,
                )
                metricCard(
                    id = "metric.safety-quorum",
                    label = "Safety Quorum Gates",
                    value = chronicle.computed("ui.gatesVal") { "${store.passedGatesCount.value} / 3 Passing" },
                    detail = chronicle.computed("ui.gatesDelta") { "${store.inReleaseCount.value} workstream(s) InRelease" },
                    tone = SurfaceTone.Surface1,
                    badgeText = constSignal("QUORUM"),
                    badgeTone = BadgeTone.Warning,
                )
                metricCard(
                    id = "metric.environment",
                    label = "Target Environment",
                    value = chronicle.computed("ui.envVal") { store.environment.value.name },
                    detail = constSignal("Governed by [canary.gate] & [production.quorum]"),
                    tone = SurfaceTone.Elevated,
                    badgeText = constSignal("RELEASE"),
                    badgeTone = BadgeTone.Neutral,
                )
            }

            statStrip(
                id = "strip.cluster-kpis",
                items = listOf(
                    StatItem(
                        id = "rev",
                        label = "Rollback Threshold",
                        value = chronicle.computed("ui.stripRollback") { "${store.clusterPolicy.autoRollbackThresholdPct.value}%" },
                        detail = constSignal("Auto-rollback saturation"),
                        tone = BadgeTone.Info,
                    ),
                    StatItem(
                        id = "verify-cap",
                        label = "Parallel Verify Cap",
                        value = chronicle.computed("ui.stripVerifyCap") { "${store.clusterPolicy.maxParallelVerify.value}x" },
                        detail = constSignal("SubBlok policy cap"),
                        tone = BadgeTone.Neutral,
                    ),
                    StatItem(
                        id = "in-release",
                        label = "Release Train",
                        value = chronicle.computed("ui.stripInRel") { "${store.inReleaseCount.value} staged" },
                        detail = constSignal("Ready for Canary/Prod"),
                        tone = BadgeTone.Success,
                    ),
                ),
            )

            containerBox(
                id = "panel.budget-bar",
                containerName = "aegis-budget-panel",
            ) {
                surface(
                    id = "panel.budget-bar.surface",
                    tone = SurfaceTone.Surface1,
                    padding = Space.Md,
                    radius = Radii.Md,
                    ariaLabel = "Cluster Token Utilization and Telemetry",
                ) {
                    column(id = "panel.budget-bar.col", gap = Space.Md) {
                        progressBar(
                            id = "meter.token-budget",
                            label = "Cluster Token Utilization",
                            value = chronicle.computed("ui.progPct") {
                                ((store.allocatedTokens.value * 100) / store.maxTokenBudget.value.coerceAtLeast(1)).coerceIn(0, 100)
                            },
                            max = 100,
                            suffix = "%",
                            tone = BadgeTone.Info,
                        )

                        // Reactive commonMain SVG telemetry sparkline
                        svg(
                            id = "svg.telemetry-sparkline",
                            viewBox = "0 0 320 56",
                            accessibleLabel = "Cluster token utilization telemetry sparkline",
                            inlineSize = Percent(100.0),
                            blockSize = Px(56),
                        ) {
                            defs {
                                linearGradient(id = "aegis-spark-grad", x1 = "0%", y1 = "0%", x2 = "100%", y2 = "0%") {
                                    stop(offset = "0%", stopColor = "var(--blok-tone-accent-border)")
                                    stop(offset = "100%", stopColor = "var(--blok-tone-cortex-border)")
                                }
                            }
                            rect(
                                x = "0",
                                y = "0",
                                width = "320",
                                height = "56",
                                rx = "6",
                                fill = "var(--blok-surface-2)",
                            )
                            polyline(
                                points = "12,44 72,38 132,28 192,24 252,20 308,20",
                                fill = "none",
                                stroke = "url(#aegis-spark-grad)",
                                strokeWidth = "2.5",
                                dynamicAttrs = mapOf(
                                    "points" to chronicle.computed("ui.sparklinePts") {
                                        val pct = ((store.allocatedTokens.value.toDouble() / store.maxTokenBudget.value.coerceAtLeast(1)) * 100.0).coerceIn(0.0, 100.0)
                                        val yEnd = (46.0 - (pct * 0.34)).toInt().coerceIn(10, 48)
                                        val yMid = (46 - (store.passedGatesCount.value * 9)).coerceIn(12, 46)
                                        "12,44 72,38 132,$yMid 192,${(yMid + yEnd) / 2} 252,$yEnd 308,$yEnd"
                                    },
                                ),
                            )
                            circle(
                                cx = "308",
                                cy = "20",
                                r = "4",
                                fill = "var(--blok-tone-cortex-border)",
                                dynamicAttrs = mapOf(
                                    "cy" to chronicle.computed("ui.sparklineDotY") {
                                        val pct = ((store.allocatedTokens.value.toDouble() / store.maxTokenBudget.value.coerceAtLeast(1)) * 100.0).coerceIn(0.0, 100.0)
                                        (46.0 - (pct * 0.34)).toInt().coerceIn(10, 48).toString()
                                    },
                                ),
                            )
                            svgText(
                                x = "12",
                                y = "16",
                                text = chronicle.computed("ui.sparklineLabel") {
                                    "LIVE TELEMETRY • ${store.allocatedTokens.value / 1000}k/${store.maxTokenBudget.value / 1000}k"
                                },
                                fill = "var(--blok-ink-secondary)",
                                fontSize = "10",
                            )
                        }
                    }
                }
            }

            // Cap 60k automatically disables itself via SimulatedGuard when allocatedTokens > 60k.
            surface(
                id = "panel.budget-presets",
                tone = SurfaceTone.Surface1,
                padding = Space.Md,
                radius = Radii.Md,
            ) {
                row(id = "row.budget-presets", gap = Space.Sm, align = FlexAlign.Center) {
                    text(
                        id = "txt.budget-label",
                        content = "Token Ceiling Presets (SimulatedGuard auto-blocks ceilings below active allocation):",
                        tone = TextTone.Secondary,
                    )
                    guardedButton(
                        id = "action.cap-60k",
                        label = constSignal("Cap 60k"),
                        accessibleLabel = constSignal("Set cluster token Cap 60k"),
                        variant = ButtonVariant.Secondary,
                    ) { AegisIntent.SetTokenBudgetCap(60_000) }
                    guardedButton(
                        id = "action.cap-100k",
                        label = constSignal("Cap 100k"),
                        accessibleLabel = constSignal("Set cluster token Cap 100k"),
                        variant = ButtonVariant.Primary,
                    ) { AegisIntent.SetTokenBudgetCap(100_000) }
                    guardedButton(
                        id = "action.cap-140k",
                        label = constSignal("Cap 140k"),
                        accessibleLabel = constSignal("Set cluster token Cap 140k"),
                        variant = ButtonVariant.Secondary,
                    ) { AegisIntent.SetTokenBudgetCap(140_000) }
                }
            }

            // Contract-verified SemanticIsland (Open Shadow DOM rendered by TokenAllocationChartRenderer)
            island(
                id = "island.token-allocation",
                manifest = SemanticIslandManifest(
                    islandType = "token-allocation-chart",
                    role = "region",
                    accessibleName = constSignal("Cluster Token Allocation Breakdown"),
                    keyboardModel = KeyboardModel.InteractiveWidget,
                    minTargetPx = 36,
                    tone = constSignal(Tone.Accent),
                ),
                props = store.tokenChartProps,
                summaryText = chronicle.computed("ui.chartSummary") {
                    "Allocated ${store.allocatedTokens.value} of ${store.maxTokenBudget.value} tokens across ${store.tasks.value.size} workstreams."
                },
                modifier = StyleModifier.Empty
                    .padding(SpaceToken.Md)
                    .elevation(SurfaceElevation.Surface1),
                isolation = IslandIsolation.Shadow,
            )

            accordionGroup(
                id = "accordion.telemetry-notes",
                items = listOf(
                    AccordionItem(
                        id = "architecture",
                        title = "Multi-Projection & MVCC Architecture Notes",
                        initiallyOpen = false,
                    ) {
                        text(
                            id = "txt.arch-note",
                            content = "Desktop, Mobile, and Markup projections all bind the same AegisContract handles against one Chronicle instance.",
                            tone = TextTone.Secondary,
                        )
                        codeBlock(
                            id = "code.arch-endpoints",
                            code = "GET /?projection=desktop|mobile|markup • /agent/snapshot • POST /mcp",
                            language = "http",
                        )
                    },
                ),
            )
        }
    }
}
