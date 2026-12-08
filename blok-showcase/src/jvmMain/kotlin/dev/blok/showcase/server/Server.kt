package dev.blok.showcase.server

import dev.blok.runtime.BlokSession
import dev.blok.runtime.BrowserSessionInfoDto
import dev.blok.runtime.ChaosRequestDto
import dev.blok.runtime.DispatchRequestDto
import dev.blok.runtime.SimulateRequestDto
import dev.blok.runtime.TimeTravelRequestDto
import dev.blok.runtime.WsBridgeRequest
import dev.blok.runtime.WsBridgeResponse
import dev.blok.showcase.AegisMissionBlok
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.install
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import io.ktor.server.http.content.staticFiles
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.response.respondFile
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import io.ktor.server.websocket.WebSockets
import io.ktor.server.websocket.webSocket
import io.ktor.websocket.CloseReason
import io.ktor.websocket.Frame
import io.ktor.websocket.WebSocketSession
import io.ktor.websocket.close
import io.ktor.websocket.readText
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.net.URI
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

@Serializable
data class HealthResponse(
    val status: String,
    val framework: String,
    val browserConnected: Boolean,
    val jvmTwinRevision: Long,
)

data class BrowserTabConnection(
    val sessionId: String,
    val socket: WebSocketSession,
    val connectedAtMs: Long,
    val userAgent: String,
)

private val wireJson = Json {
    encodeDefaults = true
    ignoreUnknownKeys = true
    prettyPrint = true
}

private fun generateRandomToken(length: Int = 24): String {
    val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"
    val rng = SecureRandom()
    return buildString(length) {
        repeat(length) {
            append(alphabet[rng.nextInt(alphabet.length)])
        }
    }
}

private fun constantTimeEquals(a: String, b: String): Boolean {
    return MessageDigest.isEqual(a.toByteArray(Charsets.UTF_8), b.toByteArray(Charsets.UTF_8))
}

private fun extractBearerToken(header: String?): String? {
    if (header.isNullOrBlank()) return null
    if (!header.startsWith("Bearer ")) return null
    return header.removePrefix("Bearer ").trim().takeIf { it.isNotEmpty() }
}

private suspend fun ApplicationCall.requireAgentAuth(expectedToken: String?): Boolean {
    if (expectedToken == null) return true
    val provided = extractBearerToken(request.headers[HttpHeaders.Authorization])
    if (provided == null || !constantTimeEquals(provided, expectedToken)) {
        respondText(
            """{"error":"Unauthorized: missing or invalid Bearer token"}""",
            ContentType.Application.Json,
            HttpStatusCode.Unauthorized,
        )
        return false
    }
    return true
}

private fun isAllowedSameOrigin(originHeader: String?, host: String): Boolean {
    if (originHeader.isNullOrBlank()) return true
    val originHost = runCatching { URI(originHeader).host?.lowercase() }.getOrNull() ?: return false
    return originHost == host.lowercase() || originHost == "localhost" || originHost == "127.0.0.1" || originHost == "::1"
}

/**
 * Ktor CIO server hosting:
 * 1. The compiled Kotlin/JS browser bundle (`index.html` + `blok-showcase.js`).
 * 2. A live multiplexed WebSocket hub (`/agent/ws?sessionId=...`) connected to active browser tabs.
 * 3. The Bearer-authenticated HTTP JSON Agent Control Plane (`/agent/...`) so external coding agents
 *    can inspect, explain, speculatively fork, time-travel, or drive live browser tabs
 *    without CSS selectors (falling back cleanly to the JVM headless twin when no tab is open).
 */
