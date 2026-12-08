# `Blok` V2 Architectural Review, Core Refinements & `ThemeSpec` Roadmap

## Key Takeaways

- **The Core Asymmetry Works**: `Blok` has evolved into an 8-module full-stack UI engine centered on a sharp division of labor: **write-optimized for coding agents, review-optimized for Staff+ engineers**. Agents generate explicit, zero-magic UI assembly at the leaves (~85% of a PR diff), while human reviewers focus almost entirely on `BlokStore` cells, `DomainInvariant`s, `BlokContract` handles, and pure `transition` logic (~15% of the diff).
- **Canonical 90% DX Stack**:
  - **Foundation**: `:blok-core` + `:blok-primitives` + `:blok-components` (zero-privilege compositions).
  - **Type-Safe Component Escape Hatch**: `:blok-kotlinx-html` (`rawHtml` with `data-blok-slot` contract bindings).
  - **DOM/JS Emergency Escape Hatch**: `SemanticIsland` (`IslandIsolation.Shadow` / `Light` + `SemanticIslandManifest`).
  - **Strictly Optional**: `:blok-markup` (`<blok-*>` declarative templates).
- **Five Kernel Seams — Now Closed (Implemented)**:
  1. ✅ **True Bijection & Minimal 7-Node Semantic IR (2.1 & 2.3)**: Retired V1 high-level `SemanticNode` widgets onto `:blok-primitives` / `:blok-components` and added `contract.unregistered-interactive` in `SemanticAuditor` across root, keyed `ItemC`, and mounted `SubBlok` contracts.
  2. ✅ **Auto-Derived `SimulatedGuard` Inside `BlokContract` (2.2)**: Replaced manual `ActionHandle.enabled` with auto-populated `guard: Computed<SimulationVerdict>?` (`autoGuard = true`), `additionalEnabled`, and `showGuardHint`; `:blok-primitives` `button`, `:blok-kotlinx-html` `bindAction`, `:blok-markup` `<blok-action>`, `HtmlRenderer`, and `SurgicalDomMount` emit `aria-disabled="true"` (keeping focus), `aria-description`, `data-blok-impact`, `.blok-guard-hint`, and polite live-region announcements.
  3. ✅ **Reactive `Signal<T>` Item Contracts in `ListHandle` (2.4)**: Added `Signal.map` (`MappedSignal`) and updated `ListHandle.itemContract` to `(key: String, item: Signal<T>) -> ItemC` so in-place `KeyedSignal<T>` updates propagate surgically without remounting DOM nodes.
  4. ✅ **Full-Stack MVCC Sync Wiring & Multi-Tenant Rooms (2.5.1–2.5.2)**: Routed all `SurgicalDomMount` DOM & island callbacks through `BlokSession.dispatchInteractive` -> `WindowAgentBridge.dispatchWithSync`; extracted `MvccSyncClientController` for `InitialSync` hydration and `ServerRollback` local/pending intent rebasing; isolated Ktor server twins by `?room=<id>` / `X-Blok-Room`.
  5. ✅ **Hardened `FlightRecorder` Baselines, Regex-Free `HtmlRenderer`, & Monotonic Invariant Tracking (2.5.3–2.5.5)**: Retained exact `baselineSnapshot` across `Chronicle.evictExcessHistory()` + `FlightTrace.baselineCellsJson` / `FlightRecorder.replay`; replaced regex slot patching in `HtmlRenderer` with `RawHtmlNode.renderHtml` via `TagConsumer`; removed `inv.trackedCells.clear()` on `Pass` so short-circuit invariants union dependencies monotonically.
  6. ✅ **7-Dimension `ThemeSpec` & Font-Size-Aware APCA Auditing (3.1–3.2)**: Added all 7 `@Serializable` design-system specs, `Tone.Info` / `SurfaceTone.BrandSolid`, perceptual OKLCH hover/active tokens (removing `filter: brightness`), zero raw `vw`/`vh` in `CssSynthesizer`, 4 presets (`precision`, `editorial`, `saasClean`, `touchKiosk`), and `ApcaContrastTier` auditing (`|Lc| >= 75/60/45/30`).
