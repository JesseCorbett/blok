package dev.blok.notes.ui

import dev.blok.chronicle.Signal
import dev.blok.chronicle.asSignal
import dev.blok.chronicle.combine
import dev.blok.chronicle.constSignal
import dev.blok.chronicle.map
import dev.blok.components.tagChip
import dev.blok.contract.ActionHandle
import dev.blok.notes.model.MochiContract
import dev.blok.notes.model.MochiStore
import dev.blok.notes.model.NoteViewFilter
import dev.blok.notes.model.NotebookId
import dev.blok.notes.theme.MochiCustomTones
import dev.blok.notes.theme.MochiIcons.allNotesIcon
import dev.blok.notes.theme.MochiIcons.closeIcon
import dev.blok.notes.theme.MochiIcons.favoriteIcon
import dev.blok.notes.theme.MochiIcons.mochiMascotSvg
import dev.blok.notes.theme.MochiIcons.pinIcon
import dev.blok.notes.theme.MochiIcons.plusIcon
import dev.blok.notes.theme.MochiIcons.sparklesIcon
import dev.blok.notes.theme.MochiIcons.trashIcon
import dev.blok.notes.theme.MochiTheme
import dev.blok.primitives.ButtonVariant
import dev.blok.primitives.TextEmphasis
import dev.blok.primitives.TextTone
import dev.blok.primitives.button
import dev.blok.primitives.column
import dev.blok.primitives.heading
import dev.blok.primitives.iconButton
import dev.blok.primitives.keyed
import dev.blok.primitives.landmarkNav
import dev.blok.primitives.progressTrack
import dev.blok.primitives.richButton
import dev.blok.primitives.row
import dev.blok.primitives.scrollBox
import dev.blok.primitives.showWhen
import dev.blok.primitives.surface
import dev.blok.primitives.text
import dev.blok.style.Breakpoint
import dev.blok.style.CssDisplay
import dev.blok.style.CssPosition
import dev.blok.style.CssTextTransform
import dev.blok.style.FlexAlign
import dev.blok.style.FlexJustify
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

// -----------------------------------------------------------------------------
// Shared sidebar style tokens (mirrors `.sidebar*`, `.nav-item*`, `.daily-summary-card` in styles.css)
// -----------------------------------------------------------------------------

/** `.sidebar-heading`: 0.72rem uppercase, 0.08em tracking, heavy cocoa-secondary label. */
internal val SECTION_LABEL_MOD: StyleModifier = StyleModifier.Empty
    .fontSize("0.72rem")
    .fontWeight(800)
    .letterSpacing("0.08em")
    .textTransform(CssTextTransform.Uppercase)

/** `.nav-count`: compact rounded count pill. */
internal val COUNT_PILL_MOD: StyleModifier = StyleModifier.Empty
    .customTone(MochiCustomTones.PAPER_MUTED)
    .radius(RadiusScale.Pill)
    .padding(SpaceToken.Xs)
    .minInlineSize("1.6rem")
    .fontSize("0.72rem")
    .fontWeight(800)
    .textAlign(TextAlign.Center)
    .flexShrink(0)

/** Visually-hidden helper (screen-reader-only) built from public layout modifiers. */
internal val SR_ONLY_MOD: StyleModifier = StyleModifier.Empty
    .position(CssPosition.Absolute)
    .inlineSize("1px")
    .blockSize("1px")
    .overflowClip()

/** `.nav-item`: full-width, left-aligned, rounded pill row with icon + label + count. */
private val NAV_ITEM_MOD: StyleModifier = StyleModifier.Empty
    .inlineSize("100%")
    .minBlockSize("38px")
    .radius(RadiusScale.Lg)
    .fontSize("0.9rem")
    .fontWeight(700)

/** `.nav-item.is-active`: berry-blush active fill. */
private val NAV_ACTIVE_MOD: StyleModifier = StyleModifier.Empty
    .customTone(MochiCustomTones.NAV_ACTIVE)
    .fontWeight(800)

