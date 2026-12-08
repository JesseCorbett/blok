package dev.blok.chronicle

import kotlinx.serialization.Serializable
import kotlin.jvm.JvmInline

@Serializable
@JvmInline
value class RevisionId(val value: Long) : Comparable<RevisionId> {
    override fun compareTo(other: RevisionId): Int = value.compareTo(other.value)
    operator fun inc(): RevisionId = RevisionId(value + 1L)
    override fun toString(): String = "rev#$value"
}

@Serializable
@JvmInline
value class TimelineId(val value: String)

@Serializable
@JvmInline
value class CellId(val value: String)

@Serializable
@JvmInline
value class ComputedId(val value: String)

@Serializable
@JvmInline
value class NodeId(val value: String)

@Serializable
data class CausalOrigin(
    val revision: RevisionId,
    val intentName: String,
    val intentSummary: String,
    val previousValueRepr: String,
    val newValueRepr: String,
)

@Serializable
data class CellDelta(
    val cellId: CellId,
    val before: String,
    val after: String,
)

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

@Serializable
data class InvariantViolation(
    val invariantId: String,
    val description: String,
    val message: String,
    val implicatedCells: List<CellId> = emptyList(),
)

@Serializable
sealed interface InvariantVerdict {
    @Serializable
    data object Pass : InvariantVerdict

    @Serializable
    data class Fail(
        val message: String,
    ) : InvariantVerdict
}

@Serializable
sealed interface SimulationVerdict {
    val isAllowed: Boolean

    @Serializable
    data class Allowed(
        val predictedDeltas: List<CellDelta>,
        val summary: String,
    ) : SimulationVerdict {
        override val isAllowed: Boolean = true
    }

    @Serializable
    data class Blocked(
        val violations: List<InvariantViolation>,
    ) : SimulationVerdict {
        override val isAllowed: Boolean = false
        val primaryReason: String
            get() = violations.firstOrNull()?.let { "[${it.invariantId}] ${it.message}" } ?: "Blocked by invariant"
    }
}

@Serializable
sealed interface TransactionOutcome {
    @Serializable
    data class Committed(
        val entry: RevisionEntry,
    ) : TransactionOutcome

    @Serializable
    data class Rejected(
        val violations: List<InvariantViolation>,
    ) : TransactionOutcome
}

@Serializable
data class CausalProofNode(
    val kind: String,
    val id: String,
    val label: String,
    val currentValue: String,
    val origin: CausalOrigin? = null,
    val upstream: List<CausalProofNode> = emptyList(),
)

@Serializable
data class CellSnapshotInfo(
    val cellId: CellId,
    val label: String,
    val valueRepr: String,
    val lastOrigin: CausalOrigin? = null,
)

@Serializable
data class ChronicleConfig(
    val maxHistoryEntries: Int = 256,
    val checkpointInterval: Int = 32,
)

@Serializable
data class CoalescePolicy(
    val key: String,
    val windowMs: Long = 400L,
)
