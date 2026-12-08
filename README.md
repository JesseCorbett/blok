# `Blok` — An Agent-Native Experimental Kotlin Web Framework

> **What if a web framework threw away 30 years of human-typing ergonomics (React hooks, Virtual DOM, JSX, Tailwind class strings, 6-file MVC scatter, and CSS-selector E2E scraping) and was designed from scratch for professional software engineers working with coding agents?**

`Blok` is a proof-of-concept Kotlin Multiplatform (`jvm` + `js` + `wasmJs`) browser-first web framework built without Multiplatform Compose. It treats **Kotlin's type system, MVCC transactional state, formal invariants, perceptual OKLCH color math, and a built-in Semantic Browser Protocol** as a single unified machine.

---

## What `Blok` Throws Out vs. What Replaces It

| Old-World Relic (Human-Typing Era) | Why It Hurts Engineers + Coding Agents | `Blok` Replacement |
| :--- | :--- | :--- |
| **`useState` / `useEffect` / Hooks** | Non-serializable closure state, stale closures, infinite effect loops, zero causal traceability. | **`Chronicle` MVCC `Cell<T>` & `Computed<T>`** — addressable, serializable, causally stamped reactive graph with O(1) `fork()` and `timeTravel()`. |
| **Virtual DOM Diffing** | Re-runs component trees and discards semantic intent into `<div>` soup. | **Zero-VDOM Surgical DOM Applier** — mounts real semantic elements once and wires fine-grained bindings directly to text, attributes, CSS variables, and `Element.moveBefore()` keyed lists. |
| **Duplicated `disabled = ...` UI Logic** | Business rules drift between reducers and UI buttons; blocked buttons can't explain *why*. | **`SimulatedGuard` (`Chronicle.dryRun`)** — every `actionTrigger` dry-runs its real `Intent` + `DomainInvariant`s in a zero-mutation MVCC overlay, auto-managing `aria-disabled="true"` and causal reasons. |
| **Raw HTML / JSX & Tailwind Strings** | Agents hallucinate `<div>` buttons, skipped headings (`<h1>`→`<h4>`), unlabeled inputs, and unreadable contrast. | **Phantom-Typed Semantic Topology (`H1`..`H6`) + Perceptual OKLCH Algebra** — skipped headings fail at Kotlin compile time; OKLCH binary search mathematically proves WCAG `>= 4.5:1` contrast in Dark & Light modes. |
| **Scattered Multi-File MVC + Slow Playwright Loops** | Context fragmented across 6+ files; agents must boot Chrome and burn vision tokens to check UI. | **Co-Located `BlokDefinition` + `SemanticAuditor` + `ChaosExplorer`** — verifies scenarios, WCAG/a11y/contrast proofs, and 100-timeline / 2,000-step state-space fuzzing on the JVM in milliseconds. |
| **Opaque Browser Black Box** | External agents must scrape brittle CSS selectors from the live DOM. | **Live `AgentCortex` Protocol (`window.__BLOK_AGENT__`, HUD, & Ktor `/agent/*`)** — live browser tabs serve structured snapshots, backward causal `explain(nodeId)`, speculative `simulate()`, and `timeTravel()`. |

---

## Project Modules

- **`:blok-core`** (`jvm`, `js`, `wasmJs`) — Pure Kotlin MVCC `Chronicle` reactive engine, `DryRunOverlay` / `SimulatedGuard`, perceptual `Oklch` color math & WCAG contrast solver, `@layer` `CssSynthesizer`, Phantom-Typed Semantic Topology DSL, `SemanticAuditor`, and `ChaosExplorer`.
- **`:blok-runtime`** (`jvm`, `js`) — Unified `BlokSession`, `@Serializable` Agent Cortex protocol, zero-VDOM `SurgicalDomMount` (`Element.moveBefore()`, `document.startViewTransition()`, `<dialog closedby="any">`, `[popover="auto"]`, Invoker Commands), interactive in-browser `AgentCortexHud`, and `window.__BLOK_AGENT__` + WebSocket bridge.
- **`:blok-showcase`** (`jvm`, `js`) — **Aegis Mission Control** (Multi-Agent Fleet & Release Gate Orchestrator) built 100% in `Blok` + Ktor 3.6.1 CIO server hosting the browser app and live HTTP/WebSocket Agent Control Plane.

