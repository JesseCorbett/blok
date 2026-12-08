package dev.blok.chronicle

import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.serializer
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * A reactive value source tracked by [Chronicle].
 */
interface Signal<out T> {
    val signalId: String
    val label: String
    fun currentUntracked(): T
    fun readTracked(scope: ReadScope): T = currentUntracked()
}

/**
 * Immutable constant signal that introduces zero reactive dependencies.
 */
class ConstantSignal<out T>(
    private val constant: T,
    override val signalId: String = "const",
    override val label: String = "constant",
) : Signal<T> {
    override fun currentUntracked(): T = constant
}

fun <T> constSignal(value: T): Signal<T> = ConstantSignal(value)

/**
 * Read context that records exact fine-grained dependency edges when signals are accessed.
 */
interface ReadScope {
    val <T> Signal<T>.value: T
}

/**
 * Write context scoped exclusively to atomic [Chronicle.transact] and [Chronicle.dryRun] calls.
 */
interface WriteScope : ReadScope {
    fun <T> Cell<T>.set(newValue: T)
    fun <T> Cell<T>.update(transform: (T) -> T) {
        set(transform(this.value))
    }
}

/**
 * Addressable, MVCC-versioned state cell inside a [Chronicle].
 */
class Cell<T> internal constructor(
    internal val chronicle: Chronicle,
    val id: CellId,
    override val label: String,
    initialValue: T,
    internal val formatter: (T) -> String,
) : Signal<T> {
    override val signalId: String get() = "cell:${id.value}"
    internal var rawValue: T = initialValue
    var lastOrigin: CausalOrigin? = null
        internal set

    override fun currentUntracked(): T = rawValue

    internal fun formatAny(v: Any?): String {
        @Suppress("UNCHECKED_CAST")
        return formatter(v as T)
    }
}

/**
 * Memoized derived signal with automatic dynamic dependency tracking and causal provenance.
 */
class Computed<T> internal constructor(
    internal val chronicle: Chronicle,
    val id: ComputedId,
    override val label: String,
    internal val compute: ReadScope.() -> T,
    internal val formatter: (T) -> String = { it.toString() },
) : Signal<T> {
    override val signalId: String get() = "computed:${id.value}"
    internal var cachedValue: T? = null
    internal var hasValue: Boolean = false
    internal var dirty: Boolean = true
    internal val upstreamSignals: MutableSet<Signal<*>> = linkedSetOf()
    internal val upstreamCellIds: MutableSet<CellId> = linkedSetOf()
    internal val upstreamSignalIds: MutableSet<String> = linkedSetOf()

    override fun currentUntracked(): T = chronicle.evaluateComputedUntracked(this)

    internal fun formatCurrent(): String = formatter(currentUntracked())
}

/**
 * Lightweight O(1) reactive signal for high-frequency or keyed UI state (e.g. list item props)
 * that updates dependent [Computed]s and bindings without creating an MVCC [RevisionEntry].
 */
class KeyedSignal<T> internal constructor(
    internal val chronicle: Chronicle,
    val id: String,
    override val label: String,
    initialValue: T,
) : Signal<T> {
    override val signalId: String get() = "keyed:$id"
    internal var rawValue: T = initialValue
    internal var disposed: Boolean = false

    override fun currentUntracked(): T = rawValue

    fun updateValue(newValue: T): Int {
        if (disposed) return 0
        if (rawValue == newValue) return 0
        rawValue = newValue
        return chronicle.notifySignalChanged(signalId)
    }

    fun dispose() {
        if (disposed) return
        disposed = true
        chronicle.disposeKeyedSignal(id)
    }
}

/**
 * Formal domain invariant evaluated atomically before any MVCC transaction commits.
 */
data class DomainInvariant(
    val id: String,
    val description: String,
    val check: ReadScope.() -> InvariantVerdict,
    val trackedCells: MutableSet<CellId> = linkedSetOf(),
)

/**
 * Surgical binding subscription (DOM attribute, text node, CSS custom property, keyed list, etc.).
 */
class BindingHandle internal constructor(
    val id: String,
    private val disposeFn: () -> Unit,
) {
    fun dispose() = disposeFn()
}

