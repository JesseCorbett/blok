@file:OptIn(BlokInternal::class)

package dev.blok.components

import dev.blok.BlokInternal
import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.NodeId
import dev.blok.chronicle.TransactionOutcome
import dev.blok.chronicle.asSignal
import dev.blok.chronicle.constSignal
import dev.blok.chronicle.map
import dev.blok.contract.ActionHandle
import dev.blok.contract.BlokContract
import dev.blok.contract.Bound
import dev.blok.contract.ChoiceHandleOption
import dev.blok.contract.ListHandle
import dev.blok.contract.ProjectionId
import dev.blok.primitives.ButtonVariant
import dev.blok.primitives.CellAlign
import dev.blok.primitives.SortDirection
import dev.blok.primitives.TextEmphasis
import dev.blok.primitives.button
import dev.blok.primitives.link
import dev.blok.primitives.svg
import dev.blok.primitives.text
import dev.blok.spec.BlokDefinition
import dev.blok.spec.BlokStore
import dev.blok.spec.IntentCodec
import dev.blok.spec.SemanticAuditor
import dev.blok.style.Px
import dev.blok.style.ThemeMode
import dev.blok.style.ThemeSpec
import dev.blok.topology.ConditionalNode
import dev.blok.topology.KeyedListNode
import dev.blok.topology.PrimitiveElementNode
import dev.blok.topology.SemanticNode
import dev.blok.topology.SvgNode
import dev.blok.topology.TopologyScope
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private enum class CatalogSort { Name, Latency }

private enum class ReleaseStep { Configure, Verify, Promote }

private data class ServiceRow(
    val id: String,
    val name: String,
    val status: String,
    val latencyMs: Int,
)

private data class ActiveFilter(
    val id: String,
    val label: String,
)

private sealed interface CatalogIntent {
    data class SetSort(val col: CatalogSort) : CatalogIntent
    data object FlipSortDirection : CatalogIntent
    data class InspectService(val id: String) : CatalogIntent
    data class RestartService(val id: String) : CatalogIntent
    data object ClearServices : CatalogIntent
    data object RestoreServices : CatalogIntent
    data object PrevPage : CatalogIntent
    data object NextPage : CatalogIntent
    data class SetPageSize(val size: Int) : CatalogIntent
    data class RemoveFilter(val id: String) : CatalogIntent
    data object ClearAllFilters : CatalogIntent
    data class CopyMetadata(val key: String) : CatalogIntent
    data class SelectStep(val step: ReleaseStep) : CatalogIntent
    data object DeployEntity : CatalogIntent
    data object ArchiveEntity : CatalogIntent
    data object OpenPalette : CatalogIntent
    data object ClosePalette : CatalogIntent
    data class SetPaletteQuery(val query: String) : CatalogIntent
    data class RunCommand(val commandId: String) : CatalogIntent
    data object CloseDrawer : CatalogIntent
    data object ApplyDrawer : CatalogIntent
    data object StartTrial : CatalogIntent
    data object NavigateDocs : CatalogIntent
    data object SelectStarterPlan : CatalogIntent
    data object SelectProPlan : CatalogIntent
    data class SetThemeMode(val mode: ThemeMode) : CatalogIntent
}

private object CatalogIntentCodec : IntentCodec<CatalogIntent> {
    override fun intentName(intent: CatalogIntent): String = intent::class.simpleName ?: "CatalogIntent"
    override fun encodePayload(intent: CatalogIntent): String = "{}"
    override fun decode(intentName: String, payloadJson: String): CatalogIntent = CatalogIntent.FlipSortDirection
}

private class ServiceRowContract(
    rowId: String,
    serviceSignal: dev.blok.chronicle.Signal<ServiceRow>,
) : BlokContract() {
    val openLink = navigation<CatalogIntent>(
        id = "svc.$rowId.link",
        href = serviceSignal.map { "/services/${it.id}" },
        required = true,
        description = "Open service details",
    ) { CatalogIntent.InspectService(rowId) }

    val restart = action<CatalogIntent>(
        id = "svc.$rowId.restart",
        description = "Restart service $rowId",
    ) { CatalogIntent.RestartService(rowId) }
}

private class FilterChipItemContract(
    filterId: String,
) : BlokContract() {
    val remove = action<CatalogIntent>(
        id = "filter.$filterId.remove",
        description = "Remove filter $filterId",
    ) { CatalogIntent.RemoveFilter(filterId) }
}

private class CatalogStore(chronicle: Chronicle) : BlokStore(chronicle, "catalog") {
    val themeMode by cell(ThemeMode.Dark)
    val sortCol by cell(CatalogSort.Name)
    val sortDir by cell(SortDirection.Ascending)
    val services by cell(
        listOf(
            ServiceRow("api", "Edge API", "Healthy", 18),
            ServiceRow("worker", "Queue Worker", "Degraded", 94),
        ),
    )
    val page by cell(1)
    val totalPages by cell(3)
    val pageSize by cell(25)
    val activeFilters by cell(
        listOf(
            ActiveFilter("region", "Region: us-east"),
            ActiveFilter("tier", "Tier: critical"),
        ),
    )
    val activeStep by cell(ReleaseStep.Verify)
    val entityStatus by cell("Active")
    val entityProgress by cell(72)
    val paletteOpen by cell(true)
    val paletteQuery by cell("")
    val drawerOpen by cell(true)
    val detailOpen by cell(true)
    val sparklineSamples by cell(listOf(12.0, 18.0, 15.0, 26.0, 31.0))
    val cpuLoad by cell(64.0)
    val memoryLoad by cell(42.0)
    val sloScore by cell(75.0)
    val proPrice by cell("$49")
    val lastAction by cell("")

    val allCommands: List<CommandItem> = listOf(
        CommandItem("deploy", "Deploy Release", category = "Release", description = "Ship staged build", shortcut = "G D", tone = BadgeTone.Success),
        CommandItem("logs", "Tail Logs", category = "Ops", description = "Stream live stderr", shortcut = "G L", tone = BadgeTone.Info),
    )

    val filteredCommands by computed("catalog.filteredCommands") {
        val q = paletteQuery.value.trim().lowercase()
        if (q.isEmpty()) allCommands else allCommands.filter { it.title.lowercase().contains(q) }
    }

    val pageSummary by computed("catalog.pageSummary") {
        "Page ${page.value} of ${totalPages.value} (${pageSize.value}/page)"
    }
}

private class CatalogContract(store: CatalogStore) : BlokContract() {
    val serviceRows = list<ServiceRow, ServiceRowContract>(
        id = "catalog.services",
        items = store.services,
        keyOf = { it.id },
        itemContract = { key, item -> ServiceRowContract(key, item) },
        description = "Service catalog table rows",
    )

    val sortColumn = choice<CatalogSort, CatalogIntent>(
        id = "catalog.sort",
        selected = store.sortCol,
        options = listOf(
            ChoiceHandleOption(CatalogSort.Name, "Name", key = "name"),
            ChoiceHandleOption(CatalogSort.Latency, "Latency", key = "latency"),
        ),
        description = "Sort services by column",
    ) { CatalogIntent.SetSort(it) }

