package dev.blok.topology

import dev.blok.BlokInternal
import dev.blok.chronicle.Computed
import dev.blok.chronicle.NodeId
import dev.blok.chronicle.ReadScope
import dev.blok.chronicle.Signal
import dev.blok.chronicle.SimulationVerdict
import dev.blok.contract.HandleId
import dev.blok.contract.SelectedFileMeta
import dev.blok.style.ApcaContrastTier
import dev.blok.style.StyleModifier
import dev.blok.style.SurfaceContext

/**
 * Low-level semantic HTML primitive IR node emitted by `:blok-primitives` and audited
 * directly by [dev.blok.spec.SemanticAuditor].
 *
 * Applications should construct UI via `:blok-primitives` and `:blok-components` DSL functions
 * rather than instantiating IR nodes directly.
 *
 * @property id Stable hierarchical [NodeId] uniquely identifying this element in the topology.
 * @property tag HTML element tag name (e.g., `"div"`, `"button"`, `"input"`, `"dialog"`).
 * @property role Optional explicit WAI-ARIA `role` attribute.
 * @property classes CSS class names attached to the element.
 * @property staticAttrs Immutable HTML attributes rendered once during mount/SSR.
 * @property dynamicAttrs Reactive HTML attributes patched surgically on [dev.blok.chronicle.Chronicle] updates;
 *   a `null` signal value removes the attribute.
 * @property inlineStyles Static inline CSS declarations emitted by token-checked layout primitives.
 * @property dynamicStyles Reactive inline CSS declarations; a `null` signal value removes the property.
 * @property text Optional reactive text content bound to this element.
 * @property inputValue Optional reactive `value` property for form controls.
 * @property checked Optional reactive `checked` property for checkboxes/radio inputs.
 * @property indeterminate Optional reactive `indeterminate` DOM property for mixed-state checkboxes
 *   (for example, a "Select All" checkbox in `checkboxGroup`).
 * @property disabled Optional reactive disabled state (`disabled` / `aria-disabled`).
 * @property open Optional reactive open state for `<dialog>`, `<details>`, or popovers.
 * @property guard Optional reactive [SimulationVerdict] from `SimulatedGuard` that automatically
 *   synchronizes enabled/blocked state and explanatory hints with domain invariants.
 * @property showGuardHint When `true` and [guard] is attached, renderers emit an inline
 *   `.blok-guard-hint` element displaying the blocked invariant reason alongside the control or form.
 * @property onClick Optional click/activation event callback.
 * @property onInput Optional input event callback receiving the current string value.
 * @property onChange Optional change/commit event callback receiving the committed string value.
 * @property onClose Optional close callback for native `<dialog>` or popover dismissal.
 * @property onSubmit Optional form submission callback wired to `<form>` `submit` events.
 * @property onCheckedChange Optional boolean toggle callback wired to `<input type="checkbox">` `change` events.
 * @property onFilesSelected Optional file selection callback receiving extracted [SelectedFileMeta] descriptors
 *   from `<input type="file">` `change` or drag-and-drop `drop` events.
 * @property interceptSpaNavigation When `true` on an `<a href>` element with [onClick], browser mounts
 *   intercept unmodified primary left-clicks (`!metaKey && !ctrlKey && !shiftKey && !altKey && button == 0`)
 *   for SPA routing while preserving Cmd/Ctrl+click, middle-click, and SSR crawlability.
 * @property surfaceContext Resolved OKLCH [SurfaceContext] active at this node for contrast auditing.
 * @property dynamicSurfaceContext Optional reactive [Signal] of [SurfaceContext] when surface tone or theme mode is dynamic.
 * @property boundHandleId Optional [HandleId] recording which [dev.blok.contract.BlokContract] handle
 *   this interactive control binds for bijective accounting.
 * @property interactive Whether this node represents a user-interactive control subject to
 *   touch-target and contract-binding audits.
 * @property accessibleLabel Optional explicit accessible name used by [dev.blok.spec.SemanticAuditor].
 * @property modifier Token-governed [StyleModifier] applied to this element.
 * @property children Ordered child [SemanticNode]s contained within this element.
 * @property contrastTier Optional explicit [ApcaContrastTier] guiding font-size-aware APCA
 *   contrast enforcement in [dev.blok.spec.SemanticAuditor]. When `null`, the auditor infers
 *   the tier from [tag], interactivity, and text presence.
 * @property readOnly Optional reactive `readonly` state for form inputs and textareas.
 * @property onEnter Optional callback dispatched when the user presses `Enter` inside a text input
 *   (preventing default form submission and stopping event propagation).
 * @property ignoreNestedInteractiveClicks When `true`, clicks whose event target lies inside a
 *   nested interactive element (`button`, `a`, `input`, `select`, `textarea`, `label`, `[role="button"]`,
 *   etc.) are ignored by this element's [onClick] handler so nested card actions never bubble.
 * @property activateOnEnterOrSpace When `true`, pressing `Enter` or `Space` while this element has
 *   focus invokes [onClick] (used for keyboard-accessible clickable surfaces/cards).
 * @property minTargetPx Optional explicit minimum interactive target size in CSS pixels audited by
 *   [dev.blok.spec.SemanticAuditor] instead of the theme's default `TargetDensity` (for compact
 *   WCAG-compliant `>= 24px` icon/swatch targets).
 * @property secondaryBoundHandleIds Optional additional contract [HandleId]s satisfied by this
 *   element (for example, an `onEnterAction` handle bound alongside a `TextFieldHandle`).
 * @property dynamicModifier Optional reactive [Signal] of [StyleModifier] layered on top of [modifier],
 *   dynamically injecting scoped rules and updating `data-blok-s` in place.
 */