/** `.nav-item:hover`: soft paper hover fill. */
private val NAV_IDLE_MOD: StyleModifier = StyleModifier.Empty
    .onHover { customTone = MochiCustomTones.PAPER_MUTED }

/**
 * Left sidebar (`<aside id="sidebar">`): mascot brand lockup, gradient `+ New Note` CTA, Views and
 * Notebooks navigation with live counts, Tag filter chips with Clear, and the bottom-pinned Daily
 * Mochi Jar card.
 *
 * Desktop (`>= 900px`) docks it inline (`262px`, `236px` on tablets `<= 1180px`); below `900px` the
 * very same single-instance node becomes a fixed slide-over drawer toggled by
 * [MochiStore.isDrawerOpen], so every sidebar contract handle stays bound exactly once.
 */
internal fun TopologyScope.SidebarPanel(store: MochiStore, contract: MochiContract) {
    val sidebarBase = StyleModifier.Empty
        .blockSize("100dvh")
        .flexShrink(0)
        .overflowClip()
        .borderColor(MochiTheme.warmBorderOklch)
        .borderInlineEndWidth("1px")
        .atBreakpoint(Breakpoint.Md) { inlineSize = "236px" }
        .atBreakpoint(Breakpoint.Lg) { inlineSize = "262px" }

    val drawerModifier: Signal<StyleModifier> = store.isDrawerOpen.map { open ->
        StyleModifier.Empty.belowBreakpoint(Breakpoint.Md) {
            position = CssPosition.Fixed
            insetBlockStart = "0"
            insetBlockEnd = "0"
            insetInlineStart = "0"
            zIndex = 60
            inlineSize = "min(18.75rem, 86%)"
            shadow = ShadowToken.Lg
            display = if (open) CssDisplay.Block else CssDisplay.None
        }
    }

    surface(
        id = "sidebar",
        tag = "aside",
        ariaLabel = "Mochi Notes navigation".asSignal,
        customTone = constSignal(MochiCustomTones.SIDEBAR),
        padding = Space.None,
        radius = Radii.None,
        bordered = false,
        modifier = sidebarBase,
        dynamicModifier = drawerModifier,
    ) {
        column(
            id = "sidebar.inner",
            gap = Space.Md,
            padding = Space.Lg,
            modifier = StyleModifier.Empty.blockSize("100%").minBlockSize("0"),
        ) {
            sidebarBrandHeader(contract)

            richButton(
                id = "new-note-btn",
                handle = contract.createNote,
                accessibleLabel = "New Note".asSignal,
                variant = ButtonVariant.Primary.asSignal,
                modifier = StyleModifier.Empty
                    .customTone(MochiCustomTones.CTA_BERRY)
                    .inlineSize("100%")
                    .minBlockSize("44px")
                    .radius(RadiusScale.Pill)
                    .shadow(ShadowToken.Md)
                    .fontWeight(800)
                    .flexShrink(0)
                    .onHover { shadow = ShadowToken.Lg },
            ) {
                plusIcon(id = "new-note-btn.icon", size = Px(18))
                text(
                    id = "new-note-btn.label",
                    content = "New Note".asSignal,
                    tag = "span",
                    modifier = StyleModifier.Empty.fontWeight(800).fontSize("0.95rem"),
                )
            }

            scrollBox(
                id = "sidebar.scroll",
                modifier = StyleModifier.Empty.flex("1 1 auto"),
            ) {
                column(id = "sidebar.sections", gap = Space.Lg) {
                    sidebarViewsSection(store, contract)
                    sidebarNotebooksSection(store, contract)
                    sidebarTagsSection(store, contract)
                }
            }

            dailyMochiJarCard(store, contract)
        }
    }
}

