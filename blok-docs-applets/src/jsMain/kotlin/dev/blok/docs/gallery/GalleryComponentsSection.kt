package dev.blok.docs.gallery

import dev.blok.chronicle.combine
import dev.blok.chronicle.constSignal
import dev.blok.chronicle.map
import dev.blok.components.AccordionItem
import dev.blok.components.AppShellLayout
import dev.blok.components.BadgeTone
import dev.blok.components.BarListItem
import dev.blok.components.BreadcrumbItem
import dev.blok.components.CtaTrigger
import dev.blok.components.DataTableColumn
import dev.blok.components.DrawerPlacement
import dev.blok.components.FeatureItem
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
import dev.blok.primitives.TextEmphasis
import dev.blok.primitives.TextTone
import dev.blok.primitives.button
import dev.blok.primitives.choiceGroup
import dev.blok.primitives.column
import dev.blok.primitives.grid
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
import dev.blok.style.FlexDirection
import dev.blok.style.FlexJustify
import dev.blok.style.Px
import dev.blok.style.Rem
import dev.blok.style.RepeatAutoFit
import dev.blok.style.Space
import dev.blok.style.SurfaceTone
import dev.blok.topology.TopologyScope

internal fun TopologyScope.renderComponentsSections(
    store: GalleryStore,
    c: GalleryContract,
) {
    renderNavigationAndShellComponents(store, c)
    renderDataAndCollectionComponents(store, c)
    renderFeedbackAndFormComponents(store, c)
    renderAnalyticsAndMarketingComponents(store, c)
}

