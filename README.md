# `Blok` — A Browser-First Kotlin Multiplatform Web Framework

> **What if a web framework threw away 30 years of human-typing ergonomics (React hooks, Virtual DOM, JSX, Tailwind class strings, 6-file MVC scatter, and CSS-selector E2E scraping) and was designed from scratch for professional software engineers working with coding agents?**

`Blok` is a browser-first Kotlin Multiplatform (`jvm` + `js` + `wasmJs`) full-stack web framework built without Multiplatform Compose. It treats **Kotlin's type system, MVCC transactional state, formal invariants, Handle-First semantic primitives, perceptual OKLCH + APCA color math, deterministic async effects, zero-VDOM SSR hydration, and a built-in Semantic Browser + MCP Protocol** as a single unified machine.

---

## Architecture Highlights

- **MVCC `Chronicle` + `EffectRuntime`**: Fine-grained reactive `Cell` / `Computed` / `KeyedSignal` state (`by cell`, `by serializedCell`, `by computed`), dependency-indexed `DomainInvariant`s, O(1) `fork()`/`timeTravel()`, and post-commit `launchLatest` async effects.
- **Handle-First UI Architecture (`BlokContract` + `:blok-primitives` + `:blok-components`)**: Declare typed `ActionHandle`, `TextFieldHandle`, `RangeFieldHandle`, `ChoiceHandle`, `OverlayHandle`, `ReadoutHandle`, and `ListHandle` capabilities once in a `BlokContract`; render across multiple projections (Desktop, Mobile, Option D Markup) with compile-time `Bound<H>` receipts, safe-CSS primitives (`overflow-block: auto`, never `overflow: hidden` or raw `vw`/`vh`), and zero-privilege components (`metricCard`, `statusBadge`, `workstreamCard`, `commandBar`, `dataTable`, `bottomActionBar`, `accordionGroup`).
- **Escape Hatches & Experimental Markup (`:blok-kotlinx-html` & `:blok-markup`)**: Drop into type-safe `kotlinx.html` via `rawHtml { ... }` with reactive `bindText`/`bindAttr`/`bindAction`/`bindInput`, or opt into experimental Option D `<blok-*>` declarative templates (`:blok-markup`) validated against your `BlokContract` by `BlokMarkupCompiler`.
- **Pragmatic, Safari-Safe Web Components & 3P Islands**: Light DOM inside primitives and components for native forms and accessibility, paired with Open Declarative Shadow DOM (`<template shadowrootmode="open">` + `adoptedStyleSheets`) at `<blok-app>` / `<blok-embed>` export boundaries (`HtmlRenderer.renderEmbed`, `defineBlokElement` with selective `ElementInternals`) and contract-verified `SemanticIsland`s (`IslandIsolation.Shadow` / `IslandIsolation.Light`).
- **Zero-VDOM JVM SSR + Dual-Mode MVCC Sync + Native MCP**: Pure `commonMain` `HtmlRenderer.renderDocument(...)` + in-place `SurgicalDomMount.hydrate()`, `IntentAuthority` (`Local` vs optimistic `Authoritative`) sync over `/agent/ws`, `RuntimeMode.Production` trace replay via `FlightRecorder`, and 8 native JSON-RPC 2.0 MCP tools (`McpServerCore`) over `POST /mcp` and `stdio`.
- **Headless Proofs Without Chrome**: `SemanticAuditor` (landmarks, heading rank, WCAG Label-in-Name, target density, OKLCH/APCA contrast, contract completeness), `ChaosExplorer` (state-fingerprinted multi-timeline fuzzing + trace shrinking), and `AsyncChaosDriver` (deterministic out-of-order effect testing).

---

## Project Modules (8 Gradle Modules)

