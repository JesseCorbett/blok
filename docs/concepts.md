# Introduction to Concepts

Blok is designed around one premise: **when coding agents write most of the implementation code, the framework should maximize compile-time invariants, causal transparency, and sub-second headless verification—not human JSX typing shortcuts.**

Six interlocking concepts form the entire framework.

---

## 1. `Chronicle` MVCC Reactive Graph (No Hooks, No Virtual DOM)

In traditional frontend frameworks, state hides inside component closures (`useState`) and every change triggers tree re-execution plus Virtual DOM diffing.

In Blok, **all state lives in named, serializable `Cell<T>` nodes** inside a `Chronicle`—an in-memory Multi-Version Concurrency Control (MVCC) store:

- **`Cell<T>`**: Addressable mutable leaf state (`CellId`, label, formatter, and `lastOrigin: CausalOrigin?`).
- **`Computed<T>`**: Memoized derived signal that dynamically records the exact `Cell`s and upstream `Computed`s read during its evaluation.
- **Surgical Bindings (`subscribeBinding`)**: In the browser, real DOM elements are created **once**. Each dynamic text node, attribute, CSS custom property, or keyed list registers a binding directly on `Chronicle`. When a transaction commits, *only* the bindings subscribed to the changed `CellId`s execute.
- **Atomic Transactions & Rollback**: Every write runs in `Chronicle.transact(intentName, intentPayloadJson)` against a tentative write overlay. All registered `DomainInvariant`s are evaluated *before* commit. If any invariant fails, the overlay is discarded with zero state mutation and zero DOM patches.
- **Time-Travel & O(1) Forking**: Every committed revision snapshots cell values and origins, enabling instant `timeTravel(revisionId)` and isolated speculative `BlokInstance.fork()` timelines.

---

## 2. `SimulatedGuard` (Business Rules *Are* the UI Disable Logic)

Duplicating business constraints between reducer validation and frontend `disabled = ...` props is one of the most common sources of UI bugs—and leaves disabled buttons unable to explain *why* they are disabled.

Blok eliminates manual UI disable logic with **`SimulatedGuard`**:

1. Every `actionTrigger` declares only the `Intent` it dispatches (`intent = { AegisIntent.PromoteEnvironment(ReleaseEnvironment.Production) }`).
2. Blok attaches a reactive `Computed<SimulationVerdict>` that runs `Chronicle.dryRun(...)` inside a throwaway `OverlayWriteScope`.
3. Any unmodified cell read during the dry-run is forwarded through the guard's `ReadScope`, so the guard **automatically subscribes to every cell inspected by both the transition and every domain invariant**.
4. If the dry-run succeeds (`SimulationVerdict.Allowed`), the button is enabled and carries a `predictedDeltas` / `summary` preview.
5. If any invariant fails (`SimulationVerdict.Blocked`), the button automatically sets `aria-disabled="true"` (remaining keyboard-focusable so users and screen readers can inspect it), suppresses activation, and exposes the exact invariant violation reason via `aria-description` and an inline hint.

---

## 3. Phantom-Typed Semantic Topology

Coding agents frequently emit inaccessible `<div>` buttons, duplicate `<main>` landmarks, skipped heading levels (`<h1>` → `<h4>`), and unlabeled inputs.

Blok removes raw HTML tags and raw CSS class strings from application code and replaces them with a **Semantic Topology DSL**:

- **Compile-Time Heading Hierarchy**: `DocumentBuilder.main(...)` emits the single `<main>` landmark and `<h1>`, opening a `FlowScope<H2, I>`. Calling `section(...)` on `FlowScope<H2, I>` emits `<h2>` and opens `FlowScope<H3, I>`, continuing through `H6`. Skipping a heading rank does not compile.
- **Accessible Primitives by Construction**:
  - `textField` and `rangeField` always synthesize programmatic `<label for>`, place hints *above* the `<input>` linked via `aria-describedby`, and use typed `AutocompleteToken` enums.
  - `modalDialog` maps to native `<dialog closedby="any">` + `.showModal()` with automatic `aria-labelledby` and a `getBoundingClientRect()` backdrop-click fallback.
  - `inlinePopover` maps to native `[popover="auto"]` + Invoker Commands (`commandfor`/`command`) with a feature-detected fallback.
  - `keyedEach` reconciles list reordering via atomic **`Element.moveBefore()`** (preserving focus and element state) wrapped in **`document.startViewTransition()`**.

---

## 4. Perceptual OKLCH Token Algebra

Hardcoded hex codes (`#475569` on `#1e293b`) carry no perceptual contrast guarantee, causing frequent dark/light-mode readability regressions.

Blok models themes in perceptual **OKLCH (`Oklch(l, c, h, alpha)`)** in pure Kotlin `commonMain`:

- Exact `Oklch -> Oklab -> Linear sRGB -> sRGB` conversion and WCAG 2.1 relative luminance & contrast ratio math.
- `Oklch.ensureContrast(against, minRatio)` binary-searches perceptual lightness `L` while preserving hue so every foreground ink token is mathematically proven `>= 4.5:1` (text) and `>= 3.0:1` (`:focus-visible` outlines and borders) in **both** Dark and Light modes.
- `CssSynthesizer` emits structured `@layer blok.reset, blok.tokens, blok.layout, blok.surfaces, blok.overlays, blok.cortex;` stylesheets using logical properties, CSS Subgrid, `@container` queries, `100dvh`, `scrollbar-gutter: stable`, and `prefers-reduced-motion`.

---

## 5. `SemanticAuditor` & `ChaosExplorer` (Sub-Second Formal Verification)

Because a `BlokDefinition` is pure Kotlin in `commonMain`, verification does not wait for Chrome or Playwright:

- **`SemanticAuditor`** evaluates the live semantic tree at any revision and checks 7 built-in rules: single `<main>`, sequential headings, non-blank accessible names, WCAG 2.5.3 Label-in-Name, disambiguated button accessible names per scope, >= 24px target size contracts, and OKLCH contrast across Dark & Light modes.
- **`ChaosExplorer`** forks dozens or hundreds of independent MVCC timelines, samples candidate intents from `IntentDescriptor`s, and proves across thousands of steps that rejected transactions leak zero mutations and every reachable state passes all domain invariants and `SemanticAuditor` checks. If a bug is found, it delta-debug shrinks the failing intent trace to a minimal reproducer.

---

## 6. Live `AgentCortex` Protocol

Every mounted browser app is natively introspectable and controllable without CSS selectors:

- **`window.__BLOK_AGENT__`**: Synchronous JS global for DevTools or scripts (`snapshot()`, `explain(nodeId)`, `dispatchJson(...)`, `simulateJson(...)`, `timeTravel(rev)`, `runChaosJson(...)`).
- **In-Browser `AgentCortexHud`**: Docked inspector drawer for engineers reviewing agent work—showing live revision history with one-click Time-Travel, backward causal `"Why?"` trees, invariant/contrast proofs, and an in-browser Chaos Proof runner.
- **Ktor Agent Control Plane (`/agent/*` + `/agent/ws`)**: Bridges HTTP JSON requests directly to the connected live browser tab over WebSocket (or falls back seamlessly to a synchronized JVM headless twin when no tab is open).
