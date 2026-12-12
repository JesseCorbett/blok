# GAP-001: Declarative Programmatic Focus Management & Focus-Handoff Engine

| Field | Value |
| :--- | :--- |
| **ID** | `GAP-001` (formerly `GAP-C1` / `EDITOR-GAP-7`) |
| **Status** | Open |
| **Severity / Priority** | High (P1) — Core keyboard accessibility & interactive SPA ergonomics |
| **Estimated Effort** | Medium (3–5 engineering days) |
| **Affected Modules** | `:blok-core`, `:blok-primitives`, `:blok-runtime` |
| **Source** | Mochi Notes UI Stress Test |

---

## 1. Problem Statement & Concrete Stress-Test Evidence

Rich interactive applications routinely move keyboard focus in direct response to domain transitions—not only preserving focus across in-place DOM updates, but *routing* focus to a specific control when an intent succeeds, fails, opens an overlay, or removes the currently focused item.

In the Mochi Notes reference app (`stress-test/reference-notes/app.js`), programmatic focus handoff occurs in **eight** distinct user flows:

1. **New Note Creation** (`app.js:1055`): Clicking any `+ New Note` button creates a note, switches mobile view to editor, and immediately calls `el.editorTitleInput.focus()` so the user can type the title without an extra click or Tab traversal.
2. **Inline Checklist Add** (`app.js:1507`): Submitting `#checklist-add-form` appends an item, clears the draft, and calls `el.checklistAddInput.focus()` for rapid multi-item entry.
3. **Checklist Item Removal** (`app.js:1541`): Removing a checklist item destroys the clicked remove button and re-focuses `el.checklistAddInput.focus()` so focus does not fall back to `document.body`.
4. **Inline Tag Add & Duplicate Rejection** (`app.js:1559`, `app.js:1569`): Submitting `#tag-add-form`—whether accepted or rejected with a duplicate-tag toast—clears the input and re-focuses `el.tagAddInput.focus()`.
5. **Search Clear Button** (`app.js:1335`): Clicking `#search-clear-btn` resets `searchQuery` and returns focus to `el.searchInput.focus()`.
6. **Delete Confirmation Modal Open & Restore** (`app.js:995`, `app.js:1001`, `app.js:1008`): Opening the modal captures `document.activeElement` (`state.lastFocusedElement`) and focuses the safe default `#delete-modal-cancel-btn`; closing restores focus to `state.lastFocusedElement` if still connected.
7. **Mobile Drawer Close** (`app.js:1626`): Closing the mobile drawer restores focus to `el.mobileMenuBtn.focus()`.
8. **Swatch Roving Focus** (`app.js:1441`): Arrow-key cycling updates the active color and moves focus to the newly selected swatch (paired with `GAP-002`).

In the Blok clone (`stress-test/blok-notes-clone/`):
- `MochiTransition.kt` commits the state changes cleanly and `NoteEditorPanel.kt` wires `onEnterAction = contract.addChecklistItem` (`L1035`) and `onEnterAction = contract.addTag` (`L1174`), while `NoteListPanel.kt` wires `#search-clear-btn` and `MochiAppView.kt` wires `#delete-modal`.
- However, none of the eight focus transitions above can be declared in `MochiContract` or `MochiTransition`. Creating a note leaves focus on whichever `+ New Note` button was pressed; clearing search leaves focus on the now-hidden clear button (falling to `document.body`); removing a checklist row leaves focus orphaned when its keyed DOM node unmounts.

---

## 2. Current Blok Capabilities & Architectural Constraints

Blok already has solid low-level focus *preservation* and two narrow hard-coded focus calls, but no general declarative focus-routing mechanism:

