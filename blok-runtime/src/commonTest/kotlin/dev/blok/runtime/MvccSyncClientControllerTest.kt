@file:OptIn(BlokInternal::class)

package dev.blok.runtime

import dev.blok.BlokInternal
import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.CoalescePolicy
import dev.blok.chronicle.InvariantVerdict
import dev.blok.chronicle.InvariantViolation
import dev.blok.chronicle.NodeId
import dev.blok.chronicle.constSignal
import dev.blok.runtime.sync.IntentAuthority
import dev.blok.runtime.sync.MvccSyncClientController
import dev.blok.runtime.sync.SyncEnvelope
import dev.blok.spec.AutoIntentCodec
import dev.blok.spec.BlokDefinition
import dev.blok.spec.BlokStore
import dev.blok.spec.IntentDescriptor
import dev.blok.style.ThemeMode
import dev.blok.style.ThemeSpec
import dev.blok.topology.PrimitiveElementNode
import kotlinx.serialization.Serializable
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@Serializable
private sealed interface SyncTestIntent {
    @Serializable
    data object ToggleTheme : SyncTestIntent

    @Serializable
    data class SetSearch(val query: String) : SyncTestIntent

    @Serializable
    data class AddTokens(val delta: Int) : SyncTestIntent

    @Serializable
    data class SetCap(val cap: Int) : SyncTestIntent
}

private class SyncTestStore(chronicle: Chronicle) : BlokStore(chronicle, "sync") {
    val theme by serializedCell(ThemeMode.Dark, "Theme")
    val search by serializedCell("", "Search")
    val tokens by serializedCell(20, "Tokens")
    val cap by serializedCell(100, "Cap")
}

private fun syncTestAuthority(intent: SyncTestIntent): IntentAuthority = when (intent) {
    SyncTestIntent.ToggleTheme,
    is SyncTestIntent.SetSearch,
    -> IntentAuthority.Local

    is SyncTestIntent.AddTokens,
    is SyncTestIntent.SetCap,
    -> IntentAuthority.Authoritative
}

private fun createSyncTestDefinition(): BlokDefinition<SyncTestStore, SyncTestIntent, Unit> {
    val codec = AutoIntentCodec(SyncTestIntent.serializer())
    return BlokDefinition(
        id = "blok.sync.test",
        description = "Full-stack MVCC sync controller test blok",
        theme = ThemeSpec.synthesize(),
        intentCodec = codec,
        createStore = { SyncTestStore(it) },
        intentDescriptors = listOf(
            IntentDescriptor("ToggleTheme", "Toggle theme") { listOf(SyncTestIntent.ToggleTheme) },
            IntentDescriptor("SetSearch", "Update search") { listOf(SyncTestIntent.SetSearch("alpha")) },
            IntentDescriptor("AddTokens", "Add tokens") { listOf(SyncTestIntent.AddTokens(10)) },
            IntentDescriptor("SetCap", "Update cap") { listOf(SyncTestIntent.SetCap(120)) },
        ),
        registerInvariants = { chronicle, store ->
            chronicle.registerInvariant("tokens.cap", "Tokens must remain in 0..cap") {
                val t = store.tokens.value
                val c = store.cap.value
                if (t < 0 || t > c) InvariantVerdict.Fail("Tokens $t out of bounds 0..$c")
                else InvariantVerdict.Pass
            }
        },
        transition = { store, intent ->
            when (intent) {
                SyncTestIntent.ToggleTheme -> store.theme.update {
                    if (it == ThemeMode.Dark) ThemeMode.Light else ThemeMode.Dark
                }
                is SyncTestIntent.SetSearch -> store.search.set(intent.query)
                is SyncTestIntent.AddTokens -> store.tokens.update { it + intent.delta }
                is SyncTestIntent.SetCap -> store.cap.set(intent.cap)
            }
            emptyList()
        },
        titleSignal = { constSignal("Sync Test") },
        themeModeSignal = { it.theme },
        coalescePolicy = { intent ->
            if (intent is SyncTestIntent.SetSearch) CoalescePolicy("sync.search", 10_000L) else null
        },
        buildTopology = { store ->
            addNode(
                PrimitiveElementNode(
                    id = NodeId("btn.add"),
                    tag = "button",
                    text = constSignal("Add 10"),
                    accessibleLabel = "Add 10 tokens",
                    interactive = true,
                    onClick = { SyncTestIntent.AddTokens(10) },
                ),
            )
            addNode(
                PrimitiveElementNode(
                    id = NodeId("btn.theme"),
                    tag = "button",
                    text = constSignal("Toggle Theme"),
                    accessibleLabel = "Toggle Theme",
                    interactive = true,
                    onClick = { SyncTestIntent.ToggleTheme },
                ),
            )
            addNode(
                PrimitiveElementNode(
                    id = NodeId("input.search"),
                    tag = "input",
                    inputValue = store.search,
                    accessibleLabel = "Search",
                    interactive = true,
                    onInput = { SyncTestIntent.SetSearch(it) },
                ),
            )
        },
    )
}

class MvccSyncClientControllerTest {

