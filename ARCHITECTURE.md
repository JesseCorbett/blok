# `Blok` Architecture Deep Dive

## 1. System Overview: One Co-Located Specification, Full-Stack Parity (`jvm` + `js` + `wasmJs`)

In `Blok`, a feature is authored once as a strongly typed `BlokDefinition<Store, Intent, Effect>` in `commonMain`. The exact same `BlokStore` cells, dependency-indexed invariants, pure transitions, `EffectHandler`s, `BlokRouter`, `SubBlokSpec`s, OKLCH/APCA palette, and `BlokContract` + multi-projection topologies (`:blok-primitives`, `:blok-components`, `:blok-kotlinx-html`, and optional `:blok-markup`) run seamlessly across:
1. **JVM Server Twin & SSR (`jvmMain`)**: Renders initial HTML5 + synthesized CSS via `HtmlRenderer`, hosts `/wasm` bundles, validates `Authoritative` MVCC commits over `/agent/ws`, serves Bearer-authenticated `/agent/*` and `POST /mcp`, and runs `McpStdioMain`.
2. **Live Browsers (`jsMain` & `wasmJsMain`)**: Hydrates SSR DOM in-place (or cold-mounts on static shells like `/wasm`) via `SurgicalDomMount` (`DomAdapter`), `IslandRegistry`, `AgentCortexHud`, and `WindowAgentBridge` dual-mode MVCC sync.
3. **Sub-Millisecond Headless Verifier (`jvmTest`, `jsNodeTest`, `wasmJsNodeTest`)**: Executes `ScenarioRunner`, `AutoIntentCatalogBuilder`, `SemanticAuditor`, `ChaosExplorer`, `AsyncChaosDriver`, and `FlightRecorder` replays.

```mermaid
flowchart LR
    Spec["BlokDefinition (commonMain)\nBlokStore • AutoIntentCodec • Invariants • OKLCH • Topology • BlokRouter • SubBlokSpec"]
    Chronicle["Chronicle MVCC Graph\nCell<T> • Computed<T> • KeyedSignal<T> • MediaSignals • DryRunOverlay • TimeTravel"]
    Effects["EffectRuntime (commonMain)\nPost-Commit Coroutines • launchLatest(key)"]
    SSR["HtmlRenderer (commonMain / JVM)\nHTML5 + @layer & Scoped CSS + data-blok-node + #blok-snapshot"]
    Browser["Browser Runtime (jsMain / wasmJsMain)\nSurgicalDomMount.hydrate() • matchMedia • moveBefore() • ViewTransitions • SemanticIsland"]
    Bridge["WindowAgentBridge + AgentCortexHud\nDual-Mode IntentAuthority (Local / Authoritative) • FlightRecorder • RuntimeMode"]
    Ktor["Ktor Server (jvmMain)\nSSR Routes • /wasm • /agent/ws (SyncEnvelope) • Bearer /agent/* • POST /mcp"]
    MCP["McpServerCore (commonMain)\nHTTP POST /mcp & McpStdioMain (8 blok_* tools)"]
    Verify["Headless Verifier (JVM / Node / Wasm)\nAutoIntentCatalogBuilder • SemanticAuditor • ChaosExplorer • AsyncChaosDriver"]

    Spec --> Chronicle
    Chronicle --> Effects
    Effects -->|Post-commit dispatch| Chronicle
    Spec --> SSR
    SSR -->|Initial HTML5 + Snapshot| Browser
    Chronicle --> Browser
    Browser <--> Bridge
    Bridge <-->|WS /agent/ws: SyncEnvelope & RPCs| Ktor
    Ktor --> MCP
    Spec --> Verify
    Effects --> Verify
```

---

## 2. `Chronicle` MVCC, `BlokStore`, & `SimulatedGuard`

