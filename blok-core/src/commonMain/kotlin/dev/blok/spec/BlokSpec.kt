package dev.blok.spec

import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.CoalescePolicy
import dev.blok.chronicle.Computed
import dev.blok.chronicle.InvariantVerdict
import dev.blok.chronicle.ReadScope
import dev.blok.chronicle.Signal
import dev.blok.chronicle.SimulationVerdict
import dev.blok.chronicle.TransactionOutcome
import dev.blok.chronicle.WriteScope
import dev.blok.style.ThemeMode
import dev.blok.style.ThemeSpec
import dev.blok.topology.DocumentBuilder
import dev.blok.topology.DocumentRootNode
import dev.blok.topology.IntentGuardFactory
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Metadata and symbolic generator for an Intent variant so coding agents can discover
 * all legal transitions and [ChaosExplorer] can autonomously fuzz state spaces.
 */
data class IntentDescriptor<Store, I : Any>(
    val name: String,
    val summary: String,
    val sampleIntents: ReadScope.(Store) -> List<I>,
)

/**
 * Bidirectional JSON codec for typed Intents (used by HTTP/WS Agent Control Plane & Causal Logs).
 */
interface IntentCodec<I : Any> {
    fun intentName(intent: I): String
    fun encodePayload(intent: I): String
    fun decode(intentName: String, payloadJson: String): I
}

class JsonIntentCodec<I : Any>(
    private val serializer: KSerializer<I>,
    private val nameOf: (I) -> String,
    private val json: Json = Json { encodeDefaults = true; ignoreUnknownKeys = true },
) : IntentCodec<I> {
    override fun intentName(intent: I): String = nameOf(intent)
    override fun encodePayload(intent: I): String = json.encodeToString(serializer, intent)
    override fun decode(intentName: String, payloadJson: String): I = json.decodeFromString(serializer, payloadJson)
}

/**
 * Co-located formal behavioral scenario verified on the JVM without booting a browser.
 */
data class BlokScenario<Store, I : Any>(
    val name: String,
    val steps: List<ScenarioStep<Store, I>>,
)

sealed interface ScenarioStep<Store, I : Any> {
    data class Dispatch<Store, I : Any>(
        val intent: I,
        val expectAccepted: Boolean = true,
        val expectViolationId: String? = null,
    ) : ScenarioStep<Store, I>

    data class AssertState<Store, I : Any>(
        val description: String,
        val check: ReadScope.(Store) -> Boolean,
    ) : ScenarioStep<Store, I>

    data class AssertNoAuditViolations<Store, I : Any>(
        val description: String = "Semantic & OKLCH contrast audit must have zero violations",
    ) : ScenarioStep<Store, I>
}

/**
 * The atomic vertical unit of software in Blok:
 * co-locates typed fine-grained Cell Store, exhaustive Intents, Domain Invariants,
 * pure transition reducer, OKLCH ThemeSpec, Phantom-Typed Semantic Topology, and proof scenarios.
 */
class BlokDefinition<Store, I : Any, E : Any>(
    val id: String,
    val description: String,
    val theme: ThemeSpec,
    val intentCodec: IntentCodec<I>,
    val createStore: (Chronicle) -> Store,
    val intentDescriptors: List<IntentDescriptor<Store, I>>,
    val registerInvariants: (Chronicle, Store) -> Unit,
    val transition: WriteScope.(Store, I) -> List<E>,
    val titleSignal: (Store) -> Signal<String>,
    val themeModeSignal: (Store) -> Signal<ThemeMode>,
    val buildTopology: DocumentBuilder<I>.(Store) -> Unit,
    val scenarios: List<BlokScenario<Store, I>> = emptyList(),
    val coalescePolicy: (I) -> CoalescePolicy? = { null },
) {
    fun instantiate(
        chronicle: Chronicle = Chronicle(),
        hydrateFrom: Chronicle? = null,
    ): BlokInstance<Store, I, E> {
        val store = createStore(chronicle)
        registerInvariants(chronicle, store)
        if (hydrateFrom != null) {
            chronicle.importRawSnapshot(hydrateFrom.exportRawSnapshot(), hydrateFrom.currentRevision)
        }
        val guardFactory = object : IntentGuardFactory<I> {
            override val chronicle: Chronicle = chronicle
            override fun guardFor(nodeId: String, produceIntent: () -> I): Computed<SimulationVerdict> {
                return chronicle.computed(
                    id = "guard.$nodeId",
                    label = "SimulatedGuard($nodeId)",
                    formatter = { verdict ->
                        when (verdict) {
                            is SimulationVerdict.Allowed -> "Allowed: ${verdict.summary}"
                            is SimulationVerdict.Blocked -> "Blocked: ${verdict.primaryReason}"
                        }
                    },
                ) {
                    val candidate = produceIntent()
                    val name = intentCodec.intentName(candidate)
                    chronicle.dryRun(intentName = name, parentReadScope = this) {
                        transition(this, store, candidate)
                    }
                }
            }
        }
        val docBuilder = DocumentBuilder(
            id = id,
            title = titleSignal(store),
            themeMode = themeModeSignal(store),
            guardFactory = guardFactory,
        )
        docBuilder.buildTopology(store)
        val root = docBuilder.build()
        return BlokInstance(
            definition = this,
            chronicle = chronicle,
            store = store,
            root = root,
        )
    }
}

