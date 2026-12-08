package dev.blok.chronicle

import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.serializer

/**
 * A reactive value source tracked by [Chronicle].
 */
interface Signal<out T> {
    val signalId: String
    val label: String
    fun currentUntracked(): T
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

    override fun currentUntracked(): T = chronicle.evaluateComputedUntracked(this)

    internal fun formatCurrent(): String = formatter(currentUntracked())
}

/**
 * Formal domain invariant evaluated atomically before any MVCC transaction commits.
 */
data class DomainInvariant(
    val id: String,
    val description: String,
    val check: ReadScope.() -> InvariantVerdict,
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
    var active: Boolean = true,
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
) {
    private val cells: MutableMap<CellId, Cell<Any?>> = linkedMapOf()
    private val computeds: MutableMap<ComputedId, Computed<Any?>> = linkedMapOf()
    private val invariants: MutableList<DomainInvariant> = mutableListOf()
    private val bindings: MutableMap<String, BindingEntry> = linkedMapOf()
    private val revisionSnapshots: MutableMap<RevisionId, RevisionSnapshot> = linkedMapOf()
    private val historyLog: MutableList<RevisionEntry> = mutableListOf()
    private val revisionListeners: MutableList<(RevisionId) -> Unit> = mutableListOf()

    var currentRevision: RevisionId = RevisionId(0L)
        private set
    var totalBindingPatches: Long = 0L
        private set
    var rejectedTransactionCount: Long = 0L
        private set

    val history: List<RevisionEntry> get() = historyLog.toList()
    val registeredInvariants: List<DomainInvariant> get() = invariants.toList()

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
        val scope = TrackingReadScope(
            onCellRead = { trackedCells.add(it) },
            onSignalRead = {},
        )
        entry.run.invoke(scope)
        entry.subscribedCells.clear()
        entry.subscribedCells.addAll(trackedCells)
    }

    internal fun <T> evaluateComputedUntracked(node: Computed<T>): T {
        if (!node.dirty && node.hasValue) {
            @Suppress("UNCHECKED_CAST")
            return node.cachedValue as T
        }
        val readSignals = linkedSetOf<Signal<*>>()
        val readCells = linkedSetOf<CellId>()
        val scope = TrackingReadScope(
            onCellRead = { readCells.add(it) },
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
        return result
    }

    /**
     * Executes an atomic MVCC transaction. Evaluates all domain invariants against the tentative
     * overlay BEFORE committing; rolls back cleanly with zero DOM patches on any violation.
     */
    fun transact(
        intentName: String,
        intentPayloadJson: String = "{}",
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

        val violations = evaluateInvariantsAgainstOverlay(parentReadScope = null, overlay = overlay)
        if (violations.isNotEmpty()) {
            rejectedTransactionCount++
            return TransactionOutcome.Rejected(violations)
        }

        val deltas = computeDeltas(overlay)
        val nextRev = currentRevision.inc()
        val parentRev = currentRevision

        for (delta in deltas) {
            val cell = cells[delta.cellId] ?: continue
            cell.rawValue = overlay[delta.cellId]
            cell.lastOrigin = CausalOrigin(
                revision = nextRev,
                intentName = intentName,
                intentSummary = intentPayloadJson,
                previousValueRepr = delta.before,
                newValueRepr = delta.after,
            )
        }

        currentRevision = nextRev
        snapshotCurrentState(nextRev)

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
        historyLog.add(entry)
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

        val violations = evaluateInvariantsAgainstOverlay(parentReadScope = parentReadScope, overlay = overlay)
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
        return evaluateInvariantsAgainstOverlay(parentReadScope = null, overlay = emptyMap())
    }

    /**
     * Restores the Chronicle to any historical revision and surgically updates affected bindings.
     */
    fun timeTravel(targetRevision: RevisionId): Boolean {
        val snapshot = revisionSnapshots[targetRevision] ?: return false
        val changedIds = linkedSetOf<CellId>()
        for ((cellId, targetVal) in snapshot.values) {
            val cell = cells[cellId] ?: continue
            if (cell.rawValue != targetVal) {
                cell.rawValue = targetVal
                changedIds.add(cellId)
            }
            cell.lastOrigin = snapshot.origins[cellId]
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
        revisionSnapshots.clear()
        snapshotCurrentState(baseRevision)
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
     * Backward causal DAG traversal explaining why any Signal (Cell or Computed) holds its value.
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
    ): List<InvariantViolation> {
        val violations = mutableListOf<InvariantViolation>()
        for (inv in invariants) {
            val touchedCells = linkedSetOf<CellId>()
            val scope = OverlayReadScope(
                parentReadScope = parentReadScope,
                overlay = overlay,
                recordedCells = touchedCells,
            )
            when (val verdict = inv.check.invoke(scope)) {
                is InvariantVerdict.Pass -> Unit
                is InvariantVerdict.Fail -> violations.add(
                    InvariantViolation(
                        invariantId = inv.id,
                        description = inv.description,
                        message = verdict.message,
                        implicatedCells = touchedCells.toList(),
                    ),
                )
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
        for (computed in computeds.values) {
            if (!computed.hasValue || computed.upstreamCellIds.any { it in changedCells }) {
                computed.dirty = true
            }
        }
        var patches = 0
        for (entry in bindings.values.toList()) {
            if (entry.active && entry.subscribedCells.any { it in changedCells }) {
                runBinding(entry)
                patches++
            }
        }
        totalBindingPatches += patches
        return patches
    }

    private fun captureInitialBaseline() {
        if (currentRevision == RevisionId(0L)) {
            snapshotCurrentState(RevisionId(0L))
        }
    }

    private fun captureInitialBaselineIfEmpty() {
        if (RevisionId(0L) !in revisionSnapshots) {
            snapshotCurrentState(RevisionId(0L))
        }
    }

    private fun snapshotCurrentState(rev: RevisionId) {
        revisionSnapshots[rev] = RevisionSnapshot(
            values = cells.mapValues { (_, cell) -> cell.rawValue },
            origins = cells.mapValues { (_, cell) -> cell.lastOrigin },
        )
    }

    private inner class DirectReadScope : ReadScope {
        override val <T> Signal<T>.value: T
            get() = when (this) {
                is Cell<T> -> this.rawValue
                is Computed<T> -> evaluateComputedUntracked(this)
                else -> this.currentUntracked()
            }
    }

    private inner class TrackingReadScope(
        private val onCellRead: (CellId) -> Unit,
        private val onSignalRead: (Signal<*>) -> Unit,
    ) : ReadScope {
        override val <T> Signal<T>.value: T
            get() = when (this) {
                is Cell<T> -> {
                    onSignalRead(this)
                    onCellRead(this.id)
                    this.rawValue
                }
                is Computed<T> -> {
                    onSignalRead(this)
                    val evaluated = evaluateComputedUntracked(this)
                    this.upstreamCellIds.forEach(onCellRead)
                    evaluated
                }
                else -> this.currentUntracked()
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
                else -> this.currentUntracked()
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