    val restoreServices = action<CatalogIntent>(
        id = "catalog.services.restore",
        required = false,
        description = "Restore default services",
    ) { CatalogIntent.RestoreServices }

    val pageSummary = readout(
        id = "catalog.page.summary",
        value = store.pageSummary,
        description = "Current page summary",
    )

    val prevPage = action<CatalogIntent>(
        id = "catalog.page.prev",
        description = "Previous page",
    ) { CatalogIntent.PrevPage }

    val nextPage = action<CatalogIntent>(
        id = "catalog.page.next",
        description = "Next page",
    ) { CatalogIntent.NextPage }

    val pageSize = choice<Int, CatalogIntent>(
        id = "catalog.page.size",
        selected = store.pageSize,
        options = listOf(
            ChoiceHandleOption(10, "10", key = "10"),
            ChoiceHandleOption(25, "25", key = "25"),
            ChoiceHandleOption(50, "50", key = "50"),
        ),
        description = "Rows per page",
    ) { CatalogIntent.SetPageSize(it) }

    val filterList = list<ActiveFilter, FilterChipItemContract>(
        id = "catalog.filters",
        items = store.activeFilters,
        keyOf = { it.id },
        itemContract = { key, _ -> FilterChipItemContract(key) },
        description = "Active filter chips",
    )

    val clearFilters = action<CatalogIntent>(
        id = "catalog.filters.clear",
        description = "Clear all active filters",
    ) { CatalogIntent.ClearAllFilters }

    val copyClusterId = action<CatalogIntent>(
        id = "catalog.meta.copyCluster",
        description = "Copy cluster identifier",
    ) { CatalogIntent.CopyMetadata("cluster") }

    val copyCommitSha = action<CatalogIntent>(
        id = "catalog.meta.copyCommit",
        description = "Copy commit SHA",
    ) { CatalogIntent.CopyMetadata("commit") }

    val wizardStep = choice<ReleaseStep, CatalogIntent>(
        id = "catalog.wizard.step",
        selected = store.activeStep,
        options = listOf(
            ChoiceHandleOption(ReleaseStep.Configure, "Configure", key = "configure"),
            ChoiceHandleOption(ReleaseStep.Verify, "Verify", key = "verify"),
            ChoiceHandleOption(ReleaseStep.Promote, "Promote", key = "promote"),
        ),
        description = "Release wizard step",
    ) { CatalogIntent.SelectStep(it) }

    val pipelineReadout = readout(
        id = "catalog.pipeline.step",
        value = store.activeStep,
        formatter = { "Active stage: ${it.name}" },
        description = "Current release stage readout",
    )

    val deployEntity = action<CatalogIntent>(
        id = "catalog.entity.deploy",
        description = "Deploy entity",
    ) { CatalogIntent.DeployEntity }

    val archiveEntity = action<CatalogIntent>(
        id = "catalog.entity.archive",
        description = "Archive entity",
    ) { CatalogIntent.ArchiveEntity }

    val paletteOverlay = overlay<CatalogIntent>(
        id = "catalog.palette.overlay",
        isOpen = store.paletteOpen,
        onClose = { CatalogIntent.ClosePalette },
        onOpen = { CatalogIntent.OpenPalette },
        description = "Command palette modal",
    )

    val paletteSearch = textField<CatalogIntent>(
        id = "catalog.palette.search",
        value = store.paletteQuery,
        description = "Filter commands",
    ) { CatalogIntent.SetPaletteQuery(it) }

    val paletteResults = list<CommandItem, CommandItemContract<CatalogIntent>>(
        id = "catalog.palette.results",
        items = store.filteredCommands,
        keyOf = { it.id },
        itemContract = { key, _ ->
            CommandItemContract(commandId = key, description = "Run $key") {
                CatalogIntent.RunCommand(key)
            }
        },
        description = "Filtered commands",
    )

    val closePalette = action<CatalogIntent>(
        id = "catalog.palette.close",
        description = "Dismiss command palette",
    ) { CatalogIntent.ClosePalette }

    val drawerOverlay = overlay<CatalogIntent>(
        id = "catalog.drawer.overlay",
        isOpen = store.drawerOpen,
        onClose = { CatalogIntent.CloseDrawer },
        description = "Inspector drawer sheet",
    )

    val closeDrawer = action<CatalogIntent>(
        id = "catalog.drawer.close",
        description = "Close inspector drawer",
    ) { CatalogIntent.CloseDrawer }

    val applyDrawer = action<CatalogIntent>(
        id = "catalog.drawer.apply",
        description = "Apply drawer settings",
    ) { CatalogIntent.ApplyDrawer }

    val startTrial = action<CatalogIntent>(
        id = "catalog.hero.trial",
        description = "Start free trial",
    ) { CatalogIntent.StartTrial }

    val docsLink = navigation<CatalogIntent>(
        id = "catalog.hero.docs",
        href = "/docs",
        required = true,
        description = "Read documentation",
    ) { CatalogIntent.NavigateDocs }

    val selectStarter = action<CatalogIntent>(
        id = "catalog.plan.starter",
        description = "Choose Starter tier",
    ) { CatalogIntent.SelectStarterPlan }

    val selectPro = action<CatalogIntent>(
        id = "catalog.plan.pro",
        description = "Choose Pro tier",
    ) { CatalogIntent.SelectProPlan }
}

class DataCatalogComponentsTest {

