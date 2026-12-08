package dev.blok.showcase

import dev.blok.chronicle.NodeId
import dev.blok.chronicle.Signal
import dev.blok.chronicle.constSignal
import dev.blok.components.AccordionItem
import dev.blok.components.BadgeTone
import dev.blok.components.StatItem
import dev.blok.components.accordionGroup
import dev.blok.components.alertBanner
import dev.blok.components.commandBar
import dev.blok.components.metricCard
import dev.blok.components.progressBar
import dev.blok.components.statStrip
import dev.blok.components.statusBadge
import dev.blok.contract.ActionHandle
import dev.blok.contract.ChoiceHandle
import dev.blok.contract.ChoiceHandleOption
import dev.blok.contract.HandleId
import dev.blok.contract.OverlayHandle
import dev.blok.contract.RangeFieldHandle
import dev.blok.contract.TextFieldHandle
import dev.blok.html.rawHtml
import dev.blok.primitives.ButtonVariant
import dev.blok.primitives.TextEmphasis
import dev.blok.primitives.TextTone
import dev.blok.primitives.button
import dev.blok.primitives.choiceGroup
import dev.blok.primitives.codeBlock
import dev.blok.primitives.column
import dev.blok.primitives.containerBox
import dev.blok.primitives.dialog
import dev.blok.primitives.disclosure
import dev.blok.primitives.grid
import dev.blok.primitives.heading
import dev.blok.primitives.rangeInput
import dev.blok.primitives.row
import dev.blok.primitives.surface
import dev.blok.primitives.svg
import dev.blok.primitives.text
import dev.blok.primitives.textInput
import dev.blok.spec.mountSubBlok
import dev.blok.style.FlexAlign
import dev.blok.style.FlexJustify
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
import dev.blok.style.ThemeMode
import dev.blok.style.Tone
import dev.blok.topology.IslandIsolation
import dev.blok.topology.KeyboardModel
import dev.blok.topology.LayoutKind
import dev.blok.topology.PrimitiveElementNode
import dev.blok.topology.SemanticIslandManifest
import dev.blok.topology.TopologyScope
import kotlinx.html.div
import kotlinx.html.span

/**
 * Desktop projection (`ProjectionId.Desktop`) for **Aegis Mission Control**.
 *
 * Built 100% on:
 * - Handle-First [AegisContract] bindings (`choiceGroup`, `commandBar`, `button`, `rangeInput`, `rawHtml`)
 * - `:blok-primitives` (`surface`, `row`, `column`, `grid`, `containerBox`, `heading`, `text`, `codeBlock`, `svg`, `dialog`, `disclosure`)
 * - `:blok-components` (`statusBadge`, `metricCard`, `progressBar`, `statStrip`, `alertBanner`, `commandBar`, `accordionGroup`)
 * - `:blok-kotlinx-html` (`rawHtml` telemetry ribbon with `bindReadout`)
 * - `SimulatedGuard`-governed actions, fractal `ClusterPolicySubBlok`, and Open Shadow DOM `SemanticIsland`.
 */
internal fun TopologyScope.buildAegisDesktopProjection(
    store: AegisStore,
    contract: AegisContract,
) {
    column(id = "desktop.root", gap = Space.Lg) {
        buildHeader(store, contract)
        buildTelemetrySection(store, contract)

        whenTrue(
            id = "route.quorum-view",
            condition = contract.showQuorumSignal,
        ) {
            buildQuorumSection(store, contract)
        }

        whenTrue(
            id = "route.workstreams-view",
            condition = contract.showWorkstreamsSignal,
        ) {
            buildWorkstreamMatrixSection(store, contract)
        }

        buildFooter()
        buildSpawnWorkstreamDialog(store)
    }
}