| Module | Targets | Responsibility |
| :--- | :--- | :--- |
| **`:blok-core`** | `jvm`, `js`, `wasmJs` | MVCC `Chronicle`, `BlokStore`, `SimulatedGuard`, `BlokContract`, `AutoIntentCodec`, `Oklch` + APCA/WCAG math, `StyleModifier`, `@layer` `CssSynthesizer`, Phantom-Typed Topology, `SemanticIsland`, `EffectRuntime` + `AsyncChaosDriver`, `BlokRouter`, `mountSubBlok`, `SemanticAuditor`, and `ChaosExplorer`. |
| **`:blok-primitives`** | `jvm`, `js`, `wasmJs` | Handle-First, layout-safe, contrast-aware primitives (`surface`, `row`, `column`, `grid`, `subgrid`, `scrollBox`, `containerBox`, `button`, `textInput`, `rangeInput`, `choiceGroup`, `dialog`, `popover`, `disclosure`, `svg`, `heading`, `text`, `link`, `image`). |
| **`:blok-components`** | `jvm`, `js`, `wasmJs` | Zero-privilege composite widgets built solely atop `:blok-primitives` and `BlokContract` (`statusBadge`, `metricCard`, `statStrip`, `dataTable`, `progressBar`, `workstreamCard`, `commandBar`, `alertBanner`, `bottomActionBar`, `accordionGroup`). |
| **`:blok-kotlinx-html`** | `jvm`, `js`, `wasmJs` | Typed `kotlinx.html` escape hatch (`rawHtml`) with reactive `Chronicle` slot bindings (`bindText`, `bindAttr`, `bindAction`, `bindInput`, `bindReadout`, `bindChoice`). |
| **`:blok-markup`** | `jvm`, `js`, `wasmJs` | *(Experimental)* Option D allowlisted `<blok-*>` declarative template compiler (`BlokMarkupCompiler`, `blokMarkup`) validated against `BlokContract` and `SemanticAuditor`. |
| **`:blok-runtime`** | `jvm`, `js`, `wasmJs` | `BlokSession`, `DomAdapter`, `HtmlRenderer` (`renderDocument` / `renderEmbed`), `SurgicalDomMount` (`mount` & in-place `hydrate`, `Element.moveBefore()`, `IslandRegistry`), `BlokWebComponent` (`defineBlokElement`), `MvccSyncProtocol`, `FlightRecorder`, `McpServerCore`, `AgentCortexHud`, and `WindowAgentBridge`. |
| **`:blok-showcase`** | `jvm`, `js`, `wasmJs` | **Aegis Mission Control** — full-stack multi-projection reference app hosted on Ktor CIO (JVM SSR, JS + `/wasm` bundles, `/agent/ws` MVCC sync, Bearer-authed `/agent/*`, `POST /mcp`, and `McpStdioMain`). |
| **`:blok-docs-applets`** | `js` | Browser-compiled interactive documentation applets (`hero-quota`, `oklch-lab`, `projection-swapper`, `markup-playground`, `async-effects`) bundled into `blok-docs-applets.js`. |

---

## Quickstart

### 1. Run Multi-Target Tests & Audits
```bash
./gradlew check
```

To also build the production JS and WasmJS bundles for the showcase:
```bash
./gradlew check :blok-showcase:jsBrowserDistribution :blok-showcase:wasmJsBrowserDistribution
```

### 2. Boot Aegis Mission Control (SSR, JS, WasmJS, & MCP Server)
```bash
# Optional: set an explicit token (otherwise a random token is printed in the banner)
# For local-only unsecured testing, set BLOK_AGENT_AUTH=disabled
export BLOK_AGENT_TOKEN="dev-local-token"
./gradlew :blok-showcase:runServer
```
- Open **`http://127.0.0.1:8080`** for JVM SSR HTML + Kotlin/JS surgical hydration (append `?projection=desktop|mobile|markup` to switch SSR projection), or **`http://127.0.0.1:8080/wasm`** for Kotlin/WasmJS.
- Click **`Agent Cortex`** in the header to inspect live MVCC revisions, sync state, Time-Travel, causal `"Why?"` graphs, export `FlightRecorder` traces, and run in-browser Chaos Proofs.

### 3. Build the Static Documentation Site (with Live Applets & Dokka KDoc)
```bash
./gradlew buildDocsSite
```
This assembles `docs-site/`, the compiled `:blok-docs-applets` JS bundle, and aggregated Dokka HTML KDoc into `site/`:
- **[`site/index.html`](site/index.html)** — Landing page with live Quota Allocator applet & framework overview
- **[`site/blog/index.html`](site/blog/index.html)** — Engineering manifesto & architectural rationale
- **[`site/api/index.html`](site/api/index.html)** — Aggregated Dokka HTML API reference across all library modules
- Serve locally with `python3 -m http.server 8090 -d site` (uses strictly relative URLs so subpath hosting on GitHub Pages works identically).

### 4. Drive & Inspect via HTTP Agent Control Plane or Native MCP
```bash
# Inspect live browser Semantic Twin, cells, invariants, and A11y/OKLCH/APCA audit
curl -s http://127.0.0.1:8080/agent/snapshot \
  -H "Authorization: Bearer $BLOK_AGENT_TOKEN" | \
  jq '{source, sessionId, revision, themeMode, auditPassed: .audit.passed}'

# Ask the live browser WHY "Promote to Production" is currently disabled
curl -s http://127.0.0.1:8080/agent/explain/action.promote-production \
  -H "Authorization: Bearer $BLOK_AGENT_TOKEN" | \
  jq '{disabled, guardReason, causalProofs}'

# Streamable HTTP MCP (JSON-RPC 2.0)
curl -s -X POST http://127.0.0.1:8080/mcp \
  -H "Authorization: Bearer $BLOK_AGENT_TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{"jsonrpc":"2.0","id":1,"method":"tools/list"}' | jq '.result.tools[].name'
```

Or launch the native **`stdio` MCP server** directly for Claude Code / Cursor / CLI agents:
```bash
./gradlew -q --console=plain :blok-showcase:runMcpStdio
```

---

## Documentation

- **Docs Site Sources (`docs-site/`)**: Full 11-page interactive documentation site built via `./gradlew buildDocsSite` into `site/`
- **[Markdown Documentation Index](docs/README.md)** — Repository markdown guides and cookbooks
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
