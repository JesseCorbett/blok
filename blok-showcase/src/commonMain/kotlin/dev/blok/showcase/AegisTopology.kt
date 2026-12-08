package dev.blok.showcase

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
import dev.blok.html.rawHtml
import dev.blok.primitives.ButtonVariant
import dev.blok.primitives.TextEmphasis
import dev.blok.primitives.TextTone
import dev.blok.primitives.button
import dev.blok.primitives.choiceGroup
import dev.blok.primitives.codeBlock
import dev.blok.primitives.column
import dev.blok.primitives.containerBox
import dev.blok.primitives.grid
import dev.blok.primitives.rangeInput
import dev.blok.primitives.surface
import dev.blok.primitives.svg
import dev.blok.primitives.text
import dev.blok.spec.mountSubBlok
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
import dev.blok.topology.AutocompleteToken
import dev.blok.topology.DialogCommand
import dev.blok.topology.DocumentBuilder
import dev.blok.topology.FlowScope
import dev.blok.topology.H2
import dev.blok.topology.H3
import dev.blok.topology.IslandIsolation
import dev.blok.topology.KeyboardModel
import dev.blok.topology.LayoutKind
import dev.blok.topology.SegmentedOption
import dev.blok.topology.SemanticIslandManifest
import dev.blok.topology.section
import kotlinx.html.div
import kotlinx.html.span

/**
 * Desktop projection (`ProjectionId.Desktop`) for **Aegis Mission Control**.
 *
 * Built with:
 * - Handle-First [AegisContract] bindings (`choiceGroup`, `commandBar`, `button`, `rangeInput`, `rawHtml`)
 * - `:blok-primitives` (`surface`, `column`, `grid`, `containerBox`, `text`, `codeBlock`, `svg`)
 * - `:blok-components` (`statusBadge`, `metricCard`, `progressBar`, `statStrip`, `alertBanner`, `commandBar`, `accordionGroup`)
 * - `:blok-kotlinx-html` (`rawHtml` telemetry ribbon with `bindReadout`)
 * - `SimulatedGuard`-governed `actionTrigger`s, fractal `ClusterPolicySubBlok`, and Open Shadow DOM `SemanticIsland`.
 */
internal fun DocumentBuilder<AegisIntent>.buildAegisDesktopProjection(
    store: AegisStore,
    contract: AegisContract,
) {
    buildHeader(store, contract)

    main(
        title = constSignal("Aegis Agent Fleet & Release Orchestrator"),
        subtitle = constSignal("Handle-First AegisContract • Primitives & Components • MVCC SimulatedGuard • Multi-Projection Chronicle."),
    ) {
        buildTelemetrySection(store, contract)

        showWhen(
            id = "route.quorum-view",
            condition = contract.showQuorumSignal,
        ) {
            buildQuorumSection(store, contract)
        }

        showWhen(
            id = "route.workstreams-view",
            condition = contract.showWorkstreamsSignal,
        ) {
            buildWorkstreamMatrixSection(store, contract)
        }
    }

    buildFooter()
    buildSpawnWorkstreamDialog(store)
}

