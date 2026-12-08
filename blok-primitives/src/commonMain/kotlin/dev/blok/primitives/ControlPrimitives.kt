@file:OptIn(BlokInternal::class)

package dev.blok.primitives

import dev.blok.BlokInternal
import dev.blok.chronicle.NodeId
import dev.blok.chronicle.ReadScope
import dev.blok.chronicle.Signal
import dev.blok.chronicle.constSignal
import dev.blok.contract.ActionHandle
import dev.blok.contract.BlokContract
import dev.blok.contract.Bound
import dev.blok.contract.ChoiceHandle
import dev.blok.contract.ListHandle
import dev.blok.contract.OverlayHandle
import dev.blok.contract.RangeFieldHandle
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
): Bound<ActionHandle<I>> = button(
    id = id,
    handle = handle,
    label = constSignal(label),
    variant = variant,
    modifier = modifier,
    guarded = guarded,
    accessibleLabel = accessibleLabel,
)

/**
 * Handle-First semantic `<label>` + `<input>` field bound to a [TextFieldHandle].
 * Records the binding on [TopologyScope] and returns a [Bound] receipt.
 *
 * @param I Intent type produced by [handle].
 * @param id Stable node identifier used as the `<input>` ID and `for` association.
 * @param handle Contract [TextFieldHandle] bound by this input.
 * @param label Non-blank human-readable field label.
 * @param placeholder Optional placeholder hint.
 * @param inputType HTML input type (`text`, `search`, `email`, `url`, etc.).
 * @param modifier Token-governed [StyleModifier] overrides applied to the field container.
 * @return [Bound] receipt confirming [handle] was bound to the topology.
 * @throws IllegalArgumentException if [label] is blank.
 */
fun <I : Any> TopologyScope.textInput(
    id: String,
    handle: TextFieldHandle<I>,
    label: String,
    placeholder: String = "",
    inputType: String = "text",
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

    val inputAttrs = linkedMapOf(
        "id" to id,
        "type" to inputType,
    )
    if (placeholder.isNotEmpty()) {
        inputAttrs["placeholder"] = placeholder
    }

    val labelNode = PrimitiveElementNode(
        id = NodeId("$id.label"),
        tag = "label",
        classes = listOf("blok-label"),
        staticAttrs = mapOf("for" to id),
        text = constSignal(label),
        surfaceContext = surfaceContext,
    )

    val inputNode = PrimitiveElementNode(
        id = inputNodeId,
        tag = "input",
        classes = listOf("blok-prim-input"),
        staticAttrs = inputAttrs,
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

    addNode(
        PrimitiveElementNode(
            id = NodeId("$id.field"),
            tag = "div",
            classes = listOf("blok-field"),
            staticAttrs = fieldAttrs,
            inlineStyles = fieldStyles,
            surfaceContext = surfaceContext,
            modifier = modifier,
            children = listOf(labelNode, inputNode),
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
 * Applies [SurfaceLayer.Popover] surface context, wires `open` and `onClose`, records
 * the binding on [TopologyScope], and returns a [Bound] receipt.
 *
 * @param I Intent type produced by [handle].
 * @param id Stable node identifier.
 * @param handle Contract [OverlayHandle] controlling open/close state.
 * @param label Non-blank accessible popover region label.
 * @param modifier Token-governed [StyleModifier] overrides.
 * @param content Child topology builder executing in the popover [dev.blok.style.SurfaceContext].
 * @return [Bound] receipt confirming [handle] was bound to the topology.
 * @throws IllegalArgumentException if [label] is blank.
 */
fun <I : Any> TopologyScope.popover(
    id: String,
    handle: OverlayHandle<I>,
    label: String,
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
