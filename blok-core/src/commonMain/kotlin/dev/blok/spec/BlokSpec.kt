@file:OptIn(BlokInternal::class)

package dev.blok.spec

import dev.blok.BlokInternal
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
import dev.blok.style.MediaEnvironment
import dev.blok.style.MediaSignals
import dev.blok.style.ThemeMode
import dev.blok.style.ThemeSpec
import dev.blok.topology.DocumentRootNode
import dev.blok.topology.IntentGuardFactory
import dev.blok.topology.TopologyScope
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Metadata and symbolic generator for an Intent variant so coding agents can discover
 * all legal transitions and [ChaosExplorer] can autonomously fuzz state spaces.
 *
 * @param Store The store type read when synthesizing state-dependent sample intents.
 * @param I The typed intent hierarchy.
 * @property name Short canonical name of the intent variant (matching [IntentCodec.intentName]).
 * @property summary Human-readable description of what the intent does.
 * @property sampleIntents Reactive generator returning representative candidate intents for the current store state.
 */
data class IntentDescriptor<Store, I : Any>(
    val name: String,
    val summary: String,
    val sampleIntents: ReadScope.(Store) -> List<I>,
)

/**
 * Bidirectional JSON codec for typed Intents (used by HTTP/WS Agent Control Plane & Causal Logs).
 *
 * Prefer [AutoIntentCodec] for `@Serializable` sealed intent hierarchies to eliminate manual
 * name tables.
 *
 * @param I The typed intent hierarchy encoded and decoded by this codec.
 */
interface IntentCodec<I : Any> {
    /**
     * Returns the canonical short name identifying [intent] in causal logs, guard diagnostics,
     * and agent control-plane protocols.
     *
     * @param intent The intent instance to name.
     * @return Short intent identifier string.
     */
    fun intentName(intent: I): String

    /**
     * Serializes [intent] to a JSON payload string suitable for transport or causal recording.
     *
     * @param intent The intent instance to encode.
     * @return JSON representation of [intent].
     */
    fun encodePayload(intent: I): String

    /**
     * Decodes a typed intent instance from its [intentName] and JSON [payloadJson].
     *
     * @param intentName Canonical intent name supplied by the caller or transport envelope.
     * @param payloadJson JSON payload string representing the intent fields.
     * @return Decoded intent instance of type [I].
     */
    fun decode(intentName: String, payloadJson: String): I
}

/**
 * Simple [IntentCodec] backed by a `kotlinx.serialization` [KSerializer] and an explicit
 * [nameOf] extractor.
 *
 * For sealed hierarchies where discriminator normalization and automatic subtype discovery are
 * desired, prefer [AutoIntentCodec].
 *
 * @param I The `@Serializable` intent type.
 * @param serializer Serializer used for encoding and decoding [I].
 * @param nameOf Function mapping an intent instance to its canonical short name.
 * @param json The [Json] instance used for serialization.
 */
class JsonIntentCodec<I : Any>(
    private val serializer: KSerializer<I>,
    private val nameOf: (I) -> String,
    private val json: Json = Json { encodeDefaults = true; ignoreUnknownKeys = true },
) : IntentCodec<I> {
    /** Returns the canonical intent name produced by [nameOf]. */
    override fun intentName(intent: I): String = nameOf(intent)

    /** Encodes [intent] to JSON using [serializer] and [json]. */
    override fun encodePayload(intent: I): String = json.encodeToString(serializer, intent)

    /** Decodes [payloadJson] into [I] using [serializer] and [json]. */
    override fun decode(intentName: String, payloadJson: String): I = json.decodeFromString(serializer, payloadJson)
}

/**
 * Co-located formal behavioral scenario verified headlessly on the JVM (or JS/WasmJS)
 * without booting a browser.
 *
 * @param Store The store type under test.
 * @param I The typed intent hierarchy dispatched by scenario steps.
 * @property name Human-readable scenario name reported in [ScenarioResult].
 * @property steps Ordered sequence of [ScenarioStep] actions and assertions to execute.
 */
data class BlokScenario<Store, I : Any>(
    val name: String,
    val steps: List<ScenarioStep<Store, I>>,
)

/**
 * A single executable step inside a [BlokScenario].
 *
 * @param Store The store type under test.
 * @param I The typed intent hierarchy dispatched by [Dispatch] steps.
 */
