package dev.blok.runtime.browser

import dev.blok.chronicle.BindingHandle
import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.KeyedSignal
import dev.blok.chronicle.SimulationVerdict
import dev.blok.runtime.BlokSession
import dev.blok.runtime.dom.DomAdapter
import dev.blok.runtime.flight.RuntimeMode
import dev.blok.style.CssSynthesizer
import dev.blok.style.StyleModifier
import dev.blok.style.ThemeMode
import dev.blok.topology.ActionTriggerNode
import dev.blok.topology.BadgeNode
import dev.blok.topology.CodeSnippetNode
import dev.blok.topology.ConditionalNode
import dev.blok.topology.DialogInvokerNode
import dev.blok.topology.DocumentRootNode
import dev.blok.topology.IslandMountHandle
import dev.blok.topology.KeyedListNode
import dev.blok.topology.LayoutContainerNode
import dev.blok.topology.LayoutKind
import dev.blok.topology.MetricCardNode
import dev.blok.topology.ModalDialogNode
import dev.blok.topology.PopoverInvokerNode
import dev.blok.topology.PopoverNode
import dev.blok.topology.ProgressMeterNode
import dev.blok.topology.RangeFieldNode
import dev.blok.topology.SectionNode
import dev.blok.topology.SegmentedChoiceNode
import dev.blok.topology.SemanticIslandNode
import dev.blok.topology.SemanticNode
import dev.blok.topology.SubgridCardNode
import dev.blok.topology.TextFieldNode
import dev.blok.topology.TextNode
import kotlinx.browser.document
import kotlinx.browser.window
import org.w3c.dom.Element
import org.w3c.dom.HTMLButtonElement
import org.w3c.dom.HTMLDialogElement
import org.w3c.dom.HTMLElement
import org.w3c.dom.HTMLInputElement
import org.w3c.dom.HTMLProgressElement
import org.w3c.dom.MessageEvent
import org.w3c.dom.Node
import org.w3c.dom.events.MouseEvent

/**
 * Browser-DOM extension of [DomAdapter] adding W3C DOM node operations shared across `jsMain` and `wasmJsMain`.
 */
interface BrowserDomAdapter : DomAdapter {
    fun atomicMoveOrInsert(parent: Element, child: Node, reference: Node?)
    fun wireDialogLightDismissFallback(dialog: HTMLDialogElement)
    fun wireInvokerCommandFallback(button: HTMLButtonElement, targetId: String, command: String)
    fun extractMessageText(event: MessageEvent): String?
}

expect fun platformDomAdapter(): BrowserDomAdapter

/**
 * Shared `webMain` DOM/Browser logic factored out from `JsDomAdapter` and `WasmDomAdapter` so only
 * platform-specific JS interop hooks live in `jsMain` / `wasmJsMain`.
 */
