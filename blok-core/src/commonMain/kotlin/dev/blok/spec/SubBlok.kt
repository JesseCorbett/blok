package dev.blok.spec

import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.Computed
import dev.blok.chronicle.SimulationVerdict
import dev.blok.topology.ActionTriggerNode
import dev.blok.topology.ConditionalNode
import dev.blok.topology.DialogInvokerNode
import dev.blok.topology.FlowScope
import dev.blok.topology.HeadingLevel
import dev.blok.topology.IntentGuardFactory
import dev.blok.topology.KeyedListNode
import dev.blok.topology.LayoutContainerNode
import dev.blok.topology.ModalDialogNode
import dev.blok.topology.PopoverNode
import dev.blok.topology.RangeFieldNode
import dev.blok.topology.SectionNode
import dev.blok.topology.SegmentedChoiceNode
import dev.blok.topology.SemanticIslandNode
import dev.blok.topology.SemanticNode
import dev.blok.topology.SubgridCardNode
import dev.blok.topology.TextFieldNode

/**
 * Reusable, composable sub-blok descriptor preserving compile-time heading level [H]
 * and lifting child intents into [ParentIntent].
 */
data class SubBlokSpec<H : HeadingLevel, ParentStore, ParentIntent : Any, ChildStore, ChildIntent : Any, ChildEffect : Any>(
    val namespace: String,
    val createChildStore: (Chronicle, String) -> ChildStore,
    val registerInvariants: (Chronicle, ChildStore) -> Unit = { _, _ -> },
    val liftIntent: (ChildIntent) -> ParentIntent,
    val build: FlowScope<H, ChildIntent>.(ChildStore) -> Unit,
)

/**
 * Mounts a [SubBlokSpec] inside the enclosing [FlowScope], instantiating its namespaced [ChildStore],
 * registering its invariants on [chronicle], and lifting all child nodes & guards into [ParentIntent].
 */
fun <H : HeadingLevel, ParentStore, ParentIntent : Any, ChildStore, ChildIntent : Any, ChildEffect : Any>
    FlowScope<H, ParentIntent>.mountSubBlok(
        chronicle: Chronicle,
        spec: SubBlokSpec<H, ParentStore, ParentIntent, ChildStore, ChildIntent, ChildEffect>,
    ): ChildStore {
        val childStore = spec.createChildStore(chronicle, spec.namespace)
        spec.registerInvariants(chronicle, childStore)
        mountSubBlok(
            chronicle = chronicle,
            namespace = spec.namespace,
            childStore = childStore,
            liftIntent = spec.liftIntent,
            build = spec.build,
        )
        return childStore
    }

/**
 * Fractal sub-blok composition primitive.
 *
 * Preserves the caller's compile-time phantom heading level [H] (so an `H2` parent produces `H2`
 * sections/cards and an `H3` parent produces `H3` sections/cards), wraps the parent
 * [IntentGuardFactory] so child `ActionTriggerNode` guards simulate lifted parent intents in
 * [Chronicle.dryRun], and lifts every emitted interactive [SemanticNode] into [ParentIntent] so
 * `SurgicalDomMount` and `SemanticAuditor` operate seamlessly with zero extra plumbing.
 */
fun <H : HeadingLevel, ParentIntent : Any, ChildStore, ChildIntent : Any>
    FlowScope<H, ParentIntent>.mountSubBlok(
        chronicle: Chronicle,
        namespace: String,
        childStore: ChildStore,
        liftIntent: (ChildIntent) -> ParentIntent,
        build: FlowScope<H, ChildIntent>.(ChildStore) -> Unit,
    ) {
        val parentGuardFactory = this.guardFactory
        val childGuardFactory = object : IntentGuardFactory<ChildIntent> {
            override val chronicle: Chronicle = chronicle
            override fun guardFor(
                nodeId: String,
                produceIntent: () -> ChildIntent,
            ): Computed<SimulationVerdict> {
                val scopedId = if (namespace.isNotBlank() && !nodeId.startsWith("$namespace.")) {
                    "$namespace.$nodeId"
                } else {
                    nodeId
                }
                return parentGuardFactory.guardFor(scopedId) {
                    liftIntent(produceIntent())
                }
            }
        }

        val childPopovers = mutableListOf<PopoverNode>()
        val childScope = FlowScope(
            headingLevel = this.headingLevel,
            guardFactory = childGuardFactory,
            registeredPopovers = childPopovers,
        )
        childScope.build(childStore)

        for (popover in childPopovers) {
            this.registeredPopovers.add(
                popover.copy(
                    children = popover.children.map { liftSemanticNode(it, liftIntent) },
                ),
            )
        }
        for (node in childScope.buildChildren()) {
            appendNode(liftSemanticNode(node, liftIntent))
        }
    }

