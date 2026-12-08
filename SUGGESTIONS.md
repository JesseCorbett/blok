# `Blok` Engineering Evaluation & Evolution Roadmap

## Key Takeaways

- **Core Thesis Strength**: `Blok` (~2,800 LOC across `:blok-core`, `:blok-runtime`, and `:blok-showcase`) makes a compelling first-principles bet: when coding agents author UI and engineers review invariants, a framework should optimize for **compile-time semantic topology, zero-mutation causal dry-runs (`SimulatedGuard`), perceptual OKLCH contrast proofs, and sub-millisecond headless JVM verification** rather than JSX/Tailwind typing shortcuts.
- **Current Prototype Boundary**: Today, `Blok` is a **single-screen, synchronous, in-memory state machine** over a closed set of 19 hardcoded semantic widgets. Several headline mechanisms contain prototype shortcuts (unbounded MVCC snapshot history, leaked `Computed` registrations in keyed lists, $O(N^2)$ list item signal lookups, non-`subgrid` card rows, mocked target-size audit constants, and single-tab unauthenticated WebSocket bridging).
- **Path to Full Potential**: To evolve from a sharp thesis demo into a serious Kotlin web framework, `Blok` should shift its philosophy from **"a closed widget cage"** to **"open primitives governed by verifiable contracts"**—extending MVCC across the client/server network boundary, executing async effects deterministically at commit boundaries, opening `SemanticNode` to contract-checked custom islands, introducing fractal sub-Blok composition, making URLs/SSR native to `Chronicle`, and eliminating stringly-typed plumbing via Kotlin property delegates and KSP.

---

## Part 1: Current Prototype Evaluation

### 1. Whole-Product Assessment & Fit

- **What Works Exceptionally Well**:
  - **Zero Drift Between Business Rules and UI State**: `SimulatedGuard` (`Chronicle.dryRun` delegating unmodified reads through a parent `ReadScope`) eliminates duplicated `disabled = ...` expressions and automatically surfaces causal violation explanations (`aria-disabled="true"`, `aria-description`, and `explain(nodeId)`).
  - **Sub-Millisecond Headless Twin**: Running the exact same `BlokDefinition` on `jvmMain` allows `ScenarioRunner`, `SemanticAuditor`, and `ChaosExplorer` to verify domain invariants, heading hierarchies, WCAG Label-in-Name rules, and Dark/Light contrast ratios in milliseconds without booting Chrome or burning vision tokens.
  - **Modern Web Platform Alignment**: `SurgicalDomMount` and `ModernDomInterop` embrace native browser capabilities (`Element.moveBefore()`, `document.startViewTransition()`, `<dialog closedby="any">`, `[popover="auto"]`, Invoker Commands, `@layer`, `@container`, and `aria-live` regions) with clean progressive fallbacks.
- **Strongest Product Wedge**: Internal engineering consoles, workflow/release orchestrators, approval gates, admin control planes, and agent-operated dashboards where domain invariants are dense.
- **Weakest Product Wedge (As-Is)**: Multi-route SaaS apps with heavy async I/O, content/marketing properties requiring SEO/SSR, and rich interactive canvases or apps dependent on third-party JS widget ecosystems (Monaco, charting, rich-text editors, virtualized data grids).

---

### 2. Subsystem Audit: Strengths, Sharp Edges & Concrete Fixes

