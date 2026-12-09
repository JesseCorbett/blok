@file:OptIn(BlokInternal::class)

package dev.blok.primitives

import dev.blok.BlokInternal
import dev.blok.chronicle.NodeId
import dev.blok.chronicle.Signal
import dev.blok.chronicle.asSignal
import dev.blok.chronicle.isConstant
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
import dev.blok.style.applyTo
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
 * @param R Result type returned by [content].
 * @param id Stable node identifier.
 * @param tone Reactive semantic surface tone resolved against the active theme.
 * @param layer Semantic stacking tier recorded via `data-blok-layer` (never raw numeric `z-index`).
 * @param padding Logical block and inline padding inside the surface.
 * @param radius Corner radius token.
 * @param bordered Whether to render a 1px token-backed border around the surface.
 * @param tag HTML element tag for the surface container (defaults to `section`).
 * @param ariaLabel Optional reactive accessible label attached as `aria-label`.
 * @param modifier Token-governed [StyleModifier] overrides.
 * @param content Child topology builder executing with the resolved [dev.blok.style.SurfaceContext].
 * @return Result returned by [content].
 */
fun <R> TopologyScope.surface(
    id: String,
    tone: Signal<SurfaceTone> = SurfaceTone.Surface1.asSignal,
    layer: SurfaceLayer = SurfaceLayer.Base,
    padding: LengthToken = Space.Md,
    radius: RadiusToken = Radii.Md,
    bordered: Boolean = true,
    tag: String = "section",
    ariaLabel: Signal<String>? = null,
    modifier: StyleModifier = StyleModifier.Empty,
    content: TopologyScope.() -> R,
): R {
    val attrs = linkedMapOf(
        "data-blok-layer" to layer.cssLayerName,
    )
    val dynamicAttrs = linkedMapOf<String, Signal<String?>>()
    val styles = linkedMapOf(
        "padding-block" to padding.cssValue,
        "padding-inline" to padding.cssValue,
        "border-radius" to radius.cssValue,
        "min-inline-size" to "0",
    )
    val dynamicStyles = linkedMapOf<String, Signal<String?>>()

    val (childSurface, childSurfaceSignal) = applySurfaceTone(
        tone = tone,
        layer = layer,
        bordered = bordered,
        attrs = attrs,
        dynamicAttrs = dynamicAttrs,
        styles = styles,
        dynamicStyles = dynamicStyles,
    )
    if (ariaLabel != null) {
        bindAttr(
            name = "aria-label",
            sig = ariaLabel.map { it.takeIf { s -> s.isNotBlank() } },
            staticAttrs = attrs,
            dynamicAttrs = dynamicAttrs,
        )
    }
    modifier.applyTo(attrs, styles)

    val (children, result) = buildChildNodesWithResult(childSurface, childSurfaceSignal, content)
    addNode(
        PrimitiveElementNode(
            id = NodeId(id),
            tag = tag,
            staticAttrs = attrs,
            dynamicAttrs = dynamicAttrs,
            inlineStyles = styles,
            dynamicStyles = dynamicStyles,
            surfaceContext = childSurface,
            dynamicSurfaceContext = childSurfaceSignal.takeUnless { it.isConstant },
            accessibleLabel = ariaLabel?.currentUntracked()?.takeIf { it.isNotBlank() },
            modifier = modifier,
            children = children,
            contrastTier = ApcaContrastTier.NonText,
        ),
    )
    return result
}

/**
 * Horizontal flex container (`flex-direction: row`) with `min-inline-size: 0` to prevent
 * flex-item overflow clipping.
 *
 * @param R Result type returned by [content].
 * @param id Stable node identifier.
 * @param gap Spacing token between flex children.
 * @param align Cross-axis alignment (`align-items`).
 * @param justify Main-axis distribution (`justify-content`).
 * @param wrap Whether children wrap onto multiple lines when inline space is constrained.
 * @param padding Optional logical padding around the row.
 * @param tag HTML element tag (defaults to `div`).
 * @param modifier Token-governed [StyleModifier] overrides.
 * @param content Child topology builder inheriting the ambient [dev.blok.style.SurfaceContext].
 * @return Result returned by [content].
 */
