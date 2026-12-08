package dev.blok.runtime

import dev.blok.chronicle.CausalProofNode
import dev.blok.chronicle.CellDelta
import dev.blok.chronicle.CellSnapshotInfo
import dev.blok.chronicle.InvariantViolation
import dev.blok.chronicle.RevisionEntry
import dev.blok.contract.ProjectionId
import dev.blok.spec.ChaosReport
import dev.blok.spec.EvaluatedSemanticNode
import dev.blok.spec.SemanticAuditReport
import kotlinx.serialization.Serializable

@Serializable
data class InvariantStatusDto(
    val id: String,
    val description: String,
    val passed: Boolean,
    val violationMessage: String? = null,
)

@Serializable
data class IntentCatalogEntryDto(
    val name: String,
    val summary: String,
    val samplePayloads: List<String>,
)

@Serializable
data class TargetRectDto(
    val width: Double,
    val height: Double,
)

@Serializable
data class BrowserSessionInfoDto(
    val sessionId: String,
    val connectedAtMs: Long,
    val userAgent: String = "browser",
)

@Serializable
data class AgentSnapshot(
    val blokId: String,
    val source: String,
    val revision: Long,
    val timelineId: String,
    val themeMode: String,
    val totalBindingPatches: Long,
    val rejectedTransactions: Long,
    val cells: List<CellSnapshotInfo>,
    val invariants: List<InvariantStatusDto>,
    val audit: SemanticAuditReport,
    val history: List<RevisionEntry>,
    val intentCatalog: List<IntentCatalogEntryDto>,
    val semanticTree: EvaluatedSemanticNode,
    val sessionId: String = "default",
    val measuredTargets: Map<String, TargetRectDto> = emptyMap(),
    val activeProjection: String = ProjectionId.Default.value,
    val availableProjections: List<String> = listOf(ProjectionId.Default.value),
)

@Serializable
data class NodeExplanationDto(
    val found: Boolean,
    val nodeId: String,
    val kind: String? = null,
    val role: String? = null,
    val accessibleName: String? = null,
    val disabled: Boolean = false,
    val guardReason: String? = null,
    val predictedImpact: String? = null,
    val causalProofs: List<CausalProofNode> = emptyList(),
    val summary: String,
)

@Serializable
data class DispatchRequestDto(
    val intentName: String,
    val payloadJson: String = "{}",
)

@Serializable
data class DispatchResponseDto(
    val accepted: Boolean,
    val revision: Long,
    val intentName: String,
    val bindingPatches: Int = 0,
    val mutatedCells: List<CellDelta> = emptyList(),
    val violations: List<InvariantViolation> = emptyList(),
)

@Serializable
data class SimulateRequestDto(
    val intents: List<DispatchRequestDto>,
)

@Serializable
data class SemanticDiffDto(
    val newlyUnlockedActions: List<String>,
    val newlyBlockedActions: List<String>,
    val changedNodes: List<String>,
)

@Serializable
data class SimulateResponseDto(
    val allAccepted: Boolean,
    val baseRevision: Long,
    val steps: List<DispatchResponseDto>,
    val netCellDeltas: List<CellDelta>,
    val semanticDiff: SemanticDiffDto,
    val auditPassedAfter: Boolean,
)

@Serializable
data class TimeTravelRequestDto(
    val revision: Long,
)

@Serializable
data class ChaosRequestDto(
    val timelines: Int = 80,
    val stepsPerTimeline: Int = 20,
    val seed: Long = 0xB10C_A9E1L,
)

@Serializable
data class WsBridgeRequest(
    val requestId: String,
    val op: String,
    val nodeId: String? = null,
    val dispatch: DispatchRequestDto? = null,
    val simulate: SimulateRequestDto? = null,
    val timeTravel: TimeTravelRequestDto? = null,
    val chaos: ChaosRequestDto? = null,
)

@Serializable
data class WsBridgeResponse(
    val requestId: String,
    val ok: Boolean,
    val payloadJson: String,
    val error: String? = null,
)
