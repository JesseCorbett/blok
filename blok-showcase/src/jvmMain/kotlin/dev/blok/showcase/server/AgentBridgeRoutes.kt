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
import dev.blok.showcase.AegisMissionBlok
import dev.blok.showcase.model.AegisEffect
import dev.blok.showcase.model.AegisIntent
import dev.blok.showcase.state.AegisStore
import dev.blok.spec.ChaosReport
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/** Default room/tenant key used when neither `?room=` nor `X-Blok-Room` is supplied. */
internal const val DEFAULT_ROOM_ID: String = "default"

/** Optional HTTP request header selecting a tenant/room-scoped authoritative session. */
internal const val ROOM_HEADER_NAME: String = "X-Blok-Room"

/**
 * Resolves the tenant/room identifier for this HTTP or WebSocket call from the `?room=<id>`
 * query parameter or `X-Blok-Room` header, defaulting to [DEFAULT_ROOM_ID].
 */
internal fun ApplicationCall.resolveRoomId(): String {
    val fromQuery = request.queryParameters["room"]?.trim()?.takeIf { it.isNotBlank() }
    val fromHeader = request.headers[ROOM_HEADER_NAME]?.trim()?.takeIf { it.isNotBlank() }
    val raw = fromQuery ?: fromHeader ?: return DEFAULT_ROOM_ID
    return raw.take(64)
}

data class BrowserTabConnection(
    val sessionId: String,
    val socket: WebSocketSession,
    val connectedAtMs: Long,
    val userAgent: String,
    val roomId: String = DEFAULT_ROOM_ID,
)

/**
 * Isolated authoritative state container for a single room/tenant key, pairing its own
 * JVM [BlokSession], connected WebSocket browser tabs, and serialization mutex.
 */
internal class RoomState(
    val roomId: String,
    val session: BlokSession<AegisStore, AegisIntent, AegisEffect>,
) {
    val browserTabs = ConcurrentHashMap<String, BrowserTabConnection>()
    val mutex = Mutex()
}

/**
 * Multi-tenant hub managing room-scoped JVM [BlokSession]s and connected browser tabs over
 * `/agent/ws`, proxying Agent Control Plane / MCP operations strictly within each room.
 */
