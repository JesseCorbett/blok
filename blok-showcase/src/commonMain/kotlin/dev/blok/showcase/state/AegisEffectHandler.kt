package dev.blok.showcase.state

import dev.blok.effects.EffectHandler
import dev.blok.showcase.model.AegisEffect
import dev.blok.showcase.model.AegisIntent
import kotlinx.coroutines.delay

/**
 * Deterministic post-commit [EffectHandler] executing async security audit scans with
 * latest-wins cancellation under key `"security-scan"`.
 */
fun createAegisEffectHandler(
    scanDurationMs: Long = 600L,
    onTelemetry: (String) -> Unit = {},
): EffectHandler<AegisEffect, AegisIntent> = EffectHandler { effect ->
    when (effect) {
        is AegisEffect.AuditTelemetryEvent -> onTelemetry(effect.summary)
        is AegisEffect.RunSecurityAuditScan -> {
            launchLatest("security-scan") {
                delay(scanDurationMs)
                dispatch(AegisIntent.CompleteAsyncSecurityScan(scanId = effect.scanId, passed = true))
            }
        }
    }
}
