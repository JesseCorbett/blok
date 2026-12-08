package dev.blok.contract

import dev.blok.BlokInternal
import dev.blok.chronicle.Signal
import kotlin.jvm.JvmInline

/**
 * Unique non-blank identifier for a [ContractHandle] declared inside a [BlokContract].
 *
 * @property value Non-blank handle key (for example, `"deploy"` or `"quota.slider"`).
 * @throws IllegalArgumentException if [value] is blank.
 */
@JvmInline
value class HandleId(val value: String) {
    init {
        require(value.isNotBlank()) { "HandleId must not be blank" }
    }
}

/**
 * Identifier selecting a named UI projection (layout/presentation variant) over a shared [BlokContract].
 *
 * @property value Non-blank projection name (for example, `"desktop"`, `"mobile"`, or `"markup"`).
 * @throws IllegalArgumentException if [value] is blank.
 */
@JvmInline
value class ProjectionId(val value: String) {
    init {
        require(value.isNotBlank()) { "ProjectionId must not be blank" }
    }

    /** Built-in canonical projection identifiers. */
    companion object {
        /** Fallback projection used when no viewport- or medium-specific projection is selected. */
        val Default = ProjectionId("default")

        /** Full-width desktop projection. */
        val Desktop = ProjectionId("desktop")

        /** Compact touch-first mobile projection. */
        val Mobile = ProjectionId("mobile")

        /** Declarative `<blok-*>` markup template projection. */
        val Markup = ProjectionId("markup")
    }
}

/**
 * Zero-cost compile-time receipt confirming that a [ContractHandle] of type [H]
 * has been bound in the active topology projection.
 *
 * @param H The specific [ContractHandle] subtype that was bound.
 * @property handleId Identifier of the bound handle.
 */
@JvmInline
value class Bound<H : ContractHandle>(val handleId: HandleId)

/**
 * Typed semantic interaction or readout capability exposed by a [BlokContract]
 * so multiple UI projections (Desktop, Mobile, Markup, etc.) can bind against a shared
 * invariant-verified interface.
 */
sealed interface ContractHandle {
    /** Unique identifier of this handle within its declaring [BlokContract]. */
    val id: HandleId

    /**
     * When `true`, every UI projection over the contract must bind this handle; omitting it
     * fails bijective contract verification in `SemanticAuditor`.
     */
    val required: Boolean

    /** Human-readable description of the handle's purpose for audits, HUDs, and agent inspection. */
    val description: String

    /**
     * Internal flag indicating whether a single projection is permitted to bind this handle
     * to more than one UI node (for example, displaying the same [ReadoutHandle] in multiple places).
     */
    @BlokInternal
    val allowMultipleBindings: Boolean get() = false
}

/**
 * Contract handle representing a discrete triggerable command (such as a button or menu item).
 *
 * @param I Intent type dispatched when the action is invoked.
 * @property id Unique handle identifier within the owning [BlokContract].
 * @property intent Factory producing the intent to dispatch on activation.
 * @property enabled Optional reactive signal controlling whether the action is currently permitted
 *   (typically derived from a simulated guard via [dev.blok.chronicle.Chronicle.dryRun]).
 * @property pending Optional reactive signal indicating that an async effect triggered by this action is in flight.
 * @property required Whether every projection must bind this handle.
 * @property description Human-readable description of this action.
 */
class ActionHandle<I : Any>(
    override val id: HandleId,
    val intent: () -> I,
    val enabled: Signal<Boolean>? = null,
    val pending: Signal<Boolean>? = null,
    override val required: Boolean = true,
    override val description: String = "",
) : ContractHandle

/**
 * Contract handle representing a single- or multi-line text input field.
 *
 * @param I Intent type dispatched when the user edits the text value.
 * @property id Unique handle identifier within the owning [BlokContract].
 * @property value Reactive signal holding the current text value.
 * @property onInput Factory converting the updated string into an intent to dispatch.
 * @property enabled Optional reactive signal controlling whether the field is editable.
 * @property required Whether every projection must bind this handle.
 * @property description Human-readable description of this text field.
 */
class TextFieldHandle<I : Any>(
    override val id: HandleId,
    val value: Signal<String>,
    val onInput: (String) -> I,
    val enabled: Signal<Boolean>? = null,
    override val required: Boolean = true,
    override val description: String = "",
) : ContractHandle

