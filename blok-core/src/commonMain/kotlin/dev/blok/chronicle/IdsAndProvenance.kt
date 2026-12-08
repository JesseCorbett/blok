package dev.blok.chronicle

import kotlinx.serialization.Serializable
import kotlin.jvm.JvmInline

/**
 * Monotonically increasing MVCC revision identifier within a [Chronicle] timeline.
 *
 * Every committed [Chronicle.transact] call advances the revision by one (unless coalesced via
 * [CoalescePolicy]), enabling deterministic time-travel, delta replay, and causal provenance.
 *
 * @property value Non-negative sequential revision number, starting at `0L` for the initial baseline.
 */
@Serializable
@JvmInline
value class RevisionId(val value: Long) : Comparable<RevisionId> {
    /** Compares this revision chronologically against [other] by [value]. */
    override fun compareTo(other: RevisionId): Int = value.compareTo(other.value)

    /** Returns the next sequential [RevisionId] (`value + 1L`). */
    operator fun inc(): RevisionId = RevisionId(value + 1L)

    /** Formats this revision as `"rev#<value>"` for logs, diagnostics, and proofs. */
    override fun toString(): String = "rev#$value"
}

/**
 * Identifier for an isolated [Chronicle] timeline (for example, `"main"` or a forked simulation branch).
 *
 * @property value Human-readable timeline identifier.
 */
@Serializable
@JvmInline
value class TimelineId(val value: String)

/**
 * Unique identifier for a mutable MVCC [Cell] registered in a [Chronicle].
 *
 * @property value Stable cell key used in deltas, snapshots, and provenance records.
 */
@Serializable
@JvmInline
value class CellId(val value: String)

/**
 * Unique identifier for a memoized [Computed] derived signal registered in a [Chronicle].
 *
 * @property value Stable computed-signal key used in provenance graphs and diagnostics.
 */
@Serializable
@JvmInline
value class ComputedId(val value: String)

/**
 * Unique identifier for a Semantic IR node in a rendered Blok topology.
 *
 * @property value Stable node identifier used for surgical DOM bindings, hydration, and auditing.
 */
@Serializable
@JvmInline
value class NodeId(val value: String)

/**
 * Provenance record explaining the committed transaction that produced a [Cell]'s current value.
 *
 * @property revision The [RevisionId] in which the cell was mutated.
 * @property intentName Name of the intent or transaction that caused the mutation.
 * @property intentSummary Serialized payload or human-readable summary of the triggering intent.
 * @property previousValueRepr Formatted string representation of the cell value prior to the mutation.
 * @property newValueRepr Formatted string representation of the cell value after the mutation.
 */
@Serializable
data class CausalOrigin(
    val revision: RevisionId,
    val intentName: String,
    val intentSummary: String,
    val previousValueRepr: String,
    val newValueRepr: String,
)

/**
 * Formatted before-and-after change record for a single [Cell] mutated during a transaction or dry-run.
 *
 * @property cellId Identifier of the mutated [Cell].
 * @property before Formatted representation of the cell's value before the mutation.
 * @property after Formatted representation of the cell's value after the mutation.
 */
@Serializable
data class CellDelta(
    val cellId: CellId,
    val before: String,
    val after: String,
)

/**
 * Immutable audit log entry recorded in [Chronicle.history] for each committed MVCC revision.
 *
 * @property revision Revision identifier assigned to this commit.
 * @property parentRevision Immediately preceding revision, or `null` if none exists.
 * @property timelineId Timeline on which this revision was committed.
 * @property intentName Name of the intent that triggered this transaction.
 * @property intentPayloadJson JSON-serialized payload of the triggering intent.
 * @property mutatedCells List of formatted [CellDelta]s committed in this revision.
 * @property bindingPatches Total number of reactive bindings re-evaluated as a result of this revision.
 */
@Serializable
data class RevisionEntry(
    val revision: RevisionId,
    val parentRevision: RevisionId?,
    val timelineId: TimelineId,
    val intentName: String,
    val intentPayloadJson: String,
    val mutatedCells: List<CellDelta>,
    val bindingPatches: Int,
)

/**
 * Structured report describing a failed [DomainInvariant] check during a transaction, dry-run, or audit.
 *
 * @property invariantId Identifier of the violated [DomainInvariant].
 * @property description Human-readable specification of the invariant rule.
 * @property message Specific failure explanation returned by [InvariantVerdict.Fail].
 * @property implicatedCells List of [CellId]s read while evaluating the failing invariant.
 */
@Serializable
data class InvariantViolation(
    val invariantId: String,
    val description: String,
    val message: String,
    val implicatedCells: List<CellId> = emptyList(),
)

/**
 * Result of evaluating a [DomainInvariant] predicate against committed or tentative state.
 */
@Serializable
sealed interface InvariantVerdict {
    /** Indicates that the invariant holds for the inspected state. */
    @Serializable
    data object Pass : InvariantVerdict

