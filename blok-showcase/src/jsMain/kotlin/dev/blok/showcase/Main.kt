package dev.blok.showcase

import dev.blok.effects.EffectRuntime
import dev.blok.runtime.BlokSession
import dev.blok.runtime.browser.AgentCortexHud
import dev.blok.runtime.browser.IslandRegistry
import dev.blok.runtime.browser.SurgicalDomMount
import dev.blok.runtime.browser.WindowAgentBridge
import dev.blok.runtime.browser.platformDomAdapter
import kotlinx.browser.document
import kotlinx.browser.window
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import org.w3c.dom.HTMLElement

/**
 * Browser (Kotlin/JS) entrypoint for Aegis Mission Control.
 * Boots once the DOM is ready and wires six layers together:
 * 1. [BlokSession]: MVCC Chronicle + BlokStore-backed AegisStore + Semantic Topology
 * 2. [SurgicalDomMount.hydrate]: hydrates SSR HTML without wiping DOM, wiring `IslandRegistry`
 * 3. [BlokRouter.bindBrowserHistory]: bidirectional History API sync (`/overview`, `/workstreams`, `/quorum`)
 * 4. [EffectRuntime]: deterministic post-commit async `RunSecurityAuditScan` pipeline
 * 5. [AgentCortexHud]: docked in-browser MVCC timeline, causal "Why?" inspector & chaos runner
 * 6. [WindowAgentBridge]: exposes `window.__BLOK_AGENT__` and connects `/agent/ws` with `aegisIntentAuthority`
 */
fun main() {
    window.addEventListener("DOMContentLoaded", {
        bootAegis()
    })
    val state = document.readyState.toString()
    if (state == "interactive" || state == "complete") {
        bootAegis()
    }
}

private var booted = false

private fun bootAegis() {
    if (booted) return
    val host = document.getElementById("blok-app") as? HTMLElement ?: return
    booted = true

    val dom = platformDomAdapter()
    val session = BlokSession(AegisMissionBlok.definition)
    val islands = IslandRegistry()
        .withRenderer("token-allocation-chart", TokenAllocationChartRenderer)

    val mount = SurgicalDomMount(
        session = session,
        host = host,
        dom = dom,
        islands = islands,
    )
    val hud = AgentCortexHud(session, document.body ?: host, dom = dom)

    // Hydrate SSR DOM cleanly when `[data-blok-root]` is present (falls back to mount otherwise).
    mount.hydrate(onToggleCortex = { hud.toggle() })
    hud.mount()

    // Bidirectional Chronicle-native browser history synchronization.
    session.store.router.bindBrowserHistory(
        readPath = { dom.currentPathname() },
        pushPath = { path -> dom.historyPushState(path) },
        onPopState = { cb -> dom.onPopState(cb) },
        dispatchRouteIntent = { target ->
            if (session.chronicle.readNow { session.store.router.route.value } != target) {
                session.dispatch(AegisIntent.NavigateTo(target))
            }
        },
    )

    // Deterministic post-commit async EffectRuntime for security audit scans.
    val effectScope = CoroutineScope(SupervisorJob())
    val effectRuntime = EffectRuntime<AegisStore, AegisIntent, AegisEffect>(
        scope = effectScope,
        dispatchIntent = { intent -> session.instance.dispatch(intent) },
        handler = createAegisEffectHandler(),
    )
    var processedEffects = session.instance.emittedEffects.size
    session.chronicle.onRevisionChanged {
        val total = session.instance.emittedEffects.size
        if (total > processedEffects) {
            val newlyEmitted = session.instance.emittedEffects.subList(processedEffects, total).toList()
            processedEffects = total
            effectRuntime.enqueue(newlyEmitted)
        }
    }

    // Register window.__BLOK_AGENT__ and open WebSocket bridge with Local/Authoritative classification.
    val bridge = WindowAgentBridge(
        session = session,
        hud = hud,
        dom = dom,
        authorityClassifier = ::aegisIntentAuthority,
    )
    bridge.install()
}
