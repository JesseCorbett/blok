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
import org.w3c.dom.COMPLETE
import org.w3c.dom.DocumentReadyState
import org.w3c.dom.HTMLElement
import org.w3c.dom.INTERACTIVE

/**
 * Browser (Kotlin/WasmJs) entrypoint for Aegis Mission Control.
 * Boots once the DOM is ready and wires the identical [SurgicalDomMount.hydrate],
 * [BlokRouter], [EffectRuntime], [IslandRegistry], [AgentCortexHud], and [WindowAgentBridge]
 * layers used by Kotlin/JS (on static `wasm.html`, `hydrate(...)` falls back cleanly to `mount(...)`).
 */
fun main() {
    window.addEventListener("DOMContentLoaded", {
        bootAegis()
    })
    val state = document.readyState
    if (state == DocumentReadyState.INTERACTIVE || state == DocumentReadyState.COMPLETE) {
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

    mount.hydrate(onToggleCortex = { hud.toggle() })
    hud.mount()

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

    val bridge = WindowAgentBridge(
        session = session,
        hud = hud,
        dom = dom,
        authorityClassifier = ::aegisIntentAuthority,
    )
    bridge.install()
}
