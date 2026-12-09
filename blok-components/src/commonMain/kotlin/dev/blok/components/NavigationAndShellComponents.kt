package dev.blok.components

import dev.blok.chronicle.Signal
import dev.blok.chronicle.constSignal
import dev.blok.chronicle.map
import dev.blok.contract.ActionHandle
import dev.blok.contract.Bound
import dev.blok.contract.ChoiceHandle
import dev.blok.contract.NavigationHandle
import dev.blok.contract.OverlayHandle
import dev.blok.primitives.ButtonVariant
import dev.blok.primitives.LinkVariant
import dev.blok.primitives.TextEmphasis
import dev.blok.primitives.TextTone
import dev.blok.primitives.aside
import dev.blok.primitives.button
import dev.blok.primitives.choiceGroup
import dev.blok.primitives.column
import dev.blok.primitives.containerBox
import dev.blok.primitives.dialog
import dev.blok.primitives.divider
import dev.blok.primitives.grid
import dev.blok.primitives.heading
import dev.blok.primitives.landmarkNav
import dev.blok.primitives.link
import dev.blok.primitives.list
import dev.blok.primitives.mainShell
import dev.blok.primitives.row
import dev.blok.primitives.showWhen
import dev.blok.primitives.surface
import dev.blok.primitives.text
import dev.blok.primitives.visuallyHidden
import dev.blok.style.Auto
import dev.blok.style.Fixed
import dev.blok.style.FlexAlign
import dev.blok.style.FlexDirection
import dev.blok.style.FlexJustify
import dev.blok.style.Fr
import dev.blok.style.LengthToken
import dev.blok.style.MinMax
import dev.blok.style.Radii
import dev.blok.style.Rem
import dev.blok.style.RepeatAutoFit
import dev.blok.style.Space
import dev.blok.style.StyleModifier
import dev.blok.style.SurfaceTone
import dev.blok.topology.TopologyScope

/**
 * Outer page layout archetypes supported by [appShell], covering the three standard web
 * application shells without hand-rolling page grids on every screen.
 */
enum class AppShellLayout {
    /** Top navigation bar paired with a centered max-width main content container. */
    TopNav,

    /** Collapsible sidebar navigation paired with a fluid main content area. */
    CollapsibleSidebar,

    /** Responsive side-by-side master list and detail inspector panes that stack on narrow containers. */
    SplitMasterDetail,
}

/**
 * Navigation link descriptor rendered inside [topNavBar] or [sideNav], pairing a stable node ID
 * suffix with a Handle-First [NavigationHandle] and reactive label signal.
 *
 * @param I Intent type dispatched when the navigation link triggers SPA navigation.
 * @property id Non-blank identifier suffix appended to the parent navigation component's node ID.
 * @property handle Contract [NavigationHandle] providing reactive `href`, `isCurrent`, and `onNavigate`.
 * @property label Reactive link text signal.
 * @throws IllegalArgumentException if [id] is blank.
 */
data class NavLinkItem<I : Any>(
    val id: String,
    val handle: NavigationHandle<I>,
    val label: Signal<String>,
) {
    init {
        require(id.isNotBlank()) { "NavLinkItem id must not be blank" }
    }

    /**
     * Convenience constructor accepting a static non-blank [label].
     *
     * @param id Non-blank identifier suffix appended to the parent navigation component's node ID.
     * @param handle Contract [NavigationHandle] bound to this navigation link.
     * @param label Static non-blank link text.
     * @throws IllegalArgumentException if [id] or [label] is blank.
     */
    constructor(
        id: String,
        handle: NavigationHandle<I>,
        label: String,
    ) : this(id = id, handle = handle, label = constSignal(label)) {
        require(label.isNotBlank()) { "NavLinkItem '$id' label must not be blank" }
    }
}

/**
 * Single hierarchy entry rendered inside [breadcrumbs].
 *
 * Ancestor entries supply a [handle] rendered as a semantic `<a href>` [link], while the trailing
 * current page entry may either provide a [NavigationHandle] with `isCurrent = true` (emitting
 * `aria-current="page"`) or omit [handle] to render as non-interactive current-page text.
 *
 * @param I Intent type dispatched by optional [NavigationHandle] entries.
 * @property id Non-blank identifier suffix appended to the breadcrumb node ID.
 * @property label Reactive breadcrumb item label signal.
 * @property handle Optional contract [NavigationHandle] for navigable breadcrumb entries.
 * @throws IllegalArgumentException if [id] is blank.
 */
data class BreadcrumbItem<I : Any>(
    val id: String,
    val label: Signal<String>,
    val handle: NavigationHandle<I>? = null,
) {
    init {
        require(id.isNotBlank()) { "BreadcrumbItem id must not be blank" }
    }

    /**
     * Convenience constructor accepting a static non-blank [label].
     *
     * @param id Non-blank identifier suffix appended to the breadcrumb node ID.
     * @param label Static non-blank breadcrumb text.
     * @param handle Optional contract [NavigationHandle] for navigable breadcrumb entries.
     * @throws IllegalArgumentException if [id] or [label] is blank.
     */
    constructor(
        id: String,
        label: String,
        handle: NavigationHandle<I>? = null,
    ) : this(id = id, label = constSignal(label), handle = handle) {
        require(label.isNotBlank()) { "BreadcrumbItem '$id' label must not be blank" }
    }
}

