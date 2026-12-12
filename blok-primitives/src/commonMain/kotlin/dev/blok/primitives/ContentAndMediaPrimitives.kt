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
import dev.blok.contract.Bound
import dev.blok.contract.HandleId
import dev.blok.contract.ReadoutHandle
import dev.blok.style.AltText
import dev.blok.style.ApcaContrastTier
import dev.blok.style.LengthToken
import dev.blok.style.MediaFit
import dev.blok.style.OverflowPolicy
import dev.blok.style.Radii
import dev.blok.style.RadiusToken
import dev.blok.style.StyleModifier
import dev.blok.style.SurfaceTone
import dev.blok.style.applyTo
import dev.blok.style.cssTokens
import dev.blok.topology.BlokTopologyDsl
import dev.blok.topology.PrimitiveElementNode
import dev.blok.topology.SvgNode
import dev.blok.topology.SvgShapeNode
import dev.blok.topology.TopologyScope

/**
 * Semantic text foreground tone resolved via theme CSS custom properties.
 *
 * @property cssVar CSS `var(...)` expression bound to the element's `color` style property.
 */
enum class TextTone(internal val cssVar: String) {
    /** Default high-contrast ink adapting to the ambient surface (`--blok-surface-fg`). */
    Primary("var(--blok-surface-fg, var(--blok-ink-primary))"),

    /** Muted supporting ink adapting automatically on tinted surfaces (`--blok-surface-fg-secondary`). */
    Secondary("var(--blok-surface-fg-secondary, var(--blok-ink-secondary))"),

    /** Subtle muted ink verified legible on primary surfaces (`--blok-ink-muted`). */
    Muted("var(--blok-ink-muted)"),

    /** Accent-tinted ink for interactive brand highlights. */
    Accent("var(--blok-tone-accent-ink)"),

    /** Informational ink distinct from brand accent (`--blok-tone-info-ink`). */
    Info("var(--blok-tone-info-ink)"),

    /** Positive semantic ink for healthy, verified, or completed states. */
    Success("var(--blok-tone-success-ink)"),

    /** Caution semantic ink for degraded or attention-required states. */
    Warning("var(--blok-tone-warning-ink)"),

    /** Critical semantic ink for errors, failures, or destructive states. */
    Danger("var(--blok-tone-danger-ink)"),

    /** Agent/Cortex telemetry ink for automated diagnostic readouts. */
    Cortex("var(--blok-tone-cortex-ink)"),
}

/**
 * Typographic role and scale preset for [text].
 */
enum class TextEmphasis {
    /** Standard body copy (`1rem`, line-height `1.5`). */
    Body,

    /** Emphasized introductory or KPI text (`1.125rem`, weight `500`, line-height `1.55`). */
    Lead,

    /** Compact supporting metadata or footnote copy (`0.85rem`, line-height `1.4`). */
    Caption,

    /** Semibold compact label for form controls, badges, and headers (`0.85rem`, weight `600`). */
    Label,

    /** Monospace inline code or tabular numeric readout (`var(--blok-font-mono)`, `0.875rem`). */
    Code,
}

/**
 * Reactive semantic heading element (`<h1>` through `<h6>`). [level] is clamped to `1..6`.
 *
 * @param id Stable node identifier.
 * @param level Heading rank clamped to `1..6`.
 * @param text Reactive heading text signal.
 * @param tone Foreground color tone token.
 * @param modifier Token-governed [StyleModifier] overrides.
 * @param dynamicModifier Optional reactive [Signal] of [StyleModifier] layered on top of [modifier].
 */
fun TopologyScope.heading(
    id: String,
    level: Int = 2,
    text: Signal<String>,
    tone: TextTone = TextTone.Primary,
    modifier: StyleModifier = StyleModifier.Empty,
    dynamicModifier: Signal<StyleModifier>? = null,
) {
    val clamped = level.coerceIn(1, 6)
    val attrs = linkedMapOf<String, String>()
    val styles = linkedMapOf("color" to tone.cssVar)
    applyModifierWithDynamic(modifier, dynamicModifier, attrs, styles)
    val (resolvedSurface, dynamicSurface) = resolveTextSurfaceContext(tone)
    val tier = if (clamped <= 2) ApcaContrastTier.LargeHeading else ApcaContrastTier.UiControlOrHeading

    addNode(
        PrimitiveElementNode(
            id = NodeId(id),
            tag = "h$clamped",
            classes = listOf("blok-h$clamped"),
            staticAttrs = attrs,
            inlineStyles = styles,
            text = text,
            surfaceContext = resolvedSurface,
            dynamicSurfaceContext = dynamicSurface,
            modifier = modifier,
            dynamicModifier = dynamicModifier,
            contrastTier = tier,
        ),
    )
}

