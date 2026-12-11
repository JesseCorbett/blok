package dev.blok.components

import dev.blok.chronicle.Signal
import dev.blok.chronicle.asSignal
import dev.blok.chronicle.isConstant
import dev.blok.chronicle.map
import dev.blok.components.builder.requireNonBlankIfConstant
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
import dev.blok.style.Breakpoint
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
 * @param I Covariant intent type dispatched when the navigation link triggers SPA navigation.
 * @property id Non-blank identifier suffix appended to the parent navigation component's node ID.
 * @property handle Contract [NavigationHandle] providing reactive `href`, `isCurrent`, and `onNavigate`.
 * @property label Non-blank reactive link text signal.
 * @throws IllegalArgumentException if [id] is blank or [label] is constant and blank.
 */
data class NavLinkItem<out I : Any>(
    val id: String,
    val handle: NavigationHandle<I>,
    val label: Signal<String>,
) {
    init {
        require(id.isNotBlank()) { "NavLinkItem id must not be blank" }
        requireNonBlankIfConstant(label) { "NavLinkItem '$id' label must not be blank" }
    }
}

/**
 * Single hierarchy entry rendered inside [breadcrumbs].
 *
 * Ancestor entries supply a [handle] rendered as a semantic `<a href>` [link], while the trailing
 * current page entry may either provide a [NavigationHandle] with `isCurrent = true` (emitting
 * `aria-current="page"`) or omit [handle] to render as non-interactive current-page text.
 *
 * @param I Covariant intent type dispatched by optional [NavigationHandle] entries.
 * @property id Non-blank identifier suffix appended to the breadcrumb node ID.
 * @property label Non-blank reactive breadcrumb item label signal.
 * @property handle Optional contract [NavigationHandle] for navigable breadcrumb entries.
 * @throws IllegalArgumentException if [id] is blank or [label] is constant and blank.
 */
data class BreadcrumbItem<out I : Any>(
    val id: String,
    val label: Signal<String>,
    val handle: NavigationHandle<I>? = null,
) {
    init {
        require(id.isNotBlank()) { "BreadcrumbItem id must not be blank" }
        requireNonBlankIfConstant(label) { "BreadcrumbItem '$id' label must not be blank" }
    }
}

/**
 * Zero-privilege responsive application shell composing `:blok-primitives` [mainShell],
 * [containerBox], [grid], [column], [aside], [surface], and [showWhen].
 *
 * @param id Stable node identifier prefix.
 * @param layout Structural shell archetype ([AppShellLayout.TopNav], [AppShellLayout.CollapsibleSidebar],
 *   or [AppShellLayout.SplitMasterDetail]).
 * @param header Optional builder populating the top `<header>` landmark (e.g. [topNavBar]).
 * @param sidebar Optional builder populating the sidebar `<aside>` landmark (e.g. [sideNav]).
 * @param sidebarLabel Non-blank reactive `aria-label` for the sidebar `<aside>` landmark.
 * @param sidebarOpen Reactive visibility signal controlling whether [sidebar] is expanded in
 *   collapsible layouts (defaults to always open).
 * @param detail Optional builder populating the detail inspector `<aside>` pane.
 * @param detailLabel Non-blank reactive `aria-label` for the detail `<aside>` landmark.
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
    sidebarLabel: Signal<String> = "Sidebar".asSignal,
    sidebarOpen: Signal<Boolean> = true.asSignal,
    detail: (TopologyScope.() -> Unit)? = null,
    detailLabel: Signal<String> = "Details".asSignal,
    footer: (TopologyScope.() -> Unit)? = null,
    maxContentInlineSize: LengthToken = Rem(76.0),
    sidebarWidth: LengthToken = Rem(16.0),
    detailMinTrack: LengthToken = Rem(20.0),
    containerName: String = "blok-app-shell",
    modifier: StyleModifier = StyleModifier.Empty,
    main: TopologyScope.() -> Unit,
) {
    requireNonBlankIfConstant(sidebarLabel) { "appShell '$id' sidebarLabel must not be blank" }
    requireNonBlankIfConstant(detailLabel) { "appShell '$id' detailLabel must not be blank" }
    require(containerName.isNotBlank()) { "appShell '$id' containerName must not be blank" }

    fun TopologyScope.renderDetailPane() {
        if (detail != null) {
            aside(
                id = "$id.detail",
                ariaLabel = detailLabel,
                tone = SurfaceTone.Surface1.asSignal,
                content = detail,
            )
        }
    }

    fun TopologyScope.renderWorkspaceWithOptionalDetail(
        gridId: String,
        wrapMasterSurface: Boolean,
    ) {
        val renderPrimary: TopologyScope.() -> Unit = {
            if (wrapMasterSurface) {
                surface(
                    id = "$id.master",
                    tone = SurfaceTone.Surface1.asSignal,
                    padding = Space.Md,
                    radius = Radii.Md,
                    bordered = true,
                    tag = "div",
                ) {
                    column(id = "$id.content", gap = Space.Md, content = main)
                }
            } else {
                column(id = "$id.content", gap = Space.Lg, content = main)
            }
        }
        if (detail != null) {
            grid(
                id = gridId,
                columns = RepeatAutoFit(detailMinTrack),
                gap = Space.Lg,
                align = FlexAlign.Start,
            ) {
                renderPrimary()
                renderDetailPane()
            }
        } else {
            renderPrimary()
        }
    }

    fun TopologyScope.renderWithOptionalSidebar(bodyContent: TopologyScope.() -> Unit) {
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
                        tone = SurfaceTone.Surface1.asSignal,
                        content = sidebar,
                    )
                }
                bodyContent()
            }
        } else {
            bodyContent()
        }
    }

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
                    renderWorkspaceWithOptionalDetail(gridId = "$id.body", wrapMasterSurface = false)
                }
            }

            AppShellLayout.CollapsibleSidebar -> {
                containerBox(
                    id = "$id.container",
                    containerName = containerName,
                    padding = Space.Md,
                ) {
                    renderWithOptionalSidebar {
                        renderWorkspaceWithOptionalDetail(
                            gridId = if (sidebar != null) "$id.workspace" else "$id.body",
                            wrapMasterSurface = false,
                        )
                    }
                }
            }

            AppShellLayout.SplitMasterDetail -> {
                containerBox(
                    id = "$id.container",
                    containerName = containerName,
                    padding = Space.Md,
                ) {
                    renderWithOptionalSidebar {
                        renderWorkspaceWithOptionalDetail(gridId = "$id.split", wrapMasterSurface = true)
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
 */
