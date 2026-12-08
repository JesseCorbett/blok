package dev.blok.spec

import dev.blok.chronicle.Cell
import dev.blok.chronicle.CellId
import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.Computed
import dev.blok.chronicle.ComputedId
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
 *
 * @property chronicle The MVCC [Chronicle] on which all delegated cells and computed signals are registered.
 * @property namespace Optional explicit ID prefix for derived cell and computed IDs; when blank,
 *   the concrete store class's `simpleName` (or `"store"` if unavailable) is used.
 */
open class BlokStore(
    val chronicle: Chronicle,
    val namespace: String = "",
) {
    /**
     * Declares a typed reactive [Cell] whose [CellId] is derived as `"<namespace>.<propertyName>"`
     * (falling back to the store class `simpleName` or `"store"` when [namespace] is blank).
     *
     * @param T Value type stored in the cell.
     * @param initial Initial value assigned when the cell is registered on [chronicle].
     * @param label Optional human-readable label for diagnostics and inspection; defaults to a
     *   title-cased form of the delegated property name.
     * @param formatter String formatter used for snapshots, diffs, and causal log inspection.
     * @return A [CellDelegateProvider] that eagerly registers the [Cell] during store construction.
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
     * Declares a JSON-serialized reactive [Cell] backed by [chronicle] using `kotlinx.serialization`.
     *
     * The cell's string representation is produced via [Chronicle.json] and `serializer<T>()`,
     * ensuring structured domain values serialize cleanly in snapshots and agent inspection tools.
     *
     * @param T `@Serializable` value type stored in the cell.
     * @param initial Initial value assigned when the cell is registered on [chronicle].
     * @param label Optional human-readable label; defaults to a title-cased form of the property name.
     * @return A [CellDelegateProvider] that eagerly registers the serialized [Cell] during store construction.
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
            encoder = { value -> chronicle.json.encodeToString(ser, value) },
            decoder = { raw -> chronicle.json.decodeFromString(ser, raw) },
        )
    }

    /**
     * Declares a memoized [Computed] signal whose [ComputedId] and readable label are derived
     * from the delegated property name.
     *
     * @param T Derived value type produced by [block].
     * @param label Optional human-readable label; defaults to a title-cased form of the property name.
     * @param formatter String formatter used for inspection and diagnostics.
     * @param block Pure reactive computation evaluated inside a [ReadScope] with automatic dependency tracking.
     * @return A [ComputedDelegateProvider] that eagerly registers the [Computed] signal during store construction.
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

    /**
     * Derives the stable, namespaced identifier `"<prefix>.<propertyName>"` for a delegated
     * [Cell] or [Computed] property.
     *
     * Uses [namespace] when non-blank; otherwise falls back to this store's `simpleName` (if valid
     * and non-anonymous) and finally `"store"` so IDs stay deterministic across JVM, JS, and WasmJS.
     *
     * @param propertyName Name of the delegated Kotlin property.
     * @return Stable dot-delimited identifier string.
     */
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
 * Kotlin property-delegate provider returned by [BlokStore.cell] and [BlokStore.serializedCell]
 * that eagerly registers a [Cell] on [BlokStore.chronicle] during store instantiation.
 *
 * Remains public so `by cell(...)` and `by serializedCell(...)` work cleanly in application
 * [BlokStore] subclasses without requiring opt-in annotations.
 *
 * @param T Value type of the delegated [Cell].
 */
class CellDelegateProvider<T> @PublishedApi internal constructor(
    private val initial: T,
    private val label: String?,
    private val formatter: (T) -> String,
    private val encoder: ((T) -> String)? = null,
    private val decoder: ((String) -> T)? = null,
) {
    /**
     * Eagerly creates and registers the [Cell] on [thisRef]'s [BlokStore.chronicle] using an ID
     * and default label derived from [property].
     *
     * @param thisRef The enclosing [BlokStore] instance being constructed.
     * @param property Reflection handle for the delegated property.
     * @return A [ReadOnlyProperty] always returning the registered [Cell].
     */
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
            encoder = encoder,
            decoder = decoder,
        )
        return ReadOnlyProperty { _, _ -> created }
    }
}

/**
 * Kotlin property-delegate provider returned by [BlokStore.computed] that eagerly registers a
 * [Computed] signal on [BlokStore.chronicle] during store instantiation.
 *
 * Remains public so `by computed { ... }` works cleanly in application [BlokStore] subclasses
 * without requiring opt-in annotations.
 *
 * @param T Derived value type of the delegated [Computed] signal.
 */
class ComputedDelegateProvider<T> internal constructor(
    private val label: String?,
    private val formatter: (T) -> String,
    private val block: ReadScope.() -> T,
) {
    /**
     * Eagerly creates and registers the [Computed] signal on [thisRef]'s [BlokStore.chronicle]
     * using an ID and default label derived from [property].
     *
     * @param thisRef The enclosing [BlokStore] instance being constructed.
     * @param property Reflection handle for the delegated property.
     * @return A [ReadOnlyProperty] always returning the registered [Computed] signal.
     */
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
 *
 * @param name Raw identifier name to split and title-case.
 * @return Space-separated human-readable label.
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
