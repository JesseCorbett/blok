package dev.blok.showcase.server

import dev.blok.chronicle.InvariantViolation
import dev.blok.runtime.AgentSnapshot
import dev.blok.runtime.BlokSession
import dev.blok.runtime.BrowserSessionInfoDto
import dev.blok.runtime.ChaosRequestDto
import dev.blok.runtime.DispatchRequestDto
import dev.blok.runtime.DispatchResponseDto
import dev.blok.runtime.NodeExplanationDto
import dev.blok.runtime.SimulateRequestDto
import dev.blok.runtime.SimulateResponseDto
import dev.blok.runtime.TimeTravelRequestDto
import dev.blok.runtime.WsBridgeRequest
import dev.blok.runtime.WsBridgeResponse
import dev.blok.runtime.flight.FlightRecorder
import dev.blok.runtime.mcp.McpServerCore
import dev.blok.runtime.sync.SyncEnvelope
import dev.blok.showcase.model.AegisEffect
import dev.blok.showcase.model.AegisIntent
import dev.blok.showcase.state.AegisStore
import dev.blok.spec.ChaosReport
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receive
import io.ktor.server.request.receiveText
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.websocket.webSocket
import io.ktor.websocket.CloseReason
import io.ktor.websocket.Frame
import io.ktor.websocket.WebSocketSession
import io.ktor.websocket.close
import io.ktor.websocket.readText
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

data class BrowserTabConnection(
    val sessionId: String,
    val socket: WebSocketSession,
    val connectedAtMs: Long,
    val userAgent: String,
)

/**
 * Shared hub tracking connected browser tabs over `/agent/ws` and proxying
 * Agent Control Plane / MCP operations to the live browser (falling back to the JVM twin).
 */
internal class AgentControlHub(
    val jvmTwin: BlokSession<AegisStore, AegisIntent, AegisEffect>,
    private val wireJson: Json,
) {
    val browserTabs = ConcurrentHashMap<String, BrowserTabConnection>()
    val pendingReplies = ConcurrentHashMap<String, CompletableDeferred<WsBridgeResponse>>()
    val reqCounter = AtomicLong(0L)

    fun nextRequestId(): String = "req-${reqCounter.incrementAndGet()}"

    suspend fun proxyToBrowserOrNull(request: WsBridgeRequest, sessionId: String? = null): WsBridgeResponse? {
        val target = if (!sessionId.isNullOrBlank()) {
            browserTabs[sessionId]
        } else {
            browserTabs.values.maxByOrNull { it.connectedAtMs }
        } ?: return null

        val deferred = CompletableDeferred<WsBridgeResponse>()
        pendingReplies[request.requestId] = deferred
        return try {
            target.socket.send(Frame.Text(wireJson.encodeToString(WsBridgeRequest.serializer(), request)))
            withTimeoutOrNull(2500L) { deferred.await() }
        } catch (_: Throwable) {
            null
        } finally {
            pendingReplies.remove(request.requestId)
        }
    }

    fun listBrowserSessions(): List<BrowserSessionInfoDto> =
        browserTabs.values
            .sortedBy { it.connectedAtMs }
            .map {
                BrowserSessionInfoDto(
                    sessionId = it.sessionId,
                    connectedAtMs = it.connectedAtMs,
                    userAgent = it.userAgent,
                )
            }

    fun createMcpCore(): McpServerCore<AegisStore, AegisIntent, AegisEffect> = McpServerCore(
        session = jvmTwin,
        listSessions = { listBrowserSessions() },
        snapshotProvider = { sessionId ->
            val bridged = proxyToBrowserOrNull(WsBridgeRequest(requestId = nextRequestId(), op = "snapshot"), sessionId)
            if (bridged != null && bridged.ok) {
                wireJson.decodeFromString(AgentSnapshot.serializer(), bridged.payloadJson)
            } else {
                jvmTwin.snapshot(source = "jvm-headless-twin")
            }
        },
        explainProvider = { nodeId, sessionId ->
            val bridged = proxyToBrowserOrNull(
                WsBridgeRequest(requestId = nextRequestId(), op = "explain", nodeId = nodeId),
                sessionId,
            )
            if (bridged != null && bridged.ok) {
                wireJson.decodeFromString(NodeExplanationDto.serializer(), bridged.payloadJson)
            } else {
                jvmTwin.explain(nodeId)
            }
        },
        simulateProvider = { req, sessionId ->
            val bridged = proxyToBrowserOrNull(
                WsBridgeRequest(requestId = nextRequestId(), op = "simulate", simulate = req),
                sessionId,
            )
            if (bridged != null && bridged.ok) {
                wireJson.decodeFromString(SimulateResponseDto.serializer(), bridged.payloadJson)
            } else {
                jvmTwin.simulate(req)
            }
        },
        dispatchProvider = { req, sessionId ->
            val bridged = proxyToBrowserOrNull(
                WsBridgeRequest(requestId = nextRequestId(), op = "dispatch", dispatch = req),
                sessionId,
            )
            if (bridged != null && bridged.ok) {
                runCatching { jvmTwin.dispatchEnvelope(req) }
                wireJson.decodeFromString(DispatchResponseDto.serializer(), bridged.payloadJson)
            } else {
                jvmTwin.dispatchEnvelope(req)
            }
        },
        timeTravelProvider = { rev, sessionId ->
            val bridged = proxyToBrowserOrNull(
                WsBridgeRequest(requestId = nextRequestId(), op = "time-travel", timeTravel = TimeTravelRequestDto(rev)),
                sessionId,
            )
            if (bridged != null && bridged.ok) {
                wireJson.decodeFromString(AgentSnapshot.serializer(), bridged.payloadJson)
            } else {
                jvmTwin.timeTravel(rev, source = "jvm-headless-twin")
            }
        },
        chaosProvider = { req, sessionId ->
            val bridged = proxyToBrowserOrNull(
                WsBridgeRequest(requestId = nextRequestId(), op = "chaos", chaos = req),
                sessionId,
            )
            if (bridged != null && bridged.ok) {
                wireJson.decodeFromString(ChaosReport.serializer(), bridged.payloadJson)
            } else {
                jvmTwin.runChaos(req)
            }
        },
        flightProvider = { _ ->
            FlightRecorder.exportJson(jvmTwin)
        },
    )
}