- **Active Next Roadmap — Companion Catalog Documents**:
  - **[`PRIMITIVES_RECOMMENDATIONS.md`](PRIMITIVES_RECOMMENDATIONS.md)** — Mandatory and high-leverage additions to `BlokContract` handles and `:blok-primitives`.
  - **[`COMPONENTS_RECOMMENDATIONS.md`](COMPONENTS_RECOMMENDATIONS.md)** — Mandatory and high-leverage zero-privilege additions to `:blok-components`.

---

## 1. Locking In the "Agent-Written, Engineer-Reviewed" Philosophy

Most web frameworks optimize for **authoring compression** (terse hooks, implicit context, utility-class strings) so humans type fewer characters. In an agent-assisted workflow, authoring compression is an anti-feature: it scatters causal state across closures and forces reviewers to hunt across files to verify basic safety properties.

`Blok`'s V2 architecture flips that trade-off:
- **Verbose, Local, Zero-Ambiguity UI Assembly**: Layout files built with `:blok-primitives` and `:blok-components` are intentionally explicit and repetitive. Every element's surface context, handle binding, and layout constraint sits directly at the call site.
- **High-Signal PR Reviews**: If `AegisContract.kt`, `AegisStore.kt`, and `AegisLogic.kt` are clean—and `./gradlew check` passes `SemanticAuditor.auditAllProjections`, `ChaosExplorer`, and `AsyncChaosDriver`—a reviewer knows with mathematical certainty that every required capability has a button, every button maps to a declared capability, contrast passes WCAG + APCA, and no sequence of clicks can violate a domain invariant.

To make that guarantee 100% airtight, the remaining loopholes between `BlokContract`, `SimulatedGuard`, and `:blok-primitives` should be closed.

---

## 2. Core Kernel & Contract Refinements

### 2.1 Strict Bijection ("Buttons for Every Action, Actions for Every Button") — ✅ Implemented

> **Status:** Implemented. `SemanticAuditor` now enforces `contract.unregistered-interactive` alongside `contract.unbound` and `contract.duplicate` across root `BlokContract`s, keyed `ItemC` contracts (`KeyedItemAuditResult`), and mounted `SubBlok` contracts (`MountedContractScope`), exempting pure `<details>`/`<summary>` local disclosure chrome. All Aegis Desktop, Mobile, and Markup projections and `ClusterPolicyContract` are fully migrated.

Currently, `SemanticAuditor` verifies **forward completeness** (`contract.unbound` and `contract.duplicate` prove every required `ContractHandle` in `BlokContract` is bound in the projection), while `TopologyScope` and `PrimitiveElementNode` still allow **unregistered interactive triggers** (e.g., legacy `actionTrigger { ... }` or raw `PrimitiveElementNode(onClick = ...)` lambdas that bypass `BlokContract`).

**Recommended Changes**:
- **Contract-Strict Mode (Default when `contract != null`)**:
  - Interactive `:blok-primitives` (`button`, `textInput`, `rangeInput`, `choiceGroup`, `dialog`, `popover`, and interactive `link` / `checkbox` / `select`) must **only** accept typed `ContractHandle`s—never raw `() -> Intent` callbacks.
  - Add rule `contract.unregistered-interactive` to `SemanticAuditor`: when a `DocumentRootNode` has a `BlokContract`, any interactive `PrimitiveElementNode`, `RawHtmlBinding.ActionBinding`/`InputBinding`/`ChoiceBinding`, or legacy trigger without a registered `boundHandleId` fails the audit (unless explicitly exempted as pure local chrome like a non-mutating `<details>` disclosure).
