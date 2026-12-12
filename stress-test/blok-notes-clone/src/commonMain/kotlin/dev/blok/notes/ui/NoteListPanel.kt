package dev.blok.notes.ui

import dev.blok.chronicle.Signal
import dev.blok.chronicle.asSignal
import dev.blok.chronicle.combine
import dev.blok.chronicle.constSignal
import dev.blok.chronicle.map
import dev.blok.contract.ListHandle
import dev.blok.notes.model.MochiContract
import dev.blok.notes.model.MochiNote
import dev.blok.notes.model.MochiStore
import dev.blok.notes.model.NoteCardContract
import dev.blok.notes.model.NoteViewFilter
import dev.blok.notes.model.buildNoteExcerpt
import dev.blok.notes.model.formatRelativeTime
import dev.blok.notes.theme.MochiCustomTones
import dev.blok.notes.theme.MochiIcons.checkIcon
import dev.blok.notes.theme.MochiIcons.chevronDownIcon
import dev.blok.notes.theme.MochiIcons.closeIcon
import dev.blok.notes.theme.MochiIcons.favoriteIcon
import dev.blok.notes.theme.MochiIcons.gridIcon
import dev.blok.notes.theme.MochiIcons.listIcon
import dev.blok.notes.theme.MochiIcons.menuIcon
import dev.blok.notes.theme.MochiIcons.mochiMiniLogoSvg
import dev.blok.notes.theme.MochiIcons.notesEmptySvg
import dev.blok.notes.theme.MochiIcons.pinIcon
import dev.blok.notes.theme.MochiIcons.plusIcon
import dev.blok.notes.theme.MochiIcons.searchIcon
import dev.blok.notes.theme.MochiIcons.sortIcon
import dev.blok.notes.theme.MochiTheme
import dev.blok.primitives.ButtonVariant
import dev.blok.primitives.InputKind
import dev.blok.primitives.TextEmphasis
import dev.blok.primitives.TextTone
import dev.blok.primitives.button
import dev.blok.primitives.column
import dev.blok.primitives.heading
import dev.blok.primitives.iconButton
import dev.blok.primitives.interactiveSurface
import dev.blok.primitives.keyed
import dev.blok.primitives.richButton
import dev.blok.primitives.row
import dev.blok.primitives.scrollBox
import dev.blok.primitives.selectField
import dev.blok.primitives.showWhen
import dev.blok.primitives.surface
import dev.blok.primitives.text
import dev.blok.primitives.textInput
import dev.blok.style.Breakpoint
import dev.blok.style.CssBorderStyle
import dev.blok.style.CssDisplay
import dev.blok.style.FlexAlign
import dev.blok.style.FlexJustify
import dev.blok.style.Oklch
import dev.blok.style.Px
import dev.blok.style.Radii
import dev.blok.style.RadiusScale
import dev.blok.style.ShadowToken
import dev.blok.style.Space
import dev.blok.style.SpaceToken
import dev.blok.style.StyleModifier
import dev.blok.style.TextAlign
import dev.blok.topology.LayoutKind
import dev.blok.topology.TopologyScope

/** Muted cocoa ink used for icons/metadata (`--ink-muted` `#74625A`). */
private val INK_MUTED: Oklch = Oklch(0.50, 0.025, 45.0)

/** Explicit alpha=0 OKLCH background for chromeless inputs/selects inside paper pills. */
private val TRANSPARENT_SURFACE_OKLCH: Oklch = Oklch(1.0, 0.0, 0.0, alpha = 0.0)

/** `.search-box` / `.sort-select-wrap`: paper control shell with 1.5px warm border and focus ring. */
private val CONTROL_SHELL_MOD: StyleModifier = StyleModifier.Empty
    .customTone(MochiCustomTones.PAPER_CARD)
    .borderStyle(CssBorderStyle.Solid)
    .borderWidth("1.5px")
    .borderColor(MochiTheme.warmBorderOklch)
    .radius(RadiusScale.Lg)
    .minBlockSize("42px")
    .onFocusWithin {
        ringWidth = "3px"
        ringColor = Oklch(0.88, 0.07, 4.0)
        borderColor = MochiTheme.berryAccentOklch
    }