private fun TopologyScope.sidebarBrandHeader(contract: MochiContract) {
    row(
        id = "sidebar.brand",
        gap = Space.Sm,
        wrap = false,
        align = FlexAlign.Center,
        tag = "header",
        modifier = StyleModifier.Empty.flexShrink(0),
    ) {
        mochiMascotSvg(id = "sidebar.brand.mascot", inlineSize = Px(44), blockSize = Px(44))
        column(
            id = "sidebar.brand.text",
            gap = Space.None,
            modifier = StyleModifier.Empty.flex("1 1 auto").minInlineSize("0"),
        ) {
            heading(
                id = "sidebar.brand.title",
                level = 1,
                text = "Mochi Notes".asSignal,
                modifier = StyleModifier.Empty
                    .fontSize("1.24rem")
                    .fontWeight(800)
                    .letterSpacing("-0.02em"),
            )
            text(
                id = "sidebar.brand.subtitle",
                content = "Sweet & cozy notes".asSignal,
                tone = TextTone.Secondary,
                emphasis = TextEmphasis.Caption,
                modifier = StyleModifier.Empty.fontSize("0.78rem").fontWeight(600),
            )
        }
        iconButton(
            id = "sidebar-close-btn",
            handle = contract.closeMobileDrawer,
            accessibleLabel = "Close menu".asSignal,
            compact = false,
            modifier = StyleModifier.Empty
                .radius(RadiusScale.Pill)
                .flexShrink(0)
                .atBreakpoint(Breakpoint.Md) { display = CssDisplay.None },
        ) {
            closeIcon(id = "sidebar-close-btn.icon", size = Px(18))
        }
    }
}

private fun TopologyScope.sidebarViewsSection(store: MochiStore, contract: MochiContract) {
    column(id = "sidebar.views", gap = Space.Xs, tag = "section") {
        heading(
            id = "views-heading",
            level = 2,
            text = "Views".asSignal,
            tone = TextTone.Secondary,
            modifier = SECTION_LABEL_MOD,
        )
        landmarkNav(id = "views-nav", ariaLabel = "Note views".asSignal) {
            column(id = "views-nav.items", gap = Space.Xs) {
                sidebarViewItem(store, contract, NoteViewFilter.All, store.allNotesCount) { id ->
                    allNotesIcon(id = id, size = Px(17))
                }
                sidebarViewItem(store, contract, NoteViewFilter.Pinned, store.pinnedCount) { id ->
                    pinIcon(id = id, size = Px(17))
                }
                sidebarViewItem(store, contract, NoteViewFilter.Favorites, store.favoritesCount) { id ->
                    favoriteIcon(id = id, size = Px(17))
                }
                sidebarViewItem(store, contract, NoteViewFilter.Trash, store.trashCount) { id ->
                    trashIcon(id = id, size = Px(17))
                }
            }
        }
    }
}

private fun TopologyScope.sidebarViewItem(
    store: MochiStore,
    contract: MochiContract,
    view: NoteViewFilter,
    count: Signal<Int>,
    icon: TopologyScope.(String) -> Unit,
) {
    val active: Signal<Boolean> = combine(store.activeView, store.activeNotebook) { v, nb ->
        v == view && (nb == null || view == NoteViewFilter.Trash)
    }
    sidebarNavButton(
        id = "nav-view-${view.slug}",
        handle = contract.selectViewHandle(view),
        label = view.label,
        count = count,
        active = active,
    ) {
        icon("nav-view-${view.slug}.icon")
    }
}

private fun TopologyScope.sidebarNotebooksSection(store: MochiStore, contract: MochiContract) {
    column(id = "sidebar.notebooks", gap = Space.Xs, tag = "section") {
        heading(
            id = "notebooks-heading",
            level = 2,
            text = "Notebooks".asSignal,
            tone = TextTone.Secondary,
            modifier = SECTION_LABEL_MOD,
        )
        landmarkNav(id = "notebooks-nav", ariaLabel = "Notebooks".asSignal) {
            column(id = "notebooks-nav.items", gap = Space.Xs) {
                for (notebook in NotebookId.entries) {
                    val active: Signal<Boolean> = combine(store.activeView, store.activeNotebook) { v, nb ->
                        nb == notebook && v != NoteViewFilter.Trash
                    }
                    sidebarNavButton(
                        id = "nav-notebook-${notebook.slug}",
                        handle = contract.selectNotebookHandle(notebook),
                        label = notebook.label,
                        count = store.notebookCountSignal(notebook),
                        active = active,
                    ) {
                        notebookDot(id = "nav-notebook-${notebook.slug}.dot", notebook = notebook, size = "10px")
                    }
                }
            }
        }
    }
}

