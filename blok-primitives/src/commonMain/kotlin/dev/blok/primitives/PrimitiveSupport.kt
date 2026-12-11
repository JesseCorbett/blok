@file:OptIn(BlokInternal::class)

package dev.blok.primitives

import dev.blok.BlokInternal
import dev.blok.chronicle.NodeId
import dev.blok.chronicle.Signal
import dev.blok.chronicle.combine
import dev.blok.chronicle.constSignal
import dev.blok.chronicle.isConstant
import dev.blok.chronicle.map
import dev.blok.contract.BlokContract
import dev.blok.contract.ListHandle
import dev.blok.style.AltText
import dev.blok.style.ApcaContrastTier
import dev.blok.style.Space
import dev.blok.style.StyleModifier
import dev.blok.style.SurfaceContext
import dev.blok.style.SurfaceLayer
import dev.blok.style.SurfaceTone
import dev.blok.style.ThemeMode
import dev.blok.style.Tone
import dev.blok.style.applyTo
import dev.blok.style.contextFor
import dev.blok.style.cssTokens
import dev.blok.style.usesPrimaryForSecondaryText
import dev.blok.topology.KeyedItemAuditResult
import dev.blok.topology.PrimitiveElementNode
import dev.blok.topology.SemanticNode
import dev.blok.topology.TopologyScope
import kotlin.math.abs

/**
 * Eagerly enforces non-blank invariant when [sig] is a constant signal.
 */
internal fun requireNonBlankIfConstant(sig: Signal<String>, message: () -> String) {
    if (sig.isConstant) {
        require(sig.currentUntracked().isNotBlank(), message)
    }
}

/**
 * Binds an attribute signal into [staticAttrs] when constant (zero subscription overhead) or
 * into [dynamicAttrs] when reactive.
 */
internal fun bindAttr(
    name: String,
    sig: Signal<String?>,
    staticAttrs: MutableMap<String, String>,
    dynamicAttrs: MutableMap<String, Signal<String?>>,
) {
    if (sig.isConstant) {
        sig.currentUntracked()?.let { staticAttrs[name] = it }
    } else {
        dynamicAttrs[name] = sig
    }
}

/**
 * Binds a CSS style property signal into [inlineStyles] when constant (zero subscription overhead)
 * or into [dynamicStyles] when reactive.
 */
internal fun bindStyle(
    prop: String,
    sig: Signal<String?>,
    inlineStyles: MutableMap<String, String>,
    dynamicStyles: MutableMap<String, Signal<String?>>,
) {
    if (sig.isConstant) {
        sig.currentUntracked()?.let { inlineStyles[prop] = it }
    } else {
        dynamicStyles[prop] = sig
    }
}

internal fun applyLogicalPadding(
    padding: dev.blok.style.LengthToken?,
    styles: MutableMap<String, String>,
) {
    if (padding != null) {
        styles["padding-block"] = padding.cssValue
        styles["padding-inline"] = padding.cssValue
    }
}

/**
 * Resolves and applies surface CSS tokens (`data-blok-surface`, `--blok-surface-*`, `background`,
 * `color`, and optional border) for a [Signal] of [SurfaceTone], fast-pathing constant tones to
 * static attributes and inline styles while supporting reactive surface transitions.
 */
