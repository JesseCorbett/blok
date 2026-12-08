# `Blok` Architecture Deep Dive

## 1. System Overview: One Co-Located Specification, Two Execution Twins

In `Blok`, a feature is authored once as a strongly typed `BlokDefinition<Store, Intent, Effect>` in `commonMain`. The exact same state cells, invariants, transitions, OKLCH palette, and phantom-typed semantic topology run simultaneously in:
1. **The Live Browser (`jsMain`)** via a zero-VDOM surgical DOM applier (`SurgicalDomMount`) with built-in `AgentCortexHud` and `window.__BLOK_AGENT__`.
2. **The Sub-Millisecond Headless Twin (`jvmMain` / `jsNode` / `wasmJsNode`)** powering embedded scenarios, `SemanticAuditor`, `ChaosExplorer`, and the Ktor Agent Control Plane fallback.

```mermaid
flowchart LR
    Spec["BlokDefinition (commonMain)\nCells • Intents • Invariants • OKLCH • Phantom Topology"]
    Chronicle["Chronicle MVCC Graph\nCell<T> • Computed<T> • DryRunOverlay • TimeTravel"]
    Browser["Browser Runtime (jsMain)\nSurgicalDomMount • moveBefore() • ViewTransitions • <dialog> • [popover]"]
    HUD["Agent Cortex HUD + window.__BLOK_AGENT__"]
    Ktor["Ktor Agent Control Plane (jvmMain)\n/agent/snapshot • /agent/explain • /agent/simulate • /agent/ws"]
    Chaos["Headless Verifier (JVM / Node / Wasm)\nSemanticAuditor • OKLCH Contrast • ChaosExplorer"]

    Spec --> Chronicle
    Chronicle --> Browser
    Browser <--> HUD
    HUD <-->|WebSocket /agent/ws| Ktor
    Spec --> Chaos
```

---

## 2. `Chronicle` MVCC & `SimulatedGuard` (Zero Duplicated UI Disable Logic)

Every mutation happens exclusively via `Chronicle.transact(intentName, payloadJson) { ... }`. Before any mutation commits, `Chronicle` runs all registered `DomainInvariant`s against a tentative `OverlayWriteScope`. Any violation atomically discards the overlay with zero DOM patches.

`SimulatedGuard` turns that same invariant engine into live UI state without duplicating a single `disabled = ...` condition:

```mermaid
sequenceDiagram
    participant UI as ActionTriggerNode (DOM Button)
    participant Guard as Computed<SimulationVerdict>
    participant Overlay as DryRunOverlay (Chronicle.dryRun)
    participant Inv as DomainInvariants

    UI->>Guard: Subscribe surgical binding
    Guard->>Overlay: dryRun(produceIntent(), parentReadScope = Guard)
    Overlay->>Overlay: Read unmodified Cells via Guard's ReadScope (records exact deps!)
    Overlay->>Overlay: Write tentative mutations into throwaway HashMap
    Overlay->>Inv: Evaluate all DomainInvariants against overlay
    Inv-->>Overlay: Pass or List<InvariantViolation>
    Overlay-->>Guard: SimulationVerdict.Allowed(deltas) | Blocked(violations)
    Guard-->>UI: Patch aria-disabled + aria-description + causal proof handle
```

Because `DryRunOverlay` delegates unmodified cell reads to `Guard`'s `ReadScope`, the `SimulatedGuard` `Computed` automatically subscribes to **the exact subset of `Cell`s inspected by the transition and invariants**—and never mutates real state or triggers reactive cycles.

---

## 3. Phantom-Typed Semantic Topology (Compile-Time Accessibility)

Traditional web frameworks let agents emit arbitrary `<div>` trees and skipped headings (`<h1>` → `<h4>`). `Blok` encodes document hierarchy directly in Kotlin's type system:

- `DocumentBuilder.main(...)` emits the single `<main>` landmark + `<h1 tabindex="-1">` + skip-link and opens `FlowScope<H2, I>`.
- `FlowScope<H2, I>.section(...)` emits `<h2>` and opens `FlowScope<H3, I>`.
- `FlowScope<H3, I>.section(...)` emits `<h3>` and opens `FlowScope<H4, I>` (continuing through `H6`).
- `ModalDialogNode` resets its interior to an independent dialog window context with `aria-labelledby`, `closedby="any"`, and a feature-detected `getBoundingClientRect()` backdrop light-dismiss fallback.
- `TextFieldNode` enforces explicit `<label for>`, typed `AutocompleteToken`, and places hints *above* `<input>` linked via `aria-describedby`.

---

## 4. Perceptual OKLCH Token Algebra & Modern `@layer` CSS

Instead of untyped hex codes or Tailwind class strings, `ThemeSpec.synthesize(...)` derives Dark and Light palettes in perceptual **OKLCH** space (`Oklch(l, c, h)`), converts to linear & gamma-encoded sRGB in pure Kotlin `commonMain`, and runs `ensureContrast(against, minRatio)` binary search on perceptual lightness `L` to mathematically guarantee:
- Text / Surface pairs: **WCAG `>= 4.5:1`**
- `:focus-visible` (`3px solid`, `3px` offset) & strong borders: **WCAG `>= 3.0:1`**

`CssSynthesizer` compiles these tokens into `@layer blok.reset, blok.tokens, blok.layout, blok.surfaces, blok.overlays, blok.cortex;` using CSS Custom Properties (`--blok-*`), logical properties (`inline-size`, `block-size`, `padding-inline`, `margin-inline-start: auto`), `align-items: safe center`, `flex-wrap: balance`, CSS Subgrid, `@container` queries, `100dvh`, `scrollbar-gutter: stable`, `>= 24x24px` target sizing (`44px` on `pointer: coarse`), and `@media (prefers-reduced-motion: reduce)`.

---

## 5. Autonomous Verification: `SemanticAuditor` + `ChaosExplorer`

During `./gradlew check` (and live inside the browser Agent Cortex HUD), `ChaosExplorer` forks `N` independent MVCC timelines, executes thousands of valid `Intent` sequences from each `Blok`'s `IntentDescriptor` catalog, and proves at every reachable state:
1. Rejected transactions mutate **zero** cells.
2. Committed transactions satisfy **100%** of `DomainInvariant`s.
3. `SemanticAuditor` reports **zero** violations across:
   - `a11y.single-main`
   - `a11y.heading-sequence`
   - `a11y.accessible-names`
   - `a11y.label-in-name` (WCAG 2.5.3)
   - `a11y.disambiguated-actions` (WCAG 4.1.2)
   - `visual.oklch-contrast` (both Dark and Light modes)
   - `visual.target-size` (WCAG 2.5.8)

If any violation is discovered, `ChaosExplorer` delta-debugs (`shrinkTrace`) the failing sequence down to a minimal counterexample trace.
