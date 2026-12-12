package dev.blok.notes.ui

import dev.blok.chronicle.Signal
import dev.blok.chronicle.asSignal
import dev.blok.chronicle.combine
import dev.blok.chronicle.constSignal
import dev.blok.chronicle.map
import dev.blok.components.emptyStateView
import dev.blok.components.tagChip
import dev.blok.notes.model.MAX_CHECKLIST_TEXT_LENGTH
import dev.blok.notes.model.MAX_NOTE_TITLE_LENGTH
import dev.blok.notes.model.MAX_TAG_LENGTH
import dev.blok.notes.model.MochiContract
import dev.blok.notes.model.MochiStore
import dev.blok.notes.model.NoteColor
import dev.blok.notes.theme.MochiCustomTones
import dev.blok.notes.theme.MochiIcons.backIcon
import dev.blok.notes.theme.MochiIcons.checklistIcon
import dev.blok.notes.theme.MochiIcons.chevronDownIcon
import dev.blok.notes.theme.MochiIcons.closeIcon
import dev.blok.notes.theme.MochiIcons.duplicateIcon
import dev.blok.notes.theme.MochiIcons.editorEmptySvg
import dev.blok.notes.theme.MochiIcons.favoriteIcon
import dev.blok.notes.theme.MochiIcons.pinIcon
import dev.blok.notes.theme.MochiIcons.plusIcon
import dev.blok.notes.theme.MochiIcons.restoreIcon
import dev.blok.notes.theme.MochiIcons.tagHashIcon
import dev.blok.notes.theme.MochiIcons.trashIcon
import dev.blok.notes.theme.MochiTheme
import dev.blok.primitives.ButtonVariant
import dev.blok.primitives.ScrollAxis
import dev.blok.primitives.SwatchOption
import dev.blok.primitives.TextEmphasis
import dev.blok.primitives.TextTone
import dev.blok.primitives.checkbox
import dev.blok.primitives.column
import dev.blok.primitives.heading
import dev.blok.primitives.iconButton
import dev.blok.primitives.keyed
import dev.blok.primitives.progressTrack
import dev.blok.primitives.richButton
import dev.blok.primitives.row
import dev.blok.primitives.scrollBox
import dev.blok.primitives.selectField
import dev.blok.primitives.showWhen
import dev.blok.primitives.surface
import dev.blok.primitives.swatchPicker
import dev.blok.primitives.text
import dev.blok.primitives.textArea
import dev.blok.primitives.textInput
import dev.blok.style.Breakpoint
import dev.blok.style.CssBorderStyle
import dev.blok.style.CssDisplay
import dev.blok.style.FlexAlign
import dev.blok.style.FlexDirection
import dev.blok.style.FlexJustify
import dev.blok.style.Oklch
import dev.blok.style.Px
import dev.blok.style.Radii
import dev.blok.style.RadiusScale
import dev.blok.style.ShadowToken
import dev.blok.style.Space
import dev.blok.style.SpaceToken
import dev.blok.style.StyleModifier
import dev.blok.topology.LayoutKind
import dev.blok.topology.TopologyScope

private val TRANSPARENT_SURFACE_OKLCH: Oklch = Oklch(0.996, 0.002, 75.0, 0.0)
private val TOOLBAR_GLASS_OKLCH: Oklch = Oklch(0.996, 0.004, 72.0, 0.56)
private val TOOLBAR_SUBTLE_DIVIDER_OKLCH: Oklch = Oklch(0.30, 0.020, 40.0, 0.09)
private val TOOLBAR_PILL_BORDER_OKLCH: Oklch = Oklch(0.30, 0.020, 40.0, 0.13)
private val TRASH_BANNER_BORDER_OKLCH: Oklch = Oklch(0.86, 0.068, 8.0)
private val DASHED_INPUT_BG_OKLCH: Oklch = Oklch(0.997, 0.004, 72.0)
private val CHECKLIST_ROW_BG_OKLCH: Oklch = Oklch(1.0, 0.0, 0.0)

private val NOTE_COLOR_SWATCH_OPTIONS: List<SwatchOption<NoteColor>> = NoteColor.entries.map { color ->
    val palette = MochiTheme.paletteFor(color)
    SwatchOption(
        value = color,
        label = "${color.displayName} pastel theme",
        color = palette.swatchOklch,
        borderColor = palette.borderOklch,
    )
}

/**
 * Right-hand Note Editor Pane content faithfully recreating Mochi Notes' empty state,
 * pastel-tinted paper surface, conditional read-only Trash banner, responsive toolbar (notebook
 * selector, 6 pastel theme swatches, pin/favorite/duplicate/delete actions), live title & body
 * writing canvas, progress-tracked interactive checklist, and 5-palette removable tag chips
 * strictly atop Blok primitives and components.
 *
 * Expects caller (`MochiAppView`) to wrap this content inside the single `<main id="editor-pane">`
 * landmark that manages desktop `flex: 1` sizing and mobile `isMobileEditorActive` pane switching.
 */
