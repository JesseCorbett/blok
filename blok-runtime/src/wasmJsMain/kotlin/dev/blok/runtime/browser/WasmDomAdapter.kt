@file:OptIn(ExperimentalWasmJsInterop::class, BlokInternal::class)

package dev.blok.runtime.browser

import dev.blok.BlokInternal
import dev.blok.contract.SelectedFileMeta
import dev.blok.runtime.dom.CustomElementHandle
import dev.blok.runtime.dom.DomElement
import dev.blok.runtime.dom.WindowAgentApiCallbacks
import kotlinx.browser.document
import org.w3c.dom.Element
import org.w3c.dom.HTMLElement
import org.w3c.dom.HTMLInputElement
import org.w3c.dom.MessageEvent
import org.w3c.dom.Node
import org.w3c.dom.ParentNode
import org.w3c.dom.events.Event
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.JsAny
import kotlin.js.js
import kotlin.random.Random

/**
 * Returns the Kotlin/WasmJs [BrowserDomAdapter] singleton backed by [WasmDomAdapter].
 */
actual fun platformDomAdapter(): BrowserDomAdapter = WasmDomAdapter

private fun jsHasMoveBefore(): Boolean =
    js("'moveBefore' in Element.prototype")

private fun jsMoveBefore(parent: Element, child: Node, reference: Node?): Unit =
    js("parent.moveBefore(child, reference)")

private fun jsSupportsViewTransition(): Boolean =
    js("typeof document.startViewTransition === 'function'")

private fun jsStartViewTransition(domMutate: () -> Unit, onFinished: () -> Unit) {
    js(
        """
        var t = document.startViewTransition(function() { domMutate(); });
        if (t && t.finished && typeof t.finished.finally === 'function') {
            t.finished.finally(function() { onFinished(); });
        } else {
            onFinished();
        }
        """,
    )
}

private fun jsStartViewTransitionNoFocus(domMutate: () -> Unit) {
    js("document.startViewTransition(function() { domMutate(); });")
}

private fun jsHasNativeClosedBy(): Boolean =
    js("'closedBy' in HTMLDialogElement.prototype")

private fun jsHasNativeInvokers(): Boolean =
    js("'commandForElement' in HTMLButtonElement.prototype")

private fun jsHasNativePopover(): Boolean =
    js("'popover' in HTMLElement.prototype && typeof HTMLElement.prototype.showPopover === 'function'")

private fun jsTogglePopover(target: HTMLElement): Unit =
    js("(function() { try { if (target && typeof target.togglePopover === 'function') target.togglePopover(); } catch (e) {} })()")

private fun jsShowPopover(target: HTMLElement): Unit =
    js("(function() { try { if (target && typeof target.showPopover === 'function') target.showPopover(); } catch (e) {} })()")

private fun jsHidePopover(target: HTMLElement): Unit =
    js("(function() { try { if (target && typeof target.hidePopover === 'function') target.hidePopover(); } catch (e) {} })()")

private fun jsExtractStringOrNull(value: JsAny?): String? =
    js("typeof value === 'string' ? value : null")

private fun jsInputFilesLength(input: HTMLInputElement): Int =
    js("(input && input.files) ? input.files.length : 0")

private fun jsInputFileName(input: HTMLInputElement, index: Int): String =
    js("(input && input.files && input.files[index] && input.files[index].name) ? String(input.files[index].name) : ''")

private fun jsInputFileType(input: HTMLInputElement, index: Int): String =
    js("(input && input.files && input.files[index] && input.files[index].type) ? String(input.files[index].type) : ''")

private fun jsInputFileSize(input: HTMLInputElement, index: Int): Double =
    js("(input && input.files && input.files[index] && typeof input.files[index].size === 'number') ? input.files[index].size : 0")

private fun jsDropFilesLength(event: Event): Int =
    js("(event && event.dataTransfer && event.dataTransfer.files) ? event.dataTransfer.files.length : 0")

private fun jsDropFileName(event: Event, index: Int): String =
    js("(event && event.dataTransfer && event.dataTransfer.files && event.dataTransfer.files[index] && event.dataTransfer.files[index].name) ? String(event.dataTransfer.files[index].name) : ''")

private fun jsDropFileType(event: Event, index: Int): String =
    js("(event && event.dataTransfer && event.dataTransfer.files && event.dataTransfer.files[index] && event.dataTransfer.files[index].type) ? String(event.dataTransfer.files[index].type) : ''")

private fun jsDropFileSize(event: Event, index: Int): Double =
    js("(event && event.dataTransfer && event.dataTransfer.files && event.dataTransfer.files[index] && typeof event.dataTransfer.files[index].size === 'number') ? event.dataTransfer.files[index].size : 0")

