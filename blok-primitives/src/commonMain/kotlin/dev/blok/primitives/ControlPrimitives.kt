@file:OptIn(BlokInternal::class)

package dev.blok.primitives

import dev.blok.BlokInternal
import dev.blok.chronicle.NodeId
import dev.blok.chronicle.ReadScope
import dev.blok.chronicle.Signal
import dev.blok.chronicle.asSignal
import dev.blok.chronicle.combine
import dev.blok.chronicle.constSignal
import dev.blok.chronicle.isConstant
import dev.blok.chronicle.map
import dev.blok.contract.ActionHandle
import dev.blok.contract.BlokContract
import dev.blok.contract.BooleanFieldHandle
import dev.blok.contract.Bound
import dev.blok.contract.ChoiceHandle
import dev.blok.contract.FileDropHandle
import dev.blok.contract.FormHandle
import dev.blok.contract.ListHandle
import dev.blok.contract.MultiChoiceHandle
import dev.blok.contract.NavigationHandle
import dev.blok.contract.NumberFieldHandle
import dev.blok.contract.OverlayHandle
import dev.blok.contract.RangeFieldHandle
import dev.blok.contract.SelectedFileMeta
import dev.blok.contract.TextFieldHandle
import dev.blok.style.ApcaContrastTier
import dev.blok.style.FlexDirection
import dev.blok.style.Radii
import dev.blok.style.Space
import dev.blok.style.StyleModifier
import dev.blok.style.SurfaceContext
import dev.blok.style.SurfaceLayer
import dev.blok.style.SurfaceTone
import dev.blok.style.ThemeMode
import dev.blok.style.applyTo
import dev.blok.style.contextFor
import dev.blok.topology.KeyedListNode
import dev.blok.topology.LayoutKind
import dev.blok.topology.PrimitiveElementNode
import dev.blok.topology.TopologyScope
import kotlin.math.roundToInt

/**
 * Visual emphasis tier for Handle-First [button] primitives.
 */
enum class ButtonVariant {
    /** High-impact solid brand call-to-action button (`--blok-brand-solid-*`). */
    Primary,

    /** Standard surface-backed action button. */
    Secondary,

    /** Destructive or high-risk action button styled with danger tokens. */
    Danger,

    /** Low-emphasis borderless button inheriting surface ink. */
    Ghost,
}

/**
 * Closed set of semantic HTML `<input>` types for [textInput], automatically supplying
 * mobile-friendly `inputmode` hints and preventing raw string typos.
 *
 * @property htmlType Exact HTML `type` attribute value rendered onto `<input>`.
 * @property inputMode Optional HTML `inputmode` hint optimizing virtual keyboards on mobile devices.
 */
enum class InputKind(
    val htmlType: String,
    val inputMode: String? = null,
) {
    /** Standard single-line text field (`type="text"`, `inputmode="text"`). */
    Text("text", "text"),

    /** Search input (`type="search"`, `inputmode="search"`). */
    Search("search", "search"),

    /** Email address input (`type="email"`, `inputmode="email"`). */
    Email("email", "email"),

    /** Masked password input (`type="password"`). */
    Password("password", null),

    /** URL input (`type="url"`, `inputmode="url"`). */
    Url("url", "url"),

    /** Telephone number input (`type="tel"`, `inputmode="tel"`). */
    Tel("tel", "tel"),

    /** Numeric string input (`type="number"`, `inputmode="decimal"`). */
    Number("number", "decimal"),

    /** Native date picker input (`type="date"`). */
    Date("date", null),

    /** Native time picker input (`type="time"`). */
    Time("time", null),
    ;

    companion object {
        /**
         * Resolves a raw HTML `type` string (case-insensitively) to its matching [InputKind],
         * defaulting to [InputKind.Text] when unrecognized.
         *
         * @param raw Raw HTML input type string (e.g., `"search"`, `"email"`).
         * @return Matching [InputKind] enum value.
         */
        fun fromHtmlType(raw: String): InputKind =
            entries.firstOrNull { it.htmlType.equals(raw.trim(), ignoreCase = true) } ?: Text
    }
}

/**
 * Presentation variant for Handle-First [link] (`<a>`) primitives.
 */
enum class LinkVariant {
    /** Underlined inline prose hyperlink. */
    Inline,

    /** Touch-target-safe navigation item with active `aria-current="page"` highlight. */
    Nav,

    /** Button-styled navigation link preserving native `<a href>` semantics and middle-click. */
    Button,
}

private data class ButtonVariantCss(
    val bg: String,
    val bgHover: String,
    val bgActive: String,
    val fg: String,
    val border: String,
)

private fun buttonVariantCss(variant: ButtonVariant): ButtonVariantCss = when (variant) {
    ButtonVariant.Primary -> ButtonVariantCss(
        bg = "var(--blok-brand-solid-surface)",
        bgHover = "var(--blok-brand-solid-surface-hover)",
        bgActive = "var(--blok-brand-solid-surface-active)",
        fg = "var(--blok-brand-solid-ink)",
        border = "var(--blok-brand-solid-surface)",
    )
    ButtonVariant.Secondary -> ButtonVariantCss(
        bg = "var(--blok-surface-bg, var(--blok-surface-1))",
        bgHover = "var(--blok-surface-1-hover)",
        bgActive = "var(--blok-surface-1-active)",
        fg = "var(--blok-surface-fg, var(--blok-ink-primary))",
        border = "var(--blok-border-strong)",
    )
    ButtonVariant.Danger -> ButtonVariantCss(
        bg = "var(--blok-tone-danger-surface)",
        bgHover = "var(--blok-tone-danger-surface-hover)",
        bgActive = "var(--blok-tone-danger-surface-active)",
        fg = "var(--blok-tone-danger-ink)",
        border = "var(--blok-tone-danger-border)",
    )
    ButtonVariant.Ghost -> ButtonVariantCss(
        bg = "transparent",
        bgHover = "var(--blok-surface-2-hover)",
        bgActive = "var(--blok-surface-2-active)",
        fg = "var(--blok-surface-fg, var(--blok-ink-primary))",
        border = "transparent",
    )
}

/**
 * Handle-First native `<button>` bound to an [ActionHandle]. Wires click dispatch to
 * [ActionHandle.intent], derives `aria-disabled` state from [ActionHandle.guard],
 * [ActionHandle.additionalEnabled], and [ActionHandle.pending], surfaces `aria-description` /
 * `data-blok-impact` and optional `.blok-guard-hint` when [ActionHandle.showGuardHint] is enabled,
 * enforces `min-block-size: var(--blok-target-min, 36px)`, records the handle binding on
 * [TopologyScope], and returns a [Bound] receipt.
 *
 * @param I Intent type produced by [handle].
 * @param id Stable node identifier.
 * @param handle Contract [ActionHandle] bound by this button.
 * @param label Reactive button label signal.
 * @param variant Reactive visual button variant signal.
 * @param modifier Token-governed [StyleModifier] overrides.
 * @param guarded When `true` (defaulting to [ActionHandle.autoGuard]), attaches [ActionHandle.guard]
 *   (or derives a fallback `SimulatedGuard` from the enclosing [TopologyScope]) so blocked state
 *   and causal explanations stay synchronized with domain invariants.
 * @param accessibleLabel Optional reactive `aria-label` overriding the visible button text for
 *   disambiguated screen-reader announcements.
 * @param anchorId Optional CSS Anchor Positioning identifier declaring `anchor-name: --blok-anchor-<anchorId>`
 *   so a [popover] referencing the same [anchorId] tethers directly to this button.
 * @return [Bound] receipt confirming [handle] was bound to the topology.
 */
fun <I : Any> TopologyScope.button(
    id: String,
    handle: ActionHandle<I>,
    label: Signal<String>,
    variant: Signal<ButtonVariant> = ButtonVariant.Secondary.asSignal,
    modifier: StyleModifier = StyleModifier.Empty,
    guarded: Boolean = handle.autoGuard,
    accessibleLabel: Signal<String>? = null,
    anchorId: String? = null,
): Bound<ActionHandle<I>> {
    val nodeId = NodeId(id)
    val initialVariant = variant.currentUntracked()
    val attrs = linkedMapOf(
        "type" to "button",
    )
    val dynamicAttrs = linkedMapOf<String, Signal<String?>>()
    bindAttr("data-variant", variant.map { it.name.lowercase() }, attrs, dynamicAttrs)
    accessibleLabel?.let { accSig ->
        bindAttr("aria-label", accSig.map { it }, attrs, dynamicAttrs)
    }
    handle.pending?.let { pendingSig ->
        bindAttr("aria-busy", pendingSig.map { if (it) "true" else null }, attrs, dynamicAttrs)
    }

    val styles = linkedMapOf(
        "min-block-size" to "var(--blok-target-min, 36px)",
        "min-inline-size" to "var(--blok-target-min, 36px)",
    )
    val dynamicStyles = linkedMapOf<String, Signal<String?>>()
    if (!anchorId.isNullOrBlank()) {
        val anchorIdent = cssAnchorIdent(anchorId)
        attrs["data-blok-anchor-name"] = anchorIdent
        styles["anchor-name"] = anchorIdent
        styles["--blok-anchor-name"] = anchorIdent
    }

    bindStyle("--blok-btn-bg", variant.map { buttonVariantCss(it).bg }, styles, dynamicStyles)
    bindStyle("--blok-btn-bg-hover", variant.map { buttonVariantCss(it).bgHover }, styles, dynamicStyles)
    bindStyle("--blok-btn-bg-active", variant.map { buttonVariantCss(it).bgActive }, styles, dynamicStyles)
    bindStyle("--blok-btn-fg", variant.map { buttonVariantCss(it).fg }, styles, dynamicStyles)
    bindStyle("--blok-btn-border", variant.map { buttonVariantCss(it).border }, styles, dynamicStyles)

    fun resolveButtonSurface(v: ButtonVariant, ambient: SurfaceContext, mode: ThemeMode): SurfaceContext =
        when (v) {
            ButtonVariant.Primary -> theme.contextFor(SurfaceTone.BrandSolid, ambient.layer, mode)
            ButtonVariant.Danger -> theme.contextFor(SurfaceTone.Danger, ambient.layer, mode)
            ButtonVariant.Secondary, ButtonVariant.Ghost -> ambient
        }

    val initialButtonSurface = resolveButtonSurface(initialVariant, surfaceContext, themeMode.currentUntracked())
    val dynamicButtonSurface: Signal<SurfaceContext>? =
        if (variant.isConstant && surfaceContextSignal.isConstant && themeMode.isConstant) {
            null
        } else {
            combine(variant, combine(surfaceContextSignal, themeMode) { s, m -> s to m }) { v, (s, m) ->
                resolveButtonSurface(v, s, m)
            }
        }

    modifier.applyTo(attrs, styles)

    val disabledSignal = combineActionDisabled(handle.additionalEnabled, handle.pending)
    val simulatedGuard = if (guarded) {
        handle.guard ?: guardFor(id) { handle.intent() }
    } else {
        null
    }

    addNode(
        PrimitiveElementNode(
            id = nodeId,
            tag = "button",
            classes = listOf("blok-prim-button", "blok-prim-button-${initialVariant.name.lowercase()}"),
            staticAttrs = attrs,
            dynamicAttrs = dynamicAttrs,
            inlineStyles = styles,
            dynamicStyles = dynamicStyles,
            text = label,
            disabled = disabledSignal,
            guard = simulatedGuard,
            showGuardHint = handle.showGuardHint && simulatedGuard != null,
            onClick = { handle.intent() },
            surfaceContext = initialButtonSurface,
            dynamicSurfaceContext = dynamicButtonSurface,
            boundHandleId = handle.id,
            interactive = true,
            modifier = modifier,
            contrastTier = ApcaContrastTier.UiControlOrHeading,
        ),
    )
    recordBoundHandle(handle.id, nodeId)
    return Bound(handle.id)
}

