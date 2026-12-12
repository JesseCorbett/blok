@file:OptIn(BlokInternal::class)

package dev.blok.primitives

import dev.blok.BlokInternal
import dev.blok.chronicle.NodeId
import dev.blok.chronicle.Signal
import dev.blok.chronicle.asSignal
import dev.blok.chronicle.combine
import dev.blok.chronicle.constSignal
import dev.blok.chronicle.isConstant
import dev.blok.chronicle.map
import dev.blok.contract.BlokContract
import dev.blok.contract.Bound
import dev.blok.contract.ListHandle
import dev.blok.contract.ReadoutHandle
import dev.blok.style.AltText
import dev.blok.style.ApcaContrastTier
import dev.blok.style.LengthToken
import dev.blok.style.MediaFit
import dev.blok.style.OverflowPolicy
import dev.blok.style.Radii
import dev.blok.style.Space
import dev.blok.style.StyleModifier
import dev.blok.style.SurfaceContext
import dev.blok.style.SurfaceLayer
import dev.blok.style.SurfaceTone
import dev.blok.style.applyTo
import dev.blok.style.contextFor
import dev.blok.topology.BlokTopologyDsl
import dev.blok.topology.HeadingSectionScope
import dev.blok.topology.KeyedListNode
import dev.blok.topology.LayoutKind
import dev.blok.topology.PrimitiveElementNode
import dev.blok.topology.SemanticNode
import dev.blok.topology.TopologyScope
import dev.blok.topology.emitAtH2Section

// -----------------------------------------------------------------------------
// Part 1.3 — Phantom-Typed Section Progression
// -----------------------------------------------------------------------------

/**
 * Phantom-typed semantic `<section aria-labelledby="$id.heading">` starting at
 * [dev.blok.topology.H2] (`<h2>`) from a root [TopologyScope].
 *
 * Inside [content], the receiver is typed as [HeadingSectionScope.AtH2] (a subtype of
 * `HeadingSectionScope<H2>` and [TopologyScope]), so any nested `section(...)` call resolves to
 * the member overload and advances monotonically (`H2 -> H3 -> H4 -> H5 -> H6`, saturating at
 * `H6`) with compile-time heading-rank safety while keeping every `TopologyScope` extension
 * function available.
 *
 * @param R Result type returned by [content].
 * @param id Stable node identifier for the `<section>` element (heading uses `"$id.heading"`).
 * @param title Reactive heading text signal rendered inside `<h2>`.
 * @param tone Optional reactive [SurfaceTone] establishing a surface panel context for this section.
 * @param padding Logical block and inline padding inside the section.
 * @param modifier Token-governed [StyleModifier] overrides applied to the `<section>`.
 * @param content Child projection lambda executing inside [HeadingSectionScope.AtH2].
 * @return Result returned by [content].
 * @throws IllegalArgumentException if [title] is constant and blank.
 */
fun <R> TopologyScope.section(
    id: String,
    title: Signal<String>,
    tone: Signal<SurfaceTone>? = null,
    padding: LengthToken = Space.Md,
    modifier: StyleModifier = StyleModifier.Empty,
    content: HeadingSectionScope.AtH2.() -> R,
): R = emitAtH2Section(
    id = id,
    title = title,
    tone = tone,
    padding = padding,
    modifier = modifier,
    content = content,
)

// -----------------------------------------------------------------------------
// Part 1.3 — Semantic Landmarks
// -----------------------------------------------------------------------------

/**
 * Semantic `<nav aria-label="...">` navigation landmark enforcing a non-blank accessible label.
 *
 * When multiple `<nav>` landmarks appear in the same document, [dev.blok.spec.SemanticAuditor]
 * verifies via `a11y.nav-distinct-labels` that every `<nav>` carries a distinct, non-blank label.
 *
 * @param R Result type returned by [content].
 * @param id Stable node identifier.
 * @param ariaLabel Mandatory non-blank reactive `aria-label` identifying this navigation landmark.
 * @param modifier Token-governed [StyleModifier] overrides applied to the `<nav>` element.
 * @param content Child topology builder inheriting the ambient [SurfaceContext].
 * @return Result returned by [content].
 * @throws IllegalArgumentException if [ariaLabel] is constant and blank.
 */
fun <R> TopologyScope.landmarkNav(
    id: String,
    ariaLabel: Signal<String>,
    modifier: StyleModifier = StyleModifier.Empty,
    content: TopologyScope.() -> R,
): R {
    requireNonBlankIfConstant(ariaLabel) { "landmarkNav '$id' must provide a non-blank ariaLabel" }
    val attrs = linkedMapOf<String, String>()
    val dynamicAttrs = linkedMapOf<String, Signal<String?>>()
    bindAttr("aria-label", ariaLabel.map { it.trim() }, attrs, dynamicAttrs)
    val styles = linkedMapOf(
        "min-inline-size" to "0",
    )
    modifier.applyTo(attrs, styles)

    val (children, result) = buildChildNodesWithResult(surfaceContext, surfaceContextSignal, content)
    addNode(
        PrimitiveElementNode(
            id = NodeId(id),
            tag = "nav",
            staticAttrs = attrs,
            dynamicAttrs = dynamicAttrs,
            inlineStyles = styles,
            surfaceContext = surfaceContext,
            dynamicSurfaceContext = surfaceContextSignal.takeUnless { it.isConstant },
            accessibleLabel = ariaLabel.currentUntracked().trim(),
            modifier = modifier,
            children = children,
            contrastTier = ApcaContrastTier.NonText,
        ),
    )
    return result
}

/**
 * Semantic `<aside aria-label="...">` complementary landmark for sidebars, contextual inspectors,
 * or tangentially related panels.
 *
 * @param R Result type returned by [content].
 * @param id Stable node identifier.
 * @param ariaLabel Mandatory non-blank reactive `aria-label` describing the complementary region.
 * @param tone Optional reactive [SurfaceTone] establishing a surface background/foreground context.
 * @param padding Logical block and inline padding inside the `<aside>`.
 * @param modifier Token-governed [StyleModifier] overrides applied to the `<aside>`.
 * @param content Child topology builder executing with the resolved [SurfaceContext].
 * @return Result returned by [content].
 * @throws IllegalArgumentException if [ariaLabel] is constant and blank.
 */
fun <R> TopologyScope.aside(
    id: String,
    ariaLabel: Signal<String>,
    tone: Signal<SurfaceTone>? = null,
    padding: LengthToken = Space.Md,
    modifier: StyleModifier = StyleModifier.Empty,
    content: TopologyScope.() -> R,
): R {
    requireNonBlankIfConstant(ariaLabel) { "aside '$id' must provide a non-blank ariaLabel" }
    val attrs = linkedMapOf<String, String>()
    val dynamicAttrs = linkedMapOf<String, Signal<String?>>()
    bindAttr("aria-label", ariaLabel.map { it.trim() }, attrs, dynamicAttrs)

    val styles = linkedMapOf(
        "display" to "flex",
        "flex-direction" to "column",
        "gap" to Space.Sm.cssValue,
        "padding-block" to padding.cssValue,
        "padding-inline" to padding.cssValue,
        "min-inline-size" to "0",
    )
    val dynamicStyles = linkedMapOf<String, Signal<String?>>()

    val childSurface: SurfaceContext
    val childSurfaceSignal: Signal<SurfaceContext>
    if (tone != null) {
        val resolved = applySurfaceTone(
            tone = tone,
            layer = surfaceContext.layer,
            bordered = true,
            attrs = attrs,
            dynamicAttrs = dynamicAttrs,
            styles = styles,
            dynamicStyles = dynamicStyles,
        )
        childSurface = resolved.first
        childSurfaceSignal = resolved.second
        styles["border-radius"] = Radii.Md.cssValue
    } else {
        childSurface = surfaceContext
        childSurfaceSignal = surfaceContextSignal
    }
    modifier.applyTo(attrs, styles)

    val (children, result) = buildChildNodesWithResult(childSurface, childSurfaceSignal, content)
    addNode(
        PrimitiveElementNode(
            id = NodeId(id),
            tag = "aside",
            staticAttrs = attrs,
            dynamicAttrs = dynamicAttrs,
            inlineStyles = styles,
            dynamicStyles = dynamicStyles,
            surfaceContext = childSurface,
            dynamicSurfaceContext = childSurfaceSignal.takeUnless { it.isConstant },
            accessibleLabel = ariaLabel.currentUntracked().trim(),
            modifier = modifier,
            children = children,
            contrastTier = ApcaContrastTier.NonText,
        ),
    )
    return result
}

/**
 * Semantic `<article>` surface container for self-contained compositions such as feed entries,
 * cards, documentation excerpts, or entity detail summaries.
 *
 * @param R Result type returned by [content].
 * @param id Stable node identifier.
 * @param ariaLabel Optional reactive `aria-label` naming the article when no inner heading serves as its label.
 * @param tone Reactive semantic [SurfaceTone] establishing the article's [SurfaceContext] (defaults to [SurfaceTone.Surface1]).
 * @param padding Logical block and inline padding inside the `<article>`.
 * @param modifier Token-governed [StyleModifier] overrides applied to the `<article>`.
 * @param content Child topology builder executing with the resolved [SurfaceContext].
 * @return Result returned by [content].
 */
