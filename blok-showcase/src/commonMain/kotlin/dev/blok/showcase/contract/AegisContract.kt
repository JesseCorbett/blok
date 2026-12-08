package dev.blok.showcase.contract

import dev.blok.chronicle.Signal
import dev.blok.contract.ActionHandle
import dev.blok.contract.BlokContract
import dev.blok.contract.ChoiceHandle
import dev.blok.contract.ChoiceHandleOption
import dev.blok.contract.ListHandle
import dev.blok.contract.OverlayHandle
import dev.blok.contract.RangeFieldHandle
import dev.blok.contract.ReadoutHandle
import dev.blok.contract.TextFieldHandle
import dev.blok.showcase.model.AegisIntent
import dev.blok.showcase.model.AegisRoute
import dev.blok.showcase.model.AgentWorkstream
import dev.blok.showcase.model.ClusterPolicyIntent
import dev.blok.showcase.model.Priority
import dev.blok.showcase.model.ReleaseEnvironment
import dev.blok.showcase.model.SafetyGate
import dev.blok.showcase.model.StatusFilter
import dev.blok.showcase.model.WorkstreamSort
import dev.blok.showcase.model.WorkstreamStatus
import dev.blok.showcase.state.AegisStore

/**
 * Reactive per-item [BlokContract] for a single [AgentWorkstream] row in keyed projections.
 *
 * Every readout and action precondition derives directly from the reactive [item] [Signal]
 * (backed by `KeyedSignal` at runtime), so in-place workstream status or cost updates patch
 * bound DOM nodes surgically without recreating row elements.
 */
class AegisWorkstreamItemContract(
    val key: String,
    val item: Signal<AgentWorkstream>,
) : BlokContract() {
    val title: ReadoutHandle<String> = readout(
        id = "ws.title",
        value = item.map("ws.$key.title") { it.title },
        required = false,
        description = "Workstream title",
    )

    val status: ReadoutHandle<String> = readout(
        id = "ws.status",
        value = item.map("ws.$key.status") { it.status.name },
        required = false,
        description = "Workstream lifecycle status",
    )

    val priority: ReadoutHandle<String> = readout(
        id = "ws.priority",
        value = item.map("ws.$key.priority") { it.priority.name },
        required = false,
        description = "Workstream priority tier",
    )

    val meta: ReadoutHandle<String> = readout(
        id = "ws.meta",
        value = item.map("ws.$key.meta") {
            "${it.status.name} • ${it.ownerAgent} • ${it.moduleName} • ${it.tokenCost / 1000}k"
        },
        required = false,
        description = "Workstream owner, module, status, and token cost",
    )

    val desktopMeta: ReadoutHandle<String> = readout(
        id = "ws.desktop-meta",
        value = item.map("ws.$key.desktopMeta") {
            "${it.ownerAgent} • ${it.moduleName} • ${it.tokenCost} tokens"
        },
        required = false,
        description = "Workstream owner, module, and exact token allocation",
    )

    val detailsSummary: ReadoutHandle<String> = readout(
        id = "ws.details",
        value = item.map("ws.$key.details") {
            "ID: ${it.id} | Agent: ${it.ownerAgent} | Module: ${it.moduleName} | Cost: ${it.tokenCost} tokens | Consumes Budget: ${it.consumesBudget}"
        },
        required = false,
        description = "Expanded workstream specification details",
    )

    val dispatch: ActionHandle<AegisIntent> = action<AegisIntent>(
        id = "ws.dispatch",
        required = false,
        description = "Dispatch coding agent for workstream $key",
    ) { AegisIntent.DispatchWorkstream(key) }

    val verify: ActionHandle<AegisIntent> = action<AegisIntent>(
        id = "ws.verify",
        required = false,
        description = "Complete verification for workstream $key",
    ) { AegisIntent.CompleteVerification(key) }

    val stage: ActionHandle<AegisIntent> = action<AegisIntent>(
        id = "ws.stage",
        required = false,
        description = "Stage workstream $key for release",
    ) { AegisIntent.StageForRelease(key) }

    val deallocate: ActionHandle<AegisIntent> = action<AegisIntent>(
        id = "ws.deallocate",
        required = false,
        description = "Deallocate workstream $key and release token budget",
    ) { AegisIntent.DeallocateWorkstream(key) }

    val advance: ActionHandle<AegisIntent> = action<AegisIntent>(
        id = "ws.advance",
        additionalEnabled = item.map("ws.$key.canAdvance") { it.status != WorkstreamStatus.InRelease },
        required = false,
        description = "Advance workstream $key lifecycle stage",
    ) {
        when (item.currentUntracked().status) {
            WorkstreamStatus.Queued,
            WorkstreamStatus.RolledBack -> AegisIntent.DispatchWorkstream(key)
            WorkstreamStatus.Synthesizing -> AegisIntent.CompleteVerification(key)
            WorkstreamStatus.Verified,
            WorkstreamStatus.InRelease -> AegisIntent.StageForRelease(key)
        }
    }
}