Every mutation happens exclusively via `Chronicle.transact(intentName, payloadJson, coalescePolicy) { ... }`:
- **`BlokStore` Delegates, `Signal.map`, `combine(...)`, & `T.asSignal`**: Subclasses declare `by cell(...)`, `by serializedCell(...)`, and `by computed { ... }`, automatically deriving `"<namespace>.<propertyName>"` IDs and readable labels. `val <T> T.asSignal` lifts static literals into `ConstantSignal`, while `Signal.map(...)` and `combine(...)` fold constant inputs eagerly so zero-dependency bindings skip reactive subscriptions and route straight to SSR/DOM static attributes and inline styles without `@BlokInternal`.
- **Monotonic Dependency-Indexed Invariants**: Each `DomainInvariant` unions every cell it inspects into `trackedCells` monotonically across evaluations (preventing short-circuiting boolean branches from losing dependency edges); commits skip invariants disjoint from the overlay's mutated cells while preserving atomic rollback with zero DOM patches on any failure.
- **Transaction Coalescing, Bounded Retention & Eviction Baselines**: `CoalescePolicy(key, windowMs)` collapses rapid draft/search commits into a single `RevisionEntry`, while `ChronicleConfig(maxHistoryEntries, checkpointInterval)` bounds memory and preserves an exact pre-eviction `baselineSnapshot` (`exportBaselineSerializedSnapshot()` / `baselineRevision`) so `FlightRecorder` can hydrate mid-session replays even after early history is evicted.

`SimulatedGuard` is wired directly into `BlokContract` (`ActionHandle.guard`, auto-populated via `Chronicle.dryRun` when `autoGuard = true` and propagated into `ListHandle` item contracts and `mountSubBlok` child contracts), turning the invariant engine into live UI state without duplicating a single `disabled = ...` condition:

```mermaid
sequenceDiagram
    participant UI as PrimitiveElementNode (DOM Button)
    participant Guard as Computed<SimulationVerdict>
    participant Overlay as DryRunOverlay (Chronicle.dryRun)
    participant Inv as DomainInvariants

    UI->>Guard: Subscribe surgical binding
    Guard->>Overlay: dryRun(produceIntent(), parentReadScope = Guard)
    Overlay->>Overlay: Read unmodified Cells via Guard's ReadScope (records exact deps!)
    Overlay->>Overlay: Write tentative mutations into throwaway HashMap
    Overlay->>Inv: Evaluate intersecting DomainInvariants against overlay
    Inv-->>Overlay: Pass or List<InvariantViolation>
    Overlay-->>Guard: SimulationVerdict.Allowed(deltas) | Blocked(violations)
    Guard-->>UI: Patch aria-disabled + aria-description / data-blok-impact + .blok-guard-hint + polite live announcement
```

---

## 3. Minimal 7-Node Semantic IR, `BlokContract`, Primitives, `SemanticIsland`, & `mountSubBlok`