fun <I : Any> TopologyScope.topNavBar(
    id: String,
    items: List<NavLinkItem<I>>,
    ariaLabel: Signal<String> = "Primary navigation".asSignal,
    brand: (TopologyScope.() -> Unit)? = null,
    actions: (TopologyScope.() -> Unit)? = null,
    mobileDrawer: OverlayHandle<I>? = null,
    mobileDrawerTrigger: ActionHandle<I>? = null,
    mobileDrawerTriggerLabel: Signal<String> = "Open navigation menu".asSignal,
    mobileDrawerTitle: Signal<String> = ariaLabel,
    mobileDrawerContent: (TopologyScope.() -> Unit)? = null,
    tone: Signal<SurfaceTone> = SurfaceTone.Surface1.asSignal,
    modifier: StyleModifier = StyleModifier.Empty,
) {
    require(items.isNotEmpty()) { "topNavBar '$id' requires at least one NavLinkItem" }
    renderTopNavBar(
        id = id,
        ariaLabel = ariaLabel,
        brand = brand,
        actions = actions,
        mobileDrawer = mobileDrawer,
        mobileDrawerTrigger = mobileDrawerTrigger,
        mobileDrawerTriggerLabel = mobileDrawerTriggerLabel,
        mobileDrawerTitle = mobileDrawerTitle,
        mobileDrawerContent = mobileDrawerContent,
        tone = tone,
        modifier = modifier,
    ) {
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
                    variant = LinkVariant.Nav.asSignal,
                )
            }
        }
    }
}

/**
 * Horizontal top navigation bar bound to a [ChoiceHandle] (e.g. a typed route enum selector)
 * via `:blok-primitives` [choiceGroup], with optional [brand], [actions], and mobile drawer.
 */
