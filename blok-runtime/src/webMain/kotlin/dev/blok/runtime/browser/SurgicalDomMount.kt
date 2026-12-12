@file:OptIn(BlokInternal::class)

package dev.blok.runtime.browser

import dev.blok.BlokInternal
import dev.blok.chronicle.BindingHandle
import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.KeyedSignal
import dev.blok.chronicle.SimulationVerdict
import dev.blok.chronicle.constSignal
import dev.blok.chronicle.isConstant
import dev.blok.contract.SelectedFileMeta
import dev.blok.runtime.BlokSession
import dev.blok.runtime.dom.DomAdapter
import dev.blok.runtime.dom.DomElement
import dev.blok.runtime.flight.RuntimeMode
import dev.blok.style.AnimationSpec
import dev.blok.style.CssSynthesizer
import dev.blok.style.MediaEnvironment
import dev.blok.style.PointerKind
import dev.blok.style.ScopedStyleCollector
import dev.blok.style.StyleModifier
import dev.blok.style.SurfaceContext
import dev.blok.style.ThemeMode
import dev.blok.style.ViewportOrientation
import dev.blok.style.cssTokens
import dev.blok.topology.ConditionalNode
import dev.blok.topology.DocumentRootNode
import dev.blok.topology.IslandIsolation
import dev.blok.topology.IslandMountHandle
import dev.blok.topology.KeyedListNode
import dev.blok.topology.LayoutKind
import dev.blok.topology.PrimitiveElementNode
import dev.blok.topology.RawHtmlBinding
import dev.blok.topology.RawHtmlNode
import dev.blok.topology.SemanticIslandNode
import dev.blok.topology.SemanticNode
import dev.blok.topology.SvgNode
import dev.blok.topology.SvgShapeNode
import kotlinx.browser.document
import kotlinx.browser.window
import org.w3c.dom.Element
import org.w3c.dom.HTMLButtonElement
import org.w3c.dom.HTMLDetailsElement
import org.w3c.dom.HTMLDialogElement
import org.w3c.dom.HTMLElement
import org.w3c.dom.HTMLInputElement
import org.w3c.dom.HTMLProgressElement
import org.w3c.dom.HTMLSelectElement
import org.w3c.dom.HTMLTextAreaElement
import org.w3c.dom.MessageEvent
import org.w3c.dom.Node
import org.w3c.dom.ParentNode
import org.w3c.dom.events.Event
import org.w3c.dom.events.KeyboardEvent
import org.w3c.dom.events.MouseEvent
import kotlin.math.roundToInt

/**
 * Browser-DOM wrapper implementing [DomElement] around a W3C [Node] (such as an [Element]
 * or `ShadowRoot`).
 *
 * @property node Underlying browser W3C DOM [Node].
 */
@BlokInternal
class WebDomElement(val node: Node) : DomElement

/**
 * Wraps this W3C DOM [Node] (such as an [Element] or `ShadowRoot`) as a platform-agnostic
 * [DomElement] suitable for passing to [SurgicalDomMount] or [DomAdapter].
 *
 * @return Opaque [DomElement] wrapping this [Node].
 */
fun Node.asDomElement(): DomElement = WebDomElement(this)

/**
 * Unwraps the underlying W3C DOM [Node] from this [DomElement], or returns `null` if it is not a
 * [WebDomElement].
 *
 * @return Underlying W3C [Node], or `null`.
 */
@BlokInternal
fun DomElement.asNode(): Node? = (this as? WebDomElement)?.node

/**
 * Unwraps the underlying W3C [Element] from this [DomElement], or returns `null` if it is not a
 * [WebDomElement] wrapping an [Element].
 *
 * @return Underlying W3C [Element], or `null`.
 */
@BlokInternal
fun DomElement.asElement(): Element? = (this as? WebDomElement)?.node as? Element

/**
 * Unwraps the underlying W3C [HTMLElement] from this [DomElement], or returns `null` if it is not
 * a [WebDomElement] wrapping an [HTMLElement].
 *
 * @return Underlying W3C [HTMLElement], or `null`.
 */
@BlokInternal
fun DomElement.asHtmlElement(): HTMLElement? = (this as? WebDomElement)?.node as? HTMLElement

/**
 * Browser-DOM extension of [DomAdapter] adding W3C DOM node operations shared across `jsMain`
 * and `wasmJsMain`.
 *
 * Inherited history navigation methods from [DomAdapter] remain public for application routing,
 * while low-level DOM reconciliation and fallback methods declared here are [BlokInternal].
 */
interface BrowserDomAdapter : DomAdapter {
    /**
     * Atomically moves [child] before [reference] within [parent] using `Element.moveBefore()`
     * when supported and already connected to [parent], preserving focus, selection, and CSS
     * animations; otherwise falls back to `parent.insertBefore(child, reference)`.
     *
     * @param parent Destination parent [Element].
     * @param child Child [Node] to move or insert.
     * @param reference Sibling [Node] before which [child] should be placed, or `null` to append.
     */
    @BlokInternal
    fun atomicMoveOrInsert(parent: Element, child: Node, reference: Node?)

    /**
     * Configures `<dialog closedby="any">` light-dismiss behavior on [dialog], installing a
     * backdrop click listener fallback when the browser lacks native `closedBy` support.
     *
     * @param dialog Target `<dialog>` element.
     */
    @BlokInternal
    fun wireDialogLightDismissFallback(dialog: HTMLDialogElement)

    /**
     * Configures declarative Invoker Command attributes (`commandfor` and `command`) on [button],
     * attaching a click listener fallback when the browser lacks native Invoker Commands support.
     *
     * @param button Invoking `<button>` element.
     * @param targetId DOM `id` of the controlled `<dialog>` or `[popover]` element.
     * @param command Invoker command string (`"show-modal"`, `"close"`, `"toggle-popover"`, `"show-popover"`, or `"hide-popover"`).
     */
    @BlokInternal
    fun wireInvokerCommandFallback(button: HTMLButtonElement, targetId: String, command: String)

    /**
     * Opens a `[popover]` element into the browser top layer via `showPopover()` when supported,
     * falling back to the `:popover-open` class otherwise.
     *
     * @param target Popover host [HTMLElement].
     */
    @BlokInternal
    fun showPopover(target: HTMLElement)

    /**
     * Hides an open `[popover]` element via `hidePopover()` when supported, falling back to
     * removing the `:popover-open` class otherwise.
     *
     * @param target Popover host [HTMLElement].
     */
    @BlokInternal
    fun hidePopover(target: HTMLElement)

    /**
     * Reports whether a `[popover]` element is currently open (`:popover-open` pseudo-class or
     * `.\\:popover-open` fallback class).
     *
     * @param target Popover host [HTMLElement].
     * @return `true` if [target] is currently showing as a popover.
     */
    @BlokInternal
    fun isPopoverOpen(target: HTMLElement): Boolean

    /**
     * Extracts a UTF-8 text payload from a WebSocket [MessageEvent], returning `null` if the
     * message frame is not a string.
     *
     * @param event Incoming WebSocket [MessageEvent].
     * @return String payload, or `null` if non-text.
     */
    @BlokInternal
    fun extractMessageText(event: MessageEvent): String?

    /**
     * Extracts metadata-only [SelectedFileMeta] descriptors from a file `<input type="file">` element.
     *
     * @param input Target file input element after a `change` event.
     * @return Ordered list of [SelectedFileMeta] descriptors for the selected files.
     */
    @BlokInternal
    fun extractFilesFromInput(input: HTMLInputElement): List<SelectedFileMeta>

    /**
     * Extracts metadata-only [SelectedFileMeta] descriptors from a drag-and-drop `drop` [Event].
     *
     * @param event Browser `drop` event carrying `dataTransfer.files`.
     * @return Ordered list of [SelectedFileMeta] descriptors for the dropped files.
     */
    @BlokInternal
    fun extractFilesFromDropEvent(event: Event): List<SelectedFileMeta>

    /**
     * Reads the computed document root `font-size` in CSS pixels, falling back to `16.0` when
     * unavailable.
     *
     * @return Document root font size in CSS pixels (`> 0.0`).
     */
    @BlokInternal
    fun readRootFontSizePx(): Double = 16.0
}

/**
 * Returns the platform-specific [BrowserDomAdapter] implementation for the active browser target
 * (`JsDomAdapter` on Kotlin/JS, `WasmDomAdapter` on Kotlin/WasmJs).
 *
 * @return Singleton [BrowserDomAdapter] for the current browser environment.
 */
expect fun platformDomAdapter(): BrowserDomAdapter

/**
 * Shared `webMain` DOM/Browser logic factored out from `JsDomAdapter` and `WasmDomAdapter` so only
 * platform-specific JS interop hooks live in `jsMain` / `wasmJsMain`.
 */
@BlokInternal
abstract class AbstractWebDomAdapter : BrowserDomAdapter {
    /**
     * Detects whether the browser natively supports the `<dialog closedby>` property.
     *
     * @return `true` if `HTMLDialogElement.prototype` defines `closedBy`.
     */
    protected abstract fun hasNativeClosedBy(): Boolean

    /**
     * Detects whether the browser natively supports Invoker Commands (`commandForElement`).
     *
     * @return `true` if `HTMLButtonElement.prototype` defines `commandForElement`.
     */
    protected abstract fun hasNativeInvokers(): Boolean

    /**
     * Detects whether the browser natively supports the Popover API (`HTMLElement.prototype.popover`).
     *
     * @return `true` if native popover methods are available.
     */
    protected abstract fun hasNativePopover(): Boolean

    /**
     * Invokes the native `target.togglePopover()` method on [target].
     *
     * @param target Popover host [HTMLElement].
     */
    protected abstract fun nativeTogglePopover(target: HTMLElement)

    /**
     * Invokes the native `target.showPopover()` method on [target].
     *
     * @param target Popover host [HTMLElement].
     */
    protected abstract fun nativeShowPopover(target: HTMLElement)

    /**
     * Invokes the native `target.hidePopover()` method on [target].
     *
     * @param target Popover host [HTMLElement].
     */
    protected abstract fun nativeHidePopover(target: HTMLElement)

    /**
     * Generates a unique browser tab session identifier (preferring `crypto.randomUUID()` when available).
     *
     * @return Generated tab session identifier string.
     */
    protected abstract fun generateSessionId(): String

    /**
     * Extracts a single URL query parameter named [name] from the raw [search] query string.
     *
     * @param search Raw `window.location.search` query string.
     * @param name Query parameter name to look up.
     * @return Parameter value if present, or `null`.
     */
    protected abstract fun getQueryParam(search: String, name: String): String?

    /**
     * Percent-encodes [value] for safe inclusion in a URL query component via `encodeURIComponent`.
     *
     * @param value Raw string value to encode.
     * @return URI-component-encoded string.
     */
    protected abstract fun encodeUriComponent(value: String): String

    /**
     * Moves keyboard focus to the [HTMLElement] with DOM ID [focusAfterId] if non-null and present
     * in the active document.
     *
     * @param focusAfterId Optional DOM element ID to focus after a view transition or DOM update.
     */
    protected fun routeFocus(focusAfterId: String?) {
        if (focusAfterId == null) return
        val el = document.getElementById(focusAfterId) as? HTMLElement ?: return
        el.focus()
    }

    override fun wireDialogLightDismissFallback(dialog: HTMLDialogElement) {
        dialog.setAttribute("closedby", "any")
        if (!hasNativeClosedBy()) {
            dialog.addEventListener("click", { event ->
                if (event.target !== dialog) return@addEventListener
                val mouse = event as? MouseEvent ?: return@addEventListener
                val rect = dialog.getBoundingClientRect()
                val insideContent =
                    rect.top <= mouse.clientY &&
                        mouse.clientY <= rect.top + rect.height &&
                        rect.left <= mouse.clientX &&
                        mouse.clientX <= rect.left + rect.width
                if (!insideContent) {
                    dialog.close()
                }
            })
        }
    }

    override fun wireInvokerCommandFallback(
        button: HTMLButtonElement,
        targetId: String,
        command: String,
    ) {
        button.setAttribute("commandfor", targetId)
        button.setAttribute("command", command)
        if (!hasNativeInvokers()) {
            button.addEventListener("click", {
                val target = findElementByIdInTree(button, targetId) as? HTMLElement ?: return@addEventListener
                when (command) {
                    "show-modal" -> {
                        val dlg = target as? HTMLDialogElement
                        if (dlg != null && !dlg.open) showModal(dlg.asDomElement())
                    }
                    "close" -> {
                        val dlg = target as? HTMLDialogElement
                        if (dlg != null && dlg.open) closeDialog(dlg.asDomElement())
                    }
                    "toggle-popover" -> togglePopoverFallback(target, button)
                    "show-popover" -> showPopoverFallback(target, button)
                    "hide-popover" -> hidePopoverFallback(target, button)
                }
            })
        }
    }

    private fun findElementByIdInTree(origin: Node, targetId: String): Element? {
        var rootNode: Node = origin
        while (rootNode.parentNode != null) {
            rootNode = rootNode.parentNode!!
        }
        val escaped = targetId.replace("\\", "\\\\").replace("\"", "\\\"")
        val fromRoot = (rootNode as? ParentNode)?.querySelector("[id=\"$escaped\"]")
        return fromRoot ?: document.getElementById(targetId)
    }

    private fun togglePopoverFallback(target: HTMLElement, invoker: HTMLButtonElement) {
        if (hasNativePopover()) {
            nativeTogglePopover(target)
            val isOpen = target.matches(":popover-open")
            invoker.setAttribute("aria-expanded", isOpen.toString())
        } else {
            val isOpen = target.classList.toggle(":popover-open")
            invoker.setAttribute("aria-expanded", isOpen.toString())
        }
    }

    override fun isPopoverOpen(target: HTMLElement): Boolean {
        return if (hasNativePopover()) {
            runCatching { target.matches(":popover-open") }.getOrDefault(false)
        } else {
            target.classList.contains(":popover-open")
        }
    }

    override fun showPopover(target: HTMLElement) {
        if (hasNativePopover()) {
            if (!isPopoverOpen(target)) {
                try {
                    nativeShowPopover(target)
                } catch (_: Throwable) {
                }
            }
        } else {
            target.classList.add(":popover-open")
        }
    }