| Subsystem | What Stands Out | Prototype Shortcuts & Bugs Found | Concrete Engineering Fix |
| :--- | :--- | :--- | :--- |
| **`Chronicle` & `SimulatedGuard`** (`Chronicle.kt`) | `OverlayReadScope` delegating unmodified cell reads to `parentReadScope` gives `Computed<SimulationVerdict>` automatic, exact dependency tracking with zero state mutation. | 1. **Unbounded memory**: `revisionSnapshots` and `historyLog` store full `Map<CellId, Any?>` copies on every transaction (e.g., 50 keystrokes = 50 full snapshots).<br>2. **Global invariant sweep**: Every `dryRun` evaluates *all* registered invariants regardless of which cells were touched.<br>3. **`fork()` cost**: Re-instantiates the entire store, invariants, and topology ($O(N_{\text{cells}} + N_{\text{topology}})$), not $O(1)$. | 1. Store sparse `CellDelta` undo logs or structural-sharing persistent maps (`kotlinx.collections.immutable`) with a configurable ring-buffer cap and input coalescing.<br>2. Index `DomainInvariant`s by upstream `CellId` dependencies after initial evaluation so `dryRun` only re-checks invariants intersecting `overlay.keys`. |
| **Phantom Topology & `SemanticAuditor`** (`TopologyDsl.kt`, `SemanticAuditor.kt`) | Compile-time heading progression (`FlowScope<H2>`..`FlowScope<H6>`) makes skipped headings unrepresentable; `SemanticAuditor` catches WCAG 2.5.3 and duplicate action labels headlessly. | 1. **Closed widget union**: `sealed interface SemanticNode` hardcodes 19 nodes in `:blok-core` with no custom DOM/JS escape hatch.<br>2. **Mocked geometry check**: `visual.target-size` audits hardcoded constants (`minTargetPx = 36`) rather than actual CSS/layout rules.<br>3. **Dialog/popover blind spot**: `a11y.disambiguated-actions` skips uniqueness checks when `insideDialog == true` and ignores popovers. | 1. Introduce an open `SemanticIslandNode` requiring explicit ARIA/focus/contrast contracts.<br>2. Scope `seenButtonNames` per landmark/modal/popover container rather than disabling disambiguation inside overlays.<br>3. Tie target-size audits to token density contracts + optional browser `getBoundingClientRect()` verification via `AgentCortex`. |
| **`SurgicalDomMount`** (`SurgicalDomMount.kt`) | Zero-VDOM direct bindings (`textContent`, attributes, `Element.moveBefore()`) keep updates surgical and preserve DOM focus/state across reorders. | 1. **Leaked `Computed` nodes in `mountKeyedList`**: Each list item registers `chronicle.computed("${id}.item.$key")` which is never removed from `Chronicle.computeds` when the key unmounts.<br>2. **$O(N^2)$ list lookup**: Each item's `Computed` scans `listNow.firstOrNull { keyOf(it) == key }` on every list change.<br>3. **Eager `ConditionalNode`**: Mounts hidden children immediately (`wrap.hidden = true`), keeping hidden bindings active.<br>4. **View Transition overuse**: `SegmentedChoiceNode` wraps every click in `startViewTransition()`. | 1. Add `ComputedHandle.dispose()` (or keyed per-item `Cell<T>` map updated in $O(N)$ by the list binding) so item lookup is $O(1)$ and unmounted keys free all graph nodes.<br>2. Make `ConditionalNode` lazy-mount/dispose by default (with an explicit `keepAlive = true` flag when state preservation is desired). |
| **OKLCH & `CssSynthesizer`** (`OklchAndTheme.kt`, `CssSynthesizer.kt`) | Pure-Kotlin OKLCH math + 48-step lightness binary search (`ensureContrast`) guarantees readable Dark & Light palettes without external libraries. | 1. **sRGB clipping vs. CSS `oklch()`**: `toSrgb()` clamps channels individually to `[0.0, 1.0]` while `toCss()` emits raw `oklch(L% C H)`, which browsers gamut-map differently on P3 displays.<br>2. **Misnamed Subgrid**: `SubgridCardNode` sets `grid-template-rows: auto 1fr auto` on each card independently rather than `grid-row: span 3; grid-template-rows: subgrid`, so card rows do not align across columns. | 1. Implement CSS Color 4 OKLCH chroma reduction into sRGB gamut before computing WCAG luminance (and consider adding APCA `Lc` alongside WCAG 2.1).<br>2. Update `.blok-subgrid-card` to `grid-row: span 3; grid-template-rows: subgrid;` when inside `.blok-card-subgrid-host`. |
| **`ChaosExplorer`** (`ChaosExplorer.kt`) | Autonomous multi-timeline fuzzing + delta-debugging trace shrinking (`shrinkTrace`) catches state-machine bugs in milliseconds. | 1. **Memoryless random walk**: Uniform random sampling without state hashing re-explores identical states repeatedly.<br>2. **Shrinker asymmetry**: `reproducesFailure` audits every step and omits the rejected-transaction state-leak check present in `explore`. | 1. Hash canonical cell snapshots (`StateFingerprint`) to bias exploration toward novel states and track state/branch coverage.<br>2. Extract a single shared step-assertion predicate used identically by `explore` and `reproducesFailure`. |
| **`AgentCortex` & Ktor Control Plane** (`WindowAgentBridge.kt`, `Server.kt`) | `/agent/snapshot`, `/agent/explain/{nodeId}`, and speculative `/agent/simulate` replace brittle CSS-selector scraping with causal state introspection. | 1. **Zero auth & `0.0.0.0` bind**: Exposes live session mutation endpoints without authentication.<br>2. **Single-tab race**: `AtomicReference<WebSocketSession?>` means a second browser tab overwrites the first.<br>3. **`jvmTwin` state drift**: Local browser clicks mutate the browser `Chronicle` without syncing back to `jvmTwin`. | 1. Bind dev control plane to `127.0.0.1` by default with bearer token auth.<br>2. Multiplex browser tabs by `sessionId` (`Map<SessionId, WebSocketSession>`).<br>3. Stream committed browser revisions (or invert authority to the server) so twins never diverge. |

