package dev.blok.components.builder

import dev.blok.contract.BlokContract
import dev.blok.primitives.TextTone
import dev.blok.style.SurfaceTone

/**
 * Semantic status tone shared across badges, banners, progress gauges, charts, toasts, and stat
 * items in `:blok-components`.
 */
enum class SemanticTone {
    /** Neutral informational surface without semantic urgency. */
    Neutral,

    /** Soft tinted informational emphasis backed by [SurfaceTone.Info]. */
    Info,

    /** Positive completion or healthy verification state backed by [SurfaceTone.Success]. */
    Success,

    /** Caution or attention-required state backed by [SurfaceTone.Warning]. */
    Warning,

    /** Error, failure, or destructive risk state backed by [SurfaceTone.Danger]. */
    Danger,
}

/**
 * Maps a component-level [SemanticTone] to the corresponding `:blok-core` [SurfaceTone]
 * used when rendering badges, banners, toasts, and toned stat cards via [dev.blok.primitives.surface].
 *
 * @return Matching [SurfaceTone] carrying the verified surface, ink, and border token triad.
 */
fun SemanticTone.toSurfaceTone(): SurfaceTone = when (this) {
    SemanticTone.Neutral -> SurfaceTone.Neutral
    SemanticTone.Info -> SurfaceTone.Info
    SemanticTone.Success -> SurfaceTone.Success
    SemanticTone.Warning -> SurfaceTone.Warning
    SemanticTone.Danger -> SurfaceTone.Danger
}

/**
 * Resolves the CSS custom property expression used for accent fills, indicator tracks, sparklines,
 * and timeline marker dots for this [SemanticTone].
 *
 * @return CSS `var(...)` string referencing the tone's border/accent color token.
 */
fun SemanticTone.accentCssVar(): String = when (this) {
    SemanticTone.Neutral -> "var(--blok-tone-neutral-border)"
    SemanticTone.Info -> "var(--blok-tone-info-border)"
    SemanticTone.Success -> "var(--blok-tone-success-border)"
    SemanticTone.Warning -> "var(--blok-tone-warning-border)"
    SemanticTone.Danger -> "var(--blok-tone-danger-border)"
}

/**
 * Selects a contrast-safe secondary label/caption [TextTone] for the given [surfaceTone].
 *
 * Neutral structural surfaces use [TextTone.Secondary] for visual hierarchy, whereas
 * saturated semantic surfaces fall back to [TextTone.Primary] so foreground ink stays
 * WCAG/APCA compliant against the tinted surface background.
 *
 * @param surfaceTone Ambient [SurfaceTone] of the enclosing component surface.
 * @return Recommended [TextTone] for secondary captions and labels on [surfaceTone].
 */
fun secondaryTextToneFor(surfaceTone: SurfaceTone): TextTone = when (surfaceTone) {
    SurfaceTone.Canvas,
    SurfaceTone.Surface1,
    SurfaceTone.Surface2,
    SurfaceTone.Elevated,
    SurfaceTone.Neutral,
    -> TextTone.Secondary
    SurfaceTone.Accent,
    SurfaceTone.BrandSolid,
    SurfaceTone.Info,
    SurfaceTone.Success,
    SurfaceTone.Warning,
    SurfaceTone.Danger,
    SurfaceTone.Cortex,
    -> TextTone.Primary
}

/**
 * Selects a contrasting [SurfaceTone] for skeleton/loading placeholder blocks nested inside
 * [surfaceTone] so placeholders remain visually distinct without hardcoding colors.
 *
 * @param surfaceTone Enclosing card or panel [SurfaceTone].
 * @return Contrasting placeholder [SurfaceTone].
 */
fun placeholderToneFor(surfaceTone: SurfaceTone): SurfaceTone =
    if (surfaceTone == SurfaceTone.Surface2) SurfaceTone.Surface1 else SurfaceTone.Surface2

/**
 * Empty [BlokContract] supplied to [dev.blok.contract.ListHandle] by read-only tabular widgets
 * whose rows declare no per-row interactive contract handles.
 */
object EmptyRowContract : BlokContract()
