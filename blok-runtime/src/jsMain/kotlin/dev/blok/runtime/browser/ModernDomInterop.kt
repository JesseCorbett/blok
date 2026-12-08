package dev.blok.runtime.browser

import kotlinx.browser.document
import org.w3c.dom.Element
import org.w3c.dom.HTMLButtonElement
import org.w3c.dom.HTMLDialogElement
import org.w3c.dom.HTMLElement
import org.w3c.dom.Node
import org.w3c.dom.events.MouseEvent

/**
 * Modern Web Platform interop helpers implementing Modern Web Guidance:
 * - Atomic state-preserving DOM movement via `Element.moveBefore()` with `insertBefore` fallback
 * - Same-document View Transitions (`document.startViewTransition`) with focus routing
 * - Native `<dialog closedby="any">` light-dismiss with `getBoundingClientRect()` fallback
 * - Native Invoker Commands (`commandfor` / `command`) & Popover with feature-detected fallback
 */
object ModernDomInterop {

    fun atomicMoveOrInsert(parent: Element, child: Node, reference: Node?) {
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

    fun runWithViewTransition(
        enabled: Boolean,
        focusAfterId: String? = null,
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

    private fun routeFocus(focusAfterId: String?) {
        if (focusAfterId == null) return
        val el = document.getElementById(focusAfterId) as? HTMLElement ?: return
        el.focus()
    }

    fun wireDialogLightDismissFallback(dialog: HTMLDialogElement) {
        dialog.setAttribute("closedby", "any")
        val hasNativeClosedBy: Boolean = js("'closedBy' in HTMLDialogElement.prototype") as Boolean
        if (!hasNativeClosedBy) {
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

    fun wireInvokerCommandFallback(
        button: HTMLButtonElement,
        targetId: String,
        command: String,
    ) {
        button.setAttribute("commandfor", targetId)
        button.setAttribute("command", command)
        val hasNativeInvokers: Boolean = js("'commandForElement' in HTMLButtonElement.prototype") as Boolean
        if (!hasNativeInvokers) {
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
        val hasNativePopover: Boolean = js("Object.hasOwn(HTMLElement.prototype, 'popover')") as Boolean
        if (hasNativePopover) {
            val dyn: dynamic = target
            dyn.togglePopover()
            val isOpen = target.matches(":popover-open")
            invoker.setAttribute("aria-expanded", isOpen.toString())
        } else {
            val isOpen = target.classList.toggle(":popover-open")
            invoker.setAttribute("aria-expanded", isOpen.toString())
        }
    }

    private fun showPopoverFallback(target: HTMLElement, invoker: HTMLButtonElement) {
        val hasNativePopover: Boolean = js("Object.hasOwn(HTMLElement.prototype, 'popover')") as Boolean
        if (hasNativePopover) {
            val dyn: dynamic = target
            dyn.showPopover()
        } else {
            target.classList.add(":popover-open")
        }
        invoker.setAttribute("aria-expanded", "true")
    }

    private fun hidePopoverFallback(target: HTMLElement, invoker: HTMLButtonElement) {
        val hasNativePopover: Boolean = js("Object.hasOwn(HTMLElement.prototype, 'popover')") as Boolean
        if (hasNativePopover) {
            val dyn: dynamic = target
            dyn.hidePopover()
        } else {
            target.classList.remove(":popover-open")
        }
        invoker.setAttribute("aria-expanded", "false")
    }
}