- **Result**: Reading a `BlokContract` subclass in a PR gives a **complete, bijective manifest** of every interactive capability on the screen. An agent cannot smuggle an undocumented action trigger into line 500 of a projection file.

---

### 2.2 Auto-Derived `SimulatedGuard` Inside `BlokContract` — ✅ Implemented

> **Status:** Implemented. Zero-arg `open class BlokContract()` attaches `IntentGuardFactory` lazily during `BlokDefinition.instantiate` (propagating into `ListHandle.resolveItemContract` and `mountSubBlok`). `ActionHandle` exposes `guard: Computed<SimulationVerdict>?`, `additionalEnabled`, `pending`, `showGuardHint = true`, and `autoGuard = true` (removing manual `enabled`). `:blok-primitives` `button`, `:blok-kotlinx-html` `bindAction`, `:blok-markup` `<blok-action>`, `HtmlRenderer`, and `SurgicalDomMount` emit `aria-disabled="true"` (never native `disabled` on buttons), `aria-description`, `data-blok-impact`, inline `.blok-guard-hint`, and polite `blok-live-polite` announcements on blocked clicks.

In V1, `ActionTriggerNode` automatically wired `Chronicle.dryRun` via `IntentGuardFactory` so developers never wrote manual `disabled = ...` booleans. In V2, `ActionHandle` in `BlokContract` currently takes an optional `enabled: Signal<Boolean>?`—which led `AegisContract.approveRelease` to hand-write `canApproveCanary`, duplicating business rules from `registerAegisInvariants`!

**Recommended Changes**:
- Pass `Chronicle` / `IntentGuardFactory<I>` into `BlokContract(chronicle, guardFactory)` (or bind guards lazily when `BlokDefinition` instantiates the contract):
  ```kotlin
  class ActionHandle<I : Any>(
      override val id: HandleId,
      val intent: () -> I,
      val guard: Computed<SimulationVerdict>? = null, // Auto-populated via Chronicle.dryRun!
      val additionalEnabled: Signal<Boolean>? = null,
      val pending: Signal<Boolean>? = null,
      val showGuardHint: Boolean = true,
      override val required: Boolean = true,
      override val description: String = "",
  ) : ContractHandle
  ```
- Update `:blok-primitives` `button(...)` and `:blok-kotlinx-html` `bindAction(...)` to consume `handle.guard` directly:
  - Set `aria-disabled="true"` (keeping the button keyboard-focusable so screen readers and users can inspect *why* it is blocked, rather than native `disabled` which drops focus) when `verdict is SimulationVerdict.Blocked` or `pending == true`.
  - Automatically populate `aria-description` (and optional inline `.blok-guard-hint` / tooltip) with `verdict.primaryReason`, and `data-blok-impact` with `verdict.summary` when allowed.
  - Announce the blocked invariant reason to `blok-live-polite` if clicked while `aria-disabled="true"`.

---

### 2.3 Retire V1 High-Level `SemanticNode`s Onto `:blok-primitives` — ✅ Implemented

> **Status:** Implemented. `:blok-core` is consolidated on the minimal 7-node Semantic IR (`DocumentRootNode`, `PrimitiveElementNode`, `SvgNode`, `RawHtmlNode`, `ConditionalNode`, `KeyedListNode`, `SemanticIslandNode`), and Aegis Desktop, Mobile, and Markup projections run uniformly on `:blok-primitives`, `:blok-components`, and `:blok-markup`.

Right now `:blok-core`, `HtmlRenderer` (~50 KB), `SurgicalDomMount` (~108 KB), `SubBlok.liftSemanticNode`, and `SemanticAuditor` maintain two parallel UI representations:
1. The V1 high-level nodes (`ActionTriggerNode`, `SubgridCardNode`, `MetricCardNode`, `BadgeNode`, `ProgressMeterNode`, `CodeSnippetNode`, `TextFieldNode`, `RangeFieldNode`, `SegmentedChoiceNode`, `SectionNode`, `LayoutContainerNode`).
2. The V2 foundation (`PrimitiveElementNode`, `SvgNode`, `RawHtmlNode`, `SemanticIslandNode`, `KeyedListNode`, `ConditionalNode`).

