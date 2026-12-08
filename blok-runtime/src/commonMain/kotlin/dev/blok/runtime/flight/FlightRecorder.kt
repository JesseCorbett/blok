package dev.blok.runtime.flight

import dev.blok.chronicle.RevisionId
import dev.blok.runtime.BlokSession
import dev.blok.spec.BlokDefinition
import dev.blok.spec.BlokScenario
import dev.blok.spec.BlokStore
import dev.blok.spec.IntentCodec
import dev.blok.spec.ScenarioResult
import dev.blok.spec.ScenarioStep
import dev.blok.spec.SemanticAuditor
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Execution mode controlling developer inspector tooling vs. locked-down production runtime.
 */
@Serializable
enum class RuntimeMode {
    /**
     * Full developer mode: mounts the Agent Cortex HUD toggle and allows mutating RPC operations
     * (`dispatch`, `clickNode`, `inputNode`, `timeTravel`) over `window.__BLOK_AGENT__` and `/agent/ws`.
     */
    Development,

    /**
     * Locked-down production mode: omits the Agent Cortex toggle button and rejects mutating
     * agent RPC operations while still permitting read-only snapshots, explanations, and flight-trace export.
     */
    Production,
}

/**
 * Single deterministic intent transition recorded by the MVCC [dev.blok.chronicle.Chronicle].
 *
 * @property revision MVCC revision number produced by committing this intent.
 * @property intentName Canonical intent name emitted by the session's [IntentCodec].
 * @property payloadJson JSON-serialized intent payload recorded at commit time.
 */
@Serializable
data class FlightIntentRecord(
    val revision: Long,
    val intentName: String,
    val payloadJson: String,
)

/**
 * Serializable production flight trace capturing a session's committed intent sequence and,
 * when older MVCC revisions were evicted by [dev.blok.chronicle.ChronicleConfig.maxHistoryEntries]
 * (`initialRevision > 0`), the serialized cell baseline snapshot at [initialRevision].
 *
 * @property blokId Identifier of the [dev.blok.spec.BlokDefinition] that generated this trace.
 * @property initialRevision Baseline MVCC revision before the first recorded intent in [entries].
 * @property currentRevision Latest MVCC revision at the time the trace was exported.
 * @property entries Ordered list of committed intent records suitable for deterministic replay.
 * @property baselineCellsJson Serialized Chronicle cell values at [initialRevision] (exported via
 *   [dev.blok.chronicle.Chronicle.exportBaselineSerializedSnapshot]) when `initialRevision > 0`;
 *   empty when the trace starts from fresh revision `0`.
 */
@Serializable
data class FlightTrace(
    val blokId: String,
    val initialRevision: Long,
    val currentRevision: Long,
    val entries: List<FlightIntentRecord>,
    val baselineCellsJson: Map<String, String> = emptyMap(),
)

/**
 * Exports live [BlokSession] MVCC Chronicle histories into portable JSON flight traces and
 * replays them deterministically (including mid-session baseline hydration after history eviction).
 */