/** 8–10px solid notebook color dot (`.notebook-dot[data-notebook]`). */
internal fun TopologyScope.notebookDot(id: String, notebook: NotebookId, size: String = "8px") {
    surface(
        id = id,
        tag = "span",
        padding = Space.None,
        radius = Radii.Pill,
        bordered = false,
        modifier = StyleModifier.Empty
            .customBg(MochiTheme.paletteFor(notebook).accentOklch)
            .inlineSize(size)
            .blockSize(size)
            .flexShrink(0)
            .display(CssDisplay.InlineFlex),
    ) {}
}

private fun <I : Any> TopologyScope.sidebarNavButton(
    id: String,
    handle: ActionHandle<I>,
    label: String,
    count: Signal<Int>,
    active: Signal<Boolean>,
    leading: TopologyScope.() -> Unit,
) {
    richButton(
        id = id,
        handle = handle,
        accessibleLabel = label.asSignal,
        variant = ButtonVariant.Ghost.asSignal,
        pressed = active,
        modifier = NAV_ITEM_MOD,
        dynamicModifier = active.map { isActive -> if (isActive) NAV_ACTIVE_MOD else NAV_IDLE_MOD },
    ) {
        leading()
        text(
            id = "$id.label",
            content = label.asSignal,
            tag = "span",
            modifier = StyleModifier.Empty
                .flex("1 1 auto")
                .textAlign(TextAlign.Start)
                .fontWeight(700),
        )
        text(
            id = "$id.count",
            content = count.map { it.toString() },
            tag = "span",
            emphasis = TextEmphasis.Caption,
            modifier = COUNT_PILL_MOD,
        )
    }
}

private fun TopologyScope.sidebarTagsSection(store: MochiStore, contract: MochiContract) {
    column(id = "sidebar.tags", gap = Space.Sm, tag = "section") {
        row(
            id = "sidebar.tags.header",
            gap = Space.Sm,
            wrap = false,
            justify = FlexJustify.Between,
            align = FlexAlign.Center,
        ) {
            heading(
                id = "tags-heading",
                level = 2,
                text = "Tags".asSignal,
                tone = TextTone.Secondary,
                modifier = SECTION_LABEL_MOD,
            )
            showWhen(id = "clear-tag-filter-btn.show", condition = store.hasActiveTagFilter, flat = true) {
                button(
                    id = "clear-tag-filter-btn",
                    handle = contract.clearTagFilter,
                    label = "Clear".asSignal,
                    variant = ButtonVariant.Ghost.asSignal,
                    compact = true,
                    modifier = StyleModifier.Empty
                        .customFg(MochiTheme.berryAccentOklch)
                        .fontSize("0.78rem")
                        .fontWeight(800)
                        .radius(RadiusScale.Pill),
                )
            }
        }
        keyed(
            id = "sidebar-tags-list",
            handle = contract.sidebarTagsList,
            layout = LayoutKind.Row,
            suppressEmptyText = true,
            modifier = StyleModifier.Empty.base { padding = SpaceToken.None }.gap(SpaceToken.Xs),
        ) { key, item, itemContract ->
            val selected: Signal<Boolean> = store.activeTag.map { it == key }
            tagChip(
                id = "sidebar-tag.$key",
                label = item.map { "#${it.tag}" },
                count = item.map { it.count.toString() },
                customTone = selected.map { isSel ->
                    if (isSel) MochiCustomTones.NAV_ACTIVE else MochiTheme.tagPaletteFor(key).customToneKey
                },
                selected = selected,
                onClick = itemContract.toggleFilter,
                modifier = StyleModifier.Empty.fontSize("0.78rem").fontWeight(700),
            )
        }
        showWhen(
            id = "sidebar-tags-empty.show",
            condition = store.hasSidebarTags.map { !it },
            flat = true,
        ) {
            text(
                id = "sidebar-tags-empty",
                content = "Add #tags to notes to filter them here.".asSignal,
                tone = TextTone.Secondary,
                emphasis = TextEmphasis.Caption,
            )
        }
    }
}

