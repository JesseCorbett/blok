package dev.blok.runtime.flight

import dev.blok.runtime.BlokSession
import dev.blok.spec.BlokScenario
import dev.blok.spec.IntentCodec
import dev.blok.spec.ScenarioStep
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
 * Serializable production flight trace capturing a session's committed intent sequence.
 *
 * @property blokId Identifier of the [dev.blok.spec.BlokDefinition] that generated this trace.
 * @property initialRevision Baseline MVCC revision before the first recorded intent in [entries].
 * @property currentRevision Latest MVCC revision at the time the trace was exported.
 * @property entries Ordered list of committed intent records suitable for deterministic replay.
 */
@Serializable
data class FlightTrace(
    val blokId: String,
    val initialRevision: Long,
    val currentRevision: Long,
    val entries: List<FlightIntentRecord>,
)

/**
 * Exports live [BlokSession] MVCC Chronicle histories into portable JSON flight traces and
 * compiles them back into deterministic [BlokScenario] replays for `ScenarioRunner`.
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
     * @param Store Domain store type of the session.
     * @param I Intent type of the session.
     * @param E Async effect type of the session.
     * @param session Live [BlokSession] whose Chronicle revision log should be exported.
     * @return Portable [FlightTrace] containing all retained committed intent records.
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
        return FlightTrace(
            blokId = session.definition.id,
            initialRevision = initialRev,
            currentRevision = currentRev,
            entries = entries,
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
     * Deserializes a [FlightTrace] JSON payload and compiles it into a replayable [BlokScenario]
     * that dispatches every recorded intent and asserts zero semantic audit violations at the end.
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
        val trace = this.traceJson.decodeFromString(FlightTrace.serializer(), traceJson)
        val steps = buildList<ScenarioStep<Store, I>> {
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