private fun <ChildIntent : Any, ParentIntent : Any> liftSemanticNode(
    node: SemanticNode,
    liftIntent: (ChildIntent) -> ParentIntent,
): SemanticNode {
    return when (node) {
        is ActionTriggerNode<*> -> {
            @Suppress("UNCHECKED_CAST")
            val typed = node as ActionTriggerNode<ChildIntent>
            ActionTriggerNode(
                id = typed.id,
                label = typed.label,
                accessibleName = typed.accessibleName,
                tone = typed.tone,
                guard = typed.guard,
                produceIntent = { liftIntent(typed.produceIntent()) },
                showGuardHint = typed.showGuardHint,
                useViewTransition = typed.useViewTransition,
                focusAfterId = typed.focusAfterId,
            )
        }
        is TextFieldNode<*> -> {
            @Suppress("UNCHECKED_CAST")
            val typed = node as TextFieldNode<ChildIntent>
            TextFieldNode(
                id = typed.id,
                label = typed.label,
                value = typed.value,
                autocomplete = typed.autocomplete,
                hint = typed.hint,
                placeholder = typed.placeholder,
                error = typed.error,
                required = typed.required,
                isSearch = typed.isSearch,
                onInputIntent = { value -> liftIntent(typed.onInputIntent(value)) },
            )
        }
        is RangeFieldNode<*> -> {
            @Suppress("UNCHECKED_CAST")
            val typed = node as RangeFieldNode<ChildIntent>
            RangeFieldNode(
                id = typed.id,
                label = typed.label,
                value = typed.value,
                min = typed.min,
                max = typed.max,
                step = typed.step,
                hint = typed.hint,
                onChangeIntent = { value -> liftIntent(typed.onChangeIntent(value)) },
            )
        }
        is SegmentedChoiceNode<*, *> -> liftSegmentedChoice(node, liftIntent)
        is DialogInvokerNode -> {
            val orig = node.onInvokeIntent
            if (orig == null) {
                node
            } else {
                node.copy(
                    onInvokeIntent = {
                        @Suppress("UNCHECKED_CAST")
                        liftIntent(orig() as ChildIntent)
                    },
                )
            }
        }
        is SectionNode -> node.copy(
            children = node.children.map { liftSemanticNode(it, liftIntent) },
        )
        is LayoutContainerNode -> node.copy(
            children = node.children.map { liftSemanticNode(it, liftIntent) },
        )
        is SubgridCardNode -> node.copy(
            headerBadges = node.headerBadges.map { liftSemanticNode(it, liftIntent) },
            body = node.body.map { liftSemanticNode(it, liftIntent) },
            actions = node.actions.map { liftSemanticNode(it, liftIntent) },
        )
        is ConditionalNode -> node.copy(
            content = node.content.map { liftSemanticNode(it, liftIntent) },
        )
        is KeyedListNode<*> -> liftKeyedList(node, liftIntent)
        is ModalDialogNode -> {
            val origDismiss = node.onDismissIntent
            node.copy(
                onDismissIntent = origDismiss?.let { fn ->
                    {
                        @Suppress("UNCHECKED_CAST")
                        liftIntent(fn() as ChildIntent)
                    }
                },
                children = node.children.map { liftSemanticNode(it, liftIntent) },
            )
        }
        is PopoverNode -> node.copy(
            children = node.children.map { liftSemanticNode(it, liftIntent) },
        )
        is SemanticIslandNode<*> -> liftSemanticIsland(node, liftIntent)
        else -> node
    }
}

private fun <T, ChildIntent : Any, ParentIntent : Any> liftSegmentedChoice(
    node: SegmentedChoiceNode<T, *>,
    liftIntent: (ChildIntent) -> ParentIntent,
): SegmentedChoiceNode<T, ParentIntent> {
    @Suppress("UNCHECKED_CAST")
    val typed = node as SegmentedChoiceNode<T, ChildIntent>
    return SegmentedChoiceNode(
        id = typed.id,
        groupLabel = typed.groupLabel,
        selected = typed.selected,
        options = typed.options,
        onSelectIntent = { option -> liftIntent(typed.onSelectIntent(option)) },
        useViewTransition = typed.useViewTransition,
    )
}

private fun <T, ChildIntent : Any, ParentIntent : Any> liftKeyedList(
    node: KeyedListNode<T>,
    liftIntent: (ChildIntent) -> ParentIntent,
): KeyedListNode<T> {
    return node.copy(
        renderItem = { key, itemSignal ->
            liftSemanticNode(node.renderItem(key, itemSignal), liftIntent)
        },
    )
}

private fun <Props, ChildIntent : Any, ParentIntent : Any> liftSemanticIsland(
    node: SemanticIslandNode<Props>,
    liftIntent: (ChildIntent) -> ParentIntent,
): SemanticIslandNode<Props> {
    return node.copy(
        children = node.children.map { liftSemanticNode(it, liftIntent) },
    )
}