internal fun TopologyScope.NoteEditorPanel(
    store: MochiStore,
    contract: MochiContract,
) {
    surface(
        id = "editor-pane-content",
        tag = "div",
        customTone = constSignal(MochiCustomTones.EDITOR_BACKDROP),
        padding = Space.None,
        radius = Radii.None,
        bordered = false,
        modifier = StyleModifier.Empty
            .inlineSize("100%")
            .blockSize("100%")
            .minBlockSize("0")
            .minInlineSize("0")
            .display(CssDisplay.Flex)
            .overflowClip(true)
            .base {
                flexDirection = FlexDirection.Column
                padding = SpaceToken.Xl
            }
            .belowBreakpoint(Breakpoint.Md) {
                padding = SpaceToken.Md
            }
            .belowBreakpoint(Breakpoint.Sm) {
                padding = SpaceToken.Sm
            },
    ) {
        showWhen(
            id = "editor.empty-state.branch",
            condition = store.hasNoSelectedNote,
            flat = true,
        ) {
            EditorEmptyState(contract = contract)
        }

        showWhen(
            id = "editor.active-surface.branch",
            condition = store.hasSelectedNote,
            flat = true,
        ) {
            ActiveNoteSurface(store = store, contract = contract)
        }
    }
}

private fun TopologyScope.EditorEmptyState(contract: MochiContract) {
    column(
        id = "editor-empty-state",
        gap = Space.Md,
        align = FlexAlign.Center,
        justify = FlexJustify.Center,
        modifier = StyleModifier.Empty
            .inlineSize("100%")
            .blockSize("100%")
            .minBlockSize("0")
            .maxInlineSize("460px")
            .marginInline("auto"),
    ) {
        row(
            id = "editor-empty-top-mobile",
            justify = FlexJustify.Start,
            align = FlexAlign.Center,
            modifier = StyleModifier.Empty
                .inlineSize("100%")
                .display(CssDisplay.None)
                .belowBreakpoint(Breakpoint.Md) {
                    display = CssDisplay.Flex
                },
        ) {
            richButton(
                id = "editor-empty-back-btn",
                handle = contract.editorEmptyMobileBack,
                accessibleLabel = "Back to notes".asSignal,
                variant = ButtonVariant.Secondary.asSignal,
                compact = true,
                modifier = StyleModifier.Empty
                    .customTone(MochiCustomTones.PAPER_CARD)
                    .radius(RadiusScale.Pill)
                    .padding(SpaceToken.Sm)
                    .fontSize("0.83rem")
                    .fontWeight(700),
            ) {
                row(id = "editor-empty-back-inner", gap = Space.Xs, align = FlexAlign.Center, wrap = false) {
                    backIcon(id = "editor-empty-back-icon", size = Px(15))
                    text(
                        id = "editor-empty-back-label",
                        content = "Notes".asSignal,
                        tone = TextTone.Primary,
                        emphasis = TextEmphasis.Label,
                        tag = "span",
                    )
                }
            }
        }

        emptyStateView(
            id = "editor-empty-view",
            title = "Select or create a note".asSignal,
            subtitle = "Pick a pastel card from the middle list or start a fresh note to sketch checklists, tags, and thoughts.".asSignal,
            headingLevel = 2,
            illustration = {
                editorEmptySvg(
                    id = "editor-empty-art",
                    inlineSize = Px(200),
                    blockSize = Px(142),
                )
            },
            actionHandle = contract.createNote,
            actionLabel = "Start a new note".asSignal,
            actionModifier = StyleModifier.Empty
                .customTone(MochiCustomTones.CTA_BERRY)
                .radius(RadiusScale.Pill)
                .fontWeight(800)
                .shadow(ShadowToken.Sm),
            actionContent = {
                row(id = "editor-empty-create-inner", gap = Space.Xs, align = FlexAlign.Center, wrap = false) {
                    plusIcon(id = "editor-empty-create-plus", size = Px(16))
                    text(
                        id = "editor-empty-create-label",
                        content = "New Note".asSignal,
                        tone = TextTone.Primary,
                        emphasis = TextEmphasis.Label,
                        tag = "span",
                    )
                }
            },
            modifier = StyleModifier.Empty
                .maxInlineSize("420px")
                .marginInline("auto"),
        )
    }
}

private fun TopologyScope.ActiveNoteSurface(
    store: MochiStore,
    contract: MochiContract,
) {
    val selectedColor = store.selectedNoteColor
    val editorToneKey: Signal<String?> = selectedColor.map { MochiCustomTones.noteEditorTone(it) }
    val pillToneKey: Signal<String> = selectedColor.map { MochiCustomTones.notePillTone(it) }

    surface(
        id = "editor-surface",
        tag = "div",
        padding = Space.None,
        radius = Radii.Xl,
        bordered = true,
        customTone = editorToneKey,
        modifier = StyleModifier.Empty
            .inlineSize("100%")
            .maxInlineSize("820px")
            .blockSize("100%")
            .minBlockSize("0")
            .marginInline("auto")
            .display(CssDisplay.Flex)
            .overflowClip(true)
            .shadow(ShadowToken.Md)
            .base {
                flexDirection = FlexDirection.Column
                borderWidth = "1.5px"
            }
            .belowBreakpoint(Breakpoint.Md) {
                radius = RadiusScale.Lg
            },
    ) {
        EditorTrashBanner(store = store, contract = contract)
        EditorToolbar(store = store, contract = contract)
        EditorWritingCanvas(
            store = store,
            contract = contract,
            selectedColor = selectedColor,
            editorToneKey = editorToneKey,
            pillToneKey = pillToneKey,
        )
    }
}

