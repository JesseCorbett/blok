package dev.blok.style

import dev.blok.BlokInternal
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Internal stylesheet compiler that transforms a verified [ThemeSpec] and semantic layout
 * primitives into a structured `@layer` stylesheet (`blok.reset`, `blok.tokens`, `blok.layout`,
 * `blok.primitives`, `blok.surfaces`, `blok.overlays`, `blok.motion`, `blok.responsive`,
 * `blok.cortex`).
 *
 * Emits CSS logical properties, container queries, CSS subgrid, dynamic viewport units (with zero
 * raw `vw`/`vh`), safe alignment, perceptual OKLCH hover/active tokens, accessible `:focus-visible`
 * indicators, native dialog/popover styling, `prefers-contrast: more` high-contrast borders, and
 * `prefers-reduced-motion: reduce` motion zeroing. Used internally by `:blok-runtime` SSR and
 * Web Component renderers.
 */
@BlokInternal
object CssSynthesizer {
    /**
     * Synthesizes the complete `@layer`-scoped CSS stylesheet for both dark and light modes of
     * [theme], emitting custom properties for all 7 design-system dimensions (colors, typography,
     * shape, spacing, elevation/borders, motion, and interaction deltas).
     *
     * @param theme Verified [ThemeSpec] whose OKLCH palettes and design-system specs drive the
     *   emitted `--blok-*` custom properties.
     * @return Complete CSS text suitable for `<style>` injection or adopted stylesheets.
     */
    fun synthesize(theme: ThemeSpec): String {
        val darkVars = emitTokenBlock(theme.dark, theme.colors, theme.surfaceStyle)
        val lightVars = emitTokenBlock(theme.light, theme.colors, theme.surfaceStyle)
        val sharedVars = emitSharedDesignTokens(theme)
        val customToneSurfaceRules = emitCustomToneSurfaceRules(theme)
        val highContrastDarkBorder = theme.dark.borderSubtle.ensureContrast(theme.dark.surface1, 3.0).toCss()
        val highContrastLightBorder = theme.light.borderSubtle.ensureContrast(theme.light.surface1, 3.0).toCss()
        val disableViewTransitionsBlock = if (!theme.motion.enableViewTransitions) {
            """
  ::view-transition-group(*),
  ::view-transition-old(*),
  ::view-transition-new(*) {
    animation: none !important;
  }"""
        } else {
            ""
        }

        return """
@layer blok.reset, blok.tokens, blok.layout, blok.primitives, blok.surfaces, blok.overlays, blok.motion, blok.responsive, blok.cortex;

@layer blok.reset {
  *, *::before, *::after {
    box-sizing: border-box;
  }
  html {
    color-scheme: dark light;
    scrollbar-gutter: stable;
    font-family: var(--blok-font-sans);
    font-size: ${formatRem(theme.typography.baseSizeRem)};
    line-height: var(--blok-leading-normal);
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
    outline: var(--blok-focus-width) solid var(--blok-focus-ring);
    outline-offset: var(--blok-focus-offset);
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
    padding-inline: var(--blok-space-4);
    padding-block: var(--blok-space-2);
    border-radius: var(--blok-radius-control);
    background: var(--blok-brand-solid-surface);
    color: var(--blok-brand-solid-ink);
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
$sharedVars
  }
  :root[data-blok-theme="light"] {
    color-scheme: light;
$lightVars
  }
  @media (prefers-reduced-motion: reduce) {
    :root,
    :root[data-blok-theme="dark"],
    :root[data-blok-theme="light"] {
      --blok-duration-fast: 0ms;
      --blok-duration-normal: 0ms;
      --blok-duration-emphasized: 0ms;
      --blok-duration-slow: 0ms;
    }
  }
  @media (prefers-contrast: more) {
    :root,
    :root[data-blok-theme="dark"] {
      --blok-border-subtle: $highContrastDarkBorder;
      --blok-border-width: 2px;
    }
    :root[data-blok-theme="light"] {
      --blok-border-subtle: $highContrastLightBorder;
      --blok-border-width: 2px;
    }
  }
  @media (pointer: coarse) {
    :root,
    :root[data-blok-theme="dark"],
    :root[data-blok-theme="light"] {
      --blok-target-min: 44px;
    }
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
    padding-inline: var(--blok-control-pad-inline, var(--blok-space-3));
    padding-block: var(--blok-space-2);
    border-radius: var(--blok-radius-control, var(--blok-radius-md));
    border: var(--blok-border-width, 1px) solid var(--blok-btn-border, var(--blok-border-strong));
    background-color: var(--blok-btn-bg, var(--blok-surface-bg, var(--blok-surface-1)));
    color: var(--blok-btn-fg, var(--blok-surface-fg, var(--blok-ink-primary)));
    font: inherit;
    font-weight: 600;
    cursor: pointer;
    transition: background-color var(--blok-duration-fast) var(--blok-ease-standard),
                border-color var(--blok-duration-fast) var(--blok-ease-standard);
  }
  .blok-prim-button:hover:not(:disabled):not([aria-disabled="true"]) {
    background-color: var(--blok-btn-bg-hover, var(--blok-hover-surface));
  }
  .blok-prim-button:active:not(:disabled):not([aria-disabled="true"]) {
    background-color: var(--blok-btn-bg-active, var(--blok-active-surface));
  }
  .blok-prim-button:disabled,
  .blok-prim-button[aria-disabled="true"] {
    cursor: not-allowed;
    opacity: 0.62;
  }
  .blok-prim-button-compact {
    min-block-size: 24px;
    min-inline-size: 24px;
    padding-inline: var(--blok-space-1);
    padding-block: var(--blok-space-1);
  }
  .blok-prim-input {
    min-block-size: var(--blok-target-min, 36px);
    padding-inline: var(--blok-control-pad-inline, var(--blok-space-3));
    padding-block: var(--blok-space-2);
    border-radius: var(--blok-radius-control, var(--blok-radius-md));
    border: var(--blok-border-width, 1px) solid var(--blok-border-strong);
    background-color: var(--blok-surface-2);
    color: var(--blok-ink-primary);
    font: inherit;
    inline-size: 100%;
    min-inline-size: 0;
  }
  .blok-prim-form {
    display: flex;
    flex-direction: column;
    gap: var(--blok-space-4);
    min-inline-size: 0;
  }
  .blok-prim-checkbox {
    display: inline-flex;
    align-items: safe center;
    gap: var(--blok-space-2);
    min-block-size: var(--blok-target-min, 36px);
    min-inline-size: var(--blok-target-min, 36px);
    padding-block: var(--blok-space-1);
    cursor: pointer;
    user-select: none;
  }
  .blok-prim-checkbox input[type="checkbox"] {
    inline-size: 1.125rem;
    block-size: 1.125rem;
    margin: 0;
    flex-shrink: 0;
    accent-color: var(--blok-surface-accent, var(--blok-focus-ring));
    cursor: pointer;
  }
  .blok-prim-checkbox input[type="checkbox"]:disabled {
    cursor: not-allowed;
    opacity: 0.62;
  }
  .blok-prim-checkbox-strikethrough input[type="checkbox"]:checked + span,
  .blok-prim-checkbox-strikethrough:has(input[type="checkbox"]:checked) > span {
    text-decoration: line-through;
    opacity: 0.65;
  }
  .blok-prim-switch {
    display: inline-flex;
    align-items: safe center;
    justify-content: space-between;
    gap: var(--blok-space-3);
    min-block-size: var(--blok-target-min, 36px);
    min-inline-size: var(--blok-target-min, 36px);
    padding-inline: var(--blok-space-2);
    padding-block: var(--blok-space-1);
    border-radius: var(--blok-radius-control, var(--blok-radius-md));
    border: var(--blok-border-width, 1px) solid transparent;
    background-color: transparent;
    color: var(--blok-surface-fg, var(--blok-ink-primary));
    font: inherit;
    cursor: pointer;
    transition: background-color var(--blok-duration-fast) var(--blok-ease-standard);
  }
  .blok-prim-switch:hover:not(:disabled):not([aria-disabled="true"]) {
    background-color: var(--blok-surface-2-hover);
  }
  .blok-prim-switch[aria-disabled="true"],
  .blok-prim-switch:disabled {
    cursor: not-allowed;
    opacity: 0.62;
  }
  .blok-prim-switch-track {
    position: relative;
    display: inline-flex;
    align-items: center;
    inline-size: 2.75rem;
    block-size: 1.5rem;
    padding: 0.15rem;
    border-radius: 9999px;
    border: var(--blok-border-width, 1px) solid var(--blok-border-strong);
    background-color: var(--blok-surface-2);
    flex-shrink: 0;
    transition: background-color var(--blok-duration-fast) var(--blok-ease-standard),
                border-color var(--blok-duration-fast) var(--blok-ease-standard);
  }
  .blok-prim-switch[aria-checked="true"] .blok-prim-switch-track {
    background-color: var(--blok-brand-solid-surface);
    border-color: var(--blok-brand-solid-surface);
  }
  .blok-prim-switch-thumb {
    display: block;
    inline-size: 1.1rem;
    block-size: 1.1rem;
    border-radius: 9999px;
    background-color: var(--blok-ink-primary);
    transform: translateX(0);
    transition: transform var(--blok-duration-fast) var(--blok-ease-standard);
  }
  .blok-prim-switch[aria-checked="true"] .blok-prim-switch-thumb {
    background-color: var(--blok-brand-solid-ink);
    transform: translateX(1.2rem);
  }
  .blok-prim-textarea {
    min-block-size: 5.5rem;
    max-block-size: 24rem;
    padding-inline: var(--blok-control-pad-inline, var(--blok-space-3));
    padding-block: var(--blok-space-2);
    border-radius: var(--blok-radius-md);
    border: var(--blok-border-width, 1px) solid var(--blok-border-strong);
    background-color: var(--blok-surface-2);
    color: var(--blok-ink-primary);
    font: inherit;
    line-height: var(--blok-leading-normal);
    inline-size: 100%;
    min-inline-size: 0;
    resize: block;
  }
  @supports (field-sizing: content) {
    .blok-prim-textarea {
      field-sizing: content;
      max-block-size: 24rem;
    }
    .blok-prim-textarea.blok-prim-textarea-uncapped,
    .blok-prim-textarea-uncapped {
      max-block-size: none;
    }
  }
  .blok-prim-textarea.blok-prim-textarea-uncapped,
  .blok-prim-textarea-uncapped {
    max-block-size: none;
  }
  .blok-prim-swatch-group {
    display: inline-flex;
    flex-wrap: wrap;
    align-items: safe center;
    gap: var(--blok-space-1);
  }
  .blok-prim-swatch {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    min-inline-size: 24px;
    min-block-size: 24px;
    inline-size: 24px;
    block-size: 24px;
    padding: 0;
    border-radius: 9999px;
    border: 2px solid var(--blok-swatch-border, var(--blok-border-strong));
    background-color: var(--blok-swatch-bg, var(--blok-surface-2));
    cursor: pointer;
    transition: transform var(--blok-duration-fast) var(--blok-ease-standard),
                box-shadow var(--blok-duration-fast) var(--blok-ease-standard);
  }
  .blok-prim-swatch[aria-checked="true"] {
    box-shadow: 0 0 0 2px var(--blok-elevated), 0 0 0 4px var(--blok-swatch-ring, var(--blok-focus-ring));
  }
  .blok-prim-swatch:disabled,
  .blok-prim-swatch[aria-disabled="true"] {
    cursor: not-allowed;
    opacity: 0.55;
  }
  .blok-prim-progress-track {
    position: relative;
    inline-size: 100%;
    block-size: var(--blok-progress-height, 7px);
    border-radius: 9999px;
    background-color: var(--blok-progress-track-bg, var(--blok-surface-2));
    overflow: clip;
  }
  .blok-prim-progress-fill {
    block-size: 100%;
    border-radius: 9999px;
    background-color: var(--blok-progress-fill-bg, var(--blok-surface-accent, var(--blok-focus-ring)));
    background-image: var(--blok-progress-fill-image, none);
    transition: inline-size var(--blok-duration-normal) var(--blok-ease-standard);
  }
  .blok-prim-select {
    min-block-size: var(--blok-target-min, 36px);
    padding-inline: var(--blok-control-pad-inline, var(--blok-space-3));
    padding-block: var(--blok-space-2);
    border-radius: var(--blok-radius-control, var(--blok-radius-md));
    border: var(--blok-border-width, 1px) solid var(--blok-border-strong);
    background-color: var(--blok-surface-2);
    color: var(--blok-ink-primary);
    font: inherit;
    inline-size: 100%;
    min-inline-size: 0;
    cursor: pointer;
  }
  .blok-prim-select:disabled {
    cursor: not-allowed;
    opacity: 0.62;
  }
  .blok-prim-input.blok-prim-input-unstyled,
  .blok-prim-input-unstyled,
  .blok-prim-textarea.blok-prim-textarea-unstyled,
  .blok-prim-textarea-unstyled,
  .blok-prim-select.blok-prim-select-unstyled,
  .blok-prim-select-unstyled {
    border: none;
    background: transparent;
    padding-inline: 0;
    padding-block: 0;
    border-radius: 0;
    min-block-size: auto;
    box-shadow: none;
  }
  .blok-prim-select.blok-prim-select-unstyled,
  .blok-prim-select-unstyled {
    appearance: none;
    -webkit-appearance: none;
  }
  .blok-prim-input.blok-prim-input-unstyled:focus-visible,
  .blok-prim-input-unstyled:focus-visible,
  .blok-prim-textarea.blok-prim-textarea-unstyled:focus-visible,
  .blok-prim-textarea-unstyled:focus-visible,
  .blok-prim-select.blok-prim-select-unstyled:focus-visible,
  .blok-prim-select-unstyled:focus-visible {
    outline: none;
  }
  .blok-prim-link {
    display: inline-flex;
    align-items: safe center;
    gap: var(--blok-space-1);
    color: var(--blok-tone-accent-ink, var(--blok-focus-ring));
    text-decoration: underline;
    text-underline-offset: 0.18em;
    font-weight: 500;
    cursor: pointer;
    border-radius: var(--blok-radius-xs);
    transition: color var(--blok-duration-fast) var(--blok-ease-standard),
                background-color var(--blok-duration-fast) var(--blok-ease-standard);
  }
  .blok-prim-link:hover {
    text-decoration-thickness: 2px;
  }
  .blok-prim-link[data-variant="nav"] {
    min-block-size: var(--blok-target-min, 36px);
    min-inline-size: var(--blok-target-min, 36px);
    padding-inline: var(--blok-space-3);
    padding-block: var(--blok-space-2);
    border-radius: var(--blok-radius-control, var(--blok-radius-md));
    text-decoration: none;
    color: var(--blok-surface-fg, var(--blok-ink-primary));
  }
  .blok-prim-link[data-variant="nav"]:hover {
    background-color: var(--blok-surface-2-hover);
  }
  .blok-prim-link[data-variant="nav"][aria-current="page"] {
    background-color: var(--blok-tone-accent-surface);
    color: var(--blok-tone-accent-ink);
    font-weight: 600;
  }
  .blok-prim-link[data-variant="button"] {
    min-block-size: var(--blok-target-min, 36px);
    min-inline-size: var(--blok-target-min, 36px);
    padding-inline: var(--blok-control-pad-inline, var(--blok-space-3));
    padding-block: var(--blok-space-2);
    border-radius: var(--blok-radius-control, var(--blok-radius-md));
    border: var(--blok-border-width, 1px) solid var(--blok-border-strong);
    background-color: var(--blok-surface-1);
    color: var(--blok-ink-primary);
    text-decoration: none;
    font-weight: 600;
  }
  .blok-prim-link[data-variant="button"]:hover {
    background-color: var(--blok-surface-1-hover);
  }
  .blok-prim-number {
    display: flex;
    align-items: stretch;
    gap: var(--blok-space-1);
    inline-size: 100%;
    min-inline-size: 0;
  }
  .blok-prim-number-input {
    flex: 1 1 auto;
    font-variant-numeric: tabular-nums;
  }
  .blok-prim-number-unit {
    display: inline-flex;
    align-items: safe center;
    padding-inline: var(--blok-space-2);
    font-size: var(--blok-text-sm);
    color: var(--blok-ink-secondary);
    white-space: nowrap;
  }
  .blok-prim-file-drop {
    position: relative;
    display: flex;
    flex-direction: column;
    align-items: safe center;
    justify-content: center;
    gap: var(--blok-space-2);
    min-block-size: 6rem;
    padding-block: var(--blok-space-4);
    padding-inline: var(--blok-space-4);
    border-radius: var(--blok-radius-md);
    border: 2px dashed var(--blok-border-strong);
    background-color: var(--blok-surface-2);
    color: var(--blok-ink-primary);
    text-align: center;
    cursor: pointer;
    transition: border-color var(--blok-duration-fast) var(--blok-ease-standard),
                background-color var(--blok-duration-fast) var(--blok-ease-standard);
  }
  .blok-prim-file-drop:hover,
  .blok-prim-file-drop[data-drag-over="true"] {
    border-color: var(--blok-focus-ring);
    background-color: var(--blok-tone-accent-surface);
  }
  .blok-prim-file-drop:focus-within {
    outline: var(--blok-focus-width) solid var(--blok-focus-ring);
    outline-offset: var(--blok-focus-offset);
  }
  .blok-prim-file-drop[aria-disabled="true"] {
    cursor: not-allowed;
    opacity: 0.62;
  }
  .blok-prim-input[aria-invalid="true"],
  .blok-prim-textarea[aria-invalid="true"],
  .blok-prim-select[aria-invalid="true"],
  .blok-prim-file-drop[aria-invalid="true"] {
    border-color: var(--blok-tone-danger-border);
  }
  .blok-field-hint {
    font-size: var(--blok-text-xs);
    color: var(--blok-ink-secondary);
  }
  .blok-field-error {
    font-size: var(--blok-text-xs);
    font-weight: 600;
    color: var(--blok-tone-danger-ink);
  }
  [data-blok-anchor-name] {
    anchor-name: var(--blok-anchor-name);
  }
  @supports (anchor-name: --blok-test) and (position-area: block-end) {
    .blok-popover[data-blok-anchor] {
      inset: auto;
      margin: 0;
      margin-block-start: var(--blok-space-2);
      position-anchor: var(--blok-popover-anchor);
      position-area: block-end span-inline-end;
      position-try-fallbacks: flip-block, flip-inline, flip-block flip-inline;
    }
  }
  .blok-prim-scroll {
    overflow: auto;
    overscroll-behavior: contain;
    scrollbar-gutter: stable;
    min-inline-size: 0;
    min-block-size: 0;
  }
  .blok-prim-dialog {
    inline-size: min(calc(100% - 2rem), var(--blok-dialog-max-inline, 38rem));
    max-block-size: 88dvh;
    overflow: auto;
    overscroll-behavior: contain;
    background-color: var(--blok-surface-bg, var(--blok-elevated));
    color: var(--blok-surface-fg, var(--blok-ink-primary));
    border: var(--blok-border-width, 1px) solid var(--blok-border-strong);
    border-radius: var(--blok-radius-surface, var(--blok-radius-lg));
    padding: var(--blok-space-5);
    box-shadow: var(--blok-shadow-lg);
  }
  .blok-prim-dialog::backdrop {
    background: oklch(0% 0 0 / 0.58);
    backdrop-filter: blur(var(--blok-backdrop-blur));
  }
  @media (prefers-reduced-motion: no-preference) {
    @supports (interpolate-size: allow-keywords) {
      details.blok-prim-disclosure {
        interpolate-size: allow-keywords;
      }
      details.blok-prim-disclosure::details-content {
        block-size: 0;
        overflow-y: clip;
        opacity: 0;
        transition-property: block-size, opacity, content-visibility;
        transition-duration: var(--blok-duration-normal);
        transition-timing-function: var(--blok-ease-standard);
        transition-behavior: allow-discrete;
      }
      details.blok-prim-disclosure[open]::details-content {
        block-size: auto;
        opacity: 1;
      }
    }
  }
  :where(.blok-prim-button, .blok-prim-input, .blok-prim-textarea, .blok-prim-select, .blok-prim-switch, .blok-prim-link, .blok-prim-file-drop, [data-blok-prim] :is(a:any-link, button, input, select, textarea, summary, [tabindex])):focus-visible {
    outline: var(--blok-focus-width) solid var(--blok-focus-ring);
    outline-offset: var(--blok-focus-offset);
  }
}

@layer blok.layout {
  .blok-shell {
    container-type: inline-size;
    display: grid;
    grid-template-rows: auto 1fr auto;
    min-block-size: 100dvh;
    inline-size: 100%;
  }
  .blok-root {
    min-block-size: 100dvh;
    inline-size: 100%;
  }
  .blok-contents {
    display: contents;
  }
  .blok-contents[hidden] {
    display: none !important;
  }
  .blok-cols-grid {
    display: grid;
    grid-template-columns: repeat(var(--blok-grid-cols, 2), minmax(0, 1fr));
    gap: var(--blok-space-4);
    padding: 0;
    min-inline-size: 0;
  }
  .blok-header {
    position: sticky;
    inset-block-start: 0;
    z-index: 20;
    background: var(--blok-surface-1);
    border-block-end: var(--blok-border-width, 1px) solid var(--blok-border-subtle);
    padding-inline: clamp(1rem, 3%, 2rem);
    padding-block: 0.875rem;
    box-shadow: var(--blok-shadow-sm);
  }
  .blok-main {
    inline-size: min(100%, var(--blok-page-max-inline));
    margin-inline: auto;
    padding-inline: clamp(1rem, 3%, 2rem);
    padding-block: 1.5rem 3rem;
    display: flex;
    flex-direction: column;
    gap: var(--blok-space-6);
    min-inline-size: 0;
  }
  .blok-footer {
    background: var(--blok-surface-1);
    border-block-start: var(--blok-border-width, 1px) solid var(--blok-border-subtle);
    padding-inline: clamp(1rem, 3%, 2rem);
    padding-block: 1rem;
    color: var(--blok-ink-secondary);
    font-size: var(--blok-text-sm);
  }
  .blok-stack {
    display: flex;
    flex-direction: column;
    gap: var(--blok-space-4);
    padding: 0;
    min-inline-size: 0;
  }
  .blok-row {
    display: flex;
    flex-flow: row wrap;
    flex-wrap: balance;
    align-items: safe center;
    gap: var(--blok-space-3);
    padding: 0;
    min-inline-size: 0;
  }
  .blok-stack[hidden],
  .blok-row[hidden],
  [data-blok-node][hidden] {
    display: none !important;
  }
  .blok-row-end {
    margin-inline-start: auto;
  }
  .blok-split-grid {
    display: grid;
    grid-template-columns: repeat(auto-fit, minmax(min(100%, var(--blok-min-col, 14rem)), 1fr));
    gap: var(--blok-space-4);
    padding: 0;
    min-inline-size: 0;
  }
  .blok-card-subgrid-host {
    display: grid;
    grid-template-columns: repeat(auto-fill, minmax(min(100%, 21rem), 1fr));
    grid-auto-rows: auto;
    gap: var(--blok-space-4);
    padding: 0;
    min-inline-size: 0;
  }
  .blok-subgrid-card {
    container: card / inline-size;
    display: grid;
    grid-template-rows: auto 1fr auto;
    gap: var(--blok-space-3);
    background: var(--blok-elev-bg, var(--blok-surface-1));
    border: var(--blok-border-width, 1px) solid var(--blok-border-subtle);
    border-radius: var(--blok-radius-surface, var(--blok-radius-lg));
    padding: var(--blok-space-4);
    box-shadow: var(--blok-shadow-sm);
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
    gap: var(--blok-space-4);
    padding: 0;
    min-inline-size: 0;
  }
  .blok-section-header {
    display: flex;
    flex-wrap: wrap;
    align-items: baseline;
    justify-content: space-between;
    gap: var(--blok-space-2);
    border-block-end: var(--blok-border-width, 1px) solid var(--blok-border-subtle);
    padding-block-end: var(--blok-space-2);
  }
  .blok-island {
    display: flex;
    flex-direction: column;
    gap: var(--blok-space-3);
    padding: var(--blok-space-3);
    background: var(--blok-elev-bg, var(--blok-surface-1));
    border: var(--blok-border-width, 1px) solid var(--blok-border-subtle);
    border-radius: var(--blok-radius-md);
    box-shadow: var(--blok-shadow-sm);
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
    font-family: var(--blok-font-display);
    font-size: var(--blok-text-3xl);
    font-weight: var(--blok-heading-weight);
    letter-spacing: var(--blok-heading-tracking);
    line-height: var(--blok-leading-tight);
  }
  .blok-h2 {
    font-family: var(--blok-font-display);
    font-size: var(--blok-text-2xl);
    font-weight: var(--blok-heading-weight);
    letter-spacing: var(--blok-heading-tracking);
    line-height: var(--blok-leading-tight);
  }
  .blok-h3 {
    font-family: var(--blok-font-display);
    font-size: var(--blok-text-xl);
    font-weight: 650;
    line-height: var(--blok-leading-tight);
  }
  .blok-h4, .blok-h5, .blok-h6 {
    font-family: var(--blok-font-display);
    font-size: var(--blok-text-lg);
    font-weight: 600;
  }
  .blok-subtitle {
    color: var(--blok-ink-secondary);
    font-size: var(--blok-text-sm);
  }
  .blok-text-mono {
    font-family: var(--blok-font-mono);
    font-size: var(--blok-text-sm);
  }
  .blok-panel {
    background: var(--blok-elev-bg, var(--blok-surface-1));
    border: var(--blok-border-width, 1px) solid var(--blok-border-subtle);
    border-radius: var(--blok-radius-surface, var(--blok-radius-lg));
    padding: var(--blok-space-4);
    box-shadow: var(--blok-shadow-sm);
    min-inline-size: 0;
  }
  .blok-panel[data-blok-pad] {
    padding: var(--blok-pad);
  }
  .blok-metric {
    background: var(--blok-surface-1);
    border: var(--blok-border-width, 1px) solid var(--blok-border-subtle);
    border-radius: var(--blok-radius-surface, var(--blok-radius-lg));
    padding: var(--blok-space-4);
    box-shadow: var(--blok-shadow-sm);
    display: flex;
    flex-direction: column;
    gap: var(--blok-space-2);
    min-inline-size: 0;
  }
  .blok-metric-label {
    font-size: var(--blok-text-xs);
    font-weight: 600;
    text-transform: uppercase;
    letter-spacing: 0.05em;
    color: var(--blok-ink-secondary);
  }
  .blok-metric-value {
    font-size: var(--blok-text-2xl);
    font-weight: 700;
    font-variant-numeric: tabular-nums;
    color: var(--blok-tone-ink, var(--blok-ink-primary));
  }
  .blok-metric-delta {
    font-size: var(--blok-text-xs);
    color: var(--blok-ink-secondary);
  }
  .blok-badge {
    display: inline-flex;
    align-items: safe center;
    gap: 0.35rem;
    padding-inline: 0.6rem;
    padding-block: 0.2rem;
    border-radius: 999px;
    font-size: var(--blok-text-xs);
    font-weight: 600;
    border: var(--blok-border-width, 1px) solid var(--blok-tone-border);
    background: var(--blok-tone-surface);
    color: var(--blok-tone-ink);
    white-space: nowrap;
  }
  .blok-button-wrap {
    display: inline-flex;
    flex-direction: column;
    gap: var(--blok-space-1);
    min-inline-size: 0;
  }
  .blok-btn {
    display: inline-flex;
    align-items: safe center;
    justify-content: center;
    gap: 0.45rem;
    min-block-size: var(--blok-target-min, 36px);
    min-inline-size: var(--blok-target-min, 36px);
    padding-inline: var(--blok-control-pad-inline, 0.9rem);
    padding-block: 0.45rem;
    border-radius: var(--blok-radius-control, var(--blok-radius-md));
    border: var(--blok-border-width, 1px) solid var(--blok-tone-border);
    background: var(--blok-tone-surface);
    color: var(--blok-tone-ink);
    font-size: var(--blok-text-sm);
    font-weight: 600;
    cursor: pointer;
    transition: background-color var(--blok-duration-fast) var(--blok-ease-standard),
                border-color var(--blok-duration-fast) var(--blok-ease-standard);
  }
  .blok-btn:hover:not([aria-disabled="true"]) {
    background: var(--blok-tone-surface-hover, var(--blok-hover-surface));
  }
  .blok-btn:active:not([aria-disabled="true"]) {
    background: var(--blok-tone-surface-active, var(--blok-active-surface));
  }
  .blok-btn[aria-disabled="true"] {
    cursor: not-allowed;
    opacity: 0.62;
    border-style: dashed;
  }
  .blok-guard-hint {
    font-size: var(--blok-text-xs);
    color: var(--blok-ink-secondary);
    max-inline-size: 32ch;
  }
  .blok-guard-hint[data-blocked="true"] {
    color: var(--blok-tone-danger-ink);
    background: var(--blok-tone-danger-surface);
    border: var(--blok-border-width, 1px) solid var(--blok-tone-danger-border);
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
    font-size: var(--blok-text-sm);
    font-weight: 600;
    color: var(--blok-ink-primary);
  }
  .blok-field-hint {
    font-size: var(--blok-text-xs);
    color: var(--blok-ink-secondary);
  }
  .blok-field-error {
    font-size: var(--blok-text-xs);
    font-weight: 600;
    color: var(--blok-tone-danger-ink);
  }
  .blok-input {
    min-block-size: var(--blok-target-min, 36px);
    padding-inline: var(--blok-control-pad-inline, 0.75rem);
    padding-block: 0.45rem;
    border-radius: var(--blok-radius-control, var(--blok-radius-md));
    border: var(--blok-border-width, 1px) solid var(--blok-border-strong);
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
    border-radius: var(--blok-radius-control, var(--blok-radius-md));
    background: var(--blok-surface-2);
    border: var(--blok-border-width, 1px) solid var(--blok-border-subtle);
  }
  .blok-segmented-btn {
    min-block-size: var(--blok-target-min, 36px);
    min-inline-size: var(--blok-target-min, 36px);
    padding-inline: var(--blok-control-pad-inline, 0.75rem);
    padding-block: 0.3rem;
    border: var(--blok-border-width, 1px) solid transparent;
    border-radius: var(--blok-radius-control, var(--blok-radius-sm));
    background: transparent;
    color: var(--blok-ink-secondary);
    font-size: var(--blok-text-sm);
    font-weight: 600;
    cursor: pointer;
    transition: background-color var(--blok-duration-fast) var(--blok-ease-standard);
  }
  .blok-segmented-btn:hover:not([aria-pressed="true"]):not(:disabled) {
    background: var(--blok-surface-2-hover);
  }
  .blok-segmented-btn:active:not([aria-pressed="true"]):not(:disabled) {
    background: var(--blok-surface-2-active);
  }
  .blok-segmented-btn[aria-pressed="true"] {
    background: var(--blok-tone-accent-surface);
    color: var(--blok-tone-accent-ink);
    border-color: var(--blok-tone-accent-border);
  }
  .blok-code-block {
    margin: 0;
    padding: var(--blok-space-3);
    border-radius: var(--blok-radius-md);
    background: var(--blok-canvas);
    border: var(--blok-border-width, 1px) solid var(--blok-border-subtle);
    font-family: var(--blok-font-mono);
    font-size: var(--blok-text-xs);
    overflow-x: auto;
    overscroll-behavior: contain;
  }
  [data-tone="neutral"] {
    --blok-tone-surface: var(--blok-tone-neutral-surface);
    --blok-tone-surface-hover: var(--blok-tone-neutral-surface-hover);
    --blok-tone-surface-active: var(--blok-tone-neutral-surface-active);
    --blok-tone-ink: var(--blok-tone-neutral-ink);
    --blok-tone-border: var(--blok-tone-neutral-border);
  }
  [data-tone="accent"] {
    --blok-tone-surface: var(--blok-tone-accent-surface);
    --blok-tone-surface-hover: var(--blok-tone-accent-surface-hover);
    --blok-tone-surface-active: var(--blok-tone-accent-surface-active);
    --blok-tone-ink: var(--blok-tone-accent-ink);
    --blok-tone-border: var(--blok-tone-accent-border);
  }
  [data-tone="info"] {
    --blok-tone-surface: var(--blok-tone-info-surface);
    --blok-tone-surface-hover: var(--blok-tone-info-surface-hover);
    --blok-tone-surface-active: var(--blok-tone-info-surface-active);
    --blok-tone-ink: var(--blok-tone-info-ink);
    --blok-tone-border: var(--blok-tone-info-border);
  }
  [data-tone="brand-solid"],
  [data-tone="brandsolid"] {
    --blok-tone-surface: var(--blok-brand-solid-surface);
    --blok-tone-surface-hover: var(--blok-brand-solid-surface-hover);
    --blok-tone-surface-active: var(--blok-brand-solid-surface-active);
    --blok-tone-ink: var(--blok-brand-solid-ink);
    --blok-tone-border: var(--blok-brand-solid-surface);
  }
  [data-tone="success"] {
    --blok-tone-surface: var(--blok-tone-success-surface);
    --blok-tone-surface-hover: var(--blok-tone-success-surface-hover);
    --blok-tone-surface-active: var(--blok-tone-success-surface-active);
    --blok-tone-ink: var(--blok-tone-success-ink);
    --blok-tone-border: var(--blok-tone-success-border);
  }
  [data-tone="warning"] {
    --blok-tone-surface: var(--blok-tone-warning-surface);
    --blok-tone-surface-hover: var(--blok-tone-warning-surface-hover);
    --blok-tone-surface-active: var(--blok-tone-warning-surface-active);
    --blok-tone-ink: var(--blok-tone-warning-ink);
    --blok-tone-border: var(--blok-tone-warning-border);
  }
  [data-tone="danger"] {
    --blok-tone-surface: var(--blok-tone-danger-surface);
    --blok-tone-surface-hover: var(--blok-tone-danger-surface-hover);
    --blok-tone-surface-active: var(--blok-tone-danger-surface-active);
    --blok-tone-ink: var(--blok-tone-danger-ink);
    --blok-tone-border: var(--blok-tone-danger-border);
  }
  [data-tone="cortex"] {
    --blok-tone-surface: var(--blok-tone-cortex-surface);
    --blok-tone-surface-hover: var(--blok-tone-cortex-surface-hover);
    --blok-tone-surface-active: var(--blok-tone-cortex-surface-active);
    --blok-tone-ink: var(--blok-tone-cortex-ink);
    --blok-tone-border: var(--blok-tone-cortex-border);
  }$customToneSurfaceRules
  @media (pointer: coarse) {
    .blok-btn, .blok-prim-button:not(.blok-prim-button-compact), .blok-segmented-btn {
      min-block-size: 44px;
      min-inline-size: 44px;
    }
  }
}

@layer blok.overlays {
  dialog.blok-dialog {
    inline-size: min(calc(100% - 2rem), var(--blok-dialog-max-inline, 38rem));
    max-block-size: 88dvh;
    overflow-y: auto;
    overscroll-behavior: contain;
    background: var(--blok-elevated);
    color: var(--blok-ink-primary);
    border: var(--blok-border-width, 1px) solid var(--blok-border-strong);
    border-radius: var(--blok-radius-surface, var(--blok-radius-lg));
    padding: var(--blok-space-5);
    box-shadow: var(--blok-shadow-lg);
  }
  dialog.blok-dialog::backdrop {
    background: oklch(0% 0 0 / 0.58);
    backdrop-filter: blur(var(--blok-backdrop-blur));
  }
  .blok-popover {
    max-inline-size: min(calc(100% - 2rem), 24rem);
    padding: var(--blok-space-4);
    border-radius: var(--blok-radius-md);
    border: var(--blok-border-width, 1px) solid var(--blok-border-strong);
    background: var(--blok-elevated);
    color: var(--blok-ink-primary);
    box-shadow: var(--blok-shadow-md);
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
  dialog.blok-prim-dialog,
  dialog.blok-dialog,
  .blok-popover {
    opacity: 0;
    transition-property: opacity, transform, display, overlay;
    transition-duration: var(--blok-duration-normal);
    transition-timing-function: var(--blok-ease-exit);
    transition-behavior: allow-discrete;
  }
  dialog.blok-prim-dialog[open],
  dialog.blok-dialog[open],
  .blok-popover:is(:popover-open, .\:popover-open) {
    opacity: 1;
    transition-timing-function: var(--blok-ease-enter);
  }
  @starting-style {
    dialog.blok-prim-dialog[open],
    dialog.blok-dialog[open],
    .blok-popover:is(:popover-open, .\:popover-open) {
      opacity: 0;
    }
  }
  dialog.blok-prim-dialog::backdrop,
  dialog.blok-dialog::backdrop {
    opacity: 0;
    transition-property: opacity, display, overlay;
    transition-duration: var(--blok-duration-normal);
    transition-timing-function: var(--blok-ease-standard);
    transition-behavior: allow-discrete;
  }
  dialog.blok-prim-dialog[open]::backdrop,
  dialog.blok-dialog[open]::backdrop {
    opacity: 1;
  }
  @starting-style {
    dialog.blok-prim-dialog[open]::backdrop,
    dialog.blok-dialog[open]::backdrop {
      opacity: 0;
    }
  }
  @media (prefers-reduced-motion: no-preference) {
    dialog.blok-prim-dialog,
    dialog.blok-dialog,
    .blok-popover {
      transform: translateY(0.5rem) scale(0.98);
    }
    dialog.blok-prim-dialog[open],
    dialog.blok-dialog[open],
    .blok-popover:is(:popover-open, .\:popover-open) {
      transform: translateY(0) scale(1);
    }
    @starting-style {
      dialog.blok-prim-dialog[open],
      dialog.blok-dialog[open],
      .blok-popover:is(:popover-open, .\:popover-open) {
        transform: translateY(0.5rem) scale(0.98);
      }
    }
    [data-blok-container="drawer-end"] {
      transform: translateX(100%);
    }
    [data-blok-container="drawer-end"][open] {
      transform: translateX(0);
    }
    @starting-style {
      [data-blok-container="drawer-end"][open] {
        transform: translateX(100%);
      }
    }
    [data-blok-container="drawer-start"] {
      transform: translateX(-100%);
    }
    [data-blok-container="drawer-start"][open] {
      transform: translateX(0);
    }
    @starting-style {
      [data-blok-container="drawer-start"][open] {
        transform: translateX(-100%);
      }
    }
    [data-blok-container="drawer-bottom"] {
      transform: translateY(100%);
    }
    [data-blok-container="drawer-bottom"][open] {
      transform: translateY(0);
    }
    @starting-style {
      [data-blok-container="drawer-bottom"][open] {
        transform: translateY(100%);
      }
    }
  }$disableViewTransitionsBlock
  @media (prefers-reduced-motion: reduce) {
    ::view-transition-group(*),
    ::view-transition-old(*),
    ::view-transition-new(*) {
      animation: none !important;
    }
    .blok-btn,
    .blok-prim-button,
    .blok-prim-switch,
    .blok-prim-switch-track,
    .blok-prim-switch-thumb,
    .blok-prim-link,
    .blok-prim-file-drop,
    .blok-segmented-btn {
      transition: none;
    }
  }
}

@layer blok.motion {
  @keyframes blok-fade-in {
    from { opacity: 0; }
    to { opacity: 1; }
  }
  @keyframes blok-slide-up {
    from { opacity: 0; translate: 0 0.75rem; }
    to { opacity: 1; translate: 0 0; }
  }
  @keyframes blok-slide-down {
    from { opacity: 0; translate: 0 -0.75rem; }
    to { opacity: 1; translate: 0 0; }
  }
  @keyframes blok-slide-in-start {
    from { opacity: 0; translate: -1rem 0; }
    to { opacity: 1; translate: 0 0; }
  }
  @keyframes blok-slide-in-end {
    from { opacity: 0; translate: 1rem 0; }
    to { opacity: 1; translate: 0 0; }
  }
  @keyframes blok-scale-in {
    from { opacity: 0; scale: 0.95; }
    to { opacity: 1; scale: 1; }
  }
  @keyframes blok-pop-in {
    from { opacity: 0; scale: 0.9; }
    to { opacity: 1; scale: 1; }
  }
  @keyframes blok-spin {
    from { rotate: 0deg; }
    to { rotate: 360deg; }
  }
  @keyframes blok-pulse {
    0%, 100% { opacity: 1; }
    50% { opacity: 0.55; }
  }
  @keyframes blok-shimmer {
    0%, 100% { opacity: 0.55; }
    50% { opacity: 0.95; }
  }
  @keyframes blok-scroll-reveal-fade {
    from { opacity: 0; }
    to { opacity: 1; }
  }
  @keyframes blok-scroll-reveal-slide-up {
    from { opacity: 0; translate: 0 1.5rem; }
    to { opacity: 1; translate: 0 0; }
  }
  @keyframes blok-scroll-reveal-scale-in {
    from { opacity: 0; scale: 0.94; }
    to { opacity: 1; scale: 1; }
  }
  @keyframes blok-scroll-progress-scale-x {
    from { transform: scaleX(0); transform-origin: 0% 50%; }
    to { transform: scaleX(1); transform-origin: 0% 50%; }
  }
  @media (prefers-reduced-motion: no-preference) {
    [data-blok-motion="fade-in"] {
      animation: blok-fade-in var(--blok-duration-normal) var(--blok-ease-enter) both;
    }
    [data-blok-motion="slide-up"] {
      animation: blok-slide-up var(--blok-duration-normal) var(--blok-ease-enter) both;
    }
    [data-blok-motion="slide-down"] {
      animation: blok-slide-down var(--blok-duration-normal) var(--blok-ease-enter) both;
    }
    [data-blok-motion="slide-in-start"] {
      animation: blok-slide-in-start var(--blok-duration-normal) var(--blok-ease-enter) both;
    }
    [data-blok-motion="slide-in-end"] {
      animation: blok-slide-in-end var(--blok-duration-normal) var(--blok-ease-enter) both;
    }
    [data-blok-motion="scale-in"] {
      animation: blok-scale-in var(--blok-duration-normal) var(--blok-ease-enter) both;
    }
    [data-blok-motion="pop-in"] {
      animation: blok-pop-in var(--blok-duration-emphasized) var(--blok-ease-spring) both;
    }
    [data-blok-motion="spin"] {
      animation: blok-spin 1000ms linear infinite;
    }
    [data-blok-motion="pulse"] {
      animation: blok-pulse 1600ms ease-in-out infinite;
    }
    [data-blok-motion="shimmer"] {
      animation: blok-shimmer 1800ms linear infinite;
    }
  }
}

@layer blok.responsive {
}

@layer blok.cortex {
  .blok-cortex-drawer {
    position: fixed;
    inset-block: 0;
    inset-inline-end: 0;
    inline-size: min(calc(100% - 1rem), 31rem);
    z-index: 50;
    background: var(--blok-elevated);
    border-inline-start: 2px solid var(--blok-tone-cortex-border);
    display: flex;
    flex-direction: column;
    box-shadow: var(--blok-shadow-lg);
  }
  .blok-cortex-drawer[hidden] {
    display: none;
  }
  .blok-cortex-header {
    padding: var(--blok-space-4);
    border-block-end: var(--blok-border-width, 1px) solid var(--blok-border-subtle);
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
    border: var(--blok-border-width, 1px) solid var(--blok-border-subtle);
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
    border: var(--blok-border-width, 1px) solid var(--blok-border-subtle);
  }
  .blok-rev-row[data-active="true"] {
    border-color: var(--blok-tone-cortex-border);
    background: var(--blok-tone-cortex-surface);
    color: var(--blok-tone-cortex-ink);
  }
}
        """.trimIndent()
    }

