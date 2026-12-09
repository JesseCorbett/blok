package dev.blok.showcase.projections.mobile

import dev.blok.chronicle.asSignal
import dev.blok.chronicle.constSignal
import dev.blok.chronicle.map
import dev.blok.components.AccordionItem
import dev.blok.components.BadgeTone
import dev.blok.components.StatItem
import dev.blok.components.accordionGroup
import dev.blok.components.alertBanner
import dev.blok.components.bottomActionBar
import dev.blok.components.builder.ActionSpec
import dev.blok.components.progressBar
import dev.blok.components.statStrip
import dev.blok.components.statusBadge
import dev.blok.primitives.ButtonVariant
import dev.blok.primitives.TextEmphasis
import dev.blok.primitives.TextTone
import dev.blok.primitives.button
import dev.blok.primitives.choiceGroup
import dev.blok.primitives.column
import dev.blok.primitives.containerBox
import dev.blok.primitives.keyed
import dev.blok.primitives.rangeInput
import dev.blok.primitives.row
import dev.blok.primitives.surface
import dev.blok.primitives.text
import dev.blok.primitives.textInput
import dev.blok.showcase.contract.AegisContract
import dev.blok.showcase.model.WorkstreamStatus
import dev.blok.showcase.state.AegisStore
import dev.blok.style.FlexAlign
import dev.blok.style.FlexDirection
import dev.blok.style.FlexJustify
import dev.blok.style.Radii
import dev.blok.style.Rem
import dev.blok.style.Space
import dev.blok.style.StyleModifier
import dev.blok.style.SurfaceTone
import dev.blok.style.TargetDensity
import dev.blok.style.ThemeMode
import dev.blok.topology.TopologyScope

/**
 * Thumb-friendly single-column mobile projection for **Aegis Mission Control**
 * (`ProjectionId.Mobile`).
 *
 * Uses [TargetDensity.Comfortable] (44px minimum targets), a centered `28rem` container,
 * native `<details>` disclosures via [accordionGroup], a compact [statStrip], and a sticky
 * [bottomActionBar] bound to the exact same [AegisContract] handles as Desktop and Markup.
 */
