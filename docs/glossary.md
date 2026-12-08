# Glossary

An A–Z reference of core Blok concepts, types, and runtime components.

---

### `ActionTriggerNode` / `actionTrigger(...)`
An interactive button primitive bound to an `Intent` producer. Automatically wires a reactive **SimulatedGuard** (`Computed<SimulationVerdict>`) that manages `aria-disabled`, `aria-description`, and causal explanations with zero manual `disabled = ...` expressions.

### `AgentCortexHud`
The docked in-browser inspector drawer (`<aside aria-label="Blok Agent Cortex Inspector">`) displaying live MVCC telemetry, MVCC sync status (`Local` / `Synced` / `Pending`), active route/session info, causal `"Why?"` provenance trees, formal invariant & OKLCH contrast proofs, one-click Time-Travel, **Export Flight Recorder** traces, and an in-browser `ChaosExplorer` runner.

### `AgentSnapshot`
The serializable Semantic Twin JSON returned by `BlokSession.snapshot()`, `window.__BLOK_AGENT__.snapshot()`, `GET /agent/snapshot`, and the `blok_snapshot` MCP tool. Contains current revision, `sessionId`, cell snapshots with causal origins, invariant statuses, `SemanticAuditReport`, `measuredTargets`, revision history, intent catalog, and the evaluated semantic UI tree.

### `AsyncChaosDriver`
Pure `commonMain` deterministic async effect harness (`dev.blok.effects.AsyncChaosDriver`). Captures post-commit effects and `launchLatest` tasks without wall-clock threads, enabling tests and a seeded PRNG `fuzz(...)` runner to complete, fail, or cancel async work out of order while verifying that all `DomainInvariant`s hold after every step.

### `AutoIntentCodec` & `AutoIntentCatalogBuilder`
Zero-boilerplate serialization and catalog verification driven by `kotlinx.serialization.descriptors.SerialDescriptor` introspection (`dev.blok.spec`). `AutoIntentCodec` encodes/decodes sealed `Intent` payloads (accepting omitted, short, or qualified `"type"` discriminators). `AutoIntentCatalogBuilder` auto-synthesizes `IntentDescriptor`s for `data object`, `Boolean`, `Enum`, and bounded product variants, and `buildAndVerifyComplete()` throws `IncompleteIntentCoverageException` if any sealed variant is neither synthesized, explicitly `provide`d, nor `ignore`d.

### `BlokDefinition<Store, I, E>`
The atomic vertical specification of a Blok application or feature. Co-locates the reactive store factory, `IntentCodec`, `IntentDescriptor` catalog, `DomainInvariant`s, pure transition reducer, optional `coalescePolicy`, `ThemeSpec`, phantom-typed `SemanticNode` topology, and embedded `BlokScenario` proofs.

### `BlokRouter<R>`
Chronicle-native typed router (`dev.blok.routing.BlokRouter`) storing the active route in a transactional MVCC `Cell<R>` and projecting `currentPath: Computed<String>` through a `RouteCodec<R>`. Transitions run inside `Chronicle.transact` via `WriteScope.navigate(target)`, and `bindBrowserHistory(...)` bridges bidirectional browser `pushState` / `popstate` sync via `DomAdapter`.

### `BlokSession<Store, I, E>`
A mounted runtime session wrapping a `BlokInstance`. Provides the identical semantic API (`snapshot`, `explain`, `dispatch`, `triggerNode`, `inputNode`, `simulate`, `timeTravel`, `runChaos`) across JVM tests, Ktor server twins, MCP tools, and the browser.

### `BlokStore`
Declarative base class (`dev.blok.spec.BlokStore`) for MVCC-backed state stores using Kotlin property delegates (`by cell(...)`, `by serializedCell(...)`, `by computed { ... }`). Automatically derives stable `"<namespace>.<propertyName>"` IDs and readable title-cased labels from property names.

