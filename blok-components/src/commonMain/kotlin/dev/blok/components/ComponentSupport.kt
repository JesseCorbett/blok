package dev.blok.components

import dev.blok.chronicle.ConstantSignal
import dev.blok.chronicle.ReadScope
import dev.blok.chronicle.Signal
import dev.blok.chronicle.constSignal
import dev.blok.contract.BlokContract
import dev.blok.primitives.TextTone
import dev.blok.style.SurfaceTone

internal fun BadgeTone.toSurfaceTone(): SurfaceTone = when (this) {
    BadgeTone.Neutral -> SurfaceTone.Neutral
    BadgeTone.Info -> SurfaceTone.Accent
    BadgeTone.Success -> SurfaceTone.Success
    BadgeTone.Warning -> SurfaceTone.Warning
    BadgeTone.Danger -> SurfaceTone.Danger
}

internal fun BadgeTone.progressFillCssVar(): String = when (this) {
    BadgeTone.Neutral -> "var(--blok-tone-neutral-border)"
    BadgeTone.Info -> "var(--blok-tone-accent-border)"
    BadgeTone.Success -> "var(--blok-tone-success-border)"
    BadgeTone.Warning -> "var(--blok-tone-warning-border)"
    BadgeTone.Danger -> "var(--blok-tone-danger-border)"
}

internal fun secondaryTextToneFor(surfaceTone: SurfaceTone): TextTone = when (surfaceTone) {
    SurfaceTone.Canvas,
    SurfaceTone.Surface1,
    SurfaceTone.Surface2,
    SurfaceTone.Elevated,
    SurfaceTone.Neutral,
    -> TextTone.Secondary
    SurfaceTone.Accent,
    SurfaceTone.Success,
    SurfaceTone.Warning,
    SurfaceTone.Danger,
    SurfaceTone.Cortex,
    -> TextTone.Primary
}

internal fun <A, B> Signal<A>.mapComponentSignal(transform: (A) -> B): Signal<B> =
    if (this is ConstantSignal<A>) {
        constSignal(transform(currentUntracked()))
    } else {
        DerivedComponentSignal(this, transform)
    }

private class DerivedComponentSignal<A, B>(
    private val source: Signal<A>,
    private val transform: (A) -> B,
) : Signal<B> {
    override val signalId: String get() = "component-mapped:${source.signalId}"
    override val label: String get() = source.label
    override fun currentUntracked(): B = transform(source.currentUntracked())
    override fun readTracked(scope: ReadScope): B = with(scope) { transform(source.value) }
}

internal object EmptyRowContract : BlokContract()