- **Minimal `:blok-core` Semantic IR & `@BlokInternal` Boundary**: `:blok-core` defines just 7 sealed `SemanticNode` types (`DocumentRootNode`, `PrimitiveElementNode`, `SvgNode`, `RawHtmlNode`, `ConditionalNode`, `KeyedListNode`, `SemanticIslandNode`) plus `TopologyScope` (`surfaceContext`, `guardFor`, `whenTrue`, `keyedList`, `island`). Low-level IR constructors, `CssSynthesizer`, token CSS serialization helpers, internal `Chronicle`/`TopologyScope` builders, and browser `DomAdapter` plumbing are gated behind `@BlokInternal` (`dev.blok.BlokInternal`) so application code stays on the stable public handle-first surface. All higher-level UI APIs live in `:blok-primitives`, `:blok-components`, `:blok-kotlinx-html`, and experimental `:blok-markup`.
- **Bijective Handle-First `BlokContract` (13 Covariant Handle Types) & Multi-Projection Swapping**: `BlokContract` declares 13 typed handles with covariant `<out I : Any>` intent types (`ActionHandle` with optional `allowMultipleBindings: Boolean = false` for explicit shared CTAs and auto-derived `guard`, `FormHandle`, `TextFieldHandle` with `error`/`hint`/`requiredField`/`AutocompleteToken`, `BooleanFieldHandle`, `NumberFieldHandle`, `RangeFieldHandle`, `ChoiceHandle`, `MultiChoiceHandle`, `NavigationHandle`, `FileDropHandle` with `commonMain` `SelectedFileMeta`, `OverlayHandle`, `ReadoutHandle`, and reactive `ListHandle` whose `itemContract(key: String, item: Signal<T>) -> ItemC` propagates in-place `KeyedSignal<T>` mutations without remounting) returning zero-cost `Bound<H>` receipts. Multiple projections (`Desktop`, `Mobile`, `Markup`) share a single `Chronicle` and swap live via `switchProjection(...)` with zero state loss.
- **53 Signal-First, Safe-CSS `:blok-primitives` & 47 Zero-Privilege `:blok-components`**: Open token interfaces (`TokenAlgebra`) omit CSS footguns (`vw`/`vh`, `float`, numeric `z-index`, `overflow: hidden`, raw hex colors). Leaf/presentation parameters accept `Signal<T>` exclusively (never duplicate static-value overloads, preventing stale snapshots; use `.asSignal` for constants), container primitives return generic `<R>`, and `surface(tone, customTone)` / `button(variant)` / `link(variant)` + `dynamicModifier: Signal<StyleModifier>?` update reactively in-place (with `SurfaceTone.cssTokens()` emitting `--blok-surface-fg-secondary` and `CustomToneSpec` emitting `--blok-ct-*` vars & 2-stop gradients). `:blok-primitives` adds `richButton`, `iconButton`, `interactiveSurface` (`ignoreNestedInteractiveClicks` + `activateOnEnterOrSpace`), `swatchPicker` (`SwatchOption`), `progressTrack`, form ergonomics (`hideLabel`, `unstyled`, `readOnly`, `maxLength`, `onEnterAction`, `uncappedHeight`, `strikethroughWhenChecked`), unbounded `scrollBox(maxBlockSize = null)`, `dialog(maxInlineSize)`, `showWhen(flat = true)`, reactive `keyed` (`layout: Signal<LayoutKind>`, `LayoutKind.Columns(N)`, `suppressEmptyText`), compile-time phantom `HeadingLevel` / `HeadingSectionScope` (`section` & `autoSection`), landmarks (`landmarkNav`, `aside`, `article`, `mainShell`), semantic `list`/`descriptionList`/`table`/`tbodyKeyed`, `inlineText` (`RichTextBuilder`), `picture`/`aspectBox`/`meter`/`stickyBox`, typed `InputKind`, CSS Anchor-Positioned `popover` (`anchorId`), `fileDropZone`, and opt-in `viewTransition: Boolean = false`. All 47 `:blok-components` (`appShell`, responsive `topNavBar`, `sideNav`, `tabs`, `breadcrumbs`, `formCard`, `confirmDialog`, semantic `dataTable`, `commandPalette`, directional `drawerSheet`, `floatingToast`, `tagChip`, `emptyStateView`, `MotionPreset.SlideUp` `toastStack`, reduced-motion-safe `loadingState`/`skeletonCard`, pure-SVG `sparkline`/`barList`/`donutMeter`, marketing blocks, etc.) share the public `dev.blok.components.builder` toolkit (`ComponentTones`, `ComponentActions`, `ComponentChrome`) atop public `:blok-primitives` APIs and `StyleModifier` with **zero** `@OptIn(BlokInternal::class)` usage (dogfooded interactively in [`docs/docs/gallery.html`](docs/docs/gallery.html)).
- **Pragmatic Web Components & Contract-Verified `SemanticIsland`s**: Primitives/components render clean Light DOM, while exported embeds (`HtmlRenderer.renderEmbed`, `defineBlokElement` with `ElementInternals`) and 3P `SemanticIslandNode`s (`IslandIsolation.Shadow` default vs `Light` opt-out) use Open Declarative Shadow DOM + `adoptedStyleSheets`.
- **Fractal Composition (`SubBlokSpec` + `mountSubBlok`)**: Embeds child stores, child `BlokContract`s (`MountedContractScope`), and invariants while propagating `SurfaceContext` and `boundHandlesSnapshot()` and lifting child `SimulatedGuard`s and intents into the parent intent type.