    private fun emitTokenBlock(
        p: ThemePalette,
        colors: ColorProfile,
        surfaceStyle: SurfaceStyle,
    ): String {
        val sb = StringBuilder()
        sb.appendLine("    --blok-canvas: ${p.canvas.toCss()};")
        sb.appendLine("    --blok-surface-1: ${p.surface1.toCss()};")
        sb.appendLine("    --blok-surface-1-hover: ${p.surface1Hover.toCss()};")
        sb.appendLine("    --blok-surface-1-active: ${p.surface1Active.toCss()};")
        sb.appendLine("    --blok-surface-2: ${p.surface2.toCss()};")
        sb.appendLine("    --blok-surface-2-hover: ${p.surface2Hover.toCss()};")
        sb.appendLine("    --blok-surface-2-active: ${p.surface2Active.toCss()};")
        sb.appendLine("    --blok-elevated: ${p.elevated.toCss()};")
        sb.appendLine("    --blok-border-subtle: ${p.borderSubtle.toCss()};")
        sb.appendLine("    --blok-border-strong: ${p.borderStrong.toCss()};")
        sb.appendLine("    --blok-ink-primary: ${p.inkPrimary.toCss()};")
        sb.appendLine("    --blok-ink-secondary: ${p.inkSecondary.toCss()};")
        sb.appendLine("    --blok-ink-muted: ${p.inkMuted.toCss()};")
        sb.appendLine("    --blok-focus-ring: ${p.focusRing.toCss()};")
        sb.appendLine("    --blok-brand-solid-surface: ${p.brandSolidSurface.toCss()};")
        sb.appendLine("    --blok-brand-solid-surface-hover: ${p.brandSolidSurfaceHover.toCss()};")
        sb.appendLine("    --blok-brand-solid-surface-active: ${p.brandSolidSurfaceActive.toCss()};")
        sb.appendLine("    --blok-brand-solid-ink: ${p.brandSolidInk.toCss()};")
        sb.appendLine("    --blok-ink-on-brand: var(--blok-brand-solid-ink);")
        sb.appendLine("    --blok-hover-surface: var(--blok-surface-1-hover);")
        sb.appendLine("    --blok-active-surface: var(--blok-surface-1-active);")
        sb.appendLine("    --blok-tone-brandsolid-surface: var(--blok-brand-solid-surface);")
        sb.appendLine("    --blok-tone-brandsolid-surface-hover: var(--blok-brand-solid-surface-hover);")
        sb.appendLine("    --blok-tone-brandsolid-surface-active: var(--blok-brand-solid-surface-active);")
        sb.appendLine("    --blok-tone-brandsolid-ink: var(--blok-brand-solid-ink);")
        sb.appendLine("    --blok-tone-brandsolid-border: var(--blok-brand-solid-surface);")

        for ((tone, pair) in p.tones) {
            val key = tone.name.lowercase()
            sb.appendLine("    --blok-tone-$key-surface: ${pair.surface.toCss()};")
            sb.appendLine("    --blok-tone-$key-surface-hover: ${pair.surfaceHover.toCss()};")
            sb.appendLine("    --blok-tone-$key-surface-active: ${pair.surfaceActive.toCss()};")
            sb.appendLine("    --blok-tone-$key-ink: ${pair.ink.toCss()};")
            sb.appendLine("    --blok-tone-$key-border: ${pair.border.toCss()};")
        }

        val (shadowSm, shadowMd, shadowLg, blur) = synthesizeShadows(p.mode, colors, surfaceStyle)
        sb.appendLine("    --blok-shadow-sm: $shadowSm;")
        sb.appendLine("    --blok-shadow-md: $shadowMd;")
        sb.appendLine("    --blok-shadow-lg: $shadowLg;")
        sb.appendLine("    --blok-backdrop-blur: $blur;")
        return sb.toString().trimEnd()
    }

