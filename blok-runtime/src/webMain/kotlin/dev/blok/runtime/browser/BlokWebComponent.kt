@file:OptIn(BlokInternal::class)

package dev.blok.runtime.browser

import dev.blok.BlokInternal
import dev.blok.chronicle.BindingHandle
import dev.blok.chronicle.Signal
import dev.blok.runtime.BlokSession
import dev.blok.runtime.flight.RuntimeMode
import dev.blok.runtime.ssr.HtmlRenderer
import dev.blok.style.CssSynthesizer
import dev.blok.style.ThemeSpec
import kotlinx.browser.document
import org.w3c.dom.HTMLElement

/**
 * Reactive `ElementInternals` signal hooks for an autonomous Blok custom element registered via
 * [defineBlokElement].
 *
 * @property pendingOptimisticCount Optional reactive count of pending optimistic server commits;
 *   when greater than `0`, toggles the `:state(optimistic-pending)` custom state.
 * @property offline Optional reactive flag toggling the `:state(offline)` custom state.
 * @property formValueSignal Optional reactive string submitted via `ElementInternals.setFormValue`
 *   when `formAssociated` is enabled.
 */
data class BlokElementInternalsConfig(
    val pendingOptimisticCount: Signal<Int>? = null,
    val offline: Signal<Boolean>? = null,
    val formValueSignal: Signal<String?>? = null,
)

/**
 * Registers an autonomous Web Component custom element (`extends HTMLElement`) that mounts
 * or hydrates a [BlokSession] inside an Open Shadow Root (using `adoptedStyleSheets` with
 * `<style>` fallback) or Light DOM, synchronizes `ElementInternals` `:state(hydrating)`,
 * `:state(optimistic-pending)`, `:state(offline)`, and optional `formAssociated` values, and
 * disposes all reactive subscriptions deterministically in `disconnectedCallback`.
 *
 * @param Store Domain store type of the mounted session.
 * @param I Typed intent union of the mounted session.
 * @param E Typed async effect union of the mounted session.
 * @param tagName Valid hyphenated custom element tag name (e.g., `"aegis-widget"`).
 * @param sessionFactory Factory invoked on each `connectedCallback` to create or resolve the element's [BlokSession].
 * @param theme [ThemeSpec] synthesized and scoped into the Shadow Root (or Light DOM `<style>`).
 * @param useShadowDom `true` to render inside an Open Shadow Root; `false` to mount directly into Light DOM.
 * @param formAssociated `true` to expose static `formAssociated = true` and participate in HTML `<form>` submission.
 * @param pendingOptimisticCount Optional shared signal driving `:state(optimistic-pending)` if [bindInternals] does not override it.
 * @param offline Optional shared signal driving `:state(offline)` if [bindInternals] does not override it.
 * @param formValueSignal Optional shared signal driving `ElementInternals.setFormValue` if [bindInternals] does not override it.
 * @param bindInternals Optional per-instance factory deriving [BlokElementInternalsConfig] from the newly created [BlokSession].
 * @param dom Browser DOM adapter used to register the custom element and attach Shadow Roots.
 * @param islands Registry of [WebIslandRenderer]s for any `SemanticIsland` nodes inside the element.
 * @param runtimeMode Execution mode passed to [SurgicalDomMount.hydrate] (defaults to [RuntimeMode.Production]).
 */
fun <Store, I : Any, E : Any> defineBlokElement(
    tagName: String,
    sessionFactory: () -> BlokSession<Store, I, E>,
    theme: ThemeSpec,
    useShadowDom: Boolean = true,
    formAssociated: Boolean = false,
    pendingOptimisticCount: Signal<Int>? = null,
    offline: Signal<Boolean>? = null,
    formValueSignal: Signal<String?>? = null,
    bindInternals: ((BlokSession<Store, I, E>) -> BlokElementInternalsConfig)? = null,
    dom: BrowserDomAdapter = platformDomAdapter(),
    islands: IslandRegistry = IslandRegistry.Empty,
    runtimeMode: RuntimeMode = RuntimeMode.Production,
) {
    val synthesizedCss = CssSynthesizer.synthesize(theme)
    val shadowCss = if (useShadowDom) HtmlRenderer.scopeCssForShadowRoot(synthesizedCss) else null
    var seq = 0

    dom.defineCustomElement(
        tagName = tagName,
        formAssociated = formAssociated,
    ) { hostDom, customHandle ->
        customHandle.setCustomState("hydrating", true)

        val session = sessionFactory()
        val chronicle = session.chronicle
        val extraHandles = mutableListOf<BindingHandle>()

        val mountTarget = if (useShadowDom) {
            dom.attachOpenShadowRoot(hostDom, adoptedCss = shadowCss)
        } else {
            ensureLightDomStyles(synthesizedCss)
            hostDom
        }

        val mount = SurgicalDomMount(
            session = session,
            host = mountTarget,
            dom = dom,
            islands = islands,
            manageDocumentGlobals = false,
            themeHostElement = hostDom,
        )
        mount.hydrate(onToggleCortex = null, runtimeMode = runtimeMode)
        customHandle.setCustomState("hydrating", false)

        val perInstanceConfig = bindInternals?.invoke(session)
        val effectivePending = perInstanceConfig?.pendingOptimisticCount ?: pendingOptimisticCount
        val effectiveOffline = perInstanceConfig?.offline ?: offline
        val effectiveFormValue = perInstanceConfig?.formValueSignal ?: formValueSignal

        if (effectivePending != null) {
            extraHandles += chronicle.subscribeBinding("wc.$tagName.pending#${++seq}") {
                customHandle.setCustomState("optimistic-pending", effectivePending.value > 0)
            }
        }
        if (effectiveOffline != null) {
            extraHandles += chronicle.subscribeBinding("wc.$tagName.offline#${++seq}") {
                customHandle.setCustomState("offline", effectiveOffline.value)
            }
        }
        if (formAssociated && effectiveFormValue != null) {
            extraHandles += chronicle.subscribeBinding("wc.$tagName.formValue#${++seq}") {
                customHandle.setFormValue(effectiveFormValue.value)
            }
        }

        val disposeElement: () -> Unit = {
            extraHandles.forEach { it.dispose() }
            extraHandles.clear()
            mount.dispose()
        }
        disposeElement
    }
}

private fun ensureLightDomStyles(css: String) {
    val existing = document.getElementById("blok-synthesized-css")
    if (existing == null) {
        val styleEl = document.createElement("style") as HTMLElement
        styleEl.id = "blok-synthesized-css"
        styleEl.textContent = css
        document.head?.appendChild(styleEl)
    } else if (existing.textContent.isNullOrBlank()) {
        existing.textContent = css
    }
}
