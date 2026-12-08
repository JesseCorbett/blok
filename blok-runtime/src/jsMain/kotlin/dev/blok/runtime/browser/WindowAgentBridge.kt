package dev.blok.runtime.browser

import dev.blok.runtime.AgentSnapshot
import dev.blok.runtime.BlokSession
import dev.blok.runtime.ChaosRequestDto
import dev.blok.runtime.DispatchRequestDto
import dev.blok.runtime.SimulateRequestDto
import dev.blok.runtime.TargetRectDto
import dev.blok.runtime.WsBridgeRequest
import dev.blok.runtime.WsBridgeResponse
import kotlinx.browser.document
import kotlinx.browser.window
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.w3c.dom.Element
import org.w3c.dom.WebSocket
import kotlin.random.Random

/**
 * Exposes `window.__BLOK_AGENT__` inside the browser runtime AND connects over WebSocket
 * to `/agent/ws` so external coding agents & Ktor HTTP endpoints can inspect, explain,
 * speculatively fork, time-travel, and dispatch intents directly against the live browser tab.
 */
class WindowAgentBridge<Store, I : Any, E : Any>(
    private val session: BlokSession<Store, I, E>,
    private val hud: AgentCortexHud<Store, I, E>? = null,
    private val json: Json = Json { encodeDefaults = true; ignoreUnknownKeys = true },
) {
    private val sessionId: String = generateSessionId()
    private var socket: WebSocket? = null

    fun install() {
        val api: dynamic = js("({})")
        api.sessionId = sessionId
        api.snapshotJson = {
            json.encodeToString(AgentSnapshot.serializer(), captureSnapshot())
        }
        api.snapshot = {
            JSON.parse<dynamic>(api.snapshotJson() as String)
        }
        api.explainJson = { nodeId: String ->
            json.encodeToString(session.explain(nodeId))
        }
        api.explain = { nodeId: String ->
            JSON.parse<dynamic>(api.explainJson(nodeId) as String)
        }
        api.dispatchJson = { intentName: String, payloadJson: String ->
            val res = session.dispatchEnvelope(DispatchRequestDto(intentName, payloadJson))
            json.encodeToString(res)
        }
        api.clickNode = { nodeId: String ->
            val res = session.triggerNode(nodeId)
            JSON.parse<dynamic>(json.encodeToString(res))
        }
        api.inputNode = { nodeId: String, value: String ->
            val res = session.inputNode(nodeId, value)
            JSON.parse<dynamic>(json.encodeToString(res))
        }
        api.simulateJson = { intentsJson: String ->
            val req = json.decodeFromString(SimulateRequestDto.serializer(), intentsJson)
            json.encodeToString(session.simulate(req))
        }
        api.timeTravel = { revision: Int ->
            val snap = session.timeTravel(
                revision = revision.toLong(),
                source = "browser-live",
                sessionId = sessionId,
                measuredTargets = measureInteractiveTargets(),
            )
            JSON.parse<dynamic>(json.encodeToString(snap))
        }
        api.runChaosJson = { timelines: Int, steps: Int ->
            val report = session.runChaos(ChaosRequestDto(timelines = timelines, stepsPerTimeline = steps))
            json.encodeToString(report)
        }
        api.toggleHud = {
            hud?.toggle()
        }

        val winDyn: dynamic = window
        winDyn.__BLOK_AGENT__ = api
        connectWebSocket()
    }

    private fun captureSnapshot(): AgentSnapshot {
        return session.snapshot(
            source = "browser-live",
            sessionId = sessionId,
            measuredTargets = measureInteractiveTargets(),
        )
    }

    private fun measureInteractiveTargets(): Map<String, TargetRectDto> {
        val result = linkedMapOf<String, TargetRectDto>()
        val nodes = document.querySelectorAll("[data-blok-node]")
        for (i in 0 until nodes.length) {
            val el = nodes.item(i) as? Element ?: continue
            val nodeId = el.getAttribute("data-blok-node")?.takeIf { it.isNotBlank() } ?: continue
            val control: Element? = when {
                el.matches("button, input, select, textarea") -> el
                el.classList.contains("blok-field") -> el.querySelector("input, select, textarea")
                else -> null
            }
            if (control != null) {
                val rect = control.getBoundingClientRect()
                if (rect.width > 0.0 || rect.height > 0.0) {
                    result[nodeId] = TargetRectDto(width = rect.width, height = rect.height)
                }
            }
        }
        return result
    }

    private fun generateSessionId(): String {
        val hasRandomUuid = js("typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function'") as Boolean
        if (hasRandomUuid) {
            return "tab-${(js("crypto.randomUUID()") as String).take(12)}"
        }
        val now = (js("Date.now()") as Double).toLong()
        val rand = Random.nextInt(100000, 999999)
        return "tab-$now-$rand"
    }

    private fun resolveAuthToken(): String? {
        val fromQuery = runCatching {
            val search = window.location.search
            if (search.isNotBlank()) {
                val params = js("new URLSearchParams(search)")
                (params.get("token") as? String)?.takeIf { it.isNotBlank() }
            } else {
                null
            }
        }.getOrNull()
        if (fromQuery != null) return fromQuery

        val fromMeta = runCatching {
            document.querySelector("meta[name='blok-agent-token']")
                ?.getAttribute("content")
                ?.takeIf { it.isNotBlank() }
        }.getOrNull()
        if (fromMeta != null) return fromMeta

        return runCatching {
            (window.localStorage.getItem("blok_agent_token")
                ?: window.localStorage.getItem("blok.agent.token"))
                ?.takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    private fun encodeQueryComponent(value: String): String = js("encodeURIComponent(value)") as String

    private fun connectWebSocket() {
        val protocol = if (window.location.protocol == "https:") "wss:" else "ws:"
        val host = window.location.host
        if (host.isBlank()) return
        val token = resolveAuthToken()
        val wsUrl = buildString {
            append("$protocol//$host/agent/ws?sessionId=${encodeQueryComponent(sessionId)}")
            if (token != null) {
                append("&token=${encodeQueryComponent(token)}")
            }
        }
        try {
            val ws = WebSocket(wsUrl)
            socket = ws
            ws.onmessage = { event ->
                val raw = event.data as? String
                if (raw != null) {
                    val reply = handleBridgeMessage(raw)
                    ws.send(json.encodeToString(WsBridgeResponse.serializer(), reply))
                }
            }
            ws.onclose = {
                window.setTimeout({ connectWebSocket() }, 3000)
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
                    ModernDomInterop.runWithViewTransition(enabled = true) {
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
                    ModernDomInterop.runWithViewTransition(enabled = true) {
                        snapJson = json.encodeToString(
                            session.timeTravel(
                                revision = tt.revision,
                                source = "browser-live",
                                sessionId = sessionId,
                                measuredTargets = measureInteractiveTargets(),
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
