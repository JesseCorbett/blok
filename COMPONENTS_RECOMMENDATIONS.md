# `Blok` Zero-Privilege Components Recommendations (`:blok-components`)

> **Status: Implemented & Shipped on `main` (Part 1 & Part 2 Complete)**
> All Part 1 mandatory and Part 2 high-leverage zero-privilege components below have been implemented, KDoc-documented, and headlessly verified across `jvm`, `js`, and `wasmJs`. `:blok-components` now ships **44 zero-privilege components** built strictly atop public `:blok-primitives` and `BlokContract` APIs with **zero `@OptIn(BlokInternal::class)` usages** across the entire module. Try them live in [`docs/docs/gallery.html`](docs/docs/gallery.html).

## Key Takeaways

- **The Zero-Privilege Rule (100% Enforced)**: Every component in `:blok-components` is **100% zero-privilege**—built strictly out of public `:blok-primitives`, `BlokContract` handles, `Signal.map`/`combine`/`asSignal`, `dev.blok.components.builder` (`ComponentTones`, `ComponentActions`, `ComponentChrome`), and `ThemeSpec`/`StyleModifier` tokens, with **zero** custom `SemanticNode` variants, **zero** `BlokInternal` imports, and **zero** special-case branches in `HtmlRenderer`, `SurgicalDomMount`, or `SemanticAuditor`. All leaf/presentation parameters are Signal-first (`Signal<T>`), eliminating stale snapshot bugs by construction.
- **Shipped Catalog (44 Zero-Privilege Components)**:
  - *Shells & Navigation (6)*: `appShell`, `topNavBar`, `sideNav`, `tabs`, `breadcrumbs`, `bottomActionBar`.
  - *Forms, Validation, Settings & Overlays (8)*: `formCard`, `formSection`, `confirmDialog`, `fieldRow`, `settingToggleCard`, `menuPopover`, `commandPalette`, `drawerSheet`.
  - *Data Display & Collections (14)*: `statusBadge`, `metricCard`, `progressBar`, `statStrip`, `dataTable`, `paginationBar`, `emptyState`, `filterChipBar`, `keyValueGrid`, `descriptionCard`, `stepper`, `wizardHeader`, `timelineFeed`, `activityLog`.
  - *Workflow, Split Layouts & Feedback (10)*: `entityCard`, `workstreamCard`, `commandBar`, `splitPane`, `alertBanner`, `toastStack`, `notificationRegion`, `loadingState`, `skeletonCard`, `accordionGroup`.
  - *Pure-SVG Analytics & Marketing (6)*: `sparkline`, `barList`, `donutMeter`, `heroSection`, `featureGrid`, `pricingTierCard`.

---

## Part 1: Necessary Components (Mandatory for the 90% Website Goal) — **Complete**

### 1.1 Application Shells & Navigation

| Status | Component | Shipped API & Composition (`dev.blok.components`) |
| :---: | :--- | :--- |
| `[x]` | **`appShell`** | `appShell(id, layout: AppShellLayout, header, sidebar, sidebarLabel, sidebarOpen, detail, detailLabel, footer, maxContentInlineSize, sidebarWidth, detailMinTrack, containerName, main)` supporting `TopNav`, `CollapsibleSidebar`, and `SplitMasterDetail` over `mainShell`, `containerBox`, `grid`, `aside`, and `showWhen(keepAlive = true)`. |
| `[x]` | **`topNavBar` & `sideNav`** | Both ship `List<NavLinkItem<I>>` and `ChoiceHandle<T, I>` overloads with optional `brand`, `actions`, and responsive `mobileDrawer: OverlayHandle<I>?` (`dialog`), using distinct default `<nav>` labels (`"Primary navigation"` vs `"Sidebar navigation"`). |
| `[x]` | **`tabs`** | `tabs(id, handle: ChoiceHandle<T, I>, label, keepAlive, panelTone, renderPanel)` and `panels: Map<T, TopologyScope.() -> Unit>` overload composing `choiceGroup` + `showWhen` + `surface`. |
| `[x]` | **`breadcrumbs`** | `breadcrumbs(id, items: List<BreadcrumbItem<I>>, ariaLabel = "Breadcrumb", separator = "/")` composing `landmarkNav`, ordered `list`, `link`, and `visuallyHidden("Current page")`. |

---

### 1.2 Forms, Validation & Destructive Confirmation

| Status | Component | Shipped API & Composition (`dev.blok.components`) |
| :---: | :--- | :--- |
| `[x]` | **`formCard` & `formSection`** | `formCard(id, handle: FormHandle<I>, title, description, submitAction, submitLabel, submittingLabel, cancelAction, showValidationSummary, validationError, content: HeadingSectionScope.AtH2.() -> Unit)` + `formSection` respecting phantom `HeadingSectionScope` automatically and surfacing blocked `SimulatedGuard` reasons via `alertBanner`. |
| `[x]` | **`confirmDialog`** | `confirmDialog(id, overlay: OverlayHandle<I>, title, message, confirmAction, confirmLabel, cancelAction, cancelLabel, destructive = true, showImpactPreview = true, extraContent)` rendering `confirmAction.guard` predicted-impact (`SimulationVerdict.Allowed.summary`) and blocked-guard `alertBanner`s inside native `dialog`. |
| `[x]` | **`fieldRow` & `settingToggleCard`** | `fieldRow` (slot overload + `ChoiceHandle` `selectField` overload) and `settingToggleCard(id, title, handle: BooleanFieldHandle<I>, description, toggleLabel, hint)` composing `surface`, `row(Between)`, and `switchToggle`. |