/** `.note-card-tag` / small metadata pill. */
private val CARD_PILL_MOD: StyleModifier = StyleModifier.Empty
    .radius(RadiusScale.Pill)
    .padding(SpaceToken.Xs)
    .fontSize("0.7rem")
    .fontWeight(800)

/**
 * Middle note list pane (`<section id="note-list-pane">`): mobile top bar, list header with count
 * badge and Reset filter / Empty Trash actions, search box with inline clear, sort select, List /
 * Cozy Grid toggle, Pinned and Others/Notes/Trashed Notes card collections, and the rich empty state.
 *
 * Pane width follows the reference geometry (`382px` list / `468px` grid, `332px` / `392px` on
 * tablets) and collapses to a full-width single pane below `900px`, hiding itself while the mobile
 * editor is open ([MochiStore.isMobileEditorActive]).
 */
internal fun TopologyScope.NoteListPanel(store: MochiStore, contract: MochiContract) {
    val paneModifier: Signal<StyleModifier> = combine(store.isGridLayout, store.isMobileEditorActive) { grid, mobileEditor ->
        StyleModifier.Empty
            .atBreakpoint(Breakpoint.Md) {
                inlineSize = if (grid) "392px" else "332px"
            }
            .atBreakpoint(Breakpoint.Lg) {
                inlineSize = if (grid) "468px" else "382px"
            }
            .belowBreakpoint(Breakpoint.Md) {
                inlineSize = "100%"
                flex = "1 1 auto"
                display = if (mobileEditor) CssDisplay.None else CssDisplay.Flex
            }
    }

    surface(
        id = "note-list-pane",
        tag = "section",
        ariaLabel = "Notes list".asSignal,
        customTone = constSignal(MochiCustomTones.LIST_PANE),
        padding = Space.None,
        radius = Radii.None,
        bordered = false,
        modifier = StyleModifier.Empty
            .blockSize("100dvh")
            .flexShrink(0)
            .minInlineSize("0")
            .overflowClip()
            .borderColor(MochiTheme.warmBorderOklch)
            .borderInlineEndWidth("1px"),
        dynamicModifier = paneModifier,
    ) {
        column(
            id = "note-list-pane.inner",
            gap = Space.None,
            modifier = StyleModifier.Empty.blockSize("100%").minBlockSize("0"),
        ) {
            mobileListBar(store, contract)
            listPaneHeader(store, contract)
            scrollBox(
                id = "notes-scroll-area",
                padding = Space.Lg,
                modifier = StyleModifier.Empty.flex("1 1 auto"),
            ) {
                column(id = "notes-scroll-area.groups", gap = Space.Lg) {
                    noteGroup(
                        id = "pinned-group",
                        store = store,
                        visible = store.showPinnedGroup,
                        label = "Pinned".asSignal,
                        count = store.pinnedGroupNotes.map { it.size.toString() },
                        withPinGlyph = true,
                        listId = "pinned-notes-list",
                        listHandle = contract.pinnedNotesList,
                    )
                    noteGroup(
                        id = "other-group",
                        store = store,
                        visible = store.showOtherGroup,
                        label = store.otherGroupHeading,
                        count = store.otherGroupNotes.map { it.size.toString() },
                        withPinGlyph = false,
                        listId = "other-notes-list",
                        listHandle = contract.otherNotesList,
                    )
                    notesEmptyState(store, contract)
                }
            }
        }
    }
}

// -----------------------------------------------------------------------------
// Mobile top bar (`#mobile-list-bar`, visible below 900px only)
// -----------------------------------------------------------------------------

