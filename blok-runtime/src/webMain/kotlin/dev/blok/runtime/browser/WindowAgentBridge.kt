@file:OptIn(BlokInternal::class)

package dev.blok.runtime.browser

import dev.blok.BlokInternal
import dev.blok.runtime.AgentSnapshot
import dev.blok.runtime.BlokSession
import dev.blok.runtime.ChaosRequestDto
import dev.blok.runtime.DispatchRequestDto
import dev.blok.runtime.DispatchResponseDto
import dev.blok.runtime.SimulateRequestDto
import dev.blok.runtime.WsBridgeRequest
import dev.blok.runtime.WsBridgeResponse
import dev.blok.runtime.dom.WindowAgentApiCallbacks
import dev.blok.runtime.flight.FlightRecorder
import dev.blok.runtime.flight.RuntimeMode
import dev.blok.runtime.sync.IntentAuthority
import dev.blok.runtime.sync.MvccSyncClientController
import dev.blok.runtime.sync.PendingServerCommit
import dev.blok.runtime.sync.SyncEnvelope
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.w3c.dom.WebSocket

/**
 * Exposes `window.__BLOK_AGENT__` inside the browser runtime and connects over WebSocket
 * to `/agent/ws` so external coding agents and Ktor HTTP endpoints can inspect, explain,
 * speculatively fork, time-travel, synchronize authoritative MVCC commits, and dispatch
 * intents directly against the live browser tab.
 *
 * @param Store Domain store type of [session].
 * @param I Typed intent union of [session].
 * @param E Typed async effect union of [session].
 * @param session Live [BlokSession] backed by this browser tab.
 * @param hud Optional docked [AgentCortexHud] notified of sync state changes and toggled via `window.__BLOK_AGENT__.toggleHud()`.
 * @param json JSON serializer used for agent protocol envelopes and MVCC sync messages.
 * @param dom Platform [BrowserDomAdapter] providing window API installation, target measurement, and timers.
 * @param authorityClassifier Classifies each dispatched intent as [IntentAuthority.Local] or [IntentAuthority.Authoritative].
 * @param runtimeMode Controls whether mutating agent RPCs are permitted ([RuntimeMode.Development]) or rejected ([RuntimeMode.Production]).
 * @param room Optional room/tenant identifier appended as `?room=<room>` to the `/agent/ws` URL when not already resolved from `window.location.search`.
 */
