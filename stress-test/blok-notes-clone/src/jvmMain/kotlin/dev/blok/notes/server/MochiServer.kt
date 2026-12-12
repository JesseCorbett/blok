package dev.blok.notes.server

import dev.blok.notes.model.MochiAppBlok
import dev.blok.notes.model.MochiIntent
import dev.blok.notes.model.MochiStore
import dev.blok.notes.theme.MOCHI_FAVICON_DATA_URI
import dev.blok.runtime.BlokSession
import dev.blok.runtime.ChaosRequestDto
import dev.blok.runtime.DispatchRequestDto
import dev.blok.runtime.SimulateRequestDto
import dev.blok.runtime.flight.RuntimeMode
import dev.blok.runtime.mcp.McpServerCore
import dev.blok.runtime.ssr.HtmlRenderer
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.request.receive
import io.ktor.server.request.receiveText
import io.ktor.server.response.respond
import io.ktor.server.response.respondFile
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class MochiHealthResponse(
    val status: String,
    val app: String,
    val port: Int,
)

/**
 * Configures Ktor routes for Mochi Notes (SSR document, JS hydration bundle,
 * health check, Agent Control Plane endpoints, and MCP JSON-RPC 2.0 endpoint).
 */
fun Application.configureMochiServer(
    runtimeMode: RuntimeMode = resolveRuntimeMode(),
    port: Int = 8090,
) {
    val wireJson = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }
    install(ContentNegotiation) {
        json(wireJson)
    }

    val session: BlokSession<MochiStore, MochiIntent, Unit> = BlokSession(MochiAppBlok.definition)
    val sessionMutex = Mutex()
    val mcpCore = McpServerCore(session)

    routing {
        get("/") {
            val html = sessionMutex.withLock {
                HtmlRenderer.renderDocument(
                    session = session,
                    scriptSrc = "/static/blok-notes-clone.js",
                    includeSnapshotScript = true,
                    runtimeMode = runtimeMode,
                    faviconHref = MOCHI_FAVICON_DATA_URI,
                )
            }
            call.respondText(html, ContentType.Text.Html, HttpStatusCode.OK)
        }

        get("/static/blok-notes-clone.js") {
            val jsFile = locateJsBundleFile()
            if (jsFile != null && jsFile.isFile) {
                call.respondFile(jsFile)
            } else {
                call.respondText(
                    text = "// blok-notes-clone.js not found — build :blok-notes-clone:jsBrowserDistribution first.",
                    contentType = ContentType.Application.JavaScript,
                    status = HttpStatusCode.NotFound,
                )
            }
        }

        get("/favicon.ico") {
            call.respond(HttpStatusCode.NoContent)
        }

        get("/health") {
            call.respond(
                MochiHealthResponse(
                    status = "ok",
                    app = "mochi-notes-blok",
                    port = port,
                ),
            )
        }

        get("/agent/snapshot") {
            val snap = sessionMutex.withLock { session.snapshot(source = "jvm-mochi-server") }
            call.respond(snap)
        }

        get("/agent/explain/{nodeId}") {
            val nodeId = call.parameters["nodeId"].orEmpty()
            val explanation = sessionMutex.withLock { session.explain(nodeId) }
            call.respond(explanation)
        }

        post("/agent/dispatch") {
            val req = call.receive<DispatchRequestDto>()
            val outcome = sessionMutex.withLock { session.dispatchEnvelope(req) }
            call.respond(outcome)
        }

        post("/agent/simulate") {
            val req = call.receive<SimulateRequestDto>()
            val sim = sessionMutex.withLock { session.simulate(req) }
            call.respond(sim)
        }

        post("/agent/chaos") {
            val req = runCatching { call.receive<ChaosRequestDto>() }.getOrDefault(ChaosRequestDto())
            val report = sessionMutex.withLock { session.runChaos(req) }
            call.respond(report)
        }

        post("/mcp") {
            val body = call.receiveText()
            val responseJson = sessionMutex.withLock { mcpCore.handleJsonRpc(body) }
            if (responseJson == null) {
                call.respond(HttpStatusCode.Accepted)
            } else {
                call.respondText(responseJson, ContentType.Application.Json, HttpStatusCode.OK)
            }
        }
    }
}

internal fun resolveRuntimeMode(): RuntimeMode {
    val raw = System.getProperty("blok.runtime.mode")
        ?: System.getenv("BLOK_RUNTIME_MODE")
        ?: "development"
    return if (raw.equals("production", ignoreCase = true)) {
        RuntimeMode.Production
    } else {
        RuntimeMode.Development
    }
}

private fun locateJsBundleFile(): File? {
    val candidates = buildList {
        System.getProperty("blok.notes.js.dist")?.let { dir ->
            add(File(dir, "blok-notes-clone.js"))
        }
        add(File("stress-test/blok-notes-clone/build/dist/js/productionExecutable/blok-notes-clone.js"))
        add(File("build/dist/js/productionExecutable/blok-notes-clone.js"))
    }
    return candidates.firstOrNull { it.isFile }
}

/**
 * Boots the embedded Ktor CIO server for Mochi Notes (Blok Clone) on `http://127.0.0.1:8090`.
 */
fun main() {
    val port = (System.getenv("PORT")?.toIntOrNull() ?: 8090)
    val host = System.getenv("HOST") ?: "127.0.0.1"
    val mode = resolveRuntimeMode()
    println("Mochi Notes (Blok Clone) running at http://$host:$port [runtimeMode=${mode.name}]")
    embeddedServer(CIO, port = port, host = host) {
        configureMochiServer(runtimeMode = mode, port = port)
    }.start(wait = true)
}