fun <R> TopologyScope.row(
    id: String,
    gap: LengthToken = Space.Sm,
    align: FlexAlign = FlexAlign.Center,
    justify: FlexJustify = FlexJustify.Start,
    wrap: Boolean = true,
    padding: LengthToken? = null,
    tag: String = "div",
    modifier: StyleModifier = StyleModifier.Empty,
    content: TopologyScope.() -> R,
): R {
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
    modifier.applyTo(attrs, styles)

    val (children, result) = buildChildNodesWithResult(surfaceContext, surfaceContextSignal, content)
    addNode(
        PrimitiveElementNode(
            id = NodeId(id),
            tag = tag,
            staticAttrs = attrs,
            inlineStyles = styles,
            surfaceContext = surfaceContext,
            dynamicSurfaceContext = surfaceContextSignal.takeUnless { it.isConstant },
            modifier = modifier,
            children = children,
        ),
    )
    return result
}

/**
 * Vertical flex container (`flex-direction: column`) with `min-inline-size: 0` to prevent
 * flex-item overflow clipping.
 *
 * @param R Result type returned by [content].
 * @param id Stable node identifier.
 * @param gap Spacing token between stacked children.
 * @param align Cross-axis alignment (`align-items`).
 * @param justify Main-axis distribution (`justify-content`).
 * @param padding Optional logical padding around the column.
 * @param tag HTML element tag (defaults to `div`).
 * @param modifier Token-governed [StyleModifier] overrides.
 * @param content Child topology builder inheriting the ambient [dev.blok.style.SurfaceContext].
 * @return Result returned by [content].
 */
fun <R> TopologyScope.column(
    id: String,
    gap: LengthToken = Space.Sm,
    align: FlexAlign = FlexAlign.Stretch,
    justify: FlexJustify = FlexJustify.Start,
    padding: LengthToken? = null,
    tag: String = "div",
    modifier: StyleModifier = StyleModifier.Empty,
    content: TopologyScope.() -> R,
): R {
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
    modifier.applyTo(attrs, styles)

    val (children, result) = buildChildNodesWithResult(surfaceContext, surfaceContextSignal, content)
    addNode(
        PrimitiveElementNode(
            id = NodeId(id),
            tag = tag,
            staticAttrs = attrs,
            inlineStyles = styles,
            surfaceContext = surfaceContext,
            dynamicSurfaceContext = surfaceContextSignal.takeUnless { it.isConstant },
            modifier = modifier,
            children = children,
        ),
    )
    return result
}

/**
 * CSS Grid container parameterized by typed [TrackSize] column definitions and `min-inline-size: 0`.
 *
 * @param R Result type returned by [content].
 * @param id Stable node identifier.
 * @param columns Non-empty list of [TrackSize] definitions for `grid-template-columns`.
 * @param gap Default gap (or column gap when [rowGap] is specified).
 * @param rowGap Optional distinct row gap token.
 * @param align Block-axis cell alignment (`align-items`).
 * @param padding Optional logical padding around the grid.
 * @param tag HTML element tag (defaults to `div`).
 * @param modifier Token-governed [StyleModifier] overrides.
 * @param content Child topology builder inheriting the ambient [dev.blok.style.SurfaceContext].
 * @return Result returned by [content].
 * @throws IllegalArgumentException if [columns] is empty.
 */