    private fun emitSharedDesignTokens(theme: ThemeSpec): String {
        val sb = StringBuilder()
        val targetMinPx = max(24, theme.targetDensity.minTargetPx)
        val unit = theme.spacing.baseUnitRem * theme.spacing.densityScale
        val typo = theme.typography
        val shape = theme.shape
        val motion = theme.motion
        val interaction = theme.interaction

        val r = typo.scale.ratio
        val base = typo.baseSizeRem
        val textXs = formatRem(max(0.75, base / r))
        val textSm = formatRem(max(0.8125, base / r.pow(0.5)))
        val textMd = formatRem(base)
        val textLg = fluidScale(base * r.pow(0.5), base * r, 0.35)
        val textXl = fluidScale(base * r, base * r.pow(1.5), 0.65)
        val text2xl = fluidScale(base * r.pow(1.25), base * r.pow(2.0), 1.0)
        val text3xl = fluidScale(base * r.pow(1.75), base * r.pow(3.0), 1.5)

        val focusOffsetPx = if (shape.pillControls) {
            max(interaction.focusRingOffsetPx, 4)
        } else {
            interaction.focusRingOffsetPx
        }
        val controlPadInline = if (shape.pillControls) {
            "calc(var(--blok-space-4) + 0.25rem)"
        } else {
            "var(--blok-space-3)"
        }

        // Hit target & spacing tokens (Dimension 4)
        sb.appendLine("    --blok-target-min: ${targetMinPx}px;")
        sb.appendLine("    --blok-space-1: ${formatRem(unit * 1.0)};")
        sb.appendLine("    --blok-space-2: ${formatRem(unit * 2.0)};")
        sb.appendLine("    --blok-space-3: ${formatRem(unit * 3.0)};")
        sb.appendLine("    --blok-space-4: ${formatRem(unit * 4.0)};")
        sb.appendLine("    --blok-space-5: ${formatRem(unit * 6.0)};")
        sb.appendLine("    --blok-space-6: ${formatRem(unit * 8.0)};")
        sb.appendLine("    --blok-space-7: ${formatRem(unit * 12.0)};")
        sb.appendLine("    --blok-space-8: ${formatRem(unit * 16.0)};")
        sb.appendLine("    --blok-page-max-inline: ${theme.spacing.pageMaxInline.cssValue};")
        sb.appendLine("    --blok-prose-max-inline: ${theme.spacing.proseMaxInline.cssValue};")
        sb.appendLine("    --blok-sidebar-inline: ${theme.spacing.sidebarInline.cssValue};")

        // Typography tokens (Dimension 2)
        sb.appendLine("    --blok-font-sans: ${typo.fontSans};")
        sb.appendLine("    --blok-font-display: ${typo.fontDisplay};")
        sb.appendLine("    --blok-font-mono: ${typo.fontMono};")
        sb.appendLine("    --blok-heading-weight: ${typo.headingWeight};")
        sb.appendLine("    --blok-heading-tracking: ${typo.headingTracking};")
        sb.appendLine("    --blok-measure: ${typo.lineMeasureCh}ch;")
        sb.appendLine("    --blok-leading-tight: 1.2;")
        sb.appendLine("    --blok-leading-normal: 1.5;")
        sb.appendLine("    --blok-leading-relaxed: 1.65;")
        sb.appendLine("    --blok-text-xs: $textXs;")
        sb.appendLine("    --blok-text-sm: $textSm;")
        sb.appendLine("    --blok-text-md: $textMd;")
        sb.appendLine("    --blok-text-lg: $textLg;")
        sb.appendLine("    --blok-text-xl: $textXl;")
        sb.appendLine("    --blok-text-2xl: $text2xl;")
        sb.appendLine("    --blok-text-3xl: $text3xl;")

        // Shape & radius tokens (Dimension 3)
        sb.appendLine("    --blok-radius-xs: ${formatRadius(shape.radiusXsRem)};")
        sb.appendLine("    --blok-radius-sm: ${formatRadius(shape.radiusSmRem)};")
        sb.appendLine("    --blok-radius-md: ${formatRadius(shape.radiusMdRem)};")
        sb.appendLine("    --blok-radius-lg: ${formatRadius(shape.radiusLgRem)};")
        sb.appendLine("    --blok-radius-xl: ${formatRadius(shape.radiusXlRem)};")
        sb.appendLine("    --blok-radius-control: ${if (shape.pillControls) "9999px" else "var(--blok-radius-md)"};")
        sb.appendLine("    --blok-radius-surface: var(--blok-radius-lg);")
        sb.appendLine("    --blok-control-pad-inline: $controlPadInline;")

        // Border width (Dimension 5)
        sb.appendLine("    --blok-border-width: ${theme.borderWidthPx}px;")

        // Motion tokens (Dimension 6)
        sb.appendLine("    --blok-duration-fast: ${motion.fastMs}ms;")
        sb.appendLine("    --blok-duration-normal: ${motion.normalMs}ms;")
        sb.appendLine("    --blok-duration-emphasized: ${motion.emphasizedMs}ms;")
        sb.appendLine("    --blok-duration-slow: ${motion.slowMs}ms;")
        sb.appendLine("    --blok-ease-standard: ${motion.easingStandard};")
        sb.appendLine("    --blok-ease-enter: ${motion.easingEnter};")
        sb.appendLine("    --blok-ease-exit: ${motion.easingExit};")
        sb.appendLine("    --blok-ease-spring: ${motion.easingSpring};")

        // Interaction tokens (Dimension 7)
        sb.appendLine("    --blok-focus-width: ${interaction.focusRingWidthPx}px;")
        sb.appendLine("    --blok-focus-offset: ${focusOffsetPx}px;")

        // Custom OKLCH tone palettes (ThemeSpec.customTones)
        for ((toneName, spec) in theme.customTones) {
            sb.appendLine("    --blok-ct-$toneName-bg: ${spec.bg.toCss()};")
            sb.appendLine("    --blok-ct-$toneName-fg: ${spec.fg.toCss()};")
            sb.appendLine("    --blok-ct-$toneName-border: ${spec.border.toCss()};")
            sb.appendLine("    --blok-ct-$toneName-accent: ${spec.accent.toCss()};")
            spec.bgGradientEnd?.let { endColor ->
                sb.appendLine("    --blok-ct-$toneName-bg-end: ${endColor.toCss()};")
                sb.appendLine(
                    "    --blok-ct-$toneName-bg-image: linear-gradient(${spec.gradientAngleDeg}deg, ${spec.bg.toCss()}, ${endColor.toCss()});",
                )
            }
        }

        return sb.toString().trimEnd()
    }

