package dev.blok.showcase

import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.InvariantVerdict
import dev.blok.chronicle.WriteScope
import dev.blok.spec.IntentDescriptor
import dev.blok.spec.JsonIntentCodec
import dev.blok.style.ThemeMode

/**
 * Business logic for Aegis Mission Control:
 * - JSON codec & symbolic intent catalog (for coding agents + ChaosExplorer fuzzing)
 * - Formal [DomainInvariant]s (which enforce MVCC atomicity AND drive UI button state via SimulatedGuard)
 * - Pure exhaustive state transition reducer
 */

/** Encodes/decodes [AegisIntent] to JSON for the HTTP/WS Agent Control Plane and revision logs. */
internal val aegisIntentCodec = JsonIntentCodec(
    serializer = AegisIntent.serializer(),
    nameOf = { intent ->
        when (intent) {
            AegisIntent.ToggleTheme -> "ToggleTheme"
            is AegisIntent.SetTokenBudgetCap -> "SetTokenBudgetCap"
            is AegisIntent.ToggleSafetyGate -> "ToggleSafetyGate"
            is AegisIntent.DispatchWorkstream -> "DispatchWorkstream"
            is AegisIntent.CompleteVerification -> "CompleteVerification"
            is AegisIntent.StageForRelease -> "StageForRelease"
            is AegisIntent.DeallocateWorkstream -> "DeallocateWorkstream"
            is AegisIntent.PromoteEnvironment -> "PromoteEnvironment"
            AegisIntent.EmergencyRollback -> "EmergencyRollback"
            is AegisIntent.SetSearchQuery -> "SetSearchQuery"
            is AegisIntent.SetStatusFilter -> "SetStatusFilter"
            is AegisIntent.SetSortOrder -> "SetSortOrder"
            AegisIntent.OpenSpawnModal -> "OpenSpawnModal"
            AegisIntent.CloseSpawnModal -> "CloseSpawnModal"
            is AegisIntent.UpdateDraftTitle -> "UpdateDraftTitle"
            is AegisIntent.UpdateDraftModule -> "UpdateDraftModule"
            is AegisIntent.UpdateDraftTokens -> "UpdateDraftTokens"
            is AegisIntent.UpdateDraftPriority -> "UpdateDraftPriority"
            AegisIntent.SubmitNewWorkstream -> "SubmitNewWorkstream"
        }
    },
)

/**
 * Symbolic intent generators published in `/agent/snapshot` and sampled by `ChaosExplorer`
 * to fuzz 100+ MVCC timelines automatically during `./gradlew check`.
 */
internal val aegisIntentDescriptors: List<IntentDescriptor<AegisStore, AegisIntent>> = listOf(
    IntentDescriptor("ToggleTheme", "Switch between contrast-proven Dark and Light OKLCH themes") {
        listOf(AegisIntent.ToggleTheme)
    },
    IntentDescriptor("SetTokenBudgetCap", "Adjust cluster token budget ceiling") {
        listOf(
            AegisIntent.SetTokenBudgetCap(60_000),
            AegisIntent.SetTokenBudgetCap(100_000),
            AegisIntent.SetTokenBudgetCap(140_000),
        )
    },
    IntentDescriptor("ToggleSafetyGate", "Toggle a release safety quorum gate") {
        SafetyGate.entries.map { AegisIntent.ToggleSafetyGate(it) }
    },
    IntentDescriptor("DispatchWorkstream", "Dispatch a queued workstream to an active coding agent") { store ->
        store.tasks.value
            .filter { it.status == WorkstreamStatus.Queued || it.status == WorkstreamStatus.RolledBack }
            .map { AegisIntent.DispatchWorkstream(it.id) }
    },
    IntentDescriptor("CompleteVerification", "Mark a synthesizing workstream as formally verified") { store ->
        store.tasks.value
            .filter { it.status == WorkstreamStatus.Synthesizing }
            .map { AegisIntent.CompleteVerification(it.id) }
    },
    IntentDescriptor("StageForRelease", "Include a verified workstream in the active release train") { store ->
        store.tasks.value
            .filter { it.status == WorkstreamStatus.Verified }
            .map { AegisIntent.StageForRelease(it.id) }
    },
    IntentDescriptor("DeallocateWorkstream", "Deallocate tokens and return a workstream to RolledBack") { store ->
        store.tasks.value
            .filter { it.consumesBudget }
            .map { AegisIntent.DeallocateWorkstream(it.id) }
    },
    IntentDescriptor("PromoteEnvironment", "Promote active release train to Canary or Production") {
        listOf(
            AegisIntent.PromoteEnvironment(ReleaseEnvironment.Canary),
            AegisIntent.PromoteEnvironment(ReleaseEnvironment.Production),
        )
    },
    IntentDescriptor("EmergencyRollback", "Roll release environment back to Staging") {
        listOf(AegisIntent.EmergencyRollback)
    },
    IntentDescriptor("SetSortOrder", "Reorder workstream Subgrid cards via atomic moveBefore()") {
        WorkstreamSort.entries.map { AegisIntent.SetSortOrder(it) }
    },
    IntentDescriptor("SetStatusFilter", "Filter visible agent workstreams by lifecycle stage") {
        StatusFilter.entries.map { AegisIntent.SetStatusFilter(it) }
    },
)

