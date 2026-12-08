package dev.blok.showcase

import dev.blok.runtime.BlokSession
import dev.blok.runtime.ChaosRequestDto
import dev.blok.runtime.DispatchRequestDto
import dev.blok.runtime.SimulateRequestDto
import dev.blok.spec.ScenarioRunner
import dev.blok.spec.SemanticAuditor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AegisMissionTest {

    @Test
    fun allEmbeddedScenariosPassWithZeroAuditViolations() {
        val results = ScenarioRunner.runAll(AegisMissionBlok.definition)
        assertTrue(results.isNotEmpty())
        for (res in results) {
            assertTrue(res.passed, "Scenario '${res.scenarioName}' failed: ${res.failureReason}")
        }
    }

    @Test
    fun bothDarkAndLightModesPassFullSemanticAndOklchContrastAudit() {
        val session = BlokSession(AegisMissionBlok.definition)

        val darkAudit = SemanticAuditor.audit(session.root, session.chronicle, AegisMissionBlok.definition.theme)
        assertTrue(darkAudit.passed, "Dark mode audit failed: ${darkAudit.violations}")

        session.dispatch(AegisIntent.ToggleTheme)
        val lightAudit = SemanticAuditor.audit(session.root, session.chronicle, AegisMissionBlok.definition.theme)
        assertTrue(lightAudit.passed, "Light mode audit failed: ${lightAudit.violations}")
    }

    @Test
    fun simulatedGuardExplainsProductionBlockAndSpeculativeUnlock() {
        val session = BlokSession(AegisMissionBlok.definition)

        val prodExplain = session.explain("action.promote-production")
        assertTrue(prodExplain.found)
        assertTrue(prodExplain.disabled, "Production promotion should be auto-blocked initially")
        assertTrue(prodExplain.guardReason?.contains("production.quorum") == true)

        // Speculatively simulate unlocking Production without mutating live session
        val codec = AegisMissionBlok.intentCodec
        val sim = session.simulate(
            SimulateRequestDto(
                intents = listOf(
                    AegisIntent.ToggleSafetyGate(SafetyGate.SpecFuzzer),
                    AegisIntent.ToggleSafetyGate(SafetyGate.CanarySlo),
                    AegisIntent.CompleteVerification("ws-oklch"),
                    AegisIntent.CompleteVerification("ws-subgrid"),
                ).map { DispatchRequestDto(codec.intentName(it), codec.encodePayload(it)) },
            ),
        )
        assertTrue(sim.allAccepted)
        assertTrue("action.promote-production" in sim.semanticDiff.newlyUnlockedActions)
        assertTrue(sim.auditPassedAfter)
        assertEquals(0L, session.chronicle.currentRevision.value, "Live revision must remain 0 after speculative simulation")
        assertFalse(session.chronicle.readNow { session.store.specFuzzerPassed.value })
    }

    @Test
    fun chaosExplorerProves100Timelines2000StepsWithZeroViolations() {
        val session = BlokSession(AegisMissionBlok.definition)
        val report = session.runChaos(ChaosRequestDto(timelines = 100, stepsPerTimeline = 20, seed = 20261207L))
        assertTrue(report.passed, "ChaosExplorer failed: ${report.failure}")
        assertEquals(100, report.timelinesExplored)
        assertEquals(2000, report.totalStepsExecuted)
        assertTrue(report.acceptedIntents > 0)
        assertTrue(report.guardRejectedIntents > 0)
    }
}