private fun TopologyScope.mobileListBar(store: MochiStore, contract: MochiContract) {
    val mobileTitle: Signal<String> = combine(
        combine(store.activeView, store.activeNotebook) { v, nb -> v to nb },
        combine(store.activeTag, store.listHeaderSummary) { t, s -> t to s.heading },
    ) { (v, nb), (tag, heading) ->
        if (v == NoteViewFilter.All && nb == null && tag == null) "Mochi Notes" else heading
    }

    row(
        id = "mobile-list-bar",
        gap = Space.Sm,
        wrap = false,
        align = FlexAlign.Center,
        justify = FlexJustify.Between,
        padding = Space.Md,
        modifier = StyleModifier.Empty
            .flexShrink(0)
            .linearGradient(Oklch(0.975, 0.020, 68.0), Oklch(0.994, 0.008, 72.0), 180)
            .borderColor(MochiTheme.warmBorderOklch)
            .borderBlockEndWidth("1px")
            .atBreakpoint(Breakpoint.Md) { display = CssDisplay.None },
    ) {
        iconButton(
            id = "mobile-menu-btn",
            handle = contract.openMobileDrawer,
            accessibleLabel = "Open menu".asSignal,
            compact = false,
            modifier = StyleModifier.Empty
                .customTone(MochiCustomTones.PAPER_CARD)
                .borderStyle(CssBorderStyle.Solid)
                .borderWidth("1px")
                .radius(RadiusScale.Lg),
        ) {
            menuIcon(id = "mobile-menu-btn.icon", size = Px(21))
        }
        row(
            id = "mobile-brand-pill",
            gap = Space.Xs,
            wrap = false,
            align = FlexAlign.Center,
            justify = FlexJustify.Center,
            modifier = StyleModifier.Empty.flex("1 1 auto").minInlineSize("0"),
        ) {
            mochiMiniLogoSvg(id = "mobile-brand-pill.logo", inlineSize = Px(24), blockSize = Px(24))
            text(
                id = "mobile-bar-title",
                content = mobileTitle,
                tag = "span",
                modifier = StyleModifier.Empty.fontWeight(800).fontSize("1rem").lineClamp(1),
            )
        }
        richButton(
            id = "mobile-new-note-btn",
            handle = contract.createNote,
            accessibleLabel = "Create new note".asSignal,
            variant = ButtonVariant.Primary.asSignal,
            modifier = StyleModifier.Empty
                .customTone(MochiCustomTones.CTA_BERRY)
                .radius(RadiusScale.Pill)
                .fontWeight(800)
                .fontSize("0.84rem")
                .shadow(ShadowToken.Sm),
        ) {
            text(id = "mobile-new-note-btn.label", content = "+ New".asSignal, tag = "span")
        }
    }
}

// -----------------------------------------------------------------------------
// List header: title + count + actions, search, sort, layout toggle
// -----------------------------------------------------------------------------