sealed interface ScenarioStep<Store, I : Any> {
    /**
     * Dispatches [intent] through [BlokInstance.dispatch] and asserts whether the MVCC
     * transaction was accepted or rejected (and optionally which invariant fired).
     *
     * @property intent The intent instance to dispatch.
     * @property expectAccepted Whether the transaction is expected to commit (`true`) or reject (`false`).
     * @property expectViolationId When non-null and the transaction is rejected, requires a
     *   violation whose `invariantId` equals this value.
     */
    data class Dispatch<Store, I : Any>(
        val intent: I,
        val expectAccepted: Boolean = true,
        val expectViolationId: String? = null,
    ) : ScenarioStep<Store, I>

    /**
     * Evaluates a reactive state predicate inside [Chronicle.readNow] and fails the scenario
     * if it returns `false`.
     *
     * @property description Human-readable expectation shown in [ScenarioResult.failureReason] on failure.
     * @property check Reactive predicate evaluated against the instance's store.
     */
    data class AssertState<Store, I : Any>(
        val description: String,
        val check: ReadScope.(Store) -> Boolean,
    ) : ScenarioStep<Store, I>

    /**
     * Runs [SemanticAuditor.audit] against the instance's active document and fails the scenario
     * if any accessibility, contract, or OKLCH contrast violations exist.
     *
     * @property description Human-readable description of this audit gate.
     */
    data class AssertNoAuditViolations<Store, I : Any>(
        val description: String = "Semantic & OKLCH contrast audit must have zero violations",
    ) : ScenarioStep<Store, I>
}

private val NoOpTopology: TopologyScope.(Any?) -> Unit = {}

@Suppress("UNCHECKED_CAST")
private fun <S> noOpTopology(): TopologyScope.(S) -> Unit =
    NoOpTopology as TopologyScope.(S) -> Unit

