# `Blok` Zero-Privilege Components Recommendations (`:blok-components`)

## Key Takeaways

- **The Zero-Privilege Rule**: Every component in `:blok-components` must remain **100% zero-privilege**—built strictly out of `:blok-primitives`, `BlokContract` handles, and `ThemeSpec` / `StyleModifier` tokens, with **zero** custom `SemanticNode` variants in `:blok-core` and **zero** special-case branches in `HtmlRenderer`, `SurgicalDomMount`, or `SemanticAuditor`.
- **Why This Matters for Users & Coding Agents**:
  1. Any component shipped in `:blok-components` serves as living proof (and copy-pasteable reference code) that end users can build equally rich domain components in their own repositories.
  2. Coding agents compose full pages dramatically faster—and produce 5x smaller, easier-to-review PR diffs—when common patterns (page shells, navbars, tabs, form fields with validation, confirm modals, sortable tables, empty states, pagination) exist as one-call contract-bound components.
- **What Already Exists Today (10 Components)**:
  - *Data Display*: `statusBadge`, `metricCard`, `progressBar`, `statStrip`, `dataTable`.
  - *Workflow*: `workstreamCard`, `commandBar`.
  - *Feedback & Mobile/Disclosure*: `alertBanner`, `bottomActionBar`, `accordionGroup`.

---

## Part 1: Necessary Components (Mandatory for the 90% Website Goal)

To let an agent assemble almost any standard web application (SaaS apps, docs portals, admin tools, creator dashboards, e-commerce/catalog views, settings consoles) out of `:blok-components` + `:blok-primitives` without inventing ad-hoc layout chrome every time, the following zero-privilege components are essential:

### 1.1 Application Shells & Navigation

| Component | Composed From (`:blok-primitives` & Handles) | Why It Is Mandatory |
| :--- | :--- | :--- |
| **`appShell`** | `surface`, `grid` / `column`, `landmarkNav`, `containerBox` | Nearly every web app starts with one of three outer shells: **Top-Nav + Centered Main**, **Collapsible Sidebar + Fluid Main**, or **Split Master-Detail**. Providing a responsive container-query `appShell` keeps agents from hand-rolling brittle outer page grids on every screen. |
| **`topNavBar` & `sideNav`** | `landmarkNav`, `row`/`column`, `link` (`NavigationHandle`) or `choiceGroup` (`ChoiceHandle<Route, I>`) | Standardizes active route highlighting (`aria-current="page"`), brand slot, skip-link compatibility, and responsive mobile drawer collapse (`dialog` / `OverlayHandle` on narrow containers). |
| **`tabs`** | `row` (`role="tablist"`), `button` (`role="tab"`, `aria-selected`), `surface` (`role="tabpanel"`) bound to `ChoiceHandle<T, I>` | Tabs are ubiquitous across dashboards, settings, and documentation. Using `ChoiceHandle<TabId, I>` makes active tab state addressable in `Chronicle`, routable via URL query/path, and auditable across all tab panels by `SemanticAuditor`! |
| **`breadcrumbs`** | `landmarkNav(ariaLabel = "Breadcrumb")`, `list(ordered = true)`, `link` (`NavigationHandle`) | Essential hierarchy orientation for multi-level apps, wikis, and entity detail pages (`aria-current="page"` on the trailing item). |

---

### 1.2 Forms, Validation & Destructive Confirmation

| Component | Composed From (`:blok-primitives` & Handles) | Why It Is Mandatory |
| :--- | :--- | :--- |
| **`formCard` / `formSection`** | `form` (`FormHandle`), `surface`, `section`, `column`, `divider`, `button` (submit + optional cancel) | Gives agents a canonical pattern for structured settings and creation forms: grouped fields with title/description, summary validation `alertBanner` when blocked, `aria-busy` pending state on submit, and `SimulatedGuard` hint below the submit CTA. |
| **`confirmDialog`** | `dialog` (`OverlayHandle`), `heading`, `text`, `alertBanner` (optional impact preview), `row`, `button` (`Secondary` cancel + `Danger`/`Primary` confirm `ActionHandle`) | Destructive or high-consequence actions (deleting resources, revoking tokens, rolling back production) always need a modal confirmation pattern. Even better: `confirmDialog` can display `confirmHandle.guard`'s **`predictedDeltas` summary** right inside the modal so users see exact blast radius before confirming! |
| **`fieldRow` / `settingToggleCard`** | `surface`, `row` (`Justify.Between`), `column` (`heading`/`text` description), `switchToggle` (`BooleanFieldHandle`) or `selectField` (`ChoiceHandle`) | The universal SaaS settings row (title + 1-line explanation on the start side, `switchToggle` or `selectField` on the end side, stacking cleanly on narrow containers). |

---

### 1.3 Upgrades to Existing `dataTable` + Collection Controls