private fun TopologyScope.guardedButton(
    id: String,
    label: Signal<String>,
    accessibleLabel: Signal<String>? = null,
    variant: ButtonVariant = ButtonVariant.Secondary,
    guarded: Boolean = true,
    onClick: () -> AegisIntent,
) {
    val styles = linkedMapOf(
        "min-block-size" to "var(--blok-target-min, 36px)",
        "min-inline-size" to "var(--blok-target-min, 36px)",
    )
    when (variant) {
        ButtonVariant.Primary -> {
            styles["background"] = "var(--blok-tone-accent-surface)"
            styles["color"] = "var(--blok-tone-accent-ink)"
            styles["border-color"] = "var(--blok-tone-accent-border)"
        }
        ButtonVariant.Secondary -> {
            styles["background"] = "var(--blok-surface-bg, var(--blok-surface-1))"
            styles["color"] = "var(--blok-surface-fg, var(--blok-ink-primary))"
            styles["border-color"] = "var(--blok-border-strong)"
        }
        ButtonVariant.Danger -> {
            styles["background"] = "var(--blok-tone-danger-surface)"
            styles["color"] = "var(--blok-tone-danger-ink)"
            styles["border-color"] = "var(--blok-tone-danger-border)"
        }
        ButtonVariant.Ghost -> {
            styles["background"] = "transparent"
            styles["color"] = "var(--blok-surface-fg, var(--blok-ink-primary))"
            styles["border-color"] = "transparent"
        }
    }
    val dynAttrs = linkedMapOf<String, Signal<String?>>()
    accessibleLabel?.let { dynAttrs["aria-label"] = it }

    addNode(
        PrimitiveElementNode(
            id = NodeId(id),
            tag = "button",
            classes = listOf("blok-prim-button", "blok-prim-button-${variant.name.lowercase()}"),
            staticAttrs = mapOf("type" to "button", "data-variant" to variant.name.lowercase()),
            dynamicAttrs = dynAttrs,
            inlineStyles = styles,
            text = label,
            guard = if (guarded) guardFor(id, onClick) else null,
            onClick = onClick,
            surfaceContext = surfaceContext,
            interactive = true,
        ),
    )
}

/** Sticky top bar with framework status pills, Handle-First route choiceGroup, OKLCH theme toggle, and native modal trigger. */
private fun TopologyScope.buildHeader(
    store: AegisStore,
    contract: AegisContract,
) {
    val chronicle = store.chronicle
    surface(
        id = "landmark.header",
        tone = SurfaceTone.Surface1,
        padding = Space.Md,
        radius = Radii.Md,
        tag = "header",
        ariaLabel = "Mission Control Header",
    ) {
        row(id = "header.row", gap = Space.Md, align = FlexAlign.Center, justify = FlexJustify.Between) {
            row(id = "header.brand", gap = Space.Sm, align = FlexAlign.Center) {
                statusBadge(
                    id = "badge.framework",
                    label = "BLOK • MULTI-PROJECTION MVCC",
                    tone = BadgeTone.Info,
                )
                statusBadge(
                    id = "badge.active-env",
                    label = chronicle.computed("ui.envBadge") { "ENV: ${store.environment.value.name.uppercase()}" },
                    tone = when (store.environment.currentUntracked()) {
                        ReleaseEnvironment.Staging -> BadgeTone.Neutral
                        ReleaseEnvironment.Canary -> BadgeTone.Warning
                        ReleaseEnvironment.Production -> BadgeTone.Success
                    },
                )
                choiceGroup(
                    id = "nav.routes",
                    handle = contract.navRoute,
                    label = "Mission Control Views",
                )
            }
            row(id = "header.controls", gap = Space.Sm, align = FlexAlign.Center) {
                guardedButton(
                    id = "action.toggle-theme",
                    label = chronicle.computed("ui.themeBtn") {
                        if (store.themeMode.value == ThemeMode.Dark) "Switch to Light OKLCH" else "Switch to Dark OKLCH"
                    },
                    accessibleLabel = chronicle.computed("ui.themeBtnAcc") {
                        if (store.themeMode.value == ThemeMode.Dark) "Switch to Light OKLCH theme" else "Switch to Dark OKLCH theme"
                    },
                    variant = ButtonVariant.Secondary,
                    guarded = false,
                ) { AegisIntent.ToggleTheme }

                guardedButton(
                    id = "action.open-spawn-modal",
                    label = constSignal("Spawn Workstream"),
                    accessibleLabel = constSignal("Spawn Workstream modal"),
                    variant = ButtonVariant.Primary,
                    guarded = false,
                ) { AegisIntent.OpenSpawnModal }
            }
        }
    }
}