/**
 * Contract handle representing a bounded integer range control (such as a slider).
 *
 * @param I Intent type dispatched when the range value changes.
 * @property id Unique handle identifier within the owning [BlokContract].
 * @property value Reactive signal holding the current integer value.
 * @property min Inclusive minimum allowed value.
 * @property max Inclusive maximum allowed value.
 * @property step Discrete step increment between adjacent values.
 * @property onChange Factory converting the newly selected integer into an intent to dispatch.
 * @property enabled Optional reactive signal controlling whether the range input is interactive.
 * @property required Whether every projection must bind this handle.
 * @property description Human-readable description of this range field.
 */
class RangeFieldHandle<I : Any>(
    override val id: HandleId,
    val value: Signal<Int>,
    val min: Int,
    val max: Int,
    val step: Int = 1,
    val onChange: (Int) -> I,
    val enabled: Signal<Boolean>? = null,
    override val required: Boolean = true,
    override val description: String = "",
) : ContractHandle

/**
 * Single selectable option presented by a [ChoiceHandle].
 *
 * @param T Domain value type represented by this option.
 * @property value Domain value passed to [ChoiceHandle.onSelect] when chosen.
 * @property label Human-readable label rendered to the user.
 * @property key Stable string key identifying this option in DOM attributes and serialization.
 */
data class ChoiceHandleOption<T>(
    val value: T,
    val label: String,
    val key: String = value.toString(),
)

/**
 * Contract handle representing a single-selection choice among a finite list of options
 * (for example, segmented controls, radio groups, or tabs).
 *
 * @param T Domain value type of the selectable options.
 * @param I Intent type dispatched when the selection changes.
 * @property id Unique handle identifier within the owning [BlokContract].
 * @property selected Reactive signal holding the currently selected option value.
 * @property options Ordered list of available [ChoiceHandleOption]s.
 * @property onSelect Factory converting the chosen domain value into an intent to dispatch.
 * @property enabled Optional reactive signal controlling whether selection changes are permitted.
 * @property required Whether every projection must bind this handle.
 * @property description Human-readable description of this choice group.
 */
class ChoiceHandle<T, I : Any>(
    override val id: HandleId,
    val selected: Signal<T>,
    val options: List<ChoiceHandleOption<T>>,
    val onSelect: (T) -> I,
    val enabled: Signal<Boolean>? = null,
    override val required: Boolean = true,
    override val description: String = "",
) : ContractHandle

/**
 * Contract handle representing a toggleable overlay surface such as a modal dialog, drawer, or popover.
 *
 * @param I Intent type dispatched when opening or closing the overlay.
 * @property id Unique handle identifier within the owning [BlokContract].
 * @property isOpen Reactive signal indicating whether the overlay is currently open.
 * @property onClose Factory producing the intent to dismiss the overlay.
 * @property onOpen Optional factory producing the intent to open the overlay.
 * @property modal When `true`, the overlay behaves as a modal dialog trapping focus and dimming the backdrop.
 * @property required Whether every projection must bind this handle.
 * @property description Human-readable description of this overlay.
 */
class OverlayHandle<I : Any>(
    override val id: HandleId,
    val isOpen: Signal<Boolean>,
    val onClose: () -> I,
    val onOpen: (() -> I)? = null,
    val modal: Boolean = true,
    override val required: Boolean = false,
    override val description: String = "",
) : ContractHandle

/**
 * Contract handle representing a read-only reactive data projection displayed in the UI.
 *
 * Unlike interactive handles, a [ReadoutHandle] may be bound in multiple locations within the
 * same projection.
 *
 * @param T Underlying value type exposed by [value].
 * @property id Unique handle identifier within the owning [BlokContract].
 * @property value Reactive signal holding the displayed value.
 * @property formatter Function converting [value] into its display string representation.
 * @property required Whether every projection must bind this handle.
 * @property description Human-readable description of this readout.
 */
class ReadoutHandle<T>(
    override val id: HandleId,
    val value: Signal<T>,
    val formatter: (T) -> String = { it.toString() },
    override val required: Boolean = false,
    override val description: String = "",
) : ContractHandle {
    @BlokInternal
    override val allowMultipleBindings: Boolean = true
}