    override fun hidePopover(target: HTMLElement) {
        if (hasNativePopover()) {
            if (isPopoverOpen(target)) {
                try {
                    nativeHidePopover(target)
                } catch (_: Throwable) {
                }
            }
        } else {
            target.classList.remove(":popover-open")
        }
    }

    private fun showPopoverFallback(target: HTMLElement, invoker: HTMLButtonElement) {
        showPopover(target)
        invoker.setAttribute("aria-expanded", "true")
    }

    private fun hidePopoverFallback(target: HTMLElement, invoker: HTMLButtonElement) {
        hidePopover(target)
        invoker.setAttribute("aria-expanded", "false")
    }

    override fun measureInteractiveTargets(): Map<String, dev.blok.runtime.TargetRectDto> {
        val result = linkedMapOf<String, dev.blok.runtime.TargetRectDto>()
        val nodes = document.querySelectorAll("[data-blok-node]")
        for (i in 0 until nodes.length) {
            val el = nodes.item(i) as? Element ?: continue
            val nodeId = el.getAttribute("data-blok-node")?.takeIf { it.isNotBlank() } ?: continue
            val control: Element? = when {
                el.matches("button, input, select, textarea") -> el
                el.classList.contains("blok-field") -> el.querySelector("input, select, textarea")
                el.getAttribute("tabindex") == "0" &&
                    (el.getAttribute("role") == "button" || el.getAttribute("role") == "radio") -> el
                el.hasAttribute("data-blok-island") &&
                    el.getAttribute("data-blok-keyboard-model") != "none" -> el
                else -> null
            }
            if (control != null) {
                val rect = control.getBoundingClientRect()
                if (rect.width > 0.0 || rect.height > 0.0) {
                    result[nodeId] = dev.blok.runtime.TargetRectDto(width = rect.width, height = rect.height)
                }
            }
        }
        return result
    }

    override fun resolveSessionIdAndWsUrl(baseWsPath: String): Pair<String, String> {
        val sessionId = generateSessionId()
        val protocol = if (window.location.protocol == "https:") "wss:" else "ws:"
        val host = window.location.host
        if (host.isBlank()) return sessionId to ""
        val token = resolveAuthToken()
        val room = resolveRoomParam()
        val cleanPath = if (baseWsPath.startsWith("/")) baseWsPath else "/$baseWsPath"
        val wsUrl = buildString {
            append("$protocol//$host$cleanPath?sessionId=${encodeUriComponent(sessionId)}")
            if (room != null) {
                append("&room=${encodeUriComponent(room)}")
            }
            if (token != null) {
                append("&token=${encodeUriComponent(token)}")
            }
        }
        return sessionId to wsUrl
    }