/**
 * The atomic vertical unit of software in Blok:
 * co-locates typed fine-grained Cell Store, exhaustive Intents, Domain Invariants,
 * pure transition reducer, OKLCH [ThemeSpec], optional [BlokContract], multi-projection
 * topologies, and proof scenarios.
 *
 * @param Store The MVCC-backed state store type (typically a [BlokStore] subclass).
 * @param I The typed intent hierarchy handled by [transition].
 * @param E The typed side-effect hierarchy emitted by [transition].
 * @property id Stable identifier for this blok definition and its root semantic document.
 * @property description Human-readable summary of the feature or application.
 * @property theme OKLCH [ThemeSpec] governing palette tokens, contrast math, and touch-target density.
 * @property intentCodec Bidirectional codec for naming, serializing, and decoding [I].
 * @property createStore Factory constructing the [Store] bound to a [Chronicle].
 * @property intentDescriptors Exhaustive catalog of [IntentDescriptor]s used by [ChaosExplorer] and agent tooling.
 * @property registerInvariants Callback registering [dev.blok.chronicle.DomainInvariant] rules on the [Chronicle].
 * @property transition Pure MVCC state reducer executed inside [Chronicle.transact] and [Chronicle.dryRun], returning emitted effects [E].
 * @property titleSignal Selector providing the reactive document title [Signal].
 * @property themeModeSignal Selector providing the reactive [ThemeMode] [Signal].
 * @property buildTopology Legacy/default single-projection topology builder; used when [projections] is empty or omits [defaultProjection].
 * @property scenarios Co-located [BlokScenario] proof suites executable via [ScenarioRunner].
 * @property coalescePolicy Optional [CoalescePolicy] selector for merging rapid consecutive dispatches of an intent (e.g. text typing).
 * @property contractFactory Optional factory creating the [BlokContract] whose handles must be bijectively bound by every projection.
 * @property projections Named multi-projection topology builders (e.g. desktop, mobile, markup) sharing the same store and contract.
 * @property defaultProjection The [ProjectionId] chosen by [instantiate] when no explicit initial projection is requested.
 * @property fullBleedShell When `true`, omits the default `<main class="blok-main">` container padding/centering
 *   and auto-prepended `<h1 id="blok-main-heading">`, rendering a clean full-bleed `<div class="blok-root">`
 *   so multi-pane applications can own their own `<main>` landmark and `<h1>` heading.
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
    val buildTopology: TopologyScope.(Store) -> Unit = noOpTopology(),
    val scenarios: List<BlokScenario<Store, I>> = emptyList(),
    val coalescePolicy: (I) -> CoalescePolicy? = { null },
    val contractFactory: ((Store) -> BlokContract)? = null,
    val projections: Map<ProjectionId, TopologyScope.(Store) -> Unit> = emptyMap(),
    val defaultProjection: ProjectionId = ProjectionId.Default,
    val fullBleedShell: Boolean = false,
) {
    /**
     * Resolves the effective map of all available projections, combining [buildTopology] (when
     * [projections] is empty or omits [defaultProjection]) with [projections].
     *
     * @return Insertion-ordered map from [ProjectionId] to its topology builder.
     */
    @BlokInternal
    fun allProjections(): Map<ProjectionId, TopologyScope.(Store) -> Unit> {
        val result = linkedMapOf<ProjectionId, TopologyScope.(Store) -> Unit>()
        val hasExplicitBuildTopology = buildTopology !== NoOpTopology
        if (projections.isEmpty() || (hasExplicitBuildTopology && defaultProjection !in projections)) {
            result[defaultProjection] = buildTopology
        }
        result.putAll(projections)
        return result
    }

    /**
     * Creates an [IntentGuardFactory] backed by [Chronicle.dryRun] so every interactive node can
     * derive a reactive [Computed] [SimulationVerdict] directly from [transition] and all
     * registered domain invariants without duplicating guard predicates in UI code.
     *
     * @param chronicle The MVCC [Chronicle] used to host guard [Computed] signals and execute dry-runs.
     * @param store The instantiated [Store] passed into [transition].
     * @return An [IntentGuardFactory] wired to this definition's [transition] and [intentCodec].
     */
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

    /**
     * Builds a fresh Semantic IR [DocumentRootNode] for [projectionId] using a new [TopologyScope]
     * bound to [store], [guardFactory], and [contract].
     *
     * @param store The active store instance.
     * @param guardFactory Factory used to attach simulated-guard [Computed] signals to interactive nodes.
     * @param contract Optional [BlokContract] tracked for bijective handle-binding verification.
     * @param projectionId Identifier of the projection to build.
     * @param media Reactive [MediaSignals] bound to the resulting [TopologyScope].
     * @return The constructed [DocumentRootNode].
     * @throws IllegalArgumentException if [projectionId] is not defined on this [BlokDefinition].
     */
    internal fun buildDocumentFor(
        store: Store,
        guardFactory: IntentGuardFactory<I>,
        contract: BlokContract?,
        projectionId: ProjectionId,
        media: MediaSignals = MediaSignals.detached(theme.breakpoints),
    ): DocumentRootNode {
        val allProj = allProjections()
        val projection = allProj[projectionId]
            ?: throw IllegalArgumentException(
                "Unknown projection '${projectionId.value}' for blok '$id'. Available: ${allProj.keys.map { it.value }}",
            )
        val scope = TopologyScope(
            id = id,
            theme = theme,
            contract = contract,
            projectionId = projectionId,
            title = titleSignal(store),
            themeMode = themeModeSignal(store),
            guardFactory = guardFactory,
            media = media,
            fullBleedShell = fullBleedShell,
        )
        scope.projection(store)
        return scope.buildDocument()
    }

    /**
     * Instantiates a live [BlokInstance] from this definition.
     *
     * Creates the [Store] on [chronicle], registers domain invariants, optionally hydrates cell
     * state from [hydrateFrom], instantiates the optional [BlokContract], and builds the initial
     * projection's [DocumentRootNode].
     *
     * @param chronicle MVCC [Chronicle] backing the new instance; defaults to a fresh [Chronicle].
     * @param hydrateFrom Optional source [Chronicle] whose raw cell snapshot and revision are copied
     *   into [chronicle] after store/invariant registration (used for forking and SSR hydration).
     * @param initialProjectionId Optional projection to activate initially; defaults to [defaultProjection]
     *   (or the first available projection if [defaultProjection] is not present).
     * @param initialMedia Initial [MediaEnvironment] snapshot seeded into [BlokInstance.media]
     *   (defaults to [MediaEnvironment.Desktop]).
     * @return A fully initialized [BlokInstance].
     * @throws IllegalArgumentException if [initialProjectionId] is not a registered projection.
     */
    fun instantiate(
        chronicle: Chronicle = Chronicle(),
        hydrateFrom: Chronicle? = null,
        initialProjectionId: ProjectionId? = null,
        initialMedia: MediaEnvironment = MediaEnvironment.Desktop,
    ): BlokInstance<Store, I, E> {
        val store = createStore(chronicle)
        registerInvariants(chronicle, store)
        if (hydrateFrom != null) {
            chronicle.importRawSnapshot(hydrateFrom.exportRawSnapshot(), hydrateFrom.currentRevision)
        }
        val media = MediaSignals(chronicle, theme.breakpoints, initialMedia)
        val guardFactory = createGuardFactory(chronicle, store)
        val contract = contractFactory?.invoke(store)?.also { it.attachGuardFactory(guardFactory) }
        val allProj = allProjections()
        val resolvedProjection = initialProjectionId
            ?: if (defaultProjection in allProj) defaultProjection else allProj.keys.first()
        val root = buildDocumentFor(
            store = store,
            guardFactory = guardFactory,
            contract = contract,
            projectionId = resolvedProjection,
            media = media,
        )
        return BlokInstance(
            definition = this,
            chronicle = chronicle,
            store = store,
            root = root,
            contract = contract,
            initialProjectionId = resolvedProjection,
            guardFactory = guardFactory,
            media = media,
        )
    }
}