private fun jsHasCryptoRandomUuid(): Boolean =
    js("typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function'")

private fun jsCryptoRandomUuid(): String =
    js("crypto.randomUUID()")

private fun jsDateNow(): Double =
    js("Date.now()")

private fun jsGetQueryParam(search: String, name: String): String? =
    js("new URLSearchParams(search).get(name)")

private fun jsEncodeUriComponent(value: String): String =
    js("encodeURIComponent(value)")

private fun jsHasMatchMedia(): Boolean =
    js("typeof window !== 'undefined' && typeof window.matchMedia === 'function'")

private fun jsMatchMedia(query: String): JsAny? =
    js("(function() { try { return window.matchMedia(query); } catch (e) { return null; } })()")

private fun jsMediaQueryMatches(mql: JsAny): Boolean =
    js("Boolean(mql && mql.matches)")

private fun jsAddMediaQueryListener(mql: JsAny, onChange: (Boolean) -> Unit): JsAny =
    js(
        """(function() {
            var listener = function(ev) {
                var matched = (ev && typeof ev.matches === 'boolean') ? ev.matches : Boolean(mql && mql.matches);
                onChange(matched);
            };
            if (mql && typeof mql.addEventListener === 'function') {
                mql.addEventListener('change', listener);
            }
            return listener;
        })()""",
    )

private fun jsRemoveMediaQueryListener(mql: JsAny, listener: JsAny): Unit =
    js(
        """(function() {
            if (mql && listener && typeof mql.removeEventListener === 'function') {
                mql.removeEventListener('change', listener);
            }
        })()""",
    )

private fun jsRootFontSizePx(): Double =
    js(
        """(function() {
            try {
                if (typeof window === 'undefined' || typeof document === 'undefined' || !document.documentElement) return 16.0;
                var raw = window.getComputedStyle(document.documentElement).fontSize;
                var parsed = parseFloat(raw);
                return (Number.isFinite(parsed) && parsed > 0) ? parsed : 16.0;
            } catch (e) {
                return 16.0;
            }
        })()""",
    )

private fun jsWindowInnerWidth(): Double =
    js("(typeof window !== 'undefined' && typeof window.innerWidth === 'number' && window.innerWidth > 0) ? window.innerWidth : 1440.0")

private fun jsWindowInnerHeight(): Double =
    js("(typeof window !== 'undefined' && typeof window.innerHeight === 'number' && window.innerHeight > 0) ? window.innerHeight : 900.0")

private fun jsAddWindowResizeListener(onResize: () -> Unit): JsAny? =
    js(
        """(function() {
            if (typeof window === 'undefined' || typeof window.addEventListener !== 'function') return null;
            var listener = function() { onResize(); };
            window.addEventListener('resize', listener);
            return listener;
        })()""",
    )

private fun jsRemoveWindowResizeListener(listener: JsAny?): Unit =
    js(
        """(function() {
            if (typeof window !== 'undefined' && listener && typeof window.removeEventListener === 'function') {
                window.removeEventListener('resize', listener);
            }
        })()""",
    )

private fun jsSetTimeout(callback: () -> Unit, delayMs: Int): Unit =
    js("void setTimeout(function() { callback(); }, delayMs)")

private fun jsSetInnerHtml(node: Node, html: String): Unit =
    js("void(node.innerHTML = html)")

private fun jsSetStyleProperty(node: Node, name: String, value: String): Unit =
    js("(function() { if (node && node.style) { node.style.setProperty(name, value); } })()")

private fun jsRemoveStyleProperty(node: Node, name: String): Unit =
    js("(function() { if (node && node.style) { node.style.removeProperty(name); } })()")

private fun jsShowModal(node: Node): Unit =
    js("(function() { if (node && typeof node.showModal === 'function' && !node.open) { try { node.showModal(); } catch (e) {} } })()")

private fun jsCloseDialog(node: Node): Unit =
    js("(function() { if (node && typeof node.close === 'function' && node.open) { try { node.close(); } catch (e) {} } })()")

private fun jsAttachOpenShadowRoot(host: Node, adoptedCss: String?): Node = js(
    """(function() {
        var sr = host.shadowRoot || host.attachShadow({ mode: 'open' });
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
    })()""",
)

private fun jsSetCustomState(internals: JsAny?, name: String, active: Boolean): Unit = js(
    """(function() {
        if (!internals || !internals.states) return;
        try {
            if (active) { internals.states.add(name); }
            else { internals.states.delete(name); }
        } catch (e) {}
    })()""",
)