/**
 * Registers `/agent/ws` MVCC WebSocket sync, `/agent/...` Control Plane HTTP endpoints,
 * and `POST /mcp` JSON-RPC 2.0 endpoint.
 */
internal fun Route.registerAgentBridgeAndMcpRoutes(
    host: String,
    agentToken: String?,
    hub: AgentControlHub,
    wireJson: Json,
) {
    val jvmTwin = hub.jvmTwin
    val mcpCore = hub.createMcpCore()

    // Bi-directional WebSocket channel opened automatically by WindowAgentBridge in each browser tab.
    webSocket("/agent/ws") {
        if (agentToken != null) {
            val providedToken = call.request.queryParameters["token"]
                ?: extractBearerToken(call.request.headers[HttpHeaders.Authorization])
            if (providedToken != null) {
                if (!constantTimeEquals(providedToken, agentToken)) {
                    close(CloseReason(CloseReason.Codes.VIOLATED_POLICY, "Invalid agent token"))
                    return@webSocket
                }
            } else if (!isAllowedSameOrigin(call.request.headers[HttpHeaders.Origin], host)) {
                close(CloseReason(CloseReason.Codes.VIOLATED_POLICY, "Cross-origin WebSocket rejected"))
                return@webSocket
            }
        }

        val sessionId = call.request.queryParameters["sessionId"]?.takeIf { it.isNotBlank() }
            ?: "tab-${hub.reqCounter.incrementAndGet()}"
        val userAgent = call.request.headers[HttpHeaders.UserAgent] ?: "browser"
        val conn = BrowserTabConnection(
            sessionId = sessionId,
            socket = this,
            connectedAtMs = System.currentTimeMillis(),
            userAgent = userAgent,
        )
        hub.browserTabs[sessionId] = conn

        val initialSync = SyncEnvelope.InitialSync(
            canonicalRevision = jvmTwin.chronicle.currentRevision.value,
            cellValuesJson = jvmTwin.chronicle.inspectCells().associate { it.cellId.value to it.valueRepr },
        )
        runCatching {
            send(Frame.Text(wireJson.encodeToString(SyncEnvelope.serializer(), initialSync)))
        }

        try {
            for (frame in incoming) {
                if (frame is Frame.Text) {
                    val text = frame.readText()
                    val envelope = tryDecodeSyncEnvelope(text, wireJson)
                    if (envelope is SyncEnvelope.ClientIntent) {
                        val outcome = runCatching {
                            jvmTwin.dispatchEnvelope(
                                DispatchRequestDto(
                                    intentName = envelope.intentName,
                                    payloadJson = envelope.payloadJson,
                                ),
                            )
                        }.getOrElse { err ->
                            DispatchResponseDto(
                                accepted = false,
                                revision = jvmTwin.chronicle.currentRevision.value,
                                intentName = envelope.intentName,
                                violations = listOf(
                                    InvariantViolation(
                                        invariantId = "sync.decode",
                                        description = "Intent decode or execution failure",
                                        message = err.message ?: err.toString(),
                                    ),
                                ),
                            )
                        }
                        if (outcome.accepted) {
                            val commit = SyncEnvelope.ServerCommit(
                                txId = envelope.txId,
                                canonicalRevision = outcome.revision,
                                intentName = envelope.intentName,
                                payloadJson = envelope.payloadJson,
                                cellDeltas = outcome.mutatedCells,
                            )
                            val commitJson = wireJson.encodeToString(SyncEnvelope.serializer(), commit)
                            for (tab in hub.browserTabs.values.toList()) {
                                runCatching { tab.socket.send(Frame.Text(commitJson)) }
                            }
                        } else {
                            val rollback = SyncEnvelope.ServerRollback(
                                txId = envelope.txId,
                                canonicalRevision = jvmTwin.chronicle.currentRevision.value,
                                violations = outcome.violations,
                            )
                            runCatching {
                                send(Frame.Text(wireJson.encodeToString(SyncEnvelope.serializer(), rollback)))
                            }
                        }
                    } else if (envelope == null) {
                        val reply = runCatching {
                            wireJson.decodeFromString(WsBridgeResponse.serializer(), text)
                        }.getOrNull()
                        if (reply != null) {
                            hub.pendingReplies.remove(reply.requestId)?.complete(reply)
                        }
                    }
                }
            }
        } finally {
            hub.browserTabs.remove(sessionId, conn)
        }
    }

    // Lists all active browser tab sessions connected over WebSocket.
    get("/agent/sessions") {
        if (!call.requireAgentAuth(agentToken)) return@get
        call.respond(hub.listBrowserSessions())
    }

    // Returns full Semantic Twin JSON: cells, invariants, A11y/OKLCH audit, history & semantic tree.
    get("/agent/snapshot") {
        if (!call.requireAgentAuth(agentToken)) return@get
        val sessionId = call.request.queryParameters["sessionId"]
        val bridged = hub.proxyToBrowserOrNull(WsBridgeRequest(requestId = hub.nextRequestId(), op = "snapshot"), sessionId)
        if (bridged != null && bridged.ok) {
            call.respondText(bridged.payloadJson, ContentType.Application.Json)
        } else {
            call.respond(jvmTwin.snapshot(source = "jvm-headless-twin"))
        }
    }

    // Backward causal DAG explanation for any SemanticNode (e.g. why a button is disabled).
    get("/agent/explain/{nodeId}") {
        if (!call.requireAgentAuth(agentToken)) return@get
        val sessionId = call.request.queryParameters["sessionId"]
        val nodeId = call.parameters["nodeId"] ?: ""
        val bridged = hub.proxyToBrowserOrNull(
            WsBridgeRequest(requestId = hub.nextRequestId(), op = "explain", nodeId = nodeId),
            sessionId,
        )
        if (bridged != null && bridged.ok) {
            call.respondText(bridged.payloadJson, ContentType.Application.Json)
        } else {
            call.respond(jvmTwin.explain(nodeId))
        }
    }

    // Dispatches a typed Intent directly into the live browser tab (wrapped in View Transitions).
    post("/agent/dispatch") {
        if (!call.requireAgentAuth(agentToken)) return@post
        val sessionId = call.request.queryParameters["sessionId"]
        val req = call.receive<DispatchRequestDto>()
        val bridged = hub.proxyToBrowserOrNull(
            WsBridgeRequest(requestId = hub.nextRequestId(), op = "dispatch", dispatch = req),
            sessionId,
        )
        if (bridged != null && bridged.ok) {
            runCatching { jvmTwin.dispatchEnvelope(req) }
            call.respondText(bridged.payloadJson, ContentType.Application.Json)
        } else {
            call.respond(jvmTwin.dispatchEnvelope(req))
        }
    }

    // Speculatively forks MVCC state in memory, runs a sequence of Intents, and returns diffs without touching the DOM.
    post("/agent/simulate") {
        if (!call.requireAgentAuth(agentToken)) return@post
        val sessionId = call.request.queryParameters["sessionId"]
        val req = call.receive<SimulateRequestDto>()
        val bridged = hub.proxyToBrowserOrNull(
            WsBridgeRequest(requestId = hub.nextRequestId(), op = "simulate", simulate = req),
            sessionId,
        )
        if (bridged != null && bridged.ok) {
            call.respondText(bridged.payloadJson, ContentType.Application.Json)
        } else {
            call.respond(jvmTwin.simulate(req))
        }
    }

    // Jumps the live browser (and twin) to any historical MVCC RevisionId.
    post("/agent/time-travel") {
        if (!call.requireAgentAuth(agentToken)) return@post
        val sessionId = call.request.queryParameters["sessionId"]
        val req = call.receive<TimeTravelRequestDto>()
        val bridged = hub.proxyToBrowserOrNull(
            WsBridgeRequest(requestId = hub.nextRequestId(), op = "time-travel", timeTravel = req),
            sessionId,
        )
        if (bridged != null && bridged.ok) {
            call.respondText(bridged.payloadJson, ContentType.Application.Json)
        } else {
            call.respond(jvmTwin.timeTravel(req.revision, source = "jvm-headless-twin"))
        }
    }

    // Runs a multi-timeline ChaosExplorer invariant & A11y proof burst on demand.
    post("/agent/chaos") {
        if (!call.requireAgentAuth(agentToken)) return@post
        val sessionId = call.request.queryParameters["sessionId"]
        val req = runCatching { call.receive<ChaosRequestDto>() }.getOrDefault(ChaosRequestDto())
        val bridged = hub.proxyToBrowserOrNull(
            WsBridgeRequest(requestId = hub.nextRequestId(), op = "chaos", chaos = req),
            sessionId,
        )
        if (bridged != null && bridged.ok) {
            call.respondText(bridged.payloadJson, ContentType.Application.Json)
        } else {
            call.respond(jvmTwin.runChaos(req))
        }
    }

    // Native Model Context Protocol (MCP) JSON-RPC 2.0 endpoint bridged to live browser tabs or JVM twin.
    post("/mcp") {
        if (!call.requireAgentAuth(agentToken)) return@post
        val body = call.receiveText()
        val responseJson = mcpCore.handleJsonRpc(body)
        if (responseJson == null) {
            call.respond(HttpStatusCode.Accepted)
        } else {
            call.respondText(responseJson, ContentType.Application.Json, HttpStatusCode.OK)
        }
    }
}

private fun tryDecodeSyncEnvelope(raw: String, wireJson: Json): SyncEnvelope? {
    val obj = runCatching { wireJson.parseToJsonElement(raw) as? JsonObject }.getOrNull() ?: return null
    if (!obj.containsKey("type") || obj.containsKey("requestId")) return null
    return runCatching { wireJson.decodeFromString(SyncEnvelope.serializer(), raw) }.getOrNull()
}
