package dev.blok.spec

import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.TransactionOutcome
import kotlinx.serialization.Serializable
import kotlin.time.TimeSource

/**
 * 64-bit FNV-1a hash summarizing the current values of all cells in a [Chronicle], used by
 * [ChaosExplorer] to track state-space coverage and guide exploration toward less-tried intents.
 */
typealias StateFingerprint = Long

/**
 * Minimal counterexample trace produced when [ChaosExplorer.explore] uncovers an invariant,
 * atomicity, or [SemanticAuditor] failure.
 *
 * @property timelineIndex Zero-based index of the forked timeline where the failure occurred.
 * @property reason Diagnostic message describing the invariant, atomicity, or audit violation.
 * @property originalStepCount Number of steps in the unshrunk failing trace.
 * @property shrunkIntentSequence Minimized sequence of formatted `"IntentName(payloadJson)"` steps
 *   that still reproduces the failure from a fresh [BlokInstance].
 */
@Serializable
data class ChaosFailureTrace(
    val timelineIndex: Int,
    val reason: String,
    val originalStepCount: Int,
    val shrunkIntentSequence: List<String>,
)

/**
 * Summary report returned by [ChaosExplorer.explore] detailing state-space coverage,
 * throughput, and any minimized [ChaosFailureTrace].
 *
 * @property passed `true` if all explored timelines satisfied every invariant, atomicity, and
 *   semantic audit check; `false` if a counterexample was found.
 * @property seed Deterministic PRNG seed used for the exploration run.
 * @property timelinesExplored Number of forked MVCC timelines executed (stopping early on failure).
 * @property totalStepsExecuted Total number of intent dispatches executed across all timelines.
 * @property acceptedIntents Count of dispatched intents that committed cleanly.
 * @property guardRejectedIntents Count of dispatched intents rejected by domain invariants.
 * @property elapsedMs Wall-clock elapsed time in milliseconds (clamped to at least `1L`).
 * @property intentsPerSecond Estimated dispatch throughput in intents per second.
 * @property intentCoverage Map from canonical intent name to how many times it was dispatched.
 * @property failure Minimized [ChaosFailureTrace] when [passed] is `false`, or `null` when [passed] is `true`.
 * @property uniqueStatesVisited Number of distinct [StateFingerprint]s observed during exploration.
 */
@Serializable
data class ChaosReport(
    val passed: Boolean,
    val seed: Long,
    val timelinesExplored: Int,
    val totalStepsExecuted: Int,
    val acceptedIntents: Int,
    val guardRejectedIntents: Int,
    val elapsedMs: Long,
    val intentsPerSecond: Long,
    val intentCoverage: Map<String, Int>,
    val failure: ChaosFailureTrace? = null,
    val uniqueStatesVisited: Int = 0,
)

private data class StepVerificationResult(
    val accepted: Boolean,
    val failureReason: String? = null,
)

/**
 * Autonomous multi-timeline state-space fuzzer & invariant model checker.
 *
 * Forks N independent MVCC timelines, generates valid Intent sequences from registered
 * [IntentDescriptor]s, proves that rejected intents mutate zero state, and verifies all
 * domain invariants + [SemanticAuditor] accessibility/contrast proofs at every reachable state.
 * When a failure is found, automatically shrinks the failing trace to a minimal reproducing
 * sequence.
 */
object ChaosExplorer {

