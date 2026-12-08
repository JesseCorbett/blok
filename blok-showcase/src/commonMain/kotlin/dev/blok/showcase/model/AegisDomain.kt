package dev.blok.showcase.model

import kotlinx.serialization.Serializable

/**
 * Core domain types for Aegis Mission Control.
 *
 * These pure, serializable data types contain no UI or storage dependencies—they model
 * the problem domain shared across MVCC state cells, domain invariants, tests, and all
 * UI projections.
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
 * Single workstream bar entry inside [TokenChartProps].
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

/**
 * Props payload driving the contract-verified `token-allocation-chart` [dev.blok.topology.SemanticIslandNode].
 */
@Serializable
data class TokenChartProps(
    val maxBudget: Int,
    val allocatedTokens: Int,
    val selectedQuery: String,
    val bars: List<TokenChartBar>,
)