class WindowAgentBridge<Store, I : Any, E : Any>(
    private val session: BlokSession<Store, I, E>,
    private val hud: AgentCortexHud<Store, I, E>? = null,
    private val json: Json = Json { encodeDefaults = true; ignoreUnknownKeys = true },
    private val dom: BrowserDomAdapter = platformDomAdapter(),
    private val authorityClassifier: (I) -> IntentAuthority = { IntentAuthority.Local },
    private val runtimeMode: RuntimeMode = RuntimeMode.Development,
    private val room: String? = null,
) {
    private val resolvedEndpoint: Pair<String, String> = dom.resolveSessionIdAndWsUrl("/agent/ws")
    private val sessionId: String get() = resolvedEndpoint.first
    private val wsUrl: String = appendRoomIfNeeded(resolvedEndpoint.second, room)
    private var socket: WebSocket? = null

    private val syncController = MvccSyncClientController(
        session = session,
        sessionId = sessionId,
        authorityClassifier = authorityClassifier,
        sendClientIntent = { envelope -> sendEnvelopeOverSocket(envelope) },
        onStateChanged = { status, pendingCount ->
            hud?.updateSyncState(status, pendingCount, sessionId)
        },
        runWithTransition = { block ->
            dom.runWithViewTransition(enabled = true, domMutate = block)
        },
    )

    /**
     * Snapshot list of optimistic authoritative client transactions currently awaiting a
     * [SyncEnvelope.ServerCommit] or [SyncEnvelope.ServerRollback] from `/agent/ws`.
     */
    val pendingCommits: List<PendingServerCommit>
        get() = syncController.pendingCommits

    /**
     * Current synchronization status label (`"Local"`, `"Synced"`, or `"Pending"`).
     */
    val syncStatus: String
        get() = syncController.syncStatus

    /**
     * Installs [dispatchWithSync] as [session]'s interactive [dev.blok.runtime.IntentDispatcher],
     * attaches the `window.__BLOK_AGENT__` JavaScript API on the host window, updates the HUD sync
     * state, and opens the auto-reconnecting WebSocket connection to `/agent/ws`.
     */
    fun install() {
        syncController.attachToSession()
        hud?.updateSyncState(syncStatus, pendingCommits.size, sessionId)
        dom.installWindowAgentApi(
            WindowAgentApiCallbacks(
                sessionId = sessionId,
                snapshotJson = {
                    json.encodeToString(AgentSnapshot.serializer(), captureSnapshot())
                },
                explainJson = { nodeId ->
                    json.encodeToString(session.explain(nodeId))
                },
                dispatchJson = { intentName, payloadJson ->
                    if (runtimeMode == RuntimeMode.Production) {
                        productionDisabledJson("dispatch")
                    } else {
                        val res = session.dispatchEnvelope(DispatchRequestDto(intentName, payloadJson))
                        json.encodeToString(res)
                    }
                },
                clickNodeJson = { nodeId ->
                    if (runtimeMode == RuntimeMode.Production) {
                        productionDisabledJson("clickNode")
                    } else {
                        json.encodeToString(session.triggerNode(nodeId))
                    }
                },
                inputNodeJson = { nodeId, value ->
                    if (runtimeMode == RuntimeMode.Production) {
                        productionDisabledJson("inputNode")
                    } else {
                        json.encodeToString(session.inputNode(nodeId, value))
                    }
                },
                simulateJson = { intentsJson ->
                    val req = json.decodeFromString(SimulateRequestDto.serializer(), intentsJson)
                    json.encodeToString(session.simulate(req))
                },
                timeTravelJson = { revision ->
                    if (runtimeMode == RuntimeMode.Production) {
                        productionDisabledJson("timeTravel")
                    } else {
                        val snap = session.timeTravel(
                            revision = revision.toLong(),
                            source = "browser-live",
                            sessionId = sessionId,
                            measuredTargets = dom.measureInteractiveTargets(),
                        )
                        json.encodeToString(snap)
                    }
                },
                runChaosJson = { timelines, steps ->
                    val report = session.runChaos(ChaosRequestDto(timelines = timelines, stepsPerTimeline = steps))
                    json.encodeToString(report)
                },
                toggleHud = {
                    hud?.toggle()
                },
            ),
        )
        connectWebSocket()
    }

    /**
     * Dispatches [intent] with full-stack MVCC authority routing:
     * - [IntentAuthority.Local] intents execute locally at 0ms.
     * - [IntentAuthority.Authoritative] intents apply optimistically on the local [dev.blok.chronicle.Chronicle] at 0ms,
     *   enqueue a [PendingServerCommit], and forward [SyncEnvelope.ClientIntent] over `/agent/ws`
     *   when connected for canonical server commit or rollback.
     *
     * @param intent Typed domain intent to dispatch.
     * @return Immediate local [DispatchResponseDto] resulting from the local or optimistic commit.
     */
    fun dispatchWithSync(intent: I): DispatchResponseDto =
        syncController.dispatchWithSync(intent)

    /**
     * Exports the session's MVCC revision log as a deterministic [FlightRecorder] JSON trace.
     *
     * Permitted in both [RuntimeMode.Development] and [RuntimeMode.Production].
     *
     * @return Pretty-printed JSON representation of the exported [dev.blok.runtime.flight.FlightTrace].
     */
    fun exportFlightRecorderJson(): String = FlightRecorder.exportJson(session)

    private fun captureSnapshot(): AgentSnapshot {
        return session.snapshot(
            source = "browser-live",
            sessionId = sessionId,
            measuredTargets = dom.measureInteractiveTargets(),
        )
    }

    private fun sendEnvelopeOverSocket(envelope: SyncEnvelope) {
        val ws = socket
        if (ws != null && ws.readyState.toInt() == 1) {
            try {
                ws.send(json.encodeToString(SyncEnvelope.serializer(), envelope))
            } catch (_: Throwable) {
                // Socket may close concurrently; reconnect flow will resync.
            }
        }
    }

    private fun connectWebSocket() {
        if (wsUrl.isBlank()) return
        try {
            val ws = WebSocket(wsUrl)
            socket = ws
            ws.onopen = {
                syncController.onConnected()
            }
            ws.onmessage = { event ->
                val raw = dom.extractMessageText(event)
                if (raw != null) {
                    val syncEnvelope = tryDecodeSyncEnvelope(raw)
                    if (syncEnvelope != null) {
                        syncController.handleEnvelope(syncEnvelope)
                    } else {
                        val reply = handleBridgeMessage(raw)
                        ws.send(json.encodeToString(WsBridgeResponse.serializer(), reply))
                    }
                }
            }
            ws.onclose = {
                if (socket === ws) {
                    socket = null
                }
                syncController.onDisconnected()
                dom.scheduleTimeout(3000) { connectWebSocket() }
            }
        } catch (_: Throwable) {
            // Standalone offline mode; window.__BLOK_AGENT__ still works locally.
        }
    }

    private fun tryDecodeSyncEnvelope(raw: String): SyncEnvelope? {
        val obj = runCatching { json.parseToJsonElement(raw) as? JsonObject }.getOrNull() ?: return null
        if (!obj.containsKey("type") || obj.containsKey("requestId")) return null
        return runCatching { json.decodeFromString(SyncEnvelope.serializer(), raw) }.getOrNull()
    }

    private fun appendRoomIfNeeded(baseUrl: String, explicitRoom: String?): String {
        val cleanRoom = explicitRoom?.trim()?.takeIf { it.isNotBlank() } ?: return baseUrl
        if (baseUrl.isBlank()) return baseUrl
        if (baseUrl.contains("?room=") || baseUrl.contains("&room=")) return baseUrl
        val sep = if (baseUrl.contains('?')) '&' else '?'
        return "$baseUrl${sep}room=$cleanRoom"
    }

    private fun handleBridgeMessage(raw: String): WsBridgeResponse {
        return try {
            val req = json.decodeFromString(WsBridgeRequest.serializer(), raw)
            if (runtimeMode == RuntimeMode.Production && (req.op == "dispatch" || req.op == "time-travel")) {
                return WsBridgeResponse(
                    requestId = req.requestId,
                    ok = false,
                    payloadJson = "{}",
                    error = "Mutating Agent Cortex op '${req.op}' is disabled in Production mode",
                )
            }
            val payload = when (req.op) {
                "snapshot" -> json.encodeToString(captureSnapshot())
                "explain" -> json.encodeToString(session.explain(req.nodeId ?: ""))
                "dispatch" -> {
                    val d = req.dispatch ?: error("Missing dispatch payload")
                    var responseJson = ""
                    dom.runWithViewTransition(enabled = true) {
                        responseJson = json.encodeToString(session.dispatchEnvelope(d))
                    }
                    responseJson
                }
                "simulate" -> {
                    val sim = req.simulate ?: error("Missing simulate payload")
                    json.encodeToString(session.simulate(sim))
                }
                "time-travel" -> {
                    val tt = req.timeTravel ?: error("Missing timeTravel payload")
                    var snapJson = ""
                    dom.runWithViewTransition(enabled = true) {
                        snapJson = json.encodeToString(
                            session.timeTravel(
                                revision = tt.revision,
                                source = "browser-live",
                                sessionId = sessionId,
                                measuredTargets = dom.measureInteractiveTargets(),
                            ),
                        )
                    }
                    snapJson
                }
                "chaos" -> {
                    val ch = req.chaos ?: ChaosRequestDto()
                    json.encodeToString(session.runChaos(ch))
                }
                else -> error("Unknown Agent Cortex op: ${req.op}")
            }
            WsBridgeResponse(requestId = req.requestId, ok = true, payloadJson = payload)
        } catch (t: Throwable) {
            val reqId = runCatching {
                json.decodeFromString(WsBridgeRequest.serializer(), raw).requestId
            }.getOrDefault("unknown")
            WsBridgeResponse(requestId = reqId, ok = false, payloadJson = "{}", error = t.message ?: t.toString())
        }
    }

    private fun productionDisabledJson(rpcName: String): String {
        return json.encodeToString(
            JsonObject.serializer(),
            buildJsonObject {
                put("accepted", false)
                put("disabled", true)
                put("runtimeMode", "Production")
                put("error", "window.__BLOK_AGENT__.$rpcName is disabled in Production mode")
            },
        )
    }
}
