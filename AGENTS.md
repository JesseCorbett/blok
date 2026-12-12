# AGENTS.md — Blok

This file is the working manual for Antigravity and any coding agent operating in `/Users/jessecorbett/Projects/blok`. Read it before making architectural decisions, adding APIs, or closing a task.

---

## 1. Vision & Design Philosophy

**Blok is a Kotlin Multiplatform web UI framework for the agent-assisted engineer.**

Most web frameworks optimize for human typing speed (terse JSX, implicit context, magic CSS cascades, hook conventions). Blok inverts that trade-off:

- **Write-optimized for coding agents, review-optimized for Staff+ humans.** UI assembly code is intentionally explicit, local, and slightly repetitive so a reviewer—human or agent—can inspect a PR diff and verify exactly what every node does without hunting across files, CSS cascades, or hook graphs.
- **Strict separation of business rules from UI layout.** The ~15% of a feature that carries real risk—`BlokStore` state cells, `DomainInvariant` rules, `BlokContract` handles, and pure `transition` logic—lives in an ironclad, testable Kotlin model (built to eventually share domain logic with a full-stack Kotlin/JVM backend). The ~85% UI leaf projection is a pure, deterministic view over that contract.
- **Bijective UI-to-behavior accounting.** The framework's defining invariant is systemic: *every declared action in a `BlokContract` must have a wired UI trigger, and every interactive UI control must bind to a declared contract handle.* No orphaned buttons, no unreachable intents, and no UI `enabled` flags drifting out of sync with domain guards.
- **Headless-first verification.** Because state, invariants, contracts, layout constraints, contrast math, and async effects are modeled in Kotlin `commonMain`, agents can verify correctness headlessly on the JVM via `SemanticAuditor`, `ChaosExplorer`, and `AsyncChaosDriver` before ever launching a browser.

---

## 2. Canonical Stack & Escape-Hatch Ladder

90% of Blok applications should be built entirely on the foundation tier. Move down the ladder **only** when a lower tier is genuinely insufficient:

1. **90% Foundation (Default):** `:blok-core` + `:blok-primitives` + `:blok-components` + custom `ThemeSpec` themes.
   - Build custom product components by composing `:blok-primitives` and `:blok-components` against typed `BlokContract` handles.
   - Aim to make `:blok-primitives` and `:blok-components` strong enough that an agent can build almost any real-world web UI without dropping to raw HTML or JS.
2. **Type-Safe Custom Component Hatch:** `:blok-kotlinx-html` (`rawHtml` + `data-blok-slot` bindings: `bindText`, `bindAttr`, `bindAction`, `bindInput`, `bindReadout`, `bindChoice`).
   - Use when you need bespoke HTML structure for a custom component while staying inside a type-safe, contract-verified environment.
3. **Emergency DOM/JS Hatch:** `SemanticIsland` (`IslandIsolation.Shadow` / `IslandIsolation.Light` + `SemanticIslandManifest`).
   - Use **only** when direct DOM manipulation or third-party JS interop is strictly unavoidable (e.g., WebGL canvas, rich-text editor, map SDK). Always declare an honest `SemanticIslandManifest`.
4. **Strictly Optional:** `:blok-markup` (Option D allowlisted `<blok-*>` declarative templates).
   - Keep isolated and optional; never make core framework capabilities depend on `:blok-markup`.

---

## 3. Repository Map

Group: `dev.blok` | Version: `0.1.0-experimental` | Toolchain: Kotlin Multiplatform `2.5.0`, `kotlinx.serialization` `2.5.0`, Dokka `2.3.0`.

