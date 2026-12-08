# Introduction to Concepts

Blok is designed around one premise: **when coding agents write most of the implementation code, the framework should maximize compile-time invariants, causal transparency, and sub-second headless verification—not human JSX typing shortcuts.**

Ten interlocking concepts form the unified framework across `jvm`, `js`, and `wasmJs`.

---

## 1. `Chronicle` MVCC Reactive Graph & `BlokStore` Delegates

In traditional frontend frameworks, state hides inside component closures (`useState`) and every change triggers tree re-execution plus Virtual DOM diffing.

In Blok, **all state lives in named, serializable `Cell<T>` nodes** inside a `Chronicle`—an in-memory Multi-Version Concurrency Control (MVCC) store:

- **`BlokStore` Property Delegates**: Subclass `BlokStore(chronicle, namespace)` and declare reactive state with `by cell(...)`, `by serializedCell(...)`, and `by computed { ... }`. Stable `"<namespace>.<propertyName>"` IDs and readable labels are derived automatically from property names.
- **`Cell<T>` & `KeyedSignal<T>`**: Addressable mutable leaf state (`CellId`, label, formatter, and `lastOrigin: CausalOrigin?`), paired with lightweight `KeyedSignal<T>` projections for high-frequency list item updates that avoid creating MVCC history entries.
- **`Computed<T>`**: Memoized derived signal that dynamically records the exact `Cell`s and upstream signals read during evaluation.
- **Dependency-Indexed Invariants & Coalescing**: Every `Chronicle.transact(...)` runs in an `OverlayWriteScope` and evaluates only `DomainInvariant`s whose `trackedCells` intersect the overlay's mutated cells—rolling back atomically with zero DOM patches on any violation. Rapid edits (such as search typing or sliders) can attach a `CoalescePolicy(key, windowMs)` to fold consecutive commits cleanly into a single `RevisionEntry`.
- **Bounded History, Time-Travel & O(1) Forking**: `ChronicleConfig(maxHistoryEntries, checkpointInterval)` keeps history bounded with periodic checkpoints for instant `timeTravel(revisionId)` and isolated speculative `BlokInstance.fork()` timelines.

---

## 2. `SimulatedGuard` & `AutoIntentCodec`

- **`SimulatedGuard`**: Every `actionTrigger` declares only the `Intent` it dispatches. Blok attaches a `Computed<SimulationVerdict>` that runs `Chronicle.dryRun(...)` inside a throwaway `OverlayWriteScope`, subscribing automatically to every cell read by the transition and invariants. Blocked actions automatically set `aria-disabled="true"` (keeping keyboard focusability) and expose the exact violation via `aria-description` and an inline hint.
- **`AutoIntentCodec` & `AutoIntentCatalogBuilder`**: Instead of maintaining handwritten `when (intent)` serialization tables, `AutoIntentCodec(MyIntent.serializer())` derives wire encoding/decoding directly from `kotlinx.serialization` `SerialDescriptor`s. `AutoIntentCatalogBuilder(MyIntent.serializer()).buildAndVerifyComplete()` auto-synthesizes finite-domain `IntentDescriptor`s (`data object`, `Boolean`, `Enum`, bounded combinations) and throws `IncompleteIntentCoverageException` if any sealed variant is uncovered.

---

## 3. Phantom-Typed Semantic Topology, `StyleModifier`, and `SemanticIsland`

Coding agents frequently emit inaccessible `<div>` buttons, duplicate `<main>` landmarks, skipped heading levels (`<h1>` → `<h4>`), and unlabeled inputs.

- **Compile-Time Heading Hierarchy**: `DocumentBuilder.main(...)` emits the single `<main>` landmark and `<h1>`, opening `FlowScope<H2, I>`. Each nested `section(...)` advances the phantom `HeadingLevel` (`H2` → `H3` → ... → `H6`). Skipping a heading rank does not compile.
- **Accessible Primitives by Construction**:
  - `textField` and `rangeField` synthesize `<label for>`, place hints *above* `<input>` linked via `aria-describedby`, and use typed `AutocompleteToken`s.
  - `modalDialog` maps to native `<dialog closedby="any">` + `.showModal()` with a `getBoundingClientRect()` light-dismiss fallback.
  - `inlinePopover` maps to native `[popover="auto"]` + Invoker Commands (`commandfor`/`command`) with a feature-detected fallback.
  - `keyedEach` reconciles list reordering via atomic **`Element.moveBefore()`** wrapped in **`document.startViewTransition()`**.
- **Token-Governed `StyleModifier`**: Containers, `subgridCard`, and `semanticIsland` accept closed `StyleModifier` values (`SpaceToken`, `SurfaceElevation`, `colSpan`, `TargetDensity`, `containerName`)—never arbitrary CSS strings.
- **Contract-Verified `SemanticIsland`**: Custom DOM/SVG/canvas regions use `semanticIsland(...)` with a `SemanticIslandManifest` (`islandType`, ARIA `role`, `accessibleName`, `KeyboardModel`, `minTargetPx`, `usedContrastPairs`) and reactive `summaryText`, mounted in browsers via `WebIslandRenderer` + `IslandRegistry`.

---

## 4. Perceptual OKLCH Token Algebra, Gamut Mapping & APCA `Lc`

Blok models themes in perceptual **OKLCH (`Oklch(l, c, h, alpha)`)** in pure Kotlin `commonMain`:

