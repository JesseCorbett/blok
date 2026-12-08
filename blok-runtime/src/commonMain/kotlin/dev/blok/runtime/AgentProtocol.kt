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

/**
 * Serializable evaluation summary of a registered [dev.blok.chronicle.DomainInvariant]
 * captured inside an [AgentSnapshot].
 *
 * @property id Unique invariant identifier.
 * @property description Human-readable statement of the domain rule.
 * @property passed `true` when the invariant currently holds without violation.
 * @property violationMessage Diagnostic message explaining the failure when [passed] is `false`, or `null` if passed.
 */
@Serializable
data class InvariantStatusDto(
    val id: String,
    val description: String,
    val passed: Boolean,
    val violationMessage: String? = null,
)

/**
 * Serializable catalog entry describing a single typed intent supported by a [BlokSession].
 *
 * @property name Canonical intent name registered in the session's `IntentCodec`.
 * @property summary Human-readable description of what the intent accomplishes.
 * @property samplePayloads Representative JSON payloads sampled from the current session state.
 */
@Serializable
data class IntentCatalogEntryDto(
    val name: String,
    val summary: String,
    val samplePayloads: List<String>,
)

/**
 * Measured layout bounding box dimensions (in CSS pixels) of a rendered interactive control,
 * used by [dev.blok.spec.SemanticAuditor] to verify touch-target density compliance.
 *
 * @property width Rendered element width in CSS pixels.
 * @property height Rendered element height in CSS pixels.
 */
@Serializable
data class TargetRectDto(
    val width: Double,
    val height: Double,
)

/**
 * Metadata describing a live browser tab connected to the Agent Control Plane over `/agent/ws`.
 *
 * @property sessionId Unique identifier assigned to the browser tab session.
 * @property connectedAtMs Epoch timestamp in milliseconds when the WebSocket session connected.
 * @property userAgent User-agent string or client label reported for the browser session.
 */
@Serializable
data class BrowserSessionInfoDto(
    val sessionId: String,
    val connectedAtMs: Long,
    val userAgent: String = "browser",
)

/**
 * Complete serializable "Semantic Twin" snapshot of a [BlokSession] at a specific MVCC revision.
 *
 * Returned across headless verification, `window.__BLOK_AGENT__`, the in-browser Agent Cortex HUD,
 * HTTP `/agent/` endpoints, and the `blok_snapshot` MCP tool.
 *
 * @property blokId Identifier of the mounted [dev.blok.spec.BlokDefinition].
 * @property source Origin tag identifying where the snapshot was captured (e.g., `"headless"`, `"jvm-ssr"`, `"browser-live"`, `"mcp"`).
 * @property revision Current MVCC [dev.blok.chronicle.Chronicle] revision number.
 * @property timelineId Active Chronicle timeline identifier (main timeline or speculative fork).
 * @property themeMode Name of the currently active [dev.blok.style.ThemeMode] (e.g., `"Dark"`, `"Light"`).
 * @property totalBindingPatches Cumulative number of surgical reactive binding updates applied so far.
 * @property rejectedTransactions Cumulative number of transactions rejected by domain invariants.
 * @property cells Current inspected state of all registered Chronicle cells.
 * @property invariants Current pass/fail status of every registered domain invariant.
 * @property audit Full accessibility, contrast, and target-density audit report for the active semantic tree.
 * @property history Retained MVCC revision log entries.
 * @property intentCatalog Catalog of registered intents and sample payloads for agent discovery.
 * @property semanticTree Evaluated semantic node tree with resolved labels, values, and guard verdicts.
 * @property sessionId Identifier of the session that produced this snapshot.
 * @property measuredTargets Optional map of semantic node IDs to live measured browser target dimensions.
 * @property activeProjection Identifier of the currently active UI [ProjectionId].
 * @property availableProjections Identifiers of all UI projections declared by the [dev.blok.spec.BlokDefinition].
 */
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

/**
 * Backward causal provenance explanation answering why a semantic node is currently enabled,
 * disabled by a `SimulatedGuard`, or displaying its current value.
 *
 * @property found `true` if a node with [nodeId] exists in the active semantic topology.
 * @property nodeId Target semantic node identifier that was inspected.
 * @property kind Semantic node kind (e.g., `"button"`, `"textbox"`), or `null` if not found.
 * @property role ARIA role of the node, if applicable.
 * @property accessibleName Computed accessible name of the node, if available.
 * @property disabled `true` if the node is currently disabled explicitly or blocked by a guard.
 * @property guardReason Primary domain invariant failure message explaining why a guard blocked the action, if blocked.
 * @property predictedImpact Human-readable summary of predicted state changes if the action were dispatched.
 * @property causalProofs Upstream reactive dependency DAGs tracing signals back to originating cells and revisions.
 * @property summary Concise human- and agent-readable explanation of the node's current state.
 */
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

/**
 * Envelope requesting dispatch of a named intent with a serialized JSON payload.
 *
 * @property intentName Canonical intent name matching the session's `IntentCodec`.
 * @property payloadJson JSON-encoded intent payload (defaults to `"{}"`).
 */