**Recommended Changes**:
- Once `ActionHandle` carries `SimulatedGuard` (Section 2.2) and `TopologyScope` carries phantom `HeadingLevel` awareness (see `PRIMITIVES_RECOMMENDATIONS.md`), re-express or replace the V1 widget DSL functions as thin compositions over `:blok-primitives` and `:blok-components`.
- Shrink `SemanticNode` in `:blok-core` down to the true orthogonal kernel:
  - `DocumentRootNode` / Landmark roots (or landmark `PrimitiveElementNode`s)
  - `PrimitiveElementNode`
  - `SvgNode`
  - `KeyedListNode<T>`
  - `ConditionalNode`
  - `RawHtmlNode`
  - `SemanticIslandNode<Props>`
- **Payoff**: Cuts `HtmlRenderer` and `SurgicalDomMount` nearly in half, removes the split personality between Desktop (currently mixing V1 nodes) and Mobile/Markup (using V2 primitives/contracts), and ensures *every* component benefits uniformly from `SurfaceContext` APCA audits and `StyleModifier` tokens.

---

### 2.4 Reactive `Signal<T>` Item Contracts in `ListHandle` — ✅ Implemented

> **Status:** Implemented. Added `Signal<S>.map(...)` (`MappedSignal`) in `Chronicle.kt` + protected `BlokContract.map`, and updated `ListHandle.itemContract` to `(key: String, item: Signal<T>) -> ItemC` across `ControlPrimitives.keyed`, `BlokMarkupCompiler`, `DataDisplayComponents.dataTable`, and Aegis workstreams.

In `BlokContract.kt` today:
```kotlin
class ListHandle<T, ItemC : BlokContract>(
    override val id: HandleId,
    val items: Signal<List<T>>,
    val keyOf: (T) -> String,
    val itemContract: (T) -> ItemC, // <-- Takes snapshot value T, not Signal<T>!
    ...
)
```
When `ControlPrimitives.keyed` or `BlokMarkupCompiler.compileKeyed` mounts a row for key `k`, it calls `itemSignal.currentUntracked()` once and constructs `ItemC` with static `T`. When that item later mutates in place (e.g., `ws-oklch` transitions from `Synthesizing` to `Verified` under the same key), `bindKeyedList` updates `KeyedSignal<T>` in $O(1)$—which updates direct `Signal<T>` readers, **not** `constSignal(item.status)` handles frozen inside `ItemC` at mount time.

**Recommended Fix**:
- Change `itemContract` signature to `(key: String, item: Signal<T>) -> ItemC` (with mapped helper delegates inside `BlokContract` like `item.map { it.title }`).
- Now in-place item mutations propagate surgically through `KeyedSignal<T>` to every bound cell, badge, and `SimulatedGuard` button across Desktop, Mobile, and Markup projections with zero DOM node recreation.

---

### 2.5 Full-Stack MVCC Sync & Kernel Polish — ✅ Implemented

> **Status:** Implemented across all 5 items: (1) `BlokSession.setIntentDispatcher` / `dispatchInteractive` wired into `SurgicalDomMount` and `WindowAgentBridge.install()`, (2) `MvccSyncClientController` with `InitialSync` cell hydration, `ServerRollback` canonical snapshot + local/pending intent rebasing, and mutex-guarded multi-room Ktor sessions (`?room=<id>` / `X-Blok-Room`), (3) `Chronicle.baselineSnapshot` retention across eviction + `FlightTrace.baselineCellsJson` / `FlightRecorder.replay`, (4) `RawHtmlNode.renderHtml` via `TagConsumer` replacing regex patching in `HtmlRenderer`, and (5) monotonic `inv.trackedCells.addAll(touchedCells)` unioning on `InvariantVerdict.Pass`.