---

## 4. 8-Dimension `ThemeSpec`, `StyleModifier`, Hybrid CSS Synthesis, & `MediaSignals`

`ThemeSpec.synthesize(...)` (plus 4 built-in presets: `ThemeSpec.precision`, `ThemeSpec.editorial`, `ThemeSpec.saasClean`, `ThemeSpec.touchKiosk`) synthesizes complete, `@Serializable` Dark and Light design systems across **8 dimensions** in perceptual **OKLCH (`Oklch(l, c, h, alpha)`)**:
- **8 Design-System Dimensions**:
  1. `ColorProfile` (including distinct `Tone.Info`, solid `SurfaceTone.BrandSolid` CTAs, `inkMuted`, and OKLCH hover/active state tokens)
  2. `TypographySpec` / `TypeScale` (with `0.875rem` floor and fluid `rem + cqi` scaling)
  3. `ShapeProfile` (`Sharp`, `Crisp`, `Rounded`, `Soft`, `PillControls`)
  4. `SpacingSpec`
  5. `SurfaceStyle` (`FlatBordered`, `SubtleShadow`, `LayeredElevated`, `HighContrastBordered` with `>= 3:1` borders)
  6. Expanded `MotionSpec` (`fastMs`, `normalMs`, `emphasizedMs`, `slowMs = 420`, `easingStandard`, `easingEnter`, `easingExit`, `easingSpring`, `enableViewTransitions`)
  7. `InteractionSpec`
  8. **Dimension 8 — `BreakpointSpec`** (monotonic thresholds in `rem` for `Breakpoint.Sm` (`40rem`), `Md` (`48rem`), `Lg` (`64rem`), `Xl` (`80rem`), `Xxl` (`96rem`))
