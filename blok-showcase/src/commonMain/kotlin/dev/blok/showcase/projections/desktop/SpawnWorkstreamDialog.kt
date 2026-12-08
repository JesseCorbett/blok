package dev.blok.showcase.projections.desktop

import dev.blok.components.BadgeTone
import dev.blok.components.statusBadge
import dev.blok.primitives.ButtonVariant
import dev.blok.primitives.TextEmphasis
import dev.blok.primitives.button
import dev.blok.primitives.choiceGroup
import dev.blok.primitives.column
import dev.blok.primitives.dialog
import dev.blok.primitives.rangeInput
import dev.blok.primitives.row
import dev.blok.primitives.surface
import dev.blok.primitives.text
import dev.blok.primitives.textInput
import dev.blok.showcase.contract.AegisContract
import dev.blok.showcase.state.AegisStore
import dev.blok.style.Radii
import dev.blok.style.Space
import dev.blok.style.SurfaceTone
import dev.blok.topology.TopologyScope

/**
 * Native `<dialog closedby="any">` modal for creating a new workstream with live speculative pre-flight feedback.
 * All dialog controls bind registered handles on [AegisContract].
 */
internal fun TopologyScope.buildSpawnWorkstreamDialog(
    store: AegisStore,
    contract: AegisContract,
) {
    dialog(
        id = "dialog.spawn-workstream",
        handle = contract.spawnDialog,
        title = "Spawn New Agent Workstream",
    ) {
        column(id = "dialog.spawn.col", gap = Space.Md) {
            textInput(
                id = "field.draft-title",
                handle = contract.draftTitle,
                label = "Workstream Title",
                placeholder = "e.g. Zero-Copy Binary Wire Codec",
            )
            textInput(
                id = "field.draft-module",
                handle = contract.draftModule,
                label = "Target Gradle Module",
                placeholder = ":blok-core",
            )
            rangeInput(
                id = "field.draft-tokens",
                handle = contract.draftTokens,
                label = "Token Allocation Budget",
                valueSuffix = " tok",
            )
            choiceGroup(
                id = "choice.draft-priority",
                handle = contract.draftPriority,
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
                    handle = contract.submitWorkstream,
                    label = "Create Queued Workstream",
                    variant = ButtonVariant.Primary,
                )
            }
        }
    }
}
