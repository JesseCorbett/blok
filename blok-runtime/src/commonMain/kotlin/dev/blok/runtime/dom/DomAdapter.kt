package dev.blok.runtime.dom

import dev.blok.runtime.TargetRectDto

/**
 * Pure Kotlin callback hooks exposed on `window.__BLOK_AGENT__` by [DomAdapter.installWindowAgentApi].
 */
class WindowAgentApiCallbacks(
    val sessionId: String,
    val snapshotJson: () -> String,
    val explainJson: (nodeId: String) -> String,
    val dispatchJson: (intentName: String, payloadJson: String) -> String,
    val clickNodeJson: (nodeId: String) -> String,
    val inputNodeJson: (nodeId: String, value: String) -> String,
    val simulateJson: (intentsJson: String) -> String,
    val timeTravelJson: (revision: Int) -> String,
    val runChaosJson: (timelines: Int, steps: Int) -> String,
    val toggleHud: () -> Unit,
)

/**
 * Platform-agnostic browser/DOM interop contract shared across common, JS, and WasmJs targets.
 */
interface DomAdapter {
    fun runWithViewTransition(
        enabled: Boolean,
        focusAfterId: String? = null,
        domMutate: () -> Unit,
    )

    fun installWindowAgentApi(api: WindowAgentApiCallbacks)

    fun measureInteractiveTargets(): Map<String, TargetRectDto>

    fun resolveSessionIdAndWsUrl(baseWsPath: String): Pair<String, String>

    fun scheduleTimeout(delayMs: Int, callback: () -> Unit)

    fun historyPushState(path: String)

    fun onPopState(callback: (String) -> Unit)

    fun currentPathname(): String
}