private fun TopologyScope.EditorTrashBanner(
    store: MochiStore,
    contract: MochiContract,
) {
    showWhen(
        id = "editor.trash-banner.branch",
        condition = store.selectedNoteTrashed,
        flat = true,
    ) {
        surface(
            id = "trash-banner",
            tag = "div",
            customTone = constSignal(MochiCustomTones.TRASH_BANNER),
            padding = Space.Md,
            radius = Radii.None,
            bordered = false,
            modifier = StyleModifier.Empty
                .inlineSize("100%")
                .flexShrink(0)
                .borderStyle(CssBorderStyle.Solid)
                .borderWidth("0")
                .borderBlockEndWidth("1.5px")
                .borderColor(TRASH_BANNER_BORDER_OKLCH),
        ) {
            row(
                id = "trash-banner-row",
                gap = Space.Sm,
                align = FlexAlign.Center,
                justify = FlexJustify.Between,
                wrap = true,
                modifier = StyleModifier.Empty
                    .inlineSize("100%")
                    .padding(SpaceToken.None),
            ) {
                row(
                    id = "trash-banner-info",
                    gap = Space.Xs,
                    align = FlexAlign.Center,
                    wrap = false,
                    modifier = StyleModifier.Empty.padding(SpaceToken.None),
                ) {
                    trashIcon(id = "trash-banner-icon", size = Px(16))
                    text(
                        id = "trash-banner-text",
                        content = "This note is in Trash and is read-only until restored.".asSignal,
                        tone = TextTone.Primary,
                        emphasis = TextEmphasis.Label,
                        tag = "span",
                        modifier = StyleModifier.Empty
                            .fontSize("0.84rem")
                            .fontWeight(700),
                    )
                }

                row(
                    id = "trash-banner-actions",
                    gap = Space.Xs,
                    align = FlexAlign.Center,
                    wrap = true,
                    modifier = StyleModifier.Empty.padding(SpaceToken.None),
                ) {
                    richButton(
                        id = "restore-note-btn",
                        handle = contract.restoreNote,
                        accessibleLabel = "Restore note from Trash".asSignal,
                        variant = ButtonVariant.Secondary.asSignal,
                        compact = true,
                        modifier = StyleModifier.Empty
                            .customTone(MochiCustomTones.notePillTone(NoteColor.Mint))
                            .radius(RadiusScale.Pill)
                            .padding(SpaceToken.Sm)
                            .fontSize("0.8rem")
                            .fontWeight(800),
                    ) {
                        row(id = "restore-note-inner", gap = Space.Xs, align = FlexAlign.Center, wrap = false) {
                            restoreIcon(id = "restore-note-icon", size = Px(14))
                            text(
                                id = "restore-note-label",
                                content = "Restore Note".asSignal,
                                tone = TextTone.Primary,
                                emphasis = TextEmphasis.Label,
                                tag = "span",
                                modifier = StyleModifier.Empty.fontSize("0.8rem").fontWeight(800),
                            )
                        }
                    }

                    richButton(
                        id = "permanent-delete-btn",
                        handle = contract.trashBannerDeleteForever,
                        accessibleLabel = "Permanently delete trashed note".asSignal,
                        variant = ButtonVariant.Danger.asSignal,
                        compact = true,
                        modifier = StyleModifier.Empty
                            .customTone(MochiCustomTones.DANGER_PILL)
                            .radius(RadiusScale.Pill)
                            .padding(SpaceToken.Sm)
                            .fontSize("0.8rem")
                            .fontWeight(800),
                    ) {
                        text(
                            id = "permanent-delete-label",
                            content = "Delete Forever".asSignal,
                            tone = TextTone.Primary,
                            emphasis = TextEmphasis.Label,
                            tag = "span",
                            modifier = StyleModifier.Empty.fontSize("0.8rem").fontWeight(800),
                        )
                    }
                }
            }
        }
    }
}