/**
 * Reactive text element supporting semantic [tone] and typographic [emphasis].
 *
 * @param id Stable node identifier.
 * @param content Reactive string signal.
 * @param tone Foreground color tone token.
 * @param emphasis Typographic scale/weight preset.
 * @param tag HTML element tag (defaults to `p`).
 * @param modifier Token-governed [StyleModifier] overrides.
 * @param dynamicModifier Optional reactive [Signal] of [StyleModifier] layered on top of [modifier].
 */
fun TopologyScope.text(
    id: String,
    content: Signal<String>,
    tone: TextTone = TextTone.Primary,
    emphasis: TextEmphasis = TextEmphasis.Body,
    tag: String = "p",
    modifier: StyleModifier = StyleModifier.Empty,
    dynamicModifier: Signal<StyleModifier>? = null,
) {
    emitTextNode(
        id = id,
        content = content,
        tone = tone,
        emphasis = emphasis,
        tag = tag,
        modifier = modifier,
        dynamicModifier = dynamicModifier,
        boundHandleId = null,
    )
}

/**
 * Handle-First [text] overload that binds a [ReadoutHandle], formats its signal using
 * [ReadoutHandle.formatter], records the binding on [TopologyScope], and returns a [Bound] receipt.
 *
 * @param T Value type carried by [handle].
 * @param id Stable node identifier.
 * @param handle Contract [ReadoutHandle] bound by this text element.
 * @param tone Foreground color tone token.
 * @param emphasis Typographic scale/weight preset.
 * @param tag HTML element tag (defaults to `p`).
 * @param modifier Token-governed [StyleModifier] overrides.
 * @param dynamicModifier Optional reactive [Signal] of [StyleModifier] layered on top of [modifier].
 * @return [Bound] receipt confirming [handle] was bound to the topology.
 */
fun <T> TopologyScope.text(
    id: String,
    handle: ReadoutHandle<T>,
    tone: TextTone = TextTone.Primary,
    emphasis: TextEmphasis = TextEmphasis.Body,
    tag: String = "p",
    modifier: StyleModifier = StyleModifier.Empty,
    dynamicModifier: Signal<StyleModifier>? = null,
): Bound<ReadoutHandle<T>> {
    val nodeId = emitTextNode(
        id = id,
        content = handle.value.map(transform = handle.formatter),
        tone = tone,
        emphasis = emphasis,
        tag = tag,
        modifier = modifier,
        dynamicModifier = dynamicModifier,
        boundHandleId = handle.id,
    )
    recordBoundHandle(handle.id, nodeId)
    return Bound(handle.id)
}

private fun TopologyScope.emitTextNode(
    id: String,
    content: Signal<String>,
    tone: TextTone,
    emphasis: TextEmphasis,
    tag: String,
    modifier: StyleModifier,
    dynamicModifier: Signal<StyleModifier>?,
    boundHandleId: HandleId?,
): NodeId {
    val nodeId = NodeId(id)
    val attrs = linkedMapOf<String, String>()
    val styles = linkedMapOf("color" to tone.cssVar)
    applyTextEmphasis(emphasis, styles)
    applyModifierWithDynamic(modifier, dynamicModifier, attrs, styles)
    val (resolvedSurface, dynamicSurface) = resolveTextSurfaceContext(tone)
    val tier = contrastTierForText(tone, emphasis, resolvedSurface.tone)

    addNode(
        PrimitiveElementNode(
            id = nodeId,
            tag = tag,
            classes = listOfNotNull(if (emphasis == TextEmphasis.Code) "blok-text-mono" else null),
            staticAttrs = attrs,
            inlineStyles = styles,
            text = content,
            surfaceContext = resolvedSurface,
            dynamicSurfaceContext = dynamicSurface,
            boundHandleId = boundHandleId,
            modifier = modifier,
            dynamicModifier = dynamicModifier,
            contrastTier = tier,
        ),
    )
    return nodeId
}

/**
 * Semantic `<pre><code>...</code></pre>` block for preformatted code with horizontal scrolling
 * (`overflow-inline: auto`, `overscroll-behavior: contain`) rather than clipping.
 *
 * @param id Stable node identifier.
 * @param code Reactive code content signal.
 * @param language Optional language hint recorded on `data-language` and `language-*` class.
 * @param modifier Token-governed [StyleModifier] overrides.
 */