    /**
     * Indicates that the invariant was violated.
     *
     * @property message Actionable explanation describing why the invariant failed.
     */
    @Serializable
    data class Fail(
        val message: String,
    ) : InvariantVerdict
}

/**
 * Result of a zero-mutation speculative [Chronicle.dryRun] simulation.
 */
@Serializable
sealed interface SimulationVerdict {
    /** `true` if the simulated transaction passed all domain invariants; `false` otherwise. */
    val isAllowed: Boolean

    /**
     * Simulation passed all [DomainInvariant] checks and would commit the listed deltas.
     *
     * @property predictedDeltas Formatted cell changes that would occur if committed.
     * @property summary Human-readable summary of the predicted mutation.
     */
    @Serializable
    data class Allowed(
        val predictedDeltas: List<CellDelta>,
        val summary: String,
    ) : SimulationVerdict {
        override val isAllowed: Boolean = true
    }

    /**
     * Simulation failed one or more [DomainInvariant] checks and would be rejected on commit.
     *
     * @property violations Non-empty list of [InvariantViolation]s explaining why the transition is blocked.
     */
    @Serializable
    data class Blocked(
        val violations: List<InvariantViolation>,
    ) : SimulationVerdict {
        override val isAllowed: Boolean = false

        /**
         * Formatted summary of the first violation (for tooltips, disabled-state explanations, or diagnostics).
         */
        val primaryReason: String
            get() = violations.firstOrNull()?.let { "[${it.invariantId}] ${it.message}" } ?: "Blocked by invariant"
    }
}

/**
 * Atomic outcome returned by [Chronicle.transact].
 */
@Serializable
sealed interface TransactionOutcome {
    /**
     * Transaction satisfied all domain invariants, updated state, and notified affected bindings.
     *
     * @property entry Audit record for the newly committed (or coalesced) revision.
     */
    @Serializable
    data class Committed(
        val entry: RevisionEntry,
    ) : TransactionOutcome

    /**
     * Transaction violated one or more domain invariants and was rolled back with zero state mutations
     * and zero binding patches.
     *
     * @property violations List of [InvariantViolation]s that blocked the commit.
     */
    @Serializable
    data class Rejected(
        val violations: List<InvariantViolation>,
    ) : TransactionOutcome
}

/**
 * Node in a backward causal provenance tree returned by [Chronicle.explainSignal].
 *
 * Traces how a [Signal] arrived at its current value through upstream [Computed] derivations
 * down to leaf [Cell]s and their [CausalOrigin]s.
 *
 * @property kind Signal category (`"Cell"`, `"Computed"`, `"KeyedSignal"`, or `"Constant"`).
 * @property id Stable identifier of the signal.
 * @property label Human-readable display label of the signal.
 * @property currentValue Formatted string representation of the signal's current value.
 * @property origin Last [CausalOrigin] that mutated this node, when [kind] is `"Cell"`.
 * @property upstream Upstream dependency proof nodes, populated when [kind] is `"Computed"`.
 */
@Serializable
data class CausalProofNode(
    val kind: String,
    val id: String,
    val label: String,
    val currentValue: String,
    val origin: CausalOrigin? = null,
    val upstream: List<CausalProofNode> = emptyList(),
)

/**
 * Read-only inspection snapshot of a single [Cell] returned by [Chronicle.inspectCells].
 *
 * @property cellId Unique identifier of the cell.
 * @property label Human-readable label of the cell.
 * @property valueRepr Formatted string representation of the cell's current value.
 * @property lastOrigin Most recent [CausalOrigin] that modified this cell, or `null` if unchanged since creation.
 */
@Serializable
data class CellSnapshotInfo(
    val cellId: CellId,
    val label: String,
    val valueRepr: String,
    val lastOrigin: CausalOrigin? = null,
)

/**
 * Retention and checkpointing configuration for a [Chronicle] instance.
 *
 * @property maxHistoryEntries Maximum number of [RevisionEntry] records retained in [Chronicle.history]
 *   before older entries are evicted and folded into anchor checkpoints. Coerced to at least `1`.
 * @property checkpointInterval Number of revisions between full MVCC [Cell] snapshot checkpoints
 *   used to bound [Chronicle.timeTravel] replay cost. Coerced to at least `1`.
 */
@Serializable
data class ChronicleConfig(
    val maxHistoryEntries: Int = 256,
    val checkpointInterval: Int = 32,
)

/**
 * Policy for coalescing rapid consecutive transactions (such as slider drags or typing) into a
 * single [RevisionEntry] in [Chronicle.history].
 *
 * @property key Grouping key; consecutive transactions with the same key within [windowMs] merge
 *   their deltas into the current head revision rather than allocating a new [RevisionId].
 * @property windowMs Maximum elapsed monotonic time in milliseconds between consecutive commits
 *   eligible for coalescing.
 */
@Serializable
data class CoalescePolicy(
    val key: String,
    val windowMs: Long = 400L,
)
