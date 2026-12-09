@file:OptIn(BlokInternal::class)

package dev.blok.primitives

import dev.blok.BlokInternal
import dev.blok.chronicle.NodeId
import dev.blok.chronicle.Signal
import dev.blok.chronicle.map
import dev.blok.style.ApcaContrastTier
import dev.blok.style.FlexAlign
import dev.blok.style.FlexJustify
import dev.blok.style.LengthToken
import dev.blok.style.OverflowPolicy
import dev.blok.style.Radii
import dev.blok.style.RadiusToken
import dev.blok.style.Space
import dev.blok.style.StyleModifier
import dev.blok.style.SurfaceLayer
import dev.blok.style.SurfaceTone
import dev.blok.style.TrackSize
import dev.blok.style.contextFor
import dev.blok.topology.PrimitiveElementNode
import dev.blok.topology.TopologyScope

/**
 * Scrollable overflow axis policy for [scrollBox], mapped to CSS logical overflow properties
 * (`overflow-block`, `overflow-inline`, or `overflow: auto`) and never `overflow: hidden`.
 */
enum class ScrollAxis {
    /** Scroll along the block (vertical in horizontal writing modes) axis via `overflow-block: auto`. */
    Block,

    /** Scroll along the inline (horizontal in horizontal writing modes) axis via `overflow-inline: auto`. */
    Inline,

    /** Scroll along both axes via `overflow: auto`. */
    Both,
}

/**
 * Semantic surface container that establishes a new ambient [dev.blok.style.SurfaceContext]
 * from [TopologyScope.theme], sets `data-blok-surface` / `data-blok-layer` attributes and
 * logical CSS properties, and builds its child topology within that surface context.
 *
 * @param id Stable node identifier.
 * @param tone Semantic surface tone resolved against the active theme.
 * @param layer Semantic stacking tier recorded via `data-blok-layer` (never raw numeric `z-index`).
 * @param padding Logical block and inline padding inside the surface.
 * @param radius Corner radius token.
 * @param bordered Whether to render a 1px token-backed border around the surface.
 * @param tag HTML element tag for the surface container (defaults to `section`).
 * @param ariaLabel Optional accessible label attached as `aria-label`.
 * @param modifier Token-governed [StyleModifier] overrides.
 * @param content Child topology builder executing with the resolved [dev.blok.style.SurfaceContext].
 */
fun TopologyScope.surface(
    id: String,
    tone: SurfaceTone = SurfaceTone.Surface1,
    layer: SurfaceLayer = SurfaceLayer.Base,
    padding: LengthToken = Space.Md,
    radius: RadiusToken = Radii.Md,
    bordered: Boolean = true,
    tag: String = "section",
    ariaLabel: String? = null,
    modifier: StyleModifier = StyleModifier.Empty,
    content: TopologyScope.() -> Unit,
) {
    val childSurface = theme.contextFor(tone, layer, themeMode.currentUntracked())
    val (bgVar, fgVar, accentVar) = surfaceCssTokens(tone)
    val attrs = linkedMapOf(
        "data-blok-surface" to tone.name.lowercase(),
        "data-blok-layer" to layer.cssLayerName,
    )
    val trimmedLabel = ariaLabel?.takeIf { it.isNotBlank() }
    if (trimmedLabel != null) {
        attrs["aria-label"] = trimmedLabel
    }

    val styles = linkedMapOf(
        "background" to bgVar,
        "color" to fgVar,
        "--blok-surface-bg" to bgVar,
        "--blok-surface-fg" to fgVar,
        "--blok-surface-accent" to accentVar,
        "padding-block" to padding.cssValue,
        "padding-inline" to padding.cssValue,
        "border-radius" to radius.cssValue,
        "min-inline-size" to "0",
    )
    if (bordered) {
        styles["border"] = "var(--blok-border-width, 1px) solid ${surfaceBorderToken(tone)}"
    }
    applyStyleModifier(modifier, attrs, styles)

    addNode(
        PrimitiveElementNode(
            id = NodeId(id),
            tag = tag,
            staticAttrs = attrs,
            inlineStyles = styles,
            surfaceContext = childSurface,
            accessibleLabel = trimmedLabel,
            modifier = modifier,
            children = buildChildNodes(childSurface, content),
            contrastTier = ApcaContrastTier.NonText,
        ),
    )
}