fun TopologyScope.codeBlock(
    id: String,
    code: Signal<String>,
    language: String? = null,
    modifier: StyleModifier = StyleModifier.Empty,
) {
    val attrs = linkedMapOf<String, String>()
    val styles = linkedMapOf(
        "overflow-inline" to OverflowPolicy.ScrollAuto.cssValue,
        "overscroll-behavior" to "contain",
        "min-inline-size" to "0",
    )
    val trimmedLang = language?.takeIf { it.isNotBlank() }
    if (trimmedLang != null) {
        attrs["data-language"] = trimmedLang
    }
    modifier.applyTo(attrs, styles)

    val codeAttrs = if (trimmedLang != null) {
        mapOf("data-language" to trimmedLang)
    } else {
        emptyMap()
    }
    val codeClasses = if (trimmedLang != null) {
        listOf("language-$trimmedLang")
    } else {
        emptyList()
    }

    val dynamicSurface = surfaceContextSignal.takeUnless { it.isConstant }
    addNode(
        PrimitiveElementNode(
            id = NodeId(id),
            tag = "pre",
            classes = listOf("blok-code-block"),
            staticAttrs = attrs,
            inlineStyles = styles,
            surfaceContext = surfaceContext,
            dynamicSurfaceContext = dynamicSurface,
            modifier = modifier,
            contrastTier = ApcaContrastTier.NonText,
            children = listOf(
                PrimitiveElementNode(
                    id = NodeId("$id.code"),
                    tag = "code",
                    classes = codeClasses,
                    staticAttrs = codeAttrs,
                    text = code,
                    surfaceContext = surfaceContext,
                    dynamicSurfaceContext = dynamicSurface,
                    contrastTier = ApcaContrastTier.BodyText,
                ),
            ),
        ),
    )
}

/**
 * Safe responsive `<img>` primitive with enforced [AltText] semantics (`alt="..."` for
 * [AltText.Description] or `alt=""` plus `aria-hidden="true"` for [AltText.Decorative]),
 * `display: block`, `max-inline-size: 100%`, and logical corner radii.
 *
 * @param id Stable node identifier.
 * @param src Reactive image URL signal.
 * @param alt Explicit accessibility text contract ([AltText.Description] or [AltText.Decorative]).
 * @param fit CSS `object-fit` scaling behavior.
 * @param aspectRatio Optional CSS `aspect-ratio` expression (e.g. `"16 / 9"`).
 * @param radius Corner radius token.
 * @param lazy Whether to set `loading="lazy"`.
 * @param modifier Token-governed [StyleModifier] overrides.
 * @throws IllegalArgumentException if [alt] is [AltText.Description] with blank text.
 */
fun TopologyScope.img(
    id: String,
    src: Signal<String>,
    alt: AltText,
    fit: MediaFit = MediaFit.Cover,
    aspectRatio: String? = null,
    radius: RadiusToken = Radii.Sm,
    lazy: Boolean = true,
    modifier: StyleModifier = StyleModifier.Empty,
) {
    val attrs = linkedMapOf<String, String>()
    val dynamicAttrs = linkedMapOf<String, Signal<String?>>()
    val (role, accLabel) = applyAltTextAttrs(id, "img", alt, attrs)
    if (lazy) {
        attrs["loading"] = "lazy"
    }
    bindAttr("src", src.map { it }, attrs, dynamicAttrs)

    val styles = linkedMapOf(
        "display" to "block",
        "max-inline-size" to "100%",
        "block-size" to "auto",
        "object-fit" to fit.cssValue,
        "border-radius" to radius.cssValue,
    )
    val trimmedRatio = aspectRatio?.takeIf { it.isNotBlank() }
    if (trimmedRatio != null) {
        styles["aspect-ratio"] = trimmedRatio
    }
    modifier.applyTo(attrs, styles)

    addNode(
        PrimitiveElementNode(
            id = NodeId(id),
            tag = "img",
            role = role,
            staticAttrs = attrs,
            dynamicAttrs = dynamicAttrs,
            inlineStyles = styles,
            surfaceContext = surfaceContext,
            dynamicSurfaceContext = surfaceContextSignal.takeUnless { it.isConstant },
            accessibleLabel = accLabel,
            modifier = modifier,
        ),
    )
}