fun <T, I : Any> TopologyScope.topNavBar(
    id: String,
    routeChoice: ChoiceHandle<T, I>,
    routeLabel: Signal<String> = "Navigation".asSignal,
    ariaLabel: Signal<String> = "Primary navigation".asSignal,
    brand: (TopologyScope.() -> Unit)? = null,
    actions: (TopologyScope.() -> Unit)? = null,
    mobileDrawer: OverlayHandle<I>? = null,
    mobileDrawerTrigger: ActionHandle<I>? = null,
    mobileDrawerTriggerLabel: Signal<String> = "Open navigation menu".asSignal,
    mobileDrawerTitle: Signal<String> = ariaLabel,
    mobileDrawerContent: (TopologyScope.() -> Unit)? = null,
    tone: Signal<SurfaceTone> = SurfaceTone.Surface1.asSignal,
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<ChoiceHandle<T, I>> {
    requireNonBlankIfConstant(routeLabel) { "topNavBar '$id' routeLabel must not be blank" }
    return renderTopNavBar(
        id = id,
        ariaLabel = ariaLabel,
        brand = brand,
        actions = actions,
        mobileDrawer = mobileDrawer,
        mobileDrawerTrigger = mobileDrawerTrigger,
        mobileDrawerTriggerLabel = mobileDrawerTriggerLabel,
        mobileDrawerTitle = mobileDrawerTitle,
        mobileDrawerContent = mobileDrawerContent,
        tone = tone,
        modifier = modifier,
    ) {
        choiceGroup(
            id = "$id.choices",
            handle = routeChoice,
            label = routeLabel,
            layout = FlexDirection.Row,
        )
    }
}

private fun <I : Any, R> TopologyScope.renderTopNavBar(
    id: String,
    ariaLabel: Signal<String>,
    brand: (TopologyScope.() -> Unit)?,
    actions: (TopologyScope.() -> Unit)?,
    mobileDrawer: OverlayHandle<I>?,
    mobileDrawerTrigger: ActionHandle<I>?,
    mobileDrawerTriggerLabel: Signal<String>,
    mobileDrawerTitle: Signal<String>,
    mobileDrawerContent: (TopologyScope.() -> Unit)?,
    tone: Signal<SurfaceTone>,
    modifier: StyleModifier,
    navContent: TopologyScope.() -> R,
): R {
    requireNonBlankIfConstant(ariaLabel) { "topNavBar '$id' ariaLabel must not be blank" }
    if (mobileDrawerTrigger != null) {
        requireNonBlankIfConstant(mobileDrawerTriggerLabel) {
            "topNavBar '$id' mobileDrawerTriggerLabel must not be blank"
        }
    }
    if (mobileDrawer != null) {
        requireNonBlankIfConstant(mobileDrawerTitle) {
            "topNavBar '$id' mobileDrawerTitle must not be blank"
        }
    }

    return surface(
        id = id,
        tone = tone,
        padding = Space.Sm,
        radius = Radii.None,
        bordered = true,
        tag = "div",
        modifier = modifier,
    ) {
        val result = row(
            id = "$id.bar",
            gap = Space.Md,
            align = FlexAlign.Center,
            justify = FlexJustify.Between,
            wrap = true,
        ) {
            val navResult = row(
                id = "$id.start",
                gap = Space.Md,
                align = FlexAlign.Center,
                wrap = true,
            ) {
                val hasResponsiveDrawer = mobileDrawer != null && mobileDrawerTrigger != null
                if (mobileDrawerTrigger != null) {
                    button(
                        id = "$id.drawer.trigger",
                        handle = mobileDrawerTrigger,
                        label = mobileDrawerTriggerLabel,
                        variant = ButtonVariant.Ghost.asSignal,
                        modifier = if (hasResponsiveDrawer) {
                            StyleModifier.Empty.atBreakpoint(Breakpoint.Md) { visible = false }
                        } else {
                            StyleModifier.Empty
                        },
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
                landmarkNav(
                    id = "$id.nav",
                    ariaLabel = ariaLabel,
                    modifier = if (hasResponsiveDrawer) {
                        StyleModifier.Empty.belowBreakpoint(Breakpoint.Md) { visible = false }
                    } else {
                        StyleModifier.Empty
                    },
                    content = navContent,
                )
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
            navResult
        }
        if (mobileDrawer != null) {
            renderNavDrawer(
                id = "$id.drawer",
                handle = mobileDrawer,
                title = mobileDrawerTitle,
                content = mobileDrawerContent,
            )
        }
        result
    }
}

/**
 * Vertical sidebar navigation panel composed from `:blok-primitives` [surface], [column],
 * [landmarkNav], and Handle-First [link] controls, with optional [brand] header, bottom [actions]
 * slot, and optional responsive mobile drawer backed by [dialog] + [OverlayHandle].
 */
fun <I : Any> TopologyScope.sideNav(
    id: String,
    items: List<NavLinkItem<I>>,
    ariaLabel: Signal<String> = "Sidebar navigation".asSignal,
    brand: (TopologyScope.() -> Unit)? = null,
    actions: (TopologyScope.() -> Unit)? = null,
    mobileDrawer: OverlayHandle<I>? = null,
    mobileDrawerTrigger: ActionHandle<I>? = null,
    mobileDrawerTriggerLabel: Signal<String> = "Open sidebar menu".asSignal,
    mobileDrawerTitle: Signal<String> = ariaLabel,
    mobileDrawerContent: (TopologyScope.() -> Unit)? = null,
    tone: Signal<SurfaceTone> = SurfaceTone.Surface1.asSignal,
    modifier: StyleModifier = StyleModifier.Empty,
) {
    require(items.isNotEmpty()) { "sideNav '$id' requires at least one NavLinkItem" }
    renderSideNav(
        id = id,
        ariaLabel = ariaLabel,
        brand = brand,
        actions = actions,
        mobileDrawer = mobileDrawer,
        mobileDrawerTrigger = mobileDrawerTrigger,
        mobileDrawerTriggerLabel = mobileDrawerTriggerLabel,
        mobileDrawerTitle = mobileDrawerTitle,
        mobileDrawerContent = mobileDrawerContent,
        tone = tone,
        modifier = modifier,
    ) {
        column(id = "$id.links", gap = Space.Xs) {
            for (item in items) {
                link(
                    id = "$id.link.${item.id}",
                    handle = item.handle,
                    label = item.label,
                    variant = LinkVariant.Nav.asSignal,
                )
            }
        }
    }
}

/**
 * Vertical sidebar navigation panel bound to a [ChoiceHandle] via `:blok-primitives` [choiceGroup],
 * with optional [brand] header, bottom [actions] slot, and responsive mobile drawer.
 */
fun <T, I : Any> TopologyScope.sideNav(
    id: String,
    routeChoice: ChoiceHandle<T, I>,
    routeLabel: Signal<String> = "Sections".asSignal,
    ariaLabel: Signal<String> = "Sidebar navigation".asSignal,
    brand: (TopologyScope.() -> Unit)? = null,
    actions: (TopologyScope.() -> Unit)? = null,
    mobileDrawer: OverlayHandle<I>? = null,
    mobileDrawerTrigger: ActionHandle<I>? = null,
    mobileDrawerTriggerLabel: Signal<String> = "Open sidebar menu".asSignal,
    mobileDrawerTitle: Signal<String> = ariaLabel,
    mobileDrawerContent: (TopologyScope.() -> Unit)? = null,
    tone: Signal<SurfaceTone> = SurfaceTone.Surface1.asSignal,
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<ChoiceHandle<T, I>> {
    requireNonBlankIfConstant(routeLabel) { "sideNav '$id' routeLabel must not be blank" }
    return renderSideNav(
        id = id,
        ariaLabel = ariaLabel,
        brand = brand,
        actions = actions,
        mobileDrawer = mobileDrawer,
        mobileDrawerTrigger = mobileDrawerTrigger,
        mobileDrawerTriggerLabel = mobileDrawerTriggerLabel,
        mobileDrawerTitle = mobileDrawerTitle,
        mobileDrawerContent = mobileDrawerContent,
        tone = tone,
        modifier = modifier,
    ) {
        choiceGroup(
            id = "$id.choices",
            handle = routeChoice,
            label = routeLabel,
            layout = FlexDirection.Column,
        )
    }
}

private fun <I : Any, R> TopologyScope.renderSideNav(
    id: String,
    ariaLabel: Signal<String>,
    brand: (TopologyScope.() -> Unit)?,
    actions: (TopologyScope.() -> Unit)?,
    mobileDrawer: OverlayHandle<I>?,
    mobileDrawerTrigger: ActionHandle<I>?,
    mobileDrawerTriggerLabel: Signal<String>,
    mobileDrawerTitle: Signal<String>,
    mobileDrawerContent: (TopologyScope.() -> Unit)?,
    tone: Signal<SurfaceTone>,
    modifier: StyleModifier,
    navContent: TopologyScope.() -> R,
): R {
    requireNonBlankIfConstant(ariaLabel) { "sideNav '$id' ariaLabel must not be blank" }
    if (mobileDrawerTrigger != null) {
        requireNonBlankIfConstant(mobileDrawerTriggerLabel) {
            "sideNav '$id' mobileDrawerTriggerLabel must not be blank"
        }
    }
    if (mobileDrawer != null) {
        requireNonBlankIfConstant(mobileDrawerTitle) {
            "sideNav '$id' mobileDrawerTitle must not be blank"
        }
    }

    return surface(
        id = id,
        tone = tone,
        padding = Space.Md,
        radius = Radii.Md,
        bordered = true,
        tag = "div",
        modifier = modifier,
    ) {
        val result = column(id = "$id.stack", gap = Space.Md) {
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
                            variant = ButtonVariant.Ghost.asSignal,
                        )
                    }
                }
                divider(id = "$id.brand.divider")
            }
            val navResult = landmarkNav(id = "$id.nav", ariaLabel = ariaLabel, content = navContent)
            if (actions != null) {
                divider(id = "$id.actions.divider")
                column(id = "$id.actions", gap = Space.Xs, content = actions)
            }
            navResult
        }
        if (mobileDrawer != null) {
            renderNavDrawer(
                id = "$id.drawer",
                handle = mobileDrawer,
                title = mobileDrawerTitle,
                content = mobileDrawerContent,
            )
        }
        result
    }
}

/**
 * Contract-bound tabbed interface composed from `:blok-primitives` [choiceGroup], [showWhen],
 * and [surface], binding a typed [ChoiceHandle] so the active tab is addressable in `Chronicle`
 * state, URL-routable, and audited cleanly across tab switches by `SemanticAuditor`.
 */
fun <T, I : Any> TopologyScope.tabs(
    id: String,
    handle: ChoiceHandle<T, I>,
    label: Signal<String>,
    keepAlive: Boolean = false,
    panelTone: Signal<SurfaceTone> = SurfaceTone.Surface1.asSignal,
    modifier: StyleModifier = StyleModifier.Empty,
    renderPanel: TopologyScope.(T) -> Unit,
): Bound<ChoiceHandle<T, I>> {
    requireNonBlankIfConstant(label) { "tabs '$id' label must not be blank" }
    require(handle.options.isNotEmpty()) { "tabs '$id' requires at least one ChoiceHandleOption" }

    return column(id = id, gap = Space.Md, modifier = modifier) {
        val receipt = choiceGroup(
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
                    ariaLabel = option.label.asSignal,
                ) {
                    renderPanel(option.value)
                }
            }
        }
        receipt
    }
}