---

## Part 2: Architectural Gaps Blocking Real-World Apps

1. **Inert Effect System**: `BlokDefinition.transition` returns `List<E>`, and `BlokInstance.dispatch` appends them to `emittedEffects: MutableList<E>`, where nothing executes them. Real applications need structured async I/O (HTTP fetches, timers, WebSocket subscriptions, cancellation, and retry/error intents).
2. **Monolithic Store & Flat Intent Space**: Every feature shares a single `Store`, a single sealed `Intent` hierarchy, and a single global invariant list. Without hierarchical composition, large apps face massive `when` blocks and global guard re-evaluations.
3. **No Routing, URL Sync, or SSR/Hydration**: There is no browser `History` integration, deep-linking, or multi-page navigation, nor server-side HTML pre-rendering despite `DocumentRootNode` already running cleanly on the JVM.
4. **Partial Wasm Target & Boilerplate Friction**: `:blok-core` supports `wasmJs`, whereas `:blok-runtime` and `:blok-showcase` are currently `jvm` + `js` only (`js(...)` dynamic helpers and `kotlinx-browser`). Authoring also requires manual string IDs on every cell/computed, handwritten `JsonIntentCodec` `when` mappings, and manual `IntentDescriptor` sample lists.

---

## Part 3: Design & Philosophy Shifts to Reach Full Potential

To blossom from an experimental prototype into a flagship framework, `Blok` should evolve across six architectural pillars:

| Dimension | Current Prototype Philosophy | Full-Potential Framework Philosophy |
| :--- | :--- | :--- |
| **State Authority** | Browser-only MVCC truth with a drifting JVM fallback twin | **Full-Stack MVCC**: Optimistic 0ms client `dryRun`/overlay backed by authoritative JVM server commits |
| **Side Effects** | Synchronous-only transitions; unexecuted `List<E>` | **Boundary-Recorded Async Effects**: Post-commit `@RestrictsSuspension` / coroutine effect handlers feeding results back as recorded Intents |
| **Extensibility** | Closed `sealed interface SemanticNode` (19 widgets) | **Open `SemanticIsland` Protocol**: Custom DOM/JS components governed by mandatory ARIA, focus, and token contracts |
| **Composition** | Single flat `Store`, flat `Intent`, global invariants | **Fractal Sub-Bloks**: Scoped stores/lenses, dependency-indexed invariants, and coalesced streaming inputs |
| **Web Lifecycle** | Client-only `innerHTML = ""` mount with no URL routing | **Chronicle-Native URL Cell + Zero-VNode JVM SSR** with surgical `data-blok-node` hydration |
| **Ergonomics & Tooling** | Manual string IDs, manual codecs, dev-only HTTP bridge | **`by cell()` Delegation + KSP Exhaustive Fuzzing** + first-class MCP Server & production flight-recorder traces |

