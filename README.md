# `Blok` — A Browser-First Kotlin Multiplatform Web Framework

> **What if a web framework threw away 30 years of human-typing ergonomics (React hooks, Virtual DOM, JSX, Tailwind class strings, 6-file MVC scatter, and CSS-selector E2E scraping) and was designed from scratch for professional software engineers working with coding agents?**

`Blok` is a browser-first Kotlin Multiplatform (`jvm` + `js` + `wasmJs`) full-stack web framework built without Multiplatform Compose. It treats **Kotlin's type system, MVCC transactional state, formal invariants, Handle-First semantic primitives, perceptual OKLCH + APCA color math, deterministic async effects, zero-VDOM SSR hydration, and a built-in Semantic Browser + MCP Protocol** as a single unified machine.

---

## Architecture Highlights

- **MVCC `Chronicle` + `EffectRuntime`**: Fine-grained reactive `Cell` / `Computed` / `KeyedSignal` / `Signal.map` state (`by cell`, `by serializedCell`, `by computed`), monotonic dependency-indexed `DomainInvariant`s, O(1) `fork()`/`timeTravel()`, eviction-safe baseline snapshots, and post-commit `launchLatest` async effects.
- **Bijective Handle-First UI Architecture (`BlokContract` + `:blok-primitives` + `:blok-components`)**: Declare typed `ActionHandle` (with auto-derived `SimulatedGuard` via `Chronicle.dryRun`, `aria-disabled="true"`, `aria-description`, `data-blok-impact`, `.blok-guard-hint`, and polite live-region announcements), `TextFieldHandle`, `RangeFieldHandle`, `ChoiceHandle`, `OverlayHandle`, `ReadoutHandle`, and reactive `ListHandle` (`itemContract(key, Signal<T>)`) once in a `BlokContract`; render across Desktop, Mobile, and Option D Markup with `Bound<H>` receipts, safe-CSS primitives, and zero-privilege components.
- **7-Dimension OKLCH + APCA `ThemeSpec` Design System**: Configure `ColorProfile` (including distinct `Tone.Info` and solid `SurfaceTone.BrandSolid` CTAs plus perceptual OKLCH hover/active tokens), `TypographySpec`/`TypeScale`, `ShapeProfile`, `SpacingSpec`, `SurfaceStyle`, `MotionSpec`, and `InteractionSpec`—or start from 4 built-in presets (`ThemeSpec.precision`, `editorial`, `saasClean`, `touchKiosk`) with zero raw `vw`/`vh` in `CssSynthesizer` and font-size-aware `ApcaContrastTier` auditing (`|Lc| >= 75/60/45/30`).
- **Escape Hatches & Experimental Markup (`:blok-kotlinx-html` & `:blok-markup`)**: Drop into type-safe `kotlinx.html` via `rawHtml { ... }` with reactive `bindText`/`bindAttr`/`bindClass`/`bindAction`/`bindInput` slots and regex-free `TagConsumer` SSR re-rendering, or opt into experimental Option D `<blok-*>` declarative templates (`:blok-markup`) validated against your `BlokContract` by `BlokMarkupCompiler`.
- **Pragmatic, Safari-Safe Web Components & 3P Islands**: Light DOM inside primitives and components for native forms and accessibility, paired with Open Declarative Shadow DOM (`<template shadowrootmode="open">` + `adoptedStyleSheets`) at `<blok-app>` / `<blok-embed>` export boundaries (`HtmlRenderer.renderEmbed`, `defineBlokElement` with selective `ElementInternals`) and contract-verified `SemanticIsland`s (`IslandIsolation.Shadow` / `IslandIsolation.Light`).
- **Zero-VDOM JVM SSR + Multi-Room MVCC Sync + Native MCP**: Pure `commonMain` `HtmlRenderer.renderDocument(...)` + in-place `SurgicalDomMount.hydrate()`, automatic DOM `dispatchInteractive` -> `dispatchWithSync` (`IntentAuthority.Local` vs. optimistic `Authoritative`) managed by `MvccSyncClientController` (`InitialSync` hydration + `ServerRollback` local/pending intent rebasing) over room-isolated `/agent/ws` (`?room=<id>` / `X-Blok-Room`), post-eviction baseline-preserving `FlightRecorder` trace replay (`FlightRecorder.replay` / `toScenario`), and 8 native JSON-RPC 2.0 MCP tools (`McpServerCore`) over `POST /mcp` and `stdio`.
- **Headless Proofs Without Chrome**: `SemanticAuditor` (landmarks, heading rank, WCAG Label-in-Name, target density, font-size-aware OKLCH/APCA contrast, and strict bijective contract auditing: `contract.unbound`, `contract.duplicate`, `contract.unregistered-interactive` across root, keyed `ItemC`, and mounted `SubBlok` contracts), `ChaosExplorer` (state-fingerprinted multi-timeline fuzzing + trace shrinking), and `AsyncChaosDriver` (deterministic out-of-order effect testing).