@BlokInternal
data class PrimitiveElementNode(
    override val id: NodeId,
    val tag: String,
    val role: String? = null,
    val classes: List<String> = emptyList(),
    val staticAttrs: Map<String, String> = emptyMap(),
    val dynamicAttrs: Map<String, Signal<String?>> = emptyMap(),
    val inlineStyles: Map<String, String> = emptyMap(),
    val dynamicStyles: Map<String, Signal<String?>> = emptyMap(),
    val text: Signal<String>? = null,
    val inputValue: Signal<String>? = null,
    val checked: Signal<Boolean>? = null,
    val disabled: Signal<Boolean>? = null,
    val open: Signal<Boolean>? = null,
    val guard: Computed<SimulationVerdict>? = null,
    val showGuardHint: Boolean = false,
    val onClick: (() -> Any)? = null,
    val onInput: ((String) -> Any)? = null,
    val onChange: ((String) -> Any)? = null,
    val onClose: (() -> Any)? = null,
    val surfaceContext: SurfaceContext? = null,
    val boundHandleId: HandleId? = null,
    val interactive: Boolean = false,
    val accessibleLabel: String? = null,
    val modifier: StyleModifier = StyleModifier.Empty,
    val children: List<SemanticNode> = emptyList(),
    val contrastTier: ApcaContrastTier? = null,
    val indeterminate: Signal<Boolean>? = null,
    val onSubmit: (() -> Any)? = null,
    val onCheckedChange: ((Boolean) -> Any)? = null,
    val onFilesSelected: ((List<SelectedFileMeta>) -> Any)? = null,
    val interceptSpaNavigation: Boolean = false,
    val dynamicSurfaceContext: Signal<SurfaceContext>? = null,
    val readOnly: Signal<Boolean>? = null,
    val onEnter: (() -> Any)? = null,
    val ignoreNestedInteractiveClicks: Boolean = false,
    val activateOnEnterOrSpace: Boolean = false,
    val minTargetPx: Int? = null,
    val secondaryBoundHandleIds: List<HandleId> = emptyList(),
    val dynamicModifier: Signal<StyleModifier>? = null,
) : SemanticNode

/**
 * Typed SVG shape IR descriptor rendered inside an [SvgNode].
 *
 * @property tag SVG element tag name (e.g., `"path"`, `"circle"`, `"rect"`, `"g"`, `"text"`).
 * @property staticAttrs Static SVG presentation and geometry attributes.
 * @property dynamicAttrs Reactive SVG attributes updated surgically on signal changes.
 * @property text Optional reactive text content (e.g., for `<text>` or `<title>` elements).
 * @property children Nested child [SvgShapeNode] descriptors (e.g., inside a `<g>` group).
 */
