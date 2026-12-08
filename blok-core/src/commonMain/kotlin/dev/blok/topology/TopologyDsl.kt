package dev.blok.topology

import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.Computed
import dev.blok.chronicle.NodeId
import dev.blok.chronicle.Signal
import dev.blok.chronicle.SimulationVerdict
import dev.blok.chronicle.constSignal
import dev.blok.contract.BlokContract
import dev.blok.contract.HandleId
import dev.blok.contract.ProjectionId
import dev.blok.style.BlokTheme
import dev.blok.style.StyleModifier
import dev.blok.style.SurfaceContext
import dev.blok.style.SurfaceTone
import dev.blok.style.ThemeMode
import dev.blok.style.ThemeSpec
import dev.blok.style.contextFor

@DslMarker
annotation class BlokTopologyDsl

/**
 * Runtime hook connecting guarded actions to the [Chronicle.dryRun] engine
 * so interactive triggers can receive an automatic reactive `SimulatedGuard`.
 */
interface IntentGuardFactory<I : Any> {
    val chronicle: Chronicle
    fun guardFor(nodeId: String, produceIntent: () -> I): Computed<SimulationVerdict>
}

/**
 * Topology construction scope carrying the resolved [SurfaceContext], optional [BlokContract],
 * [ProjectionId], optional [IntentGuardFactory], and bound handle registry for any projection
 * (`:blok-primitives`, `:blok-components`, `:blok-kotlinx-html`, or `:blok-markup`).
 */
@BlokTopologyDsl
open class TopologyScope(
    val id: String = "doc",
    val theme: BlokTheme = ThemeSpec.synthesize(),
    val contract: BlokContract? = null,
    val projectionId: ProjectionId = ProjectionId.Default,
    val title: Signal<String> = constSignal(id),
    val themeMode: Signal<ThemeMode> = constSignal(ThemeMode.Dark),
    initialSurfaceContext: SurfaceContext = theme.contextFor(SurfaceTone.Canvas),
    internal val guardFactory: IntentGuardFactory<*>? = null,
    protected val sharedBoundHandles: MutableMap<HandleId, MutableList<NodeId>> = linkedMapOf(),
) {
    var surfaceContext: SurfaceContext = initialSurfaceContext

    protected val scopeNodes: MutableList<SemanticNode> = mutableListOf()

    open fun addNode(node: SemanticNode) {
        scopeNodes.add(node)
    }

    fun recordBoundHandle(handleId: HandleId, nodeId: NodeId) {
        sharedBoundHandles.getOrPut(handleId) { mutableListOf() }.add(nodeId)
    }

    /**
     * Requests a reactive [SimulationVerdict] guard from the enclosing [IntentGuardFactory]
     * (when running inside a [dev.blok.spec.BlokDefinition]), returning `null` in standalone
     * headless scopes without a guard factory.
     */
    @Suppress("UNCHECKED_CAST")
    fun <I : Any> guardFor(nodeId: String, produceIntent: () -> I): Computed<SimulationVerdict>? {
        val factory = guardFactory as? IntentGuardFactory<I> ?: return null
        return factory.guardFor(nodeId, produceIntent)
    }

    fun <T> withSurface(context: SurfaceContext, block: TopologyScope.() -> T): T {
        val previous = this.surfaceContext
        this.surfaceContext = context
        return try {
            block()
        } finally {
            this.surfaceContext = previous
        }
    }

    fun buildChildNodes(
        surfaceContext: SurfaceContext = this.surfaceContext,
        block: TopologyScope.() -> Unit,
    ): List<SemanticNode> {
        val childScope = TopologyScope(
            id = "$id.child",
            theme = theme,
            contract = contract,
            projectionId = projectionId,
            title = title,
            themeMode = themeMode,
            initialSurfaceContext = surfaceContext,
            guardFactory = guardFactory,
            sharedBoundHandles = sharedBoundHandles,
        )
        childScope.block()
        return childScope.scopeNodes.toList()
    }

    /**
     * Declares a reactive conditional subtree.
     */
    fun whenTrue(
        id: String,
        condition: Signal<Boolean>,
        keepAlive: Boolean = false,
        block: TopologyScope.() -> Unit,
    ) {
        val children = buildChildNodes(surfaceContext = this.surfaceContext, block = block)
        addNode(
            ConditionalNode(
                id = NodeId(id),
                condition = condition,
                content = children,
                keepAlive = keepAlive,
            ),
        )
    }

    /**
     * Declares a keyed reactive collection reconciled via `Element.moveBefore()`.
     */
    fun <T> keyedList(
        id: String,
        items: Signal<List<T>>,
        keyOf: (T) -> String,
        layout: LayoutKind = LayoutKind.Stack,
        emptyMessage: String = "No matching items.",
        renderItem: TopologyScope.(key: String, itemSignal: Signal<T>) -> Unit,
    ) {
        val parentSurface = this.surfaceContext
        addNode(
            KeyedListNode(
                id = NodeId(id),
                items = items,
                keyOf = keyOf,
                layout = layout,
                emptyMessage = emptyMessage,
                renderItem = { key, itemSignal ->
                    val built = buildChildNodes(surfaceContext = parentSurface) {
                        renderItem(key, itemSignal)
                    }
                    when (built.size) {
                        1 -> built.first()
                        else -> PrimitiveElementNode(
                            id = NodeId("$id.item.$key"),
                            tag = "div",
                            staticAttrs = mapOf("data-blok-key" to key),
                            inlineStyles = mapOf(
                                "display" to "flex",
                                "flex-direction" to "column",
                                "min-inline-size" to "0",
                            ),
                            surfaceContext = parentSurface,
                            children = built,
                        )
                    }
                },
            ),
        )
    }

    /**
     * Declares an isolated third-party or canvas [SemanticIslandNode].
     */
    fun <Props> island(
        id: String,
        manifest: SemanticIslandManifest,
        props: Signal<Props>,
        summaryText: Signal<String>,
        modifier: StyleModifier = StyleModifier.Empty,
        isolation: IslandIsolation = IslandIsolation.Shadow,
        slots: TopologyScope.() -> Unit = {},
    ) {
        val slotChildren = buildChildNodes(surfaceContext = this.surfaceContext, block = slots)
        addNode(
            SemanticIslandNode(
                id = NodeId(id),
                manifest = manifest,
                props = props,
                summaryText = summaryText,
                children = slotChildren,
                modifier = modifier,
                isolation = isolation,
            ),
        )
    }

    open fun buildDocument(
        id: String = this.id,
        title: Signal<String> = this.title,
        themeMode: Signal<ThemeMode> = this.themeMode,
    ): DocumentRootNode {
        return DocumentRootNode(
            id = NodeId(id),
            title = title,
            themeMode = themeMode,
            children = scopeNodes.toList(),
            contract = contract,
            projectionId = projectionId,
            boundHandles = boundHandlesSnapshot(),
        )
    }

    fun boundHandlesSnapshot(): Map<HandleId, List<NodeId>> =
        sharedBoundHandles.mapValues { (_, ids) -> ids.toList() }
}
