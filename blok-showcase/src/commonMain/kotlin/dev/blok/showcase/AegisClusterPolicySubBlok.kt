package dev.blok.showcase

import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.InvariantVerdict
import dev.blok.chronicle.NodeId
import dev.blok.chronicle.WriteScope
import dev.blok.chronicle.constSignal
import dev.blok.components.BadgeTone
import dev.blok.components.statusBadge
import dev.blok.contract.ActionHandle
import dev.blok.contract.ChoiceHandle
import dev.blok.contract.ChoiceHandleOption
import dev.blok.contract.HandleId
import dev.blok.contract.RangeFieldHandle
import dev.blok.primitives.ButtonVariant
import dev.blok.primitives.TextEmphasis
import dev.blok.primitives.TextTone
import dev.blok.primitives.button
import dev.blok.primitives.choiceGroup
import dev.blok.primitives.column
import dev.blok.primitives.heading
import dev.blok.primitives.rangeInput
import dev.blok.primitives.row
import dev.blok.primitives.surface
import dev.blok.primitives.text
import dev.blok.spec.BlokStore
import dev.blok.style.FlexAlign
import dev.blok.style.FlexJustify
import dev.blok.style.Radii
import dev.blok.style.Space
import dev.blok.style.SurfaceTone
import dev.blok.topology.TopologyScope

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
 * Fractal topology builder for [ClusterPolicyStore] composed from `:blok-primitives` & `:blok-components`.
 * Lifts all child triggers, sliders, and choice groups into [AegisIntent.ClusterPolicy] via `mountSubBlok`.
 */
internal fun TopologyScope.buildClusterPolicySubBlok(
    policy: ClusterPolicyStore,
) {
    val chronicle = policy.chronicle
    val thresholdHandle = RangeFieldHandle(
        id = HandleId("policy.rollback-threshold"),
        value = policy.autoRollbackThresholdPct,
        min = 50,
        max = 100,
        step = 5,
        onChange = { ClusterPolicyIntent.SetAutoRollbackThreshold(it) },
    )
    val verifyCapHandle = ChoiceHandle(
        id = HandleId("policy.verify-cap"),
        selected = policy.maxParallelVerify,
        options = listOf(
            ChoiceHandleOption(1, "1x"),
            ChoiceHandleOption(2, "2x"),
            ChoiceHandleOption(3, "3x"),
        ),
        onSelect = { ClusterPolicyIntent.SetMaxParallelVerify(it) },
    )
    val toggleStrictHandle = ActionHandle(
        id = HandleId("policy.toggle-strict-canary"),
        intent = { ClusterPolicyIntent.ToggleStrictCanary },
    )

    surface(
        id = "policy.card",
        tone = SurfaceTone.Surface2,
        padding = Space.Md,
        radius = Radii.Md,
        tag = "article",
        ariaLabel = "Cluster Rollback and Canary Policy",
    ) {
        column(id = "policy.card.col", gap = Space.Sm) {
            row(id = "policy.card.head", gap = Space.Sm, align = FlexAlign.Center, justify = FlexJustify.Between) {
                heading(
                    id = "policy.card.title",
                    level = 3,
                    text = "Cluster Rollback & Canary Policy (Sub-Blok)",
                )
                row(id = "policy.card.badges", gap = Space.Xs) {
                    statusBadge(
                        id = "policy.badge.mode",
                        label = chronicle.computed("policy.modeBadge") {
                            if (policy.strictCanaryMode.value) "STRICT CANARY" else "STANDARD CANARY"
                        },
                        tone = BadgeTone.Info,
                    )
                    statusBadge(
                        id = "policy.badge.cap",
                        label = chronicle.computed("policy.capBadge") {
                            "VERIFY CAP ${policy.maxParallelVerify.value}x"
                        },
                        tone = BadgeTone.Neutral,
                    )
                }
            }
            text(
                id = "policy.summary",
                content = policy.policySummary,
                tone = TextTone.Secondary,
                emphasis = TextEmphasis.Code,
            )
            rangeInput(
                id = "policy.rollback-threshold",
                handle = thresholdHandle,
                label = "Auto-Rollback Threshold (%)",
                valueSuffix = "%",
            )
            choiceGroup(
                id = "policy.verify-cap",
                handle = verifyCapHandle,
                label = "Max Parallel Verify Cap",
            )
            button(
                id = "policy.toggle-strict-canary",
                handle = toggleStrictHandle,
                label = chronicle.computed("policy.strictLbl") {
                    if (policy.strictCanaryMode.value) "Strict Canary: ON" else "Strict Canary: OFF"
                },
                variant = ButtonVariant.Secondary,
                guarded = true,
            )
        }
    }
}