private fun TopologyScope.EditorToolbar(
    store: MochiStore,
    contract: MochiContract,
) {
    val notebookDotModifier: Signal<StyleModifier> = store.selectedNoteNotebook.map { notebook ->
        StyleModifier.Empty
            .customBg(MochiTheme.paletteFor(notebook).accentOklch)
            .inlineSize("10px")
            .blockSize("10px")
            .flexShrink(0)
            .radius(RadiusScale.Pill)
    }

    val pinButtonDynamicModifier: Signal<StyleModifier> = store.selectedNotePinned.map { pinned ->
        toolbarIconModifier(
            active = pinned,
            activeTone = MochiCustomTones.PIN_ACTIVE,
            activeFg = MochiTheme.pinGoldOklch,
        )
    }

    val favoriteButtonDynamicModifier: Signal<StyleModifier> = store.selectedNoteFavorite.map { fav ->
        toolbarIconModifier(
            active = fav,
            activeTone = MochiCustomTones.FAV_ACTIVE,
            activeFg = MochiTheme.berryAccentOklch,
        )
    }

    val neutralActionButtonModifier = toolbarIconModifier(
        active = false,
        activeTone = MochiCustomTones.PAPER_CARD,
        activeFg = MochiTheme.inkSecondaryOklch,
    ).onHover {
        customTone = MochiCustomTones.PAPER_MUTED
    }

    val deleteActionButtonModifier = toolbarIconModifier(
        active = false,
        activeTone = MochiCustomTones.PAPER_CARD,
        activeFg = MochiTheme.inkSecondaryOklch,
    ).onHover {
        customTone = MochiCustomTones.DANGER_PILL
    }

    surface(
        id = "editor-toolbar",
        tag = "div",
        padding = Space.Md,
        radius = Radii.None,
        bordered = false,
        modifier = StyleModifier.Empty
            .inlineSize("100%")
            .flexShrink(0)
            .customBg(TOOLBAR_GLASS_OKLCH)
            .backdropBlur("6px")
            .borderStyle(CssBorderStyle.Solid)
            .borderWidth("0")
            .borderBlockEndWidth("1px")
            .borderColor(TOOLBAR_SUBTLE_DIVIDER_OKLCH)
            .belowBreakpoint(Breakpoint.Sm) {
                padding = SpaceToken.Sm
            },
    ) {
        row(
            id = "editor-toolbar-row",
            gap = Space.Sm,
            align = FlexAlign.Center,
            justify = FlexJustify.Between,
            wrap = true,
            modifier = StyleModifier.Empty
                .inlineSize("100%")
                .padding(SpaceToken.None),
        ) {
            row(
                id = "editor-toolbar-left",
                gap = Space.Sm,
                align = FlexAlign.Center,
                wrap = true,
                modifier = StyleModifier.Empty
                    .padding(SpaceToken.None)
                    .belowBreakpoint(Breakpoint.Sm) {
                        display = CssDisplay.Contents
                    },
            ) {
                richButton(
                    id = "mobile-back-btn",
                    handle = contract.mobileBackToList,
                    accessibleLabel = "Back to notes list".asSignal,
                    variant = ButtonVariant.Secondary.asSignal,
                    compact = true,
                    modifier = StyleModifier.Empty
                        .display(CssDisplay.None)
                        .customTone(MochiCustomTones.PAPER_CARD)
                        .radius(RadiusScale.Pill)
                        .padding(SpaceToken.Sm)
                        .fontSize("0.82rem")
                        .fontWeight(700)
                        .belowBreakpoint(Breakpoint.Md) {
                            display = CssDisplay.InlineFlex
                            order = 1
                        },
                ) {
                    row(id = "mobile-back-inner", gap = Space.Xs, align = FlexAlign.Center, wrap = false) {
                        backIcon(id = "mobile-back-icon", size = Px(15))
                        text(
                            id = "mobile-back-label",
                            content = "Notes".asSignal,
                            tone = TextTone.Primary,
                            emphasis = TextEmphasis.Label,
                            tag = "span",
                            modifier = StyleModifier.Empty.fontSize("0.82rem").fontWeight(700),
                        )
                    }
                }

                surface(
                    id = "editor-notebook-wrap",
                    tag = "div",
                    padding = Space.Xs,
                    radius = Radii.Pill,
                    bordered = true,
                    modifier = StyleModifier.Empty
                        .customTone(MochiCustomTones.PAPER_CARD)
                        .borderColor(TOOLBAR_PILL_BORDER_OKLCH)
                        .display(CssDisplay.InlineFlex)
                        .blockSize("36px")
                        .minBlockSize("36px")
                        .base {
                            flexAlign = FlexAlign.Center
                        }
                        .belowBreakpoint(Breakpoint.Sm) {
                            order = 2
                        },
                ) {
                    row(
                        id = "editor-notebook-inner",
                        gap = Space.Xs,
                        align = FlexAlign.Center,
                        wrap = false,
                        modifier = StyleModifier.Empty.padding(SpaceToken.None),
                    ) {
                        surface(
                            id = "editor-notebook-dot",
                            tag = "span",
                            padding = Space.None,
                            radius = Radii.Pill,
                            bordered = false,
                            dynamicModifier = notebookDotModifier,
                        ) {}

                        selectField(
                            id = "editor-notebook-select",
                            handle = contract.editorNotebook,
                            label = "Notebook".asSignal,
                            hideLabel = true,
                            unstyled = true,
                            modifier = StyleModifier.Empty
                                .borderStyle(CssBorderStyle.None)
                                .borderWidth("0")
                                .customBg(TRANSPARENT_SURFACE_OKLCH)
                                .padding(SpaceToken.None)
                                .minBlockSize("24px")
                                .blockSize("24px")
                                .fontSize("0.82rem")
                                .fontWeight(700)
                                .inlineSize("auto")
                                .minInlineSize("4.5rem")
                                .customFg(MochiTheme.inkPrimaryOklch),
                        )

                        chevronDownIcon(
                            id = "editor-notebook-chevron",
                            size = Px(13),
                        )
                    }
                }

                surface(
                    id = "color-swatch-pill",
                    tag = "div",
                    padding = Space.Xs,
                    radius = Radii.Pill,
                    bordered = true,
                    modifier = StyleModifier.Empty
                        .customTone(MochiCustomTones.PAPER_CARD)
                        .borderColor(TOOLBAR_PILL_BORDER_OKLCH)
                        .display(CssDisplay.InlineFlex)
                        .minBlockSize("36px")
                        .base {
                            flexAlign = FlexAlign.Center
                        }
                        .belowBreakpoint(Breakpoint.Sm) {
                            order = 4
                            inlineSize = "100%"
                        },
                ) {
                    swatchPicker(
                        id = "color-swatch-picker",
                        handle = contract.editorColor,
                        options = NOTE_COLOR_SWATCH_OPTIONS,
                        selected = store.selectedNoteColor,
                        accessibleLabel = "Note pastel theme".asSignal,
                        disabled = store.selectedNoteTrashed,
                        modifier = StyleModifier.Empty
                            .inlineSize("100%")
                            .base {
                                flexJustify = FlexJustify.Between
                            },
                    )
                }
            }

            row(
                id = "editor-toolbar-actions",
                gap = Space.Xs,
                align = FlexAlign.Center,
                wrap = false,
                modifier = StyleModifier.Empty
                    .padding(SpaceToken.None)
                    .belowBreakpoint(Breakpoint.Sm) {
                        order = 3
                        marginInlineStart = "auto"
                    },
            ) {
                iconButton(
                    id = "pin-note-btn",
                    handle = contract.editorTogglePin,
                    accessibleLabel = store.selectedNotePinned.map { if (it) "Unpin note" else "Pin note" },
                    variant = ButtonVariant.Secondary.asSignal,
                    pressed = store.selectedNotePinned,
                    dynamicModifier = pinButtonDynamicModifier,
                ) {
                    showWhen(id = "pin-note-icon-filled-branch", condition = store.selectedNotePinned, flat = true) {
                        pinIcon(id = "pin-note-icon-filled", filled = true, size = Px(17))
                    }
                    showWhen(
                        id = "pin-note-icon-outline-branch",
                        condition = store.selectedNotePinned.map { !it },
                        flat = true,
                    ) {
                        pinIcon(id = "pin-note-icon-outline", filled = false, size = Px(17))
                    }
                }

                iconButton(
                    id = "fav-note-btn",
                    handle = contract.editorToggleFavorite,
                    accessibleLabel = store.selectedNoteFavorite.map {
                        if (it) "Remove from favorites" else "Mark as favorite"
                    },
                    variant = ButtonVariant.Secondary.asSignal,
                    pressed = store.selectedNoteFavorite,
                    dynamicModifier = favoriteButtonDynamicModifier,
                ) {
                    showWhen(id = "fav-note-icon-filled-branch", condition = store.selectedNoteFavorite, flat = true) {
                        favoriteIcon(id = "fav-note-icon-filled", filled = true, size = Px(17))
                    }
                    showWhen(
                        id = "fav-note-icon-outline-branch",
                        condition = store.selectedNoteFavorite.map { !it },
                        flat = true,
                    ) {
                        favoriteIcon(id = "fav-note-icon-outline", filled = false, size = Px(17))
                    }
                }

                iconButton(
                    id = "duplicate-note-btn",
                    handle = contract.duplicateNote,
                    accessibleLabel = "Duplicate note".asSignal,
                    variant = ButtonVariant.Secondary.asSignal,
                    modifier = neutralActionButtonModifier,
                ) {
                    duplicateIcon(id = "duplicate-note-icon", size = Px(17))
                }

                iconButton(
                    id = "delete-note-btn",
                    handle = contract.deleteNote,
                    accessibleLabel = store.selectedNoteTrashed.map {
                        if (it) "Delete note forever" else "Move note to Trash"
                    },
                    variant = ButtonVariant.Secondary.asSignal,
                    modifier = deleteActionButtonModifier,
                ) {
                    trashIcon(id = "delete-note-icon", size = Px(17))
                }
            }
        }
    }
}

