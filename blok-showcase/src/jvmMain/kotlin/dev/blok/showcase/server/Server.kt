package dev.blok.showcase.server

import dev.blok.chronicle.InvariantViolation
import dev.blok.contract.ProjectionId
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
import dev.blok.runtime.flight.RuntimeMode
import dev.blok.runtime.mcp.McpServerCore
import dev.blok.runtime.ssr.HtmlRenderer
import dev.blok.runtime.sync.SyncEnvelope
import dev.blok.showcase.AegisEffect
import dev.blok.showcase.AegisIntent
import dev.blok.showcase.AegisMissionBlok
import dev.blok.showcase.AegisStore
import dev.blok.spec.ChaosReport
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.install
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import io.ktor.server.http.content.staticFiles
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.request.receive
import io.ktor.server.request.receiveText
import io.ktor.server.response.respond
import io.ktor.server.response.respondBytes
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
import kotlinx.serialization.json.JsonObject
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

private val wasmContentType = ContentType("application", "wasm")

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

private fun resolveAgentTokenFromEnv(): String? {
    val authDisabled = System.getenv("BLOK_AGENT_AUTH") == "disabled"
    return if (authDisabled) {
        null
    } else {
        System.getenv("BLOK_AGENT_TOKEN")?.takeIf { it.isNotBlank() } ?: generateRandomToken(24)
    }
}

private fun resolveRuntimeModeFromEnv(): RuntimeMode {
    return if (System.getenv("BLOK_RUNTIME_MODE")?.equals("production", ignoreCase = true) == true) {
        RuntimeMode.Production
    } else {
        RuntimeMode.Development
    }
}

private fun tryDecodeSyncEnvelope(raw: String): SyncEnvelope? {
    val obj = runCatching { wireJson.parseToJsonElement(raw) as? JsonObject }.getOrNull() ?: return null
    if (!obj.containsKey("type") || obj.containsKey("requestId")) return null
    return runCatching { wireJson.decodeFromString(SyncEnvelope.serializer(), raw) }.getOrNull()
}

/**
 * Configures Ktor routes, WebSocket MVCC sync hub, SSR document rendering,
 * Kotlin/WasmJs bundle routes, Agent Control Plane endpoints, and native `POST /mcp`.
 */