/** Section 1 (H2): Live cluster telemetry, `:blok-components` KPIs, `:blok-kotlinx-html` ribbon, reactive SVG sparkline, and Open Shadow DOM SemanticIsland. */
private fun TopologyScope.buildTelemetrySection(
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

            // Contract-verified SemanticIsland (defaults to Open Shadow DOM)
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

/** Section 2 (H2): Safety quorum gate toggles, Handle-First async scan & release controls, SimulatedGuard Production trigger, and Policy Sub-Blok. */
private fun TopologyScope.buildQuorumSection(
    store: AegisStore,
    contract: AegisContract,
) {
    val chronicle = store.chronicle
    surface(
        id = "sec.quorum",
        tone = SurfaceTone.Canvas,
        padding = Space.Md,
        radius = Radii.Md,
        bordered = false,
        tag = "section",
        ariaLabel = "Safety Quorum and Release Promotion",
    ) {
        column(id = "sec.quorum.col", gap = Space.Md) {
            heading(id = "sec.quorum.h2", level = 2, text = "Safety Quorum & Release Promotion")
            text(
                id = "sec.quorum.sub",
                content = "Toggle gates, run Handle-First async EffectRuntime scans, configure ClusterPolicySubBlok, and watch SimulatedGuard unlock Production.",
                tone = TextTone.Secondary,
            )

            alertBanner(
                id = "banner.quorum-readiness",
                title = "Production Quorum Gate Status",
                message = chronicle.computed("ui.quorumBanner") {
                    val passed = store.passedGatesCount.value
                    val active = store.activeSynthesizingCount.value
                    if (passed == 3 && active == 0) {
                        "All 3 safety gates pass and 0 agents are synthesizing — Promote to Production is unlocked."
                    } else {
                        "Quorum requires 3/3 gates (currently $passed/3) and 0 synthesizing agents (currently $active)."
                    }
                },
                tone = BadgeTone.Info,
            )

            surface(
                id = "panel.quorum",
                tone = SurfaceTone.Surface1,
                padding = Space.Md,
                radius = Radii.Md,
            ) {
                column(id = "panel.quorum.col", gap = Space.Md) {
                    row(id = "row.gates", gap = Space.Sm) {
                        guardedButton(
                            id = "action.gate-security",
                            label = chronicle.computed("ui.gateSecLbl") {
                                if (store.securityAuditPassed.value) "Security Audit: PASS" else "Security Audit: FAIL"
                            },
                            accessibleLabel = chronicle.computed("ui.gateSecAcc") {
                                if (store.securityAuditPassed.value) "Toggle Security Audit: PASS gate" else "Toggle Security Audit: FAIL gate"
                            },
                            variant = ButtonVariant.Secondary,
                        ) { AegisIntent.ToggleSafetyGate(SafetyGate.SecurityAudit) }

                        guardedButton(
                            id = "action.gate-fuzzer",
                            label = chronicle.computed("ui.gateFuzzLbl") {
                                if (store.specFuzzerPassed.value) "Spec Fuzzer: PASS" else "Spec Fuzzer: FAIL"
                            },
                            accessibleLabel = chronicle.computed("ui.gateFuzzAcc") {
                                if (store.specFuzzerPassed.value) "Toggle Spec Fuzzer: PASS gate" else "Toggle Spec Fuzzer: FAIL gate"
                            },
                            variant = ButtonVariant.Secondary,
                        ) { AegisIntent.ToggleSafetyGate(SafetyGate.SpecFuzzer) }

                        guardedButton(
                            id = "action.gate-slo",
                            label = chronicle.computed("ui.gateSloLbl") {
                                if (store.canarySloHealthy.value) "Canary SLO: PASS" else "Canary SLO: FAIL"
                            },
                            accessibleLabel = chronicle.computed("ui.gateSloAcc") {
                                if (store.canarySloHealthy.value) "Toggle Canary SLO: PASS gate" else "Toggle Canary SLO: FAIL gate"
                            },
                            variant = ButtonVariant.Secondary,
                        ) { AegisIntent.ToggleSafetyGate(SafetyGate.CanarySlo) }
                    }

                    // Handle-First async scan & threshold controls
                    row(id = "row.async-scan", gap = Space.Sm, align = FlexAlign.Center) {
                        button(
                            id = "action.run-async-scan",
                            handle = contract.runAsyncScan,
                            label = chronicle.computed("ui.scanBtnLbl") {
                                val active = store.activeScanId.value
                                if (active != null) "Re-Run Async Security Scan (#$active active)" else "Run Async Security Scan"
                            },
                            variant = ButtonVariant.Primary,
                        )

                        text(
                            id = "txt.async-scan-status",
                            handle = contract.scanStatusReadout,
                            tone = TextTone.Secondary,
                            emphasis = TextEmphasis.Code,
                            tag = "span",
                        )
                    }

                    rangeInput(
                        id = "field.rollback-threshold-slider",
                        handle = contract.rollbackThreshold,
                        label = "Contract Auto-Rollback Threshold (%)",
                        valueSuffix = "%",
                    )

                    // Handle-First Canary & Rollback + SimulatedGuard Production promotion
                    row(id = "row.promotion", gap = Space.Sm) {
                        button(
                            id = "action.promote-canary",
                            handle = contract.approveRelease,
                            label = "Promote to Canary",
                            variant = ButtonVariant.Secondary,
                        )

                        guardedButton(
                            id = "action.promote-production",
                            label = constSignal("Promote to Production"),
                            accessibleLabel = constSignal("Promote to Production environment"),
                            variant = ButtonVariant.Primary,
                            guarded = true,
                        ) { AegisIntent.PromoteEnvironment(ReleaseEnvironment.Production) }

                        button(
                            id = "action.emergency-rollback",
                            handle = contract.resetIncident,
                            label = "Rollback to Staging",
                            variant = ButtonVariant.Danger,
                        )
                    }
                }
            }

            // Embedded Fractal Sub-Blok lifting child intents into AegisIntent.ClusterPolicy
            mountSubBlok(
                chronicle = chronicle,
                namespace = "policy",
                childStore = store.clusterPolicy,
                liftIntent = { childIntent: ClusterPolicyIntent -> AegisIntent.ClusterPolicy(childIntent) },
            ) { policy ->
                buildClusterPolicySubBlok(policy)
            }
        }
    }
}

/** Section 3 (H2): Handle-First commandBar + filter/sort controls + keyed workstream card matrix. */
private fun TopologyScope.buildWorkstreamMatrixSection(
    store: AegisStore,
    contract: AegisContract,
) {
    val statusFilterHandle = ChoiceHandle(
        id = HandleId("desktop.status-filter"),
        selected = store.statusFilter,
        options = listOf(
            ChoiceHandleOption(StatusFilter.All, "All"),
            ChoiceHandleOption(StatusFilter.Active, "Synthesizing"),
            ChoiceHandleOption(StatusFilter.ReleaseReady, "Verified & Release"),
            ChoiceHandleOption(StatusFilter.Queued, "Queued"),
        ),
        onSelect = { AegisIntent.SetStatusFilter(it) },
    )
    val sortOrderHandle = ChoiceHandle(
        id = HandleId("desktop.sort-order"),
        selected = store.sortOrder,
        options = listOf(
            ChoiceHandleOption(WorkstreamSort.PriorityOrder, "By Priority"),
            ChoiceHandleOption(WorkstreamSort.TokenCostDesc, "By Token Cost"),
            ChoiceHandleOption(WorkstreamSort.LifecycleStage, "By Stage"),
        ),
        onSelect = { AegisIntent.SetSortOrder(it) },
    )

    surface(
        id = "sec.workstreams",
        tone = SurfaceTone.Canvas,
        padding = Space.Md,
        radius = Radii.Md,
        bordered = false,
        tag = "section",
        ariaLabel = "Agent Workstream Matrix",
    ) {
        column(id = "sec.workstreams.col", gap = Space.Md) {
            heading(id = "sec.workstreams.h2", level = 2, text = "Agent Workstream Matrix")
            text(
                id = "sec.workstreams.sub",
                content = "Handle-First commandBar search + keyed cards reordered atomically via Element.moveBefore().",
                tone = TextTone.Secondary,
            )

            commandBar(
                id = "field.search-workstreams",
                searchHandle = contract.searchQuery,
                searchLabel = "Search workstreams",
                searchPlaceholder = "Filter by title, module, or agent...",
                actions = emptyList(),
            )

            row(id = "row.workstream-filters", gap = Space.Md) {
                choiceGroup(
                    id = "choice.status-filter",
                    handle = statusFilterHandle,
                    label = "Filter workstreams by status",
                )
                choiceGroup(
                    id = "choice.sort-order",
                    handle = sortOrderHandle,
                    label = "Sort workstreams",
                )
            }

            keyedList(
                id = "list.workstreams",
                items = store.visibleWorkstreams,
                keyOf = { it.id },
                layout = LayoutKind.AutoCardSubgrid,
                emptyMessage = "No agent workstreams match the current filter.",
            ) { key, itemSig ->
                buildWorkstreamCard(store, key, itemSig)
            }
        }
    }
}

/**
 * Renders a single primitive card for an [AgentWorkstream].
 * Each action supplies a disambiguated accessible name verified by [dev.blok.spec.SemanticAuditor].
 */
private fun TopologyScope.buildWorkstreamCard(
    store: AegisStore,
    key: String,
    itemSig: Signal<AgentWorkstream>,
) {
    val chronicle = store.chronicle
    val titleSig = chronicle.computed("card.$key.title") { itemSig.value.title }

    surface(
        id = "card.$key",
        tone = SurfaceTone.Surface1,
        padding = Space.Md,
        radius = Radii.Md,
        tag = "article",
        ariaLabel = "Workstream $key",
    ) {
        column(id = "card.$key.col", gap = Space.Sm) {
            row(id = "card.$key.head", gap = Space.Sm, align = FlexAlign.Center, justify = FlexJustify.Between) {
                heading(id = "card.$key.h3", level = 3, text = titleSig)
                row(id = "card.$key.badges", gap = Space.Xs) {
                    statusBadge(
                        id = "card.$key.status",
                        label = chronicle.computed("card.$key.statusTxt") { itemSig.value.status.name },
                        tone = BadgeTone.Info,
                    )
                    statusBadge(
                        id = "card.$key.priority",
                        label = chronicle.computed("card.$key.prioTxt") { itemSig.value.priority.name },
                        tone = BadgeTone.Neutral,
                    )
                }
            }

            text(
                id = "card.$key.meta",
                content = chronicle.computed("card.$key.metaTxt") {
                    val w = itemSig.value
                    "${w.ownerAgent} • ${w.moduleName} • ${w.tokenCost} tokens"
                },
                tone = TextTone.Secondary,
                emphasis = TextEmphasis.Code,
            )

            row(id = "card.$key.actions", gap = Space.Xs) {
                whenTrue(
                    id = "card.$key.can-dispatch",
                    condition = chronicle.computed("card.$key.isQueued") {
                        val s = itemSig.value.status
                        s == WorkstreamStatus.Queued || s == WorkstreamStatus.RolledBack
                    },
                ) {
                    guardedButton(
                        id = "action.dispatch.$key",
                        label = constSignal("Dispatch Agent"),
                        accessibleLabel = chronicle.computed("card.$key.dispAcc") {
                            "Dispatch Agent for ${itemSig.value.title}"
                        },
                        variant = ButtonVariant.Primary,
                    ) { AegisIntent.DispatchWorkstream(key) }
                }

                whenTrue(
                    id = "card.$key.can-verify",
                    condition = chronicle.computed("card.$key.isSynth") {
                        itemSig.value.status == WorkstreamStatus.Synthesizing
                    },
                ) {
                    guardedButton(
                        id = "action.verify.$key",
                        label = constSignal("Complete Verification"),
                        accessibleLabel = chronicle.computed("card.$key.verAcc") {
                            "Complete Verification for ${itemSig.value.title}"
                        },
                        variant = ButtonVariant.Primary,
                    ) { AegisIntent.CompleteVerification(key) }
                }

                whenTrue(
                    id = "card.$key.can-stage",
                    condition = chronicle.computed("card.$key.isVer") {
                        itemSig.value.status == WorkstreamStatus.Verified
                    },
                ) {
                    guardedButton(
                        id = "action.stage.$key",
                        label = constSignal("Stage for Release"),
                        accessibleLabel = chronicle.computed("card.$key.stgAcc") {
                            "Stage for Release ${itemSig.value.title}"
                        },
                        variant = ButtonVariant.Secondary,
                    ) { AegisIntent.StageForRelease(key) }
                }

                whenTrue(
                    id = "card.$key.can-dealloc",
                    condition = chronicle.computed("card.$key.isAlloc") {
                        itemSig.value.consumesBudget
                    },
                ) {
                    guardedButton(
                        id = "action.deallocate.$key",
                        label = constSignal("Deallocate"),
                        accessibleLabel = chronicle.computed("card.$key.deAcc") {
                            "Deallocate ${itemSig.value.title}"
                        },
                        variant = ButtonVariant.Danger,
                    ) { AegisIntent.DeallocateWorkstream(key) }
                }
            }

            disclosure(
                id = "disclosure.inspect.$key",
                summary = "Spec Details",
            ) {
                text(
                    id = "pop.$key.summary",
                    content = chronicle.computed("pop.$key.txt") {
                        val w = itemSig.value
                        "ID: ${w.id} | Agent: ${w.ownerAgent} | Module: ${w.moduleName} | Cost: ${w.tokenCost} tokens | Consumes Budget: ${w.consumesBudget}"
                    },
                    tone = TextTone.Secondary,
                    emphasis = TextEmphasis.Code,
                )
            }
        }
    }
}

/** Footer landmark summarizing the active framework & agent control plane endpoints. */
private fun TopologyScope.buildFooter() {
    row(id = "landmark.footer", gap = Space.Md, align = FlexAlign.Center, justify = FlexJustify.Between, tag = "footer") {
        text(
            id = "footer.credit",
            content = "Blok Experimental Kotlin Web Framework • Handle-First Contract + Multi-Projection Chronicle + OKLCH",
            tone = TextTone.Secondary,
        )
        text(
            id = "footer.protocol",
            content = "Agent Protocol: window.__BLOK_AGENT__, /agent/snapshot & POST /mcp",
            tone = TextTone.Secondary,
            emphasis = TextEmphasis.Code,
        )
    }
}

/** Native `<dialog closedby="any">` modal for creating a new workstream. */
private fun TopologyScope.buildSpawnWorkstreamDialog(store: AegisStore) {
    val overlayHandle = OverlayHandle(
        id = HandleId("dialog.spawn-workstream"),
        isOpen = store.createDialogOpen,
        onClose = { AegisIntent.CloseSpawnModal },
        onOpen = { AegisIntent.OpenSpawnModal },
        modal = true,
    )
    val draftTitleHandle = TextFieldHandle(
        id = HandleId("field.draft-title"),
        value = store.draftTitle,
        onInput = { AegisIntent.UpdateDraftTitle(it) },
    )
    val draftModuleHandle = TextFieldHandle(
        id = HandleId("field.draft-module"),
        value = store.draftModule,
        onInput = { AegisIntent.UpdateDraftModule(it) },
    )
    val draftTokensHandle = RangeFieldHandle(
        id = HandleId("field.draft-tokens"),
        value = store.draftTokens,
        min = 8_000,
        max = 40_000,
        step = 2_000,
        onChange = { AegisIntent.UpdateDraftTokens(it) },
    )
    val draftPriorityHandle = ChoiceHandle(
        id = HandleId("choice.draft-priority"),
        selected = store.draftPriority,
        options = listOf(
            ChoiceHandleOption(Priority.Critical, "Critical"),
            ChoiceHandleOption(Priority.High, "High"),
            ChoiceHandleOption(Priority.Standard, "Standard"),
        ),
        onSelect = { AegisIntent.UpdateDraftPriority(it) },
    )
    val submitHandle = ActionHandle(
        id = HandleId("action.submit-workstream"),
        intent = { AegisIntent.SubmitNewWorkstream },
    )

    dialog(
        id = "dialog.spawn-workstream",
        handle = overlayHandle,
        title = "Spawn New Agent Workstream",
    ) {
        column(id = "dialog.spawn.col", gap = Space.Md) {
            textInput(
                id = "field.draft-title",
                handle = draftTitleHandle,
                label = "Workstream Title",
                placeholder = "e.g. Zero-Copy Binary Wire Codec",
            )
            textInput(
                id = "field.draft-module",
                handle = draftModuleHandle,
                label = "Target Gradle Module",
                placeholder = ":blok-core",
            )
            rangeInput(
                id = "field.draft-tokens",
                handle = draftTokensHandle,
                label = "Token Allocation Budget",
                valueSuffix = " tok",
            )
            choiceGroup(
                id = "choice.draft-priority",
                handle = draftPriorityHandle,
                label = "Workstream Priority",
            )
            surface(id = "panel.draft-preflight", tone = SurfaceTone.Surface2, padding = Space.Sm, radius = Radii.Sm) {
                column(id = "panel.draft-preflight.col", gap = Space.Xs) {
                    statusBadge(id = "badge.preflight", label = "SPECULATIVE PRE-FLIGHT", tone = BadgeTone.Info)
                    text(id = "txt.draft-preflight", content = store.draftPreflightSummary, emphasis = TextEmphasis.Code)
                }
            }
            row(id = "row.dialog-actions", gap = Space.Sm) {
                button(
                    id = "action.submit-workstream",
                    handle = submitHandle,
                    label = "Create Queued Workstream",
                    variant = ButtonVariant.Primary,
                    guarded = true,
                )
            }
        }
    }
}
