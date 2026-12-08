package dev.blok.effects

import dev.blok.BlokInternal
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
 *
 * @param I Application intent type that can be dispatched back into the store.
 */
interface EffectContext<I : Any> {
    /**
     * Dispatches [intent] back into the owning [Chronicle] / [BlokInstance] if the current
     * coroutine is still active. Cancelled tasks never commit stale intents.
     *
     * @param intent Intent to dispatch.
     * @throws CancellationException if the calling coroutine has been cancelled.
     */
    suspend fun dispatch(intent: I)

    /**
     * Cancels any previously running task registered under [key] and launches [block] as the
     * sole active task for [key] ("latest-wins" concurrency semantics).
     *
     * @param key Logical concurrency lane key (for example, `"search"` or `"deploy.sync"`).
     * @param block Suspending async work to execute for this key.
     * @throws CancellationException if the calling coroutine has been cancelled.
     */
    suspend fun launchLatest(key: String, block: suspend () -> Unit)
}

/**
 * Pure Kotlin Multiplatform effect interpreter invoked only after [Chronicle.transact] commits.
 *
 * @param E Side-effect descriptor type emitted by state transitions.
 * @param I Application intent type dispatched back into the store when async work completes or fails.
 */
fun interface EffectHandler<E : Any, I : Any> {
    /**
     * Interprets a single committed [effect] using the receiver [EffectContext].
     *
     * @param effect Committed effect descriptor to execute.
     */
    suspend fun EffectContext<I>.handle(effect: E)
}

