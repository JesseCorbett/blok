@file:OptIn(BlokInternal::class)

package dev.blok.runtime.dom

import dev.blok.BlokInternal
import dev.blok.runtime.TargetRectDto

/**
 * Pure Kotlin callback hooks exposed on `window.__BLOK_AGENT__` by [DomAdapter.installWindowAgentApi].
 *
 * @property sessionId Unique browser tab session identifier exposed on `window.__BLOK_AGENT__.sessionId`.
 * @property snapshotJson Returns the current [dev.blok.runtime.AgentSnapshot] serialized as JSON.
 * @property explainJson Returns the causal [dev.blok.runtime.NodeExplanationDto] JSON for a target semantic node ID.
 * @property dispatchJson Dispatches an intent by name and JSON payload and returns [dev.blok.runtime.DispatchResponseDto] JSON.
 * @property clickNodeJson Triggers a semantic node click by ID and returns [dev.blok.runtime.DispatchResponseDto] JSON.
 * @property inputNodeJson Supplies a raw value to a semantic input node by ID and returns [dev.blok.runtime.DispatchResponseDto] JSON.
 * @property simulateJson Executes a speculative intent sequence JSON payload and returns [dev.blok.runtime.SimulateResponseDto] JSON.
 * @property timeTravelJson Rewinds the Chronicle to a historical revision number and returns the resulting snapshot JSON.
 * @property runChaosJson Runs an in-browser ChaosExplorer burst for the given timeline and step counts and returns report JSON.
 * @property toggleHud Toggles visibility of the docked Agent Cortex HUD drawer.
 */
@BlokInternal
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
@BlokInternal
interface CustomElementHandle {
    /**
     * Adds or removes a custom state identifier on `ElementInternals.states`.
     *
     * @param name Custom state token (e.g., `"hydrating"`, `"optimistic-pending"`, `"offline"`).
     * @param active `true` to add the state token; `false` to remove it.
     */
    fun setCustomState(name: String, active: Boolean)

    /**
     * Sets the form submission value via `ElementInternals.setFormValue`.
     *
     * @param value Submitted form string value, or `null` to clear the element's form value.
     */
    fun setFormValue(value: String?)
}

/**
 * Platform-agnostic browser/DOM interop contract shared across common, JS, and WasmJs targets.
 *
 * History navigation helpers ([historyPushState], [onPopState], [currentPathname]) are part of the
 * public application API, while low-level DOM, Shadow Root, and custom-element plumbing methods
 * are marked [BlokInternal].
 */
interface DomAdapter {
    /**
     * Executes [domMutate] inside `document.startViewTransition(...)` when [enabled] is `true`
     * and the browser supports the View Transitions API, optionally restoring focus to the element
     * with ID [focusAfterId] once the transition completes.
     *
     * @param enabled Whether to use the View Transitions API when available.
     * @param focusAfterId Optional element ID to focus after the DOM mutation completes.
     * @param domMutate Callback performing the synchronous DOM updates.
     */
    @BlokInternal
    fun runWithViewTransition(
        enabled: Boolean,
        focusAfterId: String? = null,
        domMutate: () -> Unit,
    )

    /**
     * Attaches the JavaScript `window.__BLOK_AGENT__` inspection and control API backed by [api].
     *
     * @param api Callback suite delegating browser calls back to the live [dev.blok.runtime.BlokSession].
     */
    @BlokInternal
    fun installWindowAgentApi(api: WindowAgentApiCallbacks)

    /**
     * Measures rendered bounding-box dimensions for all visible interactive `[data-blok-node]`
     * elements in the document for touch-target density auditing.
     *
     * @return Map of semantic node IDs to their measured [TargetRectDto] dimensions.
     */
    @BlokInternal
    fun measureInteractiveTargets(): Map<String, TargetRectDto>

    /**
     * Generates a browser tab session ID and resolves the full WebSocket URL (including any auth
     * token discovered from query parameters, `<meta name="blok-agent-token">`, or `localStorage`)
     * for [baseWsPath].
     *
     * @param baseWsPath Relative WebSocket endpoint path (e.g., `"/agent/ws"`).
     * @return Pair of `(sessionId, wsUrl)`, where `wsUrl` is blank if no HTTP host is available.
     */
    @BlokInternal
    fun resolveSessionIdAndWsUrl(baseWsPath: String): Pair<String, String>

    /**
     * Schedules [callback] to execute after [delayMs] milliseconds via the host timer API.
     *
     * @param delayMs Delay duration in milliseconds.
     * @param callback Function invoked once the timeout elapses.
     */
    @BlokInternal
    fun scheduleTimeout(delayMs: Int, callback: () -> Unit)

    /**
     * Pushes a new browser history entry for [path] via `window.history.pushState`.
     *
     * @param path Target URL path to push onto the session history stack.
     */
    fun historyPushState(path: String)

    /**
     * Registers a listener invoked with the updated pathname whenever a browser `popstate` event fires.
     *
     * @param callback Handler receiving the new `window.location.pathname`.
     */
    fun onPopState(callback: (String) -> Unit)

    /**
     * Returns the current browser URL pathname (`window.location.pathname`).
     *
     * @return Current document pathname string.
     */
    fun currentPathname(): String

