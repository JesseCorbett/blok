@file:OptIn(BlokInternal::class)

package dev.blok.runtime

import dev.blok.BlokInternal
import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.InvariantVerdict
import dev.blok.chronicle.constSignal
import dev.blok.spec.BlokDefinition
import dev.blok.spec.IntentDescriptor
import dev.blok.spec.JsonIntentCodec
import dev.blok.style.ThemeMode
import dev.blok.style.ThemeSpec
import dev.blok.style.Tone
import dev.blok.chronicle.NodeId
import dev.blok.topology.ConditionalNode
import dev.blok.topology.PrimitiveElementNode
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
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
                addNode(
                    PrimitiveElementNode(
                        id = NodeId("btn.approve"),
                        tag = "button",
                        text = constSignal("Approve Gate"),
                        accessibleLabel = "Approve Gate",
                        interactive = true,
                        guard = guardFor("btn.approve") { GateIntent.ApproveGate },
                        onClick = { GateIntent.ApproveGate },
                    ),
                )
                addNode(
                    PrimitiveElementNode(
                        id = NodeId("btn.deploy"),
                        tag = "button",
                        text = constSignal("Deploy Release"),
                        accessibleLabel = "Deploy Release",
                        interactive = true,
                        guard = guardFor("btn.deploy") { GateIntent.Deploy },
                        onClick = { GateIntent.Deploy },
                    ),
                )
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

    @Test
    fun conditionalNodeDefaultsToLazyAndSnapshotTracksSessionAndTargets() {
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
            id = "blok.cond.test",
            description = "Conditional and snapshot metadata test",
            theme = ThemeSpec.synthesize(),
            intentCodec = codec,
            createStore = { GateStore(it) },
            intentDescriptors = listOf(
                IntentDescriptor("ApproveGate", "Approve") { listOf(GateIntent.ApproveGate) },
                IntentDescriptor("Deploy", "Deploy") { listOf(GateIntent.Deploy) },
            ),
            registerInvariants = { _, _ -> },
            transition = { store, intent ->
                when (intent) {
                    GateIntent.ApproveGate -> store.approved.set(true)
                    GateIntent.Deploy -> store.deployed.set(true)
                }
                emptyList()
            },
            titleSignal = { constSignal("Cond Test") },
            themeModeSignal = { it.theme },
            buildTopology = { store ->
                addNode(
                    PrimitiveElementNode(
                        id = NodeId("sec.main"),
                        tag = "section",
                        children = buildChildNodes {
                            whenTrue("cond.lazy", store.approved) {
                                addNode(
                                    PrimitiveElementNode(
                                        id = NodeId("btn.deploy"),
                                        tag = "button",
                                        text = constSignal("Deploy"),
                                        accessibleLabel = "Deploy",
                                        interactive = true,
                                        guard = guardFor("btn.deploy") { GateIntent.Deploy },
                                        onClick = { GateIntent.Deploy },
                                    ),
                                )
                            }
                            whenTrue("cond.keep", store.approved, keepAlive = true) {
                                addNode(PrimitiveElementNode(NodeId("txt.kept"), tag = "p", text = constSignal("Kept alive")))
                            }
                        },
                    ),
                )
            },
        )

        val session = BlokSession(def)
        val section = assertIs<PrimitiveElementNode>(session.root.children.single())
        val lazyNode = assertIs<ConditionalNode>(section.children[0])
        val keepAliveNode = assertIs<ConditionalNode>(section.children[1])

        assertFalse(lazyNode.keepAlive, "ConditionalNode should default to keepAlive = false")
        assertTrue(keepAliveNode.keepAlive, "ConditionalNode should preserve keepAlive = true when specified")

        val defaultSnap = session.snapshot()
        assertEquals("default", defaultSnap.sessionId)
        assertTrue(defaultSnap.measuredTargets.isEmpty())
        assertFalse(session.explain("btn.deploy").found, "Lazy conditional children are hidden when condition is false")

        session.dispatch(GateIntent.ApproveGate)
        assertTrue(session.explain("btn.deploy").found, "Lazy conditional children appear once condition becomes true")

        val browserSnap = session.snapshot(
            source = "browser-live",
            sessionId = "tab-abc123",
            measuredTargets = mapOf("btn.deploy" to TargetRectDto(width = 132.5, height = 40.0)),
        )
        assertEquals("tab-abc123", browserSnap.sessionId)
        assertEquals(TargetRectDto(132.5, 40.0), browserSnap.measuredTargets["btn.deploy"])
        assertTrue(browserSnap.audit.passed)

        val undersizedSnap = session.snapshot(
            source = "browser-live",
            sessionId = "tab-abc123",
            measuredTargets = mapOf("btn.deploy" to TargetRectDto(width = 20.0, height = 20.0)),
        )
        assertFalse(undersizedSnap.audit.passed)
        assertTrue(undersizedSnap.audit.violations.any { it.ruleId == "visual.target-size" && it.nodeId == "btn.deploy" })

        val wireJson = Json { encodeDefaults = true; ignoreUnknownKeys = true }
        val decoded = wireJson.decodeFromString(
            AgentSnapshot.serializer(),
            wireJson.encodeToString(AgentSnapshot.serializer(), browserSnap),
        )
        assertEquals("tab-abc123", decoded.sessionId)
        assertEquals(TargetRectDto(132.5, 40.0), decoded.measuredTargets["btn.deploy"])

        val sessionInfo = BrowserSessionInfoDto(sessionId = "tab-abc123", connectedAtMs = 1700000000000L)
        assertEquals("browser", sessionInfo.userAgent)
    }
}
