package dev.blok.runtime.dom

import dev.blok.runtime.TargetRectDto

/**
 * Pure Kotlin callback hooks exposed on `window.__BLOK_AGENT__` by [DomAdapter.installWindowAgentApi].
 */
class WindowAgentApiCallbacks(
    val sessionId: String,
    val snapshotJson: () -> String,
    val explainJson: (nodeId: String) -> String,
    val dispatchJson: (intentName: String, payloadJson: String) -> String,
    val clickNodeJson: (nodeId: String) -> String,
    val inputNodeJson: (nodeId: String, value: String) -> String,
    val simulateJson: (intentsJson: String) -> String,
    val timeTravelJson: (revision: Int) -> String,
    val runChaosJson: (timelines: Int, steps: Int) -> String,
    val toggleHud: () -> Unit,
)

/**
 * Opaque handle to a platform DOM element or shadow root container operated on by [DomAdapter].
 */
interface DomElement

/**
 * Capability handle exposed to a custom element's connect callback for managing
 * `ElementInternals` custom states (`:state(...)`) and form values.
 */
interface CustomElementHandle {
    /**
     * Adds or removes a custom state identifier on `ElementInternals.states`.
     */
    fun setCustomState(name: String, active: Boolean)

    /**
     * Sets the form submission value via `ElementInternals.setFormValue`.
     */
    fun setFormValue(value: String?)
}

/**
 * Platform-agnostic browser/DOM interop contract shared across common, JS, and WasmJs targets.
 */
interface DomAdapter {
    fun runWithViewTransition(
        enabled: Boolean,
        focusAfterId: String? = null,
        domMutate: () -> Unit,
    )

    fun installWindowAgentApi(api: WindowAgentApiCallbacks)

    fun measureInteractiveTargets(): Map<String, TargetRectDto>

    fun resolveSessionIdAndWsUrl(baseWsPath: String): Pair<String, String>

    fun scheduleTimeout(delayMs: Int, callback: () -> Unit)

    fun historyPushState(path: String)

    fun onPopState(callback: (String) -> Unit)

    fun currentPathname(): String

    /**
     * Creates an element in the SVG namespace (`http://www.w3.org/2000/svg`).
     */
    fun createSvgElement(tag: String): DomElement

    /**
     * Sets the `innerHTML` of [el] (supporting both regular elements and shadow roots).
     */
    fun setInnerHtml(el: DomElement, html: String)

    /**
     * Queries all descendants matching [selector] within [root].
     */
    fun querySelectorAll(root: DomElement, selector: String): List<DomElement>

    /**
     * Sets an inline CSS style property or custom property on [el].
     */
    fun setStyleProperty(el: DomElement, name: String, value: String)

    /**
     * Removes an inline CSS style property or custom property from [el].
     */
    fun removeStyleProperty(el: DomElement, name: String)

    /**
     * Opens a `<dialog>` modally via `showModal()`, safely no-oping if unsupported or already open.
     */
    fun showModal(dialog: DomElement)

    /**
     * Closes an open `<dialog>` via `close()`, safely no-oping if unsupported or already closed.
     */
    fun closeDialog(dialog: DomElement)

    /**
     * Attaches or reuses an open `ShadowRoot` on [host] and optionally applies [adoptedCss]
     * via `adoptedStyleSheets`, falling back to a `<style>` element inside the shadow root.
     */
    fun attachOpenShadowRoot(host: DomElement, adoptedCss: String? = null): DomElement

    /**
     * Registers an autonomous custom element extending `HTMLElement` (when not already registered)
     * with `ElementInternals` support when available.
     */
    fun defineCustomElement(
        tagName: String,
        onConnect: (DomElement, CustomElementHandle) -> (() -> Unit),
    ) = defineCustomElement(tagName = tagName, formAssociated = false, onConnect = onConnect)

    /**
     * Registers an autonomous custom element extending `HTMLElement` with configurable
     * [formAssociated] form participation and `ElementInternals` support.
     */
    fun defineCustomElement(
        tagName: String,
        formAssociated: Boolean,
        onConnect: (DomElement, CustomElementHandle) -> (() -> Unit),
    )
}
