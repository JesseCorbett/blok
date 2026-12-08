package dev.blok.runtime.mcp

import dev.blok.runtime.AgentSnapshot
import dev.blok.runtime.BlokSession
import dev.blok.runtime.BrowserSessionInfoDto
import dev.blok.runtime.ChaosRequestDto
import dev.blok.runtime.DispatchRequestDto
import dev.blok.runtime.DispatchResponseDto
import dev.blok.runtime.NodeExplanationDto
import dev.blok.runtime.SimulateRequestDto
import dev.blok.runtime.SimulateResponseDto
import dev.blok.runtime.flight.FlightRecorder
import dev.blok.spec.ChaosReport
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * Pure multiplatform Model Context Protocol (MCP) JSON-RPC 2.0 server core.
 *
 * Powers both Ktor HTTP (`POST /mcp`) and local `McpStdioMain` stdio transports, exposing
 * 8 structured tools (`blok_snapshot`, `blok_explain_node`, `blok_simulate_intents`,
 * `blok_dispatch`, `blok_time_travel`, `blok_run_chaos`, `blok_list_sessions`, and
 * `blok_export_flight_recorder`).
 *
 * @param Store Domain store type of the backing [BlokSession].
 * @param I Typed intent union of the backing [BlokSession].
 * @param E Typed async effect union of the backing [BlokSession].
 * @param session Default local [BlokSession] used when provider lambdas are not overridden.
 * @param listSessions Returns metadata for currently connected live browser tab sessions.
 * @param snapshotProvider Resolves an [AgentSnapshot] for an optional target browser `sessionId`.
 * @param explainProvider Computes a [NodeExplanationDto] for a `nodeId` and optional `sessionId`.
 * @param simulateProvider Runs a speculative [SimulateRequestDto] against an optional `sessionId`.
 * @param dispatchProvider Dispatches a live [DispatchRequestDto] against an optional `sessionId`.
 * @param timeTravelProvider Time-travels an optional `sessionId` to a historical revision and returns the new snapshot.
 * @param chaosProvider Runs a [ChaosRequestDto] fuzzing burst against an optional `sessionId`.
 * @param flightProvider Exports a Flight Recorder JSON trace for an optional `sessionId`.
 */