/**
 * Horizontal flex container (`flex-direction: row`) with `min-inline-size: 0` to prevent
 * flex-item overflow clipping.
 *
 * @param id Stable node identifier.
 * @param gap Spacing token between flex children.
 * @param align Cross-axis alignment (`align-items`).
 * @param justify Main-axis distribution (`justify-content`).
 * @param wrap Whether children wrap onto multiple lines when inline space is constrained.
 * @param padding Optional logical padding around the row.
 * @param tag HTML element tag (defaults to `div`).
 * @param modifier Token-governed [StyleModifier] overrides.
 * @param content Child topology builder inheriting the ambient [dev.blok.style.SurfaceContext].
 */
fun TopologyScope.row(
    id: String,
    gap: LengthToken = Space.Sm,
    align: FlexAlign = FlexAlign.Center,
    justify: FlexJustify = FlexJustify.Start,
    wrap: Boolean = true,
    padding: LengthToken? = null,
    tag: String = "div",
    modifier: StyleModifier = StyleModifier.Empty,
    content: TopologyScope.() -> Unit,
) {
    val attrs = linkedMapOf<String, String>()
    val styles = linkedMapOf(
        "display" to "flex",
        "flex-direction" to "row",
        "flex-wrap" to (if (wrap) "wrap" else "nowrap"),
        "align-items" to align.cssValue,
        "justify-content" to justify.cssValue,
        "gap" to gap.cssValue,
        "min-inline-size" to "0",
    )
    applyLogicalPadding(padding, styles)
    applyStyleModifier(modifier, attrs, styles)

    addNode(
        PrimitiveElementNode(
            id = NodeId(id),
            tag = tag,
            staticAttrs = attrs,
            inlineStyles = styles,
            surfaceContext = surfaceContext,
            modifier = modifier,
            children = buildChildNodes(surfaceContext, content),
        ),
    )
}

/**
 * Vertical flex container (`flex-direction: column`) with `min-inline-size: 0` to prevent
 * flex-item overflow clipping.
 *
 * @param id Stable node identifier.
 * @param gap Spacing token between stacked children.
 * @param align Cross-axis alignment (`align-items`).
 * @param justify Main-axis distribution (`justify-content`).
 * @param padding Optional logical padding around the column.
 * @param tag HTML element tag (defaults to `div`).
 * @param modifier Token-governed [StyleModifier] overrides.
 * @param content Child topology builder inheriting the ambient [dev.blok.style.SurfaceContext].
 */
fun TopologyScope.column(
    id: String,
    gap: LengthToken = Space.Sm,
    align: FlexAlign = FlexAlign.Stretch,
    justify: FlexJustify = FlexJustify.Start,
    padding: LengthToken? = null,
    tag: String = "div",
    modifier: StyleModifier = StyleModifier.Empty,
    content: TopologyScope.() -> Unit,
) {
    val attrs = linkedMapOf<String, String>()
    val styles = linkedMapOf(
        "display" to "flex",
        "flex-direction" to "column",
        "align-items" to align.cssValue,
        "justify-content" to justify.cssValue,
        "gap" to gap.cssValue,
        "min-inline-size" to "0",
    )
    applyLogicalPadding(padding, styles)
    applyStyleModifier(modifier, attrs, styles)

    addNode(
        PrimitiveElementNode(
            id = NodeId(id),
            tag = tag,
            staticAttrs = attrs,
            inlineStyles = styles,
            surfaceContext = surfaceContext,
            modifier = modifier,
            children = buildChildNodes(surfaceContext, content),
        ),
    )
}

/**
 * CSS Grid container parameterized by typed [TrackSize] column definitions and `min-inline-size: 0`.
 *
 * @param id Stable node identifier.
 * @param columns Non-empty list of [TrackSize] definitions for `grid-template-columns`.
 * @param gap Default gap (or column gap when [rowGap] is specified).
 * @param rowGap Optional distinct row gap token.
 * @param align Block-axis cell alignment (`align-items`).
 * @param padding Optional logical padding around the grid.
 * @param tag HTML element tag (defaults to `div`).
 * @param modifier Token-governed [StyleModifier] overrides.
 * @param content Child topology builder inheriting the ambient [dev.blok.style.SurfaceContext].
 * @throws IllegalArgumentException if [columns] is empty.
 */