internal fun TopologyScope.buildAegisMobileProjection(
    store: AegisStore,
    contract: AegisContract,
) {
    val chronicle = store.chronicle
    val comfortable = StyleModifier.Empty.density(TargetDensity.Comfortable)

    row(id = "mobile.header.row", gap = Space.Sm, align = FlexAlign.Center, justify = FlexJustify.Between, tag = "header", modifier = comfortable) {
        statusBadge(
            id = "mobile.badge.env",
            label = chronicle.computed("mobile.envBadge") { "AEGIS • ${store.environment.value.name.uppercase()}" },
            tone = BadgeTone.Info.asSignal,
        )
        button(
            id = "mobile.action.toggle-theme",
            handle = contract.toggleTheme,
            label = chronicle.computed("mobile.themeBtn") {
                if (store.themeMode.value == ThemeMode.Dark) "Light Mode" else "Dark Mode"
            },
            accessibleLabel = constSignal("Toggle mobile theme mode"),
            variant = ButtonVariant.Secondary.asSignal,
            modifier = comfortable,
        )
    }

    run {
        containerBox(
            id = "mobile.container",
            containerName = "aegis-mobile",
            maxInlineSize = Rem(28.0),
            center = true,
            modifier = comfortable,
        ) {
            column(id = "mobile.stack", gap = Space.Md, modifier = comfortable) {
                surface(
                    id = "mobile.status.card",
                    tone = SurfaceTone.Surface1.asSignal,
                    padding = Space.Md,
                    radius = Radii.Md,
                    ariaLabel = "Mission status summary".asSignal,
                    modifier = comfortable,
                ) {
                    column(id = "mobile.status.col", gap = Space.Xs) {
                        text(
                            id = "mobile.txt.status",
                            handle = contract.statusReadout,
                            tone = TextTone.Accent,
                            emphasis = TextEmphasis.Label,
                        )
                        text(
                            id = "mobile.txt.budget",
                            handle = contract.budgetReadout,
                            tone = TextTone.Primary,
                            emphasis = TextEmphasis.Code,
                        )
                        text(
                            id = "mobile.txt.workstreams",
                            handle = contract.activeWorkstreamsReadout,
                            tone = TextTone.Secondary,
                            emphasis = TextEmphasis.Caption,
                        )
                    }
                }

                choiceGroup(
                    id = "mobile.nav.routes",
                    handle = contract.navRoute,
                    label = "Mission View".asSignal,
                    layout = FlexDirection.Row,
                    modifier = comfortable,
                )

                alertBanner(
                    id = "mobile.alert.quorum",
                    title = "Release Readiness".asSignal,
                    message = chronicle.computed("mobile.quorumMsg") {
                        val passed = store.passedGatesCount.value
                        val synth = store.activeSynthesizingCount.value
                        if (passed == 3 && synth == 0) {
                            "All 3 safety gates passing and 0 agents synthesizing — Production unlocked."
                        } else {
                            "$passed/3 safety gates passing • $synth synthesizing agent(s) active."
                        }
                    },
                    tone = BadgeTone.Info.asSignal,
                )

                statStrip(
                    id = "mobile.stats",
                    items = listOf(
                        StatItem(
                            id = "agents",
                            label = "Agents".asSignal,
                            value = chronicle.computed("mobile.statAgents") { "${store.activeSynthesizingCount.value}/3" },
                            detail = constSignal("Synthesizing"),
                            tone = BadgeTone.Info.asSignal,
                        ),
                        StatItem(
                            id = "gates",
                            label = "Quorum".asSignal,
                            value = chronicle.computed("mobile.statGates") { "${store.passedGatesCount.value}/3" },
                            detail = constSignal("Gates Passed"),
                            tone = BadgeTone.Success.asSignal,
                        ),
                    ),
                )

                progressBar(
                    id = "mobile.budget.progress",
                    label = "Cluster Token Utilization".asSignal,
                    value = chronicle.computed("mobile.budgetPct") {
                        ((store.allocatedTokens.value * 100) / store.maxTokenBudget.value.coerceAtLeast(1)).coerceIn(0, 100)
                    },
                    max = 100.asSignal,
                    suffix = "%".asSignal,
                    tone = BadgeTone.Info.asSignal,
                )

                accordionGroup(
                    id = "mobile.accordions",
                    items = listOf(
                        AccordionItem(
                            id = "quorum",
                            title = "Safety Quorum & Rollback Policy".asSignal,
                            initiallyOpen = true,
                        ) {
                            text(
                                id = "mobile.txt.scan-status",
                                handle = contract.scanStatusReadout,
                                tone = TextTone.Secondary,
                                emphasis = TextEmphasis.Code,
                            )
                            rangeInput(
                                id = "mobile.field.rollback-threshold",
                                handle = contract.rollbackThreshold,
                                label = "Auto-Rollback Threshold (%)".asSignal,
                                valueSuffix = "%".asSignal,
                                modifier = comfortable,
                            )
                        },
                        AccordionItem(
                            id = "workstreams",
                            title = "Agent Workstreams".asSignal,
                            initiallyOpen = true,
                        ) {
                            textInput(
                                id = "mobile.field.search",
                                handle = contract.searchQuery,
                                label = "Filter Workstreams".asSignal,
                                placeholder = "Search title, module, or agent...".asSignal,
                                inputType = "search",
                                modifier = comfortable,
                            )
                            keyed(
                                id = "mobile.list.workstreams",
                                handle = contract.workstreamsList,
                                emptyText = "No workstreams match the current filter.",
                            ) { key, itemSig, itemContract ->
                                surface(
                                    id = "mobile.ws.$key",
                                    tone = SurfaceTone.Surface2.asSignal,
                                    padding = Space.Sm,
                                    radius = Radii.Sm,
                                    tag = "article",
                                    ariaLabel = "Workstream $key".asSignal,
                                ) {
                                    column(id = "mobile.ws.$key.col", gap = Space.Xs) {
                                        row(
                                            id = "mobile.ws.$key.hdr",
                                            justify = FlexJustify.Between,
                                            align = FlexAlign.Center,
                                        ) {
                                            text(
                                                id = "mobile.ws.$key.title",
                                                handle = itemContract.title,
                                                tone = TextTone.Primary,
                                                emphasis = TextEmphasis.Label,
                                                tag = "span",
                                            )
                                            statusBadge(
                                                id = "mobile.ws.$key.badge",
                                                label = itemContract.status.value,
                                                tone = itemSig.map { item ->
                                                    when (item.status) {
                                                        WorkstreamStatus.InRelease -> BadgeTone.Success
                                                        WorkstreamStatus.Verified -> BadgeTone.Info
                                                        WorkstreamStatus.Synthesizing -> BadgeTone.Warning
                                                        WorkstreamStatus.Queued -> BadgeTone.Neutral
                                                        WorkstreamStatus.RolledBack -> BadgeTone.Danger
                                                    }
                                                },
                                            )
                                        }
                                        text(
                                            id = "mobile.ws.$key.meta",
                                            handle = itemContract.meta,
                                            tone = TextTone.Secondary,
                                            emphasis = TextEmphasis.Code,
                                            tag = "span",
                                        )
                                    }
                                }
                            }
                        },
                    ),
                )

                bottomActionBar(
                    id = "mobile.bottom-actions",
                    actions = listOf(
                        ActionSpec(contract.runAsyncScan, "Run Async Scan".asSignal),
                        ActionSpec(contract.approveRelease, "Approve Canary".asSignal),
                        ActionSpec(contract.resetIncident, "Rollback".asSignal),
                    ),
                )
            }
        }
    }

    row(id = "mobile.footer.row", gap = Space.Sm, tag = "footer") {
        text(
            id = "mobile.footer.note",
            content = "Mobile Projection • TargetDensity.Comfortable (44px) • Shared Chronicle".asSignal,
            tone = TextTone.Secondary,
            emphasis = TextEmphasis.Code,
        )
    }
}
