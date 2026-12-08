package dev.blok.markup

import dev.blok.BlokInternal
import dev.blok.contract.ActionHandle
import dev.blok.contract.BlokContract
import dev.blok.contract.ChoiceHandle
import dev.blok.contract.HandleId
import dev.blok.contract.ListHandle
import dev.blok.contract.OverlayHandle
import dev.blok.contract.RangeFieldHandle
import dev.blok.contract.ReadoutHandle
import dev.blok.contract.TextFieldHandle
import dev.blok.style.SpaceToken
import dev.blok.style.SurfaceTone
import dev.blok.topology.TopologyScope
import kotlinx.html.FlowContent
import kotlinx.html.HTMLTag
import kotlinx.html.TagConsumer
import kotlinx.html.stream.appendHTML
import kotlinx.html.visit

/**
 * Custom `kotlinx.html` tag representing a declarative `<blok-*>` directive while allowing
 * arbitrary allowlisted [FlowContent] HTML tags and nested directives inside its body.
 *
 * @param tagName Directive tag name (for example `"blok-surface"` or `"blok-action"`).
 * @param consumer Underlying `kotlinx.html` [TagConsumer] writing serialized markup.
 * @param initialAttributes Initial attribute map emitted on the opening directive tag.
 * @param emptyTag Whether the tag should be emitted as a void/empty tag.
 */
internal class BlokMarkupTag(
    tagName: String,
    consumer: TagConsumer<*>,
    initialAttributes: Map<String, String> = emptyMap(),
    emptyTag: Boolean = false,
) : HTMLTag(
    tagName = tagName,
    consumer = consumer,
    initialAttributes = initialAttributes,
    namespace = null,
    inlineTag = false,
    emptyTag = emptyTag,
),
    FlowContent

/**
 * Scope for composing Blok declarative markup templates with `kotlinx.html` tags and type-safe
 * Blok custom directive helpers (`blokSurface`, `blokRow`, `blokAction`, `blokField`, etc.).
 *
 * This file uses `compileOnly("org.jetbrains.kotlinx:kotlinx-html:0.12.0")` so consumers using
 * only string-based [blokMarkup] never require `kotlinx.html` at runtime.
 *
 * @property consumer Underlying `kotlinx.html` [TagConsumer] capturing the rendered template text.
 */
class BlokMarkupHtmlScope internal constructor(
    @BlokInternal val consumer: TagConsumer<StringBuilder>,
) : TagConsumer<StringBuilder> by consumer

/**
 * Renders a [BlokMarkupHtmlScope] builder into a declarative Blok markup template string that can
 * be inspected, previewed, or passed directly to [blokMarkup] / [BlokMarkupCompiler].
 *
 * @param block Builder lambda emitting `<blok-*>` directives and allowlisted `kotlinx.html` tags.
 * @return Serialized declarative Blok markup template string.
 */
fun blokMarkupString(block: BlokMarkupHtmlScope.() -> Unit): String {
    val buffer = StringBuilder()
    val consumer = buffer.appendHTML(prettyPrint = false)
    val scope = BlokMarkupHtmlScope(consumer)
    scope.block()
    consumer.finalize()
    return buffer.toString()
}

/**
 * Builds a declarative Blok markup template using `kotlinx.html` tag builders and type-safe Blok
 * directive helpers, then validates and compiles it against [contract] via [BlokMarkupCompiler].
 *
 * @param id Stable node identifier for the compiled markup root wrapper.
 * @param contract [BlokContract] validating every directive binding and interpolation in the template.
 * @param block Builder lambda composing `<blok-*>` directives and allowlisted `kotlinx.html` tags.
 * @throws BlokMarkupException if the generated template contains disallowed tags/attributes or invalid bindings.
 */
fun TopologyScope.blokMarkupHtml(
    id: String,
    contract: BlokContract,
    block: BlokMarkupHtmlScope.() -> Unit,
) {
    val template = blokMarkupString(block)
    BlokMarkupCompiler.compile(this, id, contract, template)
}

