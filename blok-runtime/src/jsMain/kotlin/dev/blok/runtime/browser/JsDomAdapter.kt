@file:OptIn(BlokInternal::class)

package dev.blok.runtime.browser

import dev.blok.BlokInternal
import dev.blok.contract.SelectedFileMeta
import dev.blok.runtime.dom.CustomElementHandle
import dev.blok.runtime.dom.DomElement
import dev.blok.runtime.dom.WindowAgentApiCallbacks
import kotlinx.browser.document
import kotlinx.browser.window
import org.w3c.dom.Element
import org.w3c.dom.HTMLElement
import org.w3c.dom.HTMLInputElement
import org.w3c.dom.MessageEvent
import org.w3c.dom.Node
import org.w3c.dom.ParentNode
import org.w3c.dom.events.Event
import kotlin.random.Random

/**
 * Returns the Kotlin/JS [BrowserDomAdapter] singleton backed by [JsDomAdapter].
 */
actual fun platformDomAdapter(): BrowserDomAdapter = JsDomAdapter

/**
 * Kotlin/JS implementation of [BrowserDomAdapter] using dynamic interop for modern Web APIs
 * (`Element.moveBefore`, `document.startViewTransition`, `<dialog closedby>`, `[commandfor]`,
 * Open Shadow Roots with `adoptedStyleSheets`, autonomous custom elements with `ElementInternals`,
 * and `window.__BLOK_AGENT__`).
 */
@BlokInternal
object JsDomAdapter : AbstractWebDomAdapter() {

    override fun atomicMoveOrInsert(parent: Element, child: Node, reference: Node?) {
        if (child === reference) return
        val isConnectedToSameParent = child.parentNode === parent
        val hasMoveBefore: Boolean = js("'moveBefore' in Element.prototype") as Boolean
        if (isConnectedToSameParent && hasMoveBefore) {
            val dynParent: dynamic = parent
            dynParent.moveBefore(child, reference)
        } else {
            parent.insertBefore(child, reference)
        }
    }

    override fun runWithViewTransition(
        enabled: Boolean,
        focusAfterId: String?,
        domMutate: () -> Unit,
    ) {
        val docDyn: dynamic = document
        val supportsVt = enabled && js("typeof document.startViewTransition === 'function'") as Boolean
        if (!supportsVt) {
            domMutate()
            routeFocus(focusAfterId)
            return
        }
        val transition = docDyn.startViewTransition(domMutate)
        if (focusAfterId != null && transition != null && transition.finished != null) {
            transition.finished.finally {
                routeFocus(focusAfterId)
            }
        }
    }

    override fun hasNativeClosedBy(): Boolean = js("'closedBy' in HTMLDialogElement.prototype") as Boolean

    override fun hasNativeInvokers(): Boolean = js("'commandForElement' in HTMLButtonElement.prototype") as Boolean

    override fun hasNativePopover(): Boolean = js("'popover' in HTMLElement.prototype && typeof HTMLElement.prototype.showPopover === 'function'") as Boolean

    override fun nativeTogglePopover(target: HTMLElement) {
        val dyn: dynamic = target
        try {
            if (jsTypeOf(dyn.togglePopover) == "function") dyn.togglePopover()
        } catch (_: Throwable) {
        }
    }

    override fun nativeShowPopover(target: HTMLElement) {
        val dyn: dynamic = target
        try {
            if (jsTypeOf(dyn.showPopover) == "function") dyn.showPopover()
        } catch (_: Throwable) {
        }
    }

    override fun nativeHidePopover(target: HTMLElement) {
        val dyn: dynamic = target
        try {
            if (jsTypeOf(dyn.hidePopover) == "function") dyn.hidePopover()
        } catch (_: Throwable) {
        }
    }

    override fun extractMessageText(event: MessageEvent): String? = event.data as? String

    override fun extractFilesFromInput(input: HTMLInputElement): List<SelectedFileMeta> {
        val dyn: dynamic = input
        val files: dynamic = dyn.files ?: return emptyList()
        return extractJsFileList(files)
    }