- **In-place value/order focus preservation**: `SurgicalDomMount` (`blok-runtime/src/webMain/kotlin/dev/blok/runtime/browser/SurgicalDomMount.kt`) guards input value writes (`if (el.value != next)`) and uses `Element.moveBefore()` (`L113`, `L2730`) during `keyed` reordering so already-focused inputs and list items keep focus.
- **View-transition focus helper**: `DomAdapter.withViewTransition(..., focusAfterId: String? = null)` (`blok-runtime/src/commonMain/kotlin/dev/blok/runtime/dom/DomAdapter.kt:73-83`) and `SurgicalDomMount.routeFocus(focusAfterId: String?)` (`SurgicalDomMount.kt:295-298`) already exist as protected/internal plumbing, but accept raw DOM string IDs and are never driven by `BlokContract` or `Chronicle` transitions.
- **Form validation focus**: `SurgicalDomMount` (`L1947`) hard-codes `(el.querySelector("[aria-invalid=\"true\"]") as? HTMLElement)?.focus()` on blocked `FormHandle` submission (`ControlPrimitives.kt:747`).
- **Native `<dialog>` focus**: `DomAdapter.showModal(dialog)` (`DomAdapter.kt:198`, `SurgicalDomMount.kt:333`, `L1842`) delegates modal focus entry/restore to browser `<dialog>` defaults, which do not allow specifying an explicit initial focus target (such as the Cancel button over the first focusable header/close element) or restoring focus across non-`<dialog>` overlays such as mobile drawers.
- **No contract focus target or transition focus cue**: `ContractHandle` (`blok-core/src/commonMain/kotlin/dev/blok/contract/BlokContract.kt:69`) has no focus-target abstraction, `PrimitiveElementNode` (`blok-core/src/commonMain/kotlin/dev/blok/topology/PrimitiveNodes.kt`) has no declarative focus-request binding, and `BlokDefinition.transition` (`blok-core/src/commonMain/kotlin/dev/blok/spec/BlokSpec.kt:209`) returns `List<E>` without a structured focus directive channel.

---

## 3. Why Deferred (Guardrails Preserved)

We deferred programmatic focus handoff rather than adding ad-hoc `document.getElementById(...).focus()` calls in `Main.kt` or raw string `focusNodeId` hooks because:

1. **Bijective Contract Accounting (`AGENTS.md` §1 & §4)**: Focus targets must be typed `ContractHandle` / `FocusTargetHandle` references verified by `SemanticAuditor`, not brittle raw DOM element IDs that drift across projections (`desktop` vs. `mobile`) or break silently on refactors.
2. **Multi-Projection Purity**: A single intent (e.g., `CreateNote`) may need to focus `#editor-title-input` in a projection where the editor is mounted, wait until a `showWhen` branch mounts the editor in mobile projection, or no-op gracefully in a headless/compact projection where that target is absent.
3. **Headless Verification & Determinism (`AGENTS.md` §1 & §4)**: Focus routing must be inspectable and assertable on the JVM in `BlokScenario`, `SemanticAuditor`, and `ChaosExplorer` without a browser DOM. Putting imperative `.focus()` calls inside `jsMain` violates KMP purity and leaves focus regressions invisible to headless tests.
4. **Zero-Pollution MVCC `Chronicle`**: Transient UI focus cues (like monotonic focus tokens or "restore previous focus") should not pollute persisted domain snapshots or trigger spurious MVCC sync commits across peers.

---

## 4. Proposed Design & Idiomatic API Sketch

Introduce a **typed, contract-verified, ephemeral focus cue channel** that separates *what* should receive focus (declared in `BlokContract` / `BlokStore`) from *when* the DOM executes `.focus()` (post-commit in `SurgicalDomMount`).

### 4.1 Contract & Cue Primitives (`:blok-core`)

```kotlin
// dev.blok.contract.BlokContract
/**
 * A focusable target in a [BlokContract]. Existing interactive handles
 * (TextFieldHandle, ActionHandle, ChoiceHandle, OverlayHandle) can either
 * implement FocusableHandle directly or expose a FocusHandle.
 */
interface FocusableHandle : ContractHandle

/**
 * Policy applied when a focus directive is fulfilled after a transition commits.
 */
enum class FocusPolicy {
    /** Move focus immediately after the post-commit DOM flush. */
    Immediate,
    /** Move focus only if the target is newly mounted or currently unfocused. */
    IfUnfocused,
    /** Select text content in addition to focusing (for text inputs). */
    FocusAndSelect,
}

/**
 * Ephemeral focus command produced by a transition or focus-restoration stack.
 * Stored outside serialized MVCC cells (zero sync/persistence pollution).
 */
sealed interface FocusDirective {
    data class MoveTo(
        val handleId: String,
        val policy: FocusPolicy = FocusPolicy.Immediate,
        val fallbackHandleId: String? = null,
    ) : FocusDirective

    /** Restores focus to the element captured when [scopeId] opened (e.g. drawer/modal). */
    data class RestoreScope(
        val scopeId: String,
        val fallbackHandleId: String? = null,
    ) : FocusDirective
}
```

### 4.2 Transition Integration (`:blok-core`)

