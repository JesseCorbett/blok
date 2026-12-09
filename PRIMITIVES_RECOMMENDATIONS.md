# `Blok` Primitives & Contract Handles Recommendations (`:blok-core` + `:blok-primitives`)

> **Status: Implemented & Shipped on `main` (Part 1 & Part 2 Complete)**
> All Part 1 mandatory and Part 2 high-leverage contract handles and primitives below have been implemented, KDoc-documented, and headlessly verified across `jvm`, `js`, and `wasmJs`. `:blok-core` now ships **13 `ContractHandle` types** (plus `combine(...)`, `Signal.map`, `AutocompleteToken`, `SelectedFileMeta`, and phantom `HeadingLevel` / `HeadingSectionScope`), and `:blok-primitives` ships **48 `TopologyScope` primitives** (plus scoped builders for `table`, `list`, `descriptionList`, `inlineText`, and `svg`). Try them interactively in [`docs/docs/gallery.html`](docs/docs/gallery.html).

## Key Takeaways

- **Role of `:blok-primitives`**: `:blok-primitives` is the **sole privileged DOM/CSS construction boundary** for the 90% user path. Every primitive enforces footgun-free logical CSS (no `overflow: hidden`, no raw `vw`/`vh`, automatic `min-inline-size: 0`), propagates `SurfaceContext` for APCA contrast verification, and returns compile-time `Bound<H>` receipts for interactive `BlokContract` handles.
- **Shipped Catalog (48 Primitives + 13 Handles)**:
  - *Contract Handles (`:blok-core`, 13 total)*: `ActionHandle`, `FormHandle`, `TextFieldHandle` (+ `AutocompleteToken`), `BooleanFieldHandle`, `NumberFieldHandle`, `RangeFieldHandle`, `ChoiceHandle`, `MultiChoiceHandle`, `NavigationHandle`, `FileDropHandle` (+ `SelectedFileMeta`), `OverlayHandle`, `ReadoutHandle`, `ListHandle`.
  - *Layout & Positioning Primitives (10)*: `surface`, `row`, `column`, `grid`, `subgrid`, `scrollBox`, `containerBox`, `divider`, `spacer`, `stickyBox`.
  - *Structural, Landmark, List & Semantic Table Primitives (11)*: phantom-typed `section` (`HeadingSectionScope.AtH1`–`AtH6`, `NextHeading`), `landmarkNav`, `aside`, `article`, `mainShell`, `list` (`ListScope.item` with `ariaCurrent`), `descriptionList` (`DescriptionListScope.entry`), `table` (`thead`, `tbody`, `tbodyKeyed`, `tfoot`, `tr`, `th`, `td`), `visuallyHidden`, `liveRegion`, `showWhen`.
  - *Content & Media Primitives (10)*: `heading`, `text`, `inlineText` (`RichTextBuilder`), `codeBlock`, `aspectBox`, `img`, `picture` (`PictureSource`), `video`, `meter`, `svg` (`SvgBuilder`).
  - *Handle-First Control & Overlay Primitives (17)*: `button` (+ `anchorId`, `accessibleLabel`), `form`, `textInput` (+ `InputKind`), `textArea`, `numberInput`, `rangeInput`, `checkbox`, `switchToggle`, `checkboxGroup`, `choiceGroup`, `selectField`, `link` (`LinkVariant`), `fileDropZone`, `dialog`, `popover` (+ `anchorId`), `disclosure`, `keyed`.

---

## Part 1: Necessary Additions (Mandatory for the 90% Web Goal) — **Complete**

### 1.1 Necessary New / Upgraded `BlokContract` Handles (`:blok-core`)

