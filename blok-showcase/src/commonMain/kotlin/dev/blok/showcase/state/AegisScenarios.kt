package dev.blok.showcase.state

import dev.blok.showcase.model.AegisIntent
import dev.blok.showcase.model.ReleaseEnvironment
import dev.blok.showcase.model.SafetyGate
import dev.blok.spec.BlokScenario
import dev.blok.spec.ScenarioStep

/**
 * Co-located behavioral proof scenarios for Aegis Mission Control.
 *
 * These run headlessly on the JVM and Node.js during `./gradlew check` in milliseconds—
 * proving both domain invariant enforcement AND full semantic/accessibility/OKLCH contrast
 * compliance without launching a browser.
 */
internal fun buildAegisScenarios(): List<BlokScenario<AegisStore, AegisIntent>> = listOf(
    BlokScenario(
        name = "Production promotion stays blocked until all gates pass and zero agents synthesize",
        steps = listOf(
            ScenarioStep.AssertNoAuditViolations(),
            // Initial state cannot promote to Production (missing SpecFuzzer & CanarySlo + 2 synthesizing)
            ScenarioStep.Dispatch(
                intent = AegisIntent.PromoteEnvironment(ReleaseEnvironment.Production),
                expectAccepted = false,
                expectViolationId = "production.quorum",
            ),
            // Canary is immediately eligible (securityAuditPassed=true & ws-mvcc is InRelease)
            ScenarioStep.Dispatch(AegisIntent.PromoteEnvironment(ReleaseEnvironment.Canary), expectAccepted = true),
            // Pass the remaining two safety gates
            ScenarioStep.Dispatch(AegisIntent.ToggleSafetyGate(SafetyGate.SpecFuzzer), expectAccepted = true),
            ScenarioStep.Dispatch(AegisIntent.ToggleSafetyGate(SafetyGate.CanarySlo), expectAccepted = true),
            // Still blocked because ws-oklch & ws-subgrid are still Synthesizing
            ScenarioStep.Dispatch(
                intent = AegisIntent.PromoteEnvironment(ReleaseEnvironment.Production),
                expectAccepted = false,
                expectViolationId = "production.quorum",
            ),
            // Finish verification on both synthesizing agents
            ScenarioStep.Dispatch(AegisIntent.CompleteVerification("ws-oklch"), expectAccepted = true),
            ScenarioStep.Dispatch(AegisIntent.CompleteVerification("ws-subgrid"), expectAccepted = true),
            // Now Production promotion satisfies every invariant and commits cleanly
            ScenarioStep.Dispatch(AegisIntent.PromoteEnvironment(ReleaseEnvironment.Production), expectAccepted = true),
            ScenarioStep.AssertState("Environment is Production") { it.environment.value == ReleaseEnvironment.Production },
            ScenarioStep.AssertNoAuditViolations(),
        ),
    ),
    BlokScenario(
        name = "Budget ceiling invariant blocks over-allocation and lowering cap below usage",
        steps = listOf(
            // Active allocation = 24k + 18k + 22k + 14k = 78k, cap = 100k -> lowering to 60k must reject
            ScenarioStep.Dispatch(
                intent = AegisIntent.SetTokenBudgetCap(60_000),
                expectAccepted = false,
                expectViolationId = "budget.ceiling",
            ),
            // Dispatching ws-dialog (28k) would push usage to 106k > 100k -> must reject
            ScenarioStep.Dispatch(
                intent = AegisIntent.DispatchWorkstream("ws-dialog"),
                expectAccepted = false,
                expectViolationId = "budget.ceiling",
            ),
            // Raising cap to 140k gives enough headroom to dispatch ws-dialog
            ScenarioStep.Dispatch(AegisIntent.SetTokenBudgetCap(140_000), expectAccepted = true),
            ScenarioStep.Dispatch(AegisIntent.DispatchWorkstream("ws-dialog"), expectAccepted = true),
            ScenarioStep.AssertState("Active synthesizing count is 3") { it.activeSynthesizingCount.value == 3 },
            // Dispatching a 4th synthesizing agent (ws-fuzzer) must reject under wip.concurrency
            ScenarioStep.Dispatch(
                intent = AegisIntent.DispatchWorkstream("ws-fuzzer"),
                expectAccepted = false,
                expectViolationId = "wip.concurrency",
            ),
            ScenarioStep.AssertNoAuditViolations(),
        ),
    ),
)
