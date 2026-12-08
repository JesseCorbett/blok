package dev.blok.showcase.projections.desktop

import dev.blok.chronicle.constSignal
import dev.blok.components.BadgeTone
import dev.blok.components.alertBanner
import dev.blok.primitives.ButtonVariant
import dev.blok.primitives.TextEmphasis
import dev.blok.primitives.TextTone
import dev.blok.primitives.button
import dev.blok.primitives.column
import dev.blok.primitives.heading
import dev.blok.primitives.rangeInput
import dev.blok.primitives.row
import dev.blok.primitives.surface
import dev.blok.primitives.text
import dev.blok.showcase.contract.AegisContract
import dev.blok.showcase.model.AegisIntent
import dev.blok.showcase.model.ClusterPolicyIntent
import dev.blok.showcase.model.ReleaseEnvironment
import dev.blok.showcase.model.SafetyGate
import dev.blok.showcase.state.AegisStore
import dev.blok.showcase.subblok.buildClusterPolicySubBlok
import dev.blok.spec.mountSubBlok
import dev.blok.style.FlexAlign
import dev.blok.style.Radii
import dev.blok.style.Space
import dev.blok.style.SurfaceTone
import dev.blok.topology.TopologyScope

/**
 * Section 2 (H2): Safety quorum gate toggles, Handle-First async `EffectRuntime` scan & release
 * controls, `SimulatedGuard` Production promotion trigger, and embedded `ClusterPolicy` Sub-Blok.
 */
internal fun TopologyScope.buildQuorumSection(
    store: AegisStore,
    contract: AegisContract,
) {
    val chronicle = store.chronicle
    surface(
        id = "sec.quorum",
        tone = SurfaceTone.Canvas,
        padding = Space.Md,
        radius = Radii.Md,
        bordered = false,
        tag = "section",
        ariaLabel = "Safety Quorum and Release Promotion",
    ) {
        column(id = "sec.quorum.col", gap = Space.Md) {
            heading(id = "sec.quorum.h2", level = 2, text = "Safety Quorum & Release Promotion")
            text(
                id = "sec.quorum.sub",
                content = "Toggle gates, run Handle-First async EffectRuntime scans, configure ClusterPolicySubBlok, and watch SimulatedGuard unlock Production.",
                tone = TextTone.Secondary,
            )

            alertBanner(
                id = "banner.quorum-readiness",
                title = "Production Quorum Gate Status",
                message = chronicle.computed("ui.quorumBanner") {
                    val passed = store.passedGatesCount.value
                    val active = store.activeSynthesizingCount.value
                    if (passed == 3 && active == 0) {
                        "All 3 safety gates pass and 0 agents are synthesizing — Promote to Production is unlocked."
                    } else {
                        "Quorum requires 3/3 gates (currently $passed/3) and 0 synthesizing agents (currently $active)."
                    }
                },
                tone = BadgeTone.Info,
            )

            surface(
                id = "panel.quorum",
                tone = SurfaceTone.Surface1,
                padding = Space.Md,
                radius = Radii.Md,
            ) {
                column(id = "panel.quorum.col", gap = Space.Md) {
                    row(id = "row.gates", gap = Space.Sm) {
                        guardedButton(
                            id = "action.gate-security",
                            label = chronicle.computed("ui.gateSecLbl") {
                                if (store.securityAuditPassed.value) "Security Audit: PASS" else "Security Audit: FAIL"
                            },
                            accessibleLabel = chronicle.computed("ui.gateSecAcc") {
                                if (store.securityAuditPassed.value) "Toggle Security Audit: PASS gate" else "Toggle Security Audit: FAIL gate"
                            },
                            variant = ButtonVariant.Secondary,
                        ) { AegisIntent.ToggleSafetyGate(SafetyGate.SecurityAudit) }

                        guardedButton(
                            id = "action.gate-fuzzer",
                            label = chronicle.computed("ui.gateFuzzLbl") {
                                if (store.specFuzzerPassed.value) "Spec Fuzzer: PASS" else "Spec Fuzzer: FAIL"
                            },
                            accessibleLabel = chronicle.computed("ui.gateFuzzAcc") {
                                if (store.specFuzzerPassed.value) "Toggle Spec Fuzzer: PASS gate" else "Toggle Spec Fuzzer: FAIL gate"
                            },
                            variant = ButtonVariant.Secondary,
                        ) { AegisIntent.ToggleSafetyGate(SafetyGate.SpecFuzzer) }

                        guardedButton(
                            id = "action.gate-slo",
                            label = chronicle.computed("ui.gateSloLbl") {
                                if (store.canarySloHealthy.value) "Canary SLO: PASS" else "Canary SLO: FAIL"
                            },
                            accessibleLabel = chronicle.computed("ui.gateSloAcc") {
                                if (store.canarySloHealthy.value) "Toggle Canary SLO: PASS gate" else "Toggle Canary SLO: FAIL gate"
                            },
                            variant = ButtonVariant.Secondary,
                        ) { AegisIntent.ToggleSafetyGate(SafetyGate.CanarySlo) }
                    }

                    // Handle-First async scan & threshold controls
                    row(id = "row.async-scan", gap = Space.Sm, align = FlexAlign.Center) {
                        button(
                            id = "action.run-async-scan",
                            handle = contract.runAsyncScan,
                            label = chronicle.computed("ui.scanBtnLbl") {
                                val active = store.activeScanId.value
                                if (active != null) "Re-Run Async Security Scan (#$active active)" else "Run Async Security Scan"
                            },
                            variant = ButtonVariant.Primary,
                        )

                        text(
                            id = "txt.async-scan-status",
                            handle = contract.scanStatusReadout,
                            tone = TextTone.Secondary,
                            emphasis = TextEmphasis.Code,
                            tag = "span",
                        )
                    }

                    rangeInput(
                        id = "field.rollback-threshold-slider",
                        handle = contract.rollbackThreshold,
                        label = "Contract Auto-Rollback Threshold (%)",
                        valueSuffix = "%",
                    )

                    // Handle-First Canary & Rollback + SimulatedGuard Production promotion
                    row(id = "row.promotion", gap = Space.Sm) {
                        button(
                            id = "action.promote-canary",
                            handle = contract.approveRelease,
                            label = "Promote to Canary",
                            variant = ButtonVariant.Secondary,
                        )

                        guardedButton(
                            id = "action.promote-production",
                            label = constSignal("Promote to Production"),
                            accessibleLabel = constSignal("Promote to Production environment"),
                            variant = ButtonVariant.Primary,
                            guarded = true,
                        ) { AegisIntent.PromoteEnvironment(ReleaseEnvironment.Production) }

                        button(
                            id = "action.emergency-rollback",
                            handle = contract.resetIncident,
                            label = "Rollback to Staging",
                            variant = ButtonVariant.Danger,
                        )
                    }
                }
            }

            // Embedded Fractal Sub-Blok lifting child intents into AegisIntent.ClusterPolicy
            mountSubBlok(
                chronicle = chronicle,
                namespace = "policy",
                childStore = store.clusterPolicy,
                liftIntent = { childIntent: ClusterPolicyIntent -> AegisIntent.ClusterPolicy(childIntent) },
            ) { policy ->
                buildClusterPolicySubBlok(policy)
            }
        }
    }
}
