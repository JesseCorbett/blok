@file:OptIn(BlokInternal::class)

package dev.blok.primitives

import dev.blok.BlokInternal
import dev.blok.chronicle.NodeId
import dev.blok.chronicle.ReadScope
import dev.blok.chronicle.Signal
import dev.blok.chronicle.constSignal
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
import dev.blok.style.SurfaceLayer
import dev.blok.style.SurfaceTone
import dev.blok.style.contextFor
import dev.blok.topology.KeyedItemAuditResult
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
 * @param variant Visual button variant.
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
    variant: ButtonVariant = ButtonVariant.Secondary,
    modifier: StyleModifier = StyleModifier.Empty,
    guarded: Boolean = handle.autoGuard,
    accessibleLabel: Signal<String>? = null,
    anchorId: String? = null,
): Bound<ActionHandle<I>> {
    val nodeId = NodeId(id)
    val attrs = linkedMapOf(
        "type" to "button",
        "data-variant" to variant.name.lowercase(),
    )
    val dynamicAttrs = linkedMapOf<String, Signal<String?>>()
    accessibleLabel?.let { accSig ->
        dynamicAttrs["aria-label"] = accSig
    }
    handle.pending?.let { pendingSig ->
        dynamicAttrs["aria-busy"] = pendingSig.mapSignal { if (it) "true" else null }
    }

    val styles = linkedMapOf(
        "min-block-size" to "var(--blok-target-min, 36px)",
        "min-inline-size" to "var(--blok-target-min, 36px)",
    )
    if (!anchorId.isNullOrBlank()) {
        val anchorIdent = cssAnchorIdent(anchorId)
        attrs["data-blok-anchor-name"] = anchorIdent
        styles["anchor-name"] = anchorIdent
        styles["--blok-anchor-name"] = anchorIdent
    }
    val buttonSurface = when (variant) {
        ButtonVariant.Primary -> {
            styles["--blok-btn-bg"] = "var(--blok-brand-solid-surface)"
            styles["--blok-btn-bg-hover"] = "var(--blok-brand-solid-surface-hover)"
            styles["--blok-btn-bg-active"] = "var(--blok-brand-solid-surface-active)"
            styles["--blok-btn-fg"] = "var(--blok-brand-solid-ink)"
            styles["--blok-btn-border"] = "var(--blok-brand-solid-surface)"
            theme.contextFor(SurfaceTone.BrandSolid, surfaceContext.layer, themeMode.currentUntracked())
        }
        ButtonVariant.Secondary -> {
            styles["--blok-btn-bg"] = "var(--blok-surface-bg, var(--blok-surface-1))"
            styles["--blok-btn-bg-hover"] = "var(--blok-surface-1-hover)"
            styles["--blok-btn-bg-active"] = "var(--blok-surface-1-active)"
            styles["--blok-btn-fg"] = "var(--blok-surface-fg, var(--blok-ink-primary))"
            styles["--blok-btn-border"] = "var(--blok-border-strong)"
            surfaceContext
        }
        ButtonVariant.Danger -> {
            styles["--blok-btn-bg"] = "var(--blok-tone-danger-surface)"
            styles["--blok-btn-bg-hover"] = "var(--blok-tone-danger-surface-hover)"
            styles["--blok-btn-bg-active"] = "var(--blok-tone-danger-surface-active)"
            styles["--blok-btn-fg"] = "var(--blok-tone-danger-ink)"
            styles["--blok-btn-border"] = "var(--blok-tone-danger-border)"
            theme.contextFor(SurfaceTone.Danger, surfaceContext.layer, themeMode.currentUntracked())
        }
        ButtonVariant.Ghost -> {
            styles["--blok-btn-bg"] = "transparent"
            styles["--blok-btn-bg-hover"] = "var(--blok-surface-2-hover)"
            styles["--blok-btn-bg-active"] = "var(--blok-surface-2-active)"
            styles["--blok-btn-fg"] = "var(--blok-surface-fg, var(--blok-ink-primary))"
            styles["--blok-btn-border"] = "transparent"
            surfaceContext
        }
    }
    applyStyleModifier(modifier, attrs, styles)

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
            classes = listOf("blok-prim-button", "blok-prim-button-${variant.name.lowercase()}"),
            staticAttrs = attrs,
            dynamicAttrs = dynamicAttrs,
            inlineStyles = styles,
            text = label,
            disabled = disabledSignal,
            guard = simulatedGuard,
            showGuardHint = handle.showGuardHint && simulatedGuard != null,
            onClick = { handle.intent() },
            surfaceContext = buttonSurface,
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
 * Convenience [button] overload for a static [String] label.
 *
 * @param I Intent type produced by [handle].
 * @param id Stable node identifier.
 * @param handle Contract [ActionHandle] bound by this button.
 * @param label Static button label text.
 * @param variant Visual button variant.
 * @param modifier Token-governed [StyleModifier] overrides.
 * @param guarded When `true` (defaulting to [ActionHandle.autoGuard]), attaches [ActionHandle.guard]
 *   (or derives a fallback `SimulatedGuard` from the enclosing [TopologyScope]).
 * @param accessibleLabel Optional reactive `aria-label` overriding the visible button text.
 * @param anchorId Optional CSS Anchor Positioning identifier declaring `anchor-name: --blok-anchor-<anchorId>`.
 * @return [Bound] receipt confirming [handle] was bound to the topology.
 */
fun <I : Any> TopologyScope.button(
    id: String,
    handle: ActionHandle<I>,
    label: String,
    variant: ButtonVariant = ButtonVariant.Secondary,
    modifier: StyleModifier = StyleModifier.Empty,
    guarded: Boolean = handle.autoGuard,
    accessibleLabel: Signal<String>? = null,
    anchorId: String? = null,
): Bound<ActionHandle<I>> = button(
    id = id,
    handle = handle,
    label = constSignal(label),
    variant = variant,
    modifier = modifier,
    guarded = guarded,
    accessibleLabel = accessibleLabel,
    anchorId = anchorId,
)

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
 * @param label Non-blank human-readable field label.
 * @param placeholder Optional placeholder hint.
 * @param kind Closed [InputKind] selecting HTML `type` and mobile `inputmode`.
 * @param modifier Token-governed [StyleModifier] overrides applied to the field container.
 * @return [Bound] receipt confirming [handle] was bound to the topology.
 * @throws IllegalArgumentException if [label] is blank.
 */
fun <I : Any> TopologyScope.textInput(
    id: String,
    handle: TextFieldHandle<I>,
    label: String,
    placeholder: String = "",
    kind: InputKind = InputKind.Text,
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<TextFieldHandle<I>> {
    require(label.isNotBlank()) { "textInput '$id' must have a non-blank label" }
    val inputNodeId = NodeId(id)

    val fieldAttrs = linkedMapOf<String, String>()
    val fieldStyles = linkedMapOf(
        "display" to "flex",
        "flex-direction" to "column",
        "gap" to Space.Xs.cssValue,
        "min-inline-size" to "0",
    )
    applyStyleModifier(modifier, fieldAttrs, fieldStyles)

    val hintId = if (!handle.hint.isNullOrBlank()) "$id.hint" else null
    val errorId = "$id.error"

    val inputAttrs = linkedMapOf(
        "id" to id,
        "type" to kind.htmlType,
        "autocomplete" to handle.autocomplete.attrValue,
    )
    kind.inputMode?.let { inputAttrs["inputmode"] = it }
    if (placeholder.isNotEmpty()) {
        inputAttrs["placeholder"] = placeholder
    }
    if (handle.requiredField) {
        inputAttrs["required"] = ""
        inputAttrs["aria-required"] = "true"
    }

    val inputDynamicAttrs = linkedMapOf<String, Signal<String?>>(
        "aria-invalid" to handle.error.mapSignal { if (!it.isNullOrBlank()) "true" else null },
        "aria-describedby" to describedBySignal(hintId, errorId, handle.error),
    )

    val labelNode = PrimitiveElementNode(
        id = NodeId("$id.label"),
        tag = "label",
        classes = listOf("blok-label"),
        staticAttrs = mapOf("for" to id),
        text = constSignal(label),
        surfaceContext = surfaceContext,
    )

    val fieldChildren = mutableListOf(labelNode)
    if (hintId != null) {
        fieldChildren.add(buildFieldHintNode(hintId, handle.hint!!))
    }

    val inputNode = PrimitiveElementNode(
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
        disabled = handle.enabled?.mapSignal { !it },
        onInput = { value -> handle.onInput(value) },
        surfaceContext = surfaceContext,
        boundHandleId = handle.id,
        interactive = true,
        accessibleLabel = label,
    )
    fieldChildren.add(inputNode)
    fieldChildren.add(buildFieldErrorNode(errorId, handle.error))

    addNode(
        PrimitiveElementNode(
            id = NodeId("$id.field"),
            tag = "div",
            classes = listOf("blok-field"),
            staticAttrs = fieldAttrs,
            inlineStyles = fieldStyles,
            surfaceContext = surfaceContext,
            modifier = modifier,
            children = fieldChildren,
        ),
    )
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
 * @param label Non-blank human-readable field label.
 * @param placeholder Optional placeholder hint.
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
    label: String,
    placeholder: String = "",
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
    applyStyleModifier(modifier, attrs, styles)

    val dynamicAttrs = linkedMapOf<String, Signal<String?>>(
        "data-dirty" to handle.dirty.mapSignal { if (it) "true" else "false" },
        "data-valid" to handle.valid.mapSignal { if (it) "true" else "false" },
        "aria-busy" to handle.submitting.mapSignal { if (it) "true" else null },
    )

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
            boundHandleId = handle.id,
            interactive = false,
            accessibleLabel = handle.description.takeIf { it.isNotBlank() },
            modifier = modifier,
            children = buildChildNodes(surfaceContext, content),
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
 * @param label Non-blank human-readable checkbox label.
 * @param hint Optional static helper text associated via `aria-describedby`.
 * @param error Optional reactive validation error message signal.
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer field container.
 * @return [Bound] receipt confirming [handle] was bound to the topology.
 * @throws IllegalArgumentException if [label] is blank.
 */
fun <I : Any> TopologyScope.checkbox(
    id: String,
    handle: BooleanFieldHandle<I>,
    label: String,
    hint: String? = null,
    error: Signal<String?>? = null,
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<BooleanFieldHandle<I>> {
    require(label.isNotBlank()) { "checkbox '$id' must have a non-blank label" }
    val inputNodeId = NodeId(id)

    val fieldAttrs = linkedMapOf<String, String>()
    val fieldStyles = linkedMapOf(
        "display" to "flex",
        "flex-direction" to "column",
        "gap" to Space.Xs.cssValue,
        "min-inline-size" to "0",
    )
    applyStyleModifier(modifier, fieldAttrs, fieldStyles)

    val hintId = if (!hint.isNullOrBlank()) "$id.hint" else null
    val errorId = if (error != null) "$id.error" else null

    val inputDynamicAttrs = linkedMapOf<String, Signal<String?>>()
    if (error != null) {
        inputDynamicAttrs["aria-invalid"] = error.mapSignal { if (!it.isNullOrBlank()) "true" else null }
    }
    if (hintId != null || error != null) {
        inputDynamicAttrs["aria-describedby"] = describedBySignal(hintId, errorId, error)
    }

    val inputNode = PrimitiveElementNode(
        id = inputNodeId,
        tag = "input",
        staticAttrs = mapOf(
            "id" to id,
            "type" to "checkbox",
        ),
        dynamicAttrs = inputDynamicAttrs,
        checked = handle.checked,
        disabled = handle.enabled?.mapSignal { !it },
        onCheckedChange = { next -> handle.onToggle(next) },
        surfaceContext = surfaceContext,
        boundHandleId = handle.id,
        interactive = true,
        accessibleLabel = label,
        contrastTier = ApcaContrastTier.UiControlOrHeading,
    )

    val textSpan = PrimitiveElementNode(
        id = NodeId("$id.text"),
        tag = "span",
        text = constSignal(label),
        surfaceContext = surfaceContext,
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
        children = listOf(inputNode, textSpan),
        contrastTier = ApcaContrastTier.UiControlOrHeading,
    )

    val children = mutableListOf(labelWrap)
    if (hintId != null) {
        children.add(buildFieldHintNode(hintId, hint!!))
    }
    if (error != null && errorId != null) {
        children.add(buildFieldErrorNode(errorId, error))
    }

    addNode(
        PrimitiveElementNode(
            id = NodeId("$id.field"),
            tag = "div",
            classes = listOf("blok-field"),
            staticAttrs = fieldAttrs,
            inlineStyles = fieldStyles,
            surfaceContext = surfaceContext,
            modifier = modifier,
            children = children,
        ),
    )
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
 * @param label Non-blank human-readable switch label.
 * @param hint Optional static helper text associated via `aria-describedby`.
 * @param modifier Token-governed [StyleModifier] overrides.
 * @return [Bound] receipt confirming [handle] was bound to the topology.
 * @throws IllegalArgumentException if [label] is blank.
 */
fun <I : Any> TopologyScope.switchToggle(
    id: String,
    handle: BooleanFieldHandle<I>,
    label: String,
    hint: String? = null,
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<BooleanFieldHandle<I>> {
    require(label.isNotBlank()) { "switchToggle '$id' must have a non-blank label" }
    val btnNodeId = NodeId(id)
    val hintId = if (!hint.isNullOrBlank()) "$id.hint" else null

    val fieldAttrs = linkedMapOf<String, String>()
    val fieldStyles = linkedMapOf(
        "display" to "flex",
        "flex-direction" to "column",
        "gap" to Space.Xs.cssValue,
        "min-inline-size" to "0",
    )
    applyStyleModifier(modifier, fieldAttrs, fieldStyles)

    val btnAttrs = linkedMapOf("type" to "button")
    if (hintId != null) {
        btnAttrs["aria-describedby"] = hintId
    }

    val labelSpan = PrimitiveElementNode(
        id = NodeId("$id.label"),
        tag = "span",
        text = constSignal(label),
        surfaceContext = surfaceContext,
        contrastTier = ApcaContrastTier.UiControlOrHeading,
    )
    val thumbSpan = PrimitiveElementNode(
        id = NodeId("$id.thumb"),
        tag = "span",
        classes = listOf("blok-prim-switch-thumb"),
        surfaceContext = surfaceContext,
        contrastTier = ApcaContrastTier.NonText,
    )
    val trackSpan = PrimitiveElementNode(
        id = NodeId("$id.track"),
        tag = "span",
        classes = listOf("blok-prim-switch-track"),
        staticAttrs = mapOf("aria-hidden" to "true"),
        surfaceContext = surfaceContext,
        children = listOf(thumbSpan),
        contrastTier = ApcaContrastTier.NonText,
    )

    val switchButton = PrimitiveElementNode(
        id = btnNodeId,
        tag = "button",
        role = "switch",
        classes = listOf("blok-prim-switch"),
        staticAttrs = btnAttrs,
        dynamicAttrs = mapOf(
            "aria-checked" to handle.checked.mapSignal { if (it) "true" else "false" },
        ),
        inlineStyles = mapOf(
            "min-block-size" to "var(--blok-target-min, 36px)",
            "min-inline-size" to "var(--blok-target-min, 36px)",
        ),
        disabled = handle.enabled?.mapSignal { !it },
        onClick = { handle.onToggle(!handle.checked.currentUntracked()) },
        surfaceContext = surfaceContext,
        boundHandleId = handle.id,
        interactive = true,
        accessibleLabel = label,
        contrastTier = ApcaContrastTier.UiControlOrHeading,
        children = listOf(labelSpan, trackSpan),
    )

    val fieldChildren = mutableListOf(switchButton)
    if (hintId != null) {
        fieldChildren.add(buildFieldHintNode(hintId, hint!!))
    }

    addNode(
        PrimitiveElementNode(
            id = NodeId("$id.field"),
            tag = "div",
            classes = listOf("blok-field"),
            staticAttrs = fieldAttrs,
            inlineStyles = fieldStyles,
            surfaceContext = surfaceContext,
            modifier = modifier,
            children = fieldChildren,
        ),
    )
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
 * @param label Non-blank human-readable field label.
 * @param placeholder Optional placeholder text.
 * @param rows Visible minimum line count (`>= 1`, defaults to `4`).
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer field container.
 * @return [Bound] receipt confirming [handle] was bound to the topology.
 * @throws IllegalArgumentException if [label] is blank or [rows] is less than `1`.
 */
fun <I : Any> TopologyScope.textArea(
    id: String,
    handle: TextFieldHandle<I>,
    label: String,
    placeholder: String = "",
    rows: Int = 4,
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<TextFieldHandle<I>> {
    require(label.isNotBlank()) { "textArea '$id' must have a non-blank label" }
    require(rows >= 1) { "textArea '$id' rows must be >= 1, got $rows" }
    val areaNodeId = NodeId(id)

    val fieldAttrs = linkedMapOf<String, String>()
    val fieldStyles = linkedMapOf(
        "display" to "flex",
        "flex-direction" to "column",
        "gap" to Space.Xs.cssValue,
        "min-inline-size" to "0",
    )
    applyStyleModifier(modifier, fieldAttrs, fieldStyles)

    val hintId = if (!handle.hint.isNullOrBlank()) "$id.hint" else null
    val errorId = "$id.error"

    val areaAttrs = linkedMapOf(
        "id" to id,
        "rows" to rows.toString(),
        "autocomplete" to handle.autocomplete.attrValue,
    )
    if (placeholder.isNotEmpty()) {
        areaAttrs["placeholder"] = placeholder
    }
    if (handle.requiredField) {
        areaAttrs["required"] = ""
        areaAttrs["aria-required"] = "true"
    }

    val areaDynamicAttrs = linkedMapOf<String, Signal<String?>>(
        "aria-invalid" to handle.error.mapSignal { if (!it.isNullOrBlank()) "true" else null },
        "aria-describedby" to describedBySignal(hintId, errorId, handle.error),
    )

    val labelNode = PrimitiveElementNode(
        id = NodeId("$id.label"),
        tag = "label",
        classes = listOf("blok-label"),
        staticAttrs = mapOf("for" to id),
        text = constSignal(label),
        surfaceContext = surfaceContext,
    )

    val children = mutableListOf(labelNode)
    if (hintId != null) {
        children.add(buildFieldHintNode(hintId, handle.hint!!))
    }

    val areaNode = PrimitiveElementNode(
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
        disabled = handle.enabled?.mapSignal { !it },
        onInput = { value -> handle.onInput(value) },
        surfaceContext = surfaceContext,
        boundHandleId = handle.id,
        interactive = true,
        accessibleLabel = label,
    )
    children.add(areaNode)
    children.add(buildFieldErrorNode(errorId, handle.error))

    addNode(
        PrimitiveElementNode(
            id = NodeId("$id.field"),
            tag = "div",
            classes = listOf("blok-field"),
            staticAttrs = fieldAttrs,
            inlineStyles = fieldStyles,
            surfaceContext = surfaceContext,
            modifier = modifier,
            children = children,
        ),
    )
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
 * @param label Non-blank human-readable field label.
 * @param hint Optional static helper text associated via `aria-describedby`.
 * @param error Optional reactive validation error message signal.
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer field container.
 * @return [Bound] receipt confirming [handle] was bound to the topology.
 * @throws IllegalArgumentException if [label] is blank.
 */
fun <T, I : Any> TopologyScope.selectField(
    id: String,
    handle: ChoiceHandle<T, I>,
    label: String,
    hint: String? = null,
    error: Signal<String?>? = null,
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<ChoiceHandle<T, I>> {
    require(label.isNotBlank()) { "selectField '$id' must have a non-blank label" }
    val selectNodeId = NodeId(id)

    val fieldAttrs = linkedMapOf<String, String>()
    val fieldStyles = linkedMapOf(
        "display" to "flex",
        "flex-direction" to "column",
        "gap" to Space.Xs.cssValue,
        "min-inline-size" to "0",
    )
    applyStyleModifier(modifier, fieldAttrs, fieldStyles)

    val hintId = if (!hint.isNullOrBlank()) "$id.hint" else null
    val errorId = if (error != null) "$id.error" else null

    val selectDynamicAttrs = linkedMapOf<String, Signal<String?>>()
    if (error != null) {
        selectDynamicAttrs["aria-invalid"] = error.mapSignal { if (!it.isNullOrBlank()) "true" else null }
    }
    if (hintId != null || error != null) {
        selectDynamicAttrs["aria-describedby"] = describedBySignal(hintId, errorId, error)
    }

    val selectedKeySignal = handle.selected.mapSignal { current ->
        handle.options.firstOrNull { it.value == current }?.key ?: current.toString()
    }

    val optionNodes = handle.options.map { option ->
        PrimitiveElementNode(
            id = NodeId("$id.option.${option.key}"),
            tag = "option",
            staticAttrs = mapOf("value" to option.key),
            dynamicAttrs = mapOf(
                "selected" to handle.selected.mapSignal { current ->
                    if (current == option.value) "" else null
                },
            ),
            text = constSignal(option.label),
            surfaceContext = surfaceContext,
            contrastTier = ApcaContrastTier.UiControlOrHeading,
        )
    }

    val labelNode = PrimitiveElementNode(
        id = NodeId("$id.label"),
        tag = "label",
        classes = listOf("blok-label"),
        staticAttrs = mapOf("for" to id),
        text = constSignal(label),
        surfaceContext = surfaceContext,
    )

    val children = mutableListOf(labelNode)
    if (hintId != null) {
        children.add(buildFieldHintNode(hintId, hint!!))
    }

    val selectNode = PrimitiveElementNode(
        id = selectNodeId,
        tag = "select",
        classes = listOf("blok-prim-select"),
        staticAttrs = mapOf("id" to id),
        dynamicAttrs = selectDynamicAttrs,
        inlineStyles = mapOf(
            "min-block-size" to "var(--blok-target-min, 36px)",
            "inline-size" to "100%",
            "min-inline-size" to "0",
        ),
        inputValue = selectedKeySignal,
        disabled = handle.enabled?.mapSignal { !it },
        onChange = { rawKey ->
            val matched = handle.options.firstOrNull { it.key == rawKey }
            if (matched != null) handle.onSelect(matched.value) else Unit
        },
        surfaceContext = surfaceContext,
        boundHandleId = handle.id,
        interactive = true,
        accessibleLabel = label,
        children = optionNodes,
    )
    children.add(selectNode)
    if (error != null && errorId != null) {
        children.add(buildFieldErrorNode(errorId, error))
    }

    addNode(
        PrimitiveElementNode(
            id = NodeId("$id.field"),
            tag = "div",
            classes = listOf("blok-field"),
            staticAttrs = fieldAttrs,
            inlineStyles = fieldStyles,
            surfaceContext = surfaceContext,
            modifier = modifier,
            children = children,
        ),
    )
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
 * @param variant Visual presentation variant ([LinkVariant.Inline], [LinkVariant.Nav], or [LinkVariant.Button]).
 * @param modifier Token-governed [StyleModifier] overrides.
 * @return [Bound] receipt confirming [handle] was bound to the topology.
 */
fun <I : Any> TopologyScope.link(
    id: String,
    handle: NavigationHandle<I>,
    label: Signal<String>,
    variant: LinkVariant = LinkVariant.Inline,
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<NavigationHandle<I>> {
    val nodeId = NodeId(id)
    val attrs = linkedMapOf(
        "data-variant" to variant.name.lowercase(),
    )
    if (handle.external) {
        attrs["rel"] = "noopener noreferrer"
    }
    val dynamicAttrs = linkedMapOf<String, Signal<String?>>(
        "href" to handle.href.mapSignal { it },
        "aria-current" to handle.isCurrent.mapSignal { if (it) "page" else null },
    )
    val styles = linkedMapOf<String, String>()
    if (variant == LinkVariant.Nav || variant == LinkVariant.Button) {
        styles["min-block-size"] = "var(--blok-target-min, 36px)"
        styles["min-inline-size"] = "var(--blok-target-min, 36px)"
    }
    applyStyleModifier(modifier, attrs, styles)

    val spaNavigate = !handle.external && handle.onNavigate != null
    addNode(
        PrimitiveElementNode(
            id = nodeId,
            tag = "a",
            classes = listOf("blok-prim-link", "blok-prim-link-${variant.name.lowercase()}"),
            staticAttrs = attrs,
            dynamicAttrs = dynamicAttrs,
            inlineStyles = styles,
            text = label,
            onClick = if (spaNavigate) ({ handle.onNavigate!!.invoke() }) else null,
            interceptSpaNavigation = spaNavigate,
            surfaceContext = surfaceContext,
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
 * Convenience [link] overload accepting a static [String] label.
 *
 * @param I Intent type produced by [handle].
 * @param id Stable node identifier for the `<a>` element.
 * @param handle Contract [NavigationHandle] bound by this link.
 * @param label Static non-blank link text.
 * @param variant Visual presentation variant.
 * @param modifier Token-governed [StyleModifier] overrides.
 * @return [Bound] receipt confirming [handle] was bound to the topology.
 * @throws IllegalArgumentException if [label] is blank.
 */
fun <I : Any> TopologyScope.link(
    id: String,
    handle: NavigationHandle<I>,
    label: String,
    variant: LinkVariant = LinkVariant.Inline,
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<NavigationHandle<I>> {
    require(label.isNotBlank()) { "link '$id' must have a non-blank label" }
    return link(
        id = id,
        handle = handle,
        label = constSignal(label),
        variant = variant,
        modifier = modifier,
    )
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
 * @param label Non-blank `<legend>` label describing the checkbox group.
 * @param showSelectAll When `true`, prepends a tri-state "Select All" checkbox supporting indeterminate state.
 * @param layout Flex direction for the checkbox items (`Column` or `Row`).
 * @param modifier Token-governed [StyleModifier] overrides applied to the `<fieldset>`.
 * @return [Bound] receipt confirming [handle] was bound to the topology.
 * @throws IllegalArgumentException if [label] is blank.
 */
fun <T, I : Any> TopologyScope.checkboxGroup(
    id: String,
    handle: MultiChoiceHandle<T, I>,
    label: String,
    showSelectAll: Boolean = false,
    layout: FlexDirection = FlexDirection.Column,
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<MultiChoiceHandle<T, I>> {
    require(label.isNotBlank()) { "checkboxGroup '$id' must have a non-blank label" }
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
    applyStyleModifier(modifier, attrs, styles)

    val legendNode = PrimitiveElementNode(
        id = NodeId("$id.legend"),
        tag = "legend",
        classes = listOf("blok-label"),
        text = constSignal(label),
        surfaceContext = surfaceContext,
    )

    val disabledSignal = handle.enabled?.mapSignal { !it }
    val allOptionValues = handle.options.map { it.value }.toSet()
    val groupChildren = mutableListOf(legendNode)

    if (showSelectAll) {
        val selectAllId = "$id.select-all"
        val selectAllChecked = handle.selected.mapSignal { current ->
            allOptionValues.isNotEmpty() && allOptionValues.all { it in current }
        }
        val selectAllIndeterminate = handle.selected.mapSignal { current ->
            val count = allOptionValues.count { it in current }
            count > 0 && count < allOptionValues.size
        }
        val selectAllAriaChecked = handle.selected.mapSignal { current ->
            val count = allOptionValues.count { it in current }
            when {
                count == 0 -> "false"
                count == allOptionValues.size -> "true"
                else -> "mixed"
            }
        }
        val selectAllInput = PrimitiveElementNode(
            id = NodeId(selectAllId),
            tag = "input",
            staticAttrs = mapOf(
                "id" to selectAllId,
                "type" to "checkbox",
            ),
            dynamicAttrs = mapOf("aria-checked" to selectAllAriaChecked),
            checked = selectAllChecked,
            indeterminate = selectAllIndeterminate,
            disabled = disabledSignal,
            onCheckedChange = { nextChecked ->
                handle.onToggle(if (nextChecked) allOptionValues else emptySet())
            },
            surfaceContext = surfaceContext,
            boundHandleId = handle.id,
            interactive = true,
            accessibleLabel = "Select all $label",
            contrastTier = ApcaContrastTier.UiControlOrHeading,
        )
        val selectAllText = PrimitiveElementNode(
            id = NodeId("$selectAllId.text"),
            tag = "span",
            text = constSignal("Select all"),
            surfaceContext = surfaceContext,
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
            checked = handle.selected.mapSignal { current -> option.value in current },
            disabled = disabledSignal,
            onCheckedChange = { nextChecked ->
                val current = handle.selected.currentUntracked()
                val updated = if (nextChecked) current + option.value else current - option.value
                handle.onToggle(updated)
            },
            surfaceContext = surfaceContext,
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
            boundHandleId = handle.id,
            accessibleLabel = label,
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
 * @param label Non-blank human-readable field label.
 * @param placeholder Optional placeholder text.
 * @param unitSuffix Optional unit suffix rendered inline beside the control (e.g., `"%"`, `"ms"`, `"USD"`).
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer field container.
 * @return [Bound] receipt confirming [handle] was bound to the topology.
 * @throws IllegalArgumentException if [label] is blank or [NumberFieldHandle.step] is not positive.
 */
fun <I : Any> TopologyScope.numberInput(
    id: String,
    handle: NumberFieldHandle<I>,
    label: String,
    placeholder: String = "",
    unitSuffix: String = "",
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<NumberFieldHandle<I>> {
    require(label.isNotBlank()) { "numberInput '$id' must have a non-blank label" }
    require(handle.step > 0.0) { "numberInput '$id' step must be > 0, got ${handle.step}" }
    val inputNodeId = NodeId(id)

    val fieldAttrs = linkedMapOf<String, String>()
    val fieldStyles = linkedMapOf(
        "display" to "flex",
        "flex-direction" to "column",
        "gap" to Space.Xs.cssValue,
        "min-inline-size" to "0",
    )
    applyStyleModifier(modifier, fieldAttrs, fieldStyles)

    val hintId = if (!handle.hint.isNullOrBlank()) "$id.hint" else null
    val errorId = "$id.error"

    val inputAttrs = linkedMapOf(
        "id" to id,
        "type" to "number",
        "inputmode" to "decimal",
        "step" to formatNumericValue(handle.step),
    )
    handle.min?.let { inputAttrs["min"] = formatNumericValue(it) }
    handle.max?.let { inputAttrs["max"] = formatNumericValue(it) }
    if (placeholder.isNotEmpty()) {
        inputAttrs["placeholder"] = placeholder
    }

    val inputDynamicAttrs = linkedMapOf<String, Signal<String?>>(
        "aria-invalid" to handle.error.mapSignal { if (!it.isNullOrBlank()) "true" else null },
        "aria-describedby" to describedBySignal(hintId, errorId, handle.error),
    )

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

    val decButton = PrimitiveElementNode(
        id = NodeId("$id.dec"),
        tag = "button",
        classes = listOf("blok-prim-button", "blok-prim-button-secondary"),
        staticAttrs = mapOf("type" to "button"),
        inlineStyles = mapOf(
            "min-block-size" to "var(--blok-target-min, 36px)",
            "min-inline-size" to "var(--blok-target-min, 36px)",
        ),
        text = constSignal("−"),
        disabled = decDisabled,
        onClick = { handle.onChange(clampValue(handle.value.currentUntracked() - handle.step)) },
        surfaceContext = surfaceContext,
        boundHandleId = handle.id,
        interactive = true,
        accessibleLabel = "Decrease $label",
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
        inputValue = handle.value.mapSignal { formatNumericValue(it) },
        disabled = handle.enabled?.mapSignal { !it },
        onInput = parseAndCommit,
        onChange = parseAndCommit,
        surfaceContext = surfaceContext,
        boundHandleId = handle.id,
        interactive = true,
        accessibleLabel = label,
    )

    val incButton = PrimitiveElementNode(
        id = NodeId("$id.inc"),
        tag = "button",
        classes = listOf("blok-prim-button", "blok-prim-button-secondary"),
        staticAttrs = mapOf("type" to "button"),
        inlineStyles = mapOf(
            "min-block-size" to "var(--blok-target-min, 36px)",
            "min-inline-size" to "var(--blok-target-min, 36px)",
        ),
        text = constSignal("+"),
        disabled = incDisabled,
        onClick = { handle.onChange(clampValue(handle.value.currentUntracked() + handle.step)) },
        surfaceContext = surfaceContext,
        boundHandleId = handle.id,
        interactive = true,
        accessibleLabel = "Increase $label",
        contrastTier = ApcaContrastTier.UiControlOrHeading,
    )

    val controlRowChildren = mutableListOf(decButton, inputNode, incButton)
    if (unitSuffix.isNotEmpty()) {
        controlRowChildren.add(
            PrimitiveElementNode(
                id = NodeId("$id.unit"),
                tag = "span",
                classes = listOf("blok-prim-number-unit"),
                text = constSignal(unitSuffix),
                surfaceContext = surfaceContext,
                contrastTier = ApcaContrastTier.UiControlOrHeading,
            ),
        )
    }

    val controlRow = PrimitiveElementNode(
        id = NodeId("$id.controls"),
        tag = "div",
        classes = listOf("blok-prim-number"),
        surfaceContext = surfaceContext,
        children = controlRowChildren,
    )

    val labelNode = PrimitiveElementNode(
        id = NodeId("$id.label"),
        tag = "label",
        classes = listOf("blok-label"),
        staticAttrs = mapOf("for" to id),
        text = constSignal(label),
        surfaceContext = surfaceContext,
    )

    val fieldChildren = mutableListOf(labelNode)
    if (hintId != null) {
        fieldChildren.add(buildFieldHintNode(hintId, handle.hint!!))
    }
    fieldChildren.add(controlRow)
    fieldChildren.add(buildFieldErrorNode(errorId, handle.error))

    addNode(
        PrimitiveElementNode(
            id = NodeId("$id.field"),
            tag = "div",
            classes = listOf("blok-field"),
            staticAttrs = fieldAttrs,
            inlineStyles = fieldStyles,
            surfaceContext = surfaceContext,
            modifier = modifier,
            children = fieldChildren,
        ),
    )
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
 * @param label Non-blank human-readable field label.
 * @param hint Optional static helper text associated via `aria-describedby`.
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer field container.
 * @return [Bound] receipt confirming [handle] was bound to the topology.
 * @throws IllegalArgumentException if [label] is blank.
 */
fun <I : Any> TopologyScope.fileDropZone(
    id: String,
    handle: FileDropHandle<I>,
    label: String,
    hint: String? = null,
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<FileDropHandle<I>> {
    require(label.isNotBlank()) { "fileDropZone '$id' must have a non-blank label" }
    val inputNodeId = NodeId(id)

    val fieldAttrs = linkedMapOf<String, String>()
    val fieldStyles = linkedMapOf(
        "display" to "flex",
        "flex-direction" to "column",
        "gap" to Space.Xs.cssValue,
        "min-inline-size" to "0",
    )
    applyStyleModifier(modifier, fieldAttrs, fieldStyles)

    val hintId = if (!hint.isNullOrBlank()) "$id.hint" else null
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

    val inputDynamicAttrs = linkedMapOf<String, Signal<String?>>(
        "aria-invalid" to handle.error.mapSignal { if (!it.isNullOrBlank()) "true" else null },
        "aria-describedby" to describedBySignal(hintId, errorId, handle.error),
    )

    val dispatchFiles: (List<SelectedFileMeta>) -> Any = { files ->
        val normalized = if (handle.multiple) files else files.take(1)
        handle.onFilesSelected(normalized)
    }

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
        disabled = handle.enabled?.mapSignal { !it },
        onFilesSelected = dispatchFiles,
        surfaceContext = surfaceContext,
        boundHandleId = handle.id,
        interactive = true,
        accessibleLabel = label,
        contrastTier = ApcaContrastTier.UiControlOrHeading,
    )

    val summarySignal = handle.selectedFiles.mapSignal { files ->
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
                contrastTier = ApcaContrastTier.UiControlOrHeading,
            ),
        )
    }

    val dropzoneDynamicAttrs = linkedMapOf<String, Signal<String?>>(
        "aria-invalid" to handle.error.mapSignal { if (!it.isNullOrBlank()) "true" else null },
    )
    handle.enabled?.let { enSig ->
        dropzoneDynamicAttrs["aria-disabled"] = enSig.mapSignal { if (!it) "true" else null }
    }

    val dropzoneLabel = PrimitiveElementNode(
        id = NodeId("$id.dropzone"),
        tag = "label",
        classes = listOf("blok-prim-file-drop"),
        staticAttrs = mapOf("for" to id),
        dynamicAttrs = dropzoneDynamicAttrs,
        onFilesSelected = dispatchFiles,
        surfaceContext = surfaceContext,
        boundHandleId = handle.id,
        children = dropzoneChildren,
        contrastTier = ApcaContrastTier.UiControlOrHeading,
    )

    val fieldChildren = mutableListOf(
        PrimitiveElementNode(
            id = NodeId("$id.label"),
            tag = "span",
            classes = listOf("blok-label"),
            text = constSignal(label),
            surfaceContext = surfaceContext,
            contrastTier = ApcaContrastTier.UiControlOrHeading,
        ),
    )
    if (hintId != null) {
        fieldChildren.add(buildFieldHintNode(hintId, hint!!))
    }
    fieldChildren.add(dropzoneLabel)
    fieldChildren.add(buildFieldErrorNode(errorId, handle.error))

    addNode(
        PrimitiveElementNode(
            id = NodeId("$id.field"),
            tag = "div",
            classes = listOf("blok-field"),
            staticAttrs = fieldAttrs,
            inlineStyles = fieldStyles,
            surfaceContext = surfaceContext,
            modifier = modifier,
            children = fieldChildren,
        ),
    )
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
 * @param label Non-blank human-readable field label.
 * @param valueSuffix Optional unit suffix displayed next to the current numeric readout.
 * @param modifier Token-governed [StyleModifier] overrides applied to the field container.
 * @return [Bound] receipt confirming [handle] was bound to the topology.
 * @throws IllegalArgumentException if [label] is blank.
 */
fun <I : Any> TopologyScope.rangeInput(
    id: String,
    handle: RangeFieldHandle<I>,
    label: String,
    valueSuffix: String = "",
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<RangeFieldHandle<I>> {
    require(label.isNotBlank()) { "rangeInput '$id' must have a non-blank label" }
    val inputNodeId = NodeId(id)

    val fieldAttrs = linkedMapOf<String, String>()
    val fieldStyles = linkedMapOf(
        "display" to "flex",
        "flex-direction" to "column",
        "gap" to Space.Xs.cssValue,
        "min-inline-size" to "0",
    )
    applyStyleModifier(modifier, fieldAttrs, fieldStyles)

    val formattedValue = handle.value.mapSignal { current ->
        if (valueSuffix.isNotEmpty()) "$current$valueSuffix" else "$current"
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
        children = listOf(
            PrimitiveElementNode(
                id = NodeId("$id.label"),
                tag = "label",
                classes = listOf("blok-label"),
                staticAttrs = mapOf("for" to id),
                text = constSignal(label),
                surfaceContext = surfaceContext,
            ),
            PrimitiveElementNode(
                id = NodeId("$id.value"),
                tag = "span",
                classes = listOf("blok-text-mono"),
                text = formattedValue,
                surfaceContext = surfaceContext,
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

    val rangeNode = PrimitiveElementNode(
        id = inputNodeId,
        tag = "input",
        staticAttrs = mapOf(
            "id" to id,
            "type" to "range",
            "min" to handle.min.toString(),
            "max" to handle.max.toString(),
            "step" to handle.step.toString(),
        ),
        dynamicAttrs = mapOf(
            "aria-valuetext" to formattedValue,
        ),
        inlineStyles = mapOf(
            "min-block-size" to "var(--blok-target-min, 36px)",
            "inline-size" to "100%",
            "min-inline-size" to "0",
        ),
        inputValue = handle.value.mapSignal { it.toString() },
        disabled = handle.enabled?.mapSignal { !it },
        onInput = handleRangeValue,
        onChange = handleRangeValue,
        surfaceContext = surfaceContext,
        boundHandleId = handle.id,
        interactive = true,
        accessibleLabel = label,
    )

    addNode(
        PrimitiveElementNode(
            id = NodeId("$id.field"),
            tag = "div",
            classes = listOf("blok-field"),
            staticAttrs = fieldAttrs,
            inlineStyles = fieldStyles,
            surfaceContext = surfaceContext,
            modifier = modifier,
            children = listOf(headerRow, rangeNode),
        ),
    )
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
 * @param label Non-blank `<legend>` label describing the choice group.
 * @param layout Flex direction for the option buttons (`Row` or `Column`).
 * @param modifier Token-governed [StyleModifier] overrides applied to the `<fieldset>`.
 * @return [Bound] receipt confirming [handle] was bound to the topology.
 * @throws IllegalArgumentException if [label] is blank.
 */
fun <T, I : Any> TopologyScope.choiceGroup(
    id: String,
    handle: ChoiceHandle<T, I>,
    label: String,
    layout: FlexDirection = FlexDirection.Row,
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<ChoiceHandle<T, I>> {
    require(label.isNotBlank()) { "choiceGroup '$id' must have a non-blank label" }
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
    applyStyleModifier(modifier, attrs, styles)

    val legendNode = PrimitiveElementNode(
        id = NodeId("$id.legend"),
        tag = "legend",
        classes = listOf("blok-label"),
        text = constSignal(label),
        surfaceContext = surfaceContext,
    )

    val disabledSignal = handle.enabled?.mapSignal { !it }
    val optionNodes = handle.options.map { option ->
        PrimitiveElementNode(
            id = NodeId("$id.option.${option.key}"),
            tag = "button",
            classes = listOf("blok-segmented-btn"),
            staticAttrs = mapOf("type" to "button"),
            dynamicAttrs = mapOf(
                "aria-pressed" to handle.selected.mapSignal { current ->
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
            boundHandleId = handle.id,
            accessibleLabel = label,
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
 * @param title Non-blank accessible dialog title.
 * @param modifier Token-governed [StyleModifier] overrides.
 * @param content Child topology builder executing in the modal [dev.blok.style.SurfaceContext].
 * @return [Bound] receipt confirming [handle] was bound to the topology.
 * @throws IllegalArgumentException if [title] is blank.
 */
fun <I : Any> TopologyScope.dialog(
    id: String,
    handle: OverlayHandle<I>,
    title: String,
    modifier: StyleModifier = StyleModifier.Empty,
    content: TopologyScope.() -> Unit,
): Bound<OverlayHandle<I>> {
    require(title.isNotBlank()) { "dialog '$id' must have a non-blank title" }
    val nodeId = NodeId(id)
    val modalSurface = theme.contextFor(SurfaceTone.Elevated, SurfaceLayer.Modal, themeMode.currentUntracked())

    val attrs = linkedMapOf(
        "aria-label" to title,
        "aria-modal" to (if (handle.modal) "true" else "false"),
        "data-blok-layer" to SurfaceLayer.Modal.cssLayerName,
        "data-blok-surface" to SurfaceTone.Elevated.name.lowercase(),
    )
    if (handle.modal) {
        attrs["closedby"] = "any"
    }

    val styles = linkedMapOf(
        "background" to "var(--blok-elevated)",
        "color" to "var(--blok-ink-primary)",
        "--blok-surface-bg" to "var(--blok-elevated)",
        "--blok-surface-fg" to "var(--blok-ink-primary)",
        "border-radius" to Radii.Lg.cssValue,
        "padding-block" to Space.Lg.cssValue,
        "padding-inline" to Space.Lg.cssValue,
    )
    applyStyleModifier(modifier, attrs, styles)

    addNode(
        PrimitiveElementNode(
            id = nodeId,
            tag = "dialog",
            classes = listOf("blok-prim-dialog"),
            staticAttrs = attrs,
            inlineStyles = styles,
            open = handle.isOpen,
            onClose = { handle.onClose() },
            surfaceContext = modalSurface,
            boundHandleId = handle.id,
            accessibleLabel = title,
            modifier = modifier,
            children = buildChildNodes(modalSurface, content),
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
 * @param label Non-blank accessible popover region label.
 * @param anchorId Optional CSS Anchor Positioning identifier matching a trigger [button]'s `anchorId`.
 * @param modifier Token-governed [StyleModifier] overrides.
 * @param content Child topology builder executing in the popover [dev.blok.style.SurfaceContext].
 * @return [Bound] receipt confirming [handle] was bound to the topology.
 * @throws IllegalArgumentException if [label] is blank.
 */
fun <I : Any> TopologyScope.popover(
    id: String,
    handle: OverlayHandle<I>,
    label: String,
    anchorId: String? = null,
    modifier: StyleModifier = StyleModifier.Empty,
    content: TopologyScope.() -> Unit,
): Bound<OverlayHandle<I>> {
    require(label.isNotBlank()) { "popover '$id' must have a non-blank label" }
    val nodeId = NodeId(id)
    val popoverSurface = theme.contextFor(SurfaceTone.Elevated, SurfaceLayer.Popover, themeMode.currentUntracked())

    val attrs = linkedMapOf(
        "popover" to "auto",
        "aria-label" to label,
        "data-blok-layer" to SurfaceLayer.Popover.cssLayerName,
        "data-blok-surface" to SurfaceTone.Elevated.name.lowercase(),
    )
    val styles = linkedMapOf(
        "background" to "var(--blok-elevated)",
        "color" to "var(--blok-ink-primary)",
        "--blok-surface-bg" to "var(--blok-elevated)",
        "--blok-surface-fg" to "var(--blok-ink-primary)",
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
    applyStyleModifier(modifier, attrs, styles)

    addNode(
        PrimitiveElementNode(
            id = nodeId,
            tag = "div",
            role = "region",
            classes = listOf("blok-popover"),
            staticAttrs = attrs,
            inlineStyles = styles,
            open = handle.isOpen,
            onClose = { handle.onClose() },
            surfaceContext = popoverSurface,
            boundHandleId = handle.id,
            accessibleLabel = label,
            modifier = modifier,
            children = buildChildNodes(popoverSurface, content),
        ),
    )
    recordBoundHandle(handle.id, nodeId)
    return Bound(handle.id)
}

/**
 * Native `<details><summary>...</summary>...</details>` progressive disclosure primitive.
 *
 * @param id Stable node identifier.
 * @param summary Non-blank summary trigger text.
 * @param initiallyOpen Whether the `<details>` element starts expanded.
 * @param modifier Token-governed [StyleModifier] overrides.
 * @param content Child topology builder rendered inside the expanded disclosure body.
 * @throws IllegalArgumentException if [summary] is blank.
 */
fun TopologyScope.disclosure(
    id: String,
    summary: String,
    initiallyOpen: Boolean = false,
    modifier: StyleModifier = StyleModifier.Empty,
    content: TopologyScope.() -> Unit,
) {
    require(summary.isNotBlank()) { "disclosure '$id' must have a non-blank summary" }
    val attrs = linkedMapOf<String, String>()
    if (initiallyOpen) {
        attrs["open"] = ""
    }
    val styles = linkedMapOf<String, String>()
    applyStyleModifier(modifier, attrs, styles)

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
        text = constSignal(summary),
        surfaceContext = surfaceContext,
        accessibleLabel = summary,
    )

    addNode(
        PrimitiveElementNode(
            id = NodeId(id),
            tag = "details",
            staticAttrs = attrs,
            inlineStyles = styles,
            surfaceContext = surfaceContext,
            modifier = modifier,
            children = listOf(summaryNode) + buildChildNodes(surfaceContext, content),
        ),
    )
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
 * @param renderItem Child topology builder invoked per item with its stable key, reactive item signal, and typed contract.
 * @return [Bound] receipt confirming [handle] was bound to the topology.
 */
fun <T, ItemC : BlokContract> TopologyScope.keyed(
    id: String,
    handle: ListHandle<T, ItemC>,
    layout: LayoutKind = LayoutKind.Stack,
    emptyText: String = "No items.",
    renderItem: TopologyScope.(key: String, item: Signal<T>, itemContract: ItemC) -> Unit,
): Bound<ListHandle<T, ItemC>> {
    val nodeId = NodeId(id)
    val capturedSurface = this.surfaceContext
    val capturedGuardFactory = this.activeGuardFactory()

    fun buildItemScoped(key: String, itemSignal: Signal<T>): KeyedItemAuditResult {
        val itemContract = handle.resolveItemContract(
            key = key,
            item = itemSignal,
            fallbackGuardFactory = capturedGuardFactory,
        )
        val itemScope = TopologyScope(
            id = "$id.item.$key",
            theme = theme,
            contract = itemContract,
            projectionId = projectionId,
            title = title,
            themeMode = themeMode,
            initialSurfaceContext = capturedSurface,
            guardFactory = capturedGuardFactory,
            sharedBoundHandles = linkedMapOf(),
            sharedMountedContractScopes = mutableListOf(),
        )
        itemScope.renderItem(key, itemSignal, itemContract)
        val built = itemScope.buildDocument().children
        val rootNode = built.singleOrNull() ?: PrimitiveElementNode(
            id = NodeId("$id.item.$key"),
            tag = "div",
            inlineStyles = mapOf(
                "display" to "flex",
                "flex-direction" to "column",
                "gap" to Space.Xs.cssValue,
                "min-inline-size" to "0",
            ),
            surfaceContext = capturedSurface,
            children = built,
        )
        return KeyedItemAuditResult(
            rootNode = rootNode,
            itemContract = itemContract,
            boundHandles = itemScope.boundHandlesSnapshot(),
            mountedScopes = itemScope.mountedContractScopesSnapshot(),
        )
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
        ),
    )
    recordBoundHandle(handle.id, nodeId)
    return Bound(handle.id)
}

private fun TopologyScope.buildFieldHintNode(
    hintId: String,
    hintText: String,
): PrimitiveElementNode = PrimitiveElementNode(
    id = NodeId(hintId),
    tag = "span",
    classes = listOf("blok-field-hint"),
    staticAttrs = mapOf("id" to hintId),
    text = constSignal(hintText),
    surfaceContext = surfaceContext,
    contrastTier = ApcaContrastTier.UiControlOrHeading,
)

private fun TopologyScope.buildFieldErrorNode(
    errorId: String,
    errorSignal: Signal<String?>,
): PrimitiveElementNode = PrimitiveElementNode(
    id = NodeId(errorId),
    tag = "span",
    role = "alert",
    classes = listOf("blok-field-error"),
    staticAttrs = mapOf("id" to errorId),
    dynamicAttrs = mapOf(
        "hidden" to errorSignal.mapSignal { if (it.isNullOrBlank()) "" else null },
    ),
    text = errorSignal.mapSignal { it ?: "" },
    surfaceContext = surfaceContext,
    contrastTier = ApcaContrastTier.UiControlOrHeading,
)

private fun describedBySignal(
    hintId: String?,
    errorId: String?,
    errorSignal: Signal<String?>?,
): Signal<String?> {
    if (errorSignal == null || errorId == null) {
        return constSignal(hintId)
    }
    return errorSignal.mapSignal { err ->
        val parts = buildList {
            if (hintId != null) add(hintId)
            if (!err.isNullOrBlank()) add(errorId)
        }
        parts.takeIf { it.isNotEmpty() }?.joinToString(" ")
    }
}

private fun cssAnchorIdent(anchorId: String): String {
    val sanitized = buildString(anchorId.length) {
        for (ch in anchorId.trim()) {
            append(if (ch.isLetterOrDigit() || ch == '-' || ch == '_') ch else '-')
        }
    }.trim('-').ifEmpty { "default" }
    return "--blok-anchor-$sanitized"
}

private fun formatNumericValue(value: Double): String {
    val asLong = value.toLong()
    return if (value == asLong.toDouble()) asLong.toString() else value.toString()
}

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
    enabled != null && pending == null -> enabled.mapSignal { !it }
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
