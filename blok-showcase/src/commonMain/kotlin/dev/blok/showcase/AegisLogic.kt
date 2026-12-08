package dev.blok.showcase

import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.CoalescePolicy
import dev.blok.chronicle.InvariantVerdict
import dev.blok.chronicle.WriteScope
import dev.blok.effects.EffectHandler
import dev.blok.runtime.sync.IntentAuthority
import dev.blok.spec.AutoIntentCatalogBuilder
import dev.blok.spec.AutoIntentCodec
import dev.blok.spec.IntentDescriptor
import dev.blok.style.ThemeMode
import kotlinx.coroutines.delay

/**
 * Business logic for Aegis Mission Control:
 * - `SerialDescriptor`-driven [AutoIntentCodec] & complete [AutoIntentCatalogBuilder]
 * - Formal [DomainInvariant]s (which enforce MVCC atomicity AND drive UI button state via SimulatedGuard)
 * - Pure exhaustive state transition reducer + deterministic post-commit [EffectHandler]
 * - Full-stack [IntentAuthority] classifier & MVCC [CoalescePolicy]
 */

/** Zero-boilerplate [AutoIntentCodec] driven by `AegisIntent.serializer().descriptor`. */
internal val aegisIntentCodec = AutoIntentCodec(AegisIntent.serializer())

/**
 * Exhaustive, `SerialDescriptor`-verified symbolic intent catalog published in `/agent/snapshot`
 * and sampled by `ChaosExplorer`. Every sealed variant of [AegisIntent] is either auto-synthesized,
 * explicitly provided, or explicitly marked UI-only via `ignore`.
 */
internal val aegisIntentDescriptors: List<IntentDescriptor<AegisStore, AegisIntent>> =
    AutoIntentCatalogBuilder<AegisStore, AegisIntent>(AegisIntent.serializer())
        .provide<AegisIntent.SetTokenBudgetCap>("Adjust cluster token budget ceiling") {
            listOf(
                AegisIntent.SetTokenBudgetCap(60_000),
                AegisIntent.SetTokenBudgetCap(100_000),
                AegisIntent.SetTokenBudgetCap(140_000),
            )
        }
        .provide<AegisIntent.PromoteEnvironment>("Promote active release train to Canary or Production") {
            listOf(
                AegisIntent.PromoteEnvironment(ReleaseEnvironment.Canary),
                AegisIntent.PromoteEnvironment(ReleaseEnvironment.Production),
            )
        }
        .provide<AegisIntent.DispatchWorkstream>("Dispatch a queued workstream to an active coding agent") { store ->
            store.tasks.value
                .filter { it.status == WorkstreamStatus.Queued || it.status == WorkstreamStatus.RolledBack }
                .map { AegisIntent.DispatchWorkstream(it.id) }
        }
        .provide<AegisIntent.CompleteVerification>("Mark a synthesizing workstream as formally verified") { store ->
            store.tasks.value
                .filter { it.status == WorkstreamStatus.Synthesizing }
                .map { AegisIntent.CompleteVerification(it.id) }
        }
        .provide<AegisIntent.StageForRelease>("Include a verified workstream in the active release train") { store ->
            store.tasks.value
                .filter { it.status == WorkstreamStatus.Verified }
                .map { AegisIntent.StageForRelease(it.id) }
        }
        .provide<AegisIntent.DeallocateWorkstream>("Deallocate tokens and return a workstream to RolledBack") { store ->
            store.tasks.value
                .filter { it.consumesBudget }
                .map { AegisIntent.DeallocateWorkstream(it.id) }
        }
        .provide<AegisIntent.CompleteAsyncSecurityScan>("Complete an active async security audit scan") { store ->
            val activeId = store.activeScanId.value
            if (activeId != null) {
                listOf(
                    AegisIntent.CompleteAsyncSecurityScan(activeId, true),
                    AegisIntent.CompleteAsyncSecurityScan(activeId, false),
                )
            } else {
                emptyList()
            }
        }
        .provide<AegisIntent.ClusterPolicy>("Adjust embedded ClusterPolicySubBlok governance policy") {
            listOf(
                AegisIntent.ClusterPolicy(ClusterPolicyIntent.ToggleStrictCanary),
                AegisIntent.ClusterPolicy(ClusterPolicyIntent.SetMaxParallelVerify(1)),
                AegisIntent.ClusterPolicy(ClusterPolicyIntent.SetMaxParallelVerify(2)),
                AegisIntent.ClusterPolicy(ClusterPolicyIntent.SetMaxParallelVerify(3)),
                AegisIntent.ClusterPolicy(ClusterPolicyIntent.SetAutoRollbackThreshold(75)),
                AegisIntent.ClusterPolicy(ClusterPolicyIntent.SetAutoRollbackThreshold(85)),
            )
        }
        .ignore<AegisIntent.SetSearchQuery>("High-frequency text search input")
        .ignore<AegisIntent.OpenSpawnModal>("UI modal presentation state")
        .ignore<AegisIntent.CloseSpawnModal>("UI modal presentation state")
        .ignore<AegisIntent.UpdateDraftTitle>("UI modal draft text field")
        .ignore<AegisIntent.UpdateDraftModule>("UI modal draft text field")
        .ignore<AegisIntent.UpdateDraftTokens>("UI modal draft range slider")
        .ignore<AegisIntent.UpdateDraftPriority>("UI modal draft priority selector")
        .ignore<AegisIntent.SubmitNewWorkstream>("Requires non-empty modal draft title")
        .buildAndVerifyComplete()

