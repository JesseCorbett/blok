# `Blok` — A Browser-First Kotlin Multiplatform Web Framework

> **What if a web framework threw away 30 years of human-typing ergonomics (React hooks, Virtual DOM, JSX, Tailwind class strings, 6-file MVC scatter, and CSS-selector E2E scraping) and was designed from scratch for professional software engineers working with coding agents?**

`Blok` is a browser-first Kotlin Multiplatform (`jvm` + `js` + `wasmJs`) full-stack web framework built without Multiplatform Compose. It treats **Kotlin's type system, MVCC transactional state, formal invariants, Handle-First semantic primitives, perceptual OKLCH + APCA color math, deterministic async effects, zero-VDOM SSR hydration, and a built-in Semantic Browser + MCP Protocol** as a single unified machine.

---

## Architecture Highlights

- **MVCC `Chronicle` + `EffectRuntime`**: Fine-grained reactive `Cell` / `Computed` / `KeyedSignal` / `Signal.map` / `combine(...)` / `val <T> T.asSignal` state (`by cell`, `by serializedCell`, `by computed`), automatic `ConstantSignal` folding (zero reactive subscriptions for static literals), monotonic dependency-indexed `DomainInvariant`s, O(1) `fork()`/`timeTravel()`, eviction-safe baseline snapshots, and post-commit `launchLatest` async effects.
- **Bijective Handle-First UI Architecture (`BlokContract` + `:blok-primitives` + `:blok-components`)**: Declare capabilities once across **13 covariant `<out I : Any>` typed `ContractHandle` types** (`ActionHandle` with optional `allowMultipleBindings` for shared CTAs & auto-derived `SimulatedGuard` via `Chronicle.dryRun`, `FormHandle`, `TextFieldHandle` + `AutocompleteToken`, `BooleanFieldHandle`, `NumberFieldHandle`, `RangeFieldHandle`, `ChoiceHandle`, `MultiChoiceHandle`, `NavigationHandle`, `FileDropHandle` + `SelectedFileMeta`, `OverlayHandle`, `ReadoutHandle`, and reactive `ListHandle`); project across Desktop, Mobile, and Option D Markup with `Bound<H>` receipts, **53 Signal-first, safe-CSS primitives** (including `richButton`, `iconButton`, `interactiveSurface`, `swatchPicker`, `progressTrack`, `hideLabel`/`unstyled`/`readOnly`/`onEnterAction` form ergonomics, reactive `keyed` `LayoutKind.Columns`, phantom-typed `section` / `autoSection`, landmarks, semantic `table`/`list`, `inlineText`, anchor-positioned `popover`), and **47 Signal-first, zero-privilege components** (including `tagChip`, `floatingToast`, `emptyStateView`) built atop the public `dev.blok.components.builder` toolkit (zero `@BlokInternal` usage).
- **8-Dimension OKLCH + APCA `ThemeSpec` Design System & Fluent Reactive `StyleModifier` DSL**: Configure `ColorProfile` (including distinct `Tone.Info`, solid `SurfaceTone.BrandSolid` CTAs, OKLCH hover/active tokens, and named `CustomToneSpec` / `ThemeSpec.customTones` with 2-stop gradients audited by `auditAllTokenContrasts()`), `TypographySpec`/`TypeScale`, `ShapeProfile`, `SpacingSpec`, `SurfaceStyle`, expanded `MotionSpec` (`fastMs`, `normalMs`, `emphasizedMs`, `slowMs`, `easingStandard`, `easingEnter`, `easingExit`, `easingSpring`, `enableViewTransitions`), `InteractionSpec`, and Dimension 8 `BreakpointSpec` (`Breakpoint.Sm/Md/Lg/Xl/Xxl` in `rem`)—or start from 4 built-in presets (`ThemeSpec.precision`, `editorial`, `saasClean`, `touchKiosk`). Attach compositor-safe transitions, preset/custom `keyframes(...)` animations, scroll-driven `scrollReveal`/`scrollMotion`, `viewTransition(...)`, expanded base overrides (custom OKLCH colors/gradients, logical sizing/flex/positioning, rings/blur, typography/line-clamp) plus ergonomic composite `StyleModifier` extensions (`.flexFill()`, `.fillBlock()`, `.viewportPane()`, `.square(...)`, `.centeredContainer(...)`, `.typography(...)`, `.uppercaseLabel(...)`, `.chromelessField()`, `.border(...)`, `.borderBlockEnd(...)`, `.borderInlineEnd(...)`, `.hideAt(...)`), reactive `dynamicModifier: Signal<StyleModifier>?`, interactive `.onHover`/`.onFocusVisible`/`.onActive`/`.onFocusWithin`/`.onGroupHover`/`.onGroupFocusWithin` states, and `.atMedia`/`.atBreakpoint`/`.belowBreakpoint`/`.atContainer` rules directly via `StyleModifier` with zero raw `vw`/`vh` and font-size-aware `ApcaContrastTier` auditing (`|Lc| >= 75/60/45/30`).
- **Hybrid CSS Synthesis, Pure-CSS Progressive Enhancement & `MediaSignals`**: `CssSynthesizer` pre-synthesizes 9 `@layer` tiers (including `@layer blok.motion`, `@layer blok.responsive`, and native top-layer `@starting-style` + `transition-behavior: allow-discrete` + `overlay` + `::details-content` `interpolate-size` rules with zero JS dialog/popover/scroll polyfills), while deterministic 64-bit FNV-1a hashed `ScopedStyleCollector` emits per-modifier `@layer blok.motion` & `@layer blok.responsive` CSS into `<style id="blok-scoped-css">` (and Declarative Shadow DOM embeds / `SurgicalDomMount`). `MediaSignals` (`TopologyScope.media`, `BlokSession.media`, `BlokInstance.updateMediaEnvironment`) uses `Chronicle.keyedSignal` for zero-MVCC-revision reactivity, bound live to `window.matchMedia` in `SurgicalDomMount`.
- **Escape Hatches & Experimental Markup (`:blok-kotlinx-html` & `:blok-markup`)**: Drop into type-safe `kotlinx.html` via `rawHtml { ... }` with reactive `bindText`/`bindAttr`/`bindClass`/`bindAction`/`bindInput` slots and regex-free `TagConsumer` SSR re-rendering, or opt into experimental Option D `<blok-*>` declarative templates (`:blok-markup`) validated against your `BlokContract` by `BlokMarkupCompiler`.
- **Pragmatic, Safari-Safe Web Components & 3P Islands**: Light DOM inside primitives and components for native forms and accessibility, paired with Open Declarative Shadow DOM (`<template shadowrootmode="open">` + `adoptedStyleSheets`) at `<blok-app>` / `<blok-embed>` export boundaries (`HtmlRenderer.renderEmbed`, `defineBlokElement` with selective `ElementInternals`) and contract-verified `SemanticIsland`s (`IslandIsolation.Shadow` / `IslandIsolation.Light`).
- **Zero-VDOM JVM SSR + Multi-Room MVCC Sync + Native MCP**: Pure `commonMain` `HtmlRenderer.renderDocument(..., faviconHref)` (supporting default landmark shells or `BlokDefinition(fullBleedShell = true)` app-owned `<main>`/`<h1>` workspaces) + in-place `SurgicalDomMount.hydrate()`, automatic DOM `dispatchInteractive` -> `dispatchWithSync` (`IntentAuthority.Local` vs. optimistic `Authoritative`) managed by `MvccSyncClientController` (`InitialSync` hydration + `ServerRollback` local/pending intent rebasing) over room-isolated `/agent/ws` (`?room=<id>` / `X-Blok-Room`), post-eviction baseline-preserving `FlightRecorder` trace replay (`FlightRecorder.replay` / `toScenario`), and 8 native JSON-RPC 2.0 MCP tools (`McpServerCore`) over `POST /mcp` and `stdio`.
- **Headless Proofs Without Chrome**: `SemanticAuditor` (landmarks including `a11y.single-main` and `a11y.nav-distinct-labels`, heading rank, WCAG Label-in-Name, target density, font-size-aware OKLCH/APCA contrast, motion & View Transition safety via `motion.flash-frequency`, `motion.infinite-without-pause`, `motion.duplicate-view-transition`, and `motion.invalid-group-reference`, plus strict bijective contract auditing: `contract.unbound`, `contract.duplicate`, `contract.unregistered-interactive` across root, keyed `ItemC`, and mounted `SubBlok` contracts), `ChaosExplorer` (state-fingerprinted multi-timeline fuzzing + trace shrinking, including headless `SelectedFileMeta` file validation), and `AsyncChaosDriver` (deterministic out-of-order effect testing).

