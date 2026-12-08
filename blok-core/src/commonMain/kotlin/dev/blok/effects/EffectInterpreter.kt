package dev.blok.effects

import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.InvariantViolation
import dev.blok.chronicle.TransactionOutcome
import dev.blok.spec.BlokInstance
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/**
 * Context exposed to [EffectHandler]s for dispatching post-commit intents back into [Chronicle]
 * and launching keyed latest-wins asynchronous work.
 */
interface EffectContext<I : Any> {
    suspend fun dispatch(intent: I)
    suspend fun launchLatest(key: String, block: suspend () -> Unit)
}

/**
 * Pure Kotlin Multiplatform effect interpreter invoked only after [Chronicle.transact] commits.
 */
fun interface EffectHandler<E : Any, I : Any> {
    suspend fun EffectContext<I>.handle(effect: E)
}

/**
 * Deterministic post-commit async effect runtime.
 *
 * Effects are launched onto [scope], keyed [launchLatest] tasks automatically cancel superseded
 * work for the same key before launching replacement coroutines, and re-entrant [EffectContext.dispatch]
 * checks coroutine liveness so cancelled work never commits stale intents.
 */
class EffectRuntime<Store, I : Any, E : Any>(
    private val scope: CoroutineScope,
    private val dispatchIntent: (I) -> TransactionOutcome,
    private val handler: EffectHandler<E, I>,
) {
    private val keyedJobs = linkedMapOf<String, Job>()
    private val effectJobs = linkedSetOf<Job>()

    private val context = object : EffectContext<I> {
        override suspend fun dispatch(intent: I) {
            currentCoroutineContext().ensureActive()
            dispatchIntent(intent)
        }

        override suspend fun launchLatest(key: String, block: suspend () -> Unit) {
            currentCoroutineContext().ensureActive()
            val previous = keyedJobs.remove(key)
            previous?.cancel()
            val job = scope.launch(start = CoroutineStart.LAZY) {
                block()
            }
            keyedJobs[key] = job
            job.invokeOnCompletion {
                if (keyedJobs[key] === job) {
                    keyedJobs.remove(key)
                }
            }
            job.start()
        }
    }

    /**
     * Enqueues post-commit [effects] onto [scope]. Callers should invoke this only after
     * [Chronicle.transact] has returned [TransactionOutcome.Committed].
     */
    fun enqueue(effects: List<E>) {
        if (effects.isEmpty()) return
        for (effect in effects) {
            val job = scope.launch(start = CoroutineStart.LAZY) {
                with(handler) {
                    context.handle(effect)
                }
            }
            effectJobs.add(job)
            job.invokeOnCompletion {
                effectJobs.remove(job)
            }
            job.start()
        }
    }

    /**
     * Convenience helper that enqueues [effects] if and only if [outcome] is [TransactionOutcome.Committed].
     */
    fun enqueueIfCommitted(outcome: TransactionOutcome, effects: List<E>): TransactionOutcome {
        if (outcome is TransactionOutcome.Committed && effects.isNotEmpty()) {
            enqueue(effects)
        }
        return outcome
    }

    /**
     * Dispatches [intent] through [instance] and enqueues any newly emitted effects ONLY if committed.
     */
    fun dispatch(instance: BlokInstance<Store, I, E>, intent: I): TransactionOutcome {
        val startIdx = instance.emittedEffects.size
        val outcome = instance.dispatch(intent)
        if (outcome is TransactionOutcome.Committed && instance.emittedEffects.size > startIdx) {
            val newlyEmitted = instance.emittedEffects.subList(startIdx, instance.emittedEffects.size).toList()
            enqueue(newlyEmitted)
        }
        return outcome
    }

    fun cancelKey(key: String) {
        keyedJobs.remove(key)?.cancel()
    }

    fun cancelAll() {
        val keyedSnapshot = keyedJobs.values.toList()
        keyedJobs.clear()
        for (job in keyedSnapshot) {
            job.cancel()
        }

        val effectSnapshot = effectJobs.toList()
        effectJobs.clear()
        for (job in effectSnapshot) {
            job.cancel()
        }
    }

    fun activeKeys(): Set<String> = keyedJobs.filterValues { it.isActive }.keys.toSet()

    companion object {
        /**
         * Creates an [EffectRuntime] bound directly to [instance] so re-entrant intents dispatched
         * from effects also feed any newly emitted effects back into the runtime.
         */
        fun <Store, I : Any, E : Any> forInstance(
            scope: CoroutineScope,
            instance: BlokInstance<Store, I, E>,
            handler: EffectHandler<E, I>,
        ): EffectRuntime<Store, I, E> {
            lateinit var runtime: EffectRuntime<Store, I, E>
            runtime = EffectRuntime(
                scope = scope,
                dispatchIntent = { intent -> runtime.dispatch(instance, intent) },
                handler = handler,
            )
            return runtime
        }
    }
}