    private fun buildCatalogDefinition(): BlokDefinition<CatalogStore, CatalogIntent, Unit> {
        val theme = ThemeSpec.synthesize()
        return BlokDefinition(
            id = "blok.data.catalog.suite",
            description = "Wave 2B Data, Collection, Workflow, SVG Analytics & Marketing components",
            theme = theme,
            intentCodec = CatalogIntentCodec,
            createStore = { CatalogStore(it) },
            intentDescriptors = emptyList(),
            registerInvariants = { chronicle, store ->
                chronicle.registerInvariant("page.bounds", "Page must remain within 1..totalPages") {
                    val p = store.page.value
                    val maxP = store.totalPages.value
                    if (p < 1) {
                        dev.blok.chronicle.InvariantVerdict.Fail("Already on the first page")
                    } else if (p > maxP) {
                        dev.blok.chronicle.InvariantVerdict.Fail("Already on the last page")
                    } else {
                        dev.blok.chronicle.InvariantVerdict.Pass
                    }
                }
            },
            transition = { store, intent ->
                when (intent) {
                    is CatalogIntent.SetSort -> store.sortCol.set(intent.col)
                    CatalogIntent.FlipSortDirection -> {
                        val next = if (store.sortDir.currentUntracked() == SortDirection.Ascending) {
                            SortDirection.Descending
                        } else {
                            SortDirection.Ascending
                        }
                        store.sortDir.set(next)
                    }
                    is CatalogIntent.InspectService -> store.lastAction.set("inspect:${intent.id}")
                    is CatalogIntent.RestartService -> store.lastAction.set("restart:${intent.id}")
                    CatalogIntent.ClearServices -> store.services.set(emptyList())
                    CatalogIntent.RestoreServices -> store.services.set(
                        listOf(ServiceRow("api", "Edge API", "Healthy", 18)),
                    )
                    CatalogIntent.PrevPage -> store.page.set(store.page.currentUntracked() - 1)
                    CatalogIntent.NextPage -> store.page.set(store.page.currentUntracked() + 1)
                    is CatalogIntent.SetPageSize -> store.pageSize.set(intent.size)
                    is CatalogIntent.RemoveFilter -> store.activeFilters.set(
                        store.activeFilters.currentUntracked().filterNot { it.id == intent.id },
                    )
                    CatalogIntent.ClearAllFilters -> store.activeFilters.set(emptyList())
                    is CatalogIntent.CopyMetadata -> store.lastAction.set("copy:${intent.key}")
                    is CatalogIntent.SelectStep -> store.activeStep.set(intent.step)
                    CatalogIntent.DeployEntity -> {
                        store.entityStatus.set("Deployed")
                        store.entityProgress.set(100)
                    }
                    CatalogIntent.ArchiveEntity -> store.entityStatus.set("Archived")
                    CatalogIntent.OpenPalette -> store.paletteOpen.set(true)
                    CatalogIntent.ClosePalette -> store.paletteOpen.set(false)
                    is CatalogIntent.SetPaletteQuery -> store.paletteQuery.set(intent.query)
                    is CatalogIntent.RunCommand -> store.lastAction.set("cmd:${intent.commandId}")
                    CatalogIntent.CloseDrawer -> store.drawerOpen.set(false)
                    CatalogIntent.ApplyDrawer -> store.lastAction.set("drawer:apply")
                    CatalogIntent.StartTrial -> store.lastAction.set("hero:trial")
                    CatalogIntent.NavigateDocs -> store.lastAction.set("hero:docs")
                    CatalogIntent.SelectStarterPlan -> store.lastAction.set("plan:starter")
                    CatalogIntent.SelectProPlan -> store.lastAction.set("plan:pro")
                    is CatalogIntent.SetThemeMode -> store.themeMode.set(intent.mode)
                }
                emptyList()
            },
            titleSignal = { constSignal("Blok Data & Catalog Showcase") },
            themeModeSignal = { it.themeMode },
            contractFactory = { CatalogContract(it) },
            projections = mapOf(
                ProjectionId.Default to { store ->
                    val c = contract as CatalogContract

                    // 1. Marketing: Hero Section (H1)
                    heroSection(
                        id = "hero.main",
                        title = "Deterministic Web UIs for Kotlin Teams".asSignal,
                        lead = "Compose verified, zero-privilege interfaces with OKLCH contrast guarantees.".asSignal,
                        primaryCta = CtaTrigger.Action(c.startTrial, "Start Free Trial".asSignal),
                        secondaryCta = CtaTrigger.Link(c.docsLink, "Read Docs".asSignal),
                        eyebrow = "Blok v0.1".asSignal,
                        eyebrowTone = BadgeTone.Info.asSignal,
                    ) {
                        donutMeter(
                            id = "hero.slo",
                            label = "SLO Compliance".asSignal,
                            value = store.sloScore,
                            max = 100.0.asSignal,
                            detail = constSignal("30-day rolling window"),
                            tone = BadgeTone.Success.asSignal,
                        )
                    }

                    // 2. Upgraded Semantic <table> dataTable with sortable aria-sort, rich ItemC cells & emptyState
                    dataTable(
                        id = "tbl.services",
                        caption = "Production Services".asSignal,
                        handle = c.serviceRows,
                        columns = listOf(
                            DataTableColumn.custom(
                                key = "name",
                                header = "Service".asSignal,
                                sortable = true,
                            ) { item, rowContract ->
                                link(
                                    id = "${this.id}.name.link",
                                    handle = rowContract.openLink,
                                    label = item.map { it.name },
                                )
                            },
                            DataTableColumn.custom(
                                key = "status",
                                header = "Status".asSignal,
                            ) { item, _ ->
                                statusBadge(
                                    id = "${this.id}.status.badge",
                                    label = item.map { it.status },
                                    tone = BadgeTone.Info.asSignal,
                                )
                            },
                            DataTableColumn.text(
                                key = "latency",
                                header = "Latency".asSignal,
                                align = CellAlign.End,
                                sortable = true,
                                emphasis = TextEmphasis.Code,
                            ) { "${it.latencyMs} ms" },
                            DataTableColumn.custom(
                                key = "actions",
                                header = "Actions".asSignal,
                                align = CellAlign.End,
                            ) { item, rowContract ->
                                button(
                                    id = "${this.id}.restart.btn",
                                    handle = rowContract.restart,
                                    label = "Restart".asSignal,
                                    variant = ButtonVariant.Secondary.asSignal,
                                    accessibleLabel = item.map { "Restart ${it.name}" },
                                )
                            },
                        ),
                        sortHandle = c.sortColumn,
                        sortDirection = store.sortDir,
                        emptyMessage = "No services match the current filter.",
                        emptyContent = {
                            emptyState(
                                id = "tbl.services.emptyState",
                                title = "No services found".asSignal,
                                description = "Restore default production services to continue inspecting traffic.".asSignal,
                                primaryAction = c.restoreServices,
                                primaryLabel = "Restore Services".asSignal,
                                icon = {
                                    svg(
                                        id = "tbl.services.emptyIcon",
                                        viewBox = "0 0 24 24",
                                        accessibleLabel = null,
                                        inlineSize = Px(28),
                                        blockSize = Px(28),
                                    ) {
                                        circle(cx = "12", cy = "12", r = "9", fill = "none", stroke = "var(--blok-border-strong)", strokeWidth = "2")
                                    }
                                },
                            )
                        },
                    )

                    // 3. Pagination Bar
                    paginationBar(
                        id = "pager.services",
                        summary = c.pageSummary,
                        prevAction = c.prevPage,
                        nextAction = c.nextPage,
                        pageSizeHandle = c.pageSize,
                    )

                    // 4. Filter Chip Bar (reactive ListHandle)
                    filterChipBar(
                        id = "chips.active",
                        handle = c.filterList,
                        labelOf = { it.label },
                        removeActionOf = { it.remove },
                        toneOf = { BadgeTone.Info },
                        clearAllAction = c.clearFilters,
                    )

                    // 5. Description Card & Key-Value Grid with mixed text() + copyable() covariant items
                    descriptionCard(
                        id = "desc.cluster",
                        title = "Cluster Metadata".asSignal,
                        subtitle = "Verified runtime snapshot".asSignal,
                        badgeText = constSignal("Healthy"),
                        badgeTone = BadgeTone.Success.asSignal,
                        items = listOf(
                            KeyValueItem.copyable(
                                id = "clusterId",
                                label = "Cluster ID".asSignal,
                                value = constSignal("prod-us-east-01"),
                                copyAction = c.copyClusterId,
                            ),
                            KeyValueItem.copyable(
                                id = "commitSha",
                                label = "Commit SHA".asSignal,
                                value = constSignal("9a4c2f1"),
                                copyAction = c.copyCommitSha,
                            ),
                            KeyValueItem.text(
                                id = "region",
                                label = "Region".asSignal,
                                value = constSignal("us-east-1"),
                            ),
                        ),
                    )

                    // 6. Wizard Header (ChoiceHandle) & Read-Only Stepper (ReadoutHandle)
                    val releaseSteps = listOf(
                        StepItem("configure", ReleaseStep.Configure, "Configure".asSignal, "Validate cluster parameters".asSignal),
                        StepItem("verify", ReleaseStep.Verify, "Verify".asSignal, "Run headless SemanticAuditor checks".asSignal),
                        StepItem(
                            "promote",
                            ReleaseStep.Promote,
                            "Promote".asSignal,
                            "Roll traffic to 100%".asSignal,
                            status = store.activeStep.map { step ->
                                when (step) {
                                    ReleaseStep.Promote -> StepStatus.Current
                                    ReleaseStep.Configure -> StepStatus.Blocked
                                    ReleaseStep.Verify -> StepStatus.Upcoming
                                }
                            },
                        ),
                    )
                    wizardHeader(
                        id = "wiz.release",
                        title = "Release Pipeline".asSignal,
                        subtitle = "Three-stage guarded rollout".asSignal,
                        steps = releaseSteps,
                        stepHandle = c.wizardStep,
                        navAriaLabel = "Release wizard steps".asSignal,
                    )
                    stepper(
                        id = "step.readonly",
                        steps = releaseSteps,
                        currentStep = c.pipelineReadout,
                        ariaLabel = "Pipeline status steps".asSignal,
                    )

                    // 7. Timeline Feed / Activity Log
                    activityLog(
                        id = "log.audit",
                        title = "Deployment Activity".asSignal,
                        entries = listOf(
                            TimelineEntry(
                                id = "evt1",
                                timestamp = "2026-12-08 14:20 UTC".asSignal,
                                actor = "release-bot".asSignal,
                                actorTone = BadgeTone.Info.asSignal,
                                title = "Started canary verification".asSignal,
                                detail = "Shifted 10% of edge traffic to revision 42.".asSignal,
                                diffSnippet = "- trafficWeight: 0\n+ trafficWeight: 10".asSignal,
                            ),
                            TimelineEntry(
                                id = "evt2",
                                timestamp = "2026-12-08 14:25 UTC".asSignal,
                                actor = "sre-oncall".asSignal,
                                actorTone = BadgeTone.Success.asSignal,
                                title = "Approved promotion gate".asSignal,
                            ),
                        ),
                    )

                    // 8. Generalized Entity Card + Split Pane
                    splitPane(
                        id = "split.inspector",
                        primaryLabel = "Service overview".asSignal,
                        detailLabel = "Telemetry inspector".asSignal,
                        detailOpen = store.detailOpen,
                        primary = {
                            entityCard(
                                id = "entity.gateway",
                                title = "Edge Gateway".asSignal,
                                subtitle = "Multi-region ingress controller".asSignal,
                                statusLabel = store.entityStatus,
                                statusTone = BadgeTone.Info.asSignal,
                                progress = store.entityProgress,
                                primaryAction = c.deployEntity,
                                primaryLabel = "Deploy Gateway".asSignal,
                                secondaryAction = c.archiveEntity,
                                secondaryLabel = "Archive Gateway".asSignal,
                                body = {
                                    text("entity.gateway.summary", "Serving 48k req/s across 3 zones.".asSignal)
                                },
                            )
                        },
                        detail = {
                            // 9. Pure-SVG Analytics (Sparkline & BarList)
                            sparkline(
                                id = "spark.latency",
                                label = "P95 Latency".asSignal,
                                values = store.sparklineSamples,
                                summary = constSignal("31 ms"),
                                tone = BadgeTone.Info.asSignal,
                                fillArea = true,
                            )
                            barList(
                                id = "bars.resources",
                                title = "Resource Utilization".asSignal,
                                items = listOf(
                                    BarListItem("cpu", "CPU".asSignal, store.cpuLoad, store.cpuLoad.map { "${it.toInt()}%" }, BadgeTone.Warning.asSignal),
                                    BarListItem("mem", "Memory".asSignal, store.memoryLoad, store.memoryLoad.map { "${it.toInt()}%" }, BadgeTone.Success.asSignal),
                                ),
                                maxValue = 100.0.asSignal,
                            )
                        },
                    )

                    // 10. Marketing: Feature Grid & Pricing Tier Cards
                    featureGrid(
                        id = "mkt.features",
                        headingLevel = 3,
                        items = listOf(
                            FeatureItem(
                                id = "zero-priv",
                                title = "Zero-Privilege Components".asSignal,
                                description = "Built strictly atop public primitives with zero renderer special cases.".asSignal,
                                badge = "Core".asSignal,
                                icon = {
                                    svg(
                                        id = "mkt.features.icon.zp",
                                        viewBox = "0 0 16 16",
                                        accessibleLabel = null,
                                        inlineSize = Px(16),
                                        blockSize = Px(16),
                                    ) {
                                        rect(x = "2", y = "2", width = "12", height = "12", rx = "3", fill = "var(--blok-tone-info-border)")
                                    }
                                },
                            ),
                            FeatureItem(
                                id = "pure-svg",
                                title = "Zero-JS SVG Charts".asSignal,
                                description = "Sparklines, bar lists, and donut gauges that SSR and hydrate cleanly.".asSignal,
                                badge = "Analytics".asSignal,
                                badgeTone = BadgeTone.Success.asSignal,
                            ),
                        ),
                    )
                    pricingTierCard(
                        id = "plan.starter",
                        headingLevel = 3,
                        tier = PricingTier(
                            id = "starter",
                            name = "Starter".asSignal,
                            price = "$0".asSignal,
                            billingPeriod = "/ month".asSignal,
                            summary = "For solo builders and open-source tools".asSignal,
                            features = listOf("Unlimited components".asSignal, "Headless JVM audits".asSignal),
                        ),
                        cta = CtaTrigger.Action(c.selectStarter, "Choose Starter".asSignal),
                    )
                    pricingTierCard(
                        id = "plan.pro",
                        headingLevel = 3,
                        tier = PricingTier(
                            id = "pro",
                            name = "Pro".asSignal,
                            price = store.proPrice,
                            billingPeriod = "/ seat / month".asSignal,
                            summary = "For engineering teams shipping mission-critical UIs".asSignal,
                            highlightBadge = "Most Popular".asSignal,
                            highlightTone = BadgeTone.Success.asSignal,
                            featured = true,
                            features = listOf(
                                "Everything in Starter".asSignal,
                                "ChaosExplorer CI verification".asSignal,
                                "Multi-projection contracts".asSignal,
                            ),
                        ),
                        cta = CtaTrigger.Action(c.selectPro, "Choose Pro".asSignal),
                    )

                    // 11. Command Palette (Cmd+K Modal)
                    commandPalette(
                        id = "cmd.palette",
                        overlayHandle = c.paletteOverlay,
                        searchHandle = c.paletteSearch,
                        resultsHandle = c.paletteResults,
                        closeAction = c.closePalette,
                    )

                    // 12. Drawer Sheet (<dialog> slide-over / bottom sheet)
                    drawerSheet(
                        id = "sheet.inspector",
                        handle = c.drawerOverlay,
                        title = "Inspector Settings".asSignal,
                        subtitle = "Configure live telemetry streams".asSignal,
                        placement = DrawerPlacement.End,
                        closeAction = c.closeDrawer,
                        footer = {
                            button(
                                id = "sheet.inspector.apply",
                                handle = c.applyDrawer,
                                label = "Apply Settings".asSignal,
                                variant = ButtonVariant.Primary.asSignal,
                            )
                        },
                    ) {
                        text("sheet.inspector.help", "Adjust polling cadence and filter criteria.".asSignal)
                    }
                },
            ),
        )
    }