fun <R> TopologyScope.article(
    id: String,
    ariaLabel: Signal<String>? = null,
    tone: Signal<SurfaceTone> = SurfaceTone.Surface1.asSignal,
    padding: LengthToken = Space.Md,
    modifier: StyleModifier = StyleModifier.Empty,
    content: TopologyScope.() -> R,
): R {
    val attrs = linkedMapOf<String, String>()
    val dynamicAttrs = linkedMapOf<String, Signal<String?>>()
    if (ariaLabel != null) {
        bindAttr(
            "aria-label",
            ariaLabel.map { it.trim().takeIf { s -> s.isNotBlank() } },
            attrs,
            dynamicAttrs,
        )
    }
    val styles = linkedMapOf(
        "display" to "flex",
        "flex-direction" to "column",
        "gap" to Space.Sm.cssValue,
        "padding-block" to padding.cssValue,
        "padding-inline" to padding.cssValue,
        "border-radius" to Radii.Md.cssValue,
        "min-inline-size" to "0",
    )
    val dynamicStyles = linkedMapOf<String, Signal<String?>>()

    val (childSurface, childSurfaceSignal) = applySurfaceTone(
        tone = tone,
        layer = surfaceContext.layer,
        bordered = true,
        attrs = attrs,
        dynamicAttrs = dynamicAttrs,
        styles = styles,
        dynamicStyles = dynamicStyles,
    )
    modifier.applyTo(attrs, styles)

    val (children, result) = buildChildNodesWithResult(childSurface, childSurfaceSignal, content)
    addNode(
        PrimitiveElementNode(
            id = NodeId(id),
            tag = "article",
            staticAttrs = attrs,
            dynamicAttrs = dynamicAttrs,
            inlineStyles = styles,
            dynamicStyles = dynamicStyles,
            surfaceContext = childSurface,
            dynamicSurfaceContext = childSurfaceSignal.takeUnless { it.isConstant },
            accessibleLabel = ariaLabel?.currentUntracked()?.trim()?.takeIf { it.isNotBlank() },
            modifier = modifier,
            children = children,
            contrastTier = ApcaContrastTier.NonText,
        ),
    )
    return result
}

/**
 * Semantic page shell emitting optional `<header>`, mandatory `<main>`, and optional `<footer>`
 * landmarks inside a full-height (`100dvh`, zero raw `vh`) logical CSS Grid container.
 *
 * At most one `<main>` landmark may be active per document; violating this fails
 * `a11y.single-main` in [dev.blok.spec.SemanticAuditor].
 *
 * @param R Result type returned by [content].
 * @param id Stable node identifier prefix (`"$id.header"`, `"$id.main"`, `"$id.footer"`).
 * @param header Optional projection builder populating the top `<header>` banner landmark.
 * @param footer Optional projection builder populating the bottom `<footer>` contentinfo landmark.
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer shell container.
 * @param content Projection builder populating the primary `<main>` landmark.
 * @return Result returned by [content].
 */
fun <R> TopologyScope.mainShell(
    id: String,
    header: (TopologyScope.() -> Unit)? = null,
    footer: (TopologyScope.() -> Unit)? = null,
    modifier: StyleModifier = StyleModifier.Empty,
    content: TopologyScope.() -> R,
): R {
    val attrs = linkedMapOf<String, String>()
    val gridRows = buildString {
        if (header != null) append("auto ")
        append("1fr")
        if (footer != null) append(" auto")
    }
    val styles = linkedMapOf(
        "display" to "grid",
        "grid-template-rows" to gridRows,
        "min-block-size" to "100dvh",
        "inline-size" to "100%",
        "min-inline-size" to "0",
    )
    modifier.applyTo(attrs, styles)

    val shellChildren = mutableListOf<SemanticNode>()
    if (header != null) {
        val headerSurface = theme.contextFor(SurfaceTone.Surface1, SurfaceLayer.Base, themeMode.currentUntracked())
        shellChildren.add(
            PrimitiveElementNode(
                id = NodeId("$id.header"),
                tag = "header",
                classes = listOf("blok-header"),
                staticAttrs = mapOf("data-blok-surface" to SurfaceTone.Surface1.name.lowercase()),
                inlineStyles = mapOf(
                    "min-inline-size" to "0",
                ),
                surfaceContext = headerSurface,
                children = buildChildNodes(headerSurface, constSignal(headerSurface), header),
                contrastTier = ApcaContrastTier.NonText,
            ),
        )
    }

    val (mainChildren, result) = buildChildNodesWithResult(surfaceContext, surfaceContextSignal, content)
    shellChildren.add(
        PrimitiveElementNode(
            id = NodeId("$id.main"),
            tag = "main",
            classes = listOf("blok-main"),
            inlineStyles = mapOf(
                "min-inline-size" to "0",
            ),
            surfaceContext = surfaceContext,
            dynamicSurfaceContext = surfaceContextSignal.takeUnless { it.isConstant },
            children = mainChildren,
            contrastTier = ApcaContrastTier.NonText,
        ),
    )

    if (footer != null) {
        val footerSurface = theme.contextFor(SurfaceTone.Surface1, SurfaceLayer.Base, themeMode.currentUntracked())
        shellChildren.add(
            PrimitiveElementNode(
                id = NodeId("$id.footer"),
                tag = "footer",
                classes = listOf("blok-footer"),
                staticAttrs = mapOf("data-blok-surface" to SurfaceTone.Surface1.name.lowercase()),
                inlineStyles = mapOf(
                    "min-inline-size" to "0",
                ),
                surfaceContext = footerSurface,
                children = buildChildNodes(footerSurface, constSignal(footerSurface), footer),
                contrastTier = ApcaContrastTier.NonText,
            ),
        )
    }

    addNode(
        PrimitiveElementNode(
            id = NodeId(id),
            tag = "div",
            classes = listOf("blok-shell"),
            staticAttrs = attrs,
            inlineStyles = styles,
            surfaceContext = surfaceContext,
            dynamicSurfaceContext = surfaceContextSignal.takeUnless { it.isConstant },
            modifier = modifier,
            children = shellChildren,
            contrastTier = ApcaContrastTier.NonText,
        ),
    )
    return result
}

// -----------------------------------------------------------------------------
// Part 1.3 — Semantic Lists (`<ul>` / `<ol>` / `<dl>`)
// -----------------------------------------------------------------------------

/**
 * Scoped builder inside [list] restricting direct children to valid semantic `<li>` items.
 */
@BlokTopologyDsl
class ListScope internal constructor(
    private val parentScope: TopologyScope,
    private val items: MutableList<SemanticNode>,
) {
    /**
     * Emits a semantic `<li>` list item inside the enclosing `<ul>` or `<ol>`.
     *
     * @param R Result type returned by [content].
     * @param id Stable node identifier for this `<li>` element.
     * @param ariaCurrent Optional reactive `aria-current` attribute token (for example `"step"`
     *   or `"page"`); when the signal emits `null`, the attribute is omitted.
     * @param modifier Token-governed [StyleModifier] overrides applied to the `<li>`.
     * @param content Child topology builder inheriting the ambient [SurfaceContext].
     * @return Result returned by [content].
     */
    fun <R> item(
        id: String,
        ariaCurrent: Signal<String?>? = null,
        modifier: StyleModifier = StyleModifier.Empty,
        content: TopologyScope.() -> R,
    ): R {
        val attrs = linkedMapOf<String, String>()
        val dynamicAttrs = linkedMapOf<String, Signal<String?>>()
        if (ariaCurrent != null) {
            bindAttr("aria-current", ariaCurrent, attrs, dynamicAttrs)
        }
        val styles = linkedMapOf(
            "min-inline-size" to "0",
        )
        modifier.applyTo(attrs, styles)
        val (children, result) = parentScope.buildChildNodesWithResult(
            parentScope.surfaceContext,
            parentScope.surfaceContextSignal,
            content,
        )
        items.add(
            PrimitiveElementNode(
                id = NodeId(id),
                tag = "li",
                staticAttrs = attrs,
                dynamicAttrs = dynamicAttrs,
                inlineStyles = styles,
                surfaceContext = parentScope.surfaceContext,
                dynamicSurfaceContext = parentScope.surfaceContextSignal.takeUnless { it.isConstant },
                modifier = modifier,
                children = children,
                contrastTier = ApcaContrastTier.NonText,
            ),
        )
        return result
    }
}

/**
 * Semantic HTML list (`<ul>` when [ordered] is `false`, or `<ol>` when `true`) whose direct
 * children are constrained to `<li>` entries via [ListScope].
 *
 * @param R Result type returned by [content].
 * @param id Stable node identifier.
 * @param ordered Whether to emit an ordered `<ol>` list (defaults to unordered `<ul>`).
 * @param gap Vertical spacing token between list items.
 * @param modifier Token-governed [StyleModifier] overrides applied to the list element.
 * @param content [ListScope] builder populating `<li>` items via [ListScope.item].
 * @return Result returned by [content].
 */
fun <R> TopologyScope.list(
    id: String,
    ordered: Boolean = false,
    gap: LengthToken = Space.Xs,
    modifier: StyleModifier = StyleModifier.Empty,
    content: ListScope.() -> R,
): R {
    val attrs = linkedMapOf<String, String>()
    val styles = linkedMapOf(
        "display" to "flex",
        "flex-direction" to "column",
        "gap" to gap.cssValue,
        "margin-block" to "0",
        "padding-inline" to "0",
        "min-inline-size" to "0",
    )
    modifier.applyTo(attrs, styles)

    val listItems = mutableListOf<SemanticNode>()
    val result = ListScope(this, listItems).content()

    addNode(
        PrimitiveElementNode(
            id = NodeId(id),
            tag = if (ordered) "ol" else "ul",
            staticAttrs = attrs,
            inlineStyles = styles,
            surfaceContext = surfaceContext,
            dynamicSurfaceContext = surfaceContextSignal.takeUnless { it.isConstant },
            modifier = modifier,
            children = listItems,
            contrastTier = ApcaContrastTier.NonText,
        ),
    )
    return result
}

/**
 * Scoped builder inside [descriptionList] emitting HTML5-valid `<dt>`/`<dd>` term-detail pairs
 * grouped in logical `<div>` containers for multi-column CSS Grid alignment.
 */