/**
 * Snapshot of a captured pending async effect work item inside [AsyncChaosDriver].
 */
data class PendingEffect<E : Any>(
    val id: Long,
    val effect: E,
    val key: String? = null,
    val attempt: Int = 1,
)

/**
 * Snapshot of a captured keyed async task scheduled via [EffectContext.launchLatest]
 * inside [AsyncChaosDriver].
 */
data class PendingEffectTask<E : Any>(
    val id: Long,
    val effect: E?,
    val key: String,
    internal val block: suspend () -> Unit,
)

sealed interface ChaosEffectEvent<out E : Any, out I : Any> {
    data class Enqueued<E : Any>(
        val workId: Long,
        val effect: E,
        val key: String?,
    ) : ChaosEffectEvent<E, Nothing>

    data class Completed<E : Any, I : Any>(
        val workId: Long,
        val effect: E,
        val dispatchedIntent: I?,
        val outcome: TransactionOutcome?,
    ) : ChaosEffectEvent<E, I>

    data class Failed<E : Any, I : Any>(
        val workId: Long,
        val effect: E,
        val errorMessage: String,
        val recoveryIntent: I?,
        val outcome: TransactionOutcome?,
    ) : ChaosEffectEvent<E, I>

    data class Cancelled<E : Any>(
        val workId: Long,
        val effect: E,
        val reason: String,
    ) : ChaosEffectEvent<E, Nothing>
}

data class ChaosEffectReport(
    val passed: Boolean,
    val stepsExecuted: Int,
    val completedCount: Int,
    val failedCount: Int,
    val cancelledCount: Int,
    val rejectedIntentsCount: Int,
    val failureReason: String? = null,
)

class InvariantBreachException(
    val violations: List<InvariantViolation>,
    message: String,
) : IllegalStateException(message)

/**
 * Deterministic async effect chaos harness for unit and fuzz testing in pure `commonMain`.
 *
 * Captures pending effect work items without non-deterministic wall-clock threads, lets tests
 * reorder, fail, or cancel completions out-of-order, and verifies that every reachable state
 * satisfies all registered [Chronicle] `DomainInvariant`s.
 */
