package dev.blok.showcase.server

import dev.blok.runtime.flight.RuntimeMode
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.response.respondText
import java.net.URI
import java.security.MessageDigest
import java.security.SecureRandom

internal fun generateRandomToken(length: Int = 24): String {
    val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"
    val rng = SecureRandom()
    return buildString(length) {
        repeat(length) {
            append(alphabet[rng.nextInt(alphabet.length)])
        }
    }
}

internal fun constantTimeEquals(a: String, b: String): Boolean {
    return MessageDigest.isEqual(a.toByteArray(Charsets.UTF_8), b.toByteArray(Charsets.UTF_8))
}

internal fun extractBearerToken(header: String?): String? {
    if (header.isNullOrBlank()) return null
    if (!header.startsWith("Bearer ")) return null
    return header.removePrefix("Bearer ").trim().takeIf { it.isNotEmpty() }
}

internal suspend fun ApplicationCall.requireAgentAuth(expectedToken: String?): Boolean {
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

internal fun isAllowedSameOrigin(originHeader: String?, host: String): Boolean {
    if (originHeader.isNullOrBlank()) return true
    val originHost = runCatching { URI(originHeader).host?.lowercase() }.getOrNull() ?: return false
    return originHost == host.lowercase() || originHost == "localhost" || originHost == "127.0.0.1" || originHost == "::1"
}

internal fun resolveAgentTokenFromEnv(): String? {
    val authDisabled = System.getenv("BLOK_AGENT_AUTH") == "disabled"
    return if (authDisabled) {
        null
    } else {
        System.getenv("BLOK_AGENT_TOKEN")?.takeIf { it.isNotBlank() } ?: generateRandomToken(24)
    }
}

internal fun resolveRuntimeModeFromEnv(): RuntimeMode {
    return if (System.getenv("BLOK_RUNTIME_MODE")?.equals("production", ignoreCase = true) == true) {
        RuntimeMode.Production
    } else {
        RuntimeMode.Development
    }
}
