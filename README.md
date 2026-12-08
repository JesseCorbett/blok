# `Blok` — An Agent-Native Experimental Kotlin Web Framework

> **What if a web framework threw away 30 years of human-typing ergonomics (React hooks, Virtual DOM, JSX, Tailwind class strings, 6-file MVC scatter, and CSS-selector E2E scraping) and was designed from scratch for professional software engineers working with coding agents?**

`Blok` is a proof-of-concept Kotlin Multiplatform (`jvm` + `js` + `wasmJs`) full-stack web framework built without Multiplatform Compose. It treats **Kotlin's type system, MVCC transactional state, formal invariants, perceptual OKLCH + APCA color math, deterministic async effects, zero-VDOM SSR hydration, and a built-in Semantic Browser + MCP Protocol** as a single unified machine.

---

## What `Blok` Throws Out vs. What Replaces It

| Old-World Relic (Human-Typing Era) | Why It Hurts Engineers + Coding Agents | `Blok` Replacement |
| :--- | :--- | :--- |
| **`useState` / `useEffect` / Hooks** | Non-serializable closure state, stale closures, infinite effect loops, zero causal traceability. | **`Chronicle` MVCC `BlokStore` + `EffectRuntime`** — `by cell`, `by serializedCell`, `by computed`, `KeyedSignal`, dependency-indexed invariants, `CoalescePolicy`, O(1) `fork()`/`timeTravel()`, and post-commit `launchLatest` async effects. |
| **Virtual DOM Diffing & CSR-Only Blank Shells** | Re-runs component trees, discards semantic intent into `<div>` soup, and slows first paint. | **JVM SSR `HtmlRenderer` + Zero-VDOM `hydrate()`** — pure `commonMain` HTML5 SSR (`data-blok-node` / `data-blok-key`) hydrated in-place via fine-grained bindings and `Element.moveBefore()` keyed lists. |
| **Duplicated `disabled = ...` UI Logic & Handwritten Codecs** | Business rules drift between reducers and UI buttons; blocked buttons can't explain *why*. | **`SimulatedGuard` + `AutoIntentCodec` + `AutoIntentCatalogBuilder`** — every `actionTrigger` dry-runs its real `Intent` + invariants; `SerialDescriptor` introspection auto-derives JSON codecs and verifies 100% sealed intent coverage. |
| **Raw HTML / JSX & Untyped Tailwind Strings** | Agents hallucinate `<div>` buttons, skipped headings (`<h1>`→`<h4>`), unlabeled inputs, and unreadable contrast. | **Phantom-Typed Topology (`H1`..`H6`), `StyleModifier`, `SemanticIsland`, & OKLCH/APCA** — compile-time headings, token-only modifiers, contract-verified islands, CSS Color 4 gamut mapping, WCAG `>= 4.5:1` + APCA `Lc`, and `TargetDensity`. |
| **Scattered Multi-File MVC + Slow Playwright Loops** | Context fragmented across 6+ files; agents must boot Chrome and burn vision tokens to verify UI or async races. | **Co-Located `BlokDefinition` + `BlokRouter` + `mountSubBlok` + `ChaosExplorer` + `AsyncChaosDriver`** — verifies scenarios, a11y/contrast proofs, 100-timeline state-space fuzzing, and out-of-order async effects on JVM/Node/Wasm in milliseconds. |
| **Opaque Browser Black Box** | External agents must scrape brittle CSS selectors and lack production replay. | **Dual-Mode MVCC Sync, `AgentCortex`, `FlightRecorder`, & Native MCP** — `IntentAuthority` (`Local` / `Authoritative`) sync over `/agent/ws`, Bearer-authed `/agent/*`, `POST /mcp`, `./gradlew :blok-showcase:runMcpStdio`, and `RuntimeMode.Production` trace replay. |

---

## Project Modules (Full `jvm` + `js` + `wasmJs` Parity)

- **`:blok-core`** (`jvm`, `js`, `wasmJs`) — Pure Kotlin MVCC `Chronicle` reactive engine (`BlokStore`, `KeyedSignal`, `ChronicleConfig`, `CoalescePolicy`, dependency-indexed invariants), `DryRunOverlay` / `SimulatedGuard`, `AutoIntentCodec` + `AutoIntentCatalogBuilder`, perceptual `Oklch` gamut mapping + WCAG/APCA `Lc` contrast math, `StyleModifier`, `@layer` `CssSynthesizer`, Phantom-Typed Semantic Topology + `SemanticIsland`, `EffectRuntime` + `AsyncChaosDriver`, `BlokRouter`, `mountSubBlok`, `SemanticAuditor`, and `ChaosExplorer`.
- **`:blok-runtime`** (`jvm`, `js`, `wasmJs`) — Unified `BlokSession`, `DomAdapter`, pure `commonMain` `HtmlRenderer` SSR, zero-VDOM `SurgicalDomMount` (`mount` & in-place `hydrate`, `Element.moveBefore()`, `document.startViewTransition()`, `<dialog closedby="any">`, `[popover="auto"]`, Invoker Commands, `IslandRegistry`), `MvccSyncProtocol` (`IntentAuthority`, `SyncEnvelope`), `FlightRecorder` + `RuntimeMode`, native JSON-RPC 2.0 `McpServerCore`, interactive `AgentCortexHud`, and `window.__BLOK_AGENT__` + WebSocket bridge.
- **`:blok-showcase`** (`jvm`, `js`, `wasmJs`) — **Aegis Mission Control** (Multi-Agent Fleet & Release Gate Orchestrator) built 100% in `Blok`, hosted by a Ktor 3.6.1 CIO server serving JVM SSR HTML + JS hydration, Kotlin/WasmJS (`/wasm`), WebSocket MVCC sync, Bearer-authenticated `/agent/*`, `POST /mcp`, and `McpStdioMain`.

