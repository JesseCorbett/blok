package dev.blok.primitives

import dev.blok.chronicle.ConstantSignal
import dev.blok.chronicle.NodeId
import dev.blok.chronicle.ReadScope
import dev.blok.chronicle.Signal
import dev.blok.chronicle.constSignal
import dev.blok.contract.Bound
import dev.blok.contract.ReadoutHandle
import dev.blok.style.AltText
import dev.blok.style.LengthToken
import dev.blok.style.MediaFit
import dev.blok.style.OverflowPolicy
import dev.blok.style.Radii
import dev.blok.style.RadiusToken
import dev.blok.style.StyleModifier
import dev.blok.topology.BlokTopologyDsl
import dev.blok.topology.PrimitiveElementNode
import dev.blok.topology.SvgNode
import dev.blok.topology.SvgShapeNode
import dev.blok.topology.TopologyScope

/**
 * Semantic text foreground tone resolved via theme CSS custom properties.
 */
enum class TextTone(internal val cssVar: String) {
    Primary("var(--blok-surface-fg, var(--blok-ink-primary))"),
    Secondary("var(--blok-ink-secondary)"),
    Accent("var(--blok-tone-accent-ink)"),
    Success("var(--blok-tone-success-ink)"),
    Warning("var(--blok-tone-warning-ink)"),
    Danger("var(--blok-tone-danger-ink)"),
    Cortex("var(--blok-tone-cortex-ink)"),
}

/**
 * Typographic role and scale preset for [text].
 */