/**
 * Live runtime instance of a [BlokDefinition], pairing an MVCC [Chronicle], a typed [Store],
 * an optional [BlokContract], and the active Semantic IR [DocumentRootNode].
 *
 * Applications should construct instances via [BlokDefinition.instantiate] rather than invoking
 * the `@BlokInternal` primary constructor directly.
 *
 * @param Store The MVCC-backed state store type.
 * @param I The typed intent hierarchy dispatched via [dispatch].
 * @param E The typed side-effect hierarchy emitted by committed transactions.
 * @property definition The originating [BlokDefinition].
 * @property chronicle The MVCC [Chronicle] owning all cells, invariants, and revision history.
 * @property store The instantiated typed store bound to [chronicle].
 * @property contract Optional [BlokContract] shared across all projections of this instance.
 * @param root Initial [DocumentRootNode] for [initialProjectionId].
 * @param initialProjectionId The [ProjectionId] initially active on this instance.
 * @param guardFactory Optional pre-created [IntentGuardFactory] reused when building additional projections.
 * @property media Reactive [MediaSignals] bound to this instance's [chronicle].
 */
class BlokInstance<Store, I : Any, E : Any> @BlokInternal constructor(
    val definition: BlokDefinition<Store, I, E>,
    val chronicle: Chronicle,
    val store: Store,
    root: DocumentRootNode,
    val contract: BlokContract? = root.contract,
    initialProjectionId: ProjectionId = root.projectionId,
    private val guardFactory: IntentGuardFactory<I>? = null,
    val media: MediaSignals = MediaSignals(chronicle, definition.theme.breakpoints),
) {
    /** The currently active Semantic IR root document, updated by [switchProjection]. */
    var root: DocumentRootNode = root
        private set

    /** Alias for [root], representing the currently active Semantic IR document. */
    val document: DocumentRootNode
        get() = root

    /** Identifier of the currently active UI projection. */
    var activeProjectionId: ProjectionId = initialProjectionId
        private set

    /** All [ProjectionId]s available on [definition] that can be passed to [switchProjection]. */
    val availableProjections: Set<ProjectionId>
        get() = definition.allProjections().keys

    /**
     * Mutable log of all effects emitted by committed [dispatch] transactions on this instance.
     *
     * Exposed internally for runtime plumbing and test harnesses; application code should subscribe
     * via [onEffectsCommitted] or route side effects through `EffectRuntime`.
     */
    @BlokInternal
    val emittedEffects: MutableList<E> = mutableListOf()
    private val effectListeners = mutableListOf<(List<E>) -> Unit>()
    private val projectionListeners = mutableListOf<(ProjectionId, DocumentRootNode) -> Unit>()

    /**
     * Registers [listener] to be notified whenever a committed [dispatch] emits a non-empty list of effects.
     *
     * @param listener Callback receiving the batch of effects emitted by a single committed transaction.
     * @return Unsubscribe handle that removes [listener] when invoked.
     */
    fun onEffectsCommitted(listener: (List<E>) -> Unit): () -> Unit {
        effectListeners.add(listener)
        return { effectListeners.remove(listener) }
    }

    /**
     * Registers [listener] to be notified whenever [switchProjection] activates a new projection.
     *
     * @param listener Callback receiving the newly active [ProjectionId] and its built [DocumentRootNode].
     * @return Unsubscribe handle that removes [listener] when invoked.
     */
    fun onProjectionChanged(listener: (ProjectionId, DocumentRootNode) -> Unit): () -> Unit {
        projectionListeners.add(listener)
        return { projectionListeners.remove(listener) }
    }

    /**
     * Updates [media] to [environment] (clearing any browser `matchMedia` overrides) and
     * surgically patches dependent reactive bindings without creating an MVCC history revision.
     *
     * @param environment New [MediaEnvironment] snapshot.
     */
    fun updateMediaEnvironment(environment: MediaEnvironment) {
        media.updateEnvironment(environment)
    }

    /**
     * Builds a fresh [DocumentRootNode] for [projectionId] without altering [activeProjectionId]
     * or notifying projection listeners.
     *
     * Used internally by [switchProjection], [SemanticAuditor.auditAllProjections], and SSR renderers.
     *
     * @param projectionId Target projection to build; defaults to [activeProjectionId].
     * @return The newly built [DocumentRootNode].
     * @throws IllegalArgumentException if [projectionId] is not registered on [definition].
     */
    @BlokInternal
    fun buildDocument(projectionId: ProjectionId = activeProjectionId): DocumentRootNode {
        val gf = guardFactory ?: definition.createGuardFactory(chronicle, store)
        return definition.buildDocumentFor(
            store = store,
            guardFactory = gf,
            contract = contract,
            projectionId = projectionId,
            media = media,
        )
    }

    /**
     * Switches the active projection without mutating [Chronicle] state or revision history.
     *
     * Builds the target projection's [DocumentRootNode], updates [activeProjectionId] and [root],
     * and notifies all listeners registered via [onProjectionChanged].
     *
     * @param projectionId Target projection identifier.
     * @return The newly activated [DocumentRootNode].
     * @throws IllegalArgumentException if [projectionId] is not registered on [definition].
     */
    fun switchProjection(projectionId: ProjectionId): DocumentRootNode {
        val newDoc = buildDocument(projectionId)
        activeProjectionId = projectionId
        root = newDoc
        projectionListeners.toList().forEach { it(projectionId, newDoc) }
        return newDoc
    }

    /**
     * Executes [intent] atomically inside [Chronicle.transact] using [BlokDefinition.transition].
     *
     * If all domain invariants pass and the transaction commits, any returned effects are appended
     * and delivered to [onEffectsCommitted] listeners. If any invariant fails, the transaction rolls
     * back with zero state mutation and no effects are delivered.
     *
     * @param intent Typed intent to dispatch.
     * @return [TransactionOutcome.Committed] on success or [TransactionOutcome.Rejected] if blocked by an invariant.
     */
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

    /**
     * Creates an isolated speculative fork of this instance on a new [Chronicle] timeline hydrated
     * with the current cell snapshot and active projection.
     *
     * Mutations on the forked instance never affect the parent instance's [Chronicle].
     *
     * @param branchName Timeline identifier assigned to the forked [Chronicle].
     * @return A new [BlokInstance] cloned at the current state and revision.
     */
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
            initialMedia = media.environment.currentUntracked(),
        )
    }
}