/**
 * Classifies whether an [AegisIntent] commits locally at 0ms ([IntentAuthority.Local])
 * or requires authoritative server validation over `/agent/ws` ([IntentAuthority.Authoritative]).
 */
fun aegisIntentAuthority(intent: AegisIntent): IntentAuthority = when (intent) {
    AegisIntent.ToggleTheme,
    is AegisIntent.NavigateTo,
    is AegisIntent.SetSearchQuery,
    is AegisIntent.SetStatusFilter,
    is AegisIntent.SetSortOrder,
    AegisIntent.OpenSpawnModal,
    AegisIntent.CloseSpawnModal,
    is AegisIntent.UpdateDraftTitle,
    is AegisIntent.UpdateDraftModule,
    is AegisIntent.UpdateDraftTokens,
    is AegisIntent.UpdateDraftPriority,
    -> IntentAuthority.Local

    is AegisIntent.SetTokenBudgetCap,
    is AegisIntent.ToggleSafetyGate,
    is AegisIntent.PromoteEnvironment,
    AegisIntent.EmergencyRollback,
    AegisIntent.StartAsyncSecurityScan,
    is AegisIntent.CompleteAsyncSecurityScan,
    is AegisIntent.ClusterPolicy,
    is AegisIntent.DispatchWorkstream,
    is AegisIntent.CompleteVerification,
    is AegisIntent.StageForRelease,
    is AegisIntent.DeallocateWorkstream,
    AegisIntent.SubmitNewWorkstream,
    -> IntentAuthority.Authoritative
}

/**
 * Merges consecutive high-frequency search/draft updates into a single MVCC revision delta
 * within a 400ms coalescing window while still firing surgical DOM bindings immediately.
 */
fun aegisCoalescePolicy(intent: AegisIntent): CoalescePolicy? = when (intent) {
    is AegisIntent.SetSearchQuery -> CoalescePolicy(key = "aegis.searchQuery", windowMs = 400L)
    is AegisIntent.UpdateDraftTitle -> CoalescePolicy(key = "aegis.draftTitle", windowMs = 400L)
    is AegisIntent.UpdateDraftModule -> CoalescePolicy(key = "aegis.draftModule", windowMs = 400L)
    is AegisIntent.UpdateDraftTokens -> CoalescePolicy(key = "aegis.draftTokens", windowMs = 400L)
    else -> null
}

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

    // 6. Sub-Blok invariants + cross-cutting Strict Canary policy invariant.
    registerClusterPolicyInvariants(chronicle, store.clusterPolicy)
    chronicle.registerInvariant(
        id = "policy.strict-canary",
        description = "Strict Canary mode requires Spec Fuzzer gate when running in Canary or Production",
    ) {
        val env = store.environment.value
        if (store.clusterPolicy.strictCanaryMode.value &&
            (env == ReleaseEnvironment.Canary || env == ReleaseEnvironment.Production) &&
            !store.specFuzzerPassed.value
        ) {
            InvariantVerdict.Fail("Strict Canary policy requires Spec Fuzzer gate to pass in $env.")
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

        is AegisIntent.NavigateTo -> {
            with(store.router) {
                navigate(intent.route)
            }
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

        is AegisIntent.ClusterPolicy -> {
            effects.addAll(applyClusterPolicyTransition(store.clusterPolicy, intent.action))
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

/**
 * Deterministic post-commit [EffectHandler] executing async security audit scans with
 * latest-wins cancellation under key `"security-scan"`.
 */
fun createAegisEffectHandler(
    scanDurationMs: Long = 600L,
    onTelemetry: (String) -> Unit = {},
): EffectHandler<AegisEffect, AegisIntent> = EffectHandler { effect ->
    when (effect) {
        is AegisEffect.AuditTelemetryEvent -> onTelemetry(effect.summary)
        is AegisEffect.RunSecurityAuditScan -> {
            launchLatest("security-scan") {
                delay(scanDurationMs)
                dispatch(AegisIntent.CompleteAsyncSecurityScan(scanId = effect.scanId, passed = true))
            }
        }
    }
}
