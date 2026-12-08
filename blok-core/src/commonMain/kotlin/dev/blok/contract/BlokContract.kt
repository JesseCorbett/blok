package dev.blok.contract

import dev.blok.BlokInternal
import dev.blok.chronicle.Computed
import dev.blok.chronicle.Signal
import dev.blok.chronicle.SimulationVerdict
import dev.blok.chronicle.map as mapChronicleSignal
import dev.blok.topology.IntentGuardFactory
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
 * When instantiated inside a [dev.blok.spec.BlokDefinition], [BlokContract] automatically wires
 * [guard] to a reactive MVCC [dev.blok.chronicle.Chronicle.dryRun] `SimulatedGuard` whenever
 * [autoGuard] is `true`, keeping UI disabled states and causal explanations synchronized with
 * domain invariants without duplicating guard predicates in UI code.
 *
 * @param I Intent type dispatched when the action is invoked.
 * @property id Unique handle identifier within the owning [BlokContract].
 * @property intent Factory producing the intent to dispatch on activation.
 * @property guard Optional reactive [Computed] [SimulationVerdict] auto-populated via
 *   [dev.blok.chronicle.Chronicle.dryRun] when [autoGuard] is `true` and an [IntentGuardFactory]
 *   is attached (or explicitly supplied).
 * @property additionalEnabled Optional extra UI-level enabled gate combined with [guard] and
 *   [pending] (for example, local selection preconditions not modeled as domain invariants).
 * @property pending Optional reactive signal indicating that an async effect triggered by this action is in flight.
 * @property showGuardHint When `true` (default), action primitives may render an inline
 *   `.blok-guard-hint` explanation when [guard] is [SimulationVerdict.Blocked].
 * @property autoGuard When `true` (default), [BlokContract] automatically derives [guard] via
 *   [dev.blok.chronicle.Chronicle.dryRun] when attached to a [dev.blok.spec.BlokDefinition].
 * @property required Whether every projection must bind this handle.
 * @property description Human-readable description of this action.
 */
class ActionHandle<I : Any>(
    override val id: HandleId,
    val intent: () -> I,
    guard: Computed<SimulationVerdict>? = null,
    val additionalEnabled: Signal<Boolean>? = null,
    val pending: Signal<Boolean>? = null,
    val showGuardHint: Boolean = true,
    val autoGuard: Boolean = true,
    override val required: Boolean = true,
    override val description: String = "",
) : ContractHandle {
    /**
     * Reactive [SimulationVerdict] derived via MVCC dry-run simulation, or `null` if [autoGuard]
     * is `false` or no [IntentGuardFactory] has been attached.
     */
    var guard: Computed<SimulationVerdict>? = guard
        internal set

    /**
     * Lazily attaches an auto-derived [SimulatedGuard] from [factory] when [autoGuard] is `true`
     * and [guard] has not already been supplied.
     *
     * @param factory Enclosing [IntentGuardFactory] bound to the live store and transition reducer.
     * @param guardNodeId Stable guard identifier used for the backing [Computed] signal.
     */
    @BlokInternal
    @Suppress("UNCHECKED_CAST")
    fun bindGuardFactory(factory: IntentGuardFactory<*>, guardNodeId: String = id.value) {
        if (!autoGuard || guard != null) return
        val typedFactory = factory as? IntentGuardFactory<I> ?: return
        guard = typedFactory.guardFor(guardNodeId, intent)
    }
}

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
 * reactive nested [BlokContract].
 *
 * Because [itemContract] receives a stable item `key` and a reactive [Signal] of `T` (backed by
 * [dev.blok.chronicle.KeyedSignal] at runtime), in-place item mutations propagate surgically to
 * every readout and action handle on [ItemC] without recreating DOM nodes.
 *
 * @param T Item model type.
 * @param ItemC Nested [BlokContract] subtype instantiated for each item.
 * @property id Unique handle identifier within the owning [BlokContract].
 * @property items Reactive signal producing the ordered list of items.
 * @property keyOf Function extracting a stable unique key for DOM identity preservation (`keyed` / `moveBefore`).
 * @property itemContract Factory creating the reactive scoped [ItemC] contract for a stable item key and [Signal].
 * @property required Whether every projection must bind this handle.
 * @property description Human-readable description of this list handle.
 */
