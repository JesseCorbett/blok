package dev.blok.showcase

import dev.blok.runtime.AgentSnapshot
import dev.blok.runtime.DispatchResponseDto
import dev.blok.runtime.NodeExplanationDto
import dev.blok.runtime.SimulateResponseDto
import dev.blok.showcase.model.AegisIntent
import dev.blok.showcase.model.SafetyGate
import dev.blok.showcase.server.configureBlokServer
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.testApplication
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ServerAndMcpTest {

    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    @Test
    fun ssrRoutesRenderHtmlWithSynthesizedCssSnapshotAndSemanticNodes() = testApplication {
        application {
            configureBlokServer(agentToken = "test-token")
        }

        for (route in listOf("/", "/overview", "/workstreams", "/quorum")) {
            val response = client.get(route)
            assertEquals(HttpStatusCode.OK, response.status, "Expected 200 OK for $route")
            val html = response.bodyAsText()
            assertTrue(html.contains("<h1"), "$route SSR HTML must contain <h1")
            assertTrue(html.contains("blok-synthesized-css"), "$route SSR HTML must contain blok-synthesized-css")
            assertTrue(html.contains("blok-snapshot"), "$route SSR HTML must contain blok-snapshot")
            assertTrue(html.contains("data-blok-node"), "$route SSR HTML must contain data-blok-node")
        }
    }

    @Test
    fun ssrSupportsProjectionQueryParameterWithoutMutatingTwin() = testApplication {
        val token = "proj-test-token"
        application {
            configureBlokServer(agentToken = token)
        }

        for (proj in listOf("desktop", "mobile", "markup")) {
            val response = client.get("/?projection=$proj")
            assertEquals(HttpStatusCode.OK, response.status, "Expected 200 OK for /?projection=$proj")
            val html = response.bodyAsText()
            assertTrue(html.contains("<h1"), "Projection $proj SSR HTML must contain <h1")
            assertTrue(html.contains("\"activeProjection\":\"$proj\""), "Expected activeProjection=$proj in snapshot")
        }

        val snapRes = client.get("/agent/snapshot") {
            header(HttpHeaders.Authorization, "Bearer $token")
        }
        assertEquals(HttpStatusCode.OK, snapRes.status)
        val snapshot = json.decodeFromString(AgentSnapshot.serializer(), snapRes.bodyAsText())
        assertEquals("desktop", snapshot.activeProjection)
    }

    @Test
    fun agentSnapshotAndMcpEnforceBearerTokenAuth() = testApplication {
        val token = "blok-test-secret-token"
        application {
            configureBlokServer(agentToken = token)
        }

        val unauthSnap = client.get("/agent/snapshot")
        assertEquals(HttpStatusCode.Unauthorized, unauthSnap.status)

        val wrongSnap = client.get("/agent/snapshot") {
            header(HttpHeaders.Authorization, "Bearer wrong-token")
        }
        assertEquals(HttpStatusCode.Unauthorized, wrongSnap.status)

        val authSnap = client.get("/agent/snapshot") {
            header(HttpHeaders.Authorization, "Bearer $token")
        }
        assertEquals(HttpStatusCode.OK, authSnap.status)

        val initBody = """{"jsonrpc":"2.0","id":1,"method":"initialize","params":{}}"""
        val unauthMcp = client.post("/mcp") {
            contentType(ContentType.Application.Json)
            setBody(initBody)
        }
        assertEquals(HttpStatusCode.Unauthorized, unauthMcp.status)

        val authMcp = client.post("/mcp") {
            header(HttpHeaders.Authorization, "Bearer $token")
            contentType(ContentType.Application.Json)
            setBody(initBody)
        }
        assertEquals(HttpStatusCode.OK, authMcp.status)
    }

    @Test
    fun mcpEndpointHandlesInitializeToolsListAndToolCalls() = testApplication {
        val token = "mcp-secret-token"
        application {
            configureBlokServer(agentToken = token)
        }

        suspend fun postMcp(payload: String): String {
            val res = client.post("/mcp") {
                header(HttpHeaders.Authorization, "Bearer $token")
                contentType(ContentType.Application.Json)
                setBody(payload)
            }
            assertEquals(HttpStatusCode.OK, res.status)
            return res.bodyAsText()
        }

        // 1. initialize
        val initResp = json.parseToJsonElement(
            postMcp("""{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2024-11-05"}}"""),
        ).jsonObject
        val initResult = initResp["result"]!!.jsonObject
        assertEquals("2024-11-05", initResult["protocolVersion"]!!.jsonPrimitive.content)
        assertEquals("blok-mcp", initResult["serverInfo"]!!.jsonObject["name"]!!.jsonPrimitive.content)

        // 2. notifications/initialized -> 202 Accepted (no JSON-RPC response)
        val notifRes = client.post("/mcp") {
            header(HttpHeaders.Authorization, "Bearer $token")
            contentType(ContentType.Application.Json)
            setBody("""{"jsonrpc":"2.0","method":"notifications/initialized"}""")
        }
        assertEquals(HttpStatusCode.Accepted, notifRes.status)

        // 3. tools/list
        val listResp = json.parseToJsonElement(
            postMcp("""{"jsonrpc":"2.0","id":2,"method":"tools/list"}"""),
        ).jsonObject
        val toolNames = listResp["result"]!!.jsonObject["tools"]!!.jsonArray
            .map { it.jsonObject["name"]!!.jsonPrimitive.content }
            .toSet()
        assertEquals(
            setOf(
                "blok_snapshot",
                "blok_explain_node",
                "blok_simulate_intents",
                "blok_dispatch",
                "blok_time_travel",
                "blok_run_chaos",
                "blok_list_sessions",
                "blok_export_flight_recorder",
            ),
            toolNames,
        )

        // 4. tools/call: blok_snapshot
        val snapRpc = json.parseToJsonElement(
            postMcp("""{"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"blok_snapshot","arguments":{}}}"""),
        ).jsonObject
        val snapResult = snapRpc["result"]!!.jsonObject
        assertFalse(snapResult["isError"]!!.jsonPrimitive.booleanOrNull == true)
        val snapText = snapResult["content"]!!.jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content
        val snapshot = json.decodeFromString(AgentSnapshot.serializer(), snapText)
        assertEquals("blok.aegis.mission-control", snapshot.blokId)

        // 5. tools/call: blok_explain_node
        val explainRpc = json.parseToJsonElement(
            postMcp("""{"jsonrpc":"2.0","id":4,"method":"tools/call","params":{"name":"blok_explain_node","arguments":{"nodeId":"action.promote-production"}}}"""),
        ).jsonObject
        val explainResult = explainRpc["result"]!!.jsonObject
        assertFalse(explainResult["isError"]!!.jsonPrimitive.booleanOrNull == true)
        val explanation = json.decodeFromString(
            NodeExplanationDto.serializer(),
            explainResult["content"]!!.jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content,
        )
        assertTrue(explanation.found)
        assertTrue(explanation.disabled)

        // 6. tools/call: blok_simulate_intents
        val codec = AegisMissionBlok.intentCodec
        val simIntentsJson = listOf(
            AegisIntent.ToggleSafetyGate(SafetyGate.SpecFuzzer),
            AegisIntent.ToggleSafetyGate(SafetyGate.CanarySlo),
            AegisIntent.CompleteVerification("ws-oklch"),
            AegisIntent.CompleteVerification("ws-subgrid"),
        ).joinToString(",") { intent ->
            val name = codec.intentName(intent)
            val payloadStr = json.encodeToString(String.serializer(), codec.encodePayload(intent))
            """{"intentName":"$name","payloadJson":$payloadStr}"""
        }
        val simRpc = json.parseToJsonElement(
            postMcp("""{"jsonrpc":"2.0","id":5,"method":"tools/call","params":{"name":"blok_simulate_intents","arguments":{"intents":[$simIntentsJson]}}}"""),
        ).jsonObject
        val simResult = simRpc["result"]!!.jsonObject
        assertFalse(simResult["isError"]!!.jsonPrimitive.booleanOrNull == true)
        val simDto = json.decodeFromString(
            SimulateResponseDto.serializer(),
            simResult["content"]!!.jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content,
        )
        assertTrue(simDto.allAccepted)
        assertTrue("action.promote-production" in simDto.semanticDiff.newlyUnlockedActions)

        // 7. tools/call: blok_dispatch then blok_export_flight_recorder
        val togglePayload = json.encodeToString(
            String.serializer(),
            codec.encodePayload(AegisIntent.ToggleTheme),
        )
        val dispatchRpc = json.parseToJsonElement(
            postMcp("""{"jsonrpc":"2.0","id":6,"method":"tools/call","params":{"name":"blok_dispatch","arguments":{"intentName":"ToggleTheme","payloadJson":$togglePayload}}}"""),
        ).jsonObject
        val dispatchResult = dispatchRpc["result"]!!.jsonObject
        assertFalse(dispatchResult["isError"]!!.jsonPrimitive.booleanOrNull == true)
        val dispatchDto = json.decodeFromString(
            DispatchResponseDto.serializer(),
            dispatchResult["content"]!!.jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content,
        )
        assertTrue(dispatchDto.accepted)
        assertEquals(1L, dispatchDto.revision)

        val flightRpc = json.parseToJsonElement(
            postMcp("""{"jsonrpc":"2.0","id":7,"method":"tools/call","params":{"name":"blok_export_flight_recorder","arguments":{}}}"""),
        ).jsonObject
        val flightResult = flightRpc["result"]!!.jsonObject
        assertFalse(flightResult["isError"]!!.jsonPrimitive.booleanOrNull == true)
        val flightText = flightResult["content"]!!.jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content
        assertTrue(flightText.contains("blok.aegis.mission-control"))
        assertTrue(flightText.contains("ToggleTheme"))
    }
}
