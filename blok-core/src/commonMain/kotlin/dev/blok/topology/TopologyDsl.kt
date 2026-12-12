package dev.blok.topology

import dev.blok.BlokInternal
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
import dev.blok.style.MediaSignals
import dev.blok.style.StyleModifier
import dev.blok.style.SurfaceContext
import dev.blok.style.SurfaceTone
import dev.blok.style.ThemeMode
import dev.blok.style.ThemeSpec
import dev.blok.style.contextFor

/**
 * Kotlin DSL marker preventing accidental implicit receiver leakage across nested
 * [TopologyScope] projection blocks.
 */
@DslMarker
annotation class BlokTopologyDsl

/**
 * Internal runtime hook connecting guarded interactive controls to the [Chronicle.dryRun] engine
 * so actions receive an automatic reactive `SimulatedGuard` without duplicating domain guard logic.
 *
 * @param I Domain intent type accepted by the enclosing `BlokDefinition`.
 */
@BlokInternal
interface IntentGuardFactory<I : Any> {
    /**
     * Backing MVCC [Chronicle] against which speculative dry-run simulations are executed.
     */
    val chronicle: Chronicle

    /**
     * Creates a reactive [Computed] [SimulationVerdict] evaluating whether dispatching the intent
     * returned by [produceIntent] would succeed against all registered domain invariants.
     *
     * @param nodeId Stable identifier of the interactive node requesting the guard.
     * @param produceIntent Zero-argument factory returning the candidate intent to dry-run.
     * @return Reactive [Computed] emitting the latest [SimulationVerdict].
     */
    fun guardFor(nodeId: String, produceIntent: () -> I): Computed<SimulationVerdict>
}

/**
 * Topology construction scope carrying the resolved [SurfaceContext], optional [BlokContract],
 * [ProjectionId], optional [IntentGuardFactory], and bound handle registry for any projection
 * (`:blok-primitives`, `:blok-components`, `:blok-kotlinx-html`, or `:blok-markup`).
 *
 * Projection lambdas receive a `TopologyScope` receiver and compose UI declaratively using
 * `:blok-primitives`, `:blok-components`, [whenTrue], [keyedList], and [island].
 *
 * @property id Stable root identifier for this topology scope.
 * @property theme Active [BlokTheme] supplying OKLCH palettes and contrast contexts.
 * @property contract Optional [BlokContract] whose declared handles are tracked for bijective auditing.
 * @property projectionId Identifier of the active projection (e.g., desktop, mobile, or default).
 * @property title Reactive document title signal propagated to the resulting [DocumentRootNode].
 * @property themeMode Reactive [ThemeMode] signal controlling light/dark palette selection.
 * @param initialSurfaceContext Starting OKLCH [SurfaceContext] inherited by child nodes.
 * @property guardFactory Internal [IntentGuardFactory] wiring `SimulatedGuard` dry-runs when
 *   instantiated by a `BlokDefinition`.
 * @property sharedBoundHandles Shared mutable registry accumulating [HandleId]-to-[NodeId] bindings
 *   across parent and nested child scopes for bijective contract verification.
 * @property sharedMountedContractScopes Shared mutable list accumulating nested
 *   [MountedContractScope]s emitted by mounted SubBloks across child scopes.
 * @property media Reactive [MediaSignals] exposing viewport breakpoints, media queries, and
 *   accessibility media preferences inside topologies.
 * @property fullBleedShell When `true`, propagates full-bleed shell mode into the built [DocumentRootNode].
 */