internal fun TopologyScope.applySurfaceTone(
    tone: Signal<SurfaceTone>,
    layer: SurfaceLayer,
    bordered: Boolean,
    attrs: MutableMap<String, String>,
    dynamicAttrs: MutableMap<String, Signal<String?>>,
    styles: MutableMap<String, String>,
    dynamicStyles: MutableMap<String, Signal<String?>>,
): Pair<SurfaceContext, Signal<SurfaceContext>> {
    val initialTone = tone.currentUntracked()
    val initialSurface = theme.contextFor(initialTone, layer, themeMode.currentUntracked())
    val surfaceSignal: Signal<SurfaceContext> = if (tone.isConstant && themeMode.isConstant) {
        constSignal(initialSurface)
    } else {
        combine(tone, themeMode) { t, m -> theme.contextFor(t, layer, m) }
    }

    if (tone.isConstant) {
        val tokens = initialTone.cssTokens()
        attrs["data-blok-surface"] = initialTone.name.lowercase()
        styles["background"] = tokens.bg
        styles["color"] = tokens.fg
        styles["--blok-surface-bg"] = tokens.bg
        styles["--blok-surface-fg"] = tokens.fg
        styles["--blok-surface-fg-secondary"] = tokens.fgSecondary
        styles["--blok-surface-accent"] = tokens.accent
        if (bordered) {
            styles["border"] = "var(--blok-border-width, 1px) solid ${tokens.border}"
        }
    } else {
        dynamicAttrs["data-blok-surface"] = tone.map { it.name.lowercase() }
        dynamicStyles["background"] = tone.map { it.cssTokens().bg }
        dynamicStyles["color"] = tone.map { it.cssTokens().fg }
        dynamicStyles["--blok-surface-bg"] = tone.map { it.cssTokens().bg }
        dynamicStyles["--blok-surface-fg"] = tone.map { it.cssTokens().fg }
        dynamicStyles["--blok-surface-fg-secondary"] = tone.map { it.cssTokens().fgSecondary }
        dynamicStyles["--blok-surface-accent"] = tone.map { it.cssTokens().accent }
        if (bordered) {
            dynamicStyles["border"] = tone.map { "var(--blok-border-width, 1px) solid ${it.cssTokens().border}" }
        }
    }

    return initialSurface to surfaceSignal
}

internal fun TopologyScope.resolveTextSurfaceContext(tone: TextTone): Pair<SurfaceContext, Signal<SurfaceContext>?> {
    if (tone == TextTone.Primary) {
        return surfaceContext to surfaceContextSignal.takeUnless { it.isConstant }
    }
    fun resolveFor(ambient: SurfaceContext): SurfaceContext {
        if (tone == TextTone.Secondary && ambient.tone.usesPrimaryForSecondaryText()) {
            return ambient
        }
        val effectiveMode = if (ambient.background.l >= 0.55) ThemeMode.Light else ThemeMode.Dark
        val palette = theme.paletteFor(effectiveMode)
        val fg = when (tone) {
            TextTone.Primary -> ambient.foreground
            TextTone.Secondary -> palette.inkSecondary
            TextTone.Muted -> palette.inkMuted
            TextTone.Accent -> palette.tones[Tone.Accent]?.ink ?: palette.inkPrimary
            TextTone.Info -> palette.tones[Tone.Info]?.ink ?: palette.inkPrimary
            TextTone.Success -> palette.tones[Tone.Success]?.ink ?: palette.inkPrimary
            TextTone.Warning -> palette.tones[Tone.Warning]?.ink ?: palette.inkPrimary
            TextTone.Danger -> palette.tones[Tone.Danger]?.ink ?: palette.inkPrimary
            TextTone.Cortex -> palette.tones[Tone.Cortex]?.ink ?: palette.inkPrimary
        }
        return ambient.copy(foreground = fg)
    }
    val initial = resolveFor(surfaceContext)
    val dynamic = if (surfaceContextSignal.isConstant) {
        null
    } else {
        surfaceContextSignal.map { resolveFor(it) }
    }
    return initial to dynamic
}

internal fun applyTextEmphasis(emphasis: TextEmphasis, styles: MutableMap<String, String>) {
    when (emphasis) {
        TextEmphasis.Body -> {
            styles["font-size"] = "1rem"
            styles["line-height"] = "1.5"
        }
        TextEmphasis.Lead -> {
            styles["font-size"] = "1.125rem"
            styles["line-height"] = "1.55"
            styles["font-weight"] = "500"
        }
        TextEmphasis.Caption -> {
            styles["font-size"] = "0.85rem"
            styles["line-height"] = "1.4"
        }
        TextEmphasis.Label -> {
            styles["font-size"] = "0.85rem"
            styles["font-weight"] = "600"
            styles["line-height"] = "1.3"
        }
        TextEmphasis.Code -> {
            styles["font-family"] = "var(--blok-font-mono)"
            styles["font-size"] = "0.875rem"
        }
    }
}

