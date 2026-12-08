package dev.blok.showcase.contract

import dev.blok.chronicle.Signal
import dev.blok.chronicle.constSignal
import dev.blok.contract.ActionHandle
import dev.blok.contract.BlokContract
import dev.blok.contract.ChoiceHandle
import dev.blok.contract.ChoiceHandleOption
import dev.blok.contract.ListHandle
import dev.blok.contract.RangeFieldHandle
import dev.blok.contract.ReadoutHandle
import dev.blok.contract.TextFieldHandle
import dev.blok.showcase.model.AegisIntent
import dev.blok.showcase.model.AegisRoute
import dev.blok.showcase.model.AgentWorkstream
import dev.blok.showcase.model.ClusterPolicyIntent
import dev.blok.showcase.model.ReleaseEnvironment
import dev.blok.showcase.model.WorkstreamStatus
import dev.blok.showcase.state.AegisStore

/**
 * Per-item [BlokContract] for a single [AgentWorkstream] row in keyed projections.
 */
class AegisWorkstreamItemContract(
    item: AgentWorkstream,
) : BlokContract() {
    val title: ReadoutHandle<String> = readout(
        id = "ws.title",
        value = constSignal(item.title),
        required = false,
        description = "Workstream title",
    )

    val meta: ReadoutHandle<String> = readout(
        id = "ws.meta",
        value = constSignal("${item.status.name} • ${item.ownerAgent} • ${item.moduleName} • ${item.tokenCost / 1000}k"),
        required = false,
        description = "Workstream owner, module, status, and token cost",
    )

    val advance: ActionHandle<AegisIntent> = action<AegisIntent>(
        id = "ws.advance",
        enabled = constSignal(item.status != WorkstreamStatus.InRelease),
        required = false,
        description = "Advance workstream ${item.title} lifecycle stage",
    ) {
        when (item.status) {
            WorkstreamStatus.Queued,
            WorkstreamStatus.RolledBack -> AegisIntent.DispatchWorkstream(item.id)
            WorkstreamStatus.Synthesizing -> AegisIntent.CompleteVerification(item.id)
            WorkstreamStatus.Verified,
            WorkstreamStatus.InRelease -> AegisIntent.StageForRelease(item.id)
        }
    }
}

/**
 * Handle-First UI contract for **Aegis Mission Control**.
 *
 * Exposes every interactive control and reactive readout as a typed [dev.blok.contract.ContractHandle]
 * backed by [AegisStore] cells and derived [dev.blok.chronicle.Computed] signals.
 * All three live-swappable projections (`Desktop`, `Mobile`, and `Markup`) bind against this
 * exact contract and are verified by [dev.blok.spec.SemanticAuditor.auditAllProjections].
 */
class AegisContract(val store: AegisStore) : BlokContract() {
    private val chronicle = store.chronicle

    // --- Navigation & filtering handles ---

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

    // --- Policy, async scan & release action handles ---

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
        enabled = chronicle.computed("contract.canApproveCanary") {
            store.securityAuditPassed.value &&
                store.inReleaseCount.value >= 1 &&
                (!store.clusterPolicy.strictCanaryMode.value || store.specFuzzerPassed.value) &&
                store.environment.value != ReleaseEnvironment.Canary
        },
        required = true,
        description = "Approve release promotion to Canary",
    ) { AegisIntent.PromoteEnvironment(ReleaseEnvironment.Canary) }

    val resetIncident: ActionHandle<AegisIntent> = action<AegisIntent>(
        id = "aegis.reset-incident",
        required = true,
        description = "Emergency rollback to Staging environment",
    ) { AegisIntent.EmergencyRollback }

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
    ) { item -> AegisWorkstreamItemContract(item) }
}