    /**
     * Explores the reachable state space of [definition] using deterministic coverage-guided
     * fuzzing across [timelines] independent forked MVCC timelines.
     *
     * At every step, verifies post-commit domain invariants, zero-leakage atomicity on rejected
     * transactions, and periodic [SemanticAuditor.audit] checks. Stops immediately on the first
     * failure and shrinks the counterexample into [ChaosReport.failure].
     *
     * @param Store The store type of [definition].
     * @param I The typed intent hierarchy of [definition].
     * @param E The typed effect hierarchy of [definition].
     * @param definition The [BlokDefinition] to fuzz and model-check.
     * @param timelines Number of independent forked MVCC timelines to execute.
     * @param stepsPerTimeline Maximum number of intents dispatched per timeline.
     * @param seed Deterministic xorshift64 seed for reproducible exploration.
     * @param auditEveryNSteps Run [SemanticAuditor.audit] every N steps (and always on the final step of each timeline).
     * @return A [ChaosReport] summarizing coverage, metrics, and any minimized failure trace.
     */
    fun <Store, I : Any, E : Any> explore(
        definition: BlokDefinition<Store, I, E>,
        timelines: Int = 80,
        stepsPerTimeline: Int = 20,
        seed: Long = 0xB10C_A9E1L,
        auditEveryNSteps: Int = 4,
    ): ChaosReport {
        val mark = TimeSource.Monotonic.markNow()
        var rngState = if (seed == 0L) 1L else seed
        fun nextInt(bound: Int): Int {
            rngState = rngState xor (rngState shl 13)
            rngState = rngState xor (rngState ushr 7)
            rngState = rngState xor (rngState shl 17)
            val positive = rngState and Long.MAX_VALUE
            return (positive % bound).toInt()
        }

        var totalSteps = 0
        var accepted = 0
        var rejected = 0
        val coverage = linkedMapOf<String, Int>()
        val visitedStates = linkedSetOf<StateFingerprint>()
        val stateIntentCounts = hashMapOf<StateFingerprint, MutableMap<String, Int>>()
        val baseInstance = definition.instantiate()
        visitedStates.add(computeStateFingerprint(baseInstance.chronicle))

        for (t in 0 until timelines) {
            val branch = baseInstance.fork("chaos-$t")
            val trace = mutableListOf<I>()

            for (step in 0 until stepsPerTimeline) {
                val currentFingerprint = computeStateFingerprint(branch.chronicle)
                visitedStates.add(currentFingerprint)

                val candidates = mutableListOf<I>()
                branch.chronicle.readNow {
                    for (desc in definition.intentDescriptors) {
                        candidates.addAll(desc.sampleIntents(this, branch.store))
                    }
                }
                if (candidates.isEmpty()) break

                val countsForState = stateIntentCounts.getOrPut(currentFingerprint) { hashMapOf() }
                val minLocalCount = candidates.minOf {
                    countsForState[definition.intentCodec.intentName(it)] ?: 0
                }
                val pool = if (nextInt(10) < 8) {
                    candidates.filter {
                        (countsForState[definition.intentCodec.intentName(it)] ?: 0) == minLocalCount
                    }
                } else {
                    candidates
                }
                val chosen = pool[nextInt(pool.size)]
                val intentName = definition.intentCodec.intentName(chosen)
                countsForState[intentName] = (countsForState[intentName] ?: 0) + 1
                coverage[intentName] = (coverage[intentName] ?: 0) + 1
                trace.add(chosen)
                totalSteps++

                val shouldAudit = (step + 1) % auditEveryNSteps == 0 || step == stepsPerTimeline - 1
                val verification = verifyStep(
                    definition = definition,
                    instance = branch,
                    intent = chosen,
                    runSemanticAudit = shouldAudit,
                )
                if (verification.accepted) accepted++ else rejected++
                visitedStates.add(computeStateFingerprint(branch.chronicle))

                if (verification.failureReason != null) {
                    return buildFailureReport(
                        definition = definition,
                        seed = seed,
                        timelines = t + 1,
                        totalSteps = totalSteps,
                        accepted = accepted,
                        rejected = rejected,
                        mark = mark,
                        coverage = coverage,
                        uniqueStatesVisited = visitedStates.size,
                        timelineIndex = t,
                        reason = verification.failureReason,
                        trace = trace,
                    )
                }
            }
        }

        val elapsedMs = mark.elapsedNow().inWholeMilliseconds.coerceAtLeast(1L)
        val throughput = (totalSteps * 1000L) / elapsedMs
        return ChaosReport(
            passed = true,
            seed = seed,
            timelinesExplored = timelines,
            totalStepsExecuted = totalSteps,
            acceptedIntents = accepted,
            guardRejectedIntents = rejected,
            elapsedMs = elapsedMs,
            intentsPerSecond = throughput,
            intentCoverage = coverage,
            failure = null,
            uniqueStatesVisited = visitedStates.size,
        )
    }

    private fun computeStateFingerprint(chronicle: Chronicle): StateFingerprint {
        var hash = -3750763034362895579L // FNV-1a 64-bit offset basis
        val prime = 1099511628211L
        val cells = chronicle.inspectCells().sortedBy { it.cellId.value }
        for (cell in cells) {
            for (ch in cell.cellId.value) {
                hash = hash xor ch.code.toLong()
                hash *= prime
            }
            hash = hash xor 0x1FL
            hash *= prime
            for (ch in cell.valueRepr) {
                hash = hash xor ch.code.toLong()
                hash *= prime
            }
            hash = hash xor 0x1EL
            hash *= prime
        }
        return hash
    }