---

### Pillar 1: Full-Stack MVCC & Deterministic Async Effects

In production web systems, critical invariants (quotas, permissions, concurrent edits across users) cannot live solely in browser memory. Because `Blok` already defines `Store`, `Intent`, and `DomainInvariant` in `commonMain`, it is uniquely positioned to unify client and server state:

- **Optimistic Client + Authoritative Server `Chronicle`**:
  - Classify intents (or invariants) as *local-ephemeral* (e.g., search filter, theme toggle, draft input) vs. *shared-authoritative* (e.g., dispatching an agent, promoting a release).
  - On the client, `SimulatedGuard` still runs synchronously in 0ms against the local replica, and clicking applies an optimistic MVCC transaction tagged `PendingServerCommit(baseRev)`.
  - Over WebSocket/RPC, the JVM server validates the intent against authoritative invariants, commits the canonical revision, and broadcasts `CellDelta`s to subscribed clients (or sends a structured `Rejected(violations)` rollback that cleanly reverts the optimistic overlay).
- **Deterministic Post-Commit Effect Runtime**:
  - Keep `transition` 100% pure so `SimulatedGuard` dry-runs and `ChaosExplorer` never trigger network calls.
  - Execute emitted `Effect`s in a dedicated `EffectInterpreter<E, I>` *only after* `Chronicle.transact` commits, supporting structured concurrency keys (e.g., `EffectKey("search-query")` for automatic cancellation/debounce of in-flight work).
  - Require every effect completion, stream event, or error to re-enter `Chronicle` as a serializable `Intent`. Because external nondeterminism only crosses at explicit intent boundaries, **replay, `timeTravel()`, and `explainSignal()` remain 100% deterministic**, and `ChaosExplorer` can fuzz async race conditions (out-of-order completions, timeouts, retries) in pure JVM memory.

```kotlin
// Conceptual post-commit deterministic effect boundary
fun interface EffectHandler<E : Any, I : Any> {
    suspend fun EffectContext<I>.handle(effect: E)
}

interface EffectContext<I : Any> {
    /** Re-enters Chronicle as a recorded, causally linked transaction. */
    suspend fun dispatch(intent: I)

    /** Scopes in-flight coroutines by key (auto-cancels superseded requests). */
    suspend fun launchLatest(key: String, block: suspend () -> Unit)
}
```

---

### Pillar 2: Open `SemanticIsland` Escape Hatches & Token-Governed Styling

Restricting raw `<div>` and Tailwind class soup prevents 90% of agent UI bugs, yet sealing `SemanticNode` blocks real-world adoption whenever an app needs custom visualizations, canvas editors, or third-party JS widgets.

- **`SemanticIsland` Contract API**:
  - Replace the closed `SemanticNode` hierarchy (or extend it via an explicit `SemanticIslandNode<Props>`) so libraries and app teams can mount custom browser elements (`jsMain` / `wasmJsMain`) while still participating in headless `jvmMain` verification.
  - Every island must declare a **Semantic Manifest**: `role`, `accessibleName: Signal<String>`, `keyboardModel` (e.g., roving tabindex, arrow navigation, escape behavior), `usedContrastPairs`, `minTargetPx`, and optional child `SemanticNode` slots.
  - On the JVM, `SemanticAuditor` and `AgentCortex` evaluate the manifest and state signals; in the browser, the island receives a surgical lifecycle (`mount`, `patch(ReadScope)`, `dispose`).