object FlightRecorder {
    private val traceJson: Json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
        prettyPrint = true
    }

    /**
     * Captures the committed intent history of [session] as a structured [FlightTrace].
     *
     * When older revisions have been evicted (`initialRevision > 0`), [FlightTrace.baselineCellsJson]
     * is populated from [dev.blok.chronicle.Chronicle.exportBaselineSerializedSnapshot] so replay
     * reproduces the exact mid-session starting state before executing [FlightTrace.entries].
     *
     * @param Store Domain store type of the session.
     * @param I Intent type of the session.
     * @param E Async effect type of the session.
     * @param session Live [BlokSession] whose Chronicle revision log should be exported.
     * @return Portable [FlightTrace] containing baseline state (if needed) and all retained intent records.
     */
    fun <Store, I : Any, E : Any> exportTrace(session: BlokSession<Store, I, E>): FlightTrace {
        val history = session.chronicle.history
        val currentRev = session.chronicle.currentRevision.value
        val initialRev = history.firstOrNull()?.parentRevision?.value ?: currentRev
        val entries = history.map { entry ->
            FlightIntentRecord(
                revision = entry.revision.value,
                intentName = entry.intentName,
                payloadJson = entry.intentPayloadJson,
            )
        }
        val baselineCells = if (initialRev > 0L) {
            session.chronicle.exportBaselineSerializedSnapshot()
        } else {
            emptyMap()
        }
        return FlightTrace(
            blokId = session.definition.id,
            initialRevision = initialRev,
            currentRevision = currentRev,
            entries = entries,
            baselineCellsJson = baselineCells,
        )
    }

    /**
     * Serializes the committed intent history of [session] into a pretty-printed [FlightTrace] JSON string.
     *
     * @param Store Domain store type of the session.
     * @param I Intent type of the session.
     * @param E Async effect type of the session.
     * @param session Live [BlokSession] to export.
     * @return Pretty-printed JSON representation of the exported [FlightTrace].
     */
    fun <Store, I : Any, E : Any> exportJson(session: BlokSession<Store, I, E>): String {
        val trace = exportTrace(session)
        return traceJson.encodeToString(FlightTrace.serializer(), trace)
    }

    /**
     * Decodes a serialized [FlightTrace] JSON string previously produced by [exportJson].
     *
     * @param traceJson Serialized [FlightTrace] JSON string.
     * @return Decoded [FlightTrace].
     */
    fun decodeTrace(traceJson: String): FlightTrace =
        this.traceJson.decodeFromString(FlightTrace.serializer(), traceJson)

    /**
     * Hydrates [session]'s [dev.blok.chronicle.Chronicle] with [trace]'s mid-session baseline
     * snapshot when `trace.initialRevision > 0` and [FlightTrace.baselineCellsJson] is non-empty.
     *
     * @param Store Domain store type of [session].
     * @param I Intent type of [session].
     * @param E Async effect type of [session].
     * @param session Fresh [BlokSession] preparing to replay [trace].
     * @param trace Exported [FlightTrace] whose baseline should be hydrated.
     * @return Number of cells hydrated from [FlightTrace.baselineCellsJson] (`0` if starting from rev#0).
     */
    fun <Store, I : Any, E : Any> hydrateBaseline(
        session: BlokSession<Store, I, E>,
        trace: FlightTrace,
    ): Int {
        if (trace.initialRevision <= 0L || trace.baselineCellsJson.isEmpty()) return 0
        return session.chronicle.importSerializedSnapshot(
            snapshotJson = trace.baselineCellsJson,
            baseRevision = RevisionId(trace.initialRevision),
        )
    }

    /**
     * Deserializes a [FlightTrace] JSON payload and compiles it into a replayable [BlokScenario]
     * that hydrates any post-eviction baseline snapshot (for [BlokStore]-backed stores), dispatches
     * every recorded intent, and asserts zero semantic audit violations at the end.
     *
     * For stores that do not inherit from [BlokStore] when replaying post-eviction traces
     * (`initialRevision > 0`), use [replay] directly.
     *
     * @param Store Domain store type targeted by the replay scenario.
     * @param I Typed intent union decoded via [intentCodec].
     * @param traceJson Serialized [FlightTrace] JSON previously produced by [exportJson].
     * @param intentCodec Codec used to decode each recorded intent name and JSON payload.
     * @param name Human-readable scenario name for test reporting.
     * @return Deterministic [BlokScenario] ready to execute with `ScenarioRunner`.
     */
    fun <Store, I : Any> toScenario(
        traceJson: String,
        intentCodec: IntentCodec<I>,
        name: String = "Flight Recorder Replay",
    ): BlokScenario<Store, I> {
        val trace = decodeTrace(traceJson)
        val steps = buildList<ScenarioStep<Store, I>> {
            if (trace.initialRevision > 0L && trace.baselineCellsJson.isNotEmpty()) {
                add(
                    ScenarioStep.AssertState(
                        description = "Hydrate FlightTrace baseline at rev#${trace.initialRevision} (requires BlokStore or FlightRecorder.replay)",
                    ) { store ->
                        if (store is BlokStore) {
                            store.chronicle.importSerializedSnapshot(
                                snapshotJson = trace.baselineCellsJson,
                                baseRevision = RevisionId(trace.initialRevision),
                            )
                            true
                        } else {
                            false
                        }
                    },
                )
            }
            for (record in trace.entries) {
                val decodedIntent = intentCodec.decode(record.intentName, record.payloadJson)
                add(ScenarioStep.Dispatch(intent = decodedIntent, expectAccepted = true))
            }
            add(ScenarioStep.AssertNoAuditViolations())
        }
        return BlokScenario(
            name = name,
            steps = steps,
        )
    }

    /**
     * Instantiates a fresh [BlokSession] from [definition], hydrates any post-eviction
     * [FlightTrace.baselineCellsJson] at [FlightTrace.initialRevision], dispatches all recorded
     * intents in order, and verifies zero [SemanticAuditor] violations at completion.
     *
     * Works for all [BlokDefinition] store types (both [BlokStore] subclasses and plain stores).
     *
     * @param Store Domain store type of [definition].
     * @param I Typed intent union of [definition].
     * @param E Async effect type of [definition].
     * @param definition Target [BlokDefinition] to instantiate and replay against.
     * @param traceJson Serialized [FlightTrace] JSON previously produced by [exportJson].
     * @param name Human-readable scenario name reported in [ScenarioResult].
     * @param onSessionReady Optional callback receiving the replayed [BlokSession] after all
     *   steps and semantic audits succeed.
     * @return [ScenarioResult] indicating pass/fail status, steps executed, and any failure reason.
     */
    fun <Store, I : Any, E : Any> replay(
        definition: BlokDefinition<Store, I, E>,
        traceJson: String,
        name: String = "Flight Recorder Replay",
        onSessionReady: ((BlokSession<Store, I, E>) -> Unit)? = null,
    ): ScenarioResult = replay(
        definition = definition,
        trace = decodeTrace(traceJson),
        name = name,
        onSessionReady = onSessionReady,
    )

    /**
     * Instantiates a fresh [BlokSession] from [definition], hydrates any post-eviction
     * [FlightTrace.baselineCellsJson] at [FlightTrace.initialRevision], dispatches all recorded
     * intents in order, and verifies zero [SemanticAuditor] violations at completion.
     *
     * @param Store Domain store type of [definition].
     * @param I Typed intent union of [definition].
     * @param E Async effect type of [definition].
     * @param definition Target [BlokDefinition] to instantiate and replay against.
     * @param trace Decoded [FlightTrace] to replay.
     * @param name Human-readable scenario name reported in [ScenarioResult].
     * @param onSessionReady Optional callback receiving the replayed [BlokSession] after all
     *   steps and semantic audits succeed.
     * @return [ScenarioResult] indicating pass/fail status, steps executed, and any failure reason.
     */
    fun <Store, I : Any, E : Any> replay(
        definition: BlokDefinition<Store, I, E>,
        trace: FlightTrace,
        name: String = "Flight Recorder Replay",
        onSessionReady: ((BlokSession<Store, I, E>) -> Unit)? = null,
    ): ScenarioResult {
        val session = BlokSession(definition)
        hydrateBaseline(session, trace)

        var stepsExecuted = 0
        for (record in trace.entries) {
            stepsExecuted++
            val decodedIntent = definition.intentCodec.decode(record.intentName, record.payloadJson)
            val response = session.dispatch(decodedIntent)
            if (!response.accepted) {
                return ScenarioResult(
                    scenarioName = name,
                    passed = false,
                    stepsExecuted = stepsExecuted,
                    failureReason = "Step #$stepsExecuted (${record.intentName}) rejected during FlightRecorder replay: ${response.violations.joinToString("; ") { "${it.invariantId}: ${it.message}" }}",
                )
            }
        }

        stepsExecuted++
        val audit = SemanticAuditor.audit(session.root, session.chronicle, definition.theme)
        if (!audit.passed) {
            return ScenarioResult(
                scenarioName = name,
                passed = false,
                stepsExecuted = stepsExecuted,
                failureReason = "Step #$stepsExecuted semantic audit failed: ${audit.violations.joinToString("; ") { "[${it.ruleId}] ${it.message}" }}",
            )
        }

        onSessionReady?.invoke(session)
        return ScenarioResult(
            scenarioName = name,
            passed = true,
            stepsExecuted = stepsExecuted,
        )
    }

    /**
     * Convenience alias for [toScenario] that builds a replayable [BlokScenario] from a serialized
     * Flight Recorder JSON trace.
     *
     * @param Store Domain store type targeted by the replay scenario.
     * @param I Typed intent union decoded via [intentCodec].
     * @param traceJson Serialized [FlightTrace] JSON previously produced by [exportJson].
     * @param intentCodec Codec used to decode each recorded intent name and JSON payload.
     * @param name Human-readable scenario name for test reporting.
     * @return Deterministic [BlokScenario] ready to execute with `ScenarioRunner`.
     */
    fun <Store, I : Any> fromFlightRecorder(
        traceJson: String,
        intentCodec: IntentCodec<I>,
        name: String = "Flight Recorder Replay",
    ): BlokScenario<Store, I> = toScenario(traceJson, intentCodec, name)
}
