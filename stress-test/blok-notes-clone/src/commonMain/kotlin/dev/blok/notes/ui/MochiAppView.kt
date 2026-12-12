package dev.blok.notes.ui

import dev.blok.chronicle.Signal
import dev.blok.chronicle.asSignal
import dev.blok.chronicle.constSignal
import dev.blok.chronicle.map
import dev.blok.components.floatingToast
import dev.blok.notes.model.MochiContract
import dev.blok.notes.model.MochiStore
import dev.blok.notes.theme.MochiCustomTones
import dev.blok.notes.theme.MochiIcons.trashIcon
import dev.blok.notes.theme.MochiTheme
import dev.blok.primitives.ButtonVariant
import dev.blok.primitives.TextTone
import dev.blok.primitives.button
import dev.blok.primitives.column
import dev.blok.primitives.dialog
import dev.blok.primitives.grid
import dev.blok.primitives.heading
import dev.blok.primitives.richButton
import dev.blok.primitives.row
import dev.blok.primitives.showWhen
import dev.blok.primitives.surface
import dev.blok.primitives.svg
import dev.blok.primitives.text
import dev.blok.style.Breakpoint
import dev.blok.style.CssDisplay
import dev.blok.style.CssPosition
import dev.blok.style.FlexAlign
import dev.blok.style.FlexJustify
import dev.blok.style.Fr
import dev.blok.style.Oklch
import dev.blok.style.Px
import dev.blok.style.Radii
import dev.blok.style.RadiusScale
import dev.blok.style.ShadowToken
import dev.blok.style.Space
import dev.blok.style.StyleModifier
import dev.blok.style.TextAlign
import dev.blok.topology.TopologyScope

/** Toast Undo pill (`.toast-undo-btn`): butter-yellow fill with cocoa ink. */
private val TOAST_UNDO_BG: Oklch = Oklch(0.89, 0.145, 94.0)

/**
 * Root Mochi Notes view: a full-bleed `100dvh` three-pane workspace
 * (`<aside>` sidebar | `<section>` note list | `<main>` editor), the mobile drawer backdrop,
 * the delete confirmation dialog, and the floating Undo toast.
 *
 * Responsive behavior mirrors `stress-test/reference-notes/styles.css`:
 * - `> 1180px`: `262px` sidebar, `382px`/`468px` list, fluid editor.
 * - `901–1180px`: `236px` sidebar, `332px`/`392px` list.
 * - `<= 900px`: sidebar becomes a slide-over drawer, the list pane and editor pane swap as a single
 *   pane driven by [MochiStore.isMobileEditorActive].
 *
 * Every interactive element is a single instance bound to exactly one [MochiContract] handle
 * (except the shared multi-bind `createNote` CTA), so `SemanticAuditor` bijective accounting holds
 * across desktop and mobile layouts.
 */
internal fun TopologyScope.MochiAppView(store: MochiStore, contract: MochiContract) {
    row(
        id = "app-shell",
        gap = Space.None,
        align = FlexAlign.Stretch,
        justify = FlexJustify.Start,
        wrap = false,
        modifier = StyleModifier.Empty
            .customTone(MochiCustomTones.APP_BG)
            .inlineSize("100%")
            .blockSize("100dvh")
            .overflowClip(),
    ) {
        SidebarPanel(store, contract)
        NoteListPanel(store, contract)
        editorPane(store, contract)
    }

    drawerBackdrop(store, contract)
    deleteConfirmationModal(store, contract)
    undoToast(store, contract)
}

private fun TopologyScope.editorPane(store: MochiStore, contract: MochiContract) {
    val mobileVisibility: Signal<StyleModifier> = store.isMobileEditorActive.map { active ->
        StyleModifier.Empty.belowBreakpoint(Breakpoint.Md) {
            display = if (active) CssDisplay.Block else CssDisplay.None
        }
    }
    surface(
        id = "editor-pane",
        tag = "main",
        ariaLabel = "Note editor".asSignal,
        customTone = constSignal(MochiCustomTones.EDITOR_BACKDROP),
        padding = Space.None,
        radius = Radii.None,
        bordered = false,
        modifier = StyleModifier.Empty
            .flex("1 1 auto")
            .minInlineSize("0")
            .blockSize("100dvh")
            .overflowClip(),
        dynamicModifier = mobileVisibility,
    ) {
        NoteEditorPanel(store, contract)
    }
}

/** `#drawer-backdrop`: blurred warm-cocoa scrim dismissing the mobile drawer on click. */
private fun TopologyScope.drawerBackdrop(store: MochiStore, contract: MochiContract) {
    showWhen(id = "drawer-backdrop.show", condition = store.isDrawerOpen, flat = true) {
        richButton(
            id = "drawer-backdrop",
            handle = contract.dismissDrawerBackdrop,
            accessibleLabel = "Close navigation drawer".asSignal,
            variant = ButtonVariant.Ghost.asSignal,
            modifier = StyleModifier.Empty
                .position(CssPosition.Fixed)
                .insetBlockStart("0")
                .insetBlockEnd("0")
                .insetInlineStart("0")
                .insetInlineEnd("0")
                .zIndex(55)
                .radius(RadiusScale.None)
                .customBg(Oklch(0.25, 0.022, 35.0))
                .opacity(0.38)
                .backdropBlur("3px")
                .atBreakpoint(Breakpoint.Md) { display = CssDisplay.None },
        ) {}
    }
}