/**
 * Safe responsive `<video>` primitive with mandatory [accessibleLabel], `display: block`,
 * `max-inline-size: 100%`, and `playsinline` enabled by default.
 *
 * @param id Stable node identifier.
 * @param src Reactive video source URL signal.
 * @param accessibleLabel Mandatory non-blank reactive `aria-label` describing the video.
 * @param poster Optional poster image URL.
 * @param controls Whether native playback controls are shown.
 * @param muted Whether audio starts muted.
 * @param loop Whether playback loops.
 * @param playsInline Whether inline mobile playback (`playsinline`) is enabled.
 * @param aspectRatio Optional CSS `aspect-ratio` expression.
 * @param radius Corner radius token.
 * @param modifier Token-governed [StyleModifier] overrides.
 * @throws IllegalArgumentException if [accessibleLabel] is constant and blank.
 */
fun TopologyScope.video(
    id: String,
    src: Signal<String>,
    poster: String? = null,
    accessibleLabel: Signal<String>,
    controls: Boolean = true,
    muted: Boolean = false,
    loop: Boolean = false,
    playsInline: Boolean = true,
    aspectRatio: String? = null,
    radius: RadiusToken = Radii.Sm,
    modifier: StyleModifier = StyleModifier.Empty,
) {
    requireNonBlankIfConstant(accessibleLabel) { "video '$id' must provide a non-blank accessibleLabel" }
    val attrs = linkedMapOf<String, String>()
    val dynamicAttrs = linkedMapOf<String, Signal<String?>>()
    bindAttr("aria-label", accessibleLabel.map { it }, attrs, dynamicAttrs)
    bindAttr("src", src.map { it }, attrs, dynamicAttrs)
    poster?.takeIf { it.isNotBlank() }?.let { attrs["poster"] = it }
    if (controls) attrs["controls"] = ""
    if (muted) attrs["muted"] = ""
    if (loop) attrs["loop"] = ""
    if (playsInline) attrs["playsinline"] = ""

    val styles = linkedMapOf(
        "display" to "block",
        "max-inline-size" to "100%",
        "block-size" to "auto",
        "border-radius" to radius.cssValue,
    )
    aspectRatio?.takeIf { it.isNotBlank() }?.let { styles["aspect-ratio"] = it }
    modifier.applyTo(attrs, styles)

    addNode(
        PrimitiveElementNode(
            id = NodeId(id),
            tag = "video",
            staticAttrs = attrs,
            dynamicAttrs = dynamicAttrs,
            inlineStyles = styles,
            surfaceContext = surfaceContext,
            dynamicSurfaceContext = surfaceContextSignal.takeUnless { it.isConstant },
            accessibleLabel = accessibleLabel.currentUntracked(),
            modifier = modifier,
        ),
    )
}

/**
 * Attribute scope available inside individual SVG element blocks in [SvgBuilder] for attaching
 * arbitrary static or reactive (`Signal<String?>`) SVG attributes.
 */
@BlokTopologyDsl
class SvgAttrScope internal constructor(
    private val staticAttrs: MutableMap<String, String>,
    private val dynamicAttrs: MutableMap<String, Signal<String?>>,
) {
    /**
     * Sets a static SVG attribute on this element.
     *
     * @param name SVG attribute name (for example `"aria-valuenow"` or `"stroke-dasharray"`).
     * @param value Static attribute value.
     */
    fun attr(name: String, value: String) {
        staticAttrs[name] = value
    }

    /**
     * Binds a reactive [Signal] to an SVG attribute (`null` removes the attribute).
     *
     * @param name SVG attribute name to keep synchronized with [value].
     * @param value Reactive attribute signal; emitting `null` removes the attribute.
     */
    fun attr(name: String, value: Signal<String?>) {
        bindAttr(name, value, staticAttrs, dynamicAttrs)
    }
}

/**
 * Type-safe `commonMain` builder for reactive [SvgNode] vector graphics, producing structured
 * [SvgShapeNode] trees without raw HTML strings.
 */
@BlokTopologyDsl
class SvgBuilder internal constructor() {
    private val shapes: MutableList<SvgShapeNode> = mutableListOf()

    /**
     * Returns an immutable snapshot of the accumulated [SvgShapeNode] children built in this scope.
     *
     * @return Immutable list of child [SvgShapeNode]s in declaration order.
     */
    internal fun build(): List<SvgShapeNode> = shapes.toList()