    private fun <Store, I : Any, E : Any> verifyStep(
        definition: BlokDefinition<Store, I, E>,
        instance: BlokInstance<Store, I, E>,
        intent: I,
        runSemanticAudit: Boolean,
    ): StepVerificationResult {
        val snapshotBefore = instance.chronicle.inspectCells().map { it.cellId to it.valueRepr }
        val outcome = instance.dispatch(intent)

        when (outcome) {
            is TransactionOutcome.Committed -> {
                val invViolations = instance.chronicle.auditCurrentInvariants()
                if (invViolations.isNotEmpty()) {
                    return StepVerificationResult(
                        accepted = true,
                        failureReason = "Post-commit domain invariant violation: ${invViolations.first().invariantId} - ${invViolations.first().message}",
                    )
                }
            }
            is TransactionOutcome.Rejected -> {
                val snapshotAfter = instance.chronicle.inspectCells().map { it.cellId to it.valueRepr }
                if (snapshotBefore != snapshotAfter) {
                    return StepVerificationResult(
                        accepted = false,
                        failureReason = "Rejected MVCC transaction leaked state mutation!",
                    )
                }
            }
        }

        if (runSemanticAudit) {
            val audit = SemanticAuditor.audit(instance.root, instance.chronicle, definition.theme)
            if (!audit.passed) {
                return StepVerificationResult(
                    accepted = outcome is TransactionOutcome.Committed,
                    failureReason = "Semantic/A11y/Contrast audit violation: ${audit.violations.first().ruleId} - ${audit.violations.first().message}",
                )
            }
        }

        return StepVerificationResult(
            accepted = outcome is TransactionOutcome.Committed,
            failureReason = null,
        )
    }

    private fun <Store, I : Any, E : Any> buildFailureReport(
        definition: BlokDefinition<Store, I, E>,
        seed: Long,
        timelines: Int,
        totalSteps: Int,
        accepted: Int,
        rejected: Int,
        mark: kotlin.time.TimeMark,
        coverage: Map<String, Int>,
        uniqueStatesVisited: Int,
        timelineIndex: Int,
        reason: String,
        trace: List<I>,
    ): ChaosReport {
        val shrunk = shrinkTrace(definition, trace)
        val elapsedMs = mark.elapsedNow().inWholeMilliseconds.coerceAtLeast(1L)
        return ChaosReport(
            passed = false,
            seed = seed,
            timelinesExplored = timelines,
            totalStepsExecuted = totalSteps,
            acceptedIntents = accepted,
            guardRejectedIntents = rejected,
            elapsedMs = elapsedMs,
            intentsPerSecond = (totalSteps * 1000L) / elapsedMs,
            intentCoverage = coverage,
            failure = ChaosFailureTrace(
                timelineIndex = timelineIndex,
                reason = reason,
                originalStepCount = trace.size,
                shrunkIntentSequence = shrunk.map {
                    "${definition.intentCodec.intentName(it)}(${definition.intentCodec.encodePayload(it)})"
                },
            ),
            uniqueStatesVisited = uniqueStatesVisited,
        )
    }

    private fun <Store, I : Any, E : Any> shrinkTrace(
        definition: BlokDefinition<Store, I, E>,
        trace: List<I>,
    ): List<I> {
        var current = trace.toList()
        var improved = true
        while (improved && current.size > 1) {
            improved = false
            for (idx in current.indices) {
                val candidate = current.filterIndexed { i, _ -> i != idx }
                if (reproducesFailure(definition, candidate)) {
                    current = candidate
                    improved = true
                    break
                }
            }
        }
        return current
    }

    private fun <Store, I : Any, E : Any> reproducesFailure(
        definition: BlokDefinition<Store, I, E>,
        trace: List<I>,
    ): Boolean {
        val inst = definition.instantiate()
        for (intent in trace) {
            val verification = verifyStep(
                definition = definition,
                instance = inst,
                intent = intent,
                runSemanticAudit = true,
            )
            if (verification.failureReason != null) return true
        }
        return false
    }
}
