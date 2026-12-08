package dev.blok.showcase

import dev.blok.runtime.BlokSession
import dev.blok.runtime.browser.AgentCortexHud
import dev.blok.runtime.browser.SurgicalDomMount
import dev.blok.runtime.browser.WindowAgentBridge
import kotlinx.browser.document
import kotlinx.browser.window
import org.w3c.dom.COMPLETE
import org.w3c.dom.DocumentReadyState
import org.w3c.dom.HTMLElement
import org.w3c.dom.INTERACTIVE

/**
 * Browser (Kotlin/WasmJs) entrypoint for Aegis Mission Control.
 * Boots once the DOM is ready and wires the identical shared [SurgicalDomMount],
 * [AgentCortexHud], and [WindowAgentBridge] layers used by Kotlin/JS.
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

    val session = BlokSession(AegisMissionBlok.definition)
    val mount = SurgicalDomMount(session, host)
    val hud = AgentCortexHud(session, document.body ?: host)

    mount.mount(onToggleCortex = { hud.toggle() })
    hud.mount()

    val bridge = WindowAgentBridge(session, hud)
    bridge.install()
}
