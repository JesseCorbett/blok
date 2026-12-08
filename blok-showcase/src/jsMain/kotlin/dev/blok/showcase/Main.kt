package dev.blok.showcase

import dev.blok.contract.ProjectionId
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
import org.w3c.dom.HTMLButtonElement
import org.w3c.dom.HTMLElement

/**
 * Browser (Kotlin/JS) entrypoint for Aegis Mission Control.
 * Boots once the DOM is ready and wires:
 * 1. [BlokSession]: MVCC Chronicle + BlokStore-backed AegisStore + Handle-First AegisContract
 * 2. Initial `?projection=desktop|mobile|markup` sync + unobtrusive top-bar Projection Switcher
 * 3. [SurgicalDomMount.hydrate]: hydrates SSR HTML without wiping DOM, wiring `IslandRegistry`
 * 4. [BlokRouter.bindBrowserHistory]: bidirectional History API sync (`/overview`, `/workstreams`, `/quorum`)
 * 5. [EffectRuntime]: deterministic post-commit async `RunSecurityAuditScan` pipeline
 * 6. [AgentCortexHud]: docked in-browser MVCC timeline, causal "Why?" inspector & chaos runner
 * 7. [WindowAgentBridge]: exposes `window.__BLOK_AGENT__` and connects `/agent/ws` with `aegisIntentAuthority`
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

    // Honor ?projection=desktop|mobile|markup before hydrating SSR DOM
    resolveInitialProjectionFromUrl(window.location.search)?.let { target ->
        if (target in session.availableProjections && target != session.activeProjectionId) {
            session.switchProjection(target)
        }
    }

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
    mountProjectionSwitcherBar(host, session)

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
    session.instance.onEffectsCommitted { effects ->
        effectRuntime.enqueue(effects)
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

private fun resolveInitialProjectionFromUrl(search: String): ProjectionId? {
    if (search.isBlank()) return null
    val query = search.removePrefix("?")
    for (pair in query.split("&")) {
        val parts = pair.split("=", limit = 2)
        if (parts.size == 2 && parts[0] == "projection") {
            return when (parts[1].trim().lowercase()) {
                "desktop" -> ProjectionId.Desktop
                "mobile" -> ProjectionId.Mobile
                "markup" -> ProjectionId.Markup
                else -> null
            }
        }
    }
    return null
}

private fun mountProjectionSwitcherBar(
    appHost: HTMLElement,
    session: BlokSession<AegisStore, AegisIntent, AegisEffect>,
) {
    val parent = appHost.parentNode ?: return
    val existing = document.getElementById("aegis-projection-bar")
    existing?.parentNode?.removeChild(existing)

    val bar = document.createElement("nav") as HTMLElement
    bar.id = "aegis-projection-bar"
    bar.className = "blok-row"
    bar.setAttribute("aria-label", "Live UI Projection Switcher")
    bar.setAttribute(
        "style",
        "background:var(--blok-surface-1);border-block-end:1px solid var(--blok-border-subtle);padding-inline:var(--blok-space-4);padding-block:var(--blok-space-2);font-size:0.875rem;",
    )

    val titleSpan = document.createElement("span") as HTMLElement
    titleSpan.className = "blok-subtitle"
    titleSpan.textContent = "Projection:"
    bar.appendChild(titleSpan)

    val options = listOf(
        ProjectionId.Desktop to "Desktop",
        ProjectionId.Mobile to "Mobile",
        ProjectionId.Markup to "Markup (Option D)",
    )
    val buttons = mutableMapOf<ProjectionId, HTMLButtonElement>()
    for ((projId, label) in options) {
        val btn = document.createElement("button") as HTMLButtonElement
        btn.type = "button"
        btn.className = "blok-btn"
        btn.setAttribute("data-projection", projId.value)
        btn.textContent = label
        btn.addEventListener("click", {
            if (session.activeProjectionId != projId) {
                session.switchProjection(projId)
            }
        })
        buttons[projId] = btn
        bar.appendChild(btn)
    }

    val revBadge = document.createElement("span") as HTMLElement
    revBadge.id = "aegis-projection-rev"
    revBadge.className = "blok-badge blok-row-end blok-text-mono"
    revBadge.setAttribute("data-tone", "cortex")
    bar.appendChild(revBadge)

    fun refresh() {
        val active = session.activeProjectionId
        for ((projId, btn) in buttons) {
            val isActive = projId == active
            btn.setAttribute("aria-pressed", isActive.toString())
            btn.setAttribute("data-tone", if (isActive) "cortex" else "neutral")
        }
        revBadge.textContent = "Chronicle Rev #${session.chronicle.currentRevision.value} • ${active.value}"
    }

    refresh()
    session.chronicle.onRevisionChanged { refresh() }
    session.instance.onProjectionChanged { _, _ -> refresh() }

    parent.insertBefore(bar, appHost)
}