### `CausalOrigin`
Provenance stamp stored on every `Cell<T>` recording which `RevisionId`, `intentName`, and `intentSummary` last mutated it, along with `previousValueRepr` and `newValueRepr`.

### `CausalProofNode`
A node in the backward dependency DAG returned by `Chronicle.explainSignal()` and `BlokSession.explain(nodeId)`. Traces a UI element's state (e.g., a blocked `SimulatedGuard`) back through `Computed` signals to leaf `Cell`s and their `CausalOrigin`s.

### `Cell<T>`
An addressable, serializable, MVCC-versioned reactive state variable owned by `Chronicle`. Replaces component-local `useState` hooks.

### `ChaosExplorer`
Deterministic seeded multi-timeline state-space fuzzer in `blok-core`. Forks `N` MVCC timelines, executes randomized valid `Intent` sequences from registered `IntentDescriptor`s, verifies zero state leakage on rejected transactions, checks all domain invariants and `SemanticAuditor` rules, and delta-debug shrinks any failing trace (`shrinkTrace`).

### `Chronicle`
Blok's pure-Kotlin MVCC transactional reactive engine. Manages `Cell`s, `Computed`s, `KeyedSignal`s, surgical bindings, dependency-indexed `DomainInvariant` evaluation inside `transact()`, zero-mutation `dryRun()` overlays, transaction coalescing, bounded history eviction + checkpoints, raw snapshot exports/imports for `fork()`, and `timeTravel()`.

### `ChronicleConfig`
Configuration data class (`dev.blok.chronicle.ChronicleConfig`) controlling `Chronicle` history retention (`maxHistoryEntries`, default `256`) and periodic full snapshot interval (`checkpointInterval`, default `32`) for bounded-memory `timeTravel()`.

### `CoalescePolicy`
Data class (`dev.blok.chronicle.CoalescePolicy(key, windowMs = 400L)`) passed to `Chronicle.transact` (via `BlokDefinition.coalescePolicy`) to collapse rapid consecutive commits sharing the same `key` within `windowMs` into the current `RevisionEntry`, preserving the original `before` provenance while keeping history compact during typing or slider drags.

### `Computed<T>`
A lazy, memoized derived signal whose upstream `Cell`, `Computed`, and `KeyedSignal` dependencies are tracked dynamically on every read.

### `CssSynthesizer`
Compiles a verified `ThemeSpec` and Blok's layout/surface/overlay/cortex primitives into a structured `@layer` CSS stylesheet (`@layer blok.reset, blok.tokens, blok.layout, blok.surfaces, blok.overlays, blok.cortex;`) using CSS Custom Properties (`--blok-*`), logical properties, CSS Subgrid, `@container` queries, `StyleModifier` hooks, and reduced-motion rules.

### `DomAdapter`
Platform-agnostic browser/DOM interop interface (`dev.blok.runtime.dom.DomAdapter`) shared across `commonMain`, `jsMain`, and `wasmJsMain`. Abstracts `document.startViewTransition()`, `window.__BLOK_AGENT__` installation, live interactive target bounding-box measurement (`measureInteractiveTargets()`), WebSocket session/token resolution, timers, and browser History (`historyPushState`, `onPopState`, `currentPathname`).

### `DomainInvariant`
A named formal predicate (`ReadScope.() -> InvariantVerdict`) registered on `Chronicle`. Evaluated atomically before every commit *and* during every `SimulatedGuard` dry-run, with dependency-indexed `trackedCells` so commits skip invariants unrelated to the overlay's mutated cells.

### `DryRunOverlay` (`Chronicle.dryRun`)
A throwaway in-memory write map used by `SimulatedGuard`. Reads untouched cells through the caller's `ReadScope` (so reactive subscriptions stay accurate), evaluates relevant `DomainInvariant`s against tentative writes, and discards the overlay without mutating live state.

