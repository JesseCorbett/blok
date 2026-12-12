# GAP-005: Decoupling Compact Visual Controls from WCAG `>= 24px` Hit Targets & Swatch Indicator Styling

| Field | Value |
| :--- | :--- |
| **ID** | `GAP-005` (formerly `GAP-C5`) |
| **Status** | Open |
| **Severity / Priority** | Medium (P2) — High-craft visual fidelity without compromising WCAG 2.2 accessibility |
| **Estimated Effort** | Small (2–3 engineering days) |
| **Affected Modules** | `:blok-core`, `:blok-primitives`, `:blok-components` |
| **Source** | Mochi Notes UI Stress Test |

---

## 1. Problem Statement & Concrete Stress-Test Evidence

WCAG 2.2 Success Criterion 2.5.8 (Target Size — Minimum) requires interactive pointer targets to measure at least **`24px × 24px`** (unless covered by the spacing exception), and Blok strictly enforces this invariant in `SemanticAuditor` (`visual.target-size`). However, high-craft UI designs frequently render **visually compact glyphs or dots (`16px–22px`)** inside a `>= 24px` transparent interactive hit box so the UI stays crisp and airy while remaining effortless to click or tap.

Three concrete discrepancies surfaced during the Mochi Notes stress test (`stress-test/reference-notes/styles.css` vs. `stress-test/blok-notes-clone/`):

1. **Tag Remove Button (`19px` visual circle vs `24px` painted button)**:
   - Reference (`styles.css:1909-1921`): `.tag-remove-btn` is a `19px × 19px` translucent white circle inside a `30px` tall `.tag-chip` pill.
   - Blok Clone (`NoteEditorPanel.kt:1145-1156` using `:blok-components` `tagChip` at `CollectionComponents.kt:694-835`): `iconButton(compact = true)` enforces `min-inline-size: 24px; min-block-size: 24px` on the painted `<button>` itself (`CssSynthesizer.kt:202-207`, `ControlPrimitives.kt:517-562`), making the visible circular chip-remove badge noticeably bulkier than `19px` inside the tag pill.
2. **Color Swatch Circles (`22px` visual dot + inner `6px` center dot vs `24px` outer-ring swatch)**:
   - Reference (`styles.css:1422-1466`): `.color-swatch` renders a `22px × 22px` pastel circle; when active (`[aria-checked="true"]`), it displays a white inner border, `2.5px` ink outer ring, **and** a `6px × 6px` centered dark ink indicator dot via `.color-swatch[aria-checked="true"]::after` (`L1456-1466`).
   - Blok Clone (`NoteEditorPanel.kt:587-599` using `swatchPicker` at `ControlPrimitives.kt:2150-2222`): `.blok-prim-swatch` (`CssSynthesizer.kt:344-362`) paints the entire `24px × 24px` button box and hardcodes active styling to `box-shadow: 0 0 0 2px var(--blok-elevated), 0 0 0 4px var(--blok-swatch-ring, var(--blok-focus-ring))` with no configurable `SwatchIndicatorStyle` (e.g., center dot, checkmark, or outer ring). As noted in `#49`, this was one of the two remaining minor visual deltas against the Phase 1 reference.
3. **Dense Card Quick Actions (`27px` vs `24px` compact icon chrome)**:
   - Reference (`styles.css:1084-1095`): `.note-card-action-btn` is `27px × 27px` with a `15px` icon; in general, compact icon buttons (`24px` hit box with `18px–20px` painted visual disc) cannot separate hit area from visual badge without manual wrapper boilerplate at every call site.

---

## 2. Current Blok Capabilities & Architectural Constraints

- **WCAG 2.5.8 Audit Floor (`SemanticAuditor.kt:392`, `L522-537`)**:
  - `SemanticAuditor` checks `measuredTargets` (if supplied from browser bounding boxes) and `node.minTargetPx` against a hard `24px` minimum (`visual.target-size`). This guardrail is a core strength and **must NOT be weakened**.
- **Target Density & Compact Controls (`OklchAndTheme.kt:60`, `CssSynthesizer.kt:202-207`, `L1443`)**:
  - `TargetDensity` defines theme-level minimum targets (`>= 24px` floor via `max(24, theme.targetDensity.minTargetPx)`).
  - `button`, `richButton`, and `iconButton` (`ControlPrimitives.kt:250, 386, 547`) support `compact: Boolean`, which switches the `<button>` box to `.blok-prim-button-compact` (`min-inline-size: 24px; min-block-size: 24px`, `minTargetPx = 24`). Because background, border, and hover fill are painted directly on the `<button>` element, shrinking the painted circle below `24px` currently shrinks the clickable `<button>` box below `24px` and trips `visual.target-size`.
