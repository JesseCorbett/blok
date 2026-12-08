package dev.blok.showcase.server

import dev.blok.runtime.BlokSession
import dev.blok.runtime.flight.RuntimeMode
import dev.blok.showcase.AegisMissionBlok
import dev.blok.showcase.model.AegisEffect
import dev.blok.showcase.model.AegisIntent
import dev.blok.showcase.state.AegisStore
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.response.respond
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import io.ktor.server.websocket.WebSockets
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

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
 * Configures Ktor routes, WebSocket MVCC sync hub, SSR document rendering,
 * Kotlin/WasmJs bundle routes, Agent Control Plane endpoints, and native `POST /mcp`.
 *
 * Route implementations live in:
 * - [AgentBridgeRoutes.kt]: `/agent/ws`, `/agent/...`, and `POST /mcp`
 * - [SsrAndAssetRoutes.kt]: JVM SSR routes (`/`, `/overview`, `/workstreams`, `/quorum`) & JS/Wasm bundles
 * - [ServerAuth.kt]: Bearer token validation and same-origin WebSocket checks
 */
fun Application.configureBlokServer(
    host: String = "127.0.0.1",
    agentToken: String? = resolveAgentTokenFromEnv(),
    distDir: File = resolveWebDistDir(),
    wasmDistDir: File = resolveWasmDistDir(),
    jvmTwin: BlokSession<AegisStore, AegisIntent, AegisEffect> = BlokSession(AegisMissionBlok.definition),
    runtimeMode: RuntimeMode = resolveRuntimeModeFromEnv(),
) {
    val hub = AgentControlHub(jvmTwin = jvmTwin, wireJson = wireJson)

    install(ContentNegotiation) {
        json(wireJson)
    }
    install(WebSockets)

    routing {
        get("/api/health") {
            val room = hub.roomFor(call.resolveRoomId())
            call.respond(
                HealthResponse(
                    status = "ok",
                    framework = "Blok 0.1.0-experimental",
                    browserConnected = room.browserTabs.isNotEmpty(),
                    jvmTwinRevision = room.session.chronicle.currentRevision.value,
                ),
            )
        }

        registerAgentBridgeAndMcpRoutes(
            host = host,
            agentToken = agentToken,
            hub = hub,
            wireJson = wireJson,
        )

        registerSsrAndAssetRoutes(
            hub = hub,
            runtimeMode = runtimeMode,
            distDir = distDir,
            wasmDistDir = wasmDistDir,
        )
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
