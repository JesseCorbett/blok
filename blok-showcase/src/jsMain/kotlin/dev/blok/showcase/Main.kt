package dev.blok.showcase

import dev.blok.showcase.browser.bootAegis
import kotlinx.browser.document
import kotlinx.browser.window

/**
 * Browser (Kotlin/JS) entrypoint for Aegis Mission Control.
 * Delegates all hydration, routing, island rendering, and bridge setup to [bootAegis] in `webMain`.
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
