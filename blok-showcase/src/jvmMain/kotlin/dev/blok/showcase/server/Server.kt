package dev.blok.showcase.server

import dev.blok.runtime.BlokSession
import dev.blok.runtime.ChaosRequestDto
import dev.blok.runtime.DispatchRequestDto
import dev.blok.runtime.SimulateRequestDto
import dev.blok.runtime.TimeTravelRequestDto
import dev.blok.runtime.WsBridgeRequest
import dev.blok.runtime.WsBridgeResponse
import dev.blok.showcase.AegisMissionBlok
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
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
import io.ktor.websocket.Frame
import io.ktor.websocket.WebSocketSession
import io.ktor.websocket.readText
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

@Serializable
data class HealthResponse(
    val status: String,
    val framework: String,
    val browserConnected: Boolean,
    val jvmTwinRevision: Long,
)

private val wireJson = Json {
    encodeDefaults = true
    ignoreUnknownKeys = true
    prettyPrint = true
}

/**
 * Ktor CIO server hosting:
 * 1. The compiled Kotlin/JS browser bundle (`index.html` + `blok-showcase.js`).
 * 2. A live WebSocket hub (`/agent/ws`) connected to the active browser tab.
 * 3. The HTTP JSON Agent Control Plane (`/agent/...`) so external coding agents can
 *    inspect, explain, speculatively fork, time-travel, or drive the live browser tab
 *    without CSS selectors (falling back cleanly to the JVM headless twin when no tab is open).
 */
fun main() {
    val port = System.getenv("PORT")?.toIntOrNull() ?: 8080
    val distDir = resolveWebDistDir()

    // Authoritative JVM headless twin of AegisMissionBlok used when no browser tab is connected.
    val jvmTwin = BlokSession(AegisMissionBlok.definition)

    // Tracks the currently connected browser tab WebSocket and correlates RPC request/replies by ID.
    val activeBrowserWs = AtomicReference<WebSocketSession?>(null)
    val pendingReplies = ConcurrentHashMap<String, CompletableDeferred<WsBridgeResponse>>()
    val reqCounter = AtomicLong(0L)

    /** Forwards an Agent Control Plane op to the live browser tab over WS, or returns null on timeout/offline. */
    suspend fun proxyToBrowserOrNull(request: WsBridgeRequest): WsBridgeResponse? {
        val ws = activeBrowserWs.get() ?: return null
        val deferred = CompletableDeferred<WsBridgeResponse>()
        pendingReplies[request.requestId] = deferred
        return try {
            ws.send(Frame.Text(wireJson.encodeToString(WsBridgeRequest.serializer(), request)))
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
    println("  URL:      http://localhost:$port")
    println("  Agent CP: http://localhost:$port/agent/snapshot")
    println("  Web Dist: ${distDir.absolutePath} (exists=${distDir.exists()})")
    println("============================================================")

    embeddedServer(CIO, port = port, host = "0.0.0.0") {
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
                        browserConnected = activeBrowserWs.get() != null,
                        jvmTwinRevision = jvmTwin.chronicle.currentRevision.value,
                    ),
                )
            }

            // Bi-directional WebSocket channel opened automatically by WindowAgentBridge in the browser.
            webSocket("/agent/ws") {
                activeBrowserWs.set(this)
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
                    activeBrowserWs.compareAndSet(this, null)
                }
            }

            // Returns full Semantic Twin JSON: cells, invariants, A11y/OKLCH audit, history & semantic tree.
            get("/agent/snapshot") {
                val id = "req-${reqCounter.incrementAndGet()}"
                val bridged = proxyToBrowserOrNull(WsBridgeRequest(requestId = id, op = "snapshot"))
                if (bridged != null && bridged.ok) {
                    call.respondText(bridged.payloadJson, ContentType.Application.Json)
                } else {
                    call.respond(jvmTwin.snapshot(source = "jvm-headless-twin"))
                }
            }

            // Backward causal DAG explanation for any SemanticNode (e.g. why a button is disabled).
            get("/agent/explain/{nodeId}") {
                val nodeId = call.parameters["nodeId"] ?: ""
                val id = "req-${reqCounter.incrementAndGet()}"
                val bridged = proxyToBrowserOrNull(WsBridgeRequest(requestId = id, op = "explain", nodeId = nodeId))
                if (bridged != null && bridged.ok) {
                    call.respondText(bridged.payloadJson, ContentType.Application.Json)
                } else {
                    call.respond(jvmTwin.explain(nodeId))
                }
            }

            // Dispatches a typed Intent directly into the live browser tab (wrapped in View Transitions).
            post("/agent/dispatch") {
                val req = call.receive<DispatchRequestDto>()
                val id = "req-${reqCounter.incrementAndGet()}"
                val bridged = proxyToBrowserOrNull(WsBridgeRequest(requestId = id, op = "dispatch", dispatch = req))
                if (bridged != null && bridged.ok) {
                    runCatching { jvmTwin.dispatchEnvelope(req) }
                    call.respondText(bridged.payloadJson, ContentType.Application.Json)
                } else {
                    call.respond(jvmTwin.dispatchEnvelope(req))
                }
            }

            // Speculatively forks MVCC state in memory, runs a sequence of Intents, and returns diffs without touching the DOM.
            post("/agent/simulate") {
                val req = call.receive<SimulateRequestDto>()
                val id = "req-${reqCounter.incrementAndGet()}"
                val bridged = proxyToBrowserOrNull(WsBridgeRequest(requestId = id, op = "simulate", simulate = req))
                if (bridged != null && bridged.ok) {
                    call.respondText(bridged.payloadJson, ContentType.Application.Json)
                } else {
                    call.respond(jvmTwin.simulate(req))
                }
            }

            // Jumps the live browser (and twin) to any historical MVCC RevisionId.
            post("/agent/time-travel") {
                val req = call.receive<TimeTravelRequestDto>()
                val id = "req-${reqCounter.incrementAndGet()}"
                val bridged = proxyToBrowserOrNull(WsBridgeRequest(requestId = id, op = "time-travel", timeTravel = req))
                if (bridged != null && bridged.ok) {
                    call.respondText(bridged.payloadJson, ContentType.Application.Json)
                } else {
                    call.respond(jvmTwin.timeTravel(req.revision, source = "jvm-headless-twin"))
                }
            }

            // Runs a multi-timeline ChaosExplorer invariant & A11y proof burst on demand.
            post("/agent/chaos") {
                val req = runCatching { call.receive<ChaosRequestDto>() }.getOrDefault(ChaosRequestDto())
                val id = "req-${reqCounter.incrementAndGet()}"
                val bridged = proxyToBrowserOrNull(WsBridgeRequest(requestId = id, op = "chaos", chaos = req))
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