fun main() {
    val host = System.getenv("HOST")?.takeIf { it.isNotBlank() } ?: "127.0.0.1"
    val port = System.getenv("PORT")?.toIntOrNull() ?: 8080
    val authDisabled = System.getenv("BLOK_AGENT_AUTH") == "disabled"
    val agentToken: String? = if (authDisabled) {
        null
    } else {
        System.getenv("BLOK_AGENT_TOKEN")?.takeIf { it.isNotBlank() } ?: generateRandomToken(24)
    }
    val distDir = resolveWebDistDir()

    // Authoritative JVM headless twin of AegisMissionBlok used when no browser tab is connected.
    val jvmTwin = BlokSession(AegisMissionBlok.definition)

    // Multiplexes connected browser tab WebSockets by sessionId and correlates RPC request/replies.
    val browserTabs = ConcurrentHashMap<String, BrowserTabConnection>()
    val pendingReplies = ConcurrentHashMap<String, CompletableDeferred<WsBridgeResponse>>()
    val reqCounter = AtomicLong(0L)

    /** Forwards an Agent Control Plane op to the target browser tab over WS, or returns null on timeout/offline. */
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

    println("============================================================")
    println("  BLOK Experimental Agent-Native Web Framework")
    println("  Showcase: Aegis Mission Control")
    println("  URL:      http://$host:$port")
    println("  Agent CP: http://$host:$port/agent/snapshot")
    if (agentToken != null) {
        println("  Auth:     Authorization: Bearer $agentToken")
    } else {
        println("  Auth:     DISABLED (BLOK_AGENT_AUTH=disabled)")
    }
    println("  Web Dist: ${distDir.absolutePath} (exists=${distDir.exists()})")
    println("============================================================")

    embeddedServer(CIO, port = port, host = host) {
        install(ContentNegotiation) {
            json(wireJson)
        }
        install(WebSockets)

        routing {
            // Health & live browser WebSocket connection status.
            get("/api/health") {
                call.respond(
                    HealthResponse(
                        status = "ok",
                        framework = "Blok 0.1.0-experimental",
                        browserConnected = browserTabs.isNotEmpty(),
                        jvmTwinRevision = jvmTwin.chronicle.currentRevision.value,
                    ),
                )
            }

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
                    ?: "tab-${reqCounter.incrementAndGet()}"
                val userAgent = call.request.headers[HttpHeaders.UserAgent] ?: "browser"
                val conn = BrowserTabConnection(
                    sessionId = sessionId,
                    socket = this,
                    connectedAtMs = System.currentTimeMillis(),
                    userAgent = userAgent,
                )
                browserTabs[sessionId] = conn
                try {
                    for (frame in incoming) {
                        if (frame is Frame.Text) {
                            val reply = runCatching {
                                wireJson.decodeFromString(WsBridgeResponse.serializer(), frame.readText())
                            }.getOrNull()
                            if (reply != null) {
                                pendingReplies.remove(reply.requestId)?.complete(reply)
                            }
                        }
                    }
                } finally {
                    browserTabs.remove(sessionId, conn)
                }
            }

            // Lists all active browser tab sessions connected over WebSocket.
            get("/agent/sessions") {
                if (!call.requireAgentAuth(agentToken)) return@get
                val sessions = browserTabs.values
                    .sortedBy { it.connectedAtMs }
                    .map {
                        BrowserSessionInfoDto(
                            sessionId = it.sessionId,
                            connectedAtMs = it.connectedAtMs,
                            userAgent = it.userAgent,
                        )
                    }
                call.respond(sessions)
            }

            // Returns full Semantic Twin JSON: cells, invariants, A11y/OKLCH audit, history & semantic tree.
            get("/agent/snapshot") {
                if (!call.requireAgentAuth(agentToken)) return@get
                val sessionId = call.request.queryParameters["sessionId"]
                val id = "req-${reqCounter.incrementAndGet()}"
                val bridged = proxyToBrowserOrNull(WsBridgeRequest(requestId = id, op = "snapshot"), sessionId)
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
                val id = "req-${reqCounter.incrementAndGet()}"
                val bridged = proxyToBrowserOrNull(
                    WsBridgeRequest(requestId = id, op = "explain", nodeId = nodeId),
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
                val id = "req-${reqCounter.incrementAndGet()}"
                val bridged = proxyToBrowserOrNull(
                    WsBridgeRequest(requestId = id, op = "dispatch", dispatch = req),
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
                val id = "req-${reqCounter.incrementAndGet()}"
                val bridged = proxyToBrowserOrNull(
                    WsBridgeRequest(requestId = id, op = "simulate", simulate = req),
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
                val id = "req-${reqCounter.incrementAndGet()}"
                val bridged = proxyToBrowserOrNull(
                    WsBridgeRequest(requestId = id, op = "time-travel", timeTravel = req),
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
                val id = "req-${reqCounter.incrementAndGet()}"
                val bridged = proxyToBrowserOrNull(
                    WsBridgeRequest(requestId = id, op = "chaos", chaos = req),
                    sessionId,
                )
                if (bridged != null && bridged.ok) {
                    call.respondText(bridged.payloadJson, ContentType.Application.Json)
                } else {
                    call.respond(jvmTwin.runChaos(req))
                }
            }

            // Serves the browser showcase shell and compiled Kotlin/JS webpack bundle.
            get("/") {
                val indexFile = File(distDir, "index.html")
                if (indexFile.exists()) {
                    call.respondFile(indexFile)
                } else {
                    call.respondText(
                        "Blok showcase bundle not found at ${indexFile.absolutePath}. Run ./gradlew :blok-showcase:jsBrowserDistribution",
                        status = HttpStatusCode.NotFound,
                    )
                }
            }

            if (distDir.exists()) {
                staticFiles("/", distDir)
            }
        }
    }.start(wait = true)
}

/** Resolves the Kotlin/JS webpack distribution directory passed by Gradle `runServer` or local defaults. */
private fun resolveWebDistDir(): File {
    val fromProp = System.getProperty("blok.webDistDir")
    if (!fromProp.isNullOrBlank()) {
        val f = File(fromProp)
        if (f.exists()) return f
    }
    val candidates = listOf(
        File("blok-showcase/build/dist/js/productionExecutable"),
        File("build/dist/js/productionExecutable"),
    )
    return candidates.firstOrNull { it.exists() } ?: candidates.first()
}
