# GAP-002: Contract-Level Keyboard Shortcuts, Escape Cascades & Roving Tabindex

| Field | Value |
| :--- | :--- |
| **ID** | `GAP-002` (formerly `GAP-C2` / `SHELL-GAP-10` / `EDITOR-GAP-4`) |
| **Status** | Open |
| **Severity / Priority** | High (P1) — WAI-ARIA Authoring Practices compliance & keyboard-first UX |
| **Estimated Effort** | Medium–Large (5–7 engineering days) |
| **Affected Modules** | `:blok-core`, `:blok-primitives`, `:blok-runtime` |
| **Source** | Mochi Notes UI Stress Test |

---

## 1. Problem Statement & Concrete Stress-Test Evidence

Accessible web applications require two structured keyboard interaction patterns beyond basic `Tab` + `Enter`/`Space` activation:

1. **Prioritized Global / Scoped Keyboard Shortcuts (especially `Escape` cascades)**:
   In `stress-test/reference-notes/app.js:1616-1635`, a document-level `keydown` handler enforces a deterministic dismissal cascade on `Escape`:
   - Priority 1: If the delete confirmation modal is open (`!el.deleteModalBackdrop.hidden`), close the modal and restore focus.
   - Priority 2: Else if the mobile navigation drawer is open (`state.isDrawerOpen`), close the drawer and focus `#mobile-menu-btn`.
   - Priority 3: Else if `#search-input` is focused and non-empty, clear the search query.
   Beyond Mochi Notes, productivity apps routinely bind scoped shortcuts such as `Cmd/Ctrl+K` (command bar), `N` / `Cmd+N` (new item when not typing in an input), and `/` (focus search).

2. **WAI-ARIA Roving Tabindex & Arrow-Key Navigation for Composite Widgets**:
   In `stress-test/reference-notes/app.js:1428-1442`, `#color-swatch-picker` (`role="radiogroup"`) listens for `ArrowLeft` and `ArrowRight`, computes `(idx + delta + COLORS.length) % COLORS.length`, updates the selected note color, and focuses the newly active `role="radio"` swatch. Per WAI-ARIA Authoring Practices for `radiogroup`, `tablist`, `toolbar`, `listbox`, and `menu`, only the active option should carry `tabindex="0"` while inactive siblings carry `tabindex="-1"`, and `ArrowLeft`/`ArrowRight`/`ArrowUp`/`ArrowDown`/`Home`/`End` should rove focus (and optionally follow selection).

In the Blok clone (`stress-test/blok-notes-clone/`):
- `MochiAppView.kt:138` uses native `<dialog>` for `#delete-modal`, which gives built-in `Escape` dismissal for Priority 1 only. Pressing `Escape` while the mobile drawer (`SidebarPanel.kt`) is open or while `#search-input` (`NoteListPanel.kt:350`) is focused does nothing.
- `NoteEditorPanel.kt:587-599` renders `swatchPicker(id = "color-swatch-picker", handle = contract.editorColor, ...)` with `role="radiogroup"` and `role="radio"`, but all 6 swatches sit in the flat Tab order with no `ArrowLeft`/`ArrowRight` cycling or roving `tabindex="0" / "-1"`.

---

## 2. Current Blok Capabilities & Architectural Constraints

Blok currently supports only three narrow, control-local keyboard hooks in `PrimitiveElementNode` (`blok-core/src/commonMain/kotlin/dev/blok/topology/PrimitiveNodes.kt`) and `SurgicalDomMount` (`blok-runtime/src/webMain/kotlin/dev/blok/runtime/browser/SurgicalDomMount.kt`):

- **Clickable surfaces (`Enter` / `Space`)**: `PrimitiveElementNode.activateOnEnterOrSpace` (`PrimitiveNodes.kt:72`, `SurgicalDomMount.kt:1906-1915`) wires `keydown` for `Enter` and `" "` on `interactiveSurface`.
- **Single-line input `Enter` submit**: `textInput(..., onEnterAction: ActionHandle<*>?)` (`ControlPrimitives.kt:593-706`) binds `PrimitiveElementNode.onEnter` (`SurgicalDomMount.kt:1924-1935`), registering the secondary handle ID in `secondaryBoundHandleIds` so `SemanticAuditor` accounts for it bijectively.
- **Native `<dialog>` `Escape`**: Handled natively by the browser via `dom.showModal(domEl)` (`SurgicalDomMount.kt:1842`) and the `<dialog>` `cancel` event.
- **What is missing**:
  - `BlokContract` (`blok-core/src/commonMain/kotlin/dev/blok/contract/BlokContract.kt`) has no `KeyBinding` / `ShortcutSpec` or `Escape` cascade declaration tied to `ActionHandle` / `OverlayHandle`.
  - `swatchPicker` (`ControlPrimitives.kt:2150-2235`) and `choiceGroup` emit plain `<button role="radio">` / `<button aria-pressed>` nodes without roving `tabindex` (`0` vs `-1`) or `ArrowLeft`/`ArrowRight`/`Home`/`End` handlers.
  - `SurgicalDomMount` has no single managed document-level `keydown` dispatcher that respects input-focus suppression (ignoring bare letter shortcuts while typing in `<input>`/`<textarea>`/`[contenteditable]`), active modal/top-layer priority, or `ActionHandle` `SimulatedGuard` checks.
  - `SemanticAuditor` (`blok-core/src/commonMain/kotlin/dev/blok/spec/SemanticAuditor.kt`) has no rules detecting conflicting shortcut chords or validating `radiogroup`/`tablist` roving-tabindex compliance.