/**
 * `#delete-modal`: compact `390px` confirmation card with pink trash badge, centered copy, and
 * equal-width pill Cancel / destructive Confirm buttons. Native `<dialog>` provides Escape and
 * backdrop dismissal through [MochiContract.deleteModal].
 */
private fun TopologyScope.deleteConfirmationModal(store: MochiStore, contract: MochiContract) {
    dialog(
        id = "delete-modal",
        handle = contract.deleteModal,
        title = store.deleteModalCopy.map { it.title },
        maxInlineSize = "24.375rem",
        modifier = StyleModifier.Empty
            .customTone(MochiCustomTones.PAPER_CARD)
            .radius(RadiusScale.Xl)
            .textAlign(TextAlign.Center)
            .shadow(ShadowToken.Lg),
    ) {
        column(id = "delete-modal.body", gap = Space.Md, align = FlexAlign.Center) {
            surface(
                id = "delete-modal.badge",
                tag = "div",
                customTone = constSignal(MochiCustomTones.DANGER_PILL),
                padding = Space.None,
                radius = Radii.Pill,
                bordered = false,
                modifier = StyleModifier.Empty
                    .inlineSize("54px")
                    .blockSize("54px")
                    .flexShrink(0),
            ) {
                row(
                    id = "delete-modal.badge.inner",
                    gap = Space.None,
                    wrap = false,
                    align = FlexAlign.Center,
                    justify = FlexJustify.Center,
                    modifier = StyleModifier.Empty.blockSize("100%"),
                ) {
                    trashIcon(id = "delete-modal.badge.icon", size = Px(24))
                }
            }
            heading(
                id = "delete-modal-title",
                level = 3,
                text = store.deleteModalCopy.map { it.title },
                modifier = StyleModifier.Empty.fontSize("1.18rem").fontWeight(800),
            )
            text(
                id = "delete-modal-message",
                content = store.deleteModalCopy.map { it.body },
                tone = TextTone.Secondary,
                modifier = StyleModifier.Empty.fontSize("0.9rem").fontWeight(500),
            )
            grid(
                id = "delete-modal.actions",
                columns = listOf(Fr(1.0), Fr(1.0)),
                gap = Space.Sm,
                align = FlexAlign.Stretch,
                modifier = StyleModifier.Empty.inlineSize("100%"),
            ) {
                button(
                    id = "delete-modal-cancel-btn",
                    handle = contract.cancelDeleteModal,
                    label = "Cancel".asSignal,
                    variant = ButtonVariant.Secondary.asSignal,
                    modifier = StyleModifier.Empty
                        .customTone(MochiCustomTones.PAPER_MUTED)
                        .inlineSize("100%")
                        .minBlockSize("44px")
                        .radius(RadiusScale.Pill)
                        .fontWeight(800),
                )
                button(
                    id = "delete-modal-confirm-btn",
                    handle = contract.confirmDeleteModal,
                    label = store.deleteModalCopy.map { it.confirmLabel },
                    variant = ButtonVariant.Danger.asSignal,
                    modifier = StyleModifier.Empty
                        .customTone(MochiCustomTones.DANGER_SOLID)
                        .inlineSize("100%")
                        .minBlockSize("44px")
                        .radius(RadiusScale.Pill)
                        .fontWeight(800)
                        .shadow(ShadowToken.Sm),
                )
            }
        }
    }
}

/** `#toast-region`: fixed bottom-right dark cocoa pill with pink dot, message, yellow Undo, and dismiss. */
private fun TopologyScope.undoToast(store: MochiStore, contract: MochiContract) {
    floatingToast(
        id = "toast",
        visible = store.isToastVisible,
        message = store.toastMessage,
        customTone = constSignal(MochiCustomTones.TOAST_DARK),
        actionLabel = "Undo".asSignal,
        actionHandle = contract.undoToastAction,
        showAction = store.hasToastUndo,
        dismissHandle = contract.dismissToast,
        dismissAccessibleLabel = "Dismiss notification".asSignal,
        leadingContent = {
            svg(
                id = "toast.dot",
                viewBox = "0 0 10 10",
                accessibleLabel = null,
                inlineSize = Px(9),
                blockSize = Px(9),
            ) {
                circle(cx = "5", cy = "5", r = "5", fill = MochiTheme.TOAST_DOT_HEX)
            }
        },
        actionModifier = StyleModifier.Empty
            .customBg(TOAST_UNDO_BG)
            .customFg(MochiTheme.inkPrimaryOklch)
            .fontWeight(800),
        modifier = StyleModifier.Empty
            .radius(RadiusScale.Pill)
            .insetBlockEnd("22px")
            .insetInlineEnd("22px"),
    )
}