private fun TopologyScope.listPaneHeader(store: MochiStore, contract: MochiContract) {
    column(
        id = "list-pane-header",
        gap = Space.Md,
        padding = Space.Lg,
        tag = "header",
        modifier = StyleModifier.Empty
            .flexShrink(0)
            .borderColor(MochiTheme.warmBorderOklch)
            .borderBlockEndWidth("1px"),
    ) {
        row(
            id = "list-title-row",
            gap = Space.Sm,
            wrap = false,
            align = FlexAlign.Center,
            justify = FlexJustify.Between,
        ) {
            row(id = "list-title-wrap", gap = Space.Sm, wrap = false, align = FlexAlign.Center) {
                heading(
                    id = "list-heading",
                    level = 2,
                    text = store.listHeaderSummary.map { it.heading },
                    modifier = StyleModifier.Empty
                        .fontSize("1.38rem")
                        .fontWeight(800)
                        .letterSpacing("-0.02em"),
                )
                text(
                    id = "list-count-badge",
                    content = store.filteredNotes.map { it.size.toString() },
                    tag = "span",
                    emphasis = TextEmphasis.Caption,
                    modifier = COUNT_PILL_MOD,
                )
            }
            row(id = "list-title-actions", gap = Space.Xs, wrap = false, align = FlexAlign.Center) {
                showWhen(
                    id = "reset-filter-btn.show",
                    condition = store.listHeaderSummary.map { it.hasActiveFilter },
                    flat = true,
                ) {
                    button(
                        id = "reset-filter-btn",
                        handle = contract.resetFilters,
                        label = "Reset filter".asSignal,
                        variant = ButtonVariant.Ghost.asSignal,
                        compact = true,
                        modifier = StyleModifier.Empty
                            .customTone(MochiCustomTones.NAV_ACTIVE)
                            .radius(RadiusScale.Pill)
                            .fontSize("0.76rem")
                            .fontWeight(800),
                    )
                }
                showWhen(
                    id = "empty-trash-btn.show",
                    condition = store.listHeaderSummary.map { it.canEmptyTrash },
                    flat = true,
                ) {
                    button(
                        id = "empty-trash-btn",
                        handle = contract.emptyTrash,
                        label = "Empty Trash".asSignal,
                        variant = ButtonVariant.Ghost.asSignal,
                        compact = true,
                        modifier = StyleModifier.Empty
                            .customTone(MochiCustomTones.DANGER_PILL)
                            .borderStyle(CssBorderStyle.Solid)
                            .borderWidth("1px")
                            .radius(RadiusScale.Pill)
                            .fontSize("0.76rem")
                            .fontWeight(800),
                    )
                }
            }
        }

        // Search box: icon + chromeless input + inline clear button
        row(
            id = "search-box",
            gap = Space.Sm,
            wrap = false,
            align = FlexAlign.Center,
            padding = Space.Sm,
            modifier = CONTROL_SHELL_MOD,
        ) {
            row(
                id = "search-box.icon-wrap",
                gap = Space.None,
                wrap = false,
                modifier = StyleModifier.Empty.customFg(INK_MUTED).flexShrink(0),
            ) {
                searchIcon(id = "search-box.icon", size = Px(17))
            }
            textInput(
                id = "search-input",
                handle = contract.searchQuery,
                label = "Search notes".asSignal,
                placeholder = "Search notes, tasks, or #tags...".asSignal,
                kind = InputKind.Search,
                hideLabel = true,
                unstyled = true,
                modifier = StyleModifier.Empty
                    .borderStyle(CssBorderStyle.None)
                    .customBg(TRANSPARENT_SURFACE_OKLCH)
                    .padding(SpaceToken.None)
                    .minBlockSize("auto")
                    .flex("1 1 auto")
                    .minInlineSize("0")
                    .fontSize("0.9rem")
                    .fontWeight(600),
            )
            showWhen(id = "search-clear-btn.show", condition = store.hasSearchQuery, flat = true) {
                iconButton(
                    id = "search-clear-btn",
                    handle = contract.clearSearch,
                    accessibleLabel = "Clear search".asSignal,
                    modifier = StyleModifier.Empty
                        .customTone(MochiCustomTones.PAPER_MUTED)
                        .radius(RadiusScale.Pill)
                        .flexShrink(0),
                ) {
                    closeIcon(id = "search-clear-btn.icon", size = Px(14))
                }
            }
        }

        // Sort select + List / Cozy Grid layout toggle
        row(
            id = "list-controls-row",
            gap = Space.Sm,
            wrap = false,
            align = FlexAlign.Center,
            justify = FlexJustify.Between,
        ) {
            row(
                id = "sort-select-wrap",
                gap = Space.Xs,
                wrap = false,
                align = FlexAlign.Center,
                padding = Space.Xs,
                modifier = CONTROL_SHELL_MOD
                    .minBlockSize("36px")
                    .flex("1 1 auto")
                    .minInlineSize("0")
                    .maxInlineSize("15rem"),
            ) {
                row(
                    id = "sort-select-wrap.icon",
                    gap = Space.None,
                    wrap = false,
                    modifier = StyleModifier.Empty.customFg(INK_MUTED).flexShrink(0),
                ) {
                    sortIcon(id = "sort-select-wrap.sort-icon", size = Px(15))
                }
                selectField(
                    id = "sort-select",
                    handle = contract.sortOrder,
                    label = "Sort notes".asSignal,
                    hideLabel = true,
                    unstyled = true,
                    modifier = StyleModifier.Empty
                        .borderStyle(CssBorderStyle.None)
                        .customBg(TRANSPARENT_SURFACE_OKLCH)
                        .padding(SpaceToken.None)
                        .minBlockSize("auto")
                        .customFg(MochiTheme.inkPrimaryOklch)
                        .flex("1 1 auto")
                        .minInlineSize("0")
                        .fontSize("0.84rem")
                        .fontWeight(700),
                )
                row(
                    id = "sort-select-wrap.chevron",
                    gap = Space.None,
                    wrap = false,
                    modifier = StyleModifier.Empty.customFg(INK_MUTED).flexShrink(0),
                ) {
                    chevronDownIcon(id = "sort-select-wrap.chevron-icon", size = Px(14))
                }
            }
            row(
                id = "layout-toggle",
                gap = Space.Xs,
                wrap = false,
                align = FlexAlign.Center,
                padding = Space.Xs,
                modifier = StyleModifier.Empty
                    .customTone(MochiCustomTones.PAPER_MUTED)
                    .radius(RadiusScale.Lg)
                    .flexShrink(0),
            ) {
                val listActive: Signal<Boolean> = store.isGridLayout.map { !it }
                iconButton(
                    id = "layout-list-btn",
                    handle = contract.selectLayoutList,
                    accessibleLabel = "List layout".asSignal,
                    pressed = listActive,
                    compact = false,
                    modifier = StyleModifier.Empty.radius(RadiusScale.Md),
                    dynamicModifier = listActive.map { layoutToggleModifier(it) },
                ) {
                    listIcon(id = "layout-list-btn.icon", size = Px(16))
                }
                iconButton(
                    id = "layout-grid-btn",
                    handle = contract.selectLayoutGrid,
                    accessibleLabel = "Cozy Grid layout".asSignal,
                    pressed = store.isGridLayout,
                    compact = false,
                    modifier = StyleModifier.Empty.radius(RadiusScale.Md),
                    dynamicModifier = store.isGridLayout.map { layoutToggleModifier(it) },
                ) {
                    gridIcon(id = "layout-grid-btn.icon", size = Px(16))
                }
            }
        }
    }
}

