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
    Development,
    Production,
}

/**
 * Single deterministic intent transition recorded by the MVCC Chronicle.
 */
@Serializable
data class FlightIntentRecord(
    val revision: Long,
    val intentName: String,
    val payloadJson: String,
)

/**
 * Serializable production flight trace capturing a session's committed intent sequence.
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

    fun <Store, I : Any, E : Any> exportJson(session: BlokSession<Store, I, E>): String {
        val trace = exportTrace(session)
        return traceJson.encodeToString(FlightTrace.serializer(), trace)
    }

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

    fun <Store, I : Any> fromFlightRecorder(
        traceJson: String,
        intentCodec: IntentCodec<I>,
        name: String = "Flight Recorder Replay",
    ): BlokScenario<Store, I> = toScenario(traceJson, intentCodec, name)
}
