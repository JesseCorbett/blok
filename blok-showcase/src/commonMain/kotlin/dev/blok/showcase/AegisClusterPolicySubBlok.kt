package dev.blok.showcase

import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.InvariantVerdict
import dev.blok.chronicle.WriteScope
import dev.blok.chronicle.constSignal
import dev.blok.spec.BlokStore
import dev.blok.style.Tone
import dev.blok.topology.FlowScope
import dev.blok.topology.HeadingLevel
import dev.blok.topology.SegmentedOption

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

/**
 * Fractal topology builder for [ClusterPolicyStore].
 * Inherits caller heading level [H] (`H3` inside `sec.quorum`) and lifts all
 * child triggers, sliders, and segmented choices into [AegisIntent.ClusterPolicy] via `mountSubBlok`.
 */
internal fun <H : HeadingLevel> FlowScope<H, ClusterPolicyIntent>.buildClusterPolicySubBlok(
    policy: ClusterPolicyStore,
) {
    val chronicle = policy.chronicle
    subgridCard(
        id = "policy.card",
        title = constSignal("Cluster Rollback & Canary Policy (Sub-Blok)"),
        tone = chronicle.computed("policy.cardTone") {
            if (policy.strictCanaryMode.value) Tone.Cortex else Tone.Neutral
        },
        headerBadges = {
            badge(
                id = "policy.badge.mode",
                text = chronicle.computed("policy.modeBadge") {
                    if (policy.strictCanaryMode.value) "STRICT CANARY" else "STANDARD CANARY"
                },
                tone = chronicle.computed("policy.modeBadgeTone") {
                    if (policy.strictCanaryMode.value) Tone.Cortex else Tone.Neutral
                },
            )
            badge(
                id = "policy.badge.cap",
                text = chronicle.computed("policy.capBadge") {
                    "VERIFY CAP ${policy.maxParallelVerify.value}x"
                },
                tone = constSignal(Tone.Accent),
            )
        },
        body = {
            text(
                id = "policy.summary",
                text = policy.policySummary,
                subtle = true,
                mono = true,
            )
            rangeField(
                id = "policy.rollback-threshold",
                label = "Auto-Rollback Threshold (%)",
                value = policy.autoRollbackThresholdPct,
                min = 50,
                max = 100,
                step = 5,
                hint = "Budget saturation percentage triggering automated canary rollback.",
                onChange = { ClusterPolicyIntent.SetAutoRollbackThreshold(it) },
            )
            segmentedChoice(
                id = "policy.verify-cap",
                groupLabel = "Max Parallel Verify Cap",
                selected = policy.maxParallelVerify,
                options = listOf(
                    SegmentedOption(1, "1x", "Set verify cap 1x"),
                    SegmentedOption(2, "2x", "Set verify cap 2x"),
                    SegmentedOption(3, "3x", "Set verify cap 3x"),
                ),
                onSelect = { ClusterPolicyIntent.SetMaxParallelVerify(it) },
            )
        },
        actions = {
            actionTrigger(
                id = "policy.toggle-strict-canary",
                label = chronicle.computed("policy.strictLbl") {
                    if (policy.strictCanaryMode.value) "Strict Canary: ON" else "Strict Canary: OFF"
                },
                accessibleName = chronicle.computed("policy.strictAcc") {
                    if (policy.strictCanaryMode.value) "Toggle Strict Canary: ON policy" else "Toggle Strict Canary: OFF policy"
                },
                tone = chronicle.computed("policy.strictTone") {
                    if (policy.strictCanaryMode.value) Tone.Cortex else Tone.Neutral
                },
            ) { ClusterPolicyIntent.ToggleStrictCanary }
        },
    )
}