- **CSS Color 4 Gamut Mapping & Dual WCAG + APCA Solvers**: `Oklch.toSrgb()` binary-searches chroma `c` toward `0` when linear RGB exceeds `[0.0, 1.0]`; `ensureContrast(against, minRatio)` and `ensureApcaContrast(against, minAbsLc)` guarantee both WCAG 2.1 contrast and font-size-aware W3 APCA `|Lc|` (`ApcaContrastTier`: `BodyText >= 75`, `UiControlOrHeading >= 60`, `LargeHeading >= 45`, `NonText >= 30`), including hover and active states.
- **Named OKLCH Custom Tones (`CustomToneSpec` / `ThemeSpec.customTones`)**: Applications can register named custom OKLCH surfaces (`bg`, `fg`, `border`, `accent`, optional `bgGradientEnd` & `gradientAngleDeg`) directly on `ThemeSpec.synthesize(..., customTones = ...)`. `ThemeSpec.auditAllTokenContrasts()` verifies `fg/bg` (and `fg/bgGradientEnd` when set) against WCAG `>= 4.5:1` and APCA `|Lc| >= 60`, `theme.contextForCustomTone(name)` provides exact headless `SurfaceContext` auditing, and `CssSynthesizer` emits `--blok-ct-<name>-*` tokens plus `[data-blok-custom-tone="<name>"]` rules.
- **Fluent & Reactive `StyleModifier` DSL (Base Overrides, Motion, Interactive States & Responsive Rules)**:
  - *Base Layout/Visual Overrides, Composite Extensions & Reactive `dynamicModifier`*: Fluent base methods (`.base { ... }`, `.customTone`, `.customBg`/`.customFg`/`.customBorderColor`/`.customAccent`, `.linearGradient`, `.inlineSize`/`.minInlineSize`/`.maxInlineSize`/`.blockSize`/`.minBlockSize`/`.maxBlockSize`, `.flex`/`.flexGrow`/`.flexShrink`/`.flexWrap`/`.alignSelf`, `.marginInlineStart`/`.marginInline`, `.overflowClip`/`.overflowBlockAuto`, `.position`/`.inset*`/`.zIndex`/`.display`/`.order`, `.borderStyle`/`.borderWidth`/`.borderInlineStart*`/`.borderInlineEndWidth`/`.borderBlockEndWidth`, `.ringWidth`/`.ringColor`, `.backdropBlur`, `.fontSize`/`.fontWeight`/`.letterSpacing`/`.textTransform`/`.textDecoration`/`.lineClamp`) and public composite extensions in `dev.blok.style` (`.flexFill()`, `.fillBlock()`, `.viewportPane()`, `.square(size)`, `.centeredContainer(maxInlineSize)`, `.typography(size, weight, letterSpacing, transform)`, `.uppercaseLabel(...)`, `.chromelessField()`, `.border(...)`, `.borderBlockEnd(...)`, `.borderInlineEnd(...)`, `.hideAt(breakpoint)`) compile via `ScopedStyleCollector` (rejecting raw `vw`/`vh` & injection chars), and `dynamicModifier: Signal<StyleModifier>?` dynamically injects and swaps scoped `data-blok-s` rules in place in both SSR and `SurgicalDomMount`.
  - *Motion & View Transitions*: `.transition(...)` (`TransitionSpec`, safe `TransitionProperty`, `DurationToken`, `EasingToken`, `ReducedMotionPolicy`), `.animate(...)` (`MotionPreset` or custom validated `keyframes(...)` -> `KeyframeSpec` with `MotionOffset`, `ClipShape`, `isStatusOrLoading`), `.scrollMotion(...)` / `.scrollReveal(...)` (`ScrollMotionPreset`, `ScrollTimelineSpec.View`/`Scroll`, `ScrollRangeSpec`), and `.viewTransition(name)` (`view-transition-name` + `data-blok-vt`).
  - *Interactive States & Ancestor Groups*: `.group(name)` (`data-blok-group`), `.onHover`, `.onFocusVisible`, `.onActive`, `.onFocusWithin`, `.onGroupHover`, and `.onGroupFocusWithin`, mutating token-governed `StyleOverrideBuilder` properties (`padding`, `gap`, `elevation`, `colSpan`, `density`, `visible`, `flexDirection`/`flexAlign`/`flexJustify`/`flexWrap`, `gridColumns`, `order`, `maxInlineRem`, `textAlign`, `opacity`, `translateInline`/`translateBlock`, `scale`, `rotateDeg`, `shadow`, `radius`, `surfaceTone`, plus all base sizing/color/border/typography overrides).
  - *Responsive Rules*: `.atMedia(MediaQuery)`, `.atBreakpoint(Breakpoint)` (inclusive `>= threshold`), `.belowBreakpoint(Breakpoint)` (exclusive `< threshold`, compiling `(max-width: <threshold - 0.001>rem)` with zero overlap), and `.atContainer(ContainerQuery, containerName)`.
- **Hybrid CSS Synthesis & Pure-CSS Progressive Enhancement Policy**:
  - `CssSynthesizer` compiles all 8 dimensions and `TargetDensity` (`Compact(28)`, `Standard(36)`, `Comfortable(44)`) into 9 explicit layers: `@layer blok.reset, blok.tokens, blok.layout, blok.primitives, blok.surfaces, blok.overlays, blok.motion, blok.responsive, blok.cortex;`.
  - Pre-synthesizes `@layer blok.motion` presets (`[data-blok-motion="<kebab>"]` + `blok-*` and `blok-scroll-*` keyframes), `@layer blok.overlays` native top-layer `<dialog>` / `[popover]` / `drawer-*` transitions using `@starting-style` + separate `transition-behavior: allow-discrete` + `overlay`, and `@layer blok.primitives` `<details class="blok-prim-disclosure">` transitions using `@supports (interpolate-size: allow-keywords)` + `::details-content`.
  - `@BlokInternal` `ScopedStyleCollector` hashes every `StyleModifier` with `hasScopedRules == true` via deterministic platform-independent 64-bit FNV-1a over canonical JSON (`data-blok-s="b_<hash>"`) and emits deduplicated `@keyframes`, `@layer blok.motion`, and `@layer blok.responsive` rules into `<style id="blok-scoped-css">` (or Open Declarative Shadow DOM embeds / `ScopedStyleRegistry` in `SurgicalDomMount`).
  - **Pure-CSS Progressive Enhancement Browser Policy**: Top-layer overlays, `<details>` disclosure expansion, and scroll-driven animations (`@supports (animation-timeline: view())`) rely solely on native CSS with `prefers-reduced-motion` safeguards—zero JS dialog/popover exit polyfills or scroll-animation JS polyfills.
