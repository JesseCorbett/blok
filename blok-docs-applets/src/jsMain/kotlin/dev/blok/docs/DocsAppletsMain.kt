package dev.blok.docs

import dev.blok.docs.gallery.mountUiGalleryApplet
import dev.blok.style.ThemeMode
import kotlinx.browser.document
import kotlinx.browser.window
import org.w3c.dom.HTMLElement
import org.w3c.dom.MutationObserver
import org.w3c.dom.MutationObserverInit

private const val APPLETS_CSS_ELEMENT_ID = "blok-applets-css"
private val mountedApplets = mutableListOf<MountedApplet>()
private var initialized = false
private var activeSiteTheme: ThemeMode = ThemeMode.Dark

fun main() {
    window.addEventListener("DOMContentLoaded", {
        bootDocsApplets()
    })
    val state = document.readyState.toString()
    if (state != "loading") {
        bootDocsApplets()
    }
}

private fun readSiteThemeMode(): ThemeMode {
    val attr = document.documentElement?.getAttribute("data-blok-theme")?.trim()?.lowercase()
    return if (attr == "light") ThemeMode.Light else ThemeMode.Dark
}

private fun injectOrRefreshAppletsCss(mode: ThemeMode) {
    val head = document.head ?: return
    val existing = document.getElementById(APPLETS_CSS_ELEMENT_ID) as? HTMLElement
    val styleEl = existing ?: (document.createElement("style") as HTMLElement).also {
        it.id = APPLETS_CSS_ELEMENT_ID
        head.appendChild(it)
    }
    styleEl.textContent = buildEmbeddedAppletCss(DocsAppletTheme, mode)
}

private fun observeSiteThemeChanges() {
    val rootEl = document.documentElement ?: return
    val observer = MutationObserver { _, _ ->
        val nextMode = readSiteThemeMode()
        if (nextMode != activeSiteTheme) {
            activeSiteTheme = nextMode
            injectOrRefreshAppletsCss(nextMode)
            mountedApplets.toList().forEach { applet ->
                try {
                    applet.setThemeMode(nextMode)
                } catch (_: Throwable) {
                }
            }
        }
    }
    observer.observe(
        rootEl,
        MutationObserverInit(
            attributes = true,
            attributeFilter = arrayOf("data-blok-theme"),
        ),
    )
}

private fun bootDocsApplets() {
    if (initialized) return
    initialized = true

    try {
        activeSiteTheme = readSiteThemeMode()
        injectOrRefreshAppletsCss(activeSiteTheme)
        observeSiteThemeChanges()

        val hosts = document.querySelectorAll("[data-blok-applet]")
        for (i in 0 until hosts.length) {
            val host = hosts.item(i) as? HTMLElement ?: continue
            if (host.getAttribute("data-blok-applet-mounted") == "true") continue
            val name = host.getAttribute("data-blok-applet")?.trim()?.lowercase() ?: continue
            val mounted: MountedApplet? = try {
                when (name) {
                    "hero-quota" -> mountHeroQuotaApplet(host, activeSiteTheme)
                    "oklch-lab" -> mountOklchLabApplet(host, activeSiteTheme)
                    "projection-swapper" -> mountProjectionSwapperApplet(host, activeSiteTheme)
                    "markup-playground" -> mountMarkupPlaygroundApplet(host, activeSiteTheme)
                    "async-effects" -> mountAsyncEffectsApplet(host, activeSiteTheme)
                    "ui-gallery" -> mountUiGalleryApplet(host, activeSiteTheme)
                    else -> null
                }
            } catch (_: Throwable) {
                null
            }
            if (mounted != null) {
                host.setAttribute("data-blok-applet-mounted", "true")
                mountedApplets.add(mounted)
            }
        }
    } catch (_: Throwable) {
        // Never throw uncaught console errors when pages contain 0 or partial applets.
    }
}