    override fun extractFilesFromDropEvent(event: Event): List<SelectedFileMeta> {
        val dyn: dynamic = event
        val dt: dynamic = dyn.dataTransfer ?: return emptyList()
        val files: dynamic = dt.files ?: return emptyList()
        return extractJsFileList(files)
    }

    private fun extractJsFileList(files: dynamic): List<SelectedFileMeta> {
        val len = (files.length as? Int) ?: 0
        return buildList(len) {
            for (i in 0 until len) {
                val f = files[i] ?: continue
                val name = (f.name as? String) ?: ""
                val mime = (f.type as? String) ?: ""
                val size = (f.size as? Number)?.toLong() ?: 0L
                add(SelectedFileMeta(name = name, mimeType = mime, sizeBytes = size))
            }
        }
    }

    override fun installWindowAgentApi(api: WindowAgentApiCallbacks) {
        val obj: dynamic = js("({})")
        obj.sessionId = api.sessionId
        obj.snapshotJson = { api.snapshotJson() }
        obj.snapshot = { JSON.parse<dynamic>(api.snapshotJson()) }
        obj.explainJson = { nodeId: String -> api.explainJson(nodeId) }
        obj.explain = { nodeId: String -> JSON.parse<dynamic>(api.explainJson(nodeId)) }
        obj.dispatchJson = { intentName: String, payloadJson: String ->
            api.dispatchJson(intentName, payloadJson)
        }
        obj.clickNode = { nodeId: String -> JSON.parse<dynamic>(api.clickNodeJson(nodeId)) }
        obj.inputNode = { nodeId: String, value: String ->
            JSON.parse<dynamic>(api.inputNodeJson(nodeId, value))
        }
        obj.simulateJson = { intentsJson: String -> api.simulateJson(intentsJson) }
        obj.timeTravel = { revision: Int -> JSON.parse<dynamic>(api.timeTravelJson(revision)) }
        obj.runChaosJson = { timelines: Int, steps: Int -> api.runChaosJson(timelines, steps) }
        obj.toggleHud = { api.toggleHud() }

        val winDyn: dynamic = window
        winDyn.__BLOK_AGENT__ = obj
    }

    override fun generateSessionId(): String {
        val hasRandomUuid = js("typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function'") as Boolean
        if (hasRandomUuid) {
            return "tab-${(js("crypto.randomUUID()") as String).take(12)}"
        }
        val now = (js("Date.now()") as Double).toLong()
        val rand = Random.nextInt(100000, 999999)
        return "tab-$now-$rand"
    }

    override fun getQueryParam(search: String, name: String): String? {
        val params = js("new URLSearchParams(search)")
        return params.get(name) as? String
    }

    override fun encodeUriComponent(value: String): String = js("encodeURIComponent(value)") as String

    override fun readRootFontSizePx(): Double {
        return try {
            val raw = js("typeof window !== 'undefined' && typeof document !== 'undefined' && document.documentElement ? parseFloat(window.getComputedStyle(document.documentElement).fontSize) : 16.0") as Double
            if (raw.isFinite() && raw > 0.0) raw else 16.0
        } catch (_: Throwable) {
            16.0
        }
    }

    override fun watchMediaQuery(query: String, onChange: (Boolean) -> Unit): () -> Unit {
        val hasMatchMedia = js("typeof window !== 'undefined' && typeof window.matchMedia === 'function'") as Boolean
        if (!hasMatchMedia) return {}
        val winDyn: dynamic = window
        val mql: dynamic = try {
            winDyn.matchMedia(query)
        } catch (_: Throwable) {
            null
        } ?: return {}
        onChange(mql.matches == true)
        val listener: (Event) -> Unit = { ev ->
            val dynEv: dynamic = ev
            val matched = if (dynEv != null && jsTypeOf(dynEv.matches) == "boolean") {
                dynEv.matches == true
            } else {
                mql.matches == true
            }
            onChange(matched)
        }
        if (jsTypeOf(mql.addEventListener) == "function") {
            mql.addEventListener("change", listener)
        }
        var disposed = false
        return {
            if (!disposed) {
                disposed = true
                if (jsTypeOf(mql.removeEventListener) == "function") {
                    mql.removeEventListener("change", listener)
                }
            }
        }
    }