/**
 * Zero-privilege responsive application shell composing `:blok-primitives` [mainShell],
 * [containerBox], [grid], [column], [aside], [surface], and [showWhen].
 *
 * Guarantees genuine HTML5 `<header>`, `<main>`, `<aside>`, and `<footer>` landmarks with
 * container-query boundaries (`container-type: inline-size`), `100dvh` minimum block size
 * (zero raw `vh`), and single-`<main>` compliance under `SemanticAuditor`.
 *
 * @param id Stable node identifier prefix.
 * @param layout Structural shell archetype ([AppShellLayout.TopNav], [AppShellLayout.CollapsibleSidebar],
 *   or [AppShellLayout.SplitMasterDetail]).
 * @param header Optional builder populating the top `<header>` landmark (e.g. [topNavBar]).
 * @param sidebar Optional builder populating the sidebar `<aside>` landmark (e.g. [sideNav]).
 * @param sidebarLabel Non-blank accessible `aria-label` for the sidebar `<aside>` landmark.
 * @param sidebarOpen Reactive visibility signal controlling whether [sidebar] is expanded in
 *   collapsible layouts (defaults to always open).
 * @param detail Optional builder populating the detail inspector `<aside>` pane.
 * @param detailLabel Non-blank accessible `aria-label` for the detail `<aside>` landmark.
 * @param footer Optional builder populating the bottom `<footer>` landmark.
 * @param maxContentInlineSize Maximum inline width applied to centered [AppShellLayout.TopNav] content.
 * @param sidebarWidth Maximum inline width of the sidebar container box.
 * @param detailMinTrack Minimum column track width before [AppShellLayout.SplitMasterDetail] stacks vertically.
 * @param containerName Non-blank CSS `container-name` applied to the shell's outer [containerBox].
 * @param modifier Token-governed [StyleModifier] overrides applied to [mainShell].
 * @param main Primary content builder rendered inside the `<main>` landmark.
 * @throws IllegalArgumentException if [sidebarLabel], [detailLabel], or [containerName] is blank.
 */