abstract class AbstractWebDomAdapter : BrowserDomAdapter {
    protected abstract fun hasNativeClosedBy(): Boolean
    protected abstract fun hasNativeInvokers(): Boolean
    protected abstract fun hasNativePopover(): Boolean
    protected abstract fun nativeTogglePopover(target: HTMLElement)
    protected abstract fun nativeShowPopover(target: HTMLElement)
    protected abstract fun nativeHidePopover(target: HTMLElement)
    protected abstract fun generateSessionId(): String
    protected abstract fun getQueryParam(search: String, name: String): String?
    protected abstract fun encodeUriComponent(value: String): String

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
                val target = document.getElementById(targetId) as? HTMLElement ?: return@addEventListener
                when (command) {
                    "show-modal" -> {
                        val dlg = target as? HTMLDialogElement
                        if (dlg != null && !dlg.open) dlg.showModal()
                    }
                    "close" -> {
                        val dlg = target as? HTMLDialogElement
                        if (dlg != null && dlg.open) dlg.close()
                    }
                    "toggle-popover" -> togglePopoverFallback(target, button)
                    "show-popover" -> showPopoverFallback(target, button)
                    "hide-popover" -> hidePopoverFallback(target, button)
                }
            })
        }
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

    private fun showPopoverFallback(target: HTMLElement, invoker: HTMLButtonElement) {
        if (hasNativePopover()) {
            nativeShowPopover(target)
        } else {
            target.classList.add(":popover-open")
        }
        invoker.setAttribute("aria-expanded", "true")
    }

    private fun hidePopoverFallback(target: HTMLElement, invoker: HTMLButtonElement) {
        if (hasNativePopover()) {
            nativeHidePopover(target)
        } else {
            target.classList.remove(":popover-open")
        }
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
        val cleanPath = if (baseWsPath.startsWith("/")) baseWsPath else "/$baseWsPath"
        val wsUrl = buildString {
            append("$protocol//$host$cleanPath?sessionId=${encodeUriComponent(sessionId)}")
            if (token != null) {
                append("&token=${encodeUriComponent(token)}")
            }
        }
        return sessionId to wsUrl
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
 */
fun interface WebIslandRenderer<Props> {
    fun mount(
        host: HTMLElement,
        node: SemanticIslandNode<Props>,
        chronicle: Chronicle,
        dispatchIntent: (Any) -> Unit,
    ): IslandMountHandle
}

/**
 * Registry mapping `islandType` identifiers to browser [WebIslandRenderer] implementations.
 */
class IslandRegistry private constructor(
    private val renderers: Map<String, WebIslandRenderer<Any?>>,
) {
    constructor() : this(emptyMap())

    @Suppress("UNCHECKED_CAST")
    fun <Props> withRenderer(
        islandType: String,
        renderer: WebIslandRenderer<Props>,
    ): IslandRegistry = IslandRegistry(
        renderers + (islandType to renderer as WebIslandRenderer<Any?>),
    )

    @Suppress("UNCHECKED_CAST")
    fun <Props> rendererFor(islandType: String): WebIslandRenderer<Props>? =
        renderers[islandType] as? WebIslandRenderer<Props>

    companion object {
        val Empty: IslandRegistry = IslandRegistry()
    }
}

/**
 * Zero-VDOM surgical browser DOM applier.
 * Creates real semantic HTML elements ONCE and subscribes individual reactive
 * [Chronicle] bindings directly to textContent, attributes, CSS custom properties,
 * native `<dialog>`/`[popover]`, and keyed lists using atomic `Element.moveBefore()`.
 */
class SurgicalDomMount<Store, I : Any, E : Any>(
    private val session: BlokSession<Store, I, E>,
    private val host: Element,
    private val dom: BrowserDomAdapter = platformDomAdapter(),
    private val islands: IslandRegistry = IslandRegistry.Empty,
) {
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
    private val root: DocumentRootNode = session.root
    private val handles = HandleScope()
    private var politeRegion: HTMLElement? = null
    private var assertiveRegion: HTMLElement? = null
    private var cortexToggleCallback: (() -> Unit)? = null
    private var seq = 0

    private fun nextBindingId(prefix: String): String = "$prefix#${++seq}"

    fun mount(
        onToggleCortex: (() -> Unit)? = null,
        runtimeMode: RuntimeMode = RuntimeMode.Development,
    ) {
        handles.disposeAll()
        cortexToggleCallback = onToggleCortex
        injectSynthesizedStyles()
        document.documentElement?.setAttribute("lang", "en")
        host.innerHTML = ""

        val shell = document.createElement("div") as HTMLElement
        shell.className = "blok-shell"
        shell.setAttribute("data-blok-root", root.id.value)

        // Skip link (WCAG 2.4.1)
        val skipLink = document.createElement("a") as HTMLElement
        skipLink.className = "blok-skip-link visually-hidden"
        skipLink.setAttribute("href", "#${root.main.headingId}")
        skipLink.textContent = "Skip to main content"
        shell.appendChild(skipLink)

        // Sync document title & theme mode surgically
        bindDocumentSignals()

        // Header landmark
        root.header?.let { h ->
            val headerEl = document.createElement("header") as HTMLElement
            headerEl.className = "blok-header"
            headerEl.setAttribute("data-blok-node", h.id.value)
            val row = document.createElement("div") as HTMLElement
            row.className = "blok-row"
            for (child in h.children) {
                row.appendChild(mountNode(child, handles))
            }
            if (runtimeMode == RuntimeMode.Development && onToggleCortex != null) {
                row.appendChild(createCortexToggleButton(onToggleCortex))
            }
            headerEl.appendChild(row)
            shell.appendChild(headerEl)
        }

        // Single mandatory <main> landmark + <h1>
        val mainEl = document.createElement("main") as HTMLElement
        mainEl.className = "blok-main"
        mainEl.setAttribute("data-blok-node", root.main.id.value)

        val titleWrap = document.createElement("div") as HTMLElement
        titleWrap.className = "blok-stack"
        val h1 = document.createElement("h1") as HTMLElement
        h1.id = root.main.headingId
        h1.className = "blok-h1"
        h1.setAttribute("tabindex", "-1")
        handles += chronicle.subscribeBinding(nextBindingId("main.h1")) {
            h1.textContent = root.main.title.value
        }
        titleWrap.appendChild(h1)

        root.main.subtitle?.let { sub ->
            val p = document.createElement("p") as HTMLElement
            p.className = "blok-subtitle"
            handles += chronicle.subscribeBinding(nextBindingId("main.sub")) {
                p.textContent = sub.value
            }
            titleWrap.appendChild(p)
        }
        mainEl.appendChild(titleWrap)

        for (child in root.main.children) {
            mainEl.appendChild(mountNode(child, handles))
        }
        shell.appendChild(mainEl)

        // Footer landmark
        root.footer?.let { f ->
            val footerEl = document.createElement("footer") as HTMLElement
            footerEl.className = "blok-footer"
            footerEl.setAttribute("data-blok-node", f.id.value)
            for (child in f.children) {
                footerEl.appendChild(mountNode(child, handles))
            }
            shell.appendChild(footerEl)
        }

        host.appendChild(shell)

        // Mount native <dialog closedby="any"> modals outside <main>
        for (dlg in root.dialogs) {
            host.appendChild(mountDialog(dlg, handles))
        }

        // Mount native [popover="auto"] surfaces
        for (pop in root.popovers) {
            host.appendChild(mountPopover(pop, handles))
        }

        // Centralized live announcer regions (Modern Web Guidance Accessibility §8)
        politeRegion = createLiveRegion("blok-live-polite", "polite").also { host.appendChild(it) }
        assertiveRegion = createLiveRegion("blok-live-assertive", "assertive").also { host.appendChild(it) }
    }

    /**
     * Zero-VDOM surgical SSR hydration: attaches reactive [Chronicle] bindings and event listeners
     * directly to pre-rendered SSR DOM elements in [host] without clearing `host.innerHTML`.
     * Falls back seamlessly to [mount] when no SSR DOM (`[data-blok-root]`) is present.
     */
    fun hydrate(
        onToggleCortex: (() -> Unit)? = null,
        runtimeMode: RuntimeMode = RuntimeMode.Development,
    ) {
        if (host.querySelector("[data-blok-root]") == null) {
            mount(onToggleCortex = onToggleCortex, runtimeMode = runtimeMode)
            return
        }

        handles.disposeAll()
        cortexToggleCallback = onToggleCortex
        ensureSynthesizedStyles()
        document.documentElement?.setAttribute("lang", "en")

        val nodeIndex = indexExistingNodes(host)

        // Sync document title & theme mode surgically
        bindDocumentSignals()

        // Hydrate Header landmark
        root.header?.let { h ->
            val headerEl = nodeIndex[h.id.value]
            val row = headerEl?.let { findChildByClass(it, "blok-row") }
            for (child in h.children) {
                hydrateOrMountInto(child, nodeIndex, row, handles)
            }
            if (runtimeMode == RuntimeMode.Development && onToggleCortex != null && row != null) {
                if (document.getElementById("blok-cortex-toggle") == null) {
                    row.appendChild(createCortexToggleButton(onToggleCortex))
                }
            }
        }

        // Hydrate single mandatory <main> landmark + <h1> + subtitle
        val mainEl = nodeIndex[root.main.id.value]
        if (mainEl != null) {
            val h1 = (document.getElementById(root.main.headingId) as? HTMLElement)
                ?: (mainEl.querySelector("h1.blok-h1") as? HTMLElement)
            if (h1 != null) {
                handles += chronicle.subscribeBinding(nextBindingId("main.h1")) {
                    h1.textContent = root.main.title.value
                }
            }
            root.main.subtitle?.let { sub ->
                val titleWrap = findChildByClass(mainEl, "blok-stack")
                val p = titleWrap?.let { findChildByClass(it, "blok-subtitle") }
                    ?: (mainEl.querySelector("p.blok-subtitle") as? HTMLElement)
                if (p != null) {
                    handles += chronicle.subscribeBinding(nextBindingId("main.sub")) {
                        p.textContent = sub.value
                    }
                }
            }
        }
        for (child in root.main.children) {
            hydrateOrMountInto(child, nodeIndex, mainEl, handles)
        }

        // Hydrate Footer landmark
        root.footer?.let { f ->
            val footerEl = nodeIndex[f.id.value]
            for (child in f.children) {
                hydrateOrMountInto(child, nodeIndex, footerEl, handles)
            }
        }

        // Hydrate native <dialog closedby="any"> modals
        for (dlg in root.dialogs) {
            val existingDlg = (nodeIndex[dlg.id.value] as? HTMLDialogElement)
                ?: (document.getElementById(dlg.id.value) as? HTMLDialogElement)
            if (existingDlg != null) {
                hydrateDialog(dlg, existingDlg, nodeIndex, handles)
            } else {
                host.appendChild(mountDialog(dlg, handles))
            }
        }

        // Hydrate native [popover="auto"] surfaces
        for (pop in root.popovers) {
            val existingPop = nodeIndex[pop.id.value]
                ?: (document.getElementById(pop.id.value) as? HTMLElement)
            if (existingPop != null) {
                hydratePopover(pop, existingPop, nodeIndex, handles)
            } else {
                host.appendChild(mountPopover(pop, handles))
            }
        }

        // Resolve centralized live announcer regions by ID
        politeRegion = (document.getElementById("blok-live-polite") as? HTMLElement)
            ?: createLiveRegion("blok-live-polite", "polite").also { host.appendChild(it) }
        assertiveRegion = (document.getElementById("blok-live-assertive") as? HTMLElement)
            ?: createLiveRegion("blok-live-assertive", "assertive").also { host.appendChild(it) }
    }

    private fun bindDocumentSignals() {
        handles += chronicle.subscribeBinding(nextBindingId("doc.title")) {
            document.title = root.title.value
        }
        handles += chronicle.subscribeBinding(nextBindingId("doc.theme")) {
            val mode = root.themeMode.value
            val attrVal = if (mode == ThemeMode.Dark) "dark" else "light"
            document.documentElement?.setAttribute("data-blok-theme", attrVal)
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

    private fun indexExistingNodes(rootEl: Element): Map<String, HTMLElement> {
        val map = linkedMapOf<String, HTMLElement>()
        val rootNodeId = rootEl.getAttribute("data-blok-node")?.takeIf { it.isNotBlank() }
        if (rootNodeId != null && rootEl is HTMLElement) {
            map[rootNodeId] = rootEl
        }
        val elements = rootEl.querySelectorAll("[data-blok-node]")
        for (i in 0 until elements.length) {
            val el = elements.item(i) as? HTMLElement ?: continue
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

    private fun bindDialog(
        el: HTMLDialogElement,
        heading: HTMLElement?,
        closeBtn: HTMLButtonElement?,
        dlg: ModalDialogNode,
        scopeHandles: HandleScope,
    ) {
        dom.wireDialogLightDismissFallback(el)
        if (heading != null) {
            scopeHandles += chronicle.subscribeBinding(nextBindingId("dlg.title.${dlg.id.value}")) {
                heading.textContent = dlg.title.value
            }
        }
        if (closeBtn != null) {
            dom.wireInvokerCommandFallback(closeBtn, dlg.id.value, "close")
        }
        el.addEventListener("close", {
            @Suppress("UNCHECKED_CAST")
            val dismissIntent = dlg.onDismissIntent?.invoke() as? I
            if (dismissIntent != null) {
                session.dispatch(dismissIntent)
            }
        })
        dlg.openWhen?.let { openSig ->
            scopeHandles += chronicle.subscribeBinding(nextBindingId("dlg.open.${dlg.id.value}")) {
                val shouldOpen = openSig.value
                if (shouldOpen && !el.open) {
                    el.showModal()
                } else if (!shouldOpen && el.open) {
                    el.close()
                }
            }
        }
    }

    private fun mountDialog(dlg: ModalDialogNode, scopeHandles: HandleScope): HTMLElement {
        val el = document.createElement("dialog") as HTMLDialogElement
        el.id = dlg.id.value
        el.className = "blok-dialog"
        el.setAttribute("data-blok-node", dlg.id.value)
        val titleId = "${dlg.id.value}-title"
        el.setAttribute("aria-labelledby", titleId)

        val inner = document.createElement("div") as HTMLElement
        inner.className = "blok-stack"

        val headRow = document.createElement("div") as HTMLElement
        headRow.className = "blok-row"

        val heading = document.createElement("h2") as HTMLElement
        heading.id = titleId
        heading.className = "blok-h2"
        headRow.appendChild(heading)

        val closeBtn = document.createElement("button") as HTMLButtonElement
        closeBtn.type = "button"
        closeBtn.className = "blok-btn blok-row-end"
        closeBtn.setAttribute("data-tone", "neutral")
        closeBtn.setAttribute("aria-label", "Close dialog")
        closeBtn.textContent = "Close"
        headRow.appendChild(closeBtn)

        inner.appendChild(headRow)
        for (child in dlg.children) {
            inner.appendChild(mountNode(child, scopeHandles))
        }
        el.appendChild(inner)

        bindDialog(el, heading, closeBtn, dlg, scopeHandles)
        return el
    }

    private fun hydrateDialog(
        dlg: ModalDialogNode,
        el: HTMLDialogElement,
        nodeIndex: Map<String, HTMLElement>,
        scopeHandles: HandleScope,
    ) {
        val inner = findChildByClass(el, "blok-stack") ?: el
        val headRow = findChildByClass(inner, "blok-row")
        val heading = (document.getElementById("${dlg.id.value}-title") as? HTMLElement)
            ?: (headRow?.querySelector("h2.blok-h2") as? HTMLElement)
            ?: (el.querySelector("h2.blok-h2") as? HTMLElement)
        val closeBtn = (headRow?.querySelector("button[command='close']") as? HTMLButtonElement)
            ?: (el.querySelector("button[command='close']") as? HTMLButtonElement)
        bindDialog(el, heading, closeBtn, dlg, scopeHandles)
        for (child in dlg.children) {
            hydrateOrMountInto(child, nodeIndex, inner, scopeHandles)
        }
    }

    private fun mountPopover(pop: PopoverNode, scopeHandles: HandleScope): HTMLElement {
        val el = document.createElement("div") as HTMLElement
        el.id = pop.id.value
        el.className = "blok-popover"
        el.setAttribute("popover", "auto")
        el.setAttribute("aria-label", pop.accessibleLabel)
        el.setAttribute("data-blok-node", pop.id.value)
        for (child in pop.children) {
            el.appendChild(mountNode(child, scopeHandles))
        }
        return el
    }

    private fun hydratePopover(
        pop: PopoverNode,
        el: HTMLElement,
        nodeIndex: Map<String, HTMLElement>,
        scopeHandles: HandleScope,
    ) {
        for (child in pop.children) {
            hydrateOrMountInto(child, nodeIndex, el, scopeHandles)
        }
    }

    private fun hydrateOrMountInto(
        node: SemanticNode,
        nodeIndex: Map<String, HTMLElement>,
        parent: HTMLElement?,
        scopeHandles: HandleScope,
    ) {
        if (nodeIndex.containsKey(node.id.value)) {
            hydrateNode(node, nodeIndex, scopeHandles)
        } else if (parent != null) {
            parent.appendChild(mountNode(node, scopeHandles))
        }
    }

    private fun bindSection(
        hEl: HTMLElement?,
        subEl: HTMLElement?,
        node: SectionNode,
        scopeHandles: HandleScope,
    ) {
        if (hEl != null) {
            scopeHandles += chronicle.subscribeBinding(nextBindingId("sec.h.${node.id.value}")) {
                hEl.textContent = node.heading.value
            }
        }
        node.subtitle?.let { sub ->
            if (subEl != null) {
                scopeHandles += chronicle.subscribeBinding(nextBindingId("sec.sub.${node.id.value}")) {
                    subEl.textContent = sub.value
                }
            }
        }
    }

    private fun bindSubgridCard(
        article: HTMLElement,
        titleEl: HTMLElement?,
        node: SubgridCardNode,
        scopeHandles: HandleScope,
    ) {
        scopeHandles += chronicle.subscribeBinding(nextBindingId("card.tone.${node.id.value}")) {
            article.setAttribute("data-tone", node.tone.value.name.lowercase())
        }
        if (titleEl != null) {
            scopeHandles += chronicle.subscribeBinding(nextBindingId("card.title.${node.id.value}")) {
                titleEl.textContent = node.title.value
            }
        }
    }

    private fun bindTextNode(p: HTMLElement, node: TextNode, scopeHandles: HandleScope) {
        scopeHandles += chronicle.subscribeBinding(nextBindingId("txt.${node.id.value}")) {
            p.textContent = node.text.value
        }
    }

    private fun bindBadgeNode(span: HTMLElement, node: BadgeNode, scopeHandles: HandleScope) {
        scopeHandles += chronicle.subscribeBinding(nextBindingId("badge.${node.id.value}")) {
            span.textContent = node.text.value
            span.setAttribute("data-tone", node.tone.value.name.lowercase())
        }
    }

    private fun bindMetricCard(
        card: HTMLElement,
        valEl: HTMLElement?,
        dEl: HTMLElement?,
        node: MetricCardNode,
        scopeHandles: HandleScope,
    ) {
        scopeHandles += chronicle.subscribeBinding(nextBindingId("metric.${node.id.value}")) {
            if (valEl != null) valEl.textContent = node.value.value
            card.setAttribute("data-tone", node.tone.value.name.lowercase())
        }
        node.deltaHint?.let { delta ->
            if (dEl != null) {
                scopeHandles += chronicle.subscribeBinding(nextBindingId("metric.delta.${node.id.value}")) {
                    dEl.textContent = delta.value
                }
            }
        }
    }

    private fun bindProgressMeter(
        wrap: HTMLElement,
        valTxt: HTMLElement?,
        prog: HTMLProgressElement?,
        node: ProgressMeterNode,
        scopeHandles: HandleScope,
    ) {
        scopeHandles += chronicle.subscribeBinding(nextBindingId("prog.${node.id.value}")) {
            val cur = node.current.value
            val mx = node.max.value.coerceAtLeast(1.0)
            if (prog != null) {
                prog.max = mx
                prog.value = cur.coerceIn(0.0, mx)
            }
            if (valTxt != null) valTxt.textContent = node.valueText.value
            wrap.setAttribute("data-tone", node.tone.value.name.lowercase())
        }
    }

    private fun bindCodeSnippet(code: HTMLElement?, node: CodeSnippetNode, scopeHandles: HandleScope) {
        if (code != null) {
            scopeHandles += chronicle.subscribeBinding(nextBindingId("code.${node.id.value}")) {
                code.textContent = node.code.value
            }
        }
    }

    private fun bindDialogInvoker(
        btn: HTMLButtonElement,
        node: DialogInvokerNode,
        scopeHandles: HandleScope,
    ) {
        dom.wireInvokerCommandFallback(btn, node.targetDialogId, node.command.htmlCommand)
        scopeHandles += chronicle.subscribeBinding(nextBindingId("dlginv.${node.id.value}")) {
            btn.textContent = node.label.value
            btn.setAttribute("aria-label", node.accessibleName.value)
            btn.setAttribute("data-tone", node.tone.value.name.lowercase())
        }
        node.onInvokeIntent?.let { produce ->
            btn.addEventListener("click", {
                @Suppress("UNCHECKED_CAST")
                val intent = produce() as? I
                if (intent != null) session.dispatch(intent)
            })
        }
    }

    private fun bindPopoverInvoker(
        btn: HTMLButtonElement,
        node: PopoverInvokerNode,
        scopeHandles: HandleScope,
    ) {
        dom.wireInvokerCommandFallback(btn, node.targetPopoverId, node.command.htmlCommand)
        scopeHandles += chronicle.subscribeBinding(nextBindingId("popinv.${node.id.value}")) {
            btn.textContent = node.label.value
            btn.setAttribute("aria-label", node.accessibleName.value)
            btn.setAttribute("data-tone", node.tone.value.name.lowercase())
        }
    }

    private fun hydrateNode(
        node: SemanticNode,
        nodeIndex: Map<String, HTMLElement>,
        scopeHandles: HandleScope,
    ) {
        when (node) {
            is SectionNode -> {
                val sec = nodeIndex[node.id.value] ?: return
                val header = findChildByClass(sec, "blok-section-header")
                val tag = "h${node.headingLevel.coerceIn(2, 6)}"
                val hEl = header?.querySelector(tag) as? HTMLElement ?: sec.querySelector(tag) as? HTMLElement
                val sEl = node.subtitle?.let {
                    header?.let { h -> findChildByClass(h, "blok-subtitle") }
                        ?: (sec.querySelector("p.blok-subtitle") as? HTMLElement)
                }
                bindSection(hEl, sEl, node, scopeHandles)
                for (child in node.children) {
                    hydrateOrMountInto(child, nodeIndex, sec, scopeHandles)
                }
            }

            is LayoutContainerNode -> {
                val el = nodeIndex[node.id.value] ?: return
                for (child in node.children) {
                    hydrateOrMountInto(child, nodeIndex, el, scopeHandles)
                }
            }

            is SubgridCardNode -> {
                val article = nodeIndex[node.id.value] ?: return
                val head = findChildByClass(article, "blok-row")
                val hTag = "h${node.headingLevel.coerceIn(2, 6)}"
                val titleEl = head?.querySelector(hTag) as? HTMLElement ?: article.querySelector(hTag) as? HTMLElement
                bindSubgridCard(article, titleEl, node, scopeHandles)

                val badgeWrap = head?.let { findChildByClass(it, "blok-row-end") }
                for (b in node.headerBadges) {
                    hydrateOrMountInto(b, nodeIndex, badgeWrap, scopeHandles)
                }
                val bodyWrap = findChildByClass(article, "blok-stack")
                for (b in node.body) {
                    hydrateOrMountInto(b, nodeIndex, bodyWrap, scopeHandles)
                }
                val actWrap = findChildByClass(article, "blok-card-actions")
                for (a in node.actions) {
                    hydrateOrMountInto(a, nodeIndex, actWrap, scopeHandles)
                }
            }

            is KeyedListNode<*> -> {
                val container = nodeIndex[node.id.value] ?: return
                hydrateKeyedList(node, container, nodeIndex, scopeHandles)
            }

            is TextNode -> {
                val p = nodeIndex[node.id.value] ?: return
                bindTextNode(p, node, scopeHandles)
            }

            is BadgeNode -> {
                val span = nodeIndex[node.id.value] ?: return
                bindBadgeNode(span, node, scopeHandles)
            }

            is MetricCardNode -> {
                val card = nodeIndex[node.id.value] ?: return
                val valEl = findChildByClass(card, "blok-metric-value")
                val dEl = node.deltaHint?.let { findChildByClass(card, "blok-metric-delta") }
                bindMetricCard(card, valEl, dEl, node, scopeHandles)
            }

            is ProgressMeterNode -> {
                val wrap = nodeIndex[node.id.value] ?: return
                val head = findChildByClass(wrap, "blok-row")
                val valTxt = head?.let { findChildByClass(it, "blok-subtitle") }
                val prog = wrap.querySelector("progress") as? HTMLProgressElement
                bindProgressMeter(wrap, valTxt, prog, node, scopeHandles)
            }

            is CodeSnippetNode -> {
                val fig = nodeIndex[node.id.value] ?: return
                val code = fig.querySelector("code") as? HTMLElement
                bindCodeSnippet(code, node, scopeHandles)
            }

            is ActionTriggerNode<*> -> {
                val btn = nodeIndex[node.id.value] as? HTMLButtonElement ?: return
                val hintEl = ((btn.parentNode as? Element)?.querySelector(".blok-guard-hint") as? HTMLElement)
                    ?: (document.getElementById("${node.id.value}-guard-hint") as? HTMLElement)
                bindActionTrigger(btn, hintEl, node, scopeHandles)
            }

            is DialogInvokerNode -> {
                val btn = nodeIndex[node.id.value] as? HTMLButtonElement ?: return
                bindDialogInvoker(btn, node, scopeHandles)
            }

            is PopoverInvokerNode -> {
                val btn = nodeIndex[node.id.value] as? HTMLButtonElement ?: return
                bindPopoverInvoker(btn, node, scopeHandles)
            }

            is TextFieldNode<*> -> {
                val wrap = nodeIndex[node.id.value] ?: return
                val input = wrap.querySelector("input") as? HTMLInputElement ?: return
                val errId = "input-${node.id.value}-err"
                val errEl = findChildByClass(wrap, "blok-field-error")
                    ?: (document.getElementById(errId) as? HTMLElement)
                    ?: return
                val describedBy = if (node.hint != null) listOf("input-${node.id.value}-hint") else emptyList()
                bindTextField(input, errEl, describedBy, errId, node, scopeHandles)
            }

            is RangeFieldNode<*> -> {
                val wrap = nodeIndex[node.id.value] ?: return
                val head = findChildByClass(wrap, "blok-row")
                val readout = head?.let { findChildByClass(it, "blok-text-mono") }
                val input = wrap.querySelector("input") as? HTMLInputElement ?: return
                bindRangeField(input, readout, node, scopeHandles)
            }

            is SegmentedChoiceNode<*, *> -> {
                val group = nodeIndex[node.id.value] ?: return
                @Suppress("UNCHECKED_CAST")
                val typed = node as SegmentedChoiceNode<Any?, I>
                val buttons = mutableListOf<Pair<Any?, HTMLButtonElement>>()
                for (i in typed.options.indices) {
                    val btn = group.children.item(i) as? HTMLButtonElement ?: continue
                    buttons.add(typed.options[i].value to btn)
                }
                bindSegmentedChoice(buttons, typed, scopeHandles)
            }

            is ConditionalNode -> {
                val wrap = nodeIndex[node.id.value] ?: return
                hydrateConditional(node, wrap, nodeIndex, scopeHandles)
            }

            is SemanticIslandNode<*> -> {
                val hostEl = nodeIndex[node.id.value] ?: return
                hydrateSemanticIsland(node, hostEl, nodeIndex, scopeHandles)
            }

            else -> Unit
        }
    }

    private fun mountNode(node: SemanticNode, scopeHandles: HandleScope): HTMLElement {
        return when (node) {
            is SectionNode -> {
                val sec = document.createElement("section") as HTMLElement
                sec.className = "blok-section"
                sec.setAttribute("data-blok-node", node.id.value)
                applyStyleModifier(sec, node.modifier)

                val header = document.createElement("div") as HTMLElement
                header.className = "blok-section-header"
                val tag = "h${node.headingLevel.coerceIn(2, 6)}"
                val hEl = document.createElement(tag) as HTMLElement
                hEl.className = "blok-$tag"
                header.appendChild(hEl)
                val subEl = node.subtitle?.let {
                    (document.createElement("p") as HTMLElement).also { s ->
                        s.className = "blok-subtitle"
                        header.appendChild(s)
                    }
                }
                bindSection(hEl, subEl, node, scopeHandles)
                sec.appendChild(header)
                for (child in node.children) {
                    sec.appendChild(mountNode(child, scopeHandles))
                }
                sec
            }

            is LayoutContainerNode -> {
                val tag = if (node.kind == LayoutKind.SearchLandmark) "search" else "div"
                val el = document.createElement(tag) as HTMLElement
                val baseClass = when (node.kind) {
                    LayoutKind.Stack -> "blok-stack"
                    LayoutKind.Row -> "blok-row"
                    LayoutKind.SplitGrid -> "blok-split-grid"
                    LayoutKind.AutoCardSubgrid -> "blok-card-subgrid-host"
                    LayoutKind.Panel -> "blok-panel blok-stack"
                    LayoutKind.SearchLandmark -> "blok-panel blok-row"
                }
                el.className = if (node.pushToEnd) "$baseClass blok-row-end" else baseClass
                el.setAttribute("data-blok-node", node.id.value)
                applyStyleModifier(el, node.modifier)
                for (child in node.children) {
                    el.appendChild(mountNode(child, scopeHandles))
                }
                el
            }

            is SubgridCardNode -> {
                val article = document.createElement("article") as HTMLElement
                article.className = "blok-subgrid-card"
                article.setAttribute("data-blok-node", node.id.value)
                applyStyleModifier(article, node.modifier)

                val head = document.createElement("div") as HTMLElement
                head.className = "blok-row"
                val hTag = "h${node.headingLevel.coerceIn(2, 6)}"
                val titleEl = document.createElement(hTag) as HTMLElement
                titleEl.className = "blok-$hTag"
                head.appendChild(titleEl)

                bindSubgridCard(article, titleEl, node, scopeHandles)

                val badgeWrap = document.createElement("div") as HTMLElement
                badgeWrap.className = "blok-row blok-row-end"
                for (b in node.headerBadges) badgeWrap.appendChild(mountNode(b, scopeHandles))
                head.appendChild(badgeWrap)
                article.appendChild(head)

                val bodyWrap = document.createElement("div") as HTMLElement
                bodyWrap.className = "blok-stack"
                for (b in node.body) bodyWrap.appendChild(mountNode(b, scopeHandles))
                article.appendChild(bodyWrap)

                val actWrap = document.createElement("div") as HTMLElement
                actWrap.className = "blok-row blok-card-actions"
                for (a in node.actions) actWrap.appendChild(mountNode(a, scopeHandles))
                article.appendChild(actWrap)
                article
            }

            is KeyedListNode<*> -> mountKeyedList(node, scopeHandles)

            is TextNode -> {
                val p = document.createElement("p") as HTMLElement
                p.className = buildString {
                    if (node.subtle) append("blok-subtitle ")
                    if (node.mono) append("blok-text-mono")
                }.trim()
                p.setAttribute("data-blok-node", node.id.value)
                bindTextNode(p, node, scopeHandles)
                p
            }

            is BadgeNode -> {
                val span = document.createElement("span") as HTMLElement
                span.className = "blok-badge"
                span.setAttribute("data-blok-node", node.id.value)
                bindBadgeNode(span, node, scopeHandles)
                span
            }

            is MetricCardNode -> {
                val card = document.createElement("div") as HTMLElement
                card.className = "blok-metric"
                card.setAttribute("data-blok-node", node.id.value)
                val lbl = document.createElement("span") as HTMLElement
                lbl.className = "blok-metric-label"
                lbl.textContent = node.label
                val valEl = document.createElement("span") as HTMLElement
                valEl.className = "blok-metric-value"
                card.appendChild(lbl)
                card.appendChild(valEl)
                val dEl = node.deltaHint?.let {
                    (document.createElement("span") as HTMLElement).also { d ->
                        d.className = "blok-metric-delta"
                        card.appendChild(d)
                    }
                }
                bindMetricCard(card, valEl, dEl, node, scopeHandles)
                card
            }

            is ProgressMeterNode -> {
                val wrap = document.createElement("div") as HTMLElement
                wrap.className = "blok-progress-wrap"
                wrap.setAttribute("data-blok-node", node.id.value)
                val progId = "prog-${node.id.value}"
                val head = document.createElement("div") as HTMLElement
                head.className = "blok-row"
                val lbl = document.createElement("label") as HTMLElement
                lbl.className = "blok-label"
                lbl.setAttribute("for", progId)
                lbl.textContent = node.label
                val valTxt = document.createElement("span") as HTMLElement
                valTxt.className = "blok-subtitle blok-row-end blok-text-mono"
                head.appendChild(lbl)
                head.appendChild(valTxt)

                val prog = document.createElement("progress") as HTMLProgressElement
                prog.id = progId
                prog.className = "blok-progress"
                bindProgressMeter(wrap, valTxt, prog, node, scopeHandles)
                wrap.appendChild(head)
                wrap.appendChild(prog)
                wrap
            }

            is CodeSnippetNode -> {
                val fig = document.createElement("figure") as HTMLElement
                fig.className = "blok-stack"
                fig.setAttribute("data-blok-node", node.id.value)
                val capId = "cap-${node.id.value}"
                val cap = document.createElement("figcaption") as HTMLElement
                cap.id = capId
                cap.className = "blok-label"
                cap.textContent = node.caption
                val pre = document.createElement("pre") as HTMLElement
                pre.className = "blok-code-block"
                pre.setAttribute("role", "region")
                pre.setAttribute("aria-labelledby", capId)
                pre.setAttribute("tabindex", "0")
                val code = document.createElement("code") as HTMLElement
                bindCodeSnippet(code, node, scopeHandles)
                pre.appendChild(code)
                fig.appendChild(cap)
                fig.appendChild(pre)
                fig
            }

            is ActionTriggerNode<*> -> mountActionTrigger(node, scopeHandles)

            is DialogInvokerNode -> {
                val btn = document.createElement("button") as HTMLButtonElement
                btn.type = "button"
                btn.className = "blok-btn"
                btn.setAttribute("data-blok-node", node.id.value)
                bindDialogInvoker(btn, node, scopeHandles)
                btn
            }

            is PopoverInvokerNode -> {
                val btn = document.createElement("button") as HTMLButtonElement
                btn.type = "button"
                btn.className = "blok-btn"
                btn.setAttribute("data-blok-node", node.id.value)
                bindPopoverInvoker(btn, node, scopeHandles)
                btn
            }

            is TextFieldNode<*> -> mountTextField(node, scopeHandles)
            is RangeFieldNode<*> -> mountRangeField(node, scopeHandles)
            is SegmentedChoiceNode<*, *> -> mountSegmentedChoice(node, scopeHandles)
            is ConditionalNode -> mountConditional(node, scopeHandles)
            is SemanticIslandNode<*> -> mountSemanticIsland(node, scopeHandles)

            else -> (document.createElement("div") as HTMLElement).apply {
                setAttribute("data-blok-node", node.id.value)
            }
        }
    }

    private fun applyStyleModifier(el: HTMLElement, modifier: StyleModifier) {
        if (modifier.isEmpty) return
        modifier.padding?.let { pad ->
            el.setAttribute("data-blok-pad", pad.name.lowercase())
            el.style.setProperty("--blok-pad", pad.cssVar)
        }
        modifier.gap?.let { gap ->
            el.setAttribute("data-blok-gap", gap.name.lowercase())
            el.style.setProperty("--blok-gap", gap.cssVar)
        }
        modifier.elevation?.let { elev ->
            el.setAttribute("data-blok-elev", elev.attrValue)
        }
        modifier.colSpan?.let { span ->
            el.setAttribute("data-blok-col-span", span.toString())
            el.style.setProperty("--blok-col-span", span.toString())
        }
        modifier.density?.let { density ->
            el.setAttribute("data-blok-density", density.name.lowercase())
        }
        modifier.containerName?.let { name ->
            el.setAttribute("data-blok-container", name)
            el.style.setProperty("container-name", name)
            el.style.setProperty("container-type", "inline-size")
        }
    }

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
        hostEl.setAttribute("data-blok-keyboard-model", typedNode.manifest.keyboardModel.name.lowercase())
        if (typedNode.manifest.role.isNotBlank()) {
            hostEl.setAttribute("role", typedNode.manifest.role)
        }
        applyStyleModifier(hostEl, typedNode.modifier)
        bindSemanticIsland(typedNode, hostEl, nodeIndex = emptyMap(), scopeHandles = scopeHandles, isHydrate = false)
        return hostEl
    }

    private fun hydrateSemanticIsland(
        node: SemanticIslandNode<*>,
        hostEl: HTMLElement,
        nodeIndex: Map<String, HTMLElement>,
        scopeHandles: HandleScope,
    ) {
        @Suppress("UNCHECKED_CAST")
        val typedNode = node as SemanticIslandNode<Any?>
        bindSemanticIsland(typedNode, hostEl, nodeIndex = nodeIndex, scopeHandles = scopeHandles, isHydrate = true)
    }

    private fun bindSemanticIsland(
        typedNode: SemanticIslandNode<Any?>,
        hostEl: HTMLElement,
        nodeIndex: Map<String, HTMLElement>,
        scopeHandles: HandleScope,
        isHydrate: Boolean,
    ) {
        scopeHandles += chronicle.subscribeBinding(nextBindingId("island.meta.${typedNode.id.value}")) {
            hostEl.setAttribute("aria-label", typedNode.manifest.accessibleName.value)
            hostEl.setAttribute("data-tone", typedNode.manifest.tone.value.name.lowercase())
        }

        val renderer = islands.rendererFor<Any?>(typedNode.manifest.islandType)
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
                    session.dispatch(intent)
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

    private fun bindActionTrigger(
        btn: HTMLButtonElement,
        hintEl: HTMLElement?,
        node: ActionTriggerNode<*>,
        scopeHandles: HandleScope,
    ) {
        val hintId = "${node.id.value}-guard-hint"
        scopeHandles += chronicle.subscribeBinding(nextBindingId("act.${node.id.value}")) {
            val lbl = node.label.value
            val acc = node.accessibleName.value
            val verdict = node.guard.value
            btn.textContent = lbl
            btn.setAttribute("aria-label", acc)
            btn.setAttribute("data-tone", node.tone.value.name.lowercase())
            when (verdict) {
                is SimulationVerdict.Allowed -> {
                    btn.setAttribute("aria-disabled", "false")
                    btn.setAttribute("data-blok-impact", verdict.summary)
                    btn.removeAttribute("aria-description")
                    if (hintEl != null) {
                        hintEl.setAttribute("data-blocked", "false")
                        hintEl.textContent = ""
                        hintEl.hidden = true
                        btn.removeAttribute("aria-describedby")
                    }
                }
                is SimulationVerdict.Blocked -> {
                    btn.setAttribute("aria-disabled", "true")
                    btn.removeAttribute("data-blok-impact")
                    btn.setAttribute("aria-description", verdict.primaryReason)
                    if (hintEl != null) {
                        hintEl.setAttribute("data-blocked", "true")
                        hintEl.textContent = verdict.primaryReason
                        hintEl.hidden = false
                        btn.setAttribute("aria-describedby", hintId)
                    }
                }
            }
        }

        btn.addEventListener("click", {
            if (btn.getAttribute("aria-disabled") == "true") {
                val reason = btn.getAttribute("aria-description") ?: "Action blocked by invariant"
                announce(reason, assertive = false)
                return@addEventListener
            }
            @Suppress("UNCHECKED_CAST")
            val typed = node as ActionTriggerNode<I>
            dom.runWithViewTransition(
                enabled = node.useViewTransition,
                focusAfterId = node.focusAfterId,
            ) {
                val res = session.dispatch(typed.produceIntent())
                if (res.accepted) {
                    announce("${res.intentName} committed at revision ${res.revision}", assertive = false)
                } else {
                    val msg = res.violations.firstOrNull()?.message ?: "Transaction rejected"
                    announce(msg, assertive = true)
                }
            }
        })
    }

    private fun mountActionTrigger(
        node: ActionTriggerNode<*>,
        scopeHandles: HandleScope,
    ): HTMLElement {
        val wrap = document.createElement("div") as HTMLElement
        wrap.className = "blok-button-wrap"

        val btn = document.createElement("button") as HTMLButtonElement
        btn.type = "button"
        btn.id = node.id.value
        btn.className = "blok-btn"
        btn.setAttribute("data-blok-node", node.id.value)

        val hintId = "${node.id.value}-guard-hint"
        val hintEl = if (node.showGuardHint) {
            (document.createElement("span") as HTMLElement).apply {
                id = hintId
                className = "blok-guard-hint"
            }
        } else {
            null
        }

        bindActionTrigger(btn, hintEl, node, scopeHandles)

        wrap.appendChild(btn)
        if (hintEl != null) wrap.appendChild(hintEl)
        return wrap
    }

    private fun bindTextField(
        input: HTMLInputElement,
        errEl: HTMLElement,
        describedBy: List<String>,
        errId: String,
        node: TextFieldNode<*>,
        scopeHandles: HandleScope,
    ) {
        scopeHandles += chronicle.subscribeBinding(nextBindingId("tf.${node.id.value}")) {
            val v = node.value.value
            if (input.value != v) input.value = v
            val err = node.error.value
            if (err != null) {
                errEl.textContent = err
                errEl.hidden = false
                input.setAttribute("aria-invalid", "true")
                input.setAttribute("aria-describedby", (describedBy + errId).joinToString(" "))
            } else {
                errEl.textContent = ""
                errEl.hidden = true
                input.removeAttribute("aria-invalid")
                if (describedBy.isNotEmpty()) {
                    input.setAttribute("aria-describedby", describedBy.joinToString(" "))
                } else {
                    input.removeAttribute("aria-describedby")
                }
            }
        }

        input.addEventListener("input", {
            @Suppress("UNCHECKED_CAST")
            val typed = node as TextFieldNode<I>
            session.dispatch(typed.onInputIntent(input.value))
        })
    }

    private fun mountTextField(
        node: TextFieldNode<*>,
        scopeHandles: HandleScope,
    ): HTMLElement {
        val wrap = document.createElement("div") as HTMLElement
        wrap.className = "blok-field"
        wrap.setAttribute("data-blok-node", node.id.value)

        val inputId = "input-${node.id.value}"
        val lbl = document.createElement("label") as HTMLElement
        lbl.className = "blok-label"
        lbl.setAttribute("for", inputId)
        lbl.textContent = node.label
        wrap.appendChild(lbl)

        val describedBy = mutableListOf<String>()
        node.hint?.let { h ->
            val hintId = "$inputId-hint"
            val hintEl = document.createElement("span") as HTMLElement
            hintEl.id = hintId
            hintEl.className = "blok-field-hint"
            hintEl.textContent = h
            wrap.appendChild(hintEl)
            describedBy.add(hintId)
        }

        val input = document.createElement("input") as HTMLInputElement
        input.id = inputId
        input.className = "blok-input"
        input.type = if (node.isSearch) "search" else "text"
        input.setAttribute("autocomplete", node.autocomplete.htmlValue)
        if (node.required) input.required = true
        node.placeholder?.let { input.placeholder = it }

        val errId = "$inputId-err"
        val errEl = document.createElement("span") as HTMLElement
        errEl.id = errId
        errEl.className = "blok-field-error"
        errEl.hidden = true

        bindTextField(input, errEl, describedBy, errId, node, scopeHandles)

        wrap.appendChild(input)
        wrap.appendChild(errEl)
        return wrap
    }

    private fun bindRangeField(
        input: HTMLInputElement,
        readout: HTMLElement?,
        node: RangeFieldNode<*>,
        scopeHandles: HandleScope,
    ) {
        scopeHandles += chronicle.subscribeBinding(nextBindingId("rf.${node.id.value}")) {
            val v = node.value.value
            input.value = v.toString()
            if (readout != null) readout.textContent = v.toString()
        }
        input.addEventListener("input", {
            val parsed = input.value.toIntOrNull() ?: return@addEventListener
            @Suppress("UNCHECKED_CAST")
            val typed = node as RangeFieldNode<I>
            session.dispatch(typed.onChangeIntent(parsed))
        })
    }

    private fun mountRangeField(
        node: RangeFieldNode<*>,
        scopeHandles: HandleScope,
    ): HTMLElement {
        val wrap = document.createElement("div") as HTMLElement
        wrap.className = "blok-field"
        wrap.setAttribute("data-blok-node", node.id.value)

        val inputId = "range-${node.id.value}"
        val head = document.createElement("div") as HTMLElement
        head.className = "blok-row"
        val lbl = document.createElement("label") as HTMLElement
        lbl.className = "blok-label"
        lbl.setAttribute("for", inputId)
        lbl.textContent = node.label
        val readout = document.createElement("span") as HTMLElement
        readout.className = "blok-text-mono blok-row-end"
        head.appendChild(lbl)
        head.appendChild(readout)
        wrap.appendChild(head)

        node.hint?.let { h ->
            val hintEl = document.createElement("span") as HTMLElement
            hintEl.id = "$inputId-hint"
            hintEl.className = "blok-field-hint"
            hintEl.textContent = h
            wrap.appendChild(hintEl)
        }

        val input = document.createElement("input") as HTMLInputElement
        input.id = inputId
        input.type = "range"
        input.min = node.min.toString()
        input.max = node.max.toString()
        input.step = node.step.toString()
        if (node.hint != null) input.setAttribute("aria-describedby", "$inputId-hint")

        bindRangeField(input, readout, node, scopeHandles)
        wrap.appendChild(input)
        return wrap
    }

    private fun bindSegmentedChoice(
        buttons: List<Pair<Any?, HTMLButtonElement>>,
        typed: SegmentedChoiceNode<Any?, I>,
        scopeHandles: HandleScope,
    ) {
        for ((optVal, btn) in buttons) {
            btn.addEventListener("click", {
                dom.runWithViewTransition(enabled = typed.useViewTransition) {
                    session.dispatch(typed.onSelectIntent(optVal))
                }
            })
        }

        scopeHandles += chronicle.subscribeBinding(nextBindingId("seg.${typed.id.value}")) {
            val current = typed.selected.value
            for ((optVal, btn) in buttons) {
                btn.setAttribute("aria-pressed", (optVal == current).toString())
            }
        }
    }

    private fun mountSegmentedChoice(
        node: SegmentedChoiceNode<*, *>,
        scopeHandles: HandleScope,
    ): HTMLElement {
        @Suppress("UNCHECKED_CAST")
        val typed = node as SegmentedChoiceNode<Any?, I>
        val group = document.createElement("div") as HTMLElement
        group.className = "blok-segmented"
        group.setAttribute("role", "group")
        group.setAttribute("aria-label", typed.groupLabel)
        group.setAttribute("data-blok-node", typed.id.value)

        val buttons = typed.options.map { opt ->
            val btn = document.createElement("button") as HTMLButtonElement
            btn.type = "button"
            btn.className = "blok-segmented-btn"
            btn.textContent = opt.label
            btn.setAttribute("aria-label", opt.accessibleName)
            group.appendChild(btn)
            opt.value to btn
        }

        bindSegmentedChoice(buttons, typed, scopeHandles)
        return group
    }

    private fun mountConditional(
        node: ConditionalNode,
        scopeHandles: HandleScope,
    ): HTMLElement {
        val wrap = document.createElement("div") as HTMLElement
        wrap.className = "blok-stack"
        wrap.setAttribute("data-blok-node", node.id.value)
        bindConditional(node, wrap, nodeIndex = emptyMap(), scopeHandles = scopeHandles, isHydrate = false)
        return wrap
    }

    private fun hydrateConditional(
        node: ConditionalNode,
        wrap: HTMLElement,
        nodeIndex: Map<String, HTMLElement>,
        scopeHandles: HandleScope,
    ) {
        bindConditional(node, wrap, nodeIndex = nodeIndex, scopeHandles = scopeHandles, isHydrate = true)
    }

    private fun bindConditional(
        node: ConditionalNode,
        wrap: HTMLElement,
        nodeIndex: Map<String, HTMLElement>,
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
            scopeHandles += chronicle.subscribeBinding(nextBindingId("cond.${node.id.value}")) {
                wrap.hidden = !node.condition.value
            }
            return
        }

        var childScope: HandleScope? = null
        scopeHandles.onDispose {
            childScope?.disposeAll()
            childScope = null
        }

        scopeHandles += chronicle.subscribeBinding(nextBindingId("cond.${node.id.value}")) {
            if (node.condition.value) {
                if (childScope == null) {
                    val mountedScope = HandleScope()
                    if (isHydrate && wrap.children.length > 0) {
                        for (child in node.content) {
                            hydrateOrMountInto(child, nodeIndex, wrap, mountedScope)
                        }
                    } else {
                        for (child in node.content) {
                            wrap.appendChild(mountNode(child, mountedScope))
                        }
                    }
                    childScope = mountedScope
                }
                wrap.hidden = false
            } else {
                childScope?.let {
                    it.disposeAll()
                    childScope = null
                    wrap.textContent = ""
                }
                if (isHydrate && wrap.children.length > 0) {
                    wrap.textContent = ""
                }
                wrap.hidden = true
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
        val container = document.createElement("div") as HTMLElement
        container.className = when (typed.layout) {
            LayoutKind.AutoCardSubgrid -> "blok-card-subgrid-host"
            LayoutKind.SplitGrid -> "blok-split-grid"
            LayoutKind.Row -> "blok-row"
            else -> "blok-stack"
        }
        container.setAttribute("data-blok-node", typed.id.value)

        val emptyEl = (document.createElement("p") as HTMLElement).apply {
            className = "blok-subtitle"
            textContent = typed.emptyMessage
            hidden = true
        }
        container.appendChild(emptyEl)

        bindKeyedList(typed, container, emptyEl, ssrItemsByKey = emptyMap(), nodeIndex = emptyMap(), scopeHandles = scopeHandles)
        return container
    }

    private fun hydrateKeyedList(
        node: KeyedListNode<*>,
        container: HTMLElement,
        nodeIndex: Map<String, HTMLElement>,
        scopeHandles: HandleScope,
    ) {
        @Suppress("UNCHECKED_CAST")
        val typed = node as KeyedListNode<Any?>
        val emptyEl = findChildByClass(container, "blok-subtitle")
            ?: (document.createElement("p") as HTMLElement).apply {
                className = "blok-subtitle"
                textContent = typed.emptyMessage
                hidden = true
                container.insertBefore(this, container.firstChild)
            }

        val ssrItemsByKey = linkedMapOf<String, HTMLElement>()
        for (i in 0 until container.children.length) {
            val child = container.children.item(i) as? HTMLElement ?: continue
            val key = child.getAttribute("data-blok-key")?.takeIf { it.isNotBlank() } ?: continue
            ssrItemsByKey[key] = child
        }

        bindKeyedList(typed, container, emptyEl, ssrItemsByKey = ssrItemsByKey, nodeIndex = nodeIndex, scopeHandles = scopeHandles)
    }

    private fun bindKeyedList(
        typed: KeyedListNode<Any?>,
        container: HTMLElement,
        emptyEl: HTMLElement,
        ssrItemsByKey: Map<String, HTMLElement>,
        nodeIndex: Map<String, HTMLElement>,
        scopeHandles: HandleScope,
    ) {
        class MountedKeyedItem(
            val signal: KeyedSignal<Any?>,
            val element: HTMLElement,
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

        scopeHandles += chronicle.subscribeBinding(nextBindingId("keyed.${typed.id.value}")) {
            val currentItems = typed.items.value
            val desiredKeys = currentItems.map { typed.keyOf(it) }
            val desiredSet = desiredKeys.toSet()

            // Remove vanished keys & dispose their KeyedSignal + surgical bindings
            val removedKeys = mounted.keys.filter { it !in desiredSet }
            for (rk in removedKeys) {
                val entry = mounted.remove(rk) ?: continue
                entry.signal.dispose()
                entry.itemScope.disposeAll()
                entry.element.parentNode?.removeChild(entry.element)
            }

            emptyEl.hidden = currentItems.isNotEmpty()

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
    }
}