@BlokTopologyDsl
class DescriptionListScope internal constructor(
    private val parentScope: TopologyScope,
    private val entries: MutableList<SemanticNode>,
) {
    /**
     * Emits a `<dt>` term paired with a reactive `<dd>` detail string.
     *
     * @param id Stable node identifier prefix (`"$id.term"` and `"$id.detail"`).
     * @param term Non-blank reactive label rendered inside `<dt>`.
     * @param detail Reactive detail text signal rendered inside `<dd>`.
     * @param modifier Token-governed [StyleModifier] overrides applied to the entry group wrapper.
     * @throws IllegalArgumentException if [term] is constant and blank.
     */
    fun entry(
        id: String,
        term: Signal<String>,
        detail: Signal<String>,
        modifier: StyleModifier = StyleModifier.Empty,
    ) = emitEntry(id, term, modifier, detailText = detail, detailBlock = null)

    /**
     * Rich [entry] overload emitting a `<dt>` term paired with a `<dd>` containing arbitrary
     * child primitives (such as badges, inline text, or contract-bound controls).
     *
     * @param id Stable node identifier prefix (`"$id.term"` and `"$id.detail"`).
     * @param term Non-blank reactive label rendered inside `<dt>`.
     * @param modifier Token-governed [StyleModifier] overrides applied to the entry group wrapper.
     * @param detail Topology builder populating the `<dd>` container.
     * @throws IllegalArgumentException if [term] is constant and blank.
     */
    fun entry(
        id: String,
        term: Signal<String>,
        modifier: StyleModifier = StyleModifier.Empty,
        detail: TopologyScope.() -> Unit,
    ) = emitEntry(id, term, modifier, detailText = null, detailBlock = detail)

    private fun emitEntry(
        id: String,
        term: Signal<String>,
        modifier: StyleModifier,
        detailText: Signal<String>?,
        detailBlock: (TopologyScope.() -> Unit)?,
    ) {
        requireNonBlankIfConstant(term) { "descriptionList entry '$id' term must not be blank" }
        val (secondarySurface, secondaryDynamicSurface) = parentScope.resolveTextSurfaceContext(TextTone.Secondary)
        val groupAttrs = linkedMapOf<String, String>()
        val groupStyles = linkedMapOf(
            "display" to "flex",
            "flex-direction" to "column",
            "gap" to Space.Xs.cssValue,
            "min-inline-size" to "0",
        )
        modifier.applyTo(groupAttrs, groupStyles)

        val dtNode = PrimitiveElementNode(
            id = NodeId("$id.term"),
            tag = "dt",
            inlineStyles = mapOf(
                "font-size" to "0.85rem",
                "font-weight" to "600",
                "color" to TextTone.Secondary.cssVar,
            ),
            text = term,
            surfaceContext = secondarySurface,
            dynamicSurfaceContext = secondaryDynamicSurface,
            contrastTier = ApcaContrastTier.UiControlOrHeading,
        )
        val parentDynSurface = parentScope.surfaceContextSignal.takeUnless { it.isConstant }
        val ddNode = if (detailText != null) {
            PrimitiveElementNode(
                id = NodeId("$id.detail"),
                tag = "dd",
                inlineStyles = mapOf(
                    "margin-inline-start" to "0",
                    "color" to TextTone.Primary.cssVar,
                ),
                text = detailText,
                surfaceContext = parentScope.surfaceContext,
                dynamicSurfaceContext = parentDynSurface,
                contrastTier = ApcaContrastTier.BodyText,
            )
        } else {
            PrimitiveElementNode(
                id = NodeId("$id.detail"),
                tag = "dd",
                inlineStyles = mapOf(
                    "margin-inline-start" to "0",
                    "min-inline-size" to "0",
                ),
                surfaceContext = parentScope.surfaceContext,
                dynamicSurfaceContext = parentDynSurface,
                children = parentScope.buildChildNodes(
                    parentScope.surfaceContext,
                    parentScope.surfaceContextSignal,
                    detailBlock!!,
                ),
                contrastTier = ApcaContrastTier.NonText,
            )
        }

        entries.add(
            PrimitiveElementNode(
                id = NodeId(id),
                tag = "div",
                staticAttrs = groupAttrs,
                inlineStyles = groupStyles,
                surfaceContext = parentScope.surfaceContext,
                dynamicSurfaceContext = parentDynSurface,
                modifier = modifier,
                children = listOf(dtNode, ddNode),
                contrastTier = ApcaContrastTier.NonText,
            ),
        )
    }
}

/**
 * Semantic HTML description list (`<dl>`) arranging `<dt>`/`<dd>` metadata entries in a responsive
 * CSS Grid with [columns] tracks.
 *
 * @param R Result type returned by [content].
 * @param id Stable node identifier.
 * @param columns Positive number of grid columns (defaults to `1`).
 * @param gap Spacing token between grid cells.
 * @param modifier Token-governed [StyleModifier] overrides applied to the `<dl>` element.
 * @param content [DescriptionListScope] builder populating term/detail entries.
 * @return Result returned by [content].
 * @throws IllegalArgumentException if [columns] is `< 1`.
 */
fun <R> TopologyScope.descriptionList(
    id: String,
    columns: Int = 1,
    gap: LengthToken = Space.Sm,
    modifier: StyleModifier = StyleModifier.Empty,
    content: DescriptionListScope.() -> R,
): R {
    require(columns >= 1) { "descriptionList '$id' columns must be >= 1, got $columns" }
    val attrs = linkedMapOf<String, String>()
    val styles = linkedMapOf(
        "display" to "grid",
        "grid-template-columns" to "repeat($columns, minmax(0, 1fr))",
        "gap" to gap.cssValue,
        "margin-block" to "0",
        "min-inline-size" to "0",
    )
    modifier.applyTo(attrs, styles)

    val entryNodes = mutableListOf<SemanticNode>()
    val result = DescriptionListScope(this, entryNodes).content()

    addNode(
        PrimitiveElementNode(
            id = NodeId(id),
            tag = "dl",
            staticAttrs = attrs,
            inlineStyles = styles,
            surfaceContext = surfaceContext,
            dynamicSurfaceContext = surfaceContextSignal.takeUnless { it.isConstant },
            modifier = modifier,
            children = entryNodes,
            contrastTier = ApcaContrastTier.NonText,
        ),
    )
    return result
}

// -----------------------------------------------------------------------------
// Part 1.3 — Semantic Table Primitives (`<table>`, `<caption>`, `<thead>`, `<tbody>`, `<tr>`, `<th>`, `<td>`)
// -----------------------------------------------------------------------------

/**
 * HTML `scope` attribute values for semantic table header cells (`<th>`).
 *
 * @property htmlValue Serialized HTML `scope` attribute keyword.
 */
enum class TableHeaderScope(internal val htmlValue: String) {
    /** Header applies to all cells in its column (`scope="col"`). */
    Col("col"),

    /** Header applies to all cells in its row (`scope="row"`). */
    Row("row"),

    /** Header applies to a group of columns (`scope="colgroup"`). */
    ColGroup("colgroup"),

    /** Header applies to a group of rows (`scope="rowgroup"`). */
    RowGroup("rowgroup"),
}

/**
 * WAI-ARIA `aria-sort` direction values for sortable `<th>` column or row headers.
 *
 * @property ariaValue Serialized `aria-sort` attribute value.
 */
enum class SortDirection(internal val ariaValue: String) {
    /** No active sort applied to this column (`aria-sort="none"`). */
    None("none"),

    /** Column sorted in ascending order (`aria-sort="ascending"`). */
    Ascending("ascending"),

    /** Column sorted in descending order (`aria-sort="descending"`). */
    Descending("descending"),
}

/**
 * Logical inline text alignment for table header (`<th>`) and data (`<td>`) cells.
 *
 * @property cssValue Serialized CSS logical `text-align` keyword (`start`, `center`, or `end`).
 */
enum class CellAlign(internal val cssValue: String) {
    /** Align cell content to the inline start edge (`text-align: start`). */
    Start("start"),

    /** Center cell content horizontally (`text-align: center`). */
    Center("center"),

    /** Align cell content to the inline end edge (`text-align: end`), ideal for numeric columns. */
    End("end"),
}

/**
 * Scoped builder inside `<tr>` allowing semantic `<th>` header cells and `<td>` data cells.
 */
