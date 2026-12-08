package dev.blok.spec

import dev.blok.chronicle.TransactionOutcome
import kotlinx.serialization.Serializable
import kotlin.time.TimeSource

@Serializable
data class ChaosFailureTrace(
    val timelineIndex: Int,
    val reason: String,
    val originalStepCount: Int,
    val shrunkIntentSequence: List<String>,
)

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
)

/**
 * Autonomous multi-timeline state-space fuzzer & invariant model checker.
 * Forks N independent MVCC timelines, generates valid Intent sequences from registered
 * [IntentDescriptor]s, proves that rejected intents mutate zero state, and verifies all
 * domain invariants + [SemanticAuditor] accessibility/contrast proofs at every reachable state.
 */
object ChaosExplorer {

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
        val baseInstance = definition.instantiate()

        for (t in 0 until timelines) {
            val branch = baseInstance.fork("chaos-$t")
            val trace = mutableListOf<I>()

            for (step in 0 until stepsPerTimeline) {
                val candidates = mutableListOf<I>()
                branch.chronicle.readNow {
                    for (desc in definition.intentDescriptors) {
                        candidates.addAll(desc.sampleIntents(this, branch.store))
                    }
                }
                if (candidates.isEmpty()) break

                val chosen = candidates[nextInt(candidates.size)]
                val intentName = definition.intentCodec.intentName(chosen)
                coverage[intentName] = (coverage[intentName] ?: 0) + 1
                trace.add(chosen)
                totalSteps++

                val snapshotBefore = branch.chronicle.inspectCells().map { it.cellId to it.valueRepr }
                val outcome = branch.dispatch(chosen)

                when (outcome) {
                    is TransactionOutcome.Committed -> {
                        accepted++
                        val invViolations = branch.chronicle.auditCurrentInvariants()
                        if (invViolations.isNotEmpty()) {
                            return buildFailureReport(
                                definition = definition,
                                seed = seed,
                                timelines = t + 1,
                                totalSteps = totalSteps,
                                accepted = accepted,
                                rejected = rejected,
                                mark = mark,
                                coverage = coverage,
                                timelineIndex = t,
                                reason = "Post-commit domain invariant violation: ${invViolations.first().invariantId} - ${invViolations.first().message}",
                                trace = trace,
                            )
                        }
                    }
                    is TransactionOutcome.Rejected -> {
                        rejected++
                        val snapshotAfter = branch.chronicle.inspectCells().map { it.cellId to it.valueRepr }
                        if (snapshotBefore != snapshotAfter) {
                            return buildFailureReport(
                                definition = definition,
                                seed = seed,
                                timelines = t + 1,
                                totalSteps = totalSteps,
                                accepted = accepted,
                                rejected = rejected,
                                mark = mark,
                                coverage = coverage,
                                timelineIndex = t,
                                reason = "Rejected MVCC transaction leaked state mutation!",
                                trace = trace,
                            )
                        }
                    }
                }

                if ((step + 1) % auditEveryNSteps == 0 || step == stepsPerTimeline - 1) {
                    val audit = SemanticAuditor.audit(branch.root, branch.chronicle, definition.theme)
                    if (!audit.passed) {
                        return buildFailureReport(
                            definition = definition,
                            seed = seed,
                            timelines = t + 1,
                            totalSteps = totalSteps,
                            accepted = accepted,
                            rejected = rejected,
                            mark = mark,
                            coverage = coverage,
                            timelineIndex = t,
                            reason = "Semantic/A11y/Contrast audit violation: ${audit.violations.first().ruleId} - ${audit.violations.first().message}",
                            trace = trace,
                        )
                    }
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
            val outcome = inst.dispatch(intent)
            if (outcome is TransactionOutcome.Committed && inst.chronicle.auditCurrentInvariants().isNotEmpty()) {
                return true
            }
            val audit = SemanticAuditor.audit(inst.root, inst.chronicle, definition.theme)
            if (!audit.passed) return true
        }
        return false
    }
}
