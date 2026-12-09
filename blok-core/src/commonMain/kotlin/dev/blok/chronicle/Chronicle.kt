package dev.blok.chronicle

import dev.blok.BlokInternal
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.serializer
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * A reactive value source tracked by [Chronicle].
 *
 * Signals form a directed acyclic graph of mutable [Cell]s, memoized [Computed] derivations,
 * constant values ([constSignal]), and internal high-frequency [KeyedSignal]s.
 *
 * @param T Covariant value type emitted by this signal.
 */
interface Signal<out T> {
    /**
     * Internal namespaced dependency-graph identifier (for example, `"cell:quota"` or `"computed:total"`).
     * Used by [Chronicle] to invalidate dependent computations and reactive bindings.
     */
    @BlokInternal
    val signalId: String

    /** Human-readable display label used in provenance proofs, audits, and developer HUDs. */
    val label: String

    /**
     * Reads the current committed value of this signal **without** recording a reactive dependency
     * or consulting any in-flight MVCC transaction overlay.
     *
     * Prefer reading via [ReadScope] (`signal.value`) inside [Computed] definitions, [DomainInvariant]
     * predicates, transitions, and bindings so dependency tracking and dry-run overlays stay accurate.
     *
     * @return The signal's current committed value.
     */
    fun currentUntracked(): T

    /**
     * Internal hook allowing custom [Signal] implementations to participate in tracked reads
     * within a [ReadScope] (including [Chronicle.dryRun] and [Chronicle.transact] overlays).
     *
     * @param scope Active [ReadScope] evaluating this signal.
     * @return The signal's value within [scope].
     */
    @BlokInternal
    fun readTracked(scope: ReadScope): T = currentUntracked()
}

/**
 * Immutable constant signal that introduces zero reactive dependencies.
 *
 * Application code should construct constant signals via [constSignal] rather than instantiating
 * this class directly.
 *
 * @param T Value type held by the constant signal.
 * @param constant Immutable value always returned by this signal.
 * @property signalId Internal signal identifier (defaults to `"const"`).
 * @property label Human-readable label for diagnostics (defaults to `"constant"`).
 */
@BlokInternal
class ConstantSignal<out T>(
    private val constant: T,
    @BlokInternal override val signalId: String = "const",
    override val label: String = "constant",
) : Signal<T> {
    /** Returns the fixed constant value without recording any dependencies. */
    override fun currentUntracked(): T = constant
}

/**
 * Lightweight derived [Signal] projecting values from [source] through [transform] while
 * forwarding tracked reads into any active [ReadScope] (including [Chronicle.subscribeBinding],
 * [Chronicle.computed], [Chronicle.transact], and [Chronicle.dryRun]).
 *
 * Application code should derive mapped signals via [Signal.map] rather than instantiating this
 * class directly.
 *
 * @param S Source signal value type.
 * @param T Covariant transformed value type.
 * @property source Underlying signal whose reads are forwarded and transformed.
 * @property label Human-readable diagnostic label for this derived signal.
 * @property transform Pure mapping function applied to values read from [source].
 */
@BlokInternal
class MappedSignal<S, out T>(
    private val source: Signal<S>,
    override val label: String = source.label,
    private val transform: (S) -> T,
) : Signal<T> {
    @BlokInternal
    override val signalId: String
        get() = "mapped:${source.signalId}"

    override fun currentUntracked(): T = transform(source.currentUntracked())

    @BlokInternal
    override fun readTracked(scope: ReadScope): T = with(scope) { transform(source.value) }
}

/**
 * Returns a lightweight reactive [Signal] derived by applying [transform] to each value emitted by
 * this signal, preserving fine-grained dependency tracking across [Chronicle] bindings,
 * [Computed] signals, MVCC overlays, and [KeyedSignal] updates.
 *
 * @param S Source value type.
 * @param T Projected value type.
 * @param label Optional human-readable diagnostic label (defaults to the receiver's [Signal.label]).
 * @param transform Pure mapping function applied to each value of this signal.
 * @return A derived [Signal] emitting `transform(this.value)`.
 */
@OptIn(BlokInternal::class)
fun <S, T> Signal<S>.map(
    label: String = this.label,
    transform: (S) -> T,
): Signal<T> = if (this is ConstantSignal<S>) {
    ConstantSignal(transform(currentUntracked()), label = label)
} else {
    MappedSignal(this, label, transform)
}

@OptIn(BlokInternal::class)
private class CombinedSignal<A, B, R>(
    private val first: Signal<A>,
    private val second: Signal<B>,
    override val label: String,
    private val transform: (A, B) -> R,
) : Signal<R> {
    @BlokInternal
    override val signalId: String
        get() = "combined:${first.signalId}:${second.signalId}"

    override fun currentUntracked(): R = transform(first.currentUntracked(), second.currentUntracked())

    @BlokInternal
    override fun readTracked(scope: ReadScope): R = with(scope) {
        transform(first.value, second.value)
    }
}

/**
 * Combines two reactive [Signal]s into a derived [Signal] by applying [transform] to their latest
 * values, preserving fine-grained dependency tracking across [Chronicle] bindings, [Computed]
 * signals, MVCC overlays, and [KeyedSignal] updates.
 *
 * @param A Value type of the first signal [a].
 * @param B Value type of the second signal [b].
 * @param R Combined result type.
 * @param a First input [Signal].
 * @param b Second input [Signal].
 * @param label Optional human-readable diagnostic label (defaults to `"${a.label}+${b.label}"`).
 * @param transform Pure function combining the values of [a] and [b].
 * @return A derived [Signal] emitting `transform(a.value, b.value)`.
 */
@OptIn(BlokInternal::class)
fun <A, B, R> combine(
    a: Signal<A>,
    b: Signal<B>,
    label: String = "${a.label}+${b.label}",
    transform: (A, B) -> R,
): Signal<R> = if (a is ConstantSignal<A> && b is ConstantSignal<B>) {
    ConstantSignal(transform(a.currentUntracked(), b.currentUntracked()), label = label)
} else {
    CombinedSignal(a, b, label, transform)
}

@OptIn(BlokInternal::class)
private class CombinedListSignal<T, R>(
    private val signals: List<Signal<T>>,
    override val label: String,
    private val transform: (List<T>) -> R,
) : Signal<R> {
    @BlokInternal
    override val signalId: String
        get() = "combinedList:${signals.joinToString(":") { it.signalId }}"

    override fun currentUntracked(): R = transform(signals.map { it.currentUntracked() })

    @BlokInternal
    override fun readTracked(scope: ReadScope): R = with(scope) {
        transform(signals.map { it.value })
    }
}

/**
 * Combines a list of reactive [Signal]s into a derived [Signal] by applying [transform] to their
 * latest values, eagerly folding when every input signal is constant.
 *
 * @param T Element value type emitted by each input signal.
 * @param R Combined result type.
 * @param signals Input [Signal] list.
 * @param label Optional human-readable diagnostic label.
 * @param transform Pure function combining the evaluated list of values.
 * @return A derived [Signal] emitting `transform(signals.map { it.value })`.
 */
@OptIn(BlokInternal::class)
fun <T, R> combineAll(
    signals: List<Signal<T>>,
    label: String = "combineAll",
    transform: (List<T>) -> R,
): Signal<R> = if (signals.all { it is ConstantSignal<T> }) {
    ConstantSignal(transform(signals.map { it.currentUntracked() }), label = label)
} else {
    CombinedListSignal(signals, label, transform)
}

