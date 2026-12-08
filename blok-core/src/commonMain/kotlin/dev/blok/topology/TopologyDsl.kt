package dev.blok.topology

import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.NodeId
import dev.blok.chronicle.ReadScope
import dev.blok.chronicle.Signal
import dev.blok.chronicle.SimulationVerdict
import dev.blok.chronicle.WriteScope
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
import dev.blok.style.Tone
import dev.blok.style.contextFor

@DslMarker
annotation class BlokTopologyDsl

/**
 * Runtime hook connecting [ActionTriggerNode] DSL declarations to the [Chronicle.dryRun] engine
 * so every trigger receives an automatic reactive [SimulatedGuard].
 */
interface IntentGuardFactory<I : Any> {
    val chronicle: Chronicle
    fun guardFor(nodeId: String, produceIntent: () -> I): dev.blok.chronicle.Computed<SimulationVerdict>
}

/**
 * Base topology construction scope carrying the resolved [SurfaceContext], optional [BlokContract],
 * [ProjectionId], and bound handle registry for any projection (landmarks, primitives, or raw markup).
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
            sharedBoundHandles = sharedBoundHandles,
        )
        childScope.block()
        return childScope.scopeNodes.toList()
    }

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
            main = MainLandmarkNode(
                id = NodeId("landmark.main"),
                headingId = "blok-main-heading",
                title = title,
                children = scopeNodes.toList(),
            ),
            contract = contract,
            projectionId = projectionId,
            boundHandles = boundHandlesSnapshot(),
        )
    }

    fun boundHandlesSnapshot(): Map<HandleId, List<NodeId>> =
        sharedBoundHandles.mapValues { (_, ids) -> ids.toList() }
}

@BlokTopologyDsl
class DocumentBuilder<I : Any>(
    id: String,
    title: Signal<String>,
    themeMode: Signal<ThemeMode>,
    internal val guardFactory: IntentGuardFactory<I>,
    theme: BlokTheme = ThemeSpec.synthesize(),
    contract: BlokContract? = null,
    projectionId: ProjectionId = ProjectionId.Default,
) : TopologyScope(
    id = id,
    theme = theme,
    contract = contract,
    projectionId = projectionId,
    title = title,
    themeMode = themeMode,
) {
    private var headerNode: HeaderLandmarkNode? = null
    private var mainNode: MainLandmarkNode? = null
    private var footerNode: FooterLandmarkNode? = null
    private val dialogNodes = mutableListOf<ModalDialogNode>()
    private val popoverNodes = mutableListOf<PopoverNode>()

    fun header(id: String = "landmark.header", block: FlowScope<H2, I>.() -> Unit) {
        val scope = newFlowScope(H2)
        scope.block()
        headerNode = HeaderLandmarkNode(NodeId(id), scope.buildChildren())
    }

    /**
     * Declares the single mandatory `<main>` landmark with the document's single `<h1>`.
     * Inner content is statically typed to [H2], preventing skipped heading hierarchies.
     */
    fun main(
        id: String = "landmark.main",
        headingId: String = "blok-main-heading",
        title: Signal<String>,
        subtitle: Signal<String>? = null,
        block: FlowScope<H2, I>.() -> Unit,
    ) {
        check(mainNode == null) { "Blok enforces exactly one <main> landmark per document." }
        val scope = newFlowScope(H2)
        scope.block()
        mainNode = MainLandmarkNode(
            id = NodeId(id),
            headingId = headingId,
            title = title,
            subtitle = subtitle,
            children = scope.buildChildren(),
        )
    }

    fun footer(id: String = "landmark.footer", block: FlowScope<H2, I>.() -> Unit) {
        val scope = newFlowScope(H2)
        scope.block()
        footerNode = FooterLandmarkNode(NodeId(id), scope.buildChildren())
    }

    /**
     * Declares a native `<dialog closedby="any">` modal overlay.
     * Modal dialogs form an independent window context and open their interior at [H2].
     */
    fun modalDialog(
        id: String,
        title: Signal<String>,
        openWhen: Signal<Boolean>? = null,
        onDismissIntent: (() -> I)? = null,
        block: FlowScope<H2, I>.() -> Unit,
    ) {
        val scope = newFlowScope(H2)
        scope.block()
        dialogNodes.add(
            ModalDialogNode(
                id = NodeId(id),
                title = title,
                openWhen = openWhen,
                onDismissIntent = onDismissIntent,
                children = scope.buildChildren(),
            ),
        )
    }

    fun popoverSurface(
        id: String,
        accessibleLabel: String,
        block: FlowScope<H3, I>.() -> Unit,
    ) {
        val scope = newFlowScope(H3)
        scope.block()
        popoverNodes.add(
            PopoverNode(
                id = NodeId(id),
                accessibleLabel = accessibleLabel,
                children = scope.buildChildren(),
            ),
        )
    }

    private fun <H : HeadingLevel> newFlowScope(level: H): FlowScope<H, I> =
        FlowScope(
            headingLevel = level,
            guardFactory = guardFactory,
            registeredPopovers = popoverNodes,
            theme = theme,
            contract = contract,
            projectionId = projectionId,
            initialSurfaceContext = surfaceContext,
            sharedBoundHandles = sharedBoundHandles,
        )

    override fun buildDocument(
        id: String,
        title: Signal<String>,
        themeMode: Signal<ThemeMode>,
    ): DocumentRootNode {
        val main = mainNode ?: MainLandmarkNode(
            id = NodeId("landmark.main"),
            headingId = "blok-main-heading",
            title = title,
            children = scopeNodes.toList(),
        )
        return DocumentRootNode(
            id = NodeId(id),
            title = title,
            themeMode = themeMode,
            header = headerNode,
            main = main,
            footer = footerNode,
            dialogs = dialogNodes.toList(),
            popovers = popoverNodes.toList(),
            contract = contract,
            projectionId = projectionId,
            boundHandles = boundHandlesSnapshot(),
        )
    }

    fun build(): DocumentRootNode {
        if (mainNode == null && scopeNodes.isEmpty()) {
            throw IllegalArgumentException("Document '$id' must declare a main { ... } landmark.")
        }
        return buildDocument()
    }
}