@BlokTopologyDsl
class TableRowScope internal constructor(
    private val parentScope: TopologyScope,
    private val cells: MutableList<SemanticNode>,
) {
    /**
     * Emits a semantic `<th>` table header cell with reactive [label], explicit [scope], and
     * optional reactive `aria-sort` state.
     *
     * @param id Stable node identifier.
     * @param label Reactive non-blank header text signal.
     * @param scope HTML `scope` attribute (`Col`, `Row`, `ColGroup`, or `RowGroup`).
     * @param sort Optional reactive [SortDirection] signal mapped to `aria-sort="ascending"|"descending"|"none"`.
     * @param align Logical inline text alignment (`Start`, `Center`, or `End`).
     * @param modifier Token-governed [StyleModifier] overrides applied to the `<th>`.
     * @throws IllegalArgumentException if [label] is constant and blank.
     */
    fun th(
        id: String,
        label: Signal<String>,
        scope: TableHeaderScope = TableHeaderScope.Col,
        sort: Signal<SortDirection>? = null,
        align: CellAlign = CellAlign.Start,
        modifier: StyleModifier = StyleModifier.Empty,
    ) {
        requireNonBlankIfConstant(label) { "th '$id' label must not be blank" }
        emitTh(id, scope, sort, align, modifier, labelText = label, content = null)
    }

    /**
     * Rich [th] overload for header cells containing custom child primitives (such as a sortable
     * column button bound to a contract handle) while carrying semantic `scope` and `aria-sort`.
     *
     * @param id Stable node identifier.
     * @param scope HTML `scope` attribute (`Col`, `Row`, `ColGroup`, or `RowGroup`).
     * @param sort Optional reactive [SortDirection] signal mapped to `aria-sort`.
     * @param align Logical inline text alignment.
     * @param modifier Token-governed [StyleModifier] overrides applied to the `<th>`.
     * @param content Child topology builder populating the header cell.
     */
    fun th(
        id: String,
        scope: TableHeaderScope = TableHeaderScope.Col,
        sort: Signal<SortDirection>? = null,
        align: CellAlign = CellAlign.Start,
        modifier: StyleModifier = StyleModifier.Empty,
        content: TopologyScope.() -> Unit,
    ) = emitTh(id, scope, sort, align, modifier, labelText = null, content = content)

    private fun emitTh(
        id: String,
        scope: TableHeaderScope,
        sort: Signal<SortDirection>?,
        align: CellAlign,
        modifier: StyleModifier,
        labelText: Signal<String>?,
        content: (TopologyScope.() -> Unit)?,
    ) {
        val attrs = linkedMapOf("scope" to scope.htmlValue)
        val dynamicAttrs = linkedMapOf<String, Signal<String?>>()
        sort?.let { sortSig ->
            bindAttr("aria-sort", sortSig.map { it.ariaValue }, attrs, dynamicAttrs)
        }
        val styles = defaultThStyles(align)
        modifier.applyTo(attrs, styles)

        cells.add(
            PrimitiveElementNode(
                id = NodeId(id),
                tag = "th",
                staticAttrs = attrs,
                dynamicAttrs = dynamicAttrs,
                inlineStyles = styles,
                text = labelText,
                surfaceContext = parentScope.surfaceContext,
                dynamicSurfaceContext = parentScope.surfaceContextSignal.takeUnless { it.isConstant },
                modifier = modifier,
                children = if (content != null) {
                    parentScope.buildChildNodes(parentScope.surfaceContext, parentScope.surfaceContextSignal, content)
                } else {
                    emptyList()
                },
                contrastTier = if (labelText != null) ApcaContrastTier.UiControlOrHeading else ApcaContrastTier.NonText,
            ),
        )
    }

    /**
     * Emits a semantic `<td>` table data cell with logical alignment and optional column/row spans.
     *
     * @param R Result type returned by [content].
     * @param id Stable node identifier.
     * @param align Logical inline text alignment (`Start`, `Center`, or `End`).
     * @param colSpan Optional positive `colspan` attribute (`>= 1`).
     * @param rowSpan Optional positive `rowspan` attribute (`>= 1`).
     * @param modifier Token-governed [StyleModifier] overrides applied to the `<td>`.
     * @param content Child topology builder populating the table cell.
     * @return Result returned by [content].
     * @throws IllegalArgumentException if [colSpan] or [rowSpan] is `< 1`.
     */
    fun <R> td(
        id: String,
        align: CellAlign = CellAlign.Start,
        colSpan: Int? = null,
        rowSpan: Int? = null,
        modifier: StyleModifier = StyleModifier.Empty,
        content: TopologyScope.() -> R,
    ): R {
        colSpan?.let { require(it >= 1) { "td '$id' colSpan must be >= 1, got $it" } }
        rowSpan?.let { require(it >= 1) { "td '$id' rowSpan must be >= 1, got $it" } }

        val attrs = linkedMapOf<String, String>()
        if (colSpan != null) attrs["colspan"] = colSpan.toString()
        if (rowSpan != null) attrs["rowspan"] = rowSpan.toString()

        val styles = linkedMapOf(
            "text-align" to align.cssValue,
            "padding-block" to Space.Sm.cssValue,
            "padding-inline" to Space.Md.cssValue,
            "border-block-end" to "var(--blok-border-width, 1px) solid var(--blok-border-subtle)",
            "vertical-align" to "middle",
        )
        modifier.applyTo(attrs, styles)

        val (children, result) = parentScope.buildChildNodesWithResult(
            parentScope.surfaceContext,
            parentScope.surfaceContextSignal,
            content,
        )
        cells.add(
            PrimitiveElementNode(
                id = NodeId(id),
                tag = "td",
                staticAttrs = attrs,
                inlineStyles = styles,
                surfaceContext = parentScope.surfaceContext,
                dynamicSurfaceContext = parentScope.surfaceContextSignal.takeUnless { it.isConstant },
                modifier = modifier,
                children = children,
                contrastTier = ApcaContrastTier.NonText,
            ),
        )
        return result
    }

    private fun defaultThStyles(align: CellAlign): MutableMap<String, String> = linkedMapOf(
        "text-align" to align.cssValue,
        "font-size" to "0.85rem",
        "font-weight" to "600",
        "padding-block" to Space.Sm.cssValue,
        "padding-inline" to Space.Md.cssValue,
        "border-block-end" to "var(--blok-border-width, 1px) solid var(--blok-border-strong)",
        "color" to TextTone.Primary.cssVar,
        "vertical-align" to "middle",
    )
}

/**
 * Scoped builder for `<thead>`, `<tbody>`, and `<tfoot>` table row groups permitting semantic `<tr>` rows.
 */
@BlokTopologyDsl
open class TableSectionScope internal constructor(
    protected val parentScope: TopologyScope,
    protected val rows: MutableList<SemanticNode>,
) {
    /**
     * Emits a semantic `<tr>` table row inside the enclosing row group.
     *
     * @param R Result type returned by [content].
     * @param id Stable node identifier.
     * @param modifier Token-governed [StyleModifier] overrides applied to the `<tr>`.
     * @param content [TableRowScope] builder populating `<th>` and `<td>` cells.
     * @return Result returned by [content].
     */
    fun <R> tr(
        id: String,
        modifier: StyleModifier = StyleModifier.Empty,
        content: TableRowScope.() -> R,
    ): R {
        val attrs = linkedMapOf<String, String>()
        val styles = linkedMapOf<String, String>()
        modifier.applyTo(attrs, styles)

        val rowCells = mutableListOf<SemanticNode>()
        val result = TableRowScope(parentScope, rowCells).content()

        rows.add(
            PrimitiveElementNode(
                id = NodeId(id),
                tag = "tr",
                staticAttrs = attrs,
                inlineStyles = styles,
                surfaceContext = parentScope.surfaceContext,
                dynamicSurfaceContext = parentScope.surfaceContextSignal.takeUnless { it.isConstant },
                modifier = modifier,
                children = rowCells,
                contrastTier = ApcaContrastTier.NonText,
            ),
        )
        return result
    }
}

/**
 * Scoped builder for `<tbody>` supporting both static [tr] rows and Handle-First reactive [keyed]
 * [ListHandle] rows with full per-item `ItemC` contract auditing.
 */
@BlokTopologyDsl
class TableBodyScope internal constructor(
    parentScope: TopologyScope,
    rows: MutableList<SemanticNode>,
) : TableSectionScope(parentScope, rows) {
    /**
     * Binds a reactive [ListHandle] inside `<tbody>`, emitting keyed `<tr>` rows reconciled via
     * `KeyedListNode` while recording [ListHandle.id] on the enclosing [TopologyScope] and
     * verifying per-row [ItemC] contract completeness in [dev.blok.spec.SemanticAuditor].
     *
     * @param T Row item model type.
     * @param ItemC Per-row [BlokContract] subtype instantiated for each row.
     * @param id Stable node identifier for the keyed row collection.
     * @param handle Contract [ListHandle] providing reactive `items`, `keyOf`, and `itemContract`.
     * @param emptyText Accessible fallback message displayed when [handle] has no rows.
     * @param emptyColSpan Optional explicit `colspan` for the empty-state fallback `<td>` (defaults to `999`).
     * @param viewTransition Whether row additions, removals, and reorders participate in CSS View Transitions.
     * @param renderRow [TableSectionScope] builder rendering the row(s) via [tr] for each item.
     * @return [Bound] receipt confirming [handle] was bound to the topology.
     */
    fun <T, ItemC : BlokContract> keyed(
        id: String,
        handle: ListHandle<T, ItemC>,
        emptyText: String = "No rows.",
        emptyColSpan: Int? = null,
        viewTransition: Boolean = false,
        renderRow: TableSectionScope.(key: String, item: Signal<T>, itemContract: ItemC) -> Unit,
    ): Bound<ListHandle<T, ItemC>> {
        emptyColSpan?.let { require(it >= 1) { "keyed table '$id' emptyColSpan must be >= 1, got $it" } }
        val nodeId = NodeId(id)
        val capturedSurface = parentScope.surfaceContext
        val capturedSurfaceSignal = parentScope.surfaceContextSignal
        val capturedGuardFactory = parentScope.activeGuardFactory()

        fun buildRowScoped(key: String, itemSignal: Signal<T>) = parentScope.buildKeyedItemScoped(
            scopeId = "$id.row.$key",
            key = key,
            itemSignal = itemSignal,
            handle = handle,
            fallbackTag = "tr",
            fallbackStyles = emptyMap(),
            capturedSurface = capturedSurface,
            capturedSurfaceSignal = capturedSurfaceSignal,
            capturedGuardFactory = capturedGuardFactory,
        ) { itemContract ->
            val rowNodes = mutableListOf<SemanticNode>()
            TableSectionScope(this, rowNodes).renderRow(key, itemSignal, itemContract)
            rowNodes
        }

        rows.add(
            KeyedListNode(
                id = nodeId,
                items = handle.items,
                keyOf = handle.keyOf,
                layout = LayoutKind.Stack,
                emptyMessage = emptyText,
                renderItem = { key, itemSignal -> buildRowScoped(key, itemSignal).rootNode },
                boundHandleId = handle.id,
                itemContractAudit = { key, itemSignal -> buildRowScoped(key, itemSignal) },
                containerTag = "tbody",
                emptyColSpan = emptyColSpan,
                viewTransition = viewTransition,
            ),
        )
        parentScope.recordBoundHandle(handle.id, nodeId)
        return Bound(handle.id)
    }
}

/**
 * Scoped builder inside [table] structuring `<thead>`, `<tbody>`, and `<tfoot>` row groups.
 */