@BlokInternal
data class SvgShapeNode(
    val tag: String,
    val staticAttrs: Map<String, String> = emptyMap(),
    val dynamicAttrs: Map<String, Signal<String?>> = emptyMap(),
    val text: Signal<String>? = null,
    val children: List<SvgShapeNode> = emptyList(),
)

/**
 * Typed SVG container IR node carrying an explicit `viewBox`, optional accessible label,
 * and structured [SvgShapeNode] children.
 *
 * @property id Stable hierarchical [NodeId] for this `<svg>` element.
 * @property viewBox Required SVG `viewBox` attribute string (e.g., `"0 0 24 24"`).
 * @property accessibleLabel Optional accessible name (`aria-label`); when `null`, the SVG is
 *   treated as decorative (`aria-hidden="true"`).
 * @property dynamicAccessibleLabel Optional reactive `aria-label` signal for `<svg>`.
 * @property classes CSS class names attached to the `<svg>` element.
 * @property inlineStyles Static inline CSS declarations.
 * @property shapes Structured [SvgShapeNode] geometry rendered inside the SVG namespace.
 * @property surfaceContext Resolved OKLCH [SurfaceContext] active at this node.
 * @property modifier Token-governed [StyleModifier] applied to the `<svg>` container.
 * @property children Optional nested semantic children (e.g., `<foreignObject>` content).
 * @property dynamicModifier Optional reactive [Signal] of [StyleModifier] layered on top of [modifier].
 */
@BlokInternal
data class SvgNode(
    override val id: NodeId,
    val viewBox: String,
    val accessibleLabel: String? = null,
    val classes: List<String> = emptyList(),
    val inlineStyles: Map<String, String> = emptyMap(),
    val shapes: List<SvgShapeNode> = emptyList(),
    val surfaceContext: SurfaceContext? = null,
    val modifier: StyleModifier = StyleModifier.Empty,
    val children: List<SemanticNode> = emptyList(),
    val dynamicAccessibleLabel: Signal<String?>? = null,
    val dynamicModifier: Signal<StyleModifier>? = null,
) : SemanticNode

/**
 * Surgical reactive binding attached to a `data-blok-slot` element inside a [RawHtmlNode].
 *
 * Emitted by `:blok-kotlinx-html` and `:blok-markup` and hydrated in place by `:blok-runtime`.
 */
@BlokInternal
sealed interface RawHtmlBinding {
    /**
     * Slot identifier matching the target element's `data-blok-slot` attribute inside the raw HTML.
     */
    val slotKey: String

    /**
     * Binds a reactive [Signal] string to the target slot's text content.
     *
     * @property slotKey Target `data-blok-slot` identifier.
     * @property text Reactive text signal rendered into the slot.
     */
    @BlokInternal
    data class TextBinding(
        override val slotKey: String,
        val text: Signal<String>,
    ) : RawHtmlBinding

    /**
     * Binds a reactive nullable [Signal] string to an HTML attribute on the target slot.
     *
     * @property slotKey Target `data-blok-slot` identifier.
     * @property attrName HTML attribute name to set or remove when the signal emits `null`.
     * @property value Reactive attribute value signal.
     */
    @BlokInternal
    data class AttrBinding(
        override val slotKey: String,
        val attrName: String,
        val value: Signal<String?>,
    ) : RawHtmlBinding

    /**
     * Toggles a CSS class on the target slot whenever [active] changes.
     *
     * @property slotKey Target `data-blok-slot` identifier.
     * @property className CSS class name to add or remove.
     * @property active Reactive boolean controlling class presence.
     */
    @BlokInternal
    data class ClassToggleBinding(
        override val slotKey: String,
        val className: String,
        val active: Signal<Boolean>,
    ) : RawHtmlBinding