    private fun emitCustomToneSurfaceRules(theme: ThemeSpec): String {
        if (theme.customTones.isEmpty()) return ""
        val sb = StringBuilder()
        for ((toneName, spec) in theme.customTones) {
            sb.appendLine()
            sb.appendLine("  [data-blok-custom-tone=\"$toneName\"] {")
            sb.appendLine("    --blok-surface-bg: var(--blok-ct-$toneName-bg);")
            sb.appendLine("    --blok-surface-fg: var(--blok-ct-$toneName-fg);")
            sb.appendLine("    --blok-surface-fg-secondary: var(--blok-ct-$toneName-fg);")
            sb.appendLine("    --blok-surface-border: var(--blok-ct-$toneName-border);")
            sb.appendLine("    --blok-surface-accent: var(--blok-ct-$toneName-accent);")
            sb.appendLine("    background-color: var(--blok-ct-$toneName-bg);")
            if (spec.bgGradientEnd != null) {
                sb.appendLine("    background-image: var(--blok-ct-$toneName-bg-image);")
            }
            sb.appendLine("    color: var(--blok-ct-$toneName-fg);")
            sb.appendLine("    border-color: var(--blok-ct-$toneName-border);")
            sb.appendLine("    accent-color: var(--blok-ct-$toneName-accent);")
            sb.append("  }")
        }
        return sb.toString()
    }