/**
 * Emits a `<blok-surface>` directive at the root of a [TagConsumer].
 *
 * @param tone Semantic [SurfaceTone] serialized into the `tone` attribute.
 * @param padding Optional [SpaceToken] serialized into the `padding` attribute.
 * @param block Child [FlowContent] block rendered inside the surface.
 */
fun TagConsumer<*>.blokSurface(
    tone: SurfaceTone = SurfaceTone.Surface1,
    padding: SpaceToken? = null,
    block: FlowContent.() -> Unit,
) {
    val attrs = buildMap {
        put("tone", tone.toMarkupAttr())
        if (padding != null) put("padding", padding.toMarkupAttr())
    }
    BlokMarkupTag("blok-surface", this, attrs).visit(block)
}

/**
 * Emits a `<blok-surface>` directive inside any [FlowContent] tag.
 *
 * @param tone Semantic [SurfaceTone] serialized into the `tone` attribute.
 * @param padding Optional [SpaceToken] serialized into the `padding` attribute.
 * @param block Child [FlowContent] block rendered inside the surface.
 */
fun FlowContent.blokSurface(
    tone: SurfaceTone = SurfaceTone.Surface1,
    padding: SpaceToken? = null,
    block: FlowContent.() -> Unit,
) = consumer.blokSurface(tone, padding, block)

/**
 * Emits a `<blok-row>` layout directive at the root of a [TagConsumer].
 *
 * @param gap Optional [SpaceToken] serialized into the `gap` attribute.
 * @param block Child [FlowContent] block rendered inside the horizontal row.
 */
fun TagConsumer<*>.blokRow(
    gap: SpaceToken? = null,
    block: FlowContent.() -> Unit,
) {
    val attrs = buildMap {
        if (gap != null) put("gap", gap.toMarkupAttr())
    }
    BlokMarkupTag("blok-row", this, attrs).visit(block)
}

/**
 * Emits a `<blok-row>` layout directive inside any [FlowContent] tag.
 *
 * @param gap Optional [SpaceToken] serialized into the `gap` attribute.
 * @param block Child [FlowContent] block rendered inside the horizontal row.
 */
fun FlowContent.blokRow(
    gap: SpaceToken? = null,
    block: FlowContent.() -> Unit,
) = consumer.blokRow(gap, block)

/**
 * Emits a `<blok-column>` layout directive at the root of a [TagConsumer].
 *
 * @param gap Optional [SpaceToken] serialized into the `gap` attribute.
 * @param block Child [FlowContent] block rendered inside the vertical column.
 */
fun TagConsumer<*>.blokColumn(
    gap: SpaceToken? = null,
    block: FlowContent.() -> Unit,
) {
    val attrs = buildMap {
        if (gap != null) put("gap", gap.toMarkupAttr())
    }
    BlokMarkupTag("blok-column", this, attrs).visit(block)
}

/**
 * Emits a `<blok-column>` layout directive inside any [FlowContent] tag.
 *
 * @param gap Optional [SpaceToken] serialized into the `gap` attribute.
 * @param block Child [FlowContent] block rendered inside the vertical column.
 */
fun FlowContent.blokColumn(
    gap: SpaceToken? = null,
    block: FlowContent.() -> Unit,
) = consumer.blokColumn(gap, block)

/**
 * Emits a `<blok-grid>` layout directive at the root of a [TagConsumer].
 *
 * @param columns Column specification (`"auto"` or a positive integer string).
 * @param gap Optional [SpaceToken] serialized into the `gap` attribute.
 * @param block Child [FlowContent] block rendered inside the grid container.
 */
fun TagConsumer<*>.blokGrid(
    columns: String = "auto",
    gap: SpaceToken? = null,
    block: FlowContent.() -> Unit,
) {
    val attrs = buildMap {
        put("columns", columns)
        if (gap != null) put("gap", gap.toMarkupAttr())
    }
    BlokMarkupTag("blok-grid", this, attrs).visit(block)
}

/**
 * Emits a `<blok-grid>` layout directive with an explicit column count at the root of a [TagConsumer].
 *
 * @param columns Positive number of equal-width grid columns.
 * @param gap Optional [SpaceToken] serialized into the `gap` attribute.
 * @param block Child [FlowContent] block rendered inside the grid container.
 */
