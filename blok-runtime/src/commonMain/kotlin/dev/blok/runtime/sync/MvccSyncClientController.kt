package dev.blok.runtime.sync

import dev.blok.chronicle.RevisionId
import dev.blok.runtime.BlokSession
import dev.blok.runtime.DispatchRequestDto
import dev.blok.runtime.DispatchResponseDto
import dev.blok.runtime.IntentDispatcher

/**
 * Platform-agnostic (`commonMain`) client state machine coordinating full-stack MVCC
 * synchronization between a local [BlokSession] and an authoritative `/agent/ws` server.
 *
 * Responsibilities:
 * 1. Routes [IntentAuthority.Local] intents to immediate 0ms local commits while journaling them
 *    so subsequent authoritative rollbacks preserve local UI state.
 * 2. Routes [IntentAuthority.Authoritative] intents to immediate 0ms optimistic commits, enqueues
 *    [PendingServerCommit] records, and emits [SyncEnvelope.ClientIntent] messages via [sendClientIntent].
 * 3. Hydrates [SyncEnvelope.InitialSync] snapshots onto the local [dev.blok.chronicle.Chronicle] via
 *    [dev.blok.chronicle.Chronicle.importSerializedSnapshot], rebasing any pre-connect local/pending intents.
 * 4. Applies peer [SyncEnvelope.ServerCommit] broadcasts and acknowledges own pending commits.
 * 5. Performs event-sourced rebasing on [SyncEnvelope.ServerRollback]: hydrates canonical state
 *    (or rewinds to the rejected transaction's base revision when no canonical snapshot is provided),
 *    drops the rejected transaction, and replays all remaining local and pending optimistic intents
 *    in chronological order.
 *
 * @param Store Domain store type of [session].
 * @param I Typed domain intent hierarchy of [session].
 * @param E Typed async effect hierarchy of [session].
 * @property session Live [BlokSession] managed by this controller.
 * @property sessionId Unique client tab session identifier used for transaction IDs and peer filtering.
 * @param authorityClassifier Classifies each intent as [IntentAuthority.Local] or [IntentAuthority.Authoritative].
 * @param sendClientIntent Transport hook invoked when an optimistic [SyncEnvelope.ClientIntent] should be sent.
 * @param onStateChanged Optional callback notified whenever [syncStatus] or [pendingCommits] changes.
 * @param runWithTransition Wrapper invoked around incoming remote sync mutations (e.g., View Transitions).
 * @param maxTrackedLocalIntents Maximum number of local intents retained in the rebase journal to bound memory.
 */