    @Test
    fun allWave2BComponentsPassSemanticAuditorInDarkAndLightModesAndReactCorrectly() {
        val definition = buildCatalogDefinition()
        val instance = definition.instantiate()
        val chronicle = instance.chronicle
        val doc = instance.document
        val theme = definition.theme

        // 1. Dark mode SemanticAuditor pass (0 violations)
        val darkAudit = SemanticAuditor.audit(doc, chronicle, theme)
        assertTrue(darkAudit.passed, "Expected zero Dark mode audit violations, got: ${darkAudit.violations}")
        assertEquals(0, darkAudit.violations.size)

        // 2. Light mode SemanticAuditor pass (0 violations)
        instance.dispatch(CatalogIntent.SetThemeMode(ThemeMode.Light))
        val lightDoc = instance.buildDocument(ProjectionId.Default)
        val lightAudit = SemanticAuditor.audit(lightDoc, chronicle, theme)
        assertTrue(lightAudit.passed, "Expected zero Light mode audit violations, got: ${lightAudit.violations}")
        assertEquals(0, lightAudit.violations.size)

        // Switch back to Dark for reactive state checks on `doc`
        instance.dispatch(CatalogIntent.SetThemeMode(ThemeMode.Dark))

        val nodes = flattenAllNodes(doc.children).associateBy { it.id.value }

        // Verify upgraded semantic <table> dataTable structure & reactive aria-sort
        val tableNode = nodes.getValue("tbl.services.table") as PrimitiveElementNode
        assertEquals("table", tableNode.tag)
        assertNotNull(nodes["tbl.services.scroll"], "4-column table should wrap inside scrollBox")
        val theadNode = nodes.getValue("tbl.services.thead") as PrimitiveElementNode
        assertEquals("thead", theadNode.tag)
        val nameTh = nodes.getValue("tbl.services.col.name") as PrimitiveElementNode
        val latencyTh = nodes.getValue("tbl.services.col.latency") as PrimitiveElementNode
        assertEquals("th", nameTh.tag)
        assertEquals("col", nameTh.staticAttrs["scope"])
        assertEquals("ascending", chronicle.readNow { nameTh.dynamicAttrs.getValue("aria-sort").value })
        assertEquals("none", chronicle.readNow { latencyTh.dynamicAttrs.getValue("aria-sort").value })

        // Flip sort column & direction and verify reactive aria-sort updates + subscribeBinding tracking
        val observedLatencySort = mutableListOf<String?>()
        val sortBinding = chronicle.subscribeBinding("test.tbl.sort") {
            observedLatencySort += latencyTh.dynamicAttrs.getValue("aria-sort").value
        }
        instance.dispatch(CatalogIntent.SetSort(CatalogSort.Latency))
        instance.dispatch(CatalogIntent.FlipSortDirection)
        assertEquals("none", chronicle.readNow { nameTh.dynamicAttrs.getValue("aria-sort").value })
        assertEquals("descending", chronicle.readNow { latencyTh.dynamicAttrs.getValue("aria-sort").value })
        assertEquals(listOf<String?>("none", "ascending", "descending"), observedLatencySort)
        sortBinding.dispose()

        // Verify tbodyKeyed uses containerTag="tbody" and rich per-row ItemC cells exist
        val tbodyKeyed = nodes.getValue("tbl.services.rows") as KeyedListNode<*>
        assertEquals("tbody", tbodyKeyed.containerTag)
        assertEquals(2, chronicle.readNow { tbodyKeyed.items.value.size })

        // Clear services and verify emptyState conditional activates & still audits cleanly
        instance.dispatch(CatalogIntent.ClearServices)
        assertEquals(0, chronicle.readNow { tbodyKeyed.items.value.size })
        val emptyConditional = nodes.getValue("tbl.services.empty") as ConditionalNode
        assertTrue(chronicle.readNow { emptyConditional.condition.value })
        val emptyAudit = SemanticAuditor.audit(doc, chronicle, theme)
        assertTrue(emptyAudit.passed, "Empty table state should pass audit: ${emptyAudit.violations}")

        // Verify paginationBar landmark & SimulatedGuard blocking Prev on page 1
        val pagerNav = nodes.getValue("pager.services") as PrimitiveElementNode
        assertEquals("nav", pagerNav.tag)
        assertEquals("Pagination", pagerNav.staticAttrs["aria-label"])
        val prevBtn = nodes.getValue("pager.services.prev") as PrimitiveElementNode
        val nextBtn = nodes.getValue("pager.services.next") as PrimitiveElementNode
        assertFalse(chronicle.readNow { prevBtn.guard!!.value.isAllowed }, "Prev should be blocked on page 1")
        assertTrue(chronicle.readNow { nextBtn.guard!!.value.isAllowed }, "Next should be allowed on page 1")
        instance.dispatch(CatalogIntent.NextPage)
        assertTrue(chronicle.readNow { prevBtn.guard!!.value.isAllowed }, "Prev should be allowed on page 2")
        val pagerSummary = nodes.getValue("pager.services.summary") as PrimitiveElementNode
        assertEquals("Page 2 of 3 (25/page)", chronicle.readNow { pagerSummary.text!!.value })

        // Verify descriptionCard / keyValueGrid emits semantic <dl>, <dt>, <dd>
        val dlNode = nodes.getValue("desc.cluster.dl") as PrimitiveElementNode
        assertEquals("dl", dlNode.tag)
        val dtNode = nodes.getValue("desc.cluster.dl.clusterId.term") as PrimitiveElementNode
        val ddNode = nodes.getValue("desc.cluster.dl.clusterId.detail") as PrimitiveElementNode
        assertEquals("dt", dtNode.tag)
        assertEquals("dd", ddNode.tag)

        // Verify stepper / wizardHeader ordered <ol>, aria-current="step" on active <li>, and reactive StepStatus
        val wizardList = nodes.getValue("wiz.release.stepper.list") as PrimitiveElementNode
        assertEquals("ol", wizardList.tag)
        val configureLi = nodes.getValue("wiz.release.stepper.list.configure") as PrimitiveElementNode
        val verifyLi = nodes.getValue("wiz.release.stepper.list.verify") as PrimitiveElementNode
        val promoteLi = nodes.getValue("wiz.release.stepper.list.promote") as PrimitiveElementNode
        assertEquals(null, chronicle.readNow { configureLi.dynamicAttrs["aria-current"]?.value })
        assertEquals("step", chronicle.readNow { verifyLi.dynamicAttrs["aria-current"]?.value })
        assertEquals(null, chronicle.readNow { promoteLi.dynamicAttrs["aria-current"]?.value })
        val verifyStatusLabel = nodes.getValue("wiz.release.stepper.list.verify.status.label") as PrimitiveElementNode
        val promoteStatusLabel = nodes.getValue("wiz.release.stepper.list.promote.status.label") as PrimitiveElementNode
        assertEquals("Current", chronicle.readNow { verifyStatusLabel.text!!.value })
        assertEquals("Upcoming", chronicle.readNow { promoteStatusLabel.text!!.value })
        instance.dispatch(CatalogIntent.SelectStep(ReleaseStep.Configure))
        assertEquals("step", chronicle.readNow { configureLi.dynamicAttrs["aria-current"]?.value })
        assertEquals(null, chronicle.readNow { verifyLi.dynamicAttrs["aria-current"]?.value })
        assertEquals("Blocked", chronicle.readNow { promoteStatusLabel.text!!.value })

        // Verify timelineFeed / activityLog emits <ol>, <time>, and <pre><code> diff
        val timelineList = nodes.getValue("log.audit.list") as PrimitiveElementNode
        assertEquals("ol", timelineList.tag)
        val timeEl = nodes.getValue("log.audit.evt1.time") as PrimitiveElementNode
        assertEquals("time", timeEl.tag)
        val diffPre = nodes.getValue("log.audit.evt1.diff") as PrimitiveElementNode
        assertEquals("pre", diffPre.tag)

        // Verify commandPalette dialog + reactive query filtering
        val paletteDialog = nodes.getValue("cmd.palette") as PrimitiveElementNode
        assertEquals("dialog", paletteDialog.tag)
        val paletteResults = nodes.getValue("cmd.palette.results") as KeyedListNode<*>
        assertEquals(2, chronicle.readNow { paletteResults.items.value.size })
        instance.dispatch(CatalogIntent.SetPaletteQuery("deploy"))
        assertEquals(1, chronicle.readNow { paletteResults.items.value.size })

        // Verify splitPane & drawerSheet (<dialog>, dvh scrollBox, zero raw vh)
        val splitDetail = nodes.getValue("split.inspector.detail") as PrimitiveElementNode
        assertEquals("aside", splitDetail.tag)
        val drawerDialog = nodes.getValue("sheet.inspector") as PrimitiveElementNode
        assertEquals("dialog", drawerDialog.tag)
        assertEquals("drawer-end", drawerDialog.staticAttrs["data-blok-container"])
        val drawerBody = nodes.getValue("sheet.inspector.body") as PrimitiveElementNode
        assertEquals("72dvh", drawerBody.inlineStyles["max-block-size"])

        // Verify Pure-SVG Analytics (sparkline, barList, donutMeter)
        val sparkSvg = nodes.getValue("spark.latency.chart") as SvgNode
        assertEquals("0 0 120 40", sparkSvg.viewBox)
        assertEquals("defs", sparkSvg.shapes[0].tag)
        assertEquals("path", sparkSvg.shapes[1].tag)
        assertEquals("polyline", sparkSvg.shapes[2].tag)
        val pointsBefore = chronicle.readNow { sparkSvg.shapes[2].dynamicAttrs.getValue("points").value }
        assertNotNull(pointsBefore)
        assertTrue(pointsBefore.contains(" "))

        val cpuBarSvg = nodes.getValue("bars.resources.cpu.bar") as SvgNode
        assertEquals("64", chronicle.readNow { cpuBarSvg.shapes[1].dynamicAttrs.getValue("width").value })

        val donutSvg = nodes.getValue("hero.slo.ring") as SvgNode
        assertEquals("0 0 100 100", donutSvg.viewBox)
        val activeRing = donutSvg.shapes[1]
        assertEquals("circle", activeRing.tag)
        assertEquals("251.3", activeRing.staticAttrs["stroke-dasharray"])
        assertEquals("62.8", chronicle.readNow { activeRing.dynamicAttrs.getValue("stroke-dashoffset").value })
        val centerText = donutSvg.shapes[2]
        assertEquals("text", centerText.tag)
        assertEquals("75%", chronicle.readNow { centerText.text!!.value })

        // Verify reactive SVG updates across Chronicle transactions
        val store = instance.store
        chronicle.transact("UpdateAnalytics") {
            store.sparklineSamples.set(listOf(10.0, 50.0, 90.0))
            store.cpuLoad.set(88.0)
            store.sloScore.set(50.0)
        }
        val pointsAfter = chronicle.readNow { sparkSvg.shapes[2].dynamicAttrs.getValue("points").value }
        assertNotNull(pointsAfter)
        assertFalse(pointsBefore == pointsAfter, "Sparkline polyline points should update reactively")
        assertEquals("88", chronicle.readNow { cpuBarSvg.shapes[1].dynamicAttrs.getValue("width").value })
        assertEquals("125.7", chronicle.readNow { activeRing.dynamicAttrs.getValue("stroke-dashoffset").value })
        assertEquals("50%", chronicle.readNow { centerText.text!!.value })

        // Verify marketing components (hero H1, featureGrid articles, pricingTierCard)
        val heroTitle = nodes.getValue("hero.main.title") as PrimitiveElementNode
        assertEquals("h1", heroTitle.tag)
        val featureCard = nodes.getValue("mkt.features.zero-priv") as PrimitiveElementNode
        assertEquals("article", featureCard.tag)
        val proTier = nodes.getValue("plan.pro") as PrimitiveElementNode
        assertEquals("article", proTier.tag)

        // Verify ZERO CSS footguns across the entire tree
        assertNoCssFootguns(doc.children)
    }