private fun TopologyScope.renderNavigationAndShellComponents(
    store: GalleryStore,
    c: GalleryContract,
) {
    galleryCard(
        id = "comp.card.appshell",
        store = store,
        category = GalleryCategory.NavigationAndShells,
        title = "appShell · TopNav / CollapsibleSidebar / SplitMasterDetail",
        badge = "Zero-Privilege",
        badgeTone = BadgeTone.Success,
        subtitle = "Responsive HTML5 <header>, <main>, <aside>, and <footer> shell switching live across 3 layout archetypes.",
        keywords = "appShell layout topNav collapsibleSidebar splitMasterDetail shell",
        kotlinDsl = """
            appShell(
                id = "console.shell",
                layout = AppShellLayout.CollapsibleSidebar,
                sidebarOpen = store.appShellSidebarOpen,
                header = { /* topNavBar */ },
                sidebar = { /* sideNav */ },
            ) { /* primary <main> content */ }
        """,
    ) {
        column("comp.appshell.col", gap = Space.Md) {
            row("comp.appshell.controls", gap = Space.Md, align = FlexAlign.Center, justify = FlexJustify.Between) {
                choiceGroup(
                    id = "comp.appshell.layout.choice",
                    handle = c.appShellLayoutChoice,
                    label = "AppShell Layout Archetype",
                    layout = FlexDirection.Row,
                )
                switchToggle(
                    id = "comp.appshell.sidebar.sw",
                    handle = c.appShellSidebarToggle,
                    label = "Expand AppShell Sidebar",
                )
            }

            showWhen(
                id = "comp.appshell.standby.wrap",
                condition = store.mainLandmarkOwner.map { it != MainLandmarkOwner.AppShellComponent },
            ) {
                surface("comp.appshell.standby", tone = SurfaceTone.Surface2, padding = Space.Sm, tag = "div") {
                    row("comp.appshell.standby.row", justify = FlexJustify.Between, align = FlexAlign.Center) {
                        text(
                            "comp.appshell.standby.txt",
                            "mainShell primitive currently holds the single <main> landmark.",
                            tone = TextTone.Secondary,
                            emphasis = TextEmphasis.Caption,
                        )
                        button("comp.appshell.btn.activate", c.activateAppShellPreview, "Activate Live appShell Preview", variant = ButtonVariant.Primary)
                    }
                }
            }

            val appShellActive = store.mainLandmarkOwner.map { it == MainLandmarkOwner.AppShellComponent }

            showWhen(
                id = "comp.appshell.topnav.wrap",
                condition = combine(appShellActive, store.appShellLayout) { active, layout ->
                    active && layout == AppShellLayout.TopNav
                },
            ) {
                appShell(
                    id = "comp.appshell.topnav",
                    layout = AppShellLayout.TopNav,
                    header = {
                        row("comp.appshell.tn.hdr", padding = Space.Sm, justify = FlexJustify.Between) {
                            text("comp.appshell.tn.brand", "Aegis TopNav Shell", emphasis = TextEmphasis.Label, tag = "span")
                            statusBadge("comp.appshell.tn.b", "AppShellLayout.TopNav", tone = BadgeTone.Info)
                        }
                    },
                    footer = {
                        row("comp.appshell.tn.ftr", padding = Space.Xs) {
                            text("comp.appshell.tn.ft", "Centered max-inline-size container with zero raw vh.", tone = TextTone.Secondary, emphasis = TextEmphasis.Caption, tag = "span")
                        }
                    },
                ) {
                    text(
                        "comp.appshell.tn.main",
                        store.activeShellSection.map { "TopNav <main> content container — active route: #$it." },
                    )
                }
            }

            showWhen(
                id = "comp.appshell.sidebar.wrap",
                condition = combine(appShellActive, store.appShellLayout) { active, layout ->
                    active && layout == AppShellLayout.CollapsibleSidebar
                },
            ) {
                appShell(
                    id = "comp.appshell.sidebar",
                    layout = AppShellLayout.CollapsibleSidebar,
                    sidebarLabel = "AppShell demo sidebar",
                    sidebarOpen = store.appShellSidebarOpen,
                    header = {
                        row("comp.appshell.sb.hdr", padding = Space.Sm, justify = FlexJustify.Between) {
                            text("comp.appshell.sb.brand", "Aegis Sidebar Shell", emphasis = TextEmphasis.Label, tag = "span")
                            statusBadge("comp.appshell.sb.b", "CollapsibleSidebar", tone = BadgeTone.Success)
                        }
                    },
                    sidebar = {
                        column("comp.appshell.sb.nav", gap = Space.Xs) {
                            text("comp.appshell.sb.nav.h", "Workspace <aside>", emphasis = TextEmphasis.Label)
                            text("comp.appshell.sb.nav.p", "Toggle 'Expand AppShell Sidebar' above to collapse this pane cleanly.", tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
                        }
                    },
                ) {
                    text("comp.appshell.sb.main", "Fluid <main> workspace alongside collapsible <aside> (container-type: inline-size).")
                }
            }

            showWhen(
                id = "comp.appshell.split.wrap",
                condition = combine(appShellActive, store.appShellLayout) { active, layout ->
                    active && layout == AppShellLayout.SplitMasterDetail
                },
            ) {
                appShell(
                    id = "comp.appshell.split",
                    layout = AppShellLayout.SplitMasterDetail,
                    detailLabel = "AppShell split detail inspector",
                    header = {
                        row("comp.appshell.sp.hdr", padding = Space.Sm, justify = FlexJustify.Between) {
                            text("comp.appshell.sp.brand", "Aegis Split Master-Detail", emphasis = TextEmphasis.Label, tag = "span")
                            statusBadge("comp.appshell.sp.b", "SplitMasterDetail", tone = BadgeTone.Warning)
                        }
                    },
                    detail = {
                        column("comp.appshell.sp.det", gap = Space.Xs) {
                            text("comp.appshell.sp.det.h", "Detail Inspector <aside>", emphasis = TextEmphasis.Label)
                            text("comp.appshell.sp.det.p", "Stacks automatically below master pane on narrow containers.", tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
                        }
                    },
                ) {
                    text("comp.appshell.sp.main", "Master pane inside SplitMasterDetail <main> landmark.")
                }
            }
        }
    }

    galleryCard(
        id = "comp.card.nav",
        store = store,
        category = GalleryCategory.NavigationAndShells,
        title = "topNavBar · sideNav · breadcrumbs · tabs",
        badge = "Navigation",
        subtitle = "Distinct <nav> landmarks, crawlable SPA links with aria-current='page', and ChoiceHandle-backed tabs.",
        keywords = "topNavBar sideNav breadcrumbs tabs navigation nav link",
        kotlinDsl = """
            topNavBar("top", items = navLinks, ariaLabel = "Workspace top navigation")
            breadcrumbs("crumbs", items = listOf(BreadcrumbItem("home", "Platform", c.crumbRoot), BreadcrumbItem("cur", "Gallery")))
            tabs("demo.tabs", handle = c.demoTabs, label = "Workspace Tabs") { tab -> ... }
        """,
    ) {
        column("comp.nav.col", gap = Space.Md) {
            topNavBar(
                id = "comp.topnav.demo",
                ariaLabel = "Workspace top navigation",
                brand = {
                    statusBadge("comp.topnav.brand.b", "BLOK", tone = BadgeTone.Info)
                    text("comp.topnav.brand.t", "Control Plane", emphasis = TextEmphasis.Label, tag = "span")
                },
                items = listOf(
                    NavLinkItem("overview", c.topNavOverview, "Overview"),
                    NavLinkItem("deployments", c.topNavDeployments, "Deployments"),
                    NavLinkItem("audit", c.topNavAudit, "Audit"),
                ),
                actions = {
                    statusBadge("comp.topnav.active", store.activeShellSection.map { "Route: #$it" }, tone = BadgeTone.Success)
                },
            )

            grid("comp.nav.grid", columns = RepeatAutoFit(Rem(15.0)), gap = Space.Md) {
                sideNav(
                    id = "comp.sidenav.demo",
                    ariaLabel = "Workspace sidebar navigation",
                    brand = {
                        text("comp.sidenav.brand", "Cluster Nav", emphasis = TextEmphasis.Label, tag = "span")
                    },
                    items = listOf(
                        NavLinkItem("clusters", c.sideNavClusters, "Clusters"),
                        NavLinkItem("policies", c.sideNavPolicies, "Policies"),
                        NavLinkItem("settings", c.sideNavSettings, "Settings"),
                    ),
                )

                column("comp.nav.right", gap = Space.Md) {
                    breadcrumbs(
                        id = "comp.breadcrumbs.demo",
                        ariaLabel = "Gallery breadcrumb trail",
                        items = listOf(
                            BreadcrumbItem("root", "Platform", c.crumbRoot),
                            BreadcrumbItem("cluster", "Production", c.crumbCluster),
                            BreadcrumbItem("current", store.activeShellSection.map { "Section: $it" }),
                        ),
                    )

                    tabs(
                        id = "comp.tabs.demo",
                        handle = c.demoTabs,
                        label = "Inspect Workspace Panels",
                        panelTone = SurfaceTone.Surface2,
                    ) { tab ->
                        when (tab) {
                            DemoTab.Overview -> text("comp.tabs.p.ov", "Overview panel bound to ChoiceHandle<DemoTab> — URL-routable and headlessly auditable.")
                            DemoTab.Telemetry -> text("comp.tabs.p.tel", "Metrics panel: P99 latency 18ms · 0 rejected MVCC invariants.")
                            DemoTab.Audit -> text("comp.tabs.p.aud", "Audit panel: SemanticAuditor verified all landmarks, contrast tiers, and bijective bindings.")
                        }
                    }
                }
            }
        }
    }

    galleryCard(
        id = "comp.card.split.drawer",
        store = store,
        category = GalleryCategory.NavigationAndShells,
        title = "splitPane · drawerSheet",
        badge = "Workspace",
        subtitle = "Container-query two-pane inspector and dvh-safe native <dialog> slide-over drawer sheet.",
        keywords = "splitPane drawerSheet drawer sheet inspector slide-over",
        kotlinDsl = """
            splitPane("split", detailOpen = store.splitDetailOpen, primary = { ... }, detail = { ... })
            drawerSheet("drawer", handle = c.drawerOverlay, title = "Entity Inspector", closeAction = c.closeDrawerBtn) { ... }
        """,
    ) {
        column("comp.split.col", gap = Space.Md) {
            row("comp.split.controls", gap = Space.Md, align = FlexAlign.Center, justify = FlexJustify.Between) {
                switchToggle("comp.split.sw", c.splitDetailToggle, label = "Show SplitPane Detail Inspector")
                row("comp.drawer.controls", gap = Space.Sm, align = FlexAlign.Center) {
                    choiceGroup("comp.drawer.place", c.drawerPlacement, label = "Drawer Edge Spec", layout = FlexDirection.Row)
                    button("comp.drawer.open.btn", c.openDrawerBtn, "Open DrawerSheet", variant = ButtonVariant.Primary)
                }
            }

            splitPane(
                id = "comp.splitpane.demo",
                primaryLabel = "SplitPane primary workspace",
                detailLabel = "SplitPane detail inspector",
                detailOpen = store.splitDetailOpen,
                minPaneWidth = Rem(14.0),
                primary = {
                    column("comp.split.p.col", gap = Space.Xs) {
                        text("comp.split.p.h", "Primary Workspace (<section>)", emphasis = TextEmphasis.Label)
                        text("comp.split.p.b", "Uses RepeatAutoFit inside containerBox so panes stack gracefully on narrow screens.", tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
                    }
                },
                detail = {
                    column("comp.split.d.col", gap = Space.Xs) {
                        text("comp.split.d.h", "Detail Inspector (<aside>)", emphasis = TextEmphasis.Label)
                        text("comp.split.d.b", "Toggle visibility reactively with zero layout thrash.", tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
                    }
                },
            )

            drawerSheet(
                id = "comp.drawer.demo",
                handle = c.drawerOverlay,
                title = "Cluster Entity Inspector",
                subtitle = "Native <dialog> drawerSheet with 72dvh scrollBox body.",
                placement = DrawerPlacement.End,
                closeAction = c.closeDrawerBtn,
                closeLabel = "Close",
                footer = {
                    statusBadge("comp.drawer.ftr.b", store.drawerPlacement.map { "Container: drawer-${it.name.lowercase()}" }, tone = BadgeTone.Info)
                },
            ) {
                column("comp.drawer.body", gap = Space.Sm) {
                    text("comp.drawer.p1", "This slide-over sheet renders on SurfaceLayer.Modal and uses logical CSS container queries (zero raw vh units).")
                    text("comp.drawer.p2", store.drawerPlacement.map { "Selected edge spec: DrawerPlacement.${it.name}" }, tone = TextTone.Secondary, emphasis = TextEmphasis.Code)
                }
            }
        }
    }
}

private fun TopologyScope.renderDataAndCollectionComponents(
    store: GalleryStore,
    c: GalleryContract,
) {
    galleryCard(
        id = "comp.card.datatable",
        store = store,
        category = GalleryCategory.DataAndCollections,
        title = "dataTable · paginationBar · emptyState · filterChipBar",
        badge = "Data & Collections",
        badgeTone = BadgeTone.Success,
        subtitle = "Sortable aria-sort table with per-row badges/actions, empty-state fallback, guarded pagination, and reactive filter chips.",
        keywords = "dataTable table sort paginationBar emptyState filterChipBar chips filter",
        kotlinDsl = """
            dataTable(
                id = "services",
                caption = "Production Services",
                handle = c.dataTableRows,
                columns = listOf(DataTableColumn.text("name", "Service", sortable = true) { it.name }, ...),
                sortHandle = c.tableSortChoice,
                sortDirection = store.tableSortDirection,
            )
            paginationBar("pager", summary = c.paginationReadout, prevAction = c.prevPageAction, nextAction = c.nextPageAction)
        """,
    ) {
        column("comp.data.col", gap = Space.Md) {
            row("comp.data.toolbar", gap = Space.Md, align = FlexAlign.Center, justify = FlexJustify.Between) {
                row("comp.data.toggles", gap = Space.Sm, align = FlexAlign.Center) {
                    button(
                        id = "comp.table.dir.btn",
                        handle = c.toggleSortDir,
                        label = store.tableSortDirection.map { "Sort Direction: ${it.name}" },
                        variant = ButtonVariant.Secondary,
                    )
                    switchToggle("comp.table.empty.sw", c.tableEmptyToggle, label = "Simulate Empty Table")
                }
                button("comp.chips.restore.btn", c.restoreFilterTags, "Restore Filter Chips", variant = ButtonVariant.Ghost)
            }

            filterChipBar(
                id = "comp.filterchips.demo",
                handle = c.filterTagList,
                labelOf = { it.label },
                removeActionOf = { it.remove },
                toneOf = { tag ->
                    when (tag.tone) {
                        "Info" -> BadgeTone.Info
                        "Success" -> BadgeTone.Success
                        "Warning" -> BadgeTone.Warning
                        else -> BadgeTone.Neutral
                    }
                },
                clearAllAction = c.clearFilterTags,
                clearAllLabel = "Clear All Chips",
                emptyText = "All filter chips cleared — click Restore Filter Chips above.",
                ariaLabel = "Active service filters",
            )

            dataTable(
                id = "comp.datatable.demo",
                caption = "Production Services (Sortable Semantic DataTable)",
                handle = c.dataTableRows,
                sortHandle = c.tableSortChoice,
                sortDirection = store.tableSortDirection,
                sortLabel = "Sort Services",
                columns = listOf(
                    DataTableColumn.text<GalleryServiceRow, DataTableRowContract>(
                        key = "name",
                        header = "Service",
                        sortable = true,
                        emphasis = TextEmphasis.Label,
                    ) { it.name },
                    DataTableColumn.text<GalleryServiceRow, DataTableRowContract>(
                        key = "region",
                        header = "Region",
                    ) { it.region },
                    DataTableColumn.text<GalleryServiceRow, DataTableRowContract>(
                        key = "latency",
                        header = "Latency",
                        align = CellAlign.End,
                        sortable = true,
                        emphasis = TextEmphasis.Code,
                    ) { "${it.latencyMs} ms" },
                    DataTableColumn.custom<GalleryServiceRow, DataTableRowContract>(
                        key = "status",
                        header = "Status",
                        sortable = true,
                    ) { itemSignal, _ ->
                        val initialTone = if (itemSignal.currentUntracked().healthy) BadgeTone.Success else BadgeTone.Warning
                        statusBadge(
                            id = "${this.id}.status.badge",
                            label = itemSignal.map { it.status },
                            tone = initialTone,
                        )
                    },
                    DataTableColumn.custom<GalleryServiceRow, DataTableRowContract>(
                        key = "actions",
                        header = "Action",
                        align = CellAlign.End,
                    ) { itemSignal, rowContract ->
                        button(
                            id = "${this.id}.toggle.btn",
                            handle = rowContract.toggleHealth,
                            label = itemSignal.map { if (it.healthy) "Degrade" else "Recover" },
                            variant = ButtonVariant.Ghost,
                            accessibleLabel = itemSignal.map { "Toggle health for ${it.name}" },
                        )
                    },
                ),
                emptyContent = {
                    emptyState(
                        id = "comp.datatable.empty.panel",
                        title = "No services match filter",
                        description = "Toggle 'Simulate Empty Table' off or click below to restore the production rows.",
                        primaryAction = c.tableRestoreRows,
                        primaryLabel = "Restore Table Rows",
                        headingLevel = 4,
                    )
                },
            )

            paginationBar(
                id = "comp.pagination.demo",
                summary = c.paginationReadout,
                prevAction = c.prevPageAction,
                nextAction = c.nextPageAction,
                pageSizeHandle = c.pageSizeChoice,
                pageSizeLabel = "Page size",
                prevLabel = "Prev Page",
                nextLabel = "Next Page",
                ariaLabel = "Dataset pagination",
            )

            emptyState(
                id = "comp.emptystate.standalone",
                title = "Zero Incidents Recorded",
                description = store.emptyStateStatus,
                primaryAction = c.emptyStateRecoverBtn,
                primaryLabel = "Seed Sample Incident",
                headingLevel = 4,
                tone = SurfaceTone.Surface2,
                icon = {
                    svg("comp.emptystate.icon", viewBox = "0 0 24 24", accessibleLabel = null, inlineSize = Px(28), blockSize = Px(28)) {
                        circle(cx = "12", cy = "12", r = "9", fill = "none", stroke = "var(--blok-focus-ring)", strokeWidth = "2")
                        path(d = "M 8 12 L 11 15 L 16 9", fill = "none", stroke = "var(--blok-tone-success-ink)", strokeWidth = "2", strokeLinecap = "round")
                    }
                },
            )
        }
    }

    galleryCard(
        id = "comp.card.cards.metrics",
        store = store,
        category = GalleryCategory.DataAndCollections,
        title = "statusBadge · metricCard · statStrip · progressBar · entityCard · workstreamCard · descriptionCard · keyValueGrid",
        badge = "Cards & KPIs",
        subtitle = "Semantic badges, KPI strips, reactive progress bars, operational entity/workstream cards, and copyable <dl> metadata.",
        keywords = "statusBadge metricCard statStrip progressBar entityCard workstreamCard descriptionCard keyValueGrid",
        kotlinDsl = """
            statStrip("kpis", items = listOf(StatItem("rev", "Revision", store.revisionReadoutSignal, tone = BadgeTone.Info)))
            entityCard("ent", title = "Edge Rollout", progress = store.entityProgress, primaryAction = c.entityAdvanceAction, primaryLabel = "Advance +15%")
            descriptionCard("meta", title = "Release Manifest", items = listOf(KeyValueItem.copyable("sha", "Commit SHA", constSignal("9f4c2e1"), c.copyCommitSha)))
        """,
    ) {
        column("comp.cards.col", gap = Space.Md) {
            row("comp.badges.row", gap = Space.Xs, align = FlexAlign.Center) {
                statusBadge("comp.badge.neutral", "Neutral", tone = BadgeTone.Neutral)
                statusBadge("comp.badge.info", "Info", tone = BadgeTone.Info)
                statusBadge("comp.badge.success", "Success", tone = BadgeTone.Success)
                statusBadge("comp.badge.warning", "Warning", tone = BadgeTone.Warning)
                statusBadge("comp.badge.danger", "Danger", tone = BadgeTone.Danger)
            }

            statStrip(
                id = "comp.statstrip.demo",
                items = listOf(
                    StatItem("s1", "MVCC Chronicle", store.revisionReadoutSignal, detail = constSignal("Atomic rollback ready"), tone = BadgeTone.Info),
                    StatItem("s2", "Audit Status", store.auditSummarySignal, detail = constSignal("Headless verified"), tone = BadgeTone.Success),
                    StatItem("s3", "Active Services", store.serviceRows.map { "${it.size} nodes" }, detail = constSignal("Multi-region"), tone = BadgeTone.Neutral),
                ),
            )

            grid("comp.entity.grid", columns = RepeatAutoFit(Rem(16.0)), gap = Space.Md) {
                metricCard(
                    id = "comp.metric.demo",
                    label = "Standalone MetricCard",
                    value = store.entityProgress.map { "$it%" },
                    detail = constSignal("OKLCH Surface1 + BadgeTone.Success"),
                    badgeText = store.entityStatusLabel,
                    badgeTone = BadgeTone.Success,
                )

                entityCard(
                    id = "comp.entity.demo",
                    title = "EntityCard · Edge Gateway",
                    subtitle = "Domain-neutral card with progressBar & action footer.",
                    statusLabel = store.entityStatusLabel,
                    statusTone = BadgeTone.Info,
                    progress = store.entityProgress,
                    progressLabel = "Canary Saturation",
                    primaryAction = c.entityAdvanceAction,
                    primaryLabel = "Advance Entity +15%",
                    secondaryAction = c.entityResetAction,
                    secondaryLabel = "Reset Entity",
                    headingLevel = 4,
                )
            }

            workstreamCard(
                id = "comp.workstream.demo",
                title = "WorkstreamCard · WasmJS Runtime Parity",
                subtitle = "Specialized operational workflow wrapper over entityCard.",
                statusLabel = store.workstreamStatusLabel,
                statusTone = BadgeTone.Success,
                progress = store.workstreamProgress,
                primaryAction = c.workstreamAdvanceAction,
                primaryLabel = "Advance Workstream +20%",
            )

            progressBar(
                id = "comp.progressbar.demo",
                label = "Standalone SVG ProgressBar",
                value = store.entityProgress,
                max = 100,
                suffix = "%",
                tone = BadgeTone.Info,
            )

            descriptionCard(
                id = "comp.desccard.demo",
                title = "DescriptionCard & KeyValueGrid",
                subtitle = "Container-query <dl>/<dt>/<dd> grid with disambiguated Copy ActionHandles.",
                columns = 2,
                headingLevel = 3,
                badgeText = constSignal("Verified Manifest"),
                badgeTone = BadgeTone.Success,
                items = listOf(
                    KeyValueItem.copyable("cluster", "Cluster ID", constSignal("aegis-prod-01"), c.copyClusterId, copyLabel = "Copy"),
                    KeyValueItem.copyable("sha", "Commit SHA", constSignal("9f4c2e1"), c.copyCommitSha, copyLabel = "Copy"),
                    KeyValueItem(id = "mode", label = "Active Theme", value = store.activeThemeSummary),
                    KeyValueItem(id = "copy-log", label = "Last Copy Action", value = store.lastCopiedField, emphasis = TextEmphasis.Caption),
                ),
            )
        }
    }

    galleryCard(
        id = "comp.card.stepper.timeline",
        store = store,
        category = GalleryCategory.DataAndCollections,
        title = "stepper · wizardHeader · timelineFeed · activityLog",
        badge = "Workflows & Audits",
        subtitle = "Multi-step progression with live SimulatedGuard Blocked indicator, wizard progress header, and chronological audit feeds.",
        keywords = "stepper wizardHeader timelineFeed activityLog steps timeline audit",
        kotlinDsl = """
            stepper("rel.steps", steps = releaseStepItems(store.guardLocked), stepHandle = c.releaseStepperChoice)
            wizardHeader("wiz", title = "Provisioning Wizard", steps = wizardStageItems(), stepHandle = c.wizardStageChoice)
            activityLog("audit.log", entries = recentEntries)
        """,
    ) {
        column("comp.workflow.col", gap = Space.Md) {
            stepper(
                id = "comp.stepper.demo",
                steps = releaseStepItems(store.guardLocked),
                stepHandle = c.releaseStepperChoice,
                selectorLabel = "Jump to Release Step",
                ariaLabel = "Release pipeline steps",
            )

            wizardHeader(
                id = "comp.wizard.demo",
                title = "Provisioning WizardHeader",
                subtitle = "Combines step-counter statusBadge, progressBar, and interactive stepper.",
                steps = wizardStageItems(),
                stepHandle = c.wizardStageChoice,
                selectorLabel = "Wizard Stage",
                navAriaLabel = "Provisioning wizard steps",
                headingLevel = 4,
            )

            grid("comp.feeds.grid", columns = RepeatAutoFit(Rem(16.0)), gap = Space.Md) {
                timelineFeed(
                    id = "comp.timeline.demo",
                    title = "TimelineFeed",
                    headingLevel = 4,
                    entries = listOf(
                        TimelineEntry(
                            id = "t1",
                            timestamp = "12:01:04Z",
                            actor = "SemanticAuditor",
                            actorTone = BadgeTone.Success,
                            title = "Contrast & Landmarks Verified",
                            detail = "0 violations across 4 ThemeSpec presets.",
                        ),
                        TimelineEntry(
                            id = "t2",
                            timestamp = "12:02:18Z",
                            actor = "Chronicle",
                            actorTone = BadgeTone.Info,
                            title = "State Transition Committed",
                            diffSnippet = "- guardLocked: true\n+ guardLocked: false",
                            diffLanguage = "diff",
                        ),
                    ),
                )

                activityLog(
                    id = "comp.activity.demo",
                    title = "ActivityLog",
                    headingLevel = 4,
                    entries = listOf(
                        TimelineEntry(
                            id = "a1",
                            timestamp = "12:04:00Z",
                            actor = "ChaosExplorer",
                            actorTone = BadgeTone.Warning,
                            title = "500-Step Fuzz Sweep Passed",
                            detail = "All DomainInvariants held across randomized intent streams.",
                        ),
                    ),
                )
            }
        }
    }
}

private fun TopologyScope.renderFeedbackAndFormComponents(
    store: GalleryStore,
    c: GalleryContract,
) {
    galleryCard(
        id = "comp.card.formcard",
        store = store,
        category = GalleryCategory.FeedbackAndModals,
        title = "formCard · formSection · fieldRow · settingToggleCard",
        badge = "Forms & Settings",
        badgeTone = BadgeTone.Info,
        subtitle = "Zero-privilege FormCard with live SimulatedGuard validation banner, H2→H3 FormSections, FieldRow, and SettingToggleCard.",
        keywords = "formCard formSection fieldRow settingToggleCard settings form validation",
        kotlinDsl = """
            formCard("svc.form", handle = c.formCardHandle, title = "Service Config", submitAction = c.formCardSubmitAction) {
                formSection("sec1", title = "Identity") {
                    textInput("name", c.formCardServiceName, label = "Service Name")
                }
                fieldRow("region.row", title = "Deployment Region", handle = c.formCardRegion)
                settingToggleCard("strict.row", title = "Strict Contract Mode", handle = c.formCardStrictMode)
            }
        """,
    ) {
        column("comp.formcard.wrap", gap = Space.Sm) {
            formCard(
                id = "comp.formcard.demo",
                handle = c.formCardHandle,
                title = "Service Deployment Configuration",
                description = "Clear Service Name below 3 chars to trigger formCard's automatic SimulatedGuard validation alertBanner.",
                submitAction = c.formCardSubmitAction,
                submitLabel = "Save Service Config",
                cancelAction = c.formCardResetAction,
                cancelLabel = "Reset FormCard",
                tone = SurfaceTone.Surface2,
            ) {
                formSection(
                    id = "comp.formsec.identity",
                    title = "Service Identity",
                    description = "Phantom-typed HeadingSectionScope automatically renders this heading as <h3>.",
                ) {
                    grid("comp.formcard.inputs", columns = RepeatAutoFit(Rem(14.0)), gap = Space.Sm) {
                        textInput(
                            id = "comp.fc.svc",
                            handle = c.formCardServiceName,
                            label = "Service Name",
                            placeholder = "aegis-edge-router",
                        )
                        textInput(
                            id = "comp.fc.email",
                            handle = c.formCardOwnerEmail,
                            label = "On-Call Owner Email",
                            kind = InputKind.Email,
                        )
                    }
                }

                formSection(
                    id = "comp.formsec.policy",
                    title = "Runtime Policies",
                    showDivider = true,
                ) {
                    fieldRow(
                        id = "comp.fieldrow.demo",
                        title = "Primary Region (fieldRow)",
                        description = "Universal settings row binding ChoiceHandle directly to selectField.",
                        handle = c.formCardRegion,
                        controlLabel = "Primary Region",
                    )
                    settingToggleCard(
                        id = "comp.settingtoggle.demo",
                        title = "Strict Bijective Accounting (settingToggleCard)",
                        description = "Composes fieldRow with an end-side WAI-ARIA switchToggle.",
                        handle = c.formCardStrictMode,
                        toggleLabel = "Strict Bijective Accounting",
                    )
                }
            }
            text("comp.formcard.saved", store.formCardSavedText, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
        }
    }

    galleryCard(
        id = "comp.card.feedback",
        store = store,
        category = GalleryCategory.FeedbackAndModals,
        title = "alertBanner · notificationRegion / toastStack · loadingState · skeletonCard",
        badge = "Feedback",
        subtitle = "Contrast-verified banners, deterministic Chronicle-backed toasts with Dismiss/Undo, and aria-busy skeleton placeholders.",
        keywords = "alertBanner toastStack notificationRegion toast loadingState skeletonCard loading",
        kotlinDsl = """
            notificationRegion("toasts", handle = c.toastList, label = "Gallery Notifications")
            loadingState("load", label = "Syncing Chronicle...", busy = store.loadingBusy)
            skeletonCard("skel", label = "Loading deployment card", lines = 3, showFooter = true)
        """,
    ) {
        column("comp.feedback.col", gap = Space.Md) {
            grid("comp.banners.grid", columns = RepeatAutoFit(Rem(14.0)), gap = Space.Sm) {
                alertBanner("comp.banner.info", title = "Info Banner", message = "OKLCH SurfaceTone.Info with verified APCA contrast.", tone = BadgeTone.Info)
                alertBanner("comp.banner.success", title = "Success Banner", message = "All domain invariants satisfied.", tone = BadgeTone.Success)
                alertBanner("comp.banner.warn", title = "Warning Banner", message = "Approaching 85% replica quota headroom.", tone = BadgeTone.Warning)
                alertBanner("comp.banner.danger", title = "Danger Banner", message = "Invariant rollback prevented invalid commit.", tone = BadgeTone.Danger)
            }

            surface("comp.toasts.panel", tone = SurfaceTone.Surface2, padding = Space.Md, tag = "div") {
                column("comp.toasts.col", gap = Space.Sm) {
                    row("comp.toasts.triggers", gap = Space.Sm, align = FlexAlign.Center) {
                        text("comp.toasts.lbl", "Push Live Toast:", emphasis = TextEmphasis.Label, tag = "span")
                        button("comp.toast.btn.ok", c.pushSuccessToast, "Push Success Toast", variant = ButtonVariant.Primary)
                        button("comp.toast.btn.warn", c.pushWarningToast, "Push Warning Toast", variant = ButtonVariant.Secondary)
                        button("comp.toast.btn.err", c.pushDangerToast, "Push Danger Toast", variant = ButtonVariant.Danger)
                    }
                    notificationRegion(
                        id = "comp.notification.region",
                        handle = c.toastList,
                        label = "Gallery live notifications",
                        politeness = LivePoliteness.Polite,
                        emptyText = "No active toasts — click any Push button above.",
                    )
                }
            }

            row("comp.loading.ctrl", align = FlexAlign.Center) {
                switchToggle("comp.loading.sw", c.loadingBusyToggle, label = "Set aria-busy='true' on LoadingState & SkeletonCard")
            }

            grid("comp.loading.grid", columns = RepeatAutoFit(Rem(15.0)), gap = Space.Md) {
                loadingState(
                    id = "comp.loading.demo",
                    label = "Syncing MVCC Chronicle",
                    detail = "Reduced-motion-safe SVG progress ring + surface placeholder rows.",
                    busy = store.loadingBusy,
                    placeholderRows = 2,
                )
                skeletonCard(
                    id = "comp.skeleton.demo",
                    label = "Loading entity metrics card",
                    lines = 3,
                    showMedia = false,
                    showFooter = true,
                    busy = store.loadingBusy,
                )
            }
        }
    }

    galleryCard(
        id = "comp.card.modals.menus",
        store = store,
        category = GalleryCategory.FeedbackAndModals,
        title = "confirmDialog · menuPopover · commandBar · commandPalette · accordionGroup · bottomActionBar",
        badge = "Overlays & Actions",
        badgeTone = BadgeTone.Warning,
        subtitle = "SimulatedGuard predicted-impact modal, anchored dropdown menu, Cmd+K palette, FAQ accordion, and 44px touch action bar.",
        keywords = "confirmDialog menuPopover commandBar commandPalette accordionGroup bottomActionBar modal cmd+k",
        kotlinDsl = """
            confirmDialog(
                id = "purge.confirm",
                overlay = c.confirmOverlay,
                title = "Purge Expired Snapshots?",
                message = "Deletes snapshots older than 30 days.",
                confirmAction = c.confirmPurgeAction,
                cancelAction = c.confirmCancelAction,
            )
            commandPalette("cmdk", overlayHandle = c.paletteOverlay, searchHandle = c.paletteSearch, resultsHandle = c.paletteResults)
        """,
    ) {
        column("comp.modals.col", gap = Space.Md) {
            surface("comp.confirm.panel", tone = SurfaceTone.Surface2, padding = Space.Md, tag = "div") {
                column("comp.confirm.col", gap = Space.Sm) {
                    row("comp.confirm.row", gap = Space.Md, align = FlexAlign.Center, justify = FlexJustify.Between) {
                        switchToggle("comp.confirm.guard.sw", c.confirmGuardToggle, label = "Maintenance Window Open (Allow Purge)")
                        button("comp.confirm.open.btn", c.openConfirmBtn, "Open ConfirmDialog", variant = ButtonVariant.Danger)
                    }
                    text("comp.confirm.status", store.confirmStatusText, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
                }
            }

            confirmDialog(
                id = "comp.confirm.demo",
                overlay = c.confirmOverlay,
                title = "Purge Expired Chronicle Snapshots?",
                message = "Confirming removes archived snapshots. Toggle 'Maintenance Window Open' to preview SimulatedGuard allowed vs blocked banners.",
                confirmAction = c.confirmPurgeAction,
                confirmLabel = "Confirm Purge",
                cancelAction = c.confirmCancelAction,
                cancelLabel = "Cancel Purge",
                destructive = true,
                showImpactPreview = true,
            )

            row("comp.menus.row", gap = Space.Md, align = FlexAlign.Center, justify = FlexJustify.Between) {
                menuPopover(
                    id = "comp.menupopover.demo",
                    overlay = c.menuOverlay,
                    triggerAction = c.menuTriggerBtn,
                    triggerLabel = "Snapshot Menu",
                    items = listOf(
                        MenuActionItem("dup", c.menuDuplicateAction, "Duplicate Snapshot", ButtonVariant.Ghost),
                        MenuActionItem("exp", c.menuExportAction, "Export Chronicle JSON", ButtonVariant.Ghost),
                        MenuActionItem("arc", c.menuArchiveAction, "Archive Workspace", ButtonVariant.Danger),
                    ),
                )
                button("comp.palette.open.btn", c.openPaletteBtn, "Open CommandPalette (Cmd+K)", variant = ButtonVariant.Primary)
            }
            text("comp.menu.status", store.menuActionStatus, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
            text("comp.palette.status", store.lastPaletteCommand, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)

            commandBar(
                id = "comp.commandbar.demo",
                searchHandle = c.commandBarSearch,
                searchLabel = "CommandBar Filter",
                searchPlaceholder = "Filter actions or resources...",
                actions = listOf(
                    c.commandBarRun to "Run Quick Audit",
                    c.commandBarExport to "Export Trace",
                ),
            )
            text("comp.commandbar.status", store.commandBarStatus, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)

            commandPalette(
                id = "comp.palette.demo",
                overlayHandle = c.paletteOverlay,
                searchHandle = c.paletteSearch,
                resultsHandle = c.paletteResults,
                title = "Blok Command Palette",
                searchLabel = "Search gallery commands",
                shortcutHint = "Cmd+K",
                closeAction = c.closePaletteBtn,
                closeLabel = "Close",
            )

            accordionGroup(
                id = "comp.accordion.demo",
                items = listOf(
                    AccordionItem(
                        id = "zero-priv",
                        title = "Why are :blok-components strictly zero-privilege?",
                        initiallyOpen = true,
                    ) {
                        text("comp.acc.1", "Every component composes public :blok-primitives and BlokContract APIs only — no custom SemanticNode subtypes or runtime special cases.")
                    },
                    AccordionItem(
                        id = "headless",
                        title = "How does headless SemanticAuditor verification work?",
                    ) {
                        text("comp.acc.2", "Because state, layout, contrast math, and contracts live in Kotlin commonMain, every invariant runs headlessly in milliseconds.")
                    },
                ),
            )

            column("comp.bottombar.wrap", gap = Space.Xs) {
                bottomActionBar(
                    id = "comp.bottombar.demo",
                    actions = listOf(
                        c.bottomBarDeploy to "Deploy Changes (44px)",
                        c.bottomBarDiff to "Inspect Diff (44px)",
                    ),
                )
                text("comp.bottombar.status", store.bottomBarStatus, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
            }
        }
    }
}

private fun TopologyScope.renderAnalyticsAndMarketingComponents(
    store: GalleryStore,
    c: GalleryContract,
) {
    galleryCard(
        id = "comp.card.analytics",
        store = store,
        category = GalleryCategory.AnalyticsAndMarketing,
        title = "sparkline · barList · donutMeter",
        badge = "Pure-SVG Analytics",
        badgeTone = BadgeTone.Success,
        subtitle = "Zero-JS reactive SVG charts hydrated surgically using theme tokens — mutate all three live below.",
        keywords = "sparkline barList donutMeter svg chart analytics gauge",
        kotlinDsl = """
            sparkline("rps", label = "Requests / sec", values = store.sparklineSeries, summary = store.sparklineSummary)
            barList("regions", title = "Traffic by Region", items = listOf(BarListItem("us", "us-east-1", store.bar0)))
            donutMeter("slo", label = "SLO Budget Remaining", value = store.donutDouble, detail = store.donutDetail)
        """,
    ) {
        column("comp.analytics.col", gap = Space.Md) {
            row("comp.analytics.controls", gap = Space.Sm, align = FlexAlign.Center) {
                button("comp.spark.append.btn", c.sparklineAppendBtn, "Append Sparkline Point", variant = ButtonVariant.Primary)
                button("comp.spark.reset.btn", c.sparklineResetBtn, "Reset Sparkline", variant = ButtonVariant.Ghost)
                button("comp.bars.rebal.btn", c.barListRebalanceBtn, "Rebalance BarList", variant = ButtonVariant.Secondary)
            }

            grid("comp.analytics.grid", columns = RepeatAutoFit(Rem(15.0)), gap = Space.Md) {
                sparkline(
                    id = "comp.sparkline.demo",
                    label = "Edge Throughput (Sparkline)",
                    values = store.sparklineSeries,
                    summary = store.sparklineSummary,
                    tone = BadgeTone.Info,
                    fillArea = true,
                )

                barList(
                    id = "comp.barlist.demo",
                    title = "Traffic by Region (BarList)",
                    headingLevel = 4,
                    maxValue = 100.0,
                    items = listOf(
                        BarListItem("us", "us-east-1", store.bar0, store.bar0.map { "${it.toInt()}%" }, BadgeTone.Info),
                        BarListItem("eu", "eu-central-1", store.bar1, store.bar1.map { "${it.toInt()}%" }, BadgeTone.Success),
                        BarListItem("ap", "ap-northeast-1", store.bar2, store.bar2.map { "${it.toInt()}%" }, BadgeTone.Warning),
                        BarListItem("sa", "sa-east-1", store.bar3, store.bar3.map { "${it.toInt()}%" }, BadgeTone.Neutral),
                    ),
                )

                column("comp.donut.wrap", gap = Space.Sm) {
                    donutMeter(
                        id = "comp.donut.demo",
                        label = "SLO Budget (DonutMeter)",
                        value = store.donutDouble,
                        detail = store.donutDetail,
                        tone = BadgeTone.Success,
                    )
                    rangeInput(
                        id = "comp.donut.rng",
                        handle = c.donutSlider,
                        label = "Adjust Donut Gauge",
                        valueSuffix = "%",
                    )
                }
            }
        }
    }

    galleryCard(
        id = "comp.card.marketing",
        store = store,
        category = GalleryCategory.AnalyticsAndMarketing,
        title = "heroSection · featureGrid · pricingTierCard",
        badge = "Marketing",
        badgeTone = BadgeTone.Info,
        subtitle = "Landing-page hero with CtaTrigger actions/links, auto-fit capability cards, and reactive billing pricing tiers.",
        keywords = "heroSection featureGrid pricingTierCard cta marketing landing pricing",
        kotlinDsl = """
            heroSection("hero", title = "Verify Before You Mount", lead = "...", primaryCta = CtaTrigger.Action(c.heroPrimaryAction, "Start Audit"), headingLevel = 4)
            featureGrid("feats", items = listOf(FeatureItem("mvcc", "MVCC Chronicle", "Atomic rollback...")), headingLevel = 4)
            pricingTierCard("pro", tier = proTier, cta = CtaTrigger.Action(c.selectProPlan, "Choose Pro"), headingLevel = 4)
        """,
    ) {
        column("comp.marketing.col", gap = Space.Md) {
            heroSection(
                id = "comp.hero.demo",
                eyebrow = "Kotlin Multiplatform Web UI",
                eyebrowTone = BadgeTone.Success,
                title = "Write-Optimized for Agents, Review-Optimized for Staff+",
                lead = "Compose contrast-verified, bijectively audited web UIs across JVM SSR, JS, and WasmJS with zero virtual DOM.",
                headingLevel = 4,
                tone = SurfaceTone.Surface2,
                primaryCta = CtaTrigger.Action(c.heroPrimaryAction, "Start Headless Audit"),
                secondaryCta = CtaTrigger.Link(c.heroSecondaryLink, "Read Architecture Spec"),
                media = {
                    metricCard(
                        id = "comp.hero.media.card",
                        label = "Live Audit Verdict",
                        value = store.auditSummarySignal,
                        detail = store.heroActionStatus,
                        tone = SurfaceTone.Surface1,
                        badgeText = constSignal("OKLCH + APCA"),
                        badgeTone = BadgeTone.Info,
                    )
                },
            )

            featureGrid(
                id = "comp.features.demo",
                headingLevel = 4,
                minCardWidth = Rem(14.0),
                items = listOf(
                    FeatureItem(
                        id = "bijective",
                        title = "Bijective Contracts",
                        description = "Every ActionHandle has a UI trigger and every control binds a declared handle.",
                        badge = "Verified",
                        badgeTone = BadgeTone.Success,
                    ),
                    FeatureItem(
                        id = "oklch",
                        title = "OKLCH + APCA Math",
                        description = "Perceptual hover/active tokens synthesized and contrast-checked in pure Kotlin.",
                        badge = "Zero-CSS-Guess",
                        badgeTone = BadgeTone.Info,
                    ),
                    FeatureItem(
                        id = "mvcc",
                        title = "MVCC Chronicle",
                        description = "Dry-run SimulatedGuards predict invariant blocks before users ever click.",
                        badge = "Deterministic",
                        badgeTone = BadgeTone.Warning,
                    ),
                ),
            )

            row("comp.pricing.hdr", justify = FlexJustify.Between, align = FlexAlign.Center) {
                choiceGroup(
                    id = "comp.pricing.billing.choice",
                    handle = c.billingCycleChoice,
                    label = "Billing Interval",
                    layout = FlexDirection.Row,
                )
                text("comp.pricing.note", store.selectedPlanNote, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
            }

            grid("comp.pricing.grid", columns = RepeatAutoFit(Rem(16.0)), gap = Space.Md) {
                pricingTierCard(
                    id = "comp.pricing.pro",
                    headingLevel = 4,
                    tier = PricingTier(
                        id = "pro",
                        name = "Pro Team",
                        price = store.proTierPrice,
                        billingPeriod = "/ seat / month",
                        summary = "For product teams shipping audited KMP web UIs.",
                        highlightBadge = "Most Popular",
                        highlightTone = BadgeTone.Success,
                        featured = true,
                        features = listOf(
                            "JVM SSR + JS & WasmJS hydration",
                            "SemanticAuditor + ChaosExplorer CI",
                            "4 built-in OKLCH ThemeSpec archetypes",
                        ),
                    ),
                    cta = CtaTrigger.Action(c.selectProPlan, "Select Pro Team"),
                )
                pricingTierCard(
                    id = "comp.pricing.ent",
                    headingLevel = 4,
                    tier = PricingTier(
                        id = "enterprise",
                        name = "Enterprise Platform",
                        price = store.enterpriseTierPrice,
                        billingPeriod = "/ seat / month",
                        summary = "Multi-cluster MCP automation and custom design systems.",
                        highlightBadge = "SLA 99.99%",
                        highlightTone = BadgeTone.Info,
                        featured = false,
                        features = listOf(
                            "Dedicated MCP server & FlightRecorder",
                            "Custom multi-seed OKLCH brand systems",
                            "Priority Staff+ architecture reviews",
                        ),
                    ),
                    cta = CtaTrigger.Action(c.selectEnterprisePlan, "Select Enterprise"),
                )
            }
        }
    }
}
