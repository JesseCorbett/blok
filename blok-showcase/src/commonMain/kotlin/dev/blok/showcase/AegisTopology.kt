package dev.blok.showcase

import dev.blok.chronicle.Signal
import dev.blok.chronicle.constSignal
import dev.blok.spec.mountSubBlok
import dev.blok.style.SpaceToken
import dev.blok.style.StyleModifier
import dev.blok.style.SurfaceElevation
import dev.blok.style.ThemeMode
import dev.blok.style.Tone
import dev.blok.topology.AutocompleteToken
import dev.blok.topology.DialogCommand
import dev.blok.topology.DocumentBuilder
import dev.blok.topology.FlowScope
import dev.blok.topology.H2
import dev.blok.topology.H3
import dev.blok.topology.KeyboardModel
import dev.blok.topology.LayoutKind
import dev.blok.topology.SegmentedOption
import dev.blok.topology.SemanticIslandManifest
import dev.blok.topology.section

/**
 * Phantom-typed Semantic Topology for Aegis Mission Control.
 *
 * Notice what is completely absent:
 * - Zero raw HTML tags (`<div>`, `<span>`) or CSS class strings.
 * - Zero `disabled = ...` booleans (every `actionTrigger` is governed by [SimulatedGuard]).
 * - Compile-time heading hierarchy: `main` opens `FlowScope<H2>` and `section` advances
 *   to `FlowScope<H3>`, making skipped headings (`<h1>` -> `<h4>`) a Kotlin compile error.
 */
internal fun DocumentBuilder<AegisIntent>.buildAegisTopology(store: AegisStore) {
    val chronicle = store.chronicle
    buildHeader(store)

    // Single mandatory <main> landmark + <h1> + automatic skip-link.
    main(
        title = constSignal("Aegis Agent Fleet & Release Orchestrator"),
        subtitle = constSignal("Every trigger below is governed directly by MVCC SimulatedGuard invariants — zero manual disabled= booleans, zero Virtual DOM, 100% WCAG OKLCH contrast verified."),
    ) {
        buildTelemetrySection(store)

        showWhen(
            id = "route.quorum-view",
            condition = chronicle.computed("ui.showQuorum") {
                val route = store.router.route.value
                route == AegisRoute.Overview || route == AegisRoute.Quorum
            },
        ) {
            buildQuorumSection(store)
        }

        showWhen(
            id = "route.workstreams-view",
            condition = chronicle.computed("ui.showWorkstreams") {
                val route = store.router.route.value
                route == AegisRoute.Overview || route == AegisRoute.Workstreams
            },
        ) {
            buildWorkstreamMatrixSection(store)
        }
    }

    buildFooter()
    buildSpawnWorkstreamDialog(store)
}