/** `.layout-btn` / `.layout-btn.is-active`: raised paper chip with berry ink when active. */
private fun layoutToggleModifier(isActive: Boolean): StyleModifier = if (isActive) {
    StyleModifier.Empty
        .customTone(MochiCustomTones.PAPER_CARD)
        .customFg(MochiTheme.berryAccentOklch)
        .shadow(ShadowToken.Sm)
} else {
    StyleModifier.Empty.customFg(INK_MUTED)
}

// -----------------------------------------------------------------------------
// Note groups & cards
// -----------------------------------------------------------------------------

private fun TopologyScope.noteGroup(
    id: String,
    store: MochiStore,
    visible: Signal<Boolean>,
    label: Signal<String>,
    count: Signal<String>,
    withPinGlyph: Boolean,
    listId: String,
    listHandle: ListHandle<MochiNote, NoteCardContract>,
) {
    val layoutSignal: Signal<LayoutKind> = store.isGridLayout.map { grid ->
        if (grid) LayoutKind.Columns(2) else LayoutKind.Stack
    }
    showWhen(id = "$id.show", condition = visible, flat = true) {
        column(id = id, gap = Space.Sm) {
            row(
                id = "$id.header",
                gap = Space.Xs,
                wrap = false,
                align = FlexAlign.Center,
                justify = FlexJustify.Between,
            ) {
                row(
                    id = "$id.label",
                    gap = Space.Xs,
                    wrap = false,
                    align = FlexAlign.Center,
                    modifier = StyleModifier.Empty.customFg(MochiTheme.inkSecondaryOklch),
                ) {
                    if (withPinGlyph) {
                        pinIcon(id = "$id.label.icon", filled = true, size = Px(13))
                    }
                    text(
                        id = "$id.label.text",
                        content = label,
                        tag = "span",
                        tone = TextTone.Secondary,
                        modifier = SECTION_LABEL_MOD,
                    )
                }
                text(
                    id = "$id.count",
                    content = count,
                    tag = "span",
                    emphasis = TextEmphasis.Caption,
                    modifier = COUNT_PILL_MOD,
                )
            }
            keyed(
                id = listId,
                handle = listHandle,
                layout = layoutSignal,
                suppressEmptyText = true,
                modifier = StyleModifier.Empty.base { padding = SpaceToken.None }.gap(SpaceToken.Sm),
            ) { key, item, itemContract ->
                noteCard(store, key, item, itemContract)
            }
        }
    }
}