@BlokTopologyDsl
class TableScope internal constructor(
    private val parentScope: TopologyScope,
    private val sections: MutableList<SemanticNode>,
) {
    /**
     * Emits a semantic `<thead>` header row group.
     *
     * @param R Result type returned by [content].
     * @param id Stable node identifier.
     * @param modifier Token-governed [StyleModifier] overrides applied to `<thead>`.
     * @param content [TableSectionScope] builder populating header rows via [TableSectionScope.tr].
     * @return Result returned by [content].
     */
    fun <R> thead(
        id: String,
        modifier: StyleModifier = StyleModifier.Empty,
        content: TableSectionScope.() -> R,
    ): R {
        val headerSurface = parentScope.theme.contextFor(
            SurfaceTone.Surface2,
            parentScope.surfaceContext.layer,
            parentScope.themeMode.currentUntracked(),
        )
        val headerSurfaceSignal = if (parentScope.themeMode.isConstant) {
            constSignal(headerSurface)
        } else {
            parentScope.themeMode.map {
                parentScope.theme.contextFor(SurfaceTone.Surface2, parentScope.surfaceContext.layer, it)
            }
        }
        val attrs = linkedMapOf("data-blok-surface" to SurfaceTone.Surface2.name.lowercase())
        val styles = linkedMapOf(
            "background" to "var(--blok-surface-2)",
            "color" to "var(--blok-ink-primary)",
        )
        modifier.applyTo(attrs, styles)

        val headRows = mutableListOf<SemanticNode>()
        val result = parentScope.withSurface(headerSurface, headerSurfaceSignal) {
            TableSectionScope(this, headRows).content()
        }

        sections.add(
            PrimitiveElementNode(
                id = NodeId(id),
                tag = "thead",
                staticAttrs = attrs,
                inlineStyles = styles,
                surfaceContext = headerSurface,
                dynamicSurfaceContext = headerSurfaceSignal.takeUnless { it.isConstant },
                modifier = modifier,
                children = headRows,
                contrastTier = ApcaContrastTier.NonText,
            ),
        )
        return result
    }

    /**
     * Emits a single HTML5-valid `<tbody>` directly bound to a reactive [ListHandle], reconciling
     * keyed `<tr>` rows in place via `KeyedListNode(containerTag = "tbody")` without any nested
     * `<tbody>` or wrapper `<div>`.
     *
     * @param T Row item model type.
     * @param ItemC Per-row [BlokContract] subtype instantiated for each row.
     * @param id Stable node identifier for the keyed `<tbody>`.
     * @param handle Contract [ListHandle] providing reactive `items`, `keyOf`, and `itemContract`.
     * @param emptyText Accessible fallback message rendered in a spanning empty row when [handle] has no rows.
     * @param emptyColSpan Optional explicit `colspan` for the empty-state fallback `<td>` (defaults to `999`).
     * @param viewTransition Whether row additions, removals, and reorders participate in CSS View Transitions.
     * @param renderRow [TableSectionScope] builder rendering the row(s) via [TableSectionScope.tr] for each item.
     * @return [Bound] receipt confirming [handle] was bound to the topology.
     */
    fun <T, ItemC : BlokContract> tbodyKeyed(
        id: String,
        handle: ListHandle<T, ItemC>,
        emptyText: String = "No rows.",
        emptyColSpan: Int? = null,
        viewTransition: Boolean = false,
        renderRow: TableSectionScope.(key: String, item: Signal<T>, itemContract: ItemC) -> Unit,
    ): Bound<ListHandle<T, ItemC>> = TableBodyScope(parentScope, sections).keyed(
        id = id,
        handle = handle,
        emptyText = emptyText,
        emptyColSpan = emptyColSpan,
        viewTransition = viewTransition,
        renderRow = renderRow,
    )

    /**
     * Emits a semantic `<tbody>` body row group supporting static [TableSectionScope.tr] rows and
     * reactive Handle-First [TableBodyScope.keyed] rows.
     *
     * When [content] contains [TableBodyScope.keyed] collections, each keyed collection is emitted
     * directly as its own HTML5-valid `<tbody>` (`containerTag = "tbody"`) rather than nested inside
     * an outer `<tbody>` or `<div>`.
     *
     * @param R Result type returned by [content].
     * @param id Stable node identifier.
     * @param modifier Token-governed [StyleModifier] overrides applied to static `<tbody>` sections.
     * @param content [TableBodyScope] builder populating table rows.
     * @return Result returned by [content].
     */
    fun <R> tbody(
        id: String,
        modifier: StyleModifier = StyleModifier.Empty,
        content: TableBodyScope.() -> R,
    ): R {
        val attrs = linkedMapOf<String, String>()
        val styles = linkedMapOf<String, String>()
        modifier.applyTo(attrs, styles)

        val bodyRows = mutableListOf<SemanticNode>()
        val result = TableBodyScope(parentScope, bodyRows).content()
        val parentDynSurface = parentScope.surfaceContextSignal.takeUnless { it.isConstant }

        val hasKeyed = bodyRows.any { it is KeyedListNode<*> }
        if (!hasKeyed) {
            sections.add(
                PrimitiveElementNode(
                    id = NodeId(id),
                    tag = "tbody",
                    staticAttrs = attrs,
                    inlineStyles = styles,
                    surfaceContext = parentScope.surfaceContext,
                    dynamicSurfaceContext = parentDynSurface,
                    modifier = modifier,
                    children = bodyRows,
                    contrastTier = ApcaContrastTier.NonText,
                ),
            )
        } else {
            val staticRun = mutableListOf<SemanticNode>()
            var staticChunkIndex = 0
            fun flushStaticRun() {
                if (staticRun.isEmpty()) return
                val chunkId = if (staticChunkIndex == 0) id else "$id.part.$staticChunkIndex"
                staticChunkIndex++
                sections.add(
                    PrimitiveElementNode(
                        id = NodeId(chunkId),
                        tag = "tbody",
                        staticAttrs = attrs,
                        inlineStyles = styles,
                        surfaceContext = parentScope.surfaceContext,
                        dynamicSurfaceContext = parentDynSurface,
                        modifier = modifier,
                        children = staticRun.toList(),
                        contrastTier = ApcaContrastTier.NonText,
                    ),
                )
                staticRun.clear()
            }
            for (child in bodyRows) {
                if (child is KeyedListNode<*>) {
                    flushStaticRun()
                    sections.add(child)
                } else {
                    staticRun.add(child)
                }
            }
            flushStaticRun()
        }
        return result
    }

    /**
     * Emits a semantic `<tfoot>` footer row group for totals or table summaries.
     *
     * @param R Result type returned by [content].
     * @param id Stable node identifier.
     * @param modifier Token-governed [StyleModifier] overrides applied to `<tfoot>`.
     * @param content [TableSectionScope] builder populating footer rows via [TableSectionScope.tr].
     * @return Result returned by [content].
     */
    fun <R> tfoot(
        id: String,
        modifier: StyleModifier = StyleModifier.Empty,
        content: TableSectionScope.() -> R,
    ): R {
        val attrs = linkedMapOf<String, String>()
        val styles = linkedMapOf<String, String>()
        modifier.applyTo(attrs, styles)

        val footRows = mutableListOf<SemanticNode>()
        val result = TableSectionScope(parentScope, footRows).content()

        sections.add(
            PrimitiveElementNode(
                id = NodeId(id),
                tag = "tfoot",
                staticAttrs = attrs,
                inlineStyles = styles,
                surfaceContext = parentScope.surfaceContext,
                dynamicSurfaceContext = parentScope.surfaceContextSignal.takeUnless { it.isConstant },
                modifier = modifier,
                children = footRows,
                contrastTier = ApcaContrastTier.NonText,
            ),
        )
        return result
    }
}

/**
 * Semantic HTML `<table>` primitive with mandatory accessible `<caption>` and structured
 * `<thead>` / `<tbody>` / `<tfoot>` builders via [TableScope].
 *
 * @param R Result type returned by [content].
 * @param id Stable node identifier.
 * @param caption Mandatory non-blank reactive table caption rendered inside `<caption>`.
 * @param captionVisuallyHidden When `true`, attaches `.visually-hidden` to `<caption>` so it
 *   remains announced by assistive technology while hidden visually.
 * @param modifier Token-governed [StyleModifier] overrides applied to the `<table>`.
 * @param content [TableScope] builder defining `thead`, `tbody`, and optional `tfoot`.
 * @return Result returned by [content].
 * @throws IllegalArgumentException if [caption] is constant and blank.
 */
fun <R> TopologyScope.table(
    id: String,
    caption: Signal<String>,
    captionVisuallyHidden: Boolean = false,
    modifier: StyleModifier = StyleModifier.Empty,
    content: TableScope.() -> R,
): R {
    requireNonBlankIfConstant(caption) { "table '$id' caption must not be blank" }
    val attrs = linkedMapOf<String, String>()
    val styles = linkedMapOf(
        "inline-size" to "100%",
        "border-collapse" to "collapse",
        "min-inline-size" to "0",
    )
    modifier.applyTo(attrs, styles)

    val dynamicSurface = surfaceContextSignal.takeUnless { it.isConstant }
    val captionNode = PrimitiveElementNode(
        id = NodeId("$id.caption"),
        tag = "caption",
        classes = if (captionVisuallyHidden) listOf("visually-hidden") else emptyList(),
        inlineStyles = if (captionVisuallyHidden) {
            emptyMap()
        } else {
            mapOf(
                "text-align" to "start",
                "font-weight" to "600",
                "padding-block-end" to Space.Sm.cssValue,
                "color" to TextTone.Primary.cssVar,
            )
        },
        text = caption,
        surfaceContext = surfaceContext,
        dynamicSurfaceContext = dynamicSurface,
        contrastTier = if (captionVisuallyHidden) {
            ApcaContrastTier.NonText
        } else {
            ApcaContrastTier.UiControlOrHeading
        },
    )

    val tableSections = mutableListOf<SemanticNode>()
    val result = TableScope(this, tableSections).content()

    addNode(
        PrimitiveElementNode(
            id = NodeId(id),
            tag = "table",
            staticAttrs = attrs,
            inlineStyles = styles,
            surfaceContext = surfaceContext,
            dynamicSurfaceContext = dynamicSurface,
            accessibleLabel = caption.currentUntracked(),
            modifier = modifier,
            children = listOf(captionNode) + tableSections,
            contrastTier = ApcaContrastTier.NonText,
        ),
    )
    return result
}

// -----------------------------------------------------------------------------
// Part 1.3 — Screen-Reader Utilities & Reactive Conditional
// -----------------------------------------------------------------------------

/**
 * Screen-reader-only `<span class="visually-hidden">` element carrying reactive [text] that is
 * announced by assistive technology without taking visual space.
 *
 * @param id Stable node identifier.
 * @param text Reactive text signal announced to assistive technologies.
 */
fun TopologyScope.visuallyHidden(
    id: String,
    text: Signal<String>,
) {
    addNode(
        PrimitiveElementNode(
            id = NodeId(id),
            tag = "span",
            classes = listOf("visually-hidden"),
            text = text,
            surfaceContext = surfaceContext,
            dynamicSurfaceContext = surfaceContextSignal.takeUnless { it.isConstant },
            contrastTier = ApcaContrastTier.NonText,
        ),
    )
}

/**
 * Announcement urgency for [liveRegion], determining both `aria-live` and the implicit ARIA role.
 *
 * @property ariaLive Serialized `aria-live` attribute value (`"polite"` or `"assertive"`).
 * @property defaultRole Semantic ARIA landmark role (`"status"` or `"alert"`).
 */
enum class LivePoliteness(
    internal val ariaLive: String,
    internal val defaultRole: String,
) {
    /** Announces updates at the next graceful pause (`role="status"`, `aria-live="polite"`). */
    Polite("polite", "status"),

    /** Interrupts immediately for urgent errors or alerts (`role="alert"`, `aria-live="assertive"`). */
    Assertive("assertive", "alert"),
}