@Serializable
data class DispatchRequestDto(
    val intentName: String,
    val payloadJson: String = "{}",
)

/**
 * Result of dispatching a single intent transaction against a [BlokSession].
 *
 * @property accepted `true` if the transaction committed; `false` if rejected by invariants or an unknown target.
 * @property revision Resulting MVCC revision number after the dispatch attempt.
 * @property intentName Name of the dispatched intent or synthetic node action label.
 * @property bindingPatches Number of reactive UI bindings patched by this transaction.
 * @property mutatedCells List of Chronicle cell deltas produced when [accepted] is `true`.
 * @property violations Domain invariant violations that caused rollback when [accepted] is `false`.
 */
@Serializable
data class DispatchResponseDto(
    val accepted: Boolean,
    val revision: Long,
    val intentName: String,
    val bindingPatches: Int = 0,
    val mutatedCells: List<CellDelta> = emptyList(),
    val violations: List<InvariantViolation> = emptyList(),
)

/**
 * Request payload for speculative multi-step simulation on a forked MVCC timeline.
 *
 * @property intents Ordered sequence of intents to execute speculatively against a cloned Chronicle fork.
 */
@Serializable
data class SimulateRequestDto(
    val intents: List<DispatchRequestDto>,
)

/**
 * Summary of semantic UI differences observed before and after a speculative simulation.
 *
 * @property newlyUnlockedActions IDs of interactive nodes that transitioned from disabled/blocked to enabled.
 * @property newlyBlockedActions IDs of interactive nodes that transitioned from enabled to disabled/blocked.
 * @property changedNodes IDs of nodes whose displayed value/label changed, or newly appeared nodes prefixed with `"+"`.
 */
@Serializable
data class SemanticDiffDto(
    val newlyUnlockedActions: List<String>,
    val newlyBlockedActions: List<String>,
    val changedNodes: List<String>,
)

/**
 * Result of executing a [SimulateRequestDto] against a forked MVCC timeline without mutating live state.
 *
 * @property allAccepted `true` if every simulated step committed without invariant rejection.
 * @property baseRevision Live MVCC revision number from which the speculative fork was branched.
 * @property steps Individual dispatch outcomes for each simulated intent in order.
 * @property netCellDeltas Aggregate state cell diffs between [baseRevision] and the final forked state.
 * @property semanticDiff Summary of unlocked/blocked actions and changed semantic nodes.
 * @property auditPassedAfter `true` if [dev.blok.spec.SemanticAuditor] passes on the resulting forked state.
 */
@Serializable
data class SimulateResponseDto(
    val allAccepted: Boolean,
    val baseRevision: Long,
    val steps: List<DispatchResponseDto>,
    val netCellDeltas: List<CellDelta>,
    val semanticDiff: SemanticDiffDto,
    val auditPassedAfter: Boolean,
)

/**
 * Request payload for rewinding or jumping a [BlokSession] to a retained historical MVCC revision.
 *
 * @property revision Target historical MVCC revision number.
 */
@Serializable
data class TimeTravelRequestDto(
    val revision: Long,
)

/**
 * Configuration request for running a deterministic [dev.blok.spec.ChaosExplorer] fuzzing burst.
 *
 * @property timelines Number of independent timelines to explore (default `80`).
 * @property stepsPerTimeline Maximum intent steps executed per timeline (default `20`).
 * @property seed Deterministic PRNG seed for reproducible exploration (default `0xB10C_A9E1L`).
 */
@Serializable
data class ChaosRequestDto(
    val timelines: Int = 80,
    val stepsPerTimeline: Int = 20,
    val seed: Long = 0xB10C_A9E1L,
)

/**
 * RPC request message sent from the Agent Control Plane over `/agent/ws` to a connected browser tab.
 *
 * @property requestId Unique correlation identifier echoed back in the matching [WsBridgeResponse].
 * @property op Operation name (`"snapshot"`, `"explain"`, `"dispatch"`, `"simulate"`, `"time-travel"`, or `"chaos"`).
 * @property nodeId Target semantic node ID when [op] is `"explain"`.
 * @property dispatch Dispatch payload when [op] is `"dispatch"`.
 * @property simulate Simulation payload when [op] is `"simulate"`.
 * @property timeTravel Time-travel payload when [op] is `"time-travel"`.
 * @property chaos Chaos exploration parameters when [op] is `"chaos"`.
 */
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

/**
 * RPC response message sent from a connected browser tab back over `/agent/ws` for a [WsBridgeRequest].
 *
 * @property requestId Correlation identifier matching the originating [WsBridgeRequest.requestId].
 * @property ok `true` if the operation succeeded; `false` if an error occurred or was blocked by `RuntimeMode.Production`.
 * @property payloadJson JSON-serialized operation response payload (or `"{}"` on failure).
 * @property error Human-readable error message when [ok] is `false`, or `null` on success.
 */
@Serializable
data class WsBridgeResponse(
    val requestId: String,
    val ok: Boolean,
    val payloadJson: String,
    val error: String? = null,
)