/**
 * Convenience [tabs] overload accepting a map of per-tab panel builders keyed by tab value [T].
 */
fun <T, I : Any> TopologyScope.tabs(
    id: String,
    handle: ChoiceHandle<T, I>,
    label: Signal<String>,
    panels: Map<T, TopologyScope.() -> Unit>,
    keepAlive: Boolean = false,
    panelTone: Signal<SurfaceTone> = SurfaceTone.Surface1.asSignal,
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
            content = "No content.".asSignal,
            tone = TextTone.Secondary,
            emphasis = TextEmphasis.Caption,
        )
    }
}

/**
 * Accessible breadcrumb navigation trail composed from `:blok-primitives` [landmarkNav],
 * ordered `<ol>` [list], Handle-First [link] entries, and a trailing current-page indicator.
 */
fun <I : Any> TopologyScope.breadcrumbs(
    id: String,
    items: List<BreadcrumbItem<I>>,
    ariaLabel: Signal<String> = "Breadcrumb".asSignal,
    separator: Signal<String> = "/".asSignal,
    modifier: StyleModifier = StyleModifier.Empty,
) {
    require(items.isNotEmpty()) { "breadcrumbs '$id' requires at least one BreadcrumbItem" }
    requireNonBlankIfConstant(ariaLabel) { "breadcrumbs '$id' ariaLabel must not be blank" }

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
                        if (index > 0) {
                            if (separator.isConstant) {
                                if (separator.currentUntracked().isNotBlank()) {
                                    text(
                                        id = "$id.sep.$index",
                                        content = separator,
                                        tone = TextTone.Secondary,
                                        emphasis = TextEmphasis.Caption,
                                        tag = "span",
                                    )
                                }
                            } else {
                                showWhen(id = "$id.sep.$index.show", condition = separator.map { it.isNotBlank() }) {
                                    text(
                                        id = "$id.sep.$index",
                                        content = separator,
                                        tone = TextTone.Secondary,
                                        emphasis = TextEmphasis.Caption,
                                        tag = "span",
                                    )
                                }
                            }
                        }
                        val navHandle = crumb.handle
                        if (navHandle != null) {
                            link(
                                id = "$id.link.${crumb.id}",
                                handle = navHandle,
                                label = crumb.label,
                                variant = LinkVariant.Inline.asSignal,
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
                                    text = "Current page".asSignal,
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
    title: Signal<String>,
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
                    content = "Select a destination to navigate.".asSignal,
                    tone = TextTone.Secondary,
                    emphasis = TextEmphasis.Caption,
                )
            }
        }
    }
}
