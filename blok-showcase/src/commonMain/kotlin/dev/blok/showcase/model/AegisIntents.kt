package dev.blok.showcase.model

import kotlinx.serialization.Serializable

/**
 * Child intents owned by the embedded Cluster Policy Sub-Blok and lifted into
 * [AegisIntent.ClusterPolicy] via `mountSubBlok`.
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
 * Exhaustive catalog of every state mutation Aegis Mission Control accepts.
 *
 * In Blok, every legal state mutation is modeled as an explicit, serializable
 * intent variant rather than ad-hoc callbacks or local component state. Every UI
 * control dispatches one of these values, enabling exhaustive compiler checking,
 * causal provenance logs, speculative MVCC dry-runs, and MCP/WebSocket control.
 */
@Serializable
sealed interface AegisIntent {
    // --- Theme, navigation & cluster economics ---

    @Serializable
    data object ToggleTheme : AegisIntent

    @Serializable
    data class NavigateTo(val route: AegisRoute) : AegisIntent

    @Serializable
    data class SetTokenBudgetCap(val cap: Int) : AegisIntent

    // --- Release safety gates & environment lifecycle ---

    @Serializable
    data class ToggleSafetyGate(val gate: SafetyGate) : AegisIntent

    @Serializable
    data class PromoteEnvironment(val target: ReleaseEnvironment) : AegisIntent

    @Serializable
    data object EmergencyRollback : AegisIntent

    // --- Deterministic post-commit async security audit pipeline ---

    @Serializable
    data object StartAsyncSecurityScan : AegisIntent

    @Serializable
    data class CompleteAsyncSecurityScan(val scanId: Int, val passed: Boolean) : AegisIntent

    // --- Lifted fractal Sub-Blok intents ---

    @Serializable
    data class ClusterPolicy(val action: ClusterPolicyIntent) : AegisIntent

    // --- Individual agent workstream lifecycle transitions ---

    @Serializable
    data class DispatchWorkstream(val taskId: String) : AegisIntent

    @Serializable
    data class CompleteVerification(val taskId: String) : AegisIntent

    @Serializable
    data class StageForRelease(val taskId: String) : AegisIntent

    @Serializable
    data class DeallocateWorkstream(val taskId: String) : AegisIntent

    // --- Search, filter, and sort controls (trigger atomic Element.moveBefore() reordering) ---

    @Serializable
    data class SetSearchQuery(val query: String) : AegisIntent

    @Serializable
    data class SetStatusFilter(val filter: StatusFilter) : AegisIntent

    @Serializable
    data class SetSortOrder(val order: WorkstreamSort) : AegisIntent

    // --- Native <dialog> modal draft state & submission ---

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