fun TopologyScope.grid(
    id: String,
    columns: List<TrackSize>,
    gap: LengthToken = Space.Md,
    rowGap: LengthToken? = null,
    align: FlexAlign = FlexAlign.Stretch,
    padding: LengthToken? = null,
    tag: String = "div",
    modifier: StyleModifier = StyleModifier.Empty,
    content: TopologyScope.() -> Unit,
) {
    require(columns.isNotEmpty()) { "grid '$id' requires at least one column TrackSize" }
    emitGridNode(
        id = id,
        staticColumns = columns,
        reactiveColumns = null,
        gap = gap,
        rowGap = rowGap,
        align = align,
        padding = padding,
        tag = tag,
        modifier = modifier,
        content = content,
    )
}

/**
 * Convenience [grid] overload accepting a single [TrackSize] such as
 * [dev.blok.style.RepeatAutoFit] or [dev.blok.style.RepeatAutoFill].
 *
 * @param id Stable node identifier.
 * @param columns Single [TrackSize] expression for `grid-template-columns`.
 * @param gap Default gap (or column gap when [rowGap] is specified).
 * @param rowGap Optional distinct row gap token.
 * @param align Block-axis cell alignment (`align-items`).
 * @param padding Optional logical padding around the grid.
 * @param tag HTML element tag (defaults to `div`).
 * @param modifier Token-governed [StyleModifier] overrides.
 * @param content Child topology builder inheriting the ambient [dev.blok.style.SurfaceContext].
 */
fun TopologyScope.grid(
    id: String,
    columns: TrackSize,
    gap: LengthToken = Space.Md,
    rowGap: LengthToken? = null,
    align: FlexAlign = FlexAlign.Stretch,
    padding: LengthToken? = null,
    tag: String = "div",
    modifier: StyleModifier = StyleModifier.Empty,
    content: TopologyScope.() -> Unit,
) = grid(
    id = id,
    columns = listOf(columns),
    gap = gap,
    rowGap = rowGap,
    align = align,
    padding = padding,
    tag = tag,
    modifier = modifier,
    content = content,
)

/**
 * Reactive CSS Grid container whose `grid-template-columns` tracks update surgically when
 * [columns] changes (for example, collapsing or restoring a navigation sidebar column).
 *
 * @param id Stable node identifier.
 * @param columns Reactive [Signal] emitting non-empty lists of [TrackSize] definitions.
 * @param gap Default gap (or column gap when [rowGap] is specified).
 * @param rowGap Optional distinct row gap token.
 * @param align Block-axis cell alignment (`align-items`).
 * @param padding Optional logical padding around the grid.
 * @param tag HTML element tag (defaults to `div`).
 * @param modifier Token-governed [StyleModifier] overrides.
 * @param content Child topology builder inheriting the ambient [dev.blok.style.SurfaceContext].
 * @throws IllegalArgumentException if [columns] evaluates to an empty list.
 */
fun TopologyScope.grid(
    id: String,
    columns: Signal<List<TrackSize>>,
    gap: LengthToken = Space.Md,
    rowGap: LengthToken? = null,
    align: FlexAlign = FlexAlign.Stretch,
    padding: LengthToken? = null,
    tag: String = "div",
    modifier: StyleModifier = StyleModifier.Empty,
    content: TopologyScope.() -> Unit,
) {
    emitGridNode(
        id = id,
        staticColumns = null,
        reactiveColumns = columns,
        gap = gap,
        rowGap = rowGap,
        align = align,
        padding = padding,
        tag = tag,
        modifier = modifier,
        content = content,
    )
}

private fun TopologyScope.emitGridNode(
    id: String,
    staticColumns: List<TrackSize>?,
    reactiveColumns: Signal<List<TrackSize>>?,
    gap: LengthToken,
    rowGap: LengthToken?,
    align: FlexAlign,
    padding: LengthToken?,
    tag: String,
    modifier: StyleModifier,
    content: TopologyScope.() -> Unit,
) {
    val attrs = linkedMapOf<String, String>()
    val styles = linkedMapOf(
        "display" to "grid",
        "align-items" to align.cssValue,
        "min-inline-size" to "0",
    )
    if (staticColumns != null) {
        styles["grid-template-columns"] = staticColumns.joinToString(" ") { it.cssValue }
    }
    if (rowGap != null) {
        styles["column-gap"] = gap.cssValue
        styles["row-gap"] = rowGap.cssValue
    } else {
        styles["gap"] = gap.cssValue
    }
    applyLogicalPadding(padding, styles)
    applyStyleModifier(modifier, attrs, styles)

    val dynamicStyles = if (reactiveColumns != null) {
        mapOf(
            "grid-template-columns" to reactiveColumns.map(label = "$id.grid.cols") { tracks ->
                require(tracks.isNotEmpty()) { "grid '$id' requires at least one column TrackSize" }
                tracks.joinToString(" ") { it.cssValue }
            },
        )
    } else {
        emptyMap()
    }

    addNode(
        PrimitiveElementNode(
            id = NodeId(id),
            tag = tag,
            staticAttrs = attrs,
            inlineStyles = styles,
            dynamicStyles = dynamicStyles,
            surfaceContext = surfaceContext,
            modifier = modifier,
            children = buildChildNodes(surfaceContext, content),
        ),
    )
}