fun TagConsumer<*>.blokGrid(
    columns: Int,
    gap: SpaceToken? = null,
    block: FlowContent.() -> Unit,
) = blokGrid(columns.toString(), gap, block)

/**
 * Emits a `<blok-grid>` layout directive inside any [FlowContent] tag.
 *
 * @param columns Column specification (`"auto"` or a positive integer string).
 * @param gap Optional [SpaceToken] serialized into the `gap` attribute.
 * @param block Child [FlowContent] block rendered inside the grid container.
 */
fun FlowContent.blokGrid(
    columns: String = "auto",
    gap: SpaceToken? = null,
    block: FlowContent.() -> Unit,
) = consumer.blokGrid(columns, gap, block)

/**
 * Emits a `<blok-grid>` layout directive with an explicit column count inside any [FlowContent] tag.
 *
 * @param columns Positive number of equal-width grid columns.
 * @param gap Optional [SpaceToken] serialized into the `gap` attribute.
 * @param block Child [FlowContent] block rendered inside the grid container.
 */
fun FlowContent.blokGrid(
    columns: Int,
    gap: SpaceToken? = null,
    block: FlowContent.() -> Unit,
) = consumer.blokGrid(columns.toString(), gap, block)

/**
 * Emits a `<blok-text>` directive bound to a typed [ReadoutHandle].
 *
 * @param handle Contract [ReadoutHandle] whose [ReadoutHandle.id] is written to `bind`.
 * @param tone Text tone attribute (`"primary"`, `"muted"`, or `"accent"`).
 */
fun TagConsumer<*>.blokText(
    handle: ReadoutHandle<*>,
    tone: String = "primary",
) = blokText(bind = handle.id, tone = tone)

/**
 * Emits a `<blok-text>` directive bound to a typed [ReadoutHandle] inside [FlowContent].
 *
 * @param handle Contract [ReadoutHandle] whose [ReadoutHandle.id] is written to `bind`.
 * @param tone Text tone attribute (`"primary"`, `"muted"`, or `"accent"`).
 */
fun FlowContent.blokText(
    handle: ReadoutHandle<*>,
    tone: String = "primary",
) = consumer.blokText(handle, tone)

/**
 * Emits a `<blok-text>` directive bound by [HandleId] (useful inside [blokKeyed]).
 *
 * @param bind Target readout [HandleId] resolved against the active item or root contract.
 * @param tone Text tone attribute (`"primary"`, `"muted"`, or `"accent"`).
 */
fun TagConsumer<*>.blokText(
    bind: HandleId,
    tone: String = "primary",
) {
    BlokMarkupTag(
        tagName = "blok-text",
        consumer = this,
        initialAttributes = mapOf("bind" to bind.value, "tone" to tone),
        emptyTag = false,
    ).visit {}
}

/**
 * Emits a `<blok-text>` directive bound by [HandleId] inside [FlowContent].
 *
 * @param bind Target readout [HandleId] resolved against the active item or root contract.
 * @param tone Text tone attribute (`"primary"`, `"muted"`, or `"accent"`).
 */
fun FlowContent.blokText(
    bind: HandleId,
    tone: String = "primary",
) = consumer.blokText(bind, tone)

/**
 * Emits a static `<blok-text>` directive containing literal or `{{handle}}` interpolated [text].
 *
 * @param text Literal text or template text containing `{{handle.id}}` readout interpolations.
 * @param tone Text tone attribute (`"primary"`, `"muted"`, or `"accent"`).
 */
fun TagConsumer<*>.blokText(
    text: String,
    tone: String = "primary",
) {
    BlokMarkupTag(
        tagName = "blok-text",
        consumer = this,
        initialAttributes = mapOf("tone" to tone),
    ).visit {
        consumer.onTagContent(text)
    }
}

/**
 * Emits a static `<blok-text>` directive inside [FlowContent].
 *
 * @param text Literal text or template text containing `{{handle.id}}` readout interpolations.
 * @param tone Text tone attribute (`"primary"`, `"muted"`, or `"accent"`).
 */
fun FlowContent.blokText(
    text: String,
    tone: String = "primary",
) = consumer.blokText(text, tone)