| Status | Handle | Shipped Signature & Location (`dev.blok.contract`) | Notes |
| :---: | :--- | :--- | :--- |
| `[x]` | **`BooleanFieldHandle<I>`** | `booleanField(id, checked: Signal<Boolean>, enabled = null, required = true, description = "", onToggle: (Boolean) -> I)` | Powers `checkbox`, `switchToggle`, and `settingToggleCard`. |
| `[x]` | **`NavigationHandle<out I>`** | `navigation(id, href: Signal<String>, isCurrent = constSignal(false), external = false, required = false, description = "", onNavigate: (() -> I)? = null)` | Powers crawlable `<a href>` `link`, `topNavBar`, `sideNav`, `breadcrumbs`, and `CtaTrigger.Link` with reactive `aria-current="page"` and SPA left-click interception. |
| `[x]` | **`FormHandle<I>`** | `form(id, dirty = constSignal(false), valid = constSignal(true), submitting = constSignal(false), autoGuard = true, showGuardHint = true, required = true, description = "", guard = null, onSubmit: () -> I)` | Auto-wired to `SimulatedGuard` via `Chronicle.dryRun`; powers `form` and `formCard`. |
| `[x]` | **Upgraded `TextFieldHandle<I>`** | `textField(id, value, enabled = null, error: Signal<String?> = constSignal(null), hint: String? = null, requiredField: Boolean = false, autocomplete: AutocompleteToken = AutocompleteToken.Off, required = true, description = "", onInput: (String) -> I)` | Restores reactive validation `error`, above-input `hint`, `requiredField`, and closed 19-value `@Serializable` `AutocompleteToken`. |
| `[x]` | **Upgraded `ActionHandle<I>`** | Auto-attaches `guard: Computed<SimulationVerdict>?` via `Chronicle.dryRun` when `autoGuard = true` (plus `additionalEnabled`, `pending`, `showGuardHint`). | Drives focus-preserving `aria-disabled="true"`, `aria-description`, `data-blok-impact`, `.blok-guard-hint`, and polite live-region announcements. |
| `[x]` | **Upgraded `ListHandle<T, ItemC>`** | `list(id, items, keyOf, required = true, description = "", itemContract: (key: String, item: Signal<T>) -> ItemC)` | Propagates in-place `KeyedSignal<T>` mutations into `ItemC` handles without remounting DOM rows. |

---

### 1.2 Necessary Control & Form Primitives (`:blok-primitives`)

| Status | Primitive | Underlying Semantic HTML & ARIA | Shipped Contract Binding & Guarantees |
| :---: | :--- | :--- | :--- |
| `[x]` | **`form`** | `<form novalidate>` with `data-dirty`, `data-valid`, `aria-busy` | Binds `FormHandle<I>` -> `Bound<FormHandle<I>>`. Intercepts native `submit`, enforces `FormHandle.guard`, announces blocked reasons, and focuses the first `[aria-invalid="true"]` control if blocked. |
| `[x]` | **`checkbox`** | `<label>` + `<input type="checkbox">` + optional `hint` / `error` (`aria-describedby`) | Binds `BooleanFieldHandle<I>` -> `Bound<BooleanFieldHandle<I>>`. Enforces `min-block-size: var(--blok-target-min, 36px)` on the wrapping `<label>`. |
| `[x]` | **`switchToggle`** | `<button type="button" role="switch" aria-checked="true\|false">` | Binds `BooleanFieldHandle<I>` -> `Bound<BooleanFieldHandle<I>>` for instant-effect settings toggles. |
| `[x]` | **`textArea`** | `<label for>` + `hint` + `<textarea rows="...">` + `error` | Binds `TextFieldHandle<I>` -> `Bound<TextFieldHandle<I>>`. Uses logical `resize: block`, `max-block-size: 24rem`, and full `aria-invalid` / `AutocompleteToken` support. |
| `[x]` | **`selectField`** | `<label for>` + `hint` + `<select>` + `<option>`s + `error` | Binds `ChoiceHandle<T, I>` -> `Bound<ChoiceHandle<T, I>>` (sharing the same handle as `choiceGroup`). |
| `[x]` | **`link`** | `<a href="...">` with `LinkVariant` (`Inline`, `Nav`, `Button`) | Binds `NavigationHandle<I>` -> `Bound<NavigationHandle<I>>`. Preserves Cmd/Ctrl+click & middle-click, sets `aria-current="page"` reactively, `rel="noopener noreferrer"` when `external`, and intercepts plain left-clicks for SPA routing. |
| `[x]` | **Typed `InputKind` on `textInput`** | `<input type="..." inputmode="...">` | Closed `InputKind` enum (`Text`, `Search`, `Email`, `Password`, `Url`, `Tel`, `Number`, `Date`, `Time`) with automatic mobile `inputmode` (plus deprecated raw `inputType: String` bridge for backward compatibility). |

---

### 1.3 Necessary Structural, Landmark & Content Primitives (`:blok-primitives`)