class MvccSyncClientController<Store, I : Any, E : Any>(
    private val session: BlokSession<Store, I, E>,
    val sessionId: String,
    private val authorityClassifier: (I) -> IntentAuthority = { IntentAuthority.Local },
    private val sendClientIntent: (SyncEnvelope.ClientIntent) -> Unit = {},
    private val onStateChanged: (status: String, pendingCount: Int) -> Unit = { _, _ -> },
    private val runWithTransition: (() -> Unit) -> Unit = { it() },
    private val maxTrackedLocalIntents: Int = 256,
) {
    private sealed interface JournalEntry<I : Any> {
        val intent: I

        data class Local<I : Any>(
            override val intent: I,
            val coalesceKey: String?,
        ) : JournalEntry<I>

        data class PendingAuthoritative<I : Any>(
            var pending: PendingServerCommit,
            override val intent: I,
        ) : JournalEntry<I>
    }

    private var txSeq: Long = 0L
    private var connected: Boolean = false
    private val journal: MutableList<JournalEntry<I>> = mutableListOf()
    private var lastCanonicalSnapshot: Map<String, String> = session.chronicle.exportSerializedSnapshot()

    /**
     * Most recently observed authoritative server MVCC revision.
     */
    var lastCanonicalRevision: Long = session.chronicle.currentRevision.value
        private set

    /**
     * Current synchronization status label (`"Local"`, `"Synced"`, or `"Pending"`).
     */
    var syncStatus: String = "Local"
        private set

    /**
     * Snapshot list of optimistic authoritative client transactions currently awaiting a
     * [SyncEnvelope.ServerCommit] or [SyncEnvelope.ServerRollback] from the server.
     */
    val pendingCommits: List<PendingServerCommit>
        get() = journal.filterIsInstance<JournalEntry.PendingAuthoritative<I>>().map { it.pending }

    /**
     * Count of client-local ([IntentAuthority.Local]) intents currently tracked in the rebase
     * journal so they survive authoritative [SyncEnvelope.ServerRollback] rewinds.
     */
    val trackedLocalIntentCount: Int
        get() = journal.count { it is JournalEntry.Local<I> }

    /**
     * Installs [dispatchWithSync] as [session]'s interactive [IntentDispatcher] so all DOM events
     * dispatched through [BlokSession.dispatchInteractive] flow through this sync pipeline.
     */
    fun attachToSession() {
        session.setIntentDispatcher(IntentDispatcher(::dispatchWithSync))
    }

    /**
     * Clears [session]'s interactive [IntentDispatcher], restoring direct local dispatch.
     */
    fun detachFromSession() {
        session.setIntentDispatcher(null)
    }

    /**
     * Notifies the controller that the underlying sync transport has connected.
     */
    fun onConnected() {
        connected = true
        updateStatus()
    }

    /**
     * Notifies the controller that the underlying sync transport has disconnected.
     */
    fun onDisconnected() {
        connected = false
        updateStatus()
    }

    /**
     * Dispatches [intent] according to [authorityClassifier]:
     * - [IntentAuthority.Local] commits immediately at 0ms and is recorded in the local rebase journal.
     * - [IntentAuthority.Authoritative] commits optimistically at 0ms, records a [PendingServerCommit],
     *   and emits [SyncEnvelope.ClientIntent] through [sendClientIntent].
     *
     * Rejected local transactions are never queued or transmitted.
     *
     * @param intent Typed domain intent to dispatch.
     * @return Immediate local or optimistic [DispatchResponseDto].
     */
    fun dispatchWithSync(intent: I): DispatchResponseDto {
        val authority = authorityClassifier(intent)
        if (authority == IntentAuthority.Local) {
            val response = session.dispatch(intent)
            if (response.accepted) {
                recordLocalIntent(intent)
            }
            return response
        }

        val baseRevision = session.chronicle.currentRevision.value
        val response = session.dispatch(intent)
        if (!response.accepted) {
            return response
        }

        val intentName = session.definition.intentCodec.intentName(intent)
        val payloadJson = session.definition.intentCodec.encodePayload(intent)
        val txId = "tx-$sessionId-${++txSeq}"
        val pending = PendingServerCommit(
            txId = txId,
            baseRevision = baseRevision,
            intentName = intentName,
            payloadJson = payloadJson,
        )
        journal.add(JournalEntry.PendingAuthoritative(pending = pending, intent = intent))
        updateStatus()

        val envelope = SyncEnvelope.ClientIntent(
            txId = txId,
            sessionId = sessionId,
            baseRevision = baseRevision,
            intentName = intentName,
            payloadJson = payloadJson,
        )
        sendClientIntent(envelope)
        return response
    }

    /**
     * Processes an incoming [SyncEnvelope] received from the authoritative server.
     *
     * @param envelope Incoming server synchronization message.
     */
    fun handleEnvelope(envelope: SyncEnvelope) {
        when (envelope) {
            is SyncEnvelope.InitialSync -> handleInitialSync(envelope)
            is SyncEnvelope.ServerCommit -> handleServerCommit(envelope)
            is SyncEnvelope.ServerRollback -> handleServerRollback(envelope)
            is SyncEnvelope.ClientIntent -> Unit
        }
    }

    private fun handleInitialSync(envelope: SyncEnvelope.InitialSync) {
        connected = true
        lastCanonicalRevision = envelope.canonicalRevision
        if (envelope.cellValuesJson.isNotEmpty()) {
            lastCanonicalSnapshot = envelope.cellValuesJson
            runWithTransition {
                session.chronicle.importSerializedSnapshot(
                    snapshotJson = envelope.cellValuesJson,
                    baseRevision = RevisionId(envelope.canonicalRevision),
                )
                if (journal.isNotEmpty()) {
                    replayJournalEntries(journal.toList(), replaceJournal = true)
                }
            }
        }
        updateStatus()
    }

    private fun handleServerCommit(envelope: SyncEnvelope.ServerCommit) {
        lastCanonicalRevision = envelope.canonicalRevision
        val matchingIndex = journal.indexOfFirst {
            it is JournalEntry.PendingAuthoritative<I> && it.pending.txId == envelope.txId
        }
        if (matchingIndex >= 0) {
            journal.removeAt(matchingIndex)
        } else if (!envelope.txId.startsWith("tx-$sessionId-")) {
            runWithTransition {
                session.dispatchEnvelope(
                    DispatchRequestDto(
                        intentName = envelope.intentName,
                        payloadJson = envelope.payloadJson,
                    ),
                )
            }
        }
        updateStatus()
    }

    private fun handleServerRollback(envelope: SyncEnvelope.ServerRollback) {
        lastCanonicalRevision = envelope.canonicalRevision
        val rejectedIndex = journal.indexOfFirst {
            it is JournalEntry.PendingAuthoritative<I> && it.pending.txId == envelope.txId
        }
        val rejectedEntry = if (rejectedIndex >= 0) {
            journal.removeAt(rejectedIndex) as JournalEntry.PendingAuthoritative<I>
        } else {
            null
        }

        if (envelope.canonicalCellsJson.isNotEmpty()) {
            lastCanonicalSnapshot = envelope.canonicalCellsJson
            val remaining = journal.toList()
            runWithTransition {
                session.chronicle.importSerializedSnapshot(
                    snapshotJson = envelope.canonicalCellsJson,
                    baseRevision = RevisionId(envelope.canonicalRevision),
                )
                replayJournalEntries(remaining, replaceJournal = true)
            }
        } else if (rejectedEntry != null) {
            val tailAfterRejected = journal.subList(rejectedIndex, journal.size).toList()
            val prefixBeforeRejected = journal.subList(0, rejectedIndex).toList()
            runWithTransition {
                val rewound = session.chronicle.timeTravel(RevisionId(rejectedEntry.pending.baseRevision))
                if (rewound) {
                    val replayedTail = replayEntriesCollectingSurvivors(tailAfterRejected)
                    journal.clear()
                    journal.addAll(prefixBeforeRejected)
                    journal.addAll(replayedTail)
                } else {
                    val remaining = journal.toList()
                    session.chronicle.importSerializedSnapshot(
                        snapshotJson = lastCanonicalSnapshot,
                        baseRevision = RevisionId(lastCanonicalRevision),
                    )
                    replayJournalEntries(remaining, replaceJournal = true)
                }
            }
        }

        updateStatus()
    }

    private fun replayJournalEntries(
        entries: List<JournalEntry<I>>,
        replaceJournal: Boolean,
    ) {
        val survivors = replayEntriesCollectingSurvivors(entries)
        if (replaceJournal) {
            journal.clear()
            journal.addAll(survivors)
        }
    }

    private fun replayEntriesCollectingSurvivors(
        entries: List<JournalEntry<I>>,
    ): List<JournalEntry<I>> {
        val survivors = mutableListOf<JournalEntry<I>>()
        for (entry in entries) {
            val baseRevBefore = session.chronicle.currentRevision.value
            val outcome = session.dispatch(entry.intent)
            when (entry) {
                is JournalEntry.Local<I> -> {
                    if (outcome.accepted) {
                        survivors.add(entry)
                    }
                }
                is JournalEntry.PendingAuthoritative<I> -> {
                    // Keep pending authoritative entry with refreshed baseRevision so its
                    // upcoming ServerCommit/ServerRollback still correlates cleanly by txId.
                    entry.pending = entry.pending.copy(baseRevision = baseRevBefore)
                    survivors.add(entry)
                }
            }
        }
        return survivors
    }

    private fun recordLocalIntent(intent: I) {
        val coalesceKey = session.definition.coalescePolicy(intent)?.key
        val last = journal.lastOrNull()
        if (coalesceKey != null && last is JournalEntry.Local<I> && last.coalesceKey == coalesceKey) {
            journal[journal.lastIndex] = JournalEntry.Local(intent = intent, coalesceKey = coalesceKey)
            return
        }
        journal.add(JournalEntry.Local(intent = intent, coalesceKey = coalesceKey))
        if (maxTrackedLocalIntents > 0) {
            var localCount = journal.count { it is JournalEntry.Local<I> }
            while (localCount > maxTrackedLocalIntents) {
                val oldestLocalIdx = journal.indexOfFirst { it is JournalEntry.Local<I> }
                if (oldestLocalIdx < 0) break
                journal.removeAt(oldestLocalIdx)
                localCount--
            }
        }
    }

    private fun updateStatus() {
        val pendingCount = pendingCommits.size
        syncStatus = when {
            pendingCount > 0 -> "Pending"
            connected -> "Synced"
            else -> "Local"
        }
        onStateChanged(syncStatus, pendingCount)
    }
}