    override fun readViewportSizeRem(): Pair<Double, Double> {
        val rootPx = readRootFontSizePx()
        val widthPx = (js("typeof window !== 'undefined' && typeof window.innerWidth === 'number' && window.innerWidth > 0 ? window.innerWidth : 1440.0") as Number).toDouble()
        val heightPx = (js("typeof window !== 'undefined' && typeof window.innerHeight === 'number' && window.innerHeight > 0 ? window.innerHeight : 900.0") as Number).toDouble()
        return (widthPx / rootPx) to (heightPx / rootPx)
    }

    override fun watchViewportResize(onResize: (widthRem: Double, heightRem: Double) -> Unit): () -> Unit {
        val hasWindow = js("typeof window !== 'undefined' && typeof window.addEventListener === 'function'") as Boolean
        if (!hasWindow) return {}
        val listener: (Event) -> Unit = {
            val (wRem, hRem) = readViewportSizeRem()
            onResize(wRem, hRem)
        }
        window.addEventListener("resize", listener)
        var disposed = false
        return {
            if (!disposed) {
                disposed = true
                window.removeEventListener("resize", listener)
            }
        }
    }

    override fun scheduleTimeout(delayMs: Int, callback: () -> Unit) {
        window.setTimeout({
            callback()
            null
        }, delayMs)
    }

    private var nextCustomElementInstanceId: Int = 0
    private val customElementDisposers = mutableMapOf<Int, () -> Unit>()

    override fun createSvgElement(tag: String): DomElement =
        WebDomElement(document.createElementNS("http://www.w3.org/2000/svg", tag))

    override fun setInnerHtml(el: DomElement, html: String) {
        val dyn: dynamic = el.asNode() ?: return
        dyn.innerHTML = html
    }

    override fun querySelectorAll(root: DomElement, selector: String): List<DomElement> {
        val node = root.asNode() ?: return emptyList()
        val list = (node as? ParentNode)?.querySelectorAll(selector) ?: return emptyList()
        return buildList(list.length) {
            for (i in 0 until list.length) {
                val item = list.item(i) ?: continue
                add(WebDomElement(item))
            }
        }
    }

    override fun setStyleProperty(el: DomElement, name: String, value: String) {
        val dyn: dynamic = el.asNode() ?: return
        if (dyn.style != null) {
            dyn.style.setProperty(name, value)
        }
    }

    override fun removeStyleProperty(el: DomElement, name: String) {
        val dyn: dynamic = el.asNode() ?: return
        if (dyn.style != null) {
            dyn.style.removeProperty(name)
        }
    }

    override fun showModal(dialog: DomElement) {
        val dyn: dynamic = dialog.asNode() ?: return
        if (jsTypeOf(dyn.showModal) == "function" && dyn.open != true) {
            try {
                dyn.showModal()
            } catch (_: Throwable) {
            }
        }
    }

    override fun closeDialog(dialog: DomElement) {
        val dyn: dynamic = dialog.asNode() ?: return
        if (jsTypeOf(dyn.close) == "function" && dyn.open == true) {
            try {
                dyn.close()
            } catch (_: Throwable) {
            }
        }
    }

    override fun attachOpenShadowRoot(host: DomElement, adoptedCss: String?): DomElement {
        val hostNode = host.asNode() ?: error("DomElement is not a DOM Node")
        val sr: Node = jsAttachShadowRoot(hostNode, adoptedCss) as Node
        return WebDomElement(sr)
    }