    /**
     * Emits an SVG `<path>` element.
     */
    fun path(
        d: String? = null,
        fill: String? = null,
        stroke: String? = null,
        strokeWidth: String? = null,
        strokeLinecap: String? = null,
        strokeLinejoin: String? = null,
        opacity: String? = null,
        transform: String? = null,
        dynamicAttrs: Map<String, Signal<String?>> = emptyMap(),
        block: SvgAttrScope.() -> Unit = {},
    ) = addShape(
        tag = "path",
        initialStatic = buildStaticSvgAttrs(
            "d" to d,
            "fill" to fill,
            "stroke" to stroke,
            "stroke-width" to strokeWidth,
            "stroke-linecap" to strokeLinecap,
            "stroke-linejoin" to strokeLinejoin,
            "opacity" to opacity,
            "transform" to transform,
        ),
        initialDynamic = dynamicAttrs,
        block = block,
    )

    /**
     * Emits an SVG `<rect>` element.
     */
    fun rect(
        x: String? = null,
        y: String? = null,
        width: String? = null,
        height: String? = null,
        rx: String? = null,
        ry: String? = null,
        fill: String? = null,
        stroke: String? = null,
        strokeWidth: String? = null,
        opacity: String? = null,
        transform: String? = null,
        dynamicAttrs: Map<String, Signal<String?>> = emptyMap(),
        block: SvgAttrScope.() -> Unit = {},
    ) = addShape(
        tag = "rect",
        initialStatic = buildStaticSvgAttrs(
            "x" to x,
            "y" to y,
            "width" to width,
            "height" to height,
            "rx" to rx,
            "ry" to ry,
            "fill" to fill,
            "stroke" to stroke,
            "stroke-width" to strokeWidth,
            "opacity" to opacity,
            "transform" to transform,
        ),
        initialDynamic = dynamicAttrs,
        block = block,
    )

    /**
     * Emits an SVG `<circle>` element.
     */
    fun circle(
        cx: String? = null,
        cy: String? = null,
        r: String? = null,
        fill: String? = null,
        stroke: String? = null,
        strokeWidth: String? = null,
        opacity: String? = null,
        transform: String? = null,
        dynamicAttrs: Map<String, Signal<String?>> = emptyMap(),
        block: SvgAttrScope.() -> Unit = {},
    ) = addShape(
        tag = "circle",
        initialStatic = buildStaticSvgAttrs(
            "cx" to cx,
            "cy" to cy,
            "r" to r,
            "fill" to fill,
            "stroke" to stroke,
            "stroke-width" to strokeWidth,
            "opacity" to opacity,
            "transform" to transform,
        ),
        initialDynamic = dynamicAttrs,
        block = block,
    )

    /**
     * Emits an SVG `<line>` element.
     */
    fun line(
        x1: String? = null,
        y1: String? = null,
        x2: String? = null,
        y2: String? = null,
        stroke: String? = null,
        strokeWidth: String? = null,
        strokeDasharray: String? = null,
        opacity: String? = null,
        transform: String? = null,
        dynamicAttrs: Map<String, Signal<String?>> = emptyMap(),
        block: SvgAttrScope.() -> Unit = {},
    ) = addShape(
        tag = "line",
        initialStatic = buildStaticSvgAttrs(
            "x1" to x1,
            "y1" to y1,
            "x2" to x2,
            "y2" to y2,
            "stroke" to stroke,
            "stroke-width" to strokeWidth,
            "stroke-dasharray" to strokeDasharray,
            "opacity" to opacity,
            "transform" to transform,
        ),
        initialDynamic = dynamicAttrs,
        block = block,
    )

    /**
     * Emits an SVG `<polyline>` element.
     */
    fun polyline(
        points: String? = null,
        fill: String? = "none",
        stroke: String? = null,
        strokeWidth: String? = null,
        opacity: String? = null,
        transform: String? = null,
        dynamicAttrs: Map<String, Signal<String?>> = emptyMap(),
        block: SvgAttrScope.() -> Unit = {},
    ) = addShape(
        tag = "polyline",
        initialStatic = buildStaticSvgAttrs(
            "points" to points,
            "fill" to fill,
            "stroke" to stroke,
            "stroke-width" to strokeWidth,
            "opacity" to opacity,
            "transform" to transform,
        ),
        initialDynamic = dynamicAttrs,
        block = block,
    )

