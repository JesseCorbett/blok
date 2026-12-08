package dev.blok.contract

import dev.blok.chronicle.Signal
import kotlin.jvm.JvmInline

@JvmInline
value class HandleId(val value: String) {
    init {
        require(value.isNotBlank()) { "HandleId must not be blank" }
    }
}

@JvmInline
value class ProjectionId(val value: String) {
    init {
        require(value.isNotBlank()) { "ProjectionId must not be blank" }
    }

    companion object {
        val Default = ProjectionId("default")
        val Desktop = ProjectionId("desktop")
        val Mobile = ProjectionId("mobile")
        val Markup = ProjectionId("markup")
    }
}

/**
 * Zero-cost compile-time receipt confirming that a [ContractHandle] of type [H]
 * has been bound in the active topology projection.
 */
@JvmInline
value class Bound<H : ContractHandle>(val handleId: HandleId)

/**
 * Typed semantic interaction or readout capability exposed by a [BlokContract]
 * so multiple UI projections (Desktop, Mobile, Markup, etc.) can bind against a shared
 * invariant-verified interface.
 */
sealed interface ContractHandle {
    val id: HandleId
    val required: Boolean
    val description: String
    val allowMultipleBindings: Boolean get() = false
}

class ActionHandle<I : Any>(
    override val id: HandleId,
    val intent: () -> I,
    val enabled: Signal<Boolean>? = null,
    val pending: Signal<Boolean>? = null,
    override val required: Boolean = true,
    override val description: String = "",
) : ContractHandle

class TextFieldHandle<I : Any>(
    override val id: HandleId,
    val value: Signal<String>,
    val onInput: (String) -> I,
    val enabled: Signal<Boolean>? = null,
    override val required: Boolean = true,
    override val description: String = "",
) : ContractHandle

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

data class ChoiceHandleOption<T>(
    val value: T,
    val label: String,
    val key: String = value.toString(),
)

class ChoiceHandle<T, I : Any>(
    override val id: HandleId,
    val selected: Signal<T>,
    val options: List<ChoiceHandleOption<T>>,
    val onSelect: (T) -> I,
    val enabled: Signal<Boolean>? = null,
    override val required: Boolean = true,
    override val description: String = "",
) : ContractHandle

class OverlayHandle<I : Any>(
    override val id: HandleId,
    val isOpen: Signal<Boolean>,
    val onClose: () -> I,
    val onOpen: (() -> I)? = null,
    val modal: Boolean = true,
    override val required: Boolean = false,
    override val description: String = "",
) : ContractHandle

class ReadoutHandle<T>(
    override val id: HandleId,
    val value: Signal<T>,
    val formatter: (T) -> String = { it.toString() },
    override val required: Boolean = false,
    override val description: String = "",
) : ContractHandle {
    override val allowMultipleBindings: Boolean = true
}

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
 * in insertion order and reject duplicate handle IDs at construction time.
 */
open class BlokContract {
    private val registeredHandles: LinkedHashMap<HandleId, ContractHandle> = linkedMapOf()

    val handles: Map<HandleId, ContractHandle>
        get() = registeredHandles.toMap()

    protected fun <H : ContractHandle> register(handle: H): H {
        require(!registeredHandles.containsKey(handle.id)) {
            "Duplicate contract handle ID '${handle.id.value}'"
        }
        registeredHandles[handle.id] = handle
        return handle
    }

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