- **Fixed Swatch Primitive Styling (`ControlPrimitives.kt:2117-2235`, `CssSynthesizer.kt:344-367`)**:
  - `swatchPicker` paints `--blok-swatch-bg` and `border: 2px solid ...` directly on `<button class="blok-prim-swatch">` (`inline-size: 24px; block-size: 24px`) and exposes no visual-size parameter or active indicator style (`Ring`, `CenterDot`, `Checkmark`, `RingAndDot`).

---

## 3. Why Deferred (Guardrails Preserved)

We strictly refused to lower `SemanticAuditor`'s `24px` floor (`#17 GAP-C5`) or allow `19px`/`22px` `<button>` hit boxes (`AGENTS.md` §4):

1. **Non-Negotiable WCAG 2.2 Target-Size Guardrail**: Allowing `minTargetPx < 24` on interactive buttons would degrade pointer and touch accessibility across Blok apps and contradict Blok's promise that passing `SemanticAuditor` guarantees WCAG 2.5.8 compliance.
2. **No Fragile Negative-Margin Hacks in App Code**: App authors and coding agents should not hand-author negative-margin wrapper layouts or pseudo-element hit-area expansions per button; separating the `>= 24px` interactive hit box from an inner `<span class="blok-visual-glyph">` (or `::before` hit-target expander) belongs in `:blok-primitives` and `CssSynthesizer` so it works identically under SSR, Shadow DOM, coarse pointers (`pointer: coarse`), and `SemanticAuditor`.
3. **Zero-Privilege `:blok-components`**: `tagChip` (`CollectionComponents.kt:694`) and future chip/badge/toolbar components must achieve crisp compact visuals purely by composing `:blok-primitives` (`iconButton`, `swatchPicker`) without renderer special-cases.
4. **Coarse-Pointer Safety**: On touch devices (`@media (pointer: coarse)` in `CssSynthesizer.kt:1080`), decoupling visual size from hit area lets touch targets remain generous (`>= 24px`–`44px`) without blowing up delicate desktop proportions.

---

## 4. Proposed Design & Idiomatic API Sketch

Adopt the standard **Hit-Box / Visual-Disc Separation Pattern** natively inside `:blok-primitives` (`iconButton` and `swatchPicker`) while keeping every `<button>` element's actual clickable bounding box `>= 24px × 24px`.

### 4.1 Visual Size Parameter on `iconButton` (`:blok-primitives`, `:blok-core`)

```kotlin
// dev.blok.primitives.ControlPrimitives
fun <I : Any> TopologyScope.iconButton(
    id: String,
    handle: ActionHandle<I>,
    accessibleLabel: Signal<String>,
    variant: Signal<ButtonVariant> = ButtonVariant.Ghost.asSignal,
    pressed: Signal<Boolean>? = null,
    compact: Boolean = true,
    /**
     * Optional painted visual diameter/box size in CSS pixels (e.g., 18..22) when smaller than
     * the WCAG >= 24px interactive hit box. The outer <button> ALWAYS remains >= 24px x 24px
     * (transparent hit padding around a centered painted inner badge).
     */
    visualSizePx: Int? = null,
    // ... existing parameters ...
    content: TopologyScope.() -> Unit,
): Bound<ActionHandle<I>>
```

Rendered DOM & CSS structure when `visualSizePx != null` (e.g., `visualSizePx = 19` in `tagChip` remove button):
- Outer `<button class="blok-prim-button blok-prim-button-compact blok-prim-hit-wrapper">`:
  - `min-inline-size: 24px; min-block-size: 24px; padding: 0; background: transparent; border: none;`
  - Focus ring (`:focus-visible`) wraps the inner visual disc cleanly (or outer `24px` box with `outline-offset`).
- Inner `<span class="blok-prim-visual-disc" style="inline-size: 19px; block-size: 19px;" aria-hidden="true">`:
  - Carries the painted background, border, hover tint, and SVG icon.