class AsyncChaosDriver<Store, I : Any, E : Any>(
    val chronicle: Chronicle,
    private val dispatchIntent: (I) -> TransactionOutcome,
    private val handler: EffectHandler<E, I>? = null,
) {
    private var instanceRef: BlokInstance<Store, I, E>? = null
    private var nextWorkId = 1L
    private val pendingEffects = mutableListOf<PendingEffect<E>>()
    private val pendingTasks = mutableListOf<PendingEffectTask<E>>()
    private val eventLog = mutableListOf<ChaosEffectEvent<E, I>>()

    constructor(
        instance: BlokInstance<Store, I, E>,
        handler: EffectHandler<E, I>? = null,
    ) : this(
        chronicle = instance.chronicle,
        dispatchIntent = { intent -> instance.dispatch(intent) },
        handler = handler,
    ) {
        this.instanceRef = instance
    }

    fun pending(): List<PendingEffect<E>> = pendingEffects.toList()

    fun pendingTasks(): List<PendingEffectTask<E>> = pendingTasks.toList()

    fun events(): List<ChaosEffectEvent<E, I>> = eventLog.toList()

    /**
     * Dispatches [intent], captures any post-commit effects if attached to a [BlokInstance],
     * and asserts all [DomainInvariant]s hold after the transaction.
     */
    fun dispatch(intent: I): TransactionOutcome {
        val inst = instanceRef
        val startIdx = inst?.emittedEffects?.size ?: 0
        val outcome = dispatchIntent(intent)
        if (inst != null && outcome is TransactionOutcome.Committed && inst.emittedEffects.size > startIdx) {
            val newlyEmitted = inst.emittedEffects.subList(startIdx, inst.emittedEffects.size).toList()
            enqueue(newlyEmitted)
        }
        assertAllInvariantsHold("dispatch($intent)")
        return outcome
    }

    fun enqueue(effect: E, key: String? = null) {
        enqueue(listOf(effect)) { key }
    }

    fun enqueue(effects: List<E>, keyOf: (E) -> String? = { null }) {
        for (effect in effects) {
            val key = keyOf(effect)
            if (key != null) {
                cancelKey(key, reason = "Superseded by newer effect for key '$key'")
            }
            val item = PendingEffect(
                id = nextWorkId++,
                effect = effect,
                key = key,
            )
            pendingEffects.add(item)
            eventLog.add(ChaosEffectEvent.Enqueued(item.id, item.effect, item.key))
        }
    }

    fun enqueueIfCommitted(
        outcome: TransactionOutcome,
        effects: List<E>,
        keyOf: (E) -> String? = { null },
    ): TransactionOutcome {
        if (outcome is TransactionOutcome.Committed && effects.isNotEmpty()) {
            enqueue(effects, keyOf)
        }
        return outcome
    }

    fun completeAt(index: Int, resolve: (E) -> I?): TransactionOutcome? {
        require(index in pendingEffects.indices) {
            "Pending effect index $index out of bounds (size=${pendingEffects.size})"
        }
        val item = pendingEffects.removeAt(index)
        val intent = resolve(item.effect)
        val outcome = intent?.let { dispatch(it) }
        eventLog.add(ChaosEffectEvent.Completed(item.id, item.effect, intent, outcome))
        assertAllInvariantsHold("completeAt($index, workId=${item.id})")
        return outcome
    }

    fun completeNext(resolve: (E) -> I?): TransactionOutcome? = completeAt(0, resolve)

    fun completeLast(resolve: (E) -> I?): TransactionOutcome? =
        completeAt(pendingEffects.lastIndex, resolve)

    fun failAt(
        index: Int,
        error: Throwable = IllegalStateException("Simulated async failure"),
        resolveFailure: (E, Throwable) -> I? = { _, _ -> null },
    ): TransactionOutcome? {
        require(index in pendingEffects.indices) {
            "Pending effect index $index out of bounds (size=${pendingEffects.size})"
        }
        val item = pendingEffects.removeAt(index)
        val intent = resolveFailure(item.effect, error)
        val outcome = intent?.let { dispatch(it) }
        eventLog.add(
            ChaosEffectEvent.Failed(
                workId = item.id,
                effect = item.effect,
                errorMessage = error.message ?: error::class.simpleName ?: "failure",
                recoveryIntent = intent,
                outcome = outcome,
            ),
        )
        assertAllInvariantsHold("failAt($index, workId=${item.id})")
        return outcome
    }

    fun cancelAt(index: Int, reason: String = "Cancelled"): PendingEffect<E> {
        require(index in pendingEffects.indices) {
            "Pending effect index $index out of bounds (size=${pendingEffects.size})"
        }
        val item = pendingEffects.removeAt(index)
        eventLog.add(ChaosEffectEvent.Cancelled(item.id, item.effect, reason))
        assertAllInvariantsHold("cancelAt($index, workId=${item.id})")
        return item
    }

    fun cancelKey(key: String, reason: String = "Cancelled key '$key'"): Int {
        var count = 0
        val iter = pendingEffects.iterator()
        while (iter.hasNext()) {
            val item = iter.next()
            if (item.key == key) {
                iter.remove()
                eventLog.add(ChaosEffectEvent.Cancelled(item.id, item.effect, reason))
                count++
            }
        }
        val taskIter = pendingTasks.iterator()
        while (taskIter.hasNext()) {
            val task = taskIter.next()
            if (task.key == key) {
                taskIter.remove()
                if (task.effect != null) {
                    eventLog.add(ChaosEffectEvent.Cancelled(task.id, task.effect, reason))
                }
                count++
            }
        }
        if (count > 0) {
            assertAllInvariantsHold("cancelKey($key)")
        }
        return count
    }

    /**
     * Executes the configured [EffectHandler] for pending item at [index], capturing any
     * [EffectContext.launchLatest] blocks into [pendingTasks] instead of running them immediately.
     */
    suspend fun executeHandlerAt(index: Int) {
        val h = requireNotNull(handler) { "EffectHandler must be provided to call executeHandlerAt()" }
        require(index in pendingEffects.indices) {
            "Pending effect index $index out of bounds (size=${pendingEffects.size})"
        }
        val item = pendingEffects.removeAt(index)
        val ctx = object : EffectContext<I> {
            override suspend fun dispatch(intent: I) {
                this@AsyncChaosDriver.dispatch(intent)
            }

            override suspend fun launchLatest(key: String, block: suspend () -> Unit) {
                cancelKey(key, reason = "Superseded by launchLatest('$key')")
                pendingTasks.add(
                    PendingEffectTask(
                        id = nextWorkId++,
                        effect = item.effect,
                        key = key,
                        block = block,
                    ),
                )
            }
        }
        try {
            with(h) {
                ctx.handle(item.effect)
            }
            eventLog.add(ChaosEffectEvent.Completed(item.id, item.effect, null, null))
        } catch (ce: CancellationException) {
            eventLog.add(ChaosEffectEvent.Cancelled(item.id, item.effect, ce.message ?: "Cancelled"))
            throw ce
        } catch (t: Throwable) {
            eventLog.add(
                ChaosEffectEvent.Failed(
                    workId = item.id,
                    effect = item.effect,
                    errorMessage = t.message ?: t::class.simpleName ?: "failure",
                    recoveryIntent = null,
                    outcome = null,
                ),
            )
        }
        assertAllInvariantsHold("executeHandlerAt($index, workId=${item.id})")
    }

    suspend fun completeTaskAt(index: Int) {
        require(index in pendingTasks.indices) {
            "Pending task index $index out of bounds (size=${pendingTasks.size})"
        }
        val task = pendingTasks.removeAt(index)
        task.block()
        assertAllInvariantsHold("completeTaskAt($index, key=${task.key})")
    }

    fun cancelTaskAt(index: Int, reason: String = "Task cancelled"): PendingEffectTask<E> {
        require(index in pendingTasks.indices) {
            "Pending task index $index out of bounds (size=${pendingTasks.size})"
        }
        val task = pendingTasks.removeAt(index)
        if (task.effect != null) {
            eventLog.add(ChaosEffectEvent.Cancelled(task.id, task.effect, reason))
        }
        assertAllInvariantsHold("cancelTaskAt($index, key=${task.key})")
        return task
    }

    fun assertAllInvariantsHold(context: String = "AsyncChaosDriver") {
        val violations = chronicle.auditCurrentInvariants()
        if (violations.isNotEmpty()) {
            val summary = violations.joinToString("; ") { "[${it.invariantId}] ${it.message}" }
            throw InvariantBreachException(
                violations = violations,
                message = "Domain invariant violation after $context: $summary",
            )
        }
    }

    /**
     * Deterministically fuzzes out-of-order completions, failures, and cancellations over all
     * pending work items using a seeded xorshift64 PRNG, asserting invariants after every step.
     */
    fun fuzz(
        seed: Long = 0xC4A05L,
        maxSteps: Int = 256,
        completeWeight: Int = 60,
        failWeight: Int = 20,
        cancelWeight: Int = 20,
        resolveSuccess: (E) -> I?,
        resolveFailure: (E, Throwable) -> I? = { _, _ -> null },
    ): ChaosEffectReport {
        val totalWeight = (completeWeight + failWeight + cancelWeight).coerceAtLeast(1)
        var rngState = if (seed == 0L) 1L else seed
        fun nextInt(bound: Int): Int {
            rngState = rngState xor (rngState shl 13)
            rngState = rngState xor (rngState ushr 7)
            rngState = rngState xor (rngState shl 17)
            return ((rngState and Long.MAX_VALUE) % bound).toInt()
        }

        var steps = 0
        var completed = 0
        var failed = 0
        var cancelled = 0
        var rejected = 0

        try {
            assertAllInvariantsHold("fuzz.initial")
            while (pendingEffects.isNotEmpty() && steps < maxSteps) {
                steps++
                val idx = nextInt(pendingEffects.size)
                val roll = nextInt(totalWeight)
                when {
                    roll < completeWeight -> {
                        val outcome = completeAt(idx, resolveSuccess)
                        completed++
                        if (outcome is TransactionOutcome.Rejected) rejected++
                    }
                    roll < completeWeight + failWeight -> {
                        val outcome = failAt(
                            index = idx,
                            error = IllegalStateException("Chaos failure #$steps"),
                            resolveFailure = resolveFailure,
                        )
                        failed++
                        if (outcome is TransactionOutcome.Rejected) rejected++
                    }
                    else -> {
                        cancelAt(idx, reason = "Chaos cancel #$steps")
                        cancelled++
                    }
                }
            }
        } catch (breach: InvariantBreachException) {
            return ChaosEffectReport(
                passed = false,
                stepsExecuted = steps,
                completedCount = completed,
                failedCount = failed,
                cancelledCount = cancelled,
                rejectedIntentsCount = rejected,
                failureReason = breach.message,
            )
        }

        return ChaosEffectReport(
            passed = true,
            stepsExecuted = steps,
            completedCount = completed,
            failedCount = failed,
            cancelledCount = cancelled,
            rejectedIntentsCount = rejected,
        )
    }
}