    /**
     * Binds a click/activation action trigger, optional [guard], [enabled], and [pending] signals
     * to the target slot.
     *
     * @property slotKey Target `data-blok-slot` identifier.
     * @property handleId Optional contract [HandleId] associated with this action.
     * @property onTrigger Callback invoked when the slot element is activated.
     * @property enabled Optional reactive enabled signal synced to `aria-disabled` state.
     * @property guard Optional reactive [Computed] [SimulationVerdict] from `SimulatedGuard`.
     * @property pending Optional reactive in-flight async signal synced to `aria-busy` and `aria-disabled`.
     * @property showGuardHint Whether to surface an inline `.blok-guard-hint` when [guard] is blocked.
     */
    @BlokInternal
    data class ActionBinding(
        override val slotKey: String,
        val handleId: HandleId? = null,
        val onTrigger: () -> Any,
        val enabled: Signal<Boolean>? = null,
        val guard: Computed<SimulationVerdict>? = null,
        val pending: Signal<Boolean>? = null,
        val showGuardHint: Boolean = true,
    ) : RawHtmlBinding

    /**
     * Binds a two-way text/value input control on the target slot.
     *
     * @property slotKey Target `data-blok-slot` identifier.
     * @property handleId Optional contract [HandleId] associated with this input.
     * @property value Reactive string value synchronized to the input element.
     * @property onInput Callback invoked with the updated string on user input.
     * @property enabled Optional reactive enabled signal synced to disabled state.
     */
    @BlokInternal
    data class InputBinding(
        override val slotKey: String,
        val handleId: HandleId? = null,
        val value: Signal<String>,
        val onInput: (String) -> Any,
        val enabled: Signal<Boolean>? = null,
    ) : RawHtmlBinding

    /**
     * Binds a discrete choice option button/control on the target slot.
     *
     * @param T Type of the selectable option value.
     * @property slotKey Target `data-blok-slot` identifier.
     * @property handleId Optional contract [HandleId] associated with this choice group.
     * @property selected Reactive signal holding the currently selected choice value.
     * @property value Concrete option value represented by this slot element.
     * @property onSelect Callback invoked with [value] when the user selects this option.
     * @property enabled Optional reactive enabled signal synced to disabled state.
     */
    @BlokInternal
    data class ChoiceBinding<T>(
        override val slotKey: String,
        val handleId: HandleId? = null,
        val selected: Signal<T>,
        val value: T,
        val onSelect: (T) -> Any,
        val enabled: Signal<Boolean>? = null,
    ) : RawHtmlBinding
}

/**
 * Escape-hatch raw HTML / `kotlinx.html` markup projection IR node with slot-targeted reactive
 * [RawHtmlBinding]s and contract handle tracking.
 *
 * @property id Stable hierarchical [NodeId] for the wrapper container.
 * @property html Pre-rendered HTML fragment containing `data-blok-slot` anchor attributes.
 * @property bindings Reactive [RawHtmlBinding]s wired onto matching slots during mount/hydration.
 * @property surfaceContext Resolved OKLCH [SurfaceContext] active at this node.
 * @property boundHandleIds Contract [HandleId]s satisfied by interactive bindings inside this fragment.
 * @property classes CSS class names attached to the wrapper container.
 * @property inlineStyles Static inline CSS declarations applied to the wrapper container.
 * @property modifier Token-governed [StyleModifier] applied to the wrapper container.
 * @property children Optional nested [SemanticNode] children.
 * @property renderHtml Optional SSR re-render callback evaluated inside a [ReadScope] by `HtmlRenderer`
 *   to emit fresh `TagConsumer` HTML directly from current signal values without regex string mutation.
 * @property dynamicModifier Optional reactive [Signal] of [StyleModifier] layered on top of [modifier].
 */
@BlokInternal
data class RawHtmlNode(
    override val id: NodeId,
    val html: String,
    val bindings: List<RawHtmlBinding> = emptyList(),
    val surfaceContext: SurfaceContext? = null,
    val boundHandleIds: List<HandleId> = emptyList(),
    val classes: List<String> = emptyList(),
    val inlineStyles: Map<String, String> = emptyMap(),
    val modifier: StyleModifier = StyleModifier.Empty,
    val children: List<SemanticNode> = emptyList(),
    val renderHtml: (ReadScope.() -> String)? = null,
    val dynamicModifier: Signal<StyleModifier>? = null,
) : SemanticNode
