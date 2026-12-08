# Cookbook: Using the Live `AgentCortex` Protocol

**Problem:** Coding agents debugging a live browser app normally have to parse messy HTML, guess CSS selectors, and mutate live UI state just to see what happens next.

**Solution:** Use `window.__BLOK_AGENT__`, the in-browser `AgentCortexHud`, the Bearer-authenticated Ktor `/agent/*` HTTP endpoints bridged over `/agent/ws`, and native MCP (`POST /mcp` + `stdio`).

---

## 1. Authentication & Security (`BLOK_AGENT_TOKEN`)

By default, the Ktor Control Plane binds to `127.0.0.1:8080` and protects all `/agent/*` and `POST /mcp` endpoints with a Bearer token:

- **Auto-generated or explicit token:** Set `BLOK_AGENT_TOKEN=my-secret` before starting `runServer`, or copy the random 24-character token printed in the server startup banner.
- **Browser WebSocket auth:** Same-origin browser tabs connect to `/agent/ws` automatically, or pass `?token=...`, `<meta name="blok-agent-token" content="...">`, or `localStorage.getItem("blok_agent_token")`.
- **Disable auth for local-only testing:** Set `BLOK_AGENT_AUTH=disabled` (not recommended outside isolated local sandboxes).
- **Production lockdown (`BLOK_RUNTIME_MODE=production`):** Hides the `Agent Cortex` header button and disables mutating `window.__BLOK_AGENT__` RPCs (`dispatch`, `clickNode`, `inputNode`, `timeTravel`), leaving only read-only `FlightRecorder` export enabled.

---

## 2. In Browser DevTools Console (`window.__BLOK_AGENT__`)

When any Blok app mounts with `WindowAgentBridge`, `window.__BLOK_AGENT__` is immediately available:

```js
// Inspect full Semantic Twin, cells, invariants, measuredTargets, and A11y/OKLCH audit
window.__BLOK_AGENT__.snapshot()

// Ask WHY "Promote to Production" is currently disabled
window.__BLOK_AGENT__.explain("action.promote-production")

// Simulate clicking an action node by its semantic ID (Development mode)
window.__BLOK_AGENT__.clickNode("action.promote-canary")

// Time-travel backward or forward to any revision (Development mode)
window.__BLOK_AGENT__.timeTravel(0)

// Open or close the Agent Cortex HUD drawer programmatically
window.__BLOK_AGENT__.toggleHud()
```

---

## 3. Multi-Tab Routing & Ktor Control Plane (`/agent/*`)

Start the server (`./gradlew :blok-showcase:runServer`) and open `http://localhost:8080` (JS + SSR) or `http://localhost:8080/wasm` (WasmJS) in one or more browser tabs. Every `/agent/*` request targets a specific tab via `?sessionId=<id>` (or the most recently connected tab by default, falling back to the JVM headless twin when no tab is connected):

### Discover Connected Browser Tabs & Health
```bash
curl -s http://127.0.0.1:8080/api/health

curl -s http://127.0.0.1:8080/agent/sessions \
  -H "Authorization: Bearer $BLOK_AGENT_TOKEN"
```

### Snapshot Live Browser State (`source: "browser-live"`)
```bash
curl -s "http://127.0.0.1:8080/agent/snapshot?sessionId=$SESSION_ID" \
  -H "Authorization: Bearer $BLOK_AGENT_TOKEN" | \
  jq '{source, sessionId, revision, themeMode, auditPassed: .audit.passed}'
```

### Trace Backward Causal Provenance (`explain`)
```bash
curl -s http://127.0.0.1:8080/agent/explain/action.promote-production \
  -H "Authorization: Bearer $BLOK_AGENT_TOKEN"
```

### Dispatch a Typed Intent to the Live Browser Tab
```bash
curl -s -X POST http://127.0.0.1:8080/agent/dispatch \
  -H "Authorization: Bearer $BLOK_AGENT_TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{
    "intentName": "PromoteEnvironment",
    "payloadJson": "{\"type\":\"dev.blok.showcase.AegisIntent.PromoteEnvironment\",\"target\":\"Canary\"}"
  }'
```

### Speculatively Simulate Intents Without Mutating Live State
Forks the live browser's MVCC state in memory, executes a multi-step intent sequence, diffs which UI actions unlock or block, and discards the fork with zero DOM mutations:

```bash
curl -s -X POST http://127.0.0.1:8080/agent/simulate \
  -H "Authorization: Bearer $BLOK_AGENT_TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{
    "intents": [
      {"intentName":"ToggleSafetyGate","payloadJson":"{\"type\":\"dev.blok.showcase.AegisIntent.ToggleSafetyGate\",\"gate\":\"SpecFuzzer\"}"},
      {"intentName":"ToggleSafetyGate","payloadJson":"{\"type\":\"dev.blok.showcase.AegisIntent.ToggleSafetyGate\",\"gate\":\"CanarySlo\"}"},
      {"intentName":"CompleteVerification","payloadJson":"{\"type\":\"dev.blok.showcase.AegisIntent.CompleteVerification\",\"taskId\":\"ws-oklch\"}"},
      {"intentName":"CompleteVerification","payloadJson":"{\"type\":\"dev.blok.showcase.AegisIntent.CompleteVerification\",\"taskId\":\"ws-subgrid\"}"}
    ]
  }'
```

### Time-Travel & On-Demand Chaos Fuzzing
```bash
# Jump live browser back to revision 0
curl -s -X POST http://127.0.0.1:8080/agent/time-travel \
  -H "Authorization: Bearer $BLOK_AGENT_TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{"revision": 0}'

# Run 60-timeline / 1,200-step ChaosExplorer inside the live browser
curl -s -X POST http://127.0.0.1:8080/agent/chaos \
  -H "Authorization: Bearer $BLOK_AGENT_TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{"timelines": 60, "stepsPerTimeline": 20, "seed": 42}'
```

---

## 4. Native MCP: Streamable HTTP (`POST /mcp`) & `stdio`

Blok ships a pure `commonMain` JSON-RPC 2.0 MCP server (`McpServerCore`) exposing 8 tools (`blok_snapshot`, `blok_explain_node`, `blok_simulate_intents`, `blok_dispatch`, `blok_time_travel`, `blok_run_chaos`, `blok_list_sessions`, `blok_export_flight_recorder`).

### Option A — Streamable HTTP (`POST /mcp`) against the live server
```bash
# 1. Initialize MCP session
curl -s -X POST http://127.0.0.1:8080/mcp \
  -H "Authorization: Bearer $BLOK_AGENT_TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2024-11-05"}}'

# 2. List all Blok MCP tools
curl -s -X POST http://127.0.0.1:8080/mcp \
  -H "Authorization: Bearer $BLOK_AGENT_TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{"jsonrpc":"2.0","id":2,"method":"tools/list"}'

# 3. Call blok_explain_node against a live tab (pass optional sessionId in arguments)
curl -s -X POST http://127.0.0.1:8080/mcp \
  -H "Authorization: Bearer $BLOK_AGENT_TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"blok_explain_node","arguments":{"nodeId":"action.promote-production"}}}'
```

### Option B — Local `stdio` MCP (`runMcpStdio`)
For IDE or CLI coding agents launching MCP over standard I/O:

```bash
./gradlew -q :blok-showcase:runMcpStdio
```

Pipe newline-delimited JSON-RPC 2.0 requests (such as `initialize`, `tools/list`, `tools/call`) on `stdin`; `McpStdioMain` writes single-line JSON-RPC responses on `stdout`.