class BlokInstance<Store, I : Any, E : Any>(
    val definition: BlokDefinition<Store, I, E>,
    val chronicle: Chronicle,
    val store: Store,
    val root: DocumentRootNode,
) {
    val emittedEffects: MutableList<E> = mutableListOf()
    private val effectListeners = mutableListOf<(List<E>) -> Unit>()

    fun onEffectsCommitted(listener: (List<E>) -> Unit): () -> Unit {
        effectListeners.add(listener)
        return { effectListeners.remove(listener) }
    }

    fun dispatch(intent: I): TransactionOutcome {
        val name = definition.intentCodec.intentName(intent)
        val payload = definition.intentCodec.encodePayload(intent)
        val policy = definition.coalescePolicy(intent)
        var pendingEffects: List<E> = emptyList()
        val outcome = chronicle.transact(
            intentName = name,
            intentPayloadJson = payload,
            coalescePolicy = policy,
        ) {
            pendingEffects = definition.transition(this, store, intent)
        }
        if (outcome is TransactionOutcome.Committed && pendingEffects.isNotEmpty()) {
            emittedEffects.addAll(pendingEffects)
            effectListeners.toList().forEach { it(pendingEffects) }
        }
        return outcome
    }

    fun fork(branchName: String = "fork"): BlokInstance<Store, I, E> {
        val forkedChronicle = Chronicle(
            timelineId = dev.blok.chronicle.TimelineId(branchName),
            json = chronicle.json,
            config = chronicle.config,
        )
        return definition.instantiate(chronicle = forkedChronicle, hydrateFrom = chronicle)
    }
}

@Serializable
data class ScenarioResult(
    val scenarioName: String,
    val passed: Boolean,
    val stepsExecuted: Int,
    val failureReason: String? = null,
)

object ScenarioRunner {
    fun <Store, I : Any, E : Any> runAll(definition: BlokDefinition<Store, I, E>): List<ScenarioResult> {
        return definition.scenarios.map { scenario -> runScenario(definition, scenario) }
    }

    fun <Store, I : Any, E : Any> runScenario(
        definition: BlokDefinition<Store, I, E>,
        scenario: BlokScenario<Store, I>,
    ): ScenarioResult {
        val instance = definition.instantiate()
        var stepCount = 0
        for (step in scenario.steps) {
            stepCount++
            when (step) {
                is ScenarioStep.Dispatch -> {
                    val outcome = instance.dispatch(step.intent)
                    val accepted = outcome is TransactionOutcome.Committed
                    if (accepted != step.expectAccepted) {
                        return ScenarioResult(
                            scenarioName = scenario.name,
                            passed = false,
                            stepsExecuted = stepCount,
                            failureReason = "Step #$stepCount expected accepted=${step.expectAccepted} but got $outcome",
                        )
                    }
                    if (step.expectViolationId != null && outcome is TransactionOutcome.Rejected) {
                        val matched = outcome.violations.any { it.invariantId == step.expectViolationId }
                        if (!matched) {
                            return ScenarioResult(
                                scenarioName = scenario.name,
                                passed = false,
                                stepsExecuted = stepCount,
                                failureReason = "Step #$stepCount expected violation '${step.expectViolationId}' but got ${outcome.violations.map { it.invariantId }}",
                            )
                        }
                    }
                }
                is ScenarioStep.AssertState -> {
                    val ok = instance.chronicle.readNow { step.check(this, instance.store) }
                    if (!ok) {
                        return ScenarioResult(
                            scenarioName = scenario.name,
                            passed = false,
                            stepsExecuted = stepCount,
                            failureReason = "Step #$stepCount state assertion failed: ${step.description}",
                        )
                    }
                }
                is ScenarioStep.AssertNoAuditViolations -> {
                    val audit = SemanticAuditor.audit(instance.root, instance.chronicle, definition.theme)
                    if (!audit.passed) {
                        return ScenarioResult(
                            scenarioName = scenario.name,
                            passed = false,
                            stepsExecuted = stepCount,
                            failureReason = "Step #$stepCount semantic audit failed: ${audit.violations.joinToString("; ") { "[${it.ruleId}] ${it.message}" }}",
                        )
                    }
                }
            }
        }
        return ScenarioResult(scenarioName = scenario.name, passed = true, stepsExecuted = stepCount)
    }
}
