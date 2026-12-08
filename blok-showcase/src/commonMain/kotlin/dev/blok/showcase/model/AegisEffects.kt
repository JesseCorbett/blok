package dev.blok.showcase.model

import kotlinx.serialization.Serializable

/**
 * Explicit side effects emitted by pure state transitions (never hidden inside UI render code).
 * Handled post-commit by [dev.blok.showcase.state.createAegisEffectHandler].
 */
@Serializable
sealed interface AegisEffect {
    @Serializable
    data class AuditTelemetryEvent(val summary: String) : AegisEffect

    @Serializable
    data class RunSecurityAuditScan(val scanId: Int) : AegisEffect
}
