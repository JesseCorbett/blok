package dev.blok.topology

import dev.blok.BlokInternal
import dev.blok.chronicle.NodeId
import dev.blok.chronicle.Signal
import dev.blok.contract.BlokContract
import dev.blok.contract.HandleId
import dev.blok.contract.ProjectionId
import dev.blok.style.StyleModifier
import dev.blok.style.ThemeMode
import kotlinx.serialization.Serializable

/**
 * Container layout hint for keyed collection reconciliation containers (`TopologyScope.keyedList`
 * and `:blok-primitives` `keyed`).
 */
@Serializable
sealed interface LayoutKind {
    /** Vertical single-column flex stack (`.blok-stack`). */
    @Serializable
    data object Stack : LayoutKind

    /** Wrapping horizontal flex row (`.blok-row`). */
    @Serializable
    data object Row : LayoutKind

    /** Responsive auto-fit CSS Grid (`.blok-split-grid`). */
    @Serializable
    data object SplitGrid : LayoutKind

    /** Auto-fill card grid with CSS `subgrid` row alignment (`.blok-card-subgrid-host`). */
    @Serializable
    data object AutoCardSubgrid : LayoutKind

    /**
     * Fixed-count equal-width CSS Grid (`grid-template-columns: repeat(count, minmax(0, 1fr))`).
     *
     * @property count Number of equal-width columns (`>= 1`).
     * @throws IllegalArgumentException if [count] is `< 1`.
     */
    @Serializable
    data class Columns(val count: Int) : LayoutKind {
        init {
            require(count >= 1) { "LayoutKind.Columns.count must be >= 1, got $count" }
        }
    }
}

/**
 * Minimal semantic UI intermediate representation (IR) in `:blok-core`.
 *
 * UI building blocks live in `:blok-primitives`, `:blok-components`, `:blok-kotlinx-html`, and
 * `:blok-markup` and compile down to this 7-node sealed hierarchy so `SurgicalDomMount`,
 * `HtmlRenderer`, and `SemanticAuditor` operate uniformly across all projections and targets.
 */
sealed interface SemanticNode {
    /**
     * Stable hierarchical identifier uniquely addressing this node within a rendered topology.
     */
    val id: NodeId
}

/**
 * Internal audit record describing a nested [BlokContract] scope mounted inside a parent
 * document (for example via `mountSubBlok`) so [dev.blok.spec.SemanticAuditor] can enforce
 * bijective handle accounting and `contract.unregistered-interactive` within that subtree.
 *
 * @property scopeId Stable identifier of the mounted child scope.
 * @property contract The nested [BlokContract] governing the mounted subtree.
 * @property boundHandles Map from each bound [HandleId] to the list of [NodeId]s wired to it within this scope.
 * @property rootNodeIds Top-level [NodeId]s emitted by this mounted scope; entering any of them
 *   activates [contract] during auditing.
 * @property nestedScopes Recursively mounted child contract scopes inside this scope.
 */
@BlokInternal
data class MountedContractScope(
    val scopeId: String,
    val contract: BlokContract,
    val boundHandles: Map<HandleId, List<NodeId>>,
    val rootNodeIds: Set<NodeId>,
    val nestedScopes: List<MountedContractScope> = emptyList(),
)

/**
 * Internal audit result returned when rendering a single item of a contracted [KeyedListNode],
 * pairing the rendered item subtree with its scoped `ItemC` [BlokContract] and bound-handle table.
 *
 * @property rootNode Root [SemanticNode] rendered for the keyed item.
 * @property itemContract Per-item [BlokContract] instance created for this item.
 * @property boundHandles Bound handles recorded while building this item's subtree.
 * @property mountedScopes Any nested [MountedContractScope]s mounted inside this item's subtree.
 */
@BlokInternal
data class KeyedItemAuditResult(
    val rootNode: SemanticNode,
    val itemContract: BlokContract,
    val boundHandles: Map<HandleId, List<NodeId>>,
    val mountedScopes: List<MountedContractScope> = emptyList(),
)

/**
 * Root document node produced by a projection on [TopologyScope].
 *
 * Holds the top-level document metadata, rendered child tree, optional [BlokContract],
 * [ProjectionId], the map of bound contract handles, and any nested [MountedContractScope]s
 * audited for bijective completeness by [dev.blok.spec.SemanticAuditor].
 *
 * @property id Stable root [NodeId] for this document.
 * @property title Reactive document `<title>` signal.
 * @property themeMode Reactive [ThemeMode] controlling `data-blok-theme` (`dark` / `light`).
 * @property children Top-level [SemanticNode]s rendered inside the document body/root.
 * @property contract Optional [BlokContract] governing this projection's interactive handles.
 * @property projectionId Identifier of the projection that produced this document (e.g., desktop vs. mobile).
 * @property boundHandles Map from each bound [HandleId] to the list of [NodeId]s wired to it.
 * @property mountedContractScopes Nested [MountedContractScope]s registered by mounted SubBloks.
 * @property fullBleedShell When `true`, renderers omit the default `.blok-main` wrapper and
 *   auto-prepended `<h1 id="blok-main-heading">`, rendering a full-bleed `<div class="blok-root">`.
 */
data class DocumentRootNode @BlokInternal constructor(
    override val id: NodeId,
    val title: Signal<String>,
    val themeMode: Signal<ThemeMode>,
    val children: List<SemanticNode> = emptyList(),
    val contract: BlokContract? = null,
    val projectionId: ProjectionId = ProjectionId.Default,
    val boundHandles: Map<HandleId, List<NodeId>> = emptyMap(),
    @property:BlokInternal
    val mountedContractScopes: List<MountedContractScope> = emptyList(),
    val fullBleedShell: Boolean = false,
) : SemanticNode