---

## Quickstart

### 1. Run Multi-Target Proofs & Build JS + WasmJS Bundles
```bash
./gradlew check :blok-showcase:jsBrowserDistribution :blok-showcase:wasmJsBrowserDistribution
```

### 2. Boot Aegis Mission Control, SSR, WasmJS, & the Ktor Agent/MCP Control Plane
```bash
# Optional: set an explicit token (otherwise a random token is printed in the banner)
# For local-only unsecured testing, set BLOK_AGENT_AUTH=disabled
export BLOK_AGENT_TOKEN="dev-local-token"
./gradlew :blok-showcase:runServer
```
- Open **`http://127.0.0.1:8080`** for JVM SSR HTML + Kotlin/JS surgical hydration (or **`http://127.0.0.1:8080/wasm`** for the Kotlin/WasmJS runtime).
- Click **`Agent Cortex`** in the header to inspect live MVCC revisions, MVCC sync status, Time-Travel, causal `"Why?"` graphs, export Flight Recorder traces, and run in-browser Chaos Proofs.

### 3. Drive & Inspect via HTTP Agent Control Plane or Native MCP
```bash
# Inspect live browser Semantic Twin, cells, invariants, and A11y/OKLCH/APCA audit
curl -s http://127.0.0.1:8080/agent/snapshot \
  -H "Authorization: Bearer $BLOK_AGENT_TOKEN" | \
  jq '{source, sessionId, revision, themeMode, auditPassed: .audit.passed}'

# Ask the live browser WHY "Promote to Production" is currently disabled
curl -s http://127.0.0.1:8080/agent/explain/action.promote-production \
  -H "Authorization: Bearer $BLOK_AGENT_TOKEN" | \
  jq '{disabled, guardReason, causalProofs}'

# Speculatively fork the live browser's MVCC state in memory without touching the DOM!
curl -s -X POST http://127.0.0.1:8080/agent/simulate \
  -H "Authorization: Bearer $BLOK_AGENT_TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{"intents":[
    {"intentName":"ToggleSafetyGate","payloadJson":"{\"type\":\"dev.blok.showcase.AegisIntent.ToggleSafetyGate\",\"gate\":\"SpecFuzzer\"}"},
    {"intentName":"ToggleSafetyGate","payloadJson":"{\"type\":\"dev.blok.showcase.AegisIntent.ToggleSafetyGate\",\"gate\":\"CanarySlo\"}"},
    {"intentName":"CompleteVerification","payloadJson":"{\"type\":\"dev.blok.showcase.AegisIntent.CompleteVerification\",\"taskId\":\"ws-oklch\"}"},
    {"intentName":"CompleteVerification","payloadJson":"{\"type\":\"dev.blok.showcase.AegisIntent.CompleteVerification\",\"taskId\":\"ws-subgrid\"}"}
  ]}' | jq '{allAccepted, baseRevision, newlyUnlocked: .semanticDiff.newlyUnlockedActions}'

# Streamable HTTP MCP (JSON-RPC 2.0)
curl -s -X POST http://127.0.0.1:8080/mcp \
  -H "Authorization: Bearer $BLOK_AGENT_TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{"jsonrpc":"2.0","id":1,"method":"tools/list"}' | jq '.result.tools[].name'
```

Or launch the native **`stdio` MCP server** directly for Claude Code / Cursor / CLI agents:
```bash
./gradlew -q :blok-showcase:runMcpStdio
```

Or open Browser DevTools Console on `http://127.0.0.1:8080` and call:
```js
window.__BLOK_AGENT__.snapshot()
window.__BLOK_AGENT__.explain("action.promote-production")
```

---

## Documentation

- **[Documentation Index](docs/README.md)** — Full map of starter docs and cookbooks
- **[Getting Started](docs/getting-started.md)** — Run the showcase (JS, Wasm, MCP) & build your first `Blok`
- **[Introduction to Concepts](docs/concepts.md)** — Deep dive into `Chronicle`, `BlokStore`, `SimulatedGuard`, Phantom Topology, OKLCH/APCA, `EffectRuntime`, SSR, Dual-Mode MVCC Sync, and MCP
- **[Glossary](docs/glossary.md)** — A–Z reference of core Blok concepts and types
- **Cookbooks**:
  - [Invariant-Driven UI (`SimulatedGuard`)](docs/cookbooks/invariant-driven-ui.md)
  - [Forms, Native Dialogs, and Popovers](docs/cookbooks/forms-dialogs-and-popovers.md)
  - [Keyed Lists, Filtering, and Atomic Sorting](docs/cookbooks/keyed-lists-and-sorting.md)
  - [Async Effects, Routing, and Fractal Sub-Bloks](docs/cookbooks/async-effects-and-routing.md)
  - [`SemanticIsland`s and Token-Governed `StyleModifier`s](docs/cookbooks/semantic-islands-and-modifiers.md)
  - [JVM SSR Hydration, Dual-Mode MVCC Sync, Production Mode, and Native MCP](docs/cookbooks/ssr-mvcc-sync-and-mcp.md)
  - [Scenarios, `SemanticAuditor`, `ChaosExplorer`, `AsyncChaosDriver`, and `FlightRecorder`](docs/cookbooks/testing-and-chaos-verification.md)
  - [Using the Live `AgentCortex` Protocol](docs/cookbooks/agent-cortex-protocol.md)
- **[Architecture Deep Dive](ARCHITECTURE.md)** — Mermaid diagrams and design rationale