---

### 1.3 Upgrades to `dataTable` + Collection Controls

| Status | Component | Shipped API & Composition (`dev.blok.components`) |
| :---: | :--- | :--- |
| `[x]` | **Upgraded Semantic `dataTable`** | Refactored onto real `:blok-primitives` `table`, `thead`, `tbodyKeyed`, `tr`, `th`, `td` with `DataTableColumn<T, ItemC>` (`.text`, `.reactiveText`, `.custom`), sortable `sortHandle: ChoiceHandle<SortCol, I>` + `sortDirection` reactive `aria-sort` (via `combine`), `emptyContent`, automatic `scrollBox` when `> 3` columns, and full backward-compatible `DataColumn<T>` overload. |
| `[x]` | **`paginationBar`** | `paginationBar` (`ReadoutHandle` & `Signal<String>` overloads) inside `landmarkNav(ariaLabel = "Pagination")` with auto-guarded `prevAction`/`nextAction` buttons and optional `pageSizeHandle: ChoiceHandle<Int, I>?` (`selectField`). |
| `[x]` | **`emptyState`** | `emptyState` (reactive, static, and non-generic overloads) with centered `column`, optional decorative `icon` slot, `heading`, `description`, and optional primary/secondary `ActionHandle` CTAs. |

---

### 1.4 Async Feedback & Transient States

| Status | Component | Shipped API & Composition (`dev.blok.components`) |
| :---: | :--- | :--- |
| `[x]` | **`toastStack` & `notificationRegion`** | `ToastTone`, `ToastItem`, `ToastItemContract<I>` (`dismiss` + optional `action`), `toastStack(id, handle: ListHandle<ToastItem, ToastItemContract<I>>)` and `notificationRegion` composed from `liveRegion` + `keyed` + `SurfaceLayer.Overlay` for deterministic `AsyncChaosDriver` testing. |
| `[x]` | **`loadingState` & `skeletonCard`** | Reduced-motion-safe `liveRegion(busy = ...)` placeholders using surface tokens, `visuallyHidden`, and decorative SVG indicator with zero layout shift. |
| `[x]` | **`menuPopover`** | `MenuActionItem<I>` + `menuPopover(id, overlay, triggerAction, triggerLabel, items, menuLabel, anchorId)` tethering trigger `button(anchorId)` to CSS Anchor-Positioned `popover(id = "pop.$id", anchorId)`. |

---

## Part 2: Very Useful (Non-Mandatory) High-Leverage Components — **Complete**

| Status | Component | Shipped API & Composition (`dev.blok.components`) |
| :---: | :--- | :--- |
| `[x]` | **`entityCard` (`workstreamCard` delegates)** | `entityCard` (with optional `action: ActionSpec<I>?` and custom `body`/`footer` slots) over Signal-first `title`/`subtitle`/`statusLabel`/`progress` and `dev.blok.components.builder.cardFrame`; `workstreamCard` delegates cleanly to `entityCard` for full backward compatibility. |
| `[x]` | **`descriptionCard` & `keyValueGrid`** | `KeyValueItem` (`.text`, `.copyable`, custom `content` — Signal-first labels/values), `keyValueGrid`, and `descriptionCard` built on `containerBox` + semantic `descriptionList` (`<dl>/<dt>/<dd>`) with disambiguated Copy buttons. |
| `[x]` | **`stepper` & `wizardHeader`** | `StepStatus` (`Complete`, `Current`, `Upcoming`, `Blocked`), `StepItem`, `stepper` & `wizardHeader` (`ChoiceHandle` & `ReadoutHandle` overloads) emitting `<ol>` with reactive `aria-current="step"` on the active `<li>`, status badges, and `visuallyHidden("Current step")`. |
| `[x]` | **`commandPalette` (`Cmd+K` Modal)** | `CommandItem`, `CommandItemContract<I>`, `commandPalette(id, overlayHandle, searchHandle, resultsHandle, shortcutHint = "Cmd+K")` composing `dialog` + `textInput(InputKind.Search)` + `scrollBox` + `keyed` with `<kbd>` shortcut caps. |
| `[x]` | **`heroSection`, `featureGrid` & `pricingTierCard`** | `CtaTrigger` (`Action` / `Link`), `heroSection`, `FeatureItem` + `featureGrid`, and `PricingTier` + `pricingTierCard` for APCA-verified landing and pricing pages. |
| `[x]` | **`timelineFeed` & `activityLog`** | `TimelineEntry` + `timelineFeed` / `activityLog` emitting ordered `<ol>` audit trails with decorative dot SVG, actor `statusBadge`, semantic `<time>`, detail copy, and `codeBlock` diff snippets. |
| `[x]` | **`filterChipBar`** | `FilterChip<I>` + `filterChipBar` (static list and reactive `ListHandle` overloads) with disambiguated `Remove <label>` buttons and optional `Clear all` trigger. |
| `[x]` | **`sparkline`, `barList` & `donutMeter` (Pure SVG)** | Zero-JS pure-SVG `sparkline` (`linearGradient` area `path` + `polyline`), `BarListItem` + `barList`, and `donutMeter` (`stroke-dasharray`/`stroke-dashoffset` + centered `svgText`) rendering identically in JVM SSR and surgical hydration. |
| `[x]` | **`splitPane` & `drawerSheet`** | `splitPane` (`containerBox` + `RepeatAutoFit` `<section>` + toggleable `<aside>`) and `DrawerPlacement` (`End`, `Start`, `Bottom`) + `drawerSheet` (`dialog` + named container + `72dvh`-safe `scrollBox`). |