### `EffectRuntime<Store, I, E>`
Deterministic post-commit async effect runtime (`dev.blok.effects.EffectRuntime`). Launches `EffectHandler` coroutines only after `Chronicle.transact()` returns `TransactionOutcome.Committed`, provides `EffectContext.launchLatest(key)` to automatically cancel superseded work for the same key, and checks coroutine liveness before re-entrant `dispatch(intent)`.

### `FlightRecorder`
Production trace exporter and replay compiler (`dev.blok.runtime.flight.FlightRecorder`). `exportTrace` / `exportJson` serialize a `BlokSession`'s committed `Chronicle` history into a portable `FlightTrace` (`List<FlightIntentRecord>`), and `toScenario` / `fromFlightRecorder` decode it back into a deterministic `BlokScenario` (with a trailing `AssertNoAuditViolations`) for `ScenarioRunner`.

### `HtmlRenderer`
Pure `commonMain` HTML5 Server-Side Renderer (`dev.blok.runtime.ssr.HtmlRenderer`). `renderDocument(...)` compiles a `BlokSession` into valid HTML5 containing `<style id="blok-synthesized-css">`, semantic landmarks, `data-blok-node` / `data-blok-key` attributes, safely escaped text and attributes, and an embedded `<script id="blok-snapshot" type="application/json">` payload for zero-VDOM hydration.

### `Intent` & `IntentDescriptor`
`Intent` is the application's exhaustive `@Serializable sealed interface` of legal mutations. `IntentDescriptor` pairs each intent type with a human/agent summary and symbolic `sampleIntents` generators used for discovery and `ChaosExplorer` fuzzing.

### `IntentAuthority`
Classification enum (`dev.blok.runtime.sync.IntentAuthority`: `Local` vs `Authoritative`) used by `WindowAgentBridge.dispatchWithSync(...)` for dual-mode MVCC synchronization. `Local` intents commit on the client `Chronicle` at 0ms; `Authoritative` intents commit optimistically at 0ms, record a `PendingServerCommit`, and forward a `SyncEnvelope.ClientIntent` over `/agent/ws` for canonical `ServerCommit` broadcast or `ServerRollback`.

### `KeyedListNode` / `keyedEach(...)`
A reactive keyed collection primitive. On the browser (`SurgicalDomMount`), it reconciles item identity across reorders/filters using atomic `Element.moveBefore()` (with `insertBefore` fallback) so DOM state and focus are preserved.

### `KeyedSignal<T>`
Lightweight O(1) reactive signal (`dev.blok.chronicle.KeyedSignal`) for high-frequency or keyed item state (such as `keyedEach` item projections) that updates dependent `Computed`s and surgical bindings without creating MVCC `RevisionEntry` history records.

### `McpServerCore<Store, I, E>`
Pure `commonMain` Model Context Protocol (MCP) JSON-RPC 2.0 server (`dev.blok.runtime.mcp.McpServerCore`). Implements `initialize`, `notifications/initialized`, `ping`, `tools/list`, and `tools/call` for 8 `blok_*` tools (`blok_snapshot`, `blok_explain_node`, `blok_simulate_intents`, `blok_dispatch`, `blok_time_travel`, `blok_run_chaos`, `blok_list_sessions`, `blok_export_flight_recorder`), powering both Ktor `POST /mcp` and `McpStdioMain`.

### `Oklch` & `ThemeSpec`
Perceptual color representation (`l`, `c`, `h`, `alpha`) with CSS Color 4 chroma-reduction gamut mapping (`toSrgb()`), WCAG 2.1 contrast calculation, APCA perceptual lightness contrast (`apcaContrast()` returning signed `Lc`), and `ensureContrast()` binary search. `ThemeSpec.synthesize()` derives contrast-proven Dark and Light palettes automatically.

### Phantom Heading Levels (`H1`..`H6`)
Compile-time marker types implementing `HeadingLevel` on `FlowScope<H, I>`. `main` starts at `H2`, and each nested `section(...)` advances the scope's phantom type by one rank (`H2` → `H3` → ... → `H6`), making skipped headings a compile error.