1. **Route DOM Dispatches Through the Sync Pipeline**:
   - Currently `SurgicalDomMount` dispatches clicks/inputs directly via `session.dispatch(intent)`, bypassing `WindowAgentBridge.dispatchWithSync(intent)` unless callers go through the bridge. Inject an optional `IntentDispatcher<I>` hook into `BlokSession` (or `SurgicalDomMount`) so browser UI events automatically route through `IntentAuthority` (`Local` vs. optimistic `Authoritative` WebSocket sync).
2. **Event-Sourced Client Rebase & Multi-Tenant Server Sessions**:
   - On `SyncEnvelope.InitialSync`, hydrate the client `Chronicle` cells to match `canonicalRevision`.
   - On `SyncEnvelope.ServerRollback`, instead of calling `timeTravel(pending.baseRevision)` (which discards unrelated local UI intents or subsequent optimistic intents), rewind to `canonicalRevision` and **re-apply** remaining queued local/pending intents in order.
   - Scope `Server.kt` authoritative twins by room/tenant/user key rather than a single JVM-global `jvmTwin` instance, and validate `baseRevision` conflict rules when desired.
3. **`FlightRecorder` Snapshot Baseline**:
   - When `ChronicleConfig.maxHistoryEntries` evicts older history (`initialRevision > 0`), include the `initialRevision` checkpoint cell values inside `FlightTrace` so `FlightRecorder.toScenario(...)` hydrates the exact mid-session starting state before replaying `entries`.
4. **Drop Redundant Regex Slot Patching in `HtmlRenderer`**:
   - `BlokKotlinxHtml` already writes initial SSR text, attributes, `value`, `disabled`, and `aria-pressed` directly into `TagConsumer` during `appendHTML()`. Rely on `TagConsumer` output (or structured slot AST) rather than regex-replacing raw HTML strings in `HtmlRenderer.injectRawHtmlSlotValues` (which currently also skips `ClassToggleBinding` if the signal changed after `rawHtml` construction).
5. **Short-Circuit Invariant `trackedCells` Safety**:
   - When a `DomainInvariant` short-circuits on a boolean condition (`if (env == Production) { checkGates() }`), `trackedCells` only records `env` while `env != Production`. While transitioning *to* `Production` touches `env` and triggers full evaluation, consider unioning `trackedCells` across evaluations (`inv.trackedCells.addAll(touchedCells)` without `clear()`, or static/conservative read-set registration for multi-branch invariants) so order-dependent short-circuits never miss a dependency edge.

---

## 3. `ThemeSpec` Improvements & Design-System Token Expansion — ✅ Implemented

> **Status:** Implemented. `OklchAndTheme.kt`, `TokenAlgebra.kt`, `CssSynthesizer.kt`, `:blok-primitives`, `:blok-components`, and `SemanticAuditor` now ship all 7 `@Serializable` design-system dimensions (`ColorProfile`, `TypographySpec`/`TypeScale`, `ShapeProfile`, `SpacingSpec`, `SurfaceStyle`, `MotionSpec`, `InteractionSpec`), `Oklch.ensureApcaContrast`, `Tone.Info` + `SurfaceTone.BrandSolid` (`ButtonVariant.Primary` solid CTA), perceptual OKLCH hover/active tokens (zero `filter: brightness`), zero raw `vw`/`vh` in `CssSynthesizer`, `prefers-reduced-motion` / `prefers-contrast: more` / `pointer: coarse` adaptations, 4 presets (`precision`, `editorial`, `saasClean`, `touchKiosk`), and font-size-aware `ApcaContrastTier` auditing (`|Lc| >= 75/60/45/30`).