    private fun resolveRoomParam(): String? {
        val fromQuery = runCatching {
            val search = window.location.search
            if (search.isNotBlank()) {
                getQueryParam(search, "room")?.trim()?.takeIf { it.isNotBlank() }
            } else {
                null
            }
        }.getOrNull()
        if (fromQuery != null) return fromQuery

        return runCatching {
            document.querySelector("meta[name='blok-room']")
                ?.getAttribute("content")
                ?.trim()
                ?.takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    private fun resolveAuthToken(): String? {
        val fromQuery = runCatching {
            val search = window.location.search
            if (search.isNotBlank()) {
                getQueryParam(search, "token")?.takeIf { it.isNotBlank() }
            } else {
                null
            }
        }.getOrNull()
        if (fromQuery != null) return fromQuery

        val fromMeta = runCatching {
            document.querySelector("meta[name='blok-agent-token']")
                ?.getAttribute("content")
                ?.takeIf { it.isNotBlank() }
        }.getOrNull()
        if (fromMeta != null) return fromMeta

        return runCatching {
            (window.localStorage.getItem("blok_agent_token")
                ?: window.localStorage.getItem("blok.agent.token"))
                ?.takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    override fun historyPushState(path: String) {
        window.history.pushState(null, "", path)
    }

    override fun onPopState(callback: (String) -> Unit) {
        window.addEventListener("popstate", {
            callback(window.location.pathname)
        })
    }

    override fun currentPathname(): String = window.location.pathname
}

/**
 * Browser-DOM renderer contract for an open [SemanticIslandNode].
 *
 * @param Props Typed reactive props payload declared by the island node.
 */
fun interface WebIslandRenderer<Props> {
    /**
     * Mounts imperative DOM or third-party widget content into [host] for [node] and returns an
     * [IslandMountHandle] used by [SurgicalDomMount] to apply reactive patches and dispose resources.
     *
     * @param host Target [HTMLElement] (inside an Open Shadow Root or Light DOM depending on island isolation).
     * @param node Semantic island descriptor containing manifest metadata and reactive props.
     * @param chronicle Live MVCC [Chronicle] backing the host session.
     * @param dispatchIntent Callback accepting typed domain intents to dispatch back into the session.
     * @return [IslandMountHandle] controlling reactive patching and teardown.
     */
    fun mount(
        host: HTMLElement,
        node: SemanticIslandNode<Props>,
        chronicle: Chronicle,
        dispatchIntent: (Any) -> Unit,
    ): IslandMountHandle
}

/**
 * Immutable registry mapping `islandType` identifiers to browser [WebIslandRenderer] implementations.
 */
class IslandRegistry private constructor(
    private val renderers: Map<String, WebIslandRenderer<Any?>>,
) {
    /**
     * Creates an empty [IslandRegistry] with no registered island renderers.
     */
    constructor() : this(emptyMap())

    /**
     * Returns a new [IslandRegistry] containing all existing entries plus [renderer] registered
     * under [islandType].
     *
     * @param Props Typed props payload expected by [renderer].
     * @param islandType Unique `SemanticIslandManifest.islandType` string key.
     * @param renderer Browser renderer implementation for islands of type [islandType].
     * @return Updated [IslandRegistry] instance.
     */
    @Suppress("UNCHECKED_CAST")
    fun <Props> withRenderer(
        islandType: String,
        renderer: WebIslandRenderer<Props>,
    ): IslandRegistry = IslandRegistry(
        renderers + (islandType to renderer as WebIslandRenderer<Any?>),
    )

    /**
     * Looks up the registered [WebIslandRenderer] for [islandType], or returns `null` if none is registered.
     *
     * @param Props Expected props payload type for the island.
     * @param islandType Target `SemanticIslandManifest.islandType` identifier.
     * @return Matching [WebIslandRenderer], or `null` when unregistered (triggering fallback summary rendering).
     */
    @BlokInternal
    @Suppress("UNCHECKED_CAST")
    fun <Props> rendererFor(islandType: String): WebIslandRenderer<Props>? =
        renderers[islandType] as? WebIslandRenderer<Props>

    companion object {
        /**
         * Shared empty [IslandRegistry] instance with no registered renderers.
         */
        val Empty: IslandRegistry = IslandRegistry()
    }
}

/**
 * Zero-VDOM surgical browser DOM applier.
 *
 * Creates real semantic HTML elements once and subscribes individual reactive [Chronicle] bindings
 * directly to `textContent`, attributes, CSS custom properties, native `<dialog>`/`[popover]`,
 * SVG namespaces, raw HTML slots, Shadow DOM islands, projection switching, and keyed lists using
 * atomic `Element.moveBefore()`.
 *
 * @param Store Domain store type of the mounted [BlokSession].
 * @param I Typed intent union of the mounted [BlokSession].
 * @param E Typed async effect union of the mounted [BlokSession].
 */
class SurgicalDomMount<Store, I : Any, E : Any> private constructor(
    private val session: BlokSession<Store, I, E>,
    private val hostNode: Node,
    private val dom: BrowserDomAdapter,
    private val islands: IslandRegistry,
    private val manageDocumentGlobals: Boolean,
    private val themeHostElement: Element?,
) {
    /**
     * Constructs a full-document [SurgicalDomMount] rooted at [host], managing document-global
     * `<title>`, `document.documentElement[data-blok-theme]`, `<html lang="en">`, and synthesized
     * `<style id="blok-synthesized-css">` injection.
     *
     * @param session Live [BlokSession] to render or hydrate.
     * @param host Target host [Element] (typically `#blok-app`).
     * @param dom Platform [BrowserDomAdapter] (defaults to [platformDomAdapter]).
     * @param islands Registry of [WebIslandRenderer] implementations for `SemanticIsland` nodes.
     */
    constructor(
        session: BlokSession<Store, I, E>,
        host: Element,
        dom: BrowserDomAdapter = platformDomAdapter(),
        islands: IslandRegistry = IslandRegistry.Empty,
    ) : this(
        session = session,
        hostNode = host,
        dom = dom,
        islands = islands,
        manageDocumentGlobals = true,
        themeHostElement = null,
    )

    /**
     * Constructs a [SurgicalDomMount] targeting an arbitrary [DomElement] (such as an Open
     * Shadow Root or custom element host) with configurable document-global side effects.
     *
     * @param session Live [BlokSession] to render or hydrate.
     * @param host Opaque [DomElement] wrapping the target container node or `ShadowRoot`.
     * @param dom Platform [BrowserDomAdapter] (defaults to [platformDomAdapter]).
     * @param islands Registry of [WebIslandRenderer] implementations for `SemanticIsland` nodes.
     * @param manageDocumentGlobals `true` to synchronize global `document.title`, `<html>` attributes, and `<head>` styles; `false` for embedded or Shadow DOM hosts.
     * @param themeHostElement Optional outer host element whose `data-blok-theme` attribute should stay synchronized when [manageDocumentGlobals] is `false`.
     */
    constructor(
        session: BlokSession<Store, I, E>,
        host: DomElement,
        dom: BrowserDomAdapter = platformDomAdapter(),
        islands: IslandRegistry = IslandRegistry.Empty,
        manageDocumentGlobals: Boolean = false,
        themeHostElement: DomElement? = null,
    ) : this(
        session = session,
        hostNode = host.asNode() ?: error("DomElement is not a browser DOM Node"),
        dom = dom,
        islands = islands,
        manageDocumentGlobals = manageDocumentGlobals,
        themeHostElement = themeHostElement?.asElement(),
    )

    private class HandleScope(
        val handles: MutableList<BindingHandle> = mutableListOf(),
        val cleanups: MutableList<() -> Unit> = mutableListOf(),
    ) {
        operator fun plusAssign(handle: BindingHandle) {
            handles.add(handle)
        }

        fun onDispose(cleanup: () -> Unit) {
            cleanups.add(cleanup)
        }

        fun disposeAll() {
            handles.forEach { it.dispose() }
            handles.clear()
            cleanups.forEach { it() }
            cleanups.clear()
        }
    }

    private val chronicle: Chronicle = session.chronicle
    private var root: DocumentRootNode = session.root
    private val handles = HandleScope()
    private var politeRegion: HTMLElement? = null
    private var assertiveRegion: HTMLElement? = null
    private var cortexToggleCallback: (() -> Unit)? = null
    private var lastRuntimeMode: RuntimeMode = RuntimeMode.Development
    private var projectionUnsub: (() -> Unit)? = null
    private var seq = 0
    private val openAnchoredPopoverStates: MutableSet<String> = mutableSetOf()
    private val pointerDownOpenAnchors: MutableSet<String> = mutableSetOf()
    private val activeWatchedQueries: MutableSet<String> = linkedSetOf()
    private val liveQueryOverrides: MutableMap<String, Boolean> = linkedMapOf()
    private val isShadowHost: Boolean
        get() = hostNode.nodeType.toInt() == 11
    private val scopedStyles = ScopedStyleRegistry()

    private inner class ScopedStyleRegistry {
        private val registeredHashes = linkedSetOf<String>()
        private val cssChunks = linkedMapOf<String, String>()
        private var styleElement: HTMLElement? = null

        fun ensureStyleElement(): HTMLElement? {
            if (isShadowHost) {
                val existing = (hostNode as? ParentNode)
                    ?.querySelector("style[data-blok-scoped=\"true\"]") as? HTMLElement
                if (existing != null && existing.isConnected) {
                    styleElement = existing
                    return existing
                }
                val created = (document.createElement("style") as HTMLElement).apply {
                    setAttribute("data-blok-scoped", "true")
                }
                val adopted = (hostNode as? ParentNode)?.querySelector("style[data-blok-adopted]")
                if (adopted != null && adopted.parentNode === hostNode) {
                    hostNode.insertBefore(created, adopted.nextSibling)
                } else {
                    hostNode.insertBefore(created, hostNode.firstChild)
                }
                styleElement = created
                return created
            }
            val existing = document.getElementById("blok-scoped-css") as? HTMLElement
            if (existing != null) {
                styleElement = existing
                return existing
            }
            val head = document.head ?: return null
            val created = (document.createElement("style") as HTMLElement).apply {
                id = "blok-scoped-css"
            }
            val synth = document.getElementById("blok-synthesized-css")
            if (synth != null && synth.parentNode === head) {
                head.insertBefore(created, synth.nextSibling)
            } else {
                head.appendChild(created)
            }
            styleElement = created
            return created
        }

        fun registerModifier(modifier: StyleModifier) {
            if (!modifier.hasScopedRules) return
            val hash = ScopedStyleCollector.styleScopeHash(modifier)
            if (!registeredHashes.add(hash)) return
            val compiled = ScopedStyleCollector.compileModifier(modifier, session.definition.theme)
            if (compiled.isNotBlank()) {
                cssChunks[hash] = compiled
                flush(newlyAddedHashes = listOf(hash))
            }
        }

        fun syncTree(node: SemanticNode) {
            val newlyAdded = mutableListOf<String>()

            fun record(modifier: StyleModifier) {
                if (!modifier.hasScopedRules) return
                val hash = ScopedStyleCollector.styleScopeHash(modifier)
                if (registeredHashes.add(hash)) {
                    val compiled = ScopedStyleCollector.compileModifier(modifier, session.definition.theme)
                    if (compiled.isNotBlank()) {
                        cssChunks[hash] = compiled
                        newlyAdded.add(hash)
                    }
                }
            }

            fun recordNode(staticMod: StyleModifier, dynamicMod: dev.blok.chronicle.Signal<StyleModifier>?) {
                record(staticMod)
                if (dynamicMod != null) {
                    val dynVal = chronicle.readNow { dynamicMod.value }
                    val effective = if (staticMod.isEmpty) dynVal else staticMod then dynVal
                    record(effective)
                }
            }

            fun visit(n: SemanticNode) {
                when (n) {
                    is DocumentRootNode -> n.children.forEach(::visit)
                    is ConditionalNode -> n.content.forEach(::visit)
                    is KeyedListNode<*> -> {
                        record(n.modifier)
                        @Suppress("UNCHECKED_CAST")
                        val typed = n as KeyedListNode<Any?>
                        val items = chronicle.readNow { typed.items.value }
                        for (item in items) {
                            val key = typed.keyOf(item)
                            val itemNode = typed.renderItem(key, constSignal(item))
                            visit(itemNode)
                        }
                    }
                    is PrimitiveElementNode -> {
                        recordNode(n.modifier, n.dynamicModifier)
                        n.children.forEach(::visit)
                    }
                    is SvgNode -> {
                        recordNode(n.modifier, n.dynamicModifier)
                        n.children.forEach(::visit)
                    }
                    is RawHtmlNode -> {
                        recordNode(n.modifier, n.dynamicModifier)
                        n.children.forEach(::visit)
                    }
                    is SemanticIslandNode<*> -> {
                        recordNode(n.modifier, n.dynamicModifier)
                        n.children.forEach(::visit)
                    }
                }
            }

            visit(node)
            if (newlyAdded.isNotEmpty() || (cssChunks.isNotEmpty() && styleElement?.isConnected != true)) {
                flush(newlyAddedHashes = newlyAdded)
            }
        }

        private fun flush(newlyAddedHashes: List<String>) {
            if (cssChunks.isEmpty()) return
            val previousEl = styleElement
            val el = ensureStyleElement() ?: return
            val existingText = el.textContent ?: ""
            if (existingText.isBlank() || el !== previousEl && isShadowHost) {
                el.textContent = cssChunks.values.joinToString("\n")
                return
            }
            val missing = buildList {
                val candidates = if (newlyAddedHashes.isNotEmpty()) newlyAddedHashes else cssChunks.keys.toList()
                for (hash in candidates) {
                    if (!existingText.contains("b_$hash")) {
                        cssChunks[hash]?.let { add(it) }
                    }
                }
            }
            if (missing.isNotEmpty()) {
                el.textContent = "$existingText\n${missing.joinToString("\n")}"
            }
        }
    }

    private val VOID_HTML_TAGS: Set<String> = setOf(
        "area", "base", "br", "col", "embed", "hr", "img",
        "input", "link", "meta", "param", "source", "track", "wbr",
    )

    private fun nextBindingId(prefix: String): String = "$prefix#${++seq}"

    private fun ensureProjectionListener() {
        if (projectionUnsub == null) {
            projectionUnsub = session.instance.onProjectionChanged { _, newDoc ->
                remountProjection(newDoc)
            }
        }
    }

    /**
     * Disposes all active reactive DOM bindings, event listeners, island mount handles, and
     * projection change subscriptions.
     */
    fun dispose() {
        handles.disposeAll()
        projectionUnsub?.invoke()
        projectionUnsub = null
    }

    /**
     * Disposes existing DOM bindings cleanly, clears the container, and mounts [newDocument]
     * using the exact same live [BlokSession] and [Chronicle] without losing state.
     *
     * @param newDocument Newly built [DocumentRootNode] produced by a projection switch.
     */
    fun remountProjection(newDocument: DocumentRootNode) {
        this.root = newDocument
        mountInternal(
            onToggleCortex = cortexToggleCallback,
            runtimeMode = lastRuntimeMode,
        )
    }

    /**
     * Performs a clean client-side mount of [session]'s active semantic topology into the host
     * container, replacing any existing child markup and subscribing surgical [Chronicle] bindings.
     *
     * @param onToggleCortex Optional callback wired to the "Agent Cortex" toggle button in [RuntimeMode.Development].
     * @param runtimeMode Execution mode controlling whether development inspector chrome is rendered.
     */
    fun mount(
        onToggleCortex: (() -> Unit)? = null,
        runtimeMode: RuntimeMode = RuntimeMode.Development,
    ) {
        root = session.root
        cortexToggleCallback = onToggleCortex
        lastRuntimeMode = runtimeMode
        ensureProjectionListener()
        mountInternal(onToggleCortex = onToggleCortex, runtimeMode = runtimeMode)
    }

    private fun mountInternal(
        onToggleCortex: (() -> Unit)?,
        runtimeMode: RuntimeMode,
    ) {
        handles.disposeAll()
        if (manageDocumentGlobals) {
            injectSynthesizedStyles()
            document.documentElement?.setAttribute("lang", "en")
        }
        if (isShadowHost) {
            var child = hostNode.firstChild
            while (child != null) {
                val next = child.nextSibling
                val keep = (child as? Element)?.let {
                    it.tagName.equals("STYLE", ignoreCase = true) && it.hasAttribute("data-blok-adopted")
                } == true
                if (!keep) {
                    hostNode.removeChild(child)
                }
                child = next
            }
        } else {
            dom.setInnerHtml(hostNode.asDomElement(), "")
        }

        scopedStyles.syncTree(root)

        val shell = document.createElement("div") as HTMLElement
        if (root.fullBleedShell) {
            shell.className = "blok-root"
            shell.setAttribute("data-blok-root", root.id.value)
            shell.setAttribute("data-blok-full-bleed", "true")
            bindDocumentSignals(shell)
            for (child in root.children) {
                shell.appendChild(mountNode(child, handles))
            }
        } else {
            shell.className = "blok-shell"
            shell.setAttribute("data-blok-root", root.id.value)

            // Skip link (WCAG 2.4.1)
            val skipLink = document.createElement("a") as HTMLElement
            skipLink.className = "blok-skip-link visually-hidden"
            skipLink.setAttribute("href", "#blok-main-heading")
            skipLink.textContent = "Skip to main content"
            shell.appendChild(skipLink)

            // Sync document title & theme mode surgically
            bindDocumentSignals(shell)

            // Single mandatory <main> landmark + <h1>
            val mainEl = document.createElement("main") as HTMLElement
            mainEl.className = "blok-main"
            mainEl.setAttribute("data-blok-node", "landmark.main")

            val titleWrap = document.createElement("div") as HTMLElement
            titleWrap.className = "blok-row"
            val h1 = document.createElement("h1") as HTMLElement
            h1.id = "blok-main-heading"
            h1.className = "blok-h1"
            h1.setAttribute("tabindex", "-1")
            handles += chronicle.subscribeBinding(nextBindingId("main.h1")) {
                h1.textContent = root.title.value
            }
            titleWrap.appendChild(h1)
            if (runtimeMode == RuntimeMode.Development && onToggleCortex != null) {
                titleWrap.appendChild(createCortexToggleButton(onToggleCortex))
            }
            mainEl.appendChild(titleWrap)

            for (child in root.children) {
                mainEl.appendChild(mountNode(child, handles))
            }
            shell.appendChild(mainEl)
        }

        hostNode.appendChild(shell)

        // Centralized live announcer regions
        politeRegion = createLiveRegion("blok-live-polite", "polite").also { hostNode.appendChild(it) }
        assertiveRegion = createLiveRegion("blok-live-assertive", "assertive").also { hostNode.appendChild(it) }

        wireLiveMediaSignals(handles)
    }

    /**
     * Zero-VDOM surgical SSR hydration: attaches reactive [Chronicle] bindings and event listeners
     * directly to pre-rendered SSR DOM elements in [hostNode] without clearing `innerHTML`.
     *
     * Falls back seamlessly to [mount] when no SSR DOM (`[data-blok-root]`) is present.
     *
     * @param onToggleCortex Optional callback wired to the "Agent Cortex" toggle button in [RuntimeMode.Development].
     * @param runtimeMode Execution mode controlling whether development inspector chrome is rendered.
     */
    fun hydrate(
        onToggleCortex: (() -> Unit)? = null,
        runtimeMode: RuntimeMode = RuntimeMode.Development,
    ) {
        root = session.root
        cortexToggleCallback = onToggleCortex
        lastRuntimeMode = runtimeMode
        ensureProjectionListener()

        val shellEl = findInHost("[data-blok-root]") as? HTMLElement
        if (shellEl == null) {
            mountInternal(onToggleCortex = onToggleCortex, runtimeMode = runtimeMode)
            return
        }

        handles.disposeAll()
        if (manageDocumentGlobals) {
            ensureSynthesizedStyles()
            document.documentElement?.setAttribute("lang", "en")
        }
        scopedStyles.syncTree(root)

        val nodeIndex = indexExistingNodes(hostNode)

        // Sync document title & theme mode surgically
        bindDocumentSignals(shellEl)

        if (root.fullBleedShell) {
            for (child in root.children) {
                hydrateOrMountInto(child, nodeIndex, shellEl, handles)
            }
        } else {
            // Hydrate single mandatory <main> landmark + <h1>
            val mainEl = nodeIndex["landmark.main"] ?: (findInHost("main.blok-main") as? HTMLElement)
            if (mainEl != null) {
                val h1 = (findInHostById("blok-main-heading") as? HTMLElement)
                    ?: (mainEl.querySelector("h1.blok-h1") as? HTMLElement)
                if (h1 != null) {
                    handles += chronicle.subscribeBinding(nextBindingId("main.h1")) {
                        h1.textContent = root.title.value
                    }
                }
                if (runtimeMode == RuntimeMode.Development && onToggleCortex != null) {
                    if (findInHostById("blok-cortex-toggle") == null) {
                        val headerRow = h1?.parentElement ?: mainEl
                        headerRow.appendChild(createCortexToggleButton(onToggleCortex))
                    }
                }
            }
            for (child in root.children) {
                hydrateOrMountInto(child, nodeIndex, mainEl, handles)
            }
        }

        // Resolve centralized live announcer regions by ID
        politeRegion = (findInHostById("blok-live-polite") as? HTMLElement)
            ?: createLiveRegion("blok-live-polite", "polite").also { hostNode.appendChild(it) }
        assertiveRegion = (findInHostById("blok-live-assertive") as? HTMLElement)
            ?: createLiveRegion("blok-live-assertive", "assertive").also { hostNode.appendChild(it) }

        wireLiveMediaSignals(handles)
    }

    private fun updateMediaEnv(transform: (MediaEnvironment) -> MediaEnvironment) {
        val prev = session.media.environment.currentUntracked()
        val next = transform(prev)
        if (next != prev) {
            session.media.updateEnvironment(next)
            for ((queryCss, matched) in liveQueryOverrides) {
                session.media.setQueryOverride(queryCss, matched)
            }
        }
    }

    private fun syncWatchedMediaQueries(rootScope: HandleScope) {
        for (queryCss in session.media.watchedQueries()) {
            if (!activeWatchedQueries.add(queryCss)) continue
            rootScope.onDispose(
                dom.watchMediaQuery(queryCss) { matched ->
                    liveQueryOverrides[queryCss] = matched
                    session.media.setQueryOverride(queryCss, matched)
                },
            )
        }
    }

    private fun wireLiveMediaSignals(rootScope: HandleScope) {
        rootScope.onDispose {
            activeWatchedQueries.clear()
            liveQueryOverrides.clear()
        }

        val (initWRem, initHRem) = dom.readViewportSizeRem()
        val initRootPx = dom.readRootFontSizePx().takeIf { it.isFinite() && it > 0.0 } ?: 16.0
        val initWidthPx = (initWRem * initRootPx).roundToInt().coerceAtLeast(1)
        val initOrientation = if (initHRem >= initWRem) ViewportOrientation.Portrait else ViewportOrientation.Landscape
        updateMediaEnv { env ->
            env.copy(
                viewportWidthPx = initWidthPx,
                rootFontSizePx = initRootPx,
                orientation = initOrientation,
            )
        }

        rootScope.onDispose(
            dom.watchViewportResize { widthRem, heightRem ->
                val rootPx = dom.readRootFontSizePx().takeIf { it.isFinite() && it > 0.0 } ?: 16.0
                val widthPx = (widthRem * rootPx).roundToInt().coerceAtLeast(1)
                val orientation = if (heightRem >= widthRem) ViewportOrientation.Portrait else ViewportOrientation.Landscape
                updateMediaEnv { env ->
                    env.copy(
                        viewportWidthPx = widthPx,
                        rootFontSizePx = rootPx,
                        orientation = orientation,
                    )
                }
            },
        )

        rootScope.onDispose(
            dom.watchMediaQuery("(prefers-reduced-motion: reduce)") { matched ->
                updateMediaEnv { it.copy(prefersReducedMotion = matched) }
            },
        )
        rootScope.onDispose(
            dom.watchMediaQuery("(prefers-color-scheme: dark)") { matched ->
                updateMediaEnv { it.copy(prefersColorScheme = if (matched) ThemeMode.Dark else ThemeMode.Light) }
            },
        )
        rootScope.onDispose(
            dom.watchMediaQuery("(prefers-contrast: more)") { matched ->
                updateMediaEnv { it.copy(prefersContrastMore = matched) }
            },
        )
        rootScope.onDispose(
            dom.watchMediaQuery("(forced-colors: active)") { matched ->
                updateMediaEnv { it.copy(forcedColors = matched) }
            },
        )
        rootScope.onDispose(
            dom.watchMediaQuery("(pointer: coarse)") { matched ->
                updateMediaEnv { it.copy(pointer = if (matched) PointerKind.Coarse else PointerKind.Fine) }
            },
        )
        rootScope.onDispose(
            dom.watchMediaQuery("(hover: hover)") { matched ->
                updateMediaEnv { it.copy(canHover = matched) }
            },
        )
        rootScope.onDispose(
            dom.watchMediaQuery("(orientation: landscape)") { matched ->
                updateMediaEnv {
                    it.copy(orientation = if (matched) ViewportOrientation.Landscape else ViewportOrientation.Portrait)
                }
            },
        )
        rootScope.onDispose(
            dom.watchMediaQuery("print") { matched ->
                updateMediaEnv { it.copy(isPrint = matched) }
            },
        )

        syncWatchedMediaQueries(rootScope)
    }

    private fun findInHost(selector: String): Element? =
        (hostNode as? ParentNode)?.querySelector(selector)

    private fun findInHostById(id: String): Element? {
        val escaped = id.replace("\\", "\\\\").replace("\"", "\\\"")
        return (hostNode as? ParentNode)?.querySelector("[id=\"$escaped\"]")
            ?: if (manageDocumentGlobals) document.getElementById(id) else null
    }

    private fun bindDocumentSignals(shellEl: Element) {
        if (manageDocumentGlobals) {
            handles += chronicle.subscribeBinding(nextBindingId("doc.title")) {
                document.title = root.title.value
            }
        }
        handles += chronicle.subscribeBinding(nextBindingId("doc.theme")) {
            val mode = root.themeMode.value
            val attrVal = if (mode == ThemeMode.Dark) "dark" else "light"
            if (manageDocumentGlobals) {
                document.documentElement?.setAttribute("data-blok-theme", attrVal)
            } else {
                shellEl.setAttribute("data-blok-theme", attrVal)
                themeHostElement?.setAttribute("data-blok-theme", attrVal)
            }
        }
    }

    private fun createCortexToggleButton(onToggleCortex: () -> Unit): HTMLButtonElement {
        val cortexBtn = document.createElement("button") as HTMLButtonElement
        cortexBtn.type = "button"
        cortexBtn.id = "blok-cortex-toggle"
        cortexBtn.className = "blok-btn"
        cortexBtn.setAttribute("data-tone", "cortex")
        cortexBtn.setAttribute("data-blok-node", "action.toggle-cortex")
        cortexBtn.setAttribute("aria-label", "Toggle Agent Cortex Inspector")
        cortexBtn.textContent = "Agent Cortex"
        cortexBtn.addEventListener("click", { onToggleCortex() })
        return cortexBtn
    }

    private fun createLiveRegion(regionId: String, politeness: String): HTMLElement {
        return (document.createElement("div") as HTMLElement).apply {
            className = "visually-hidden"
            setAttribute("aria-live", politeness)
            setAttribute("aria-atomic", "true")
            id = regionId
        }
    }

    private fun indexExistingNodes(rootNode: Node): Map<String, Element> {
        val map = linkedMapOf<String, Element>()
        if (rootNode is Element) {
            val rootNodeId = rootNode.getAttribute("data-blok-node")?.takeIf { it.isNotBlank() }
            if (rootNodeId != null) {
                map[rootNodeId] = rootNode
            }
        }
        val parentNode = rootNode as? ParentNode ?: return map
        val elements = parentNode.querySelectorAll("[data-blok-node]")
        for (i in 0 until elements.length) {
            val el = elements.item(i) as? Element ?: continue
            val id = el.getAttribute("data-blok-node")?.takeIf { it.isNotBlank() } ?: continue
            map[id] = el
        }
        return map
    }

    private fun findChildByClass(parent: Element, className: String): HTMLElement? {
        val children = parent.children
        for (i in 0 until children.length) {
            val child = children.item(i) as? HTMLElement ?: continue
            if (child.classList.contains(className)) return child
        }
        return null
    }

    private fun ensureSynthesizedStyles() {
        val existing = document.getElementById("blok-synthesized-css")
        if (existing == null) {
            val styleEl = document.createElement("style") as HTMLElement
            styleEl.id = "blok-synthesized-css"
            styleEl.textContent = CssSynthesizer.synthesize(session.definition.theme)
            document.head?.appendChild(styleEl)
        } else if (existing.textContent.isNullOrBlank()) {
            existing.textContent = CssSynthesizer.synthesize(session.definition.theme)
        }
    }

    /**
     * Publishes an accessible screen-reader announcement to the centralized `aria-live` region
     * mounted for this [SurgicalDomMount].
     *
     * @param message Announcement text to speak.
     * @param assertive `true` to use the `aria-live="assertive"` region; `false` for `aria-live="polite"`.
     */
    fun announce(message: String, assertive: Boolean = false) {
        val target = if (assertive) assertiveRegion else politeRegion
        target?.textContent = ""
        target?.textContent = message
    }

    private fun injectSynthesizedStyles() {
        val existing = document.getElementById("blok-synthesized-css")
        val styleEl = existing ?: (document.createElement("style") as HTMLElement).also {
            it.id = "blok-synthesized-css"
            document.head?.appendChild(it)
        }
        styleEl.textContent = CssSynthesizer.synthesize(session.definition.theme)
    }

    private fun hydrateOrMountInto(
        node: SemanticNode,
        nodeIndex: Map<String, Element>,
        parent: Element?,
        scopeHandles: HandleScope,
    ) {
        if (nodeIndex.containsKey(node.id.value)) {
            hydrateNode(node, nodeIndex, scopeHandles)
        } else if (parent != null) {
            parent.appendChild(mountNode(node, scopeHandles))
        }
    }

    private fun hydrateNode(
        node: SemanticNode,
        nodeIndex: Map<String, Element>,
        scopeHandles: HandleScope,
    ) {
        when (node) {
            is DocumentRootNode -> {
                for (child in node.children) hydrateNode(child, nodeIndex, scopeHandles)
            }
            is KeyedListNode<*> -> {
                val container = nodeIndex[node.id.value] as? HTMLElement ?: return
                hydrateKeyedList(node, container, nodeIndex, scopeHandles)
            }
            is ConditionalNode -> {
                val wrap = nodeIndex[node.id.value] as? HTMLElement ?: return
                hydrateConditional(node, wrap, nodeIndex, scopeHandles)
            }
            is SemanticIslandNode<*> -> {
                val hostEl = nodeIndex[node.id.value] as? HTMLElement ?: return
                hydrateSemanticIsland(node, hostEl, nodeIndex, scopeHandles)
            }
            is PrimitiveElementNode -> {
                val el = nodeIndex[node.id.value] ?: return
                hydratePrimitiveElement(node, el, nodeIndex, scopeHandles)
            }
            is SvgNode -> {
                val svgEl = nodeIndex[node.id.value] ?: return
                hydrateSvgNode(node, svgEl, nodeIndex, scopeHandles)
            }
            is RawHtmlNode -> {
                val wrapper = nodeIndex[node.id.value] ?: return
                hydrateRawHtmlNode(node, wrapper, nodeIndex, scopeHandles)
            }
        }
    }

    private fun mountNode(node: SemanticNode, scopeHandles: HandleScope): Element {
        return when (node) {
            is DocumentRootNode -> (document.createElement("div") as HTMLElement).apply {
                setAttribute("data-blok-node", node.id.value)
                for (child in node.children) appendChild(mountNode(child, scopeHandles))
            }
            is KeyedListNode<*> -> mountKeyedList(node, scopeHandles)
            is ConditionalNode -> mountConditional(node, scopeHandles)
            is SemanticIslandNode<*> -> mountSemanticIsland(node, scopeHandles)
            is PrimitiveElementNode -> mountPrimitiveElement(node, scopeHandles)
            is SvgNode -> mountSvgNode(node, scopeHandles)
            is RawHtmlNode -> mountRawHtmlNode(node, scopeHandles)
        }
    }

    private fun applyStyleModifier(el: Element, modifier: StyleModifier) {
        if (modifier.isEmpty) return
        val domEl = el.asDomElement()
        modifier.padding?.let { pad ->
            el.setAttribute("data-blok-pad", pad.name.lowercase())
            dom.setStyleProperty(domEl, "--blok-pad", pad.cssVar)
        }
        modifier.gap?.let { gap ->
            el.setAttribute("data-blok-gap", gap.name.lowercase())
            dom.setStyleProperty(domEl, "--blok-gap", gap.cssVar)
        }
        modifier.elevation?.let { elev ->
            el.setAttribute("data-blok-elev", elev.attrValue)
        }
        modifier.colSpan?.let { span ->
            el.setAttribute("data-blok-col-span", span.toString())
            dom.setStyleProperty(domEl, "--blok-col-span", span.toString())
        }
        modifier.density?.let { density ->
            el.setAttribute("data-blok-density", density.name.lowercase())
        }
        modifier.containerName?.let { name ->
            el.setAttribute("data-blok-container", name)
            dom.setStyleProperty(domEl, "container-name", name)
            dom.setStyleProperty(domEl, "container-type", "inline-size")
        }
        modifier.groupName?.let { name ->
            el.setAttribute("data-blok-group", name)
        }
        modifier.viewTransitionName?.let { name ->
            el.setAttribute("data-blok-vt", name)
            dom.setStyleProperty(domEl, "view-transition-name", name)
        }
        modifier.animation?.let { anim ->
            if (anim is AnimationSpec.Preset && anim.isUncustomizedPreset()) {
                el.setAttribute("data-blok-motion", anim.preset.kebabName)
            }
        }
        modifier.baseOverride.customTone?.let { toneName ->
            el.setAttribute("data-blok-custom-tone", toneName)
        }
        if (modifier.hasScopedRules) {
            el.setAttribute("data-blok-s", "b_${ScopedStyleCollector.styleScopeHash(modifier)}")
            scopedStyles.registerModifier(modifier)
        }
    }

    private fun applyStyleModifierTransition(
        el: Element,
        previous: StyleModifier?,
        next: StyleModifier,
    ) {
        val domEl = el.asDomElement()
        if (previous != null && !previous.isEmpty) {
            if (previous.padding != null && next.padding == null) {
                el.removeAttribute("data-blok-pad")
                dom.removeStyleProperty(domEl, "--blok-pad")
            }
            if (previous.gap != null && next.gap == null) {
                el.removeAttribute("data-blok-gap")
                dom.removeStyleProperty(domEl, "--blok-gap")
            }
            if (previous.elevation != null && next.elevation == null) {
                el.removeAttribute("data-blok-elev")
            }
            if (previous.colSpan != null && next.colSpan == null) {
                el.removeAttribute("data-blok-col-span")
                dom.removeStyleProperty(domEl, "--blok-col-span")
            }
            if (previous.density != null && next.density == null) {
                el.removeAttribute("data-blok-density")
            }
            if (previous.containerName != null && next.containerName == null) {
                el.removeAttribute("data-blok-container")
                dom.removeStyleProperty(domEl, "container-name")
                dom.removeStyleProperty(domEl, "container-type")
            }
            if (previous.groupName != null && next.groupName == null) {
                el.removeAttribute("data-blok-group")
            }
            if (previous.viewTransitionName != null && next.viewTransitionName == null) {
                el.removeAttribute("data-blok-vt")
                dom.removeStyleProperty(domEl, "view-transition-name")
            }
            val prevPreset = (previous.animation as? AnimationSpec.Preset)?.takeIf { it.isUncustomizedPreset() }
            val nextPreset = (next.animation as? AnimationSpec.Preset)?.takeIf { it.isUncustomizedPreset() }
            if (prevPreset != null && nextPreset == null) {
                el.removeAttribute("data-blok-motion")
            }
            if (previous.baseOverride.customTone != null && next.baseOverride.customTone == null) {
                el.removeAttribute("data-blok-custom-tone")
            }
            if (previous.hasScopedRules && !next.hasScopedRules) {
                el.removeAttribute("data-blok-s")
            }
        }
        applyStyleModifier(el, next)
    }

    private fun bindStyleModifier(
        el: Element,
        staticModifier: StyleModifier,
        dynamicModifier: dev.blok.chronicle.Signal<StyleModifier>?,
        nodeId: String,
        scopeHandles: HandleScope,
    ) {
        if (dynamicModifier == null) {
            applyStyleModifier(el, staticModifier)
            return
        }
        if (dynamicModifier.isConstant) {
            val dynVal = dynamicModifier.currentUntracked()
            val effective = if (staticModifier.isEmpty) dynVal else staticModifier then dynVal
            applyStyleModifier(el, effective)
            return
        }
        var prev: StyleModifier? = null
        scopeHandles += chronicle.subscribeBinding(nextBindingId("mod.$nodeId")) {
            val dynVal = dynamicModifier.value
            val next = if (staticModifier.isEmpty) dynVal else staticModifier then dynVal
            if (prev != next) {
                applyStyleModifierTransition(el, prev, next)
                prev = next
            }
        }
    }

    private fun isEventFromNestedInteractive(event: Event, host: Element): Boolean {
        var cur: Node? = event.target as? Node
        while (cur != null && cur !== host) {
            if (cur is Element && cur.matches("button, a, input, select, textarea, label, summary, [role=\"button\"], [role=\"radio\"], [role=\"checkbox\"]")) {
                return true
            }
            cur = cur.parentNode
        }
        return false
    }

    private fun applySurfaceContext(
        el: Element,
        surfaceContext: SurfaceContext?,
        explicitSurface: Boolean,
    ) {
        if (surfaceContext == null || !explicitSurface) return
        val domEl = el.asDomElement()
        val tone = surfaceContext.tone
        val key = tone.name.lowercase()
        val tokens = tone.cssTokens()
        el.setAttribute("data-blok-surface", key)
        dom.setStyleProperty(domEl, "--blok-surface-bg", tokens.bg)
        dom.setStyleProperty(domEl, "--blok-surface-fg", tokens.fg)
        dom.setStyleProperty(domEl, "--blok-surface-fg-secondary", tokens.fgSecondary)
        dom.setStyleProperty(domEl, "--blok-surface-accent", tokens.accent)
    }

    private fun addManagedListener(
        target: Element,
        eventType: String,
        scopeHandles: HandleScope,
        handler: (Event) -> Unit,
    ) {
        var disposed = false
        val wrapped: (Event) -> Unit = { ev ->
            if (!disposed) {
                handler(ev)
            }
        }
        target.addEventListener(eventType, wrapped)
        scopeHandles.onDispose {
            disposed = true
            target.removeEventListener(eventType, wrapped)
        }
    }

    private fun dispatchCallbackResult(result: Any?) {
        @Suppress("UNCHECKED_CAST")
        val intent = result as? I
        if (intent != null) {
            session.dispatchInteractive(intent)
        }
    }

    private fun readElementInputValue(el: Element): String = when (el) {
        is HTMLInputElement -> {
            if (el.type == "checkbox" && !el.hasAttribute("value")) el.checked.toString()
            else el.value
        }
        is HTMLTextAreaElement -> el.value
        is HTMLSelectElement -> el.value
        else -> el.getAttribute("value") ?: ""
    }

    private fun updateElementDisabled(el: Element, isDisabled: Boolean) {
        when (el) {
            is HTMLButtonElement -> el.disabled = isDisabled
            is HTMLInputElement -> el.disabled = isDisabled
            is HTMLSelectElement -> el.disabled = isDisabled
            is HTMLTextAreaElement -> el.disabled = isDisabled
        }
        if (isDisabled) {
            el.setAttribute("disabled", "")
            el.setAttribute("aria-disabled", "true")
        } else {
            el.removeAttribute("disabled")
            el.removeAttribute("aria-disabled")
        }
    }

    /**
     * Updates a button or action trigger's disabled state using accessible `aria-disabled="true"`
     * without setting native `disabled`, keeping the control keyboard-focusable so users can
     * inspect or click to hear the blocked invariant reason via `blok-live-polite`.
     */
    private fun updateButtonAriaDisabled(el: Element, isDisabled: Boolean) {
        if (el is HTMLButtonElement) {
            el.disabled = false
        }
        el.removeAttribute("disabled")
        if (isDisabled) {
            el.setAttribute("aria-disabled", "true")
        } else {
            el.removeAttribute("aria-disabled")
        }
    }

    private fun applyGuardVerdictAttributes(
        el: Element,
        verdict: SimulationVerdict,
        hintEl: HTMLElement?,
    ) {
        el.setAttribute("data-blok-guard-status", if (verdict.isAllowed) "allowed" else "blocked")
        when (verdict) {
            is SimulationVerdict.Blocked -> {
                el.setAttribute("aria-description", verdict.primaryReason)
                el.setAttribute("title", verdict.primaryReason)
                el.removeAttribute("data-blok-impact")
                hintEl?.let {
                    it.setAttribute("data-blocked", "true")
                    it.textContent = verdict.primaryReason
                    it.hidden = false
                }
            }
            is SimulationVerdict.Allowed -> {
                el.removeAttribute("aria-description")
                el.removeAttribute("title")
                el.setAttribute("data-blok-impact", verdict.summary)
                hintEl?.let {
                    it.setAttribute("data-blocked", "false")
                    it.textContent = ""
                    it.hidden = true
                }
            }
        }
    }

    private fun announceBlockedAction(
        el: Element,
        guard: dev.blok.chronicle.Computed<SimulationVerdict>?,
    ) {
        val reason = el.getAttribute("aria-description")?.takeIf { it.isNotBlank() }
            ?: (guard?.let { g -> chronicle.readNow { g.value } } as? SimulationVerdict.Blocked)?.primaryReason
        if (!reason.isNullOrBlank()) {
            announce("Action blocked: $reason", assertive = false)
        }
    }

    private fun mountPrimitiveElement(
        node: PrimitiveElementNode,
        scopeHandles: HandleScope,
    ): Element {
        val tag = node.tag.trim().ifBlank { "div" }
        val lowerTag = tag.lowercase()
        val el = document.createElement(tag)
        el.setAttribute("data-blok-node", node.id.value)
        el.setAttribute("data-blok-id", node.id.value)
        node.boundHandleId?.let { el.setAttribute("data-blok-handle", it.value) }
        node.role?.takeIf { it.isNotBlank() }?.let { el.setAttribute("role", it) }
        node.accessibleLabel?.takeIf { it.isNotBlank() }?.let { el.setAttribute("aria-label", it) }

        if (node.classes.isNotEmpty()) {
            el.setAttribute("class", node.classes.joinToString(" "))
        }
        for ((k, v) in node.staticAttrs) {
            if (k == "class" && node.classes.isNotEmpty()) {
                val merged = (v.split(" ") + node.classes).filter { it.isNotBlank() }.distinct().joinToString(" ")
                el.setAttribute("class", merged)
            } else {
                el.setAttribute(k, v)
            }
        }
        bindStyleModifier(el, node.modifier, node.dynamicModifier, node.id.value, scopeHandles)
        val initialSurface = node.dynamicSurfaceContext?.currentUntracked() ?: node.surfaceContext
        applySurfaceContext(
            el,
            initialSurface,
            explicitSurface = node.staticAttrs.containsKey("data-blok-surface") || node.dynamicAttrs.containsKey("data-blok-surface"),
        )
        val domEl = el.asDomElement()
        for ((k, v) in node.inlineStyles) {
            dom.setStyleProperty(domEl, k, v)
        }

        val isVoid = lowerTag in VOID_HTML_TAGS
        val textTargetNode: Node? = if (!isVoid && node.text != null && node.children.isNotEmpty()) {
            document.createTextNode("").also { el.appendChild(it) }
        } else {
            null
        }
        if (!isVoid) {
            for (child in node.children) {
                el.appendChild(mountNode(child, scopeHandles))
            }
        }
        if (lowerTag == "form" && node.guard != null && node.showGuardHint) {
            val hintEl = (document.createElement("div") as HTMLElement).apply {
                className = "blok-guard-hint"
                setAttribute("data-blok-guard-for", node.id.value)
                hidden = true
            }
            el.appendChild(hintEl)
            bindPrimitiveElement(el, textTargetNode, hintEl, node, scopeHandles)
            return el
        }
        if (lowerTag == "button" && node.guard != null && node.showGuardHint) {
            val wrap = document.createElement("span") as HTMLElement
            wrap.className = "blok-action-wrap"
            wrap.setAttribute("data-blok-guard-wrap", node.id.value)
            val wrapDom = wrap.asDomElement()
            dom.setStyleProperty(wrapDom, "display", "inline-flex")
            dom.setStyleProperty(wrapDom, "flex-direction", "column")
            dom.setStyleProperty(wrapDom, "gap", "var(--blok-space-1, 0.25rem)")
            dom.setStyleProperty(wrapDom, "align-items", "flex-start")
            dom.setStyleProperty(wrapDom, "min-inline-size", "0")
            val hintEl = (document.createElement("span") as HTMLElement).apply {
                className = "blok-guard-hint"
                setAttribute("data-blok-guard-for", node.id.value)
                hidden = true
            }
            wrap.appendChild(el)
            wrap.appendChild(hintEl)
            bindPrimitiveElement(el, textTargetNode, hintEl, node, scopeHandles)
            return wrap
        }
        bindPrimitiveElement(el, textTargetNode, null, node, scopeHandles)
        return el
    }

    private fun hydratePrimitiveElement(
        node: PrimitiveElementNode,
        el: Element,
        nodeIndex: Map<String, Element>,
        scopeHandles: HandleScope,
    ) {
        bindStyleModifier(el, node.modifier, node.dynamicModifier, node.id.value, scopeHandles)
        val lowerTag = node.tag.trim().lowercase()
        val isVoid = lowerTag in VOID_HTML_TAGS
        val textTargetNode: Node? = if (!isVoid && node.text != null && node.children.isNotEmpty()) {
            val first = el.firstChild
            if (first != null && first.nodeType == Node.TEXT_NODE) {
                first
            } else {
                document.createTextNode("").also { el.insertBefore(it, el.firstChild) }
            }
        } else {
            null
        }
        val hintEl: HTMLElement? = when {
            lowerTag == "button" && node.guard != null && node.showGuardHint -> {
                val escapedId = node.id.value.replace("\\", "\\\\").replace("\"", "\\\"")
                (el.parentElement?.querySelector("[data-blok-guard-for=\"$escapedId\"]") as? HTMLElement)
                    ?: (document.createElement("span") as HTMLElement).also { created ->
                        created.className = "blok-guard-hint"
                        created.setAttribute("data-blok-guard-for", node.id.value)
                        created.hidden = true
                        el.parentNode?.insertBefore(created, el.nextSibling)
                    }
            }
            lowerTag == "form" && node.guard != null && node.showGuardHint -> {
                val escapedId = node.id.value.replace("\\", "\\\\").replace("\"", "\\\"")
                (el.querySelector("[data-blok-guard-for=\"$escapedId\"]") as? HTMLElement)
                    ?: (document.createElement("div") as HTMLElement).also { created ->
                        created.className = "blok-guard-hint"
                        created.setAttribute("data-blok-guard-for", node.id.value)
                        created.hidden = true
                        el.appendChild(created)
                    }
            }
            else -> null
        }
        bindPrimitiveElement(el, textTargetNode, hintEl, node, scopeHandles)
        if (!isVoid) {
            for (child in node.children) {
                hydrateOrMountInto(child, nodeIndex, el, scopeHandles)
            }
        }
    }

    private fun bindPrimitiveElement(
        el: Element,
        textTargetNode: Node?,
        hintEl: HTMLElement?,
        node: PrimitiveElementNode,
        scopeHandles: HandleScope,
    ) {
        val domEl = el.asDomElement()
        val lowerTag = node.tag.trim().lowercase()
        val isVoid = lowerTag in VOID_HTML_TAGS
        val isButton = lowerTag == "button"
        val isForm = lowerTag == "form"
        val isDialog = lowerTag == "dialog"
        val isDetails = lowerTag == "details"
        val isPopover = el.hasAttribute("popover") || node.staticAttrs.containsKey("popover")

        for ((attrName, sig) in node.dynamicAttrs) {
            if (sig.isConstant) {
                val v = sig.currentUntracked()
                if (v != null) el.setAttribute(attrName, v) else el.removeAttribute(attrName)
            } else {
                scopeHandles += chronicle.subscribeBinding(nextBindingId("prim.attr.${node.id.value}.$attrName")) {
                    val v = sig.value
                    if (v != null) el.setAttribute(attrName, v) else el.removeAttribute(attrName)
                }
            }
        }

        for ((styleName, sig) in node.dynamicStyles) {
            if (sig.isConstant) {
                val v = sig.currentUntracked()
                if (v != null) dom.setStyleProperty(domEl, styleName, v)
                else dom.removeStyleProperty(domEl, styleName)
            } else {
                scopeHandles += chronicle.subscribeBinding(nextBindingId("prim.style.${node.id.value}.$styleName")) {
                    val v = sig.value
                    if (v != null) dom.setStyleProperty(domEl, styleName, v)
                    else dom.removeStyleProperty(domEl, styleName)
                }
            }
        }

        if (!isVoid) {
            node.text?.let { txtSig ->
                scopeHandles += chronicle.subscribeBinding(nextBindingId("prim.txt.${node.id.value}")) {
                    val value = txtSig.value
                    if (textTargetNode != null) {
                        textTargetNode.textContent = value
                    } else {
                        el.textContent = value
                    }
                }
            }
        }

        node.inputValue?.let { valSig ->
            scopeHandles += chronicle.subscribeBinding(nextBindingId("prim.val.${node.id.value}")) {
                val next = valSig.value
                when (el) {
                    is HTMLInputElement -> if (el.value != next) el.value = next
                    is HTMLTextAreaElement -> if (el.value != next) el.value = next
                    is HTMLSelectElement -> if (el.value != next) el.value = next
                    else -> el.setAttribute("value", next)
                }
            }
        }

        node.checked?.let { chkSig ->
            scopeHandles += chronicle.subscribeBinding(nextBindingId("prim.chk.${node.id.value}")) {
                val isChecked = chkSig.value
                if (el is HTMLInputElement) el.checked = isChecked
                if (isChecked) el.setAttribute("checked", "") else el.removeAttribute("checked")
            }
        }

        node.readOnly?.let { roSig ->
            scopeHandles += chronicle.subscribeBinding(nextBindingId("prim.ro.${node.id.value}")) {
                val isReadOnly = roSig.value
                when (el) {
                    is HTMLInputElement -> el.readOnly = isReadOnly
                    is HTMLTextAreaElement -> el.readOnly = isReadOnly
                }
                if (isReadOnly) el.setAttribute("readonly", "") else el.removeAttribute("readonly")
            }
        }

        node.indeterminate?.let { indSig ->
            scopeHandles += chronicle.subscribeBinding(nextBindingId("prim.ind.${node.id.value}")) {
                val isIndeterminate = indSig.value
                if (el is HTMLInputElement) el.indeterminate = isIndeterminate
            }
        }

        if (node.disabled != null || node.guard != null) {
            scopeHandles += chronicle.subscribeBinding(nextBindingId("prim.dis.${node.id.value}")) {
                val explicitDisabled = node.disabled?.value == true
                val verdict = node.guard?.value
                val guardBlocked = verdict != null && !verdict.isAllowed
                val isDisabled = explicitDisabled || guardBlocked
                if (isButton || isForm) {
                    updateButtonAriaDisabled(el, isDisabled)
                } else {
                    updateElementDisabled(el, isDisabled)
                }
                if (verdict != null) {
                    applyGuardVerdictAttributes(el, verdict, hintEl)
                }
            }
        }

        node.open?.let { openSig ->
            val popoverAnchorAttr = if (isPopover) node.staticAttrs["data-blok-anchor"] else null
            scopeHandles += chronicle.subscribeBinding(nextBindingId("prim.open.${node.id.value}")) {
                val shouldOpen = openSig.value
                if (popoverAnchorAttr != null) {
                    if (shouldOpen) openAnchoredPopoverStates.add(popoverAnchorAttr)
                    else openAnchoredPopoverStates.remove(popoverAnchorAttr)
                }
                if (isDialog) {
                    if (shouldOpen) dom.showModal(domEl) else dom.closeDialog(domEl)
                } else if (isPopover && el is HTMLElement) {
                    if (shouldOpen) {
                        if (el.isConnected) {
                            dom.showPopover(el)
                        } else {
                            dom.scheduleTimeout(0) {
                                if (el.isConnected && chronicle.readNow { openSig.value }) {
                                    dom.showPopover(el)
                                }
                            }
                        }
                    } else {
                        dom.hidePopover(el)
                    }
                } else if (el is HTMLDetailsElement) {
                    el.open = shouldOpen
                } else {
                    if (shouldOpen) el.setAttribute("open", "") else el.removeAttribute("open")
                }
            }
        }

        node.onClick?.let { onClick ->
            val triggerAnchorName = node.staticAttrs["data-blok-anchor-name"]
            if (triggerAnchorName != null) {
                addManagedListener(el, "pointerdown", scopeHandles) {
                    if (triggerAnchorName in openAnchoredPopoverStates) {
                        pointerDownOpenAnchors.add(triggerAnchorName)
                    } else {
                        pointerDownOpenAnchors.remove(triggerAnchorName)
                    }
                }
                addManagedListener(el, "pointercancel", scopeHandles) {
                    pointerDownOpenAnchors.remove(triggerAnchorName)
                }
            }
            addManagedListener(el, "click", scopeHandles) { ev ->
                if (node.ignoreNestedInteractiveClicks && isEventFromNestedInteractive(ev, el)) {
                    return@addManagedListener
                }
                if (triggerAnchorName != null && pointerDownOpenAnchors.remove(triggerAnchorName)) {
                    // On browsers that fire native popover light-dismiss `toggle` before `click`,
                    // `onClose()` already closed this anchored popover during this pointer gesture.
                    if (triggerAnchorName !in openAnchoredPopoverStates) {
                        return@addManagedListener
                    }
                }
                if (node.interceptSpaNavigation) {
                    val mouse = ev as? MouseEvent
                    if (mouse != null && (mouse.metaKey || mouse.ctrlKey || mouse.shiftKey || mouse.altKey || mouse.button.toInt() != 0)) {
                        return@addManagedListener
                    }
                    if (el.getAttribute("target") == "_blank") {
                        return@addManagedListener
                    }
                    ev.preventDefault()
                }
                if (el.hasAttribute("disabled") || el.getAttribute("aria-disabled") == "true") {
                    announceBlockedAction(el, node.guard)
                    return@addManagedListener
                }
                dispatchCallbackResult(onClick())
            }
            if (node.activateOnEnterOrSpace) {
                addManagedListener(el, "keydown", scopeHandles) { ev ->
                    val kb = ev as? KeyboardEvent ?: return@addManagedListener
                    if (kb.key != "Enter" && kb.key != " ") return@addManagedListener
                    if (node.ignoreNestedInteractiveClicks && isEventFromNestedInteractive(ev, el)) {
                        return@addManagedListener
                    }
                    if (el.hasAttribute("disabled") || el.getAttribute("aria-disabled") == "true") {
                        announceBlockedAction(el, node.guard)
                        return@addManagedListener
                    }
                    kb.preventDefault()
                    dispatchCallbackResult(onClick())
                }
            }
        }

        node.onEnter?.let { onEnter ->
            addManagedListener(el, "keydown", scopeHandles) { ev ->
                val kb = ev as? KeyboardEvent ?: return@addManagedListener
                if (kb.key != "Enter") return@addManagedListener
                if (el.hasAttribute("disabled") || el.getAttribute("aria-disabled") == "true" || el.hasAttribute("readonly")) {
                    return@addManagedListener
                }
                kb.preventDefault()
                kb.stopPropagation()
                dispatchCallbackResult(onEnter())
            }
        }

        node.onSubmit?.let { onSubmit ->
            addManagedListener(el, "submit", scopeHandles) { ev ->
                ev.preventDefault()
                val verdict = node.guard?.let { g -> chronicle.readNow { g.value } }
                val guardBlocked = verdict is SimulationVerdict.Blocked
                val isBlocked = el.getAttribute("aria-disabled") == "true" || guardBlocked
                if (isBlocked) {
                    val reason = (verdict as? SimulationVerdict.Blocked)?.primaryReason
                        ?: el.getAttribute("aria-description")?.takeIf { it.isNotBlank() }
                        ?: "Please resolve validation errors before submitting."
                    announce("Form submission blocked: $reason", assertive = false)
                    (el.querySelector("[aria-invalid=\"true\"]") as? HTMLElement)?.focus()
                    return@addManagedListener
                }
                dispatchCallbackResult(onSubmit())
            }
        }

        node.onCheckedChange?.let { onCheckedChange ->
            addManagedListener(el, "change", scopeHandles) {
                if (el.hasAttribute("disabled") || el.getAttribute("aria-disabled") == "true") {
                    return@addManagedListener
                }
                val nextChecked = (el as? HTMLInputElement)?.checked ?: false
                dispatchCallbackResult(onCheckedChange(nextChecked))
            }
        }

        node.onFilesSelected?.let { onFilesSelected ->
            if (el is HTMLInputElement && el.type.equals("file", ignoreCase = true)) {
                addManagedListener(el, "change", scopeHandles) {
                    if (el.disabled || el.getAttribute("aria-disabled") == "true") {
                        return@addManagedListener
                    }
                    val metas = dom.extractFilesFromInput(el)
                    if (metas.isNotEmpty()) {
                        dispatchCallbackResult(onFilesSelected(metas))
                    }
                }
            } else {
                addManagedListener(el, "dragover", scopeHandles) { ev ->
                    if (el.hasAttribute("disabled") || el.getAttribute("aria-disabled") == "true") {
                        return@addManagedListener
                    }
                    ev.preventDefault()
                    el.setAttribute("data-drag-over", "true")
                }
                addManagedListener(el, "dragleave", scopeHandles) {
                    el.removeAttribute("data-drag-over")
                }
                addManagedListener(el, "drop", scopeHandles) { ev ->
                    el.removeAttribute("data-drag-over")
                    if (el.hasAttribute("disabled") || el.getAttribute("aria-disabled") == "true") {
                        return@addManagedListener
                    }
                    ev.preventDefault()
                    val metas = dom.extractFilesFromDropEvent(ev)
                    if (metas.isNotEmpty()) {
                        dispatchCallbackResult(onFilesSelected(metas))
                    }
                }
            }
        }

        node.onInput?.let { onInput ->
            addManagedListener(el, "input", scopeHandles) {
                dispatchCallbackResult(onInput(readElementInputValue(el)))
            }
        }

        node.onChange?.let { onChange ->
            addManagedListener(el, "change", scopeHandles) {
                dispatchCallbackResult(onChange(readElementInputValue(el)))
            }
        }

        node.onClose?.let { onClose ->
            if (isDetails) {
                addManagedListener(el, "toggle", scopeHandles) {
                    val details = el as? HTMLDetailsElement
                    if (details != null && !details.open) {
                        dispatchCallbackResult(onClose())
                    }
                }
            } else if (isPopover && el is HTMLElement) {
                val popoverAnchorAttr = node.staticAttrs["data-blok-anchor"]
                addManagedListener(el, "toggle", scopeHandles) {
                    val expectedOpen = node.open?.let { sig -> chronicle.readNow { sig.value } } ?: true
                    if (!dom.isPopoverOpen(el) && expectedOpen) {
                        if (popoverAnchorAttr != null) {
                            openAnchoredPopoverStates.remove(popoverAnchorAttr)
                        }
                        dispatchCallbackResult(onClose())
                    }
                }
            } else {
                addManagedListener(el, "close", scopeHandles) {
                    dispatchCallbackResult(onClose())
                }
            }
        }
    }

    private fun mountSvgNode(
        node: SvgNode,
        scopeHandles: HandleScope,
    ): Element {
        val svgEl = dom.createSvgElement("svg").asElement()!!
        svgEl.setAttribute("viewBox", node.viewBox)
        svgEl.setAttribute("data-blok-node", node.id.value)
        svgEl.setAttribute("data-blok-id", node.id.value)
        val dynLabel = node.dynamicAccessibleLabel
        if (dynLabel != null) {
            bindSvgAccessibleLabel(svgEl, node.id.value, dynLabel, scopeHandles)
        } else {
            applySvgAccessibleLabel(svgEl, node.accessibleLabel)
        }
        if (node.classes.isNotEmpty()) {
            svgEl.setAttribute("class", node.classes.joinToString(" "))
        }
        bindStyleModifier(svgEl, node.modifier, node.dynamicModifier, node.id.value, scopeHandles)
        applySurfaceContext(svgEl, node.surfaceContext, explicitSurface = false)
        val domEl = svgEl.asDomElement()
        for ((k, v) in node.inlineStyles) {
            dom.setStyleProperty(domEl, k, v)
        }
        node.shapes.forEachIndexed { idx, shape ->
            svgEl.appendChild(mountSvgShape(shape, "${node.id.value}.s$idx", scopeHandles))
        }
        for (child in node.children) {
            svgEl.appendChild(mountNode(child, scopeHandles))
        }
        return svgEl
    }

    private fun hydrateSvgNode(
        node: SvgNode,
        svgEl: Element,
        nodeIndex: Map<String, Element>,
        scopeHandles: HandleScope,
    ) {
        bindStyleModifier(svgEl, node.modifier, node.dynamicModifier, node.id.value, scopeHandles)
        node.dynamicAccessibleLabel?.let { dynLabel ->
            bindSvgAccessibleLabel(svgEl, node.id.value, dynLabel, scopeHandles)
        }
        val existingShapeEls = mutableListOf<Element>()
        for (i in 0 until svgEl.children.length) {
            val childEl = svgEl.children.item(i) ?: continue
            if (!childEl.hasAttribute("data-blok-node")) {
                existingShapeEls.add(childEl)
            }
        }
        node.shapes.forEachIndexed { idx, shape ->
            val pathKey = "${node.id.value}.s$idx"
            val candidate = existingShapeEls.getOrNull(idx)
            if (candidate != null && candidate.tagName.equals(shape.tag, ignoreCase = true)) {
                hydrateSvgShape(shape, candidate, pathKey, scopeHandles)
            } else {
                svgEl.appendChild(mountSvgShape(shape, pathKey, scopeHandles))
            }
        }
        for (child in node.children) {
            hydrateOrMountInto(child, nodeIndex, svgEl, scopeHandles)
        }
    }

    private fun mountSvgShape(
        shape: SvgShapeNode,
        pathKey: String,
        scopeHandles: HandleScope,
    ): Element {
        val shapeEl = dom.createSvgElement(shape.tag).asElement()!!
        for ((k, v) in shape.staticAttrs) {
            shapeEl.setAttribute(k, v)
        }
        bindSvgShape(shape, shapeEl, pathKey, scopeHandles)
        shape.children.forEachIndexed { idx, childShape ->
            shapeEl.appendChild(mountSvgShape(childShape, "$pathKey.$idx", scopeHandles))
        }
        return shapeEl
    }

    private fun hydrateSvgShape(
        shape: SvgShapeNode,
        shapeEl: Element,
        pathKey: String,
        scopeHandles: HandleScope,
    ) {
        bindSvgShape(shape, shapeEl, pathKey, scopeHandles)
        shape.children.forEachIndexed { idx, childShape ->
            val candidate = shapeEl.children.item(idx)
            if (candidate != null && candidate.tagName.equals(childShape.tag, ignoreCase = true)) {
                hydrateSvgShape(childShape, candidate, "$pathKey.$idx", scopeHandles)
            } else {
                shapeEl.appendChild(mountSvgShape(childShape, "$pathKey.$idx", scopeHandles))
            }
        }
    }

    private fun bindSvgShape(
        shape: SvgShapeNode,
        shapeEl: Element,
        pathKey: String,
        scopeHandles: HandleScope,
    ) {
        for ((attrName, sig) in shape.dynamicAttrs) {
            scopeHandles += chronicle.subscribeBinding(nextBindingId("svg.attr.$pathKey.$attrName")) {
                val v = sig.value
                if (v != null) shapeEl.setAttribute(attrName, v) else shapeEl.removeAttribute(attrName)
            }
        }
        shape.text?.let { txtSig ->
            scopeHandles += chronicle.subscribeBinding(nextBindingId("svg.txt.$pathKey")) {
                shapeEl.textContent = txtSig.value
            }
        }
    }

    private fun applySvgAccessibleLabel(svgEl: Element, label: String?) {
        if (label.isNullOrBlank()) {
            svgEl.setAttribute("role", "presentation")
            svgEl.setAttribute("aria-hidden", "true")
            svgEl.removeAttribute("aria-label")
        } else {
            svgEl.setAttribute("role", "img")
            svgEl.setAttribute("aria-label", label)
            svgEl.removeAttribute("aria-hidden")
        }
    }

    private fun bindSvgAccessibleLabel(
        svgEl: Element,
        nodeId: String,
        labelSig: dev.blok.chronicle.Signal<String?>,
        scopeHandles: HandleScope,
    ) {
        if (labelSig.isConstant) {
            applySvgAccessibleLabel(svgEl, labelSig.currentUntracked())
        } else {
            scopeHandles += chronicle.subscribeBinding(nextBindingId("svg.label.$nodeId")) {
                applySvgAccessibleLabel(svgEl, labelSig.value)
            }
        }
    }

    private fun mountRawHtmlNode(
        node: RawHtmlNode,
        scopeHandles: HandleScope,
    ): Element {
        val wrapper = document.createElement("div") as HTMLElement
        wrapper.setAttribute("data-blok-node", node.id.value)
        wrapper.setAttribute("data-blok-id", node.id.value)
        wrapper.setAttribute("data-blok-raw-html", "true")
        if (node.boundHandleIds.isNotEmpty()) {
            wrapper.setAttribute("data-blok-handles", node.boundHandleIds.joinToString(",") { it.value })
        }
        if (node.classes.isNotEmpty()) {
            wrapper.className = node.classes.joinToString(" ")
        }
        bindStyleModifier(wrapper, node.modifier, node.dynamicModifier, node.id.value, scopeHandles)
        applySurfaceContext(wrapper, node.surfaceContext, explicitSurface = false)
        val domEl = wrapper.asDomElement()
        for ((k, v) in node.inlineStyles) {
            dom.setStyleProperty(domEl, k, v)
        }
        dom.setInnerHtml(domEl, node.html)
        bindRawHtmlSlots(domEl, node, scopeHandles)
        for (child in node.children) {
            wrapper.appendChild(mountNode(child, scopeHandles))
        }
        return wrapper
    }

    private fun hydrateRawHtmlNode(
        node: RawHtmlNode,
        wrapper: Element,
        nodeIndex: Map<String, Element>,
        scopeHandles: HandleScope,
    ) {
        bindStyleModifier(wrapper, node.modifier, node.dynamicModifier, node.id.value, scopeHandles)
        val domEl = wrapper.asDomElement()
        if (wrapper.childElementCount == 0 && node.html.isNotBlank()) {
            dom.setInnerHtml(domEl, node.html)
        }
        bindRawHtmlSlots(domEl, node, scopeHandles)
        for (child in node.children) {
            hydrateOrMountInto(child, nodeIndex, wrapper, scopeHandles)
        }
    }

    private fun bindRawHtmlSlots(
        rootDom: DomElement,
        node: RawHtmlNode,
        scopeHandles: HandleScope,
    ) {
        for ((idx, binding) in node.bindings.withIndex()) {
            val escapedKey = binding.slotKey.replace("\\", "\\\\").replace("\"", "\\\"")
            val matches = dom.querySelectorAll(rootDom, "[data-blok-slot=\"$escapedKey\"]")
            for (slotDom in matches) {
                val target = slotDom.asElement() ?: continue
                when (binding) {
                    is RawHtmlBinding.TextBinding -> {
                        scopeHandles += chronicle.subscribeBinding(
                            nextBindingId("raw.txt.${node.id.value}.$idx.${binding.slotKey}"),
                        ) {
                            target.textContent = binding.text.value
                        }
                    }
                    is RawHtmlBinding.AttrBinding -> {
                        scopeHandles += chronicle.subscribeBinding(
                            nextBindingId("raw.attr.${node.id.value}.$idx.${binding.slotKey}.${binding.attrName}"),
                        ) {
                            val v = binding.value.value
                            if (v != null) target.setAttribute(binding.attrName, v)
                            else target.removeAttribute(binding.attrName)
                        }
                    }
                    is RawHtmlBinding.ClassToggleBinding -> {
                        scopeHandles += chronicle.subscribeBinding(
                            nextBindingId("raw.cls.${node.id.value}.$idx.${binding.slotKey}.${binding.className}"),
                        ) {
                            if (binding.active.value) target.classList.add(binding.className)
                            else target.classList.remove(binding.className)
                        }
                    }
                    is RawHtmlBinding.ActionBinding -> {
                        val rawGuardHintEl: HTMLElement? = if (binding.showGuardHint && binding.guard != null) {
                            val hintFor = "${node.id.value}.${binding.slotKey}"
                            val escapedFor = hintFor.replace("\\", "\\\\").replace("\"", "\\\"")
                            val existing = target.parentElement?.querySelector("[data-blok-guard-for=\"$escapedFor\"]") as? HTMLElement
                            existing ?: (document.createElement("span") as HTMLElement).also { created ->
                                created.className = "blok-guard-hint"
                                created.setAttribute("data-blok-guard-for", hintFor)
                                created.hidden = true
                                target.parentNode?.insertBefore(created, target.nextSibling)
                                scopeHandles.onDispose {
                                    created.parentNode?.removeChild(created)
                                }
                            }
                        } else {
                            null
                        }
                        if (binding.guard != null || binding.enabled != null || binding.pending != null) {
                            scopeHandles += chronicle.subscribeBinding(
                                nextBindingId("raw.act.en.${node.id.value}.$idx.${binding.slotKey}"),
                            ) {
                                val verdict = binding.guard?.value
                                val extraDisabled = binding.enabled?.value == false
                                val isPending = binding.pending?.value == true
                                val guardBlocked = verdict != null && !verdict.isAllowed
                                updateButtonAriaDisabled(target, guardBlocked || extraDisabled || isPending)
                                if (binding.pending != null) {
                                    if (isPending) target.setAttribute("aria-busy", "true")
                                    else target.removeAttribute("aria-busy")
                                }
                                if (verdict != null) {
                                    applyGuardVerdictAttributes(target, verdict, rawGuardHintEl)
                                }
                            }
                        }
                        addManagedListener(target, "click", scopeHandles) {
                            if (target.hasAttribute("disabled") || target.getAttribute("aria-disabled") == "true") {
                                announceBlockedAction(target, binding.guard)
                                return@addManagedListener
                            }
                            dispatchCallbackResult(binding.onTrigger())
                        }
                    }
                    is RawHtmlBinding.InputBinding -> {
                        binding.enabled?.let { enSig ->
                            scopeHandles += chronicle.subscribeBinding(
                                nextBindingId("raw.inp.en.${node.id.value}.$idx.${binding.slotKey}"),
                            ) {
                                updateElementDisabled(target, !enSig.value)
                            }
                        }
                        scopeHandles += chronicle.subscribeBinding(
                            nextBindingId("raw.inp.val.${node.id.value}.$idx.${binding.slotKey}"),
                        ) {
                            val next = binding.value.value
                            when (target) {
                                is HTMLInputElement -> if (target.value != next) target.value = next
                                is HTMLTextAreaElement -> if (target.value != next) target.value = next
                                is HTMLSelectElement -> if (target.value != next) target.value = next
                                else -> target.setAttribute("value", next)
                            }
                        }
                        addManagedListener(target, "input", scopeHandles) {
                            dispatchCallbackResult(binding.onInput(readElementInputValue(target)))
                        }
                    }
                    is RawHtmlBinding.ChoiceBinding<*> -> {
                        @Suppress("UNCHECKED_CAST")
                        val typed = binding as RawHtmlBinding.ChoiceBinding<Any?>
                        typed.enabled?.let { enSig ->
                            scopeHandles += chronicle.subscribeBinding(
                                nextBindingId("raw.ch.en.${node.id.value}.$idx.${typed.slotKey}"),
                            ) {
                                updateElementDisabled(target, !enSig.value)
                            }
                        }
                        scopeHandles += chronicle.subscribeBinding(
                            nextBindingId("raw.ch.sel.${node.id.value}.$idx.${typed.slotKey}"),
                        ) {
                            val isSelected = typed.selected.value == typed.value
                            if (target is HTMLInputElement && (target.type == "radio" || target.type == "checkbox")) {
                                target.checked = isSelected
                            } else {
                                val role = target.getAttribute("role")?.lowercase()
                                if (role == "option" || role == "tab") {
                                    target.setAttribute("aria-selected", isSelected.toString())
                                } else if (role == "radio" || role == "menuitemradio") {
                                    target.setAttribute("aria-checked", isSelected.toString())
                                } else {
                                    target.setAttribute("aria-pressed", isSelected.toString())
                                }
                            }
                        }
                        val eventName = if (target is HTMLInputElement || target is HTMLSelectElement) "change" else "click"
                        addManagedListener(target, eventName, scopeHandles) {
                            if (target.hasAttribute("disabled") || target.getAttribute("aria-disabled") == "true") {
                                return@addManagedListener
                            }
                            dispatchCallbackResult(typed.onSelect(typed.value))
                        }
                    }
                }
            }
        }
    }

    private fun buildIslandShadowCss(): String = """
        :host {
          display: flex;
          flex-direction: column;
          gap: var(--blok-gap, var(--blok-space-3, 0.75rem));
          min-inline-size: 0;
        }
        *, *::before, *::after {
          box-sizing: border-box;
        }
        [data-blok-surface] {
          background-color: var(--blok-surface-bg, var(--blok-canvas));
          color: var(--blok-surface-fg, var(--blok-ink-primary));
          accent-color: var(--blok-surface-accent, var(--blok-focus-ring));
        }
        .blok-island-shadow-surface {
          display: flex;
          flex-direction: column;
          gap: var(--blok-gap, var(--blok-space-3, 0.75rem));
          min-inline-size: 0;
        }
        .blok-subtitle {
          color: var(--blok-ink-secondary);
          font-size: 0.92rem;
          margin: 0;
        }
        .blok-stack {
          display: flex;
          flex-direction: column;
          gap: var(--blok-gap, var(--blok-space-4, 1rem));
          min-inline-size: 0;
        }
    """.trimIndent()

    private fun mountSemanticIsland(
        node: SemanticIslandNode<*>,
        scopeHandles: HandleScope,
    ): HTMLElement {
        @Suppress("UNCHECKED_CAST")
        val typedNode = node as SemanticIslandNode<Any?>
        val hostEl = document.createElement("div") as HTMLElement
        hostEl.className = "blok-island"
        hostEl.setAttribute("data-blok-node", typedNode.id.value)
        hostEl.setAttribute("data-blok-island", typedNode.manifest.islandType)
        hostEl.setAttribute("data-blok-isolation", typedNode.isolation.name.lowercase())
        hostEl.setAttribute("data-blok-keyboard-model", typedNode.manifest.keyboardModel.name.lowercase())
        if (typedNode.manifest.role.isNotBlank()) {
            hostEl.setAttribute("role", typedNode.manifest.role)
        }
        bindStyleModifier(hostEl, typedNode.modifier, typedNode.dynamicModifier, typedNode.id.value, scopeHandles)
        bindSemanticIsland(typedNode, hostEl, nodeIndex = emptyMap(), scopeHandles = scopeHandles, isHydrate = false)
        return hostEl
    }

    private fun hydrateSemanticIsland(
        node: SemanticIslandNode<*>,
        hostEl: HTMLElement,
        nodeIndex: Map<String, Element>,
        scopeHandles: HandleScope,
    ) {
        @Suppress("UNCHECKED_CAST")
        val typedNode = node as SemanticIslandNode<Any?>
        hostEl.setAttribute("data-blok-isolation", typedNode.isolation.name.lowercase())
        bindStyleModifier(hostEl, typedNode.modifier, typedNode.dynamicModifier, typedNode.id.value, scopeHandles)
        bindSemanticIsland(typedNode, hostEl, nodeIndex = nodeIndex, scopeHandles = scopeHandles, isHydrate = true)
    }

    private fun bindSemanticIsland(
        typedNode: SemanticIslandNode<Any?>,
        hostEl: HTMLElement,
        nodeIndex: Map<String, Element>,
        scopeHandles: HandleScope,
        isHydrate: Boolean,
    ) {
        scopeHandles += chronicle.subscribeBinding(nextBindingId("island.meta.${typedNode.id.value}")) {
            hostEl.setAttribute("aria-label", typedNode.manifest.accessibleName.value)
            hostEl.setAttribute("data-tone", typedNode.manifest.tone.value.name.lowercase())
        }

        val renderer = islands.rendererFor<Any?>(typedNode.manifest.islandType)
        if (typedNode.isolation == IslandIsolation.Shadow) {
            if (isHydrate) {
                val existingLightFallback = hostEl.querySelector("[data-blok-island-fallback]") as? HTMLElement
                existingLightFallback?.parentNode?.removeChild(existingLightFallback)
            }
            val shadowDom = dom.attachOpenShadowRoot(hostEl.asDomElement(), adoptedCss = buildIslandShadowCss())
            val shadowRootNode = shadowDom.asNode()!!
            val existingSurface = (shadowRootNode as? ParentNode)?.querySelector(".blok-island-shadow-surface") as? HTMLElement
            val surfaceEl = existingSurface ?: (document.createElement("div") as HTMLElement).also {
                it.className = "blok-island-shadow-surface"
                it.setAttribute("data-blok-surface", "island")
                shadowRootNode.appendChild(it)
            }
            surfaceEl.innerHTML = ""

            if (renderer != null) {
                val mountHandle = renderer.mount(surfaceEl, typedNode, chronicle) { rawIntent ->
                    @Suppress("UNCHECKED_CAST")
                    val intent = rawIntent as? I
                    if (intent != null) {
                        session.dispatchInteractive(intent)
                    }
                }
                scopeHandles.onDispose {
                    mountHandle.dispose()
                }
                scopeHandles += chronicle.subscribeBinding(nextBindingId("island.patch.${typedNode.id.value}")) {
                    mountHandle.patch(this)
                }
            } else {
                val fallbackSummary = document.createElement("p") as HTMLElement
                fallbackSummary.className = "blok-subtitle"
                fallbackSummary.setAttribute("data-blok-island-fallback", typedNode.manifest.islandType)
                scopeHandles += chronicle.subscribeBinding(nextBindingId("island.summary.${typedNode.id.value}")) {
                    fallbackSummary.textContent = typedNode.summaryText.value
                }
                surfaceEl.appendChild(fallbackSummary)
            }

            if (typedNode.children.isNotEmpty()) {
                if (isHydrate) {
                    for (child in typedNode.children) {
                        hydrateOrMountInto(child, nodeIndex, hostEl, scopeHandles)
                    }
                    surfaceEl.appendChild(document.createElement("slot"))
                } else {
                    val slotsEl = document.createElement("div") as HTMLElement
                    slotsEl.className = "blok-stack"
                    slotsEl.setAttribute("data-blok-island-slots", typedNode.id.value)
                    for (child in typedNode.children) {
                        slotsEl.appendChild(mountNode(child, scopeHandles))
                    }
                    surfaceEl.appendChild(slotsEl)
                }
            }
            return
        }

        // Light DOM isolation path
        if (renderer != null) {
            val existingFallback = if (isHydrate) {
                hostEl.querySelector("[data-blok-island-fallback]") as? HTMLElement
            } else {
                null
            }
            existingFallback?.parentNode?.removeChild(existingFallback)

            val existingSlotChildren = if (isHydrate && typedNode.children.isNotEmpty()) {
                val collected = mutableListOf<HTMLElement>()
                for (i in 0 until hostEl.children.length) {
                    val el = hostEl.children.item(i) as? HTMLElement ?: continue
                    collected.add(el)
                }
                collected.forEach { it.parentNode?.removeChild(it) }
                collected
            } else {
                emptyList()
            }

            val mountHandle = renderer.mount(hostEl, typedNode, chronicle) { rawIntent ->
                @Suppress("UNCHECKED_CAST")
                val intent = rawIntent as? I
                if (intent != null) {
                    session.dispatchInteractive(intent)
                }
            }
            scopeHandles.onDispose {
                mountHandle.dispose()
            }
            scopeHandles += chronicle.subscribeBinding(nextBindingId("island.patch.${typedNode.id.value}")) {
                mountHandle.patch(this)
            }
            if (typedNode.children.isNotEmpty()) {
                val slotsEl = document.createElement("div") as HTMLElement
                slotsEl.className = "blok-stack"
                slotsEl.setAttribute("data-blok-island-slots", typedNode.id.value)
                if (isHydrate) {
                    existingSlotChildren.forEach { slotsEl.appendChild(it) }
                    for (child in typedNode.children) {
                        hydrateOrMountInto(child, nodeIndex, slotsEl, scopeHandles)
                    }
                } else {
                    for (child in typedNode.children) {
                        slotsEl.appendChild(mountNode(child, scopeHandles))
                    }
                }
                hostEl.appendChild(slotsEl)
            }
        } else if (isHydrate) {
            val fallbackSummary = (hostEl.querySelector("[data-blok-island-fallback]") as? HTMLElement)
                ?: (document.createElement("p") as HTMLElement).apply {
                    className = "blok-subtitle"
                    setAttribute("data-blok-island-fallback", typedNode.manifest.islandType)
                    hostEl.insertBefore(this, hostEl.firstChild)
                }
            scopeHandles += chronicle.subscribeBinding(nextBindingId("island.summary.${typedNode.id.value}")) {
                fallbackSummary.textContent = typedNode.summaryText.value
            }
            for (child in typedNode.children) {
                hydrateOrMountInto(child, nodeIndex, hostEl, scopeHandles)
            }
        } else {
            val fallbackSummary = document.createElement("p") as HTMLElement
            fallbackSummary.className = "blok-subtitle"
            fallbackSummary.setAttribute("data-blok-island-fallback", typedNode.manifest.islandType)
            scopeHandles += chronicle.subscribeBinding(nextBindingId("island.summary.${typedNode.id.value}")) {
                fallbackSummary.textContent = typedNode.summaryText.value
            }
            hostEl.appendChild(fallbackSummary)
            for (child in typedNode.children) {
                hostEl.appendChild(mountNode(child, scopeHandles))
            }
        }
    }

    private fun mountConditional(
        node: ConditionalNode,
        scopeHandles: HandleScope,
    ): HTMLElement {
        val wrap = document.createElement("div") as HTMLElement
        wrap.className = if (node.flat) "blok-contents" else "blok-stack"
        wrap.setAttribute("data-blok-node", node.id.value)
        bindConditional(node, wrap, nodeIndex = emptyMap(), scopeHandles = scopeHandles, isHydrate = false)
        return wrap
    }

    private fun hydrateConditional(
        node: ConditionalNode,
        wrap: HTMLElement,
        nodeIndex: Map<String, Element>,
        scopeHandles: HandleScope,
    ) {
        bindConditional(node, wrap, nodeIndex = nodeIndex, scopeHandles = scopeHandles, isHydrate = true)
    }

    private fun bindConditional(
        node: ConditionalNode,
        wrap: HTMLElement,
        nodeIndex: Map<String, Element>,
        scopeHandles: HandleScope,
        isHydrate: Boolean,
    ) {
        if (node.keepAlive) {
            if (isHydrate) {
                for (child in node.content) {
                    hydrateOrMountInto(child, nodeIndex, wrap, scopeHandles)
                }
            } else {
                for (child in node.content) {
                    wrap.appendChild(mountNode(child, scopeHandles))
                }
            }
            var initialized = false
            var lastVisible: Boolean? = null
            scopeHandles += chronicle.subscribeBinding(nextBindingId("cond.${node.id.value}")) {
                val visible = node.condition.value
                val changed = initialized && lastVisible != visible
                val applyMutation: () -> Unit = {
                    wrap.hidden = !visible
                }
                if (changed && node.viewTransition) {
                    dom.runWithViewTransition(
                        enabled = session.definition.theme.motion.enableViewTransitions,
                        domMutate = applyMutation,
                    )
                } else {
                    applyMutation()
                }
                lastVisible = visible
                initialized = true
            }
            return
        }

        var childScope: HandleScope? = null
        scopeHandles.onDispose {
            childScope?.disposeAll()
            childScope = null
        }
        var initialized = false
        var lastVisible: Boolean? = null

        scopeHandles += chronicle.subscribeBinding(nextBindingId("cond.${node.id.value}")) {
            val visible = node.condition.value
            val changed = initialized && lastVisible != visible
            val applyMutation: () -> Unit = {
                if (visible) {
                    if (childScope == null) {
                        val mountedScope = HandleScope()
                        if (!initialized && isHydrate && wrap.children.length > 0) {
                            for (child in node.content) {
                                hydrateOrMountInto(child, nodeIndex, wrap, mountedScope)
                            }
                        } else {
                            for (child in node.content) {
                                wrap.appendChild(mountNode(child, mountedScope))
                            }
                        }
                        childScope = mountedScope
                        for (child in node.content) {
                            scopedStyles.syncTree(child)
                        }
                        syncWatchedMediaQueries(handles)
                    }
                    wrap.hidden = false
                } else {
                    childScope?.let {
                        it.disposeAll()
                        childScope = null
                        wrap.textContent = ""
                    }
                    if (!initialized && isHydrate && wrap.children.length > 0) {
                        wrap.textContent = ""
                    }
                    wrap.hidden = true
                }
            }
            if (changed && node.viewTransition) {
                dom.runWithViewTransition(
                    enabled = session.definition.theme.motion.enableViewTransitions,
                    domMutate = applyMutation,
                )
            } else {
                applyMutation()
            }
            lastVisible = visible
            initialized = true
        }
    }

    private fun applyKeyedLayout(container: HTMLElement, layout: LayoutKind) {
        val domEl = container.asDomElement()
        when (layout) {
            LayoutKind.AutoCardSubgrid -> {
                container.className = "blok-card-subgrid-host"
                dom.removeStyleProperty(domEl, "grid-template-columns")
                dom.removeStyleProperty(domEl, "--blok-grid-cols")
            }
            LayoutKind.SplitGrid -> {
                container.className = "blok-split-grid"
                dom.removeStyleProperty(domEl, "grid-template-columns")
                dom.removeStyleProperty(domEl, "--blok-grid-cols")
            }
            LayoutKind.Row -> {
                container.className = "blok-row"
                dom.removeStyleProperty(domEl, "grid-template-columns")
                dom.removeStyleProperty(domEl, "--blok-grid-cols")
            }
            is LayoutKind.Columns -> {
                container.className = "blok-cols-grid"
                dom.setStyleProperty(domEl, "grid-template-columns", "repeat(${layout.count}, minmax(0, 1fr))")
                dom.setStyleProperty(domEl, "--blok-grid-cols", layout.count.toString())
            }
            LayoutKind.Stack -> {
                container.className = "blok-stack"
                dom.removeStyleProperty(domEl, "grid-template-columns")
                dom.removeStyleProperty(domEl, "--blok-grid-cols")
            }
        }
    }

    /**
     * Keyed list reconciler using O(1) [KeyedSignal] per item and atomic `Element.moveBefore()`
     * to preserve focus, animations, and internal element state during sort/filter reordering.
     */
    private fun mountKeyedList(
        node: KeyedListNode<*>,
        scopeHandles: HandleScope,
    ): HTMLElement {
        @Suppress("UNCHECKED_CAST")
        val typed = node as KeyedListNode<Any?>
        val tagName = typed.containerTag.trim().lowercase().ifEmpty { "div" }
        val isTableBody = tagName == "tbody"
        val container = document.createElement(tagName) as HTMLElement
        if (!isTableBody) {
            val initialLayout = typed.layoutSignal?.currentUntracked() ?: typed.layout
            applyKeyedLayout(container, initialLayout)
        }
        container.setAttribute("data-blok-node", typed.id.value)
        applyStyleModifier(container, typed.modifier)

        val emptyEl = if (typed.suppressEmptyText) {
            null
        } else {
            createKeyedEmptyElement(typed, isTableBody).also { container.appendChild(it) }
        }

        bindKeyedList(typed, container, emptyEl, isTableBody = isTableBody, ssrItemsByKey = emptyMap(), nodeIndex = emptyMap(), scopeHandles = scopeHandles)
        return container
    }

    private fun hydrateKeyedList(
        node: KeyedListNode<*>,
        container: HTMLElement,
        nodeIndex: Map<String, Element>,
        scopeHandles: HandleScope,
    ) {
        @Suppress("UNCHECKED_CAST")
        val typed = node as KeyedListNode<Any?>
        val isTableBody = typed.containerTag.trim().equals("tbody", ignoreCase = true)
        applyStyleModifier(container, typed.modifier)
        val emptyEl = if (typed.suppressEmptyText) {
            null
        } else {
            val emptyClass = if (isTableBody) "blok-empty-row" else "blok-subtitle"
            findChildByClass(container, emptyClass)
                ?: createKeyedEmptyElement(typed, isTableBody).also {
                    container.insertBefore(it, container.firstChild)
                }
        }

        val ssrItemsByKey = linkedMapOf<String, Element>()
        for (i in 0 until container.children.length) {
            val child = container.children.item(i) ?: continue
            val key = child.getAttribute("data-blok-key")?.takeIf { it.isNotBlank() } ?: continue
            ssrItemsByKey[key] = child
        }

        bindKeyedList(typed, container, emptyEl, isTableBody = isTableBody, ssrItemsByKey = ssrItemsByKey, nodeIndex = nodeIndex, scopeHandles = scopeHandles)
    }

    private fun createKeyedEmptyElement(
        typed: KeyedListNode<Any?>,
        isTableBody: Boolean,
    ): HTMLElement {
        return if (isTableBody) {
            val colSpan = (typed.emptyColSpan ?: 999).coerceAtLeast(1)
            val tr = (document.createElement("tr") as HTMLElement).apply {
                className = "blok-empty-row"
                hidden = true
            }
            val td = (document.createElement("td") as HTMLElement).apply {
                className = "blok-subtitle"
                setAttribute("colspan", colSpan.toString())
                textContent = typed.emptyMessage
            }
            tr.appendChild(td)
            tr
        } else {
            (document.createElement("p") as HTMLElement).apply {
                className = "blok-subtitle"
                textContent = typed.emptyMessage
                hidden = true
            }
        }
    }

    private fun bindKeyedList(
        typed: KeyedListNode<Any?>,
        container: HTMLElement,
        emptyEl: HTMLElement?,
        isTableBody: Boolean,
        ssrItemsByKey: Map<String, Element>,
        nodeIndex: Map<String, Element>,
        scopeHandles: HandleScope,
    ) {
        val layoutSig = if (!isTableBody) typed.layoutSignal else null
        if (layoutSig != null) {
            if (layoutSig.isConstant) {
                applyKeyedLayout(container, layoutSig.currentUntracked())
            } else {
                scopeHandles += chronicle.subscribeBinding(nextBindingId("keyed.layout.${typed.id.value}")) {
                    applyKeyedLayout(container, layoutSig.value)
                }
            }
        }
        class MountedKeyedItem(
            val signal: KeyedSignal<Any?>,
            val element: Element,
            val itemScope: HandleScope,
        )

        val mounted = linkedMapOf<String, MountedKeyedItem>()
        val remainingSsr = ssrItemsByKey.toMutableMap()

        scopeHandles.onDispose {
            mounted.values.forEach { entry ->
                entry.signal.dispose()
                entry.itemScope.disposeAll()
            }
            mounted.clear()
            remainingSsr.clear()
        }

        var initialized = false
        var previousKeys: List<String> = emptyList()

        scopeHandles += chronicle.subscribeBinding(nextBindingId("keyed.${typed.id.value}")) {
            val currentItems = typed.items.value
            val desiredKeys = currentItems.map { typed.keyOf(it) }
            val keysChanged = initialized && desiredKeys != previousKeys

            val applyMutation: () -> Unit = {
                val desiredSet = desiredKeys.toSet()

                // Remove vanished keys & dispose their KeyedSignal + surgical bindings
                val removedKeys = mounted.keys.filter { it !in desiredSet }
                for (rk in removedKeys) {
                    val entry = mounted.remove(rk) ?: continue
                    entry.signal.dispose()
                    entry.itemScope.disposeAll()
                    entry.element.parentNode?.removeChild(entry.element)
                }

                emptyEl?.hidden = currentItems.isNotEmpty()

                // Create, hydrate, or update items in O(1), then atomically position in exact order with moveBefore()
                var anchor: Node? = null
                for (idx in currentItems.indices.reversed()) {
                    val item = currentItems[idx]
                    val key = desiredKeys[idx]
                    val existing = mounted[key]
                    val el = if (existing != null) {
                        existing.signal.updateValue(item)
                        existing.element
                    } else {
                        val ssrEl = remainingSsr.remove(key)
                        val itemSignal = chronicle.keyedSignal(
                            id = "${typed.id.value}.item.$key",
                            initial = item,
                            label = "KeyedItem($key)",
                        )
                        val itemScope = HandleScope()
                        val semNode = typed.renderItem(key, itemSignal)
                        val resolvedEl = if (ssrEl != null && nodeIndex.containsKey(semNode.id.value)) {
                            hydrateNode(semNode, nodeIndex, itemScope)
                            ssrEl
                        } else {
                            ssrEl?.parentNode?.removeChild(ssrEl)
                            mountNode(semNode, itemScope).also {
                                it.setAttribute("data-blok-key", key)
                            }
                        }
                        scopedStyles.syncTree(semNode)
                        syncWatchedMediaQueries(handles)
                        mounted[key] = MountedKeyedItem(itemSignal, resolvedEl, itemScope)
                        resolvedEl
                    }
                    if (el.parentNode !== container || el.nextSibling !== anchor) {
                        dom.atomicMoveOrInsert(container, el, anchor)
                    }
                    anchor = el
                }

                if (remainingSsr.isNotEmpty()) {
                    for ((_, staleEl) in remainingSsr) {
                        staleEl.parentNode?.removeChild(staleEl)
                    }
                    remainingSsr.clear()
                }
            }

            if (keysChanged && typed.viewTransition) {
                dom.runWithViewTransition(
                    enabled = session.definition.theme.motion.enableViewTransitions,
                    domMutate = applyMutation,
                )
            } else {
                applyMutation()
            }
            previousKeys = desiredKeys
            initialized = true
        }
    }
}