### `RuntimeMode`
Enum (`dev.blok.runtime.flight.RuntimeMode`: `Development`, `Production`) controlling inspector exposure. In `Production`, `SurgicalDomMount` omits the `Agent Cortex` header button and `WindowAgentBridge` disables mutating `window.__BLOK_AGENT__` RPCs (`dispatch`, `clickNode`, `inputNode`, `timeTravel`) while retaining `FlightRecorder` export.

### `SemanticAuditor`
Headless UI/accessibility/contrast proof engine verifying structural accessibility, WCAG 2.5.3 Label-in-Name, scope-disambiguated button names, heading sequences, `SemanticIsland` contracts (`a11y.island-contract`), target sizes (both configured `TargetDensity` and browser `measuredTargets`), and OKLCH + APCA `Lc` contrast across Dark & Light modes.

### `SemanticIslandNode<Props>` / `semanticIsland(...)`
Escape hatch (`dev.blok.topology.SemanticIslandNode`) for custom-rendered regions (e.g., SVG charts, canvases, interactive widgets) paired with a mandatory `SemanticIslandManifest` (`islandType`, ARIA `role`, `accessibleName`, `KeyboardModel`, `minTargetPx`, `usedContrastPairs`) and reactive `summaryText` so `SemanticAuditor` and SSR still verify and describe the region. In the browser, `WebIslandRenderer<Props>` registered in `IslandRegistry` mounts and patches the custom DOM via `IslandMountHandle`.

### `SimulatedGuard`
The reactive `Computed<SimulationVerdict>` automatically attached to every `ActionTriggerNode`. Eliminates duplicated UI `disabled = ...` conditions by running the real transition and domain invariants in a microsecond MVCC dry-run.

### `StyleModifier`
Closed, serializable, token-governed layout and surface modifier (`dev.blok.style.StyleModifier`) attachable to sections, layout containers, `subgridCard`, and `semanticIsland`. Composes constrained `SpaceToken` (`padding`, `gap`), `SurfaceElevation`, `colSpan`, `TargetDensity`, and `containerName` via `then`—exposing zero raw CSS strings or pixel overrides.

### `SubBlokSpec` & `mountSubBlok(...)`
Fractal composition primitives (`dev.blok.spec.SubBlokSpec`, `FlowScope.mountSubBlok`) that mount a self-contained child store, register its invariants on `Chronicle`, preserve the caller's compile-time phantom heading level `H`, and lift all child intents, `SimulatedGuard`s, popovers, and semantic nodes into the parent `BlokDefinition`'s intent type.

### `SurgicalDomMount`
Blok's zero-VDOM Kotlin/JS and Kotlin/WasmJS browser renderer (`dev.blok.runtime.browser.SurgicalDomMount`). Supports both cold `mount(...)` and in-place SSR `hydrate(...)` without clearing existing `[data-blok-root]` DOM, attaching fine-grained `Chronicle` bindings directly to text nodes, attributes, CSS custom properties, dialogs, popovers, `SemanticIsland`s, and keyed lists via `Element.moveBefore()`.

### `TargetDensity`
Enum (`dev.blok.style.TargetDensity`: `Compact(28)`, `Standard(36)`, `Comfortable(44)`) specifying the minimum interactive target dimension in CSS pixels (all >= WCAG 2.5.8's `24px` floor). Exposed to CSS as `--blok-target-min` and `[data-blok-density]` and verified by `SemanticAuditor`.

### `WindowAgentBridge`
Installs `window.__BLOK_AGENT__` in the browser, runs dual-mode MVCC `dispatchWithSync(...)` against `IntentAuthority`, and maintains a WebSocket connection to `/agent/ws` on the Ktor server so external coding agents and MCP clients can inspect, explain, speculatively simulate, time-travel, synchronize commits, and drive live browser tabs over JSON.