    @Test
    fun interactiveDispatcherRoutesTriggerAndInputThroughSyncPipeline() {
        val def = createSyncTestDefinition()
        val session = BlokSession(def)
        val sent = mutableListOf<SyncEnvelope.ClientIntent>()
        val controller = MvccSyncClientController(
            session = session,
            sessionId = "tab-1",
            authorityClassifier = ::syncTestAuthority,
            sendClientIntent = { sent.add(it) },
        )
        controller.attachToSession()

        // Local interactive click & input commit locally at 0ms without emitting ClientIntent
        assertTrue(session.triggerNode("btn.theme").accepted)
        assertTrue(session.inputNode("input.search", "oklch").accepted)
        assertEquals(0, sent.size)
        assertEquals(0, controller.pendingCommits.size)
        assertEquals(ThemeMode.Light, session.chronicle.readNow { session.store.theme.value })
        assertEquals("oklch", session.chronicle.readNow { session.store.search.value })

        // Authoritative interactive click commits optimistically AND transmits ClientIntent
        assertTrue(session.triggerNode("btn.add").accepted)
        assertEquals(1, sent.size)
        assertEquals("AddTokens", sent.single().intentName)
        assertEquals(1, controller.pendingCommits.size)
        assertEquals("Pending", controller.syncStatus)
        assertEquals(30, session.chronicle.readNow { session.store.tokens.value })

        // Detaching restores direct dispatch (no further ClientIntent emissions)
        controller.detachFromSession()
        assertTrue(session.dispatchInteractive(SyncTestIntent.AddTokens(5)).accepted)
        assertEquals(1, sent.size)
        assertEquals(35, session.chronicle.readNow { session.store.tokens.value })
    }

    @Test
    fun initialSyncHydratesChronicleCellsAndRebasesPreConnectLocalIntents() {
        val def = createSyncTestDefinition()
        val server = BlokSession(def)
        assertTrue(server.dispatch(SyncTestIntent.SetCap(150)).accepted)
        assertTrue(server.dispatch(SyncTestIntent.AddTokens(40)).accepted)
        val serverSnapshot = server.chronicle.exportSerializedSnapshot()
        assertEquals(2L, server.chronicle.currentRevision.value)

        val client = BlokSession(def)
        var observedTokens = -1
        val handle = client.chronicle.subscribeBinding("test.obs") {
            observedTokens = client.store.tokens.value
        }
        assertEquals(20, observedTokens)

        val controller = MvccSyncClientController(
            session = client,
            sessionId = "tab-hydrate",
            authorityClassifier = ::syncTestAuthority,
        )
        // Local UI interaction performed before WebSocket InitialSync arrives
        assertTrue(controller.dispatchWithSync(SyncTestIntent.ToggleTheme).accepted)
        assertEquals(ThemeMode.Light, client.chronicle.readNow { client.store.theme.value })

        controller.handleEnvelope(
            SyncEnvelope.InitialSync(
                canonicalRevision = server.chronicle.currentRevision.value,
                cellValuesJson = serverSnapshot,
            ),
        )

        // Authoritative server cells hydrated AND reactive bindings updated
        assertEquals(60, observedTokens)
        assertEquals(60, client.chronicle.readNow { client.store.tokens.value })
        assertEquals(150, client.chronicle.readNow { client.store.cap.value })
        // Pre-connect local intent rebased cleanly on top of canonical state
        assertEquals(ThemeMode.Light, client.chronicle.readNow { client.store.theme.value })
        assertEquals("Synced", controller.syncStatus)
        assertEquals(2L, controller.lastCanonicalRevision)
        handle.dispose()
    }

    @Test
    fun serverRollbackWithCanonicalCellsRebasesLocalAndRemainingPendingIntents() {
        val def = createSyncTestDefinition()
        val server = BlokSession(def)
        val client = BlokSession(def)
        val sent = mutableListOf<SyncEnvelope.ClientIntent>()
        val controller = MvccSyncClientController(
            session = client,
            sessionId = "tab-rebase",
            authorityClassifier = ::syncTestAuthority,
            sendClientIntent = { sent.add(it) },
        )
        controller.attachToSession()
        controller.handleEnvelope(
            SyncEnvelope.InitialSync(
                canonicalRevision = 0L,
                cellValuesJson = server.chronicle.exportSerializedSnapshot(),
            ),
        )

        // Interleave Local -> Authoritative (tx1) -> Local -> Authoritative (tx2)
        assertTrue(client.dispatchInteractive(SyncTestIntent.ToggleTheme).accepted) // Local: Dark -> Light
        assertTrue(client.dispatchInteractive(SyncTestIntent.AddTokens(15)).accepted) // tx1: 20 -> 35
        assertTrue(client.dispatchInteractive(SyncTestIntent.SetSearch("mvcc")).accepted) // Local: "" -> "mvcc"
        assertTrue(client.dispatchInteractive(SyncTestIntent.AddTokens(10)).accepted) // tx2: 35 -> 45

        assertEquals(2, sent.size)
        val tx1 = sent[0]
        val tx2 = sent[1]
        assertEquals(45, client.chronicle.readNow { client.store.tokens.value })
        assertEquals(2, controller.pendingCommits.size)

        // Server rejects tx1 with its canonical snapshot (tokens=20, cap=100, theme=Dark, search="")
        controller.handleEnvelope(
            SyncEnvelope.ServerRollback(
                txId = tx1.txId,
                canonicalRevision = 0L,
                violations = listOf(
                    InvariantViolation("server.policy", "Rejected by authoritative policy", "Quota locked"),
                ),
                canonicalCellsJson = server.chronicle.exportSerializedSnapshot(),
            ),
        )

        // tx1 (+15) is undone, BOTH local intents preserved, AND pending tx2 (+10) re-applied!
        assertEquals(30, client.chronicle.readNow { client.store.tokens.value })
        assertEquals(ThemeMode.Light, client.chronicle.readNow { client.store.theme.value })
        assertEquals("mvcc", client.chronicle.readNow { client.store.search.value })
        assertEquals(listOf(tx2.txId), controller.pendingCommits.map { it.txId })
        assertEquals("Pending", controller.syncStatus)

        // Server now accepts tx2 -> client acknowledges without double-applying +10
        controller.handleEnvelope(
            SyncEnvelope.ServerCommit(
                txId = tx2.txId,
                canonicalRevision = 1L,
                intentName = tx2.intentName,
                payloadJson = tx2.payloadJson,
            ),
        )
        assertEquals(30, client.chronicle.readNow { client.store.tokens.value })
        assertTrue(controller.pendingCommits.isEmpty())
        assertEquals("Synced", controller.syncStatus)
    }

