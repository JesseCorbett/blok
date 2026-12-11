package dev.blok.showcase.projections.desktop

import dev.blok.chronicle.Signal
import dev.blok.chronicle.asSignal
import dev.blok.chronicle.map
import dev.blok.components.BadgeTone
import dev.blok.components.commandBar
import dev.blok.components.statusBadge
import dev.blok.primitives.ButtonVariant
import dev.blok.primitives.TextEmphasis
import dev.blok.primitives.TextTone
import dev.blok.primitives.button
import dev.blok.primitives.choiceGroup
import dev.blok.primitives.column
import dev.blok.primitives.disclosure
import dev.blok.primitives.heading
import dev.blok.primitives.keyed
import dev.blok.primitives.row
import dev.blok.primitives.surface
import dev.blok.primitives.text
import dev.blok.showcase.contract.AegisContract
import dev.blok.showcase.contract.AegisWorkstreamItemContract
import dev.blok.showcase.model.AgentWorkstream
import dev.blok.showcase.model.WorkstreamStatus
import dev.blok.showcase.state.AegisStore
import dev.blok.style.FlexAlign
import dev.blok.style.FlexJustify
import dev.blok.style.Radii
import dev.blok.style.ShadowToken
import dev.blok.style.Space
import dev.blok.style.StyleModifier
import dev.blok.style.SurfaceElevation
import dev.blok.style.SurfaceTone
import dev.blok.style.TransitionSpec
import dev.blok.topology.LayoutKind
import dev.blok.topology.TopologyScope

/**
 * Section 3 (H2): Handle-First `commandBar` search, status/sort `choiceGroup` controls,
 * and `keyed` workstream card matrix reconciled atomically via `Element.moveBefore()`.
 */
internal fun TopologyScope.buildWorkstreamMatrixSection(
    store: AegisStore,
    contract: AegisContract,
) {
    surface(
        id = "sec.workstreams",
        tone = SurfaceTone.Canvas.asSignal,
        padding = Space.Md,
        radius = Radii.Md,
        bordered = false,
        tag = "section",
        ariaLabel = "Agent Workstream Matrix".asSignal,
    ) {
        column(id = "sec.workstreams.col", gap = Space.Md) {
            heading(id = "sec.workstreams.h2", level = 2, text = "Agent Workstream Matrix".asSignal)
            text(
                id = "sec.workstreams.sub",
                content = "Handle-First commandBar search + keyed cards reordered atomically via Element.moveBefore().".asSignal,
                tone = TextTone.Secondary,
            )

            commandBar(
                id = "field.search-workstreams",
                searchHandle = contract.searchQuery,
                searchLabel = "Search workstreams".asSignal,
                searchPlaceholder = "Filter by title, module, or agent...".asSignal,
                actions = emptyList(),
            )

            row(id = "row.workstream-filters", gap = Space.Md) {
                choiceGroup(
                    id = "choice.status-filter",
                    handle = contract.statusFilter,
                    label = "Filter workstreams by status".asSignal,
                )
                choiceGroup(
                    id = "choice.sort-order",
                    handle = contract.sortOrder,
                    label = "Sort workstreams".asSignal,
                )
            }

            keyed(
                id = "list.workstreams",
                handle = contract.workstreamsList,
                layout = LayoutKind.AutoCardSubgrid,
                emptyText = "No agent workstreams match the current filter.",
                viewTransition = true,
            ) { key, itemSig, itemContract ->
                buildWorkstreamCard(key, itemSig, itemContract)
            }
        }
    }
}

/**
 * Renders a single Handle-First primitive card for an [AgentWorkstream].
 * Each action binds a registered [AegisWorkstreamItemContract] handle with an auto-derived
 * `SimulatedGuard` and supplies a disambiguated accessible name verified by
 * [dev.blok.spec.SemanticAuditor].
 */
