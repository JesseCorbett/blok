package dev.blok.showcase.state

import dev.blok.chronicle.Chronicle
import dev.blok.routing.BlokRouter
import dev.blok.showcase.model.AegisRoute
import dev.blok.showcase.model.AegisRouteCodec
import dev.blok.showcase.model.AgentWorkstream
import dev.blok.showcase.model.Priority
import dev.blok.showcase.model.ReleaseEnvironment
import dev.blok.showcase.model.StatusFilter
import dev.blok.showcase.model.TokenChartBar
import dev.blok.showcase.model.TokenChartProps
import dev.blok.showcase.model.WorkstreamSort
import dev.blok.showcase.model.WorkstreamStatus
import dev.blok.showcase.subblok.ClusterPolicyStore
import dev.blok.spec.BlokStore
import dev.blok.style.ThemeMode

/**
 * Reactive MVCC state store for Aegis Mission Control using [BlokStore] property delegation.
 *
 * Notice there is zero component-local state (`useState`) anywhere in the UI:
 * every piece of state is a named, serializable [dev.blok.chronicle.Cell] owned by [Chronicle].
 * Splitting state into fine-grained cells lets Blok:
 * 1. Surgically patch only the exact DOM bindings reading a changed cell.
 * 2. Track exact dependencies for [dev.blok.chronicle.SimulatedGuard] dry-runs.
 * 3. Stamp every cell with the exact Intent & RevisionId that last mutated it.
 */
class AegisStore(chronicle: Chronicle) : BlokStore(chronicle, namespace = "aegis") {
    // --- Chronicle-native multi-route state ---
    val router = BlokRouter(chronicle, AegisRoute.Overview, AegisRouteCodec)

    // --- Fractal Sub-Blok store ---
    val clusterPolicy = ClusterPolicyStore(chronicle, namespace = "policy")

    // --- Core cluster & release cells ---
    val themeMode by serializedCell(ThemeMode.Dark, "Theme Mode")
    val maxTokenBudget by serializedCell(100_000, "Cluster Token Budget Cap")
    val environment by serializedCell(ReleaseEnvironment.Staging, "Release Environment")

    // --- Release safety quorum gates & async audit scan state ---
    val securityAuditPassed by serializedCell(true, "Security Static Analysis Gate")
    val specFuzzerPassed by serializedCell(false, "Formal Spec Fuzzer Gate")
    val canarySloHealthy by serializedCell(false, "Canary Latency SLO Gate")
    val nextScanSeq by serializedCell(1, "Next Security Scan Sequence")
    val activeScanId by serializedCell<Int?>(null, "Active Security Scan ID")
    val lastScanStatus by serializedCell("Idle — ready for async pipeline audit", "Last Security Scan Status")

    // --- Agent fleet collection ---
    val tasks by serializedCell(initialWorkstreams(), "Agent Workstreams")
    val nextTaskSeq by serializedCell(7, "Next Workstream Sequence")

    // --- Search, filter, and sort state ---
    val searchQuery by serializedCell("", "Workstream Search Query")
    val statusFilter by serializedCell(StatusFilter.All, "Workstream Status Filter")
    val sortOrder by serializedCell(WorkstreamSort.PriorityOrder, "Workstream Sort Order")

    // --- "Spawn New Workstream" modal draft cells ---
    val createDialogOpen by serializedCell(false, "Spawn Workstream Modal Open")
    val draftTitle by serializedCell("", "Draft Workstream Title")
    val draftModule by serializedCell(":blok-core", "Draft Target Module")
    val draftTokens by serializedCell(16_000, "Draft Token Allocation")
    val draftPriority by serializedCell(Priority.High, "Draft Priority")

    // --- Memoized derived signals (Computed<T>) ---
    // Each Computed dynamically records which cells it reads and only re-evaluates
    // when one of those upstream cells actually changes.

    val activeSynthesizingCount by computed("Active Synthesizing Agents") {
        tasks.value.count { it.status == WorkstreamStatus.Synthesizing }
    }

    val allocatedTokens by computed("Allocated Cluster Tokens") {
        tasks.value.filter { it.consumesBudget }.sumOf { it.tokenCost }
    }

    val remainingTokens by computed("Remaining Cluster Tokens") {
        maxTokenBudget.value - allocatedTokens.value
    }

    val inReleaseCount by computed("Workstreams Staged in Release") {
        tasks.value.count { it.status == WorkstreamStatus.InRelease }
    }

    val passedGatesCount by computed("Passed Safety Gates") {
        listOf(securityAuditPassed.value, specFuzzerPassed.value, canarySloHealthy.value).count { it }
    }

    /**
     * Reactive props payload powering the `token-allocation-chart` [dev.blok.topology.SemanticIslandNode].
     */
    val tokenChartProps by computed("Token Allocation Chart Props") {
        TokenChartProps(
            maxBudget = maxTokenBudget.value,
            allocatedTokens = allocatedTokens.value,
            selectedQuery = searchQuery.value,
            bars = tasks.value.map { task ->
                TokenChartBar(
                    id = task.id,
                    title = task.title,
                    moduleName = task.moduleName,
                    tokenCost = task.tokenCost,
                    status = task.status,
                    consumesBudget = task.consumesBudget,
                )
            },
        )
    }