---

## 3. Why Deferred (Guardrails Preserved)

We did not attach raw `document.addEventListener("keydown", ...)` callbacks in `stress-test/blok-notes-clone/src/jsMain/kotlin/dev/blok/notes/Main.kt` because doing so violates core Blok invariants (`AGENTS.md` §1 & §4):

1. **Bijective Contract Accounting**: Every keyboard-triggered action MUST bind to a declared `ActionHandle` (or `ChoiceHandle` / `OverlayHandle`) so `SimulatedGuard`, `AutoIntentCatalogBuilder`, `SemanticAuditor`, and MCP `dispatch_intent` know it exists, respect its `DomainInvariant` guards, and announce blocked reasons accessibly. Ad-hoc JS listeners bypass contract accounting and can fire intents that are guarded in the UI.
2. **Conflict & Priority Safety**: Uncoordinated global listeners cause silent shortcut collisions (e.g., two views binding `Escape` or `Cmd+K` simultaneously) and accidentally swallow typing inside text fields. Shortcut precedence must be modeled structurally in the Semantic IR and audited statically by `SemanticAuditor`.
3. **Headless Verifiability**: Keyboard shortcuts and roving-tabindex navigation should be testable in `commonTest` on JVM (via `SemanticAuditor` and simulated key events on `BlokSession`) rather than only discoverable in browser manual testing.
4. **Zero-Privilege Components**: Composite components in `:blok-components` (tabs, menus, command bars, toolbars) must inherit roving tabindex and scoped shortcuts purely from `:blok-core` / `:blok-primitives` contracts without renderer special-cases.

---

## 4. Proposed Design & Idiomatic API Sketch

Split the capability into two clean, composable pieces in `:blok-core`, `:blok-primitives`, and `:blok-runtime`:

### 4.1 Contract-Bound Keyboard Shortcuts & Escape Cascades (`:blok-core`, `:blok-runtime`)

```kotlin
// dev.blok.contract.KeyBinding
enum class KeyModifier { Meta, Ctrl, Alt, Shift, Primary /* Meta on macOS, Ctrl elsewhere */ }

enum class ShortcutScope {
    /** Fires anywhere on the document unless suppressed by editable-input guard. */
    Global,
    /** Fires only when focus is inside the owning topology subtree. */
    Subtree,
    /** Fires only when the owning control itself has focus (e.g. Escape inside search input). */
    FocusedControl,
}

data class KeyChord(
    val key: String, // Normalized W3C KeyboardEvent.key ("Escape", "k", "ArrowRight", "/")
    val modifiers: Set<KeyModifier> = emptySet(),
    val allowInEditable: Boolean = (key == "Escape"),
)

data class ShortcutBinding(
    val chord: KeyChord,
    val handle: ActionHandle<*>,
    val scope: ShortcutScope = ShortcutScope.Global,
    /** Higher priority runs first; first enabled/active guard wins and stops cascade. */
    val priority: Int = 0,
    val description: String = "",
)
```

Topology DSL attachment (`TopologyScope` in `:blok-core`):

```kotlin
// Scoped or document-level shortcut declaration bound to existing ActionHandles:
keyboardShortcuts(
    ShortcutBinding(
        chord = KeyChord("Escape"),
        handle = contract.closeDrawer,
        scope = ShortcutScope.Global,
        priority = 50, // Automatically below open native <dialog> top-layer (priority 100)
        description = "Close navigation drawer",
    ),
    ShortcutBinding(
        chord = KeyChord("Escape", allowInEditable = true),
        handle = contract.clearSearch,
        scope = ShortcutScope.FocusedControl, // attached to search-input subtree
        priority = 10,
        description = "Clear active search query",
    ),
)
```