private fun TopologyScope.buildWorkstreamCard(
    key: String,
    itemSig: Signal<AgentWorkstream>,
    itemContract: AegisWorkstreamItemContract,
) {
    surface(
        id = "card.$key",
        tone = SurfaceTone.Surface1.asSignal,
        padding = Space.Md,
        radius = Radii.Md,
        tag = "article",
        ariaLabel = "Workstream $key".asSignal,
        modifier = StyleModifier.Empty
            .transition(TransitionSpec.Standard)
            .onHover {
                elevation = SurfaceElevation.Elevated
                shadow = ShadowToken.Md
            }
            .viewTransition("workstream-$key"),
    ) {
        column(id = "card.$key.col", gap = Space.Sm) {
            row(id = "card.$key.head", gap = Space.Sm, align = FlexAlign.Center, justify = FlexJustify.Between) {
                heading(id = "card.$key.h3", level = 3, text = itemContract.title.value)
                row(id = "card.$key.badges", gap = Space.Xs) {
                    statusBadge(
                        id = "card.$key.status",
                        label = itemContract.status.value,
                        tone = BadgeTone.Info.asSignal,
                    )
                    statusBadge(
                        id = "card.$key.priority",
                        label = itemContract.priority.value,
                        tone = BadgeTone.Neutral.asSignal,
                    )
                }
            }

            text(
                id = "card.$key.meta",
                handle = itemContract.desktopMeta,
                tone = TextTone.Secondary,
                emphasis = TextEmphasis.Code,
            )

            row(id = "card.$key.actions", gap = Space.Xs) {
                whenTrue(
                    id = "card.$key.can-dispatch",
                    condition = itemSig.map("card.$key.isQueued") {
                        it.status == WorkstreamStatus.Queued || it.status == WorkstreamStatus.RolledBack
                    },
                ) {
                    button(
                        id = "action.dispatch.$key",
                        handle = itemContract.dispatch,
                        label = "Dispatch Agent".asSignal,
                        accessibleLabel = itemSig.map("card.$key.dispAcc") { "Dispatch Agent for ${it.title}" },
                        variant = ButtonVariant.Primary.asSignal,
                    )
                }

                whenTrue(
                    id = "card.$key.can-verify",
                    condition = itemSig.map("card.$key.isSynth") {
                        it.status == WorkstreamStatus.Synthesizing
                    },
                ) {
                    button(
                        id = "action.verify.$key",
                        handle = itemContract.verify,
                        label = "Complete Verification".asSignal,
                        accessibleLabel = itemSig.map("card.$key.verAcc") { "Complete Verification for ${it.title}" },
                        variant = ButtonVariant.Primary.asSignal,
                    )
                }

                whenTrue(
                    id = "card.$key.can-stage",
                    condition = itemSig.map("card.$key.isVer") {
                        it.status == WorkstreamStatus.Verified
                    },
                ) {
                    button(
                        id = "action.stage.$key",
                        handle = itemContract.stage,
                        label = "Stage for Release".asSignal,
                        accessibleLabel = itemSig.map("card.$key.stgAcc") { "Stage for Release ${it.title}" },
                        variant = ButtonVariant.Secondary.asSignal,
                    )
                }

                whenTrue(
                    id = "card.$key.can-dealloc",
                    condition = itemSig.map("card.$key.isAlloc") { it.consumesBudget },
                ) {
                    button(
                        id = "action.deallocate.$key",
                        handle = itemContract.deallocate,
                        label = "Deallocate".asSignal,
                        accessibleLabel = itemSig.map("card.$key.deAcc") { "Deallocate ${it.title}" },
                        variant = ButtonVariant.Danger.asSignal,
                    )
                }
            }

            disclosure(
                id = "disclosure.inspect.$key",
                summary = "Spec Details".asSignal,
            ) {
                text(
                    id = "pop.$key.summary",
                    handle = itemContract.detailsSummary,
                    tone = TextTone.Secondary,
                    emphasis = TextEmphasis.Code,
                )
            }
        }
    }
}