- **Typed Token Layout & Style Modifiers**:
  - Instead of locking every app into one hardcoded dashboard aesthetic, expose a constrained, type-safe `StyleModifier` DSL parameterized *exclusively* by verified `ThemeSpec` tokens (spacing scale, surface elevation, container breakpoints, grid spans, density, and reduced-motion-safe transitions).
  - Agents get expressive layout and visual control while arbitrary hex colors, unverified contrast pairs, and magic pixel hacks remain unrepresentable at compile time.

---

### Pillar 3: Fractal Composition, Scoped Invariants & Input Coalescing

As an application grows from 15 intents to 150, `Blok` needs modular composition without sacrificing single-timeline causal provenance:

- **Composable Sub-Bloks (`mountBlok`)**:
  - Allow a parent `BlokDefinition` to embed child `BlokDefinition`s within any `FlowScope<H, ParentIntent>`.
  - Notice how naturally phantom heading types compose: a child component authored generically over `FlowScope<H, ChildIntent>` (using `H.Next` type-level progression) adapts its `<h2>`/`<h3>`/`<h4>` tags automatically based on where the parent mounts it!
  - Namespace child `CellId`s (`parent.child.field`) and lift `ChildIntent` into `ParentIntent` via generated or declarative lenses on a shared `Chronicle`.
- **Dependency-Indexed Invariants**:
  - During rev#0 initialization, record each `DomainInvariant`'s dynamic `CellId` read set (just like `Computed` already does).
  - During `transact` and `dryRun`, only re-evaluate invariants whose read sets intersect the transaction's mutated `CellId`s. Keystroke mutations in a modal draft will evaluate in $O(1)$ without touching unrelated domain invariants.
- **Transaction Coalescing (`CoalescePolicy`)**:
  - Allow high-frequency intents (`UpdateDraftTitle`, `UpdateRangeSlider`, pointer drag) to specify a `CoalesceKey` (e.g., merge consecutive revisions on the same key within 400ms or until focus blur). Surgical DOM bindings still fire on every frame, while the MVCC revision log stays clean and meaningful for human/agent Time-Travel.

---

### Pillar 4: URL Routing as a `Chronicle` Cell & Pure-JVM SSR Hydration

- **Chronicle-Native Typed Router**:
  - Represent the active route (`path`, typed query state, active dialog/drawer) as a `Cell<Route>` bidirectional-synced with the browser `History` API (`pushState` / `popstate`) and wrapped in `document.startViewTransition()`.
  - Route guards become ordinary `DomainInvariant`s (e.g., blocking navigation away from dirty unsaved critical forms or unauthorized views with automatic `SimulatedGuard` explanations on nav links).
  - `ChaosExplorer` gains automatic multi-page navigation fuzzing for free.
- **Zero-VNode JVM SSR + Surgical Hydration**:
  - Add an `HtmlRenderer` in `commonMain`/`jvmMain` that serializes `DocumentRootNode` at the current `Chronicle` revision into semantic HTML + inline `<style id="blok-synthesized-css">` + `<script id="blok-snapshot" type="application/json">`.
  - Update `SurgicalDomMount` with a `hydrate()` mode that walks existing `[data-blok-node="..."]` elements in place and attaches `Chronicle.subscribeBinding` listeners without clearing `host.innerHTML`. Because there is no Virtual DOM, hydration requires zero component double-rendering.
- **Complete `wasmJs` Parity in `:blok-runtime`**:
  - Abstract the small surface of `org.w3c.dom` and `ModernDomInterop` calls behind a thin `DomAdapter` interface in `webMain` (`jsMain` + `wasmJsMain`), unlocking full Kotlin/Wasm browser execution alongside Kotlin/JS.

---

### Pillar 5: Zero-Boilerplate Kotlin Ergonomics (Delegation + KSP)

Eliminating repetitive string IDs and manual codecs makes both humans and coding agents faster while closing silent verification gaps:

