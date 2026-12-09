package dev.blok.components.builder

import dev.blok.chronicle.Signal
import dev.blok.chronicle.asSignal
import dev.blok.contract.ActionHandle
import dev.blok.contract.Bound
import dev.blok.primitives.ButtonVariant
import dev.blok.primitives.button
import dev.blok.primitives.row
import dev.blok.style.FlexAlign
import dev.blok.style.FlexJustify
import dev.blok.style.LengthToken
import dev.blok.style.Space
import dev.blok.style.StyleModifier
import dev.blok.topology.TopologyScope

/**
 * Validated descriptor for a contract-bound action button passed to multi-action components
 * (such as `bottomActionBar` and `commandBar`).
 *
 * Making action configuration a first-class descriptor eliminates unpaired `(action, label)`
 * nullable arguments and guarantees non-blank labels by construction.
 *
 * @param I Covariant intent type dispatched when the action button is activated.
 * @property handle Contract [ActionHandle] bound to the rendered [button].
 * @property label Reactive non-blank visible button label signal.
 * @property variant Optional reactive [ButtonVariant] override; when `null`, container helpers
 *   default the first action to [ButtonVariant.Primary] and subsequent actions to [ButtonVariant.Secondary].
 * @property accessibleLabel Optional reactive `aria-label` overriding the visible button text.
 * @property id Optional non-blank node ID suffix (defaults to index-based `"action.<index>"`).
 * @throws IllegalArgumentException if [label] is constant and blank, or if [id] is non-null and blank.
 */
data class ActionSpec<out I : Any>(
    val handle: ActionHandle<I>,
    val label: Signal<String>,
    val variant: Signal<ButtonVariant>? = null,
    val accessibleLabel: Signal<String>? = null,
    val id: String? = null,
) {
    init {
        requireNonBlankIfConstant(label) { "ActionSpec label must not be blank" }
        if (id != null) {
            require(id.isNotBlank()) { "ActionSpec id must not be blank" }
        }
    }
}

/**
 * Renders a single [ActionSpec] as a Handle-First [button] inside this [TopologyScope].
 *
 * @param I Intent type dispatched by [spec].
 * @param id Stable node identifier for the button.
 * @param spec [ActionSpec] configuring the handle, label, variant, and accessible label.
 * @param defaultVariant Fallback [ButtonVariant] used when [ActionSpec.variant] is `null`.
 * @param modifier Token-governed [StyleModifier] applied to the button.
 * @return [Bound] receipt confirming [ActionSpec.handle] was bound.
 */
fun <I : Any> TopologyScope.renderActionSpec(
    id: String,
    spec: ActionSpec<I>,
    defaultVariant: ButtonVariant = ButtonVariant.Secondary,
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<ActionHandle<I>> = button(
    id = id,
    handle = spec.handle,
    label = spec.label,
    variant = spec.variant ?: defaultVariant.asSignal,
    modifier = modifier,
    accessibleLabel = spec.accessibleLabel,
)

/**
 * Renders an ordered wrapping [row] of [ActionSpec] buttons.
 *
 * When an [ActionSpec] leaves [ActionSpec.variant] as `null`, the first action (`index == 0`)
 * defaults to [ButtonVariant.Primary] and subsequent actions default to [ButtonVariant.Secondary].
 *
 * @param I Intent type dispatched by [actions].
 * @param id Stable node identifier for the row container.
 * @param actions Non-empty list of [ActionSpec] descriptors to render.
 * @param itemIdPrefix Prefix used to form button IDs (`"$itemIdPrefix.<id-or-index>"`).
 * @param gap Spacing token between buttons.
 * @param justify Main-axis distribution of the button row.
 * @param modifier Token-governed [StyleModifier] applied to the row.
 * @param buttonModifier Token-governed [StyleModifier] applied to each rendered button.
 */
fun <I : Any> TopologyScope.actionButtonRow(
    id: String,
    actions: List<ActionSpec<I>>,
    itemIdPrefix: String = id.substringBeforeLast('.'),
    gap: LengthToken = Space.Sm,
    justify: FlexJustify = FlexJustify.End,
    modifier: StyleModifier = StyleModifier.Empty,
    buttonModifier: StyleModifier = StyleModifier.Empty,
) {
    row(
        id = id,
        gap = gap,
        align = FlexAlign.Center,
        justify = justify,
        wrap = true,
        modifier = modifier,
    ) {
        actions.forEachIndexed { index, spec ->
            val defaultVariant = if (index == 0) ButtonVariant.Primary else ButtonVariant.Secondary
            val btnId = if (spec.id != null) "$itemIdPrefix.${spec.id}" else "$itemIdPrefix.action.$index"
            renderActionSpec(
                id = btnId,
                spec = spec,
                defaultVariant = defaultVariant,
                modifier = buttonModifier,
            )
        }
    }
}