- Result: Browser `getBoundingClientRect()` on the `<button>` is `>= 24px × 24px` (passes `SemanticAuditor`'s `visual.target-size` AND real WCAG 2.5.8!), while visually matching the `19px` design spec pixel-for-pixel.

### 4.2 Configurable Swatch Visual Size & Active Indicator (`:blok-primitives`, `:blok-core`)

```kotlin
// dev.blok.primitives.ControlPrimitives
enum class SwatchIndicatorStyle {
    /** Existing outer focus/accent ring (default — backwards compatible). */
    OuterRing,
    /** Centered contrasting dot inside the active swatch. */
    CenterDot,
    /** Crisp outer ring + centered contrasting dot (matches Mochi Notes reference). */
    RingAndDot,
    /** High-contrast checkmark glyph inside the active swatch (color-blind friendly). */
    Checkmark,
}

data class SwatchOption<V>(
    val value: V,
    val label: String,
    val color: Oklch,
    val borderColor: Oklch? = null,
    /** Optional OKLCH color for the CenterDot / Checkmark indicator (defaults to theme inkPrimary, contrast-audited against [color]). */
    val indicatorColor: Oklch? = null,
)

fun <V, I : Any> TopologyScope.swatchPicker(
    id: String,
    handle: ChoiceHandle<V, I>,
    options: List<SwatchOption<V>>,
    selected: Signal<V> = handle.selected,
    accessibleLabel: Signal<String>,
    disabled: Signal<Boolean> = false.asSignal,
    visualSizePx: Int = 24, // 18..40; outer <button role="radio"> ALWAYS stays >= 24px
    indicatorStyle: SwatchIndicatorStyle = SwatchIndicatorStyle.OuterRing,
    modifier: StyleModifier = StyleModifier.Empty,
    dynamicModifier: Signal<StyleModifier>? = null,
): Bound<ChoiceHandle<V, I>>
```

- When `visualSizePx < 24` (e.g., `22`), `swatchPicker` renders the `>= 24px` transparent `<button role="radio" class="blok-prim-swatch blok-prim-hit-wrapper">` wrapping a centered `22px × 22px` `<span class="blok-prim-swatch-disc">`.
- `CssSynthesizer` styles `.blok-prim-swatch-indicator-ring-and-dot[aria-checked="true"] .blok-prim-swatch-disc::after` (a `6px` centered pill using `var(--blok-swatch-indicator)`) and `.blok-prim-swatch-indicator-checkmark` cleanly inside `@layer blok.primitives`, preserving zero-JS progressive enhancement and OKLCH contrast checks (`indicatorColor` vs `opt.color >= 3:1` non-text contrast).

### 4.3 Zero-Privilege Component Adoption (`:blok-components`)

Update `tagChip(...)` (`CollectionComponents.kt:694`) to expose optional `removeVisualSizePx: Int? = null` (forwarded straight to `iconButton(compact = true, visualSizePx = removeVisualSizePx)`)—preserving 100% zero-privilege composition.

---

## 5. Acceptance & Verification Criteria

1. **`SemanticAuditor` Rules**:
   - `visual.target-size`: Continue enforcing `>= 24px` on the outer interactive `<button>` element—both statically (`minTargetPx >= 24`) and via browser-measured `measuredTargets` (`getBoundingClientRect()`). Reject `visualSizePx < 14` (guardrail against microscopic unreadable dots).
   - Contrast audit: When `indicatorStyle` is `CenterDot`, `RingAndDot`, or `Checkmark`, verify `indicatorColor` (or resolved `inkPrimary`) achieves `>= 3.0:1` WCAG non-text contrast against `SwatchOption.color`.
2. **Zero-Privilege & SSR/Hydration Parity**:
   - Confirm `:blok-components`'s `tagChip` introduces zero new `SemanticNode` types or renderer branches.
   - Verify `HtmlRenderer` and `SurgicalDomMount.hydrate()` produce identical nested `<button>` -> `<span class="blok-prim-visual-disc">` DOM trees with zero hydration mismatch.
3. **Multi-Target Tests (`jvm`, `js`, `wasmJs`)**:
   - Unit tests in `:blok-core`, `:blok-primitives`, and `:blok-components` across all 3 targets covering `iconButton(visualSizePx = 19)`, `swatchPicker(visualSizePx = 22, indicatorStyle = RingAndDot)`, `SemanticAuditor` passing with `minTargetPx = 24`, and contrast failure detection when `indicatorColor` clashes with `SwatchOption.color`.
   - Browser E2E measurement in `:blok-notes-clone` verifying `.tag-remove-btn` and `.color-swatch` report `>= 24px × 24px` hit boxes while visually rendering `19px` and `22px` (with centered active dot) across JS and WasmJS.
4. **Documentation (`AGENTS.md` §6)**:
   - KDoc on `SwatchIndicatorStyle`, `SwatchOption.indicatorColor`, `swatchPicker`, `iconButton.visualSizePx`, and `tagChip.removeVisualSizePx`.
   - Update `docs/docs/primitives.html`, `docs/docs/components.html`, and regenerate `docs/api/` via `./gradlew buildDocsSite`.