/** Sticky top bar with framework status pills, route switcher, OKLCH theme toggle, and native modal invoker. */
private fun DocumentBuilder<AegisIntent>.buildHeader(store: AegisStore) {
    val chronicle = store.chronicle
    header {
        row("header.brand") {
            badge(
                id = "badge.framework",
                text = constSignal("BLOK v0.1 • ZERO-VDOM MVCC"),
                tone = constSignal(Tone.Cortex),
            )
            badge(
                id = "badge.active-env",
                text = chronicle.computed("ui.envBadge") { "ENV: ${store.environment.value.name.uppercase()}" },
                tone = chronicle.computed("ui.envTone") {
                    when (store.environment.value) {
                        ReleaseEnvironment.Staging -> Tone.Neutral
                        ReleaseEnvironment.Canary -> Tone.Warning
                        ReleaseEnvironment.Production -> Tone.Success
                    }
                },
            )
            segmentedChoice(
                id = "nav.routes",
                groupLabel = "Mission Control Views",
                selected = store.router.route,
                options = listOf(
                    SegmentedOption(AegisRoute.Overview, "Overview", "Navigate to Overview route"),
                    SegmentedOption(AegisRoute.Workstreams, "Workstreams", "Navigate to Workstreams route"),
                    SegmentedOption(AegisRoute.Quorum, "Quorum", "Navigate to Quorum route"),
                ),
                useViewTransition = false,
                onSelect = { AegisIntent.NavigateTo(it) },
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

            // Native Invoker Command button (`commandfor` + `command="show-modal"`).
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

/** Section 1 (H2): Live cluster telemetry cards, native `<progress>` bar, budget presets, and SemanticIsland SVG chart. */
private fun FlowScope<H2, AegisIntent>.buildTelemetrySection(store: AegisStore) {
    val chronicle = store.chronicle
    section(
        id = "sec.telemetry",
        heading = "Cluster Economics & Telemetry",
        subtitle = "Fine-grained Chronicle cells, StyleModifiers, and contract-verified SemanticIsland visualizations.",
    ) {
        splitGrid("grid.metrics") {
            metricReadout(
                id = "metric.active-agents",
                label = "Synthesizing Agents",
                value = chronicle.computed("ui.activeAgentsVal") { "${store.activeSynthesizingCount.value} / 3" },
                tone = chronicle.computed("ui.activeAgentsTone") {
                    if (store.activeSynthesizingCount.value >= 3) Tone.Warning else Tone.Accent
                },
                deltaHint = constSignal("Invariant [wip.concurrency] cap = 3"),
            )
            metricReadout(
                id = "metric.allocated-tokens",
                label = "Allocated Token Budget",
                value = chronicle.computed("ui.allocVal") { "${store.allocatedTokens.value / 1000}k / ${store.maxTokenBudget.value / 1000}k" },
                tone = chronicle.computed("ui.allocTone") {
                    val pct = store.allocatedTokens.value.toDouble() / store.maxTokenBudget.value.coerceAtLeast(1)
                    if (pct >= 0.85) Tone.Warning else Tone.Success
                },
                deltaHint = chronicle.computed("ui.allocDelta") { "${store.remainingTokens.value} tokens remaining" },
            )
            metricReadout(
                id = "metric.safety-quorum",
                label = "Safety Quorum Gates",
                value = chronicle.computed("ui.gatesVal") { "${store.passedGatesCount.value} / 3 Passing" },
                tone = chronicle.computed("ui.gatesTone") {
                    if (store.passedGatesCount.value == 3) Tone.Success else Tone.Warning
                },
                deltaHint = chronicle.computed("ui.gatesDelta") { "${store.inReleaseCount.value} workstream(s) InRelease" },
            )
            metricReadout(
                id = "metric.environment",
                label = "Target Environment",
                value = chronicle.computed("ui.envVal") { store.environment.value.name },
                tone = chronicle.computed("ui.envMetricTone") {
                    when (store.environment.value) {
                        ReleaseEnvironment.Staging -> Tone.Neutral
                        ReleaseEnvironment.Canary -> Tone.Warning
                        ReleaseEnvironment.Production -> Tone.Success
                    }
                },
                deltaHint = constSignal("Governed by [canary.gate] & [production.quorum]"),
            )
        }

        panel("panel.budget-bar") {
            progressMeter(
                id = "meter.token-budget",
                label = "Cluster Token Utilization",
                current = chronicle.computed("ui.progCur") { store.allocatedTokens.value.toDouble() },
                max = chronicle.computed("ui.progMax") { store.maxTokenBudget.value.toDouble() },
                valueText = chronicle.computed("ui.progText") {
                    val pct = (store.allocatedTokens.value * 100) / store.maxTokenBudget.value.coerceAtLeast(1)
                    "${store.allocatedTokens.value} / ${store.maxTokenBudget.value} tokens ($pct%)"
                },
                tone = chronicle.computed("ui.progTone") {
                    if (store.allocatedTokens.value > store.maxTokenBudget.value * 0.85) Tone.Warning else Tone.Accent
                },
            )
            // Notice: Cap 60k automatically disables itself via SimulatedGuard when allocatedTokens > 60k.
            row("row.budget-presets") {
                text("txt.budget-label", "Token Ceiling Presets (SimulatedGuard auto-blocks ceilings below active allocation):", subtle = true)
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

        // Contract-verified SemanticIsland: renders an interactive SVG allocation breakdown in browser DOM
        // and an accessible summary fallback in SSR / headless audits.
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
        )
    }
}

/** Section 2 (H2): Safety quorum gate toggles, async audit effect pipeline, environment promotions, and Policy Sub-Blok. */
private fun FlowScope<H2, AegisIntent>.buildQuorumSection(store: AegisStore) {
    val chronicle = store.chronicle
    section(
        id = "sec.quorum",
        heading = "Safety Quorum & Release Promotion",
        subtitle = "Toggle gates, run async EffectRuntime security scans, configure ClusterPolicySubBlok, and watch SimulatedGuard unlock Production.",
    ) {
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

            // Deterministic post-commit EffectRuntime trigger (launchLatest("security-scan"))
            row("row.async-scan") {
                actionTrigger(
                    id = "action.run-async-scan",
                    label = chronicle.computed("ui.scanBtnLbl") {
                        val active = store.activeScanId.value
                        if (active != null) "Re-Run Async Security Scan (#$active active)" else "Run Async Security Scan"
                    },
                    accessibleName = chronicle.computed("ui.scanBtnAcc") {
                        val active = store.activeScanId.value
                        if (active != null) "Re-Run Async Security Scan (#$active active) pipeline" else "Run Async Security Scan pipeline"
                    },
                    tone = constSignal(Tone.Cortex),
                    useViewTransition = false,
                ) { AegisIntent.StartAsyncSecurityScan }

                text(
                    id = "txt.async-scan-status",
                    text = store.lastScanStatus,
                    subtle = true,
                    mono = true,
                )
            }

            // Promote to Production has NO manual `disabled` condition — [production.quorum] drives it directly.
            row("row.promotion") {
                actionTrigger(
                    id = "action.promote-canary",
                    label = "Promote to Canary",
                    accessibleName = "Promote to Canary environment",
                    tone = Tone.Warning,
                ) { AegisIntent.PromoteEnvironment(ReleaseEnvironment.Canary) }

                actionTrigger(
                    id = "action.promote-production",
                    label = "Promote to Production",
                    accessibleName = "Promote to Production environment",
                    tone = Tone.Success,
                ) { AegisIntent.PromoteEnvironment(ReleaseEnvironment.Production) }

                actionTrigger(
                    id = "action.emergency-rollback",
                    label = "Rollback to Staging",
                    accessibleName = "Rollback to Staging environment",
                    tone = Tone.Danger,
                ) { AegisIntent.EmergencyRollback }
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

/** Section 3 (H2): Native `<search>` toolbar + keyed CSS Subgrid card matrix. */
private fun FlowScope<H2, AegisIntent>.buildWorkstreamMatrixSection(store: AegisStore) {
    section(
        id = "sec.workstreams",
        heading = "Agent Workstream Matrix",
        subtitle = "CSS Subgrid cards reordered atomically via Element.moveBefore() + View Transitions.",
    ) {
        searchRegion("search.workstreams") {
            textField(
                id = "field.search-workstreams",
                label = "Search workstreams",
                value = store.searchQuery,
                autocomplete = AutocompleteToken.Off,
                placeholder = "Filter by title, module, or agent...",
                isSearch = true,
                onInput = { AegisIntent.SetSearchQuery(it) },
            )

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

        // Reorders existing DOM nodes in place via `Element.moveBefore()` without recreating cards.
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
 * Each action supplies a disambiguated `accessibleName` (e.g. "Dispatch Agent for OKLCH Contrast Solver")
 * verified automatically by [SemanticAuditor] for WCAG 4.1.2 & 2.5.3 compliance.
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

            // Native `[popover="auto"]` + Invoker Command button for quick workstream metadata.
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
                literal = "Blok Experimental Kotlin Web Framework • MVCC Chronicle + SimulatedGuard + SubBlok + SemanticIsland + OKLCH",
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

/**
 * Native `<dialog closedby="any">` modal for creating a new workstream.
 * Includes compile-time labeled form controls, hints positioned above inputs (`aria-describedby`),
 * a live speculative pre-flight box, and a `SimulatedGuard`-governed submit trigger.
 */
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