- **`MediaSignals` (Zero-MVCC Reactive Media State)**: Exposed via `TopologyScope.media`, `BlokInstance.media`, and `BlokSession.media`, backed by `Chronicle.keyedSignal` (`__blok.media.env`, `__blok.media.match.<css>`) so viewport resizes and media-preference updates trigger surgical DOM patches with **zero MVCC `RevisionEntry` pollution**. Exposes `environment`, `breakpoint`, `prefersReducedMotion`, `prefersColorScheme`, `prefersContrastMore`, `pointer`, `canHover`, `orientation`, and `matches(MediaQuery)`; simulates deterministically headlessly via `BlokInstance.updateMediaEnvironment(...)` / `BlokSession.updateMediaEnvironment(...)`, and binds live to `window.matchMedia` and viewport `resize` listeners in `SurgicalDomMount`.

---

## 5. Post-Commit `EffectRuntime`, `BlokRouter`, & `AsyncChaosDriver`

- **`EffectRuntime`**: Executes `EffectHandler` coroutines *only* after `Chronicle.transact` commits. `EffectContext.launchLatest(key)` cancels superseded coroutines under the same key, and `EffectContext.dispatch(intent)` enforces `ensureActive()` so cancelled work never commits stale intents.
- **`BlokRouter<R>`**: Stores the active route inside an MVCC `Cell<R>` projected via `RouteCodec<R>` and syncs bidirectionally with browser History through `DomAdapter.bindBrowserHistory(...)`.
- **`AsyncChaosDriver`**: Deterministic pure-`commonMain` harness capturing pending effects and `launchLatest` tasks so unit tests and seeded `fuzz(...)` can complete, fail, or cancel async work out of order while asserting all `DomainInvariant`s after every step.

---

## 6. JVM SSR `HtmlRenderer`, Zero-VDOM `hydrate()`, & Dual-Mode MVCC Sync

