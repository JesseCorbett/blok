package dev.blok.showcase

import dev.blok.runtime.AgentSnapshot
import dev.blok.runtime.BlokSession
import dev.blok.runtime.DispatchRequestDto
import dev.blok.runtime.DispatchResponseDto
import dev.blok.runtime.NodeExplanationDto
import dev.blok.runtime.SimulateResponseDto
import dev.blok.runtime.sync.SyncEnvelope
import dev.blok.showcase.model.AegisIntent
import dev.blok.showcase.model.ReleaseEnvironment
import dev.blok.showcase.model.SafetyGate
import dev.blok.showcase.server.HealthResponse
import dev.blok.showcase.server.configureBlokServer
import io.ktor.client.plugins.websocket.WebSockets as ClientWebSockets
import io.ktor.client.plugins.websocket.webSocketSession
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
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import io.ktor.websocket.readText
import kotlinx.coroutines.withTimeoutOrNull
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

    @Test
    fun multiTenantRoomIsolationSeparatesHttpSsrMcpAndWebSocketSync() = testApplication {
        val token = "room-isolation-token"
        application {
            configureBlokServer(agentToken = token)
        }

        val codec = AegisMissionBlok.intentCodec
        val budgetReq = DispatchRequestDto(
            intentName = codec.intentName(AegisIntent.SetTokenBudgetCap(140_000)),
            payloadJson = codec.encodePayload(AegisIntent.SetTokenBudgetCap(140_000)),
        )

        // 1. Mutate room "alpha" via ?room=alpha
        val dispatchAlpha = client.post("/agent/dispatch?room=alpha") {
            header(HttpHeaders.Authorization, "Bearer $token")
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(DispatchRequestDto.serializer(), budgetReq))
        }
        assertEquals(HttpStatusCode.OK, dispatchAlpha.status)
        val alphaRes = json.decodeFromString(DispatchResponseDto.serializer(), dispatchAlpha.bodyAsText())
        assertTrue(alphaRes.accepted)
        assertEquals(1L, alphaRes.revision)

        // 2. Verify X-Blok-Room: alpha sees revision 1 & budget 140000, while beta and default remain at rev 0
        val snapAlpha = json.decodeFromString(
            AgentSnapshot.serializer(),
            client.get("/agent/snapshot") {
                header(HttpHeaders.Authorization, "Bearer $token")
                header("X-Blok-Room", "alpha")
            }.bodyAsText(),
        )
        assertEquals(1L, snapAlpha.revision)
        assertEquals("140000", snapAlpha.cells.first { it.cellId.value == "aegis.maxTokenBudget" }.valueRepr)

        val snapBeta = json.decodeFromString(
            AgentSnapshot.serializer(),
            client.get("/agent/snapshot?room=beta") {
                header(HttpHeaders.Authorization, "Bearer $token")
            }.bodyAsText(),
        )
        assertEquals(0L, snapBeta.revision)
        assertEquals("100000", snapBeta.cells.first { it.cellId.value == "aegis.maxTokenBudget" }.valueRepr)

        val snapDefault = json.decodeFromString(
            AgentSnapshot.serializer(),
            client.get("/agent/snapshot") {
                header(HttpHeaders.Authorization, "Bearer $token")
            }.bodyAsText(),
        )
        assertEquals(0L, snapDefault.revision)

        // 3. Verify SSR and /api/health honor ?room=<id>
        val healthAlpha = json.decodeFromString(
            HealthResponse.serializer(),
            client.get("/api/health?room=alpha").bodyAsText(),
        )
        assertEquals(1L, healthAlpha.jvmTwinRevision)
        val healthDefault = json.decodeFromString(
            HealthResponse.serializer(),
            client.get("/api/health").bodyAsText(),
        )
        assertEquals(0L, healthDefault.jvmTwinRevision)

        val ssrAlpha = client.get("/?room=alpha").bodyAsText()
        assertTrue(ssrAlpha.contains("\"revision\":1"))
        val ssrBeta = client.get("/?room=beta").bodyAsText()
        assertTrue(ssrBeta.contains("\"revision\":0"))

        // 3b. Verify MCP POST /mcp?room=<id> isolates snapshots per room
        val mcpSnapPayload = """{"jsonrpc":"2.0","id":10,"method":"tools/call","params":{"name":"blok_snapshot","arguments":{}}}"""
        val mcpAlphaText = json.parseToJsonElement(
            client.post("/mcp?room=alpha") {
                header(HttpHeaders.Authorization, "Bearer $token")
                contentType(ContentType.Application.Json)
                setBody(mcpSnapPayload)
            }.bodyAsText(),
        ).jsonObject["result"]!!.jsonObject["content"]!!.jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content
        val mcpBetaText = json.parseToJsonElement(
            client.post("/mcp?room=beta") {
                header(HttpHeaders.Authorization, "Bearer $token")
                contentType(ContentType.Application.Json)
                setBody(mcpSnapPayload)
            }.bodyAsText(),
        ).jsonObject["result"]!!.jsonObject["content"]!!.jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content
        assertEquals(1L, json.decodeFromString(AgentSnapshot.serializer(), mcpAlphaText).revision)
        assertEquals(0L, json.decodeFromString(AgentSnapshot.serializer(), mcpBetaText).revision)

        // 4. Verify WebSocket InitialSync hydration, room-isolated ServerCommit broadcasts, and ServerRollback canonicalCellsJson
        val wsClient = createClient {
            install(ClientWebSockets)
        }
        val wsAlpha1 = wsClient.webSocketSession("/agent/ws?sessionId=a1&room=alpha&token=$token")
        val wsAlpha2 = wsClient.webSocketSession("/agent/ws?sessionId=a2&room=alpha&token=$token")
        val wsBeta = wsClient.webSocketSession("/agent/ws?sessionId=b1&room=beta&token=$token")

        try {
            val initAlpha1 = json.decodeFromString(
                SyncEnvelope.serializer(),
                (wsAlpha1.incoming.receive() as Frame.Text).readText(),
            ) as SyncEnvelope.InitialSync
            val initAlpha2 = json.decodeFromString(
                SyncEnvelope.serializer(),
                (wsAlpha2.incoming.receive() as Frame.Text).readText(),
            ) as SyncEnvelope.InitialSync
            val initBeta = json.decodeFromString(
                SyncEnvelope.serializer(),
                (wsBeta.incoming.receive() as Frame.Text).readText(),
            ) as SyncEnvelope.InitialSync

            assertEquals(1L, initAlpha1.canonicalRevision)
            assertEquals("140000", initAlpha1.cellValuesJson["aegis.maxTokenBudget"])
            assertEquals(1L, initAlpha2.canonicalRevision)
            assertEquals(0L, initBeta.canonicalRevision)
            assertEquals("100000", initBeta.cellValuesJson["aegis.maxTokenBudget"])

            // Hydrate a fresh client BlokSession directly from InitialSync payload
            val hydratedClient = BlokSession(AegisMissionBlok.definition)
            val hydratedCount = hydratedClient.chronicle.importSerializedSnapshot(
                initAlpha1.cellValuesJson,
                dev.blok.chronicle.RevisionId(initAlpha1.canonicalRevision),
            )
            assertTrue(hydratedCount > 0)
            assertEquals(140_000, hydratedClient.chronicle.readNow { hydratedClient.store.maxTokenBudget.value })

            // Send valid ClientIntent in room alpha -> both alpha tabs receive ServerCommit, beta receives NOTHING
            val commitIntent = AegisIntent.SetTokenBudgetCap(120_000)
            val clientIntent = SyncEnvelope.ClientIntent(
                txId = "tx-a1-1",
                sessionId = "a1",
                baseRevision = 1L,
                intentName = codec.intentName(commitIntent),
                payloadJson = codec.encodePayload(commitIntent),
            )
            wsAlpha1.send(Frame.Text(json.encodeToString(SyncEnvelope.serializer(), clientIntent)))

            val commit1 = json.decodeFromString(
                SyncEnvelope.serializer(),
                (wsAlpha1.incoming.receive() as Frame.Text).readText(),
            ) as SyncEnvelope.ServerCommit
            val commit2 = json.decodeFromString(
                SyncEnvelope.serializer(),
                (wsAlpha2.incoming.receive() as Frame.Text).readText(),
            ) as SyncEnvelope.ServerCommit
            assertEquals("tx-a1-1", commit1.txId)
            assertEquals(2L, commit1.canonicalRevision)
            assertEquals("tx-a1-1", commit2.txId)
            assertEquals(2L, commit2.canonicalRevision)

            val leakedToBeta = withTimeoutOrNull(250L) { wsBeta.incoming.receive() }
            assertEquals(null, leakedToBeta, "Room beta must NOT receive ServerCommit broadcast from room alpha")

            // Send invariant-violating ClientIntent in room alpha -> receives ServerRollback with canonicalCellsJson
            val blockedIntent = AegisIntent.PromoteEnvironment(ReleaseEnvironment.Production)
            val rejectedClientIntent = SyncEnvelope.ClientIntent(
                txId = "tx-a1-2",
                sessionId = "a1",
                baseRevision = 2L,
                intentName = codec.intentName(blockedIntent),
                payloadJson = codec.encodePayload(blockedIntent),
            )
            wsAlpha1.send(Frame.Text(json.encodeToString(SyncEnvelope.serializer(), rejectedClientIntent)))

            val rollback = json.decodeFromString(
                SyncEnvelope.serializer(),
                (wsAlpha1.incoming.receive() as Frame.Text).readText(),
            ) as SyncEnvelope.ServerRollback
            assertEquals("tx-a1-2", rollback.txId)
            assertEquals(2L, rollback.canonicalRevision)
            assertTrue(rollback.violations.isNotEmpty())
            assertEquals("120000", rollback.canonicalCellsJson["aegis.maxTokenBudget"])
        } finally {
            wsAlpha1.close()
            wsAlpha2.close()
            wsBeta.close()
        }
    }
}