enum class TextEmphasis {
    Body,
    Lead,
    Caption,
    Label,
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
 */
fun TopologyScope.heading(
    id: String,
    level: Int = 2,
    text: Signal<String>,
    tone: TextTone = TextTone.Primary,
    modifier: StyleModifier = StyleModifier.Empty,
) {
    val clamped = level.coerceIn(1, 6)
    val attrs = linkedMapOf<String, String>()
    val styles = linkedMapOf("color" to tone.cssVar)
    applyStyleModifier(modifier, attrs, styles)

    addNode(
        PrimitiveElementNode(
            id = NodeId(id),
            tag = "h$clamped",
            classes = listOf("blok-h$clamped"),
            staticAttrs = attrs,
            inlineStyles = styles,
            text = text,
            surfaceContext = surfaceContext,
            modifier = modifier,
        ),
    )
}

/**
 * Convenience [heading] overload for static [String] headings.
 */
fun TopologyScope.heading(
    id: String,
    level: Int = 2,
    text: String,
    tone: TextTone = TextTone.Primary,
    modifier: StyleModifier = StyleModifier.Empty,
) = heading(
    id = id,
    level = level,
    text = constSignal(text),
    tone = tone,
    modifier = modifier,
)

/**
 * Reactive text element supporting semantic [tone] and typographic [emphasis].
 *
 * @param id Stable node identifier.
 * @param content Reactive string signal.
 * @param tone Foreground color tone token.
 * @param emphasis Typographic scale/weight preset.
 * @param tag HTML element tag (defaults to `p`).
 * @param modifier Token-governed [StyleModifier] overrides.
 */
fun TopologyScope.text(
    id: String,
    content: Signal<String>,
    tone: TextTone = TextTone.Primary,
    emphasis: TextEmphasis = TextEmphasis.Body,
    tag: String = "p",
    modifier: StyleModifier = StyleModifier.Empty,
) {
    val attrs = linkedMapOf<String, String>()
    val styles = linkedMapOf("color" to tone.cssVar)
    applyTextEmphasis(emphasis, styles)
    applyStyleModifier(modifier, attrs, styles)

    addNode(
        PrimitiveElementNode(
            id = NodeId(id),
            tag = tag,
            classes = listOfNotNull(if (emphasis == TextEmphasis.Code) "blok-text-mono" else null),
            staticAttrs = attrs,
            inlineStyles = styles,
            text = content,
            surfaceContext = surfaceContext,
            modifier = modifier,
        ),
    )
}

/**
 * Convenience [text] overload for static [String] content.
 */
fun TopologyScope.text(
    id: String,
    content: String,
    tone: TextTone = TextTone.Primary,
    emphasis: TextEmphasis = TextEmphasis.Body,
    tag: String = "p",
    modifier: StyleModifier = StyleModifier.Empty,
) = text(
    id = id,
    content = constSignal(content),
    tone = tone,
    emphasis = emphasis,
    tag = tag,
    modifier = modifier,
)

/**
 * Handle-First [text] overload that binds a [ReadoutHandle], formats its signal using
 * [ReadoutHandle.formatter], records the binding on [TopologyScope], and returns a [Bound] receipt.
 */
fun <T> TopologyScope.text(
    id: String,
    handle: ReadoutHandle<T>,
    tone: TextTone = TextTone.Primary,
    emphasis: TextEmphasis = TextEmphasis.Body,
    tag: String = "p",
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<ReadoutHandle<T>> {
    val nodeId = NodeId(id)
    val attrs = linkedMapOf<String, String>()
    val styles = linkedMapOf("color" to tone.cssVar)
    applyTextEmphasis(emphasis, styles)
    applyStyleModifier(modifier, attrs, styles)

    addNode(
        PrimitiveElementNode(
            id = nodeId,
            tag = tag,
            classes = listOfNotNull(if (emphasis == TextEmphasis.Code) "blok-text-mono" else null),
            staticAttrs = attrs,
            inlineStyles = styles,
            text = handle.value.mapSignal(handle.formatter),
            surfaceContext = surfaceContext,
            boundHandleId = handle.id,
            modifier = modifier,
        ),
    )
    recordBoundHandle(handle.id, nodeId)
    return Bound(handle.id)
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
    applyStyleModifier(modifier, attrs, styles)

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

    addNode(
        PrimitiveElementNode(
            id = NodeId(id),
            tag = "pre",
            classes = listOf("blok-code-block"),
            staticAttrs = attrs,
            inlineStyles = styles,
            surfaceContext = surfaceContext,
            modifier = modifier,
            children = listOf(
                PrimitiveElementNode(
                    id = NodeId("$id.code"),
                    tag = "code",
                    classes = codeClasses,
                    staticAttrs = codeAttrs,
                    text = code,
                    surfaceContext = surfaceContext,
                ),
            ),
        ),
    )
}

/**
 * Convenience [codeBlock] overload for static [String] code snippets.
 */
fun TopologyScope.codeBlock(
    id: String,
    code: String,
    language: String? = null,
    modifier: StyleModifier = StyleModifier.Empty,
) = codeBlock(
    id = id,
    code = constSignal(code),
    language = language,
    modifier = modifier,
)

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
    val role: String?
    val accLabel: String?
    when (alt) {
        is AltText.Description -> {
            require(alt.text.isNotBlank()) {
                "img '$id' AltText.Description must not be blank (use AltText.Decorative for decorative images)"
            }
            attrs["alt"] = alt.text
            role = null
            accLabel = alt.text
        }
        AltText.Decorative -> {
            attrs["alt"] = ""
            attrs["aria-hidden"] = "true"
            role = "presentation"
            accLabel = null
        }
    }
    if (lazy) {
        attrs["loading"] = "lazy"
    }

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
    applyStyleModifier(modifier, attrs, styles)

    addNode(
        PrimitiveElementNode(
            id = NodeId(id),
            tag = "img",
            role = role,
            staticAttrs = attrs,
            dynamicAttrs = mapOf("src" to src),
            inlineStyles = styles,
            surfaceContext = surfaceContext,
            accessibleLabel = accLabel,
            modifier = modifier,
        ),
    )
}

/**
 * Convenience [img] overload for a static `src` URL string.
 */
fun TopologyScope.img(
    id: String,
    src: String,
    alt: AltText,
    fit: MediaFit = MediaFit.Cover,
    aspectRatio: String? = null,
    radius: RadiusToken = Radii.Sm,
    lazy: Boolean = true,
    modifier: StyleModifier = StyleModifier.Empty,
) = img(
    id = id,
    src = constSignal(src),
    alt = alt,
    fit = fit,
    aspectRatio = aspectRatio,
    radius = radius,
    lazy = lazy,
    modifier = modifier,
)

/**
 * Safe responsive `<video>` primitive with mandatory [accessibleLabel], `display: block`,
 * `max-inline-size: 100%`, and `playsinline` enabled by default.
 *
 * @param id Stable node identifier.
 * @param src Reactive video source URL signal.
 * @param poster Optional poster image URL.
 * @param accessibleLabel Mandatory non-blank `aria-label` describing the video.
 * @param controls Whether native playback controls are shown.
 * @param muted Whether audio starts muted.
 * @param loop Whether playback loops.
 * @param playsInline Whether inline mobile playback (`playsinline`) is enabled.
 * @param aspectRatio Optional CSS `aspect-ratio` expression.
 * @param radius Corner radius token.
 * @param modifier Token-governed [StyleModifier] overrides.
 */
fun TopologyScope.video(
    id: String,
    src: Signal<String>,
    poster: String? = null,
    accessibleLabel: String,
    controls: Boolean = true,
    muted: Boolean = false,
    loop: Boolean = false,
    playsInline: Boolean = true,
    aspectRatio: String? = null,
    radius: RadiusToken = Radii.Sm,
    modifier: StyleModifier = StyleModifier.Empty,
) {
    require(accessibleLabel.isNotBlank()) { "video '$id' must provide a non-blank accessibleLabel" }
    val attrs = linkedMapOf("aria-label" to accessibleLabel)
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
    applyStyleModifier(modifier, attrs, styles)

    addNode(
        PrimitiveElementNode(
            id = NodeId(id),
            tag = "video",
            staticAttrs = attrs,
            dynamicAttrs = mapOf("src" to src),
            inlineStyles = styles,
            surfaceContext = surfaceContext,
            accessibleLabel = accessibleLabel,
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
    /** Sets a static SVG attribute on this element. */
    fun attr(name: String, value: String) {
        staticAttrs[name] = value
    }

    /** Binds a reactive [Signal] to an SVG attribute (`null` removes the attribute). */
    fun attr(name: String, value: Signal<String?>) {
        dynamicAttrs[name] = value
    }
}

/**
 * Type-safe `commonMain` builder for reactive [SvgNode] vector graphics, producing structured
 * [SvgShapeNode] trees without raw HTML strings.
 */
@BlokTopologyDsl
class SvgBuilder internal constructor() {
    private val shapes: MutableList<SvgShapeNode> = mutableListOf()

    internal fun build(): List<SvgShapeNode> = shapes.toList()

    /** Emits an SVG `<path>` element. */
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

    /** Emits an SVG `<rect>` element. */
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

    /** Emits an SVG `<circle>` element. */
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

    /** Emits an SVG `<line>` element. */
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

    /** Emits an SVG `<polyline>` element. */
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

    /** Emits an SVG `<polygon>` element. */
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

    /** Emits an SVG `<text>` element with reactive [text] content. */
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

    /** Convenience [svgText] overload for static label strings. */
    fun svgText(
        x: String? = null,
        y: String? = null,
        text: String,
        fill: String? = null,
        fontSize: String? = null,
        textAnchor: String? = null,
        dominantBaseline: String? = null,
        transform: String? = null,
        dynamicAttrs: Map<String, Signal<String?>> = emptyMap(),
        block: SvgAttrScope.() -> Unit = {},
    ) = svgText(
        x = x,
        y = y,
        text = constSignal(text),
        fill = fill,
        fontSize = fontSize,
        textAnchor = textAnchor,
        dominantBaseline = dominantBaseline,
        transform = transform,
        dynamicAttrs = dynamicAttrs,
        block = block,
    )

    /** Emits an SVG `<g>` group container with nested shapes. */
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

    /** Emits an SVG `<defs>` container for reusable gradients, clip paths, or symbols. */
    fun defs(block: SvgBuilder.() -> Unit) {
        val childBuilder = SvgBuilder().apply(block)
        shapes.add(
            SvgShapeNode(
                tag = "defs",
                children = childBuilder.build(),
            ),
        )
    }

    /** Emits an SVG `<linearGradient>` inside `<defs>`. */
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

    /** Emits an SVG gradient `<stop>` element. */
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
        val dynamic = initialDynamic.toMutableMap()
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
 * optional [accessibleLabel] (automatically audited as `img` when labeled or `presentation`
 * when decorative), and reactive [SvgShapeNode] children.
 *
 * @param id Stable node identifier.
 * @param viewBox Non-blank SVG `viewBox` string (e.g. `"0 0 24 24"`).
 * @param accessibleLabel Optional accessible label; if null/blank, rendered as `presentation`.
 * @param inlineSize Optional logical inline width token.
 * @param blockSize Optional logical block height token.
 * @param modifier Token-governed [StyleModifier] overrides.
 * @param builder DSL block populating child SVG shapes and gradients.
 */
fun TopologyScope.svg(
    id: String,
    viewBox: String,
    accessibleLabel: String? = null,
    inlineSize: LengthToken? = null,
    blockSize: LengthToken? = null,
    modifier: StyleModifier = StyleModifier.Empty,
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

    addNode(
        SvgNode(
            id = NodeId(id),
            viewBox = viewBox,
            accessibleLabel = accessibleLabel?.takeIf { it.isNotBlank() },
            inlineStyles = styles,
            shapes = svgBuilder.build(),
            surfaceContext = surfaceContext,
            modifier = modifier,
        ),
    )
}

internal fun <A, B> Signal<A>.mapSignal(transform: (A) -> B): Signal<B> =
    if (this is ConstantSignal<A>) {
        constSignal(transform(currentUntracked()))
    } else {
        MappedSignal(this, transform)
    }

private class MappedSignal<A, B>(
    private val source: Signal<A>,
    private val transform: (A) -> B,
) : Signal<B> {
    override val signalId: String get() = "mapped:${source.signalId}"
    override val label: String get() = source.label
    override fun currentUntracked(): B = transform(source.currentUntracked())
    override fun readTracked(scope: ReadScope): B = with(scope) { transform(source.value) }
}

private fun applyTextEmphasis(emphasis: TextEmphasis, styles: MutableMap<String, String>) {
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