private class BindingEntry(
    val id: String,
    val run: ReadScope.() -> Unit,
    val subscribedCells: MutableSet<CellId> = linkedSetOf(),
    val subscribedSignalIds: MutableSet<String> = linkedSetOf(),
    var active: Boolean = true,
)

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
    private var lastCoalesceKey: String? = null
    private var lastCoalesceMark: TimeMark? = null

    var currentRevision: RevisionId = RevisionId(0L)
        private set
    var totalBindingPatches: Long = 0L
        private set
    var rejectedTransactionCount: Long = 0L
        private set
    var invariantEvaluationsCount: Long = 0L
        private set

    val history: List<RevisionEntry> get() = historyLog.toList()
    val registeredInvariants: List<DomainInvariant> get() = invariants.toList()

    fun historySize(): Int = historyLog.size
    fun checkpointCount(): Int = checkpoints.size
    fun activeComputedCount(): Int = computeds.size
    fun activeKeyedSignalCount(): Int = keyedSignals.size

    fun <T> cell(
        id: String,
        initial: T,
        label: String = id,
        formatter: (T) -> String = { it.toString() },
    ): Cell<T> {
        val cellId = CellId(id)
        val cell = Cell(this, cellId, label, initial, formatter)
        @Suppress("UNCHECKED_CAST")
        cells[cellId] = cell as Cell<Any?>
        captureInitialBaseline()
        return cell
    }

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
    )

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

    internal fun disposeKeyedSignal(id: String): Boolean {
        return keyedSignals.remove(id) != null
    }

    internal fun notifySignalChanged(signalId: String): Int {
        return invalidateAndNotifySignals(setOf(signalId))
    }

    fun registerInvariant(
        id: String,
        description: String,
        check: ReadScope.() -> InvariantVerdict,
    ) {
        invariants.removeAll { it.id == id }
        invariants.add(DomainInvariant(id, description, check))
    }

    fun onRevisionChanged(listener: (RevisionId) -> Unit): () -> Unit {
        revisionListeners.add(listener)
        return { revisionListeners.remove(listener) }
    }

    fun <T> readNow(block: ReadScope.() -> T): T {
        val scope = DirectReadScope()
        return scope.block()
    }

    /**
     * Subscribes a surgical reactive binding. Runs immediately once to establish initial DOM/state
     * and record exact cell dependencies, then re-runs ONLY when one of those cells changes.
     */
    fun subscribeBinding(id: String, block: ReadScope.() -> Unit): BindingHandle {
        val entry = BindingEntry(id = id, run = block)
        bindings[id] = entry
        runBinding(entry)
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
     */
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
     * Zero-mutation MVCC dry-run used by [SimulatedGuard] and speculative previews.
     *
     * CRITICAL: When [parentReadScope] is provided (e.g. inside a `Computed<SimulationVerdict>`),
     * every read of an unmodified cell delegates to [parentReadScope], so the caller's reactive
     * graph subscribes to every cell inspected by both [mutate] and all [DomainInvariant]s.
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
     * Evaluates all current domain invariants against the committed state.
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
     * Exports raw cell values & origins so a forked Chronicle / Store can initialize in O(N_cells).
     */
    fun exportRawSnapshot(): Map<CellId, Pair<Any?, CausalOrigin?>> {
        return cells.mapValues { (_, cell) -> cell.rawValue to cell.lastOrigin }
    }

    /**
     * Hydrates raw cell values & origins from another Chronicle snapshot (used for `fork()`).
     */
    fun importRawSnapshot(snapshot: Map<CellId, Pair<Any?, CausalOrigin?>>, baseRevision: RevisionId = RevisionId(0L)) {
        for ((cellId, pair) in snapshot) {
            val cell = cells[cellId] ?: continue
            cell.rawValue = pair.first
            cell.lastOrigin = pair.second
        }
        currentRevision = baseRevision
        minRetainedRevision = baseRevision.value
        latestKnownRevision = baseRevision
        lastCoalesceKey = null
        lastCoalesceMark = null
        historyLog.clear()
        rawDeltasByRevision.clear()
        checkpoints.clear()
        checkpoints[baseRevision] = captureSnapshot()
        invalidateAllComputeds()
    }

    /**
     * Returns structured snapshots of all registered cells and their causal origins.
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
     * Backward causal DAG traversal explaining why any Signal (Cell, Computed, or KeyedSignal) holds its value.
     */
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
                    if (!isDryRun) {
                        inv.trackedCells.clear()
                        inv.trackedCells.addAll(touchedCells)
                    } else {
                        inv.trackedCells.addAll(touchedCells)
                    }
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
            checkpoints[RevisionId(0L)] = captureSnapshot()
        }
    }

    private fun captureInitialBaselineIfEmpty() {
        if (checkpoints.isEmpty()) {
            checkpoints[currentRevision] = captureSnapshot()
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

            if (newFirstRetained != null && newFirstRetained in checkpoints) {
                checkpoints.keys.removeAll { it < newFirstRetained }
                rawDeltasByRevision.remove(newFirstRetained)
            } else if (evictedRev in checkpoints) {
                checkpoints.keys.removeAll { it < evictedRev }
            } else {
                val priorAnchorRev = checkpoints.keys.filter { it < evictedRev }.maxOrNull()
                val priorSnapshot = if (priorAnchorRev != null) checkpoints[priorAnchorRev] else null
                if (priorSnapshot != null) {
                    val nextValues = priorSnapshot.values.toMutableMap()
                    val nextOrigins = priorSnapshot.origins.toMutableMap()
                    for (change in evictedChanges) {
                        nextValues[change.cellId] = change.afterRaw
                        nextOrigins[change.cellId] = change.afterOrigin
                    }
                    checkpoints.keys.removeAll { it < evictedRev }
                    checkpoints[evictedRev] = RevisionSnapshot(nextValues, nextOrigins)
                }
            }
        }
    }

    private inner class DirectReadScope : ReadScope {
        override val <T> Signal<T>.value: T
            get() = when (this) {
                is Cell<T> -> this.rawValue
                is Computed<T> -> evaluateComputedUntracked(this)
                is KeyedSignal<T> -> this.rawValue
                else -> this.readTracked(this@DirectReadScope)
            }
    }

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