| Module | Targets | Responsibility |
| :--- | :--- | :--- |
| `:blok-core` | `jvm`, `js`, `wasmJs` | MVCC `Chronicle` (`by cell`, `by serializedCell`, `by computed`, `keyedSignal`, `val <T> T.asSignal`, `ConstantSignal` folding), `SimulatedGuard`, covariant `<out I : Any>` `BlokContract` handles, `AutoIntentCodec` & `AutoIntentCatalogBuilder`, 8-dimension `ThemeSpec` (`BreakpointSpec` + expanded `MotionSpec`) & `Oklch` + WCAG/APCA contrast, `TokenAlgebra` (`SurfaceContext`), `StyleModifier` (fluent motion, interactive state & responsive DSLs), `MediaSignals`, 9-layer `CssSynthesizer` + 64-bit FNV-1a `ScopedStyleCollector`, Semantic IR (with opt-in `viewTransition`) & `autoSection`, `EffectRuntime` + `AsyncChaosDriver`, `BlokRouter`, `mountSubBlok`, `SemanticAuditor` (incl. `motion.*` rules), `ChaosExplorer`. |
| `:blok-primitives` | `jvm`, `js`, `wasmJs` | Signal-first, handle-first, layout-safe, contrast-aware primitives with generic `<R>` containers, reactive `SurfaceTone`/`ButtonVariant`/`LinkVariant`, and opt-in `viewTransition` on `showWhen`/`keyed`/`tbodyKeyed` (`surface`, `row`, `column`, `grid`, `subgrid`, `scrollBox`, `containerBox`, `divider`, `spacer`, `heading`, `text`, `codeBlock`, `img`, `video`, `svg`, `button`, `textInput`, `rangeInput`, `choiceGroup`, `dialog`, `popover`, `disclosure`, `keyed`). |
| `:blok-components` | `jvm`, `js`, `wasmJs` | **Zero-privilege** Signal-first composite widgets built strictly atop `:blok-primitives`, `BlokContract`, `StyleModifier`, and public `dev.blok.components.builder` (`ComponentTones`, `ComponentActions`, `ComponentChrome`) (`statusBadge`, `metricCard`, `statStrip`, `dataTable`, `progressBar`, `workstreamCard`, `commandBar`, `alertBanner`, `bottomActionBar`, `accordionGroup`, `topNavBar`, `drawerSheet`, `toastStack`, `loadingState`, `skeletonCard`, etc.). |
| `:blok-kotlinx-html` | `jvm`, `js`, `wasmJs` | Type-safe `kotlinx.html` escape hatch (`rawHtml`) with reactive `Chronicle` slot bindings. |
| `:blok-markup` | `jvm`, `js`, `wasmJs` | *(Strictly optional / experimental)* Allowlisted `<blok-*>` template compiler (`BlokMarkupCompiler`, `blokMarkup`) validated against `BlokContract`. |
| `:blok-runtime` | `jvm`, `js`, `wasmJs` | `BlokSession` (`media` / `updateMediaEnvironment`), `DomAdapter`, `HtmlRenderer` (`renderDocument` with `<style id="blok-scoped-css">` / `renderEmbed`), `SurgicalDomMount` (`mount` & in-place `hydrate`, `ScopedStyleRegistry`, live `window.matchMedia`, `document.startViewTransition`, `Element.moveBefore()`, `IslandRegistry`), `BlokWebComponent` (`defineBlokElement` with Declarative Shadow DOM & `ElementInternals`), `MvccSyncProtocol`, `FlightRecorder`, `McpServerCore` (8 JSON-RPC 2.0 tools), `AgentCortexHud`, `WindowAgentBridge`. |
| `:blok-showcase` | `jvm`, `js`, `wasmJs` | **Aegis Mission Control** reference app on Ktor CIO (JVM SSR, JS & `/wasm` bundles, `/agent/ws` MVCC sync, Bearer-authed `/agent/*`, `POST /mcp`, `McpStdioMain`). |
| `:blok-docs-applets` | `js` | Browser-compiled interactive documentation applets (`hero-quota`, `oklch-lab`, `projection-swapper`, `markup-playground`, `async-effects`, `ui-gallery`) bundled into `blok-docs-applets.js`. |

---

## 4. Hard Engineering Guardrails