| Status | Primitive | Underlying Semantic HTML & ARIA | Shipped Guarantees |
| :---: | :--- | :--- | :--- |
| `[x]` | **Phantom-Typed `section`** | `<section aria-labelledby="$id.heading">` + automatic `<hN id="$id.heading">` | `HeadingLevel` (`H1`–`H6`), `NextHeading`, and `HeadingSectionScope.AtH1`–`AtH6` prove monotonic `H2 -> H3 -> H4 -> H5 -> H6` heading progression at compile time. |
| `[x]` | **`landmarkNav`, `aside`, `article`, `mainShell`** | `<nav aria-label>`, `<aside aria-label>`, `<article>`, `<header>`/`<main>`/`<footer>` (`100dvh`) | Enforces non-blank labels; `SemanticAuditor` enforces `a11y.single-main` and `a11y.nav-distinct-labels` whenever multiple `<nav>` landmarks exist. |
| `[x]` | **`list` (`ul` / `ol`) & `descriptionList` (`dl`)** | `<ul>`/`<ol>` + `<li>` (`ListScope.item` with `ariaCurrent: Signal<String?>?`), and `<dl>` + `<dt>`/`<dd>` (`DescriptionListScope.entry`) | Type-safe scoped builders prevent invalid list nesting and support responsive multi-column `<dl>` grids. |
| `[x]` | **Semantic Table Primitives (`table`, `thead`, `tbody`, `tbodyKeyed`, `tfoot`, `tr`, `th`, `td`)** | `<table>`, `<caption>`, `<th scope="col\|row\|colgroup\|rowgroup" aria-sort="...">`, `<td>` | Typed `TableScope`, `TableSectionScope`, `TableBodyScope`, `TableRowScope`, `TableHeaderScope`, `SortDirection`, `CellAlign`; `tbodyKeyed` binds `ListHandle` directly as an HTML5-valid `<tbody>` with per-row `ItemC` contract auditing. |
| `[x]` | **`visuallyHidden` & `liveRegion`** | `<span class="visually-hidden">`, `<div role="status\|alert" aria-live="polite\|assertive" aria-busy="...">` | Parameterized by `LivePoliteness` (`Polite`, `Assertive`), `atomic`, and reactive `busy: Signal<Boolean>?`. |
| `[x]` | **`showWhen` (Reactive Conditional)** | Backed by `ConditionalNode` (`keepAlive = false` lazy mount or `hidden` toggle) | First-class overloads for `Signal<Boolean>` and `ReadoutHandle<Boolean>` (returning `Bound<ReadoutHandle<Boolean>>`). |

---

## Part 2: Very Useful (Non-Mandatory) High-Leverage Primitives — **Complete**

| Status | Primitive / Handle | Shipped API & Highlights |
| :---: | :--- | :--- |
| `[x]` | **`MultiChoiceHandle<T, I>` + `checkboxGroup`** | `multiChoice(id, selected: Signal<Set<T>>, options, ...)` + `checkboxGroup(id, handle, label, showSelectAll = false, layout = Column)` with tri-state Select All (`aria-checked="mixed"` + DOM `indeterminate`). |
| `[x]` | **CSS Anchor-Positioned `popover` (`anchorId`)** | `button(..., anchorId = "...")` emits `anchor-name: --blok-anchor-<id>`; `popover(..., anchorId = "...")` emits `position-anchor: --blok-anchor-<id>` with safe top-layer fallback. |
| `[x]` | **`aspectBox` & `picture`** | `aspectBox(id, ratio = "16 / 9")` (`overflow: clip`, never `overflow: hidden`) and `picture(id, sources: List<PictureSource>, fallbackSrc, alt: AltText, widthPx, heightPx)` with mandatory `AltText` and CLS prevention. |
| `[x]` | **`inlineText` (`RichTextBuilder`)** | `inlineText(id, emphasis, tone, tag) { text(...); strong(...); em(...); code(...); kbd(...); mark(...); externalLink(label, href, openInNewTab) }` with safe URL scheme validation (`https://`, `http://`, `mailto:`). |
| `[x]` | **`NumberFieldHandle<I>` + `numberInput`** | `numberField(id, value: Signal<Double>, min, max, step, error, hint)` + `numberInput(id, handle, label, placeholder, unitSuffix)` with disambiguated `−`/`+` steppers, clamping, and intermediate-typing resilience. |
| `[x]` | **`FileDropHandle<I>` + `fileDropZone`** | `fileDrop(id, selectedFiles: Signal<List<SelectedFileMeta>>, accept, multiple, maxBytes, error)` + `fileDropZone(id, handle, label, hint)` using `@Serializable` `SelectedFileMeta(name, mimeType, sizeBytes)` for headless JVM invariant verification. |
| `[x]` | **`meter`** | `meter(id, value: Signal<Double>, min, max, low, high, optimum, label: Signal<String>, valueText: Signal<String?>)` | Emitting semantic `<meter>` + `<label for>` + reactive `aria-valuetext`. |
| `[x]` | **`stickyBox`** | `stickyBox(id, insetBlockStart = Space.None, layer = SurfaceLayer.Sticky, tone = null)` deriving `z-index` exclusively from `SurfaceLayer.zRank` with logical `inset-block-start`. |