private fun cardDynamicModifier(note: MochiNote, selected: Boolean): StyleModifier {
    val palette = MochiTheme.paletteFor(note.color)
    var mod = StyleModifier.Empty
        .borderInlineStartWidth("4px")
        .borderInlineStartColor(palette.accentOklch)
        .onHover {
            customTone = MochiCustomTones.noteCardHoverTone(note.color)
            shadow = ShadowToken.Md
        }
    if (selected) {
        mod = mod.ringWidth("2.5px").ringColor(palette.accentOklch).shadow(ShadowToken.Sm)
    }
    if (note.trashed) {
        mod = mod.borderStyle(CssBorderStyle.Dashed).opacity(0.88)
    }
    return mod
}

private fun TopologyScope.noteCard(
    store: MochiStore,
    key: String,
    item: Signal<MochiNote>,
    c: NoteCardContract,
) {
    val selected: Signal<Boolean> = combine(item, store.selectedNoteId) { n, sel -> n.id == sel }
    val cardId = "note-card.$key"

    interactiveSurface(
        id = cardId,
        handle = c.selectNote,
        accessibleLabel = item.map { "Open note: ${it.title.trim().ifBlank { "Untitled Note" }}" },
        tag = "article",
        customTone = item.map { MochiCustomTones.noteCardTone(it.color) },
        padding = Space.Md,
        radius = Radii.Lg,
        bordered = true,
        modifier = StyleModifier.Empty.minInlineSize("0"),
        dynamicModifier = combine(item, selected) { n, isSel -> cardDynamicModifier(n, isSel) },
    ) {
        column(id = "$cardId.body", gap = Space.Xs) {
            row(
                id = "$cardId.top",
                gap = Space.Xs,
                wrap = false,
                align = FlexAlign.Center,
                justify = FlexJustify.Between,
            ) {
                // Notebook pill (dot + label)
                surface(
                    id = "$cardId.notebook",
                    tag = "span",
                    customTone = item.map { MochiCustomTones.notebookTone(it.notebook) },
                    padding = Space.Xs,
                    radius = Radii.Pill,
                    bordered = false,
                    modifier = StyleModifier.Empty.display(CssDisplay.InlineFlex).minInlineSize("0"),
                ) {
                    row(id = "$cardId.notebook.row", gap = Space.Xs, wrap = false, align = FlexAlign.Center) {
                        surface(
                            id = "$cardId.notebook.dot",
                            tag = "span",
                            padding = Space.None,
                            radius = Radii.Pill,
                            bordered = false,
                            modifier = StyleModifier.Empty
                                .inlineSize("7px")
                                .blockSize("7px")
                                .flexShrink(0)
                                .display(CssDisplay.InlineFlex),
                            dynamicModifier = item.map { n ->
                                StyleModifier.Empty.customBg(MochiTheme.paletteFor(n.notebook).accentOklch)
                            },
                        ) {}
                        text(
                            id = "$cardId.notebook.label",
                            content = item.map { it.notebook.label },
                            tag = "span",
                            modifier = StyleModifier.Empty.fontSize("0.7rem").fontWeight(800),
                        )
                    }
                }
                showWhen(id = "$cardId.actions.show", condition = item.map { !it.trashed }, flat = true) {
                    row(id = "$cardId.actions", gap = Space.Xs, wrap = false, align = FlexAlign.Center) {
                        iconButton(
                            id = "$cardId.pin",
                            handle = c.togglePin,
                            accessibleLabel = item.map { if (it.pinned) "Unpin note" else "Pin note" },
                            pressed = item.map { it.pinned },
                            modifier = StyleModifier.Empty.radius(RadiusScale.Md),
                            dynamicModifier = item.map { n ->
                                if (n.pinned) {
                                    StyleModifier.Empty.customTone(MochiCustomTones.PIN_ACTIVE)
                                } else {
                                    StyleModifier.Empty.customFg(INK_MUTED)
                                }
                            },
                        ) {
                            showWhen(id = "$cardId.pin.on", condition = item.map { it.pinned }, flat = true) {
                                pinIcon(id = "$cardId.pin.on.icon", filled = true, size = Px(15), fillColor = "#E09100", color = "#E09100")
                            }
                            showWhen(id = "$cardId.pin.off", condition = item.map { !it.pinned }, flat = true) {
                                pinIcon(id = "$cardId.pin.off.icon", filled = false, size = Px(15))
                            }
                        }
                        iconButton(
                            id = "$cardId.fav",
                            handle = c.toggleFavorite,
                            accessibleLabel = item.map { if (it.favorite) "Remove from favorites" else "Favorite note" },
                            pressed = item.map { it.favorite },
                            modifier = StyleModifier.Empty.radius(RadiusScale.Md),
                            dynamicModifier = item.map { n ->
                                if (n.favorite) {
                                    StyleModifier.Empty.customTone(MochiCustomTones.FAV_ACTIVE)
                                } else {
                                    StyleModifier.Empty.customFg(INK_MUTED)
                                }
                            },
                        ) {
                            showWhen(id = "$cardId.fav.on", condition = item.map { it.favorite }, flat = true) {
                                favoriteIcon(id = "$cardId.fav.on.icon", filled = true, size = Px(15), fillColor = "#E84870", color = "#E84870")
                            }
                            showWhen(id = "$cardId.fav.off", condition = item.map { !it.favorite }, flat = true) {
                                favoriteIcon(id = "$cardId.fav.off.icon", filled = false, size = Px(15))
                            }
                        }
                    }
                }
            }

            text(
                id = "$cardId.title",
                content = item.map { it.title.trim().ifBlank { "Untitled Note" } },
                tag = "h3",
                modifier = StyleModifier.Empty
                    .fontSize("0.98rem")
                    .fontWeight(800)
                    .letterSpacing("-0.01em")
                    .lineClamp(2),
            )
            text(
                id = "$cardId.excerpt",
                content = item.map { buildNoteExcerpt(it) },
                tone = TextTone.Secondary,
                modifier = StyleModifier.Empty
                    .fontSize("0.84rem")
                    .fontWeight(500)
                    .lineClamp(2),
            )

            row(
                id = "$cardId.footer",
                gap = Space.Xs,
                wrap = true,
                align = FlexAlign.Center,
                justify = FlexJustify.Between,
            ) {
                row(id = "$cardId.tags", gap = Space.Xs, wrap = true, align = FlexAlign.Center) {
                    for (index in 0 until 3) {
                        showWhen(
                            id = "$cardId.tag.$index.show",
                            condition = item.map { it.tags.size > index },
                            flat = true,
                        ) {
                            text(
                                id = "$cardId.tag.$index",
                                content = item.map { n -> "#${n.tags.getOrElse(index) { "" }}" },
                                tag = "span",
                                modifier = CARD_PILL_MOD,
                                dynamicModifier = item.map { n ->
                                    StyleModifier.Empty.customTone(MochiCustomTones.notePillTone(n.color))
                                },
                            )
                        }
                    }
                    showWhen(
                        id = "$cardId.tag.extra.show",
                        condition = item.map { it.tags.size > 3 },
                        flat = true,
                    ) {
                        text(
                            id = "$cardId.tag.extra",
                            content = item.map { n -> "+${n.tags.size - 3}" },
                            tag = "span",
                            modifier = CARD_PILL_MOD,
                            dynamicModifier = item.map { n ->
                                StyleModifier.Empty.customTone(MochiCustomTones.notePillTone(n.color))
                            },
                        )
                    }
                }
                row(id = "$cardId.meta", gap = Space.Xs, wrap = false, align = FlexAlign.Center) {
                    showWhen(
                        id = "$cardId.checklist.show",
                        condition = item.map { it.checklist.isNotEmpty() },
                        flat = true,
                    ) {
                        row(
                            id = "$cardId.checklist",
                            gap = Space.Xs,
                            wrap = false,
                            align = FlexAlign.Center,
                            modifier = CARD_PILL_MOD,
                            dynamicModifier = item.map { n ->
                                val complete = n.checklist.isNotEmpty() && n.checklist.all { it.done }
                                StyleModifier.Empty.customTone(
                                    if (complete) MochiCustomTones.notePillTone(dev.blok.notes.model.NoteColor.Mint)
                                    else MochiCustomTones.PAPER_CARD,
                                )
                            },
                        ) {
                            checkIcon(id = "$cardId.checklist.icon", size = Px(11))
                            text(
                                id = "$cardId.checklist.text",
                                content = item.map { n -> "${n.checklist.count { it.done }}/${n.checklist.size}" },
                                tag = "span",
                                modifier = StyleModifier.Empty.fontSize("0.7rem").fontWeight(800),
                            )
                        }
                    }
                    text(
                        id = "$cardId.time",
                        content = combine(item, store.clockNowMs) { n, now -> formatRelativeTime(n.updatedAtMs, now) },
                        tag = "span",
                        tone = TextTone.Secondary,
                        emphasis = TextEmphasis.Caption,
                        modifier = StyleModifier.Empty.fontSize("0.72rem").fontWeight(700),
                    )
                }
            }
        }
    }
}