/**
 * Wraps an immutable [value] in a [Signal] that introduces zero reactive dependencies.
 *
 * Useful when supplying static values to [dev.blok.contract.ContractHandle] or primitive parameters
 * that accept a [Signal].
 *
 * @param T Type of the constant value.
 * @param value Fixed value exposed by the returned signal.
 * @return A [Signal] that always yields [value].
 */
@OptIn(BlokInternal::class)
fun <T> constSignal(value: T): Signal<T> = ConstantSignal(value)

/**
 * Convenience extension wrapping any static value in a constant [Signal] with zero reactive
 * dependencies (equivalent to `constSignal(this)`).
 */
val <T> T.asSignal: Signal<T>
    get() = constSignal(this)

/**
 * Returns `true` when this [Signal] is backed by an immutable constant ([ConstantSignal]) and can
 * never change across transactions, enabling eager validation and zero-subscription fast paths.
 */
@OptIn(BlokInternal::class)
val Signal<*>.isConstant: Boolean
    get() = this is ConstantSignal<*>

/**
 * Read context that records exact fine-grained dependency edges when signals are accessed.
 *
 * Inside a [ReadScope] (such as [Chronicle.computed], [Chronicle.registerInvariant], [Chronicle.readNow],
 * or [WriteScope]), reading `signal.value` both returns the appropriate committed or overlay value
 * and registers the dependency automatically.
 */
interface ReadScope {
    /**
     * Reads the value of the receiver [Signal] within this [ReadScope], tracking dependencies
     * and honoring any active MVCC transaction overlay.
     */
    val <T> Signal<T>.value: T
}

/**
 * Write context scoped exclusively to atomic [Chronicle.transact] and [Chronicle.dryRun] calls.
 *
 * Writes made via [set] or [update] are staged into an isolated MVCC overlay and become visible
 * to subsequent reads within the same scope, while remaining invisible outside until all
 * [DomainInvariant] checks pass and the transaction commits.
 */
interface WriteScope : ReadScope {
    /**
     * Stages [newValue] for the receiver [Cell] in the current transaction or dry-run overlay.
     *
     * @param T Cell value type.
     * @param newValue Tentative value to assign to the cell.
     */
    fun <T> Cell<T>.set(newValue: T)

    /**
     * Atomically computes and stages a replacement value for the receiver [Cell] based on its
     * current value within this [WriteScope].
     *
     * @param T Cell value type.
     * @param transform Pure function mapping the cell's current value to its next value.
     */
    fun <T> Cell<T>.update(transform: (T) -> T) {
        set(transform(this.value))
    }
}

/**
 * Addressable, MVCC-versioned state cell inside a [Chronicle].
 *
 * Cells can only be mutated inside [Chronicle.transact] (or speculatively inside [Chronicle.dryRun])
 * through a [WriteScope], guaranteeing atomic invariant enforcement, causal provenance, and
 * instant time-travel.
 *
 * @param T Value type stored in this cell.
 * @property id Unique [CellId] within the owning [Chronicle].
 * @property label Human-readable label shown in snapshots, causal proofs, and diagnostics.
 */
class Cell<T> internal constructor(
    internal val chronicle: Chronicle,
    val id: CellId,
    override val label: String,
    initialValue: T,
    internal val formatter: (T) -> String,
    internal val serializerFn: ((T) -> String)? = null,
    internal val deserializerFn: ((String) -> T)? = null,
) : Signal<T> {
    @BlokInternal
    override val signalId: String get() = "cell:${id.value}"
    internal var rawValue: T = initialValue

    /**
     * Provenance record of the most recent committed transaction that modified this cell,
     * or `null` if the cell has never been mutated since creation.
     */
    var lastOrigin: CausalOrigin? = null
        internal set

    /**
     * Returns the cell's current committed value without dependency tracking or overlay lookup.
     *
     * Prefer `cell.value` inside a [ReadScope] when writing computations, invariants, or transitions.
     */
    override fun currentUntracked(): T = rawValue

    internal val isSerializable: Boolean
        get() = serializerFn != null && deserializerFn != null

    internal fun formatAny(v: Any?): String {
        @Suppress("UNCHECKED_CAST")
        return formatter(v as T)
    }

    internal fun encodeAny(v: Any?): String? {
        val enc = serializerFn ?: return null
        @Suppress("UNCHECKED_CAST")
        return enc(v as T)
    }

    internal fun decodeRaw(encoded: String): T? {
        val dec = deserializerFn ?: return null
        return dec(encoded)
    }
}

/**
 * Memoized derived signal with automatic dynamic dependency tracking and causal provenance.
 *
 * A [Computed] lazily evaluates its computation on read, caches the result until any tracked
 * upstream signal changes, and automatically re-evaluates against tentative overlays during
 * [Chronicle.transact] and [Chronicle.dryRun].
 *
 * @param T Derived value type produced by this computation.
 * @property id Unique [ComputedId] within the owning [Chronicle].
 * @property label Human-readable label shown in causal proofs and diagnostics.
 */
class Computed<T> internal constructor(
    internal val chronicle: Chronicle,
    val id: ComputedId,
    override val label: String,
    internal val compute: ReadScope.() -> T,
    internal val formatter: (T) -> String = { it.toString() },
) : Signal<T> {
    @BlokInternal
    override val signalId: String get() = "computed:${id.value}"
    internal var cachedValue: T? = null
    internal var hasValue: Boolean = false
    internal var dirty: Boolean = true
    internal val upstreamSignals: MutableSet<Signal<*>> = linkedSetOf()
    internal val upstreamCellIds: MutableSet<CellId> = linkedSetOf()
    internal val upstreamSignalIds: MutableSet<String> = linkedSetOf()

    /**
     * Evaluates (or returns the memoized value of) this computation without registering a
     * downstream dependency in any outer [ReadScope].
     *
     * Prefer `computed.value` inside a [ReadScope] when composing computations or bindings.
     */
    override fun currentUntracked(): T = chronicle.evaluateComputedUntracked(this)

    internal fun formatCurrent(): String = formatter(currentUntracked())
}

/**
 * Lightweight O(1) reactive signal for high-frequency or ephemeral UI state (e.g. list item props,
 * live badges, telemetry overlays) that updates dependent [Computed]s and bindings without
 * creating an MVCC [RevisionEntry].
 *
 * @param T Value type held by this keyed signal.
 * @property id Unique keyed-signal identifier within the owning [Chronicle].
 * @property label Human-readable label for provenance diagnostics.
 */
class KeyedSignal<T> internal constructor(
    internal val chronicle: Chronicle,
    val id: String,
    override val label: String,
    initialValue: T,
) : Signal<T> {
    @BlokInternal
    override val signalId: String get() = "keyed:$id"
    internal var rawValue: T = initialValue
    internal var disposed: Boolean = false

    /** Returns the current value without recording a reactive dependency. */
    override fun currentUntracked(): T = rawValue

    /**
     * Updates this keyed signal to [newValue] and surgically notifies dependent computations
     * and bindings if the value changed and the signal has not been disposed.
     *
     * @param newValue Replacement value.
     * @return Number of reactive bindings patched by this update (`0` if disposed or unchanged).
     */
    fun updateValue(newValue: T): Int {
        if (disposed) return 0
        if (rawValue == newValue) return 0
        rawValue = newValue
        @OptIn(BlokInternal::class)
        return chronicle.notifySignalChanged(signalId)
    }

    /**
     * Marks this keyed signal as disposed and removes it from its owning [Chronicle].
     * Subsequent calls to [updateValue] or [dispose] are no-ops.
     */
    fun dispose() {
        if (disposed) return
        disposed = true
        chronicle.disposeKeyedSignal(id)
    }
}