Rather than breaking `BlokDefinition.transition`'s `WriteScope.(Store, I) -> List<E>` signature, add a lightweight `WriteScope.requestFocus(...)` API backed by an ephemeral per-transaction slot on `Chronicle` (cleared after dispatch, recorded in headless `TransactionOutcome` / `FlightRecorder`, ignored by `exportSerializedSnapshot()`):

```kotlin
// Inside MochiTransition.kt (commonMain, 100% testable on JVM):
MochiIntent.CreateNote -> {
    // ... mutate store.notes, store.selectedNoteId, store.mobilePane ...
    requestFocus(contract.editorTitle)
}

MochiIntent.RemoveChecklistItem -> {
    // ... remove item ...
    requestFocus(contract.checklistDraft, fallback = contract.editorTitle)
}

MochiIntent.CloseDrawer -> {
    store.isDrawerOpen.set(false)
    restoreFocus(scopeId = "mobile-drawer", fallback = contract.mobileMenuToggle)
}
```

### 4.3 Primitive & Runtime Flow (`:blok-primitives`, `:blok-runtime`)

- **Overlay Initial & Restore Focus**: Add optional `initialFocus: FocusableHandle? = null` and `restoreFocusOnClose: Boolean = true` parameters to `dialog(...)` and drawer/popover overlays (`StructuralPrimitives.kt`).
- **Node Indexing in `SurgicalDomMount`**: Maintain a live `Map<String, HTMLElement>` mapping `boundHandleId` -> mounted focusable `HTMLElement` (for multi-bound handles, track the last-activated or primary visible element).
- **Post-Flush Scheduling**: After `Chronicle` commits a transaction and `SurgicalDomMount` finishes flushing reactive text/conditional/keyed DOM mutations (including inside `dom.withViewTransition`), resolve the pending `FocusDirective`:
  1. Look up the mounted `HTMLElement` for `handleId` (skipping hidden/`disabled`/`inert` nodes; falling back to `fallbackHandleId` if unmounted in the active projection).
  2. Call `el.focus(FocusOptions(preventScroll = false))` (and `el.select()` for `FocusAndSelect`).
  3. On `RestoreScope(scopeId)`, pop the captured `HTMLElement` reference; if disconnected from `document`, fall back to `fallbackHandleId`.
- **Headless Mirror (`BlokSession` / `BlokInstance`)**: Record `lastFocusDirective: FocusDirective?` on `BlokSession` and `TransactionOutcome` so JVM tests and `BlokScenario` can assert focus transitions directly without a browser.

---

## 5. Acceptance & Verification Criteria

1. **`SemanticAuditor` Rules**:
   - Add `focus.unknown-target`: verify every `initialFocus` handle passed to an overlay belongs to the active `BlokContract` and is bound to a focusable node in the projection.
   - Add `focus.orphan-on-delete` (advisory/lint): warn when a destructive `ActionHandle` bound inside a `keyed` list item removes its own row without a `requestFocus` or container fallback.
2. **Headless `BlokScenario` & `ChaosExplorer` Coverage**:
   - Add `ScenarioStep.AssertFocusTarget(handleId)` in `BlokSpec.kt` so Mochi Notes scenarios can verify all 8 focus handoffs headlessly on JVM.
   - Verify `ChaosExplorer` remains 100% deterministic with focus directives enabled and that `Chronicle.exportSerializedSnapshot()` never leaks focus-cue state.
3. **SSR & Hydration Parity**:
   - Initial SSR HTML (`HtmlRenderer.renderDocument`) remains byte-identical (no spurious `autofocus` attributes injected unless explicitly declared); focus directives only fire in response to post-hydration transitions.
4. **Multi-Target Tests (`jvm`, `js`, `wasmJs`)**:
   - Unit tests in `:blok-core` (`jvm`, `js`, `wasmJs`) covering `requestFocus`, `restoreFocus`, `dryRun` rollback (rolled-back transactions must NOT emit focus directives), and multi-projection fallback.
   - Browser E2E tests in `:blok-runtime` / `:blok-notes-clone` verifying `document.activeElement` after `+ New Note`, checklist add/remove, tag add/duplicate, search clear, modal open/cancel, and mobile drawer Escape/close in both JS and WasmJS bundles.
5. **Documentation (`AGENTS.md` §6)**:
   - KDoc on `FocusableHandle`, `FocusDirective`, `FocusPolicy`, `WriteScope.requestFocus`, and `dialog`/`overlay` initial-focus parameters.
   - Update `ARCHITECTURE.md`, `docs/docs/contracts-and-projections.html`, `docs/docs/primitives.html`, and regenerate `docs/api/` via `./gradlew buildDocsSite`.
