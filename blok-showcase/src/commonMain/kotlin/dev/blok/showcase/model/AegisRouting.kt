package dev.blok.showcase.model

import dev.blok.routing.RouteCodec
import kotlinx.serialization.Serializable

/**
 * Typed Chronicle-native routes for Aegis Mission Control.
 */
@Serializable
enum class AegisRoute(val label: String, val path: String) {
    Overview("Overview", "/overview"),
    Workstreams("Workstreams", "/workstreams"),
    Quorum("Quorum", "/quorum"),
}

/**
 * Bidirectional URL codec mapping [AegisRoute] values to `/overview` (and `/`),
 * `/workstreams`, and `/quorum`.
 */
object AegisRouteCodec : RouteCodec<AegisRoute> {
    override fun encodePath(route: AegisRoute): String = route.path

    override fun decodePath(path: String): AegisRoute {
        val normalized = path.trim().lowercase().trimEnd('/')
        return when (normalized) {
            "/workstreams" -> AegisRoute.Workstreams
            "/quorum" -> AegisRoute.Quorum
            "", "/", "/overview", "/wasm" -> AegisRoute.Overview
            else -> AegisRoute.Overview
        }
    }
}