@BlokTopologyDsl
open class FlowScope<H : HeadingLevel, I : Any>(
    val headingLevel: H,
    internal val guardFactory: IntentGuardFactory<I>,
    internal val registeredPopovers: MutableList<PopoverNode>,
    theme: BlokTheme = ThemeSpec.synthesize(),
    contract: BlokContract? = null,
    projectionId: ProjectionId = ProjectionId.Default,
    initialSurfaceContext: SurfaceContext = theme.contextFor(SurfaceTone.Canvas),
    sharedBoundHandles: MutableMap<HandleId, MutableList<NodeId>> = linkedMapOf(),
) : TopologyScope(
    id = "flow",
    theme = theme,
    contract = contract,
    projectionId = projectionId,
    initialSurfaceContext = initialSurfaceContext,
    sharedBoundHandles = sharedBoundHandles,
) {
    protected val children: MutableList<SemanticNode>
        get() = scopeNodes

    internal fun buildChildren(): List<SemanticNode> = children.toList()

    internal fun appendNode(node: SemanticNode) {
        children.add(node)
    }

    private fun <NextH : HeadingLevel> childFlowScope(nextLevel: NextH): FlowScope<NextH, I> =
        FlowScope(
            headingLevel = nextLevel,
            guardFactory = guardFactory,
            registeredPopovers = registeredPopovers,
            theme = theme,
            contract = contract,
            projectionId = projectionId,
            initialSurfaceContext = surfaceContext,
            sharedBoundHandles = sharedBoundHandles,
        )

    internal fun <NextH : HeadingLevel> addSection(
        id: String,
        nextLevel: NextH,
        heading: Signal<String>,
        subtitle: Signal<String>?,
        modifier: StyleModifier = StyleModifier.Empty,
        block: FlowScope<NextH, I>.() -> Unit,
    ) {
        val inner = childFlowScope(nextLevel)
        inner.block()
        children.add(
            SectionNode(
                id = NodeId(id),
                headingLevel = headingLevel.rank,
                heading = heading,
                subtitle = subtitle,
                children = inner.buildChildren(),
                modifier = modifier,
            ),
        )
    }

    fun stack(
        id: String,
        modifier: StyleModifier = StyleModifier.Empty,
        block: FlowScope<H, I>.() -> Unit,
    ) = container(id, LayoutKind.Stack, false, modifier, block)

    fun row(
        id: String,
        pushToEnd: Boolean = false,
        modifier: StyleModifier = StyleModifier.Empty,
        block: FlowScope<H, I>.() -> Unit,
    ) = container(id, LayoutKind.Row, pushToEnd, modifier, block)

    fun splitGrid(
        id: String,
        modifier: StyleModifier = StyleModifier.Empty,
        block: FlowScope<H, I>.() -> Unit,
    ) = container(id, LayoutKind.SplitGrid, false, modifier, block)

    fun panel(
        id: String,
        modifier: StyleModifier = StyleModifier.Empty,
        block: FlowScope<H, I>.() -> Unit,
    ) = container(id, LayoutKind.Panel, false, modifier, block)

    fun searchRegion(
        id: String,
        modifier: StyleModifier = StyleModifier.Empty,
        block: FlowScope<H, I>.() -> Unit,
    ) = container(id, LayoutKind.SearchLandmark, false, modifier, block)

    private fun container(
        id: String,
        kind: LayoutKind,
        pushToEnd: Boolean,
        modifier: StyleModifier,
        block: FlowScope<H, I>.() -> Unit,
    ) {
        val inner = childFlowScope(headingLevel)
        inner.block()
        children.add(
            LayoutContainerNode(
                id = NodeId(id),
                kind = kind,
                pushToEnd = pushToEnd,
                children = inner.buildChildren(),
                modifier = modifier,
            ),
        )
    }

    fun subgridCard(
        id: String,
        title: Signal<String>,
        tone: Signal<Tone> = constSignal(Tone.Neutral),
        headerBadges: FlowScope<H, I>.() -> Unit = {},
        body: FlowScope<H, I>.() -> Unit,
        actions: FlowScope<H, I>.() -> Unit,
        modifier: StyleModifier = StyleModifier.Empty,
    ) {
        val badgesScope = childFlowScope(headingLevel).apply(headerBadges)
        val bodyScope = childFlowScope(headingLevel).apply(body)
        val actionsScope = childFlowScope(headingLevel).apply(actions)
        children.add(
            SubgridCardNode(
                id = NodeId(id),
                headingLevel = headingLevel.rank,
                title = title,
                tone = tone,
                headerBadges = badgesScope.buildChildren(),
                body = bodyScope.buildChildren(),
                actions = actionsScope.buildChildren(),
                modifier = modifier,
            ),
        )
    }

    fun <T> keyedEach(
        id: String,
        items: Signal<List<T>>,
        keyOf: (T) -> String,
        layout: LayoutKind = LayoutKind.AutoCardSubgrid,
        emptyMessage: String = "No matching items.",
        renderItem: FlowScope<H, I>.(key: String, item: Signal<T>) -> Unit,
    ) {
        children.add(
            KeyedListNode(
                id = NodeId(id),
                items = items,
                keyOf = keyOf,
                layout = layout,
                emptyMessage = emptyMessage,
                renderItem = { key, itemSignal ->
                    val itemScope = childFlowScope(headingLevel)
                    itemScope.renderItem(key, itemSignal)
                    val built = itemScope.buildChildren()
                    built.singleOrNull() ?: LayoutContainerNode(
                        id = NodeId("$id.item.$key"),
                        kind = LayoutKind.Stack,
                        children = built,
                    )
                },
            ),
        )
    }

    fun text(
        id: String,
        text: Signal<String>,
        subtle: Boolean = false,
        mono: Boolean = false,
    ) {
        children.add(TextNode(NodeId(id), text, subtle, mono))
    }

    fun text(
        id: String,
        literal: String,
        subtle: Boolean = false,
        mono: Boolean = false,
    ) = text(id, constSignal(literal), subtle, mono)

    fun badge(
        id: String,
        text: Signal<String>,
        tone: Signal<Tone> = constSignal(Tone.Neutral),
    ) {
        children.add(BadgeNode(NodeId(id), text, tone))
    }

    fun metricReadout(
        id: String,
        label: String,
        value: Signal<String>,
        tone: Signal<Tone> = constSignal(Tone.Neutral),
        deltaHint: Signal<String>? = null,
    ) {
        children.add(MetricCardNode(NodeId(id), label, value, tone, deltaHint))
    }

    fun progressMeter(
        id: String,
        label: String,
        current: Signal<Double>,
        max: Signal<Double>,
        valueText: Signal<String>,
        tone: Signal<Tone> = constSignal(Tone.Accent),
    ) {
        children.add(ProgressMeterNode(NodeId(id), label, current, max, valueText, tone))
    }

    fun codeSnippet(
        id: String,
        caption: String,
        code: Signal<String>,
    ) {
        children.add(CodeSnippetNode(NodeId(id), caption, code))
    }

    /**
     * Invariant-driven interactive trigger. Automatically wires a reactive [SimulatedGuard]
     * that evaluates the real transition + domain invariants in a zero-mutation MVCC dry-run.
     */
    fun actionTrigger(
        id: String,
        label: Signal<String>,
        accessibleName: Signal<String> = label,
        tone: Signal<Tone> = constSignal(Tone.Accent),
        showGuardHint: Boolean = true,
        useViewTransition: Boolean = true,
        focusAfterId: String? = null,
        intent: () -> I,
    ) {
        val guard = guardFactory.guardFor(id, intent)
        children.add(
            ActionTriggerNode(
                id = NodeId(id),
                label = label,
                accessibleName = accessibleName,
                tone = tone,
                guard = guard,
                produceIntent = intent,
                showGuardHint = showGuardHint,
                useViewTransition = useViewTransition,
                focusAfterId = focusAfterId,
            ),
        )
    }

    fun actionTrigger(
        id: String,
        label: String,
        accessibleName: String = label,
        tone: Tone = Tone.Accent,
        showGuardHint: Boolean = true,
        useViewTransition: Boolean = true,
        focusAfterId: String? = null,
        intent: () -> I,
    ) = actionTrigger(
        id = id,
        label = constSignal(label),
        accessibleName = constSignal(accessibleName),
        tone = constSignal(tone),
        showGuardHint = showGuardHint,
        useViewTransition = useViewTransition,
        focusAfterId = focusAfterId,
        intent = intent,
    )

    fun dialogInvoker(
        id: String,
        label: String,
        accessibleName: String = label,
        targetDialogId: String,
        command: DialogCommand = DialogCommand.ShowModal,
        tone: Tone = Tone.Accent,
        onInvokeIntent: (() -> I)? = null,
    ) {
        children.add(
            DialogInvokerNode(
                id = NodeId(id),
                label = constSignal(label),
                accessibleName = constSignal(accessibleName),
                targetDialogId = targetDialogId,
                command = command,
                tone = constSignal(tone),
                onInvokeIntent = onInvokeIntent,
            ),
        )
    }

    fun inlinePopover(
        invokerId: String,
        popoverId: String,
        invokerLabel: String,
        invokerAccessibleName: String = invokerLabel,
        popoverAccessibleLabel: String,
        tone: Tone = Tone.Neutral,
        content: FlowScope<H, I>.() -> Unit,
    ) {
        children.add(
            PopoverInvokerNode(
                id = NodeId(invokerId),
                label = constSignal(invokerLabel),
                accessibleName = constSignal(invokerAccessibleName),
                targetPopoverId = popoverId,
                command = PopoverCommand.Toggle,
                tone = constSignal(tone),
            ),
        )
        val popScope = childFlowScope(headingLevel).apply(content)
        registeredPopovers.add(
            PopoverNode(
                id = NodeId(popoverId),
                accessibleLabel = popoverAccessibleLabel,
                children = popScope.buildChildren(),
            ),
        )
    }

    fun textField(
        id: String,
        label: String,
        value: Signal<String>,
        autocomplete: AutocompleteToken = AutocompleteToken.Off,
        hint: String? = null,
        placeholder: String? = null,
        error: Signal<String?> = constSignal(null),
        required: Boolean = false,
        isSearch: Boolean = false,
        onInput: (String) -> I,
    ) {
        children.add(
            TextFieldNode(
                id = NodeId(id),
                label = label,
                value = value,
                autocomplete = autocomplete,
                hint = hint,
                placeholder = placeholder,
                error = error,
                required = required,
                isSearch = isSearch,
                onInputIntent = onInput,
            ),
        )
    }

    fun rangeField(
        id: String,
        label: String,
        value: Signal<Int>,
        min: Int,
        max: Int,
        step: Int = 1,
        hint: String? = null,
        onChange: (Int) -> I,
    ) {
        children.add(
            RangeFieldNode(
                id = NodeId(id),
                label = label,
                value = value,
                min = min,
                max = max,
                step = step,
                hint = hint,
                onChangeIntent = onChange,
            ),
        )
    }

    fun <T> segmentedChoice(
        id: String,
        groupLabel: String,
        selected: Signal<T>,
        options: List<SegmentedOption<T>>,
        useViewTransition: Boolean = false,
        onSelect: (T) -> I,
    ) {
        children.add(
            SegmentedChoiceNode(
                id = NodeId(id),
                groupLabel = groupLabel,
                selected = selected,
                options = options,
                onSelectIntent = onSelect,
                useViewTransition = useViewTransition,
            ),
        )
    }

    fun showWhen(
        id: String,
        condition: Signal<Boolean>,
        keepAlive: Boolean = false,
        block: FlowScope<H, I>.() -> Unit,
    ) {
        val inner = childFlowScope(headingLevel).apply(block)
        children.add(ConditionalNode(NodeId(id), condition, inner.buildChildren(), keepAlive = keepAlive))
    }

    fun <Props> semanticIsland(
        id: String,
        manifest: SemanticIslandManifest,
        props: Signal<Props>,
        summaryText: Signal<String>,
        modifier: StyleModifier = StyleModifier.Empty,
        isolation: IslandIsolation = IslandIsolation.Shadow,
        slots: FlowScope<H, I>.() -> Unit = {},
    ) {
        val slotScope = childFlowScope(headingLevel).apply(slots)
        children.add(
            SemanticIslandNode(
                id = NodeId(id),
                manifest = manifest,
                props = props,
                summaryText = summaryText,
                children = slotScope.buildChildren(),
                modifier = modifier,
                isolation = isolation,
            ),
        )
    }
}

