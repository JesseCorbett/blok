package dev.blok.runtime

import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.InvariantVerdict
import dev.blok.chronicle.constSignal
import dev.blok.spec.BlokDefinition
import dev.blok.spec.IntentDescriptor
import dev.blok.spec.JsonIntentCodec
import dev.blok.style.ThemeMode
import dev.blok.style.ThemeSpec
import dev.blok.style.Tone
import dev.blok.topology.section
import kotlinx.serialization.Serializable
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@Serializable
private sealed interface GateIntent {
    @Serializable
    data object ApproveGate : GateIntent

    @Serializable
    data object Deploy : GateIntent
}

private class GateStore(chronicle: Chronicle) {
    val approved = chronicle.cell("gate.approved", false, label = "Gate Approved")
    val deployed = chronicle.cell("release.deployed", false, label = "Deployed")
    val theme = chronicle.cell("ui.theme", ThemeMode.Dark, label = "Theme")
}

class BlokSessionTest {

    @Test
    fun speculativeSimulationRevealsNewlyUnlockedActionWithoutMutatingLiveState() {
        val codec = JsonIntentCodec(
            serializer = GateIntent.serializer(),
            nameOf = {
                when (it) {
                    GateIntent.ApproveGate -> "ApproveGate"
                    GateIntent.Deploy -> "Deploy"
                }
            },
        )
        val def = BlokDefinition<GateStore, GateIntent, Unit>(
            id = "blok.gate.test",
            description = "Gate release test",
            theme = ThemeSpec.synthesize(),
            intentCodec = codec,
            createStore = { GateStore(it) },
            intentDescriptors = listOf(
                IntentDescriptor("ApproveGate", "Approve") { listOf(GateIntent.ApproveGate) },
                IntentDescriptor("Deploy", "Deploy") { listOf(GateIntent.Deploy) },
            ),
            registerInvariants = { chronicle, store ->
                chronicle.registerInvariant("gate.required", "Must approve gate before deploying") {
                    if (store.deployed.value && !store.approved.value) {
                        InvariantVerdict.Fail("Cannot deploy while gate.approved is false")
                    } else {
                        InvariantVerdict.Pass
                    }
                }
            },
            transition = { store, intent ->
                when (intent) {
                    GateIntent.ApproveGate -> store.approved.set(true)
                    GateIntent.Deploy -> store.deployed.set(true)
                }
                emptyList()
            },
            titleSignal = { constSignal("Gate Test") },
            themeModeSignal = { it.theme },
            buildTopology = {
                main(title = constSignal("Gate Control")) {
                    section("sec.release", "Release") {
                        actionTrigger("btn.approve", "Approve Gate", tone = Tone.Success) { GateIntent.ApproveGate }
                        actionTrigger("btn.deploy", "Deploy Release", tone = Tone.Accent) { GateIntent.Deploy }
                    }
                }
            },
        )

        val session = BlokSession(def)

        // Initially btn.deploy is blocked by SimulatedGuard
        val expBefore = session.explain("btn.deploy")
        assertTrue(expBefore.found)
        assertTrue(expBefore.disabled)
        assertTrue(expBefore.guardReason?.contains("gate.required") == true)

        // Speculatively simulate ApproveGate -> must show btn.deploy newly unlocked while leaving live revision at 0!
        val sim = session.simulate(
            SimulateRequestDto(
                intents = listOf(
                    DispatchRequestDto(
                        intentName = "ApproveGate",
                        payloadJson = codec.encodePayload(GateIntent.ApproveGate),
                    ),
                ),
            ),
        )
        assertTrue(sim.allAccepted)
        assertTrue("btn.deploy" in sim.semanticDiff.newlyUnlockedActions)
        assertEquals(0L, session.chronicle.currentRevision.value, "Speculative simulation must NOT mutate live revision")
        assertFalse(session.chronicle.readNow { session.store.approved.value })
    }
}