private fun toolbarIconModifier(
    active: Boolean,
    activeTone: String,
    activeFg: Oklch,
): StyleModifier = StyleModifier.Empty
    .inlineSize("36px")
    .blockSize("36px")
    .padding(SpaceToken.None)
    .radius(RadiusScale.Md)
    .borderWidth("1px")
    .customTone(if (active) activeTone else MochiCustomTones.PAPER_CARD)
    .customFg(if (active) activeFg else MochiTheme.inkSecondaryOklch)
    .let { mod ->
        if (!active) mod.borderColor(TOOLBAR_PILL_BORDER_OKLCH) else mod
    }
    .belowBreakpoint(Breakpoint.Sm) {
        inlineSize = "32px"
        blockSize = "32px"
    }

private fun TopologyScope.EditorWritingCanvas(
    store: MochiStore,
    contract: MochiContract,
    selectedColor: Signal<NoteColor>,
    editorToneKey: Signal<String?>,
    pillToneKey: Signal<String>,
) {
    val metaLine: Signal<String> = combine(
        combine(store.selectedEditedLabel, store.selectedWordCountLabel) { edited, words -> edited to words },
        combine(store.selectedChecklistDone, store.selectedChecklistTotal) { done, total -> done to total },
    ) { (edited, words), (done, total) ->
        if (total > 0) {
            "$edited \u2022 $words \u2022 $done/$total tasks"
        } else {
            "$edited \u2022 $words"
        }
    }

    scrollBox(
        id = "editor-canvas",
        maxBlockSize = null,
        axis = ScrollAxis.Block,
        modifier = StyleModifier.Empty
            .flex("1 1 auto")
            .inlineSize("100%")
            .minBlockSize("0")
            .base {
                padding = SpaceToken.Xl
            }
            .belowBreakpoint(Breakpoint.Md) {
                padding = SpaceToken.Lg
            }
            .belowBreakpoint(Breakpoint.Sm) {
                padding = SpaceToken.Md
            },
    ) {
        column(
            id = "editor-canvas-stack",
            gap = Space.Lg,
            modifier = StyleModifier.Empty
                .inlineSize("100%")
                .padding(SpaceToken.None),
        ) {
            textInput(
                id = "editor-title-input",
                handle = contract.noteTitle,
                label = "Note title".asSignal,
                placeholder = "Give your note a sweet title\u2026".asSignal,
                hideLabel = true,
                unstyled = true,
                readOnly = store.selectedNoteTrashed,
                maxLength = MAX_NOTE_TITLE_LENGTH,
                modifier = StyleModifier.Empty
                    .fontSize("1.72rem")
                    .fontWeight(800)
                    .letterSpacing("-0.025em")
                    .customFg(MochiTheme.inkPrimaryOklch)
                    .belowBreakpoint(Breakpoint.Md) {
                        fontSize = "1.4rem"
                    },
            )

            text(
                id = "editor-meta",
                content = metaLine,
                tone = TextTone.Secondary,
                emphasis = TextEmphasis.Caption,
                tag = "p",
                modifier = StyleModifier.Empty
                    .fontSize("0.79rem")
                    .fontWeight(700)
                    .letterSpacing("0.01em"),
            )

            textArea(
                id = "editor-body-input",
                handle = contract.noteBody,
                label = "Note body".asSignal,
                placeholder = "Write freely \u2014 thoughts, recipes, ideas, gentle reminders\u2026".asSignal,
                rows = 8,
                hideLabel = true,
                unstyled = true,
                uncappedHeight = true,
                readOnly = store.selectedNoteTrashed,
                modifier = StyleModifier.Empty
                    .borderStyle(CssBorderStyle.None)
                    .customBg(TRANSPARENT_SURFACE_OKLCH)
                    .padding(SpaceToken.None)
                    .minBlockSize("185px")
                    .fontSize("1rem")
                    .customFg(MochiTheme.inkPrimaryOklch)
                    .belowBreakpoint(Breakpoint.Md) {
                        minBlockSize = "140px"
                    },
            )

            EditorChecklistSection(
                store = store,
                contract = contract,
                selectedColor = selectedColor,
                editorToneKey = editorToneKey,
                pillToneKey = pillToneKey,
            )

            EditorTagsSection(
                store = store,
                contract = contract,
                selectedColor = selectedColor,
            )
        }
    }
}