internal fun contrastTierForText(
    tone: TextTone,
    emphasis: TextEmphasis,
    surfaceTone: SurfaceTone,
): ApcaContrastTier {
    if (tone != TextTone.Primary) return ApcaContrastTier.UiControlOrHeading
    if (emphasis == TextEmphasis.Label || emphasis == TextEmphasis.Lead) {
        return ApcaContrastTier.UiControlOrHeading
    }
    if (surfaceTone == SurfaceTone.BrandSolid) {
        return ApcaContrastTier.UiControlOrHeading
    }
    return ApcaContrastTier.BodyText
}

internal fun applyAltTextAttrs(
    id: String,
    primitiveName: String,
    alt: AltText,
    attrs: MutableMap<String, String>,
): Pair<String?, String?> = when (alt) {
    is AltText.Description -> {
        require(alt.text.isNotBlank()) {
            "$primitiveName '$id' AltText.Description must not be blank (use AltText.Decorative for decorative images)"
        }
        attrs["alt"] = alt.text
        null to alt.text
    }
    AltText.Decorative -> {
        attrs["alt"] = ""
        attrs["aria-hidden"] = "true"
        "presentation" to null
    }
}

internal fun <T, ItemC : BlokContract> TopologyScope.buildKeyedItemScoped(
    scopeId: String,
    key: String,
    itemSignal: Signal<T>,
    handle: ListHandle<T, ItemC>,
    fallbackTag: String,
    fallbackStyles: Map<String, String>,
    capturedSurface: SurfaceContext,
    capturedSurfaceSignal: Signal<SurfaceContext>,
    capturedGuardFactory: dev.blok.topology.IntentGuardFactory<*>?,
    render: TopologyScope.(ItemC) -> List<SemanticNode>,
): KeyedItemAuditResult {
    val itemContract = handle.resolveItemContract(
        key = key,
        item = itemSignal,
        fallbackGuardFactory = capturedGuardFactory,
    )
    val itemScope = TopologyScope(
        id = scopeId,
        theme = theme,
        contract = itemContract,
        projectionId = projectionId,
        title = title,
        themeMode = themeMode,
        initialSurfaceContext = capturedSurface,
        initialSurfaceContextSignal = capturedSurfaceSignal,
        guardFactory = capturedGuardFactory,
        sharedBoundHandles = linkedMapOf(),
        sharedMountedContractScopes = mutableListOf(),
        media = this.media,
    )
    val built = itemScope.render(itemContract)
    val rootNode = built.singleOrNull() ?: PrimitiveElementNode(
        id = NodeId(scopeId),
        tag = fallbackTag,
        inlineStyles = fallbackStyles,
        surfaceContext = capturedSurface,
        dynamicSurfaceContext = capturedSurfaceSignal.takeUnless { it.isConstant },
        children = built,
        contrastTier = ApcaContrastTier.NonText,
    )
    return KeyedItemAuditResult(
        rootNode = rootNode,
        itemContract = itemContract,
        boundHandles = itemScope.boundHandlesSnapshot(),
        mountedScopes = itemScope.mountedContractScopesSnapshot(),
    )
}

internal fun formatFiniteDouble(value: Double): String {
    if (!value.isFinite() || value == 0.0) return "0"
    val asLong = value.toLong()
    return if (value == asLong.toDouble() && abs(value) < 1e15) {
        asLong.toString()
    } else {
        value.toString()
    }
}

internal fun sanitizeCssIdent(raw: String, fallback: String = "default"): String = buildString(raw.length) {
    for (ch in raw.trim()) {
        append(if (ch.isLetterOrDigit() || ch == '-' || ch == '_') ch else '-')
    }
}.trim('-').ifEmpty { fallback }