/**
 * Accessible ARIA live region (`role="status"` / `role="alert"`) for dynamic asynchronous updates,
 * toast stacks, and loading announcements.
 *
 * @param R Result type returned by [content].
 * @param id Stable node identifier.
 * @param politeness Announcement urgency ([LivePoliteness.Polite] or [LivePoliteness.Assertive]).
 * @param atomic Whether assistive technologies should present the entire region as a whole (`aria-atomic`).
 * @param busy Optional reactive signal bound to `aria-busy="true"|"false"` while async work is in flight.
 * @param modifier Token-governed [StyleModifier] overrides applied to the live region container.
 * @param content Child topology builder populating the live region.
 * @return Result returned by [content].
 */
fun <R> TopologyScope.liveRegion(
    id: String,
    politeness: LivePoliteness = LivePoliteness.Polite,
    atomic: Boolean = true,
    busy: Signal<Boolean>? = null,
    modifier: StyleModifier = StyleModifier.Empty,
    content: TopologyScope.() -> R,
): R {
    val attrs = linkedMapOf(
        "aria-live" to politeness.ariaLive,
        "aria-atomic" to (if (atomic) "true" else "false"),
    )
    val dynamicAttrs = linkedMapOf<String, Signal<String?>>()
    busy?.let { busySig ->
        bindAttr("aria-busy", busySig.map { if (it) "true" else "false" }, attrs, dynamicAttrs)
    }
    val styles = linkedMapOf(
        "display" to "flex",
        "flex-direction" to "column",
        "gap" to Space.Sm.cssValue,
        "min-inline-size" to "0",
    )
    modifier.applyTo(attrs, styles)

    val (children, result) = buildChildNodesWithResult(surfaceContext, surfaceContextSignal, content)
    addNode(
        PrimitiveElementNode(
            id = NodeId(id),
            tag = "div",
            role = politeness.defaultRole,
            staticAttrs = attrs,
            dynamicAttrs = dynamicAttrs,
            inlineStyles = styles,
            surfaceContext = surfaceContext,
            dynamicSurfaceContext = surfaceContextSignal.takeUnless { it.isConstant },
            modifier = modifier,
            children = children,
            contrastTier = ApcaContrastTier.NonText,
        ),
    )
    return result
}

/**
 * First-class `:blok-primitives` reactive conditional rendering primitive backed by
 * [dev.blok.topology.ConditionalNode].
 *
 * When [keepAlive] is `false` (default), child bindings are lazily mounted while [condition] is
 * `true` and disposed when it flips to `false`; when `true`, children stay mounted and toggle the
 * HTML `hidden` attribute.
 *
 * @param R Result type returned by [content].
 * @param id Stable node identifier for the conditional host container.
 * @param condition Reactive boolean [Signal] governing visibility and lifecycle.
 * @param keepAlive Whether to keep child DOM nodes and subscriptions alive while hidden.
 * @param viewTransition Whether toggling this branch wraps DOM updates in a CSS View Transition.
 * @param flat When `true`, renders the conditional host with `display: contents` (`.blok-contents`)
 *   instead of `.blok-stack` so children participate directly in parent flex/grid layouts.
 * @param content Child topology builder rendered while [condition] is `true`.
 * @return Result returned by [content].
 */
fun <R> TopologyScope.showWhen(
    id: String,
    condition: Signal<Boolean>,
    keepAlive: Boolean = false,
    viewTransition: Boolean = false,
    flat: Boolean = false,
    content: TopologyScope.() -> R,
): R = whenTrue(
    id = id,
    condition = condition,
    keepAlive = keepAlive,
    viewTransition = viewTransition,
    flat = flat,
    block = content,
)

/**
 * Handle-First [showWhen] overload binding a boolean [ReadoutHandle], recording the handle binding
 * on [TopologyScope], and returning a compile-time [Bound] receipt.
 *
 * @param id Stable node identifier for the conditional host container.
 * @param handle Contract [ReadoutHandle] supplying the reactive boolean visibility signal.
 * @param keepAlive Whether to keep child DOM nodes and subscriptions alive while hidden.
 * @param viewTransition Whether toggling this branch wraps DOM updates in a CSS View Transition.
 * @param flat When `true`, renders the conditional host with `display: contents` (`.blok-contents`)
 *   instead of `.blok-stack` so children participate directly in parent flex/grid layouts.
 * @param content Child topology builder rendered while [handle] evaluates to `true`.
 * @return [Bound] receipt confirming [handle] was bound to the topology.
 */
fun TopologyScope.showWhen(
    id: String,
    handle: ReadoutHandle<Boolean>,
    keepAlive: Boolean = false,
    viewTransition: Boolean = false,
    flat: Boolean = false,
    content: TopologyScope.() -> Unit,
): Bound<ReadoutHandle<Boolean>> {
    whenTrue(
        id = id,
        condition = handle.value,
        keepAlive = keepAlive,
        viewTransition = viewTransition,
        flat = flat,
        block = content,
    )
    recordBoundHandle(handle.id, NodeId(id))
    return Bound(handle.id)
}

// -----------------------------------------------------------------------------
// Part 2 — Aspect Box, Art-Directed Picture, Rich Inline Text, Meter & Sticky Box
// -----------------------------------------------------------------------------

/**
 * CLS-free aspect-ratio container using CSS `aspect-ratio` and `overflow: clip` (never
 * `overflow: hidden`, preserving sticky positioning and accessible zoom).
 *
 * @param R Result type returned by [content].
 * @param id Stable node identifier.
 * @param ratio Non-blank CSS `aspect-ratio` expression (e.g., `"16 / 9"`, `"4 / 3"`, `"1 / 1"`).
 * @param modifier Token-governed [StyleModifier] overrides applied to the container.
 * @param content Child topology builder filling the aspect-ratio box.
 * @return Result returned by [content].
 * @throws IllegalArgumentException if [ratio] is blank.
 */
fun <R> TopologyScope.aspectBox(
    id: String,
    ratio: String = "16 / 9",
    modifier: StyleModifier = StyleModifier.Empty,
    content: TopologyScope.() -> R,
): R {
    require(ratio.isNotBlank()) { "aspectBox '$id' ratio must not be blank" }
    val attrs = linkedMapOf<String, String>()
    val styles = linkedMapOf(
        "aspect-ratio" to ratio.trim(),
        "overflow" to OverflowPolicy.Clip.cssValue,
        "inline-size" to "100%",
        "min-inline-size" to "0",
        "position" to "relative",
    )
    modifier.applyTo(attrs, styles)

    val (children, result) = buildChildNodesWithResult(surfaceContext, surfaceContextSignal, content)
    addNode(
        PrimitiveElementNode(
            id = NodeId(id),
            tag = "div",
            staticAttrs = attrs,
            inlineStyles = styles,
            surfaceContext = surfaceContext,
            dynamicSurfaceContext = surfaceContextSignal.takeUnless { it.isConstant },
            modifier = modifier,
            children = children,
            contrastTier = ApcaContrastTier.NonText,
        ),
    )
    return result
}

/**
 * Single `<source>` candidate descriptor for art-directed or format-negotiated [picture] elements.
 *
 * @property srcset Non-blank HTML `srcset` descriptor list (e.g., `"/hero-dark.avif 1x, /hero-dark@2x.avif 2x"`).
 * @property media Optional CSS media query selecting this source (e.g., `"(prefers-color-scheme: dark)"` or `"(min-width: 48rem)"`).
 * @property type Optional MIME type hint (e.g., `"image/avif"` or `"image/webp"`).
 * @throws IllegalArgumentException if [srcset] is blank.
 */
data class PictureSource(
    val srcset: String,
    val media: String? = null,
    val type: String? = null,
) {
    init {
        require(srcset.isNotBlank()) { "PictureSource.srcset must not be blank" }
    }
}

/**
 * Responsive, art-directed `<picture>` primitive emitting `<source>` candidates followed by a
 * fallback `<img>` with mandatory [AltText] enforcement and optional intrinsic pixel dimensions
 * (`width` / `height`) to eliminate Cumulative Layout Shift.
 *
 * @param id Stable node identifier (`<source>`s use `"$id.source.<index>"`, fallback `<img>` uses `"$id.img"`).
 * @param sources Ordered list of [PictureSource] `<source>` elements evaluated by the browser.
 * @param fallbackSrc Reactive non-blank fallback image URL signal bound to the inner `<img>`.
 * @param alt Mandatory accessibility contract ([AltText.Description] or [AltText.Decorative]).
 * @param widthPx Optional positive intrinsic width in CSS pixels for CLS prevention.
 * @param heightPx Optional positive intrinsic height in CSS pixels for CLS prevention.
 * @param fit CSS `object-fit` scaling behavior for the fallback `<img>`.
 * @param lazy Whether to set `loading="lazy"` on the fallback `<img>`.
 * @param modifier Token-governed [StyleModifier] overrides applied to the `<picture>` element.
 * @throws IllegalArgumentException if [fallbackSrc] is constant and blank, [alt] is [AltText.Description]
 *   with blank text, or if [widthPx] or [heightPx] is non-positive.
 */