/**
 * Registers all formal domain invariants on [chronicle].
 *
 * These predicates serve DOUBLE DUTY:
 * 1. Before any MVCC transaction commits, violating any predicate rolls back atomically.
 * 2. Every UI button's [SimulatedGuard] dry-runs its intent against these exact predicates—
 *    automatically setting `aria-disabled="true"` and displaying the exact failure message
 *    with zero duplicated `disabled = ...` expressions in the UI layer!
 */
internal fun registerAegisInvariants(chronicle: Chronicle, store: AegisStore) {
    // 1. Token budget ceiling: prevents over-allocating agents or shrinking the cap below active usage.
    chronicle.registerInvariant(
        id = "budget.ceiling",
        description = "Allocated agent tokens must never exceed cluster budget ceiling",
    ) {
        val used = store.allocatedTokens.value
        val cap = store.maxTokenBudget.value
        if (used > cap) {
            InvariantVerdict.Fail("Allocated $used tokens exceeds budget cap $cap (deficit ${used - cap}).")
        } else {
            InvariantVerdict.Pass
        }
    }

    // 2. WIP concurrency cap: at most 3 agents synthesizing at once.
    chronicle.registerInvariant(
        id = "wip.concurrency",
        description = "At most 3 coding agents may synthesize concurrently",
    ) {
        val active = store.activeSynthesizingCount.value
        if (active > 3) {
            InvariantVerdict.Fail("$active agents synthesizing simultaneously exceeds WIP limit of 3.")
        } else {
            InvariantVerdict.Pass
        }
    }

    // 3. Canary gate: also automatically locks un-toggling Security Audit once promoted to Canary!
    chronicle.registerInvariant(
        id = "canary.gate",
        description = "Canary or Production requires Security Audit gate and >= 1 InRelease workstream",
    ) {
        val env = store.environment.value
        if (env == ReleaseEnvironment.Canary || env == ReleaseEnvironment.Production) {
            if (!store.securityAuditPassed.value) {
                return@registerInvariant InvariantVerdict.Fail("Security Static Analysis gate must pass for $env.")
            }
            if (store.inReleaseCount.value < 1) {
                return@registerInvariant InvariantVerdict.Fail("At least 1 workstream must be InRelease for $env.")
            }
        }
        InvariantVerdict.Pass
    }

    // 4. Production quorum: requires all 3 gates, zero in-flight synthesizing agents, and >= 1 InRelease item.
    chronicle.registerInvariant(
        id = "production.quorum",
        description = "Production requires all 3 safety gates, 0 synthesizing agents, and >= 1 InRelease workstream",
    ) {
        if (store.environment.value == ReleaseEnvironment.Production) {
            val missing = buildList {
                if (!store.securityAuditPassed.value) add("Security Audit")
                if (!store.specFuzzerPassed.value) add("Spec Fuzzer")
                if (!store.canarySloHealthy.value) add("Canary SLO")
            }
            if (missing.isNotEmpty()) {
                return@registerInvariant InvariantVerdict.Fail("Missing Production quorum gates: ${missing.joinToString(", ")}.")
            }
            val active = store.activeSynthesizingCount.value
            if (active > 0) {
                return@registerInvariant InvariantVerdict.Fail("Cannot run Production with $active agent(s) still synthesizing.")
            }
            if (store.inReleaseCount.value < 1) {
                return@registerInvariant InvariantVerdict.Fail("Production requires at least 1 InRelease workstream.")
            }
        }
        InvariantVerdict.Pass
    }

    // 5. Form submission integrity: automatically disables "Create Queued Workstream" until title >= 4 chars.
    chronicle.registerInvariant(
        id = "draft.valid-submit",
        description = "New workstream titles must be at least 4 characters",
    ) {
        val invalid = store.tasks.value.firstOrNull { it.title.trim().length < 4 }
        if (invalid != null) {
            InvariantVerdict.Fail("Workstream title '${invalid.title}' must be at least 4 characters.")
        } else {
            InvariantVerdict.Pass
        }
    }
}