internal fun TopologyScope.buildFieldLabelNode(
    id: String,
    label: Signal<String>,
    tag: String = "label",
    forId: String? = id,
): PrimitiveElementNode = PrimitiveElementNode(
    id = NodeId("$id.label"),
    tag = tag,
    classes = listOf("blok-label"),
    staticAttrs = if (tag == "label" && forId != null) mapOf("for" to forId) else emptyMap(),
    text = label,
    surfaceContext = surfaceContext,
    dynamicSurfaceContext = surfaceContextSignal.takeUnless { it.isConstant },
    contrastTier = ApcaContrastTier.UiControlOrHeading,
)

internal fun TopologyScope.buildFieldHintNode(
    hintId: String,
    hintText: Signal<String>,
): PrimitiveElementNode = PrimitiveElementNode(
    id = NodeId(hintId),
    tag = "span",
    classes = listOf("blok-field-hint"),
    staticAttrs = mapOf("id" to hintId),
    dynamicAttrs = if (hintText.isConstant) {
        emptyMap()
    } else {
        mapOf("hidden" to hintText.map { if (it.isBlank()) "" else null })
    },
    text = hintText,
    surfaceContext = surfaceContext,
    dynamicSurfaceContext = surfaceContextSignal.takeUnless { it.isConstant },
    contrastTier = ApcaContrastTier.UiControlOrHeading,
)

internal fun TopologyScope.buildFieldErrorNode(
    errorId: String,
    errorSignal: Signal<String?>,
): PrimitiveElementNode = PrimitiveElementNode(
    id = NodeId(errorId),
    tag = "span",
    role = "alert",
    classes = listOf("blok-field-error"),
    staticAttrs = mapOf("id" to errorId),
    dynamicAttrs = mapOf(
        "hidden" to errorSignal.map { if (it.isNullOrBlank()) "" else null },
    ),
    text = errorSignal.map { it ?: "" },
    surfaceContext = surfaceContext,
    dynamicSurfaceContext = surfaceContextSignal.takeUnless { it.isConstant },
    contrastTier = ApcaContrastTier.UiControlOrHeading,
)

internal fun describedBySignal(
    hintId: String?,
    hintSignal: Signal<String>?,
    errorId: String?,
    errorSignal: Signal<String?>?,
): Signal<String?> {
    val activeHintId = if (hintId == null || hintSignal == null) {
        null
    } else if (hintSignal.isConstant && hintSignal.currentUntracked().isBlank()) {
        null
    } else {
        hintId
    }
    if (errorSignal == null || errorId == null) {
        return constSignal(activeHintId)
    }
    return errorSignal.map { err ->
        val parts = buildList {
            if (activeHintId != null) add(activeHintId)
            if (!err.isNullOrBlank()) add(errorId)
        }
        parts.takeIf { it.isNotEmpty() }?.joinToString(" ")
    }
}

internal fun TopologyScope.emitFieldContainer(
    id: String,
    modifier: StyleModifier,
    children: List<SemanticNode>,
) {
    val fieldAttrs = linkedMapOf<String, String>()
    val fieldStyles = linkedMapOf(
        "display" to "flex",
        "flex-direction" to "column",
        "gap" to Space.Xs.cssValue,
        "min-inline-size" to "0",
    )
    modifier.applyTo(fieldAttrs, fieldStyles)

    addNode(
        PrimitiveElementNode(
            id = NodeId("$id.field"),
            tag = "div",
            classes = listOf("blok-field"),
            staticAttrs = fieldAttrs,
            inlineStyles = fieldStyles,
            surfaceContext = surfaceContext,
            dynamicSurfaceContext = surfaceContextSignal.takeUnless { it.isConstant },
            modifier = modifier,
            children = children,
            contrastTier = ApcaContrastTier.NonText,
        ),
    )
}
