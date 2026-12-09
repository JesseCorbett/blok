package dev.blok.showcase.subblok

import dev.blok.chronicle.asSignal
import dev.blok.components.BadgeTone
import dev.blok.components.statusBadge
import dev.blok.contract.ActionHandle
import dev.blok.contract.BlokContract
import dev.blok.contract.ChoiceHandle
import dev.blok.contract.ChoiceHandleOption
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
import dev.blok.showcase.model.ClusterPolicyIntent
import dev.blok.style.FlexAlign
import dev.blok.style.FlexJustify
import dev.blok.style.Radii
import dev.blok.style.Space
import dev.blok.style.SurfaceTone
import dev.blok.topology.TopologyScope

/**
 * Scoped Handle-First [BlokContract] for the fractal `ClusterPolicy` Sub-Blok.
 *
 * When mounted via `mountSubBlok`, [toggleStrictCanary] automatically inherits a lifted
 * `SimulatedGuard` that dry-runs `AegisIntent.ClusterPolicy(ClusterPolicyIntent.ToggleStrictCanary)`,
 * and `SemanticAuditor` verifies strict bijection against this contract independently.
 */
class ClusterPolicyContract(
    policy: ClusterPolicyStore,
) : BlokContract() {
    val rollbackThreshold: RangeFieldHandle<ClusterPolicyIntent> = rangeField(
        id = "policy.rollback-threshold",
        value = policy.autoRollbackThresholdPct,
        min = 50,
        max = 100,
        step = 5,
        description = "Auto-rollback token saturation threshold (%)",
    ) { ClusterPolicyIntent.SetAutoRollbackThreshold(it) }

    val verifyCap: ChoiceHandle<Int, ClusterPolicyIntent> = choice(
        id = "policy.verify-cap",
        selected = policy.maxParallelVerify,
        options = listOf(
            ChoiceHandleOption(1, "1x"),
            ChoiceHandleOption(2, "2x"),
            ChoiceHandleOption(3, "3x"),
        ),
        description = "Max parallel verification cap",
    ) { ClusterPolicyIntent.SetMaxParallelVerify(it) }

    val toggleStrictCanary: ActionHandle<ClusterPolicyIntent> = action(
        id = "policy.toggle-strict-canary",
        description = "Toggle strict Canary verification policy",
    ) { ClusterPolicyIntent.ToggleStrictCanary }
}

/**
 * Fractal topology builder for [ClusterPolicyStore] composed from `:blok-primitives` & `:blok-components`.
 *
 * Mounted inside the parent Quorum section via `mountSubBlok` with [ClusterPolicyContract],
 * which lifts all child triggers, sliders, choice groups, and `SimulatedGuard`s into
 * [dev.blok.showcase.model.AegisIntent.ClusterPolicy] and inherits the surrounding heading rank
 * (rendering as `H3` inside an `H2` section).
 */
internal fun TopologyScope.buildClusterPolicySubBlok(
    policy: ClusterPolicyStore,
    policyContract: ClusterPolicyContract,
) {
    val chronicle = policy.chronicle

    surface(
        id = "policy.card",
        tone = SurfaceTone.Surface2.asSignal,
        padding = Space.Md,
        radius = Radii.Md,
        tag = "article",
        ariaLabel = "Cluster Rollback and Canary Policy".asSignal,
    ) {
        column(id = "policy.card.col", gap = Space.Sm) {
            row(id = "policy.card.head", gap = Space.Sm, align = FlexAlign.Center, justify = FlexJustify.Between) {
                heading(
                    id = "policy.card.title",
                    level = 3,
                    text = "Cluster Rollback & Canary Policy (Sub-Blok)".asSignal,
                )
                row(id = "policy.card.badges", gap = Space.Xs) {
                    statusBadge(
                        id = "policy.badge.mode",
                        label = chronicle.computed("policy.modeBadge") {
                            if (policy.strictCanaryMode.value) "STRICT CANARY" else "STANDARD CANARY"
                        },
                        tone = BadgeTone.Info.asSignal,
                    )
                    statusBadge(
                        id = "policy.badge.cap",
                        label = chronicle.computed("policy.capBadge") {
                            "VERIFY CAP ${policy.maxParallelVerify.value}x"
                        },
                        tone = BadgeTone.Neutral.asSignal,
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
                handle = policyContract.rollbackThreshold,
                label = "Auto-Rollback Threshold (%)".asSignal,
                valueSuffix = "%".asSignal,
            )
            choiceGroup(
                id = "policy.verify-cap",
                handle = policyContract.verifyCap,
                label = "Max Parallel Verify Cap".asSignal,
            )
            button(
                id = "policy.toggle-strict-canary",
                handle = policyContract.toggleStrictCanary,
                label = chronicle.computed("policy.strictLbl") {
                    if (policy.strictCanaryMode.value) "Strict Canary: ON" else "Strict Canary: OFF"
                },
                variant = ButtonVariant.Secondary.asSignal,
            )
        }
    }
}
