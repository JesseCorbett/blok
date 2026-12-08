# `Blok` Primitives & Contract Handles Recommendations (`:blok-core` + `:blok-primitives`)

## Key Takeaways

- **Role of `:blok-primitives`**: `:blok-primitives` is the **sole privileged DOM/CSS construction boundary** for the 90% user path. Every primitive enforces footgun-free logical CSS (no `overflow: hidden`, no raw `vw`/`vh`, automatic `min-inline-size: 0`), propagates `SurfaceContext` for APCA contrast verification, and returns compile-time `Bound<H>` receipts for interactive `BlokContract` handles.
- **What Already Exists Today (19 Primitives + 7 Handles)**:
  - *Current Handles (`:blok-core`)*: `ActionHandle`, `TextFieldHandle`, `RangeFieldHandle`, `ChoiceHandle`, `OverlayHandle`, `ReadoutHandle`, `ListHandle`.
  - *Current Layout Primitives*: `surface`, `row`, `column`, `grid`, `subgrid`, `scrollBox`, `containerBox`, `divider`, `spacer`.
  - *Current Control Primitives*: `button`, `textInput`, `rangeInput`, `choiceGroup`, `dialog`, `popover`, `disclosure`, `keyed`.
  - *Current Content & Media Primitives*: `heading`, `text`, `codeBlock`, `img`, `video`, `svg`.
- **What's Missing for "Build Any Standard Website Without Escape Hatches"**: Multi-field semantic `<form>` submission, booleans (`checkbox`/`switch`), multi-line `textarea`, native `select` for 8+ options, Handle-First routed/external `link` (`<a>`), phantom-heading-checked semantic landmarks (`section`, `nav`, `aside`, `header`, `footer`), semantic HTML lists (`ul`/`ol`/`dl`), and real `<table>` primitives for tabular accessibility.

---

## Part 1: Necessary Additions (Mandatory for the 90% Web Goal)

Without these handles and primitives, coding agents will hit immediate walls on ordinary forms, navigation menus, settings pages, and multi-section documents—forcing premature drops into `:blok-kotlinx-html` or `SemanticIsland`.

### 1.1 Necessary New / Upgraded `BlokContract` Handles (`:blok-core`)

| Handle | Purpose & Signature Sketch | Why It Is Mandatory |
| :--- | :--- | :--- |
| **`BooleanFieldHandle<I>`** | `booleanField(id, checked: Signal<Boolean>, onToggle: (Boolean) -> I)` | Right now toggling a boolean setting requires either an `ActionHandle` (losing `role="switch"` / `input[type=checkbox]` checked state semantics) or a 2-option `ChoiceHandle` pill group. Settings pages, consent checkboxes, and feature toggles need a true boolean contract handle. |
| **`NavigationHandle<R, I>`** *(or `LinkHandle<I>`)* | `navigation(id, href: Signal<String>, isCurrent: Signal<Boolean>, onNavigate: (() -> I)? = null, external: Boolean = false)` | Websites are built out of `<a href="...">` links—not `<button>` triggers! Agents need a contractual handle that renders real crawlable, middle-clickable `<a href>` tags (`aria-current="page"` when active, `rel="noopener noreferrer"` when external) while dispatching `BlokRouter` navigation intents on normal left-click. |
| **`FormHandle<I>`** | `form(id, onSubmit: () -> I, dirty: Signal<Boolean>, valid: Signal<Boolean>, submitting: Signal<Boolean>)` (auto-wired to `SimulatedGuard`!) | Multi-field forms need native `<form>` Enter-to-submit, browser password/autofill grouping, `novalidate` custom error coordination, and `SimulatedGuard` validation on the submit action. |
| **Upgraded `TextFieldHandle<I>`** | Add `error: Signal<String?> = constSignal(null)`, `hint: String? = null`, `required: Boolean = false`, `autocomplete: AutocompleteToken = Off` | Currently `TextFieldNode` (V1) had `error`, `hint`, `required`, and `AutocompleteToken`, whereas V2 `TextFieldHandle` + `textInput` dropped them! Restoring these onto `TextFieldHandle` makes accessible form validation (`aria-invalid="true"`, `aria-describedby` above-input hint + error) automatic across all projections. |
| **Upgraded `ActionHandle<I>`** | Auto-attach `guard: Computed<SimulationVerdict>` via `Chronicle.dryRun` | Eliminates manual `enabled: Signal<Boolean>` boolean drift and brings causal `aria-disabled="true"` + `aria-description` violation hints to every `:blok-primitives` `button`. |
| **Upgraded `ListHandle<T, ItemC>`** | Change `itemContract: (T) -> ItemC` to `(key: String, item: Signal<T>) -> ItemC` | Ensures in-place mutations to an item in a `KeyedListNode` reactively update `ItemC` handles via `KeyedSignal<T>` without remounting the DOM row. |