    @Test
    fun staticFilterChipBarEmptyTimelineAndValidationGuardsWorkCleanly() {
        val chronicle = Chronicle()
        val theme = ThemeSpec.synthesize()
        val dummyActionA = ActionHandle<CatalogIntent>(
            id = dev.blok.contract.HandleId("static.removeA"),
            intent = { CatalogIntent.RemoveFilter("a") },
        )
        val dummyActionB = ActionHandle<CatalogIntent>(
            id = dev.blok.contract.HandleId("static.removeB"),
            intent = { CatalogIntent.RemoveFilter("b") },
        )
        val dummyClear = ActionHandle<CatalogIntent>(
            id = dev.blok.contract.HandleId("static.clear"),
            intent = { CatalogIntent.ClearAllFilters },
        )

        val scope = TopologyScope(
            id = "doc.static",
            theme = theme,
            themeMode = constSignal(ThemeMode.Light),
        )

        scope.filterChipBar(
            id = "chips.static",
            chips = listOf(
                FilterChip("env", "Env: Prod".asSignal, dummyActionA, BadgeTone.Success.asSignal),
                FilterChip("owner", "Owner: Core".asSignal, dummyActionB, BadgeTone.Info.asSignal),
            ),
            clearAllAction = dummyClear,
        )
        scope.timelineFeed(
            id = "timeline.empty",
            entries = emptyList(),
            title = "Empty Audit Feed".asSignal,
        )
        scope.entityCard(
            id = "entity.readonly",
            title = "Read-Only Cluster".asSignal,
            subtitle = "No footer actions".asSignal,
            statusLabel = constSignal("Standby"),
            statusTone = BadgeTone.Neutral.asSignal,
        )
        scope.sparkline(
            id = "spark.flat",
            label = "Flat Metric".asSignal,
            values = listOf(5.0, 5.0, 5.0).asSignal,
            fillArea = false,
        )
        scope.donutMeter(
            id = "donut.static",
            label = "Static Ring".asSignal,
            value = 100.0.asSignal,
            max = 100.0.asSignal,
        )

        val doc = scope.buildDocument()
        val audit = SemanticAuditor.audit(doc, chronicle, theme)
        assertTrue(audit.passed, "Static components should pass audit in Light mode: ${audit.violations}")
        assertNoCssFootguns(doc.children)

        // Guard validations
        assertFailsWith<IllegalArgumentException> {
            scope.emptyState<Nothing>("bad.empty", title = "   ".asSignal, description = "Missing title".asSignal)
        }
        assertFailsWith<IllegalArgumentException> {
            scope.keyValueGrid<Nothing>("bad.kv", items = emptyList())
        }
        assertFailsWith<IllegalArgumentException> {
            scope.barList("bad.bar", items = emptyList())
        }
        assertFailsWith<IllegalArgumentException> {
            scope.donutMeter("bad.donut", label = "Zero Max".asSignal, value = 10.0.asSignal, max = 0.0.asSignal)
        }
        assertFailsWith<IllegalArgumentException> {
            scope.sparkline("bad.spark", label = " ".asSignal, values = listOf(1.0).asSignal)
        }
        assertFailsWith<IllegalArgumentException> {
            scope.featureGrid("bad.feat", items = emptyList())
        }
        assertFailsWith<IllegalArgumentException> {
            PricingTier(id = "bad", name = "Empty".asSignal, price = "$0".asSignal, features = emptyList())
        }
    }