/**
 * CSS Grid subgrid container (`display: grid; grid-template-columns: subgrid`) that inherits
 * track sizing from an ancestor [grid].
 *
 * @param id Stable node identifier.
 * @param spanColumns Optional positive column span (`grid-column: span N`).
 * @param gap Optional gap override for the subgrid tracks.
 * @param tag HTML element tag (defaults to `div`).
 * @param modifier Token-governed [StyleModifier] overrides.
 * @param content Child topology builder inheriting the ambient [dev.blok.style.SurfaceContext].
 * @throws IllegalArgumentException if [spanColumns] is provided and less than `1`.
 */
fun TopologyScope.subgrid(
    id: String,
    spanColumns: Int? = null,
    gap: LengthToken? = null,
    tag: String = "div",
    modifier: StyleModifier = StyleModifier.Empty,
    content: TopologyScope.() -> Unit,
) {
    spanColumns?.let { require(it >= 1) { "subgrid '$id' spanColumns must be >= 1, got $it" } }
    val attrs = linkedMapOf<String, String>()
    val styles = linkedMapOf(
        "display" to "grid",
        "grid-template-columns" to "subgrid",
        "min-inline-size" to "0",
    )
    if (spanColumns != null) {
        styles["grid-column"] = "span $spanColumns"
    }
    if (gap != null) {
        styles["gap"] = gap.cssValue
    }
    applyStyleModifier(modifier, attrs, styles)

    addNode(
        PrimitiveElementNode(
            id = NodeId(id),
            tag = tag,
            staticAttrs = attrs,
            inlineStyles = styles,
            surfaceContext = surfaceContext,
            modifier = modifier,
            children = buildChildNodes(surfaceContext, content),
        ),
    )
}

/**
 * Bounded scrollable container that uses logical `overflow-block: auto` / `overflow-inline: auto`
 * (never `overflow: hidden`) and `overscroll-behavior: contain` to prevent scroll chaining.
 *
 * @param id Stable node identifier.
 * @param maxBlockSize Maximum logical block size before scrolling activates.
 * @param axis Scroll axis policy.
 * @param padding Optional logical padding inside the scroll viewport.
 * @param modifier Token-governed [StyleModifier] overrides.
 * @param content Child topology builder inheriting the ambient [dev.blok.style.SurfaceContext].
 */
fun TopologyScope.scrollBox(
    id: String,
    maxBlockSize: LengthToken,
    axis: ScrollAxis = ScrollAxis.Block,
    padding: LengthToken? = null,
    modifier: StyleModifier = StyleModifier.Empty,
    content: TopologyScope.() -> Unit,
) {
    val attrs = linkedMapOf<String, String>()
    val styles = linkedMapOf(
        "max-block-size" to maxBlockSize.cssValue,
        "overscroll-behavior" to "contain",
        "min-inline-size" to "0",
        "min-block-size" to "0",
    )
    val overflowAuto = OverflowPolicy.ScrollAuto.cssValue
    when (axis) {
        ScrollAxis.Block -> styles["overflow-block"] = overflowAuto
        ScrollAxis.Inline -> styles["overflow-inline"] = overflowAuto
        ScrollAxis.Both -> styles["overflow"] = overflowAuto
    }
    applyLogicalPadding(padding, styles)
    applyStyleModifier(modifier, attrs, styles)

    addNode(
        PrimitiveElementNode(
            id = NodeId(id),
            tag = "div",
            classes = listOf("blok-prim-scroll"),
            staticAttrs = attrs,
            inlineStyles = styles,
            surfaceContext = surfaceContext,
            modifier = modifier,
            children = buildChildNodes(surfaceContext, content),
        ),
    )
}