fun TopologyScope.picture(
    id: String,
    sources: List<PictureSource>,
    fallbackSrc: Signal<String>,
    alt: AltText,
    widthPx: Int? = null,
    heightPx: Int? = null,
    fit: MediaFit = MediaFit.Cover,
    lazy: Boolean = true,
    modifier: StyleModifier = StyleModifier.Empty,
) {
    requireNonBlankIfConstant(fallbackSrc) { "picture '$id' fallbackSrc must not be blank" }
    widthPx?.let { require(it > 0) { "picture '$id' widthPx must be > 0, got $it" } }
    heightPx?.let { require(it > 0) { "picture '$id' heightPx must be > 0, got $it" } }

    val pictureAttrs = linkedMapOf<String, String>()
    val pictureStyles = linkedMapOf(
        "display" to "block",
        "max-inline-size" to "100%",
        "min-inline-size" to "0",
    )
    modifier.applyTo(pictureAttrs, pictureStyles)

    val dynamicSurface = surfaceContextSignal.takeUnless { it.isConstant }
    val sourceNodes = sources.mapIndexed { index, source ->
        val srcAttrs = linkedMapOf("srcset" to source.srcset.trim())
        source.media?.trim()?.takeIf { it.isNotBlank() }?.let { srcAttrs["media"] = it }
        source.type?.trim()?.takeIf { it.isNotBlank() }?.let { srcAttrs["type"] = it }
        PrimitiveElementNode(
            id = NodeId("$id.source.$index"),
            tag = "source",
            staticAttrs = srcAttrs,
            surfaceContext = surfaceContext,
            dynamicSurfaceContext = dynamicSurface,
            contrastTier = ApcaContrastTier.NonText,
        )
    }

    val imgAttrs = linkedMapOf<String, String>()
    val imgDynamicAttrs = linkedMapOf<String, Signal<String?>>()
    val (imgRole, imgAccLabel) = applyAltTextAttrs(id, "picture", alt, imgAttrs)
    if (widthPx != null) imgAttrs["width"] = widthPx.toString()
    if (heightPx != null) imgAttrs["height"] = heightPx.toString()
    if (lazy) imgAttrs["loading"] = "lazy"
    bindAttr("src", fallbackSrc.map { it }, imgAttrs, imgDynamicAttrs)

    val imgNode = PrimitiveElementNode(
        id = NodeId("$id.img"),
        tag = "img",
        role = imgRole,
        staticAttrs = imgAttrs,
        dynamicAttrs = imgDynamicAttrs,
        inlineStyles = mapOf(
            "display" to "block",
            "inline-size" to "100%",
            "max-inline-size" to "100%",
            "block-size" to "auto",
            "object-fit" to fit.cssValue,
        ),
        surfaceContext = surfaceContext,
        dynamicSurfaceContext = dynamicSurface,
        accessibleLabel = imgAccLabel,
        contrastTier = ApcaContrastTier.NonText,
    )

    addNode(
        PrimitiveElementNode(
            id = NodeId(id),
            tag = "picture",
            staticAttrs = pictureAttrs,
            inlineStyles = pictureStyles,
            surfaceContext = surfaceContext,
            dynamicSurfaceContext = dynamicSurface,
            modifier = modifier,
            children = sourceNodes + imgNode,
            contrastTier = ApcaContrastTier.NonText,
        ),
    )
}

/**
 * Type-safe inline rich-text builder for [inlineText], assembling mixed runs of plain text,
 * `<strong>`, `<em>`, `<code>`, `<kbd>`, `<mark>`, and non-mutating external `<a href>` links
 * without dropping to `:blok-kotlinx-html`.
 */
@BlokTopologyDsl
class RichTextBuilder internal constructor(
    private val parentId: String,
    private val parentScope: TopologyScope,
    private val baseTextSurface: SurfaceContext,
    private val baseTextDynamicSurface: Signal<SurfaceContext>?,
    private val baseTextTier: ApcaContrastTier,
) {
    private val runs: MutableList<SemanticNode> = mutableListOf()
    private var nextIndex: Int = 0

    internal fun build(): List<SemanticNode> = runs.toList()

    private fun nextRunId(kind: String): NodeId = NodeId("$parentId.$kind.${nextIndex++}")

    /**
     * Appends a reactive plain text run wrapped in an inline `<span>`.
     *
     * @param content Reactive string signal.
     */
    fun text(content: Signal<String>) {
        runs.add(
            PrimitiveElementNode(
                id = nextRunId("span"),
                tag = "span",
                text = content,
                surfaceContext = baseTextSurface,
                dynamicSurfaceContext = baseTextDynamicSurface,
                contrastTier = baseTextTier,
            ),
        )
    }

    /**
     * Appends a reactive `<strong>` importance run.
     *
     * @param content Reactive string signal.
     */
    fun strong(content: Signal<String>) {
        runs.add(
            PrimitiveElementNode(
                id = nextRunId("strong"),
                tag = "strong",
                inlineStyles = mapOf("font-weight" to "700"),
                text = content,
                surfaceContext = baseTextSurface,
                dynamicSurfaceContext = baseTextDynamicSurface,
                contrastTier = baseTextTier,
            ),
        )
    }

    /**
     * Appends a reactive `<em>` stress-emphasis run.
     *
     * @param content Reactive string signal.
     */
    fun em(content: Signal<String>) {
        runs.add(
            PrimitiveElementNode(
                id = nextRunId("em"),
                tag = "em",
                inlineStyles = mapOf("font-style" to "italic"),
                text = content,
                surfaceContext = baseTextSurface,
                dynamicSurfaceContext = baseTextDynamicSurface,
                contrastTier = baseTextTier,
            ),
        )
    }

    /**
     * Appends a reactive inline `<code>` run styled with monospace typography and `Surface2` chip backing.
     *
     * @param content Reactive inline code string signal.
     */
    fun code(content: Signal<String>) {
        val codeSurface = parentScope.theme.contextFor(
            SurfaceTone.Surface2,
            parentScope.surfaceContext.layer,
            parentScope.themeMode.currentUntracked(),
        )
        runs.add(
            PrimitiveElementNode(
                id = nextRunId("code"),
                tag = "code",
                classes = listOf("blok-text-mono"),
                inlineStyles = mapOf(
                    "font-family" to "var(--blok-font-mono)",
                    "font-size" to "0.9em",
                    "padding-inline" to Space.Xs.cssValue,
                    "padding-block" to "0.05rem",
                    "border-radius" to Radii.Xs.cssValue,
                    "background" to "var(--blok-surface-2)",
                    "color" to "var(--blok-ink-primary)",
                ),
                text = content,
                surfaceContext = codeSurface,
                contrastTier = ApcaContrastTier.BodyText,
            ),
        )
    }

    /**
     * Appends a reactive `<kbd>` keyboard-shortcut cap run (e.g., `"Cmd+K"`).
     *
     * @param content Reactive keyboard shortcut label signal.
     */
    fun kbd(content: Signal<String>) {
        val kbdSurface = parentScope.theme.contextFor(
            SurfaceTone.Surface2,
            parentScope.surfaceContext.layer,
            parentScope.themeMode.currentUntracked(),
        )
        runs.add(
            PrimitiveElementNode(
                id = nextRunId("kbd"),
                tag = "kbd",
                classes = listOf("blok-text-mono"),
                inlineStyles = mapOf(
                    "font-family" to "var(--blok-font-mono)",
                    "font-size" to "0.85em",
                    "font-weight" to "600",
                    "padding-inline" to Space.Xs.cssValue,
                    "padding-block" to "0.1rem",
                    "border-radius" to Radii.Xs.cssValue,
                    "border" to "var(--blok-border-width, 1px) solid var(--blok-border-strong)",
                    "background" to "var(--blok-surface-2)",
                    "color" to "var(--blok-ink-primary)",
                ),
                text = content,
                surfaceContext = kbdSurface,
                contrastTier = ApcaContrastTier.UiControlOrHeading,
            ),
        )
    }

    /**
     * Appends a reactive `<mark>` highlight run backed by [SurfaceTone.Warning] tokens.
     *
     * @param content Reactive highlighted text signal.
     */
    fun mark(content: Signal<String>) {
        val markSurface = parentScope.theme.contextFor(
            SurfaceTone.Warning,
            parentScope.surfaceContext.layer,
            parentScope.themeMode.currentUntracked(),
        )
        runs.add(
            PrimitiveElementNode(
                id = nextRunId("mark"),
                tag = "mark",
                inlineStyles = mapOf(
                    "background" to "var(--blok-tone-warning-surface)",
                    "color" to "var(--blok-tone-warning-ink)",
                    "padding-inline" to Space.Xs.cssValue,
                    "border-radius" to Radii.Xs.cssValue,
                ),
                text = content,
                surfaceContext = markSurface,
                contrastTier = ApcaContrastTier.UiControlOrHeading,
            ),
        )
    }

    /**
     * Appends a safe, non-mutating external `<a href="...">` inline hyperlink.
     *
     * Accepts only safe external schemes (`https://`, `http://`, or `mailto:`) to prevent script
     * injection, marks `data-blok-external="true"` so [dev.blok.spec.SemanticAuditor] recognizes it
     * as non-mutating navigation, and sets `target="_blank"` + `rel="noopener noreferrer"` when
     * [openInNewTab] is `true`.
     *
     * @param label Reactive non-blank visible and accessible link label.
     * @param href Safe external URL (`https://`, `http://`, or `mailto:`).
     * @param openInNewTab Whether to open in a new browsing context with `rel="noopener noreferrer"` (defaults to `true`).
     * @throws IllegalArgumentException if [label] is constant and blank or [href] does not start with a safe scheme.
     */
    fun externalLink(
        label: Signal<String>,
        href: String,
        openInNewTab: Boolean = true,
    ) {
        requireNonBlankIfConstant(label) { "inlineText externalLink label must not be blank" }
        val trimmedHref = href.trim()
        val lowerHref = trimmedHref.lowercase()
        require(
            lowerHref.startsWith("https://") ||
                lowerHref.startsWith("http://") ||
                lowerHref.startsWith("mailto:"),
        ) {
            "inlineText externalLink href must use https://, http://, or mailto: scheme, got '$href'"
        }
        val attrs = linkedMapOf(
            "href" to trimmedHref,
            "data-blok-external" to "true",
        )
        if (openInNewTab) {
            attrs["target"] = "_blank"
            attrs["rel"] = "noopener noreferrer"
        }
        val (linkSurface, linkDynamicSurface) = parentScope.resolveTextSurfaceContext(TextTone.Accent)
        runs.add(
            PrimitiveElementNode(
                id = nextRunId("link"),
                tag = "a",
                staticAttrs = attrs,
                inlineStyles = mapOf(
                    "color" to TextTone.Accent.cssVar,
                    "text-decoration" to "underline",
                    "text-underline-offset" to "0.15em",
                ),
                text = label,
                surfaceContext = linkSurface,
                dynamicSurfaceContext = linkDynamicSurface,
                accessibleLabel = label.currentUntracked(),
                contrastTier = ApcaContrastTier.UiControlOrHeading,
            ),
        )
    }
}

