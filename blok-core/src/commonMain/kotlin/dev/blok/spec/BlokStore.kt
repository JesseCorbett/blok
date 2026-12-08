package dev.blok.spec

import dev.blok.chronicle.Cell
import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.Computed
import dev.blok.chronicle.ReadScope
import kotlinx.serialization.serializer
import kotlin.properties.ReadOnlyProperty
import kotlin.reflect.KProperty

/**
 * Base class for declarative, MVCC-backed state stores using Kotlin property delegation.
 *
 * Subclasses declare reactive [Cell]s and memoized [Computed] signals via `by cell(...)`,
 * `by serializedCell(...)`, and `by computed { ... }`. Stable [CellId]s / [ComputedId]s and
 * human-readable labels are derived automatically from each [KProperty.name], eliminating
 * duplicate string IDs while remaining 100% pure `commonMain` (JVM, JS, and WasmJS).
 */
open class BlokStore(
    val chronicle: Chronicle,
    val namespace: String = "",
) {
    /**
     * Declares a typed reactive [Cell] whose ID is derived as `"<namespace>.<propertyName>"`
     * (falling back to the store class `simpleName` or `"store"` when [namespace] is blank).
     */
    protected fun <T> cell(
        initial: T,
        label: String? = null,
        formatter: (T) -> String = { it.toString() },
    ): CellDelegateProvider<T> = CellDelegateProvider(
        initial = initial,
        label = label,
        formatter = formatter,
    )

    /**
     * Declares a JSON-serialized reactive [Cell] backed by [chronicle] using [kotlinx.serialization].
     */
    protected inline fun <reified T> serializedCell(
        initial: T,
        label: String? = null,
    ): CellDelegateProvider<T> {
        val ser = serializer<T>()
        return CellDelegateProvider(
            initial = initial,
            label = label,
            formatter = { value -> chronicle.json.encodeToString(ser, value) },
        )
    }

    /**
     * Declares a memoized [Computed] signal whose ID and readable label are derived from the property name.
     */
    protected fun <T> computed(
        label: String? = null,
        formatter: (T) -> String = { it.toString() },
        block: ReadScope.() -> T,
    ): ComputedDelegateProvider<T> = ComputedDelegateProvider(
        label = label,
        formatter = formatter,
        block = block,
    )

    internal fun deriveId(propertyName: String): String {
        val prefix = namespace.ifBlank {
            this::class.simpleName
                ?.takeIf { it.isNotBlank() && !it.startsWith("<") && it.none { ch -> ch.isWhitespace() } }
                ?: "store"
        }
        return "$prefix.$propertyName"
    }
}

/**
 * Property delegate provider that eagerly registers a [Cell] on [BlokStore.chronicle]
 * during store instantiation.
 */
class CellDelegateProvider<T> @PublishedApi internal constructor(
    private val initial: T,
    private val label: String?,
    private val formatter: (T) -> String,
) {
    operator fun provideDelegate(
        thisRef: BlokStore,
        property: KProperty<*>,
    ): ReadOnlyProperty<BlokStore, Cell<T>> {
        val cellId = thisRef.deriveId(property.name)
        val cellLabel = label ?: formatCamelCaseLabel(property.name)
        val created = thisRef.chronicle.cell(
            id = cellId,
            initial = initial,
            label = cellLabel,
            formatter = formatter,
        )
        return ReadOnlyProperty { _, _ -> created }
    }
}

/**
 * Property delegate provider that eagerly registers a [Computed] signal on [BlokStore.chronicle]
 * during store instantiation.
 */
class ComputedDelegateProvider<T> internal constructor(
    private val label: String?,
    private val formatter: (T) -> String,
    private val block: ReadScope.() -> T,
) {
    operator fun provideDelegate(
        thisRef: BlokStore,
        property: KProperty<*>,
    ): ReadOnlyProperty<BlokStore, Computed<T>> {
        val computedId = thisRef.deriveId(property.name)
        val computedLabel = label ?: formatCamelCaseLabel(property.name)
        val created = thisRef.chronicle.computed(
            id = computedId,
            label = computedLabel,
            formatter = formatter,
            compute = block,
        )
        return ReadOnlyProperty { _, _ -> created }
    }
}

/**
 * Formats a camelCase, PascalCase, or snake_case identifier into a readable title-cased label,
 * e.g. `"maxTokenBudget"` -> `"Max Token Budget"`.
 */
@PublishedApi
internal fun formatCamelCaseLabel(name: String): String {
    if (name.isBlank()) return name
    val words = mutableListOf<String>()
    val current = StringBuilder()

    fun flushWord() {
        if (current.isNotEmpty()) {
            val raw = current.toString()
            words.add(raw.replaceFirstChar { ch ->
                if (ch.isLowerCase()) ch.titlecase() else ch.toString()
            })
            current.clear()
        }
    }

    for (i in name.indices) {
        val ch = name[i]
        if (ch == '_' || ch == '-' || ch == ' ') {
            flushWord()
            continue
        }
        if (current.isNotEmpty()) {
            val prev = current[current.length - 1]
            val next = if (i + 1 < name.length) name[i + 1] else null
            val boundary = when {
                ch.isUpperCase() && (prev.isLowerCase() || prev.isDigit()) -> true
                ch.isUpperCase() && prev.isUpperCase() && next != null && next.isLowerCase() -> true
                ch.isDigit() && !prev.isDigit() -> true
                ch.isLetter() && prev.isDigit() -> true
                else -> false
            }
            if (boundary) {
                flushWord()
            }
        }
        current.append(ch)
    }
    flushWord()
    return words.joinToString(" ")
}
