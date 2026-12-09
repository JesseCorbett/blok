package dev.blok.docs.gallery

import dev.blok.chronicle.Signal
import dev.blok.chronicle.asSignal
import dev.blok.chronicle.constSignal
import dev.blok.chronicle.map
import dev.blok.components.builder.ActionSpec
import dev.blok.components.AccordionItem
import dev.blok.components.AppShellLayout
import dev.blok.components.BadgeTone
import dev.blok.components.BarListItem
import dev.blok.components.BreadcrumbItem
import dev.blok.components.CtaTrigger
import dev.blok.components.DataTableColumn
import dev.blok.components.DrawerPlacement
import dev.blok.components.FeatureItem
import dev.blok.components.FilterChip
import dev.blok.components.KeyValueItem
import dev.blok.components.MenuActionItem
import dev.blok.components.NavLinkItem
import dev.blok.components.PricingTier
import dev.blok.components.StatItem
import dev.blok.components.TimelineEntry
import dev.blok.components.accordionGroup
import dev.blok.components.activityLog
import dev.blok.components.alertBanner
import dev.blok.components.appShell
import dev.blok.components.barList
import dev.blok.components.bottomActionBar
import dev.blok.components.breadcrumbs
import dev.blok.components.commandBar
import dev.blok.components.commandPalette
import dev.blok.components.confirmDialog
import dev.blok.components.dataTable
import dev.blok.components.descriptionCard
import dev.blok.components.donutMeter
import dev.blok.components.drawerSheet
import dev.blok.components.emptyState
import dev.blok.components.entityCard
import dev.blok.components.featureGrid
import dev.blok.components.fieldRow
import dev.blok.components.filterChipBar
import dev.blok.components.formCard
import dev.blok.components.formSection
import dev.blok.components.heroSection
import dev.blok.components.loadingState
import dev.blok.components.menuPopover
import dev.blok.components.metricCard
import dev.blok.components.notificationRegion
import dev.blok.components.paginationBar
import dev.blok.components.pricingTierCard
import dev.blok.components.progressBar
import dev.blok.components.settingToggleCard
import dev.blok.components.sideNav
import dev.blok.components.skeletonCard
import dev.blok.components.sparkline
import dev.blok.components.splitPane
import dev.blok.components.statStrip
import dev.blok.components.statusBadge
import dev.blok.components.stepper
import dev.blok.components.tabs
import dev.blok.components.timelineFeed
import dev.blok.components.topNavBar
import dev.blok.components.wizardHeader
import dev.blok.components.workstreamCard
import dev.blok.primitives.ButtonVariant
import dev.blok.primitives.CellAlign
import dev.blok.primitives.InputKind
import dev.blok.primitives.LivePoliteness
import dev.blok.primitives.SortDirection
import dev.blok.primitives.TextEmphasis
import dev.blok.primitives.TextTone
import dev.blok.primitives.button
import dev.blok.primitives.choiceGroup
import dev.blok.primitives.column
import dev.blok.primitives.heading
import dev.blok.primitives.rangeInput
import dev.blok.primitives.row
import dev.blok.primitives.showWhen
import dev.blok.primitives.surface
import dev.blok.primitives.svg
import dev.blok.primitives.switchToggle
import dev.blok.primitives.text
import dev.blok.primitives.textInput
import dev.blok.style.FlexAlign
import dev.blok.style.FlexJustify
import dev.blok.style.Px
import dev.blok.style.Rem
import dev.blok.style.Space
import dev.blok.style.StyleModifier
import dev.blok.style.SurfaceTone
import dev.blok.topology.TopologyScope

internal fun TopologyScope.renderComponentsSections(
    store: GalleryStore,
    c: GalleryContract,
) {
    renderNavigationAndShellComponentCards(store, c)
    renderDataAndCollectionComponentCards(store, c)
    renderFeedbackAndModalComponentCards(store, c)
    renderAnalyticsAndMarketingComponentCards(store, c)
}

