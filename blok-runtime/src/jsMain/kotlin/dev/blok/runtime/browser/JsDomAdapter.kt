package dev.blok.runtime.browser

import dev.blok.runtime.dom.WindowAgentApiCallbacks
import kotlinx.browser.document
import kotlinx.browser.window
import org.w3c.dom.Element
import org.w3c.dom.HTMLElement
import org.w3c.dom.MessageEvent
import org.w3c.dom.Node
import kotlin.random.Random

actual fun platformDomAdapter(): BrowserDomAdapter = JsDomAdapter

/**
 * Kotlin/JS implementation of [BrowserDomAdapter] using dynamic interop for modern Web APIs
 * (`Element.moveBefore`, `document.startViewTransition`, `<dialog closedby>`, `[commandfor]`,
 * and `window.__BLOK_AGENT__`).
 */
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

    override fun hasNativePopover(): Boolean = js("Object.hasOwn(HTMLElement.prototype, 'popover')") as Boolean

    override fun nativeTogglePopover(target: HTMLElement) {
        val dyn: dynamic = target
        dyn.togglePopover()
    }

    override fun nativeShowPopover(target: HTMLElement) {
        val dyn: dynamic = target
        dyn.showPopover()
    }

    override fun nativeHidePopover(target: HTMLElement) {
        val dyn: dynamic = target
        dyn.hidePopover()
    }

    override fun extractMessageText(event: MessageEvent): String? = event.data as? String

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

    override fun scheduleTimeout(delayMs: Int, callback: () -> Unit) {
        window.setTimeout({
            callback()
            null
        }, delayMs)
    }
}