Right now, `ThemeSpec` does an outstanding job on **perceptual color math** (CSS Color 4 chroma-bisected OKLCH gamut mapping, Dark/Light `ensureContrast` binary search, and signed W3 APCA `Lc` auditing) plus `TargetDensity` (`Compact(28)`, `Standard(36)`, `Comfortable(44)`).

However, `CssSynthesizer` still hardcodes **font stacks, type scale ratios, corner radii (`0.375rem` / `0.625rem` / `0.875rem`), spacing multipliers, border widths (`1px`), shadow styles, container widths (`88rem`), and motion durations (`120ms`)**. As a result, every Blok application currently inherits the same "engineering mission control" visual silhouette unless developers fight inline styles.

If 90% of users are going to pull down `core + primitives + components` and theme them to build *any* brand—from a crisp financial ledger or SaaS docs portal to a consumer creator dashboard or editorial site—`ThemeSpec` should expand into a complete, mathematically audited **Design System Specification**.

### 3.1 Proposed `ThemeSpec` Dimensions

| Theme Dimension | Proposed Kotlin Types in `dev.blok.style` | Synthesized `--blok-*` Custom Properties | Built-In Auditor / Safety Contract |
| :--- | :--- | :--- | :--- |
| **1. Multi-Seed Color & Chroma Profile** | `ColorProfile(brandHue, neutralHue = brandHue, neutralChromaScale = 0.0..1.0, surfaceContrastStep, infoHue, successHue, warningHue, dangerHue, cortexHue)` | Existing `--blok-canvas`, `--blok-surface-1..3`, `--blok-elevated`, `--blok-ink-*`, plus distinct `--blok-tone-info-*` (separating `Info` from `Brand/Accent`) and `--blok-ink-muted` / `--blok-ink-on-brand` | Every pair in Dark, Light, and High-Contrast palettes proven via `ensureContrast` + APCA `|Lc|` thresholds (`>= 75` body, `>= 60` UI labels, `>= 45` large headings, `>= 30` borders/disabled). |
| **2. Typography & Fluid Scale** | `TypographySpec(fontSans, fontDisplay, fontMono, baseSizeRem = 1.0, scaleRatio = TypeScale.MajorThird, headingWeight, headingTracking, lineMeasureCh = 68)` | `--blok-font-sans`, `--blok-font-display`, `--blok-font-mono`, `--blok-text-xs`..`--blok-text-3xl` (fluid `clamp(...)` without raw `vw`—using `rem + cqi` or bounded `rem`), `--blok-leading-tight/normal/relaxed`, `--blok-measure` | Rejects `baseSizeRem < 0.875` (14px floor); correlates font size & weight with **APCA lookup table** (smaller/thinner fonts require higher `|Lc|` than `2.1rem` bold `h1`s!). |
| **3. Shape / Corner Geometry** | `ShapeProfile` (`Sharp` `0px`, `Crisp` `4/6/8px`, `Rounded` `6/10/14px`, `Soft` `12/18/24px`, `PillControls`) | `--blok-radius-xs`, `--blok-radius-sm`, `--blok-radius-md`, `--blok-radius-lg`, `--blok-radius-xl`, `--blok-radius-control`, `--blok-radius-surface` | Ensures focus ring `outline-offset` and inner padding adapt when `PillControls` is active so text never collides with curved borders. |
| **4. Rhythm & Layout Scale** | `SpacingSpec(baseUnitRem = 0.25, densityScale = 0.85..1.25, pageMaxInline = Rem(88.0), proseMaxInline = Ch(68.0))` | `--blok-space-1`..`--blok-space-8`, `--blok-page-max-inline`, `--blok-prose-max-inline`, `--blok-sidebar-inline` | Scales logical gaps/paddings cohesively while **never** shrinking `--blok-target-min` below WCAG 2.5.8 (`24px` hard floor; `44px` on `pointer: coarse`). |
| **5. Elevation & Border Treatment** | `SurfaceStyle` (`FlatBordered`, `SubtleShadow`, `LayeredElevated`, `HighContrastBordered`), `borderWidthPx = 1..2` | `--blok-border-width`, `--blok-shadow-sm`, `--blok-shadow-md`, `--blok-shadow-lg` (tinted in OKLCH by `neutralHue`!), `--blok-backdrop-blur` | In `FlatBordered` or `prefers-contrast: more`, automatically enforces `>= 3.0:1` border contrast since shadows aren't carrying boundary perception. |
| **6. Motion & View Transitions** | `MotionSpec(fastMs = 100, normalMs = 180, emphasizedMs = 280, easingStandard, enableViewTransitions = true)` | `--blok-duration-fast`, `--blok-duration-normal`, `--blok-duration-emphasized`, `--blok-ease-standard` | Automatically zeroed out under `@media (prefers-reduced-motion: reduce)`. |
| **7. Interactive State Deltas** | `InteractionSpec(hoverLightnessDelta, activeLightnessDelta, focusRingWidthPx = 3, focusRingOffsetPx = 3)` | `--blok-hover-surface`, `--blok-active-surface`, `--blok-focus-width`, `--blok-focus-offset` | Replaces `filter: brightness(1.08)` (which washes out light-mode pastel buttons and clips dark-mode borders) with true perceptual OKLCH `L ± delta` state tokens proven to maintain ink contrast on hover/active! |