    @Test
    fun serverRollbackWithoutCanonicalCellsRewindsViaTimeTravelAndReplaysTail() {
        val def = createSyncTestDefinition()
        val client = BlokSession(def)
        val sent = mutableListOf<SyncEnvelope.ClientIntent>()
        val controller = MvccSyncClientController(
            session = client,
            sessionId = "tab-fallback",
            authorityClassifier = ::syncTestAuthority,
            sendClientIntent = { sent.add(it) },
        )
        controller.onConnected()

        assertTrue(controller.dispatchWithSync(SyncTestIntent.ToggleTheme).accepted) // rev 1 (Local before tx1)
        assertTrue(controller.dispatchWithSync(SyncTestIntent.AddTokens(25)).accepted) // rev 2 (tx1)
        assertTrue(controller.dispatchWithSync(SyncTestIntent.SetSearch("delta")).accepted) // rev 3 (Local after tx1)
        assertTrue(controller.dispatchWithSync(SyncTestIntent.AddTokens(5)).accepted) // rev 4 (tx2 after tx1)

        val tx1 = sent[0]
        val tx2 = sent[1]
        assertEquals(50, client.chronicle.readNow { client.store.tokens.value })

        // Rollback with empty canonicalCellsJson -> time-travels to tx1.baseRevision (rev 1) and replays tail
        controller.handleEnvelope(
            SyncEnvelope.ServerRollback(
                txId = tx1.txId,
                canonicalRevision = 0L,
                violations = listOf(InvariantViolation("test", "desc", "rejected")),
                canonicalCellsJson = emptyMap(),
            ),
        )

        assertEquals(25, client.chronicle.readNow { client.store.tokens.value })
        assertEquals(ThemeMode.Light, client.chronicle.readNow { client.store.theme.value })
        assertEquals("delta", client.chronicle.readNow { client.store.search.value })
        assertEquals(listOf(tx2.txId), controller.pendingCommits.map { it.txId })
    }

    @Test
    fun peerServerCommitAppliesOnceAndCoalescedLocalIntentsStayBounded() {
        val def = createSyncTestDefinition()
        val client = BlokSession(def)
        val controller = MvccSyncClientController(
            session = client,
            sessionId = "tab-peer",
            authorityClassifier = ::syncTestAuthority,
        )
        controller.onConnected()

        // Coalesced typing updates journal in place
        controller.dispatchWithSync(SyncTestIntent.SetSearch("a"))
        controller.dispatchWithSync(SyncTestIntent.SetSearch("ae"))
        controller.dispatchWithSync(SyncTestIntent.SetSearch("aegis"))
        assertEquals(1, controller.trackedLocalIntentCount)

        // Incoming peer commit from another tab applies to local Chronicle
        val peerPayload = def.intentCodec.encodePayload(SyncTestIntent.AddTokens(12))
        controller.handleEnvelope(
            SyncEnvelope.ServerCommit(
                txId = "tx-other-tab-1",
                canonicalRevision = 1L,
                intentName = "AddTokens",
                payloadJson = peerPayload,
            ),
        )
        assertEquals(32, client.chronicle.readNow { client.store.tokens.value })
        assertEquals("Synced", controller.syncStatus)

        // Duplicate/late commit with our own tab prefix does not double-apply
        controller.handleEnvelope(
            SyncEnvelope.ServerCommit(
                txId = "tx-tab-peer-999",
                canonicalRevision = 2L,
                intentName = "AddTokens",
                payloadJson = peerPayload,
            ),
        )
        assertEquals(32, client.chronicle.readNow { client.store.tokens.value })
    }
}