/**
 * Emits a `<blok-action>` directive bound to a typed [ActionHandle].
 *
 * @param handle Contract [ActionHandle] whose [ActionHandle.id] is written to `bind`.
 * @param label Non-blank button label text rendered inside the directive.
 * @param variant Action variant (`"primary"`, `"secondary"`, or `"danger"`).
 */
fun TagConsumer<*>.blokAction(
    handle: ActionHandle<*>,
    label: String,
    variant: String = "primary",
) = blokAction(bind = handle.id, label = label, variant = variant)

/**
 * Emits a `<blok-action>` directive bound to a typed [ActionHandle] inside [FlowContent].
 *
 * @param handle Contract [ActionHandle] whose [ActionHandle.id] is written to `bind`.
 * @param label Non-blank button label text rendered inside the directive.
 * @param variant Action variant (`"primary"`, `"secondary"`, or `"danger"`).
 */
fun FlowContent.blokAction(
    handle: ActionHandle<*>,
    label: String,
    variant: String = "primary",
) = consumer.blokAction(handle, label, variant)

/**
 * Emits a `<blok-action>` directive bound by [HandleId] (useful inside [blokKeyed]).
 *
 * @param bind Target action [HandleId] resolved against the active item or root contract.
 * @param label Non-blank button label text rendered inside the directive.
 * @param variant Action variant (`"primary"`, `"secondary"`, or `"danger"`).
 */
fun TagConsumer<*>.blokAction(
    bind: HandleId,
    label: String,
    variant: String = "primary",
) {
    BlokMarkupTag(
        tagName = "blok-action",
        consumer = this,
        initialAttributes = mapOf("bind" to bind.value, "variant" to variant),
    ).visit {
        consumer.onTagContent(label)
    }
}

/**
 * Emits a `<blok-action>` directive bound by [HandleId] inside [FlowContent].
 *
 * @param bind Target action [HandleId] resolved against the active item or root contract.
 * @param label Non-blank button label text rendered inside the directive.
 * @param variant Action variant (`"primary"`, `"secondary"`, or `"danger"`).
 */
fun FlowContent.blokAction(
    bind: HandleId,
    label: String,
    variant: String = "primary",
) = consumer.blokAction(bind, label, variant)

/**
 * Emits a `<blok-field>` directive bound to a typed [TextFieldHandle].
 *
 * @param handle Contract [TextFieldHandle] whose [TextFieldHandle.id] is written to `bind`.
 * @param label Accessible field label serialized into the `label` attribute.
 * @param placeholder Optional placeholder hint serialized into the `placeholder` attribute.
 */
fun TagConsumer<*>.blokField(
    handle: TextFieldHandle<*>,
    label: String,
    placeholder: String? = null,
) = blokField(bind = handle.id, label = label, placeholder = placeholder)

/**
 * Emits a `<blok-field>` directive bound to a typed [TextFieldHandle] inside [FlowContent].
 *
 * @param handle Contract [TextFieldHandle] whose [TextFieldHandle.id] is written to `bind`.
 * @param label Accessible field label serialized into the `label` attribute.
 * @param placeholder Optional placeholder hint serialized into the `placeholder` attribute.
 */
fun FlowContent.blokField(
    handle: TextFieldHandle<*>,
    label: String,
    placeholder: String? = null,
) = consumer.blokField(handle, label, placeholder)

/**
 * Emits a `<blok-field>` directive bound to a typed [RangeFieldHandle].
 *
 * @param handle Contract [RangeFieldHandle] whose [RangeFieldHandle.id] is written to `bind`.
 * @param label Accessible slider label serialized into the `label` attribute.
 */
fun TagConsumer<*>.blokField(
    handle: RangeFieldHandle<*>,
    label: String,
) = blokField(bind = handle.id, label = label, placeholder = null)

/**
 * Emits a `<blok-field>` directive bound to a typed [RangeFieldHandle] inside [FlowContent].
 *
 * @param handle Contract [RangeFieldHandle] whose [RangeFieldHandle.id] is written to `bind`.
 * @param label Accessible slider label serialized into the `label` attribute.
 */