/**
 * Formal domain invariant evaluated atomically before any MVCC transaction commits.
 *
 * Invariants are pure predicates over a [ReadScope] that return [InvariantVerdict.Pass] or
 * [InvariantVerdict.Fail]. [Chronicle] tracks which cells each invariant reads so unaffected
 * transactions can skip irrelevant checks while preserving soundness.
 *
 * @property id Unique identifier for this invariant (used in [InvariantViolation.invariantId]).
 * @property description Human-readable statement of the business rule enforced by this invariant.
 * @property check Pure predicate evaluated against committed or tentative state.
 * @property trackedCells Internal dependency set of [CellId]s read during prior evaluations,
 *   maintained automatically by [Chronicle] for incremental invariant filtering.
 */
data class DomainInvariant(
    val id: String,
    val description: String,
    val check: ReadScope.() -> InvariantVerdict,
    @property:BlokInternal
    val trackedCells: MutableSet<CellId> = linkedSetOf(),
)

/**
 * Surgical binding subscription handle returned by [Chronicle.subscribeBinding] (DOM attribute,
 * text node, CSS custom property, keyed list, etc.).
 *
 * @property id Unique binding identifier within the owning [Chronicle].
 */
@BlokInternal
class BindingHandle internal constructor(
    val id: String,
    private val disposeFn: () -> Unit,
) {
    /**
     * Unsubscribes this binding from its owning [Chronicle] so future mutations no longer invoke it.
     */
    fun dispose() = disposeFn()
}

private class BindingEntry(
    val id: String,
    val run: ReadScope.() -> Unit,
    val subscribedCells: MutableSet<CellId> = linkedSetOf(),
    val subscribedSignalIds: MutableSet<String> = linkedSetOf(),
    var active: Boolean = true,
)

/**
 * Internal untyped MVCC delta stored per committed revision for O(1) sparse history storage
 * and exact [Chronicle.timeTravel] replay from checkpoints.
 *
 * @property cellId Identifier of the mutated [Cell].
 * @property beforeRaw Raw value prior to the revision.
 * @property afterRaw Raw value after the revision.
 * @property beforeOrigin Previous [CausalOrigin] prior to the revision.
 * @property afterOrigin New [CausalOrigin] recorded by the revision.
 */
internal data class RawCellChange(
    val cellId: CellId,
    val beforeRaw: Any?,
    val afterRaw: Any?,
    val beforeOrigin: CausalOrigin?,
    val afterOrigin: CausalOrigin?,
)

private data class RevisionSnapshot(
    val values: Map<CellId, Any?>,
    val origins: Map<CellId, CausalOrigin?>,
)

/**
 * Blok Chronicle: Multi-Version Concurrency Control (MVCC) transactional reactive graph
 * with causal provenance, O(1) snapshot branching, zero-allocation dry-run simulation,
 * and instant time-travel.
 *
 * @property timelineId Identifier for this Chronicle timeline (defaults to `"main"`).
 * @property json JSON serializer used by [serializedCell] for structured cell formatting.
 * @property config History retention and checkpoint cadence configuration.
 */