/**
 * Handle-First UI contract for **Aegis Mission Control**.
 *
 * Exposes every interactive control and reactive readout as a typed [dev.blok.contract.ContractHandle]
 * backed by [AegisStore] cells and derived [dev.blok.chronicle.Computed] signals.
 * All three live-swappable projections (`Desktop`, `Mobile`, and `Markup`) bind against this
 * exact contract and are verified under strict bijection by
 * [dev.blok.spec.SemanticAuditor.auditAllProjections].
 */
class AegisContract(val store: AegisStore) : BlokContract() {
    private val chronicle = store.chronicle

    // --- Shared cross-projection controls (required across Desktop, Mobile, and Markup) ---

    val toggleTheme: ActionHandle<AegisIntent> = action<AegisIntent>(
        id = "aegis.toggle-theme",
        autoGuard = false,
        showGuardHint = false,
        required = true,
        description = "Toggle Dark/Light OKLCH theme mode",
    ) { AegisIntent.ToggleTheme }

    val navRoute: ChoiceHandle<AegisRoute, AegisIntent> = choice<AegisRoute, AegisIntent>(
        id = "aegis.nav-route",
        selected = store.router.route,
        options = AegisRoute.entries.map { route ->
            ChoiceHandleOption(
                value = route,
                label = route.label,
                key = route.name.lowercase(),
            )
        },
        required = true,
        description = "Mission Control active route",
    ) { route -> AegisIntent.NavigateTo(route) }

    val searchQuery: TextFieldHandle<AegisIntent> = textField<AegisIntent>(
        id = "aegis.search-query",
        value = store.searchQuery,
        required = true,
        description = "Filter workstreams by title, module, or agent",
    ) { query -> AegisIntent.SetSearchQuery(query) }

    val rollbackThreshold: RangeFieldHandle<AegisIntent> = rangeField<AegisIntent>(
        id = "aegis.rollback-threshold",
        value = store.clusterPolicy.autoRollbackThresholdPct,
        min = 50,
        max = 100,
        step = 5,
        required = true,
        description = "Auto-rollback token saturation threshold (%)",
    ) { pct -> AegisIntent.ClusterPolicy(ClusterPolicyIntent.SetAutoRollbackThreshold(pct)) }

    val runAsyncScan: ActionHandle<AegisIntent> = action<AegisIntent>(
        id = "aegis.run-async-scan",
        pending = chronicle.computed("contract.scanPending") {
            store.activeScanId.value != null
        },
        required = true,
        description = "Run deterministic post-commit async security scan",
    ) { AegisIntent.StartAsyncSecurityScan }

    val approveRelease: ActionHandle<AegisIntent> = action<AegisIntent>(
        id = "aegis.approve-release",
        required = true,
        description = "Approve release promotion to Canary",
    ) { AegisIntent.PromoteEnvironment(ReleaseEnvironment.Canary) }

    val resetIncident: ActionHandle<AegisIntent> = action<AegisIntent>(
        id = "aegis.reset-incident",
        required = true,
        description = "Emergency rollback to Staging environment",
    ) { AegisIntent.EmergencyRollback }

    // --- Desktop-only optional controls (required = false so Mobile/Markup remain lean) ---

    val openSpawnModal: ActionHandle<AegisIntent> = action<AegisIntent>(
        id = "aegis.open-spawn-modal",
        autoGuard = false,
        showGuardHint = false,
        required = false,
        description = "Open Spawn Workstream modal dialog",
    ) { AegisIntent.OpenSpawnModal }