private fun TopologyScope.EditorChecklistSection(
    store: MochiStore,
    contract: MochiContract,
    selectedColor: Signal<NoteColor>,
    editorToneKey: Signal<String?>,
    pillToneKey: Signal<String>,
) {
    val accentIconModifier: Signal<StyleModifier> = selectedColor.map { color ->
        StyleModifier.Empty
            .display(CssDisplay.InlineFlex)
            .customFg(MochiTheme.paletteFor(color).accentOklch)
    }

    val cardAccentModifier: Signal<StyleModifier> = selectedColor.map { color ->
        StyleModifier.Empty
            .inlineSize("100%")
            .customAccent(MochiTheme.paletteFor(color).accentOklch)
            .base {
                borderWidth = "1.5px"
            }
    }

    val pillBadgeDynamicModifier: Signal<StyleModifier> = pillToneKey.map { tone ->
        StyleModifier.Empty.customTone(tone)
    }

    val addButtonStaticModifier: StyleModifier = StyleModifier.Empty
        .blockSize("36px")
        .padding(SpaceToken.Sm)
        .radius(RadiusScale.Md)
        .fontSize("0.83rem")
        .fontWeight(800)
        .flexShrink(0)

    val addButtonDynamicModifier: Signal<StyleModifier> = pillToneKey.map { tone ->
        StyleModifier.Empty.customTone(tone)
    }

    val rowAccentModifier: Signal<StyleModifier> = selectedColor.map { color ->
        StyleModifier.Empty
            .inlineSize("100%")
            .customBg(CHECKLIST_ROW_BG_OKLCH)
            .borderColor(MochiTheme.warmBorderOklch)
            .customAccent(MochiTheme.paletteFor(color).accentOklch)
    }

    val checkboxAccentModifier: Signal<StyleModifier> = selectedColor.map { color ->
        StyleModifier.Empty
            .flex("1 1 auto")
            .minInlineSize("0")
            .customAccent(MochiTheme.paletteFor(color).accentOklch)
    }

    surface(
        id = "editor-checklist-section",
        tag = "section",
        ariaLabel = "Checklist".asSignal,
        customTone = constSignal(MochiCustomTones.PAPER_CARD),
        padding = Space.Lg,
        radius = Radii.Lg,
        bordered = true,
        modifier = StyleModifier.Empty
            .inlineSize("100%")
            .base {
                borderWidth = "1.5px"
            },
        dynamicModifier = cardAccentModifier,
    ) {
        column(id = "editor-checklist-col", gap = Space.Sm, modifier = StyleModifier.Empty.inlineSize("100%").padding(SpaceToken.None)) {
            row(
                id = "editor-checklist-header",
                gap = Space.Xs,
                align = FlexAlign.Center,
                wrap = false,
                modifier = StyleModifier.Empty.inlineSize("100%").padding(SpaceToken.None),
            ) {
                row(
                    id = "editor-checklist-icon-wrap",
                    gap = Space.None,
                    align = FlexAlign.Center,
                    wrap = false,
                    modifier = StyleModifier.Empty.padding(SpaceToken.None),
                    dynamicModifier = accentIconModifier,
                ) {
                    checklistIcon(id = "editor-checklist-icon", size = Px(16))
                }

                heading(
                    id = "editor-checklist-heading",
                    level = 2,
                    text = "Checklist".asSignal,
                    tone = TextTone.Primary,
                    modifier = StyleModifier.Empty
                        .fontSize("0.88rem")
                        .fontWeight(800),
                )

                surface(
                    id = "checklist-count-badge",
                    tag = "span",
                    padding = Space.Xs,
                    radius = Radii.Pill,
                    bordered = false,
                    modifier = StyleModifier.Empty
                        .marginInlineStart("auto")
                        .display(CssDisplay.InlineFlex)
                        .minInlineSize("2.25rem")
                        .base {
                            flexJustify = FlexJustify.Center
                            flexAlign = FlexAlign.Center
                        },
                    dynamicModifier = pillBadgeDynamicModifier,
                ) {
                    text(
                        id = "checklist-count-text",
                        content = store.selectedChecklistSummary,
                        tone = TextTone.Primary,
                        emphasis = TextEmphasis.Label,
                        tag = "span",
                        modifier = StyleModifier.Empty
                            .fontSize("0.74rem")
                            .fontWeight(800),
                    )
                }
            }

            progressTrack(
                id = "checklist-progress-bar",
                value = store.selectedChecklistDone.map { it.toDouble() },
                max = store.selectedChecklistTotal.map { if (it > 0) it.toDouble() else 1.0 },
                accessibleLabel = "Checklist completion".asSignal,
                customTone = editorToneKey,
                height = "7px",
            )

            keyed(
                id = "checklist-items",
                handle = contract.checklistItemsList,
                layout = LayoutKind.Stack,
                suppressEmptyText = true,
                modifier = StyleModifier.Empty
                    .inlineSize("100%")
                    .padding(SpaceToken.None)
                    .gap(SpaceToken.Xs),
            ) { key, itemSig, itemContract ->
                surface(
                    id = "checklist-row-$key",
                    tag = "div",
                    padding = Space.Xs,
                    radius = Radii.Md,
                    bordered = true,
                    modifier = StyleModifier.Empty
                        .inlineSize("100%")
                        .customBg(CHECKLIST_ROW_BG_OKLCH)
                        .borderColor(MochiTheme.warmBorderOklch),
                    dynamicModifier = rowAccentModifier,
                ) {
                    row(
                        id = "checklist-row-inner-$key",
                        gap = Space.Xs,
                        align = FlexAlign.Center,
                        justify = FlexJustify.Between,
                        wrap = false,
                        modifier = StyleModifier.Empty
                            .inlineSize("100%")
                            .padding(SpaceToken.None),
                    ) {
                        checkbox(
                            id = "checklist-check-$key",
                            handle = itemContract.toggleDone,
                            label = itemSig.map { it.text },
                            readOnly = store.selectedNoteTrashed,
                            strikethroughWhenChecked = true,
                            modifier = StyleModifier.Empty
                                .flex("1 1 auto")
                                .minInlineSize("0"),
                            dynamicModifier = checkboxAccentModifier,
                        )

                        iconButton(
                            id = "checklist-remove-$key",
                            handle = itemContract.remove,
                            accessibleLabel = itemSig.map { "Remove task ${it.text}" },
                            variant = ButtonVariant.Ghost.asSignal,
                            enabled = store.selectedNoteEditable,
                            modifier = StyleModifier.Empty
                                .inlineSize("26px")
                                .blockSize("26px")
                                .padding(SpaceToken.None)
                                .radius(RadiusScale.Sm)
                                .flexShrink(0)
                                .customFg(MochiTheme.inkSecondaryOklch)
                                .onHover {
                                    customTone = MochiCustomTones.DANGER_PILL
                                },
                        ) {
                            closeIcon(id = "checklist-remove-icon-$key", size = Px(14))
                        }
                    }
                }
            }

            row(
                id = "checklist-add-form",
                gap = Space.Xs,
                align = FlexAlign.Center,
                wrap = false,
                modifier = StyleModifier.Empty
                    .inlineSize("100%")
                    .padding(SpaceToken.None),
            ) {
                textInput(
                    id = "checklist-add-input",
                    handle = contract.checklistDraft,
                    label = "Add a task item".asSignal,
                    placeholder = "Add a task item\u2026".asSignal,
                    hideLabel = true,
                    readOnly = store.selectedNoteTrashed,
                    maxLength = MAX_CHECKLIST_TEXT_LENGTH,
                    onEnterAction = contract.addChecklistItem,
                    modifier = StyleModifier.Empty
                        .flex("1 1 auto")
                        .minInlineSize("0")
                        .blockSize("36px")
                        .borderStyle(CssBorderStyle.Dashed)
                        .borderWidth("1.5px")
                        .borderColor(MochiTheme.warmBorderOklch)
                        .radius(RadiusScale.Md)
                        .customBg(DASHED_INPUT_BG_OKLCH)
                        .fontSize("0.88rem"),
                )

                richButton(
                    id = "checklist-add-btn",
                    handle = contract.addChecklistItem,
                    accessibleLabel = "Add checklist item".asSignal,
                    variant = ButtonVariant.Secondary.asSignal,
                    compact = true,
                    modifier = addButtonStaticModifier,
                    dynamicModifier = addButtonDynamicModifier,
                ) {
                    text(
                        id = "checklist-add-btn-label",
                        content = "Add".asSignal,
                        tone = TextTone.Primary,
                        emphasis = TextEmphasis.Label,
                        tag = "span",
                        modifier = StyleModifier.Empty
                            .fontSize("0.83rem")
                            .fontWeight(800),
                    )
                }
            }
        }
    }
}