    /**
     * Emits an SVG `<polygon>` element.
     */
    fun polygon(
        points: String? = null,
        fill: String? = null,
        stroke: String? = null,
        strokeWidth: String? = null,
        opacity: String? = null,
        transform: String? = null,
        dynamicAttrs: Map<String, Signal<String?>> = emptyMap(),
        block: SvgAttrScope.() -> Unit = {},
    ) = addShape(
        tag = "polygon",
        initialStatic = buildStaticSvgAttrs(
            "points" to points,
            "fill" to fill,
            "stroke" to stroke,
            "stroke-width" to strokeWidth,
            "opacity" to opacity,
            "transform" to transform,
        ),
        initialDynamic = dynamicAttrs,
        block = block,
    )

    /**
     * Emits an SVG `<text>` element with reactive [text] content.
     */
    fun svgText(
        x: String? = null,
        y: String? = null,
        text: Signal<String>,
        fill: String? = null,
        fontSize: String? = null,
        textAnchor: String? = null,
        dominantBaseline: String? = null,
        transform: String? = null,
        dynamicAttrs: Map<String, Signal<String?>> = emptyMap(),
        block: SvgAttrScope.() -> Unit = {},
    ) = addShape(
        tag = "text",
        initialStatic = buildStaticSvgAttrs(
            "x" to x,
            "y" to y,
            "fill" to fill,
            "font-size" to fontSize,
            "text-anchor" to textAnchor,
            "dominant-baseline" to dominantBaseline,
            "transform" to transform,
        ),
        initialDynamic = dynamicAttrs,
        text = text,
        block = block,
    )

    /**
     * Emits an SVG `<g>` group container with nested shapes.
     */
    fun group(
        id: String? = null,
        transform: String? = null,
        opacity: String? = null,
        fill: String? = null,
        stroke: String? = null,
        dynamicAttrs: Map<String, Signal<String?>> = emptyMap(),
        block: SvgBuilder.() -> Unit,
    ) {
        val childBuilder = SvgBuilder().apply(block)
        shapes.add(
            SvgShapeNode(
                tag = "g",
                staticAttrs = buildStaticSvgAttrs(
                    "id" to id,
                    "transform" to transform,
                    "opacity" to opacity,
                    "fill" to fill,
                    "stroke" to stroke,
                ),
                dynamicAttrs = dynamicAttrs.toMap(),
                children = childBuilder.build(),
            ),
        )
    }

    /**
     * Emits an SVG `<defs>` container for reusable gradients, clip paths, or symbols.
     */
    fun defs(block: SvgBuilder.() -> Unit) {
        val childBuilder = SvgBuilder().apply(block)
        shapes.add(
            SvgShapeNode(
                tag = "defs",
                children = childBuilder.build(),
            ),
        )
    }

    /**
     * Emits an SVG `<linearGradient>` inside `<defs>`.
     */
    fun linearGradient(
        id: String,
        x1: String? = null,
        y1: String? = null,
        x2: String? = null,
        y2: String? = null,
        gradientUnits: String? = null,
        dynamicAttrs: Map<String, Signal<String?>> = emptyMap(),
        block: SvgBuilder.() -> Unit,
    ) {
        require(id.isNotBlank()) { "linearGradient id must not be blank" }
        val childBuilder = SvgBuilder().apply(block)
        shapes.add(
            SvgShapeNode(
                tag = "linearGradient",
                staticAttrs = buildStaticSvgAttrs(
                    "id" to id,
                    "x1" to x1,
                    "y1" to y1,
                    "x2" to x2,
                    "y2" to y2,
                    "gradientUnits" to gradientUnits,
                ),
                dynamicAttrs = dynamicAttrs.toMap(),
                children = childBuilder.build(),
            ),
        )
    }

    /**
     * Emits an SVG gradient `<stop>` element.
     */
    fun stop(
        offset: String,
        stopColor: String,
        stopOpacity: String? = null,
        dynamicAttrs: Map<String, Signal<String?>> = emptyMap(),
        block: SvgAttrScope.() -> Unit = {},
    ) = addShape(
        tag = "stop",
        initialStatic = buildStaticSvgAttrs(
            "offset" to offset,
            "stop-color" to stopColor,
            "stop-opacity" to stopOpacity,
        ),
        initialDynamic = dynamicAttrs,
        block = block,
    )

    private fun addShape(
        tag: String,
        initialStatic: MutableMap<String, String>,
        initialDynamic: Map<String, Signal<String?>>,
        text: Signal<String>? = null,
        block: SvgAttrScope.() -> Unit,
    ) {
        val dynamic = linkedMapOf<String, Signal<String?>>()
        for ((k, sig) in initialDynamic) {
            bindAttr(k, sig, initialStatic, dynamic)
        }
        SvgAttrScope(initialStatic, dynamic).block()
        shapes.add(
            SvgShapeNode(
                tag = tag,
                staticAttrs = initialStatic,
                dynamicAttrs = dynamic,
                text = text,
            ),
        )
    }