    val capBudget60k: ActionHandle<AegisIntent> = action<AegisIntent>(
        id = "aegis.cap-60k",
        required = false,
        description = "Set cluster token ceiling to 60k",
    ) { AegisIntent.SetTokenBudgetCap(60_000) }

    val capBudget100k: ActionHandle<AegisIntent> = action<AegisIntent>(
        id = "aegis.cap-100k",
        required = false,
        description = "Set cluster token ceiling to 100k",
    ) { AegisIntent.SetTokenBudgetCap(100_000) }

    val capBudget140k: ActionHandle<AegisIntent> = action<AegisIntent>(
        id = "aegis.cap-140k",
        required = false,
        description = "Set cluster token ceiling to 140k",
    ) { AegisIntent.SetTokenBudgetCap(140_000) }

    val toggleGateSecurity: ActionHandle<AegisIntent> = action<AegisIntent>(
        id = "aegis.gate-security",
        required = false,
        description = "Toggle Security Static Analysis safety gate",
    ) { AegisIntent.ToggleSafetyGate(SafetyGate.SecurityAudit) }

    val toggleGateFuzzer: ActionHandle<AegisIntent> = action<AegisIntent>(
        id = "aegis.gate-fuzzer",
        required = false,
        description = "Toggle Formal Spec Fuzzer safety gate",
    ) { AegisIntent.ToggleSafetyGate(SafetyGate.SpecFuzzer) }

    val toggleGateSlo: ActionHandle<AegisIntent> = action<AegisIntent>(
        id = "aegis.gate-slo",
        required = false,
        description = "Toggle Canary Latency SLO safety gate",
    ) { AegisIntent.ToggleSafetyGate(SafetyGate.CanarySlo) }

    val promoteProduction: ActionHandle<AegisIntent> = action<AegisIntent>(
        id = "aegis.promote-production",
        required = false,
        description = "Promote release to Production environment",
    ) { AegisIntent.PromoteEnvironment(ReleaseEnvironment.Production) }

    val statusFilter: ChoiceHandle<StatusFilter, AegisIntent> = choice<StatusFilter, AegisIntent>(
        id = "aegis.status-filter",
        selected = store.statusFilter,
        options = listOf(
            ChoiceHandleOption(StatusFilter.All, "All"),
            ChoiceHandleOption(StatusFilter.Active, "Synthesizing"),
            ChoiceHandleOption(StatusFilter.ReleaseReady, "Verified & Release"),
            ChoiceHandleOption(StatusFilter.Queued, "Queued"),
        ),
        required = false,
        description = "Filter workstreams by lifecycle status",
    ) { AegisIntent.SetStatusFilter(it) }

    val sortOrder: ChoiceHandle<WorkstreamSort, AegisIntent> = choice<WorkstreamSort, AegisIntent>(
        id = "aegis.sort-order",
        selected = store.sortOrder,
        options = listOf(
            ChoiceHandleOption(WorkstreamSort.PriorityOrder, "By Priority"),
            ChoiceHandleOption(WorkstreamSort.TokenCostDesc, "By Token Cost"),
            ChoiceHandleOption(WorkstreamSort.LifecycleStage, "By Stage"),
        ),
        required = false,
        description = "Sort workstreams in the matrix",
    ) { AegisIntent.SetSortOrder(it) }

    val spawnDialog: OverlayHandle<AegisIntent> = overlay<AegisIntent>(
        id = "aegis.spawn-dialog",
        isOpen = store.createDialogOpen,
        onOpen = { AegisIntent.OpenSpawnModal },
        modal = true,
        required = false,
        description = "Spawn New Agent Workstream modal dialog",
    ) { AegisIntent.CloseSpawnModal }

    val draftTitle: TextFieldHandle<AegisIntent> = textField<AegisIntent>(
        id = "aegis.draft-title",
        value = store.draftTitle,
        required = false,
        description = "New workstream title draft",
    ) { AegisIntent.UpdateDraftTitle(it) }