---

### 3.2 Concrete `ThemeSpec` Fixes Worth Doing Immediately

1. **Separate `Brand/Accent` from `Info` and Solid CTA Fills**:
   - Right now `Tone.Accent` uses a tinted pastel/translucent-feel surface (`L = 0.27` dark / `L = 0.92` light), and `BadgeTone.Info` maps directly to `SurfaceTone.Accent`. Real websites need **both** a high-impact solid primary CTA fill (`brandSolidSurface` + `brandSolidInk`, e.g., vibrant brand blue button with crisp white/dark ink proven `>= 4.5:1`) **and** a soft tinted `Info` callout surface.
2. **Replace `filter: brightness(1.08)` Hover Hack with Perceptual OKLCH Hover Tokens**:
   - In `CssSynthesizer`, `.blok-btn:hover` uses `filter: brightness(1.08)`. On near-white Light Mode surfaces (`L = 0.995`), `brightness(1.08)` clips to pure `#ffffff` (zero visible hover feedback!). Generating explicit `--blok-*-surface-hover` and `--blok-*-surface-active` tokens by shifting OKLCH `L` (`+0.035` in Dark mode, `-0.035` in Light mode) guarantees crisp, perceptible hover feedback in both modes while re-verifying ink contrast.
3. **Eliminate Remaining Raw `vw` Usages in `CssSynthesizer`**:
   - While `TokenAlgebra` rightly bans `vw`/`vh`, `CssSynthesizer` still emits raw `vw` in `.blok-header` (`clamp(1rem, 3vw, 2rem)`), `.blok-h1` (`2.5vw`), `dialog.blok-dialog` (`min(92vw, 38rem)`), `.blok-popover` (`min(90vw, 24rem)`), and `.blok-cortex-drawer` (`min(96vw, 31rem)`). Inside Shadow DOM embeds (`<blok-embed>`) or narrow split panes, `vw` sizes relative to the browser window rather than the host container and triggers horizontal scrollbars when classic scrollbars are present. Swap those to `%` / `cqi` / `calc(100% - 2rem)` (just as `.blok-prim-dialog` already does!).
4. **Font-Size-Aware APCA Contrast Auditing**:
   - Today `SemanticAuditor` checks a flat `abs(lc) < 30.0` on `SurfaceContext`. Because `:blok-primitives` `text` and `heading` declare explicit `TextEmphasis` (`Caption` `0.85rem`, `Body` `1rem`, `Lead` `1.125rem`, `h1`..`h6`), `SemanticAuditor` can enforce real W3 APCA bronze/silver lookup thresholds (`|Lc| >= 75` for `Caption`/`Body`, `|Lc| >= 60` for `Label`/`Lead`/`h3`..`h6`, `|Lc| >= 45` for `h1`/`h2`, and `|Lc| >= 30` for non-text borders/dividers).