class McpServerCore<Store, I : Any, E : Any>(
    private val session: BlokSession<Store, I, E>,
    private val listSessions: () -> List<BrowserSessionInfoDto> = { emptyList() },
    private val snapshotProvider: suspend (String?) -> AgentSnapshot = { session.snapshot("mcp") },
    private val explainProvider: suspend (String, String?) -> NodeExplanationDto = { id, _ -> session.explain(id) },
    private val simulateProvider: suspend (SimulateRequestDto, String?) -> SimulateResponseDto = { req, _ -> session.simulate(req) },
    private val dispatchProvider: suspend (DispatchRequestDto, String?) -> DispatchResponseDto = { req, _ -> session.dispatchEnvelope(req) },
    private val timeTravelProvider: suspend (Long, String?) -> AgentSnapshot = { rev, _ -> session.timeTravel(rev, "mcp") },
    private val chaosProvider: suspend (ChaosRequestDto, String?) -> ChaosReport = { req, _ -> session.runChaos(req) },
    private val flightProvider: suspend (String?) -> String = { FlightRecorder.exportJson(session) },
) {
    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    /**
     * Parses and handles a single raw MCP JSON-RPC 2.0 request or notification payload.
     *
     * Supports `initialize`, `ping`, `tools/list`, `tools/call`, and silently acknowledges
     * `notifications/` messages by returning `null`.
     *
     * @param rawJson Raw JSON-RPC 2.0 request text received from HTTP or stdio transport.
     * @return JSON-RPC 2.0 response string to send back to the client, or `null` for blank input or notifications.
     */
    suspend fun handleJsonRpc(rawJson: String): String? {
        if (rawJson.isBlank()) return null

        val root = try {
            json.parseToJsonElement(rawJson)
        } catch (t: Throwable) {
            return encodeJsonRpcError(JsonNull, -32700, "Parse error: ${t.message ?: "Invalid JSON"}")
        }

        val obj = root as? JsonObject
            ?: return encodeJsonRpcError(JsonNull, -32600, "Invalid Request: expected JSON object")

        val id = obj["id"]
        val method = (obj["method"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
        if (method == null) {
            return if (id == null) null else encodeJsonRpcError(id, -32600, "Invalid Request: missing method")
        }

        if (method == "notifications/initialized" || (id == null && method.startsWith("notifications/"))) {
            return null
        }

        val responseId = id ?: JsonNull

        return when (method) {
            "initialize" -> {
                val result = buildJsonObject {
                    put("protocolVersion", "2024-11-05")
                    putJsonObject("capabilities") {
                        putJsonObject("tools") {}
                    }
                    putJsonObject("serverInfo") {
                        put("name", "blok-mcp")
                        put("version", "0.1.0")
                    }
                }
                encodeJsonRpcResult(responseId, result)
            }

            "ping" -> encodeJsonRpcResult(responseId, JsonObject(emptyMap()))

            "tools/list" -> encodeJsonRpcResult(responseId, buildToolsListResult())

            "tools/call" -> {
                val params = obj["params"] as? JsonObject
                val toolName = (params?.get("name") as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
                val args = (params?.get("arguments") as? JsonObject) ?: JsonObject(emptyMap())
                if (toolName == null) {
                    return encodeJsonRpcResult(
                        responseId,
                        toolCallResult(
                            text = json.encodeToString(
                                JsonObject.serializer(),
                                buildJsonObject { put("error", "Missing tool 'name' in params") },
                            ),
                            isError = true,
                        ),
                    )
                }
                val resultObj = executeToolCall(toolName, args)
                encodeJsonRpcResult(responseId, resultObj)
            }

            else -> {
                if (id == null) null
                else encodeJsonRpcError(responseId, -32601, "Method not found: $method")
            }
        }
    }

    private suspend fun executeToolCall(toolName: String, args: JsonObject): JsonObject {
        val sessionId = args.optionalString("sessionId")
        return try {
            val text = when (toolName) {
                "blok_snapshot" -> {
                    val snap = snapshotProvider(sessionId)
                    json.encodeToString(AgentSnapshot.serializer(), snap)
                }

                "blok_explain_node" -> {
                    val nodeId = args.requireString("nodeId")
                    val explanation = explainProvider(nodeId, sessionId)
                    json.encodeToString(NodeExplanationDto.serializer(), explanation)
                }

                "blok_simulate_intents" -> {
                    val intentsElement = args["intents"] ?: error("Missing required argument 'intents'")
                    val simReq = json.decodeFromJsonElement(
                        SimulateRequestDto.serializer(),
                        buildJsonObject { put("intents", intentsElement) },
                    )
                    val simRes = simulateProvider(simReq, sessionId)
                    json.encodeToString(SimulateResponseDto.serializer(), simRes)
                }

                "blok_dispatch" -> {
                    val intentName = args.requireString("intentName")
                    val payloadJson = when (val p = args["payloadJson"]) {
                        null -> "{}"
                        is JsonPrimitive -> if (p.isString) p.content else p.toString()
                        else -> p.toString()
                    }
                    val res = dispatchProvider(DispatchRequestDto(intentName, payloadJson), sessionId)
                    json.encodeToString(DispatchResponseDto.serializer(), res)
                }

                "blok_time_travel" -> {
                    val revision = (args["revision"] as? JsonPrimitive)?.longOrNull
                        ?: error("Missing required integer argument 'revision'")
                    val snap = timeTravelProvider(revision, sessionId)
                    json.encodeToString(AgentSnapshot.serializer(), snap)
                }

                "blok_run_chaos" -> {
                    val timelines = (args["timelines"] as? JsonPrimitive)?.intOrNull ?: 80
                    val steps = (args["stepsPerTimeline"] as? JsonPrimitive)?.intOrNull ?: 20
                    val seed = (args["seed"] as? JsonPrimitive)?.longOrNull ?: 0xB10C_A9E1L
                    val report = chaosProvider(
                        ChaosRequestDto(timelines = timelines, stepsPerTimeline = steps, seed = seed),
                        sessionId,
                    )
                    json.encodeToString(ChaosReport.serializer(), report)
                }

                "blok_list_sessions" -> {
                    val sessions = listSessions()
                    json.encodeToString(ListSerializer(BrowserSessionInfoDto.serializer()), sessions)
                }

                "blok_export_flight_recorder" -> {
                    flightProvider(sessionId)
                }

                else -> error("Unknown MCP tool: $toolName")
            }
            toolCallResult(text = text, isError = false)
        } catch (t: Throwable) {
            val errJson = json.encodeToString(
                JsonObject.serializer(),
                buildJsonObject { put("error", t.message ?: t.toString()) },
            )
            toolCallResult(text = errJson, isError = true)
        }
    }

    private fun toolCallResult(text: String, isError: Boolean): JsonObject {
        return buildJsonObject {
            putJsonArray("content") {
                add(
                    buildJsonObject {
                        put("type", "text")
                        put("text", text)
                    },
                )
            }
            put("isError", isError)
        }
    }

    private fun buildToolsListResult(): JsonObject {
        val tools = buildJsonArray {
            add(
                toolSchema(
                    name = "blok_snapshot",
                    description = "Capture the full Semantic Twin snapshot: cells, invariants, A11y/OKLCH audit, history, intent catalog, and semantic tree.",
                    properties = mapOf("sessionId" to stringProp("Optional browser tab sessionId")),
                ),
            )
            add(
                toolSchema(
                    name = "blok_explain_node",
                    description = "Trace the backward causal provenance DAG explaining why a SemanticNode is enabled, disabled by SimulatedGuard, or displaying a value.",
                    properties = mapOf(
                        "nodeId" to stringProp("Target SemanticNode ID (e.g. action.promote-production)"),
                        "sessionId" to stringProp("Optional browser tab sessionId"),
                    ),
                    required = listOf("nodeId"),
                ),
            )
            add(
                toolSchema(
                    name = "blok_simulate_intents",
                    description = "Speculatively fork MVCC Chronicle state in memory, run a sequence of intents, and return cell + semantic UI diffs without mutating live state.",
                    properties = mapOf(
                        "intents" to buildJsonObject {
                            put("type", "array")
                            put("description", "Ordered list of { intentName, payloadJson } intents to simulate")
                            putJsonObject("items") {
                                put("type", "object")
                                putJsonObject("properties") {
                                    put("intentName", stringProp("Typed intent name"))
                                    put("payloadJson", stringProp("Serialized intent JSON payload"))
                                }
                                putJsonArray("required") {
                                    add(JsonPrimitive("intentName"))
                                }
                            }
                        },
                        "sessionId" to stringProp("Optional browser tab sessionId"),
                    ),
                    required = listOf("intents"),
                ),
            )
            add(
                toolSchema(
                    name = "blok_dispatch",
                    description = "Dispatch a typed intent transaction against the live Blok session.",
                    properties = mapOf(
                        "intentName" to stringProp("Typed intent name from intentCatalog"),
                        "payloadJson" to stringProp("Serialized intent JSON payload"),
                        "sessionId" to stringProp("Optional browser tab sessionId"),
                    ),
                    required = listOf("intentName"),
                ),
            )
            add(
                toolSchema(
                    name = "blok_time_travel",
                    description = "Time-travel the Blok Chronicle to any retained historical MVCC RevisionId.",
                    properties = mapOf(
                        "revision" to buildJsonObject {
                            put("type", "integer")
                            put("description", "Target MVCC revision number")
                        },
                        "sessionId" to stringProp("Optional browser tab sessionId"),
                    ),
                    required = listOf("revision"),
                ),
            )
            add(
                toolSchema(
                    name = "blok_run_chaos",
                    description = "Run a multi-timeline ChaosExplorer invariant and A11y proof exploration burst.",
                    properties = mapOf(
                        "timelines" to intProp("Number of timelines to explore (default 80)"),
                        "stepsPerTimeline" to intProp("Steps per timeline (default 20)"),
                        "seed" to intProp("Deterministic PRNG seed"),
                        "sessionId" to stringProp("Optional browser tab sessionId"),
                    ),
                ),
            )
            add(
                toolSchema(
                    name = "blok_list_sessions",
                    description = "List all live browser tab sessions connected over /agent/ws.",
                    properties = emptyMap(),
                ),
            )
            add(
                toolSchema(
                    name = "blok_export_flight_recorder",
                    description = "Export the session's MVCC revision log as a replayable FlightRecorder JSON trace.",
                    properties = mapOf("sessionId" to stringProp("Optional browser tab sessionId")),
                ),
            )
        }
        return buildJsonObject { put("tools", tools) }
    }

    private fun toolSchema(
        name: String,
        description: String,
        properties: Map<String, JsonObject>,
        required: List<String> = emptyList(),
    ): JsonObject {
        return buildJsonObject {
            put("name", name)
            put("description", description)
            putJsonObject("inputSchema") {
                put("type", "object")
                putJsonObject("properties") {
                    for ((k, v) in properties) {
                        put(k, v)
                    }
                }
                if (required.isNotEmpty()) {
                    putJsonArray("required") {
                        for (r in required) add(JsonPrimitive(r))
                    }
                }
            }
        }
    }

    private fun stringProp(description: String): JsonObject = buildJsonObject {
        put("type", "string")
        put("description", description)
    }

    private fun intProp(description: String): JsonObject = buildJsonObject {
        put("type", "integer")
        put("description", description)
    }

    private fun JsonObject.optionalString(key: String): String? {
        return (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.takeIf { it.isNotBlank() }
    }

    private fun JsonObject.requireString(key: String): String {
        return optionalString(key) ?: error("Missing required argument '$key'")
    }

    private fun encodeJsonRpcResult(id: JsonElement, result: JsonObject): String {
        return json.encodeToString(
            JsonObject.serializer(),
            buildJsonObject {
                put("jsonrpc", "2.0")
                put("id", id)
                put("result", result)
            },
        )
    }

    private fun encodeJsonRpcError(id: JsonElement, code: Int, message: String): String {
        return json.encodeToString(
            JsonObject.serializer(),
            buildJsonObject {
                put("jsonrpc", "2.0")
                put("id", id)
                putJsonObject("error") {
                    put("code", code)
                    put("message", message)
                }
            },
        )
    }
}