/** Sticky top bar with framework status pills, Handle-First route choiceGroup, OKLCH theme toggle, and native modal invoker. */
private fun DocumentBuilder<AegisIntent>.buildHeader(
    store: AegisStore,
    contract: AegisContract,
) {
    val chronicle = store.chronicle
    header {
        row("header.brand") {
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
        row("header.controls", pushToEnd = true) {
            actionTrigger(
                id = "action.toggle-theme",
                label = chronicle.computed("ui.themeBtn") {
                    if (store.themeMode.value == ThemeMode.Dark) "Switch to Light OKLCH" else "Switch to Dark OKLCH"
                },
                accessibleName = chronicle.computed("ui.themeBtnAcc") {
                    if (store.themeMode.value == ThemeMode.Dark) "Switch to Light OKLCH theme" else "Switch to Dark OKLCH theme"
                },
                tone = constSignal(Tone.Neutral),
                showGuardHint = false,
            ) { AegisIntent.ToggleTheme }

            dialogInvoker(
                id = "action.open-spawn-modal",
                label = "Spawn Workstream",
                accessibleName = "Spawn Workstream modal",
                targetDialogId = "dialog.spawn-workstream",
                command = DialogCommand.ShowModal,
                tone = Tone.Accent,
                onInvokeIntent = { AegisIntent.OpenSpawnModal },
            )
        }
    }
}

/** Section 1 (H2): Live cluster telemetry, `:blok-components` KPIs, `:blok-kotlinx-html` ribbon, reactive SVG sparkline, and Open Shadow DOM SemanticIsland. */
private fun FlowScope<H2, AegisIntent>.buildTelemetrySection(
    store: AegisStore,
    contract: AegisContract,
) {
    val chronicle = store.chronicle
    section(
        id = "sec.telemetry",
        heading = "Cluster Economics & Telemetry",
        subtitle = "Fine-grained Chronicle cells, Handle-First components, reactive commonMain SVG sparkline, and Open Shadow DOM SemanticIsland.",
    ) {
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
        panel("panel.budget-presets") {
            row("row.budget-presets") {
                text(
                    id = "txt.budget-label",
                    literal = "Token Ceiling Presets (SimulatedGuard auto-blocks ceilings below active allocation):",
                    subtle = true,
                )
                actionTrigger(
                    id = "action.cap-60k",
                    label = "Cap 60k",
                    accessibleName = "Set cluster token Cap 60k",
                    tone = Tone.Neutral,
                ) { AegisIntent.SetTokenBudgetCap(60_000) }
                actionTrigger(
                    id = "action.cap-100k",
                    label = "Cap 100k",
                    accessibleName = "Set cluster token Cap 100k",
                    tone = Tone.Accent,
                ) { AegisIntent.SetTokenBudgetCap(100_000) }
                actionTrigger(
                    id = "action.cap-140k",
                    label = "Cap 140k",
                    accessibleName = "Set cluster token Cap 140k",
                    tone = Tone.Success,
                ) { AegisIntent.SetTokenBudgetCap(140_000) }
            }
        }

        // Contract-verified SemanticIsland (defaults to Open Shadow DOM)
        semanticIsland(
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

/** Section 2 (H2): Safety quorum gate toggles, Handle-First async scan & release controls, SimulatedGuard Production trigger, and Policy Sub-Blok. */
private fun FlowScope<H2, AegisIntent>.buildQuorumSection(
    store: AegisStore,
    contract: AegisContract,
) {
    val chronicle = store.chronicle
    section(
        id = "sec.quorum",
        heading = "Safety Quorum & Release Promotion",
        subtitle = "Toggle gates, run Handle-First async EffectRuntime scans, configure ClusterPolicySubBlok, and watch SimulatedGuard unlock Production.",
    ) {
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

        panel("panel.quorum") {
            row("row.gates") {
                actionTrigger(
                    id = "action.gate-security",
                    label = chronicle.computed("ui.gateSecLbl") {
                        if (store.securityAuditPassed.value) "Security Audit: PASS" else "Security Audit: FAIL"
                    },
                    accessibleName = chronicle.computed("ui.gateSecAcc") {
                        if (store.securityAuditPassed.value) "Toggle Security Audit: PASS gate" else "Toggle Security Audit: FAIL gate"
                    },
                    tone = chronicle.computed("ui.gateSecTone") {
                        if (store.securityAuditPassed.value) Tone.Success else Tone.Danger
                    },
                ) { AegisIntent.ToggleSafetyGate(SafetyGate.SecurityAudit) }

                actionTrigger(
                    id = "action.gate-fuzzer",
                    label = chronicle.computed("ui.gateFuzzLbl") {
                        if (store.specFuzzerPassed.value) "Spec Fuzzer: PASS" else "Spec Fuzzer: FAIL"
                    },
                    accessibleName = chronicle.computed("ui.gateFuzzAcc") {
                        if (store.specFuzzerPassed.value) "Toggle Spec Fuzzer: PASS gate" else "Toggle Spec Fuzzer: FAIL gate"
                    },
                    tone = chronicle.computed("ui.gateFuzzTone") {
                        if (store.specFuzzerPassed.value) Tone.Success else Tone.Danger
                    },
                ) { AegisIntent.ToggleSafetyGate(SafetyGate.SpecFuzzer) }

                actionTrigger(
                    id = "action.gate-slo",
                    label = chronicle.computed("ui.gateSloLbl") {
                        if (store.canarySloHealthy.value) "Canary SLO: PASS" else "Canary SLO: FAIL"
                    },
                    accessibleName = chronicle.computed("ui.gateSloAcc") {
                        if (store.canarySloHealthy.value) "Toggle Canary SLO: PASS gate" else "Toggle Canary SLO: FAIL gate"
                    },
                    tone = chronicle.computed("ui.gateSloTone") {
                        if (store.canarySloHealthy.value) Tone.Success else Tone.Danger
                    },
                ) { AegisIntent.ToggleSafetyGate(SafetyGate.CanarySlo) }
            }

            // Handle-First async scan & threshold controls
            row("row.async-scan") {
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
            row("row.promotion") {
                button(
                    id = "action.promote-canary",
                    handle = contract.approveRelease,
                    label = "Promote to Canary",
                    variant = ButtonVariant.Secondary,
                )

                actionTrigger(
                    id = "action.promote-production",
                    label = "Promote to Production",
                    accessibleName = "Promote to Production environment",
                    tone = Tone.Success,
                ) { AegisIntent.PromoteEnvironment(ReleaseEnvironment.Production) }

                button(
                    id = "action.emergency-rollback",
                    handle = contract.resetIncident,
                    label = "Rollback to Staging",
                    variant = ButtonVariant.Danger,
                )
            }
        }

        // Embedded Fractal Sub-Blok inheriting H3 from sec.quorum and lifting child intents into AegisIntent.ClusterPolicy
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

/** Section 3 (H2): Handle-First commandBar + filter/sort controls + keyed CSS Subgrid card matrix. */
private fun FlowScope<H2, AegisIntent>.buildWorkstreamMatrixSection(
    store: AegisStore,
    contract: AegisContract,
) {
    section(
        id = "sec.workstreams",
        heading = "Agent Workstream Matrix",
        subtitle = "Handle-First commandBar search + CSS Subgrid cards reordered atomically via Element.moveBefore().",
    ) {
        commandBar(
            id = "field.search-workstreams",
            searchHandle = contract.searchQuery,
            searchLabel = "Search workstreams",
            searchPlaceholder = "Filter by title, module, or agent...",
            actions = emptyList(),
        )

        row("row.workstream-filters") {
            segmentedChoice(
                id = "choice.status-filter",
                groupLabel = "Filter workstreams by status",
                selected = store.statusFilter,
                options = listOf(
                    SegmentedOption(StatusFilter.All, "All", "Filter All workstreams"),
                    SegmentedOption(StatusFilter.Active, "Synthesizing", "Filter Synthesizing workstreams"),
                    SegmentedOption(StatusFilter.ReleaseReady, "Verified & Release", "Filter Verified & Release workstreams"),
                    SegmentedOption(StatusFilter.Queued, "Queued", "Filter Queued workstreams"),
                ),
                onSelect = { AegisIntent.SetStatusFilter(it) },
            )

            segmentedChoice(
                id = "choice.sort-order",
                groupLabel = "Sort workstreams",
                selected = store.sortOrder,
                options = listOf(
                    SegmentedOption(WorkstreamSort.PriorityOrder, "By Priority", "Sort By Priority"),
                    SegmentedOption(WorkstreamSort.TokenCostDesc, "By Token Cost", "Sort By Token Cost"),
                    SegmentedOption(WorkstreamSort.LifecycleStage, "By Stage", "Sort By Stage"),
                ),
                onSelect = { AegisIntent.SetSortOrder(it) },
            )
        }

        keyedEach(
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

/**
 * Renders a single CSS Subgrid card for an [AgentWorkstream].
 * Each action supplies a disambiguated `accessibleName` verified by [dev.blok.spec.SemanticAuditor].
 */
private fun FlowScope<H3, AegisIntent>.buildWorkstreamCard(
    store: AegisStore,
    key: String,
    itemSig: Signal<AgentWorkstream>,
) {
    val chronicle = store.chronicle
    val titleSig = chronicle.computed("card.$key.title") { itemSig.value.title }
    val toneSig = chronicle.computed("card.$key.tone") {
        when (itemSig.value.status) {
            WorkstreamStatus.InRelease -> Tone.Success
            WorkstreamStatus.Verified -> Tone.Accent
            WorkstreamStatus.Synthesizing -> Tone.Warning
            WorkstreamStatus.Queued -> Tone.Neutral
            WorkstreamStatus.RolledBack -> Tone.Danger
        }
    }

    subgridCard(
        id = "card.$key",
        title = titleSig,
        tone = toneSig,
        headerBadges = {
            badge(
                id = "card.$key.status",
                text = chronicle.computed("card.$key.statusTxt") { itemSig.value.status.name },
                tone = toneSig,
            )
            badge(
                id = "card.$key.priority",
                text = chronicle.computed("card.$key.prioTxt") { itemSig.value.priority.name },
                tone = constSignal(Tone.Neutral),
            )
        },
        body = {
            text(
                id = "card.$key.meta",
                text = chronicle.computed("card.$key.metaTxt") {
                    val w = itemSig.value
                    "${w.ownerAgent} • ${w.moduleName} • ${w.tokenCost} tokens"
                },
                subtle = true,
                mono = true,
            )
        },
        actions = {
            showWhen(
                id = "card.$key.can-dispatch",
                condition = chronicle.computed("card.$key.isQueued") {
                    val s = itemSig.value.status
                    s == WorkstreamStatus.Queued || s == WorkstreamStatus.RolledBack
                },
            ) {
                actionTrigger(
                    id = "action.dispatch.$key",
                    label = constSignal("Dispatch Agent"),
                    accessibleName = chronicle.computed("card.$key.dispAcc") {
                        "Dispatch Agent for ${itemSig.value.title}"
                    },
                    tone = constSignal(Tone.Accent),
                ) { AegisIntent.DispatchWorkstream(key) }
            }

            showWhen(
                id = "card.$key.can-verify",
                condition = chronicle.computed("card.$key.isSynth") {
                    itemSig.value.status == WorkstreamStatus.Synthesizing
                },
            ) {
                actionTrigger(
                    id = "action.verify.$key",
                    label = constSignal("Complete Verification"),
                    accessibleName = chronicle.computed("card.$key.verAcc") {
                        "Complete Verification for ${itemSig.value.title}"
                    },
                    tone = constSignal(Tone.Success),
                ) { AegisIntent.CompleteVerification(key) }
            }

            showWhen(
                id = "card.$key.can-stage",
                condition = chronicle.computed("card.$key.isVer") {
                    itemSig.value.status == WorkstreamStatus.Verified
                },
            ) {
                actionTrigger(
                    id = "action.stage.$key",
                    label = constSignal("Stage for Release"),
                    accessibleName = chronicle.computed("card.$key.stgAcc") {
                        "Stage for Release ${itemSig.value.title}"
                    },
                    tone = constSignal(Tone.Success),
                ) { AegisIntent.StageForRelease(key) }
            }

            showWhen(
                id = "card.$key.can-dealloc",
                condition = chronicle.computed("card.$key.isAlloc") {
                    itemSig.value.consumesBudget
                },
            ) {
                actionTrigger(
                    id = "action.deallocate.$key",
                    label = constSignal("Deallocate"),
                    accessibleName = chronicle.computed("card.$key.deAcc") {
                        "Deallocate ${itemSig.value.title}"
                    },
                    tone = constSignal(Tone.Danger),
                ) { AegisIntent.DeallocateWorkstream(key) }
            }

            inlinePopover(
                invokerId = "action.inspect.$key",
                popoverId = "popover.inspect.$key",
                invokerLabel = "Spec Details",
                invokerAccessibleName = "Spec Details for ${itemSig.currentUntracked().title}",
                popoverAccessibleLabel = "Workstream specification for $key",
                tone = Tone.Cortex,
            ) {
                text(
                    id = "pop.$key.summary",
                    text = chronicle.computed("pop.$key.txt") {
                        val w = itemSig.value
                        "ID: ${w.id} | Agent: ${w.ownerAgent} | Module: ${w.moduleName} | Cost: ${w.tokenCost} tokens | Consumes Budget: ${w.consumesBudget}"
                    },
                    mono = true,
                )
            }
        },
    )
}

/** Footer landmark summarizing the active framework & agent control plane endpoints. */
private fun DocumentBuilder<AegisIntent>.buildFooter() {
    footer {
        row("footer.row") {
            text(
                id = "footer.credit",
                literal = "Blok Experimental Kotlin Web Framework • Handle-First Contract + Multi-Projection Chronicle + OKLCH",
                subtle = true,
            )
            text(
                id = "footer.protocol",
                literal = "Agent Protocol: window.__BLOK_AGENT__, /agent/snapshot & POST /mcp",
                subtle = true,
                mono = true,
            )
        }
    }
}

/** Native `<dialog closedby="any">` modal for creating a new workstream. */
private fun DocumentBuilder<AegisIntent>.buildSpawnWorkstreamDialog(store: AegisStore) {
    modalDialog(
        id = "dialog.spawn-workstream",
        title = constSignal("Spawn New Agent Workstream"),
        openWhen = store.createDialogOpen,
        onDismissIntent = { AegisIntent.CloseSpawnModal },
    ) {
        textField(
            id = "field.draft-title",
            label = "Workstream Title",
            value = store.draftTitle,
            autocomplete = AutocompleteToken.Off,
            hint = "Describe the semantic feature or invariant (minimum 4 characters).",
            placeholder = "e.g. Zero-Copy Binary Wire Codec",
            error = store.draftTitleError,
            required = true,
            onInput = { AegisIntent.UpdateDraftTitle(it) },
        )

        textField(
            id = "field.draft-module",
            label = "Target Gradle Module",
            value = store.draftModule,
            autocomplete = AutocompleteToken.Off,
            hint = "Module boundary owned by the coding agent.",
            placeholder = ":blok-core",
            onInput = { AegisIntent.UpdateDraftModule(it) },
        )

        rangeField(
            id = "field.draft-tokens",
            label = "Token Allocation Budget",
            value = store.draftTokens,
            min = 8_000,
            max = 40_000,
            step = 2_000,
            hint = "Tokens reserved once the agent is dispatched.",
            onChange = { AegisIntent.UpdateDraftTokens(it) },
        )

        segmentedChoice(
            id = "choice.draft-priority",
            groupLabel = "Workstream Priority",
            selected = store.draftPriority,
            options = listOf(
                SegmentedOption(Priority.Critical, "Critical", "Set priority Critical"),
                SegmentedOption(Priority.High, "High", "Set priority High"),
                SegmentedOption(Priority.Standard, "Standard", "Set priority Standard"),
            ),
            onSelect = { AegisIntent.UpdateDraftPriority(it) },
        )

        panel("panel.draft-preflight") {
            badge("badge.preflight", constSignal("SPECULATIVE PRE-FLIGHT"), constSignal(Tone.Cortex))
            text("txt.draft-preflight", store.draftPreflightSummary, mono = true)
        }

        row("row.dialog-actions") {
            actionTrigger(
                id = "action.submit-workstream",
                label = "Create Queued Workstream",
                accessibleName = "Create Queued Workstream",
                tone = Tone.Success,
            ) { AegisIntent.SubmitNewWorkstream }
        }
    }
}
