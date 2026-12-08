@file:OptIn(ExperimentalWasmJsInterop::class)

package dev.blok.runtime.browser

import dev.blok.runtime.dom.WindowAgentApiCallbacks
import org.w3c.dom.Element
import org.w3c.dom.HTMLElement
import org.w3c.dom.MessageEvent
import org.w3c.dom.Node
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.JsAny
import kotlin.js.js
import kotlin.random.Random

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
    js("Object.hasOwn(HTMLElement.prototype, 'popover')")

private fun jsTogglePopover(target: HTMLElement): Unit =
    js("target.togglePopover()")

private fun jsShowPopover(target: HTMLElement): Unit =
    js("target.showPopover()")

private fun jsHidePopover(target: HTMLElement): Unit =
    js("target.hidePopover()")

private fun jsExtractStringOrNull(value: JsAny?): String? =
    js("typeof value === 'string' ? value : null")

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

private fun jsSetTimeout(callback: () -> Unit, delayMs: Int) {
    js("setTimeout(function() { callback(); }, delayMs);")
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

    override fun scheduleTimeout(delayMs: Int, callback: () -> Unit) {
        jsSetTimeout(callback, delayMs)
    }
}
