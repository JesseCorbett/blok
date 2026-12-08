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
import dev.blok.contract.BlokContract
import dev.blok.contract.ProjectionId
import dev.blok.style.ThemeMode
import dev.blok.style.ThemeSpec
import dev.blok.topology.DocumentBuilder
import dev.blok.topology.DocumentRootNode
import dev.blok.topology.IntentGuardFactory
import dev.blok.topology.TopologyScope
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

private val NoOpTopology: DocumentBuilder<Any>.(Any?) -> Unit = {}

@Suppress("UNCHECKED_CAST")
private fun <S, I : Any> noOpTopology(): DocumentBuilder<I>.(S) -> Unit =
    NoOpTopology as DocumentBuilder<I>.(S) -> Unit

/**
 * The atomic vertical unit of software in Blok:
 * co-locates typed fine-grained Cell Store, exhaustive Intents, Domain Invariants,
 * pure transition reducer, OKLCH ThemeSpec, optional [BlokContract], multi-projection
 * Phantom-Typed Semantic Topologies, and proof scenarios.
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
    val buildTopology: DocumentBuilder<I>.(Store) -> Unit = noOpTopology(),
    val scenarios: List<BlokScenario<Store, I>> = emptyList(),
    val coalescePolicy: (I) -> CoalescePolicy? = { null },
    val contractFactory: ((Store) -> BlokContract)? = null,
    val projections: Map<ProjectionId, TopologyScope.(Store) -> Unit> = emptyMap(),
    val defaultProjection: ProjectionId = ProjectionId.Default,
) {
    fun allProjections(): Map<ProjectionId, TopologyScope.(Store) -> Unit> {
        val result = linkedMapOf<ProjectionId, TopologyScope.(Store) -> Unit>()
        val hasExplicitBuildTopology = buildTopology !== NoOpTopology
        if (projections.isEmpty() || (hasExplicitBuildTopology && defaultProjection !in projections)) {
            result[defaultProjection] = { store ->
                if (this is DocumentBuilder<*>) {
                    @Suppress("UNCHECKED_CAST")
                    (this as DocumentBuilder<I>).buildTopology(store)
                }
            }
        }
        result.putAll(projections)
        return result
    }

    internal fun createGuardFactory(chronicle: Chronicle, store: Store): IntentGuardFactory<I> =
        object : IntentGuardFactory<I> {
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

    internal fun buildDocumentFor(
        store: Store,
        guardFactory: IntentGuardFactory<I>,
        contract: BlokContract?,
        projectionId: ProjectionId,
    ): DocumentRootNode {
        val allProj = allProjections()
        val projection = allProj[projectionId]
            ?: throw IllegalArgumentException(
                "Unknown projection '${projectionId.value}' for blok '$id'. Available: ${allProj.keys.map { it.value }}",
            )
        val docBuilder = DocumentBuilder(
            id = id,
            title = titleSignal(store),
            themeMode = themeModeSignal(store),
            guardFactory = guardFactory,
            theme = theme,
            contract = contract,
            projectionId = projectionId,
        )
        docBuilder.projection(store)
        return docBuilder.buildDocument()
    }

    fun instantiate(
        chronicle: Chronicle = Chronicle(),
        hydrateFrom: Chronicle? = null,
        initialProjectionId: ProjectionId? = null,
    ): BlokInstance<Store, I, E> {
        val store = createStore(chronicle)
        registerInvariants(chronicle, store)
        if (hydrateFrom != null) {
            chronicle.importRawSnapshot(hydrateFrom.exportRawSnapshot(), hydrateFrom.currentRevision)
        }
        val guardFactory = createGuardFactory(chronicle, store)
        val contract = contractFactory?.invoke(store)
        val allProj = allProjections()
        val resolvedProjection = initialProjectionId
            ?: if (defaultProjection in allProj) defaultProjection else allProj.keys.first()
        val root = buildDocumentFor(
            store = store,
            guardFactory = guardFactory,
            contract = contract,
            projectionId = resolvedProjection,
        )
        return BlokInstance(
            definition = this,
            chronicle = chronicle,
            store = store,
            root = root,
            contract = contract,
            initialProjectionId = resolvedProjection,
            guardFactory = guardFactory,
        )
    }
}

class BlokInstance<Store, I : Any, E : Any>(
    val definition: BlokDefinition<Store, I, E>,
    val chronicle: Chronicle,
    val store: Store,
    root: DocumentRootNode,
    val contract: BlokContract? = root.contract,
    initialProjectionId: ProjectionId = root.projectionId,
    private val guardFactory: IntentGuardFactory<I>? = null,
) {
    var root: DocumentRootNode = root
        private set

    val document: DocumentRootNode
        get() = root

    var activeProjectionId: ProjectionId = initialProjectionId
        private set

    val availableProjections: Set<ProjectionId>
        get() = definition.allProjections().keys

    val emittedEffects: MutableList<E> = mutableListOf()
    private val effectListeners = mutableListOf<(List<E>) -> Unit>()
    private val projectionListeners = mutableListOf<(ProjectionId, DocumentRootNode) -> Unit>()

    fun onEffectsCommitted(listener: (List<E>) -> Unit): () -> Unit {
        effectListeners.add(listener)
        return { effectListeners.remove(listener) }
    }

    fun onProjectionChanged(listener: (ProjectionId, DocumentRootNode) -> Unit): () -> Unit {
        projectionListeners.add(listener)
        return { projectionListeners.remove(listener) }
    }

    fun buildDocument(projectionId: ProjectionId = activeProjectionId): DocumentRootNode {
        val gf = guardFactory ?: definition.createGuardFactory(chronicle, store)
        return definition.buildDocumentFor(
            store = store,
            guardFactory = gf,
            contract = contract,
            projectionId = projectionId,
        )
    }

    /**
     * Switches the active projection without mutating [Chronicle] state or revision history.
     */
    fun switchProjection(projectionId: ProjectionId): DocumentRootNode {
        val newDoc = buildDocument(projectionId)
        activeProjectionId = projectionId
        root = newDoc
        projectionListeners.toList().forEach { it(projectionId, newDoc) }
        return newDoc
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
        return definition.instantiate(
            chronicle = forkedChronicle,
            hydrateFrom = chronicle,
            initialProjectionId = activeProjectionId,
        )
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
