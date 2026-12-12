# GAP-004: Safe CSS Pseudo-Element Styling (`::placeholder`, `::backdrop`, Scrollbars) & Multi-Stop Gradients

| Field | Value |
| :--- | :--- |
| **ID** | `GAP-004` (formerly `GAP-C4` / `SHELL-GAP-9`) |
| **Status** | Open |
| **Severity / Priority** | Medium (P2) — Visual design-system expressiveness & brand polish |
| **Estimated Effort** | Small–Medium (2–4 engineering days) |
| **Affected Modules** | `:blok-core`, `:blok-primitives`, `:blok-runtime` |
| **Source** | Mochi Notes UI Stress Test |

---

## 1. Problem Statement & Concrete Stress-Test Evidence

While Blok's 9-layer Hybrid CSS Synthesizer and `ScopedStyleCollector` handle element states (`:hover`, `:focus-visible`, `:focus-within`, `:active`, group hover/focus) and 2-stop OKLCH linear gradients cleanly, real-world design systems regularly style **browser pseudo-elements** and **multi-stop / radial gradients** that currently cannot be expressed in `ThemeSpec` or `StyleModifier`:

In `stress-test/reference-notes/styles.css`, five concrete styling features could not be reproduced 1:1 without violating Blok's no-raw-CSS rule:

1. **Input/Textarea `::placeholder` styling** (`styles.css:810-813`, `L1559-1561`, `L1593-1595`):
   - `.search-input::placeholder { color: var(--ink-muted); font-weight: 600; }`
   - `.editor-title-input::placeholder { color: #AE9B92; }`
   - `.editor-body-input::placeholder { color: #AE9B92; }`
2. **Dialog `::backdrop` tint & blur customization** (`styles.css:1995-1996`):
   - Reference modal backdrop uses warm translucent cocoa `rgba(45, 34, 31, 0.38)` with `backdrop-filter: blur(4px)`.
   - In `stress-test/blok-notes-clone/src/commonMain/kotlin/dev/blok/notes/ui/MochiAppView.kt:138-148`, `dialog(...)` inherits Blok's hardcoded neutral dark backdrop (`oklch(0% 0 0 / 0.58)`).
3. **Subtle themed scrollbars** (`styles.css:213-238`):
   - `.sidebar-scroll`, `.notes-scroll-area`, and `.editor-canvas` style `7px` transparent-track, warm-tinted pill scrollbar thumbs (`rgba(168, 144, 128, 0.28)` / hover `0.45`) instead of harsh OS default scrollbars.
4. **3+ stop linear gradients** (`styles.css:560`, `L629`):
   - Daily Mochi Jar card (`L560`): `linear-gradient(145deg, #FFFDF9 0%, #FFEFF4 58%, #FFF7DB 100%)`.
   - Daily Mochi Jar progress fill (`L629`): 3-stop berry-to-peach-to-mint rainbow fill `linear-gradient(90deg, #FF7090 0%, #FFB570 50%, #5FD19B 100%)`.
   - In `stress-test/blok-notes-clone/src/commonMain/kotlin/dev/blok/notes/ui/SidebarPanel.kt:483-489`, `#stat-tasks-bar` had to fall back to a solid berry `customTone = constSignal(MochiCustomTones.NAV_ACTIVE)`, and `MochiTheme.kt:469-476` approximated the 3-stop jar card with a 2-stop `CustomToneSpec`.
5. **Radial gradients & explicit CSS length stops** (`styles.css:1286`, `L1301`):
   - Editor backdrop (`L1286`): `radial-gradient(circle at top right, #FFF4E6 0%, var(--bg-editor-backdrop) 62%)`.
   - Editor surface (`L1301`): `linear-gradient(180deg, var(--note-bg) 0%, #FFFFFF 175px)` — stops at a fixed `175px` header wash rather than `100%` of the scrolling sheet height.

---

## 2. Current Blok Capabilities & Architectural Constraints

- **9-Layer CSS Synthesis (`CssSynthesizer.kt`)**:
  - `CssSynthesizer.kt:1100-1103` hardcodes `dialog.blok-dialog::backdrop { background: oklch(0% 0 0 / 0.58); backdrop-filter: blur(var(--blok-backdrop-blur)); }` (with no theme token for backdrop color/alpha, and `dialog.blok-prim-dialog::backdrop` at `L1145-1161` only sets opacity transitions).
  - `CssSynthesizer.kt:1357` sets `scrollbar-gutter: stable;` globally, with no `scrollbar-width` / `scrollbar-color` or WebKit scrollbar token emission.
  - `CssSynthesizer` emits no `::placeholder` token or scoped rule.