---

### 1.2 Necessary Control & Form Primitives (`:blok-primitives`)

| Primitive | Underlying Semantic HTML & ARIA | Contract Binding & Guarantees |
| :--- | :--- | :--- |
| **`form`** | `<form novalidate>` | Binds `FormHandle<I>` -> `Bound<FormHandle<I>>`. Intercepts native `submit` (`preventDefault()`), checks `FormHandle.guard`, dispatches `onSubmit()`, and routes focus to the first `aria-invalid="true"` field inside the form if blocked! |
| **`checkbox`** | `<label>` + `<input type="checkbox">` + optional hint/error (`aria-describedby`) | Binds `BooleanFieldHandle<I>` -> `Bound<BooleanFieldHandle<I>>`. Enforces `>= var(--blok-target-min)` hit area on the wrapping label/row so users never struggle to tap a 16px box. |
| **`switchToggle`** | `<button type="button" role="switch" aria-checked="...">` | Binds `BooleanFieldHandle<I>` -> `Bound<BooleanFieldHandle<I>>`. Distinct from `checkbox` for instant-effect settings toggles (WCAG/ARIA switch pattern). |
| **`textArea`** | `<label for>` + hint + `<textarea rows="...">` + error | Binds `TextFieldHandle<I>` -> `Bound<TextFieldHandle<I>>`. Supports `rows`, logical `min-block-size`, `resize: block`, and CSS `field-sizing: content` progressive enhancement with bounded `max-block-size`. |
| **`selectField`** | `<label for>` + hint + `<select>` + `<option>`s + error | Binds `ChoiceHandle<T, I>` -> `Bound<ChoiceHandle<T, I>>`. `choiceGroup` segmented buttons work great for 2–5 options, whereas 6–200 options (states, countries, models, timezones) require a native `<select>` dropdown. Same `ChoiceHandle`, different projection primitive! |
| **`link`** | `<a href="...">` | Binds `NavigationHandle<R, I>` -> `Bound<NavigationHandle<R, I>>` (or explicit external URL). Preserves Cmd/Ctrl+Click, middle-click, and SSR crawlability; sets `aria-current="page"` reactively when `isCurrent` is true; intercepts plain left-clicks for SPA `BlokRouter` + View Transition navigation. |
| **Typed `InputKind` on `textInput`** | `<input type="..." inputmode="...">` | Replace raw `inputType: String = "text"` on `textInput` with a closed enum (`Text`, `Search`, `Email`, `Password`, `Url`, `Tel`, `Number`, `Date`, `Time`) that automatically sets mobile `inputmode` and validates `AutocompleteToken` pairings. |

---

### 1.3 Necessary Structural, Landmark & Content Primitives (`:blok-primitives`)

To retire legacy V1 `SemanticNode`s while keeping **compile-time heading-rank safety**, `:blok-primitives` needs structural landmark and list primitives:

| Primitive | Underlying Semantic HTML & ARIA | Why It Is Mandatory |
| :--- | :--- | :--- |
| **Phantom-Typed `section`** | `<section aria-labelledby="...">` + automatic `<hN>` heading | Currently `TopologyScope.heading(level = 2)` takes an untyped `Int` clamped to `1..6`, relying on runtime `SemanticAuditor` to catch skipped levels. Bringing V1's phantom `HeadingLevel` progression (`H2` -> `H3` -> `H4` -> `H5` -> `H6`) directly onto `TopologyScope<H>` / `section(...)` gives `:blok-primitives` compile-time heading proofs and lets legacy `SectionNode` retire cleanly. |
| **`landmarkNav`, `aside`, `article`, `mainShell`** | `<nav aria-label="...">`, `<aside aria-label="...">`, `<article>`, `<header>`, `<main>`, `<footer>` | Every real multi-page website has primary navigation, secondary/breadcrumb `<nav>`s (which *must* carry distinct `aria-label`s when >1 `<nav>` exists—a great `SemanticAuditor` rule!), sidebars (`<aside>`), and `<article>` cards. |
| **`list` (`ul` / `ol`) & `descriptionList` (`dl`)** | `<ul>`/`<ol>` + `<li>`, and `<dl>` + `<dt>`/`<dd>` | Agents currently stack `<div>`s or `<p>`s for bullet lists and key-value metadata specs. Native `<ul>`/`<ol>` and `<dl>` give screen readers accurate item counts ("list, 5 items") and clean prose/documentation semantics. |
| **Semantic Table Primitives (`table`, `thead`, `tbody`, `tr`, `th`, `td`)** | `<table>`, `<caption>`, `<th scope="col"\|"row" aria-sort="...">`, `<td>` | Currently `:blok-components`'s `dataTable` fakes a table out of nested CSS `grid` `<div>`s—which strips native screen-reader table navigation (Ctrl+Alt+Arrows), row/column header announcements, and copy-paste into spreadsheets. Providing low-level semantic table primitives (paired with `keyed` `<tbody>` rows) fixes `dataTable` properly. |
| **`visuallyHidden` & `liveRegion`** | `<span class="visually-hidden">`, `<div role="status" aria-live="polite">` | Essential building blocks for screen-reader-only context inside custom composite components and dynamic async status announcements. |
| **`showWhen` (Reactive Conditional)** | Lazy-mounted conditional container (currently V1 `ConditionalNode`) | Expose `showWhen(id, condition: Signal<Boolean>, keepAlive: Boolean = false) { ... }` directly on `TopologyScope` in `:blok-primitives` (and support `ReadoutHandle<Boolean>` bindings) so conditional rendering is first-class without V1 `FlowScope`. |

