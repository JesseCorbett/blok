package dev.blok.showcase

import dev.blok.routing.RouteCodec
import kotlinx.serialization.Serializable

/**
 * Domain types, Routes, Intents, and Effects for Aegis Mission Control.
 *
 * In Blok, every legal state mutation is modeled as an explicit, serializable
 * [AegisIntent] variant rather than ad-hoc callbacks or local component state.
 * This enables exhaustive compiler checking, causal provenance logs, speculative
 * MVCC dry-runs, and programmatic control over HTTP/WebSocket.
 */

@Serializable
enum class ReleaseEnvironment {
    Staging,
    Canary,
    Production,
}

@Serializable
enum class WorkstreamStatus {
    Queued,
    Synthesizing,
    Verified,
    InRelease,
    RolledBack,
}

@Serializable
enum class Priority(val rank: Int) {
    Critical(1),
    High(2),
    Standard(3),
}

@Serializable
enum class SafetyGate {
    SecurityAudit,
    SpecFuzzer,
    CanarySlo,
}

@Serializable
enum class StatusFilter {
    All,
    Active,
    ReleaseReady,
    Queued,
}

@Serializable
enum class WorkstreamSort {
    PriorityOrder,
    TokenCostDesc,
    LifecycleStage,
}

/**
 * Typed Chronicle-native routes for Aegis Mission Control.
 */
@Serializable
enum class AegisRoute(val label: String, val path: String) {
    Overview("Overview", "/overview"),
    Workstreams("Workstreams", "/workstreams"),
    Quorum("Quorum", "/quorum"),
}

/**
 * Bidirectional URL codec mapping [AegisRoute] values to `/overview` (and `/`),
 * `/workstreams`, and `/quorum`.
 */
object AegisRouteCodec : RouteCodec<AegisRoute> {
    override fun encodePath(route: AegisRoute): String = route.path

    override fun decodePath(path: String): AegisRoute {
        val normalized = path.trim().lowercase().trimEnd('/')
        return when (normalized) {
            "/workstreams" -> AegisRoute.Workstreams
            "/quorum" -> AegisRoute.Quorum
            "", "/", "/overview", "/wasm" -> AegisRoute.Overview
            else -> AegisRoute.Overview
        }
    }
}

/**
 * A single unit of engineering work owned by a coding agent.
 * Only workstreams in active or release-bound states consume cluster token budget.
 */
@Serializable
data class AgentWorkstream(
    val id: String,
    val title: String,
    val moduleName: String,
    val ownerAgent: String,
    val priority: Priority,
    val tokenCost: Int,
    val status: WorkstreamStatus,
) {
    val consumesBudget: Boolean
        get() = status == WorkstreamStatus.Synthesizing ||
            status == WorkstreamStatus.Verified ||
            status == WorkstreamStatus.InRelease
}

/**
 * Props payload driving the contract-verified `token-allocation-chart` [SemanticIsland].
 */
@Serializable
data class TokenChartBar(
    val id: String,
    val title: String,
    val moduleName: String,
    val tokenCost: Int,
    val status: WorkstreamStatus,
    val consumesBudget: Boolean,
)

@Serializable
data class TokenChartProps(
    val maxBudget: Int,
    val allocatedTokens: Int,
    val selectedQuery: String,
    val bars: List<TokenChartBar>,
)

/**
 * Child intents owned by the embedded [ClusterPolicySubBlok] and lifted into [AegisIntent.ClusterPolicy].
 */
@Serializable
sealed interface ClusterPolicyIntent {
    @Serializable
    data object ToggleStrictCanary : ClusterPolicyIntent

    @Serializable
    data class SetMaxParallelVerify(val limit: Int) : ClusterPolicyIntent

    @Serializable
    data class SetAutoRollbackThreshold(val pct: Int) : ClusterPolicyIntent
}

/**
 * Exhaustive catalog of every mutation Aegis Mission Control accepts.
 * Every [actionTrigger] and form control in the UI dispatches one of these values.
 */
@Serializable
sealed interface AegisIntent {
    // Theme, navigation & cluster economics
    @Serializable
    data object ToggleTheme : AegisIntent

    @Serializable
    data class NavigateTo(val route: AegisRoute) : AegisIntent

    @Serializable
    data class SetTokenBudgetCap(val cap: Int) : AegisIntent

    // Release safety gates & environment lifecycle
    @Serializable
    data class ToggleSafetyGate(val gate: SafetyGate) : AegisIntent

    @Serializable
    data class PromoteEnvironment(val target: ReleaseEnvironment) : AegisIntent

    @Serializable
    data object EmergencyRollback : AegisIntent

    // Deterministic post-commit async security audit pipeline
    @Serializable
    data object StartAsyncSecurityScan : AegisIntent

    @Serializable
    data class CompleteAsyncSecurityScan(val scanId: Int, val passed: Boolean) : AegisIntent

    // Lifted fractal Sub-Blok intents
    @Serializable
    data class ClusterPolicy(val action: ClusterPolicyIntent) : AegisIntent

    // Individual agent workstream lifecycle transitions
    @Serializable
    data class DispatchWorkstream(val taskId: String) : AegisIntent

    @Serializable
    data class CompleteVerification(val taskId: String) : AegisIntent

    @Serializable
    data class StageForRelease(val taskId: String) : AegisIntent

    @Serializable
    data class DeallocateWorkstream(val taskId: String) : AegisIntent

    // Search, filter, and sort controls (trigger atomic Element.moveBefore() reordering)
    @Serializable
    data class SetSearchQuery(val query: String) : AegisIntent

    @Serializable
    data class SetStatusFilter(val filter: StatusFilter) : AegisIntent

    @Serializable
    data class SetSortOrder(val order: WorkstreamSort) : AegisIntent

    // Native <dialog> modal draft state & submission
    @Serializable
    data object OpenSpawnModal : AegisIntent

    @Serializable
    data object CloseSpawnModal : AegisIntent

    @Serializable
    data class UpdateDraftTitle(val value: String) : AegisIntent

    @Serializable
    data class UpdateDraftModule(val value: String) : AegisIntent

    @Serializable
    data class UpdateDraftTokens(val value: Int) : AegisIntent

    @Serializable
    data class UpdateDraftPriority(val priority: Priority) : AegisIntent

    @Serializable
    data object SubmitNewWorkstream : AegisIntent
}

/**
 * Explicit side effects emitted by pure transitions (never hidden inside UI render code).
 */
@Serializable
sealed interface AegisEffect {
    @Serializable
    data class AuditTelemetryEvent(val summary: String) : AegisEffect

    @Serializable
    data class RunSecurityAuditScan(val scanId: Int) : AegisEffect
}