fun TopologyScope.appShell(
    id: String,
    layout: AppShellLayout = AppShellLayout.TopNav,
    header: (TopologyScope.() -> Unit)? = null,
    sidebar: (TopologyScope.() -> Unit)? = null,
    sidebarLabel: String = "Sidebar",
    sidebarOpen: Signal<Boolean> = constSignal(true),
    detail: (TopologyScope.() -> Unit)? = null,
    detailLabel: String = "Details",
    footer: (TopologyScope.() -> Unit)? = null,
    maxContentInlineSize: LengthToken = Rem(76.0),
    sidebarWidth: LengthToken = Rem(16.0),
    detailMinTrack: LengthToken = Rem(20.0),
    containerName: String = "blok-app-shell",
    modifier: StyleModifier = StyleModifier.Empty,
    main: TopologyScope.() -> Unit,
) {
    require(sidebarLabel.isNotBlank()) { "appShell '$id' sidebarLabel must not be blank" }
    require(detailLabel.isNotBlank()) { "appShell '$id' detailLabel must not be blank" }
    require(containerName.isNotBlank()) { "appShell '$id' containerName must not be blank" }

    mainShell(
        id = id,
        header = header,
        footer = footer,
        modifier = modifier,
    ) {
        when (layout) {
            AppShellLayout.TopNav -> {
                containerBox(
                    id = "$id.container",
                    containerName = containerName,
                    maxInlineSize = maxContentInlineSize,
                    center = true,
                    padding = Space.Md,
                ) {
                    if (detail != null) {
                        grid(
                            id = "$id.body",
                            columns = RepeatAutoFit(detailMinTrack),
                            gap = Space.Lg,
                            align = FlexAlign.Start,
                        ) {
                            column(id = "$id.content", gap = Space.Lg, content = main)
                            aside(
                                id = "$id.detail",
                                ariaLabel = detailLabel,
                                tone = SurfaceTone.Surface1,
                                content = detail,
                            )
                        }
                    } else {
                        column(id = "$id.content", gap = Space.Lg, content = main)
                    }
                }
            }

            AppShellLayout.CollapsibleSidebar -> {
                containerBox(
                    id = "$id.container",
                    containerName = containerName,
                    padding = Space.Md,
                ) {
                    val hasSidebar = sidebar != null
                    if (hasSidebar) {
                        val bodyColumns = sidebarOpen.map(label = "$id.body.cols") { open ->
                            if (open) {
                                listOf(Fixed(sidebarWidth), MinMax(Space.None, Fr(1.0)))
                            } else {
                                listOf(MinMax(Space.None, Fr(1.0)))
                            }
                        }
                        grid(
                            id = "$id.body",
                            columns = bodyColumns,
                            gap = Space.Lg,
                            align = FlexAlign.Start,
                        ) {
                            showWhen(
                                id = "$id.sidebar.visible",
                                condition = sidebarOpen,
                                keepAlive = true,
                            ) {
                                aside(
                                    id = "$id.sidebar",
                                    ariaLabel = sidebarLabel,
                                    tone = SurfaceTone.Surface1,
                                    content = sidebar,
                                )
                            }
                            if (detail != null) {
                                grid(
                                    id = "$id.workspace",
                                    columns = RepeatAutoFit(detailMinTrack),
                                    gap = Space.Lg,
                                    align = FlexAlign.Start,
                                ) {
                                    column(id = "$id.content", gap = Space.Lg, content = main)
                                    aside(
                                        id = "$id.detail",
                                        ariaLabel = detailLabel,
                                        tone = SurfaceTone.Surface1,
                                        content = detail,
                                    )
                                }
                            } else {
                                column(id = "$id.content", gap = Space.Lg, content = main)
                            }
                        }
                    } else if (detail != null) {
                        grid(
                            id = "$id.body",
                            columns = RepeatAutoFit(detailMinTrack),
                            gap = Space.Lg,
                            align = FlexAlign.Start,
                        ) {
                            column(id = "$id.content", gap = Space.Lg, content = main)
                            aside(
                                id = "$id.detail",
                                ariaLabel = detailLabel,
                                tone = SurfaceTone.Surface1,
                                content = detail,
                            )
                        }
                    } else {
                        column(id = "$id.content", gap = Space.Lg, content = main)
                    }
                }
            }

            AppShellLayout.SplitMasterDetail -> {
                containerBox(
                    id = "$id.container",
                    containerName = containerName,
                    padding = Space.Md,
                ) {
                    val renderSplitPanes: TopologyScope.() -> Unit = {
                        if (detail != null) {
                            grid(
                                id = "$id.split",
                                columns = RepeatAutoFit(detailMinTrack),
                                gap = Space.Lg,
                                align = FlexAlign.Start,
                            ) {
                                surface(
                                    id = "$id.master",
                                    tone = SurfaceTone.Surface1,
                                    padding = Space.Md,
                                    radius = Radii.Md,
                                    bordered = true,
                                    tag = "div",
                                ) {
                                    column(id = "$id.content", gap = Space.Md, content = main)
                                }
                                aside(
                                    id = "$id.detail",
                                    ariaLabel = detailLabel,
                                    tone = SurfaceTone.Surface1,
                                    content = detail,
                                )
                            }
                        } else {
                            surface(
                                id = "$id.master",
                                tone = SurfaceTone.Surface1,
                                padding = Space.Md,
                                radius = Radii.Md,
                                bordered = true,
                                tag = "div",
                            ) {
                                column(id = "$id.content", gap = Space.Md, content = main)
                            }
                        }
                    }

                    if (sidebar != null) {
                        val bodyColumns = sidebarOpen.map(label = "$id.body.cols") { open ->
                            if (open) {
                                listOf(Fixed(sidebarWidth), MinMax(Space.None, Fr(1.0)))
                            } else {
                                listOf(MinMax(Space.None, Fr(1.0)))
                            }
                        }
                        grid(
                            id = "$id.body",
                            columns = bodyColumns,
                            gap = Space.Lg,
                            align = FlexAlign.Start,
                        ) {
                            showWhen(
                                id = "$id.sidebar.visible",
                                condition = sidebarOpen,
                                keepAlive = true,
                            ) {
                                aside(
                                    id = "$id.sidebar",
                                    ariaLabel = sidebarLabel,
                                    tone = SurfaceTone.Surface1,
                                    content = sidebar,
                                )
                            }
                            renderSplitPanes()
                        }
                    } else {
                        renderSplitPanes()
                    }
                }
            }
        }
    }
}

/**
 * Horizontal top navigation bar composed from `:blok-primitives` [surface], [row], [landmarkNav],
 * and Handle-First [link] controls, with optional [brand] slot, end-aligned [actions] slot, and
 * optional responsive mobile drawer backed by [dialog] + [OverlayHandle].
 *
 * Designed to sit cleanly inside [appShell]'s `header` slot or standalone at the top of a page.
 * Each `<nav>` carries a distinct [ariaLabel] so documents with multiple navigation landmarks
 * satisfy `a11y.nav-distinct-labels` in `SemanticAuditor`.
 *
 * @param I Intent type dispatched by bound navigation and optional drawer handles.
 * @param id Stable node identifier.
 * @param items Non-empty ordered list of [NavLinkItem] links rendered inside `<nav>`.
 * @param ariaLabel Non-blank accessible `aria-label` for the `<nav>` landmark (defaults to `"Primary navigation"`).
 * @param brand Optional brand logo/title slot rendered at the inline start of the bar.
 * @param actions Optional utility actions slot rendered at the inline end of the bar.
 * @param mobileDrawer Optional [OverlayHandle] binding a responsive mobile navigation `<dialog>`.
 * @param mobileDrawerTrigger Optional [ActionHandle] bound to a menu button that opens [mobileDrawer].
 * @param mobileDrawerTriggerLabel Non-blank label for [mobileDrawerTrigger].
 * @param mobileDrawerTitle Non-blank accessible title for the mobile drawer `<dialog>`.
 * @param mobileDrawerContent Optional content builder rendered inside [mobileDrawer].
 * @param tone Semantic [SurfaceTone] applied to the bar surface.
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer surface.
 * @throws IllegalArgumentException if [items] is empty, [ariaLabel] is blank, or drawer labels are blank.
 */
