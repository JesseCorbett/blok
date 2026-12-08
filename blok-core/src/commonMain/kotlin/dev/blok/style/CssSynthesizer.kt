package dev.blok.style

import dev.blok.BlokInternal

/**
 * Internal stylesheet compiler that transforms a verified [ThemeSpec] and semantic layout
 * primitives into a structured `@layer` stylesheet (`blok.reset`, `blok.tokens`, `blok.layout`,
 * `blok.primitives`, `blok.surfaces`, `blok.overlays`, `blok.cortex`).
 *
 * Emits CSS logical properties, container queries, CSS subgrid, dynamic viewport units,
 * safe alignment, accessible `:focus-visible` indicators, native dialog/popover styling, and
 * `prefers-reduced-motion` support. Used internally by `:blok-runtime` SSR and Web Component
 * renderers.
 */
@BlokInternal
object CssSynthesizer {
    /**
     * Synthesizes the complete `@layer`-scoped CSS stylesheet for both dark and light modes of
     * [theme].
     *
     * @param theme Verified [ThemeSpec] whose OKLCH palettes and target density drive the emitted
     *   `--blok-*` custom properties.
     * @return Complete CSS text suitable for `<style>` injection or adopted stylesheets.
     */
    fun synthesize(theme: ThemeSpec): String {
        val darkVars = emitTokenBlock(theme.dark)
        val lightVars = emitTokenBlock(theme.light)
        return """
@layer blok.reset, blok.tokens, blok.layout, blok.primitives, blok.surfaces, blok.overlays, blok.cortex;

@layer blok.reset {
  *, *::before, *::after {
    box-sizing: border-box;
  }
  html {
    color-scheme: dark light;
    scrollbar-gutter: stable;
    font-family: ui-sans-serif, system-ui, -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
    line-height: 1.5;
    -webkit-text-size-adjust: 100%;
  }
  body {
    margin: 0;
    min-block-size: 100dvh;
    background-color: var(--blok-canvas);
    color: var(--blok-ink-primary);
  }
  h1, h2, h3, h4, h5, h6, p {
    margin-block: 0;
  }
  ul, ol {
    margin: 0;
    padding: 0;
    list-style: none;
  }
  button, input, select, textarea {
    font: inherit;
    color: inherit;
  }
  :where(a:any-link, button, input, select, textarea, summary, [tabindex]):focus-visible {
    outline: 3px solid var(--blok-focus-ring);
    outline-offset: 3px;
  }
  .visually-hidden:where(:not(:focus-within, :active)) {
    position: absolute !important;
    clip-path: inset(50%) !important;
    overflow: hidden !important;
    inline-size: 1px !important;
    block-size: 1px !important;
    margin: -1px !important;
    padding: 0 !important;
    border: 0 !important;
    white-space: nowrap !important;
  }
  .blok-skip-link:focus-visible {
    position: fixed;
    inset-block-start: 0.75rem;
    inset-inline-start: 0.75rem;
    z-index: 100;
    padding-inline: 1rem;
    padding-block: 0.625rem;
    border-radius: 0.5rem;
    background: var(--blok-tone-accent-surface);
    color: var(--blok-tone-accent-ink);
    border: 2px solid var(--blok-focus-ring);
    text-decoration: none;
    font-weight: 600;
  }
  [inert], [inert] * {
    opacity: 0.5;
    cursor: default;
    user-select: none;
  }
}

@layer blok.tokens {
  :root,
  :root[data-blok-theme="dark"] {
    color-scheme: dark;
$darkVars
    --blok-target-min: ${theme.targetDensity.minTargetPx}px;
    --blok-space-1: 0.25rem;
    --blok-space-2: 0.5rem;
    --blok-space-3: 0.75rem;
    --blok-space-4: 1rem;
    --blok-space-5: 1.5rem;
    --blok-space-6: 2rem;
    --blok-radius-sm: 0.375rem;
    --blok-radius-md: 0.625rem;
    --blok-radius-lg: 0.875rem;
    --blok-font-mono: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  }
  :root[data-blok-theme="light"] {
    color-scheme: light;
$lightVars
  }
}

@layer blok.primitives {
  *, *::before, *::after {
    box-sizing: border-box;
  }
  img, video, svg {
    display: block;
    max-inline-size: 100%;
  }
  [data-blok-surface] {
    background-color: var(--blok-surface-bg, var(--blok-canvas));
    color: var(--blok-surface-fg, var(--blok-ink-primary));
    accent-color: var(--blok-surface-accent, var(--blok-focus-ring));
  }
  .blok-prim-button {
    display: inline-flex;
    align-items: safe center;
    justify-content: center;
    gap: var(--blok-space-2);
    min-block-size: var(--blok-target-min, 36px);
    min-inline-size: var(--blok-target-min, 36px);
    padding-inline: var(--blok-space-3);
    padding-block: var(--blok-space-2);
    border-radius: var(--blok-radius-md);
    border: 1px solid var(--blok-border-strong);
    background-color: var(--blok-surface-bg, var(--blok-surface-1));
    color: var(--blok-surface-fg, var(--blok-ink-primary));
    font: inherit;
    font-weight: 600;
    cursor: pointer;
  }
  .blok-prim-button:disabled,
  .blok-prim-button[aria-disabled="true"] {
    cursor: not-allowed;
    opacity: 0.62;
  }
  .blok-prim-input {
    min-block-size: var(--blok-target-min, 36px);
    padding-inline: var(--blok-space-3);
    padding-block: var(--blok-space-2);
    border-radius: var(--blok-radius-md);
    border: 1px solid var(--blok-border-strong);
    background-color: var(--blok-surface-2);
    color: var(--blok-ink-primary);
    font: inherit;
    inline-size: 100%;
    min-inline-size: 0;
  }
  .blok-prim-scroll {
    overflow: auto;
    overscroll-behavior: contain;
    scrollbar-gutter: stable;
    min-inline-size: 0;
    min-block-size: 0;
  }
  .blok-prim-dialog {
    inline-size: min(calc(100% - 2rem), 38rem);
    max-block-size: 88dvh;
    overflow: auto;
    overscroll-behavior: contain;
    background-color: var(--blok-surface-bg, var(--blok-elevated));
    color: var(--blok-surface-fg, var(--blok-ink-primary));
    border: 1px solid var(--blok-border-strong);
    border-radius: var(--blok-radius-lg);
    padding: var(--blok-space-5);
  }
  .blok-prim-dialog::backdrop {
    background: oklch(0% 0 0 / 0.58);
    backdrop-filter: blur(4px);
  }
  :where(.blok-prim-button, .blok-prim-input, [data-blok-prim] :is(a:any-link, button, input, select, textarea, summary, [tabindex])):focus-visible {
    outline: 3px solid var(--blok-focus-ring);
    outline-offset: 3px;
  }
}

@layer blok.layout {
  .blok-shell {
    display: grid;
    grid-template-rows: auto 1fr auto;
    min-block-size: 100dvh;
    inline-size: 100%;
  }
  .blok-header {
    position: sticky;
    inset-block-start: 0;
    z-index: 20;
    background: var(--blok-surface-1);
    border-block-end: 1px solid var(--blok-border-subtle);
    padding-inline: clamp(1rem, 3vw, 2rem);
    padding-block: 0.875rem;
  }
  .blok-main {
    inline-size: min(100%, 88rem);
    margin-inline: auto;
    padding-inline: clamp(1rem, 3vw, 2rem);
    padding-block: 1.5rem 3rem;
    display: flex;
    flex-direction: column;
    gap: var(--blok-space-6);
    min-inline-size: 0;
  }
  .blok-footer {
    background: var(--blok-surface-1);
    border-block-start: 1px solid var(--blok-border-subtle);
    padding-inline: clamp(1rem, 3vw, 2rem);
    padding-block: 1rem;
    color: var(--blok-ink-secondary);
    font-size: 0.875rem;
  }
  .blok-stack {
    display: flex;
    flex-direction: column;
    gap: var(--blok-gap, var(--blok-space-4));
    padding: var(--blok-pad, 0);
    min-inline-size: 0;
  }
  .blok-row {
    display: flex;
    flex-flow: row wrap;
    flex-wrap: balance;
    align-items: safe center;
    gap: var(--blok-gap, var(--blok-space-3));
    padding: var(--blok-pad, 0);
    min-inline-size: 0;
  }
  .blok-row-end {
    margin-inline-start: auto;
  }
  .blok-split-grid {
    display: grid;
    grid-template-columns: repeat(auto-fit, minmax(min(100%, var(--blok-min-col, 14rem)), 1fr));
    gap: var(--blok-gap, var(--blok-space-4));
    padding: var(--blok-pad, 0);
    min-inline-size: 0;
  }
  .blok-card-subgrid-host {
    display: grid;
    grid-template-columns: repeat(auto-fill, minmax(min(100%, 21rem), 1fr));
    grid-auto-rows: auto;
    gap: var(--blok-gap, var(--blok-space-4));
    padding: var(--blok-pad, 0);
    min-inline-size: 0;
  }
  .blok-subgrid-card {
    container: card / inline-size;
    display: grid;
    grid-template-rows: auto 1fr auto;
    gap: var(--blok-gap, var(--blok-space-3));
    background: var(--blok-elev-bg, var(--blok-surface-1));
    border: 1px solid var(--blok-border-subtle);
    border-radius: var(--blok-radius-lg);
    padding: var(--blok-pad, var(--blok-space-4));
    min-inline-size: 0;
  }
  @supports (grid-template-rows: subgrid) {
    .blok-card-subgrid-host {
      grid-auto-rows: auto;
      row-gap: var(--blok-space-3);
      column-gap: var(--blok-space-4);
    }
    .blok-subgrid-card {
      grid-row: span 3;
      display: grid;
      grid-template-rows: auto 1fr auto;
      grid-template-rows: subgrid;
      row-gap: var(--blok-space-3);
    }
  }
  @container card (inline-size > 360px) {
    .blok-card-actions {
      display: flex;
      flex-wrap: wrap;
      gap: var(--blok-space-2);
    }
  }
  .blok-section {
    display: flex;
    flex-direction: column;
    gap: var(--blok-gap, var(--blok-space-4));
    padding: var(--blok-pad, 0);
    min-inline-size: 0;
  }
  .blok-section-header {
    display: flex;
    flex-wrap: wrap;
    align-items: baseline;
    justify-content: space-between;
    gap: var(--blok-space-2);
    border-block-end: 1px solid var(--blok-border-subtle);
    padding-block-end: var(--blok-space-2);
  }
  .blok-island {
    display: flex;
    flex-direction: column;
    gap: var(--blok-gap, var(--blok-space-3));
    padding: var(--blok-pad, var(--blok-space-3));
    background: var(--blok-elev-bg, var(--blok-surface-1));
    border: 1px solid var(--blok-border-subtle);
    border-radius: var(--blok-radius-md);
    min-inline-size: 0;
  }
  [data-blok-pad] {
    padding: var(--blok-pad);
  }
  [data-blok-gap] {
    gap: var(--blok-gap);
  }
  [data-blok-col-span] {
    grid-column: span var(--blok-col-span, 1);
  }
  [data-blok-container] {
    container-type: inline-size;
  }
  [data-blok-elev="canvas"] {
    --blok-elev-bg: var(--blok-canvas);
    background: var(--blok-canvas);
  }
  [data-blok-elev="surface-1"] {
    --blok-elev-bg: var(--blok-surface-1);
    background: var(--blok-surface-1);
  }
  [data-blok-elev="surface-2"] {
    --blok-elev-bg: var(--blok-surface-2);
    background: var(--blok-surface-2);
  }
  [data-blok-elev="elevated"] {
    --blok-elev-bg: var(--blok-elevated);
    background: var(--blok-elevated);
  }
  [data-blok-density="compact"] {
    --blok-target-min: ${TargetDensity.Compact.minTargetPx}px;
  }
  [data-blok-density="standard"] {
    --blok-target-min: ${TargetDensity.Standard.minTargetPx}px;
  }
  [data-blok-density="comfortable"] {
    --blok-target-min: ${TargetDensity.Comfortable.minTargetPx}px;
  }
}

@layer blok.surfaces {
  .blok-h1 {
    font-size: clamp(1.5rem, 2.5vw, 2.1rem);
    font-weight: 700;
    letter-spacing: -0.02em;
    line-height: 1.2;
  }
  .blok-h2 {
    font-size: clamp(1.15rem, 1.8vw, 1.4rem);
    font-weight: 650;
    letter-spacing: -0.015em;
  }
  .blok-h3 {
    font-size: 1.05rem;
    font-weight: 650;
  }
  .blok-h4, .blok-h5, .blok-h6 {
    font-size: 0.95rem;
    font-weight: 600;
  }
  .blok-subtitle {
    color: var(--blok-ink-secondary);
    font-size: 0.92rem;
  }
  .blok-text-mono {
    font-family: var(--blok-font-mono);
    font-size: 0.85rem;
  }
  .blok-panel {
    background: var(--blok-elev-bg, var(--blok-surface-1));
    border: 1px solid var(--blok-border-subtle);
    border-radius: var(--blok-radius-lg);
    padding: var(--blok-pad, var(--blok-space-4));
    min-inline-size: 0;
  }
  .blok-metric {
    background: var(--blok-surface-1);
    border: 1px solid var(--blok-border-subtle);
    border-radius: var(--blok-radius-lg);
    padding: var(--blok-space-4);
    display: flex;
    flex-direction: column;
    gap: var(--blok-space-2);
    min-inline-size: 0;
  }
  .blok-metric-label {
    font-size: 0.8rem;
    font-weight: 600;
    text-transform: uppercase;
    letter-spacing: 0.05em;
    color: var(--blok-ink-secondary);
  }
  .blok-metric-value {
    font-size: 1.65rem;
    font-weight: 700;
    font-variant-numeric: tabular-nums;
    color: var(--blok-tone-ink, var(--blok-ink-primary));
  }
  .blok-metric-delta {
    font-size: 0.82rem;
    color: var(--blok-ink-secondary);
  }
  .blok-badge {
    display: inline-flex;
    align-items: safe center;
    gap: 0.35rem;
    padding-inline: 0.6rem;
    padding-block: 0.2rem;
    border-radius: 999px;
    font-size: 0.78rem;
    font-weight: 600;
    border: 1px solid var(--blok-tone-border);
    background: var(--blok-tone-surface);
    color: var(--blok-tone-ink);
    white-space: nowrap;
  }
  .blok-button-wrap {
    display: inline-flex;
    flex-direction: column;
    gap: 0.25rem;
    min-inline-size: 0;
  }
  .blok-btn {
    display: inline-flex;
    align-items: safe center;
    justify-content: center;
    gap: 0.45rem;
    min-block-size: var(--blok-target-min, 36px);
    min-inline-size: var(--blok-target-min, 36px);
    padding-inline: 0.9rem;
    padding-block: 0.45rem;
    border-radius: var(--blok-radius-md);
    border: 1px solid var(--blok-tone-border);
    background: var(--blok-tone-surface);
    color: var(--blok-tone-ink);
    font-size: 0.875rem;
    font-weight: 600;
    cursor: pointer;
    transition: filter 120ms ease, transform 120ms ease;
  }
  .blok-btn:hover:not([aria-disabled="true"]) {
    filter: brightness(1.08);
  }
  .blok-btn[aria-disabled="true"] {
    cursor: not-allowed;
    opacity: 0.62;
    border-style: dashed;
  }
  .blok-guard-hint {
    font-size: 0.76rem;
    color: var(--blok-ink-secondary);
    max-inline-size: 32ch;
  }
  .blok-guard-hint[data-blocked="true"] {
    color: var(--blok-tone-danger-ink);
    background: var(--blok-tone-danger-surface);
    border: 1px solid var(--blok-tone-danger-border);
    padding-inline: 0.5rem;
    padding-block: 0.2rem;
    border-radius: var(--blok-radius-sm);
  }
  .blok-progress-wrap {
    display: flex;
    flex-direction: column;
    gap: 0.35rem;
    inline-size: 100%;
  }
  .blok-progress {
    inline-size: 100%;
    block-size: 0.7rem;
    accent-color: var(--blok-tone-border);
  }
  .blok-field {
    display: flex;
    flex-direction: column;
    gap: 0.3rem;
    min-inline-size: 0;
  }
  .blok-label {
    font-size: 0.85rem;
    font-weight: 600;
    color: var(--blok-ink-primary);
  }
  .blok-field-hint {
    font-size: 0.78rem;
    color: var(--blok-ink-secondary);
  }
  .blok-field-error {
    font-size: 0.8rem;
    font-weight: 600;
    color: var(--blok-tone-danger-ink);
  }
  .blok-input {
    min-block-size: 2.35rem;
    padding-inline: 0.75rem;
    padding-block: 0.45rem;
    border-radius: var(--blok-radius-md);
    border: 1px solid var(--blok-border-strong);
    background: var(--blok-surface-2);
    color: var(--blok-ink-primary);
    inline-size: 100%;
    min-inline-size: 0;
  }
  input[type="range"] {
    min-block-size: var(--blok-target-min, 36px);
    inline-size: 100%;
    cursor: pointer;
  }
  .blok-segmented {
    display: inline-flex;
    flex-wrap: wrap;
    gap: 0.25rem;
    padding: 0.25rem;
    border-radius: var(--blok-radius-md);
    background: var(--blok-surface-2);
    border: 1px solid var(--blok-border-subtle);
  }
  .blok-segmented-btn {
    min-block-size: 2rem;
    min-inline-size: 2rem;
    padding-inline: 0.75rem;
    padding-block: 0.3rem;
    border: 1px solid transparent;
    border-radius: var(--blok-radius-sm);
    background: transparent;
    color: var(--blok-ink-secondary);
    font-size: 0.84rem;
    font-weight: 600;
    cursor: pointer;
  }
  .blok-segmented-btn[aria-pressed="true"] {
    background: var(--blok-tone-accent-surface);
    color: var(--blok-tone-accent-ink);
    border-color: var(--blok-tone-accent-border);
  }
  .blok-code-block {
    margin: 0;
    padding: 0.75rem;
    border-radius: var(--blok-radius-md);
    background: var(--blok-canvas);
    border: 1px solid var(--blok-border-subtle);
    font-family: var(--blok-font-mono);
    font-size: 0.78rem;
    overflow-x: auto;
    overscroll-behavior: contain;
  }
  [data-tone="neutral"] {
    --blok-tone-surface: var(--blok-tone-neutral-surface);
    --blok-tone-ink: var(--blok-tone-neutral-ink);
    --blok-tone-border: var(--blok-tone-neutral-border);
  }
  [data-tone="accent"] {
    --blok-tone-surface: var(--blok-tone-accent-surface);
    --blok-tone-ink: var(--blok-tone-accent-ink);
    --blok-tone-border: var(--blok-tone-accent-border);
  }
  [data-tone="success"] {
    --blok-tone-surface: var(--blok-tone-success-surface);
    --blok-tone-ink: var(--blok-tone-success-ink);
    --blok-tone-border: var(--blok-tone-success-border);
  }
  [data-tone="warning"] {
    --blok-tone-surface: var(--blok-tone-warning-surface);
    --blok-tone-ink: var(--blok-tone-warning-ink);
    --blok-tone-border: var(--blok-tone-warning-border);
  }
  [data-tone="danger"] {
    --blok-tone-surface: var(--blok-tone-danger-surface);
    --blok-tone-ink: var(--blok-tone-danger-ink);
    --blok-tone-border: var(--blok-tone-danger-border);
  }
  [data-tone="cortex"] {
    --blok-tone-surface: var(--blok-tone-cortex-surface);
    --blok-tone-ink: var(--blok-tone-cortex-ink);
    --blok-tone-border: var(--blok-tone-cortex-border);
  }
  @media (pointer: coarse) {
    .blok-btn, .blok-segmented-btn {
      min-block-size: 2.75rem;
      min-inline-size: 2.75rem;
    }
  }
}

@layer blok.overlays {
  dialog.blok-dialog {
    inline-size: min(92vw, 38rem);
    max-block-size: 88dvh;
    overflow-y: auto;
    overscroll-behavior: contain;
    background: var(--blok-elevated);
    color: var(--blok-ink-primary);
    border: 1px solid var(--blok-border-strong);
    border-radius: var(--blok-radius-lg);
    padding: var(--blok-space-5);
    box-shadow: 0 24px 60px oklch(0% 0 0 / 0.45);
  }
  dialog.blok-dialog::backdrop {
    background: oklch(0% 0 0 / 0.58);
    backdrop-filter: blur(4px);
  }
  .blok-popover {
    max-inline-size: min(90vw, 24rem);
    padding: var(--blok-space-4);
    border-radius: var(--blok-radius-md);
    border: 1px solid var(--blok-border-strong);
    background: var(--blok-elevated);
    color: var(--blok-ink-primary);
    box-shadow: 0 16px 40px oklch(0% 0 0 / 0.35);
  }
  .blok-popover:is(:popover-open, .\:popover-open) {
    display: flex;
    flex-direction: column;
    gap: var(--blok-space-2);
  }
  @supports not selector(:popover-open) {
    [popover]:not(.\:popover-open) {
      display: none;
    }
  }
  @media (prefers-reduced-motion: reduce) {
    ::view-transition-group(*),
    ::view-transition-old(*),
    ::view-transition-new(*) {
      animation: none !important;
    }
    .blok-btn {
      transition: none;
    }
  }
}

@layer blok.cortex {
  .blok-cortex-drawer {
    position: fixed;
    inset-block: 0;
    inset-inline-end: 0;
    inline-size: min(96vw, 31rem);
    z-index: 50;
    background: var(--blok-elevated);
    border-inline-start: 2px solid var(--blok-tone-cortex-border);
    display: flex;
    flex-direction: column;
    box-shadow: -12px 0 40px oklch(0% 0 0 / 0.4);
  }
  .blok-cortex-drawer[hidden] {
    display: none;
  }
  .blok-cortex-header {
    padding: var(--blok-space-4);
    border-block-end: 1px solid var(--blok-border-subtle);
    display: flex;
    align-items: safe center;
    justify-content: space-between;
    gap: var(--blok-space-2);
    background: var(--blok-surface-1);
  }
  .blok-cortex-body {
    flex: 1 1 auto;
    overflow-y: auto;
    overscroll-behavior: contain;
    scrollbar-gutter: stable;
    padding: var(--blok-space-4);
    display: flex;
    flex-direction: column;
    gap: var(--blok-space-4);
  }
  .blok-cortex-card {
    background: var(--blok-surface-1);
    border: 1px solid var(--blok-border-subtle);
    border-radius: var(--blok-radius-md);
    padding: var(--blok-space-3);
    display: flex;
    flex-direction: column;
    gap: var(--blok-space-2);
  }
  .blok-rev-row {
    display: flex;
    align-items: safe center;
    justify-content: space-between;
    gap: var(--blok-space-2);
    padding: var(--blok-space-2);
    border-radius: var(--blok-radius-sm);
    background: var(--blok-surface-2);
    border: 1px solid var(--blok-border-subtle);
  }
  .blok-rev-row[data-active="true"] {
    border-color: var(--blok-tone-cortex-border);
    background: var(--blok-tone-cortex-surface);
    color: var(--blok-tone-cortex-ink);
  }
}
        """.trimIndent()
    }

