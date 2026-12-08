package dev.blok.topology

import dev.blok.chronicle.NodeId
import dev.blok.chronicle.Signal
import dev.blok.contract.BlokContract
import dev.blok.contract.HandleId
import dev.blok.contract.ProjectionId
import dev.blok.style.StyleModifier
import dev.blok.style.ThemeMode
import kotlinx.serialization.Serializable

/**
 * Container layout hint for [KeyedListNode] reconciliation containers.
 */
@Serializable
enum class LayoutKind {
    Stack,
    Row,
    SplitGrid,
    AutoCardSubgrid,
}

/**
 * Minimal semantic UI intermediate representation (IR) in `:blok-core`.
 *
 * UI building blocks live in `:blok-primitives`, `:blok-components`, `:blok-kotlinx-html`, and
 * `:blok-markup` and compile down to this 7-node sealed hierarchy so `SurgicalDomMount`,
 * `HtmlRenderer`, and `SemanticAuditor` operate uniformly across all projections and targets.
 */
sealed interface SemanticNode {
    val id: NodeId
}

/**
 * Root document node produced by a projection on [TopologyScope].
 */
data class DocumentRootNode(
    override val id: NodeId,
    val title: Signal<String>,
    val themeMode: Signal<ThemeMode>,
    val children: List<SemanticNode> = emptyList(),
    val contract: BlokContract? = null,
    val projectionId: ProjectionId = ProjectionId.Default,
    val boundHandles: Map<HandleId, List<NodeId>> = emptyMap(),
) : SemanticNode

/**
 * Keyed reactive collection node reconciled in O(1) per item using `Element.moveBefore()`.
 */
data class KeyedListNode<T>(
    override val id: NodeId,
    val items: Signal<List<T>>,
    val keyOf: (T) -> String,
    val layout: LayoutKind = LayoutKind.Stack,
    val emptyMessage: String = "No matching items.",
    val renderItem: (key: String, itemSignal: Signal<T>) -> SemanticNode,
) : SemanticNode

/**
 * Reactive conditional branch node. When [keepAlive] is `false` (default), child bindings are
 * lazily mounted only while [condition] is `true` and disposed when it flips to `false`.
 */
data class ConditionalNode(
    override val id: NodeId,
    val condition: Signal<Boolean>,
    val content: List<SemanticNode>,
    val keepAlive: Boolean = false,
) : SemanticNode

/**
 * Escape hatch for custom visualizations, canvases, or third-party widgets adhering to an
 * auditable [SemanticIslandManifest] accessibility contract and configurable [IslandIsolation].
 */
data class SemanticIslandNode<Props>(
    override val id: NodeId,
    val manifest: SemanticIslandManifest,
    val props: Signal<Props>,
    val summaryText: Signal<String>,
    val children: List<SemanticNode> = emptyList(),
    val modifier: StyleModifier = StyleModifier.Empty,
    val isolation: IslandIsolation = IslandIsolation.Shadow,
) : SemanticNode