/**
 * Rich inline text container (`<p>` by default, or `<span>`) composing mixed plain text,
 * `<strong>`, `<em>`, `<code>`, `<kbd>`, `<mark>`, and safe external links via [RichTextBuilder].
 *
 * @param R Result type returned by [content].
 * @param id Stable node identifier.
 * @param emphasis Typographic scale/weight preset applied to the container.
 * @param tone Default foreground [TextTone] inherited by inline runs.
 * @param tag HTML wrapper element tag (`"p"` by default; `"span"` when embedding inline).
 * @param modifier Token-governed [StyleModifier] overrides applied to the container.
 * @param content [RichTextBuilder] DSL block appending inline rich-text runs.
 * @return Result returned by [content].
 */
fun <R> TopologyScope.inlineText(
    id: String,
    emphasis: TextEmphasis = TextEmphasis.Body,
    tone: TextTone = TextTone.Primary,
    tag: String = "p",
    modifier: StyleModifier = StyleModifier.Empty,
    content: RichTextBuilder.() -> R,
): R {
    val attrs = linkedMapOf<String, String>()
    val styles = linkedMapOf(
        "color" to tone.cssVar,
        "min-inline-size" to "0",
    )
    applyTextEmphasis(emphasis, styles)
    modifier.applyTo(attrs, styles)

    val (resolvedSurface, dynamicSurface) = resolveTextSurfaceContext(tone)
    val baseTier = contrastTierForText(tone, emphasis, resolvedSurface.tone)
    val builder = RichTextBuilder(
        parentId = id,
        parentScope = this,
        baseTextSurface = resolvedSurface,
        baseTextDynamicSurface = dynamicSurface,
        baseTextTier = baseTier,
    )
    val result = builder.content()

    addNode(
        PrimitiveElementNode(
            id = NodeId(id),
            tag = tag,
            staticAttrs = attrs,
            inlineStyles = styles,
            surfaceContext = resolvedSurface,
            dynamicSurfaceContext = dynamicSurface,
            modifier = modifier,
            children = builder.build(),
            contrastTier = ApcaContrastTier.NonText,
        ),
    )
    return result
}

/**
 * Semantic scalar gauge (`<meter>`) paired with an associated `<label>` and optional formatted
 * [valueText] readout for quotas, capacity saturation, SLO health, or score meters (distinct from
 * task-completion `<progress>`).
 *
 * @param id Stable node identifier used as the `<meter>` ID and `<label for>` target.
 * @param value Reactive scalar measurement signal clamped into `[min, max]`.
 * @param min Inclusive lower bound of the gauge range (defaults to `0.0`).
 * @param max Inclusive upper bound of the gauge range (defaults to `100.0`; must be `> min`).
 * @param low Optional threshold below which the value is considered low (must lie in `[min, max]`).
 * @param high Optional threshold above which the value is considered high (must lie in `[min, max]` and `>= low`).
 * @param optimum Optional optimal target value within `[min, max]`.
 * @param label Mandatory non-blank reactive label describing what the meter measures.
 * @param valueText Optional reactive formatted text readout displayed beside the label and wired to `aria-valuetext`.
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer field container.
 * @throws IllegalArgumentException if [label] is constant and blank or bounds (`min`, `max`, `low`, `high`, `optimum`) are invalid.
 */
fun TopologyScope.meter(
    id: String,
    value: Signal<Double>,
    min: Double = 0.0,
    max: Double = 100.0,
    low: Double? = null,
    high: Double? = null,
    optimum: Double? = null,
    label: Signal<String>,
    valueText: Signal<String>? = null,
    modifier: StyleModifier = StyleModifier.Empty,
) {
    requireNonBlankIfConstant(label) { "meter '$id' must provide a non-blank label" }
    require(min.isFinite() && max.isFinite() && max > min) {
        "meter '$id' requires finite min < max, got min=$min, max=$max"
    }
    low?.let {
        require(it.isFinite() && it in min..max) { "meter '$id' low must lie within [$min, $max], got $it" }
    }
    high?.let {
        require(it.isFinite() && it in min..max) { "meter '$id' high must lie within [$min, $max], got $it" }
    }
    if (low != null && high != null) {
        require(low <= high) { "meter '$id' low ($low) must be <= high ($high)" }
    }
    optimum?.let {
        require(it.isFinite() && it in min..max) { "meter '$id' optimum must lie within [$min, $max], got $it" }
    }

    val (secondarySurface, secondaryDynamicSurface) = resolveTextSurfaceContext(TextTone.Secondary)
    val dynamicSurface = surfaceContextSignal.takeUnless { it.isConstant }

    val labelNode = buildFieldLabelNode(id, label)
    val headerChildren = buildList {
        add(labelNode)
        if (valueText != null) {
            add(
                PrimitiveElementNode(
                    id = NodeId("$id.valuetext"),
                    tag = "span",
                    classes = listOf("blok-text-mono"),
                    inlineStyles = mapOf("color" to TextTone.Secondary.cssVar),
                    text = valueText,
                    surfaceContext = secondarySurface,
                    dynamicSurfaceContext = secondaryDynamicSurface,
                    contrastTier = ApcaContrastTier.UiControlOrHeading,
                ),
            )
        }
    }
    val headerRow = PrimitiveElementNode(
        id = NodeId("$id.header"),
        tag = "div",
        inlineStyles = mapOf(
            "display" to "flex",
            "flex-direction" to "row",
            "justify-content" to "space-between",
            "align-items" to "baseline",
            "gap" to Space.Sm.cssValue,
            "min-inline-size" to "0",
        ),
        surfaceContext = surfaceContext,
        dynamicSurfaceContext = dynamicSurface,
        children = headerChildren,
        contrastTier = ApcaContrastTier.NonText,
    )

    val meterStaticAttrs = linkedMapOf(
        "id" to id,
        "min" to formatFiniteDouble(min),
        "max" to formatFiniteDouble(max),
    )
    low?.let { meterStaticAttrs["low"] = formatFiniteDouble(it) }
    high?.let { meterStaticAttrs["high"] = formatFiniteDouble(it) }
    optimum?.let { meterStaticAttrs["optimum"] = formatFiniteDouble(it) }

    val formattedValue = value.map { formatFiniteDouble(it.coerceIn(min, max)) }
    val meterDynamicAttrs = linkedMapOf<String, Signal<String?>>()
    bindAttr("value", formattedValue.map { it }, meterStaticAttrs, meterDynamicAttrs)
    if (valueText != null) {
        bindAttr("aria-valuetext", valueText.map { it }, meterStaticAttrs, meterDynamicAttrs)
    }

    val meterNode = PrimitiveElementNode(
        id = NodeId(id),
        tag = "meter",
        staticAttrs = meterStaticAttrs,
        dynamicAttrs = meterDynamicAttrs,
        inlineStyles = mapOf(
            "inline-size" to "100%",
            "block-size" to "0.75rem",
            "min-inline-size" to "0",
            "accent-color" to "var(--blok-surface-accent, var(--blok-focus-ring))",
        ),
        text = valueText ?: formattedValue,
        surfaceContext = surfaceContext,
        dynamicSurfaceContext = dynamicSurface,
        accessibleLabel = label.currentUntracked(),
        contrastTier = ApcaContrastTier.NonText,
    )

    emitFieldContainer(id, modifier, listOf(headerRow, meterNode))
}

/**
 * Declarative `position: sticky` container parameterized exclusively by a logical [insetBlockStart]
 * offset token and a semantic [SurfaceLayer] stacking tier (`z-index` is derived strictly from
 * [SurfaceLayer.zRank], preventing arbitrary magic `z-index` collisions).
 *
 * @param R Result type returned by [content].
 * @param id Stable node identifier.
 * @param insetBlockStart Logical `inset-block-start` sticky offset token (defaults to [Space.None]).
 * @param layer Semantic [SurfaceLayer] supplying the deterministic `z-index` and `data-blok-layer`
 *   (defaults to [SurfaceLayer.Sticky]).
 * @param tone Optional reactive [SurfaceTone] establishing an opaque surface backdrop behind sticky content.
 * @param modifier Token-governed [StyleModifier] overrides applied to the sticky container.
 * @param content Child topology builder executing with the resolved [SurfaceContext].
 * @return Result returned by [content].
 */
fun <R> TopologyScope.stickyBox(
    id: String,
    insetBlockStart: LengthToken = Space.None,
    layer: SurfaceLayer = SurfaceLayer.Sticky,
    tone: Signal<SurfaceTone>? = null,
    modifier: StyleModifier = StyleModifier.Empty,
    content: TopologyScope.() -> R,
): R {
    val attrs = linkedMapOf(
        "data-blok-layer" to layer.cssLayerName,
    )
    val dynamicAttrs = linkedMapOf<String, Signal<String?>>()
    val styles = linkedMapOf(
        "position" to "sticky",
        "inset-block-start" to insetBlockStart.cssValue,
        "z-index" to layer.zRank.toString(),
        "min-inline-size" to "0",
    )
    val dynamicStyles = linkedMapOf<String, Signal<String?>>()

    val resolvedSurface: SurfaceContext
    val resolvedSurfaceSignal: Signal<SurfaceContext>
    if (tone != null) {
        val resolved = applySurfaceTone(
            tone = tone,
            layer = layer,
            bordered = false,
            attrs = attrs,
            dynamicAttrs = dynamicAttrs,
            styles = styles,
            dynamicStyles = dynamicStyles,
        )
        resolvedSurface = resolved.first
        resolvedSurfaceSignal = resolved.second
    } else {
        resolvedSurface = surfaceContext.copy(layer = layer)
        resolvedSurfaceSignal = if (surfaceContextSignal.isConstant) {
            constSignal(resolvedSurface)
        } else {
            surfaceContextSignal.map { it.copy(layer = layer) }
        }
    }
    modifier.applyTo(attrs, styles)

    val (children, result) = buildChildNodesWithResult(resolvedSurface, resolvedSurfaceSignal, content)
    addNode(
        PrimitiveElementNode(
            id = NodeId(id),
            tag = "div",
            staticAttrs = attrs,
            dynamicAttrs = dynamicAttrs,
            inlineStyles = styles,
            dynamicStyles = dynamicStyles,
            surfaceContext = resolvedSurface,
            dynamicSurfaceContext = resolvedSurfaceSignal.takeUnless { it.isConstant },
            modifier = modifier,
            children = children,
            contrastTier = ApcaContrastTier.NonText,
        ),
    )
    return result
}