Violating any of these undermines Blok's core thesis. Treat them as non-negotiable:

- **Zero-Privilege `:blok-components`:** Every component in `:blok-components` MUST compose `:blok-primitives` and `BlokContract` using only public APIs. Never add custom `SemanticNode` subtypes or renderer special-cases in `:blok-runtime` for a component.
- **Bijective Contract Accounting:** Interactive controls must bind to typed `BlokContract` handles (`Bound<H>`). Never wire ad-hoc raw string intent IDs or duplicate `DomainInvariant` guard logic manually in UI `enabled` booleans—let `SimulatedGuard` and `SemanticAuditor` enforce alignment.
- **No Unwired Intents:** Register intents via `AutoIntentCodec` and verify completeness with `AutoIntentCatalogBuilder.buildAndVerifyComplete()`.
- **CSS, Motion & Pure-CSS Progressive Enhancement Policy:**
  - Prefer CSS logical properties (`inline`/`block`) and 9-layer Hybrid CSS Synthesis (`CssSynthesizer` for `@layer blok.motion` presets/top-layer rules + deterministic 64-bit FNV-1a hashed `ScopedStyleCollector` emitting `@layer blok.motion` & `@layer blok.responsive` into `<style id="blok-scoped-css">`, Shadow DOM embeds, and `SurgicalDomMount`).
  - **Pure-CSS Progressive Enhancement:** Rely strictly on native `@starting-style` + `transition-behavior: allow-discrete` + `overlay` (for `dialog`/`popover`/`drawerSheet`), `@supports (interpolate-size: allow-keywords)` + `::details-content` (for `disclosure`), and `@supports (animation-timeline: view())` (for `scrollMotion`/`scrollReveal`)—never add JS dialog/popover exit polyfills or scroll-animation JS polyfills.
  - **No `overflow: hidden`** (breaks sticky positioning and clips accessible zoom); use `overflow: clip` or explicit `scrollBox`.
  - **No raw `vw` / `vh` units**; use `dvh`, `svh`, container query units, `BreakpointSpec` (`rem` thresholds via `atBreakpoint`/`belowBreakpoint`), or layout primitives.
  - Preserve OKLCH + WCAG/APCA contrast checks (`SurfaceContext` / `TokenAlgebra`), mandatory `AltText` on media, `TargetDensity` touch-target sizing, and `SemanticAuditor` `motion.*` invariants (`isStatusOrLoading = true` for infinite status animations or `>= 340ms` repeating durations, unique `viewTransitionName`, matching `.group(...)` on ancestors of `.onGroupHover`/`.onGroupFocusWithin`).
- **Zero-VDOM Hydration, `MediaSignals` & DOM Identity:** Keep SSR (`HtmlRenderer`) and client hydration (`SurgicalDomMount`) structurally aligned, preserving DOM identity via `keyed` and `Element.moveBefore()`, opt-in `viewTransition` via `document.startViewTransition`, and responsive/preference signals via `MediaSignals` (`Chronicle.keyedSignal` with zero MVCC revision pollution, bound live to `window.matchMedia` in `SurgicalDomMount`).
- **Deterministic Async & KMP Purity:** Route async side effects through `EffectRuntime` (e.g., `launchLatest`) so `AsyncChaosDriver` can fuzz ordering deterministically. Keep `commonMain` free of JVM-only or JS-only APIs; verify across `jvm`, `js`, and `wasmJs`.
- **Explicit `@BlokInternal` Boundary:** Mark cross-module framework plumbing (low-level Semantic IR builders, `CssSynthesizer`, `TokenAlgebra` CSS serialization helpers, internal `Chronicle` hooks, `DomAdapter` plumbing) with `@BlokInternal` (`@RequiresOptIn(level = ERROR)` in `dev.blok.BlokInternal`) and still document important internal APIs with KDoc. Keep public application APIs free of `@BlokInternal` opt-in leakage.

---

## 5. Build, Test & Verification Workflow