fun <R> TopologyScope.grid(
    id: String,
    columns: List<TrackSize>,
    gap: LengthToken = Space.Md,
    rowGap: LengthToken? = null,
    align: FlexAlign = FlexAlign.Stretch,
    padding: LengthToken? = null,
    tag: String = "div",
    modifier: StyleModifier = StyleModifier.Empty,
    content: TopologyScope.() -> R,
): R {
    require(columns.isNotEmpty()) { "grid '$id' requires at least one column TrackSize" }
    return emitGridNode(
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
 * @param R Result type returned by [content].
 * @param id Stable node identifier.
 * @param columns Single [TrackSize] expression for `grid-template-columns`.
 * @param gap Default gap (or column gap when [rowGap] is specified).
 * @param rowGap Optional distinct row gap token.
 * @param align Block-axis cell alignment (`align-items`).
 * @param padding Optional logical padding around the grid.
 * @param tag HTML element tag (defaults to `div`).
 * @param modifier Token-governed [StyleModifier] overrides.
 * @param content Child topology builder inheriting the ambient [dev.blok.style.SurfaceContext].
 * @return Result returned by [content].
 */
fun <R> TopologyScope.grid(
    id: String,
    columns: TrackSize,
    gap: LengthToken = Space.Md,
    rowGap: LengthToken? = null,
    align: FlexAlign = FlexAlign.Stretch,
    padding: LengthToken? = null,
    tag: String = "div",
    modifier: StyleModifier = StyleModifier.Empty,
    content: TopologyScope.() -> R,
): R = grid(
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
 * @param R Result type returned by [content].
 * @param id Stable node identifier.
 * @param columns Reactive [Signal] emitting non-empty lists of [TrackSize] definitions.
 * @param gap Default gap (or column gap when [rowGap] is specified).
 * @param rowGap Optional distinct row gap token.
 * @param align Block-axis cell alignment (`align-items`).
 * @param padding Optional logical padding around the grid.
 * @param tag HTML element tag (defaults to `div`).
 * @param modifier Token-governed [StyleModifier] overrides.
 * @param content Child topology builder inheriting the ambient [dev.blok.style.SurfaceContext].
 * @return Result returned by [content].
 * @throws IllegalArgumentException if [columns] evaluates to an empty list.
 */
fun <R> TopologyScope.grid(
    id: String,
    columns: Signal<List<TrackSize>>,
    gap: LengthToken = Space.Md,
    rowGap: LengthToken? = null,
    align: FlexAlign = FlexAlign.Stretch,
    padding: LengthToken? = null,
    tag: String = "div",
    modifier: StyleModifier = StyleModifier.Empty,
    content: TopologyScope.() -> R,
): R = emitGridNode(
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

private fun <R> TopologyScope.emitGridNode(
    id: String,
    staticColumns: List<TrackSize>?,
    reactiveColumns: Signal<List<TrackSize>>?,
    gap: LengthToken,
    rowGap: LengthToken?,
    align: FlexAlign,
    padding: LengthToken?,
    tag: String,
    modifier: StyleModifier,
    content: TopologyScope.() -> R,
): R {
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
    modifier.applyTo(attrs, styles)

    val dynamicStyles = linkedMapOf<String, Signal<String?>>()
    if (reactiveColumns != null) {
        bindStyle(
            prop = "grid-template-columns",
            sig = reactiveColumns.map(label = "$id.grid.cols") { tracks ->
                require(tracks.isNotEmpty()) { "grid '$id' requires at least one column TrackSize" }
                tracks.joinToString(" ") { it.cssValue }
            },
            inlineStyles = styles,
            dynamicStyles = dynamicStyles,
        )
    }

    val (children, result) = buildChildNodesWithResult(surfaceContext, surfaceContextSignal, content)
    addNode(
        PrimitiveElementNode(
            id = NodeId(id),
            tag = tag,
            staticAttrs = attrs,
            inlineStyles = styles,
            dynamicStyles = dynamicStyles,
            surfaceContext = surfaceContext,
            dynamicSurfaceContext = surfaceContextSignal.takeUnless { it.isConstant },
            modifier = modifier,
            children = children,
        ),
    )
    return result
}

/**
 * CSS Grid subgrid container (`display: grid; grid-template-columns: subgrid`) that inherits
 * track sizing from an ancestor [grid].
 *
 * @param R Result type returned by [content].
 * @param id Stable node identifier.
 * @param spanColumns Optional positive column span (`grid-column: span N`).
 * @param gap Optional gap override for the subgrid tracks.
 * @param tag HTML element tag (defaults to `div`).
 * @param modifier Token-governed [StyleModifier] overrides.
 * @param content Child topology builder inheriting the ambient [dev.blok.style.SurfaceContext].
 * @return Result returned by [content].
 * @throws IllegalArgumentException if [spanColumns] is provided and less than `1`.
 */
fun <R> TopologyScope.subgrid(
    id: String,
    spanColumns: Int? = null,
    gap: LengthToken? = null,
    tag: String = "div",
    modifier: StyleModifier = StyleModifier.Empty,
    content: TopologyScope.() -> R,
): R {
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
    modifier.applyTo(attrs, styles)

    val (children, result) = buildChildNodesWithResult(surfaceContext, surfaceContextSignal, content)
    addNode(
        PrimitiveElementNode(
            id = NodeId(id),
            tag = tag,
            staticAttrs = attrs,
            inlineStyles = styles,
            surfaceContext = surfaceContext,
            dynamicSurfaceContext = surfaceContextSignal.takeUnless { it.isConstant },
            modifier = modifier,
            children = children,
        ),
    )
    return result
}

/**
 * Bounded scrollable container that uses logical `overflow-block: auto` / `overflow-inline: auto`
 * (never `overflow: hidden`) and `overscroll-behavior: contain` to prevent scroll chaining.
 *
 * @param R Result type returned by [content].
 * @param id Stable node identifier.
 * @param maxBlockSize Maximum logical block size before scrolling activates.
 * @param axis Scroll axis policy.
 * @param padding Optional logical padding inside the scroll viewport.
 * @param modifier Token-governed [StyleModifier] overrides.
 * @param content Child topology builder inheriting the ambient [dev.blok.style.SurfaceContext].
 * @return Result returned by [content].
 */
fun <R> TopologyScope.scrollBox(
    id: String,
    maxBlockSize: LengthToken,
    axis: ScrollAxis = ScrollAxis.Block,
    padding: LengthToken? = null,
    modifier: StyleModifier = StyleModifier.Empty,
    content: TopologyScope.() -> R,
): R {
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
    modifier.applyTo(attrs, styles)

    val (children, result) = buildChildNodesWithResult(surfaceContext, surfaceContextSignal, content)
    addNode(
        PrimitiveElementNode(
            id = NodeId(id),
            tag = "div",
            classes = listOf("blok-prim-scroll"),
            staticAttrs = attrs,
            inlineStyles = styles,
            surfaceContext = surfaceContext,
            dynamicSurfaceContext = surfaceContextSignal.takeUnless { it.isConstant },
            modifier = modifier,
            children = children,
        ),
    )
    return result
}

/**
 * Container-query boundary (`container-type: inline-size`) with optional `container-name`,
 * logical `max-inline-size`, and inline centering via `margin-inline: auto`.
 *
 * @param R Result type returned by [content].
 * @param id Stable node identifier.
 * @param containerName Optional non-blank CSS `container-name`.
 * @param maxInlineSize Optional maximum inline width token.
 * @param center Whether to center horizontally using logical `margin-inline: auto`.
 * @param padding Optional logical padding inside the container.
 * @param tag HTML element tag (defaults to `div`).
 * @param modifier Token-governed [StyleModifier] overrides.
 * @param content Child topology builder inheriting the ambient [dev.blok.style.SurfaceContext].
 * @return Result returned by [content].
 * @throws IllegalArgumentException if [containerName] is non-null and blank.
 */
fun <R> TopologyScope.containerBox(
    id: String,
    containerName: String? = null,
    maxInlineSize: LengthToken? = null,
    center: Boolean = false,
    padding: LengthToken? = null,
    tag: String = "div",
    modifier: StyleModifier = StyleModifier.Empty,
    content: TopologyScope.() -> R,
): R {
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
    modifier.applyTo(attrs, styles)

    val (children, result) = buildChildNodesWithResult(surfaceContext, surfaceContextSignal, content)
    addNode(
        PrimitiveElementNode(
            id = NodeId(id),
            tag = tag,
            staticAttrs = attrs,
            inlineStyles = styles,
            surfaceContext = surfaceContext,
            dynamicSurfaceContext = surfaceContextSignal.takeUnless { it.isConstant },
            modifier = modifier,
            children = children,
        ),
    )
    return result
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
    modifier.applyTo(attrs, styles)

    addNode(
        PrimitiveElementNode(
            id = NodeId(id),
            tag = tag,
            role = role,
            staticAttrs = attrs,
            inlineStyles = styles,
            surfaceContext = surfaceContext,
            dynamicSurfaceContext = surfaceContextSignal.takeUnless { it.isConstant },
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
            dynamicSurfaceContext = surfaceContextSignal.takeUnless { it.isConstant },
            contrastTier = ApcaContrastTier.NonText,
        ),
    )
}