class ListHandle<T, ItemC : BlokContract>(
    override val id: HandleId,
    val items: Signal<List<T>>,
    val keyOf: (T) -> String,
    val itemContract: (key: String, item: Signal<T>) -> ItemC,
    override val required: Boolean = true,
    override val description: String = "",
) : ContractHandle {
    @BlokInternal
    internal var attachedGuardFactory: IntentGuardFactory<*>? = null
        private set

    @BlokInternal
    internal var guardIdPrefix: String = ""
        private set

    /**
     * Stores [factory] and [idPrefix] so every per-item [ItemC] contract created via
     * [resolveItemContract] automatically inherits `SimulatedGuard` derivation.
     *
     * @param factory Enclosing [IntentGuardFactory] from the parent [BlokContract].
     * @param idPrefix Optional guard ID prefix inherited from an enclosing scope or SubBlok.
     */
    @BlokInternal
    fun attachGuardFactory(factory: IntentGuardFactory<*>, idPrefix: String = "") {
        attachedGuardFactory = factory
        guardIdPrefix = idPrefix
    }

    /**
     * Instantiates the scoped [ItemC] contract for [key] and reactive [item] signal, propagating
     * the attached [IntentGuardFactory] (or [fallbackGuardFactory] when provided) so per-item
     * [ActionHandle]s receive automatic `SimulatedGuard` dry-runs.
     *
     * @param key Stable unique key identifying this item.
     * @param item Reactive [Signal] emitting the latest value for this keyed item.
     * @param fallbackGuardFactory Optional [IntentGuardFactory] from the active topology scope when
     *   none was pre-attached on this handle.
     * @return The initialized [ItemC] contract with guards attached when available.
     */
    @BlokInternal
    fun resolveItemContract(
        key: String,
        item: Signal<T>,
        fallbackGuardFactory: IntentGuardFactory<*>? = null,
    ): ItemC {
        val created = itemContract(key, item)
        val factory = attachedGuardFactory ?: fallbackGuardFactory
        if (factory != null) {
            val prefix = if (guardIdPrefix.isNotBlank()) {
                "$guardIdPrefix.${id.value}.$key"
            } else {
                "${id.value}.$key"
            }
            created.attachGuardFactory(factory, idPrefix = prefix)
        }
        return created
    }
}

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

    @BlokInternal
    internal var attachedGuardFactory: IntentGuardFactory<*>? = null
        private set

    @BlokInternal
    internal var guardIdPrefix: String = ""
        private set

    /**
     * Immutable insertion-ordered map of all [ContractHandle]s registered on this contract.
     */
    val handles: Map<HandleId, ContractHandle>
        get() = registeredHandles.toMap()

    /**
     * Lazily attaches an [IntentGuardFactory] to this contract, auto-populating [ActionHandle.guard]
     * for every registered [ActionHandle] with [ActionHandle.autoGuard] enabled and propagating
     * the factory into all registered [ListHandle]s for per-item contracts.
     *
     * @param factory Enclosing [IntentGuardFactory] wired to the live store and transition reducer.
     * @param idPrefix Optional namespace prefix applied to synthesized guard signal IDs.
     */
    @BlokInternal
    fun attachGuardFactory(factory: IntentGuardFactory<*>, idPrefix: String = "") {
        attachedGuardFactory = factory
        guardIdPrefix = idPrefix
        for (handle in registeredHandles.values) {
            attachGuardToHandle(handle, factory, idPrefix)
        }
    }

    @OptIn(BlokInternal::class)
    private fun attachGuardToHandle(
        handle: ContractHandle,
        factory: IntentGuardFactory<*>,
        idPrefix: String,
    ) {
        when (handle) {
            is ActionHandle<*> -> {
                val guardNodeId = if (idPrefix.isNotBlank()) "$idPrefix.${handle.id.value}" else handle.id.value
                handle.bindGuardFactory(factory, guardNodeId)
            }
            is ListHandle<*, *> -> {
                handle.attachGuardFactory(factory, idPrefix)
            }
            else -> Unit
        }
    }

    /**
     * Derives a lightweight reactive [Signal] by applying [transform] to each value of this signal.
     *
     * Designed for ergonomic reactive projections inside [BlokContract] and per-item [ListHandle]
     * contracts without creating heavyweight [Computed] nodes.
     *
     * @param S Source value type.
     * @param T Projected value type.
     * @param label Optional diagnostic label (defaults to the source signal's label).
     * @param transform Pure mapping function applied to each value emitted by the receiver signal.
     * @return Derived reactive [Signal] emitting `transform(this.value)`.
     */
    protected fun <S, T> Signal<S>.map(
        label: String = this.label,
        transform: (S) -> T,
    ): Signal<T> = this.mapChronicleSignal(label, transform)

    /**
     * Registers a [ContractHandle] on this contract and returns it.
     *
     * @param H Specific [ContractHandle] subtype being registered.
     * @param handle Handle instance to register.
     * @return The registered [handle].
     * @throws IllegalArgumentException if another handle with the same [ContractHandle.id] is already registered.
     */
    @OptIn(BlokInternal::class)
    protected fun <H : ContractHandle> register(handle: H): H {
        require(!registeredHandles.containsKey(handle.id)) {
            "Duplicate contract handle ID '${handle.id.value}'"
        }
        registeredHandles[handle.id] = handle
        attachedGuardFactory?.let { factory ->
            attachGuardToHandle(handle, factory, guardIdPrefix)
        }
        return handle
    }

    /**
     * Declares and registers an [ActionHandle] on this contract.
     *
     * When [autoGuard] is `true` (default), [ActionHandle.guard] is automatically populated via
     * MVCC dry-run simulation once this contract is instantiated by a [dev.blok.spec.BlokDefinition],
     * [ListHandle], or `mountSubBlok`.
     *
     * @param I Intent type dispatched when the action is triggered.
     * @param id Non-blank handle identifier.
     * @param guard Optional explicit [Computed] [SimulationVerdict] overriding automatic guard derivation.
     * @param additionalEnabled Optional extra UI-level enabled gate combined with [guard] and [pending].
     * @param pending Optional reactive signal indicating in-flight async work.
     * @param showGuardHint Whether action controls should render inline `.blok-guard-hint` reasons when blocked.
     * @param autoGuard Whether to automatically derive a `SimulatedGuard` via `Chronicle.dryRun`.
     * @param required Whether every projection must bind this handle.
     * @param description Human-readable description of the action.
     * @param intent Factory producing the intent to dispatch on activation.
     * @return The registered [ActionHandle].
     */
    protected fun <I : Any> action(
        id: String,
        guard: Computed<SimulationVerdict>? = null,
        additionalEnabled: Signal<Boolean>? = null,
        pending: Signal<Boolean>? = null,
        showGuardHint: Boolean = true,
        autoGuard: Boolean = true,
        required: Boolean = true,
        description: String = "",
        intent: () -> I,
    ): ActionHandle<I> = register(
        ActionHandle(
            id = HandleId(id),
            intent = intent,
            guard = guard,
            additionalEnabled = additionalEnabled,
            pending = pending,
            showGuardHint = showGuardHint,
            autoGuard = autoGuard,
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
     * @param itemContract Factory constructing the reactive nested [ItemC] contract for each item key and [Signal].
     * @return The registered [ListHandle].
     */
    protected fun <T, ItemC : BlokContract> list(
        id: String,
        items: Signal<List<T>>,
        keyOf: (T) -> String,
        required: Boolean = true,
        description: String = "",
        itemContract: (key: String, item: Signal<T>) -> ItemC,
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
