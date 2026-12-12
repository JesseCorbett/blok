package dev.blok.notes

import dev.blok.notes.model.MochiAppBlok
import dev.blok.runtime.BlokSession
import dev.blok.runtime.browser.SurgicalDomMount
import dev.blok.runtime.browser.asDomElement
import dev.blok.runtime.browser.platformDomAdapter
import dev.blok.runtime.flight.RuntimeMode
import kotlinx.browser.document
import kotlinx.browser.window
import org.w3c.dom.HTMLElement

private var booted: Boolean = false

/**
 * Browser entrypoint hydrating the SSR Mochi Notes workspace via [SurgicalDomMount].
 */
fun main() {
    if (document.readyState == "loading".asDynamic()) {
        window.addEventListener("DOMContentLoaded", { bootMochiBrowser() })
    } else {
        bootMochiBrowser()
    }
}

private fun bootMochiBrowser() {
    if (booted) return
    booted = true

    val host = (document.getElementById("blok-app") ?: document.body) as? HTMLElement ?: return
    val modeAttr = document.querySelector("meta[name='blok-runtime-mode']")?.getAttribute("content")
    val runtimeMode = if (modeAttr.equals("production", ignoreCase = true)) {
        RuntimeMode.Production
    } else {
        RuntimeMode.Development
    }

    val session = BlokSession(MochiAppBlok.definition)
    val dom = platformDomAdapter()
    val mount = SurgicalDomMount(
        session = session,
        host = host.asDomElement(),
        dom = dom,
    )
    mount.hydrate(onToggleCortex = null, runtimeMode = runtimeMode)
}