class Chronicle(
    val timelineId: TimelineId = TimelineId("main"),
    val json: Json = Json { encodeDefaults = true; ignoreUnknownKeys = true },
    val config: ChronicleConfig = ChronicleConfig(),
) {
    private val maxHistoryEntries: Int = config.maxHistoryEntries.coerceAtLeast(1)
    private val checkpointInterval: Int = config.checkpointInterval.coerceAtLeast(1)

    private val cells: MutableMap<CellId, Cell<Any?>> = linkedMapOf()
    private val computeds: MutableMap<ComputedId, Computed<Any?>> = linkedMapOf()
    private val keyedSignals: MutableMap<String, KeyedSignal<Any?>> = linkedMapOf()
    private val invariants: MutableList<DomainInvariant> = mutableListOf()
    private val bindings: MutableMap<String, BindingEntry> = linkedMapOf()
    private val checkpoints: MutableMap<RevisionId, RevisionSnapshot> = linkedMapOf()
    private val rawDeltasByRevision: MutableMap<RevisionId, MutableList<RawCellChange>> = linkedMapOf()
    private val historyLog: ArrayDeque<RevisionEntry> = ArrayDeque()
    private val revisionListeners: MutableList<(RevisionId) -> Unit> = mutableListOf()

    private var minRetainedRevision: Long = 0L
    private var latestKnownRevision: RevisionId = RevisionId(0L)
    private var baselineSnapshot: RevisionSnapshot? = null
    private var lastCoalesceKey: String? = null
    private var lastCoalesceMark: TimeMark? = null

    /**
     * Baseline [RevisionId] immediately preceding the oldest retained entry in [history]
     * (starts at `rev#0` and advances whenever [ChronicleConfig.maxHistoryEntries] evicts
     * older revisions or a snapshot is imported at a non-zero base revision).
     */
    var baselineRevision: RevisionId = RevisionId(0L)
        private set

    /**
     * Currently active [RevisionId] of this Chronicle (starts at `rev#0` and updates on
     * commits, time-travel, or snapshot import).
     */
    var currentRevision: RevisionId = RevisionId(0L)
        private set

    /**
     * Read-only counter tracking cumulative reactive binding executions across all commits
     * and keyed-signal updates.
     */
    var totalBindingPatches: Long = 0L
        private set

    /**
     * Read-only counter tracking the total number of [transact] calls rejected by
     * [DomainInvariant] violations.
     */
    var rejectedTransactionCount: Long = 0L
        private set

    /**
     * Read-only counter tracking the cumulative number of individual [DomainInvariant]
     * predicate evaluations across transactions, dry-runs, and audits.
     */
    var invariantEvaluationsCount: Long = 0L
        private set

    /**
     * Snapshot list of retained [RevisionEntry] records in chronological order, bounded by
     * [ChronicleConfig.maxHistoryEntries].
     */
    val history: List<RevisionEntry> get() = historyLog.toList()

    /**
     * Internal snapshot list of all [DomainInvariant]s currently registered on this Chronicle.
     */
    @BlokInternal
    val registeredInvariants: List<DomainInvariant> get() = invariants.toList()

    /**
     * Returns the number of [RevisionEntry] records currently retained in the history ring buffer.
     */
    @BlokInternal
    fun historySize(): Int = historyLog.size

    /**
     * Returns the number of full MVCC checkpoints currently retained for time-travel replay.
     */
    @BlokInternal
    fun checkpointCount(): Int = checkpoints.size

    /**
     * Returns the number of [Computed] nodes currently registered in this Chronicle.
     */
    @BlokInternal
    fun activeComputedCount(): Int = computeds.size

    /**
     * Returns the number of live (undisposed) [KeyedSignal]s currently tracked by this Chronicle.
     */
    @BlokInternal
    fun activeKeyedSignalCount(): Int = keyedSignals.size

    /**
     * Creates and registers a new MVCC-versioned [Cell] in this Chronicle.
     *
     * When [encoder] and [decoder] are omitted and [initial] is a JSON-compatible primitive
     * (`String`, `Boolean`, `Int`, `Long`, `Double`, or `Float`), a default JSON codec is attached
     * automatically so [exportSerializedSnapshot] and [importSerializedSnapshot] can round-trip
     * the cell. For structured `@Serializable` domain types, prefer [serializedCell].
     *
     * @param T Value type stored in the cell.
     * @param id Unique cell identifier string.
     * @param initial Initial value stored at baseline revision `rev#0`.
     * @param label Human-readable label for diagnostics (defaults to [id]).
     * @param formatter Function formatting cell values for [CellDelta]s, snapshots, and provenance.
     * @param encoder Optional serializer turning a cell value into a JSON string for snapshot export.
     * @param decoder Optional deserializer restoring a cell value from a JSON string during snapshot import.
     * @return The newly registered [Cell].
     */
    fun <T> cell(
        id: String,
        initial: T,
        label: String = id,
        formatter: (T) -> String = { it.toString() },
        encoder: ((T) -> String)? = null,
        decoder: ((String) -> T)? = null,
    ): Cell<T> {
        val cellId = CellId(id)
        val (resolvedEncoder, resolvedDecoder) = if (encoder != null && decoder != null) {
            encoder to decoder
        } else if (encoder == null && decoder == null) {
            inferPrimitiveCodec(initial) ?: (null to null)
        } else {
            encoder to decoder
        }
        val cell = Cell(this, cellId, label, initial, formatter, resolvedEncoder, resolvedDecoder)
        @Suppress("UNCHECKED_CAST")
        cells[cellId] = cell as Cell<Any?>
        captureInitialBaseline()
        return cell
    }

    /**
     * Creates and registers a [Cell] whose values are serialized and deserialized as JSON using
     * [json] and [serializer], enabling full round-trip [exportSerializedSnapshot] and
     * [importSerializedSnapshot] support for MVCC sync and Flight Recorder baselines.
     *
     * @param T Serializable value type stored in the cell.
     * @param id Unique cell identifier string.
     * @param initial Initial value stored at baseline revision `rev#0`.
     * @param label Human-readable label for diagnostics (defaults to [id]).
     * @param serializer Explicit `kotlinx.serialization` serializer (defaults to reified `serializer()`).
     * @return The newly registered [Cell].
     */
    inline fun <reified T> serializedCell(
        id: String,
        initial: T,
        label: String = id,
        serializer: KSerializer<T> = serializer(),
    ): Cell<T> = cell(
        id = id,
        initial = initial,
        label = label,
        formatter = { value -> json.encodeToString(serializer, value) },
        encoder = { value -> json.encodeToString(serializer, value) },
        decoder = { raw -> json.decodeFromString(serializer, raw) },
    )

    /**
     * Creates and registers a memoized [Computed] derived signal whose dependencies are tracked
     * automatically whenever [compute] reads signals through [ReadScope].
     *
     * @param T Derived value type.
     * @param id Unique computed-signal identifier string.
     * @param label Human-readable label for provenance proofs (defaults to [id]).
     * @param formatter Function formatting derived values for [explainSignal].
     * @param compute Pure derivation evaluated lazily inside a [ReadScope].
     * @return The newly registered [Computed] signal.
     */
    fun <T> computed(
        id: String,
        label: String = id,
        formatter: (T) -> String = { it.toString() },
        compute: ReadScope.() -> T,
    ): Computed<T> {
        val computedId = ComputedId(id)
        val node = Computed(this, computedId, label, compute, formatter)
        @Suppress("UNCHECKED_CAST")
        computeds[computedId] = node as Computed<Any?>
        return node
    }

    /**
     * Unregisters a [Computed] node by [id] and clears its cached value and upstream dependency edges.
     *
     * @param id Identifier of the [Computed] node to dispose.
     * @return `true` if a node with [id] existed and was removed; `false` otherwise.
     */
    @BlokInternal
    fun disposeComputed(id: ComputedId): Boolean {
        val removed = computeds.remove(id) ?: return false
        removed.upstreamSignals.clear()
        removed.upstreamCellIds.clear()
        removed.upstreamSignalIds.clear()
        removed.cachedValue = null
        removed.hasValue = false
        removed.dirty = true
        return true
    }

    /**
     * Creates and registers a [KeyedSignal] for fine-grained, non-MVCC UI updates
     * (such as keyed list items or ephemeral HUD/telemetry state).
     *
     * @param T Value type held by the keyed signal.
     * @param id Unique keyed-signal identifier.
     * @param initial Initial value.
     * @param label Human-readable label for diagnostics (defaults to [id]).
     * @return The newly registered [KeyedSignal].
     */
    fun <T> keyedSignal(
        id: String,
        initial: T,
        label: String = id,
    ): KeyedSignal<T> {
        val signal = KeyedSignal(this, id, label, initial)
        @Suppress("UNCHECKED_CAST")
        keyedSignals[id] = signal as KeyedSignal<Any?>
        return signal
    }

    /**
     * Removes a disposed [KeyedSignal] from the Chronicle's live registry.
     *
     * @param id Identifier of the keyed signal to remove.
     * @return `true` if the signal was present and removed; `false` otherwise.
     */
    internal fun disposeKeyedSignal(id: String): Boolean {
        return keyedSignals.remove(id) != null
    }

    /**
     * Invalidates dependent [Computed] nodes and runs subscribed bindings for a single changed
     * signal identifier (used by [KeyedSignal.updateValue]).
     *
     * @param signalId Namespaced [Signal.signalId] that changed.
     * @return Number of reactive bindings re-evaluated.
     */
    internal fun notifySignalChanged(signalId: String): Int {
        return invalidateAndNotifySignals(setOf(signalId))
    }

    /**
     * Registers (or replaces by [id]) a [DomainInvariant] enforced before every [transact] commit
     * and evaluated during [dryRun] and [auditCurrentInvariants].
     *
     * @param id Unique identifier for the invariant.
     * @param description Human-readable description of the invariant rule.
     * @param check Pure predicate returning [InvariantVerdict.Pass] or [InvariantVerdict.Fail].
     */
    fun registerInvariant(
        id: String,
        description: String,
        check: ReadScope.() -> InvariantVerdict,
    ) {
        invariants.removeAll { it.id == id }
        invariants.add(DomainInvariant(id, description, check))
    }

    /**
     * Subscribes a listener invoked whenever [currentRevision] changes (on commit, coalesced commit,
     * or [timeTravel]).
     *
     * @param listener Callback receiving the active [RevisionId].
     * @return Unsubscribe callback that removes [listener].
     */
    fun onRevisionChanged(listener: (RevisionId) -> Unit): () -> Unit {
        revisionListeners.add(listener)
        return { revisionListeners.remove(listener) }
    }

    /**
     * Executes [block] inside an immediate [ReadScope] against the current committed state.
     *
     * @param T Result type returned by [block].
     * @param block Read-only computation accessing signals via `signal.value`.
     * @return Value produced by [block].
     */
    fun <T> readNow(block: ReadScope.() -> T): T {
        val scope = DirectReadScope()
        return scope.block()
    }

    /**
     * Subscribes a surgical reactive binding. Runs immediately once to establish initial DOM/state
     * and record exact cell dependencies, then re-runs ONLY when one of those dependencies changes.
     *
     * @param id Unique binding identifier; registering with an existing [id] replaces the previous entry.
     * @param block Reactive effect reading signals through [ReadScope].
     * @return [BindingHandle] whose [BindingHandle.dispose] unsubscribes the binding.
     */
    @BlokInternal
    fun subscribeBinding(id: String, block: ReadScope.() -> Unit): BindingHandle {
        val entry = BindingEntry(id = id, run = block)
        bindings[id] = entry
        runBinding(entry)
        if (entry.subscribedCells.isEmpty() && entry.subscribedSignalIds.isEmpty()) {
            entry.active = false
            bindings.remove(id)
            return BindingHandle(id) {}
        }
        return BindingHandle(id) {
            entry.active = false
            bindings.remove(id)
        }
    }

    private fun runBinding(entry: BindingEntry) {
        if (!entry.active) return
        val trackedCells = linkedSetOf<CellId>()
        val trackedSignalIds = linkedSetOf<String>()
        val scope = TrackingReadScope(
            onCellRead = { trackedCells.add(it) },
            onSignalIdRead = { trackedSignalIds.add(it) },
            onSignalRead = {},
        )
        entry.run.invoke(scope)
        entry.subscribedCells.clear()
        entry.subscribedCells.addAll(trackedCells)
        entry.subscribedSignalIds.clear()
        entry.subscribedSignalIds.addAll(trackedSignalIds)
    }

    /**
     * Evaluates a [Computed] node if dirty (or uninitialized), refreshing its memoized cache
     * and upstream signal/cell dependency sets without attaching to an outer [ReadScope].
     *
     * @param T Computed value type.
     * @param node The [Computed] node to evaluate or read from cache.
     * @return Up-to-date computed value.
     */
    internal fun <T> evaluateComputedUntracked(node: Computed<T>): T {
        if (!node.dirty && node.hasValue) {
            @Suppress("UNCHECKED_CAST")
            return node.cachedValue as T
        }
        val readSignals = linkedSetOf<Signal<*>>()
        val readCells = linkedSetOf<CellId>()
        val readSignalIds = linkedSetOf<String>()
        val scope = TrackingReadScope(
            onCellRead = { readCells.add(it) },
            onSignalIdRead = { readSignalIds.add(it) },
            onSignalRead = { readSignals.add(it) },
        )
        val result = node.compute.invoke(scope)
        node.cachedValue = result
        node.hasValue = true
        node.dirty = false
        node.upstreamSignals.clear()
        node.upstreamSignals.addAll(readSignals)
        node.upstreamCellIds.clear()
        node.upstreamCellIds.addAll(readCells)
        node.upstreamSignalIds.clear()
        node.upstreamSignalIds.addAll(readSignalIds)
        return result
    }

    /**
     * Executes an atomic MVCC transaction. Evaluates relevant domain invariants against the tentative
     * overlay BEFORE committing; rolls back cleanly with zero DOM patches on any violation.
     *
     * If the Chronicle was previously rewound via [timeTravel], committing a new transaction
     * truncates any future revisions ahead of [currentRevision].
     *
     * @param intentName Name of the triggering intent recorded in [RevisionEntry] and [CausalOrigin].
     * @param intentPayloadJson JSON-serialized intent payload for auditability and replay.
     * @param coalescePolicy Optional [CoalescePolicy] allowing rapid consecutive commits with the
     *   same key to merge into the current head revision.
     * @param mutate Mutation block writing tentative cell changes through [WriteScope].
     * @return [TransactionOutcome.Committed] if all invariants passed, or [TransactionOutcome.Rejected]
     *   with the failing [InvariantViolation]s.
     */
    @OptIn(BlokInternal::class)
    fun transact(
        intentName: String,
        intentPayloadJson: String = "{}",
        coalescePolicy: CoalescePolicy? = null,
        mutate: WriteScope.() -> Unit,
    ): TransactionOutcome {
        captureInitialBaselineIfEmpty()
        val overlay = linkedMapOf<CellId, Any?>()
        val writeScope = OverlayWriteScope(
            parentReadScope = null,
            overlay = overlay,
            recordedCells = linkedSetOf(),
        )
        writeScope.mutate()

        val violations = evaluateInvariantsAgainstOverlay(
            parentReadScope = null,
            overlay = overlay,
            forceAll = false,
            isDryRun = false,
        )
        if (violations.isNotEmpty()) {
            rejectedTransactionCount++
            return TransactionOutcome.Rejected(violations)
        }

        val deltas = computeDeltas(overlay)
        val topEntry = historyLog.lastOrNull()
        val canCoalesce = coalescePolicy != null &&
            topEntry != null &&
            topEntry.revision == currentRevision &&
            lastCoalesceKey == coalescePolicy.key &&
            lastCoalesceMark != null &&
            lastCoalesceMark!!.elapsedNow().inWholeMilliseconds <= coalescePolicy.windowMs

        if (canCoalesce && topEntry != null) {
            val targetRev = topEntry.revision
            val existingChanges = rawDeltasByRevision.getOrPut(targetRev) { mutableListOf() }
            val existingByCell = existingChanges.associateBy { it.cellId }.toMutableMap()
            val existingDeltasByCell = topEntry.mutatedCells.associateBy { it.cellId }.toMutableMap()

            for (delta in deltas) {
                val cell = cells[delta.cellId] ?: continue
                val prevRaw = cell.rawValue
                val prevOrigin = cell.lastOrigin
                val proposedRaw = overlay[delta.cellId]

                val priorChange = existingByCell[delta.cellId]
                val priorDelta = existingDeltasByCell[delta.cellId]
                val originalBeforeRepr = priorDelta?.before ?: delta.before
                val originalBeforeRaw = priorChange?.beforeRaw ?: prevRaw
                val originalBeforeOrigin = priorChange?.beforeOrigin ?: prevOrigin

                val newOrigin = CausalOrigin(
                    revision = targetRev,
                    intentName = intentName,
                    intentSummary = intentPayloadJson,
                    previousValueRepr = originalBeforeRepr,
                    newValueRepr = delta.after,
                )
                cell.rawValue = proposedRaw
                cell.lastOrigin = newOrigin

                existingByCell[delta.cellId] = RawCellChange(
                    cellId = delta.cellId,
                    beforeRaw = originalBeforeRaw,
                    afterRaw = proposedRaw,
                    beforeOrigin = originalBeforeOrigin,
                    afterOrigin = newOrigin,
                )
                existingDeltasByCell[delta.cellId] = CellDelta(
                    cellId = delta.cellId,
                    before = originalBeforeRepr,
                    after = delta.after,
                )
            }

            rawDeltasByRevision[targetRev] = existingByCell.values.toMutableList()
            val mergedCellDeltas = existingDeltasByCell.values.toList()
            if (targetRev in checkpoints) {
                checkpoints[targetRev] = captureSnapshot()
            }

            val changedCellIds = deltas.map { it.cellId }.toSet()
            val patchCount = invalidateAndNotify(changedCellIds)

            val updatedEntry = topEntry.copy(
                intentName = intentName,
                intentPayloadJson = intentPayloadJson,
                mutatedCells = mergedCellDeltas,
                bindingPatches = topEntry.bindingPatches + patchCount,
            )
            historyLog[historyLog.lastIndex] = updatedEntry
            lastCoalesceKey = coalescePolicy!!.key
            lastCoalesceMark = TimeSource.Monotonic.markNow()
            revisionListeners.toList().forEach { it(targetRev) }
            return TransactionOutcome.Committed(updatedEntry)
        }

        val nextRev = currentRevision.inc()
        val parentRev = currentRevision
        if (nextRev <= latestKnownRevision) {
            truncateFutureRevisions(nextRev)
        }

        val rawChanges = mutableListOf<RawCellChange>()
        for (delta in deltas) {
            val cell = cells[delta.cellId] ?: continue
            val beforeRaw = cell.rawValue
            val beforeOrigin = cell.lastOrigin
            val afterRaw = overlay[delta.cellId]
            val afterOrigin = CausalOrigin(
                revision = nextRev,
                intentName = intentName,
                intentSummary = intentPayloadJson,
                previousValueRepr = delta.before,
                newValueRepr = delta.after,
            )
            cell.rawValue = afterRaw
            cell.lastOrigin = afterOrigin
            rawChanges.add(
                RawCellChange(
                    cellId = delta.cellId,
                    beforeRaw = beforeRaw,
                    afterRaw = afterRaw,
                    beforeOrigin = beforeOrigin,
                    afterOrigin = afterOrigin,
                ),
            )
        }

        currentRevision = nextRev
        latestKnownRevision = nextRev
        rawDeltasByRevision[nextRev] = rawChanges
        if (nextRev.value % checkpointInterval == 0L) {
            checkpoints[nextRev] = captureSnapshot()
        }

        val changedCellIds = deltas.map { it.cellId }.toSet()
        val patchCount = invalidateAndNotify(changedCellIds)

        val entry = RevisionEntry(
            revision = nextRev,
            parentRevision = parentRev,
            timelineId = timelineId,
            intentName = intentName,
            intentPayloadJson = intentPayloadJson,
            mutatedCells = deltas,
            bindingPatches = patchCount,
        )
        historyLog.addLast(entry)
        evictExcessHistory()

        lastCoalesceKey = coalescePolicy?.key
        lastCoalesceMark = if (coalescePolicy != null) TimeSource.Monotonic.markNow() else null

        revisionListeners.toList().forEach { it(nextRev) }
        return TransactionOutcome.Committed(entry)
    }

    /**
     * Zero-mutation MVCC dry-run used for simulated guards and speculative previews.
     *
     * CRITICAL: When [parentReadScope] is provided (e.g. inside a `Computed<SimulationVerdict>`),
     * every read of an unmodified or mutated cell delegates to [parentReadScope], so the caller's
     * reactive graph subscribes to every cell inspected by both [mutate] and all [DomainInvariant]s.
     *
     * @param intentName Label included in [SimulationVerdict.Allowed.summary].
     * @param parentReadScope Optional outer [ReadScope] to propagate dependency tracking into.
     * @param mutate Tentative mutation block evaluated against an isolated overlay.
     * @return [SimulationVerdict.Allowed] with predicted deltas, or [SimulationVerdict.Blocked] with violations.
     */
    fun dryRun(
        intentName: String,
        parentReadScope: ReadScope? = null,
        mutate: WriteScope.() -> Unit,
    ): SimulationVerdict {
        val overlay = linkedMapOf<CellId, Any?>()
        val writeScope = OverlayWriteScope(
            parentReadScope = parentReadScope,
            overlay = overlay,
            recordedCells = linkedSetOf(),
        )
        writeScope.mutate()

        val violations = evaluateInvariantsAgainstOverlay(
            parentReadScope = parentReadScope,
            overlay = overlay,
            forceAll = false,
            isDryRun = true,
        )
        if (violations.isNotEmpty()) {
            return SimulationVerdict.Blocked(violations)
        }

        val deltas = computeDeltas(overlay)
        val summary = if (deltas.isEmpty()) {
            "$intentName (no-op)"
        } else {
            "$intentName: ${deltas.size} cell(s) updated (${deltas.joinToString(", ") { it.cellId.value }})"
        }
        return SimulationVerdict.Allowed(predictedDeltas = deltas, summary = summary)
    }

    /**
     * Evaluates all registered [DomainInvariant]s against the current committed state.
     *
     * @return List of any [InvariantViolation]s detected (empty if state is valid).
     */
    fun auditCurrentInvariants(): List<InvariantViolation> {
        return evaluateInvariantsAgainstOverlay(
            parentReadScope = null,
            overlay = emptyMap(),
            forceAll = true,
            isDryRun = false,
        )
    }

    /**
     * Restores the Chronicle to any retained historical revision from the nearest prior checkpoint
     * plus forward sparse deltas, and surgically updates affected bindings.
     *
     * @param targetRevision Retained [RevisionId] to seek to.
     * @return `true` if the revision was retained and restored; `false` if out of range or evicted.
     */
    fun timeTravel(targetRevision: RevisionId): Boolean {
        if (targetRevision.value < minRetainedRevision || targetRevision > latestKnownRevision) {
            return false
        }
        val cpEntry = checkpoints.entries
            .filter { it.key <= targetRevision }
            .maxByOrNull { it.key }
            ?: return false

        val values = cpEntry.value.values.toMutableMap()
        val origins = cpEntry.value.origins.toMutableMap()
        for (revNum in (cpEntry.key.value + 1L)..targetRevision.value) {
            val changes = rawDeltasByRevision[RevisionId(revNum)] ?: return false
            for (change in changes) {
                values[change.cellId] = change.afterRaw
                origins[change.cellId] = change.afterOrigin
            }
        }

        val changedIds = linkedSetOf<CellId>()
        for ((cellId, targetVal) in values) {
            val cell = cells[cellId] ?: continue
            if (cell.rawValue != targetVal) {
                cell.rawValue = targetVal
                changedIds.add(cellId)
            }
            cell.lastOrigin = origins[cellId]
        }
        currentRevision = targetRevision
        invalidateAndNotify(changedIds)
        revisionListeners.toList().forEach { it(targetRevision) }
        return true
    }

    /**
     * Exports raw cell values and origins so a forked Chronicle / Store can initialize in O(N_cells).
     *
     * @return Map of [CellId] to `(rawValue, lastOrigin)` pairs.
     */
    @BlokInternal
    fun exportRawSnapshot(): Map<CellId, Pair<Any?, CausalOrigin?>> {
        return cells.mapValues { (_, cell) -> cell.rawValue to cell.lastOrigin }
    }

    /**
     * Hydrates raw cell values and origins from another Chronicle snapshot (used for `fork()`),
     * resetting retained history and checkpoints to [baseRevision].
     *
     * @param snapshot Map exported by [exportRawSnapshot].
     * @param baseRevision Starting [RevisionId] for the hydrated timeline.
     */
    @BlokInternal
    fun importRawSnapshot(snapshot: Map<CellId, Pair<Any?, CausalOrigin?>>, baseRevision: RevisionId = RevisionId(0L)) {
        for ((cellId, pair) in snapshot) {
            val cell = cells[cellId] ?: continue
            cell.rawValue = pair.first
            cell.lastOrigin = pair.second
        }
        currentRevision = baseRevision
        minRetainedRevision = baseRevision.value
        latestKnownRevision = baseRevision
        baselineRevision = baseRevision
        lastCoalesceKey = null
        lastCoalesceMark = null
        historyLog.clear()
        rawDeltasByRevision.clear()
        checkpoints.clear()
        val snap = captureSnapshot()
        checkpoints[baseRevision] = snap
        baselineSnapshot = snap
        invalidateAllComputeds()
    }

    /**
     * Exports the current committed values of all serializable cells (registered via
     * [serializedCell], explicit `encoder`/`decoder`, or built-in primitive codecs) as a
     * `cellId -> JSON` map suitable for full-stack MVCC sync hydration and Flight Recorder baselines.
     *
     * @return Insertion-ordered map from cell ID string to serialized JSON string.
     */
    fun exportSerializedSnapshot(): Map<String, String> {
        val out = linkedMapOf<String, String>()
        for ((cellId, cell) in cells) {
            val encoded = cell.encodeAny(cell.rawValue) ?: continue
            out[cellId.value] = encoded
        }
        return out
    }

    /**
     * Exports the serialized cell values captured at [baselineRevision] — the exact state
     * immediately preceding the oldest retained entry in [history] after any
     * [ChronicleConfig.maxHistoryEntries] eviction.
     *
     * Used by `FlightRecorder` so post-eviction flight traces carry an exact mid-session
     * starting state before replaying retained [history] entries.
     *
     * @return Insertion-ordered map from cell ID string to serialized JSON string at [baselineRevision].
     */
    fun exportBaselineSerializedSnapshot(): Map<String, String> {
        val snap = baselineSnapshot ?: captureSnapshot()
        val out = linkedMapOf<String, String>()
        for ((cellId, cell) in cells) {
            val rawValue = if (snap.values.containsKey(cellId)) snap.values[cellId] else cell.rawValue
            val encoded = cell.encodeAny(rawValue) ?: continue
            out[cellId.value] = encoded
        }
        return out
    }

    /**
     * Hydrates serializable cell values from [snapshotJson] (produced by [exportSerializedSnapshot]
     * or [exportBaselineSerializedSnapshot]), resets retained history and checkpoints to
     * [baseRevision], surgically notifies affected [Computed]s and reactive bindings, and notifies
     * [onRevisionChanged] listeners.
     *
     * Unknown or non-serializable cell IDs in [snapshotJson] are ignored cleanly.
     *
     * @param snapshotJson Map of cell ID strings to serialized JSON cell values.
     * @param baseRevision Authoritative or baseline [RevisionId] assigned after hydration.
     * @return Number of registered serializable cells decoded and applied from [snapshotJson].
     */
    fun importSerializedSnapshot(
        snapshotJson: Map<String, String>,
        baseRevision: RevisionId = currentRevision,
    ): Int {
        val changedIds = linkedSetOf<CellId>()
        var appliedCount = 0
        for ((rawId, encoded) in snapshotJson) {
            val cellId = CellId(rawId)
            val cell = cells[cellId] ?: continue
            if (!cell.isSerializable) continue
            val decoded = cell.decodeRaw(encoded)
            appliedCount++
            if (cell.rawValue != decoded) {
                cell.rawValue = decoded
                changedIds.add(cellId)
            }
            cell.lastOrigin = null
        }

        currentRevision = baseRevision
        minRetainedRevision = baseRevision.value
        latestKnownRevision = baseRevision
        baselineRevision = baseRevision
        lastCoalesceKey = null
        lastCoalesceMark = null
        historyLog.clear()
        rawDeltasByRevision.clear()
        checkpoints.clear()
        val snap = captureSnapshot()
        checkpoints[baseRevision] = snap
        baselineSnapshot = snap

        if (changedIds.isNotEmpty()) {
            invalidateAndNotify(changedIds)
        } else {
            invalidateAllComputeds()
        }
        revisionListeners.toList().forEach { it(baseRevision) }
        return appliedCount
    }

    /**
     * Returns structured read-only snapshots of all registered cells and their causal origins.
     *
     * @return Insertion-ordered list of [CellSnapshotInfo] entries.
     */
    fun inspectCells(): List<CellSnapshotInfo> = cells.values.map { cell ->
        CellSnapshotInfo(
            cellId = cell.id,
            label = cell.label,
            valueRepr = cell.formatAny(cell.rawValue),
            lastOrigin = cell.lastOrigin,
        )
    }

    /**
     * Backward causal DAG traversal explaining why any [Signal] ([Cell], [Computed], or internal
     * signal) holds its current value.
     *
     * @param signal Root signal to explain.
     * @param maxDepth Maximum recursive depth for expanding upstream [Computed] dependencies.
     * @return Root [CausalProofNode] containing formatted values, origins, and upstream proof trees.
     */
    @OptIn(BlokInternal::class)
    fun explainSignal(signal: Signal<*>, maxDepth: Int = 5): CausalProofNode {
        return when (signal) {
            is Cell<*> -> CausalProofNode(
                kind = "Cell",
                id = signal.id.value,
                label = signal.label,
                currentValue = signal.formatAny(signal.rawValue),
                origin = signal.lastOrigin,
            )
            is Computed<*> -> {
                val valueStr = signal.formatCurrent()
                val children = if (maxDepth > 0) {
                    signal.upstreamSignals.map { explainSignal(it, maxDepth - 1) }
                } else {
                    emptyList()
                }
                CausalProofNode(
                    kind = "Computed",
                    id = signal.id.value,
                    label = signal.label,
                    currentValue = valueStr,
                    upstream = children,
                )
            }
            is KeyedSignal<*> -> CausalProofNode(
                kind = "KeyedSignal",
                id = signal.id,
                label = signal.label,
                currentValue = signal.rawValue.toString(),
            )
            else -> CausalProofNode(
                kind = "Constant",
                id = signal.signalId,
                label = signal.label,
                currentValue = signal.currentUntracked().toString(),
            )
        }
    }

    @OptIn(BlokInternal::class)
    private fun evaluateInvariantsAgainstOverlay(
        parentReadScope: ReadScope?,
        overlay: Map<CellId, Any?>,
        forceAll: Boolean = false,
        isDryRun: Boolean = false,
    ): List<InvariantViolation> {
        val violations = mutableListOf<InvariantViolation>()
        for (inv in invariants) {
            if (!forceAll && inv.trackedCells.isNotEmpty() && inv.trackedCells.none { it in overlay }) {
                continue
            }
            invariantEvaluationsCount++
            val touchedCells = linkedSetOf<CellId>()
            val scope = OverlayReadScope(
                parentReadScope = parentReadScope,
                overlay = overlay,
                recordedCells = touchedCells,
            )
            when (val verdict = inv.check.invoke(scope)) {
                is InvariantVerdict.Pass -> {
                    inv.trackedCells.addAll(touchedCells)
                }
                is InvariantVerdict.Fail -> {
                    inv.trackedCells.addAll(touchedCells)
                    violations.add(
                        InvariantViolation(
                            invariantId = inv.id,
                            description = inv.description,
                            message = verdict.message,
                            implicatedCells = touchedCells.toList(),
                        ),
                    )
                }
            }
        }
        return violations
    }

    private fun computeDeltas(overlay: Map<CellId, Any?>): List<CellDelta> {
        val deltas = mutableListOf<CellDelta>()
        for ((cellId, proposedValue) in overlay) {
            val cell = cells[cellId] ?: continue
            if (cell.rawValue != proposedValue) {
                deltas.add(
                    CellDelta(
                        cellId = cellId,
                        before = cell.formatAny(cell.rawValue),
                        after = cell.formatAny(proposedValue),
                    ),
                )
            }
        }
        return deltas
    }

    private fun invalidateAllComputeds() {
        for (computed in computeds.values) {
            computed.dirty = true
        }
    }

    private fun invalidateAndNotify(changedCells: Set<CellId>): Int {
        if (changedCells.isEmpty()) return 0
        val signalIds = changedCells.mapTo(linkedSetOf()) { "cell:${it.value}" }
        return invalidateAndNotifySignals(signalIds)
    }

    @OptIn(BlokInternal::class)
    private fun invalidateAndNotifySignals(changedSignalIds: Set<String>): Int {
        if (changedSignalIds.isEmpty()) return 0
        for (computed in computeds.values) {
            if (!computed.hasValue || computed.upstreamSignalIds.any { it in changedSignalIds }) {
                computed.dirty = true
            }
        }
        var patches = 0
        for (entry in bindings.values.toList()) {
            if (entry.active && entry.subscribedSignalIds.any { it in changedSignalIds }) {
                runBinding(entry)
                patches++
            }
        }
        totalBindingPatches += patches
        return patches
    }

    private fun captureInitialBaseline() {
        if (currentRevision == RevisionId(0L) && minRetainedRevision == 0L) {
            val snap = captureSnapshot()
            checkpoints[RevisionId(0L)] = snap
            baselineRevision = RevisionId(0L)
            baselineSnapshot = snap
        }
    }

    private fun captureInitialBaselineIfEmpty() {
        if (checkpoints.isEmpty()) {
            val snap = captureSnapshot()
            checkpoints[currentRevision] = snap
            if (baselineSnapshot == null) {
                baselineRevision = currentRevision
                baselineSnapshot = snap
            }
        }
    }

    private fun <T> inferPrimitiveCodec(initial: T): Pair<(T) -> String, (String) -> T>? {
        @Suppress("UNCHECKED_CAST")
        return when (initial) {
            is String -> (
                { v: T -> if (v == null) "null" else json.encodeToString(String.serializer(), v as String) } to
                    { raw: String -> (if (raw == "null") null else json.decodeFromString(String.serializer(), raw)) as T }
                )
            is Boolean -> (
                { v: T -> if (v == null) "null" else json.encodeToString(Boolean.serializer(), v as Boolean) } to
                    { raw: String -> (if (raw == "null") null else json.decodeFromString(Boolean.serializer(), raw)) as T }
                )
            is Int -> (
                { v: T -> if (v == null) "null" else json.encodeToString(Int.serializer(), v as Int) } to
                    { raw: String -> (if (raw == "null") null else json.decodeFromString(Int.serializer(), raw)) as T }
                )
            is Long -> (
                { v: T -> if (v == null) "null" else json.encodeToString(Long.serializer(), v as Long) } to
                    { raw: String -> (if (raw == "null") null else json.decodeFromString(Long.serializer(), raw)) as T }
                )
            is Double -> (
                { v: T -> if (v == null) "null" else json.encodeToString(Double.serializer(), v as Double) } to
                    { raw: String -> (if (raw == "null") null else json.decodeFromString(Double.serializer(), raw)) as T }
                )
            is Float -> (
                { v: T -> if (v == null) "null" else json.encodeToString(Float.serializer(), v as Float) } to
                    { raw: String -> (if (raw == "null") null else json.decodeFromString(Float.serializer(), raw)) as T }
                )
            else -> null
        }
    }

    private fun captureSnapshot(): RevisionSnapshot {
        return RevisionSnapshot(
            values = cells.mapValues { (_, cell) -> cell.rawValue },
            origins = cells.mapValues { (_, cell) -> cell.lastOrigin },
        )
    }

    private fun truncateFutureRevisions(fromInclusive: RevisionId) {
        while (historyLog.isNotEmpty() && historyLog.last().revision >= fromInclusive) {
            val removed = historyLog.removeLast()
            rawDeltasByRevision.remove(removed.revision)
        }
        checkpoints.keys.removeAll { it >= fromInclusive }
    }

    private fun evictExcessHistory() {
        while (historyLog.size > maxHistoryEntries) {
            val evictedEntry = historyLog.removeFirst()
            val evictedRev = evictedEntry.revision
            val evictedChanges = rawDeltasByRevision.remove(evictedRev).orEmpty()
            val newFirstRetained = historyLog.firstOrNull()?.revision
            minRetainedRevision = newFirstRetained?.value ?: latestKnownRevision.value

            // Advance the exact baseline snapshot to evictedRev (the parent revision of newFirstRetained)
            // BEFORE pruning checkpoints below newFirstRetained, so FlightRecorder always has the exact
            // starting state preceding historyLog.first().
            val snapshotAtEvicted: RevisionSnapshot? = checkpoints[evictedRev]
                ?: baselineSnapshot?.let { base ->
                    val nextValues = base.values.toMutableMap()
                    val nextOrigins = base.origins.toMutableMap()
                    for (change in evictedChanges) {
                        nextValues[change.cellId] = change.afterRaw
                        nextOrigins[change.cellId] = change.afterOrigin
                    }
                    RevisionSnapshot(nextValues, nextOrigins)
                }
            if (snapshotAtEvicted != null) {
                baselineRevision = evictedRev
                baselineSnapshot = snapshotAtEvicted
            }

            if (newFirstRetained != null && newFirstRetained in checkpoints) {
                checkpoints.keys.removeAll { it < newFirstRetained }
                rawDeltasByRevision.remove(newFirstRetained)
            } else if (evictedRev in checkpoints) {
                checkpoints.keys.removeAll { it < evictedRev }
            } else if (snapshotAtEvicted != null) {
                checkpoints.keys.removeAll { it < evictedRev }
                checkpoints[evictedRev] = snapshotAtEvicted
            }
        }
    }

    @OptIn(BlokInternal::class)
    private inner class DirectReadScope : ReadScope {
        override val <T> Signal<T>.value: T
            get() = when (this) {
                is Cell<T> -> this.rawValue
                is Computed<T> -> evaluateComputedUntracked(this)
                is KeyedSignal<T> -> this.rawValue
                else -> this.readTracked(this@DirectReadScope)
            }
    }

    @OptIn(BlokInternal::class)
    private inner class TrackingReadScope(
        private val onCellRead: (CellId) -> Unit,
        private val onSignalIdRead: (String) -> Unit,
        private val onSignalRead: (Signal<*>) -> Unit,
    ) : ReadScope {
        override val <T> Signal<T>.value: T
            get() = when (this) {
                is Cell<T> -> {
                    onSignalRead(this)
                    onCellRead(this.id)
                    onSignalIdRead(this.signalId)
                    this.rawValue
                }
                is Computed<T> -> {
                    onSignalRead(this)
                    onSignalIdRead(this.signalId)
                    val evaluated = evaluateComputedUntracked(this)
                    this.upstreamCellIds.forEach(onCellRead)
                    this.upstreamSignalIds.forEach(onSignalIdRead)
                    evaluated
                }
                is KeyedSignal<T> -> {
                    onSignalRead(this)
                    onSignalIdRead(this.signalId)
                    this.rawValue
                }
                else -> this.readTracked(this@TrackingReadScope)
            }
    }

    @OptIn(BlokInternal::class)
    private open inner class OverlayReadScope(
        protected val parentReadScope: ReadScope?,
        protected val overlay: Map<CellId, Any?>,
        protected val recordedCells: MutableSet<CellId>,
    ) : ReadScope {
        override val <T> Signal<T>.value: T
            get() = when (this) {
                is Cell<T> -> {
                    recordedCells.add(this.id)
                    if (overlay.containsKey(this.id)) {
                        // Also touch parentReadScope if present so dry-run guards subscribe to mutated cells too!
                        if (parentReadScope != null) {
                            with(parentReadScope) { this@value.value }
                        }
                        @Suppress("UNCHECKED_CAST")
                        overlay[this.id] as T
                    } else if (parentReadScope != null) {
                        with(parentReadScope) { this@value.value }
                    } else {
                        this.rawValue
                    }
                }
                is Computed<T> -> {
                    // Always re-evaluate computed inside overlay so tentative writes propagate cleanly!
                    this.compute.invoke(this@OverlayReadScope)
                }
                else -> this.readTracked(this@OverlayReadScope)
            }
    }

    private inner class OverlayWriteScope(
        parentReadScope: ReadScope?,
        overlay: MutableMap<CellId, Any?>,
        recordedCells: MutableSet<CellId>,
    ) : OverlayReadScope(parentReadScope, overlay, recordedCells), WriteScope {
        private val mutableOverlay = overlay
        override fun <T> Cell<T>.set(newValue: T) {
            recordedCells.add(this.id)
            if (parentReadScope != null) {
                with(parentReadScope) { this@set.value }
            }
            mutableOverlay[this.id] = newValue
        }
    }
}