    private fun buildStaticSvgAttrs(vararg pairs: Pair<String, String?>): MutableMap<String, String> {
        val map = linkedMapOf<String, String>()
        for ((k, v) in pairs) {
            if (v != null) {
                map[k] = v
            }
        }
        return map
    }
}

/**
 * Type-safe reactive `<svg>` node builder emitting an [SvgNode] with an explicit [viewBox],
 * optional reactive [accessibleLabel] (automatically audited as `img` when labeled or `presentation`
 * when decorative), and reactive [SvgShapeNode] children.
 *
 * @param id Stable node identifier.
 * @param viewBox Non-blank SVG `viewBox` string (e.g. `"0 0 24 24"`).
 * @param accessibleLabel Optional reactive accessible label; if null/blank, rendered as `presentation`.
 * @param inlineSize Optional logical inline width token.
 * @param blockSize Optional logical block height token.
 * @param modifier Token-governed [StyleModifier] overrides.
 * @param dynamicModifier Optional reactive [Signal] of [StyleModifier] layered on top of [modifier].
 * @param builder DSL block populating child SVG shapes and gradients.
 * @throws IllegalArgumentException if [viewBox] is blank.
 */
fun TopologyScope.svg(
    id: String,
    viewBox: String,
    accessibleLabel: Signal<String>? = null,
    inlineSize: LengthToken? = null,
    blockSize: LengthToken? = null,
    modifier: StyleModifier = StyleModifier.Empty,
    dynamicModifier: Signal<StyleModifier>? = null,
    builder: SvgBuilder.() -> Unit,
) {
    require(viewBox.isNotBlank()) { "svg '$id' viewBox must not be blank" }
    val svgBuilder = SvgBuilder().apply(builder)
    val styles = linkedMapOf(
        "display" to "block",
        "max-inline-size" to "100%",
    )
    if (inlineSize != null) {
        styles["inline-size"] = inlineSize.cssValue
    }
    if (blockSize != null) {
        styles["block-size"] = blockSize.cssValue
    }

    val normalizedLabelSig = accessibleLabel?.map { it.takeIf { s -> s.isNotBlank() } }
    addNode(
        SvgNode(
            id = NodeId(id),
            viewBox = viewBox,
            accessibleLabel = normalizedLabelSig?.currentUntracked(),
            dynamicAccessibleLabel = normalizedLabelSig?.takeUnless { it.isConstant },
            inlineStyles = styles,
            shapes = svgBuilder.build(),
            surfaceContext = surfaceContext,
            modifier = modifier,
            dynamicModifier = dynamicModifier,
        ),
    )
}

/**
 * Chromeless semantic progress bar (`role="progressbar"`, `.blok-prim-progress-track` +
 * `.blok-prim-progress-fill`) without any duplicate header label row.
 *
 * Emits `aria-valuemin="0"`, reactive `aria-valuemax`, reactive `aria-valuenow`, and mandatory
 * `aria-label` so assistive technologies and `SemanticAuditor` observe exact progress values while
 * callers compose their own surrounding layout (such as inline checklist completion headers).
 *
 * @param id Stable node identifier (`"$id.fill"` is used for the inner fill element).
 * @param value Reactive progress value signal clamped into `[0, max]`.
 * @param max Reactive positive maximum bound signal (defaults to `100.0`).
 * @param accessibleLabel Mandatory non-blank reactive `aria-label` describing what is progressing.
 * @param tone Reactive semantic [SurfaceTone] driving the fill bar color when [customTone] is `null`.
 * @param customTone Optional reactive custom tone name registered in `ThemeSpec.customTones`
 *   (overrides fill color with `--blok-ct-<name>-accent` when non-blank).
 * @param height Logical CSS block-size length for the track (`--blok-progress-height`, defaults to `"0.4375rem"`).
 * @param modifier Token-governed [StyleModifier] overrides applied to the track container.
 * @param dynamicModifier Optional reactive [Signal] of [StyleModifier] layered on top of [modifier].
 * @throws IllegalArgumentException if [accessibleLabel] is constant and blank or [height] is blank/unsafe.
 */