// Compile-time phantom heading progression: H2 -> H3 -> H4 -> H5 -> H6 (skipping a level is impossible!)

@kotlin.jvm.JvmName("sectionH2Signal")
fun <I : Any> FlowScope<H2, I>.section(
    id: String,
    heading: Signal<String>,
    subtitle: Signal<String>? = null,
    modifier: StyleModifier = StyleModifier.Empty,
    block: FlowScope<H3, I>.() -> Unit,
) = addSection(id, H3, heading, subtitle, modifier, block)

@kotlin.jvm.JvmName("sectionH2Literal")
fun <I : Any> FlowScope<H2, I>.section(
    id: String,
    heading: String,
    subtitle: String? = null,
    modifier: StyleModifier = StyleModifier.Empty,
    block: FlowScope<H3, I>.() -> Unit,
) = addSection(id, H3, constSignal(heading), subtitle?.let(::constSignal), modifier, block)

@kotlin.jvm.JvmName("sectionH3Signal")
fun <I : Any> FlowScope<H3, I>.section(
    id: String,
    heading: Signal<String>,
    subtitle: Signal<String>? = null,
    modifier: StyleModifier = StyleModifier.Empty,
    block: FlowScope<H4, I>.() -> Unit,
) = addSection(id, H4, heading, subtitle, modifier, block)

@kotlin.jvm.JvmName("sectionH3Literal")
fun <I : Any> FlowScope<H3, I>.section(
    id: String,
    heading: String,
    subtitle: String? = null,
    modifier: StyleModifier = StyleModifier.Empty,
    block: FlowScope<H4, I>.() -> Unit,
) = addSection(id, H4, constSignal(heading), subtitle?.let(::constSignal), modifier, block)

@kotlin.jvm.JvmName("sectionH4Signal")
fun <I : Any> FlowScope<H4, I>.section(
    id: String,
    heading: Signal<String>,
    subtitle: Signal<String>? = null,
    modifier: StyleModifier = StyleModifier.Empty,
    block: FlowScope<H5, I>.() -> Unit,
) = addSection(id, H5, heading, subtitle, modifier, block)

@kotlin.jvm.JvmName("sectionH5Signal")
fun <I : Any> FlowScope<H5, I>.section(
    id: String,
    heading: Signal<String>,
    subtitle: Signal<String>? = null,
    modifier: StyleModifier = StyleModifier.Empty,
    block: FlowScope<H6, I>.() -> Unit,
) = addSection(id, H6, heading, subtitle, modifier, block)