    @Test
    fun reactiveStepperBarListKeyedFiltersAndCommandPaletteUpdateWithoutStaleSnapshots() {
        val chronicle = Chronicle()
        val theme = ThemeSpec.precision()
        val stepCell = chronicle.cell("reg.step", ReleaseStep.Configure)
        val aValue = chronicle.cell("reg.bar.a", 20.0)
        val bValue = chronicle.cell("reg.bar.b", 50.0)
        val filterCell = chronicle.cell(
            "reg.filters",
            listOf(ActiveFilter("region", "Region: us-east")),
        )
        val cmdCell = chronicle.cell(
            "reg.cmds",
            listOf(CommandItem("deploy", "Deploy", tone = BadgeTone.Info)),
        )
        val closeLabelCell = chronicle.cell("reg.close", "Close")
        val paletteTitleCell = chronicle.cell("reg.title", "Palette")
        val paletteOpenCell = chronicle.cell("reg.open", true)
        val paletteQueryCell = chronicle.cell("reg.query", "")

        val filterHandle = ListHandle<ActiveFilter, FilterChipItemContract>(
            id = dev.blok.contract.HandleId("reg.filters.h"),
            items = filterCell,
            keyOf = { it.id },
            itemContract = { key, _ -> FilterChipItemContract(key) },
        )
        val cmdHandle = ListHandle<CommandItem, CommandItemContract<CatalogIntent>>(
            id = dev.blok.contract.HandleId("reg.cmds.h"),
            items = cmdCell,
            keyOf = { it.id },
            itemContract = { key, _ ->
                CommandItemContract(commandId = key, description = "Run $key") { CatalogIntent.RunCommand(key) }
            },
        )
        val stepReadout = dev.blok.contract.ReadoutHandle(
            id = dev.blok.contract.HandleId("reg.step.ro"),
            value = stepCell,
            formatter = { it.name },
        )
        val overlayHandle = dev.blok.contract.OverlayHandle<CatalogIntent>(
            id = dev.blok.contract.HandleId("reg.pal.ov"),
            isOpen = paletteOpenCell,
            onClose = { CatalogIntent.ClosePalette },
        )
        val searchHandle = dev.blok.contract.TextFieldHandle<CatalogIntent>(
            id = dev.blok.contract.HandleId("reg.pal.search"),
            value = paletteQueryCell,
            onInput = { CatalogIntent.SetPaletteQuery(it) },
        )
        val closeAction = ActionHandle<CatalogIntent>(
            id = dev.blok.contract.HandleId("reg.pal.close"),
            intent = { CatalogIntent.ClosePalette },
        )

        val scope = TopologyScope(id = "doc.regressions", theme = theme)
        scope.stepper(
            id = "reg.stepper",
            steps = listOf(
                StepItem("cfg", ReleaseStep.Configure, "Configure".asSignal),
                StepItem("ver", ReleaseStep.Verify, "Verify".asSignal),
            ),
            currentStep = stepReadout,
            ariaLabel = "Release steps".asSignal,
        )
        scope.barList(
            id = "reg.bars",
            items = listOf(
                BarListItem("a", "Service A".asSignal, aValue),
                BarListItem("b", "Service B".asSignal, bValue),
            ),
            maxValue = null,
        )
        scope.filterChipBar(
            id = "reg.chipbar",
            handle = filterHandle,
            labelOf = { it.label },
            removeActionOf = { it.remove },
            toneOf = { if (it.label.contains("ALERT")) BadgeTone.Danger else BadgeTone.Info },
        )
        scope.commandPalette(
            id = "reg.palette",
            overlayHandle = overlayHandle,
            searchHandle = searchHandle,
            resultsHandle = cmdHandle,
            closeAction = closeAction,
            title = paletteTitleCell,
            closeLabel = closeLabelCell,
        )

        val doc = scope.buildDocument()
        val nodes = flattenAllNodes(doc.children).associateBy { it.id.value }

        // 1. stepper badge data-blok-surface reacts to stepCell changes
        val cfgBadge = nodes.getValue("reg.stepper.list.cfg.status") as PrimitiveElementNode
        val verBadge = nodes.getValue("reg.stepper.list.ver.status") as PrimitiveElementNode
        assertEquals("info", chronicle.readNow { cfgBadge.dynamicAttrs.getValue("data-blok-surface").value })
        assertEquals("neutral", chronicle.readNow { verBadge.dynamicAttrs.getValue("data-blok-surface").value })
        assertTrue(chronicle.transact("NextStep") { stepCell.set(ReleaseStep.Verify) } is TransactionOutcome.Committed)
        assertEquals("success", chronicle.readNow { cfgBadge.dynamicAttrs.getValue("data-blok-surface").value })
        assertEquals("info", chronicle.readNow { verBadge.dynamicAttrs.getValue("data-blok-surface").value })

        // 2. barList without explicit maxValue auto-scales reactively when a bar grows past initial max (50 -> 200)
        val aBarRect = (nodes.getValue("reg.bars.a.bar") as SvgNode).shapes[1]
        val bBarRect = (nodes.getValue("reg.bars.b.bar") as SvgNode).shapes[1]
        assertEquals("40", chronicle.readNow { aBarRect.dynamicAttrs.getValue("width").value })
        assertEquals("100", chronicle.readNow { bBarRect.dynamicAttrs.getValue("width").value })
        assertTrue(chronicle.transact("SpikeA") { aValue.set(200.0) } is TransactionOutcome.Committed)
        assertEquals("100", chronicle.readNow { aBarRect.dynamicAttrs.getValue("width").value })
        assertEquals("25", chronicle.readNow { bBarRect.dynamicAttrs.getValue("width").value })

        // 3. Keyed filterChipBar & commandPalette item tones update via KeyedSignal + closeLabel combine
        val keyedChips = nodes.getValue("reg.chipbar.chips") as KeyedListNode<ActiveFilter>
        val chipSig = chronicle.keyedSignal("k.chip", ActiveFilter("region", "Region: us-east"))
        val chipRow = keyedChips.renderItem("region", chipSig) as PrimitiveElementNode
        val chipBadge = flattenAllNodes(listOf(chipRow)).first { it.id.value == "reg.chipbar.chip.region" } as PrimitiveElementNode
        assertEquals("info", chronicle.readNow { chipBadge.dynamicAttrs.getValue("data-blok-surface").value })
        chipSig.updateValue(ActiveFilter("region", "Region: ALERT"))
        assertEquals("danger", chronicle.readNow { chipBadge.dynamicAttrs.getValue("data-blok-surface").value })
        chipSig.dispose()

        val closeBtn = nodes.getValue("reg.palette.close") as PrimitiveElementNode
        assertEquals("Close Palette", chronicle.readNow { closeBtn.dynamicAttrs.getValue("aria-label").value })
        assertTrue(chronicle.transact("Retitle") { closeLabelCell.set("Dismiss"); paletteTitleCell.set("Actions") } is TransactionOutcome.Committed)
        assertEquals("Dismiss Actions", chronicle.readNow { closeBtn.dynamicAttrs.getValue("aria-label").value })

        val keyedCmds = nodes.getValue("reg.palette.results") as KeyedListNode<CommandItem>
        val cmdSig = chronicle.keyedSignal("k.cmd", CommandItem("deploy", "Deploy", category = "Ops", tone = BadgeTone.Info))
        val cmdRow = keyedCmds.renderItem("deploy", cmdSig) as PrimitiveElementNode
        val cmdBadge = flattenAllNodes(listOf(cmdRow)).first { it.id.value == "reg.palette.cmd.deploy.cat" } as PrimitiveElementNode
        assertEquals("info", chronicle.readNow { cmdBadge.dynamicAttrs.getValue("data-blok-surface").value })
        cmdSig.updateValue(CommandItem("deploy", "Deploy", category = "Ops", tone = BadgeTone.Warning))
        assertEquals("warning", chronicle.readNow { cmdBadge.dynamicAttrs.getValue("data-blok-surface").value })
        cmdSig.dispose()
    }

