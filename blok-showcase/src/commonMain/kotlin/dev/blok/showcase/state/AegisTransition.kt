package dev.blok.showcase.state

import dev.blok.chronicle.WriteScope
import dev.blok.showcase.model.AegisEffect
import dev.blok.showcase.model.AegisIntent
import dev.blok.showcase.model.AgentWorkstream
import dev.blok.showcase.model.ReleaseEnvironment
import dev.blok.showcase.model.SafetyGate
import dev.blok.showcase.model.WorkstreamStatus
import dev.blok.showcase.subblok.applyClusterPolicyTransition
import dev.blok.style.ThemeMode

/**
 * Pure deterministic state transition reducer for Aegis Mission Control.
 *
 * Mutates [store] cells through [WriteScope] (which writes into an MVCC overlay verified
 * against [registerAegisInvariants] before committing) and returns explicit [AegisEffect]
 * values for post-commit execution.
 */
internal fun WriteScope.applyAegisTransition(
    store: AegisStore,
    intent: AegisIntent,
): List<AegisEffect> {
    val effects = mutableListOf<AegisEffect>()
    when (intent) {
        // --- Theme, navigation & cluster economics ---
        AegisIntent.ToggleTheme -> store.themeMode.update {
            if (it == ThemeMode.Dark) ThemeMode.Light else ThemeMode.Dark
        }

        is AegisIntent.NavigateTo -> with(store.router) {
            navigate(intent.route)
        }

        is AegisIntent.SetTokenBudgetCap -> store.maxTokenBudget.set(intent.cap)

        // --- Release safety gates & environment lifecycle ---
        is AegisIntent.ToggleSafetyGate -> when (intent.gate) {
            SafetyGate.SecurityAudit -> store.securityAuditPassed.update { !it }
            SafetyGate.SpecFuzzer -> store.specFuzzerPassed.update { !it }
            SafetyGate.CanarySlo -> store.canarySloHealthy.update { !it }
        }

        is AegisIntent.PromoteEnvironment -> {
            store.environment.set(intent.target)
            effects.add(AegisEffect.AuditTelemetryEvent("Promoted to ${intent.target}"))
        }

        AegisIntent.EmergencyRollback -> {
            store.environment.set(ReleaseEnvironment.Staging)
            effects.add(AegisEffect.AuditTelemetryEvent("Emergency rollback to Staging"))
        }

        // --- Async security audit scan lifecycle ---
        AegisIntent.StartAsyncSecurityScan -> {
            val scanId = store.nextScanSeq.value
            store.nextScanSeq.set(scanId + 1)
            store.activeScanId.set(scanId)
            store.lastScanStatus.set("Scanning #$scanId (async pipeline running...)")
            effects.add(AegisEffect.RunSecurityAuditScan(scanId))
            effects.add(AegisEffect.AuditTelemetryEvent("Started async security scan #$scanId"))
        }

        is AegisIntent.CompleteAsyncSecurityScan -> {
            if (store.activeScanId.value == intent.scanId) {
                store.activeScanId.set(null)
                store.securityAuditPassed.set(intent.passed)
                store.lastScanStatus.set(
                    if (intent.passed) "Scan #${intent.scanId} PASSED — Security Audit verified"
                    else "Scan #${intent.scanId} FAILED — Security Audit blocked",
                )
                effects.add(AegisEffect.AuditTelemetryEvent("Completed async security scan #${intent.scanId}: passed=${intent.passed}"))
            }
        }

        // --- Lifted fractal Sub-Blok intents ---
        is AegisIntent.ClusterPolicy -> {
            effects.addAll(applyClusterPolicyTransition(store.clusterPolicy, intent.action))
        }

        // --- Individual workstream lifecycle transitions ---
        is AegisIntent.DispatchWorkstream -> {
            updateWorkstreamStatus(store, intent.taskId, WorkstreamStatus.Synthesizing)
            effects.add(AegisEffect.AuditTelemetryEvent("Dispatched ${intent.taskId}"))
        }

        is AegisIntent.CompleteVerification ->
            updateWorkstreamStatus(store, intent.taskId, WorkstreamStatus.Verified)

        is AegisIntent.StageForRelease ->
            updateWorkstreamStatus(store, intent.taskId, WorkstreamStatus.InRelease)

        is AegisIntent.DeallocateWorkstream ->
            updateWorkstreamStatus(store, intent.taskId, WorkstreamStatus.RolledBack)

        // --- Search, filter & sort ---
        is AegisIntent.SetSearchQuery -> store.searchQuery.set(intent.query)
        is AegisIntent.SetStatusFilter -> store.statusFilter.set(intent.filter)
        is AegisIntent.SetSortOrder -> store.sortOrder.set(intent.order)

        // --- Spawn modal draft & submission ---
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

private fun WriteScope.updateWorkstreamStatus(
    store: AegisStore,
    taskId: String,
    nextStatus: WorkstreamStatus,
) {
    store.tasks.update { list ->
        list.map { if (it.id == taskId) it.copy(status = nextStatus) else it }
    }
}
