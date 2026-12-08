package dev.blok.showcase.state

import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.InvariantVerdict
import dev.blok.showcase.model.ReleaseEnvironment
import dev.blok.showcase.subblok.registerClusterPolicyInvariants

/**
 * Registers all formal domain invariants on [chronicle].
 *
 * These predicates serve DOUBLE DUTY:
 * 1. Before any MVCC transaction commits, violating any predicate rolls back atomically.
 * 2. Every UI button's [dev.blok.chronicle.SimulatedGuard] dry-runs its intent against these
 *    exact predicates—automatically setting `aria-disabled="true"` and surfacing the exact
 *    failure reason with zero duplicated `disabled = ...` expressions in the UI layer.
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

    // 3. Canary gate: also automatically locks un-toggling Security Audit once promoted to Canary.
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
