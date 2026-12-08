package dev.blok.showcase.state

import dev.blok.chronicle.CoalescePolicy
import dev.blok.runtime.sync.IntentAuthority
import dev.blok.showcase.model.AegisIntent
import dev.blok.showcase.model.ClusterPolicyIntent
import dev.blok.showcase.model.ReleaseEnvironment
import dev.blok.showcase.model.WorkstreamStatus
import dev.blok.spec.AutoIntentCatalogBuilder
import dev.blok.spec.AutoIntentCodec
import dev.blok.spec.IntentDescriptor

/**
 * Serialization, symbolic catalog, MVCC sync authority, and coalescing rules for [AegisIntent].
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