/**
 * Deterministic post-commit async effect runtime.
 *
 * Effects are launched onto [scope], keyed [EffectContext.launchLatest] tasks automatically cancel
 * superseded work for the same key before launching replacement coroutines, and re-entrant
 * [EffectContext.dispatch] checks coroutine liveness so cancelled work never commits stale intents.
 *
 * @param Store Store model type managed by the owning [BlokInstance].
 * @param I Intent type dispatched back into the store.
 * @param E Side-effect descriptor type interpreted by [handler].
 * @param scope Coroutine scope onto which effect and keyed jobs are launched.
 * @param dispatchIntent Callback executing re-entrant intents and returning their [TransactionOutcome].
 * @param handler [EffectHandler] interpreting each committed effect.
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
     *
     * @param effects Ordered list of committed effects to execute.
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
     *
     * @param outcome Outcome returned by [Chronicle.transact].
     * @param effects Effects produced by the transition.
     * @return The original [outcome] unchanged.
     */
    fun enqueueIfCommitted(outcome: TransactionOutcome, effects: List<E>): TransactionOutcome {
        if (outcome is TransactionOutcome.Committed && effects.isNotEmpty()) {
            enqueue(effects)
        }
        return outcome
    }

    /**
     * Dispatches [intent] through [instance] and enqueues any newly emitted effects ONLY if committed.
     *
     * @param instance Target [BlokInstance] executing the transition.
     * @param intent Intent to dispatch.
     * @return The resulting [TransactionOutcome].
     */
    @OptIn(BlokInternal::class)
    fun dispatch(instance: BlokInstance<Store, I, E>, intent: I): TransactionOutcome {
        val startIdx = instance.emittedEffects.size
        val outcome = instance.dispatch(intent)
        if (outcome is TransactionOutcome.Committed && instance.emittedEffects.size > startIdx) {
            val newlyEmitted = instance.emittedEffects.subList(startIdx, instance.emittedEffects.size).toList()
            enqueue(newlyEmitted)
        }
        return outcome
    }

    /**
     * Cancels any active [EffectContext.launchLatest] job registered under [key].
     *
     * @param key Logical concurrency key to cancel.
     */
    fun cancelKey(key: String) {
        keyedJobs.remove(key)?.cancel()
    }

    /**
     * Cancels all in-flight keyed tasks and top-level effect jobs tracked by this runtime.
     */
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

    /**
     * Internal diagnostic inspection returning the set of keys with currently active
     * [EffectContext.launchLatest] jobs.
     *
     * @return Snapshot set of active keyed-job keys.
     */
    @BlokInternal
    fun activeKeys(): Set<String> = keyedJobs.filterValues { it.isActive }.keys.toSet()

    /** Factory methods for constructing [EffectRuntime] instances. */
    companion object {
        /**
         * Creates an [EffectRuntime] bound directly to [instance] so re-entrant intents dispatched
         * from effects also feed any newly emitted effects back into the runtime.
         *
         * @param Store Store model type managed by [instance].
         * @param I Intent type accepted by [instance].
         * @param E Effect type emitted by [instance].
         * @param scope Coroutine scope hosting launched effect jobs.
         * @param instance Live [BlokInstance] whose transitions emit effects and receive intents.
         * @param handler [EffectHandler] interpreting emitted effects.
         * @return A wired [EffectRuntime] bound to [instance].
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
 *
 * @param E Effect descriptor type.
 * @property id Monotonically assigned work-item identifier.
 * @property effect Captured effect payload awaiting completion, failure, or cancellation.
 * @property key Optional latest-wins concurrency key associated with this effect.
 * @property attempt Attempt counter (defaults to `1`).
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
 *
 * @param E Originating effect descriptor type.
 * @property id Monotonically assigned work-item identifier.
 * @property effect Originating effect that scheduled this task, or `null` if unknown.
 * @property key Logical latest-wins key passed to [EffectContext.launchLatest].
 * @property block Internal captured suspending lambda executed when [AsyncChaosDriver.completeTaskAt] runs this task.
 */
data class PendingEffectTask<E : Any>(
    val id: Long,
    val effect: E?,
    val key: String,
    internal val block: suspend () -> Unit,
)

/**
 * Chronological trace event recorded by [AsyncChaosDriver.events] for every effect lifecycle step.
 *
 * @param E Effect descriptor type.
 * @param I Dispatched intent type.
 */
sealed interface ChaosEffectEvent<out E : Any, out I : Any> {
    /**
     * Recorded when a pending effect is enqueued into [AsyncChaosDriver].
     *
     * @property workId Assigned [PendingEffect.id].
     * @property effect Enqueued effect descriptor.
     * @property key Optional latest-wins key associated with this effect.
     */
    data class Enqueued<E : Any>(
        val workId: Long,
        val effect: E,
        val key: String?,
    ) : ChaosEffectEvent<E, Nothing>

    /**
     * Recorded when a pending effect finishes via [AsyncChaosDriver.completeAt] or [AsyncChaosDriver.executeHandlerAt].
     *
     * @property workId Completed [PendingEffect.id].
     * @property effect Completed effect descriptor.
     * @property dispatchedIntent Intent dispatched upon completion, or `null` if none was emitted.
     * @property outcome [TransactionOutcome] of [dispatchedIntent], or `null` if no intent was dispatched.
     */
    data class Completed<E : Any, I : Any>(
        val workId: Long,
        val effect: E,
        val dispatchedIntent: I?,
        val outcome: TransactionOutcome?,
    ) : ChaosEffectEvent<E, I>

    /**
     * Recorded when a pending effect fails via [AsyncChaosDriver.failAt] or throws inside [AsyncChaosDriver.executeHandlerAt].
     *
     * @property workId Failed [PendingEffect.id].
     * @property effect Failed effect descriptor.
     * @property errorMessage Human-readable error message or exception class name.
     * @property recoveryIntent Optional recovery intent dispatched in response to the failure.
     * @property outcome [TransactionOutcome] of [recoveryIntent], or `null` if no recovery intent was dispatched.
     */
    data class Failed<E : Any, I : Any>(
        val workId: Long,
        val effect: E,
        val errorMessage: String,
        val recoveryIntent: I?,
        val outcome: TransactionOutcome?,
    ) : ChaosEffectEvent<E, I>

    /**
     * Recorded when a pending effect or keyed task is cancelled explicitly or superseded by a newer key.
     *
     * @property workId Cancelled work-item identifier.
     * @property effect Cancelled effect descriptor.
     * @property reason Human-readable cancellation reason.
     */
    data class Cancelled<E : Any>(
        val workId: Long,
        val effect: E,
        val reason: String,
    ) : ChaosEffectEvent<E, Nothing>
}

/**
 * Summary report returned by [AsyncChaosDriver.fuzz].
 *
 * @property passed `true` if every fuzz step preserved all [dev.blok.chronicle.DomainInvariant]s; `false` on breach.
 * @property stepsExecuted Total number of fuzz steps executed.
 * @property completedCount Number of pending effects resolved via success completion.
 * @property failedCount Number of pending effects resolved via simulated failure.
 * @property cancelledCount Number of pending effects cancelled.
 * @property rejectedIntentsCount Number of re-entrant intents rejected by domain invariants (expected and safe).
 * @property failureReason Failure explanation when [passed] is `false`, or `null` on success.
 */
data class ChaosEffectReport(
    val passed: Boolean,
    val stepsExecuted: Int,
    val completedCount: Int,
    val failedCount: Int,
    val cancelledCount: Int,
    val rejectedIntentsCount: Int,
    val failureReason: String? = null,
)

/**
 * Exception thrown by [AsyncChaosDriver.assertAllInvariantsHold] when committed [Chronicle] state
 * breaches one or more registered [dev.blok.chronicle.DomainInvariant]s.
 *
 * @property violations Non-empty list of [InvariantViolation]s observed in committed state.
 * @param message Diagnostic message identifying the failing step and invariant violations.
 */
class InvariantBreachException(
    val violations: List<InvariantViolation>,
    message: String,
) : IllegalStateException(message)

/**
 * Deterministic async effect chaos harness for unit and fuzz testing in pure `commonMain`.
 *
 * Captures pending effect work items without non-deterministic wall-clock threads, lets tests
 * reorder, fail, or cancel completions out-of-order, and verifies that every reachable state
 * satisfies all registered [Chronicle] [dev.blok.chronicle.DomainInvariant]s.
 *
 * @param Store Store model type when attached to a [BlokInstance].
 * @param I Application intent type.
 * @param E Side-effect descriptor type.
 * @property chronicle Backing [Chronicle] audited for invariant compliance after every step.
 * @param dispatchIntent Callback executing intents against the store and returning [TransactionOutcome].
 * @param handler Optional [EffectHandler] used when stepping effects through [executeHandlerAt].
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

    /**
     * Creates an [AsyncChaosDriver] wired directly to [instance], automatically capturing
     * any post-commit effects emitted during [dispatch].
     *
     * @param instance Live [BlokInstance] under test.
     * @param handler Optional [EffectHandler] for [executeHandlerAt].
     */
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

    /** Returns an immutable snapshot of all currently pending effects in queue order. */
    fun pending(): List<PendingEffect<E>> = pendingEffects.toList()

    /** Returns an immutable snapshot of all captured [EffectContext.launchLatest] tasks awaiting execution. */
    fun pendingTasks(): List<PendingEffectTask<E>> = pendingTasks.toList()

    /** Returns an immutable chronological snapshot of all recorded [ChaosEffectEvent]s. */
    fun events(): List<ChaosEffectEvent<E, I>> = eventLog.toList()

    /**
     * Dispatches [intent], captures any post-commit effects if attached to a [BlokInstance],
     * and asserts all [dev.blok.chronicle.DomainInvariant]s hold after the transaction.
     *
     * @param intent Intent to dispatch.
     * @return The resulting [TransactionOutcome].
     * @throws InvariantBreachException if committed state violates any registered invariant.
     */
    @OptIn(BlokInternal::class)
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

    /**
     * Enqueues a single pending [effect] with an optional latest-wins [key].
     *
     * @param effect Effect descriptor to capture.
     * @param key Optional latest-wins key; supersedes any existing pending work for the same key.
     */
    fun enqueue(effect: E, key: String? = null) {
        enqueue(listOf(effect)) { key }
    }

    /**
     * Enqueues a batch of pending [effects], deriving an optional latest-wins key per item via [keyOf].
     *
     * @param effects Ordered list of effect descriptors to capture.
     * @param keyOf Selector returning a latest-wins concurrency key for an effect, or `null` for unkeyed work.
     */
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

    /**
     * Enqueues [effects] if and only if [outcome] is [TransactionOutcome.Committed].
     *
     * @param outcome Outcome returned by a transaction.
     * @param effects Effects emitted by the transition.
     * @param keyOf Optional latest-wins key selector.
     * @return The original [outcome] unchanged.
     */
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

    /**
     * Removes and completes the pending effect at [index], dispatching the intent returned by [resolve]
     * (if non-null) and asserting all invariants afterward.
     *
     * @param index Zero-based index into [pending].
     * @param resolve Mapper converting the completed effect into a follow-up intent, or `null`.
     * @return The [TransactionOutcome] of the dispatched intent, or `null` if [resolve] returned `null`.
     * @throws IllegalArgumentException if [index] is out of bounds.
     * @throws InvariantBreachException if committed state violates any registered invariant.
     */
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

    /**
     * Completes the oldest pending effect (FIFO, index `0`).
     *
     * @param resolve Mapper converting the completed effect into a follow-up intent, or `null`.
     * @return The [TransactionOutcome] of the dispatched intent, or `null`.
     */
    fun completeNext(resolve: (E) -> I?): TransactionOutcome? = completeAt(0, resolve)

    /**
     * Completes the most recently enqueued pending effect (LIFO) to test out-of-order responses.
     *
     * @param resolve Mapper converting the completed effect into a follow-up intent, or `null`.
     * @return The [TransactionOutcome] of the dispatched intent, or `null`.
     */
    fun completeLast(resolve: (E) -> I?): TransactionOutcome? =
        completeAt(pendingEffects.lastIndex, resolve)

    /**
     * Removes and fails the pending effect at [index] with [error], optionally dispatching a
     * recovery intent via [resolveFailure] and asserting all invariants afterward.
     *
     * @param index Zero-based index into [pending].
     * @param error Simulated failure exception.
     * @param resolveFailure Mapper producing an optional recovery intent from `(effect, error)`.
     * @return The [TransactionOutcome] of the recovery intent, or `null` if none was dispatched.
     * @throws IllegalArgumentException if [index] is out of bounds.
     * @throws InvariantBreachException if committed state violates any registered invariant.
     */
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

    /**
     * Removes and cancels the pending effect at [index], recording a [ChaosEffectEvent.Cancelled] event.
     *
     * @param index Zero-based index into [pending].
     * @param reason Human-readable cancellation reason.
     * @return The cancelled [PendingEffect].
     * @throws IllegalArgumentException if [index] is out of bounds.
     * @throws InvariantBreachException if committed state violates any registered invariant.
     */
    fun cancelAt(index: Int, reason: String = "Cancelled"): PendingEffect<E> {
        require(index in pendingEffects.indices) {
            "Pending effect index $index out of bounds (size=${pendingEffects.size})"
        }
        val item = pendingEffects.removeAt(index)
        eventLog.add(ChaosEffectEvent.Cancelled(item.id, item.effect, reason))
        assertAllInvariantsHold("cancelAt($index, workId=${item.id})")
        return item
    }

    /**
     * Cancels all pending effects and captured keyed tasks matching [key].
     *
     * @param key Logical latest-wins key to cancel.
     * @param reason Human-readable cancellation reason recorded in [events].
     * @return Total number of pending effects and tasks cancelled.
     * @throws InvariantBreachException if committed state violates any registered invariant.
     */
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
     *
     * @param index Zero-based index into [pending].
     * @throws IllegalArgumentException if no [handler] was configured or [index] is out of bounds.
     * @throws InvariantBreachException if committed state violates any registered invariant.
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

    /**
     * Executes the captured [PendingEffectTask] at [index] and asserts all invariants afterward.
     *
     * @param index Zero-based index into [pendingTasks].
     * @throws IllegalArgumentException if [index] is out of bounds.
     * @throws InvariantBreachException if committed state violates any registered invariant.
     */
    suspend fun completeTaskAt(index: Int) {
        require(index in pendingTasks.indices) {
            "Pending task index $index out of bounds (size=${pendingTasks.size})"
        }
        val task = pendingTasks.removeAt(index)
        task.block()
        assertAllInvariantsHold("completeTaskAt($index, key=${task.key})")
    }

    /**
     * Removes and cancels the captured [PendingEffectTask] at [index] without executing its block.
     *
     * @param index Zero-based index into [pendingTasks].
     * @param reason Human-readable cancellation reason.
     * @return The cancelled [PendingEffectTask].
     * @throws IllegalArgumentException if [index] is out of bounds.
     * @throws InvariantBreachException if committed state violates any registered invariant.
     */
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

    /**
     * Audits every registered [dev.blok.chronicle.DomainInvariant] in [chronicle] against current
     * committed state and throws [InvariantBreachException] if any fail.
     *
     * @param context Label identifying the step being verified, included in the exception message.
     * @throws InvariantBreachException if one or more invariants are violated.
     */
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
     *
     * @param seed Deterministic PRNG seed (`0L` is normalized to `1L`).
     * @param maxSteps Upper bound on fuzz steps executed before stopping.
     * @param completeWeight Relative probability weight for choosing [completeAt].
     * @param failWeight Relative probability weight for choosing [failAt].
     * @param cancelWeight Relative probability weight for choosing [cancelAt].
     * @param resolveSuccess Mapper producing a follow-up intent for a succeeded effect, or `null`.
     * @param resolveFailure Mapper producing an optional recovery intent for a failed effect.
     * @return [ChaosEffectReport] summarizing executed steps, counts, and pass/fail status.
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