---

## What a Feature PR Looks Like: Blok vs. Contemporary Frameworks

Compare a typical feature PR (*"Add guarded production promotion + confirmation modal across Desktop & Mobile"*) reviewed by an engineer:

| PR Dimension | Contemporary JS/TS Frameworks (React / Vue / Svelte) | Blok (`:blok-core` + `:blok-primitives` + `:blok-components`) |
| :--- | :--- | :--- |
| **Human Review Surface** | ~100% of UI files must be audited for hidden hooks, duplicated guards, and CSS leaks | **~15% business rules** (`BlokStore`, `DomainInvariant`, `BlokContract`) + explicit, locally readable leaves |
| **Disabled & Validation Sync** | Duplicated `disabled={...}` booleans across Desktop & Mobile components | Auto-derived `SimulatedGuard` (`Chronicle.dryRun`) emits `aria-disabled`, `aria-description` & modal previews |
| **Multi-Layout Parity** | Convention-only; missing buttons or guards slip past `tsc` / ESLint | **Bijective `SemanticAuditor`** fails CI on `contract.unbound`, `contract.duplicate`, or `contract.unregistered-interactive` |
| **Contrast & Accessibility** | Requires booting Playwright + axe against built client bundles | **Headless JVM proofs** verify heading ranks, landmarks, touch targets, and font-size APCA `\|Lc\|` in ~48ms |
| **Async Race Safety** | Hand-rolled loading flags + mocked timer / E2E tests | Atomic MVCC `transact` + `EffectRuntime` + deterministic `AsyncChaosDriver` interleavings |
| **Backend Domain Sharing** | Validation duplicated between TypeScript client and JVM/Go/Python server | Shared `commonMain` Kotlin store, invariants, and reflection-free `AutoIntentCodec` |