private fun TopologyScope.renderNavigationAndShellComponentCards(
    store: GalleryStore,
    c: GalleryContract,
) {
    // 1. appShell
    galleryCard(
        id = "comp.appshell",
        store = store,
        category = GalleryCategory.NavigationAndShells,
        title = "appShell",
        module = ":blok-components",
        handleSpec = "layout: AppShellLayout, sidebarOpen: Signal<Boolean>, header/sidebar/detail/footer/main slots",
        htmlSemantics = "mainShell (<header> + <main> + <footer>) · containerBox + splitPane/aside",
        description = "High-level responsive page skeleton supporting TopNav, CollapsibleSidebar, and SplitMasterDetail archetypes inside one container-queried frame. Shares the gallery's single WCAG <main> landmark cleanly with Part 1's mainShell.",
        guardrails = "Because WCAG a11y.single-main allows at most one active <main> per document, only one of mainShell (Part 1) or appShell (Part 2) mounts its live preview at a time.",
        badgeTone = BadgeTone.Info,
        keywords = "appshell shell layout topnav sidebar split master detail container main landmark",
        kotlinDsl = """
            val appShellActive = store.mainLandmarkOwner.map { it == MainLandmarkOwner.AppShellComponent }
            val appShellStandby = store.mainLandmarkOwner.map { it != MainLandmarkOwner.AppShellComponent }
            column(id = "shell.preview", gap = Space.Sm) {
                row(id = "shell.controls", gap = Space.Sm, wrap = true, align = FlexAlign.Center) {
                    choiceGroup("shell.layout", c.appShellLayoutChoice, label = "Shell layout".asSignal)
                    switchToggle("shell.sidebar.open", c.appShellSidebarToggle, label = "Sidebar open".asSignal)
                    showWhen("shell.active.badge.wrap", condition = appShellActive) {
                        statusBadge("shell.active.badge", "Active <main> Landmark".asSignal, tone = BadgeTone.Success.asSignal)
                    }
                }
                showWhen("shell.standby.wrap", condition = appShellStandby) {
                    surface("shell.standby", tone = SurfaceTone.Surface2.asSignal, padding = Space.Sm, tag = "div") {
                        row("shell.standby.row", justify = FlexJustify.Between, align = FlexAlign.Center) {
                            text("shell.standby.t", "On standby (WCAG a11y.single-main): Part 1's mainShell currently holds <main>.".asSignal, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
                            button("shell.activate", c.activateAppShellPreview, label = "Mount Live appShell (<main>)".asSignal, variant = ButtonVariant.Primary.asSignal)
                        }
                    }
                }
                showWhen("shell.active", condition = appShellActive) {
                    surface("shell.frame", tone = SurfaceTone.Surface2.asSignal, padding = Space.Sm) {
                        appShell(
                            id = "demo.appshell",
                            layout = store.appShellLayout.currentUntracked(),
                            sidebarOpen = store.appShellSidebarOpen,
                            sidebarLabel = "AppShell demo sidebar".asSignal,
                            detailLabel = "AppShell split detail inspector".asSignal,
                            header = {
                                row("shell.hdr", gap = Space.Sm, align = FlexAlign.Center) {
                                    text("shell.hdr.title", "Aegis Console Header".asSignal, emphasis = TextEmphasis.Label)
                                    statusBadge("shell.hdr.badge", constSignal("MVCC"), tone = BadgeTone.Info.asSignal)
                                }
                            },
                            sidebar = {
                                column("shell.side", gap = Space.Xs) {
                                    text("shell.side.h", "Workspaces".asSignal, emphasis = TextEmphasis.Label)
                                    text("shell.side.p", "Production · Staging · Canary".asSignal, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
                                }
                            },
                            detail = {
                                column("shell.det", gap = Space.Xs) {
                                    text("shell.det.h", "Split Inspector Pane".asSignal, emphasis = TextEmphasis.Label)
                                    text("shell.det.p", "Side-by-side detail surface enabled by SplitMasterDetail.".asSignal, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
                                }
                            },
                            footer = {
                                text("shell.ftr", "Container-queried appShell footer · zero vw/vh units".asSignal, tone = TextTone.Muted, emphasis = TextEmphasis.Caption)
                            },
                        ) {
                            column("shell.main", gap = Space.Xs) {
                                heading("shell.main.h", level = 4, text = "Active <main> Landmark: appShell".asSignal)
                                text("shell.main.p", "Switch shell archetypes or collapse the sidebar without violating SemanticAuditor.".asSignal)
                            }
                        }
                    }
                }
            }
        """.trimIndent(),
    ) {
        val appShellActive = store.mainLandmarkOwner.map { it == MainLandmarkOwner.AppShellComponent }
        val appShellStandby = store.mainLandmarkOwner.map { it != MainLandmarkOwner.AppShellComponent }
        column(id = "comp.appshell.controls", gap = Space.Sm) {
            row(id = "comp.appshell.toolbar", gap = Space.Sm, wrap = true, align = FlexAlign.Center) {
                choiceGroup("comp.appshell.layout.choice", c.appShellLayoutChoice, label = "Shell layout".asSignal)
                switchToggle("comp.appshell.sidebar.sw", c.appShellSidebarToggle, label = "Sidebar open".asSignal)
                showWhen(id = "comp.appshell.active.badge.wrap", condition = appShellActive) {
                    statusBadge("comp.appshell.active.badge", "Active <main> Landmark".asSignal, tone = BadgeTone.Success.asSignal)
                }
            }
            text(
                id = "comp.appshell.inactive.note",
                content = store.mainLandmarkOwner.map { owner ->
                    if (owner == MainLandmarkOwner.AppShellComponent) {
                        "This preview owns the page's single WCAG <main> landmark (Part 1's mainShell is on standby). Switch archetypes above or toggle Sidebar open."
                    } else {
                        "Part 1's mainShell preview currently holds the page's single WCAG <main> landmark."
                    }
                },
                tone = TextTone.Secondary,
                emphasis = TextEmphasis.Caption,
                tag = "p",
            )
            showWhen(id = "comp.appshell.standby.wrap", condition = appShellStandby) {
                surface("comp.appshell.standby", tone = SurfaceTone.Surface2.asSignal, padding = Space.Sm, tag = "div") {
                    row("comp.appshell.standby.row", justify = FlexJustify.Between, align = FlexAlign.Center, wrap = true) {
                        text(
                            id = "comp.appshell.standby.t",
                            content = "On standby (WCAG a11y.single-main): Click Mount Live appShell (<main>) to hand <main> back from mainShell.".asSignal,
                            tone = TextTone.Secondary,
                            emphasis = TextEmphasis.Caption,
                        )
                        button(
                            id = "comp.appshell.activate.btn",
                            handle = c.activateAppShellPreview,
                            label = "Mount Live appShell (<main>)".asSignal,
                            variant = ButtonVariant.Primary.asSignal,
                        )
                    }
                }
            }
            showWhen(id = "comp.appshell.live", condition = appShellActive) {
                surface(
                    id = "comp.appshell.frame",
                    tone = SurfaceTone.Surface2.asSignal,
                    padding = Space.Sm,
                ) {
                    column(id = "comp.appshell.modes", gap = Space.Sm) {
                        showWhen(
                            id = "comp.appshell.mode.topnav",
                            condition = store.appShellLayout.map { it == AppShellLayout.TopNav },
                        ) {
                            appShell(
                                id = "comp.appshell.topnav.demo",
                                layout = AppShellLayout.TopNav,
                                header = {
                                    row(id = "comp.appshell.topnav.hdr", gap = Space.Sm, align = FlexAlign.Center) {
                                        text("comp.appshell.topnav.title", "Aegis TopNav AppShell".asSignal, emphasis = TextEmphasis.Label)
                                        statusBadge("comp.appshell.topnav.badge", constSignal("TopNav"), tone = BadgeTone.Info.asSignal)
                                    }
                                },
                                footer = {
                                    text("comp.appshell.topnav.ftr", "Footer: TopNav layout".asSignal, tone = TextTone.Muted, emphasis = TextEmphasis.Caption)
                                },
                            ) {
                                column(id = "comp.appshell.topnav.main", gap = Space.Xs) {
                                    heading("comp.appshell.topnav.h", level = 4, text = "TopNav Workspace".asSignal)
                                    text(
                                        id = "comp.appshell.topnav.p",
                                        content = "Centered containerBox layout suited for docs, settings, and focused workflows.".asSignal,
                                        tone = TextTone.Secondary,
                                        tag = "p",
                                    )
                                }
                            }
                        }

                        showWhen(
                            id = "comp.appshell.mode.sidebar",
                            condition = store.appShellLayout.map { it == AppShellLayout.CollapsibleSidebar },
                        ) {
                            appShell(
                                id = "comp.appshell.sidebar.demo",
                                layout = AppShellLayout.CollapsibleSidebar,
                                sidebarOpen = store.appShellSidebarOpen,
                                sidebarLabel = "AppShell demo sidebar".asSignal,
                                header = {
                                    row(id = "comp.appshell.sidebar.hdr", gap = Space.Sm, align = FlexAlign.Center) {
                                        text("comp.appshell.sidebar.title", "CollapsibleSidebar AppShell".asSignal, emphasis = TextEmphasis.Label)
                                        statusBadge("comp.appshell.sidebar.badge", constSignal("Sidebar"), tone = BadgeTone.Success.asSignal)
                                    }
                                },
                                sidebar = {
                                    column(id = "comp.appshell.sidebar.nav", gap = Space.Xs) {
                                        text("comp.appshell.sidebar.nav.h", "Clusters".asSignal, emphasis = TextEmphasis.Label)
                                        text("comp.appshell.sidebar.nav.i1", "• us-east-1 (Healthy)".asSignal, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
                                        text("comp.appshell.sidebar.nav.i2", "• eu-central-1 (Canary)".asSignal, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
                                    }
                                },
                            ) {
                                column(id = "comp.appshell.sidebar.main", gap = Space.Xs) {
                                    heading("comp.appshell.sidebar.h", level = 4, text = "Collapsible Sidebar Layout".asSignal)
                                    text(
                                        id = "comp.appshell.sidebar.p",
                                        content = "Toggle 'Sidebar open' above to mount or unmount the aside track reactively.".asSignal,
                                        tone = TextTone.Secondary,
                                        tag = "p",
                                    )
                                }
                            }
                        }

                        showWhen(
                            id = "comp.appshell.mode.split",
                            condition = store.appShellLayout.map { it == AppShellLayout.SplitMasterDetail },
                        ) {
                            appShell(
                                id = "comp.appshell.split.demo",
                                layout = AppShellLayout.SplitMasterDetail,
                                sidebarOpen = store.appShellSidebarOpen,
                                sidebarLabel = "Split sidebar".asSignal,
                                detailLabel = "AppShell split detail inspector".asSignal,
                                header = {
                                    row(id = "comp.appshell.split.hdr", gap = Space.Sm, align = FlexAlign.Center) {
                                        text("comp.appshell.split.title", "SplitMasterDetail AppShell".asSignal, emphasis = TextEmphasis.Label)
                                        statusBadge("comp.appshell.split.badge", constSignal("Master/Detail"), tone = BadgeTone.Warning.asSignal)
                                    }
                                },
                                sidebar = {
                                    column(id = "comp.appshell.split.side", gap = Space.Xs) {
                                        text("comp.appshell.split.side.h", "Pipelines".asSignal, emphasis = TextEmphasis.Label)
                                        text("comp.appshell.split.side.p", "Audit · Deploy".asSignal, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
                                    }
                                },
                                detail = {
                                    column(id = "comp.appshell.split.det", gap = Space.Xs) {
                                        text("comp.appshell.split.det.h", "Detail Inspector".asSignal, emphasis = TextEmphasis.Label)
                                        text("comp.appshell.split.det.p", "Side-by-side detail surface for diffs and telemetry.".asSignal, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
                                    }
                                },
                            ) {
                                column(id = "comp.appshell.split.main", gap = Space.Xs) {
                                    heading("comp.appshell.split.h", level = 4, text = "Master / Detail Workspace".asSignal)
                                    text(
                                        id = "comp.appshell.split.p",
                                        content = "Sidebar + primary queue + inspector rail wrapping cleanly by container width.".asSignal,
                                        tone = TextTone.Secondary,
                                        tag = "p",
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // 2. topNavBar & sideNav
    galleryCard(
        id = "comp.navs",
        store = store,
        category = GalleryCategory.NavigationAndShells,
        title = "topNavBar & sideNav",
        module = ":blok-components",
        handleSpec = "items: List<NavLinkItem<I>> (or routeChoice: ChoiceHandle<T, I>)",
        htmlSemantics = "<nav aria-label> wrapping horizontal or vertical <ul>/<li> NavigationHandle links",
        description = "Contract-bound application header and sidebar navigation menus. Each link's `aria-current=\"page\"` state derives reactively from your `Chronicle` route cell.",
        guardrails = "SemanticAuditor requires distinct `ariaLabel` values on every sibling <nav> landmark and verifies every NavLinkItem binds a registered NavigationHandle.",
        badgeTone = BadgeTone.Info,
        keywords = "topNavBar sideNav navlink navigation header sidebar aria-current aria-label",
        kotlinDsl = """
            column(id = "navs.preview", gap = Space.Sm) {
                topNavBar(
                    id = "demo.topnav",
                    ariaLabel = "Workspace top navigation".asSignal,
                    brand = { text("brand.top", "Aegis".asSignal, emphasis = TextEmphasis.Label) },
                    items = listOf(
                        NavLinkItem("overview", c.topNavOverview, constSignal("Overview")),
                        NavLinkItem("deployments", c.topNavDeployments, constSignal("Deployments")),
                        NavLinkItem("audit", c.topNavAudit, constSignal("Audit")),
                    ),
                )
                sideNav(
                    id = "demo.sidenav",
                    ariaLabel = "Workspace sidebar navigation".asSignal,
                    items = listOf(
                        NavLinkItem("clusters", c.sideNavClusters, constSignal("Clusters")),
                        NavLinkItem("policies", c.sideNavPolicies, constSignal("Policies")),
                        NavLinkItem("settings", c.sideNavSettings, constSignal("Settings")),
                    ),
                )
                text(
                    id = "navs.status",
                    content = store.activeShellSection.map { "Selected navigation section: " + it },
                    tone = TextTone.Secondary,
                    emphasis = TextEmphasis.Caption,
                )
            }
        """.trimIndent(),
    ) {
        column(id = "comp.navs.col", gap = Space.Sm) {
            text("comp.navs.top.cap", "topNavBar — horizontal header strip (distinct ariaLabel):".asSignal, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
            topNavBar(
                id = "comp.topnav.demo",
                ariaLabel = "Workspace top navigation".asSignal,
                brand = { text("comp.topnav.brand", "Aegis".asSignal, emphasis = TextEmphasis.Label) },
                items = listOf(
                    NavLinkItem("overview", c.topNavOverview, constSignal("Overview")),
                    NavLinkItem("deployments", c.topNavDeployments, constSignal("Deployments")),
                    NavLinkItem("audit", c.topNavAudit, constSignal("Audit")),
                ),
            )
            text("comp.navs.side.cap", "sideNav — vertical sidebar stack:".asSignal, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
            sideNav(
                id = "comp.sidenav.demo",
                ariaLabel = "Workspace sidebar navigation".asSignal,
                items = listOf(
                    NavLinkItem("clusters", c.sideNavClusters, constSignal("Clusters")),
                    NavLinkItem("policies", c.sideNavPolicies, constSignal("Policies")),
                    NavLinkItem("settings", c.sideNavSettings, constSignal("Settings")),
                ),
            )
            text(
                id = "comp.navs.status",
                content = store.activeShellSection.map { "Active route key: $it (live updates aria-current=\"page\" on matching item)" },
                tone = TextTone.Secondary,
                emphasis = TextEmphasis.Caption,
                tag = "p",
            )
        }
    }

    // 3. breadcrumbs
    galleryCard(
        id = "comp.breadcrumbs",
        store = store,
        category = GalleryCategory.NavigationAndShells,
        title = "breadcrumbs",
        module = ":blok-components",
        handleSpec = "items: List<BreadcrumbItem<I>> (nullable handle marks the current leaf)",
        htmlSemantics = "<nav aria-label><ol><li> links + separator + aria-current=\"page\" leaf <span>",
        description = "Hierarchical trail showing the user's location inside nested workspaces. Ancestor segments take a `NavigationHandle`; the final leaf omits `handle` and renders non-interactive with `aria-current=\"page\"`.",
        guardrails = "Enforces distinct nav `ariaLabel` and prevents uncontracted href strings on interactive segments.",
        badgeTone = BadgeTone.Neutral,
        keywords = "breadcrumbs nav ordered list hierarchy ancestor trail",
        kotlinDsl = """
            column(id = "crumbs.preview", gap = Space.Xs) {
                breadcrumbs(
                    id = "demo.breadcrumbs",
                    ariaLabel = "Gallery breadcrumb trail".asSignal,
                    items = listOf(
                        BreadcrumbItem("root", constSignal("Platform"), c.crumbRoot),
                        BreadcrumbItem("cluster", constSignal("Production"), c.crumbCluster),
                        BreadcrumbItem("leaf", constSignal("UI Gallery")),
                    ),
                )
                text(
                    id = "crumbs.note",
                    content = store.activeShellSection.map { "Click Platform or Production above · active section: " + it },
                    tone = TextTone.Muted,
                    emphasis = TextEmphasis.Caption,
                )
            }
        """.trimIndent(),
    ) {
        column(id = "comp.breadcrumbs.col", gap = Space.Xs) {
            breadcrumbs(
                id = "comp.breadcrumbs.demo",
                ariaLabel = "Gallery breadcrumb trail".asSignal,
                items = listOf(
                    BreadcrumbItem("root", constSignal("Platform"), c.crumbRoot),
                    BreadcrumbItem("cluster", constSignal("Production"), c.crumbCluster),
                    BreadcrumbItem("leaf", constSignal("UI Gallery")),
                ),
            )
            text(
                id = "comp.breadcrumbs.note",
                content = store.activeShellSection.map { "Click 'Platform' or 'Production' above to navigate · current section: $it" },
                tone = TextTone.Muted,
                emphasis = TextEmphasis.Caption,
                tag = "p",
            )
        }
    }

    // 4. tabs
    galleryCard(
        id = "comp.tabs",
        store = store,
        category = GalleryCategory.NavigationAndShells,
        title = "tabs",
        module = ":blok-components",
        handleSpec = "handle: ChoiceHandle<T, I>, label: Signal<String>, panelTone: Signal<SurfaceTone>",
        htmlSemantics = "role=\"tablist\" + role=\"tab\" buttons (aria-selected, aria-controls) + role=\"tabpanel\"",
        description = "Accessible tabbed panel switcher driven by a typed `ChoiceHandle`. Every tab button dispatches cleanly through `BlokStore` and updates its `role=\"tabpanel\"` surface without manual DOM bookkeeping.",
        guardrails = "ChoiceHandle verifies option keys are unique, preserves valid ARIA tab/tabpanel relationships (`aria-controls` -> `id`), and tracks panel visibility cleanly across SSR and hydration.",
        badgeTone = BadgeTone.Info,
        keywords = "tabs tablist tabpanel choicehandle switching panels",
        kotlinDsl = """
            tabs(
                id = "demo.tabs",
                handle = c.demoTabs,
                label = "Inspect Workspace Panels".asSignal,
                panelTone = SurfaceTone.Surface2.asSignal,
            ) { tab ->
                when (tab) {
                    DemoTab.Overview -> column("tab.overview", gap = Space.Xs) {
                        heading("tab.ov.h", level = 4, text = "Contract Overview Panel".asSignal)
                        text("tab.ov.p", "Driven directly by ChoiceHandle<DemoTab> with zero manual DOM listeners.".asSignal, tone = TextTone.Secondary)
                    }
                    DemoTab.Telemetry -> column("tab.telemetry", gap = Space.Xs) {
                        heading("tab.tel.h", level = 4, text = "Runtime Metrics Telemetry".asSignal)
                        text("tab.tel.p", "Signal updates patch only bound text/style nodes at O(signal) cost.".asSignal, tone = TextTone.Secondary)
                    }
                    DemoTab.Audit -> column("tab.audit", gap = Space.Xs) {
                        heading("tab.aud.h", level = 4, text = "Headless Audit Summary".asSignal)
                        text("tab.aud.p", "0 contract, contrast, landmark, or accessibility violations detected.".asSignal, tone = TextTone.Secondary)
                    }
                }
            }
        """.trimIndent(),
    ) {
        tabs(
            id = "comp.tabs.demo",
            handle = c.demoTabs,
            label = "Inspect Workspace Panels".asSignal,
            panelTone = SurfaceTone.Surface2.asSignal,
        ) { tab ->
            when (tab) {
                DemoTab.Overview -> column("comp.tab.overview", gap = Space.Xs) {
                    heading("comp.tab.overview.h", level = 4, text = "Contract Overview Panel".asSignal)
                    text("comp.tab.overview.p", "Driven directly by ChoiceHandle<DemoTab> with automatic aria-selected and tabpanel linking.".asSignal, tone = TextTone.Secondary, tag = "p")
                }

                DemoTab.Telemetry -> column("comp.tab.telemetry", gap = Space.Xs) {
                    heading("comp.tab.telemetry.h", level = 4, text = "Runtime Metrics Telemetry".asSignal)
                    text("comp.tab.telemetry.p", "Signal updates patch only bound text/style nodes at O(signal) cost without VDOM diffing.".asSignal, tone = TextTone.Secondary, tag = "p")
                }

                DemoTab.Audit -> column("comp.tab.audit", gap = Space.Xs) {
                    heading("comp.tab.audit.h", level = 4, text = "Headless Audit Summary".asSignal)
                    text("comp.tab.audit.p", "0 contract, contrast, landmark, or accessibility violations detected.".asSignal, tone = TextTone.Secondary, tag = "p")
                }
            }
        }
    }

    // 5. splitPane
    galleryCard(
        id = "comp.splitpane",
        store = store,
        category = GalleryCategory.NavigationAndShells,
        title = "splitPane",
        module = ":blok-components",
        handleSpec = "detailOpen: Signal<Boolean>?, minPaneWidth: LengthToken = Rem(20.0)",
        htmlSemantics = "Intrinsic flex-wrap two-pane region with primary container + optional inspector <aside>",
        description = "Adaptive master/detail container that renders primary and detail panes side-by-side when space allows and wraps cleanly without horizontal overflow on narrow screens. Bind `detailOpen` to a `BooleanFieldHandle` signal to toggle the inspector.",
        guardrails = "Uses rem-based `minPaneWidth` and logical gap tokens — avoids brittle `vw` breakpoints or `overflow: hidden` clipping.",
        badgeTone = BadgeTone.Neutral,
        keywords = "splitPane master detail inspector sidebar toggle aside",
        kotlinDsl = """
            column(id = "split.preview", gap = Space.Sm) {
                switchToggle("split.sw", c.splitDetailToggle, label = "Show detail inspector pane".asSignal)
                splitPane(
                    id = "demo.splitpane",
                    primaryLabel = "SplitPane primary workspace".asSignal,
                    detailLabel = "SplitPane detail inspector".asSignal,
                    detailOpen = store.splitDetailOpen,
                    minPaneWidth = Rem(15.0),
                    primary = {
                        column("split.pri", gap = Space.Xs) {
                            heading("split.pri.h", level = 4, text = "Primary Queue Pane".asSignal)
                            text("split.pri.p", "Automatically expands to fill full width when the inspector is closed.".asSignal, tone = TextTone.Secondary)
                        }
                    },
                    detail = {
                        column("split.det", gap = Space.Xs) {
                            heading("split.det.h", level = 4, text = "Inspector Pane".asSignal)
                            text("split.det.p", "Wraps below primary pane automatically when container narrows.".asSignal, tone = TextTone.Secondary)
                        }
                    },
                )
            }
        """.trimIndent(),
    ) {
        column(id = "comp.splitpane.col", gap = Space.Sm) {
            switchToggle("comp.split.sw", c.splitDetailToggle, label = "Show detail inspector pane".asSignal)
            splitPane(
                id = "comp.splitpane.demo",
                primaryLabel = "SplitPane primary workspace".asSignal,
                detailLabel = "SplitPane detail inspector".asSignal,
                detailOpen = store.splitDetailOpen,
                minPaneWidth = Rem(15.0),
                primary = {
                    column("comp.split.pri", gap = Space.Xs) {
                        heading("comp.split.pri.h", level = 4, text = "Primary Queue Pane".asSignal)
                        text(
                            id = "comp.split.pri.p",
                            content = store.splitDetailOpen.map { open ->
                                if (open) "Inspector open beside primary pane (or stacked below on narrow screens)."
                                else "Inspector hidden — primary pane expands smoothly."
                            },
                            tone = TextTone.Secondary,
                            tag = "p",
                        )
                    }
                },
                detail = {
                    column("comp.split.det", gap = Space.Xs) {
                        heading("comp.split.det.h", level = 4, text = "Inspector Pane".asSignal)
                        text(
                            id = "comp.split.det.p",
                            content = "Semantic <aside> wrapped alongside the primary content region.".asSignal,
                            tone = TextTone.Secondary,
                            tag = "p",
                        )
                    }
                },
            )
        }
    }

    // 6. drawerSheet
    galleryCard(
        id = "comp.drawer",
        store = store,
        category = GalleryCategory.NavigationAndShells,
        title = "drawerSheet",
        module = ":blok-components",
        handleSpec = "handle: OverlayHandle<I>, closeAction: ActionHandle<I>?, placement: DrawerPlacement",
        htmlSemantics = "Native modal <dialog> anchored with logical inset properties (End / Start / Bottom)",
        description = "Slide-over sheet built on `:blok-primitives` `dialog`. Choose `End`, `Start`, or `Bottom` placement and click **Open drawerSheet** to inspect logical edge anchoring, Escape/backdrop dismissal, and focus trapping.",
        guardrails = "Top-layer `<dialog>` eliminates fragile `z-index` wars; closedBy='any' + OverlayHandle guarantees Escape/backdrop clicks commit cleanly back to Chronicle.",
        badgeTone = BadgeTone.Info,
        keywords = "drawerSheet slide over sheet placement end start bottom modal dialog overlay",
        kotlinDsl = """
            column(id = "drawer.preview", gap = Space.Sm) {
                row(id = "drawer.controls", gap = Space.Sm, wrap = true, align = FlexAlign.Center) {
                    choiceGroup("drawer.place", c.drawerPlacement, label = "Placement".asSignal)
                    button("drawer.open", c.openDrawerBtn, label = "Open drawerSheet".asSignal, variant = ButtonVariant.Primary.asSignal)
                }
                drawerSheet(
                    id = "demo.drawer",
                    handle = c.drawerOverlay,
                    title = "Edge-Docked Drawer Sheet".asSignal,
                    subtitle = "Logical End / Start / Bottom placement without z-index wars".asSignal,
                    placement = store.drawerPlacement.currentUntracked(),
                    closeAction = c.closeDrawerBtn,
                    footer = { text("drawer.ftr", "Footer slot · Escape or backdrop closes via OverlayHandle".asSignal, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption) },
                ) {
                    text("drawer.body", "Body content rendered inside Elevated OKLCH surface.".asSignal, tag = "p")
                }
            }
        """.trimIndent(),
    ) {
        column(id = "comp.drawer.col", gap = Space.Sm) {
            row(id = "comp.drawer.controls", gap = Space.Sm, wrap = true, align = FlexAlign.Center) {
                choiceGroup("comp.drawer.place", c.drawerPlacement, label = "Placement".asSignal)
                button("comp.drawer.open.btn", c.openDrawerBtn, label = "Open drawerSheet".asSignal, variant = ButtonVariant.Primary.asSignal)
            }
            drawerSheet(
                id = "comp.drawer.demo",
                handle = c.drawerOverlay,
                title = "Edge-Docked Drawer Sheet".asSignal,
                subtitle = "Logical placement controlled by ChoiceHandle<DrawerPlacement>".asSignal,
                placement = store.drawerPlacement.currentUntracked(),
                closeAction = c.closeDrawerBtn,
                footer = {
                    text("comp.drawer.ftr", "Press Escape or click backdrop to close cleanly.".asSignal, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
                },
            ) {
                text(
                    id = "comp.drawer.body",
                    content = store.drawerPlacement.map { "Currently docked to DrawerPlacement.${it.name} edge in top-layer <dialog>." },
                    tone = TextTone.Secondary,
                    tag = "p",
                )
            }
        }
    }
}

private fun TopologyScope.renderDataAndCollectionComponentCards(
    store: GalleryStore,
    c: GalleryContract,
) {
    // 7. dataTable
    galleryCard(
        id = "comp.datatable",
        store = store,
        category = GalleryCategory.DataAndCollections,
        title = "dataTable",
        module = ":blok-components",
        handleSpec = "handle: ListHandle<T, ItemC>, sortHandle: ChoiceHandle<SortCol, I>, emptyContent with ActionHandle",
        htmlSemantics = "<table><caption><thead><tr><th scope=\"col\" aria-sort><tbody> keyed rows + per-row ActionHandle",
        description = "Contract-driven structured table supporting clickable sortable column headers, reactive row identity via `keyed`, per-row `ItemC` action buttons (`Toggle Health`), and a built-in `emptyState` slot when rows are filtered out.",
        guardrails = "Requires `<caption>`, proper `<th scope=\"col\">`, `aria-sort` synchronization, and explicit recovery button inside `emptyContent` rather than blank screens.",
        badgeTone = BadgeTone.Info,
        keywords = "dataTable table sortable columns per-row contract emptyState keyed",
        kotlinDsl = """
            column(id = "table.preview", gap = Space.Sm) {
                row(id = "table.controls", gap = Space.Sm, wrap = true, align = FlexAlign.Center) {
                    button("table.dir", c.toggleSortDir, label = store.tableSortDirection.map { "Direction: " + it.name }, variant = ButtonVariant.Secondary.asSignal)
                    switchToggle("table.empty.sw", c.tableEmptyToggle, label = "Simulate empty rows".asSignal)
                }
                dataTable(
                    id = "demo.datatable",
                    caption = "Production Edge Services — sortable & row-actionable".asSignal,
                    handle = c.dataTableRows,
                    sortHandle = c.tableSortChoice,
                    sortDirection = store.tableSortDirection,
                    emptyContent = {
                        emptyState(
                            id = "demo.datatable.empty",
                            title = "No matching services".asSignal,
                            description = constSignal("Simulated empty result set — click Restore Sample Rows."),
                            primaryAction = c.tableRestoreRows,
                            primaryLabel = "Restore Sample Rows".asSignal,
                            headingLevel = 4,
                        )
                    },
                    columns = listOf(
                        DataTableColumn.text("name", "Service".asSignal, sortable = true, sortKey = "name") { it.name },
                        DataTableColumn.text("region", "Region".asSignal) { it.region },
                        DataTableColumn.text("latency", "p99 Latency".asSignal, align = CellAlign.End, sortable = true, sortKey = "latency") { "${'$'}{it.latencyMs}ms" },
                        DataTableColumn.custom("health", "Status".asSignal, sortable = true, sortKey = "status") { item, _ ->
                            statusBadge("${'$'}{id}.badge", item.map { it.status }, tone = BadgeTone.Success.asSignal)
                        },
                        DataTableColumn.custom("act", "Action".asSignal, align = CellAlign.End) { item, rowContract ->
                            button("${'$'}{id}.toggle", rowContract.toggleHealth, label = item.map { if (it.healthy) "Degrade" else "Recover" }, variant = ButtonVariant.Ghost.asSignal)
                        },
                    ),
                )
            }
        """.trimIndent(),
    ) {
        column(id = "comp.datatable.col", gap = Space.Sm) {
            row(id = "comp.datatable.controls", gap = Space.Sm, wrap = true, align = FlexAlign.Center) {
                button(
                    id = "comp.datatable.dir.btn",
                    handle = c.toggleSortDir,
                    label = store.tableSortDirection.map { "Sort direction: ${it.name}" },
                    variant = ButtonVariant.Secondary.asSignal,
                )
                switchToggle("comp.datatable.empty.sw", c.tableEmptyToggle, label = "Simulate empty state".asSignal)
            }
            dataTable(
                id = "comp.datatable.demo",
                caption = "Production Edge Services — click sortable headers or per-row Toggle Health".asSignal,
                handle = c.dataTableRows,
                sortHandle = c.tableSortChoice,
                sortDirection = store.tableSortDirection,
                emptyContent = {
                    emptyState(
                        id = "comp.datatable.empty",
                        title = "No matching services".asSignal,
                        description = constSignal("Empty state slot rendered inside dataTable when ListHandle emits zero rows."),
                        primaryAction = c.tableRestoreRows,
                        primaryLabel = "Restore Sample Rows".asSignal,
                        headingLevel = 4,
                    )
                },
                columns = listOf(
                    DataTableColumn.text("name", "Service".asSignal, sortable = true, sortKey = "name") { it.name },
                    DataTableColumn.text("region", "Region".asSignal) { it.region },
                    DataTableColumn.text("latency", "Latency".asSignal, align = CellAlign.End, sortable = true, sortKey = "latency") { "${it.latencyMs}ms" },
                    DataTableColumn.custom("status", "Status".asSignal, sortable = true, sortKey = "status") { item, _ ->
                        statusBadge(
                            id = "$id.badge",
                            label = item.map { it.status },
                            tone = BadgeTone.Info.asSignal,
                        )
                    },
                    DataTableColumn.custom("action", "Row Action".asSignal, align = CellAlign.End) { item, rowContract ->
                        button(
                            id = "$id.toggle",
                            handle = rowContract.toggleHealth,
                            label = item.map { if (it.healthy) "Mark Degraded" else "Recover" },
                            variant = ButtonVariant.Ghost.asSignal,
                        )
                    },
                ),
            )
        }
    }

    // 8. paginationBar
    galleryCard(
        id = "comp.pagination",
        store = store,
        category = GalleryCategory.DataAndCollections,
        title = "paginationBar",
        module = ":blok-components",
        handleSpec = "summary: ReadoutHandle<T>, prevAction/nextAction: ActionHandle<I>, pageSizeHandle: ChoiceHandle<Int, I>",
        htmlSemantics = "<nav aria-label> wrapping reactive range readout + guarded Previous/Next buttons + <select>",
        description = "Bounded dataset pager whose `Previous` and `Next` buttons auto-disable via `SimulatedGuard` at page boundaries (page 1 and last page) while updating page range readout live.",
        guardrails = "Distinct `ariaLabel`, touch-target safe buttons, and guard-derived disabled states prevent off-by-one negative or overflow page intents.",
        badgeTone = BadgeTone.Neutral,
        keywords = "paginationBar paging previous next page size readout guard",
        kotlinDsl = """
            paginationBar(
                id = "demo.pagination",
                summary = c.paginationReadout,
                prevAction = c.prevPageAction,
                nextAction = c.nextPageAction,
                pageSizeHandle = c.pageSizeChoice,
                ariaLabel = "Dataset pagination".asSignal,
            )
        """.trimIndent(),
    ) {
        paginationBar(
            id = "comp.pagination.demo",
            summary = c.paginationReadout,
            prevAction = c.prevPageAction,
            nextAction = c.nextPageAction,
            pageSizeHandle = c.pageSizeChoice,
            ariaLabel = "Dataset pagination".asSignal,
        )
    }

    // 9. emptyState
    galleryCard(
        id = "comp.emptystate",
        store = store,
        category = GalleryCategory.DataAndCollections,
        title = "emptyState",
        module = ":blok-components",
        handleSpec = "title: Signal<String>, description: Signal<String>, primaryAction: ActionHandle<I>?, icon: TopologyScope.() -> Unit",
        htmlSemantics = "Centered surface with optional icon + heading + copy + primary/secondary ActionHandle CTAs",
        description = "Consistent zero-data recovery view with accessible vector graphic, reactive explanatory message, and contract-bound CTA button so users always have a clear next action.",
        guardrails = "Supports configurable `headingLevel` (level = 4 inside cards) so heading hierarchy never skips ranks when mounted standalone or inside `dataTable`.",
        badgeTone = BadgeTone.Neutral,
        keywords = "emptyState blank slate zero data recovery cta svg",
        kotlinDsl = """
            emptyState(
                id = "demo.emptystate",
                title = "No Incident Alerts Queued".asSignal,
                description = store.emptyStateStatus,
                primaryAction = c.emptyStateRecoverBtn,
                primaryLabel = "Trigger Recovery Sync".asSignal,
                headingLevel = 4,
                icon = {
                    svg(id = "demo.empty.icon", viewBox = "0 0 24 24", inlineSize = Px(32), blockSize = Px(32)) {
                        circle(cx = "12", cy = "12", r = "9", stroke = "currentColor", strokeWidth = "1.75", fill = "none")
                        path(d = "M9 12l2 2 4-4", stroke = "currentColor", strokeWidth = "1.75", fill = "none")
                    }
                },
            )
        """.trimIndent(),
    ) {
        emptyState(
            id = "comp.emptystate.standalone",
            title = "No Incident Alerts Queued".asSignal,
            description = store.emptyStateStatus,
            primaryAction = c.emptyStateRecoverBtn,
            primaryLabel = "Trigger Recovery Sync".asSignal,
            headingLevel = 4,
            icon = {
                svg(id = "comp.empty.svg", viewBox = "0 0 24 24", inlineSize = Px(32), blockSize = Px(32)) {
                    circle(cx = "12", cy = "12", r = "9", stroke = "currentColor", strokeWidth = "1.75", fill = "none")
                    path(d = "M9 12l2 2 4-4", stroke = "currentColor", strokeWidth = "1.75", fill = "none")
                }
            },
        )
    }

    // 10. filterChipBar
    galleryCard(
        id = "comp.filterchips",
        store = store,
        category = GalleryCategory.DataAndCollections,
        title = "filterChipBar",
        module = ":blok-components",
        handleSpec = "handle: ListHandle<T, ItemC>, labelOf, removeActionOf, clearAllAction: ActionHandle<I>",
        htmlSemantics = "<div role=\"region\" aria-label> wrapping keyed removable filter tag buttons + Clear All button",
        description = "Interactive tag bar for active search/table filters. Each chip binds an item-scoped `remove` `ActionHandle`; clicking **Clear all** resets the `ListHandle`, and the **Restore Default Filters** button repopulates them.",
        guardrails = "Preserves DOM identity per filter ID via `keyed` and uses accessible touch-target sizes for dismiss icons.",
        badgeTone = BadgeTone.Neutral,
        keywords = "filterChipBar chips tags remove clear filter ListHandle",
        kotlinDsl = """
            column(id = "chips.preview", gap = Space.Sm) {
                row(id = "chips.bar", gap = Space.Sm, wrap = true, align = FlexAlign.Center) {
                    button("chips.restore", c.restoreFilterTags, label = "Restore Default Filters".asSignal, variant = ButtonVariant.Secondary.asSignal)
                    text("chips.count", store.activeFilterTags.map { "${'$'}{it.size} active filters" }, tone = TextTone.Muted, emphasis = TextEmphasis.Caption)
                }
                filterChipBar(
                    id = "demo.filterchips",
                    handle = c.filterTagList,
                    labelOf = { it.label },
                    removeActionOf = { it.remove },
                    toneOf = { tag ->
                        when (tag.tone) {
                            "Success" -> BadgeTone.Success
                            "Warning" -> BadgeTone.Warning
                            else -> BadgeTone.Info
                        }
                    },
                    clearAllAction = c.clearFilterTags,
                    ariaLabel = "Active service filters".asSignal,
                )
            }
        """.trimIndent(),
    ) {
        column(id = "comp.filterchips.col", gap = Space.Sm) {
            row(id = "comp.filterchips.actions", gap = Space.Sm, wrap = true, align = FlexAlign.Center) {
                button("comp.chips.restore.btn", c.restoreFilterTags, label = "Restore Default Filters".asSignal, variant = ButtonVariant.Secondary.asSignal)
                text(
                    id = "comp.chips.count",
                    content = store.activeFilterTags.map { "${it.size} active filter(s)" },
                    tone = TextTone.Muted,
                    emphasis = TextEmphasis.Caption,
                )
            }
            filterChipBar(
                id = "comp.filterchips.demo",
                handle = c.filterTagList,
                labelOf = { it.label },
                removeActionOf = { it.remove },
                toneOf = { tag ->
                    when (tag.tone) {
                        "Success" -> BadgeTone.Success
                        "Warning" -> BadgeTone.Warning
                        else -> BadgeTone.Info
                    }
                },
                clearAllAction = c.clearFilterTags,
                ariaLabel = "Active service filters".asSignal,
            )
        }
    }

    // 11. statusBadge & progressBar
    galleryCard(
        id = "comp.badge.progress",
        store = store,
        category = GalleryCategory.DataAndCollections,
        title = "statusBadge & progressBar",
        module = ":blok-components",
        handleSpec = "tone: Signal<BadgeTone>, value: Signal<Int>, max: Signal<Int>",
        htmlSemantics = "Status pill <span> badges + labeled native <progress value max> with reactive % readout",
        description = "Semantic status pills paired with Blok's reactive `<progress>` bar. Notice how `BadgeTone` resolves OKLCH surface background, border, and foreground ink colors automatically across Light/Dark themes and all presets.",
        guardrails = "Guaranteed contrast-safe text over every tone fill without hand-tuned hex values.",
        badgeTone = BadgeTone.Success,
        keywords = "statusBadge badge pill tone progressBar meter percent",
        kotlinDsl = """
            column(id = "bp.preview", gap = Space.Sm) {
                row(id = "bp.badges", gap = Space.Xs, wrap = true) {
                    statusBadge("b.neutral", "Neutral".asSignal, tone = BadgeTone.Neutral.asSignal)
                    statusBadge("b.info", "Info".asSignal, tone = BadgeTone.Info.asSignal)
                    statusBadge("b.success", "Success".asSignal, tone = BadgeTone.Success.asSignal)
                    statusBadge("b.warning", "Warning".asSignal, tone = BadgeTone.Warning.asSignal)
                    statusBadge("b.danger", "Danger".asSignal, tone = BadgeTone.Danger.asSignal)
                }
                progressBar(
                    id = "demo.progressbar",
                    label = "Deployment Rollout Completion".asSignal,
                    value = store.entityProgress,
                    max = 100.asSignal,
                    tone = BadgeTone.Info.asSignal,
                )
            }
        """.trimIndent(),
    ) {
        column(id = "comp.badge.progress.col", gap = Space.Sm) {
            row(id = "comp.badges.row", gap = Space.Xs, wrap = true) {
                statusBadge("comp.badge.neutral", "Neutral".asSignal, tone = BadgeTone.Neutral.asSignal)
                statusBadge("comp.badge.info", "Info".asSignal, tone = BadgeTone.Info.asSignal)
                statusBadge("comp.badge.success", "Success".asSignal, tone = BadgeTone.Success.asSignal)
                statusBadge("comp.badge.warning", "Warning".asSignal, tone = BadgeTone.Warning.asSignal)
                statusBadge("comp.badge.danger", "Danger".asSignal, tone = BadgeTone.Danger.asSignal)
            }
            progressBar(
                id = "comp.progressbar.demo",
                label = "Rollout Progress (updates when Advance Canary is clicked below)".asSignal,
                value = store.entityProgress,
                max = 100.asSignal,
                tone = BadgeTone.Info.asSignal,
            )
        }
    }

    // 12. metricCard & statStrip
    galleryCard(
        id = "comp.metrics",
        store = store,
        category = GalleryCategory.DataAndCollections,
        title = "metricCard & statStrip",
        module = ":blok-components",
        handleSpec = "items: List<StatItem>, value/detail/badgeText: Signal<String>",
        htmlSemantics = "Responsive flex/grid strip of KPI surfaces with optional statusBadge",
        description = "Executive telemetry displays: `statStrip` arranges a row of compact `StatItem` KPIs side-by-side, while `metricCard` gives a single focal metric extra padding, a live status pill, and detail caption.",
        guardrails = "Typography scale (`Display` / `Caption`), tabular spacing, and OKLCH tones remain consistent across presets.",
        badgeTone = BadgeTone.Info,
        keywords = "metricCard statStrip kpi telemetry dashboard",
        kotlinDsl = """
            column(id = "metrics.preview", gap = Space.Sm) {
                statStrip(
                    id = "demo.statstrip",
                    items = listOf(
                        StatItem("s1", "Active Bundles".asSignal, constSignal("3 targets"), constSignal("JVM · JS · Wasm"), BadgeTone.Info.asSignal),
                        StatItem("s2", "Contract Parity".asSignal, constSignal("100%"), constSignal("0 unbound handles"), BadgeTone.Success.asSignal),
                        StatItem("s3", "Blocked Invariants".asSignal, constSignal("1"), constSignal("Prod safety lock"), BadgeTone.Warning.asSignal),
                    ),
                )
                metricCard(
                    id = "demo.metric",
                    label = "Edge Hydration Latency (p95)".asSignal,
                    value = constSignal("14.2 ms"),
                    detail = constSignal("Zero VDOM diff overhead"),
                    badgeText = constSignal("Nominal"),
                    badgeTone = BadgeTone.Success.asSignal,
                )
            }
        """.trimIndent(),
    ) {
        column(id = "comp.metrics.col", gap = Space.Sm) {
            text("comp.statstrip.cap", "statStrip — multi-metric strip:".asSignal, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
            statStrip(
                id = "comp.statstrip.demo",
                items = listOf(
                    StatItem("s1", "Active Bundles".asSignal, constSignal("3 targets"), constSignal("JVM · JS · Wasm"), BadgeTone.Info.asSignal),
                    StatItem("s2", "Contract Parity".asSignal, constSignal("100%"), constSignal("0 unbound handles"), BadgeTone.Success.asSignal),
                    StatItem("s3", "Blocked Invariants".asSignal, constSignal("1"), constSignal("Prod safety lock"), BadgeTone.Warning.asSignal),
                ),
            )
            text("comp.metric.cap", "metricCard — single spotlight metric with live badge:".asSignal, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
            metricCard(
                id = "comp.metric.demo",
                label = "Edge Hydration Latency (p95)".asSignal,
                value = constSignal("14.2 ms"),
                detail = constSignal("Zero VDOM diff · O(signal) direct DOM patches"),
                badgeText = constSignal("Nominal"),
                badgeTone = BadgeTone.Success.asSignal,
            )
        }
    }

    // 13. entityCard & workstreamCard
    galleryCard(
        id = "comp.entity.workstream",
        store = store,
        category = GalleryCategory.DataAndCollections,
        title = "entityCard & workstreamCard",
        module = ":blok-components",
        handleSpec = "primaryAction: ActionHandle<I>, secondaryAction: ActionHandle<I>?, progress: Signal<Int>",
        htmlSemantics = "Bordered <section> card with heading, statusBadge, progressBar, and contract-bound footer buttons",
        description = "High-leverage domain cards combining title, subtitle, reactive `statusBadge`, inline `progressBar`, and up to two `ActionHandle` buttons (`Advance` / `Reset`). `workstreamCard` specializes `entityCard` for progress-tracked streams.",
        guardrails = "Buttons inherit `SimulatedGuard` disabling automatically when progress reaches 100%.",
        badgeTone = BadgeTone.Success,
        keywords = "entityCard workstreamCard deployment progress actions",
        kotlinDsl = """
            column(id = "ew.preview", gap = Space.Sm) {
                entityCard(
                    id = "demo.entity",
                    title = "Release Pipeline v2.4".asSignal,
                    subtitle = "Edge Envoy & WasmJS rollouts".asSignal,
                    statusLabel = store.entityStatusLabel,
                    statusTone = BadgeTone.Info.asSignal,
                    progress = store.entityProgress,
                    primaryAction = c.entityAdvanceAction,
                    primaryLabel = "Advance Rollout (+15%)".asSignal,
                    secondaryAction = c.entityResetAction,
                    secondaryLabel = "Reset Rollout".asSignal,
                    headingLevel = 4,
                )
                workstreamCard(
                    id = "demo.workstream",
                    title = "Accessibility Sweep".asSignal,
                    subtitle = "APCA contrast & landmark invariants".asSignal,
                    statusLabel = store.workstreamStatusLabel,
                    statusTone = BadgeTone.Success.asSignal,
                    progress = store.workstreamProgress,
                    primaryAction = c.workstreamAdvanceAction,
                    primaryLabel = "Step Workstream (+20%)".asSignal,
                )
            }
        """.trimIndent(),
    ) {
        column(id = "comp.entity.workstream.col", gap = Space.Sm) {
            entityCard(
                id = "comp.entity.demo",
                title = "Release Pipeline v2.4".asSignal,
                subtitle = "Edge Envoy & WasmJS rollouts (entityCard)".asSignal,
                statusLabel = store.entityStatusLabel,
                statusTone = BadgeTone.Info.asSignal,
                progress = store.entityProgress,
                primaryAction = c.entityAdvanceAction,
                primaryLabel = "Advance Rollout (+15%)".asSignal,
                secondaryAction = c.entityResetAction,
                secondaryLabel = "Reset Rollout".asSignal,
                headingLevel = 4,
            )
            workstreamCard(
                id = "comp.workstream.demo",
                title = "Accessibility Verification Workstream".asSignal,
                subtitle = "APCA contrast & landmark invariants (workstreamCard)".asSignal,
                statusLabel = store.workstreamStatusLabel,
                statusTone = BadgeTone.Success.asSignal,
                progress = store.workstreamProgress,
                primaryAction = c.workstreamAdvanceAction,
                primaryLabel = "Step Workstream (+20%)".asSignal,
            )
        }
    }

    // 14. descriptionCard & keyValueGrid
    galleryCard(
        id = "comp.description",
        store = store,
        category = GalleryCategory.DataAndCollections,
        title = "descriptionCard & keyValueGrid",
        module = ":blok-components",
        handleSpec = "items: List<KeyValueItem<I>> (text() + copyable() covariant factory mix)",
        htmlSemantics = "<section> + <dl> (<dt> label / <dd> value + disambiguated Copy button)",
        description = "Structured metadata inspection card backed by `keyValueGrid` (`<dl>` definition list). Each `KeyValueItem` can attach its own `copyAction`; SemanticAuditor ensures identical `'Copy'` labels are disambiguated by row context.",
        guardrails = "SemanticAuditor validates accessible naming on repeated Copy buttons (`aria-label` or `copyLabel` differentiation) via `a11y.disambiguated-actions`.",
        badgeTone = BadgeTone.Neutral,
        keywords = "descriptionCard keyValueGrid definition list dl dt dd copy metadata",
        kotlinDsl = """
            column(id = "desc.preview", gap = Space.Sm) {
                descriptionCard(
                    id = "demo.description",
                    title = "Cluster Runtime Metadata".asSignal,
                    subtitle = "Semantic <dl> keyValueGrid with disambiguated copy handles".asSignal,
                    columns = 2,
                    headingLevel = 4,
                    badgeText = constSignal("Verified"),
                    badgeTone = BadgeTone.Success.asSignal,
                    items = listOf(
                        KeyValueItem.copyable("cluster", "Cluster ID".asSignal, constSignal("aegis-prod-01"), copyAction = c.copyClusterId, copyLabel = "Copy Cluster ID".asSignal, emphasis = TextEmphasis.Code),
                        KeyValueItem.copyable("sha", "Release SHA".asSignal, constSignal("9f4b2c1"), copyAction = c.copyCommitSha, copyLabel = "Copy SHA".asSignal, emphasis = TextEmphasis.Code),
                        KeyValueItem.text("runtime", "Runtime".asSignal, constSignal("Blok V2 WasmJS + SSR"), emphasis = TextEmphasis.Body),
                        KeyValueItem.text("region", "Region".asSignal, constSignal("us-east-1 (Multi-AZ)"), emphasis = TextEmphasis.Body),
                    ),
                )
                text(
                    id = "desc.copied",
                    content = store.lastCopiedField,
                    tone = TextTone.Secondary,
                    emphasis = TextEmphasis.Caption,
                )
            }
        """.trimIndent(),
    ) {
        column(id = "comp.description.col", gap = Space.Sm) {
            descriptionCard(
                id = "comp.desccard.demo",
                title = "Cluster Runtime Metadata".asSignal,
                subtitle = "Rendered with descriptionCard + underlying keyValueGrid (<dl>)".asSignal,
                columns = 2,
                headingLevel = 4,
                badgeText = constSignal("Verified"),
                badgeTone = BadgeTone.Success.asSignal,
                items = listOf(
                    KeyValueItem.copyable("cluster", "Cluster ID".asSignal, constSignal("aegis-prod-01"), copyAction = c.copyClusterId, copyLabel = "Copy Cluster ID".asSignal, emphasis = TextEmphasis.Code),
                    KeyValueItem.copyable("sha", "Release SHA".asSignal, constSignal("9f4b2c1"), copyAction = c.copyCommitSha, copyLabel = "Copy SHA".asSignal, emphasis = TextEmphasis.Code),
                    KeyValueItem.text("runtime", "Runtime".asSignal, constSignal("Blok V2 WasmJS + SSR"), emphasis = TextEmphasis.Body),
                    KeyValueItem.text("region", "Region".asSignal, constSignal("us-east-1 (Multi-AZ)"), emphasis = TextEmphasis.Body),
                ),
            )
            text(
                id = "comp.desccard.status",
                content = store.lastCopiedField,
                tone = TextTone.Secondary,
                emphasis = TextEmphasis.Caption,
                tag = "p",
            )
        }
    }

    // 15. stepper & wizardHeader
    galleryCard(
        id = "comp.stepper.wizard",
        store = store,
        category = GalleryCategory.DataAndCollections,
        title = "stepper & wizardHeader",
        module = ":blok-components",
        handleSpec = "steps: List<StepItem<Step>>, stepHandle: ChoiceHandle<Step, I> (or ReadoutHandle<Step>)",
        htmlSemantics = "<nav aria-label><ol> ordered step list with StepStatus (Complete/Current/Blocked/Upcoming) + selector",
        description = "Multi-step workflow trackers driven by `StepItem<Step>`. Notice step 3 (`Canary Rollout`) in `stepper` listens reactively to the safety lock (`store.guardLocked`) and flips between `StepStatus.Blocked` and `StepStatus.Current`.",
        guardrails = "Distinct nav `ariaLabel` on `stepper` and `wizardHeader`; uses ordinal `<ol>` semantics so screen readers announce step count and completion state.",
        badgeTone = BadgeTone.Info,
        keywords = "stepper wizardHeader steps workflow progress blocked stepstatus",
        kotlinDsl = """
            column(id = "sw.preview", gap = Space.Md) {
                stepper(
                    id = "demo.stepper",
                    steps = releaseStepItems(store.guardLocked),
                    stepHandle = c.releaseStepperChoice,
                    ariaLabel = "Release pipeline steps".asSignal,
                )
                wizardHeader(
                    id = "demo.wizard",
                    title = "Provisioning Wizard".asSignal,
                    subtitle = "Toggle stages below — read-only or interactive ChoiceHandle mode".asSignal,
                    steps = wizardStageItems(),
                    stepHandle = c.wizardStageChoice,
                    navAriaLabel = "Provisioning wizard steps".asSignal,
                    headingLevel = 4,
                )
            }
        """.trimIndent(),
    ) {
        column(id = "comp.stepper.wizard.col", gap = Space.Md) {
            text("comp.stepper.cap", "stepper — reactive release pipeline (toggle Lock Guard in button section to unblock Canary):".asSignal, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
            stepper(
                id = "comp.stepper.demo",
                steps = releaseStepItems(store.guardLocked),
                stepHandle = c.releaseStepperChoice,
                ariaLabel = "Release pipeline steps".asSignal,
            )
            text("comp.wizard.cap", "wizardHeader — header + ordered stage strip:".asSignal, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
            wizardHeader(
                id = "comp.wizard.demo",
                title = "Cluster Provisioning Wizard".asSignal,
                subtitle = "Step progression controlled by ChoiceHandle<WizardStage>".asSignal,
                steps = wizardStageItems(),
                stepHandle = c.wizardStageChoice,
                navAriaLabel = "Provisioning wizard steps".asSignal,
                headingLevel = 4,
            )
        }
    }

    // 16. timelineFeed & activityLog
    galleryCard(
        id = "comp.timeline",
        store = store,
        category = GalleryCategory.DataAndCollections,
        title = "timelineFeed & activityLog",
        module = ":blok-components",
        handleSpec = "entries: List<TimelineEntry> (with optional diffSnippet + actorTone)",
        htmlSemantics = "<section> + chronological <ol><li> cards with actor badge, timestamp, and <pre><code>",
        description = "Structured audit and activity log feeds for Chronicle mutations, agent actions, and PR/config diffs. `activityLog` provides an opinionated audit-log preset over `timelineFeed`.",
        guardrails = "Enforces clean heading progression inside cards (`headingLevel = 4`) and safe monospace `<pre><code>` rendering without innerHTML injection.",
        badgeTone = BadgeTone.Neutral,
        keywords = "timelineFeed activityLog audit history log diffSnippet",
        kotlinDsl = """
            column(id = "tl.preview", gap = Space.Md) {
                timelineFeed(
                    id = "demo.timeline",
                    title = "Deployment Timeline".asSignal,
                    headingLevel = 4,
                    entries = listOf(
                        TimelineEntry(
                            id = "tl-1",
                            timestamp = "12:04:18 UTC".asSignal,
                            actor = "Chronicle".asSignal,
                            actorTone = BadgeTone.Info.asSignal,
                            title = "Committed rev #42: theme preset switched".asSignal,
                            detail = "Surgical DOM mount patched CSS tokens without remounting.".asSignal,
                        ),
                        TimelineEntry(
                            id = "tl-2",
                            timestamp = "12:04:19 UTC".asSignal,
                            actor = "SemanticAuditor".asSignal,
                            actorTone = BadgeTone.Success.asSignal,
                            title = "Zero contrast & contract violations".asSignal,
                            diffSnippet = "+ APCA Lc >= 60 verified across all surfaces\n- 0 orphaned ActionHandles".asSignal,
                        ),
                    ),
                )
                activityLog(
                    id = "demo.activity",
                    title = "Audit Log".asSignal,
                    headingLevel = 4,
                    entries = listOf(
                        TimelineEntry(
                            id = "act-1",
                            timestamp = "12:04:20 UTC".asSignal,
                            actor = "McpAgent".asSignal,
                            actorTone = BadgeTone.Warning.asSignal,
                            title = "Dry-run simulation blocked PromoteToProd".asSignal,
                            detail = "Safety lock invariant rejected mutation cleanly.".asSignal,
                        ),
                    ),
                )
            }
        """.trimIndent(),
    ) {
        column(id = "comp.timeline.col", gap = Space.Md) {
            timelineFeed(
                id = "comp.timeline.demo",
                title = "Deployment Timeline (timelineFeed)".asSignal,
                headingLevel = 4,
                entries = listOf(
                    TimelineEntry(
                        id = "tl-1",
                        timestamp = "12:04:18 UTC".asSignal,
                        actor = "Chronicle".asSignal,
                        actorTone = BadgeTone.Info.asSignal,
                        title = "Committed rev #42: theme preset switched".asSignal,
                        detail = "Surgical DOM mount updated CSS custom properties without remounting inputs.".asSignal,
                    ),
                    TimelineEntry(
                        id = "tl-2",
                        timestamp = "12:04:19 UTC".asSignal,
                        actor = "SemanticAuditor".asSignal,
                        actorTone = BadgeTone.Success.asSignal,
                        title = "Zero contrast & contract violations".asSignal,
                        diffSnippet = "+ APCA Lc >= 60 verified across all surfaces\n- 0 orphaned ActionHandles".asSignal,
                    ),
                ),
            )
            activityLog(
                id = "comp.activity.demo",
                title = "Security Audit Stream (activityLog)".asSignal,
                headingLevel = 4,
                entries = listOf(
                    TimelineEntry(
                        id = "act-1",
                        timestamp = "12:04:20 UTC".asSignal,
                        actor = "McpAgent".asSignal,
                        actorTone = BadgeTone.Warning.asSignal,
                        title = "Dry-run blocked PromoteToProd".asSignal,
                        detail = "Safety lock invariant rejected commit before DOM update.".asSignal,
                    ),
                ),
            )
        }
    }
}

private fun TopologyScope.renderFeedbackAndModalComponentCards(
    store: GalleryStore,
    c: GalleryContract,
) {
    // 17. formCard & formSection
    galleryCard(
        id = "comp.formcard",
        store = store,
        category = GalleryCategory.FeedbackAndModals,
        title = "formCard & formSection",
        module = ":blok-components",
        handleSpec = "handle: FormHandle<I>, submitAction/cancelAction: ActionHandle<I>, formSection inside HeadingSectionScope.AtH2",
        htmlSemantics = "Elevated card -> <form> -> <section> -> top Danger validation alertBanner + formSection + Submit/Cancel footer",
        description = "Opinionated form container wired to `FormHandle`. Automatically displays `SimulatedGuard` domain invariant violations in a top `alertBanner` and disables Submit when invalid. Clear the service name below to `< 3` characters to watch the banner appear live.",
        guardrails = "Type-checked `HeadingSectionScope.AtH2` forces child `formSection` calls to emit valid `<h3>` landmarks; prevents duplicate manual error-banner wiring.",
        badgeTone = BadgeTone.Warning,
        keywords = "formCard formSection validation summary simulatedGuard submit cancel",
        kotlinDsl = """
            column(id = "fc.preview", gap = Space.Sm) {
                formCard(
                    id = "demo.formcard",
                    handle = c.formCardHandle,
                    title = "Service Endpoint Configuration".asSignal,
                    description = "Clear Service Name below (< 3 chars) to trigger live validation banner.".asSignal,
                    submitAction = c.formCardSubmitAction,
                    submitLabel = "Save Configuration".asSignal,
                    cancelAction = c.formCardResetAction,
                    cancelLabel = "Reset Form".asSignal,
                ) {
                    formSection(
                        id = "demo.formcard.sec",
                        title = "Endpoint Identity".asSignal,
                        description = "Validated by DomainInvariant before commit.".asSignal,
                    ) {
                        textInput("fc.svc", c.formCardServiceName, label = "Service Name".asSignal)
                        textInput("fc.mail", c.formCardOwnerEmail, label = "Owner Email".asSignal, kind = InputKind.Email)
                    }
                }
                text("fc.saved", store.formCardSavedText, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
            }
        """.trimIndent(),
    ) {
        column(id = "comp.formcard.col", gap = Space.Sm) {
            formCard(
                id = "comp.formcard.demo",
                handle = c.formCardHandle,
                title = "Service Endpoint Configuration".asSignal,
                description = "Enter fewer than 3 characters in Service Name (or remove '@') to watch SimulatedGuard surface the top error banner.".asSignal,
                submitAction = c.formCardSubmitAction,
                submitLabel = "Save Configuration".asSignal,
                cancelAction = c.formCardResetAction,
                cancelLabel = "Reset Form".asSignal,
            ) {
                formSection(
                    id = "comp.formcard.sec",
                    title = "Endpoint Identity (formSection)".asSignal,
                    description = "Grouped fields inside phantom-typed HeadingSectionScope.".asSignal,
                ) {
                    textInput(
                        id = "comp.fc.service",
                        handle = c.formCardServiceName,
                        label = "Service Name".asSignal,
                    )
                    textInput(
                        id = "comp.fc.email",
                        handle = c.formCardOwnerEmail,
                        label = "Owner Email".asSignal,
                        kind = InputKind.Email,
                    )
                }
            }
            text(
                id = "comp.fc.status",
                content = store.formCardSavedText,
                tone = TextTone.Secondary,
                emphasis = TextEmphasis.Caption,
                tag = "p",
            )
        }
    }

    // 18. fieldRow & settingToggleCard
    galleryCard(
        id = "comp.fieldrow.setting",
        store = store,
        category = GalleryCategory.FeedbackAndModals,
        title = "fieldRow & settingToggleCard",
        module = ":blok-components",
        handleSpec = "fieldRow(handle: ChoiceHandle<T, I>) · settingToggleCard(handle: BooleanFieldHandle<I>)",
        htmlSemantics = "Responsive settings row with label/description column paired against a right-aligned select or switch",
        description = "Standardized horizontal configuration rows for Admin & Settings screens. `fieldRow` accepts any `ChoiceHandle` (or custom control slot), while `settingToggleCard` pairs explanatory copy with a `BooleanFieldHandle` switch.",
        guardrails = "Preserves readable line measure on descriptions while aligning controls on both wide and narrow screens without label clipping.",
        badgeTone = BadgeTone.Neutral,
        keywords = "fieldRow settingToggleCard settings row toggle switch select",
        kotlinDsl = """
            column(id = "settings.preview", gap = Space.Sm) {
                fieldRow(
                    id = "demo.fieldrow",
                    title = "Primary Deployment Region".asSignal,
                    description = "Target region for synchronous Chronicle hydration snapshots.".asSignal,
                    handle = c.formCardRegion,
                )
                settingToggleCard(
                    id = "demo.settingtoggle",
                    title = "Strict Invariant Mode".asSignal,
                    description = "Require zero ChaosExplorer failures before enabling deploy triggers.".asSignal,
                    handle = c.formCardStrictMode,
                )
            }
        """.trimIndent(),
    ) {
        column(id = "comp.fieldrow.setting.col", gap = Space.Sm) {
            fieldRow(
                id = "comp.fieldrow.demo",
                title = "Primary Deployment Region (fieldRow)".asSignal,
                description = "Two-column setting row automatically wrapping to vertical stack on narrow viewports.".asSignal,
                handle = c.formCardRegion,
            )
            settingToggleCard(
                id = "comp.settingtoggle.demo",
                title = "Strict Invariant Mode (settingToggleCard)".asSignal,
                description = "Require passing DomainInvariants on all handles before promoting.".asSignal,
                handle = c.formCardStrictMode,
            )
        }
    }

    // 19. alertBanner
    galleryCard(
        id = "comp.alertbanner",
        store = store,
        category = GalleryCategory.FeedbackAndModals,
        title = "alertBanner",
        module = ":blok-components",
        handleSpec = "title: Signal<String>, message: Signal<String>, tone: Signal<BadgeTone>",
        htmlSemantics = "Status Surface with tone-governed OKLCH fill + automatic role=\"alert\" (Danger) or role=\"status\"",
        description = "Inline callout banner across four semantic severities (`Info`, `Success`, `Warning`, `Danger`). Notice how `Danger` banners automatically receive `role=\"alert\"` for assistive technology urgency.",
        guardrails = "OKLCH surface/ink pairing enforces readable contrast ratios for both light and dark modes across every preset.",
        badgeTone = BadgeTone.Info,
        keywords = "alertBanner banner notice callout info success warning danger",
        kotlinDsl = """
            column(id = "alerts.preview", gap = Space.Xs) {
                alertBanner("al.info", "Info Banner".asSignal, "Chronicle checkpoint saved silently at revision #42.".asSignal, BadgeTone.Info.asSignal)
                alertBanner("al.success", "Success Banner".asSignal, "All target bundles passed WCAG AA and APCA Lc verification.".asSignal, BadgeTone.Success.asSignal)
                alertBanner("al.warning", "Warning Banner".asSignal, "Strict canary gate requires 20% minimum headroom.".asSignal, BadgeTone.Warning.asSignal)
                alertBanner("al.danger", "Danger Banner".asSignal, "Promote blocked: staging audit gate has not committed.".asSignal, BadgeTone.Danger.asSignal)
            }
        """.trimIndent(),
    ) {
        column(id = "comp.alertbanner.col", gap = Space.Xs) {
            alertBanner("comp.alert.info", "Info Banner".asSignal, "Chronicle checkpoint saved without losing DOM focus.".asSignal, BadgeTone.Info.asSignal)
            alertBanner("comp.alert.success", "Success Banner".asSignal, "All OKLCH surfaces passed WCAG AA and APCA Lc contrast checks.".asSignal, BadgeTone.Success.asSignal)
            alertBanner("comp.alert.warning", "Warning Banner".asSignal, "Strict canary gate active — review dry-run impact preview before promoting.".asSignal, BadgeTone.Warning.asSignal)
            alertBanner("comp.alert.danger", "Danger Banner (role=\"alert\")".asSignal, "Promote blocked: required staging verification gate incomplete.".asSignal, BadgeTone.Danger.asSignal)
        }
    }

    // 20. notificationRegion & toastStack
    galleryCard(
        id = "comp.notifications",
        store = store,
        category = GalleryCategory.FeedbackAndModals,
        title = "notificationRegion & toastStack",
        module = ":blok-components",
        handleSpec = "handle: ListHandle<ToastItem, ToastItemContract<I>>, politeness: LivePoliteness",
        htmlSemantics = "role=\"region\" + aria-live=\"polite\" wrapping keyed toast cards with per-item dismiss & undo handles",
        description = "Bounded notification stack synced to a `ListHandle<ToastItem>`. Trigger new Success, Warning, or Danger toasts below, then click individual **Undo** or **Dismiss** buttons backed by `ToastItemContract`.",
        guardrails = "Keeping toasts in `Chronicle` cells (never setTimeout DOM hacks) means async effect notifications stay deterministic under `AsyncChaosDriver`.",
        badgeTone = BadgeTone.Success,
        keywords = "notificationRegion toastStack toast alerts dismiss undo aria-live",
        kotlinDsl = """
            column(id = "toast.preview", gap = Space.Sm) {
                row(id = "toast.triggers", gap = Space.Xs, wrap = true) {
                    button("toast.ok", c.pushSuccessToast, label = "Push Success Toast".asSignal, variant = ButtonVariant.Secondary.asSignal)
                    button("toast.warn", c.pushWarningToast, label = "Push Warning Toast".asSignal, variant = ButtonVariant.Secondary.asSignal)
                    button("toast.err", c.pushDangerToast, label = "Push Danger Toast".asSignal, variant = ButtonVariant.Danger.asSignal)
                }
                notificationRegion(
                    id = "demo.notifications",
                    handle = c.toastList,
                    label = "Live Operations Feed".asSignal,
                    politeness = LivePoliteness.Polite,
                    emptyText = "All notifications dismissed — push a new toast above.",
                )
            }
        """.trimIndent(),
    ) {
        column(id = "comp.notifications.col", gap = Space.Sm) {
            row(id = "comp.notifications.triggers", gap = Space.Xs, wrap = true) {
                button("comp.toast.ok.btn", c.pushSuccessToast, label = "Push Success Toast".asSignal, variant = ButtonVariant.Secondary.asSignal)
                button("comp.toast.warn.btn", c.pushWarningToast, label = "Push Warning Toast".asSignal, variant = ButtonVariant.Secondary.asSignal)
                button("comp.toast.err.btn", c.pushDangerToast, label = "Push Danger Toast".asSignal, variant = ButtonVariant.Danger.asSignal)
            }
            notificationRegion(
                id = "comp.notification.region",
                handle = c.toastList,
                label = "Live Operations Feed".asSignal,
                politeness = LivePoliteness.Polite,
                emptyText = "All notifications dismissed — click a Push button above.",
            )
        }
    }

    // 21. loadingState & skeletonCard
    galleryCard(
        id = "comp.loading",
        store = store,
        category = GalleryCategory.FeedbackAndModals,
        title = "loadingState & skeletonCard",
        module = ":blok-components",
        handleSpec = "busy: Signal<Boolean>, lines: Int = 3, showMedia/showFooter: Boolean",
        htmlSemantics = "aria-busy=\"true\" + role=\"status\" container with decorative aria-hidden placeholder bars",
        description = "Accessible async loading states synchronized via `Boolean` `Signal`. Toggle `Simulate busy loading state` off to hide the `loadingState` indicator and collapse the `skeletonCard` bars cleanly.",
        guardrails = "Uses OKLCH surface contrast steps rather than un-themed pulse animations and toggles `aria-busy` declaratively.",
        badgeTone = BadgeTone.Neutral,
        keywords = "loadingState skeletonCard busy spinner placeholder async",
        kotlinDsl = """
            column(id = "load.preview", gap = Space.Sm) {
                switchToggle("load.sw", c.loadingBusyToggle, label = "Simulate busy loading state".asSignal)
                loadingState(
                    id = "demo.loading",
                    label = "Verifying Contract Graph...".asSignal,
                    detail = "Running SemanticAuditor & APCA contrast suite".asSignal,
                    busy = store.loadingBusy,
                )
                skeletonCard(
                    id = "demo.skeleton",
                    label = "Loading workspace cards".asSignal,
                    lines = 3,
                    showMedia = true,
                    showFooter = true,
                    busy = store.loadingBusy,
                )
            }
        """.trimIndent(),
    ) {
        column(id = "comp.loading.col", gap = Space.Sm) {
            switchToggle("comp.loading.sw", c.loadingBusyToggle, label = "Simulate busy loading state".asSignal)
            loadingState(
                id = "comp.loading.demo",
                label = "Verifying Contract Graph...".asSignal,
                detail = "Synchronizing Chronicle snapshots".asSignal,
                busy = store.loadingBusy,
            )
            skeletonCard(
                id = "comp.skeleton.demo",
                label = "Loading cluster card preview".asSignal,
                lines = 3,
                showMedia = true,
                showFooter = true,
                busy = store.loadingBusy,
            )
        }
    }

    // 22. confirmDialog
    galleryCard(
        id = "comp.confirmdialog",
        store = store,
        category = GalleryCategory.FeedbackAndModals,
        title = "confirmDialog",
        module = ":blok-components",
        handleSpec = "overlay: OverlayHandle<I>, confirmAction: ActionHandle<I>, cancelAction: ActionHandle<I>, destructive = true",
        htmlSemantics = "Native <dialog> modal with automatic SimulatedGuard impact preview or danger block banner",
        description = "High-consequence confirmation modal that queries `confirmAction`'s `SimulatedGuard` *before opening*: when allowed, it shows a Warning impact preview; when blocked, it surfaces the exact `DomainInvariant` violation reason and disables the confirm button automatically.",
        guardrails = "Toggle **Allow Purge Invariant** off and open the dialog to prove UI buttons and impact banners stay in mathematical lockstep with `DomainInvariant`.",
        badgeTone = BadgeTone.Danger,
        keywords = "confirmDialog destructive modal dialog guard impact preview",
        kotlinDsl = """
            column(id = "confirm.preview", gap = Space.Sm) {
                row(id = "confirm.bar", gap = Space.Sm, wrap = true, align = FlexAlign.Center) {
                    switchToggle("confirm.guard.sw", c.confirmGuardToggle, label = "Allow Purge Invariant".asSignal)
                    button("confirm.open", c.openConfirmBtn, label = "Open confirmDialog".asSignal, variant = ButtonVariant.Danger.asSignal)
                }
                text("confirm.status", store.confirmStatusText, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
                confirmDialog(
                    id = "demo.confirm",
                    overlay = c.confirmOverlay,
                    title = "Purge Stale Snapshots?".asSignal,
                    message = constSignal("This removes older offline Chronicle checkpoints from local index."),
                    confirmAction = c.confirmPurgeAction,
                    confirmLabel = "Purge Snapshots".asSignal,
                    cancelAction = c.confirmCancelAction,
                    destructive = true,
                    showImpactPreview = true,
                )
            }
        """.trimIndent(),
    ) {
        column(id = "comp.confirmdialog.col", gap = Space.Sm) {
            row(id = "comp.confirm.controls", gap = Space.Sm, wrap = true, align = FlexAlign.Center) {
                switchToggle("comp.confirm.guard.sw", c.confirmGuardToggle, label = "Allow Purge Invariant".asSignal)
                button("comp.confirm.open.btn", c.openConfirmBtn, label = "Open confirmDialog".asSignal, variant = ButtonVariant.Danger.asSignal)
            }
            text(
                id = "comp.confirm.status",
                content = store.confirmStatusText,
                tone = TextTone.Secondary,
                emphasis = TextEmphasis.Caption,
                tag = "p",
            )
            confirmDialog(
                id = "comp.confirm.demo",
                overlay = c.confirmOverlay,
                title = "Purge Stale Snapshots?".asSignal,
                message = constSignal("This action removes older offline Chronicle snapshots from local storage."),
                confirmAction = c.confirmPurgeAction,
                confirmLabel = "Purge Snapshots".asSignal,
                cancelAction = c.confirmCancelAction,
                destructive = true,
                showImpactPreview = true,
            )
        }
    }

    // 23. menuPopover
    galleryCard(
        id = "comp.menupopover",
        store = store,
        category = GalleryCategory.FeedbackAndModals,
        title = "menuPopover",
        module = ":blok-components",
        handleSpec = "overlay: OverlayHandle<I>, triggerAction: ActionHandle<I>, items: List<MenuActionItem<I>>",
        htmlSemantics = "Trigger button linked via CSS Anchor Positioning to top-layer <div popover=\"auto\" role=\"menu\">",
        description = "Floating action menu anchored directly to its trigger button using CSS anchor positioning and top-layer `popover=\"auto\"`, supporting mixed `Ghost` and `Danger` action items.",
        guardrails = "Every menu item binds an `ActionHandle<I>` and passes `ActionHandle` guard/bijection verification.",
        badgeTone = BadgeTone.Neutral,
        keywords = "menuPopover dropdown context menu popover anchor action item",
        kotlinDsl = """
            column(id = "menu.preview", gap = Space.Sm) {
                menuPopover(
                    id = "demo.menu",
                    overlay = c.menuOverlay,
                    triggerAction = c.menuTriggerBtn,
                    triggerLabel = "Open Actions Menu".asSignal,
                    items = listOf(
                        MenuActionItem("dup", c.menuDuplicateAction, constSignal("Duplicate Snapshot")),
                        MenuActionItem("exp", c.menuExportAction, constSignal("Export JSON Bundle")),
                        MenuActionItem("arc", c.menuArchiveAction, constSignal("Archive Service"), variant = ButtonVariant.Danger.asSignal),
                    ),
                )
                text("menu.status", store.menuActionStatus, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
            }
        """.trimIndent(),
    ) {
        column(id = "comp.menupopover.col", gap = Space.Sm) {
            menuPopover(
                id = "comp.menupopover.demo",
                overlay = c.menuOverlay,
                triggerAction = c.menuTriggerBtn,
                triggerLabel = "Open Actions Menu".asSignal,
                items = listOf(
                    MenuActionItem("dup", c.menuDuplicateAction, constSignal("Duplicate Snapshot")),
                    MenuActionItem("exp", c.menuExportAction, constSignal("Export JSON Bundle")),
                    MenuActionItem("arc", c.menuArchiveAction, constSignal("Archive Service"), variant = ButtonVariant.Danger.asSignal),
                ),
            )
            text(
                id = "comp.menupopover.status",
                content = store.menuActionStatus,
                tone = TextTone.Secondary,
                emphasis = TextEmphasis.Caption,
                tag = "p",
            )
        }
    }

    // 24. commandBar
    galleryCard(
        id = "comp.commandbar",
        store = store,
        category = GalleryCategory.FeedbackAndModals,
        title = "commandBar",
        module = ":blok-components",
        handleSpec = "searchHandle: TextFieldHandle<I>, actions: List<ActionSpec<I>>",
        htmlSemantics = "Elevated surface toolbar pairing labeled search input with contract-bound action buttons",
        description = "Inline workspace action bar unifying a reactive filter `TextFieldHandle` and toolbar actions (`Run Audit`, `Export State`) inside a single container-aware toolbar.",
        guardrails = "Primary/Secondary button hierarchy stays accessible across target densities without overflowing narrow containers.",
        badgeTone = BadgeTone.Info,
        keywords = "commandBar toolbar search filter actions ActionSpec",
        kotlinDsl = """
            column(id = "cbar.preview", gap = Space.Sm) {
                commandBar(
                    id = "demo.commandbar",
                    searchHandle = c.commandBarSearch,
                    searchLabel = "Filter commands".asSignal,
                    searchPlaceholder = "Type a command or subsystem...".asSignal,
                    actions = listOf(
                        ActionSpec(c.commandBarRun, "Run Audit".asSignal),
                        ActionSpec(c.commandBarExport, "Export".asSignal),
                    ),
                )
                text("cbar.status", store.commandBarStatus, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
            }
        """.trimIndent(),
    ) {
        column(id = "comp.commandbar.col", gap = Space.Sm) {
            commandBar(
                id = "comp.commandbar.demo",
                searchHandle = c.commandBarSearch,
                searchLabel = "Filter workspace actions".asSignal,
                searchPlaceholder = "Filter audit actions...".asSignal,
                actions = listOf(
                    ActionSpec(c.commandBarRun, "Run Audit".asSignal),
                    ActionSpec(c.commandBarExport, "Export".asSignal),
                ),
            )
            text(
                id = "comp.commandbar.status",
                content = store.commandBarStatus,
                tone = TextTone.Secondary,
                emphasis = TextEmphasis.Caption,
                tag = "p",
            )
        }
    }

    // 25. commandPalette
    galleryCard(
        id = "comp.commandpalette",
        store = store,
        category = GalleryCategory.FeedbackAndModals,
        title = "commandPalette",
        module = ":blok-components",
        handleSpec = "overlayHandle: OverlayHandle<I>, searchHandle: TextFieldHandle<I>, resultsHandle: ListHandle<CommandItem, CommandItemContract<I>>",
        htmlSemantics = "Modal <dialog> with reactive query TextFieldHandle, shortcut badges, and item-scoped execute ActionHandles",
        description = "Keyboard-accessible modal command launcher backed by `OverlayHandle`, `TextFieldHandle`, and a `ListHandle<CommandItem>`. Press **Cmd+K** / **Ctrl+K** anywhere on the page (or click **Open Command Palette**), filter with the search input and press **Enter** to run the top match, or press chord keys **G A**, **G C**, **T E**, **G R** outside text fields.",
        guardrails = "Empty-query fallback copy, shortcut pill contrast, and modal focus containment are all verified headlessly via `SemanticAuditor`.",
        badgeTone = BadgeTone.Info,
        keywords = "commandPalette dialog quick launcher cmd k search commands listHandle keyboard shortcuts",
        kotlinDsl = """
            column(id = "cpal.preview", gap = Space.Sm) {
                row(id = "cpal.bar", gap = Space.Sm, wrap = true, align = FlexAlign.Center) {
                    button("cpal.open", c.openPaletteBtn, label = "Open Command Palette".asSignal, variant = ButtonVariant.Primary.asSignal)
                    text("cpal.status", store.lastPaletteCommand, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
                }
                text(
                    id = "cpal.hint",
                    content = "Live shortcuts: Cmd+K / Ctrl+K toggles · Enter runs top match · G A / G C / T E / G R execute commands".asSignal,
                    tone = TextTone.Muted,
                    emphasis = TextEmphasis.Caption,
                )
                commandPalette(
                    id = "demo.palette",
                    overlayHandle = c.paletteOverlay,
                    searchHandle = c.paletteSearch,
                    resultsHandle = c.paletteResults,
                    closeAction = c.closePaletteBtn,
                )
            }
        """.trimIndent(),
    ) {
        column(id = "comp.commandpalette.col", gap = Space.Sm) {
            row(id = "comp.palette.bar", gap = Space.Sm, wrap = true, align = FlexAlign.Center) {
                button("comp.palette.open.btn", c.openPaletteBtn, label = "Open Command Palette".asSignal, variant = ButtonVariant.Primary.asSignal)
                text(
                    id = "comp.palette.status",
                    content = store.lastPaletteCommand,
                    tone = TextTone.Secondary,
                    emphasis = TextEmphasis.Caption,
                )
            }
            text(
                id = "comp.palette.shortcut.hint",
                content = "Live shortcuts: press Cmd+K / Ctrl+K to open or close · Enter inside search runs the top match · chord keys G A, G C, T E, G R run directly outside inputs.".asSignal,
                tone = TextTone.Muted,
                emphasis = TextEmphasis.Caption,
                tag = "p",
            )
            commandPalette(
                id = "comp.palette.demo",
                overlayHandle = c.paletteOverlay,
                searchHandle = c.paletteSearch,
                resultsHandle = c.paletteResults,
                closeAction = c.closePaletteBtn,
            )
        }
    }

    // 26. accordionGroup
    galleryCard(
        id = "comp.accordion",
        store = store,
        category = GalleryCategory.FeedbackAndModals,
        title = "accordionGroup",
        module = ":blok-components",
        handleSpec = "items: List<AccordionItem> (id, title: Signal<String>, initiallyOpen, content)",
        htmlSemantics = "Stacked <details><summary> disclosure sections inside shared container styling",
        description = "Grouped progressive-disclosure panels built atop native `<details><summary>` primitives, ideal for FAQs, invariant explanations, and collapsible diagnostics.",
        guardrails = "Uses native HTML `<details>` disclosure semantics so keyboard Enter/Space expansion works even before JS hydration.",
        badgeTone = BadgeTone.Neutral,
        keywords = "accordionGroup details summary disclosure faq expandable",
        kotlinDsl = """
            accordionGroup(
                id = "demo.accordion",
                items = listOf(
                    AccordionItem(
                        id = "mvcc",
                        title = "How does MVCC Chronicle rollback work?".asSignal,
                        initiallyOpen = true,
                    ) {
                        text("acc.mvcc.p", "SimulatedGuard runs transitions in a sandboxed snapshot before committing DOM patches.".asSignal, tone = TextTone.Secondary)
                    },
                    AccordionItem(
                        id = "zero",
                        title = "Why are components zero-privilege?".asSignal,
                    ) {
                        text("acc.zero.p", "Every :blok-components widget composes public :blok-primitives only — no hidden runtime tags.".asSignal, tone = TextTone.Secondary)
                    },
                ),
            )
        """.trimIndent(),
    ) {
        accordionGroup(
            id = "comp.accordion.demo",
            items = listOf(
                AccordionItem(
                    id = "mvcc",
                    title = "How does MVCC Chronicle dry-run simulation work?".asSignal,
                    initiallyOpen = true,
                ) {
                    text(
                        id = "comp.acc.mvcc.p",
                        content = "SimulatedGuard executes transitions in a sandboxed MVCC snapshot and verifies all DomainInvariants without mutating committed UI cells.".asSignal,
                        tone = TextTone.Secondary,
                        tag = "p",
                    )
                },
                AccordionItem(
                    id = "zero",
                    title = "Why is :blok-components zero-privilege?".asSignal,
                ) {
                    text(
                        id = "comp.acc.zero.p",
                        content = "Components only compose public :blok-primitives and typed BlokContract handles — product teams enjoy identical capabilities.".asSignal,
                        tone = TextTone.Secondary,
                        tag = "p",
                    )
                },
            ),
        )
    }

    // 27. bottomActionBar
    galleryCard(
        id = "comp.bottombar",
        store = store,
        category = GalleryCategory.FeedbackAndModals,
        title = "bottomActionBar",
        module = ":blok-components",
        handleSpec = "actions: List<ActionSpec<I>>",
        htmlSemantics = "Sticky/framed footer action strip enforcing TargetDensity touch-target minimum heights",
        description = "Touch-safe footer action strip anchoring primary and secondary actions (`Promote Release` / `Review Diff`) for mobile sheets, forms, and checkout flows.",
        guardrails = "First action renders `ButtonVariant.Primary`, subsequent actions render `Secondary`, and every button respects active `TargetDensity` height.",
        badgeTone = BadgeTone.Success,
        keywords = "bottomActionBar sticky footer buttons touch target mobile cta ActionSpec",
        kotlinDsl = """
            column(id = "bbar.preview", gap = Space.Sm) {
                bottomActionBar(
                    id = "demo.bottombar",
                    actions = listOf(
                        ActionSpec(c.bottomBarDeploy, "Promote Release".asSignal),
                        ActionSpec(c.bottomBarDiff, "Review Diff".asSignal),
                    ),
                )
                text("bbar.status", store.bottomBarStatus, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
            }
        """.trimIndent(),
    ) {
        column(id = "comp.bottombar.col", gap = Space.Sm) {
            bottomActionBar(
                id = "comp.bottombar.demo",
                actions = listOf(
                    ActionSpec(c.bottomBarDeploy, "Promote Release".asSignal),
                    ActionSpec(c.bottomBarDiff, "Review Diff".asSignal),
                ),
            )
            text(
                id = "comp.bottombar.status",
                content = store.bottomBarStatus,
                tone = TextTone.Secondary,
                emphasis = TextEmphasis.Caption,
                tag = "p",
            )
        }
    }
}

private fun TopologyScope.renderAnalyticsAndMarketingComponentCards(
    store: GalleryStore,
    c: GalleryContract,
) {
    // 28. sparkline
    galleryCard(
        id = "comp.sparkline",
        store = store,
        category = GalleryCategory.AnalyticsAndMarketing,
        title = "sparkline",
        module = ":blok-components",
        handleSpec = "values: Signal<List<Double>>, summary: Signal<String>?, fillArea: Boolean",
        htmlSemantics = "Inline accessible <svg role=\"img\" aria-label> trend polyline & gradient fill area",
        description = "Compact inline SVG trend chart whose `<polyline>` points and `<polygon>` fill area recompute reactively whenever the `List<Double>` signal mutates.",
        guardrails = "Uses OKLCH token accent colors (`--blok-accent` / `--blok-info`) and provides mandatory `label` accessibility text for screen readers.",
        badgeTone = BadgeTone.Info,
        keywords = "sparkline svg line chart trend analytics metrics telemetry",
        kotlinDsl = """
            column(id = "spark.preview", gap = Space.Sm) {
                row(id = "spark.controls", gap = Space.Xs, wrap = true) {
                    button("spark.append", c.sparklineAppendBtn, label = "Append Sample Point".asSignal, variant = ButtonVariant.Secondary.asSignal)
                    button("spark.reset", c.sparklineResetBtn, label = "Reset Series".asSignal, variant = ButtonVariant.Ghost.asSignal)
                }
                sparkline(
                    id = "demo.sparkline",
                    label = "Edge Request Throughput (rps)".asSignal,
                    values = store.sparklineSeries,
                    summary = store.sparklineSummary,
                    tone = BadgeTone.Info.asSignal,
                    fillArea = true,
                )
            }
        """.trimIndent(),
    ) {
        column(id = "comp.sparkline.col", gap = Space.Sm) {
            row(id = "comp.spark.controls", gap = Space.Xs, wrap = true) {
                button("comp.spark.append.btn", c.sparklineAppendBtn, label = "Append Sample Point".asSignal, variant = ButtonVariant.Secondary.asSignal)
                button("comp.spark.reset.btn", c.sparklineResetBtn, label = "Reset Series".asSignal, variant = ButtonVariant.Ghost.asSignal)
            }
            sparkline(
                id = "comp.sparkline.demo",
                label = "Edge Request Throughput (rps)".asSignal,
                values = store.sparklineSeries,
                summary = store.sparklineSummary,
                tone = BadgeTone.Info.asSignal,
                fillArea = true,
            )
        }
    }

    // 29. barList
    galleryCard(
        id = "comp.barlist",
        store = store,
        category = GalleryCategory.AnalyticsAndMarketing,
        title = "barList",
        module = ":blok-components",
        handleSpec = "items: List<BarListItem> (label, value: Signal<Double>, formattedValue, tone)",
        htmlSemantics = "Card with list of labeled native <progress> comparison tracks scaled cleanly against maxValue",
        description = "Horizontal ranked comparison bars ideal for traffic attribution, latency budgets, and error breakdowns. Click **Rebalance Traffic Bars** to watch values and bar fills update smoothly.",
        guardrails = "Each bar emits a properly labeled native `<progress>` element rather than unlabeled colored `<div>`s.",
        badgeTone = BadgeTone.Info,
        keywords = "barList horizontal bars ranking progress comparison analytics",
        kotlinDsl = """
            column(id = "bars.preview", gap = Space.Sm) {
                button("bars.rebalance", c.barListRebalanceBtn, label = "Rebalance Traffic Bars".asSignal, variant = ButtonVariant.Secondary.asSignal)
                barList(
                    id = "demo.barlist",
                    title = "Edge Traffic by Projection Target".asSignal,
                    headingLevel = 4,
                    items = listOf(
                        BarListItem("jvm", "JVM SSR Nodes".asSignal, store.bar0, store.bar0.map { "${'$'}{it.toInt()}k" }, BadgeTone.Info.asSignal),
                        BarListItem("wasm", "WasmJS Hydration".asSignal, store.bar1, store.bar1.map { "${'$'}{it.toInt()}k" }, BadgeTone.Success.asSignal),
                        BarListItem("js", "JS Fallback".asSignal, store.bar2, store.bar2.map { "${'$'}{it.toInt()}k" }, BadgeTone.Warning.asSignal),
                        BarListItem("mcp", "MCP Agent Stream".asSignal, store.bar3, store.bar3.map { "${'$'}{it.toInt()}k" }, BadgeTone.Neutral.asSignal),
                    ),
                )
            }
        """.trimIndent(),
    ) {
        column(id = "comp.barlist.col", gap = Space.Sm) {
            button("comp.barlist.rebalance.btn", c.barListRebalanceBtn, label = "Rebalance Traffic Bars".asSignal, variant = ButtonVariant.Secondary.asSignal)
            barList(
                id = "comp.barlist.demo",
                title = "Edge Traffic by Target (barList)".asSignal,
                headingLevel = 4,
                items = listOf(
                    BarListItem("jvm", "JVM SSR Nodes".asSignal, store.bar0, store.bar0.map { "${it.toInt()}k" }, BadgeTone.Info.asSignal),
                    BarListItem("wasm", "WasmJS Hydration".asSignal, store.bar1, store.bar1.map { "${it.toInt()}k" }, BadgeTone.Success.asSignal),
                    BarListItem("js", "JS Fallback".asSignal, store.bar2, store.bar2.map { "${it.toInt()}k" }, BadgeTone.Warning.asSignal),
                    BarListItem("mcp", "MCP Agent Stream".asSignal, store.bar3, store.bar3.map { "${it.toInt()}k" }, BadgeTone.Neutral.asSignal),
                ),
            )
        }
    }

    // 30. donutMeter
    galleryCard(
        id = "comp.donut",
        store = store,
        category = GalleryCategory.AnalyticsAndMarketing,
        title = "donutMeter",
        module = ":blok-components",
        handleSpec = "value: Signal<Double>, max: Signal<Double> = 100.0.asSignal, detail: Signal<String>?, centerLabel: Signal<String>?",
        htmlSemantics = "Accessible SVG ring gauge (stroke-dasharray/dashoffset) + centered numeric readout + status caption",
        description = "Circular SVG quota/SLA meter whose stroke dashoffset tracks reactive signals continuously. Drag the `rangeInput` slider below to scrub SLA utilization from 0% to 100%.",
        guardrails = "Uses reactive SVG attributes bound directly to Chronicle signals — zero chart-library canvas dependencies.",
        badgeTone = BadgeTone.Success,
        keywords = "donutMeter ring gauge svg progress quota slider",
        kotlinDsl = """
            column(id = "donut.preview", gap = Space.Sm) {
                donutMeter(
                    id = "demo.donut",
                    label = "Cluster SLA Budget".asSignal,
                    value = store.donutDouble,
                    max = 100.0.asSignal,
                    centerLabel = store.donutValue.map { "${'$'}it%" },
                    detail = store.donutDetail,
                    tone = BadgeTone.Success.asSignal,
                )
                rangeInput("donut.slider", handle = c.donutSlider, label = "Adjust SLA Budget (%)".asSignal, valueSuffix = "%".asSignal)
            }
        """.trimIndent(),
    ) {
        column(id = "comp.donut.col", gap = Space.Sm) {
            donutMeter(
                id = "comp.donut.demo",
                label = "Cluster SLA Budget".asSignal,
                value = store.donutDouble,
                max = 100.0.asSignal,
                centerLabel = store.donutValue.map { "$it%" },
                detail = store.donutDetail,
                tone = BadgeTone.Success.asSignal,
            )
            rangeInput("comp.donut.rng", handle = c.donutSlider, label = "Adjust SLA Budget (%)".asSignal, valueSuffix = "%".asSignal)
        }
    }

    // 31. heroSection
    galleryCard(
        id = "comp.hero",
        store = store,
        category = GalleryCategory.AnalyticsAndMarketing,
        title = "heroSection",
        module = ":blok-components",
        handleSpec = "primaryCta/secondaryCta: CtaTrigger<I> (Action or Link), media: TopologyScope.() -> Unit",
        htmlSemantics = "Container-aware <section> banner with eyebrow badge, headline, dual CTA buttons, and right media slot",
        description = "Marketing/overview above-the-fold hero layout built purely with public layout primitives. `CtaTrigger` seals CTA triggers so every button is guaranteed to carry either an `ActionHandle` or a `NavigationHandle`.",
        guardrails = "Heading rank is explicitly scoped (`headingLevel = 4` here) to honor WCAG heading sequence.",
        badgeTone = BadgeTone.Info,
        keywords = "heroSection landing cta action link eyebrow media banner",
        kotlinDsl = """
            column(id = "hero.preview", gap = Space.Sm) {
                heroSection(
                    id = "demo.hero",
                    eyebrow = "KMP + Zero-VDOM".asSignal,
                    eyebrowTone = BadgeTone.Success.asSignal,
                    title = "Ship Verified Web UIs Without Guesswork".asSignal,
                    lead = "Contract-bound state, OKLCH surfaces, and deterministic headless audits — zero special runtime hacks.".asSignal,
                    headingLevel = 4,
                    primaryCta = CtaTrigger.Action(c.heroPrimaryAction, "Launch Demo".asSignal),
                    secondaryCta = CtaTrigger.Link(c.heroSecondaryLink, "Read Overview".asSignal),
                    media = {
                        metricCard(
                            id = "demo.hero.metric",
                            label = "UI Verification Time".asSignal,
                            value = constSignal("48 ms"),
                            detail = constSignal("JVM SemanticAuditor + ChaosExplorer"),
                            badgeText = constSignal("0 Violations"),
                            badgeTone = BadgeTone.Success.asSignal,
                        )
                    },
                )
                text("hero.status", store.heroActionStatus, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
            }
        """.trimIndent(),
    ) {
        column(id = "comp.hero.col", gap = Space.Sm) {
            heroSection(
                id = "comp.hero.demo",
                eyebrow = "KMP + Zero-VDOM".asSignal,
                eyebrowTone = BadgeTone.Success.asSignal,
                title = "Ship Verified Web UIs Without Guesswork".asSignal,
                lead = "Compose typed BlokContracts, OKLCH themes, and responsive components with 0 runtime privilege.".asSignal,
                headingLevel = 4,
                primaryCta = CtaTrigger.Action(c.heroPrimaryAction, "Trigger Hero Action".asSignal),
                secondaryCta = CtaTrigger.Link(c.heroSecondaryLink, "Jump to Audit".asSignal),
                media = {
                    metricCard(
                        id = "comp.hero.media.metric",
                        label = "Headless Proof Speed".asSignal,
                        value = constSignal("48 ms"),
                        detail = constSignal("JVM SemanticAuditor + ChaosExplorer"),
                        badgeText = constSignal("0 Violations"),
                        badgeTone = BadgeTone.Success.asSignal,
                    )
                },
            )
            text(
                id = "comp.hero.status",
                content = store.heroActionStatus,
                tone = TextTone.Secondary,
                emphasis = TextEmphasis.Caption,
                tag = "p",
            )
        }
    }

    // 32. featureGrid
    galleryCard(
        id = "comp.featuregrid",
        store = store,
        category = GalleryCategory.AnalyticsAndMarketing,
        title = "featureGrid",
        module = ":blok-components",
        handleSpec = "items: List<FeatureItem>, minCardWidth: LengthToken = Rem(16.0)",
        htmlSemantics = "Intrinsic CSS Grid (repeat(auto-fit, minmax(minCardWidth, 1fr))) of Surface1 cards",
        description = "Auto-fitting multi-column feature showcase that adapts naturally to container width using rem-governed tracks rather than fixed breakpoints.",
        guardrails = "No media-query hacks or viewport units; cards inherit border/surface/radius rules from the active `ThemeSpec`.",
        badgeTone = BadgeTone.Neutral,
        keywords = "featureGrid cards intrinsic grid badges icons",
        kotlinDsl = """
            featureGrid(
                id = "demo.features",
                minCardWidth = Rem(15.0),
                headingLevel = 4,
                items = listOf(
                    FeatureItem("f1", "Bijective Contracts".asSignal, "Unbound actions and stray buttons fail build checks automatically.".asSignal, "Core".asSignal, BadgeTone.Info.asSignal),
                    FeatureItem("f2", "OKLCH Contrast Math".asSignal, "Perceptual surface + ink ladders stay WCAG/APCA compliant.".asSignal, "Theme".asSignal, BadgeTone.Success.asSignal),
                    FeatureItem("f3", "Deterministic Async".asSignal, "EffectRuntime lets ChaosExplorer fuzz race conditions on JVM.".asSignal, "Async".asSignal, BadgeTone.Warning.asSignal),
                ),
            )
        """.trimIndent(),
    ) {
        featureGrid(
            id = "comp.features.demo",
            minCardWidth = Rem(15.0),
            headingLevel = 4,
            items = listOf(
                FeatureItem("f1", "Bijective Contracts".asSignal, "Unbound intents and stray DOM handlers fail compile/audit verification immediately.".asSignal, "Core".asSignal, BadgeTone.Info.asSignal),
                FeatureItem("f2", "OKLCH Contrast Math".asSignal, "Perceptual lightness ladders keep text legible across themes & Light/Dark modes.".asSignal, "Theme".asSignal, BadgeTone.Success.asSignal),
                FeatureItem("f3", "Deterministic Async".asSignal, "EffectRuntime fuzzes request cancellation & stale response ordering on JVM.".asSignal, "Async".asSignal, BadgeTone.Warning.asSignal),
            ),
        )
    }

    // 33. pricingTierCard
    galleryCard(
        id = "comp.pricing",
        store = store,
        category = GalleryCategory.AnalyticsAndMarketing,
        title = "pricingTierCard",
        module = ":blok-components",
        handleSpec = "tier: PricingTier (price: Signal<String>, featured: Boolean), cta: CtaTrigger<I>",
        htmlSemantics = "Elevated/bordered comparison card with highlighted featured border + plan features list + CTA",
        description = "Subscription/tier cards whose prices subscribe directly to a `BillingCycle` `ChoiceHandle`. Switch between Monthly and Annual billing below to watch both tier cards patch their prices live.",
        guardrails = "Uses `CtaTrigger.Action` so billing plan selections trigger contract-verified `GalleryIntent`s cleanly.",
        badgeTone = BadgeTone.Success,
        keywords = "pricingTierCard saas tiers billing cycle monthly annual featured cta",
        kotlinDsl = """
            column(id = "pricing.preview", gap = Space.Sm) {
                row(id = "pricing.bar", gap = Space.Sm, wrap = true, align = FlexAlign.Center) {
                    choiceGroup("pricing.billing", handle = c.billingCycleChoice, label = "Billing cycle".asSignal)
                    text("pricing.note", store.selectedPlanNote, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
                }
                row(id = "pricing.cards", gap = Space.Md, wrap = true) {
                    pricingTierCard(
                        id = "tier.pro",
                        headingLevel = 4,
                        cta = CtaTrigger.Action(c.selectProPlan, "Choose Pro".asSignal),
                        tier = PricingTier(
                            id = "pro",
                            name = "Pro Team".asSignal,
                            price = store.proTierPrice,
                            billingPeriod = "/ seat / mo".asSignal,
                            summary = "Contract auditing & multi-target SSR".asSignal,
                            highlightBadge = "Recommended".asSignal,
                            highlightTone = BadgeTone.Info.asSignal,
                            featured = true,
                            features = listOf("Full SemanticAuditor CI suite".asSignal, "4 built-in ThemeSpec tokens".asSignal, "WasmJS + JS hydration".asSignal),
                        ),
                    )
                    pricingTierCard(
                        id = "tier.ent",
                        headingLevel = 4,
                        cta = CtaTrigger.Action(c.selectEnterprisePlan, "Choose Enterprise".asSignal),
                        tier = PricingTier(
                            id = "ent",
                            name = "Enterprise".asSignal,
                            price = store.enterpriseTierPrice,
                            billingPeriod = "/ seat / mo".asSignal,
                            summary = "Custom Design Systems & MCP control planes".asSignal,
                            features = listOf("Custom brand ThemeSpec presets".asSignal, "AsyncChaosDriver fuzzer".asSignal, "Dedicated MCP runtime bridge".asSignal),
                        ),
                    )
                }
            }
        """.trimIndent(),
    ) {
        column(id = "comp.pricing.col", gap = Space.Sm) {
            row(id = "comp.pricing.bar", gap = Space.Sm, wrap = true, align = FlexAlign.Center) {
                choiceGroup("comp.pricing.billing.choice", handle = c.billingCycleChoice, label = "Billing cycle".asSignal)
                text("comp.pricing.note", store.selectedPlanNote, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
            }
            row(id = "comp.pricing.cards", gap = Space.Md, wrap = true) {
                pricingTierCard(
                    id = "comp.tier.pro",
                    headingLevel = 4,
                    cta = CtaTrigger.Action(c.selectProPlan, "Choose Pro".asSignal),
                    tier = PricingTier(
                        id = "pro",
                        name = "Pro Team".asSignal,
                        price = store.proTierPrice,
                        billingPeriod = "/ seat / mo".asSignal,
                        summary = "Contract auditing & multi-target SSR".asSignal,
                        highlightBadge = "Recommended".asSignal,
                        highlightTone = BadgeTone.Info.asSignal,
                        featured = true,
                        features = listOf("Full SemanticAuditor CI suite".asSignal, "4 built-in ThemeSpec tokens".asSignal, "WasmJS + JS hydration".asSignal),
                    ),
                )
                pricingTierCard(
                    id = "comp.tier.ent",
                    headingLevel = 4,
                    cta = CtaTrigger.Action(c.selectEnterprisePlan, "Choose Enterprise".asSignal),
                    tier = PricingTier(
                        id = "ent",
                        name = "Enterprise".asSignal,
                        price = store.enterpriseTierPrice,
                        billingPeriod = "/ seat / mo".asSignal,
                        summary = "Custom Design Systems & MCP control planes".asSignal,
                        features = listOf("Custom brand ThemeSpec presets".asSignal, "AsyncChaosDriver fuzzer".asSignal, "Dedicated MCP runtime bridge".asSignal),
                    ),
                )
            }
        }
    }
}