    private data class ShadowSet(
        val sm: String,
        val md: String,
        val lg: String,
        val blur: String,
    )

    private fun synthesizeShadows(
        mode: ThemeMode,
        colors: ColorProfile,
        surfaceStyle: SurfaceStyle,
    ): ShadowSet {
        val isDark = mode == ThemeMode.Dark
        val tintC = (0.024 * colors.neutralChromaScale).coerceIn(0.0, 0.03)
        val shadowBaseL = if (isDark) 0.06 else 0.22
        fun tint(alpha: Double): String = Oklch(shadowBaseL, tintC, colors.neutralHue, alpha).toCss()

        return when (surfaceStyle) {
            SurfaceStyle.FlatBordered,
            SurfaceStyle.HighContrastBordered,
            -> ShadowSet(
                sm = "none",
                md = "none",
                lg = "none",
                blur = "2px",
            )
            SurfaceStyle.SubtleShadow -> ShadowSet(
                sm = "0 1px 2px ${tint(if (isDark) 0.35 else 0.08)}",
                md = "0 6px 18px ${tint(if (isDark) 0.42 else 0.12)}",
                lg = "0 18px 44px ${tint(if (isDark) 0.50 else 0.16)}",
                blur = "4px",
            )
            SurfaceStyle.LayeredElevated -> ShadowSet(
                sm = "0 2px 6px ${tint(if (isDark) 0.44 else 0.11)}",
                md = "0 12px 28px ${tint(if (isDark) 0.52 else 0.16)}",
                lg = "0 24px 60px ${tint(if (isDark) 0.60 else 0.22)}",
                blur = "6px",
            )
        }
    }

    private fun fluidScale(minRem: Double, maxRem: Double, cqiSlope: Double): String {
        val lo = formatRem(minRem)
        val hi = formatRem(max(minRem, maxRem))
        return "clamp($lo, calc($lo + ${formatNumber(cqiSlope)}cqi), $hi)"
    }

    private fun formatRadius(rem: Double): String = if (rem <= 0.0) "0" else formatRem(rem)

    private fun formatRem(value: Double): String = "${formatNumber(value)}rem"

    private fun formatNumber(value: Double): String {
        val rounded = (value * 1000.0).roundToInt() / 1000.0
        val asLong = rounded.toLong()
        return if (rounded == asLong.toDouble()) asLong.toString() else rounded.toString()
    }
}