fun FlowContent.blokField(
    handle: RangeFieldHandle<*>,
    label: String,
) = consumer.blokField(handle, label)

/**
 * Emits a `<blok-field>` directive bound by [HandleId].
 *
 * @param bind Target text or range field [HandleId] resolved against the active contract.
 * @param label Accessible field label serialized into the `label` attribute.
 * @param placeholder Optional placeholder hint serialized into the `placeholder` attribute.
 */
fun TagConsumer<*>.blokField(
    bind: HandleId,
    label: String,
    placeholder: String? = null,
) {
    val attrs = buildMap {
        put("bind", bind.value)
        put("label", label)
        if (placeholder != null) put("placeholder", placeholder)
    }
    BlokMarkupTag(
        tagName = "blok-field",
        consumer = this,
        initialAttributes = attrs,
        emptyTag = false,
    ).visit {}
}

/**
 * Emits a `<blok-field>` directive bound by [HandleId] inside [FlowContent].
 *
 * @param bind Target text or range field [HandleId] resolved against the active contract.
 * @param label Accessible field label serialized into the `label` attribute.
 * @param placeholder Optional placeholder hint serialized into the `placeholder` attribute.
 */
fun FlowContent.blokField(
    bind: HandleId,
    label: String,
    placeholder: String? = null,
) = consumer.blokField(bind, label, placeholder)

/**
 * Emits a `<blok-choice>` directive bound to a typed [ChoiceHandle].
 *
 * @param handle Contract [ChoiceHandle] whose [ChoiceHandle.id] is written to `bind`.
 * @param label Accessible choice group label serialized into the `label` attribute.
 */
fun TagConsumer<*>.blokChoice(
    handle: ChoiceHandle<*, *>,
    label: String,
) = blokChoice(bind = handle.id, label = label)

/**
 * Emits a `<blok-choice>` directive bound to a typed [ChoiceHandle] inside [FlowContent].
 *
 * @param handle Contract [ChoiceHandle] whose [ChoiceHandle.id] is written to `bind`.
 * @param label Accessible choice group label serialized into the `label` attribute.
 */
fun FlowContent.blokChoice(
    handle: ChoiceHandle<*, *>,
    label: String,
) = consumer.blokChoice(handle, label)

/**
 * Emits a `<blok-choice>` directive bound by [HandleId].
 *
 * @param bind Target choice [HandleId] resolved against the active contract.
 * @param label Accessible choice group label serialized into the `label` attribute.
 */
fun TagConsumer<*>.blokChoice(
    bind: HandleId,
    label: String,
) {
    BlokMarkupTag(
        tagName = "blok-choice",
        consumer = this,
        initialAttributes = mapOf("bind" to bind.value, "label" to label),
        emptyTag = false,
    ).visit {}
}

/**
 * Emits a `<blok-choice>` directive bound by [HandleId] inside [FlowContent].
 *
 * @param bind Target choice [HandleId] resolved against the active contract.
 * @param label Accessible choice group label serialized into the `label` attribute.
 */
fun FlowContent.blokChoice(
    bind: HandleId,
    label: String,
) = consumer.blokChoice(bind, label)

/**
 * Emits a `<blok-if>` conditional directive bound to a boolean [ReadoutHandle].
 *
 * @param handle Boolean [ReadoutHandle] controlling whether [block] is rendered.
 * @param block Child [FlowContent] rendered when [handle] evaluates to `true`.
 */
fun TagConsumer<*>.blokIf(
    handle: ReadoutHandle<Boolean>,
    block: FlowContent.() -> Unit,
) = blokIf(bind = handle.id, block = block)

/**
 * Emits a `<blok-if>` conditional directive bound to a boolean [ReadoutHandle] inside [FlowContent].
 *
 * @param handle Boolean [ReadoutHandle] controlling whether [block] is rendered.
 * @param block Child [FlowContent] rendered when [handle] evaluates to `true`.
 */
fun FlowContent.blokIf(
    handle: ReadoutHandle<Boolean>,
    block: FlowContent.() -> Unit,
) = consumer.blokIf(handle, block)