private fun TopologyScope.EditorTagsSection(
    store: MochiStore,
    contract: MochiContract,
    selectedColor: Signal<NoteColor>,
) {
    val accentIconModifier: Signal<StyleModifier> = selectedColor.map { color ->
        StyleModifier.Empty
            .display(CssDisplay.InlineFlex)
            .customFg(MochiTheme.paletteFor(color).accentOklch)
    }

    surface(
        id = "editor-tags-section",
        tag = "section",
        ariaLabel = "Tags".asSignal,
        customTone = constSignal(MochiCustomTones.PAPER_CARD),
        padding = Space.Lg,
        radius = Radii.Lg,
        bordered = true,
        modifier = StyleModifier.Empty
            .inlineSize("100%")
            .base {
                borderWidth = "1.5px"
            },
    ) {
        column(id = "editor-tags-col", gap = Space.Sm, modifier = StyleModifier.Empty.inlineSize("100%").padding(SpaceToken.None)) {
            row(
                id = "editor-tags-header",
                gap = Space.Xs,
                align = FlexAlign.Center,
                wrap = false,
                modifier = StyleModifier.Empty.padding(SpaceToken.None),
            ) {
                row(
                    id = "editor-tags-icon-wrap",
                    gap = Space.None,
                    align = FlexAlign.Center,
                    wrap = false,
                    modifier = StyleModifier.Empty.padding(SpaceToken.None),
                    dynamicModifier = accentIconModifier,
                ) {
                    tagHashIcon(id = "editor-tags-icon", size = Px(16))
                }

                heading(
                    id = "editor-tags-heading",
                    level = 2,
                    text = "Tags".asSignal,
                    tone = TextTone.Primary,
                    modifier = StyleModifier.Empty
                        .fontSize("0.88rem")
                        .fontWeight(800),
                )
            }

            row(
                id = "editor-tags-container",
                gap = Space.Xs,
                align = FlexAlign.Center,
                wrap = true,
                modifier = StyleModifier.Empty.inlineSize("100%").padding(SpaceToken.None),
            ) {
                keyed(
                    id = "editor-tags-list",
                    handle = contract.editorTagsList,
                    layout = LayoutKind.Row,
                    suppressEmptyText = true,
                    modifier = StyleModifier.Empty
                        .display(CssDisplay.Contents)
                        .padding(SpaceToken.None)
                        .gap(SpaceToken.Xs),
                ) { key, itemSig, itemContract ->
                    tagChip(
                        id = "editor-tag-$key",
                        label = itemSig.map { "#$it" },
                        customTone = itemSig.map { MochiTheme.tagPaletteFor(it).customToneKey },
                        onRemove = itemContract.remove,
                        removeAccessibleLabel = itemSig.map { "Remove tag #$it" },
                        removeEnabled = store.selectedNoteEditable,
                        modifier = StyleModifier.Empty
                            .borderStyle(CssBorderStyle.None)
                            .fontSize("0.81rem")
                            .fontWeight(700),
                    )
                }

                row(
                    id = "tag-add-form",
                    gap = Space.Xs,
                    align = FlexAlign.Center,
                    wrap = false,
                    modifier = StyleModifier.Empty.padding(SpaceToken.None),
                ) {
                    textInput(
                        id = "tag-add-input",
                        handle = contract.tagDraft,
                        label = "New tag".asSignal,
                        placeholder = "+ Add tag".asSignal,
                        hideLabel = true,
                        readOnly = store.selectedNoteTrashed,
                        maxLength = MAX_TAG_LENGTH,
                        onEnterAction = contract.addTag,
                        modifier = StyleModifier.Empty
                            .inlineSize("132px")
                            .minBlockSize("32px")
                            .blockSize("32px")
                            .borderStyle(CssBorderStyle.Dashed)
                            .borderWidth("1.5px")
                            .borderColor(MochiTheme.warmBorderOklch)
                            .radius(RadiusScale.Pill)
                            .customBg(DASHED_INPUT_BG_OKLCH)
                            .fontSize("0.8rem")
                            .fontWeight(700),
                    )

                    richButton(
                        id = "tag-add-btn",
                        handle = contract.addTag,
                        accessibleLabel = "Add tag".asSignal,
                        variant = ButtonVariant.Secondary.asSignal,
                        compact = true,
                        modifier = StyleModifier.Empty
                            .customTone(MochiCustomTones.PAPER_MUTED)
                            .blockSize("32px")
                            .padding(SpaceToken.Sm)
                            .radius(RadiusScale.Pill)
                            .fontSize("0.78rem")
                            .fontWeight(800),
                    ) {
                        text(
                            id = "tag-add-btn-label",
                            content = "Add".asSignal,
                            tone = TextTone.Primary,
                            emphasis = TextEmphasis.Label,
                            tag = "span",
                            modifier = StyleModifier.Empty
                                .fontSize("0.78rem")
                                .fontWeight(800),
                        )
                    }
                }
            }
        }
    }
}