private fun jsSetFormValue(internals: JsAny?, value: String?): Unit = js(
    """(function() {
        if (!internals || typeof internals.setFormValue !== 'function') return;
        try { internals.setFormValue(value); } catch (e) {}
    })()""",
)

private fun jsDefineCustomElement(
    tagName: String,
    formAssociated: Boolean,
    nextId: () -> Int,
    onConnect: (Node, JsAny?, Int) -> Unit,
    onDisconnect: (Int) -> Unit,
): Unit = js(
    """(function() {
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
    })()""",
)

private class WasmCustomElementHandle(
    private val internals: JsAny?,
) : CustomElementHandle {
    override fun setCustomState(name: String, active: Boolean) {
        jsSetCustomState(internals, name, active)
    }

    override fun setFormValue(value: String?) {
        jsSetFormValue(internals, value)
    }
}

private fun jsInstallWindowAgentApi(
    sessionId: String,
    snapshotJson: () -> String,
    explainJson: (String) -> String,
    dispatchJson: (String, String) -> String,
    clickNodeJson: (String) -> String,
    inputNodeJson: (String, String) -> String,
    simulateJson: (String) -> String,
    timeTravelJson: (Int) -> String,
    runChaosJson: (Int, Int) -> String,
    toggleHud: () -> Unit,
) {
    js(
        """
        window.__BLOK_AGENT__ = {
            sessionId: sessionId,
            snapshotJson: function() { return snapshotJson(); },
            snapshot: function() { return JSON.parse(snapshotJson()); },
            explainJson: function(nodeId) { return explainJson(String(nodeId)); },
            explain: function(nodeId) { return JSON.parse(explainJson(String(nodeId))); },
            dispatchJson: function(intentName, payloadJson) { return dispatchJson(String(intentName), String(payloadJson)); },
            clickNode: function(nodeId) { return JSON.parse(clickNodeJson(String(nodeId))); },
            inputNode: function(nodeId, value) { return JSON.parse(inputNodeJson(String(nodeId), String(value))); },
            simulateJson: function(intentsJson) { return simulateJson(String(intentsJson)); },
            timeTravel: function(revision) { return JSON.parse(timeTravelJson(revision | 0)); },
            runChaosJson: function(timelines, steps) { return runChaosJson(timelines | 0, steps | 0); },
            toggleHud: function() { toggleHud(); }
        };
        """,
    )
}

/**
 * Kotlin/WasmJs implementation of [BrowserDomAdapter] using strictly top-level `js(...)`
 * interop functions and zero `dynamic` types.
 */
@BlokInternal
object WasmDomAdapter : AbstractWebDomAdapter() {

    override fun atomicMoveOrInsert(parent: Element, child: Node, reference: Node?) {
        if (child === reference) return
        val isConnectedToSameParent = child.parentNode === parent
        if (isConnectedToSameParent && jsHasMoveBefore()) {
            jsMoveBefore(parent, child, reference)
        } else {
            parent.insertBefore(child, reference)
        }
    }

    override fun runWithViewTransition(
        enabled: Boolean,
        focusAfterId: String?,
        domMutate: () -> Unit,
    ) {
        if (!enabled || !jsSupportsViewTransition()) {
            domMutate()
            routeFocus(focusAfterId)
            return
        }
        if (focusAfterId == null) {
            jsStartViewTransitionNoFocus(domMutate)
        } else {
            jsStartViewTransition(domMutate) {
                routeFocus(focusAfterId)
            }
        }
    }

    override fun hasNativeClosedBy(): Boolean = jsHasNativeClosedBy()

    override fun hasNativeInvokers(): Boolean = jsHasNativeInvokers()

    override fun hasNativePopover(): Boolean = jsHasNativePopover()

    override fun nativeTogglePopover(target: HTMLElement) {
        jsTogglePopover(target)
    }

    override fun nativeShowPopover(target: HTMLElement) {
        jsShowPopover(target)
    }

    override fun nativeHidePopover(target: HTMLElement) {
        jsHidePopover(target)
    }

    override fun extractMessageText(event: MessageEvent): String? = jsExtractStringOrNull(event.data)

    override fun extractFilesFromInput(input: HTMLInputElement): List<SelectedFileMeta> {
        val len = jsInputFilesLength(input)
        return buildList(len) {
            for (i in 0 until len) {
                add(
                    SelectedFileMeta(
                        name = jsInputFileName(input, i),
                        mimeType = jsInputFileType(input, i),
                        sizeBytes = jsInputFileSize(input, i).toLong(),
                    ),
                )
            }
        }
    }