/**
 * Outcome of executing a single [BlokScenario] via [ScenarioRunner].
 *
 * @property scenarioName Name of the executed [BlokScenario].
 * @property passed `true` if every step succeeded, `false` otherwise.
 * @property stepsExecuted Number of steps executed up to completion or the first failure.
 * @property failureReason Diagnostic message describing the first failed step, or `null` when [passed] is `true`.
 */
@Serializable
data class ScenarioResult(
    val scenarioName: String,
    val passed: Boolean,
    val stepsExecuted: Int,
    val failureReason: String? = null,
)

/**
 * Headless executor for co-located [BlokScenario] proof suites.
 *
 * Runs each scenario on a fresh [BlokInstance] so scenarios are completely isolated and deterministic.
 */
object ScenarioRunner {
    /**
     * Runs every [BlokScenario] declared on [definition.scenarios].
     *
     * @param definition The [BlokDefinition] whose scenarios should be executed.
     * @return List of [ScenarioResult]s in declaration order.
     */
    fun <Store, I : Any, E : Any> runAll(definition: BlokDefinition<Store, I, E>): List<ScenarioResult> {
        return definition.scenarios.map { scenario -> runScenario(definition, scenario) }
    }

    /**
     * Instantiates a fresh [BlokInstance] for [definition] and executes every step of [scenario]
     * in sequence, stopping at the first failure.
     *
     * @param definition The [BlokDefinition] under test.
     * @param scenario The behavioral scenario to verify.
     * @return [ScenarioResult] indicating pass/fail status, steps executed, and any failure reason.
     */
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