/**
 * Emits a `<blok-if>` conditional directive bound to an [OverlayHandle].
 *
 * @param handle Contract [OverlayHandle] whose [OverlayHandle.isOpen] signal gates [block].
 * @param block Child [FlowContent] rendered while the overlay is open.
 */
fun TagConsumer<*>.blokIf(
    handle: OverlayHandle<*>,
    block: FlowContent.() -> Unit,
) = blokIf(bind = handle.id, block = block)

/**
 * Emits a `<blok-if>` conditional directive bound to an [OverlayHandle] inside [FlowContent].
 *
 * @param handle Contract [OverlayHandle] whose [OverlayHandle.isOpen] signal gates [block].
 * @param block Child [FlowContent] rendered while the overlay is open.
 */
fun FlowContent.blokIf(
    handle: OverlayHandle<*>,
    block: FlowContent.() -> Unit,
) = consumer.blokIf(handle, block)

/**
 * Emits a `<blok-if>` conditional directive bound by [HandleId].
 *
 * @param bind Target boolean readout or overlay [HandleId] resolved against the active contract.
 * @param block Child [FlowContent] rendered when the bound condition is `true`.
 */
fun TagConsumer<*>.blokIf(
    bind: HandleId,
    block: FlowContent.() -> Unit,
) {
    BlokMarkupTag(
        tagName = "blok-if",
        consumer = this,
        initialAttributes = mapOf("bind" to bind.value),
    ).visit(block)
}

/**
 * Emits a `<blok-if>` conditional directive bound by [HandleId] inside [FlowContent].
 *
 * @param bind Target boolean readout or overlay [HandleId] resolved against the active contract.
 * @param block Child [FlowContent] rendered when the bound condition is `true`.
 */
fun FlowContent.blokIf(
    bind: HandleId,
    block: FlowContent.() -> Unit,
) = consumer.blokIf(bind, block)

/**
 * Emits a `<blok-keyed>` keyed list directive bound to a typed [ListHandle].
 *
 * @param handle Contract [ListHandle] whose items drive repeated rendering of [block].
 * @param empty Fallback message displayed when [handle] contains no items.
 * @param block Item template [FlowContent] evaluated against each item's contract.
 */
fun TagConsumer<*>.blokKeyed(
    handle: ListHandle<*, *>,
    empty: String = "No matching items.",
    block: FlowContent.() -> Unit,
) {
    BlokMarkupTag(
        tagName = "blok-keyed",
        consumer = this,
        initialAttributes = mapOf("bind" to handle.id.value, "empty" to empty),
    ).visit(block)
}

/**
 * Emits a `<blok-keyed>` keyed list directive bound to a typed [ListHandle] inside [FlowContent].
 *
 * @param handle Contract [ListHandle] whose items drive repeated rendering of [block].
 * @param empty Fallback message displayed when [handle] contains no items.
 * @param block Item template [FlowContent] evaluated against each item's contract.
 */
fun FlowContent.blokKeyed(
    handle: ListHandle<*, *>,
    empty: String = "No matching items.",
    block: FlowContent.() -> Unit,
) = consumer.blokKeyed(handle, empty, block)

private fun SurfaceTone.toMarkupAttr(): String = when (this) {
    SurfaceTone.Canvas -> "canvas"
    SurfaceTone.Surface1 -> "surface"
    SurfaceTone.Surface2 -> "surface2"
    SurfaceTone.Elevated -> "elevated"
    SurfaceTone.Neutral -> "neutral"
    SurfaceTone.Accent -> "accent"
    SurfaceTone.BrandSolid -> "brand-solid"
    SurfaceTone.Info -> "info"
    SurfaceTone.Success -> "success"
    SurfaceTone.Warning -> "warning"
    SurfaceTone.Danger -> "danger"
    SurfaceTone.Cortex -> "cortex"
}

private fun SpaceToken.toMarkupAttr(): String = when (this) {
    SpaceToken.None -> "none"
    SpaceToken.Xs -> "xs"
    SpaceToken.Sm -> "sm"
    SpaceToken.Md -> "md"
    SpaceToken.Lg -> "lg"
    SpaceToken.Xl -> "xl"
    SpaceToken.Xxl -> "xxl"
}