/**
 * Contract handle representing a dynamically keyed collection of items, each projecting its own
 * nested [BlokContract].
 *
 * @param T Item model type.
 * @param ItemC Nested [BlokContract] subtype instantiated for each item.
 * @property id Unique handle identifier within the owning [BlokContract].
 * @property items Reactive signal producing the ordered list of items.
 * @property keyOf Function extracting a stable unique key for DOM identity preservation (`keyed` / `moveBefore`).
 * @property itemContract Factory creating the scoped [ItemC] contract for a given item.
 * @property required Whether every projection must bind this handle.
 * @property description Human-readable description of this list handle.
 */
class ListHandle<T, ItemC : BlokContract>(
    override val id: HandleId,
    val items: Signal<List<T>>,
    val keyOf: (T) -> String,
    val itemContract: (T) -> ItemC,
    override val required: Boolean = true,
    override val description: String = "",
) : ContractHandle

/**
 * Base class for declarative headless UI contracts. Subclasses register typed [ContractHandle]s
 * in insertion order using the protected builder methods and reject duplicate handle IDs at
 * construction time.
 *
 * Every UI projection over a [BlokContract] is verified bijectively: every required handle must
 * be bound by the projection, and every interactive UI control must bind to a declared handle.
 */
open class BlokContract {
    private val registeredHandles: LinkedHashMap<HandleId, ContractHandle> = linkedMapOf()

    /**
     * Immutable insertion-ordered map of all [ContractHandle]s registered on this contract.
     */
    val handles: Map<HandleId, ContractHandle>
        get() = registeredHandles.toMap()

    /**
     * Registers a [ContractHandle] on this contract and returns it.
     *
     * @param H Specific [ContractHandle] subtype being registered.
     * @param handle Handle instance to register.
     * @return The registered [handle].
     * @throws IllegalArgumentException if another handle with the same [ContractHandle.id] is already registered.
     */
    protected fun <H : ContractHandle> register(handle: H): H {
        require(!registeredHandles.containsKey(handle.id)) {
            "Duplicate contract handle ID '${handle.id.value}'"
        }
        registeredHandles[handle.id] = handle
        return handle
    }

    /**
     * Declares and registers an [ActionHandle] on this contract.
     *
     * @param I Intent type dispatched when the action is triggered.
     * @param id Non-blank handle identifier.
     * @param enabled Optional reactive enabled signal (typically backed by a simulated guard).
     * @param pending Optional reactive signal indicating in-flight async work.
     * @param required Whether every projection must bind this handle.
     * @param description Human-readable description of the action.
     * @param intent Factory producing the intent to dispatch on activation.
     * @return The registered [ActionHandle].
     */
    protected fun <I : Any> action(
        id: String,
        enabled: Signal<Boolean>? = null,
        pending: Signal<Boolean>? = null,
        required: Boolean = true,
        description: String = "",
        intent: () -> I,
    ): ActionHandle<I> = register(
        ActionHandle(
            id = HandleId(id),
            intent = intent,
            enabled = enabled,
            pending = pending,
            required = required,
            description = description,
        ),
    )

    /**
     * Declares and registers a [TextFieldHandle] on this contract.
     *
     * @param I Intent type dispatched when the text input changes.
     * @param id Non-blank handle identifier.
     * @param value Reactive signal holding the current field text.
     * @param enabled Optional reactive enabled signal.
     * @param required Whether every projection must bind this handle.
     * @param description Human-readable description of the text field.
     * @param onInput Factory converting the updated string into an intent.
     * @return The registered [TextFieldHandle].
     */
    protected fun <I : Any> textField(
        id: String,
        value: Signal<String>,
        enabled: Signal<Boolean>? = null,
        required: Boolean = true,
        description: String = "",
        onInput: (String) -> I,
    ): TextFieldHandle<I> = register(
        TextFieldHandle(
            id = HandleId(id),
            value = value,
            onInput = onInput,
            enabled = enabled,
            required = required,
            description = description,
        ),
    )

    /**
     * Declares and registers a [RangeFieldHandle] on this contract.
     *
     * @param I Intent type dispatched when the range value changes.
     * @param id Non-blank handle identifier.
     * @param value Reactive signal holding the current integer value.
     * @param min Inclusive minimum allowed value.
     * @param max Inclusive maximum allowed value.
     * @param step Discrete increment between adjacent values.
     * @param enabled Optional reactive enabled signal.
     * @param required Whether every projection must bind this handle.
     * @param description Human-readable description of the range field.
     * @param onChange Factory converting the new integer value into an intent.
     * @return The registered [RangeFieldHandle].
     */
    protected fun <I : Any> rangeField(
        id: String,
        value: Signal<Int>,
        min: Int,
        max: Int,
        step: Int = 1,
        enabled: Signal<Boolean>? = null,
        required: Boolean = true,
        description: String = "",
        onChange: (Int) -> I,
    ): RangeFieldHandle<I> = register(
        RangeFieldHandle(
            id = HandleId(id),
            value = value,
            min = min,
            max = max,
            step = step,
            onChange = onChange,
            enabled = enabled,
            required = required,
            description = description,
        ),
    )