    override fun extractFilesFromDropEvent(event: Event): List<SelectedFileMeta> {
        val len = jsDropFilesLength(event)
        return buildList(len) {
            for (i in 0 until len) {
                add(
                    SelectedFileMeta(
                        name = jsDropFileName(event, i),
                        mimeType = jsDropFileType(event, i),
                        sizeBytes = jsDropFileSize(event, i).toLong(),
                    ),
                )
            }
        }
    }

    override fun installWindowAgentApi(api: WindowAgentApiCallbacks) {
        jsInstallWindowAgentApi(
            sessionId = api.sessionId,
            snapshotJson = api.snapshotJson,
            explainJson = api.explainJson,
            dispatchJson = api.dispatchJson,
            clickNodeJson = api.clickNodeJson,
            inputNodeJson = api.inputNodeJson,
            simulateJson = api.simulateJson,
            timeTravelJson = api.timeTravelJson,
            runChaosJson = api.runChaosJson,
            toggleHud = api.toggleHud,
        )
    }

    override fun generateSessionId(): String {
        if (jsHasCryptoRandomUuid()) {
            return "tab-${jsCryptoRandomUuid().take(12)}"
        }
        val now = jsDateNow().toLong()
        val rand = Random.nextInt(100000, 999999)
        return "tab-$now-$rand"
    }

    override fun getQueryParam(search: String, name: String): String? = jsGetQueryParam(search, name)

    override fun encodeUriComponent(value: String): String = jsEncodeUriComponent(value)

    override fun readRootFontSizePx(): Double = jsRootFontSizePx()

    override fun watchMediaQuery(query: String, onChange: (Boolean) -> Unit): () -> Unit {
        if (!jsHasMatchMedia()) return {}
        val mql = jsMatchMedia(query) ?: return {}
        onChange(jsMediaQueryMatches(mql))
        val listener = jsAddMediaQueryListener(mql, onChange)
        var disposed = false
        return {
            if (!disposed) {
                disposed = true
                jsRemoveMediaQueryListener(mql, listener)
            }
        }
    }

    override fun readViewportSizeRem(): Pair<Double, Double> {
        val rootPx = jsRootFontSizePx()
        val widthPx = jsWindowInnerWidth()
        val heightPx = jsWindowInnerHeight()
        return (widthPx / rootPx) to (heightPx / rootPx)
    }

    override fun watchViewportResize(onResize: (widthRem: Double, heightRem: Double) -> Unit): () -> Unit {
        val listener = jsAddWindowResizeListener {
            val (wRem, hRem) = readViewportSizeRem()
            onResize(wRem, hRem)
        } ?: return {}
        var disposed = false
        return {
            if (!disposed) {
                disposed = true
                jsRemoveWindowResizeListener(listener)
            }
        }
    }

    private var nextCustomElementInstanceId: Int = 0
    private val customElementDisposers = mutableMapOf<Int, () -> Unit>()

    override fun scheduleTimeout(delayMs: Int, callback: () -> Unit) {
        jsSetTimeout(callback, delayMs)
    }

    override fun createSvgElement(tag: String): DomElement =
        WebDomElement(document.createElementNS("http://www.w3.org/2000/svg", tag))

    override fun setInnerHtml(el: DomElement, html: String) {
        val node = el.asNode() ?: return
        jsSetInnerHtml(node, html)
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
        val node = el.asNode() ?: return
        jsSetStyleProperty(node, name, value)
    }

    override fun removeStyleProperty(el: DomElement, name: String) {
        val node = el.asNode() ?: return
        jsRemoveStyleProperty(node, name)
    }

    override fun showModal(dialog: DomElement) {
        val node = dialog.asNode() ?: return
        jsShowModal(node)
    }

    override fun closeDialog(dialog: DomElement) {
        val node = dialog.asNode() ?: return
        jsCloseDialog(node)
    }

    override fun attachOpenShadowRoot(host: DomElement, adoptedCss: String?): DomElement {
        val hostNode = host.asNode() ?: error("DomElement is not a DOM Node")
        return WebDomElement(jsAttachOpenShadowRoot(hostNode, adoptedCss))
    }

    override fun defineCustomElement(
        tagName: String,
        formAssociated: Boolean,
        onConnect: (DomElement, CustomElementHandle) -> (() -> Unit),
    ) {
        jsDefineCustomElement(
            tagName = tagName,
            formAssociated = formAssociated,
            nextId = { ++nextCustomElementInstanceId },
            onConnect = { el, internals, id ->
                val disposer = onConnect(WebDomElement(el), WasmCustomElementHandle(internals))
                customElementDisposers[id] = disposer
            },
            onDisconnect = { id ->
                customElementDisposers.remove(id)?.invoke()
            },
        )
    }
}