Run these from the repo root before finishing any code change:

```bash
# 1. Multi-target tests + headless audits (SemanticAuditor, ChaosExplorer, AsyncChaosDriver)
./gradlew check

# 2. Full check + JS and WasmJS production browser bundles
./gradlew check :blok-showcase:jsBrowserDistribution :blok-showcase:wasmJsBrowserDistribution

# 3. Boot Aegis Mission Control showcase locally (http://127.0.0.1:8080, /wasm, ?projection=desktop|mobile|markup)
./gradlew :blok-showcase:runServer
# Optional env vars: BLOK_AGENT_TOKEN, BLOK_AGENT_AUTH=disabled, BLOK_RUNTIME_MODE=production

# 4. Run native stdio MCP server
./gradlew -q --console=plain :blok-showcase:runMcpStdio

# 5. Rebuild Dokka API docs + interactive applets into docs/
./gradlew buildDocsSite
```

For runtime or visual changes in `:blok-showcase`, verify both SSR projections (`?projection=desktop`, `?projection=mobile`) and client hydration (JS and `/wasm`).

---

## 6. Mandatory Documentation Maintenance Rule

> **HARD RULE: Whenever you change the framework—new or modified APIs, primitives, components, tokens, runtime behavior, build tasks, or architecture—you MUST update the documentation in the same task before finishing, unless given explicit instructions otherwise.**

Documentation drift is treated as a broken build. Before wrapping up a change, run through this checklist:

1. **KDoc on Public & Important Internal APIs:** Add or update KDoc on every new or changed public class, enum, DSL function, property, parameter, and invariant across library modules, and document `@BlokInternal` / architecturally significant `internal` helpers as well.
2. **Root Markdown Docs:** Update `README.md` and `ARCHITECTURE.md` if modules, DSL signatures, Gradle tasks, or architectural invariants changed.
3. **Static Docs Site (`docs/`):** Update the relevant guide pages under `docs/docs/` (`getting-started.html`, `concepts.html`, `primitives.html`, `components.html`, `contracts-and-projections.html`, `kotlinx-html-and-markup.html`, `router-and-effects.html`, `web-components-and-islands.html`, `ssr-mvcc-and-mcp.html`, `testing-and-chaos.html`, `examples.html`), `docs/index.html`, and `docs/blog/index.html`.
4. **Interactive Applets (`:blok-docs-applets`):** Update affected applets if the DSL or theme/primitive APIs they demonstrate changed.
5. **Regenerate Docs Artifacts:** Run `./gradlew buildDocsSite` so `docs/api/` (Dokka HTML across the 6 library modules) and `docs/assets/blok-docs-applets.js` reflect your changes.
6. **Roadmap & Agent Docs:** If you complete items from `SUGGESTIONS.md`, `PRIMITIVES_RECOMMENDATIONS.md`, or `COMPONENTS_RECOMMENDATIONS.md`, or change repo structure/conventions, update those files and this `AGENTS.md` accordingly.

---

## 7. Key Reference Documents

Consult these files in the repo root for deeper context and the active implementation roadmap:

- `ARCHITECTURE.md` — Deep dive into Blok's runtime, MVCC `Chronicle`, Semantic IR, and hydration architecture.
- `SUGGESTIONS.md` — V2 engineering evaluation, remaining kernel seams, and the full `ThemeSpec` expansion roadmap.
- `PRIMITIVES_RECOMMENDATIONS.md` — Prioritized mandatory and recommended `BlokContract` handles and `:blok-primitives` additions.
- `COMPONENTS_RECOMMENDATIONS.md` — Prioritized mandatory and recommended zero-privilege `:blok-components` additions.
- `gaps/` — Formal engineering specifications for deferred framework gaps discovered during real-world UI stress tests (starting with Mochi Notes `GAP-001` through `GAP-005`).
- `skills/` — Repo-local agent skills and workflows (check `skills/system/` before creating new conventions).