/**
 * Pure deterministic reducer. Mutates [store] cells through [WriteScope] (which writes into
 * an MVCC overlay verified against [registerAegisInvariants] before committing) and returns
 * explicit [AegisEffect] values.
 */
internal fun WriteScope.applyAegisTransition(store: AegisStore, intent: AegisIntent): List<AegisEffect> {
    val effects = mutableListOf<AegisEffect>()
    when (intent) {
        AegisIntent.ToggleTheme -> store.themeMode.update {
            if (it == ThemeMode.Dark) ThemeMode.Light else ThemeMode.Dark
        }

        is AegisIntent.SetTokenBudgetCap -> store.maxTokenBudget.set(intent.cap)

        is AegisIntent.ToggleSafetyGate -> when (intent.gate) {
            SafetyGate.SecurityAudit -> store.securityAuditPassed.update { !it }
            SafetyGate.SpecFuzzer -> store.specFuzzerPassed.update { !it }
            SafetyGate.CanarySlo -> store.canarySloHealthy.update { !it }
        }

        is AegisIntent.DispatchWorkstream -> {
            store.tasks.update { list ->
                list.map { if (it.id == intent.taskId) it.copy(status = WorkstreamStatus.Synthesizing) else it }
            }
            effects.add(AegisEffect.AuditTelemetryEvent("Dispatched ${intent.taskId}"))
        }

        is AegisIntent.CompleteVerification -> {
            store.tasks.update { list ->
                list.map { if (it.id == intent.taskId) it.copy(status = WorkstreamStatus.Verified) else it }
            }
        }

        is AegisIntent.StageForRelease -> {
            store.tasks.update { list ->
                list.map { if (it.id == intent.taskId) it.copy(status = WorkstreamStatus.InRelease) else it }
            }
        }

        is AegisIntent.DeallocateWorkstream -> {
            store.tasks.update { list ->
                list.map { if (it.id == intent.taskId) it.copy(status = WorkstreamStatus.RolledBack) else it }
            }
        }

        is AegisIntent.PromoteEnvironment -> {
            store.environment.set(intent.target)
            effects.add(AegisEffect.AuditTelemetryEvent("Promoted to ${intent.target}"))
        }

        AegisIntent.EmergencyRollback -> {
            store.environment.set(ReleaseEnvironment.Staging)
            effects.add(AegisEffect.AuditTelemetryEvent("Emergency rollback to Staging"))
        }

        is AegisIntent.SetSearchQuery -> store.searchQuery.set(intent.query)
        is AegisIntent.SetStatusFilter -> store.statusFilter.set(intent.filter)
        is AegisIntent.SetSortOrder -> store.sortOrder.set(intent.order)

        AegisIntent.OpenSpawnModal -> store.createDialogOpen.set(true)
        AegisIntent.CloseSpawnModal -> store.createDialogOpen.set(false)
        is AegisIntent.UpdateDraftTitle -> store.draftTitle.set(intent.value)
        is AegisIntent.UpdateDraftModule -> store.draftModule.set(intent.value)
        is AegisIntent.UpdateDraftTokens -> store.draftTokens.set(intent.value)
        is AegisIntent.UpdateDraftPriority -> store.draftPriority.set(intent.priority)

        AegisIntent.SubmitNewWorkstream -> {
            val seq = store.nextTaskSeq.value
            val title = store.draftTitle.value.trim()
            val module = store.draftModule.value.trim().ifBlank { ":blok-core" }
            val newTask = AgentWorkstream(
                id = "ws-custom-$seq",
                title = title,
                moduleName = module,
                ownerAgent = "Agent-Synth-$seq",
                priority = store.draftPriority.value,
                tokenCost = store.draftTokens.value,
                status = WorkstreamStatus.Queued,
            )
            store.tasks.update { listOf(newTask) + it }
            store.nextTaskSeq.set(seq + 1)
            store.draftTitle.set("")
            store.createDialogOpen.set(false)
            effects.add(AegisEffect.AuditTelemetryEvent("Spawned workstream ${newTask.id}"))
        }
    }
    return effects
}
