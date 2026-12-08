package dev.blok.showcase.subblok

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
import dev.blok.showcase.model.ClusterPolicyIntent
import dev.blok.style.FlexAlign
import dev.blok.style.FlexJustify
import dev.blok.style.Radii
import dev.blok.style.Space
import dev.blok.style.SurfaceTone
import dev.blok.topology.TopologyScope

/**
 * Fractal topology builder for [ClusterPolicyStore] composed from `:blok-primitives` & `:blok-components`.
 *
 * Mounted inside the parent Quorum section via `mountSubBlok`, which lifts all child triggers,
 * sliders, and choice groups into [dev.blok.showcase.model.AegisIntent.ClusterPolicy] and
 * inherits the surrounding heading rank (rendering as `H3` inside an `H2` section).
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