- **CSS Color 4 Gamut Mapping**: `Oklch.toSrgb()` runs chroma-reduction binary search when out-of-gamut linear RGB occurs, preserving perceptual lightness `L` and hue `h` rather than clipping RGB channels.
- **WCAG 2.1 + APCA `Lc`**: `ensureContrast(against, minRatio)` solves lightness `L` for `>= 4.5:1` (text) and `>= 3.0:1` (`:focus-visible` / borders) in both Dark and Light modes, while `apcaContrast(against)` computes signed APCA `Lc` lightness contrast for audit reports.
- **`TargetDensity` & `@layer` CSS**: `ThemeSpec.targetDensity` (`Compact(28)`, `Standard(36)`, `Comfortable(44)`) drives `--blok-target-min` inside `CssSynthesizer`'s `@layer blok.reset, blok.tokens, blok.layout, blok.surfaces, blok.overlays, blok.cortex;` stylesheet.

---

## 5. Post-Commit `EffectRuntime`, `BlokRouter`, and Fractal `mountSubBlok`

- **`EffectRuntime` (`launchLatest`)**: Transitions stay 100% pure and return typed `Effect` values. `EffectRuntime` runs `EffectHandler` coroutines *only* after `Chronicle.transact` returns `Committed`, provides `launchLatest(key)` to cancel superseded async work, and guards re-entrant `dispatch` against cancelled coroutines.
- **`BlokRouter<R>`**: Stores the active typed route in an MVCC `Cell<R>` projected via `RouteCodec<R>` and synchronizes bidirectionally with browser History through `DomAdapter` (`bindBrowserHistory`).
- **`mountSubBlok` (`SubBlokSpec`)**: Composes child stores, child invariants, and child UI blocks inside any `FlowScope<H, ParentIntent>`, preserving compile-time heading level `H` and lifting child `SimulatedGuard`s and interactive nodes into `ParentIntent`.

---

## 6. JVM SSR (`HtmlRenderer`) & Zero-VDOM Hydration (`hydrate()`)

- **`HtmlRenderer.renderDocument(...)`** runs in pure `commonMain` (on JVM Ktor, Node, or tests) to emit complete HTML5 with `<style id="blok-synthesized-css">`, semantic landmarks, `data-blok-node` / `data-blok-key` attributes, safely escaped text/attributes, and an embedded `<script id="blok-snapshot" type="application/json">`.
- **`SurgicalDomMount.hydrate(...)`** preserves existing SSR DOM in place without wiping `innerHTML`, indexes `[data-blok-node]` elements, resolves live regions by ID, and attaches reactive `Chronicle` bindings directly onto the server-rendered nodes (falling back cleanly to `mount(...)` when no `[data-blok-root]` exists, such as on `/wasm`).

---

## 7. Dual-Mode MVCC Sync (`IntentAuthority`)

`WindowAgentBridge` routes intents by `IntentAuthority`:
- **`IntentAuthority.Local`**: Commits locally on the browser `Chronicle` at 0ms.
- **`IntentAuthority.Authoritative`**: Commits optimistically on the client `Chronicle` at 0ms, records a `PendingServerCommit`, and sends `SyncEnvelope.ClientIntent` over `/agent/ws` to Ktor. On canonical commit, Ktor broadcasts `SyncEnvelope.ServerCommit` across all connected browser tabs; on server invariant rejection, Ktor returns `SyncEnvelope.ServerRollback` and the client rolls back to `baseRevision`.

---

## 8. `SemanticAuditor`, `ChaosExplorer`, `AsyncChaosDriver` & `FlightRecorder`

- **`SemanticAuditor`** proves structural a11y, `a11y.island-contract`, `TargetDensity` / measured browser target sizes (`measuredTargets`), and OKLCH + APCA contrast across Dark & Light modes.
- **`ChaosExplorer`** explores `N` forked MVCC timelines across thousands of steps and delta-debug shrinks any violation (`shrinkTrace`).
- **`AsyncChaosDriver`** deterministically reorders, fails, cancels, and fuzzes pending async effects in pure `commonMain` tests.
- **`FlightRecorder` & `RuntimeMode`**: In `RuntimeMode.Production`, mutating `window.__BLOK_AGENT__` RPCs and the `Agent Cortex` header button are disabled, while `FlightRecorder.exportJson(session)` captures committed MVCC revisions for deterministic replay via `FlightRecorder.toScenario(...)`.

---

## 9. Live `AgentCortex` Protocol & Native MCP (HTTP + `stdio`)

Every Blok runtime exposes a unified semantic inspection and control plane:
- **`window.__BLOK_AGENT__`** & **In-Browser `AgentCortexHud`** (with MVCC sync status badge, active route/session indicator, Time-Travel, `"Why?"` causal DAGs, Chaos runner, and **Export Flight Recorder**).
- **Bearer-Authenticated Ktor Control Plane**: `/agent/sessions`, `/agent/snapshot`, `/agent/explain/{nodeId}`, `/agent/dispatch`, `/agent/simulate`, `/agent/time-travel`, `/agent/chaos` (supporting multi-tab `?sessionId=...` routing).
- **Native MCP (`McpServerCore`)**: 8 `blok_*` JSON-RPC 2.0 tools served over both Streamable HTTP (`POST /mcp`) and local `stdio` (`./gradlew :blok-showcase:runMcpStdio`).