---

## Project Modules (8 Gradle Modules)

| Module | Targets | Responsibility |
| :--- | :--- | :--- |
| **`:blok-core`** | `jvm`, `js`, `wasmJs` | MVCC `Chronicle` (with `Signal.map` and eviction-safe `baselineSnapshot`), `BlokStore`, auto-derived `SimulatedGuard`, `BlokContract` (reactive `ListHandle.itemContract(key, Signal<T>)`), `AutoIntentCodec`, 7-dimension `ThemeSpec` + 4 presets + `Oklch`/`ApcaContrastTier` math, `TokenAlgebra` (`SurfaceContext`, `SurfaceTone.Info`/`BrandSolid`), `StyleModifier`, `@layer` `CssSynthesizer`, minimal 7-node Semantic IR, `EffectRuntime` + `AsyncChaosDriver`, `BlokRouter`, `mountSubBlok`, strict bijective `SemanticAuditor`, and `ChaosExplorer`. |
| **`:blok-primitives`** | `jvm`, `js`, `wasmJs` | Handle-First, layout-safe, contrast-aware primitives (`surface`, `row`, `column`, `grid`, `subgrid`, `scrollBox`, `containerBox`, `divider`, `spacer`, `heading`, `text`, `codeBlock`, `img`, `video`, `svg`, `button`, `textInput`, `rangeInput`, `choiceGroup`, `dialog`, `popover`, `disclosure`, `keyed`). |
| **`:blok-components`** | `jvm`, `js`, `wasmJs` | Zero-privilege composite widgets built solely atop `:blok-primitives` and `BlokContract` (`statusBadge`, `metricCard`, `statStrip`, `dataTable`, `progressBar`, `workstreamCard`, `commandBar`, `alertBanner`, `bottomActionBar`, `accordionGroup`). |
| **`:blok-kotlinx-html`** | `jvm`, `js`, `wasmJs` | Typed `kotlinx.html` escape hatch (`rawHtml`) with reactive `Chronicle` slot bindings (`bindText`, `bindAttr`, `bindAction`, `bindInput`, `bindReadout`, `bindChoice`). |
| **`:blok-markup`** | `jvm`, `js`, `wasmJs` | *(Experimental)* Option D allowlisted `<blok-*>` declarative template compiler (`BlokMarkupCompiler`, `blokMarkup`) validated against `BlokContract` and `SemanticAuditor`. |
| **`:blok-runtime`** | `jvm`, `js`, `wasmJs` | `BlokSession` (`IntentDispatcher` / `dispatchInteractive`), `DomAdapter`, regex-free `HtmlRenderer` (`renderDocument` / `renderEmbed`), `SurgicalDomMount` (`mount` & in-place `hydrate`, `Element.moveBefore()`, `aria-disabled` live-region announcements, `IslandRegistry`), `BlokWebComponent` (`defineBlokElement`), `MvccSyncProtocol` & `MvccSyncClientController`, baseline-aware `FlightRecorder`, `McpServerCore`, `AgentCortexHud`, and `WindowAgentBridge`. |
| **`:blok-showcase`** | `jvm`, `js`, `wasmJs` | **Aegis Mission Control** — full-stack multi-projection reference app hosted on Ktor CIO (multi-room `?room=<id>` / `X-Blok-Room` JVM SSR, JS + `/wasm` bundles, `/agent/ws` MVCC sync, Bearer-authed `/agent/*`, `POST /mcp`, and `McpStdioMain`). |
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