/**
 * Container-query boundary (`container-type: inline-size`) with optional `container-name`,
 * logical `max-inline-size`, and inline centering via `margin-inline: auto`.
 *
 * @param id Stable node identifier.
 * @param containerName Optional non-blank CSS `container-name`.
 * @param maxInlineSize Optional maximum inline width token.
 * @param center Whether to center horizontally using logical `margin-inline: auto`.
 * @param padding Optional logical padding inside the container.
 * @param tag HTML element tag (defaults to `div`).
 * @param modifier Token-governed [StyleModifier] overrides.
 * @param content Child topology builder inheriting the ambient [dev.blok.style.SurfaceContext].
 * @throws IllegalArgumentException if [containerName] is non-null and blank.
 */
fun TopologyScope.containerBox(
    id: String,
    containerName: String? = null,
    maxInlineSize: LengthToken? = null,
    center: Boolean = false,
    padding: LengthToken? = null,
    tag: String = "div",
    modifier: StyleModifier = StyleModifier.Empty,
    content: TopologyScope.() -> Unit,
) {
    containerName?.let { require(it.isNotBlank()) { "containerBox '$id' containerName must not be blank" } }
    val attrs = linkedMapOf<String, String>()
    val styles = linkedMapOf(
        "container-type" to "inline-size",
        "inline-size" to "100%",
        "min-inline-size" to "0",
    )
    if (containerName != null) {
        styles["container-name"] = containerName
        attrs["data-blok-container"] = containerName
    }
    if (maxInlineSize != null) {
        styles["max-inline-size"] = maxInlineSize.cssValue
    }
    if (center) {
        styles["margin-inline"] = "auto"
    }
    applyLogicalPadding(padding, styles)
    applyStyleModifier(modifier, attrs, styles)

    addNode(
        PrimitiveElementNode(
            id = NodeId(id),
            tag = tag,
            staticAttrs = attrs,
            inlineStyles = styles,
            surfaceContext = surfaceContext,
            modifier = modifier,
            children = buildChildNodes(surfaceContext, content),
        ),
    )
}

/**
 * Semantic separator (`<hr>` when horizontal, or `<div role="separator" aria-orientation="vertical">`
 * when [vertical] is true) using logical border properties.
 *
 * @param id Stable node identifier.
 * @param vertical Whether to render a vertical divider inside a flex/grid row.
 * @param modifier Token-governed [StyleModifier] overrides.
 */
fun TopologyScope.divider(
    id: String,
    vertical: Boolean = false,
    modifier: StyleModifier = StyleModifier.Empty,
) {
    val attrs = linkedMapOf<String, String>()
    val styles = linkedMapOf<String, String>()
    val tag: String
    val role: String?
    if (vertical) {
        tag = "div"
        role = "separator"
        attrs["aria-orientation"] = "vertical"
        styles["border-inline-start"] = "1px solid var(--blok-border-subtle)"
        styles["align-self"] = "stretch"
        styles["min-block-size"] = Space.Lg.cssValue
        styles["inline-size"] = "1px"
    } else {
        tag = "hr"
        role = null
        styles["border"] = "0"
        styles["border-block-start"] = "1px solid var(--blok-border-subtle)"
        styles["margin-block"] = Space.Xs.cssValue
        styles["inline-size"] = "100%"
    }
    applyStyleModifier(modifier, attrs, styles)

    addNode(
        PrimitiveElementNode(
            id = NodeId(id),
            tag = tag,
            role = role,
            staticAttrs = attrs,
            inlineStyles = styles,
            surfaceContext = surfaceContext,
            modifier = modifier,
            contrastTier = ApcaContrastTier.NonText,
        ),
    )
}

/**
 * Non-interactive decorative spacer (`aria-hidden="true"`) occupying a fixed [size] token.
 *
 * @param id Stable node identifier.
 * @param size Spacing token applied along flex/grid axes.
 */
fun TopologyScope.spacer(
    id: String,
    size: LengthToken = Space.Md,
) {
    val css = size.cssValue
    addNode(
        PrimitiveElementNode(
            id = NodeId(id),
            tag = "div",
            role = "presentation",
            staticAttrs = mapOf("aria-hidden" to "true"),
            inlineStyles = mapOf(
                "flex" to "0 0 $css",
                "min-inline-size" to css,
                "min-block-size" to css,
            ),
            surfaceContext = surfaceContext,
            contrastTier = ApcaContrastTier.NonText,
        ),
    )
}