---

## Part 2: Very Useful (Non-Mandatory) High-Leverage Primitives

These are not strict blockers for launching V2, yet adding them unlocks a noticeably richer tier of modern web applications without forcing teams into `:blok-kotlinx-html` or `SemanticIsland`:

| Primitive / Handle | What It Unlocks | Modern Web Implementation Notes |
| :--- | :--- | :--- |
| **`MultiChoiceHandle<T, I>` + `checkboxGroup`** | Multi-select tag filters, permission matrices, bulk row selection (`Select All` + `aria-checked="mixed"` indeterminate state). | Renders `<fieldset>` + `<legend>` + keyed checkbox options or toggle pills; binds `Signal<Set<T>>`. |
| **CSS Anchor-Positioned `popover` (`anchorId`)** | Dropdown menus, rich tooltips, and context popovers tethered directly to their invoker button without Popper.js / Floating UI! | Uses native CSS Anchor Positioning (`anchor-name: --blok-anchor-<id>`, `position-anchor`, `position-area: block-end span-inline-end`, `position-try-fallbacks: flip-block, flip-inline`) with automatic centered/inline fallback on older engines. |
| **`aspectBox` & `picture`** | CLS-free media containers (`aspect-ratio`), art-directed dark/light or responsive `<picture><source media="..."><img></picture>` hero assets. | Enforces `AltText` contract on the inner `<img>` and prevents Cumulative Layout Shift on slow connections. |
| **`inlineText` (`RichTextBuilder`)** | Paragraphs mixing plain text with inline `strong`, `em`, `code`, `kbd` (keyboard shortcuts!), `mark` (search highlight), and `link` without dropping to `rawHtml`. | Right now `TopologyScope.text(...)` only emits a single flat text node—meaning writing *"Press `Cmd+K` or visit [Settings](/settings)"* requires `rawHtml`. A tiny inline span DSL eliminates 80% of remaining `rawHtml` drops! |
| **`NumberFieldHandle<I>` (`Double` / `Long`) + `numberInput`** | Currency, percentages, quantities, and stepper inputs with locale-safe formatting and `min`/`max`/`step` invariant dry-runs. | Avoids string-parsing boilerplate in user `BlokStore`s while keeping invalid intermediate typing state separate from committed numeric `Cell`s. |
| **`FileDropHandle<I>` + `fileDropZone`** | File/JSON/image import flows (e.g., importing a `FlightRecorder` trace or uploading avatars/CSVs). | Metadata-only `SelectedFileMeta(name, mimeType, sizeBytes)` in `commonMain` so `ChaosExplorer` and `SimulatedGuard` can enforce file-type/size invariants headlessly on the JVM! |
| **`meter`** | Semantic scalar gauge (`<meter min max low high optimum value>`) distinct from task completion `<progress>`. | Ideal for quotas, disk/token saturation, password strength, and SLO health readouts with native browser semantics. |
| **`portal` / `stickyBox`** | Declarative sticky headers, sticky table columns, or sticky sidebars parameterized exclusively by `SurfaceLayer` (`Sticky`) and logical `inset-block-start` tokens. | Prevents raw `position: fixed/sticky` + magic `z-index: 9999` collisions across agent-authored components. |
