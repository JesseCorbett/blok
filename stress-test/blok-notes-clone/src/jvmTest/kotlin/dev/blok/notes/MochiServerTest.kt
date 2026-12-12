package dev.blok.notes

import dev.blok.notes.server.configureMochiServer
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MochiServerTest {

    @Test
    fun ssrHomeHealthSnapshotAndMcpServeCleanly() = testApplication {
        application {
            configureMochiServer()
        }

        val rootRes = client.get("/")
        assertEquals(HttpStatusCode.OK, rootRes.status)
        val html = rootRes.bodyAsText()
        assertTrue(html.contains("blok-synthesized-css"))
        assertTrue(html.contains("blok-snapshot"))
        assertTrue(html.contains("/static/blok-notes-clone.js"))

        val healthRes = client.get("/health")
        assertEquals(HttpStatusCode.OK, healthRes.status)
        assertTrue(healthRes.bodyAsText().contains("mochi-notes-blok"))

        val snapRes = client.get("/agent/snapshot")
        assertEquals(HttpStatusCode.OK, snapRes.status)

        val mcpRes = client.post("/mcp") {
            contentType(ContentType.Application.Json)
            setBody("""{"jsonrpc":"2.0","id":1,"method":"tools/list"}""")
        }
        assertEquals(HttpStatusCode.OK, mcpRes.status)
        assertTrue(mcpRes.bodyAsText().contains("dispatch"))
    }
}
