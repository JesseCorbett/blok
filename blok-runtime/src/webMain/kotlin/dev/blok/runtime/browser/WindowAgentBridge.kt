package dev.blok.runtime.browser

import dev.blok.runtime.AgentSnapshot
import dev.blok.runtime.BlokSession
import dev.blok.runtime.ChaosRequestDto
import dev.blok.runtime.DispatchRequestDto
import dev.blok.runtime.SimulateRequestDto
import dev.blok.runtime.WsBridgeRequest
import dev.blok.runtime.WsBridgeResponse
import dev.blok.runtime.dom.WindowAgentApiCallbacks
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.w3c.dom.WebSocket

/**
 * Exposes `window.__BLOK_AGENT__` inside the browser runtime AND connects over WebSocket
 * to `/agent/ws` so external coding agents & Ktor HTTP endpoints can inspect, explain,
 * speculatively fork, time-travel, and dispatch intents directly against the live browser tab.
 */
class WindowAgentBridge<Store, I : Any, E : Any>(
    private val session: BlokSession<Store, I, E>,
    private val hud: AgentCortexHud<Store, I, E>? = null,
    private val json: Json = Json { encodeDefaults = true; ignoreUnknownKeys = true },
    private val dom: BrowserDomAdapter = platformDomAdapter(),
) {
    private val resolvedEndpoint: Pair<String, String> = dom.resolveSessionIdAndWsUrl("/agent/ws")
    private val sessionId: String get() = resolvedEndpoint.first
    private val wsUrl: String get() = resolvedEndpoint.second
    private var socket: WebSocket? = null

    fun install() {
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
                    val res = session.dispatchEnvelope(DispatchRequestDto(intentName, payloadJson))
                    json.encodeToString(res)
                },
                clickNodeJson = { nodeId ->
                    json.encodeToString(session.triggerNode(nodeId))
                },
                inputNodeJson = { nodeId, value ->
                    json.encodeToString(session.inputNode(nodeId, value))
                },
                simulateJson = { intentsJson ->
                    val req = json.decodeFromString(SimulateRequestDto.serializer(), intentsJson)
                    json.encodeToString(session.simulate(req))
                },
                timeTravelJson = { revision ->
                    val snap = session.timeTravel(
                        revision = revision.toLong(),
                        source = "browser-live",
                        sessionId = sessionId,
                        measuredTargets = dom.measureInteractiveTargets(),
                    )
                    json.encodeToString(snap)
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

    private fun captureSnapshot(): AgentSnapshot {
        return session.snapshot(
            source = "browser-live",
            sessionId = sessionId,
            measuredTargets = dom.measureInteractiveTargets(),
        )
    }

    private fun connectWebSocket() {
        if (wsUrl.isBlank()) return
        try {
            val ws = WebSocket(wsUrl)
            socket = ws
            ws.onmessage = { event ->
                val raw = dom.extractMessageText(event)
                if (raw != null) {
                    val reply = handleBridgeMessage(raw)
                    ws.send(json.encodeToString(WsBridgeResponse.serializer(), reply))
                }
            }
            ws.onclose = {
                dom.scheduleTimeout(3000) { connectWebSocket() }
            }
        } catch (_: Throwable) {
            // Standalone offline mode; window.__BLOK_AGENT__ still works locally.
        }
    }

    private fun handleBridgeMessage(raw: String): WsBridgeResponse {
        return try {
            val req = json.decodeFromString(WsBridgeRequest.serializer(), raw)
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
}