- **Property Delegation for `Store` Declarations**:
  ```kotlin
  class AegisStore(chronicle: Chronicle) : BlokStore(chronicle) {
      val themeMode by serializedCell(ThemeMode.Dark)
      val maxTokenBudget by serializedCell(100_000)
      val tasks by serializedCell(initialWorkstreams())

      val activeSynthesizingCount by computed {
          tasks.value.count { it.status == WorkstreamStatus.Synthesizing }
      }
  }
  ```
  `provideDelegate` automatically derives stable `CellId("AegisStore.maxTokenBudget")` and human-readable labels from `KProperty.name`, making copy-paste ID collisions impossible.
- **KSP-Generated `IntentCodec` & Exhaustive `ChaosExplorer` Catalogs**:
  - Use a lightweight KSP processor (or `kotlinx.serialization.descriptors.SerialDescriptor` introspection) on `@BlokIntents sealed interface AegisIntent` to generate `IntentCodec` automatically.
  - Automatically synthesize `IntentDescriptor`s for `data object`, `Boolean`, `Enum`, and bounded numeric parameters, and require an explicit `@SampleProvider` or compile-time error for open primitives (`String`, entity IDs). Adding a new `Intent` variant without fuzzer coverage becomes a **compile error** rather than a silent blind spot.

---

### Pillar 6: First-Class MCP Server & Production Flight Recorder

`AgentCortex` is `Blok`'s signature capability and deserves to graduate from a showcase demo bridge into production-grade tooling:

- **Built-In MCP (Model Context Protocol) Transport**:
  - Expose `BlokSession` / Ktor Agent Control Plane directly as a standard MCP server (`stdio` and Streamable HTTP/SSE) with multi-session tab routing (`sessionId`) and local auth tokens.
  - Coding agents (Gemini, Claude Code, Cursor, Antigravity workflows) can discover and invoke `blok_snapshot`, `blok_explain_node`, `blok_simulate_intents`, `blok_dispatch`, and `blok_run_chaos` natively without `curl` shell wrappers or Playwright setups.
- **Production Causal Flight Recorder**:
  - Compile out `AgentCortexHud` and mutation bridges in production builds via feature flags, while retaining a lightweight ring buffer of the last $K$ committed `RevisionEntry` envelopes.
  - When a client hits an unhandled error or user feedback trigger, export that compact JSON trace and hydrate it directly into a JVM unit test (`BlokScenario.fromFlightRecorder(json)`), turning any user-reported issue into an instant deterministic reproduction.

---

## Suggested Implementation Phasing

1. **Phase 1 — Harden the Core Kernel (`:blok-core` & `:blok-runtime`)**:
   - Fix `mountKeyedList` `Computed` leaks and $O(N^2)$ item lookups; make `ConditionalNode` lazy; fix real CSS `subgrid` alignment; implement proper OKLCH gamut reduction; scope `SemanticAuditor` action disambiguation inside dialogs/popovers; add bounded snapshot history + input coalescing; secure `/agent/*` on `127.0.0.1` with multi-tab `sessionId` routing.
2. **Phase 2 — Ergonomics & `wasmJs` Runtime Parity**:
   - Add `BlokStore` `provideDelegate` (`by cell`, `by serializedCell`, `by computed`), derive `IntentCodec` from `kotlinx.serialization` descriptors / KSP, and port `:blok-runtime` to shared `webMain` (`js` + `wasmJs`).
3. **Phase 3 — Async Effects, Routing & Open `SemanticIsland`s**:
   - Ship the post-commit coroutine `EffectInterpreter` (with recorded boundary intents and `ChaosExplorer` async fuzzing), Chronicle-backed `Cell<Route>` router, and contract-checked `SemanticIsland` + token `StyleModifier` APIs.
4. **Phase 4 — Full-Stack MVCC, JVM SSR Hydration & Native MCP**:
   - Add JVM `HtmlRenderer` + surgical DOM hydration, optimistic client / authoritative server `Chronicle` sync over WebSockets, and a standalone MCP server + production flight-recorder test generator.