- **Scoped Style Collector (`ScopedStyleCollector.kt`)**:
  - `ScopedStyleCollector.kt:447-451` handles pseudo-classes (`:hover`, `:focus-visible`, `:focus-within`, `:active`, group hover/focus) via `InteractiveState`, emitting deterministic 64-bit FNV-1a hashed rules into `@layer blok.motion` / `@layer blok.responsive`. It has no pseudo-element target enum (`::placeholder`, `::backdrop`).
- **2-Stop Gradient Limit (`OklchAndTheme.kt`, `StyleModifier.kt`)**:
  - `CustomToneSpec` (`OklchAndTheme.kt:857-865`) only accepts `bg: Oklch`, optional `bgGradientEnd: Oklch? = null`, and `gradientAngleDeg: Int = 180` (`CssSynthesizer.kt:1536-1540`).
  - `StyleModifier.linearGradient(start: Oklch, end: Oklch, angleDeg: Int = 180)` (`StyleModifier.kt:550-551`) only supports 2 percentage-less stops, with no `GradientStop(color, position)` list or `radialGradient(...)`.
  - Contrast auditing in `ThemeSpec.auditContrast()` (`OklchAndTheme.kt:987-989`) checks `fg` against `bg` and `bgGradientEnd`; multi-stop gradients must preserve per-stop OKLCH contrast verification.

---

## 3. Why Deferred (Guardrails Preserved)

We did not add an escape hatch for raw CSS strings (`rawStyle(...)` or injected `<style>` tags) in `:blok-notes-clone` because (`AGENTS.md` §4):

1. **OKLCH Contrast & Readability Guarantees**: Arbitrary `::placeholder` colors frequently fail legibility (WCAG 1.4.3 / APCA), and arbitrary multi-stop gradients can hide foreground text over bright/dark mid-stops. Every pseudo-element color and every gradient stop MUST be typed `Oklch` so `ThemeSpec.auditContrast()` and `SemanticAuditor` verify contrast automatically (for non-decorative text containers).
2. **Pure-CSS Progressive Enhancement & Zero-Injection Safety**: Allowing raw selector strings (e.g., `selector("::-webkit-scrollbar")`) would open CSS injection surfaces and break deterministic FNV-1a hashing in `ScopedStyleCollector` and Shadow DOM encapsulation (`BlokWebComponent`). Pseudo-element styling must be a closed, allowlisted set of safe CSS targets.
3. **Top-Layer Native `<dialog>` Parity**: Customizing `dialog::backdrop` must preserve Blok's pure-CSS `@starting-style` + `transition-behavior: allow-discrete` + `overlay` exit transitions (`CssSynthesizer.kt:1145-1161`) without introducing JS backdrop overlays or polyfills.
4. **Zero-Privilege Components**: Components like `progressBar`, `drawerSheet`, and `commandBar` in `:blok-components` should obtain multi-stop fills and themed backdrops purely from `:blok-core` tokens and `StyleModifier`.

---

## 4. Proposed Design & Idiomatic API Sketch

### 4.1 Multi-Stop & Radial OKLCH Gradients (`:blok-core`)

```kotlin
// dev.blok.style.MotionAndMedia (or OklchAndTheme)
data class GradientStop(
    val color: Oklch,
    /** Optional CSS length or percentage stop position, e.g. "0%", "58%", "175px" (rejects vw/vh). */
    val position: String? = null,
)

sealed interface BackgroundGradient {
    val stops: List<GradientStop>

    data class Linear(
        val angleDeg: Int = 180,
        override val stops: List<GradientStop>,
    ) : BackgroundGradient {
        init { require(stops.size >= 2) { "Linear gradient requires at least 2 stops" } }
    }

    data class Radial(
        val shapeAndOrigin: String = "circle at center", // allowlisted keywords / % positions
        override val stops: List<GradientStop>,
    ) : BackgroundGradient {
        init { require(stops.size >= 2) { "Radial gradient requires at least 2 stops" } }
    }
}
```

- Extend `StyleModifier` (`StyleModifier.kt`):
  - Keep existing 2-stop `linearGradient(start, end, angleDeg)` as a convenience overload delegating to `BackgroundGradient.Linear`.
  - Add `linearGradient(angleDeg: Int = 180, stops: List<GradientStop>)` and `radialGradient(shapeAndOrigin: String = "circle at center", stops: List<GradientStop>)`.
  - Extend `CustomToneSpec` (`OklchAndTheme.kt:857`) with optional `bgGradient: BackgroundGradient? = null` (superseding `bgGradientEnd` while remaining backwards-compatible).
- **Contrast Auditing**: For text-bearing surfaces (`ApcaContrastTier.Body` / `Large`), `ThemeSpec.auditContrast()` and `SemanticAuditor` check `fg` against **every** `GradientStop.color`. Decorative fills (like `progressTrack` fill bars using `ApcaContrastTier.NonText` / `Decorative`) bypass text-contrast checks while still validating non-text contrast against the track background.