Runtime execution in `SurgicalDomMount`:
- Installs **one** managed `keydown` listener per mounted root (disposed cleanly on unmount).
- Collects active `ShortcutBinding`s from the mounted semantic tree, sorts by `(topLayerActive, scopeSpecificity, priority)` descending.
- Evaluates each candidate's `ActionHandle.enabled` / `SimulatedGuard` inside `Chronicle.readNow`; if `allowInEditable == false` and `event.target` is an `<input>`, `<textarea>`, `<select>`, or `isContentEditable`, skips it.
- Dispatches the **first** active, enabled binding (preventing default & stopping the cascade). Native open `<dialog>` elements remain highest priority so browser top-layer `Escape` never conflicts.

### 4.2 Roving Tabindex Primitive Behavior (`:blok-core`, `:blok-primitives`, `:blok-runtime`)

Add a declarative `RovingFocusConfig` on container `PrimitiveElementNode`s (`radiogroup`, `tablist`, `toolbar`, `listbox`):

```kotlin
// dev.blok.topology.RovingFocusConfig
enum class RovingOrientation { Horizontal, Vertical, Both }

data class RovingFocusConfig(
    val orientation: RovingOrientation = RovingOrientation.Horizontal,
    val wrap: Boolean = true,
    /** When true (WAI-ARIA radiogroup), arrow navigation also activates/selects the focused item. */
    val selectionFollowsFocus: Boolean = true,
    val supportHomeEnd: Boolean = true,
)
```

- **`swatchPicker` (`ControlPrimitives.kt:2150`)** & **`choiceGroup`**:
  - Set `rovingFocus = RovingFocusConfig(orientation = Horizontal, wrap = true, selectionFollowsFocus = true)` on the `role="radiogroup"` container.
  - Dynamically bind `"tabindex"` on each `role="radio"` swatch: `"0"` for the active option (or first non-disabled option if none selected), `"-1"` for all others.
- **`SurgicalDomMount`**:
  - Handles `ArrowLeft`/`ArrowRight`/`ArrowUp`/`ArrowDown`/`Home`/`End` inside any container carrying `rovingFocus` (respecting `dir="rtl"` for logical horizontal direction).
  - Skips `disabled` / `aria-disabled="true"` siblings, moves DOM focus via `.focus()`, and when `selectionFollowsFocus = true`, triggers the target item's `onClick` intent dispatch (integrating cleanly with `GAP-001`'s focus engine).

---

## 5. Acceptance & Verification Criteria

1. **`SemanticAuditor` Rules**:
   - `keyboard.shortcut-conflict`: Error if two active `ShortcutBinding`s share the same `(KeyChord, ShortcutScope, priority)` with overlapping enabled conditions.
   - `keyboard.unregistered-shortcut`: Every shortcut MUST reference a valid `ActionHandle` in the `BlokContract`; counts as a valid binding (or secondary binding) in bijective accounting.
   - `a11y.roving-tabindex`: Verify every `role="radiogroup"` / `role="tablist"` with `rovingFocus` has exactly one non-disabled child with `tabindex="0"` and all other children with `tabindex="-1"` at any audited state.
2. **Headless Simulation (`BlokSession`, `ChaosExplorer`)**:
   - Expose `BlokSession.dispatchKeyEvent(chord, focusedNodeId)` for JVM tests to verify the Mochi Notes `Escape` cascade (`modal -> drawer -> search`) and `swatchPicker` arrow-key wrap-around without a browser.
   - Verify `ChaosExplorer` exercises shortcut-bound intents seamlessly via the same `AutoIntentCodec` catalog.
3. **SSR & Hydration Parity**:
   - `HtmlRenderer` emits the exact initial `tabindex="0"` / `tabindex="-1"` attributes during SSR so `SurgicalDomMount.hydrate()` attaches listeners in place with zero attribute churn.
4. **Multi-Target Tests (`jvm`, `js`, `wasmJs`)**:
   - Unit tests in `:blok-core` + `:blok-primitives` covering chord normalization, RTL arrow reversal, disabled-option skipping, and editable-target suppression.
   - Browser E2E tests in `:blok-notes-clone` verifying `Escape` cascade and `ArrowLeft`/`ArrowRight` swatch cycling on both JS and WasmJS bundles.
5. **Documentation (`AGENTS.md` §6)**:
   - KDoc on `KeyChord`, `KeyModifier`, `ShortcutScope`, `ShortcutBinding`, `RovingFocusConfig`, and updated `swatchPicker` / `choiceGroup` docs.
   - Update `docs/docs/primitives.html`, `docs/docs/contracts-and-projections.html`, and regenerate `docs/api/` via `./gradlew buildDocsSite`.