    private fun emitTokenBlock(p: ThemePalette): String {
        val sb = StringBuilder()
        sb.appendLine("    --blok-canvas: ${p.canvas.toCss()};")
        sb.appendLine("    --blok-surface-1: ${p.surface1.toCss()};")
        sb.appendLine("    --blok-surface-2: ${p.surface2.toCss()};")
        sb.appendLine("    --blok-elevated: ${p.elevated.toCss()};")
        sb.appendLine("    --blok-border-subtle: ${p.borderSubtle.toCss()};")
        sb.appendLine("    --blok-border-strong: ${p.borderStrong.toCss()};")
        sb.appendLine("    --blok-ink-primary: ${p.inkPrimary.toCss()};")
        sb.appendLine("    --blok-ink-secondary: ${p.inkSecondary.toCss()};")
        sb.appendLine("    --blok-focus-ring: ${p.focusRing.toCss()};")
        for ((tone, pair) in p.tones) {
            val key = tone.name.lowercase()
            sb.appendLine("    --blok-tone-$key-surface: ${pair.surface.toCss()};")
            sb.appendLine("    --blok-tone-$key-ink: ${pair.ink.toCss()};")
            sb.appendLine("    --blok-tone-$key-border: ${pair.border.toCss()};")
        }
        return sb.toString().trimEnd()
    }
}