    /**
     * Declares and registers a [ChoiceHandle] on this contract.
     *
     * @param T Option value type.
     * @param I Intent type dispatched when an option is selected.
     * @param id Non-blank handle identifier.
     * @param selected Reactive signal holding the currently selected value.
     * @param options Ordered list of available [ChoiceHandleOption]s.
     * @param enabled Optional reactive enabled signal.
     * @param required Whether every projection must bind this handle.
     * @param description Human-readable description of the choice group.
     * @param onSelect Factory converting the selected option value into an intent.
     * @return The registered [ChoiceHandle].
     */
    protected fun <T, I : Any> choice(
        id: String,
        selected: Signal<T>,
        options: List<ChoiceHandleOption<T>>,
        enabled: Signal<Boolean>? = null,
        required: Boolean = true,
        description: String = "",
        onSelect: (T) -> I,
    ): ChoiceHandle<T, I> = register(
        ChoiceHandle(
            id = HandleId(id),
            selected = selected,
            options = options,
            onSelect = onSelect,
            enabled = enabled,
            required = required,
            description = description,
        ),
    )

    /**
     * Declares and registers an [OverlayHandle] on this contract.
     *
     * @param I Intent type dispatched when opening or dismissing the overlay.
     * @param id Non-blank handle identifier.
     * @param isOpen Reactive signal controlling whether the overlay is open.
     * @param onOpen Optional factory producing the intent to open the overlay.
     * @param modal Whether the overlay should render as a modal dialog.
     * @param required Whether every projection must bind this handle.
     * @param description Human-readable description of the overlay.
     * @param onClose Factory producing the intent to close the overlay.
     * @return The registered [OverlayHandle].
     */
    protected fun <I : Any> overlay(
        id: String,
        isOpen: Signal<Boolean>,
        onOpen: (() -> I)? = null,
        modal: Boolean = true,
        required: Boolean = false,
        description: String = "",
        onClose: () -> I,
    ): OverlayHandle<I> = register(
        OverlayHandle(
            id = HandleId(id),
            isOpen = isOpen,
            onClose = onClose,
            onOpen = onOpen,
            modal = modal,
            required = required,
            description = description,
        ),
    )

    /**
     * Declares and registers a [ReadoutHandle] on this contract.
     *
     * @param T Underlying value type of the readout signal.
     * @param id Non-blank handle identifier.
     * @param value Reactive signal providing the displayed value.
     * @param required Whether every projection must bind this handle.
     * @param description Human-readable description of the readout.
     * @param formatter Function formatting [value] into display text.
     * @return The registered [ReadoutHandle].
     */
    protected fun <T> readout(
        id: String,
        value: Signal<T>,
        required: Boolean = false,
        description: String = "",
        formatter: (T) -> String = { it.toString() },
    ): ReadoutHandle<T> = register(
        ReadoutHandle(
            id = HandleId(id),
            value = value,
            formatter = formatter,
            required = required,
            description = description,
        ),
    )

    /**
     * Declares and registers a [ListHandle] on this contract.
     *
     * @param T Item model type.
     * @param ItemC Nested [BlokContract] subtype created per item.
     * @param id Non-blank handle identifier.
     * @param items Reactive signal providing the ordered list of items.
     * @param keyOf Function extracting a stable unique key for each item.
     * @param required Whether every projection must bind this handle.
     * @param description Human-readable description of the list.
     * @param itemContract Factory constructing the nested [ItemC] contract for each item.
     * @return The registered [ListHandle].
     */
    protected fun <T, ItemC : BlokContract> list(
        id: String,
        items: Signal<List<T>>,
        keyOf: (T) -> String,
        required: Boolean = true,
        description: String = "",
        itemContract: (T) -> ItemC,
    ): ListHandle<T, ItemC> = register(
        ListHandle(
            id = HandleId(id),
            items = items,
            keyOf = keyOf,
            itemContract = itemContract,
            required = required,
            description = description,
        ),
    )
}