private fun TopologyScope.dailyMochiJarCard(store: MochiStore, contract: MochiContract) {
    surface(
        id = "daily-summary-card",
        tag = "section",
        ariaLabel = "Daily notes and tasks summary".asSignal,
        customTone = constSignal(MochiCustomTones.JAR_CARD),
        padding = Space.Md,
        radius = Radii.Lg,
        modifier = StyleModifier.Empty.flexShrink(0).shadow(ShadowToken.Sm).position(CssPosition.Relative),
    ) {
        column(id = "daily-summary-card.body", gap = Space.Sm) {
            row(id = "daily-summary-card.header", gap = Space.Sm, wrap = false, align = FlexAlign.Center) {
                surface(
                    id = "daily-summary-card.badge",
                    tag = "span",
                    customTone = constSignal(MochiCustomTones.NAV_ACTIVE),
                    padding = Space.Xs,
                    radius = Radii.Pill,
                    bordered = false,
                    modifier = StyleModifier.Empty.display(CssDisplay.InlineFlex).flexShrink(0),
                ) {
                    sparklesIcon(id = "daily-summary-card.badge.icon", size = Px(15))
                }
                text(
                    id = "daily-summary-card.title",
                    content = "Daily Mochi Jar".asSignal,
                    tag = "span",
                    emphasis = TextEmphasis.Label,
                    modifier = StyleModifier.Empty.fontWeight(800).fontSize("0.86rem"),
                )
            }
            row(id = "daily-summary-card.stats", gap = Space.Lg, wrap = false) {
                jarStat(
                    id = "stat-notes-count",
                    value = store.dailyJarSummary.map { it.activeNotesCount.toString() },
                    label = "Active notes",
                )
                jarStat(
                    id = "stat-tasks-done",
                    value = store.dailyJarSummary.map { "${it.completedTasks}/${it.totalTasks}" },
                    label = "Tasks done",
                )
            }
            progressTrack(
                id = "stat-tasks-bar",
                value = store.dailyJarSummary.map { it.progressPct.toDouble() },
                accessibleLabel = "Checklist tasks completed today".asSignal,
                customTone = constSignal(MochiCustomTones.NAV_ACTIVE),
                height = "0.5rem",
            )
            text(
                id = "stat-summary-caption",
                content = store.dailyJarSummary.map { it.caption },
                tone = TextTone.Secondary,
                emphasis = TextEmphasis.Caption,
                modifier = StyleModifier.Empty.fontSize("0.76rem").fontWeight(600),
            )
            // Machine/screen-reader summary bound to the contract readout (bijective accounting).
            text(
                id = "daily-summary-card.readout",
                handle = contract.dailyJarReadout,
                tag = "span",
                modifier = SR_ONLY_MOD,
            )
        }
    }
}

private fun TopologyScope.jarStat(id: String, value: Signal<String>, label: String) {
    column(id = "$id.wrap", gap = Space.None) {
        text(
            id = id,
            content = value,
            tag = "strong",
            modifier = StyleModifier.Empty.fontSize("1.12rem").fontWeight(800),
        )
        text(
            id = "$id.label",
            content = label.asSignal,
            tag = "span",
            tone = TextTone.Secondary,
            emphasis = TextEmphasis.Caption,
            modifier = StyleModifier.Empty.fontSize("0.7rem").fontWeight(700),
        )
    }
}