fun Application.configureBlokServer(
    host: String = "127.0.0.1",
    agentToken: String? = resolveAgentTokenFromEnv(),
    distDir: File = resolveWebDistDir(),
    wasmDistDir: File = resolveWasmDistDir(),
    jvmTwin: BlokSession<AegisStore, AegisIntent, AegisEffect> = BlokSession(AegisMissionBlok.definition),
    runtimeMode: RuntimeMode = resolveRuntimeModeFromEnv(),
) {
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

    val mcpCore = McpServerCore(
        session = jvmTwin,
        listSessions = {
            browserTabs.values
                .sortedBy { it.connectedAtMs }
                .map {
                    BrowserSessionInfoDto(
                        sessionId = it.sessionId,
                        connectedAtMs = it.connectedAtMs,
                        userAgent = it.userAgent,
                    )
                }
        },
        snapshotProvider = { sessionId ->
            val id = "req-${reqCounter.incrementAndGet()}"
            val bridged = proxyToBrowserOrNull(WsBridgeRequest(requestId = id, op = "snapshot"), sessionId)
            if (bridged != null && bridged.ok) {
                wireJson.decodeFromString(AgentSnapshot.serializer(), bridged.payloadJson)
            } else {
                jvmTwin.snapshot(source = "jvm-headless-twin")
            }
        },
        explainProvider = { nodeId, sessionId ->
            val id = "req-${reqCounter.incrementAndGet()}"
            val bridged = proxyToBrowserOrNull(
                WsBridgeRequest(requestId = id, op = "explain", nodeId = nodeId),
                sessionId,
            )
            if (bridged != null && bridged.ok) {
                wireJson.decodeFromString(NodeExplanationDto.serializer(), bridged.payloadJson)
            } else {
                jvmTwin.explain(nodeId)
            }
        },
        simulateProvider = { req, sessionId ->
            val id = "req-${reqCounter.incrementAndGet()}"
            val bridged = proxyToBrowserOrNull(
                WsBridgeRequest(requestId = id, op = "simulate", simulate = req),
                sessionId,
            )
            if (bridged != null && bridged.ok) {
                wireJson.decodeFromString(SimulateResponseDto.serializer(), bridged.payloadJson)
            } else {
                jvmTwin.simulate(req)
            }
        },
        dispatchProvider = { req, sessionId ->
            val id = "req-${reqCounter.incrementAndGet()}"
            val bridged = proxyToBrowserOrNull(
                WsBridgeRequest(requestId = id, op = "dispatch", dispatch = req),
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
            val id = "req-${reqCounter.incrementAndGet()}"
            val bridged = proxyToBrowserOrNull(
                WsBridgeRequest(requestId = id, op = "time-travel", timeTravel = TimeTravelRequestDto(rev)),
                sessionId,
            )
            if (bridged != null && bridged.ok) {
                wireJson.decodeFromString(AgentSnapshot.serializer(), bridged.payloadJson)
            } else {
                jvmTwin.timeTravel(rev, source = "jvm-headless-twin")
            }
        },
        chaosProvider = { req, sessionId ->
            val id = "req-${reqCounter.incrementAndGet()}"
            val bridged = proxyToBrowserOrNull(
                WsBridgeRequest(requestId = id, op = "chaos", chaos = req),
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
                        val envelope = tryDecodeSyncEnvelope(text)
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
                                for (tab in browserTabs.values.toList()) {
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
                                pendingReplies.remove(reply.requestId)?.complete(reply)
                            }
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

        // JVM SSR HTML routes for surgical DOM hydration by the Kotlin/JS bundle.
        suspend fun ApplicationCall.respondSsrDocument() {
            val requestedProjection = request.queryParameters["projection"]?.trim()?.lowercase()?.let { raw ->
                when (raw) {
                    "desktop" -> ProjectionId.Desktop
                    "mobile" -> ProjectionId.Mobile
                    "markup" -> ProjectionId.Markup
                    else -> null
                }
            }
            val html = if (requestedProjection != null &&
                requestedProjection in jvmTwin.availableProjections &&
                requestedProjection != jvmTwin.activeProjectionId
            ) {
                val renderSession = BlokSession(
                    definition = jvmTwin.definition,
                    instance = jvmTwin.instance.fork("ssr-${requestedProjection.value}"),
                )
                renderSession.switchProjection(requestedProjection)
                HtmlRenderer.renderDocument(
                    session = renderSession,
                    scriptSrc = "/blok-showcase.js",
                    includeSnapshotScript = true,
                    runtimeMode = runtimeMode,
                )
            } else {
                HtmlRenderer.renderDocument(
                    session = jvmTwin,
                    scriptSrc = "/blok-showcase.js",
                    includeSnapshotScript = true,
                    runtimeMode = runtimeMode,
                )
            }
            respondText(html, ContentType.Text.Html, HttpStatusCode.OK)
        }

        get("/") { call.respondSsrDocument() }
        get("/overview") { call.respondSsrDocument() }
        get("/workstreams") { call.respondSsrDocument() }
        get("/quorum") { call.respondSsrDocument() }

        // Kotlin/WasmJs showcase entrypoint & `.wasm` asset serving.
        suspend fun ApplicationCall.respondWasmEntry() {
            val wasmHtml = File(wasmDistDir, "wasm.html")
            if (wasmHtml.exists()) {
                respondFile(wasmHtml)
            } else {
                respondText(
                    "Blok Wasm showcase bundle not found at ${wasmHtml.absolutePath}. Run ./gradlew :blok-showcase:wasmJsBrowserDistribution",
                    status = HttpStatusCode.NotFound,
                )
            }
        }

        get("/wasm") { call.respondWasmEntry() }
        get("/wasm/") { call.respondWasmEntry() }

        get("/wasm/{asset}") {
            val name = call.parameters["asset"] ?: return@get
            if (name.contains("..") || name.contains('/')) return@get
            val wasmFile = File(wasmDistDir, name)
            if (wasmFile.isFile) {
                if (name.endsWith(".wasm")) {
                    call.respondBytes(wasmFile.readBytes(), wasmContentType)
                } else {
                    call.respondFile(wasmFile)
                }
            }
        }

        get("/{asset}") {
            val name = call.parameters["asset"] ?: return@get
            if (name.contains("..") || name.contains('/')) return@get
            val wasmFile = File(wasmDistDir, name)
            if (wasmFile.isFile) {
                if (name.endsWith(".wasm")) {
                    call.respondBytes(wasmFile.readBytes(), wasmContentType)
                } else {
                    call.respondFile(wasmFile)
                }
                return@get
            }
            val jsFile = File(distDir, name)
            if (jsFile.isFile) {
                call.respondFile(jsFile)
                return@get
            }
        }

        if (wasmDistDir.exists()) {
            staticFiles("/wasm", wasmDistDir)
        }
        if (distDir.exists()) {
            staticFiles("/", distDir)
        }
    }
}

/**
 * Ktor CIO server entrypoint hosting:
 * 1. JVM SSR HTML routes (`/`, `/overview`, `/workstreams`, `/quorum`) + compiled Kotlin/JS bundle.
 * 2. The Kotlin/WasmJs bundle (`/wasm`, `blok-showcase-wasm.js`, `.wasm`).
 * 3. A live multiplexed WebSocket hub (`/agent/ws`) for Agent Control Plane RPCs & MVCC sync.
 * 4. Bearer-authenticated HTTP JSON Agent Control Plane (`/agent/...`) and native `POST /mcp`.
 */
fun main() {
    val host = System.getenv("HOST")?.takeIf { it.isNotBlank() } ?: "127.0.0.1"
    val port = System.getenv("PORT")?.toIntOrNull() ?: 8080
    val agentToken = resolveAgentTokenFromEnv()
    val distDir = resolveWebDistDir()
    val wasmDistDir = resolveWasmDistDir()
    val runtimeMode = resolveRuntimeModeFromEnv()
    val jvmTwin = BlokSession(AegisMissionBlok.definition)

    println("============================================================")
    println("  BLOK Experimental Agent-Native Web Framework")
    println("  Showcase: Aegis Mission Control")
    println("  URL:      http://$host:$port")
    println("  Wasm URL: http://$host:$port/wasm")
    println("  Agent CP: http://$host:$port/agent/snapshot")
    println("  MCP HTTP: http://$host:$port/mcp")
    println("  Mode:     $runtimeMode")
    if (agentToken != null) {
        println("  Auth:     Authorization: Bearer $agentToken")
    } else {
        println("  Auth:     DISABLED (BLOK_AGENT_AUTH=disabled)")
    }
    println("  JS Dist:  ${distDir.absolutePath} (exists=${distDir.exists()})")
    println("  WasmDist: ${wasmDistDir.absolutePath} (exists=${wasmDistDir.exists()})")
    println("============================================================")

    embeddedServer(CIO, port = port, host = host) {
        configureBlokServer(
            host = host,
            agentToken = agentToken,
            distDir = distDir,
            wasmDistDir = wasmDistDir,
            jvmTwin = jvmTwin,
            runtimeMode = runtimeMode,
        )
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

/** Resolves the Kotlin/WasmJs webpack distribution directory passed by Gradle `runServer` or local defaults. */
private fun resolveWasmDistDir(): File {
    val fromProp = System.getProperty("blok.wasmDistDir")
    if (!fromProp.isNullOrBlank()) {
        val f = File(fromProp)
        if (f.exists()) return f
    }
    val candidates = listOf(
        File("blok-showcase/build/dist/wasmJs/productionExecutable"),
        File("build/dist/wasmJs/productionExecutable"),
    )
    return candidates.firstOrNull { it.exists() } ?: candidates.first()
}