    /**
     * Drives the keyed Subgrid card list. Changing [sortOrder] or [statusFilter]
     * emits a new ordered list, and the browser reconciles card positions atomically
     * with `Element.moveBefore()`.
     */
    val visibleWorkstreams by computed("Filtered & Sorted Workstreams") {
        val q = searchQuery.value.trim().lowercase()
        val filter = statusFilter.value
        val sort = sortOrder.value
        val filtered = tasks.value.filter { task ->
            val matchesQuery = q.isEmpty() ||
                task.title.lowercase().contains(q) ||
                task.moduleName.lowercase().contains(q) ||
                task.ownerAgent.lowercase().contains(q)
            val matchesFilter = when (filter) {
                StatusFilter.All -> true
                StatusFilter.Active -> task.status == WorkstreamStatus.Synthesizing
                StatusFilter.ReleaseReady -> task.status == WorkstreamStatus.Verified || task.status == WorkstreamStatus.InRelease
                StatusFilter.Queued -> task.status == WorkstreamStatus.Queued || task.status == WorkstreamStatus.RolledBack
            }
            matchesQuery && matchesFilter
        }
        when (sort) {
            WorkstreamSort.PriorityOrder -> filtered.sortedWith(compareBy<AgentWorkstream> { it.priority.rank }.thenBy { it.id })
            WorkstreamSort.TokenCostDesc -> filtered.sortedWith(compareByDescending<AgentWorkstream> { it.tokenCost }.thenBy { it.id })
            WorkstreamSort.LifecycleStage -> filtered.sortedWith(compareBy<AgentWorkstream> { it.status.ordinal }.thenBy { it.priority.rank })
        }
    }

    val draftTitleError by computed("Draft Title Validation") {
        val trimmed = draftTitle.value.trim()
        if (trimmed.isNotEmpty() && trimmed.length < 4) {
            "Workstream title must be at least 4 characters."
        } else {
            null
        }
    }

    /**
     * Live pre-flight status displayed inside the Spawn Workstream dialog before submission.
     */
    val draftPreflightSummary by computed("Live Speculative Pre-Flight") {
        val title = draftTitle.value.trim()
        val cost = draftTokens.value
        val rem = remainingTokens.value
        when {
            title.length < 4 -> "Enter a workstream title (>= 4 chars) to enable submission."
            cost > rem -> "Note: Queued spawn fits now, but dispatching later will require ${cost - rem} additional tokens above remaining budget ($rem)."
            else -> "Pre-flight PASS: Queues '$title' ($cost tokens) cleanly within remaining cluster headroom ($rem tokens)."
        }
    }

    companion object {
        /** Initial seed fleet demonstrating all lifecycle stages and 78k/100k token utilization. */
        fun initialWorkstreams(): List<AgentWorkstream> = listOf(
            AgentWorkstream(
                id = "ws-mvcc",
                title = "MVCC Snapshot Scheduler",
                moduleName = ":blok-core",
                ownerAgent = "Agent-Orion",
                priority = Priority.Critical,
                tokenCost = 24_000,
                status = WorkstreamStatus.InRelease,
            ),
            AgentWorkstream(
                id = "ws-oklch",
                title = "OKLCH Contrast Solver",
                moduleName = ":blok-style",
                ownerAgent = "Agent-Lyra",
                priority = Priority.High,
                tokenCost = 18_000,
                status = WorkstreamStatus.Synthesizing,
            ),
            AgentWorkstream(
                id = "ws-subgrid",
                title = "Subgrid Card Reconciler",
                moduleName = ":blok-runtime",
                ownerAgent = "Agent-Vega",
                priority = Priority.High,
                tokenCost = 22_000,
                status = WorkstreamStatus.Synthesizing,
            ),
            AgentWorkstream(
                id = "ws-bridge",
                title = "Ktor Agent WebSocket Hub",
                moduleName = ":blok-bridge",
                ownerAgent = "Agent-Nova",
                priority = Priority.Critical,
                tokenCost = 14_000,
                status = WorkstreamStatus.Verified,
            ),
            AgentWorkstream(
                id = "ws-fuzzer",
                title = "Chaos Trace Delta Shrinker",
                moduleName = ":blok-core",
                ownerAgent = "Agent-Cygnus",
                priority = Priority.Standard,
                tokenCost = 16_000,
                status = WorkstreamStatus.Queued,
            ),
            AgentWorkstream(
                id = "ws-dialog",
                title = "Native Dialog Focus Router",
                moduleName = ":blok-runtime",
                ownerAgent = "Agent-Altair",
                priority = Priority.Standard,
                tokenCost = 28_000,
                status = WorkstreamStatus.Queued,
            ),
        )
    }
}