fun TopologyScope.progressTrack(
    id: String,
    value: Signal<Double>,
    max: Signal<Double> = 100.0.asSignal,
    accessibleLabel: Signal<String>,
    tone: Signal<SurfaceTone> = SurfaceTone.Accent.asSignal,
    customTone: Signal<String?> = constSignal(null),
    height: String = "0.4375rem",
    modifier: StyleModifier = StyleModifier.Empty,
    dynamicModifier: Signal<StyleModifier>? = null,
) {
    requireNonBlankIfConstant(accessibleLabel) { "progressTrack '$id' must provide a non-blank accessibleLabel" }
    val safeHeight = validateSafeCssLength(height, "progressTrack '$id' height")

    fun computeProgress(rawVal: Double, rawMax: Double): Triple<Double, Double, Double> {
        val safeMax = if (rawMax.isFinite() && rawMax > 0.0) rawMax else 100.0
        val safeVal = if (rawVal.isFinite()) rawVal.coerceIn(0.0, safeMax) else 0.0
        val pct = ((safeVal / safeMax) * 100.0).coerceIn(0.0, 100.0)
        return Triple(safeVal, safeMax, pct)
    }

    val progressTriple: Signal<Triple<Double, Double, Double>> = if (value.isConstant && max.isConstant) {
        constSignal(computeProgress(value.currentUntracked(), max.currentUntracked()))
    } else {
        combine(value, max) { v, m -> computeProgress(v, m) }
    }

    val normalizedCustomTone: Signal<String?> = if (customTone.isConstant) {
        constSignal(customTone.currentUntracked()?.trim()?.takeIf { it.isNotEmpty() })
    } else {
        customTone.map { it?.trim()?.takeIf { s -> s.isNotEmpty() } }
    }

    fun resolveFillBg(t: SurfaceTone, ct: String?): String = when {
        ct != null -> "var(--blok-ct-$ct-accent)"
        t == SurfaceTone.BrandSolid -> t.cssTokens().bg
        else -> t.cssTokens().accent
    }

    val fillBgSignal: Signal<String?> = if (tone.isConstant && normalizedCustomTone.isConstant) {
        constSignal(resolveFillBg(tone.currentUntracked(), normalizedCustomTone.currentUntracked()))
    } else {
        combine(tone, normalizedCustomTone) { t, ct -> resolveFillBg(t, ct) }
    }

    val trackAttrs = linkedMapOf("aria-valuemin" to "0")
    val trackDynamicAttrs = linkedMapOf<String, Signal<String?>>()
    bindAttr("aria-valuemax", progressTriple.map { formatFiniteDouble(it.second) }, trackAttrs, trackDynamicAttrs)
    bindAttr("aria-valuenow", progressTriple.map { formatFiniteDouble(it.first) }, trackAttrs, trackDynamicAttrs)
    bindAttr("aria-label", accessibleLabel.map { it }, trackAttrs, trackDynamicAttrs)

    val trackStyles = linkedMapOf("--blok-progress-height" to safeHeight)
    applyModifierWithDynamic(modifier, dynamicModifier, trackAttrs, trackStyles)

    val fillStyles = linkedMapOf<String, String>()
    val fillDynamicStyles = linkedMapOf<String, Signal<String?>>()
    bindStyle("inline-size", progressTriple.map { "${formatFiniteDouble(it.third)}%" }, fillStyles, fillDynamicStyles)
    bindStyle("--blok-progress-fill-bg", fillBgSignal, fillStyles, fillDynamicStyles)

    val dynamicSurface = surfaceContextSignal.takeUnless { it.isConstant }
    val fillNode = PrimitiveElementNode(
        id = NodeId("$id.fill"),
        tag = "div",
        classes = listOf("blok-prim-progress-fill"),
        staticAttrs = mapOf("aria-hidden" to "true"),
        inlineStyles = fillStyles,
        dynamicStyles = fillDynamicStyles,
        surfaceContext = surfaceContext,
        dynamicSurfaceContext = dynamicSurface,
        contrastTier = ApcaContrastTier.NonText,
    )

    addNode(
        PrimitiveElementNode(
            id = NodeId(id),
            tag = "div",
            role = "progressbar",
            classes = listOf("blok-prim-progress-track"),
            staticAttrs = trackAttrs,
            dynamicAttrs = trackDynamicAttrs,
            inlineStyles = trackStyles,
            surfaceContext = surfaceContext,
            dynamicSurfaceContext = dynamicSurface,
            accessibleLabel = accessibleLabel.currentUntracked(),
            modifier = modifier,
            dynamicModifier = dynamicModifier,
            children = listOf(fillNode),
            contrastTier = ApcaContrastTier.NonText,
        ),
    )
}
