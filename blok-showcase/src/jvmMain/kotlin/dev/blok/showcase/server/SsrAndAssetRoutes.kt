package dev.blok.showcase.server

import dev.blok.contract.ProjectionId
import dev.blok.runtime.BlokSession
import dev.blok.runtime.flight.RuntimeMode
import dev.blok.runtime.ssr.HtmlRenderer
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.http.content.staticFiles
import io.ktor.server.response.respondBytes
import io.ktor.server.response.respondFile
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import kotlinx.coroutines.sync.withLock
import java.io.File

private val wasmContentType = ContentType("application", "wasm")

/**
 * Registers room-scoped JVM SSR document routes (`/`, `/overview`, `/workstreams`, `/quorum`),
 * Kotlin/WasmJs entrypoint (`/wasm`), and static JS/Wasm distribution assets.
 */
internal fun Route.registerSsrAndAssetRoutes(
    hub: AgentControlHub,
    runtimeMode: RuntimeMode,
    distDir: File,
    wasmDistDir: File,
) {
    suspend fun ApplicationCall.respondSsrDocument() {
        val room = hub.roomFor(resolveRoomId())
        val twin = room.session
        val requestedProjection = request.queryParameters["projection"]?.trim()?.lowercase()?.let { raw ->
            when (raw) {
                "desktop" -> ProjectionId.Desktop
                "mobile" -> ProjectionId.Mobile
                "markup" -> ProjectionId.Markup
                else -> null
            }
        }
        val html = room.mutex.withLock {
            if (requestedProjection != null &&
                requestedProjection in twin.availableProjections &&
                requestedProjection != twin.activeProjectionId
            ) {
                val renderSession = BlokSession(
                    definition = twin.definition,
                    instance = twin.instance.fork("ssr-${requestedProjection.value}"),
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
                    session = twin,
                    scriptSrc = "/blok-showcase.js",
                    includeSnapshotScript = true,
                    runtimeMode = runtimeMode,
                )
            }
        }
        respondText(html, ContentType.Text.Html, HttpStatusCode.OK)
    }

    get("/") { call.respondSsrDocument() }
    get("/overview") { call.respondSsrDocument() }
    get("/workstreams") { call.respondSsrDocument() }
    get("/quorum") { call.respondSsrDocument() }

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

/** Resolves the Kotlin/JS webpack distribution directory passed by Gradle `runServer` or local defaults. */
internal fun resolveWebDistDir(): File {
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
internal fun resolveWasmDistDir(): File {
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