### 3. Build & Serve the Documentation Site (with Live Applets & Dokka KDoc)
```bash
./gradlew buildDocsSite
```
This builds the compiled `:blok-docs-applets` JS bundle into `docs/assets/blok-docs-applets.js`, generates aggregated Dokka HTML KDoc across all 6 library modules into `docs/api/`, and ensures `docs/.nojekyll` is present for GitHub Pages:
- **[`docs/index.html`](docs/index.html)** — Flagship Home page with live Quota Allocator applet & framework overview
- **[`docs/blog/index.html`](docs/blog/index.html)** — Engineering manifesto & architectural rationale
- **[`docs/docs/examples.html`](docs/docs/examples.html)** — Interactive 5-applet gallery (`hero-quota`, `oklch-lab`, `projection-swapper`, `markup-playground`, `async-effects`)
- **[`docs/api/index.html`](docs/api/index.html)** — Aggregated Dokka HTML API reference across all library modules
- Serve locally with `python3 -m http.server 8090 -d docs` (uses strictly relative URLs so subpath hosting on GitHub Pages works identically).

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

Browse the live GitHub Pages documentation site under [`docs/`](docs/index.html):

- **[Overview](docs/index.html)** & **[Engineering Manifesto Blog](docs/blog/index.html)**
- **[Getting Started](docs/docs/getting-started.html)** — Modules, prerequisites, and first Handle-First Blok app
- **[Core Concepts](docs/docs/concepts.html)** — `Chronicle`, `BlokStore`, `DomainInvariant`, `AutoIntentCodec`, and OKLCH / APCA contrast
- **[Layout, Media & Control Primitives (`:blok-primitives`)](docs/docs/primitives.html)** — `TokenAlgebra`, omitted CSS footguns, `svg`, and Handle-First controls
- **[Zero-Privilege Components (`:blok-components`)](docs/docs/components.html)** — `statusBadge`, `metricCard`, `progressBar`, `statStrip`, `dataTable`, `workstreamCard`, `commandBar`, `alertBanner`, `bottomActionBar`, `accordionGroup`
- **[Contracts & Multi-Layout Projections](docs/docs/contracts-and-projections.html)** — `BlokContract`, `Bound<H>`, Desktop/Mobile/Markup live swapping, and `auditAllProjections`
- **[`:blok-kotlinx-html` & Experimental `:blok-markup`](docs/docs/kotlinx-html-and-markup.html)** — Slot-bound HTML escape hatches and Option D declarative `<blok-*>` templates
- **[Router, Effects & Sub-Bloks](docs/docs/router-and-effects.html)** — `BlokRouter`, `EffectRuntime` (`launchLatest`), and `mountSubBlok`
- **[Web Components & Semantic Islands](docs/docs/web-components-and-islands.html)** — Light DOM inside, Open Declarative Shadow DOM boundaries, `ElementInternals`, and `SemanticIsland`s
- **[SSR, Full-Stack MVCC & Native MCP](docs/docs/ssr-mvcc-and-mcp.html)** — `HtmlRenderer`, `SurgicalDomMount.hydrate()`, `MvccSyncProtocol`, and `McpServerCore`
- **[Auditor, Chaos Explorer & Flight Recorder](docs/docs/testing-and-chaos.html)** — `SemanticAuditor`, `ChaosExplorer`, `AsyncChaosDriver`, `FlightRecorder`, and `AgentCortexHud`
- **[Interactive Examples Gallery](docs/docs/examples.html)** & **[Dokka API Reference](docs/api/index.html)**
- **[Architecture Deep Dive](ARCHITECTURE.md)** — Mermaid diagrams and internals summary
