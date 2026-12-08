package dev.blok.runtime.sync

import dev.blok.chronicle.CellDelta
import dev.blok.chronicle.InvariantViolation
import kotlinx.serialization.Serializable

/**
 * Classifies whether a user/agent intent can commit solely on the local client [dev.blok.chronicle.Chronicle]
 * at 0ms or requires authoritative server validation over `/agent/ws`.
 */
@Serializable
enum class IntentAuthority {
    Local,
    Authoritative,
}

/**
 * Optimistic client transaction awaiting canonical [SyncEnvelope.ServerCommit] or
 * [SyncEnvelope.ServerRollback] from the authoritative JVM server.
 */
@Serializable
data class PendingServerCommit(
    val txId: String,
    val baseRevision: Long,
    val intentName: String,
    val payloadJson: String,
)

/**
 * Bidirectional full-stack MVCC synchronization messages exchanged over `/agent/ws`.
 */
@Serializable
sealed interface SyncEnvelope {
    @Serializable
    data class ClientIntent(
        val txId: String,
        val sessionId: String,
        val baseRevision: Long,
        val intentName: String,
        val payloadJson: String,
    ) : SyncEnvelope

    @Serializable
    data class ServerCommit(
        val txId: String,
        val canonicalRevision: Long,
        val intentName: String,
        val payloadJson: String,
        val cellDeltas: List<CellDelta> = emptyList(),
    ) : SyncEnvelope

    @Serializable
    data class ServerRollback(
        val txId: String,
        val canonicalRevision: Long,
        val violations: List<InvariantViolation> = emptyList(),
    ) : SyncEnvelope

    @Serializable
    data class InitialSync(
        val canonicalRevision: Long,
        val cellValuesJson: Map<String, String> = emptyMap(),
    ) : SyncEnvelope
}
