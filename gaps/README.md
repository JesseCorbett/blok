# Blok Framework Gaps

This directory tracks formal engineering specifications for architectural framework gaps discovered through real-world stress tests and reference-app recreations.

## Origin: Mochi Notes UI Stress Test

During the **Mochi Notes** 1:1 UI stress test (`stress-test/reference-notes/` recreated strictly using Blok's 90% foundation tier in `stress-test/blok-notes-clone/` with zero `rawHtml`, `blokMarkup`, or `SemanticIsland` escape hatches), straightforward missing primitives and style tokens were added directly to Blok (`fullBleedShell`, `CustomToneSpec` + 2-stop `LinearGradientSpec`, expanded `StyleModifier`, `iconButton`/`richButton`, `interactiveSurface`, `swatchPicker`, `progressTrack`, `tagChip`, `floatingToast`, `ActionHandle.allowMultipleBindings`, and form ergonomics).

Five deeper architectural capabilities were intentionally **deferred** rather than patched with fragile workarounds so Blok's core guardrails (`AGENTS.md` §4)—bijective contract accounting, SSR/hydration parity, zero-privilege components, headless verification, and OKLCH/WCAG 2.2 compliance—remained intact. Each deferred gap is formally specified below for dedicated follow-up engineering.

## Open Gap Specifications

| ID | Title | Former Ref | Affected Modules | Priority | Effort | Status |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| [GAP-001](./001-programmatic-focus-management.md) | Declarative Programmatic Focus Management & Focus-Handoff Engine | `GAP-C1` / `EDITOR-GAP-7` | `:blok-core`, `:blok-primitives`, `:blok-runtime` | P1 — High | M (3–5 days) | Open |
| [GAP-002](./002-keyboard-shortcuts-and-roving-focus.md) | Contract-Level Keyboard Shortcuts, Escape Cascades & Roving Tabindex | `GAP-C2` / `SHELL-GAP-10` / `EDITOR-GAP-4` | `:blok-core`, `:blok-primitives`, `:blok-runtime` | P1 — High | M–L (5–7 days) | Open |
| [GAP-003](./003-client-persistence-and-hydration-reconciliation.md) | Multiplatform Client Persistence (`localStorage`/`IndexedDB`) with SSR Hydration Reconciliation | `GAP-C3` | `:blok-core`, `:blok-runtime` | P1 — High | L (1–2 weeks) | Open |
| [GAP-004](./004-pseudo-elements-and-multi-stop-gradients.md) | Safe CSS Pseudo-Element Styling (`::placeholder`, `::backdrop`, Scrollbars) & Multi-Stop Gradients | `GAP-C4` / `SHELL-GAP-9` | `:blok-core`, `:blok-primitives`, `:blok-runtime` | P2 — Medium | S–M (2–4 days) | Open |
| [GAP-005](./005-visual-size-vs-hit-target-separation.md) | Decoupling Compact Visual Controls from WCAG `>= 24px` Hit Targets & Swatch Indicator Styling | `GAP-C5` | `:blok-core`, `:blok-primitives`, `:blok-components` | P2 — Medium | S (2–3 days) | Open |

## Filing Convention for Future Stress Tests

When future stress tests or product builds uncover capabilities that cannot be implemented cleanly within Blok's foundation tier without weakening core guardrails:

1. **Number sequentially**: Add `gaps/NNN-short-kebab-title.md` (zero-padded 3-digit ID) and add a row to the table above.
2. **Use the 5-section spec structure**: Metadata table (`ID`, `Status`, `Severity / Priority`, `Estimated Effort`, `Affected Modules`, `Source`), **1. Problem Statement & Concrete Stress-Test Evidence**, **2. Current Blok Capabilities & Architectural Constraints**, **3. Why Deferred (Guardrails Preserved)**, **4. Proposed Design & Idiomatic API Sketch**, and **5. Acceptance & Verification Criteria**.
3. **Ground every claim in code**: Cite exact reference vs. Blok file paths and real Blok classes/functions—no speculative API references.
4. **Update status upon landing**: When a gap is implemented, flip `Status` from `Open` to `Resolved (PR/commit)` in both the gap spec and this index, and fulfill the documentation checklist in `AGENTS.md` §6.