fun <I : Any> TopologyScope.topNavBar(
    id: String,
    items: List<NavLinkItem<I>>,
    ariaLabel: String = "Primary navigation",
    brand: (TopologyScope.() -> Unit)? = null,
    actions: (TopologyScope.() -> Unit)? = null,
    mobileDrawer: OverlayHandle<I>? = null,
    mobileDrawerTrigger: ActionHandle<I>? = null,
    mobileDrawerTriggerLabel: String = "Open navigation menu",
    mobileDrawerTitle: String = ariaLabel,
    mobileDrawerContent: (TopologyScope.() -> Unit)? = null,
    tone: SurfaceTone = SurfaceTone.Surface1,
    modifier: StyleModifier = StyleModifier.Empty,
) {
    require(items.isNotEmpty()) { "topNavBar '$id' requires at least one NavLinkItem" }
    require(ariaLabel.isNotBlank()) { "topNavBar '$id' ariaLabel must not be blank" }
    if (mobileDrawerTrigger != null) {
        require(mobileDrawerTriggerLabel.isNotBlank()) {
            "topNavBar '$id' mobileDrawerTriggerLabel must not be blank"
        }
    }
    if (mobileDrawer != null) {
        require(mobileDrawerTitle.isNotBlank()) {
            "topNavBar '$id' mobileDrawerTitle must not be blank"
        }
    }

    surface(
        id = id,
        tone = tone,
        padding = Space.Sm,
        radius = Radii.None,
        bordered = true,
        tag = "div",
        modifier = modifier,
    ) {
        row(
            id = "$id.bar",
            gap = Space.Md,
            align = FlexAlign.Center,
            justify = FlexJustify.Between,
            wrap = true,
        ) {
            row(
                id = "$id.start",
                gap = Space.Md,
                align = FlexAlign.Center,
                wrap = true,
            ) {
                if (mobileDrawerTrigger != null) {
                    button(
                        id = "$id.drawer.trigger",
                        handle = mobileDrawerTrigger,
                        label = mobileDrawerTriggerLabel,
                        variant = ButtonVariant.Ghost,
                    )
                }
                if (brand != null) {
                    row(
                        id = "$id.brand",
                        gap = Space.Xs,
                        align = FlexAlign.Center,
                        wrap = false,
                        content = brand,
                    )
                }
                landmarkNav(id = "$id.nav", ariaLabel = ariaLabel) {
                    row(
                        id = "$id.links",
                        gap = Space.Xs,
                        align = FlexAlign.Center,
                        wrap = true,
                    ) {
                        for (item in items) {
                            link(
                                id = "$id.link.${item.id}",
                                handle = item.handle,
                                label = item.label,
                                variant = LinkVariant.Nav,
                            )
                        }
                    }
                }
            }
            if (actions != null) {
                row(
                    id = "$id.actions",
                    gap = Space.Sm,
                    align = FlexAlign.Center,
                    wrap = true,
                    content = actions,
                )
            }
        }
        if (mobileDrawer != null) {
            renderNavDrawer(
                id = "$id.drawer",
                handle = mobileDrawer,
                title = mobileDrawerTitle,
                content = mobileDrawerContent,
            )
        }
    }
}

/**
 * Horizontal top navigation bar bound to a [ChoiceHandle] (e.g. a typed route enum selector)
 * via `:blok-primitives` [choiceGroup], with optional [brand], [actions], and mobile drawer.
 *
 * @param T Domain route/section value type selected by [routeChoice].
 * @param I Intent type dispatched by [routeChoice] and optional drawer handles.
 * @param id Stable node identifier.
 * @param routeChoice Contract [ChoiceHandle] governing the active navigation destination.
 * @param routeLabel Non-blank `<legend>` label for the navigation choice group.
 * @param ariaLabel Non-blank accessible `aria-label` for the `<nav>` landmark (defaults to `"Primary navigation"`).
 * @param brand Optional brand logo/title slot rendered at the inline start of the bar.
 * @param actions Optional utility actions slot rendered at the inline end of the bar.
 * @param mobileDrawer Optional [OverlayHandle] binding a responsive mobile navigation `<dialog>`.
 * @param mobileDrawerTrigger Optional [ActionHandle] bound to a menu button that opens [mobileDrawer].
 * @param mobileDrawerTriggerLabel Non-blank label for [mobileDrawerTrigger].
 * @param mobileDrawerTitle Non-blank accessible title for the mobile drawer `<dialog>`.
 * @param mobileDrawerContent Optional content builder rendered inside [mobileDrawer].
 * @param tone Semantic [SurfaceTone] applied to the bar surface.
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer surface.
 * @return [Bound] receipt confirming [routeChoice] was bound to the topology.
 * @throws IllegalArgumentException if [routeLabel], [ariaLabel], or drawer labels are blank.
 */