| Component | Required Upgrade / Composition | Why It Is Mandatory |
| :--- | :--- | :--- |
| **Upgrade `dataTable` to Real `<table>` + Interactive Cells** | Refactor `dataTable` off nested CSS `grid` `<div>`s onto real semantic `table`/`thead`/`tbody`/`tr`/`th`/`td` primitives; support sortable column headers (`ChoiceHandle<SortCol, I>` -> `aria-sort="ascending"\|"descending"`), per-row `ItemC : BlokContract` action/badge slots (not just `(T) -> String` plain text!), and empty-state slot. | Real app tables almost always need a status badge column, a link column, and a row-actions button column—plus genuine screen-reader `<table>` semantics. |
| **`paginationBar`** | `landmarkNav(ariaLabel = "Pagination")`, `row`, `text` (`ReadoutHandle` *"Showing 1–25 of 340"*), `button` (`Prev` / `Next` `ActionHandle`s auto-guarded by page bounds!) + optional page-size `selectField` (`ChoiceHandle<Int, I>`). | Any collection larger than ~50 items needs pagination or "Load More" controls governed by `Chronicle` state. |
| **`emptyState`** | `surface`, `column(align = Center)`, decorative `svg` icon slot, `heading`, `text`, optional primary CTA `button` (`ActionHandle`). | Replaces bare `"No items."` strings with an intentional, actionable zero-data view (e.g., *"No workstreams match 'foo'"* + *"Clear Filters"* button bound to a contract handle). |

---

### 1.4 Async Feedback & Transient States

| Component | Composed From (`:blok-primitives` & Handles) | Why It Is Mandatory |
| :--- | :--- | :--- |
| **`toastStack` / `notificationRegion`** | `liveRegion`, `keyed` (`ListHandle<ToastItem, ToastContract>`), `surface` (`SurfaceLayer.Overlay`), `text`, dismiss `button` (`ActionHandle`) | Post-commit async `EffectRuntime` completions and failures need a non-blocking, accessible notification pattern where toasts live explicitly in `Chronicle` state (making them deterministic in `AsyncChaosDriver` and `ScenarioRunner`!). |
| **`loadingState` / `skeletonCard`** | `surface`, `column`, `liveRegion` (`aria-busy="true"`), reduced-motion-safe pulse tokens | Clean visual placeholder while initial async `EffectRuntime` fetches are in flight on client routes. |
| **`menuPopover` (Dropdown Action Menu)** | `button` invoker + `popover` (`OverlayHandle`), `column`, menu action `button`s (`ActionHandle`) | Essential for row-level `"More actions"` (`⋯`) menus and user profile menus without dropping to JS dropdown libraries. |

---

## Part 2: Very Useful (Non-Mandatory) High-Leverage Components

Once Part 1 is in place, these zero-privilege components are tremendous force multipliers for common product archetypes (marketing pages, docs/wikis, analytics dashboards, multi-step wizards) while keeping `:blok-components` lean and domain-agnostic:

| Component | Archetypes Unlocked | Composition Notes |
| :--- | :--- | :--- |
| **Move `workstreamCard` -> Showcase (or generalize to `actionCard` / `entityCard`)** | General SaaS & Catalog UIs | Naming note: `workstreamCard` in `:blok-components` leaks `Aegis` showcase domain naming into the generic component library! Renaming/generalizing it to `entityCard` or `taskCard` (header + badge + body slot + optional progress + footer actions) makes `:blok-components` cleanly domain-neutral. |
| **`descriptionCard` / `keyValueGrid`** | Entity detail pages, receipts, audit summaries, user profiles | Built on `<dl>` / `<dt>` / `<dd>` primitives with responsive 1-to-2 column container queries and optional "Copy" `ActionHandle` buttons. |
| **`stepper` / `wizardHeader`** | Multi-step onboarding, checkout, release/deployment pipelines | Renders `<ol>` step indicators (`complete`, `current` with `aria-current="step"`, `upcoming`, `blocked` via `SimulatedGuard`!) bound to a `ChoiceHandle<Step, I>` or `ReadoutHandle<Step>`. |
| **`commandPalette` (`Cmd+K` Modal)** | Power-user SaaS & developer tools | Composes `dialog` (`OverlayHandle`) + `textInput` (`TextFieldHandle` search) + `keyed` filtered results list (`ListHandle` with `ActionHandle` per command). Gives every Blok app a keyboard-driven command palette in ~40 lines of zero-privilege Kotlin! |
| **`heroSection`, `featureGrid` & `pricingTierCard`** | Marketing, landing pages & open-source docs sites | Demonstrates that `Blok` + `ThemeSpec` isn't just for internal admin panels—agents can assemble crisp public product landing pages with verified APCA typography and zero layout shift. |
| **`timelineFeed` / `activityLog`** | Audit trails, comment threads, version histories, deployment logs | Ordered `<ol>` vertical track with semantic timestamps (`<time datetime="...">`), actor badges, and causal diff snippets. |
| **`filterChipBar`** | Faceted search, e-commerce & issue trackers | Active filter pills with one-click remove `ActionHandle`s + `"Clear all"` trigger, wrapping cleanly with logical flex gaps. |
| **`sparkline` & `barList` (Pure SVG Components)** | Lightweight dashboard analytics without `SemanticIsland`! | Because `:blok-primitives` already ships a reactive `svg` builder (`path`, `polyline`, `rect`, `linearGradient`) with `SurfaceContext` tokens, `:blok-components` can ship accessible, zero-JS-library SVG `sparkline`, `barList`, and `donutMeter` components that render identically in JVM SSR and hydrate surgically! |
| **`splitPane` / `drawerSheet`** | Side-by-side detail inspectors, mobile slide-over filter sheets | Responsive `<dialog>` sheet anchored to `inset-inline-end` on desktop and bottom sheet on mobile (`100dvh`-safe). |