5. **Preset Archetypes on `ThemeSpec.Companion`**:
   - Ship 4–5 one-liner factory presets demonstrating visual range out of the box so Blok apps don't all look alike:
     - `ThemeSpec.precision(...)` (current technical ops aesthetic)
     - `ThemeSpec.editorial(...)` (warm neutral paper canvas, serif display headings, `Sharp`/`Crisp` corners, generous measure)
     - `ThemeSpec.saasClean(...)` (pure achromatic neutrals, high-chroma solid brand CTA, `Rounded` corners, subtle OKLCH-tinted elevation shadows)
     - `ThemeSpec.touchKiosk(...)` (`TargetDensity.Comfortable`, `PillControls`, `HighContrastBordered`)

```kotlin
// Example target DX for authoring a distinct, contrast-proven brand theme in 10 lines:
val AcmeTheme = ThemeSpec.synthesize(
    name = "Acme Cloud",
    colors = ColorProfile(
        brandHue = 162.0,          // Emerald primary CTA
        infoHue = 235.0,           // Distinct informational blue
        neutralHue = 220.0,
        neutralChromaScale = 0.25, // Cool slate neutrals (0.0 = pure gray)
    ),
    typography = TypographySpec(
        fontSans = "'Inter', system-ui, sans-serif",
        fontDisplay = "'Plus Jakarta Sans', system-ui, sans-serif",
        scale = TypeScale.MajorThird,
    ),
    shape = ShapeProfile.Rounded,
    surfaceStyle = SurfaceStyle.SubtleShadow,
    targetDensity = TargetDensity.Standard,
)
```

---

## 4. Execution Order & Roadmap Status

1. ✅ **Unify Contracts & Guards**: Wired auto-derived `SimulatedGuard` (`Chronicle.dryRun`) into `BlokContract.action(...)`, updated `ListHandle.itemContract` to `(key: String, item: Signal<T>) -> ItemC`, and enabled `SemanticAuditor` strict bijection (`contract.unregistered-interactive`).
2. ✅ **Consolidate V1 onto `:blok-primitives`**: Retired legacy V1 `SemanticNode` types onto the minimal 7-node Semantic IR and unified Aegis Desktop, Mobile, and Markup projections.
3. ✅ **Expand `ThemeSpec`**: Shipped all 7 `@Serializable` design-system dimensions, 4 archetype presets (`precision`, `editorial`, `saasClean`, `touchKiosk`), solid `BrandSolid` CTA vs. soft `Tone.Info`, perceptual OKLCH hover/active deltas, zero raw `vw`/`vh` in `CssSynthesizer`, and font-size-aware `ApcaContrastTier` auditing.
4. ✅ **Finish Full-Stack Sync Plumbing**: Connected `SurgicalDomMount` -> `dispatchInteractive` -> `dispatchWithSync`, implemented `MvccSyncClientController` (`InitialSync` hydration + `ServerRollback` local/pending intent rebasing) & multi-room Ktor isolation, added post-eviction `FlightRecorder` baseline snapshots, eliminated regex slot patching in `HtmlRenderer`, and hardened monotonic `trackedCells`.
5. ⬜ **Next — Build Out the "90% Web" Catalog**: Implement the Tier 1 mandatory handles/primitives in [`PRIMITIVES_RECOMMENDATIONS.md`](PRIMITIVES_RECOMMENDATIONS.md) and Tier 1 zero-privilege components in [`COMPONENTS_RECOMMENDATIONS.md`](COMPONENTS_RECOMMENDATIONS.md).
