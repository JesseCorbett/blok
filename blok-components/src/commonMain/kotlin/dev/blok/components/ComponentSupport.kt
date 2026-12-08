package dev.blok.components

import dev.blok.BlokInternal
import dev.blok.chronicle.ConstantSignal
import dev.blok.chronicle.ReadScope
import dev.blok.chronicle.Signal
import dev.blok.chronicle.constSignal
import dev.blok.contract.BlokContract
import dev.blok.primitives.TextTone
import dev.blok.style.SurfaceTone

/**
 * Maps a component-level [BadgeTone] to the corresponding `:blok-core` [SurfaceTone]
 * used when rendering badges, banners, and toned stat cards via [dev.blok.primitives.surface].
 *
 * @return Matching [SurfaceTone] carrying the verified surface, ink, and border token triad.
 */
internal fun BadgeTone.toSurfaceTone(): SurfaceTone = when (this) {
    BadgeTone.Neutral -> SurfaceTone.Neutral
    BadgeTone.Info -> SurfaceTone.Info
    BadgeTone.Success -> SurfaceTone.Success
    BadgeTone.Warning -> SurfaceTone.Warning
    BadgeTone.Danger -> SurfaceTone.Danger
}

/**
 * Resolves the CSS custom property expression used to fill [progressBar] indicator tracks
 * for this [BadgeTone].
 *
 * @return CSS `var(...)` string referencing the tone's border/accent color token.
 */
internal fun BadgeTone.progressFillCssVar(): String = when (this) {
    BadgeTone.Neutral -> "var(--blok-tone-neutral-border)"
    BadgeTone.Info -> "var(--blok-tone-info-border)"
    BadgeTone.Success -> "var(--blok-tone-success-border)"
    BadgeTone.Warning -> "var(--blok-tone-warning-border)"
    BadgeTone.Danger -> "var(--blok-tone-danger-border)"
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
internal fun secondaryTextToneFor(surfaceTone: SurfaceTone): TextTone = when (surfaceTone) {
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
 * Derives a mapped [Signal] inside zero-privilege `:blok-components` widgets without
 * requiring a [dev.blok.chronicle.Chronicle] instance during topology assembly.
 *
 * Constant signals are folded eagerly into a new constant signal via [constSignal].
 *
 * @param A Source signal value type.
 * @param B Derived signal value type.
 * @param transform Pure projection applied whenever the derived signal is read.
 * @return Derived [Signal] forwarding tracked reads to `this`.
 */
@OptIn(BlokInternal::class)
internal fun <A, B> Signal<A>.mapComponentSignal(transform: (A) -> B): Signal<B> =
    if (this is ConstantSignal<A>) {
        constSignal(transform(currentUntracked()))
    } else {
        DerivedComponentSignal(this, transform)
    }

@OptIn(BlokInternal::class)
private class DerivedComponentSignal<A, B>(
    private val source: Signal<A>,
    private val transform: (A) -> B,
) : Signal<B> {
    @BlokInternal
    override val signalId: String get() = "component-mapped:${source.signalId}"

    override val label: String get() = source.label

    override fun currentUntracked(): B = transform(source.currentUntracked())

    @BlokInternal
    override fun readTracked(scope: ReadScope): B = with(scope) { transform(source.value) }
}

/**
 * Empty [BlokContract] supplied to [dev.blok.contract.ListHandle] by read-only tabular widgets
 * such as [dataTable] whose rows declare no per-row interactive contract handles.
 */
internal object EmptyRowContract : BlokContract()
