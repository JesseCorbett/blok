package dev.blok.showcase.projections.desktop

import dev.blok.chronicle.Signal
import dev.blok.chronicle.constSignal
import dev.blok.components.BadgeTone
import dev.blok.components.commandBar
import dev.blok.components.statusBadge
import dev.blok.contract.ChoiceHandle
import dev.blok.contract.ChoiceHandleOption
import dev.blok.contract.HandleId
import dev.blok.primitives.ButtonVariant
import dev.blok.primitives.TextEmphasis
import dev.blok.primitives.TextTone
import dev.blok.primitives.choiceGroup
import dev.blok.primitives.column
import dev.blok.primitives.disclosure
import dev.blok.primitives.heading
import dev.blok.primitives.row
import dev.blok.primitives.surface
import dev.blok.primitives.text
import dev.blok.showcase.contract.AegisContract
import dev.blok.showcase.model.AegisIntent
import dev.blok.showcase.model.AgentWorkstream
import dev.blok.showcase.model.StatusFilter
import dev.blok.showcase.model.WorkstreamSort
import dev.blok.showcase.model.WorkstreamStatus
import dev.blok.showcase.state.AegisStore
import dev.blok.style.FlexAlign
import dev.blok.style.FlexJustify
import dev.blok.style.Radii
import dev.blok.style.Space
import dev.blok.style.SurfaceTone
import dev.blok.topology.LayoutKind
import dev.blok.topology.TopologyScope

/**
 * Section 3 (H2): Handle-First `commandBar` search, status/sort `choiceGroup` controls,
 * and `keyedList` workstream card matrix reconciled atomically via `Element.moveBefore()`.
 */
internal fun TopologyScope.buildWorkstreamMatrixSection(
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
