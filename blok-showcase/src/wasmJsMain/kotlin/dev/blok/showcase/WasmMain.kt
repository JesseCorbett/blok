package dev.blok.showcase

import dev.blok.showcase.browser.bootAegis
import kotlinx.browser.document
import kotlinx.browser.window
import org.w3c.dom.COMPLETE
import org.w3c.dom.DocumentReadyState
import org.w3c.dom.INTERACTIVE

/**
 * Browser (Kotlin/WasmJs) entrypoint for Aegis Mission Control.
 * Delegates all hydration, routing, island rendering, and bridge setup to [bootAegis] in `webMain`.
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