// -----------------------------------------------------------------------------
// Empty state (`#notes-empty-state`)
// -----------------------------------------------------------------------------

private data class EmptyCopy(val title: String, val subtitle: String, val showCta: Boolean)

private fun TopologyScope.notesEmptyState(store: MochiStore, contract: MochiContract) {
    val copy: Signal<EmptyCopy> = combine(
        combine(store.activeView, store.activeNotebook) { v, nb -> v to nb },
        combine(store.hasSearchQuery, store.activeTag) { q, t -> q to t },
    ) { (view, notebook), (hasSearch, tag) ->
        when {
            view == NoteViewFilter.Trash && notebook == null && !hasSearch && tag == null -> EmptyCopy(
                title = "Trash is empty",
                subtitle = "Notes you move to Trash will wait here until you restore or delete them forever.",
                showCta = false,
            )
            hasSearch || tag != null -> EmptyCopy(
                title = "No matching notes",
                subtitle = "Try another search term or clear your active filters to see more notes.",
                showCta = true,
            )
            else -> EmptyCopy(
                title = "No notes here yet",
                subtitle = "Create a sweet pastel note or clear your filters to see your collection.",
                showCta = true,
            )
        }
    }

    showWhen(id = "notes-empty-state.show", condition = store.isNotesEmpty, flat = true) {
        column(
            id = "notes-empty-state",
            gap = Space.Sm,
            align = FlexAlign.Center,
            justify = FlexJustify.Center,
            padding = Space.Xl,
            modifier = StyleModifier.Empty
                .maxInlineSize("22rem")
                .marginInline("auto")
                .textAlign(TextAlign.Center),
        ) {
            notesEmptySvg(id = "notes-empty-state.art", inlineSize = Px(176), blockSize = Px(132))
            heading(
                id = "notes-empty-title",
                level = 3,
                text = copy.map { it.title },
                modifier = StyleModifier.Empty.fontSize("1.08rem").fontWeight(800),
            )
            text(
                id = "notes-empty-subtitle",
                content = copy.map { it.subtitle },
                tone = TextTone.Secondary,
                modifier = StyleModifier.Empty.fontSize("0.86rem").fontWeight(500),
            )
            showWhen(id = "empty-new-note-btn.show", condition = copy.map { it.showCta }, flat = true) {
                richButton(
                    id = "empty-new-note-btn",
                    handle = contract.createNote,
                    accessibleLabel = "Create first note".asSignal,
                    variant = ButtonVariant.Primary.asSignal,
                    modifier = StyleModifier.Empty
                        .customTone(MochiCustomTones.CTA_BERRY)
                        .radius(RadiusScale.Pill)
                        .fontWeight(800)
                        .shadow(ShadowToken.Md),
                ) {
                    plusIcon(id = "empty-new-note-btn.icon", size = Px(16))
                    text(id = "empty-new-note-btn.label", content = "New Note".asSignal, tag = "span")
                }
            }
        }
    }
}
