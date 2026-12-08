package dev.blok.showcase.subblok

import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.InvariantVerdict
import dev.blok.chronicle.WriteScope
import dev.blok.showcase.model.AegisEffect
import dev.blok.showcase.model.ClusterPolicyIntent
import dev.blok.spec.BlokStore

/**
 * Fractal Sub-Blok store governing cluster verification & canary rollback policies.
 * Uses [BlokStore] property delegation under the `"policy"` namespace.
 */
class ClusterPolicyStore(
    chronicle: Chronicle,
    namespace: String = "policy",
) : BlokStore(chronicle, namespace) {
    val strictCanaryMode by serializedCell(false, "Strict Canary Mode")
    val maxParallelVerify by serializedCell(2, "Max Parallel Verify Cap")
    val autoRollbackThresholdPct by serializedCell(85, "Auto-Rollback Threshold (%)")

    val policySummary by computed("Cluster Policy Summary") {
        val strict = if (strictCanaryMode.value) "STRICT (Canary requires SpecFuzzer)" else "STANDARD"
        "Policy: $strict • Verify Cap: ${maxParallelVerify.value}x • Auto-Rollback: ${autoRollbackThresholdPct.value}%"
    }
}

/**
 * Registers domain invariants owned directly by [ClusterPolicyStore].
 */
internal fun registerClusterPolicyInvariants(
    chronicle: Chronicle,
    policy: ClusterPolicyStore,
) {
    chronicle.registerInvariant(
        id = "policy.verify-cap",
        description = "Max parallel verification cap must remain between 1 and 3",
    ) {
        val cap = policy.maxParallelVerify.value
        if (cap !in 1..3) {
            InvariantVerdict.Fail("Parallel verify cap $cap must be within 1..3.")
        } else {
            InvariantVerdict.Pass
        }
    }

    chronicle.registerInvariant(
        id = "policy.rollback-threshold",
        description = "Auto-rollback token threshold must remain between 50% and 100%",
    ) {
        val pct = policy.autoRollbackThresholdPct.value
        if (pct !in 50..100) {
            InvariantVerdict.Fail("Auto-rollback threshold $pct% must be within 50..100%.")
        } else {
            InvariantVerdict.Pass
        }
    }
}

/**
 * Pure reducer for lifted [ClusterPolicyIntent] actions.
 */
internal fun WriteScope.applyClusterPolicyTransition(
    policy: ClusterPolicyStore,
    intent: ClusterPolicyIntent,
): List<AegisEffect> {
    when (intent) {
        ClusterPolicyIntent.ToggleStrictCanary -> {
            policy.strictCanaryMode.update { !it }
            val next = policy.strictCanaryMode.value
            return listOf(AegisEffect.AuditTelemetryEvent("Cluster policy strictCanaryMode=$next"))
        }
        is ClusterPolicyIntent.SetMaxParallelVerify -> {
            policy.maxParallelVerify.set(intent.limit)
        }
        is ClusterPolicyIntent.SetAutoRollbackThreshold -> {
            policy.autoRollbackThresholdPct.set(intent.pct)
        }
    }
    return emptyList()
}