    /**
     * Creates an element in the SVG namespace (`http://www.w3.org/2000/svg`).
     *
     * @param tag SVG element local name (e.g., `"svg"`, `"path"`, `"circle"`).
     * @return Opaque [DomElement] wrapping the newly created SVG element.
     */
    @BlokInternal
    fun createSvgElement(tag: String): DomElement

    /**
     * Sets the `innerHTML` of [el] (supporting both regular elements and shadow roots).
     *
     * @param el Target element or shadow root handle.
     * @param html Raw HTML markup string to assign.
     */
    @BlokInternal
    fun setInnerHtml(el: DomElement, html: String)

    /**
     * Queries all descendants matching [selector] within [root].
     *
     * @param root Ancestor element or shadow root to search within.
     * @param selector CSS selector string.
     * @return List of matching descendant [DomElement] handles in document order.
     */
    @BlokInternal
    fun querySelectorAll(root: DomElement, selector: String): List<DomElement>

    /**
     * Sets an inline CSS style property or custom property on [el].
     *
     * @param el Target element handle.
     * @param name CSS property or custom property name (e.g., `"--blok-gap"`).
     * @param value CSS property value string.
     */
    @BlokInternal
    fun setStyleProperty(el: DomElement, name: String, value: String)

    /**
     * Removes an inline CSS style property or custom property from [el].
     *
     * @param el Target element handle.
     * @param name CSS property or custom property name to remove.
     */
    @BlokInternal
    fun removeStyleProperty(el: DomElement, name: String)

    /**
     * Opens a `<dialog>` modally via `showModal()`, safely no-oping if unsupported or already open.
     *
     * @param dialog Handle wrapping the target `<dialog>` element.
     */
    @BlokInternal
    fun showModal(dialog: DomElement)

    /**
     * Closes an open `<dialog>` via `close()`, safely no-oping if unsupported or already closed.
     *
     * @param dialog Handle wrapping the target `<dialog>` element.
     */
    @BlokInternal
    fun closeDialog(dialog: DomElement)

    /**
     * Attaches or reuses an open `ShadowRoot` on [host] and optionally applies [adoptedCss]
     * via `adoptedStyleSheets`, falling back to a `<style>` element inside the shadow root.
     *
     * @param host Host element handle receiving the open shadow root.
     * @param adoptedCss Optional CSS text to adopt or inject into the shadow root.
     * @return Opaque [DomElement] wrapping the open `ShadowRoot`.
     */
    @BlokInternal
    fun attachOpenShadowRoot(host: DomElement, adoptedCss: String? = null): DomElement

    /**
     * Registers an autonomous custom element extending `HTMLElement` (when not already registered)
     * with `ElementInternals` support when available.
     *
     * @param tagName Valid hyphenated custom element tag name (e.g., `"blok-widget"`).
     * @param onConnect Lifecycle callback invoked on `connectedCallback`, returning a disposer invoked on `disconnectedCallback`.
     */
    @BlokInternal
    fun defineCustomElement(
        tagName: String,
        onConnect: (DomElement, CustomElementHandle) -> (() -> Unit),
    ) = defineCustomElement(tagName = tagName, formAssociated = false, onConnect = onConnect)

    /**
     * Registers an autonomous custom element extending `HTMLElement` with configurable
     * [formAssociated] form participation and `ElementInternals` support.
     *
     * @param tagName Valid hyphenated custom element tag name.
     * @param formAssociated `true` to expose static `formAssociated = true` on the custom element class.
     * @param onConnect Lifecycle callback invoked on `connectedCallback`, returning a disposer invoked on `disconnectedCallback`.
     */
    @BlokInternal
    fun defineCustomElement(
        tagName: String,
        formAssociated: Boolean,
        onConnect: (DomElement, CustomElementHandle) -> (() -> Unit),
    )

    /**
     * Watches a CSS media query string via `window.matchMedia(query)`, immediately invoking
     * [onChange] with the initial `matches` state and attaching a `"change"` listener.
     *
     * @param query Valid CSS media query string (e.g., `"(prefers-reduced-motion: reduce)"`).
     * @param onChange Callback invoked immediately and whenever the media query match state changes.
     * @return Disposer function removing the exact `"change"` listener when invoked.
     */
    @BlokInternal
    fun watchMediaQuery(query: String, onChange: (Boolean) -> Unit): () -> Unit = {}

    /**
     * Reads the current browser viewport `(widthRem, heightRem)` computed as
     * `window.innerWidth / rootFontSizePx` and `window.innerHeight / rootFontSizePx`, falling back
     * to `16.0` px per `rem` when root font size is unavailable.
     *
     * @return Pair of `(widthRem, heightRem)` in `rem` units.
     */
    @BlokInternal
    fun readViewportSizeRem(): Pair<Double, Double> = 90.0 to 56.25

    /**
     * Registers a browser `window` `"resize"` listener invoking [onResize] with updated
     * `(widthRem, heightRem)` values.
     *
     * @param onResize Callback receiving updated viewport width and height in `rem`.
     * @return Disposer function removing the exact `"resize"` listener when invoked.
     */
    @BlokInternal
    fun watchViewportResize(onResize: (widthRem: Double, heightRem: Double) -> Unit): () -> Unit = {}
}