---

## Quickstart

### 1. Run Multi-Target Proofs (JVM + JS Node + WasmJS Node + 100-Timeline Chaos Explorer)
```bash
./gradlew check :blok-showcase:jsBrowserDistribution
```

### 2. Boot Aegis Mission Control & the Ktor Agent Control Plane
```bash
./gradlew :blok-showcase:runServer
```
Open **`http://localhost:8080`** in your browser and click **`Agent Cortex`** in the top bar to inspect live MVCC revisions, Time-Travel, trace causal `"Why?"` graphs, and run in-browser speculative Chaos Proofs.

### 3. Drive & Inspect the Live Browser Tab as a Coding Agent (Zero Selectors!)
```bash
# Inspect live browser Semantic Twin, cells, invariants, and A11y/OKLCH audit
curl -s http://localhost:8080/agent/snapshot | jq '{source, revision, themeMode, auditPassed: .audit.passed}'

# Ask the live browser WHY "Promote to Production" is currently disabled
curl -s http://localhost:8080/agent/explain/action.promote-production | jq '{disabled, guardReason, causalProofs}'

# Speculatively fork the live browser's MVCC state in memory without touching the DOM!
curl -s -X POST http://localhost:8080/agent/simulate \
  -H 'Content-Type: application/json' \
  -d '{"intents":[
    {"intentName":"ToggleSafetyGate","payloadJson":"{\"type\":\"dev.blok.showcase.AegisIntent.ToggleSafetyGate\",\"gate\":\"SpecFuzzer\"}"},
    {"intentName":"ToggleSafetyGate","payloadJson":"{\"type\":\"dev.blok.showcase.AegisIntent.ToggleSafetyGate\",\"gate\":\"CanarySlo\"}"},
    {"intentName":"CompleteVerification","payloadJson":"{\"type\":\"dev.blok.showcase.AegisIntent.CompleteVerification\",\"taskId\":\"ws-oklch\"}"},
    {"intentName":"CompleteVerification","payloadJson":"{\"type\":\"dev.blok.showcase.AegisIntent.CompleteVerification\",\"taskId\":\"ws-subgrid\"}"}
  ]}' | jq '{allAccepted, baseRevision, newlyUnlocked: .semanticDiff.newlyUnlockedActions}'
```

Or open Browser DevTools Console on `http://localhost:8080` and call:
```js
window.__BLOK_AGENT__.snapshot()
window.__BLOK_AGENT__.explain("action.promote-production")
```

## Documentation

- **[Documentation Index](docs/README.md)** — Full map of starter docs and cookbooks
- **[Getting Started](docs/getting-started.md)** — Run the showcase & build your first invariant-driven `Blok`
- **[Introduction to Concepts](docs/concepts.md)** — Deep dive into `Chronicle`, `SimulatedGuard`, Phantom Topology, OKLCH, `ChaosExplorer`, and `AgentCortex`
- **[Glossary](docs/glossary.md)** — A–Z reference of core Blok concepts and types
- **Cookbooks**:
  - [Invariant-Driven UI (`SimulatedGuard`)](docs/cookbooks/invariant-driven-ui.md)
  - [Forms, Native Dialogs, and Popovers](docs/cookbooks/forms-dialogs-and-popovers.md)
  - [Keyed Lists, Filtering, and Atomic Sorting](docs/cookbooks/keyed-lists-and-sorting.md)
  - [Scenarios, `SemanticAuditor`, and `ChaosExplorer`](docs/cookbooks/testing-and-chaos-verification.md)
  - [Using the Live `AgentCortex` Protocol](docs/cookbooks/agent-cortex-protocol.md)
- **[Architecture Deep Dive](ARCHITECTURE.md)** — Mermaid diagrams and design rationale