    val draftModule: TextFieldHandle<AegisIntent> = textField<AegisIntent>(
        id = "aegis.draft-module",
        value = store.draftModule,
        required = false,
        description = "New workstream target Gradle module draft",
    ) { AegisIntent.UpdateDraftModule(it) }

    val draftTokens: RangeFieldHandle<AegisIntent> = rangeField<AegisIntent>(
        id = "aegis.draft-tokens",
        value = store.draftTokens,
        min = 8_000,
        max = 40_000,
        step = 2_000,
        required = false,
        description = "New workstream token allocation budget",
    ) { AegisIntent.UpdateDraftTokens(it) }

    val draftPriority: ChoiceHandle<Priority, AegisIntent> = choice<Priority, AegisIntent>(
        id = "aegis.draft-priority",
        selected = store.draftPriority,
        options = listOf(
            ChoiceHandleOption(Priority.Critical, "Critical"),
            ChoiceHandleOption(Priority.High, "High"),
            ChoiceHandleOption(Priority.Standard, "Standard"),
        ),
        required = false,
        description = "New workstream priority tier",
    ) { AegisIntent.UpdateDraftPriority(it) }

    val submitWorkstream: ActionHandle<AegisIntent> = action<AegisIntent>(
        id = "aegis.submit-workstream",
        required = false,
        description = "Create queued workstream from draft fields",
    ) { AegisIntent.SubmitNewWorkstream }

    // --- Telemetry readout handles ---

    val statusReadout: ReadoutHandle<String> = readout(
        id = "aegis.status-readout",
        value = chronicle.computed("contract.statusReadout") {
            "ENV: ${store.environment.value.name} • Gates ${store.passedGatesCount.value}/3 • View: ${store.router.route.value.label}"
        },
        required = true,
        description = "Cluster release environment, gate quorum, and active route",
    )

    val activeWorkstreamsReadout: ReadoutHandle<String> = readout(
        id = "aegis.active-workstreams-readout",
        value = chronicle.computed("contract.activeWorkstreamsReadout") {
            "${store.visibleWorkstreams.value.size} visible • ${store.activeSynthesizingCount.value}/3 synthesizing • ${store.inReleaseCount.value} in release"
        },
        required = true,
        description = "Active and visible agent workstreams summary",
    )

    val budgetReadout: ReadoutHandle<String> = readout(
        id = "aegis.budget-readout",
        value = chronicle.computed("contract.budgetReadout") {
            val used = store.allocatedTokens.value
            val cap = store.maxTokenBudget.value
            val pct = (used * 100) / cap.coerceAtLeast(1)
            "${used / 1000}k / ${cap / 1000}k tokens ($pct%)"
        },
        required = true,
        description = "Cluster token budget allocation and utilization percentage",
    )

    val scanStatusReadout: ReadoutHandle<String> = readout(
        id = "aegis.scan-status-readout",
        value = store.lastScanStatus,
        required = true,
        description = "Latest async security audit scan status",
    )

    // --- Route visibility signals & readouts ---

    val showQuorumSignal: Signal<Boolean> = chronicle.computed("contract.showQuorum") {
        val route = store.router.route.value
        route == AegisRoute.Overview || route == AegisRoute.Quorum
    }

    val showWorkstreamsSignal: Signal<Boolean> = chronicle.computed("contract.showWorkstreams") {
        val route = store.router.route.value
        route == AegisRoute.Overview || route == AegisRoute.Workstreams
    }

    val showQuorumReadout: ReadoutHandle<Boolean> = readout(
        id = "aegis.show-quorum",
        value = showQuorumSignal,
        required = false,
        description = "Whether the Quorum panel is visible for the active route",
    )

    val showWorkstreamsReadout: ReadoutHandle<Boolean> = readout(
        id = "aegis.show-workstreams",
        value = showWorkstreamsSignal,
        required = false,
        description = "Whether the Workstreams panel is visible for the active route",
    )

    // --- Keyed workstreams list ---

    val workstreamsList: ListHandle<AgentWorkstream, AegisWorkstreamItemContract> = list(
        id = "aegis.workstreams-list",
        items = store.visibleWorkstreams,
        keyOf = { it.id },
        required = false,
        description = "Filtered and sorted agent workstreams",
    ) { key, item -> AegisWorkstreamItemContract(key, item) }
}