/**
 * Handle-First semantic `<label>` + `<input>` field bound to a [TextFieldHandle].
 *
 * Automatically surfaces [TextFieldHandle.hint], reactive [TextFieldHandle.error] (`aria-invalid="true"`
 * and `aria-describedby`), [TextFieldHandle.requiredField] (`required` / `aria-required="true"`),
 * typed [TextFieldHandle.autocomplete], and mobile `inputmode` from [kind].
 * Records the binding on [TopologyScope] and returns a [Bound] receipt.
 *
 * @param I Intent type produced by [handle].
 * @param id Stable node identifier used as the `<input>` ID and `for` association.
 * @param handle Contract [TextFieldHandle] bound by this input.
 * @param label Reactive non-blank human-readable field label.
 * @param placeholder Reactive optional placeholder hint.
 * @param kind Closed [InputKind] selecting HTML `type` and mobile `inputmode`.
 * @param modifier Token-governed [StyleModifier] overrides applied to the field container.
 * @return [Bound] receipt confirming [handle] was bound to the topology.
 * @throws IllegalArgumentException if [label] is constant and blank.
 */
fun <I : Any> TopologyScope.textInput(
    id: String,
    handle: TextFieldHandle<I>,
    label: Signal<String>,
    placeholder: Signal<String> = "".asSignal,
    kind: InputKind = InputKind.Text,
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<TextFieldHandle<I>> {
    requireNonBlankIfConstant(label) { "textInput '$id' must have a non-blank label" }
    val inputNodeId = NodeId(id)

    val hintSignal = handle.hint?.takeIf { it.isNotBlank() }?.asSignal
    val hintId = if (hintSignal != null) "$id.hint" else null
    val errorId = "$id.error"

    val inputAttrs = linkedMapOf(
        "id" to id,
        "type" to kind.htmlType,
        "autocomplete" to handle.autocomplete.attrValue,
    )
    kind.inputMode?.let { inputAttrs["inputmode"] = it }
    if (handle.requiredField) {
        inputAttrs["required"] = ""
        inputAttrs["aria-required"] = "true"
    }

    val inputDynamicAttrs = linkedMapOf<String, Signal<String?>>()
    bindAttr(
        "placeholder",
        placeholder.map { it.takeIf { p -> p.isNotEmpty() } },
        inputAttrs,
        inputDynamicAttrs,
    )
    bindAttr(
        "aria-invalid",
        handle.error.map { if (!it.isNullOrBlank()) "true" else null },
        inputAttrs,
        inputDynamicAttrs,
    )
    bindAttr(
        "aria-describedby",
        describedBySignal(hintId, hintSignal, errorId, handle.error),
        inputAttrs,
        inputDynamicAttrs,
    )

    val fieldChildren = mutableListOf(buildFieldLabelNode(id, label))
    if (hintId != null && hintSignal != null) {
        fieldChildren.add(buildFieldHintNode(hintId, hintSignal))
    }

    fieldChildren.add(
        PrimitiveElementNode(
            id = inputNodeId,
            tag = "input",
            classes = listOf("blok-prim-input"),
            staticAttrs = inputAttrs,
            dynamicAttrs = inputDynamicAttrs,
            inlineStyles = mapOf(
                "min-block-size" to "var(--blok-target-min, 36px)",
                "inline-size" to "100%",
                "min-inline-size" to "0",
            ),
            inputValue = handle.value,
            disabled = handle.enabled?.map { !it },
            onInput = { value -> handle.onInput(value) },
            surfaceContext = surfaceContext,
            dynamicSurfaceContext = surfaceContextSignal.takeUnless { it.isConstant },
            boundHandleId = handle.id,
            interactive = true,
            accessibleLabel = label.currentUntracked(),
        ),
    )
    fieldChildren.add(buildFieldErrorNode(errorId, handle.error))

    emitFieldContainer(id, modifier, fieldChildren)
    recordBoundHandle(handle.id, inputNodeId)
    return Bound(handle.id)
}

/**
 * Backward-compatible [textInput] overload accepting a raw HTML [inputType] string and delegating
 * to the typed [InputKind] overload.
 *
 * @param I Intent type produced by [handle].
 * @param id Stable node identifier used as the `<input>` ID and `for` association.
 * @param handle Contract [TextFieldHandle] bound by this input.
 * @param label Reactive non-blank human-readable field label.
 * @param placeholder Reactive optional placeholder hint.
 * @param inputType Raw HTML input type string (`"text"`, `"search"`, `"email"`, `"url"`, etc.).
 * @param modifier Token-governed [StyleModifier] overrides applied to the field container.
 * @return [Bound] receipt confirming [handle] was bound to the topology.
 */
@Deprecated(
    message = "Prefer the typed InputKind parameter over a raw inputType string.",
    replaceWith = ReplaceWith("textInput(id, handle, label, placeholder, InputKind.fromHtmlType(inputType), modifier)"),
)
fun <I : Any> TopologyScope.textInput(
    id: String,
    handle: TextFieldHandle<I>,
    label: Signal<String>,
    placeholder: Signal<String> = "".asSignal,
    inputType: String,
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<TextFieldHandle<I>> = textInput(
    id = id,
    handle = handle,
    label = label,
    placeholder = placeholder,
    kind = InputKind.fromHtmlType(inputType),
    modifier = modifier,
)

/**
 * Handle-First semantic `<form novalidate>` container bound to a [FormHandle].
 *
 * Intercepts native form `submit` events, checks [FormHandle.guard] / [FormHandle.valid] /
 * [FormHandle.submitting], announces blocked reasons to `blok-live-polite` while routing focus
 * to the first `[aria-invalid="true"]` control inside the form if blocked, and otherwise
 * dispatches [FormHandle.onSubmit].
 *
 * @param I Intent type produced by [handle].
 * @param id Stable node identifier for the `<form>` element.
 * @param handle Contract [FormHandle] controlling validation, dirty/submitting state, and `SimulatedGuard`.
 * @param modifier Token-governed [StyleModifier] overrides applied to the `<form>`.
 * @param content Child topology builder emitting the form's fields and submit controls.
 * @return [Bound] receipt confirming [handle] was bound to the topology.
 */
fun <I : Any> TopologyScope.form(
    id: String,
    handle: FormHandle<I>,
    modifier: StyleModifier = StyleModifier.Empty,
    content: TopologyScope.() -> Unit,
): Bound<FormHandle<I>> {
    val nodeId = NodeId(id)
    val attrs = linkedMapOf("novalidate" to "")
    val styles = linkedMapOf(
        "display" to "flex",
        "flex-direction" to "column",
        "gap" to Space.Md.cssValue,
        "min-inline-size" to "0",
    )
    modifier.applyTo(attrs, styles)

    val dynamicAttrs = linkedMapOf<String, Signal<String?>>()
    bindAttr("data-dirty", handle.dirty.map { if (it) "true" else "false" }, attrs, dynamicAttrs)
    bindAttr("data-valid", handle.valid.map { if (it) "true" else "false" }, attrs, dynamicAttrs)
    bindAttr("aria-busy", handle.submitting.map { if (it) "true" else null }, attrs, dynamicAttrs)

    val simulatedGuard = if (handle.autoGuard) {
        handle.guard ?: guardFor(id) { handle.onSubmit() }
    } else {
        handle.guard
    }
    val disabledSignal = combineActionDisabled(handle.valid, handle.submitting)

    addNode(
        PrimitiveElementNode(
            id = nodeId,
            tag = "form",
            classes = listOf("blok-prim-form"),
            staticAttrs = attrs,
            dynamicAttrs = dynamicAttrs,
            inlineStyles = styles,
            disabled = disabledSignal,
            guard = simulatedGuard,
            showGuardHint = handle.showGuardHint && simulatedGuard != null,
            onSubmit = { handle.onSubmit() },
            surfaceContext = surfaceContext,
            dynamicSurfaceContext = surfaceContextSignal.takeUnless { it.isConstant },
            boundHandleId = handle.id,
            interactive = false,
            accessibleLabel = handle.description.takeIf { it.isNotBlank() },
            modifier = modifier,
            children = buildChildNodes(surfaceContext, surfaceContextSignal, content),
            contrastTier = ApcaContrastTier.NonText,
        ),
    )
    recordBoundHandle(handle.id, nodeId)
    return Bound(handle.id)
}

/**
 * Handle-First accessible checkbox (`<label>` wrapping `<input type="checkbox">`) bound to a
 * [BooleanFieldHandle].
 *
 * Enforces `min-block-size: var(--blok-target-min, 36px)` on the wrapping `<label>` hit area so
 * touch and pointer users never struggle to tap a small checkbox box.
 *
 * @param I Intent type produced by [handle].
 * @param id Stable node identifier used as the `<input type="checkbox">` ID and `for` association.
 * @param handle Contract [BooleanFieldHandle] providing reactive `checked` state and `onToggle`.
 * @param label Reactive non-blank human-readable checkbox label.
 * @param hint Optional reactive helper text associated via `aria-describedby`.
 * @param error Optional reactive validation error message signal.
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer field container.
 * @return [Bound] receipt confirming [handle] was bound to the topology.
 * @throws IllegalArgumentException if [label] is constant and blank.
 */
fun <I : Any> TopologyScope.checkbox(
    id: String,
    handle: BooleanFieldHandle<I>,
    label: Signal<String>,
    hint: Signal<String>? = null,
    error: Signal<String?>? = null,
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<BooleanFieldHandle<I>> {
    requireNonBlankIfConstant(label) { "checkbox '$id' must have a non-blank label" }
    val inputNodeId = NodeId(id)

    val hasHint = hint != null && !(hint.isConstant && hint.currentUntracked().isBlank())
    val hintId = if (hasHint) "$id.hint" else null
    val errorId = if (error != null) "$id.error" else null

    val inputAttrs = linkedMapOf(
        "id" to id,
        "type" to "checkbox",
    )
    val inputDynamicAttrs = linkedMapOf<String, Signal<String?>>()
    if (error != null) {
        bindAttr("aria-invalid", error.map { if (!it.isNullOrBlank()) "true" else null }, inputAttrs, inputDynamicAttrs)
    }
    if (hintId != null || error != null) {
        bindAttr("aria-describedby", describedBySignal(hintId, hint, errorId, error), inputAttrs, inputDynamicAttrs)
    }

    val dynamicSurface = surfaceContextSignal.takeUnless { it.isConstant }
    val inputNode = PrimitiveElementNode(
        id = inputNodeId,
        tag = "input",
        staticAttrs = inputAttrs,
        dynamicAttrs = inputDynamicAttrs,
        checked = handle.checked,
        disabled = handle.enabled?.map { !it },
        onCheckedChange = { next -> handle.onToggle(next) },
        surfaceContext = surfaceContext,
        dynamicSurfaceContext = dynamicSurface,
        boundHandleId = handle.id,
        interactive = true,
        accessibleLabel = label.currentUntracked(),
        contrastTier = ApcaContrastTier.UiControlOrHeading,
    )

    val textSpan = PrimitiveElementNode(
        id = NodeId("$id.text"),
        tag = "span",
        text = label,
        surfaceContext = surfaceContext,
        dynamicSurfaceContext = dynamicSurface,
        contrastTier = ApcaContrastTier.UiControlOrHeading,
    )

    val labelWrap = PrimitiveElementNode(
        id = NodeId("$id.label"),
        tag = "label",
        classes = listOf("blok-prim-checkbox"),
        staticAttrs = mapOf("for" to id),
        inlineStyles = mapOf(
            "min-block-size" to "var(--blok-target-min, 36px)",
            "min-inline-size" to "var(--blok-target-min, 36px)",
        ),
        surfaceContext = surfaceContext,
        dynamicSurfaceContext = dynamicSurface,
        children = listOf(inputNode, textSpan),
        contrastTier = ApcaContrastTier.UiControlOrHeading,
    )

    val children = mutableListOf(labelWrap)
    if (hintId != null && hint != null) {
        children.add(buildFieldHintNode(hintId, hint))
    }
    if (error != null && errorId != null) {
        children.add(buildFieldErrorNode(errorId, error))
    }

    emitFieldContainer(id, modifier, children)
    recordBoundHandle(handle.id, inputNodeId)
    return Bound(handle.id)
}

/**
 * Handle-First WAI-ARIA switch control (`<button type="button" role="switch" aria-checked="...">`)
 * bound to a [BooleanFieldHandle] for instant-effect settings toggles.
 *
 * @param I Intent type produced by [handle].
 * @param id Stable node identifier for the switch `<button>`.
 * @param handle Contract [BooleanFieldHandle] providing reactive `checked` state and `onToggle`.
 * @param label Reactive non-blank human-readable switch label.
 * @param hint Optional reactive helper text associated via `aria-describedby`.
 * @param modifier Token-governed [StyleModifier] overrides.
 * @return [Bound] receipt confirming [handle] was bound to the topology.
 * @throws IllegalArgumentException if [label] is constant and blank.
 */
fun <I : Any> TopologyScope.switchToggle(
    id: String,
    handle: BooleanFieldHandle<I>,
    label: Signal<String>,
    hint: Signal<String>? = null,
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<BooleanFieldHandle<I>> {
    requireNonBlankIfConstant(label) { "switchToggle '$id' must have a non-blank label" }
    val btnNodeId = NodeId(id)
    val hasHint = hint != null && !(hint.isConstant && hint.currentUntracked().isBlank())
    val hintId = if (hasHint) "$id.hint" else null

    val btnAttrs = linkedMapOf("type" to "button")
    if (hintId != null) {
        btnAttrs["aria-describedby"] = hintId
    }
    val btnDynamicAttrs = linkedMapOf<String, Signal<String?>>()
    bindAttr("aria-checked", handle.checked.map { if (it) "true" else "false" }, btnAttrs, btnDynamicAttrs)

    val dynamicSurface = surfaceContextSignal.takeUnless { it.isConstant }
    val labelSpan = PrimitiveElementNode(
        id = NodeId("$id.label"),
        tag = "span",
        text = label,
        surfaceContext = surfaceContext,
        dynamicSurfaceContext = dynamicSurface,
        contrastTier = ApcaContrastTier.UiControlOrHeading,
    )
    val thumbSpan = PrimitiveElementNode(
        id = NodeId("$id.thumb"),
        tag = "span",
        classes = listOf("blok-prim-switch-thumb"),
        surfaceContext = surfaceContext,
        dynamicSurfaceContext = dynamicSurface,
        contrastTier = ApcaContrastTier.NonText,
    )
    val trackSpan = PrimitiveElementNode(
        id = NodeId("$id.track"),
        tag = "span",
        classes = listOf("blok-prim-switch-track"),
        staticAttrs = mapOf("aria-hidden" to "true"),
        surfaceContext = surfaceContext,
        dynamicSurfaceContext = dynamicSurface,
        children = listOf(thumbSpan),
        contrastTier = ApcaContrastTier.NonText,
    )

    val switchButton = PrimitiveElementNode(
        id = btnNodeId,
        tag = "button",
        role = "switch",
        classes = listOf("blok-prim-switch"),
        staticAttrs = btnAttrs,
        dynamicAttrs = btnDynamicAttrs,
        inlineStyles = mapOf(
            "min-block-size" to "var(--blok-target-min, 36px)",
            "min-inline-size" to "var(--blok-target-min, 36px)",
        ),
        disabled = handle.enabled?.map { !it },
        onClick = { handle.onToggle(!handle.checked.currentUntracked()) },
        surfaceContext = surfaceContext,
        dynamicSurfaceContext = dynamicSurface,
        boundHandleId = handle.id,
        interactive = true,
        accessibleLabel = label.currentUntracked(),
        contrastTier = ApcaContrastTier.UiControlOrHeading,
        children = listOf(labelSpan, trackSpan),
    )

    val fieldChildren = mutableListOf(switchButton)
    if (hintId != null && hint != null) {
        fieldChildren.add(buildFieldHintNode(hintId, hint))
    }

    emitFieldContainer(id, modifier, fieldChildren)
    recordBoundHandle(handle.id, btnNodeId)
    return Bound(handle.id)
}

/**
 * Handle-First multi-line `<label>` + `<textarea>` bound to a [TextFieldHandle].
 *
 * Uses CSS logical sizing (`resize: block`, `max-block-size: 24rem`) with progressive
 * `field-sizing: content` support, and surfaces [TextFieldHandle.hint], [TextFieldHandle.error],
 * [TextFieldHandle.requiredField], and [TextFieldHandle.autocomplete].
 *
 * @param I Intent type produced by [handle].
 * @param id Stable node identifier used as the `<textarea>` ID and `for` association.
 * @param handle Contract [TextFieldHandle] bound by this textarea.
 * @param label Reactive non-blank human-readable field label.
 * @param placeholder Reactive optional placeholder text.
 * @param rows Visible minimum line count (`>= 1`, defaults to `4`).
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer field container.
 * @return [Bound] receipt confirming [handle] was bound to the topology.
 * @throws IllegalArgumentException if [label] is constant and blank or [rows] is less than `1`.
 */
fun <I : Any> TopologyScope.textArea(
    id: String,
    handle: TextFieldHandle<I>,
    label: Signal<String>,
    placeholder: Signal<String> = "".asSignal,
    rows: Int = 4,
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<TextFieldHandle<I>> {
    requireNonBlankIfConstant(label) { "textArea '$id' must have a non-blank label" }
    require(rows >= 1) { "textArea '$id' rows must be >= 1, got $rows" }
    val areaNodeId = NodeId(id)

    val hintSignal = handle.hint?.takeIf { it.isNotBlank() }?.asSignal
    val hintId = if (hintSignal != null) "$id.hint" else null
    val errorId = "$id.error"

    val areaAttrs = linkedMapOf(
        "id" to id,
        "rows" to rows.toString(),
        "autocomplete" to handle.autocomplete.attrValue,
    )
    if (handle.requiredField) {
        areaAttrs["required"] = ""
        areaAttrs["aria-required"] = "true"
    }

    val areaDynamicAttrs = linkedMapOf<String, Signal<String?>>()
    bindAttr(
        "placeholder",
        placeholder.map { it.takeIf { p -> p.isNotEmpty() } },
        areaAttrs,
        areaDynamicAttrs,
    )
    bindAttr(
        "aria-invalid",
        handle.error.map { if (!it.isNullOrBlank()) "true" else null },
        areaAttrs,
        areaDynamicAttrs,
    )
    bindAttr(
        "aria-describedby",
        describedBySignal(hintId, hintSignal, errorId, handle.error),
        areaAttrs,
        areaDynamicAttrs,
    )

    val children = mutableListOf(buildFieldLabelNode(id, label))
    if (hintId != null && hintSignal != null) {
        children.add(buildFieldHintNode(hintId, hintSignal))
    }

    children.add(
        PrimitiveElementNode(
            id = areaNodeId,
            tag = "textarea",
            classes = listOf("blok-prim-textarea"),
            staticAttrs = areaAttrs,
            dynamicAttrs = areaDynamicAttrs,
            inlineStyles = mapOf(
                "inline-size" to "100%",
                "min-inline-size" to "0",
                "resize" to "block",
                "max-block-size" to "24rem",
            ),
            inputValue = handle.value,
            disabled = handle.enabled?.map { !it },
            onInput = { value -> handle.onInput(value) },
            surfaceContext = surfaceContext,
            dynamicSurfaceContext = surfaceContextSignal.takeUnless { it.isConstant },
            boundHandleId = handle.id,
            interactive = true,
            accessibleLabel = label.currentUntracked(),
        ),
    )
    children.add(buildFieldErrorNode(errorId, handle.error))

    emitFieldContainer(id, modifier, children)
    recordBoundHandle(handle.id, areaNodeId)
    return Bound(handle.id)
}

/**
 * Handle-First native `<label>` + `<select>` dropdown bound to a [ChoiceHandle].
 *
 * Ideal for larger option sets (6+ items such as countries, models, or timezones) while sharing
 * the exact same [ChoiceHandle] contract as [choiceGroup] across projections.
 *
 * @param T Domain value type of the selectable options.
 * @param I Intent type produced by [handle].
 * @param id Stable node identifier used as the `<select>` ID and `for` association.
 * @param handle Contract [ChoiceHandle] supplying options, active selection, and `onSelect`.
 * @param label Reactive non-blank human-readable field label.
 * @param hint Optional reactive helper text associated via `aria-describedby`.
 * @param error Optional reactive validation error message signal.
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer field container.
 * @return [Bound] receipt confirming [handle] was bound to the topology.
 * @throws IllegalArgumentException if [label] is constant and blank.
 */
fun <T, I : Any> TopologyScope.selectField(
    id: String,
    handle: ChoiceHandle<T, I>,
    label: Signal<String>,
    hint: Signal<String>? = null,
    error: Signal<String?>? = null,
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<ChoiceHandle<T, I>> {
    requireNonBlankIfConstant(label) { "selectField '$id' must have a non-blank label" }
    val selectNodeId = NodeId(id)

    val hasHint = hint != null && !(hint.isConstant && hint.currentUntracked().isBlank())
    val hintId = if (hasHint) "$id.hint" else null
    val errorId = if (error != null) "$id.error" else null

    val selectAttrs = linkedMapOf("id" to id)
    val selectDynamicAttrs = linkedMapOf<String, Signal<String?>>()
    if (error != null) {
        bindAttr("aria-invalid", error.map { if (!it.isNullOrBlank()) "true" else null }, selectAttrs, selectDynamicAttrs)
    }
    if (hintId != null || error != null) {
        bindAttr("aria-describedby", describedBySignal(hintId, hint, errorId, error), selectAttrs, selectDynamicAttrs)
    }

    val selectedKeySignal = handle.selected.map { current ->
        handle.options.firstOrNull { it.value == current }?.key ?: current.toString()
    }

    val dynamicSurface = surfaceContextSignal.takeUnless { it.isConstant }
    val optionNodes = handle.options.map { option ->
        PrimitiveElementNode(
            id = NodeId("$id.option.${option.key}"),
            tag = "option",
            staticAttrs = mapOf("value" to option.key),
            dynamicAttrs = mapOf(
                "selected" to handle.selected.map { current ->
                    if (current == option.value) "" else null
                },
            ),
            text = constSignal(option.label),
            surfaceContext = surfaceContext,
            dynamicSurfaceContext = dynamicSurface,
            contrastTier = ApcaContrastTier.UiControlOrHeading,
        )
    }

    val children = mutableListOf(buildFieldLabelNode(id, label))
    if (hintId != null && hint != null) {
        children.add(buildFieldHintNode(hintId, hint))
    }

    children.add(
        PrimitiveElementNode(
            id = selectNodeId,
            tag = "select",
            classes = listOf("blok-prim-select"),
            staticAttrs = selectAttrs,
            dynamicAttrs = selectDynamicAttrs,
            inlineStyles = mapOf(
                "min-block-size" to "var(--blok-target-min, 36px)",
                "inline-size" to "100%",
                "min-inline-size" to "0",
            ),
            inputValue = selectedKeySignal,
            disabled = handle.enabled?.map { !it },
            onChange = { rawKey ->
                val matched = handle.options.firstOrNull { it.key == rawKey }
                if (matched != null) handle.onSelect(matched.value) else Unit
            },
            surfaceContext = surfaceContext,
            dynamicSurfaceContext = dynamicSurface,
            boundHandleId = handle.id,
            interactive = true,
            accessibleLabel = label.currentUntracked(),
            children = optionNodes,
        ),
    )
    if (error != null && errorId != null) {
        children.add(buildFieldErrorNode(errorId, error))
    }

    emitFieldContainer(id, modifier, children)
    recordBoundHandle(handle.id, selectNodeId)
    return Bound(handle.id)
}

/**
 * Handle-First semantic `<a href="...">` navigation link bound to a [NavigationHandle].
 *
 * Preserves SSR crawlability, Cmd/Ctrl+click, and middle-click while intercepting plain primary
 * left-clicks for SPA routing when [NavigationHandle.onNavigate] is set and [NavigationHandle.external]
 * is `false`. Automatically sets `aria-current="page"` when [NavigationHandle.isCurrent] is `true`
 * and `rel="noopener noreferrer"` when [NavigationHandle.external] is `true`.
 *
 * @param I Intent type produced by [handle].
 * @param id Stable node identifier for the `<a>` element.
 * @param handle Contract [NavigationHandle] providing reactive `href`, `isCurrent`, and optional `onNavigate`.
 * @param label Reactive link text signal.
 * @param variant Reactive visual presentation variant ([LinkVariant.Inline], [LinkVariant.Nav], or [LinkVariant.Button]).
 * @param modifier Token-governed [StyleModifier] overrides.
 * @return [Bound] receipt confirming [handle] was bound to the topology.
 * @throws IllegalArgumentException if [label] is constant and blank.
 */
fun <I : Any> TopologyScope.link(
    id: String,
    handle: NavigationHandle<I>,
    label: Signal<String>,
    variant: Signal<LinkVariant> = LinkVariant.Inline.asSignal,
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<NavigationHandle<I>> {
    requireNonBlankIfConstant(label) { "link '$id' must have a non-blank label" }
    val nodeId = NodeId(id)
    val initialVariant = variant.currentUntracked()
    val attrs = linkedMapOf<String, String>()
    if (handle.external) {
        attrs["rel"] = "noopener noreferrer"
    }
    val dynamicAttrs = linkedMapOf<String, Signal<String?>>()
    bindAttr("data-variant", variant.map { it.name.lowercase() }, attrs, dynamicAttrs)
    bindAttr("href", handle.href.map { it }, attrs, dynamicAttrs)
    bindAttr("aria-current", handle.isCurrent.map { if (it) "page" else null }, attrs, dynamicAttrs)

    val styles = linkedMapOf<String, String>()
    val dynamicStyles = linkedMapOf<String, Signal<String?>>()
    bindStyle(
        "min-block-size",
        variant.map { if (it == LinkVariant.Nav || it == LinkVariant.Button) "var(--blok-target-min, 36px)" else null },
        styles,
        dynamicStyles,
    )
    bindStyle(
        "min-inline-size",
        variant.map { if (it == LinkVariant.Nav || it == LinkVariant.Button) "var(--blok-target-min, 36px)" else null },
        styles,
        dynamicStyles,
    )
    modifier.applyTo(attrs, styles)

    val spaNavigate = !handle.external && handle.onNavigate != null
    addNode(
        PrimitiveElementNode(
            id = nodeId,
            tag = "a",
            classes = listOf("blok-prim-link", "blok-prim-link-${initialVariant.name.lowercase()}"),
            staticAttrs = attrs,
            dynamicAttrs = dynamicAttrs,
            inlineStyles = styles,
            dynamicStyles = dynamicStyles,
            text = label,
            onClick = if (spaNavigate) ({ handle.onNavigate!!.invoke() }) else null,
            interceptSpaNavigation = spaNavigate,
            surfaceContext = surfaceContext,
            dynamicSurfaceContext = surfaceContextSignal.takeUnless { it.isConstant },
            boundHandleId = handle.id,
            interactive = true,
            modifier = modifier,
            contrastTier = ApcaContrastTier.UiControlOrHeading,
        ),
    )
    recordBoundHandle(handle.id, nodeId)
    return Bound(handle.id)
}

/**
 * Handle-First multi-selection `<fieldset>` + `<legend>` + checkbox list bound to a
 * [MultiChoiceHandle].
 *
 * Supports an optional "Select All" tri-state checkbox (`aria-checked="mixed"` + DOM `indeterminate`
 * property when partially selected). Records the handle binding once on the `<fieldset>` container
 * and attaches `boundHandleId` on every inner checkbox for strict bijective auditing.
 *
 * @param T Domain value type of the selectable options.
 * @param I Intent type produced by [handle].
 * @param id Stable node identifier for the `<fieldset>`.
 * @param handle Contract [MultiChoiceHandle] providing reactive `selected` set, `options`, and `onToggle`.
 * @param label Reactive non-blank `<legend>` label describing the checkbox group.
 * @param showSelectAll When `true`, prepends a tri-state "Select All" checkbox supporting indeterminate state.
 * @param layout Flex direction for the checkbox items (`Column` or `Row`).
 * @param modifier Token-governed [StyleModifier] overrides applied to the `<fieldset>`.
 * @return [Bound] receipt confirming [handle] was bound to the topology.
 * @throws IllegalArgumentException if [label] is constant and blank.
 */
fun <T, I : Any> TopologyScope.checkboxGroup(
    id: String,
    handle: MultiChoiceHandle<T, I>,
    label: Signal<String>,
    showSelectAll: Boolean = false,
    layout: FlexDirection = FlexDirection.Column,
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<MultiChoiceHandle<T, I>> {
    requireNonBlankIfConstant(label) { "checkboxGroup '$id' must have a non-blank label" }
    val fieldsetId = NodeId(id)
    val attrs = linkedMapOf<String, String>()
    val styles = linkedMapOf(
        "display" to "flex",
        "flex-direction" to layout.cssValue,
        "flex-wrap" to "wrap",
        "gap" to Space.Xs.cssValue,
        "padding-block" to Space.Sm.cssValue,
        "padding-inline" to Space.Md.cssValue,
        "border" to "1px solid var(--blok-border-subtle)",
        "border-radius" to Radii.Md.cssValue,
        "min-inline-size" to "0",
    )
    modifier.applyTo(attrs, styles)

    val dynamicSurface = surfaceContextSignal.takeUnless { it.isConstant }
    val legendNode = PrimitiveElementNode(
        id = NodeId("$id.legend"),
        tag = "legend",
        classes = listOf("blok-label"),
        text = label,
        surfaceContext = surfaceContext,
        dynamicSurfaceContext = dynamicSurface,
    )

    val disabledSignal = handle.enabled?.map { !it }
    val allOptionValues = handle.options.map { it.value }.toSet()
    val groupChildren = mutableListOf(legendNode)

    if (showSelectAll) {
        val selectAllId = "$id.select-all"
        val selectAllChecked = handle.selected.map { current ->
            allOptionValues.isNotEmpty() && allOptionValues.all { it in current }
        }
        val selectAllIndeterminate = handle.selected.map { current ->
            val count = allOptionValues.count { it in current }
            count > 0 && count < allOptionValues.size
        }
        val selectAllAriaChecked = handle.selected.map { current ->
            val count = allOptionValues.count { it in current }
            when {
                count == 0 -> "false"
                count == allOptionValues.size -> "true"
                else -> "mixed"
            }
        }
        val selectAllAttrs = linkedMapOf(
            "id" to selectAllId,
            "type" to "checkbox",
        )
        val selectAllDynAttrs = linkedMapOf<String, Signal<String?>>(
            "aria-checked" to selectAllAriaChecked,
        )
        if (!label.isConstant) {
            selectAllDynAttrs["aria-label"] = label.map { "Select all $it" }
        }
        val selectAllInput = PrimitiveElementNode(
            id = NodeId(selectAllId),
            tag = "input",
            staticAttrs = selectAllAttrs,
            dynamicAttrs = selectAllDynAttrs,
            checked = selectAllChecked,
            indeterminate = selectAllIndeterminate,
            disabled = disabledSignal,
            onCheckedChange = { nextChecked ->
                handle.onToggle(if (nextChecked) allOptionValues else emptySet())
            },
            surfaceContext = surfaceContext,
            dynamicSurfaceContext = dynamicSurface,
            boundHandleId = handle.id,
            interactive = true,
            accessibleLabel = "Select all ${label.currentUntracked()}",
            contrastTier = ApcaContrastTier.UiControlOrHeading,
        )
        val selectAllText = PrimitiveElementNode(
            id = NodeId("$selectAllId.text"),
            tag = "span",
            text = constSignal("Select all"),
            surfaceContext = surfaceContext,
            dynamicSurfaceContext = dynamicSurface,
            contrastTier = ApcaContrastTier.UiControlOrHeading,
        )
        groupChildren.add(
            PrimitiveElementNode(
                id = NodeId("$selectAllId.label"),
                tag = "label",
                classes = listOf("blok-prim-checkbox"),
                staticAttrs = mapOf("for" to selectAllId),
                inlineStyles = mapOf(
                    "min-block-size" to "var(--blok-target-min, 36px)",
                    "min-inline-size" to "var(--blok-target-min, 36px)",
                    "font-weight" to "600",
                ),
                surfaceContext = surfaceContext,
                dynamicSurfaceContext = dynamicSurface,
                children = listOf(selectAllInput, selectAllText),
                contrastTier = ApcaContrastTier.UiControlOrHeading,
            ),
        )
    }

    for (option in handle.options) {
        val optInputId = "$id.option.${option.key}"
        val optInput = PrimitiveElementNode(
            id = NodeId(optInputId),
            tag = "input",
            staticAttrs = mapOf(
                "id" to optInputId,
                "type" to "checkbox",
            ),
            checked = handle.selected.map { current -> option.value in current },
            disabled = disabledSignal,
            onCheckedChange = { nextChecked ->
                val current = handle.selected.currentUntracked()
                val updated = if (nextChecked) current + option.value else current - option.value
                handle.onToggle(updated)
            },
            surfaceContext = surfaceContext,
            dynamicSurfaceContext = dynamicSurface,
            boundHandleId = handle.id,
            interactive = true,
            accessibleLabel = option.label,
            contrastTier = ApcaContrastTier.UiControlOrHeading,
        )
        val optText = PrimitiveElementNode(
            id = NodeId("$optInputId.text"),
            tag = "span",
            text = constSignal(option.label),
            surfaceContext = surfaceContext,
            dynamicSurfaceContext = dynamicSurface,
            contrastTier = ApcaContrastTier.UiControlOrHeading,
        )
        groupChildren.add(
            PrimitiveElementNode(
                id = NodeId("$optInputId.label"),
                tag = "label",
                classes = listOf("blok-prim-checkbox"),
                staticAttrs = mapOf("for" to optInputId),
                inlineStyles = mapOf(
                    "min-block-size" to "var(--blok-target-min, 36px)",
                    "min-inline-size" to "var(--blok-target-min, 36px)",
                ),
                surfaceContext = surfaceContext,
                dynamicSurfaceContext = dynamicSurface,
                children = listOf(optInput, optText),
                contrastTier = ApcaContrastTier.UiControlOrHeading,
            ),
        )
    }

    addNode(
        PrimitiveElementNode(
            id = fieldsetId,
            tag = "fieldset",
            classes = listOf("blok-prim-checkbox-group"),
            staticAttrs = attrs,
            inlineStyles = styles,
            surfaceContext = surfaceContext,
            dynamicSurfaceContext = dynamicSurface,
            boundHandleId = handle.id,
            accessibleLabel = label.currentUntracked(),
            modifier = modifier,
            children = groupChildren,
        ),
    )
    recordBoundHandle(handle.id, fieldsetId)
    return Bound(handle.id)
}

/**
 * Handle-First numeric input field with decrement/increment stepper buttons, optional unit suffix,
 * and intermediate-typing resilience bound to a [NumberFieldHandle].
 *
 * Unparseable intermediate text (such as `""`, `"-"`, or `"12."`) is ignored safely without mutating
 * the domain [NumberFieldHandle.value] cell until a valid number is entered, while valid inputs
 * and stepper clicks clamp to `[min, max]` when configured.
 *
 * @param I Intent type produced by [handle].
 * @param id Stable node identifier used as the `<input type="number">` ID and `for` association.
 * @param handle Contract [NumberFieldHandle] providing numeric value, bounds, step, hint, and error.
 * @param label Reactive non-blank human-readable field label.
 * @param placeholder Reactive optional placeholder text.
 * @param unitSuffix Reactive optional unit suffix rendered inline beside the control (e.g., `"%"`, `"ms"`, `"USD"`).
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer field container.
 * @return [Bound] receipt confirming [handle] was bound to the topology.
 * @throws IllegalArgumentException if [label] is constant and blank or [NumberFieldHandle.step] is not positive.
 */
fun <I : Any> TopologyScope.numberInput(
    id: String,
    handle: NumberFieldHandle<I>,
    label: Signal<String>,
    placeholder: Signal<String> = "".asSignal,
    unitSuffix: Signal<String> = "".asSignal,
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<NumberFieldHandle<I>> {
    requireNonBlankIfConstant(label) { "numberInput '$id' must have a non-blank label" }
    require(handle.step > 0.0) { "numberInput '$id' step must be > 0, got ${handle.step}" }
    val inputNodeId = NodeId(id)

    val hintSignal = handle.hint?.takeIf { it.isNotBlank() }?.asSignal
    val hintId = if (hintSignal != null) "$id.hint" else null
    val errorId = "$id.error"

    val inputAttrs = linkedMapOf(
        "id" to id,
        "type" to "number",
        "inputmode" to "decimal",
        "step" to formatFiniteDouble(handle.step),
    )
    handle.min?.let { inputAttrs["min"] = formatFiniteDouble(it) }
    handle.max?.let { inputAttrs["max"] = formatFiniteDouble(it) }

    val inputDynamicAttrs = linkedMapOf<String, Signal<String?>>()
    bindAttr("placeholder", placeholder.map { it.takeIf { p -> p.isNotEmpty() } }, inputAttrs, inputDynamicAttrs)
    bindAttr("aria-invalid", handle.error.map { if (!it.isNullOrBlank()) "true" else null }, inputAttrs, inputDynamicAttrs)
    bindAttr("aria-describedby", describedBySignal(hintId, hintSignal, errorId, handle.error), inputAttrs, inputDynamicAttrs)

    fun clampValue(raw: Double): Double {
        var v = raw
        handle.min?.let { if (v < it) v = it }
        handle.max?.let { if (v > it) v = it }
        return v
    }

    val parseAndCommit: (String) -> Any = { raw ->
        val trimmed = raw.trim()
        val parsed = trimmed.toDoubleOrNull()
        if (parsed != null && parsed.isFinite()) {
            handle.onChange(clampValue(parsed))
        } else {
            Unit
        }
    }

    val decDisabled: Signal<Boolean>? = if (handle.enabled != null || handle.min != null) {
        NumberBoundDisabledSignal(handle.enabled, handle.value, bound = handle.min, isUpper = false)
    } else {
        null
    }
    val incDisabled: Signal<Boolean>? = if (handle.enabled != null || handle.max != null) {
        NumberBoundDisabledSignal(handle.enabled, handle.value, bound = handle.max, isUpper = true)
    } else {
        null
    }

    val dynamicSurface = surfaceContextSignal.takeUnless { it.isConstant }
    val decDynAttrs = linkedMapOf<String, Signal<String?>>()
    if (!label.isConstant) {
        decDynAttrs["aria-label"] = label.map { "Decrease $it" }
    }
    val decButton = PrimitiveElementNode(
        id = NodeId("$id.dec"),
        tag = "button",
        classes = listOf("blok-prim-button", "blok-prim-button-secondary"),
        staticAttrs = mapOf("type" to "button"),
        dynamicAttrs = decDynAttrs,
        inlineStyles = mapOf(
            "min-block-size" to "var(--blok-target-min, 36px)",
            "min-inline-size" to "var(--blok-target-min, 36px)",
        ),
        text = constSignal("−"),
        disabled = decDisabled,
        onClick = { handle.onChange(clampValue(handle.value.currentUntracked() - handle.step)) },
        surfaceContext = surfaceContext,
        dynamicSurfaceContext = dynamicSurface,
        boundHandleId = handle.id,
        interactive = true,
        accessibleLabel = "Decrease ${label.currentUntracked()}",
        contrastTier = ApcaContrastTier.UiControlOrHeading,
    )

    val inputNode = PrimitiveElementNode(
        id = inputNodeId,
        tag = "input",
        classes = listOf("blok-prim-input", "blok-prim-number-input"),
        staticAttrs = inputAttrs,
        dynamicAttrs = inputDynamicAttrs,
        inlineStyles = mapOf(
            "min-block-size" to "var(--blok-target-min, 36px)",
            "inline-size" to "100%",
            "min-inline-size" to "0",
        ),
        inputValue = handle.value.map { formatFiniteDouble(it) },
        disabled = handle.enabled?.map { !it },
        onInput = parseAndCommit,
        onChange = parseAndCommit,
        surfaceContext = surfaceContext,
        dynamicSurfaceContext = dynamicSurface,
        boundHandleId = handle.id,
        interactive = true,
        accessibleLabel = label.currentUntracked(),
    )

    val incDynAttrs = linkedMapOf<String, Signal<String?>>()
    if (!label.isConstant) {
        incDynAttrs["aria-label"] = label.map { "Increase $it" }
    }
    val incButton = PrimitiveElementNode(
        id = NodeId("$id.inc"),
        tag = "button",
        classes = listOf("blok-prim-button", "blok-prim-button-secondary"),
        staticAttrs = mapOf("type" to "button"),
        dynamicAttrs = incDynAttrs,
        inlineStyles = mapOf(
            "min-block-size" to "var(--blok-target-min, 36px)",
            "min-inline-size" to "var(--blok-target-min, 36px)",
        ),
        text = constSignal("+"),
        disabled = incDisabled,
        onClick = { handle.onChange(clampValue(handle.value.currentUntracked() + handle.step)) },
        surfaceContext = surfaceContext,
        dynamicSurfaceContext = dynamicSurface,
        boundHandleId = handle.id,
        interactive = true,
        accessibleLabel = "Increase ${label.currentUntracked()}",
        contrastTier = ApcaContrastTier.UiControlOrHeading,
    )

    val controlRowChildren = mutableListOf(decButton, inputNode, incButton)
    val omitUnit = unitSuffix.isConstant && unitSuffix.currentUntracked().isEmpty()
    if (!omitUnit) {
        val unitDynAttrs = if (unitSuffix.isConstant) {
            emptyMap()
        } else {
            mapOf("hidden" to unitSuffix.map { if (it.isEmpty()) "" else null })
        }
        controlRowChildren.add(
            PrimitiveElementNode(
                id = NodeId("$id.unit"),
                tag = "span",
                classes = listOf("blok-prim-number-unit"),
                dynamicAttrs = unitDynAttrs,
                text = unitSuffix,
                surfaceContext = surfaceContext,
                dynamicSurfaceContext = dynamicSurface,
                contrastTier = ApcaContrastTier.UiControlOrHeading,
            ),
        )
    }

    val controlRow = PrimitiveElementNode(
        id = NodeId("$id.controls"),
        tag = "div",
        classes = listOf("blok-prim-number"),
        surfaceContext = surfaceContext,
        dynamicSurfaceContext = dynamicSurface,
        children = controlRowChildren,
    )

    val fieldChildren = mutableListOf(buildFieldLabelNode(id, label))
    if (hintId != null && hintSignal != null) {
        fieldChildren.add(buildFieldHintNode(hintId, hintSignal))
    }
    fieldChildren.add(controlRow)
    fieldChildren.add(buildFieldErrorNode(errorId, handle.error))

    emitFieldContainer(id, modifier, fieldChildren)
    recordBoundHandle(handle.id, inputNodeId)
    return Bound(handle.id)
}

/**
 * Handle-First drag-and-drop + file-chooser upload zone bound to a [FileDropHandle].
 *
 * Emits metadata-only [SelectedFileMeta] descriptors (`name`, `mimeType`, `sizeBytes`) on both
 * native `<input type="file">` selection and drag-and-drop events so file-type and size invariants
 * remain 100% verifiable headlessly on the JVM via `ChaosExplorer` and `SimulatedGuard`.
 *
 * @param I Intent type produced by [handle].
 * @param id Stable node identifier for the underlying `<input type="file">`.
 * @param handle Contract [FileDropHandle] providing `selectedFiles`, `accept`, `multiple`, `maxBytes`, and `onFilesSelected`.
 * @param label Reactive non-blank human-readable field label.
 * @param hint Optional reactive helper text associated via `aria-describedby`.
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer field container.
 * @return [Bound] receipt confirming [handle] was bound to the topology.
 * @throws IllegalArgumentException if [label] is constant and blank.
 */
fun <I : Any> TopologyScope.fileDropZone(
    id: String,
    handle: FileDropHandle<I>,
    label: Signal<String>,
    hint: Signal<String>? = null,
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<FileDropHandle<I>> {
    requireNonBlankIfConstant(label) { "fileDropZone '$id' must have a non-blank label" }
    val inputNodeId = NodeId(id)

    val hasHint = hint != null && !(hint.isConstant && hint.currentUntracked().isBlank())
    val hintId = if (hasHint) "$id.hint" else null
    val errorId = "$id.error"

    val inputAttrs = linkedMapOf(
        "id" to id,
        "type" to "file",
    )
    if (handle.accept.isNotEmpty()) {
        inputAttrs["accept"] = handle.accept.joinToString(",")
    }
    if (handle.multiple) {
        inputAttrs["multiple"] = ""
    }

    val inputDynamicAttrs = linkedMapOf<String, Signal<String?>>()
    bindAttr("aria-invalid", handle.error.map { if (!it.isNullOrBlank()) "true" else null }, inputAttrs, inputDynamicAttrs)
    bindAttr("aria-describedby", describedBySignal(hintId, hint, errorId, handle.error), inputAttrs, inputDynamicAttrs)

    val dispatchFiles: (List<SelectedFileMeta>) -> Any = { files ->
        val normalized = if (handle.multiple) files else files.take(1)
        handle.onFilesSelected(normalized)
    }

    val dynamicSurface = surfaceContextSignal.takeUnless { it.isConstant }
    val fileInput = PrimitiveElementNode(
        id = inputNodeId,
        tag = "input",
        staticAttrs = inputAttrs,
        dynamicAttrs = inputDynamicAttrs,
        inlineStyles = mapOf(
            "position" to "absolute",
            "inset" to "0",
            "opacity" to "0",
            "inline-size" to "100%",
            "block-size" to "100%",
            "cursor" to "pointer",
        ),
        disabled = handle.enabled?.map { !it },
        onFilesSelected = dispatchFiles,
        surfaceContext = surfaceContext,
        dynamicSurfaceContext = dynamicSurface,
        boundHandleId = handle.id,
        interactive = true,
        accessibleLabel = label.currentUntracked(),
        contrastTier = ApcaContrastTier.UiControlOrHeading,
    )

    val summarySignal = handle.selectedFiles.map { files ->
        if (files.isEmpty()) {
            if (handle.multiple) "Drop files here or click to browse"
            else "Drop a file here or click to browse"
        } else {
            val names = files.joinToString(", ") { it.name }
            "${files.size} selected: $names"
        }
    }

    val dropzoneChildren = mutableListOf(
        fileInput,
        PrimitiveElementNode(
            id = NodeId("$id.prompt"),
            tag = "span",
            text = summarySignal,
            surfaceContext = surfaceContext,
            dynamicSurfaceContext = dynamicSurface,
            contrastTier = ApcaContrastTier.UiControlOrHeading,
        ),
    )

    val constraintParts = buildList {
        if (handle.accept.isNotEmpty()) {
            add("Accepted: ${handle.accept.joinToString(", ")}")
        }
        handle.maxBytes?.let { maxB ->
            add("Max size: ${formatByteLimit(maxB)}")
        }
    }
    if (constraintParts.isNotEmpty()) {
        dropzoneChildren.add(
            PrimitiveElementNode(
                id = NodeId("$id.constraints"),
                tag = "span",
                classes = listOf("blok-field-hint"),
                text = constSignal(constraintParts.joinToString(" · ")),
                surfaceContext = surfaceContext,
                dynamicSurfaceContext = dynamicSurface,
                contrastTier = ApcaContrastTier.UiControlOrHeading,
            ),
        )
    }

    val dropzoneStaticAttrs = linkedMapOf("for" to id)
    val dropzoneDynamicAttrs = linkedMapOf<String, Signal<String?>>()
    bindAttr("aria-invalid", handle.error.map { if (!it.isNullOrBlank()) "true" else null }, dropzoneStaticAttrs, dropzoneDynamicAttrs)
    handle.enabled?.let { enSig ->
        bindAttr("aria-disabled", enSig.map { if (!it) "true" else null }, dropzoneStaticAttrs, dropzoneDynamicAttrs)
    }

    val dropzoneLabel = PrimitiveElementNode(
        id = NodeId("$id.dropzone"),
        tag = "label",
        classes = listOf("blok-prim-file-drop"),
        staticAttrs = dropzoneStaticAttrs,
        dynamicAttrs = dropzoneDynamicAttrs,
        onFilesSelected = dispatchFiles,
        surfaceContext = surfaceContext,
        dynamicSurfaceContext = dynamicSurface,
        boundHandleId = handle.id,
        children = dropzoneChildren,
        contrastTier = ApcaContrastTier.UiControlOrHeading,
    )

    val fieldChildren = mutableListOf(buildFieldLabelNode(id, label, tag = "span", forId = null))
    if (hintId != null && hint != null) {
        fieldChildren.add(buildFieldHintNode(hintId, hint))
    }
    fieldChildren.add(dropzoneLabel)
    fieldChildren.add(buildFieldErrorNode(errorId, handle.error))

    emitFieldContainer(id, modifier, fieldChildren)
    recordBoundHandle(handle.id, inputNodeId)
    return Bound(handle.id)
}

/**
 * Handle-First semantic `<label>` + `<input type="range">` slider bound to a [RangeFieldHandle].
 * Records the binding on [TopologyScope] and returns a [Bound] receipt.
 *
 * @param I Intent type produced by [handle].
 * @param id Stable node identifier used as the `<input>` ID and `for` association.
 * @param handle Contract [RangeFieldHandle] providing `min`, `max`, `step`, `value`, and `onChange`.
 * @param label Reactive non-blank human-readable field label.
 * @param valueSuffix Reactive optional unit suffix displayed next to the current numeric readout.
 * @param modifier Token-governed [StyleModifier] overrides applied to the field container.
 * @return [Bound] receipt confirming [handle] was bound to the topology.
 * @throws IllegalArgumentException if [label] is constant and blank.
 */
fun <I : Any> TopologyScope.rangeInput(
    id: String,
    handle: RangeFieldHandle<I>,
    label: Signal<String>,
    valueSuffix: Signal<String> = "".asSignal,
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<RangeFieldHandle<I>> {
    requireNonBlankIfConstant(label) { "rangeInput '$id' must have a non-blank label" }
    val inputNodeId = NodeId(id)

    val formattedValue = combine(handle.value, valueSuffix) { current, suffix ->
        if (suffix.isNotEmpty()) "$current$suffix" else "$current"
    }

    val dynamicSurface = surfaceContextSignal.takeUnless { it.isConstant }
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
        children = listOf(
            buildFieldLabelNode(id, label),
            PrimitiveElementNode(
                id = NodeId("$id.value"),
                tag = "span",
                classes = listOf("blok-text-mono"),
                text = formattedValue,
                surfaceContext = surfaceContext,
                dynamicSurfaceContext = dynamicSurface,
            ),
        ),
    )

    val handleRangeValue: (String) -> Any = { raw ->
        val parsed = raw.toIntOrNull() ?: raw.toDoubleOrNull()?.roundToInt()
        if (parsed != null) {
            handle.onChange(parsed.coerceIn(handle.min, handle.max))
        } else {
            Unit
        }
    }

    val rangeAttrs = linkedMapOf(
        "id" to id,
        "type" to "range",
        "min" to handle.min.toString(),
        "max" to handle.max.toString(),
        "step" to handle.step.toString(),
    )
    val rangeDynAttrs = linkedMapOf<String, Signal<String?>>()
    bindAttr("aria-valuetext", formattedValue.map { it }, rangeAttrs, rangeDynAttrs)

    val rangeNode = PrimitiveElementNode(
        id = inputNodeId,
        tag = "input",
        staticAttrs = rangeAttrs,
        dynamicAttrs = rangeDynAttrs,
        inlineStyles = mapOf(
            "min-block-size" to "var(--blok-target-min, 36px)",
            "inline-size" to "100%",
            "min-inline-size" to "0",
        ),
        inputValue = handle.value.map { it.toString() },
        disabled = handle.enabled?.map { !it },
        onInput = handleRangeValue,
        onChange = handleRangeValue,
        surfaceContext = surfaceContext,
        dynamicSurfaceContext = dynamicSurface,
        boundHandleId = handle.id,
        interactive = true,
        accessibleLabel = label.currentUntracked(),
    )

    emitFieldContainer(id, modifier, listOf(headerRow, rangeNode))
    recordBoundHandle(handle.id, inputNodeId)
    return Bound(handle.id)
}

/**
 * Handle-First semantic `<fieldset>` + `<legend>` + toggle buttons with `aria-pressed`
 * wired to a [ChoiceHandle]. Records the binding once on the `<fieldset>` container and
 * returns a [Bound] receipt.
 *
 * @param T Option value type.
 * @param I Intent type produced by [handle].
 * @param id Stable node identifier for the `<fieldset>`.
 * @param handle Contract [ChoiceHandle] providing `options`, `selected`, and `onSelect`.
 * @param label Reactive non-blank `<legend>` label describing the choice group.
 * @param layout Flex direction for the option buttons (`Row` or `Column`).
 * @param modifier Token-governed [StyleModifier] overrides applied to the `<fieldset>`.
 * @return [Bound] receipt confirming [handle] was bound to the topology.
 * @throws IllegalArgumentException if [label] is constant and blank.
 */
fun <T, I : Any> TopologyScope.choiceGroup(
    id: String,
    handle: ChoiceHandle<T, I>,
    label: Signal<String>,
    layout: FlexDirection = FlexDirection.Row,
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<ChoiceHandle<T, I>> {
    requireNonBlankIfConstant(label) { "choiceGroup '$id' must have a non-blank label" }
    val fieldsetId = NodeId(id)
    val attrs = linkedMapOf<String, String>()
    val styles = linkedMapOf(
        "display" to "flex",
        "flex-direction" to layout.cssValue,
        "flex-wrap" to "wrap",
        "gap" to Space.Xs.cssValue,
        "padding-block" to Space.Sm.cssValue,
        "padding-inline" to Space.Md.cssValue,
        "border" to "1px solid var(--blok-border-subtle)",
        "border-radius" to Radii.Md.cssValue,
        "min-inline-size" to "0",
    )
    modifier.applyTo(attrs, styles)

    val dynamicSurface = surfaceContextSignal.takeUnless { it.isConstant }
    val legendNode = PrimitiveElementNode(
        id = NodeId("$id.legend"),
        tag = "legend",
        classes = listOf("blok-label"),
        text = label,
        surfaceContext = surfaceContext,
        dynamicSurfaceContext = dynamicSurface,
    )

    val disabledSignal = handle.enabled?.map { !it }
    val optionNodes = handle.options.map { option ->
        PrimitiveElementNode(
            id = NodeId("$id.option.${option.key}"),
            tag = "button",
            classes = listOf("blok-segmented-btn"),
            staticAttrs = mapOf("type" to "button"),
            dynamicAttrs = mapOf(
                "aria-pressed" to handle.selected.map { current ->
                    if (current == option.value) "true" else "false"
                },
            ),
            inlineStyles = mapOf(
                "min-block-size" to "var(--blok-target-min, 36px)",
                "min-inline-size" to "var(--blok-target-min, 36px)",
            ),
            text = constSignal(option.label),
            disabled = disabledSignal,
            onClick = { handle.onSelect(option.value) },
            surfaceContext = surfaceContext,
            dynamicSurfaceContext = dynamicSurface,
            boundHandleId = handle.id,
            interactive = true,
            accessibleLabel = option.label,
        )
    }

    addNode(
        PrimitiveElementNode(
            id = fieldsetId,
            tag = "fieldset",
            classes = listOf("blok-segmented"),
            staticAttrs = attrs,
            inlineStyles = styles,
            surfaceContext = surfaceContext,
            dynamicSurfaceContext = dynamicSurface,
            boundHandleId = handle.id,
            accessibleLabel = label.currentUntracked(),
            modifier = modifier,
            children = listOf(legendNode) + optionNodes,
        ),
    )
    recordBoundHandle(handle.id, fieldsetId)
    return Bound(handle.id)
}

/**
 * Handle-First native `<dialog>` bound to an [OverlayHandle]. Applies [SurfaceLayer.Modal]
 * surface context, sets `closedby="any"` when modal, wires `open` and `onClose`, records
 * the binding on [TopologyScope], and returns a [Bound] receipt.
 *
 * @param I Intent type produced by [handle].
 * @param id Stable node identifier.
 * @param handle Contract [OverlayHandle] controlling open/close state.
 * @param title Reactive non-blank accessible dialog title.
 * @param modifier Token-governed [StyleModifier] overrides.
 * @param content Child topology builder executing in the modal [dev.blok.style.SurfaceContext].
 * @return [Bound] receipt confirming [handle] was bound to the topology.
 * @throws IllegalArgumentException if [title] is constant and blank.
 */
fun <I : Any> TopologyScope.dialog(
    id: String,
    handle: OverlayHandle<I>,
    title: Signal<String>,
    modifier: StyleModifier = StyleModifier.Empty,
    content: TopologyScope.() -> Unit,
): Bound<OverlayHandle<I>> {
    requireNonBlankIfConstant(title) { "dialog '$id' must have a non-blank title" }
    val nodeId = NodeId(id)
    val modalSurface = theme.contextFor(SurfaceTone.Elevated, SurfaceLayer.Modal, themeMode.currentUntracked())
    val modalSurfaceSignal = if (themeMode.isConstant) {
        constSignal(modalSurface)
    } else {
        themeMode.map { theme.contextFor(SurfaceTone.Elevated, SurfaceLayer.Modal, it) }
    }

    val attrs = linkedMapOf(
        "aria-modal" to (if (handle.modal) "true" else "false"),
        "data-blok-layer" to SurfaceLayer.Modal.cssLayerName,
        "data-blok-surface" to SurfaceTone.Elevated.name.lowercase(),
    )
    if (handle.modal) {
        attrs["closedby"] = "any"
    }
    val dynamicAttrs = linkedMapOf<String, Signal<String?>>()
    bindAttr("aria-label", title.map { it }, attrs, dynamicAttrs)

    val styles = linkedMapOf(
        "background" to "var(--blok-elevated)",
        "color" to "var(--blok-ink-primary)",
        "--blok-surface-bg" to "var(--blok-elevated)",
        "--blok-surface-fg" to "var(--blok-ink-primary)",
        "--blok-surface-fg-secondary" to "var(--blok-ink-secondary)",
        "border-radius" to Radii.Lg.cssValue,
        "padding-block" to Space.Lg.cssValue,
        "padding-inline" to Space.Lg.cssValue,
    )
    modifier.applyTo(attrs, styles)

    addNode(
        PrimitiveElementNode(
            id = nodeId,
            tag = "dialog",
            classes = listOf("blok-prim-dialog"),
            staticAttrs = attrs,
            dynamicAttrs = dynamicAttrs,
            inlineStyles = styles,
            open = handle.isOpen,
            onClose = { handle.onClose() },
            surfaceContext = modalSurface,
            dynamicSurfaceContext = modalSurfaceSignal.takeUnless { it.isConstant },
            boundHandleId = handle.id,
            accessibleLabel = title.currentUntracked(),
            modifier = modifier,
            children = buildChildNodes(modalSurface, modalSurfaceSignal, content),
        ),
    )
    recordBoundHandle(handle.id, nodeId)
    return Bound(handle.id)
}

/**
 * Handle-First native `popover="auto"` top-layer element bound to an [OverlayHandle].
 * Applies [SurfaceLayer.Popover] surface context, optionally tethers to an anchor element via
 * CSS Anchor Positioning (`--blok-anchor-<anchorId>`) with safe top-layer fallback on older
 * browsers, wires `open` and `onClose`, records the binding on [TopologyScope], and returns a
 * [Bound] receipt.
 *
 * @param I Intent type produced by [handle].
 * @param id Stable node identifier.
 * @param handle Contract [OverlayHandle] controlling open/close state.
 * @param label Reactive non-blank accessible popover region label.
 * @param anchorId Optional CSS Anchor Positioning identifier matching a trigger [button]'s `anchorId`.
 * @param modifier Token-governed [StyleModifier] overrides.
 * @param content Child topology builder executing in the popover [dev.blok.style.SurfaceContext].
 * @return [Bound] receipt confirming [handle] was bound to the topology.
 * @throws IllegalArgumentException if [label] is constant and blank.
 */
fun <I : Any> TopologyScope.popover(
    id: String,
    handle: OverlayHandle<I>,
    label: Signal<String>,
    anchorId: String? = null,
    modifier: StyleModifier = StyleModifier.Empty,
    content: TopologyScope.() -> Unit,
): Bound<OverlayHandle<I>> {
    requireNonBlankIfConstant(label) { "popover '$id' must have a non-blank label" }
    val nodeId = NodeId(id)
    val popoverSurface = theme.contextFor(SurfaceTone.Elevated, SurfaceLayer.Popover, themeMode.currentUntracked())
    val popoverSurfaceSignal = if (themeMode.isConstant) {
        constSignal(popoverSurface)
    } else {
        themeMode.map { theme.contextFor(SurfaceTone.Elevated, SurfaceLayer.Popover, it) }
    }

    val attrs = linkedMapOf(
        "popover" to "auto",
        "data-blok-layer" to SurfaceLayer.Popover.cssLayerName,
        "data-blok-surface" to SurfaceTone.Elevated.name.lowercase(),
    )
    val dynamicAttrs = linkedMapOf<String, Signal<String?>>()
    bindAttr("aria-label", label.map { it }, attrs, dynamicAttrs)
    val styles = linkedMapOf(
        "background" to "var(--blok-elevated)",
        "color" to "var(--blok-ink-primary)",
        "--blok-surface-bg" to "var(--blok-elevated)",
        "--blok-surface-fg" to "var(--blok-ink-primary)",
        "--blok-surface-fg-secondary" to "var(--blok-ink-secondary)",
        "border-radius" to Radii.Md.cssValue,
        "padding-block" to Space.Md.cssValue,
        "padding-inline" to Space.Md.cssValue,
    )
    if (!anchorId.isNullOrBlank()) {
        val anchorIdent = cssAnchorIdent(anchorId)
        attrs["data-blok-anchor"] = anchorIdent
        styles["position-anchor"] = anchorIdent
        styles["--blok-popover-anchor"] = anchorIdent
    }
    modifier.applyTo(attrs, styles)

    addNode(
        PrimitiveElementNode(
            id = nodeId,
            tag = "div",
            role = "region",
            classes = listOf("blok-popover"),
            staticAttrs = attrs,
            dynamicAttrs = dynamicAttrs,
            inlineStyles = styles,
            open = handle.isOpen,
            onClose = { handle.onClose() },
            surfaceContext = popoverSurface,
            dynamicSurfaceContext = popoverSurfaceSignal.takeUnless { it.isConstant },
            boundHandleId = handle.id,
            accessibleLabel = label.currentUntracked(),
            modifier = modifier,
            children = buildChildNodes(popoverSurface, popoverSurfaceSignal, content),
        ),
    )
    recordBoundHandle(handle.id, nodeId)
    return Bound(handle.id)
}

/**
 * Native `<details><summary>...</summary>...</details>` progressive disclosure primitive.
 *
 * Emits the `"blok-prim-disclosure"` class on `<details>` so [dev.blok.style.CssSynthesizer]'s
 * `@supports (interpolate-size: allow-keywords)` `::details-content` smooth open/close transition
 * applies automatically under `prefers-reduced-motion: no-preference`.
 *
 * @param R Result type returned by [content].
 * @param id Stable node identifier.
 * @param summary Reactive non-blank summary trigger text.
 * @param initiallyOpen Whether the `<details>` element starts expanded.
 * @param modifier Token-governed [StyleModifier] overrides.
 * @param content Child topology builder rendered inside the expanded disclosure body.
 * @return Result returned by [content].
 * @throws IllegalArgumentException if [summary] is constant and blank.
 */
fun <R> TopologyScope.disclosure(
    id: String,
    summary: Signal<String>,
    initiallyOpen: Boolean = false,
    modifier: StyleModifier = StyleModifier.Empty,
    content: TopologyScope.() -> R,
): R {
    requireNonBlankIfConstant(summary) { "disclosure '$id' must have a non-blank summary" }
    val attrs = linkedMapOf<String, String>()
    if (initiallyOpen) {
        attrs["open"] = ""
    }
    val styles = linkedMapOf<String, String>()
    modifier.applyTo(attrs, styles)

    val dynamicSurface = surfaceContextSignal.takeUnless { it.isConstant }
    val summaryNode = PrimitiveElementNode(
        id = NodeId("$id.summary"),
        tag = "summary",
        inlineStyles = mapOf(
            "cursor" to "pointer",
            "font-weight" to "600",
            "min-block-size" to "var(--blok-target-min, 36px)",
            "display" to "flex",
            "align-items" to "center",
        ),
        text = summary,
        surfaceContext = surfaceContext,
        dynamicSurfaceContext = dynamicSurface,
        accessibleLabel = summary.currentUntracked(),
    )

    val (children, result) = buildChildNodesWithResult(surfaceContext, surfaceContextSignal, content)
    addNode(
        PrimitiveElementNode(
            id = NodeId(id),
            tag = "details",
            classes = listOf("blok-prim-disclosure"),
            staticAttrs = attrs,
            inlineStyles = styles,
            surfaceContext = surfaceContext,
            dynamicSurfaceContext = dynamicSurface,
            modifier = modifier,
            children = listOf(summaryNode) + children,
        ),
    )
    return result
}

/**
 * Handle-First keyed list primitive wrapping [KeyedListNode] while recording [ListHandle.id]
 * on [TopologyScope], creating a reactive per-item [ItemC] contract bound to the item's
 * [Signal] (backed by `KeyedSignal` at runtime), and preserving strict per-item contract auditing.
 *
 * Because [renderItem] receives the stable `key`, the reactive `item: Signal<T>`, and the
 * reactive `itemContract: ItemC`, in-place item mutations update all bound text, badges, and
 * `SimulatedGuard` actions surgically without remounting DOM nodes.
 *
 * @param T List item model type.
 * @param ItemC Per-item [BlokContract] type exposed to [renderItem].
 * @param id Stable node identifier.
 * @param handle Contract [ListHandle] supplying `items`, `keyOf`, and reactive `itemContract`.
 * @param layout Container [LayoutKind] CSS layout applied to the list wrapper.
 * @param emptyText Message displayed when the list is empty.
 * @param viewTransition Whether item additions, removals, and reorders participate in CSS View
 *   Transitions when supported and reduced motion is not active.
 * @param renderItem Child topology builder invoked per item with its stable key, reactive item signal, and typed contract.
 * @return [Bound] receipt confirming [handle] was bound to the topology.
 */
fun <T, ItemC : BlokContract> TopologyScope.keyed(
    id: String,
    handle: ListHandle<T, ItemC>,
    layout: LayoutKind = LayoutKind.Stack,
    emptyText: String = "No items.",
    viewTransition: Boolean = false,
    renderItem: TopologyScope.(key: String, item: Signal<T>, itemContract: ItemC) -> Unit,
): Bound<ListHandle<T, ItemC>> {
    val nodeId = NodeId(id)
    val capturedSurface = this.surfaceContext
    val capturedSurfaceSignal = this.surfaceContextSignal
    val capturedGuardFactory = this.activeGuardFactory()

    fun buildItemScoped(key: String, itemSignal: Signal<T>) = buildKeyedItemScoped(
        scopeId = "$id.item.$key",
        key = key,
        itemSignal = itemSignal,
        handle = handle,
        fallbackTag = "div",
        fallbackStyles = mapOf(
            "display" to "flex",
            "flex-direction" to "column",
            "gap" to Space.Xs.cssValue,
            "min-inline-size" to "0",
        ),
        capturedSurface = capturedSurface,
        capturedSurfaceSignal = capturedSurfaceSignal,
        capturedGuardFactory = capturedGuardFactory,
    ) { itemContract ->
        renderItem(key, itemSignal, itemContract)
        buildDocument().children
    }

    addNode(
        KeyedListNode(
            id = nodeId,
            items = handle.items,
            keyOf = handle.keyOf,
            layout = layout,
            emptyMessage = emptyText,
            renderItem = { key, itemSignal -> buildItemScoped(key, itemSignal).rootNode },
            boundHandleId = handle.id,
            itemContractAudit = { key, itemSignal -> buildItemScoped(key, itemSignal) },
            viewTransition = viewTransition,
        ),
    )
    recordBoundHandle(handle.id, nodeId)
    return Bound(handle.id)
}

private fun cssAnchorIdent(anchorId: String): String =
    "--blok-anchor-${sanitizeCssIdent(anchorId)}"

private fun formatByteLimit(bytes: Long): String = when {
    bytes >= 1_048_576L -> "${bytes / 1_048_576L} MB"
    bytes >= 1_024L -> "${bytes / 1_024L} KB"
    else -> "$bytes B"
}

private class NumberBoundDisabledSignal(
    private val enabled: Signal<Boolean>?,
    private val value: Signal<Double>,
    private val bound: Double?,
    private val isUpper: Boolean,
) : Signal<Boolean> {
    @BlokInternal
    override val signalId: String get() = "numbound:${enabled?.signalId ?: "none"}:${value.signalId}:$isUpper"

    override val label: String get() = "NumberBound(${value.label})"

    override fun currentUntracked(): Boolean {
        if (enabled != null && !enabled.currentUntracked()) return true
        val b = bound ?: return false
        val current = value.currentUntracked()
        return if (isUpper) current >= b else current <= b
    }

    @BlokInternal
    override fun readTracked(scope: ReadScope): Boolean = with(scope) {
        if (enabled != null && !enabled.value) return@with true
        val b = bound ?: return@with false
        val current = value.value
        if (isUpper) current >= b else current <= b
    }
}

private fun combineActionDisabled(
    enabled: Signal<Boolean>?,
    pending: Signal<Boolean>?,
): Signal<Boolean>? = when {
    enabled == null && pending == null -> null
    enabled != null && pending == null -> enabled.map { !it }
    enabled == null && pending != null -> pending
    else -> CombinedDisabledSignal(enabled!!, pending!!)
}

private class CombinedDisabledSignal(
    private val enabled: Signal<Boolean>,
    private val pending: Signal<Boolean>,
) : Signal<Boolean> {
    @BlokInternal
    override val signalId: String get() = "disabled:${enabled.signalId}:${pending.signalId}"

    override val label: String get() = "${enabled.label}/${pending.label}"

    override fun currentUntracked(): Boolean = !enabled.currentUntracked() || pending.currentUntracked()

    @BlokInternal
    override fun readTracked(scope: ReadScope): Boolean = with(scope) {
        !enabled.value || pending.value
    }
}