/**
 * Keyed reactive collection IR node reconciled in O(1) per item using `Element.moveBefore()` to
 * preserve DOM identity, focus, scroll state, and CSS transitions across reorders.
 *
 * @param T Element type contained in [items].
 * @property id Stable [NodeId] for the keyed collection container.
 * @property items Reactive signal emitting the ordered list of domain items.
 * @property keyOf Pure key extractor producing a unique, stable string key per item.
 * @property layout [LayoutKind] CSS container layout applied to the list wrapper.
 * @property emptyMessage Accessible fallback text displayed when [items] is empty.
 * @property renderItem Factory building a single child [SemanticNode] for a stable item key and
 *   its reactive per-item [Signal].
 * @property boundHandleId Optional [HandleId] of the [dev.blok.contract.ListHandle] bound by this list.
 * @property itemContractAudit Optional audit factory producing the scoped [KeyedItemAuditResult]
 *   so [dev.blok.spec.SemanticAuditor] can verify per-item `ItemC` bijection.
 * @property containerTag HTML tag emitted for the keyed list host element (defaults to `"div"`;
 *   table row collections use `"tbody"` so keyed `<tr>` items render directly inside `<tbody>`).
 * @property emptyColSpan Optional `colspan` used for the empty-state fallback `<td colspan="...">`
 *   when [containerTag] is `"tbody"` (defaults to `999` when omitted).
 * @property viewTransition Whether item additions, removals, and reorders participate in CSS
 *   View Transitions (`document.startViewTransition`) when supported and motion is allowed.
 * @property layoutSignal Optional reactive [Signal] of [LayoutKind] overriding [layout] dynamically
 *   (for example, toggling between `LayoutKind.Stack` and `LayoutKind.Columns(2)` without remounting items).
 * @property suppressEmptyText When `true`, omits the default empty-state `<p class="blok-subtitle">`
 *   / `<tr class="blok-empty-row">` fallback element so callers can supply custom empty-state UI.
 * @property modifier Token-governed [StyleModifier] applied to the list container element.
 */
@BlokInternal
data class KeyedListNode<T>(
    override val id: NodeId,
    val items: Signal<List<T>>,
    val keyOf: (T) -> String,
    val layout: LayoutKind = LayoutKind.Stack,
    val emptyMessage: String = "No matching items.",
    val renderItem: (key: String, itemSignal: Signal<T>) -> SemanticNode,
    val boundHandleId: HandleId? = null,
    val itemContractAudit: ((key: String, itemSignal: Signal<T>) -> KeyedItemAuditResult)? = null,
    val containerTag: String = "div",
    val emptyColSpan: Int? = null,
    val viewTransition: Boolean = false,
    val layoutSignal: Signal<LayoutKind>? = null,
    val suppressEmptyText: Boolean = false,
    val modifier: StyleModifier = StyleModifier.Empty,
) : SemanticNode

/**
 * Reactive conditional branch IR node. When [keepAlive] is `false` (default), child bindings are
 * lazily mounted only while [condition] is `true` and disposed when it flips to `false`; when
 * `true`, the subtree stays mounted and is toggled via the HTML `hidden` attribute.
 *
 * @property id Stable [NodeId] for the conditional host container.
 * @property condition Reactive boolean signal controlling branch visibility/lifecycle.
 * @property content Child [SemanticNode]s rendered while [condition] is `true`.
 * @property keepAlive Whether to keep child DOM nodes and subscriptions alive while hidden.
 * @property viewTransition Whether branch toggles participate in CSS View Transitions when supported.
 * @property flat When `true`, emits `class="blok-contents"` (`display: contents`) instead of
 *   `class="blok-stack"` so conditional children participate directly in parent flex/grid layouts.
 */
@BlokInternal
data class ConditionalNode(
    override val id: NodeId,
    val condition: Signal<Boolean>,
    val content: List<SemanticNode>,
    val keepAlive: Boolean = false,
    val viewTransition: Boolean = false,
    val flat: Boolean = false,
) : SemanticNode

/**
 * Escape hatch IR node for custom visualizations, canvases, or third-party widgets adhering to an
 * auditable [SemanticIslandManifest] accessibility contract and configurable [IslandIsolation].
 *
 * Construct instances via [TopologyScope.island].
 *
 * @param Props Typed reactive payload passed to the platform island renderer.
 * @property id Stable [NodeId] for the island host element.
 * @property manifest Auditable [SemanticIslandManifest] declaring role, name, keyboard model, and target size.
 * @property props Reactive [Signal] delivering typed props to the island's [IslandMountHandle.patch].
 * @property summaryText Reactive accessible/SSR fallback text describing the island's current state.
 * @property children Optional semantic slot children projected into the island host.
 * @property modifier Token-governed [StyleModifier] applied to the island host container.
 * @property isolation [IslandIsolation] mode selecting Shadow DOM or Light DOM encapsulation.
 * @property dynamicModifier Optional reactive [Signal] of [StyleModifier] layered on top of [modifier].
 */
data class SemanticIslandNode<Props> @BlokInternal constructor(
    override val id: NodeId,
    val manifest: SemanticIslandManifest,
    val props: Signal<Props>,
    val summaryText: Signal<String>,
    val children: List<SemanticNode> = emptyList(),
    val modifier: StyleModifier = StyleModifier.Empty,
    val isolation: IslandIsolation = IslandIsolation.Shadow,
    val dynamicModifier: Signal<StyleModifier>? = null,
) : SemanticNode