### 4.2 Closed, Safe Pseudo-Element Tokens & Modifiers (`:blok-core`, `:blok-primitives`)

1. **Theme-Level Backdrop & Scrollbar Specs (`ThemeSpec` / `CssSynthesizer.kt`)**:
   ```kotlin
   data class BackdropSpec(
       val scrimColor: Oklch,
       val scrimAlpha: Double = 0.58, // 0.0..1.0
       val blurPx: Int = 4,           // 0..24
   )

   enum class ScrollbarStyle { Default, Thin, Subtle }

   data class ScrollbarSpec(
       val style: ScrollbarStyle = ScrollbarStyle.Default,
       val thumbColor: Oklch? = null,
       val thumbHoverColor: Oklch? = null,
       val trackColor: Oklch? = null, // null = transparent
       val widthPx: Int = 7,          // 4..14
   )
   ```
   - `CssSynthesizer` emits `--blok-backdrop-bg: oklch(... / alpha)` and `--blok-backdrop-blur: Npx` on `:root` / `[data-blok-theme]` and uses `background: var(--blok-backdrop-bg)` on `dialog.blok-prim-dialog::backdrop, dialog.blok-dialog::backdrop` while preserving the existing `@starting-style` + `transition-behavior: allow-discrete` rules (`L1145-1161`).
   - `dialog(...)` accepts optional `backdrop: BackdropSpec? = null` emitting per-dialog CSS custom properties (`--blok-backdrop-bg`, `--blok-backdrop-blur`) without altering selector specificity.
   - `CssSynthesizer` emits standard `scrollbar-width: thin; scrollbar-color: <thumb> <track>;` alongside progressive `::-webkit-scrollbar*` rules scoped to `.blok-scroll-subtle` / `scrollBox` / `.blok-overflow-y-auto`.

2. **Safe `::placeholder` Styling on `StyleModifier` (`ScopedStyleCollector.kt`)**:
   ```kotlin
   data class PlaceholderStyle(
       val color: Oklch? = null,
       val opacity: Double? = null, // 0.35..1.0 (guardrail against invisible placeholders)
       val fontWeight: Int? = null,
   )

   // On StyleModifier:
   fun placeholder(color: Oklch? = null, opacity: Double? = null, fontWeight: Int? = null): StyleModifier
   ```
   - `ScopedStyleCollector` hashes `PlaceholderStyle` into the existing 64-bit FNV-1a class and emits `.blok-s-<hash>::placeholder { ... }` inside `@layer blok.motion` (or `@layer blok.overrides`), guaranteeing Shadow DOM and SSR `<style id="blok-scoped-css">` parity.

---

## 5. Acceptance & Verification Criteria

1. **`SemanticAuditor` & Contrast Verification**:
   - Audit every `GradientStop.color` on text-bearing surfaces (`CustomToneSpec.bgGradient` and `StyleModifier.backgroundGradient`) against foreground text contrast; allow decorative/non-text progress fills (`progressTrack`) cleanly.
   - Audit `PlaceholderStyle.color` against the input's resting surface background (`>= 3.0:1` WCAG non-text/placeholder legibility floor or configurable `>= 4.5:1` strict mode) and reject `opacity < 0.35`.
   - Reject raw `vw`/`vh` units or unvalidated CSS strings inside `GradientStop.position` and `Radial.shapeAndOrigin`.
2. **SSR, Shadow DOM & Hydration Parity**:
   - `HtmlRenderer.renderDocument` and `HtmlRenderer.renderEmbed` (Declarative Shadow DOM) emit identical `<style id="blok-scoped-css">` rules for `::placeholder`, `::backdrop`, scrollbars, and multi-stop gradients as `SurgicalDomMount`'s `ScopedStyleRegistry`.
   - Verify native `<dialog>` `@starting-style` / `allow-discrete` backdrop animations continue working untouched.
3. **Multi-Target Tests (`jvm`, `js`, `wasmJs`)**:
   - Unit tests in `:blok-core` across all 3 targets validating CSS output for 3-stop linear gradients, length-positioned stops (`175px`), radial gradients, `::placeholder` rules, `BackdropSpec`, and `ScrollbarSpec`.
   - Visual verification in `:blok-notes-clone` upgrading `#stat-tasks-bar` to the 3-stop rainbow gradient, `#editor-pane` to the radial backdrop, `#delete-modal` to the `0.38` warm cocoa backdrop, and editor/search inputs to warm `#AE9B92` placeholders.
4. **Documentation (`AGENTS.md` §6)**:
   - KDoc on `GradientStop`, `BackgroundGradient`, `BackdropSpec`, `ScrollbarSpec`, `PlaceholderStyle`, and `StyleModifier` DSL methods.
   - Update `docs/docs/concepts.html`, `docs/docs/primitives.html`, and regenerate `docs/api/` via `./gradlew buildDocsSite`.
