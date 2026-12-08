package dev.blok.showcase

import dev.blok.runtime.BlokSession
import dev.blok.runtime.browser.AgentCortexHud
import dev.blok.runtime.browser.SurgicalDomMount
import dev.blok.runtime.browser.WindowAgentBridge
import kotlinx.browser.document
import kotlinx.browser.window
import org.w3c.dom.HTMLElement

/**
 * Browser (Kotlin/JS) entrypoint for Aegis Mission Control.
 * Boots once the DOM is ready and wires four layers together:
 * 1. [BlokSession]: MVCC Chronicle + AegisStore + Semantic Topology
 * 2. [SurgicalDomMount]: zero-VDOM DOM applier with OKLCH `@layer` CSS & `moveBefore()`
 * 3. [AgentCortexHud]: docked in-browser MVCC timeline, causal "Why?" inspector & chaos runner
 * 4. [WindowAgentBridge]: exposes `window.__BLOK_AGENT__` and connects `/agent/ws` to Ktor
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

    // 1. Instantiate the shared multiplatform Blok definition in browser memory.
    val session = BlokSession(AegisMissionBlok.definition)

    // 2. Mount real semantic DOM elements once and attach fine-grained Chronicle bindings.
    val mount = SurgicalDomMount(session, host)

    // 3. Attach the toggleable Agent Cortex HUD drawer outside <main>.
    val hud = AgentCortexHud(session, document.body ?: host)

    mount.mount(onToggleCortex = { hud.toggle() })
    hud.mount()

    // 4. Register window.__BLOK_AGENT__ and open WebSocket bridge to the Ktor control plane.
    val bridge = WindowAgentBridge(session, hud)
    bridge.install()
}