See the interactive side-by-side diffs on the [Home Page](docs/index.html#pr-comparison) and the two complete PR case studies in the [Engineering Essay](docs/blog/index.html#pr-comparison).

---

## Project Modules (8 Gradle Modules)

| Module | Targets | Responsibility |
| :--- | :--- | :--- |
| **`:blok-core`** | `jvm`, `js`, `wasmJs` | MVCC `Chronicle` (`Signal.map`, `combine(...)`, `val <T> T.asSignal`, `ConstantSignal` folding, eviction-safe `baselineSnapshot`), `BlokStore`, auto-derived `SimulatedGuard`, `BlokContract` (13 covariant `<out I : Any>` handle types, `ActionHandle.allowMultipleBindings`, `AutocompleteToken`, `SelectedFileMeta`, reactive `ListHandle`), phantom `HeadingLevel`/`HeadingSectionScope` + `autoSection`, `AutoIntentCodec`, 8-dimension `ThemeSpec` (`BreakpointSpec`, expanded `MotionSpec`, `CustomToneSpec`/`customTones`) + 4 presets + `Oklch`/`ApcaContrastTier`, `TokenAlgebra`, expanded `StyleModifier` (base overrides, ergonomic composite extensions, motion, state & responsive DSLs + reactive `dynamicModifier`), `MediaSignals`, 9-layer `CssSynthesizer` + 64-bit FNV-1a `ScopedStyleCollector`, 7-node Semantic IR (`fullBleedShell`, `ConditionalNode.flat`, `LayoutKind.Columns`, reactive `KeyedListNode.layoutSignal`, `readOnly`/`onEnter`/`ignoreNestedInteractiveClicks`/`activateOnEnterOrSpace`, opt-in `viewTransition`), `EffectRuntime` + `AsyncChaosDriver`, `BlokRouter`, `mountSubBlok`, strict bijective `SemanticAuditor` (incl. `a11y.nav-distinct-labels` and `motion.*` rules), and `ChaosExplorer`. |
| **`:blok-primitives`** | `jvm`, `js`, `wasmJs` | 53 Signal-first, Handle-First, layout-safe, contrast-aware primitives with generic `<R>` container return values, reactive `SurfaceTone`/`customTone`/`ButtonVariant`/`LinkVariant`, and reactive `dynamicModifier`: layout/sticky (`surface`, `interactiveSurface`, `row`, `column`, `grid`, `subgrid`, unbounded/capped `scrollBox`, `containerBox`, `divider`, `spacer`, `stickyBox`), structural/landmarks/tables (`section`, `autoSection`, `landmarkNav`, `aside`, `article`, `mainShell`, `list`, `descriptionList`, `table`, `visuallyHidden`, `liveRegion`, `showWhen` with `flat` & opt-in `viewTransition`), content/media (`heading`, `text`, `inlineText`, `codeBlock`, `aspectBox`, `img`, `picture`, `video`, `meter`, `progressTrack`, `svg`), and 21 controls/overlays (`button`, `richButton`, `iconButton`, `form`, `textInput` + `InputKind` + `hideLabel`/`unstyled`/`readOnly`/`onEnterAction`, `textArea` + `uncappedHeight`, `numberInput`, `rangeInput`, `checkbox` + `strikethroughWhenChecked`, `switchToggle`, `checkboxGroup`, `choiceGroup`, `swatchPicker`, `selectField`, `link`, `fileDropZone`, native `@starting-style` `dialog` w/ `maxInlineSize` & `popover`, `::details-content` `disclosure`, and reactive `keyed` supporting `Signal<LayoutKind>` / `LayoutKind.Columns` & `suppressEmptyText`). |
| **`:blok-components`** | `jvm`, `js`, `wasmJs` | 47 Signal-first zero-privilege composite widgets built solely atop public `:blok-primitives`, `BlokContract`, and `dev.blok.components.builder` (`ComponentTones` / `SemanticTone`, `ComponentActions` / `ActionSpec`, `ComponentChrome` `cardFrame`/`cardHeader`/`actionFooterRow`/`guardAlertBanners`/`skeletonBlock`/`proportionTrackSvg`) with zero `@BlokInternal` access: shells/nav (`appShell`, responsive `topNavBar`, `sideNav`, `tabs`, `breadcrumbs`, `bottomActionBar`), forms/overlays (`formCard`, `formSection`, `confirmDialog`, `fieldRow`, `settingToggleCard`, `menuPopover`, `commandPalette`, directional `drawerSheet`, `floatingToast`), data/collections (`statusBadge`, `tagChip`, `metricCard`, `progressBar`, `statStrip`, semantic `dataTable`, `paginationBar`, `emptyState`, `emptyStateView`, `filterChipBar`, `keyValueGrid`, `descriptionCard`, `stepper`, `wizardHeader`, `timelineFeed`, `activityLog`), workflow/feedback (`entityCard`, `workstreamCard`, `commandBar`, `splitPane`, `alertBanner`, animated `toastStack`, `notificationRegion`, reduced-motion-safe `loadingState` & `skeletonCard`, `accordionGroup`), and pure-SVG analytics & marketing (`sparkline`, `barList`, `donutMeter`, `heroSection`, `featureGrid`, `pricingTierCard`). |
| **`:blok-kotlinx-html`** | `jvm`, `js`, `wasmJs` | Typed `kotlinx.html` escape hatch (`rawHtml`) with reactive `Chronicle` slot bindings (`bindText`, `bindAttr`, `bindAction`, `bindInput`, `bindReadout`, `bindChoice`). |
| **`:blok-markup`** | `jvm`, `js`, `wasmJs` | *(Experimental)* Option D allowlisted `<blok-*>` declarative template compiler (`BlokMarkupCompiler`, `blokMarkup`) validated against `BlokContract` and `SemanticAuditor`. |
| **`:blok-runtime`** | `jvm`, `js`, `wasmJs` | `BlokSession` (`IntentDispatcher` / `dispatchInteractive`, `pressEnterNode`, `media` / `updateMediaEnvironment`), `DomAdapter`, regex-free `HtmlRenderer` (`renderDocument` w/ `faviconHref`, `fullBleedShell`, `<style id="blok-scoped-css">` / `renderEmbed` with Declarative Shadow DOM scoped styles), `SurgicalDomMount` (`mount` & in-place `hydrate`, dynamic `ScopedStyleRegistry`, live `window.matchMedia`, `document.startViewTransition`, `Element.moveBefore()`, `aria-disabled` live-region announcements, `IslandRegistry`), `BlokWebComponent` (`defineBlokElement`), `MvccSyncProtocol` & `MvccSyncClientController`, baseline-aware `FlightRecorder`, `McpServerCore`, `AgentCortexHud`, and `WindowAgentBridge`. |
| **`:blok-showcase`** | `jvm`, `js`, `wasmJs` | **Aegis Mission Control** — full-stack multi-projection reference app hosted on Ktor CIO (multi-room `?room=<id>` / `X-Blok-Room` JVM SSR, JS + `/wasm` bundles, `/agent/ws` MVCC sync, Bearer-authed `/agent/*`, `POST /mcp`, and `McpStdioMain`). |
| **`:blok-docs-applets`** | `js` | Browser-compiled interactive documentation applets (`hero-quota`, `oklch-lab`, `projection-swapper`, `markup-playground`, `async-effects`, `ui-gallery`) bundled into `blok-docs-applets.js`. |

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
- **[`docs/docs/gallery.html`](docs/docs/gallery.html)** — Dogfooded **Live UI Gallery** showcasing all 48 `:blok-primitives` & 44 zero-privilege `:blok-components` with live `ThemeSpec` preset & density switching
- **[`docs/blog/index.html`](docs/blog/index.html)** — Engineering manifesto & architectural rationale
- **[`docs/docs/examples.html`](docs/docs/examples.html)** — Interactive 5-applet showcase (`hero-quota`, `oklch-lab`, `projection-swapper`, `markup-playground`, `async-effects`)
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
- **[Core Concepts](docs/docs/concepts.html)** — `Chronicle`, `BlokStore`, `DomainInvariant`, `AutoIntentCodec`, 8-dimension `ThemeSpec` (OKLCH/APCA, `BreakpointSpec`, `MotionSpec`), `MediaSignals`, and Hybrid CSS Synthesis
- **[Layout, Media & Control Primitives (`:blok-primitives`)](docs/docs/primitives.html)** — All 53 safe-CSS primitives, `TokenAlgebra`, expanded reactive `StyleModifier` (`dynamicModifier`, motion, interactive states, responsive `@media`/`@container`), `richButton`/`iconButton`/`interactiveSurface`/`swatchPicker`/`progressTrack`, form ergonomics, reactive `keyed` (`LayoutKind.Columns`), and opt-in `viewTransition`
- **[Zero-Privilege Components (`:blok-components`)](docs/docs/components.html)** — All 47 zero-privilege components: shells & responsive navigation, forms & directional overlays (including `floatingToast`), semantic `dataTable` & collections (including `tagChip` & `emptyStateView`), animated feedback, pure-SVG analytics, and marketing blocks
- **[Live UI Gallery](docs/docs/gallery.html)** — Interactive dogfooded showcase of every primitive and component (including Motion, States & Responsive) with live `ThemeSpec` presets, Dark/Light OKLCH mode, `TargetDensity`, and `SimulatedGuard` testing
- **[Contracts & Multi-Layout Projections](docs/docs/contracts-and-projections.html)** — All 13 `ContractHandle` types, `Bound<H>`, `Signal.map`/`combine`, Desktop/Mobile/Markup live swapping, and `auditAllProjections`
- **[`:blok-kotlinx-html` & Experimental `:blok-markup`](docs/docs/kotlinx-html-and-markup.html)** — Slot-bound HTML escape hatches and Option D declarative `<blok-*>` templates
- **[Router, Effects & Sub-Bloks](docs/docs/router-and-effects.html)** — `BlokRouter`, `EffectRuntime` (`launchLatest`), and `mountSubBlok`
- **[Web Components & Semantic Islands](docs/docs/web-components-and-islands.html)** — Light DOM inside, Open Declarative Shadow DOM boundaries, `ElementInternals`, and `SemanticIsland`s
- **[SSR, Full-Stack MVCC & Native MCP](docs/docs/ssr-mvcc-and-mcp.html)** — `HtmlRenderer`, `SurgicalDomMount.hydrate()`, `MvccSyncProtocol`, and `McpServerCore`
- **[Auditor, Chaos Explorer & Flight Recorder](docs/docs/testing-and-chaos.html)** — `SemanticAuditor` (including `motion.*` rules), `ChaosExplorer`, `AsyncChaosDriver`, `FlightRecorder`, and `AgentCortexHud`
- **[Interactive Examples Gallery](docs/docs/examples.html)** & **[Dokka API Reference](docs/api/index.html)**
- **[Architecture Deep Dive](ARCHITECTURE.md)** — Mermaid diagrams and internals summary