/**
 * Projects token-governed fields from a [StyleModifier] onto the `data-blok-*` attribute map
 * and CSS logical inline-style map of a `:blok-primitives` node.
 *
 * No-ops when [modifier] is [StyleModifier.Empty].
 *
 * @param modifier Token-governed modifier to serialize.
 * @param attrs Mutable static HTML attribute map receiving `data-blok-*` markers.
 * @param styles Mutable inline CSS declaration map receiving logical properties and CSS variables.
 */
internal fun applyStyleModifier(
    modifier: StyleModifier,
    attrs: MutableMap<String, String>,
    styles: MutableMap<String, String>,
) {
    if (modifier.isEmpty) return
    modifier.padding?.let { pad ->
        attrs["data-blok-pad"] = pad.name.lowercase()
        styles["--blok-pad"] = pad.cssVar
        styles["padding-block"] = pad.cssVar
        styles["padding-inline"] = pad.cssVar
    }
    modifier.gap?.let { gap ->
        attrs["data-blok-gap"] = gap.name.lowercase()
        styles["--blok-gap"] = gap.cssVar
        styles["gap"] = gap.cssVar
    }
    modifier.elevation?.let { elev ->
        attrs["data-blok-elev"] = elev.attrValue
    }
    modifier.colSpan?.let { span ->
        attrs["data-blok-col-span"] = span.toString()
        styles["--blok-col-span"] = span.toString()
        styles["grid-column"] = "span $span"
    }
    modifier.density?.let { density ->
        attrs["data-blok-density"] = density.name.lowercase()
        styles["--blok-target-min"] = "${density.minTargetPx}px"
    }
    modifier.containerName?.let { name ->
        attrs["data-blok-container"] = name
        styles["container-type"] = "inline-size"
        styles["container-name"] = name
    }
}

private fun applyLogicalPadding(padding: LengthToken?, styles: MutableMap<String, String>) {
    if (padding != null) {
        styles["padding-block"] = padding.cssValue
        styles["padding-inline"] = padding.cssValue
    }
}

private fun surfaceCssTokens(tone: SurfaceTone): Triple<String, String, String> = when (tone) {
    SurfaceTone.Canvas -> Triple("var(--blok-canvas)", "var(--blok-ink-primary)", "var(--blok-focus-ring)")
    SurfaceTone.Surface1 -> Triple("var(--blok-surface-1)", "var(--blok-ink-primary)", "var(--blok-focus-ring)")
    SurfaceTone.Surface2 -> Triple("var(--blok-surface-2)", "var(--blok-ink-primary)", "var(--blok-focus-ring)")
    SurfaceTone.Elevated -> Triple("var(--blok-elevated)", "var(--blok-ink-primary)", "var(--blok-focus-ring)")
    SurfaceTone.BrandSolid -> Triple(
        "var(--blok-brand-solid-surface)",
        "var(--blok-brand-solid-ink)",
        "var(--blok-focus-ring)",
    )
    SurfaceTone.Neutral,
    SurfaceTone.Accent,
    SurfaceTone.Info,
    SurfaceTone.Success,
    SurfaceTone.Warning,
    SurfaceTone.Danger,
    SurfaceTone.Cortex -> {
        val key = tone.name.lowercase()
        Triple(
            "var(--blok-tone-$key-surface)",
            "var(--blok-tone-$key-ink)",
            "var(--blok-tone-$key-border)",
        )
    }
}

private fun surfaceBorderToken(tone: SurfaceTone): String = when (tone) {
    SurfaceTone.Canvas,
    SurfaceTone.Surface1,
    SurfaceTone.Surface2,
    SurfaceTone.Elevated -> "var(--blok-border-subtle)"
    SurfaceTone.BrandSolid -> "var(--blok-brand-solid-surface)"
    SurfaceTone.Neutral,
    SurfaceTone.Accent,
    SurfaceTone.Info,
    SurfaceTone.Success,
    SurfaceTone.Warning,
    SurfaceTone.Danger,
    SurfaceTone.Cortex -> "var(--blok-tone-${tone.name.lowercase()}-border)"
}
