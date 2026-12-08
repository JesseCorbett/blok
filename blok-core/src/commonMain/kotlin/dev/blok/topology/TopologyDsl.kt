package dev.blok.topology

import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.NodeId
import dev.blok.chronicle.ReadScope
import dev.blok.chronicle.Signal
import dev.blok.chronicle.SimulationVerdict
import dev.blok.chronicle.WriteScope
import dev.blok.chronicle.constSignal
import dev.blok.style.StyleModifier
import dev.blok.style.ThemeMode
import dev.blok.style.Tone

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

@BlokTopologyDsl
class DocumentBuilder<I : Any>(
    val id: String,
    val title: Signal<String>,
    val themeMode: Signal<ThemeMode>,
    internal val guardFactory: IntentGuardFactory<I>,
) {
    private var headerNode: HeaderLandmarkNode? = null
    private var mainNode: MainLandmarkNode? = null
    private var footerNode: FooterLandmarkNode? = null
    private val dialogNodes = mutableListOf<ModalDialogNode>()
    private val popoverNodes = mutableListOf<PopoverNode>()

    fun header(id: String = "landmark.header", block: FlowScope<H2, I>.() -> Unit) {
        val scope = FlowScope<H2, I>(H2, guardFactory, popoverNodes)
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
        val scope = FlowScope<H2, I>(H2, guardFactory, popoverNodes)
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
        val scope = FlowScope<H2, I>(H2, guardFactory, popoverNodes)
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
        val scope = FlowScope<H2, I>(H2, guardFactory, popoverNodes)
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
        val scope = FlowScope<H3, I>(H3, guardFactory, popoverNodes)
        scope.block()
        popoverNodes.add(
            PopoverNode(
                id = NodeId(id),
                accessibleLabel = accessibleLabel,
                children = scope.buildChildren(),
            ),
        )
    }

    fun build(): DocumentRootNode {
        val main = requireNotNull(mainNode) { "Document '$id' must declare a main { ... } landmark." }
        return DocumentRootNode(
            id = NodeId(id),
            title = title,
            themeMode = themeMode,
            header = headerNode,
            main = main,
            footer = footerNode,
            dialogs = dialogNodes.toList(),
            popovers = popoverNodes.toList(),
        )
    }
}

@BlokTopologyDsl
open class FlowScope<H : HeadingLevel, I : Any>(
    val headingLevel: H,
    internal val guardFactory: IntentGuardFactory<I>,
    internal val registeredPopovers: MutableList<PopoverNode>,
) {
    protected val children = mutableListOf<SemanticNode>()

    internal fun buildChildren(): List<SemanticNode> = children.toList()

    internal fun appendNode(node: SemanticNode) {
        children.add(node)
    }

    internal fun <NextH : HeadingLevel> addSection(
        id: String,
        nextLevel: NextH,
        heading: Signal<String>,
        subtitle: Signal<String>?,
        modifier: StyleModifier = StyleModifier.Empty,
        block: FlowScope<NextH, I>.() -> Unit,
    ) {
        val inner = FlowScope(nextLevel, guardFactory, registeredPopovers)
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
        val inner = FlowScope(headingLevel, guardFactory, registeredPopovers)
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
        val badgesScope = FlowScope(headingLevel, guardFactory, registeredPopovers).apply(headerBadges)
        val bodyScope = FlowScope(headingLevel, guardFactory, registeredPopovers).apply(body)
        val actionsScope = FlowScope(headingLevel, guardFactory, registeredPopovers).apply(actions)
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
                    val itemScope = FlowScope(headingLevel, guardFactory, registeredPopovers)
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
        val popScope = FlowScope(headingLevel, guardFactory, registeredPopovers).apply(content)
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
        val inner = FlowScope(headingLevel, guardFactory, registeredPopovers).apply(block)
        children.add(ConditionalNode(NodeId(id), condition, inner.buildChildren(), keepAlive = keepAlive))
    }

    fun <Props> semanticIsland(
        id: String,
        manifest: SemanticIslandManifest,
        props: Signal<Props>,
        summaryText: Signal<String>,
        modifier: StyleModifier = StyleModifier.Empty,
        slots: FlowScope<H, I>.() -> Unit = {},
    ) {
        val slotScope = FlowScope(headingLevel, guardFactory, registeredPopovers).apply(slots)
        children.add(
            SemanticIslandNode(
                id = NodeId(id),
                manifest = manifest,
                props = props,
                summaryText = summaryText,
                children = slotScope.buildChildren(),
                modifier = modifier,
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