internal class AgentControlHub(
    jvmTwin: BlokSession<AegisStore, AegisIntent, AegisEffect>,
    private val wireJson: Json,
    private val sessionFactory: () -> BlokSession<AegisStore, AegisIntent, AegisEffect> = {
        BlokSession(AegisMissionBlok.definition)
    },
) {
    private val rooms = ConcurrentHashMap<String, RoomState>().apply {
        put(DEFAULT_ROOM_ID, RoomState(DEFAULT_ROOM_ID, jvmTwin))
    }
    private val mcpCores = ConcurrentHashMap<String, McpServerCore<AegisStore, AegisIntent, AegisEffect>>()
    val pendingReplies = ConcurrentHashMap<String, CompletableDeferred<WsBridgeResponse>>()
    val reqCounter = AtomicLong(0L)

    /** Backward-compatible accessor for the `"default"` room's JVM twin session. */
    val jvmTwin: BlokSession<AegisStore, AegisIntent, AegisEffect>
        get() = roomFor(DEFAULT_ROOM_ID).session

    /** Backward-compatible accessor for the `"default"` room's connected browser tabs. */
    val browserTabs: ConcurrentHashMap<String, BrowserTabConnection>
        get() = roomFor(DEFAULT_ROOM_ID).browserTabs

    fun roomFor(roomId: String = DEFAULT_ROOM_ID): RoomState {
        val normalized = roomId.trim().ifBlank { DEFAULT_ROOM_ID }
        return rooms.computeIfAbsent(normalized) { key ->
            RoomState(roomId = key, session = sessionFactory())
        }
    }

    fun sessionFor(roomId: String = DEFAULT_ROOM_ID): BlokSession<AegisStore, AegisIntent, AegisEffect> =
        roomFor(roomId).session

    fun nextRequestId(): String = "req-${reqCounter.incrementAndGet()}"

    suspend fun proxyToBrowserOrNull(
        request: WsBridgeRequest,
        sessionId: String? = null,
        roomId: String = DEFAULT_ROOM_ID,
    ): WsBridgeResponse? {
        val tabs = roomFor(roomId).browserTabs
        val target = if (!sessionId.isNullOrBlank()) {
            tabs[sessionId]
        } else {
            tabs.values.maxByOrNull { it.connectedAtMs }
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

    fun listBrowserSessions(roomId: String = DEFAULT_ROOM_ID): List<BrowserSessionInfoDto> =
        roomFor(roomId).browserTabs.values
            .sortedBy { it.connectedAtMs }
            .map {
                BrowserSessionInfoDto(
                    sessionId = it.sessionId,
                    connectedAtMs = it.connectedAtMs,
                    userAgent = it.userAgent,
                )
            }

    fun mcpCoreFor(roomId: String = DEFAULT_ROOM_ID): McpServerCore<AegisStore, AegisIntent, AegisEffect> {
        val normalized = roomId.trim().ifBlank { DEFAULT_ROOM_ID }
        return mcpCores.computeIfAbsent(normalized) { createMcpCore(it) }
    }

    fun createMcpCore(roomId: String = DEFAULT_ROOM_ID): McpServerCore<AegisStore, AegisIntent, AegisEffect> {
        val room = roomFor(roomId)
        val twin = room.session
        return McpServerCore(
            session = twin,
            listSessions = { listBrowserSessions(room.roomId) },
            snapshotProvider = { sessionId ->
                val bridged = proxyToBrowserOrNull(
                    WsBridgeRequest(requestId = nextRequestId(), op = "snapshot"),
                    sessionId = sessionId,
                    roomId = room.roomId,
                )
                if (bridged != null && bridged.ok) {
                    wireJson.decodeFromString(AgentSnapshot.serializer(), bridged.payloadJson)
                } else {
                    room.mutex.withLock { twin.snapshot(source = "jvm-headless-twin") }
                }
            },
            explainProvider = { nodeId, sessionId ->
                val bridged = proxyToBrowserOrNull(
                    WsBridgeRequest(requestId = nextRequestId(), op = "explain", nodeId = nodeId),
                    sessionId = sessionId,
                    roomId = room.roomId,
                )
                if (bridged != null && bridged.ok) {
                    wireJson.decodeFromString(NodeExplanationDto.serializer(), bridged.payloadJson)
                } else {
                    room.mutex.withLock { twin.explain(nodeId) }
                }
            },
            simulateProvider = { req, sessionId ->
                val bridged = proxyToBrowserOrNull(
                    WsBridgeRequest(requestId = nextRequestId(), op = "simulate", simulate = req),
                    sessionId = sessionId,
                    roomId = room.roomId,
                )
                if (bridged != null && bridged.ok) {
                    wireJson.decodeFromString(SimulateResponseDto.serializer(), bridged.payloadJson)
                } else {
                    room.mutex.withLock { twin.simulate(req) }
                }
            },
            dispatchProvider = { req, sessionId ->
                val bridged = proxyToBrowserOrNull(
                    WsBridgeRequest(requestId = nextRequestId(), op = "dispatch", dispatch = req),
                    sessionId = sessionId,
                    roomId = room.roomId,
                )
                if (bridged != null && bridged.ok) {
                    room.mutex.withLock { runCatching { twin.dispatchEnvelope(req) } }
                    wireJson.decodeFromString(DispatchResponseDto.serializer(), bridged.payloadJson)
                } else {
                    room.mutex.withLock { twin.dispatchEnvelope(req) }
                }
            },
            timeTravelProvider = { rev, sessionId ->
                val bridged = proxyToBrowserOrNull(
                    WsBridgeRequest(requestId = nextRequestId(), op = "time-travel", timeTravel = TimeTravelRequestDto(rev)),
                    sessionId = sessionId,
                    roomId = room.roomId,
                )
                if (bridged != null && bridged.ok) {
                    wireJson.decodeFromString(AgentSnapshot.serializer(), bridged.payloadJson)
                } else {
                    room.mutex.withLock { twin.timeTravel(rev, source = "jvm-headless-twin") }
                }
            },
            chaosProvider = { req, sessionId ->
                val bridged = proxyToBrowserOrNull(
                    WsBridgeRequest(requestId = nextRequestId(), op = "chaos", chaos = req),
                    sessionId = sessionId,
                    roomId = room.roomId,
                )
                if (bridged != null && bridged.ok) {
                    wireJson.decodeFromString(ChaosReport.serializer(), bridged.payloadJson)
                } else {
                    room.mutex.withLock { twin.runChaos(req) }
                }
            },
            flightProvider = { _ ->
                room.mutex.withLock { FlightRecorder.exportJson(twin) }
            },
        )
    }
}

/**
 * Registers `/agent/ws` room-scoped MVCC WebSocket sync, `/agent/...` Control Plane HTTP endpoints,
 * and `POST /mcp` JSON-RPC 2.0 endpoint.
 */
internal fun Route.registerAgentBridgeAndMcpRoutes(
    host: String,
    agentToken: String?,
    hub: AgentControlHub,
    wireJson: Json,
) {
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

        val roomId = call.resolveRoomId()
        val room = hub.roomFor(roomId)
        val twin = room.session
        val sessionId = call.request.queryParameters["sessionId"]?.takeIf { it.isNotBlank() }
            ?: "tab-${hub.reqCounter.incrementAndGet()}"
        val userAgent = call.request.headers[HttpHeaders.UserAgent] ?: "browser"
        val conn = BrowserTabConnection(
            sessionId = sessionId,
            socket = this,
            connectedAtMs = System.currentTimeMillis(),
            userAgent = userAgent,
            roomId = roomId,
        )
        room.browserTabs[sessionId] = conn

        val initialSync = room.mutex.withLock {
            SyncEnvelope.InitialSync(
                canonicalRevision = twin.chronicle.currentRevision.value,
                cellValuesJson = twin.chronicle.exportSerializedSnapshot(),
            )
        }
        try {
            send(Frame.Text(wireJson.encodeToString(SyncEnvelope.serializer(), initialSync)))
        } catch (_: Throwable) {
            // Peer closed before handshake completed.
        }

        try {
            for (frame in incoming) {
                if (frame is Frame.Text) {
                    val text = frame.readText()
                    val envelope = tryDecodeSyncEnvelope(text, wireJson)
                    if (envelope is SyncEnvelope.ClientIntent) {
                        val (outcome, canonicalRev, canonicalCellsJson) = room.mutex.withLock {
                            val result = runCatching {
                                twin.dispatchEnvelope(
                                    DispatchRequestDto(
                                        intentName = envelope.intentName,
                                        payloadJson = envelope.payloadJson,
                                    ),
                                )
                            }.getOrElse { err ->
                                DispatchResponseDto(
                                    accepted = false,
                                    revision = twin.chronicle.currentRevision.value,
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
                            val rev = twin.chronicle.currentRevision.value
                            val snapshot = if (!result.accepted) {
                                twin.chronicle.exportSerializedSnapshot()
                            } else {
                                emptyMap()
                            }
                            Triple(result, rev, snapshot)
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
                            for (tab in room.browserTabs.values.toList()) {
                                try {
                                    tab.socket.send(Frame.Text(commitJson))
                                } catch (_: Throwable) {
                                    // Tab disconnected mid-broadcast.
                                }
                            }
                        } else {
                            val rollback = SyncEnvelope.ServerRollback(
                                txId = envelope.txId,
                                canonicalRevision = canonicalRev,
                                violations = outcome.violations,
                                canonicalCellsJson = canonicalCellsJson,
                            )
                            try {
                                send(Frame.Text(wireJson.encodeToString(SyncEnvelope.serializer(), rollback)))
                            } catch (_: Throwable) {
                                // Tab disconnected before rollback arrived.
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
            room.browserTabs.remove(sessionId, conn)
        }
    }

    // Lists all active browser tab sessions connected over WebSocket in the resolved room.
    get("/agent/sessions") {
        if (!call.requireAgentAuth(agentToken)) return@get
        val roomId = call.resolveRoomId()
        call.respond(hub.listBrowserSessions(roomId))
    }

    // Returns full Semantic Twin JSON: cells, invariants, A11y/OKLCH audit, history & semantic tree.
    get("/agent/snapshot") {
        if (!call.requireAgentAuth(agentToken)) return@get
        val roomId = call.resolveRoomId()
        val room = hub.roomFor(roomId)
        val sessionId = call.request.queryParameters["sessionId"]
        val bridged = hub.proxyToBrowserOrNull(
            WsBridgeRequest(requestId = hub.nextRequestId(), op = "snapshot"),
            sessionId = sessionId,
            roomId = roomId,
        )
        if (bridged != null && bridged.ok) {
            call.respondText(bridged.payloadJson, ContentType.Application.Json)
        } else {
            val snap = room.mutex.withLock { room.session.snapshot(source = "jvm-headless-twin") }
            call.respond(snap)
        }
    }

    // Backward causal DAG explanation for any SemanticNode (e.g. why a button is disabled).
    get("/agent/explain/{nodeId}") {
        if (!call.requireAgentAuth(agentToken)) return@get
        val roomId = call.resolveRoomId()
        val room = hub.roomFor(roomId)
        val sessionId = call.request.queryParameters["sessionId"]
        val nodeId = call.parameters["nodeId"] ?: ""
        val bridged = hub.proxyToBrowserOrNull(
            WsBridgeRequest(requestId = hub.nextRequestId(), op = "explain", nodeId = nodeId),
            sessionId = sessionId,
            roomId = roomId,
        )
        if (bridged != null && bridged.ok) {
            call.respondText(bridged.payloadJson, ContentType.Application.Json)
        } else {
            val explanation = room.mutex.withLock { room.session.explain(nodeId) }
            call.respond(explanation)
        }
    }

    // Dispatches a typed Intent directly into the live browser tab (wrapped in View Transitions).
    post("/agent/dispatch") {
        if (!call.requireAgentAuth(agentToken)) return@post
        val roomId = call.resolveRoomId()
        val room = hub.roomFor(roomId)
        val sessionId = call.request.queryParameters["sessionId"]
        val req = call.receive<DispatchRequestDto>()
        val bridged = hub.proxyToBrowserOrNull(
            WsBridgeRequest(requestId = hub.nextRequestId(), op = "dispatch", dispatch = req),
            sessionId = sessionId,
            roomId = roomId,
        )
        if (bridged != null && bridged.ok) {
            room.mutex.withLock { runCatching { room.session.dispatchEnvelope(req) } }
            call.respondText(bridged.payloadJson, ContentType.Application.Json)
        } else {
            val outcome = room.mutex.withLock { room.session.dispatchEnvelope(req) }
            call.respond(outcome)
        }
    }

    // Speculatively forks MVCC state in memory, runs a sequence of Intents, and returns diffs without touching the DOM.
    post("/agent/simulate") {
        if (!call.requireAgentAuth(agentToken)) return@post
        val roomId = call.resolveRoomId()
        val room = hub.roomFor(roomId)
        val sessionId = call.request.queryParameters["sessionId"]
        val req = call.receive<SimulateRequestDto>()
        val bridged = hub.proxyToBrowserOrNull(
            WsBridgeRequest(requestId = hub.nextRequestId(), op = "simulate", simulate = req),
            sessionId = sessionId,
            roomId = roomId,
        )
        if (bridged != null && bridged.ok) {
            call.respondText(bridged.payloadJson, ContentType.Application.Json)
        } else {
            val sim = room.mutex.withLock { room.session.simulate(req) }
            call.respond(sim)
        }
    }

    // Jumps the live browser (and twin) to any historical MVCC RevisionId.
    post("/agent/time-travel") {
        if (!call.requireAgentAuth(agentToken)) return@post
        val roomId = call.resolveRoomId()
        val room = hub.roomFor(roomId)
        val sessionId = call.request.queryParameters["sessionId"]
        val req = call.receive<TimeTravelRequestDto>()
        val bridged = hub.proxyToBrowserOrNull(
            WsBridgeRequest(requestId = hub.nextRequestId(), op = "time-travel", timeTravel = req),
            sessionId = sessionId,
            roomId = roomId,
        )
        if (bridged != null && bridged.ok) {
            call.respondText(bridged.payloadJson, ContentType.Application.Json)
        } else {
            val snap = room.mutex.withLock { room.session.timeTravel(req.revision, source = "jvm-headless-twin") }
            call.respond(snap)
        }
    }

    // Runs a multi-timeline ChaosExplorer invariant & A11y proof burst on demand.
    post("/agent/chaos") {
        if (!call.requireAgentAuth(agentToken)) return@post
        val roomId = call.resolveRoomId()
        val room = hub.roomFor(roomId)
        val sessionId = call.request.queryParameters["sessionId"]
        val req = runCatching { call.receive<ChaosRequestDto>() }.getOrDefault(ChaosRequestDto())
        val bridged = hub.proxyToBrowserOrNull(
            WsBridgeRequest(requestId = hub.nextRequestId(), op = "chaos", chaos = req),
            sessionId = sessionId,
            roomId = roomId,
        )
        if (bridged != null && bridged.ok) {
            call.respondText(bridged.payloadJson, ContentType.Application.Json)
        } else {
            val report = room.mutex.withLock { room.session.runChaos(req) }
            call.respond(report)
        }
    }

    // Native Model Context Protocol (MCP) JSON-RPC 2.0 endpoint bridged to live browser tabs or JVM twin.
    post("/mcp") {
        if (!call.requireAgentAuth(agentToken)) return@post
        val roomId = call.resolveRoomId()
        val mcpCore = hub.mcpCoreFor(roomId)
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