- **`HtmlRenderer.renderDocument(..., faviconHref)` & `renderEmbed(...)`**: Renders complete HTML5 on the JVM (or any KMP target) with `<style id="blok-synthesized-css">`, deduplicated `<style id="blok-scoped-css">` collected by `ScopedStyleCollector.collectForTree(...)` (walking both active and inactive `ConditionalNode` branches, `dynamicModifier` signals, and `KeyedListNode` items), optional `<link rel="icon" href="...">` via `faviconHref`, either the default `.blok-shell`/`.blok-main` wrapper or a full-bleed `<div class="blok-root" data-blok-full-bleed="true">` when `BlokDefinition(fullBleedShell = true)` lets the app own `<main>`/`<h1>`, semantic landmarks, `data-blok-node` / `data-blok-key` / `data-blok-s` / `data-blok-motion` / `data-blok-group` / `data-blok-vt` / `data-blok-custom-tone` attributes, `aria-disabled` / `aria-description` / `data-blok-impact` / `.blok-guard-hint` on guarded buttons, regex-free `RawHtmlNode.renderHtml` `TagConsumer` re-rendering (including `ClassToggleBinding`), HTML-escaped content, and `<script id="blok-snapshot" type="application/json">`. `renderEmbed(...)` inlines Shadow-Root-scoped base + scoped CSS inside Open Declarative Shadow DOM (`<template shadowrootmode="open">`).
- **`SurgicalDomMount.hydrate(...)`**: Preserves existing `[data-blok-root]` SSR DOM in place, synchronizes scoped `@layer blok.motion` & `@layer blok.responsive` rules dynamically via `ScopedStyleRegistry` (`<style id="blok-scoped-css">` in Light DOM or `<style data-blok-scoped="true">` inside Shadow Roots), wires live `window.matchMedia` and viewport resize listeners to `MediaSignals`, executes opt-in `viewTransition = true` mutations via `DomAdapter.runWithViewTransition(...)` (`document.startViewTransition`), attaches fine-grained `Chronicle` bindings and event listeners directly to server-rendered nodes, routes all DOM and island interactions through `session.dispatchInteractive(...)` (automatically invoking the installed sync pipeline), announces blocked `aria-disabled` button clicks to `blok-live-polite`, and falls back to `mount(...)` when no SSR DOM is present (such as static `/wasm`).
- **Dual-Mode Multi-Room MVCC Sync (`IntentAuthority` + `MvccSyncClientController`)**: `WindowAgentBridge.install()` attaches `dispatchWithSync` as `BlokSession`'s `IntentDispatcher`. `IntentAuthority.Local` commits at 0ms on the client; `IntentAuthority.Authoritative` applies optimistically at 0ms and sends `SyncEnvelope.ClientIntent` over room-scoped `/agent/ws?room=<id>`. `MvccSyncClientController` (pure `commonMain`) hydrates canonical cell snapshots on `SyncEnvelope.InitialSync`, reconciles peer `ServerCommit`s, and on `ServerRollback` restores `canonicalCellsJson` (or `timeTravel` fallback) while **rebasing** unaffected local and remaining pending optimistic intents in order. On the Ktor server, mutex-guarded `RoomState` instances keyed by `?room=<id>` / `X-Blok-Room` isolate SSR, `/agent/*`, `/mcp`, and `/agent/ws` broadcasts per tenant/room.

---

## 7. Autonomous Verification, `FlightRecorder`, & Native MCP

- **`AutoIntentCodec` & `AutoIntentCatalogBuilder`**: Uses `kotlinx.serialization` `SerialDescriptor` introspection for zero-boilerplate codecs and throws `IncompleteIntentCoverageException` if any sealed `Intent` variant lacks coverage.
- **`SemanticAuditor` & `ChaosExplorer`**: Audits structural, a11y, font-size-aware APCA contrast (`ApcaContrastTier`), target size, motion/View Transition safety, and strict bijective contract rules (`a11y.single-main`, `a11y.nav-distinct-labels`, `a11y.heading-sequence`, `a11y.island-contract`, `a11y.accessible-names`, `a11y.disambiguated-actions`, `primitive.a11y-label`, `primitive.img-alt`, `primitive.contrast`, `motion.flash-frequency`, `motion.infinite-without-pause`, `motion.duplicate-view-transition`, `motion.invalid-group-reference`, `contract.unbound`, `contract.duplicate`, `contract.unregistered-interactive`, `visual.oklch-contrast`, `visual.target-size` with optional live `measuredTargets`) across root, keyed `ItemC`, and mounted `SubBlok` contracts across all projections (`auditAllProjections`) and forked `ChaosExplorer` timelines (including headless `SelectedFileMeta` file-upload invariants), shrinking counterexamples via `shrinkTrace`.
- **`RuntimeMode` & Baseline-Aware `FlightRecorder`**: `RuntimeMode.Production` hides the `Agent Cortex` header button and disables mutating `window.__BLOK_AGENT__` RPCs, while `FlightRecorder.exportJson(...)` captures `baselineCellsJson` whenever `Chronicle` history eviction has occurred (`initialRevision > 0`) so `FlightRecorder.replay(...)` and `FlightRecorder.toScenario(...)` hydrate the exact pre-trace state before replaying every intent deterministically in `ScenarioRunner`.
- **Native MCP (`McpServerCore`)**: Exposes `blok_snapshot`, `blok_explain_node`, `blok_simulate_intents`, `blok_dispatch`, `blok_time_travel`, `blok_run_chaos`, `blok_list_sessions`, and `blok_export_flight_recorder` over Bearer-authenticated `POST /mcp` and local `stdio` (`McpStdioMain`).
