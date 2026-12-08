package dev.blok.showcase.projections.desktop

import dev.blok.components.BadgeTone
import dev.blok.components.statusBadge
import dev.blok.contract.ActionHandle
import dev.blok.contract.ChoiceHandle
import dev.blok.contract.ChoiceHandleOption
import dev.blok.contract.HandleId
import dev.blok.contract.OverlayHandle
import dev.blok.contract.RangeFieldHandle
import dev.blok.contract.TextFieldHandle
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
import dev.blok.showcase.model.AegisIntent
import dev.blok.showcase.model.Priority
import dev.blok.showcase.state.AegisStore
import dev.blok.style.Radii
import dev.blok.style.Space
import dev.blok.style.SurfaceTone
import dev.blok.topology.TopologyScope

/**
 * Native `<dialog closedby="any">` modal for creating a new workstream with live speculative pre-flight feedback.
 */
internal fun TopologyScope.buildSpawnWorkstreamDialog(store: AegisStore) {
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