    private fun flattenAllNodes(nodes: List<SemanticNode>): List<SemanticNode> {
        val result = mutableListOf<SemanticNode>()
        fun visit(node: SemanticNode) {
            result += node
            when (node) {
                is PrimitiveElementNode -> node.children.forEach(::visit)
                is ConditionalNode -> node.content.forEach(::visit)
                else -> Unit
            }
        }
        nodes.forEach(::visit)
        return result
    }

    private fun assertNoCssFootguns(nodes: List<SemanticNode>) {
        val rawHexRegex = Regex("#[0-9a-fA-F]{3,8}")
        val viewportUnitRegex = Regex("(?<![a-zA-Z])(vw|vh)(?![a-zA-Z])", RegexOption.IGNORE_CASE)
        val physicalProps = setOf(
            "margin-left",
            "margin-right",
            "padding-left",
            "padding-right",
            "border-left",
            "border-right",
            "left",
            "right",
        )

        fun walk(node: SemanticNode) {
            when (node) {
                is PrimitiveElementNode -> {
                    for ((prop, value) in node.inlineStyles) {
                        val lowerProp = prop.lowercase()
                        val lowerVal = value.lowercase()
                        assertFalse(lowerProp == "z-index", "Numeric z-index forbidden on ${node.id.value}")
                        assertFalse(lowerProp == "float", "CSS float forbidden on ${node.id.value}")
                        assertFalse(lowerProp in physicalProps, "Physical property '$prop' forbidden on ${node.id.value}")
                        assertFalse(
                            lowerProp == "overflow" && lowerVal == "hidden",
                            "overflow: hidden forbidden on ${node.id.value}",
                        )
                        assertFalse(
                            viewportUnitRegex.containsMatchIn(value),
                            "Raw vw/vh forbidden on ${node.id.value}: $prop=$value",
                        )
                        assertFalse(
                            rawHexRegex.containsMatchIn(value),
                            "Raw hex color forbidden on ${node.id.value}: $prop=$value",
                        )
                    }
                    node.children.forEach(::walk)
                }
                is ConditionalNode -> node.content.forEach(::walk)
                is SvgNode -> {
                    for ((prop, value) in node.inlineStyles) {
                        assertFalse(rawHexRegex.containsMatchIn(value), "Raw hex forbidden in svg style: $prop=$value")
                        assertFalse(viewportUnitRegex.containsMatchIn(value), "Raw vw/vh forbidden in svg style: $prop=$value")
                    }
                    fun walkShapes(shapes: List<dev.blok.topology.SvgShapeNode>) {
                        for (s in shapes) {
                            for ((attr, value) in s.staticAttrs) {
                                if (attr in setOf("fill", "stroke", "stop-color")) {
                                    assertFalse(rawHexRegex.containsMatchIn(value), "Raw hex forbidden in svg $attr=$value")
                                }
                            }
                            walkShapes(s.children)
                        }
                    }
                    walkShapes(node.shapes)
                }
                else -> Unit
            }
        }

        nodes.forEach(::walk)
    }
}