    override fun defineCustomElement(
        tagName: String,
        formAssociated: Boolean,
        onConnect: (DomElement, CustomElementHandle) -> (() -> Unit),
    ) {
        val nextId: () -> Int = { ++nextCustomElementInstanceId }
        val connectBridge: (Node, dynamic, Int) -> Unit = { el, internals, id ->
            val handle = object : CustomElementHandle {
                override fun setCustomState(name: String, active: Boolean) {
                    if (internals != null && internals.states != null) {
                        try {
                            if (active) internals.states.add(name) else internals.states.delete(name)
                        } catch (_: Throwable) {
                        }
                    }
                }

                override fun setFormValue(value: String?) {
                    if (internals != null && jsTypeOf(internals.setFormValue) == "function") {
                        try {
                            internals.setFormValue(value)
                        } catch (_: Throwable) {
                        }
                    }
                }
            }
            customElementDisposers[id] = onConnect(WebDomElement(el), handle)
        }
        val disconnectBridge: (Int) -> Unit = { id ->
            customElementDisposers.remove(id)?.invoke()
        }
        jsRegisterCustomElement(tagName, formAssociated, nextId, connectBridge, disconnectBridge)
    }

    private fun jsAttachShadowRoot(hostNode: dynamic, adoptedCss: String?): dynamic {
        return js(
            """
            (function() {
                var sr = hostNode.shadowRoot || hostNode.attachShadow({ mode: 'open' });
                if (adoptedCss !== null && adoptedCss !== undefined && adoptedCss !== '') {
                    var applied = false;
                    try {
                        if (typeof CSSStyleSheet === 'function' && 'adoptedStyleSheets' in sr) {
                            var sheet = new CSSStyleSheet();
                            if (typeof sheet.replaceSync === 'function') {
                                sheet.replaceSync(adoptedCss);
                                sheet.__blokAdopted = true;
                                var prev = sr.adoptedStyleSheets
                                    ? Array.prototype.slice.call(sr.adoptedStyleSheets).filter(function(s) { return !s.__blokAdopted; })
                                    : [];
                                prev.push(sheet);
                                sr.adoptedStyleSheets = prev;
                                applied = true;
                            }
                        }
                    } catch (e) {
                        applied = false;
                    }
                    if (!applied) {
                        var styleEl = sr.querySelector('style[data-blok-adopted]');
                        if (!styleEl) {
                            styleEl = document.createElement('style');
                            styleEl.setAttribute('data-blok-adopted', 'true');
                            sr.insertBefore(styleEl, sr.firstChild);
                        }
                        styleEl.textContent = adoptedCss;
                    }
                }
                return sr;
            })()
            """,
        )
    }

    private fun jsRegisterCustomElement(
        tagName: String,
        formAssociated: Boolean,
        nextId: () -> Int,
        onConnect: (Node, dynamic, Int) -> Unit,
        onDisconnect: (Int) -> Unit,
    ) {
        js(
            """
            (function() {
                if (typeof customElements === 'undefined' || typeof HTMLElement === 'undefined') return;
                if (!tagName || tagName.indexOf('-') === -1) return;
                if (customElements.get(tagName)) return;
                class BlokAutonomousElement extends HTMLElement {
                    static get formAssociated() { return formAssociated; }
                    constructor() {
                        super();
                        this.__blokInternals = null;
                        if (typeof this.attachInternals === 'function') {
                            try {
                                this.__blokInternals = this.attachInternals();
                            } catch (e) {
                                this.__blokInternals = null;
                            }
                        }
                    }
                    connectedCallback() {
                        if (this.__blokInstanceId !== undefined && this.__blokInstanceId !== null) {
                            onDisconnect(this.__blokInstanceId);
                        }
                        var id = nextId();
                        this.__blokInstanceId = id;
                        onConnect(this, this.__blokInternals, id);
                    }
                    disconnectedCallback() {
                        if (this.__blokInstanceId !== undefined && this.__blokInstanceId !== null) {
                            var id = this.__blokInstanceId;
                            this.__blokInstanceId = null;
                            onDisconnect(id);
                        }
                    }
                }
                customElements.define(tagName, BlokAutonomousElement);
            })()
            """,
        )
    }
}
