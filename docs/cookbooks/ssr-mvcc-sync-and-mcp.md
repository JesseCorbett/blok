# Cookbook: JVM SSR Hydration, Dual-Mode MVCC Sync, Production Mode, and Native MCP

**Problem:** Production web apps need instant first-paint HTML from the server without losing zero-VDOM hydration, 0ms local UI responsiveness paired with authoritative server validation across browser tabs, locked-down production runtime behavior, and standard MCP tooling for coding agents.

**Solution:** Combine `HtmlRenderer.renderDocument(...)` + `SurgicalDomMount.hydrate(...)`, `IntentAuthority` + `SyncEnvelope` over `/agent/ws`, `RuntimeMode.Production` + `FlightRecorder`, and `McpServerCore` (HTTP + `stdio`).

---

## 1. JVM SSR (`HtmlRenderer`) + Zero-VDOM Hydration (`hydrate()`)

On the JVM server (`Server.kt`), render any `BlokSession` into complete HTML5 with synthesized OKLCH `@layer` CSS and `data-blok-node` / `data-blok-key` stamps:

```kotlin
val html = HtmlRenderer.renderDocument(
    session = jvmTwin,
    scriptSrc = "/blok-showcase.js",
    includeSnapshotScript = true,
    runtimeMode = runtimeMode,
)
```

In the browser (`Main.kt` / `WasmMain.kt`), call `mount.hydrate(...)` instead of `mount.mount(...)`:

```kotlin
mount.hydrate(
    onToggleCortex = { hud.toggle() },
    runtimeMode = RuntimeMode.Development,
)
```

- When SSR `[data-blok-root]` DOM is present (e.g. `/`, `/overview`, `/workstreams`, `/quorum`), `hydrate()` preserves existing elements in place, ensures `#blok-synthesized-css`, indexes `[data-blok-node]` elements, resolves live announcer regions by ID, and wires reactive `Chronicle` bindings and event listeners directly onto the SSR DOM.
- When serving a static HTML shell with an empty `<div id="blok-app"></div>` (such as `/wasm`), `hydrate()` detects no `[data-blok-root]` and falls back seamlessly to `mount(...)`.

---

## 2. Dual-Mode Full-Stack MVCC Sync (`IntentAuthority`)

Classify intents as either `IntentAuthority.Local` (pure UI state like theme, search, filter, sort, route, draft inputs) or `IntentAuthority.Authoritative` (cluster budget, safety gates, promotions, workstream lifecycle, async scans):

```kotlin
fun classifyAuthority(intent: AppIntent): IntentAuthority = when (intent) {
    is AppIntent.ToggleTheme,
    is AppIntent.SetSearchQuery,
    is AppIntent.NavigateTo -> IntentAuthority.Local
    else -> IntentAuthority.Authoritative
}
```

Pass the classifier to `WindowAgentBridge`:

```kotlin
val bridge = WindowAgentBridge(
    session = session,
    hud = hud,
    authorityClassifier = ::classifyAuthority,
    runtimeMode = RuntimeMode.Development,
)
bridge.install()
```

When you dispatch via `bridge.dispatchWithSync(intent)`:
1. **`Local` intents** commit on the client `Chronicle` at 0ms with no network round-trip.
2. **`Authoritative` intents** commit optimistically on the client `Chronicle` at 0ms, record a `PendingServerCommit`, and send `SyncEnvelope.ClientIntent` over `/agent/ws` to Ktor.
3. **If the Ktor JVM twin commits**, it broadcasts `SyncEnvelope.ServerCommit` to all connected browser tabs (applying the canonical commit to sibling tabs automatically).
4. **If the Ktor JVM twin rejects**, it replies with `SyncEnvelope.ServerRollback` and `WindowAgentBridge` rolls the originating tab back to `baseRevision` via `chronicle.timeTravel(...)`.

---

## 3. Production Lockdown & `FlightRecorder`

Switch to `RuntimeMode.Production` (for example via `BLOK_RUNTIME_MODE=production` on the Ktor server):
- `HtmlRenderer` / `SurgicalDomMount` omit the `Agent Cortex` header button.
- `WindowAgentBridge` disables mutating `window.__BLOK_AGENT__` RPCs (`dispatch`, `clickNode`, `inputNode`, `timeTravel`), returning a JSON error for mutation attempts.
- **Read-only `FlightRecorder` export remains enabled**: call `FlightRecorder.exportJson(session)` (or `bridge.exportFlightRecorderJson()`) to capture a deterministic `FlightTrace` of every committed revision for local replay via `FlightRecorder.toScenario(traceJson, codec)`.

---

## 4. Native MCP Integration (HTTP + `stdio`)

`McpServerCore` exposes 8 MCP tools (`blok_snapshot`, `blok_explain_node`, `blok_simulate_intents`, `blok_dispatch`, `blok_time_travel`, `blok_run_chaos`, `blok_list_sessions`, `blok_export_flight_recorder`) over two transports:

### Streamable HTTP (`POST /mcp`)
When `runServer` is active, send JSON-RPC 2.0 requests with the Bearer token printed in the server banner (or set `BLOK_AGENT_TOKEN` / `BLOK_AGENT_AUTH=disabled`):

```bash
curl -s -X POST http://127.0.0.1:8080/mcp \
  -H "Authorization: Bearer $BLOK_AGENT_TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{"jsonrpc":"2.0","id":1,"method":"tools/list"}' | jq '.result.tools[].name'
```

### Local `stdio` Transport (`runMcpStdio`)
For desktop coding agents (Claude Code, Cursor, etc.) that launch MCP servers as a subprocess over `stdin`/`stdout`:

```bash
./gradlew -q :blok-showcase:runMcpStdio
```

Example `.mcp.json` / MCP client command entry:

```json
{
  "mcpServers": {
    "blok-aegis": {
      "command": "./gradlew",
      "args": ["-q", "--console=plain", ":blok-showcase:runMcpStdio"]
    }
  }
}
```