@BlokTopologyDsl
open class TopologyScope @BlokInternal constructor(
    val id: String = "doc",
    val theme: BlokTheme = ThemeSpec.synthesize(),
    val contract: BlokContract? = null,
    val projectionId: ProjectionId = ProjectionId.Default,
    val title: Signal<String> = constSignal(id),
    val themeMode: Signal<ThemeMode> = constSignal(ThemeMode.Dark),
    initialSurfaceContext: SurfaceContext = theme.contextFor(SurfaceTone.Canvas, mode = themeMode.currentUntracked()),
    initialSurfaceContextSignal: Signal<SurfaceContext> = constSignal(initialSurfaceContext),
    @property:BlokInternal
    internal val guardFactory: IntentGuardFactory<*>? = null,
    protected val sharedBoundHandles: MutableMap<HandleId, MutableList<NodeId>> = linkedMapOf(),
    protected val sharedMountedContractScopes: MutableList<MountedContractScope> = mutableListOf(),
    val media: MediaSignals = MediaSignals.detached(theme.breakpoints),
    val fullBleedShell: Boolean = false,
) {
    /**
     * Currently active OKLCH [SurfaceContext] pushed by enclosing surface containers and attached
     * to newly emitted IR nodes for headless contrast auditing.
     */
    @BlokInternal
    var surfaceContext: SurfaceContext = initialSurfaceContext

    /**
     * Reactive [Signal] tracking the active OKLCH [SurfaceContext] when enclosing surfaces or theme
     * modes are dynamic.
     */
    @BlokInternal
    var surfaceContextSignal: Signal<SurfaceContext> = initialSurfaceContextSignal

    /**
     * Ordered list of child [SemanticNode]s accumulated within this scope.
     */
    protected val scopeNodes: MutableList<SemanticNode> = mutableListOf()

    /**
     * Appends a compiled [SemanticNode] to this scope's child list.
     *
     * @param node Semantic IR node emitted by a primitive, markup compiler, or control-flow helper.
     */
    @BlokInternal
    open fun addNode(node: SemanticNode) {
        scopeNodes.add(node)
    }

    /**
     * Records that the interactive node [nodeId] satisfies contract handle [handleId] so
     * [dev.blok.spec.SemanticAuditor] can verify bijective UI-to-contract coverage.
     *
     * @param handleId Contract handle identifier bound by the control.
     * @param nodeId Stable [NodeId] of the interactive node wired to [handleId].
     */
    @BlokInternal
    fun recordBoundHandle(handleId: HandleId, nodeId: NodeId) {
        sharedBoundHandles.getOrPut(handleId) { mutableListOf() }.add(nodeId)
    }

    /**
     * Records a nested [MountedContractScope] (for example from a mounted SubBlok with its own
     * [BlokContract]) so [dev.blok.spec.SemanticAuditor] verifies both the child contract's
     * completeness and strict bijection inside its subtree.
     *
     * @param mountedScope Contract scope audit descriptor emitted by the mounted child.
     */
    @BlokInternal
    fun recordMountedContractScope(mountedScope: MountedContractScope) {
        sharedMountedContractScopes.add(mountedScope)
    }

    /**
     * Returns an immutable snapshot of all nested [MountedContractScope]s registered in this scope
     * and its child scopes.
     *
     * @return Immutable list of [MountedContractScope]s.
     */
    @BlokInternal
    fun mountedContractScopesSnapshot(): List<MountedContractScope> =
        sharedMountedContractScopes.toList()

    /**
     * Internal accessor exposing the enclosing [IntentGuardFactory] so cross-module primitives and
     * compilers (such as `:blok-primitives` `keyed` and `:blok-markup` `compileKeyed`) can propagate
     * automatic `SimulatedGuard` derivation into dynamically constructed per-item contracts.
     */
    @BlokInternal
    fun activeGuardFactory(): IntentGuardFactory<*>? = guardFactory

    /**
     * Requests a reactive [SimulationVerdict] guard from the enclosing [IntentGuardFactory]
     * (when running inside a [dev.blok.spec.BlokDefinition]), returning `null` in standalone
     * headless scopes without a guard factory.
     *
     * @param I Domain intent type produced by [produceIntent].
     * @param nodeId Stable identifier of the interactive control requesting the guard.
     * @param produceIntent Factory producing the intent to simulate via [Chronicle.dryRun].
     * @return Reactive [Computed] [SimulationVerdict], or `null` when no [guardFactory] is attached.
     */
    @BlokInternal
    @Suppress("UNCHECKED_CAST")
    fun <I : Any> guardFor(nodeId: String, produceIntent: () -> I): Computed<SimulationVerdict>? {
        val factory = guardFactory as? IntentGuardFactory<I> ?: return null
        return factory.guardFor(nodeId, produceIntent)
    }

    /**
     * Temporarily pushes [context] as the active [surfaceContext] for the duration of [block],
     * restoring the previous context on exit.
     *
     * @param T Return type of [block].
     * @param context Child OKLCH [SurfaceContext] to activate.
     * @param block Projection lambda executed under [context].
     * @return Result returned by [block].
     */
    @BlokInternal
    fun <T> withSurface(
        context: SurfaceContext,
        contextSignal: Signal<SurfaceContext> = constSignal(context),
        block: TopologyScope.() -> T,
    ): T {
        val previous = this.surfaceContext
        val previousSignal = this.surfaceContextSignal
        this.surfaceContext = context
        this.surfaceContextSignal = contextSignal
        return try {
            block()
        } finally {
            this.surfaceContext = previous
            this.surfaceContextSignal = previousSignal
        }
    }

    /**
     * Executes [block] inside a nested child [TopologyScope] sharing this scope's theme, contract,
     * guard factory, and bound-handle registry, returning the emitted child [SemanticNode]s.
     *
     * @param surfaceContext Starting [SurfaceContext] for the child scope; defaults to the current context.
     * @param surfaceContextSignal Reactive [Signal] of [SurfaceContext] propagated to children.
     * @param block Projection lambda populating the child scope.
     * @return Immutable list of [SemanticNode]s emitted by [block].
     */
    @BlokInternal
    fun buildChildNodes(
        surfaceContext: SurfaceContext = this.surfaceContext,
        surfaceContextSignal: Signal<SurfaceContext> = if (surfaceContext === this.surfaceContext) this.surfaceContextSignal else constSignal(surfaceContext),
        block: TopologyScope.() -> Unit,
    ): List<SemanticNode> = buildChildNodesWithResult(surfaceContext, surfaceContextSignal, block).first

    /**
     * Executes [block] inside a nested child [TopologyScope] sharing this scope's theme, contract,
     * guard factory, and bound-handle registry, returning both the emitted child [SemanticNode]s and
     * the value returned by [block].
     *
     * @param R Result type returned by [block].
     * @param surfaceContext Starting [SurfaceContext] for the child scope; defaults to the current context.
     * @param surfaceContextSignal Reactive [Signal] of [SurfaceContext] propagated to children.
     * @param block Projection lambda populating the child scope and returning [R].
     * @return Pair of emitted [SemanticNode]s and the result [R] produced by [block].
     */
    @BlokInternal
    fun <R> buildChildNodesWithResult(
        surfaceContext: SurfaceContext = this.surfaceContext,
        surfaceContextSignal: Signal<SurfaceContext> = if (surfaceContext === this.surfaceContext) this.surfaceContextSignal else constSignal(surfaceContext),
        block: TopologyScope.() -> R,
    ): Pair<List<SemanticNode>, R> {
        val childScope = TopologyScope(
            id = "$id.child",
            theme = theme,
            contract = contract,
            projectionId = projectionId,
            title = title,
            themeMode = themeMode,
            initialSurfaceContext = surfaceContext,
            initialSurfaceContextSignal = surfaceContextSignal,
            guardFactory = guardFactory,
            sharedBoundHandles = sharedBoundHandles,
            sharedMountedContractScopes = sharedMountedContractScopes,
            media = media,
            fullBleedShell = fullBleedShell,
        )
        val result = childScope.block()
        return childScope.scopeNodes.toList() to result
    }

    /**
     * Declares a reactive conditional subtree mounted whenever [condition] evaluates to `true`.
     *
     * @param R Result type returned by [block].
     * @param id Stable node identifier for the conditional container.
     * @param condition Reactive boolean [Signal] governing visibility and lifecycle.
     * @param keepAlive When `false` (default), child DOM nodes and subscriptions are lazily mounted
     *   and disposed on toggle; when `true`, they stay mounted and are hidden via `[hidden]`.
     * @param viewTransition Whether toggling this branch wraps DOM updates in a CSS View Transition.
     * @param flat When `true`, renders the conditional host with `display: contents` (`.blok-contents`)
     *   instead of `.blok-stack` so children participate directly in parent flex/grid layouts.
     * @param block Projection lambda building the conditional subtree.
     * @return Result returned by [block].
     */
    @OptIn(BlokInternal::class)
    fun <R> whenTrue(
        id: String,
        condition: Signal<Boolean>,
        keepAlive: Boolean = false,
        viewTransition: Boolean = false,
        flat: Boolean = false,
        block: TopologyScope.() -> R,
    ): R {
        val (children, result) = buildChildNodesWithResult(
            surfaceContext = this.surfaceContext,
            surfaceContextSignal = this.surfaceContextSignal,
            block = block,
        )
        addNode(
            ConditionalNode(
                id = NodeId(id),
                condition = condition,
                content = children,
                keepAlive = keepAlive,
                viewTransition = viewTransition,
                flat = flat,
            ),
        )
        return result
    }

    /**
     * Declares a keyed reactive collection reconciled via `Element.moveBefore()`, preserving DOM
     * identity, focus, and state across item reorders and updates.
     *
     * @param T Item type contained in [items].
     * @param id Stable node identifier for the list container.
     * @param items Reactive [Signal] emitting the ordered list of items.
     * @param keyOf Pure key extractor returning a unique, stable key string for each item.
     * @param layout Container [LayoutKind] CSS layout applied to the list wrapper.
     * @param emptyMessage Fallback message displayed when [items] is empty.
     * @param viewTransition Whether item additions, removals, and reorders use CSS View Transitions.
     * @param layoutSignal Optional reactive [Signal] of [LayoutKind] overriding [layout] dynamically.
     * @param suppressEmptyText When `true`, omits the default empty-state fallback element.
     * @param modifier Token-governed [StyleModifier] applied to the list container element.
     * @param renderItem Projection lambda rendering one item given its stable `key` and reactive `itemSignal`.
     */
    @OptIn(BlokInternal::class)
    fun <T> keyedList(
        id: String,
        items: Signal<List<T>>,
        keyOf: (T) -> String,
        layout: LayoutKind = LayoutKind.Stack,
        emptyMessage: String = "No matching items.",
        viewTransition: Boolean = false,
        layoutSignal: Signal<LayoutKind>? = null,
        suppressEmptyText: Boolean = false,
        modifier: StyleModifier = StyleModifier.Empty,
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
                viewTransition = viewTransition,
                layoutSignal = layoutSignal,
                suppressEmptyText = suppressEmptyText,
                modifier = modifier,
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
     * Declares an isolated third-party, WebGL/canvas, or custom DOM [SemanticIslandNode] governed
     * by an auditable [SemanticIslandManifest].
     *
     * Use only when `:blok-primitives`, `:blok-components`, and `:blok-kotlinx-html` are
     * genuinely insufficient.
     *
     * @param Props Typed reactive props payload delivered to the registered platform renderer.
     * @param id Stable node identifier for the island host container.
     * @param manifest Auditable [SemanticIslandManifest] declaring role, name, keyboard model, and density.
     * @param props Reactive [Signal] supplying props to the platform island's [IslandMountHandle.patch].
     * @param summaryText Reactive accessible/SSR summary describing the island's current state.
     * @param modifier Token-governed [StyleModifier] applied to the island host.
     * @param isolation [IslandIsolation] encapsulation boundary (defaults to [IslandIsolation.Shadow]).
     * @param slots Optional projection lambda supplying semantic slot children inside the island host.
     */
    @OptIn(BlokInternal::class)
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

    /**
     * Finalizes this scope into an immutable [DocumentRootNode] containing all emitted child nodes,
     * contract metadata, and a snapshot of bound contract handles.
     *
     * @param id Root document identifier; defaults to [TopologyScope.id].
     * @param title Reactive document title signal; defaults to [TopologyScope.title].
     * @param themeMode Reactive [ThemeMode] signal; defaults to [TopologyScope.themeMode].
     * @return Immutable [DocumentRootNode] ready for SSR, DOM mounting, or headless auditing.
     */
    @BlokInternal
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
            mountedContractScopes = mountedContractScopesSnapshot(),
            fullBleedShell = fullBleedShell,
        )
    }

    /**
     * Returns an immutable copy of all [HandleId]-to-[NodeId] bindings recorded during topology
     * construction across this scope and its child scopes.
     *
     * @return Snapshot map used by [DocumentRootNode.boundHandles] and [dev.blok.spec.SemanticAuditor].
     */
    @BlokInternal
    fun boundHandlesSnapshot(): Map<HandleId, List<NodeId>> =
        sharedBoundHandles.mapValues { (_, ids) -> ids.toList() }
}