fun <T, I : Any> TopologyScope.topNavBar(
    id: String,
    routeChoice: ChoiceHandle<T, I>,
    routeLabel: String = "Navigation",
    ariaLabel: String = "Primary navigation",
    brand: (TopologyScope.() -> Unit)? = null,
    actions: (TopologyScope.() -> Unit)? = null,
    mobileDrawer: OverlayHandle<I>? = null,
    mobileDrawerTrigger: ActionHandle<I>? = null,
    mobileDrawerTriggerLabel: String = "Open navigation menu",
    mobileDrawerTitle: String = ariaLabel,
    mobileDrawerContent: (TopologyScope.() -> Unit)? = null,
    tone: SurfaceTone = SurfaceTone.Surface1,
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<ChoiceHandle<T, I>> {
    require(routeLabel.isNotBlank()) { "topNavBar '$id' routeLabel must not be blank" }
    require(ariaLabel.isNotBlank()) { "topNavBar '$id' ariaLabel must not be blank" }
    if (mobileDrawerTrigger != null) {
        require(mobileDrawerTriggerLabel.isNotBlank()) {
            "topNavBar '$id' mobileDrawerTriggerLabel must not be blank"
        }
    }
    if (mobileDrawer != null) {
        require(mobileDrawerTitle.isNotBlank()) {
            "topNavBar '$id' mobileDrawerTitle must not be blank"
        }
    }

    var receipt: Bound<ChoiceHandle<T, I>>? = null
    surface(
        id = id,
        tone = tone,
        padding = Space.Sm,
        radius = Radii.None,
        bordered = true,
        tag = "div",
        modifier = modifier,
    ) {
        row(
            id = "$id.bar",
            gap = Space.Md,
            align = FlexAlign.Center,
            justify = FlexJustify.Between,
            wrap = true,
        ) {
            row(
                id = "$id.start",
                gap = Space.Md,
                align = FlexAlign.Center,
                wrap = true,
            ) {
                if (mobileDrawerTrigger != null) {
                    button(
                        id = "$id.drawer.trigger",
                        handle = mobileDrawerTrigger,
                        label = mobileDrawerTriggerLabel,
                        variant = ButtonVariant.Ghost,
                    )
                }
                if (brand != null) {
                    row(
                        id = "$id.brand",
                        gap = Space.Xs,
                        align = FlexAlign.Center,
                        wrap = false,
                        content = brand,
                    )
                }
                landmarkNav(id = "$id.nav", ariaLabel = ariaLabel) {
                    receipt = choiceGroup(
                        id = "$id.choices",
                        handle = routeChoice,
                        label = routeLabel,
                        layout = FlexDirection.Row,
                    )
                }
            }
            if (actions != null) {
                row(
                    id = "$id.actions",
                    gap = Space.Sm,
                    align = FlexAlign.Center,
                    wrap = true,
                    content = actions,
                )
            }
        }
        if (mobileDrawer != null) {
            renderNavDrawer(
                id = "$id.drawer",
                handle = mobileDrawer,
                title = mobileDrawerTitle,
                content = mobileDrawerContent,
            )
        }
    }

    return checkNotNull(receipt) { "topNavBar '$id' failed to bind routeChoice" }
}

/**
 * Vertical sidebar navigation panel composed from `:blok-primitives` [surface], [column],
 * [landmarkNav], and Handle-First [link] controls, with optional [brand] header, bottom [actions]
 * slot, and optional responsive mobile drawer backed by [dialog] + [OverlayHandle].
 *
 * Defaults [ariaLabel] to `"Sidebar navigation"` so it remains distinct from [topNavBar]
 * (`"Primary navigation"`) and [breadcrumbs] (`"Breadcrumb"`) under `a11y.nav-distinct-labels`.
 *
 * @param I Intent type dispatched by bound navigation and optional drawer handles.
 * @param id Stable node identifier.
 * @param items Non-empty ordered list of [NavLinkItem] links rendered vertically inside `<nav>`.
 * @param ariaLabel Non-blank accessible `aria-label` for the `<nav>` landmark (defaults to `"Sidebar navigation"`).
 * @param brand Optional brand/workspace header rendered at the top of the sidebar.
 * @param actions Optional footer actions rendered below the navigation links.
 * @param mobileDrawer Optional [OverlayHandle] binding a responsive mobile sidebar `<dialog>`.
 * @param mobileDrawerTrigger Optional [ActionHandle] bound to a trigger button that opens [mobileDrawer].
 * @param mobileDrawerTriggerLabel Non-blank label for [mobileDrawerTrigger].
 * @param mobileDrawerTitle Non-blank accessible title for the mobile drawer `<dialog>`.
 * @param mobileDrawerContent Optional content builder rendered inside [mobileDrawer].
 * @param tone Semantic [SurfaceTone] applied to the sidebar panel surface.
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer surface.
 * @throws IllegalArgumentException if [items] is empty, [ariaLabel] is blank, or drawer labels are blank.
 */
fun <I : Any> TopologyScope.sideNav(
    id: String,
    items: List<NavLinkItem<I>>,
    ariaLabel: String = "Sidebar navigation",
    brand: (TopologyScope.() -> Unit)? = null,
    actions: (TopologyScope.() -> Unit)? = null,
    mobileDrawer: OverlayHandle<I>? = null,
    mobileDrawerTrigger: ActionHandle<I>? = null,
    mobileDrawerTriggerLabel: String = "Open sidebar menu",
    mobileDrawerTitle: String = ariaLabel,
    mobileDrawerContent: (TopologyScope.() -> Unit)? = null,
    tone: SurfaceTone = SurfaceTone.Surface1,
    modifier: StyleModifier = StyleModifier.Empty,
) {
    require(items.isNotEmpty()) { "sideNav '$id' requires at least one NavLinkItem" }
    require(ariaLabel.isNotBlank()) { "sideNav '$id' ariaLabel must not be blank" }
    if (mobileDrawerTrigger != null) {
        require(mobileDrawerTriggerLabel.isNotBlank()) {
            "sideNav '$id' mobileDrawerTriggerLabel must not be blank"
        }
    }
    if (mobileDrawer != null) {
        require(mobileDrawerTitle.isNotBlank()) {
            "sideNav '$id' mobileDrawerTitle must not be blank"
        }
    }

    surface(
        id = id,
        tone = tone,
        padding = Space.Md,
        radius = Radii.Md,
        bordered = true,
        tag = "div",
        modifier = modifier,
    ) {
        column(id = "$id.stack", gap = Space.Md) {
            if (brand != null || mobileDrawerTrigger != null) {
                row(
                    id = "$id.header",
                    gap = Space.Sm,
                    align = FlexAlign.Center,
                    justify = FlexJustify.Between,
                    wrap = true,
                ) {
                    if (brand != null) {
                        row(
                            id = "$id.brand",
                            gap = Space.Xs,
                            align = FlexAlign.Center,
                            wrap = false,
                            content = brand,
                        )
                    }
                    if (mobileDrawerTrigger != null) {
                        button(
                            id = "$id.drawer.trigger",
                            handle = mobileDrawerTrigger,
                            label = mobileDrawerTriggerLabel,
                            variant = ButtonVariant.Ghost,
                        )
                    }
                }
                divider(id = "$id.brand.divider")
            }
            landmarkNav(id = "$id.nav", ariaLabel = ariaLabel) {
                column(id = "$id.links", gap = Space.Xs) {
                    for (item in items) {
                        link(
                            id = "$id.link.${item.id}",
                            handle = item.handle,
                            label = item.label,
                            variant = LinkVariant.Nav,
                        )
                    }
                }
            }
            if (actions != null) {
                divider(id = "$id.actions.divider")
                column(id = "$id.actions", gap = Space.Xs, content = actions)
            }
        }
        if (mobileDrawer != null) {
            renderNavDrawer(
                id = "$id.drawer",
                handle = mobileDrawer,
                title = mobileDrawerTitle,
                content = mobileDrawerContent,
            )
        }
    }
}

/**
 * Vertical sidebar navigation panel bound to a [ChoiceHandle] via `:blok-primitives` [choiceGroup],
 * with optional [brand] header, bottom [actions] slot, and responsive mobile drawer.
 *
 * @param T Domain route/section value type selected by [routeChoice].
 * @param I Intent type dispatched by [routeChoice] and optional drawer handles.
 * @param id Stable node identifier.
 * @param routeChoice Contract [ChoiceHandle] governing the active sidebar section.
 * @param routeLabel Non-blank `<legend>` label for the vertical choice group.
 * @param ariaLabel Non-blank accessible `aria-label` for the `<nav>` landmark (defaults to `"Sidebar navigation"`).
 * @param brand Optional brand/workspace header rendered at the top of the sidebar.
 * @param actions Optional footer actions rendered below the navigation group.
 * @param mobileDrawer Optional [OverlayHandle] binding a responsive mobile sidebar `<dialog>`.
 * @param mobileDrawerTrigger Optional [ActionHandle] bound to a trigger button that opens [mobileDrawer].
 * @param mobileDrawerTriggerLabel Non-blank label for [mobileDrawerTrigger].
 * @param mobileDrawerTitle Non-blank accessible title for the mobile drawer `<dialog>`.
 * @param mobileDrawerContent Optional content builder rendered inside [mobileDrawer].
 * @param tone Semantic [SurfaceTone] applied to the sidebar panel surface.
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer surface.
 * @return [Bound] receipt confirming [routeChoice] was bound to the topology.
 * @throws IllegalArgumentException if [routeLabel], [ariaLabel], or drawer labels are blank.
 */
fun <T, I : Any> TopologyScope.sideNav(
    id: String,
    routeChoice: ChoiceHandle<T, I>,
    routeLabel: String = "Sections",
    ariaLabel: String = "Sidebar navigation",
    brand: (TopologyScope.() -> Unit)? = null,
    actions: (TopologyScope.() -> Unit)? = null,
    mobileDrawer: OverlayHandle<I>? = null,
    mobileDrawerTrigger: ActionHandle<I>? = null,
    mobileDrawerTriggerLabel: String = "Open sidebar menu",
    mobileDrawerTitle: String = ariaLabel,
    mobileDrawerContent: (TopologyScope.() -> Unit)? = null,
    tone: SurfaceTone = SurfaceTone.Surface1,
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<ChoiceHandle<T, I>> {
    require(routeLabel.isNotBlank()) { "sideNav '$id' routeLabel must not be blank" }
    require(ariaLabel.isNotBlank()) { "sideNav '$id' ariaLabel must not be blank" }
    if (mobileDrawerTrigger != null) {
        require(mobileDrawerTriggerLabel.isNotBlank()) {
            "sideNav '$id' mobileDrawerTriggerLabel must not be blank"
        }
    }
    if (mobileDrawer != null) {
        require(mobileDrawerTitle.isNotBlank()) {
            "sideNav '$id' mobileDrawerTitle must not be blank"
        }
    }

    var receipt: Bound<ChoiceHandle<T, I>>? = null
    surface(
        id = id,
        tone = tone,
        padding = Space.Md,
        radius = Radii.Md,
        bordered = true,
        tag = "div",
        modifier = modifier,
    ) {
        column(id = "$id.stack", gap = Space.Md) {
            if (brand != null || mobileDrawerTrigger != null) {
                row(
                    id = "$id.header",
                    gap = Space.Sm,
                    align = FlexAlign.Center,
                    justify = FlexJustify.Between,
                    wrap = true,
                ) {
                    if (brand != null) {
                        row(
                            id = "$id.brand",
                            gap = Space.Xs,
                            align = FlexAlign.Center,
                            wrap = false,
                            content = brand,
                        )
                    }
                    if (mobileDrawerTrigger != null) {
                        button(
                            id = "$id.drawer.trigger",
                            handle = mobileDrawerTrigger,
                            label = mobileDrawerTriggerLabel,
                            variant = ButtonVariant.Ghost,
                        )
                    }
                }
                divider(id = "$id.brand.divider")
            }
            landmarkNav(id = "$id.nav", ariaLabel = ariaLabel) {
                receipt = choiceGroup(
                    id = "$id.choices",
                    handle = routeChoice,
                    label = routeLabel,
                    layout = FlexDirection.Column,
                )
            }
            if (actions != null) {
                divider(id = "$id.actions.divider")
                column(id = "$id.actions", gap = Space.Xs, content = actions)
            }
        }
        if (mobileDrawer != null) {
            renderNavDrawer(
                id = "$id.drawer",
                handle = mobileDrawer,
                title = mobileDrawerTitle,
                content = mobileDrawerContent,
            )
        }
    }

    return checkNotNull(receipt) { "sideNav '$id' failed to bind routeChoice" }
}

/**
 * Contract-bound tabbed interface composed from `:blok-primitives` [choiceGroup], [showWhen],
 * and [surface], binding a typed [ChoiceHandle] so the active tab is addressable in `Chronicle`
 * state, URL-routable, and audited cleanly across tab switches by `SemanticAuditor`.
 *
 * Each option declared on [handle] receives its own reactive [showWhen] panel container that mounts
 * (or reveals when [keepAlive] is `true`) whenever `handle.selected == option.value`.
 *
 * @param T Domain tab identifier type.
 * @param I Intent type dispatched when the user switches tabs.
 * @param id Stable node identifier.
 * @param handle Contract [ChoiceHandle] providing available tab options, active selection, and `onSelect`.
 * @param label Non-blank accessible label for the tab selector group.
 * @param keepAlive When `true`, inactive tab panels remain mounted with the HTML `hidden` attribute.
 * @param panelTone Semantic [SurfaceTone] applied to the active tab panel surface.
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer column container.
 * @param renderPanel Typed builder invoked for each option in [handle] to construct its tab panel body.
 * @return [Bound] receipt confirming [handle] was bound to the topology.
 * @throws IllegalArgumentException if [label] is blank or [handle] has no options.
 */
fun <T, I : Any> TopologyScope.tabs(
    id: String,
    handle: ChoiceHandle<T, I>,
    label: String,
    keepAlive: Boolean = false,
    panelTone: SurfaceTone = SurfaceTone.Surface1,
    modifier: StyleModifier = StyleModifier.Empty,
    renderPanel: TopologyScope.(T) -> Unit,
): Bound<ChoiceHandle<T, I>> {
    require(label.isNotBlank()) { "tabs '$id' label must not be blank" }
    require(handle.options.isNotEmpty()) { "tabs '$id' requires at least one ChoiceHandleOption" }

    var receipt: Bound<ChoiceHandle<T, I>>? = null
    column(id = id, gap = Space.Md, modifier = modifier) {
        receipt = choiceGroup(
            id = "$id.tablist",
            handle = handle,
            label = label,
            layout = FlexDirection.Row,
        )
        for (option in handle.options) {
            val isActive = handle.selected.map(label = "$id.tab.${option.key}.active") { current ->
                current == option.value
            }
            showWhen(
                id = "$id.panel.${option.key}",
                condition = isActive,
                keepAlive = keepAlive,
            ) {
                surface(
                    id = "$id.panel.${option.key}.surface",
                    tone = panelTone,
                    padding = Space.Md,
                    radius = Radii.Md,
                    bordered = true,
                    tag = "section",
                    ariaLabel = option.label,
                ) {
                    renderPanel(option.value)
                }
            }
        }
    }

    return checkNotNull(receipt) { "tabs '$id' failed to bind ChoiceHandle '${handle.id.value}'" }
}

/**
 * Convenience [tabs] overload accepting a map of per-tab panel builders keyed by tab value [T].
 *
 * @param T Domain tab identifier type.
 * @param I Intent type dispatched when the user switches tabs.
 * @param id Stable node identifier.
 * @param handle Contract [ChoiceHandle] providing available tab options, active selection, and `onSelect`.
 * @param label Non-blank accessible label for the tab selector group.
 * @param panels Map from tab domain value [T] to its panel topology builder.
 * @param keepAlive When `true`, inactive tab panels remain mounted with the HTML `hidden` attribute.
 * @param panelTone Semantic [SurfaceTone] applied to the active tab panel surface.
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer column container.
 * @return [Bound] receipt confirming [handle] was bound to the topology.
 * @throws IllegalArgumentException if [label] is blank or [handle] has no options.
 */
fun <T, I : Any> TopologyScope.tabs(
    id: String,
    handle: ChoiceHandle<T, I>,
    label: String,
    panels: Map<T, TopologyScope.() -> Unit>,
    keepAlive: Boolean = false,
    panelTone: SurfaceTone = SurfaceTone.Surface1,
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<ChoiceHandle<T, I>> = tabs(
    id = id,
    handle = handle,
    label = label,
    keepAlive = keepAlive,
    panelTone = panelTone,
    modifier = modifier,
) { tab ->
    val builder = panels[tab]
    if (builder != null) {
        builder()
    } else {
        text(
            id = "$id.panel.$tab.empty",
            content = "No content.",
            tone = secondaryTextToneFor(panelTone),
            emphasis = TextEmphasis.Caption,
        )
    }
}

/**
 * Accessible breadcrumb navigation trail composed from `:blok-primitives` [landmarkNav],
 * ordered `<ol>` [list], Handle-First [link] entries, and a trailing current-page indicator.
 *
 * When the trailing [BreadcrumbItem] carries a [NavigationHandle] with `isCurrent = true`, [link]
 * automatically emits `aria-current="page"`. When the trailing item omits [BreadcrumbItem.handle],
 * it renders as emphasized non-interactive text accompanied by a [visuallyHidden] `"Current page"`
 * cue for assistive technologies.
 *
 * @param I Intent type dispatched by navigable [NavigationHandle] entries.
 * @param id Stable node identifier.
 * @param items Non-empty ordered breadcrumb trail from root to current location.
 * @param ariaLabel Non-blank `<nav>` landmark label (defaults to `"Breadcrumb"`).
 * @param separator Visual delimiter rendered between adjacent breadcrumb entries (defaults to `"/"`).
 * @param modifier Token-governed [StyleModifier] overrides applied to the `<nav>` landmark.
 * @throws IllegalArgumentException if [items] is empty or [ariaLabel] is blank.
 */
fun <I : Any> TopologyScope.breadcrumbs(
    id: String,
    items: List<BreadcrumbItem<I>>,
    ariaLabel: String = "Breadcrumb",
    separator: String = "/",
    modifier: StyleModifier = StyleModifier.Empty,
) {
    require(items.isNotEmpty()) { "breadcrumbs '$id' requires at least one BreadcrumbItem" }
    require(ariaLabel.isNotBlank()) { "breadcrumbs '$id' ariaLabel must not be blank" }

    landmarkNav(id = id, ariaLabel = ariaLabel, modifier = modifier) {
        list(id = "$id.list", ordered = true, gap = Space.Xs) {
            items.forEachIndexed { index, crumb ->
                val isLast = index == items.lastIndex
                item(id = "$id.item.${crumb.id}") {
                    row(
                        id = "$id.item.${crumb.id}.row",
                        gap = Space.Xs,
                        align = FlexAlign.Center,
                        wrap = false,
                    ) {
                        if (index > 0 && separator.isNotBlank()) {
                            text(
                                id = "$id.sep.$index",
                                content = separator,
                                tone = TextTone.Secondary,
                                emphasis = TextEmphasis.Caption,
                                tag = "span",
                            )
                        }
                        val navHandle = crumb.handle
                        if (navHandle != null) {
                            link(
                                id = "$id.link.${crumb.id}",
                                handle = navHandle,
                                label = crumb.label,
                                variant = LinkVariant.Inline,
                            )
                        } else {
                            text(
                                id = "$id.current.${crumb.id}",
                                content = crumb.label,
                                tone = if (isLast) TextTone.Primary else TextTone.Secondary,
                                emphasis = if (isLast) TextEmphasis.Label else TextEmphasis.Body,
                                tag = "span",
                            )
                            if (isLast) {
                                visuallyHidden(
                                    id = "$id.current.${crumb.id}.sr",
                                    text = "Current page",
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun <I : Any> TopologyScope.renderNavDrawer(
    id: String,
    handle: OverlayHandle<I>,
    title: String,
    content: (TopologyScope.() -> Unit)?,
) {
    dialog(
        id = id,
        handle = handle,
        title = title,
    ) {
        column(id = "$id.stack", gap = Space.Md) {
            heading(id = "$id.title", level = 2, text = title, tone = TextTone.Primary)
            if (content != null) {
                content()
            } else {
                text(
                    id = "$id.hint",
                    content = "Select a destination to navigate.",
                    tone = TextTone.Secondary,
                    emphasis = TextEmphasis.Caption,
                )
            }
        }
    }
}
