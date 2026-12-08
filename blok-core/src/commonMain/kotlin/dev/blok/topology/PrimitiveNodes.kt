package dev.blok.topology

import dev.blok.chronicle.Computed
import dev.blok.chronicle.NodeId
import dev.blok.chronicle.Signal
import dev.blok.chronicle.SimulationVerdict
import dev.blok.contract.HandleId
import dev.blok.style.StyleModifier
import dev.blok.style.SurfaceContext

/**
 * Low-level semantic HTML primitive node emitted by `:blok-primitives` and audited
 * directly by [dev.blok.spec.SemanticAuditor].
 */
data class PrimitiveElementNode(
    override val id: NodeId,
    val tag: String,
    val role: String? = null,
    val classes: List<String> = emptyList(),
    val staticAttrs: Map<String, String> = emptyMap(),
    val dynamicAttrs: Map<String, Signal<String?>> = emptyMap(),
    val inlineStyles: Map<String, String> = emptyMap(),
    val dynamicStyles: Map<String, Signal<String?>> = emptyMap(),
    val text: Signal<String>? = null,
    val inputValue: Signal<String>? = null,
    val checked: Signal<Boolean>? = null,
    val disabled: Signal<Boolean>? = null,
    val open: Signal<Boolean>? = null,
    val guard: Computed<SimulationVerdict>? = null,
    val onClick: (() -> Any)? = null,
    val onInput: ((String) -> Any)? = null,
    val onChange: ((String) -> Any)? = null,
    val onClose: (() -> Any)? = null,
    val surfaceContext: SurfaceContext? = null,
    val boundHandleId: HandleId? = null,
    val interactive: Boolean = false,
    val accessibleLabel: String? = null,
    val modifier: StyleModifier = StyleModifier.Empty,
    val children: List<SemanticNode> = emptyList(),
) : SemanticNode

/**
 * Typed SVG shape descriptor rendered inside an [SvgNode].
 */
data class SvgShapeNode(
    val tag: String,
    val staticAttrs: Map<String, String> = emptyMap(),
    val dynamicAttrs: Map<String, Signal<String?>> = emptyMap(),
    val text: Signal<String>? = null,
    val children: List<SvgShapeNode> = emptyList(),
)

/**
 * Typed SVG container node carrying an explicit `viewBox`, optional accessible label,
 * and structured [SvgShapeNode] children.
 */
data class SvgNode(
    override val id: NodeId,
    val viewBox: String,
    val accessibleLabel: String? = null,
    val classes: List<String> = emptyList(),
    val inlineStyles: Map<String, String> = emptyMap(),
    val shapes: List<SvgShapeNode> = emptyList(),
    val surfaceContext: SurfaceContext? = null,
    val modifier: StyleModifier = StyleModifier.Empty,
    val children: List<SemanticNode> = emptyList(),
) : SemanticNode

/**
 * Surgical reactive binding attached to a `data-blok-slot` element inside a [RawHtmlNode].
 */
sealed interface RawHtmlBinding {
    val slotKey: String

    data class TextBinding(
        override val slotKey: String,
        val text: Signal<String>,
    ) : RawHtmlBinding

    data class AttrBinding(
        override val slotKey: String,
        val attrName: String,
        val value: Signal<String?>,
    ) : RawHtmlBinding

    data class ClassToggleBinding(
        override val slotKey: String,
        val className: String,
        val active: Signal<Boolean>,
    ) : RawHtmlBinding

    data class ActionBinding(
        override val slotKey: String,
        val handleId: HandleId? = null,
        val onTrigger: () -> Any,
        val enabled: Signal<Boolean>? = null,
    ) : RawHtmlBinding

    data class InputBinding(
        override val slotKey: String,
        val handleId: HandleId? = null,
        val value: Signal<String>,
        val onInput: (String) -> Any,
        val enabled: Signal<Boolean>? = null,
    ) : RawHtmlBinding

    data class ChoiceBinding<T>(
        override val slotKey: String,
        val handleId: HandleId? = null,
        val selected: Signal<T>,
        val value: T,
        val onSelect: (T) -> Any,
        val enabled: Signal<Boolean>? = null,
    ) : RawHtmlBinding
}

/**
 * Experimental raw HTML / kotlinx.html markup projection node with slot-targeted reactive
 * [RawHtmlBinding]s and contract handle tracking.
 */
data class RawHtmlNode(
    override val id: NodeId,
    val html: String,
    val bindings: List<RawHtmlBinding> = emptyList(),
    val surfaceContext: SurfaceContext? = null,
    val boundHandleIds: List<HandleId> = emptyList(),
    val classes: List<String> = emptyList(),
    val inlineStyles: Map<String, String> = emptyMap(),
    val modifier: StyleModifier = StyleModifier.Empty,
    val children: List<SemanticNode> = emptyList(),
) : SemanticNode
