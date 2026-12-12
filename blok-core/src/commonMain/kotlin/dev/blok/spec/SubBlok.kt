@file:OptIn(BlokInternal::class)

package dev.blok.spec

import dev.blok.BlokInternal
import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.Computed
import dev.blok.chronicle.SimulationVerdict
import dev.blok.contract.BlokContract
import dev.blok.topology.ConditionalNode
import dev.blok.topology.IntentGuardFactory
import dev.blok.topology.KeyedItemAuditResult
import dev.blok.topology.KeyedListNode
import dev.blok.topology.MountedContractScope
import dev.blok.topology.PrimitiveElementNode
import dev.blok.topology.RawHtmlBinding
import dev.blok.topology.RawHtmlNode
import dev.blok.topology.SemanticIslandNode
import dev.blok.topology.SemanticNode
import dev.blok.topology.SvgNode
import dev.blok.topology.TopologyScope

/**
 * Reusable, composable sub-blok descriptor that namespaces its [ChildStore] and lifts
 * child intents into [ParentIntent].
 *
 * @param ParentStore The parent blok's store type.
 * @param ParentIntent The parent blok's intent hierarchy into which [ChildIntent]s are lifted.
 * @param ChildStore The sub-blok's isolated, namespaced store type.
 * @param ChildIntent The sub-blok's local intent hierarchy.
 * @param ChildEffect The sub-blok's local side-effect hierarchy.
 * @property namespace Cell and guard ID namespace prefix isolating this sub-blok instance.
 * @property createChildStore Factory instantiating [ChildStore] on the parent [Chronicle] with [namespace].
 * @property registerInvariants Optional callback registering child domain invariants on the parent [Chronicle].
 * @property liftIntent Pure embedding mapping each [ChildIntent] into a [ParentIntent].
 * @property build Topology builder rendering the sub-blok's UI inside a scoped [TopologyScope].
 * @property contractFactory Optional factory constructing a scoped [BlokContract] for this sub-blok;
 *   when supplied, the contract receives the lifted [IntentGuardFactory] and is audited independently
 *   by [SemanticAuditor].
 */
data class SubBlokSpec<ParentStore, ParentIntent : Any, ChildStore, ChildIntent : Any, ChildEffect : Any>(
    val namespace: String,
    val createChildStore: (Chronicle, String) -> ChildStore,
    val registerInvariants: (Chronicle, ChildStore) -> Unit = { _, _ -> },
    val liftIntent: (ChildIntent) -> ParentIntent,
    val build: TopologyScope.(ChildStore) -> Unit,
    val contractFactory: ((ChildStore) -> BlokContract)? = null,
)

/**
 * Mounts a [SubBlokSpec] inside the enclosing [TopologyScope], instantiating its namespaced
 * [ChildStore], registering its invariants on [chronicle], and lifting all emitted child nodes
 * and simulated guards into [ParentIntent].
 *
 * @param ParentStore The parent blok's store type.
 * @param ParentIntent The parent blok's intent hierarchy.
 * @param ChildStore The sub-blok's store type.
 * @param ChildIntent The sub-blok's local intent hierarchy.
 * @param ChildEffect The sub-blok's local side-effect hierarchy.
 * @param chronicle The shared parent [Chronicle] hosting the child store's cells and invariants.
 * @param spec Descriptor specifying the sub-blok's namespace, store factory, invariants, intent lifter, and topology.
 * @return The newly instantiated [ChildStore] bound to [chronicle].
 */
fun <ParentStore, ParentIntent : Any, ChildStore, ChildIntent : Any, ChildEffect : Any>
    TopologyScope.mountSubBlok(
        chronicle: Chronicle,
        spec: SubBlokSpec<ParentStore, ParentIntent, ChildStore, ChildIntent, ChildEffect>,
    ): ChildStore {
        val childStore = spec.createChildStore(chronicle, spec.namespace)
        spec.registerInvariants(chronicle, childStore)
        val childContract = spec.contractFactory?.invoke(childStore)
        mountSubBlok(
            chronicle = chronicle,
            namespace = spec.namespace,
            childStore = childStore,
            liftIntent = spec.liftIntent,
            childContract = childContract,
            build = spec.build,
        )
        return childStore
    }

/**
 * Fractal sub-blok composition primitive on [TopologyScope].
 *
 * Wraps the parent [IntentGuardFactory] so child simulated guards dry-run lifted parent intents
 * in [Chronicle.dryRun], attaches the lifted guard factory to [childContract] when supplied,
 * forwards or scopes contract handle bindings for [SemanticAuditor], and lifts every emitted
 * interactive [SemanticNode] into [ParentIntent] so `SurgicalDomMount`, `HtmlRenderer`, and
 * [SemanticAuditor] operate seamlessly.
 *
 * @param ParentIntent The parent blok's intent hierarchy.
 * @param ChildStore The already-instantiated sub-blok store.
 * @param ChildIntent The sub-blok's local intent hierarchy.
 * @param chronicle The shared parent [Chronicle].
 * @param namespace Namespace prefix applied to child scope and simulated-guard IDs.
 * @param childStore Pre-instantiated sub-blok store passed to [build].
 * @param liftIntent Pure embedding mapping each [ChildIntent] into a [ParentIntent].
 * @param childContract Optional scoped [BlokContract] owned by this sub-blok. When non-null, its
 *   action handles receive auto-derived lifted guards and [SemanticAuditor] verifies bijection
 *   against [childContract] rather than the parent contract.
 * @param build Topology builder emitting the sub-blok's UI nodes.
 */
@Suppress("UNCHECKED_CAST")
fun <ParentIntent : Any, ChildStore, ChildIntent : Any>
    TopologyScope.mountSubBlok(
        chronicle: Chronicle,
        namespace: String,
        childStore: ChildStore,
        liftIntent: (ChildIntent) -> ParentIntent,
        childContract: BlokContract? = null,
        build: TopologyScope.(ChildStore) -> Unit,
    ) {
        val parentGuardFactory = this.guardFactory as? IntentGuardFactory<ParentIntent>
        val childGuardFactory: IntentGuardFactory<ChildIntent>? = parentGuardFactory?.let { parent ->
            object : IntentGuardFactory<ChildIntent> {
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
                    return parent.guardFor(scopedId) {
                        liftIntent(produceIntent())
                    }
                }
            }
        }

        if (childContract != null && childGuardFactory != null) {
            childContract.attachGuardFactory(childGuardFactory, idPrefix = namespace)
        }

        val childScope = TopologyScope(
            id = if (namespace.isNotBlank()) "$id.$namespace" else "$id.subblok",
            theme = this.theme,
            contract = childContract ?: this.contract,
            projectionId = this.projectionId,
            title = this.title,
            themeMode = this.themeMode,
            initialSurfaceContext = this.surfaceContext,
            guardFactory = childGuardFactory,
            media = this.media,
        )
        childScope.build(childStore)

        val liftedChildren = childScope.buildDocument().children.map { liftSemanticNode(it, liftIntent) }
        if (childContract != null) {
            recordMountedContractScope(
                MountedContractScope(
                    scopeId = childScope.id,
                    contract = childContract,
                    boundHandles = childScope.boundHandlesSnapshot(),
                    rootNodeIds = liftedChildren.map { it.id }.toSet(),
                    nestedScopes = childScope.mountedContractScopesSnapshot(),
                ),
            )
        } else {
            for ((handleId, nodeIds) in childScope.boundHandlesSnapshot()) {
                for (nodeId in nodeIds) {
                    this.recordBoundHandle(handleId, nodeId)
                }
            }
            for (nested in childScope.mountedContractScopesSnapshot()) {
                this.recordMountedContractScope(nested)
            }
        }
        for (node in liftedChildren) {
            addNode(node)
        }
    }

/**
 * Contract-typed fractal sub-blok composition helper passing both [childStore] and its scoped
 * [childContract] directly into [build].
 *
 * Automatically wires [childContract] with the lifted [IntentGuardFactory] so all child
 * `ActionHandle`s inherit `SimulatedGuard` dry-runs and [SemanticAuditor] verifies bijection
 * against [childContract].
 *
 * @param ParentIntent The parent blok's intent hierarchy.
 * @param ChildStore The already-instantiated sub-blok store.
 * @param ChildContract The sub-blok's typed [BlokContract] subclass.
 * @param ChildIntent The sub-blok's local intent hierarchy.
 * @param chronicle The shared parent [Chronicle].
 * @param namespace Namespace prefix applied to child scope and simulated-guard IDs.
 * @param childStore Pre-instantiated sub-blok store passed to [build].
 * @param childContract Scoped [ChildContract] instance owned by this sub-blok.
 * @param liftIntent Pure embedding mapping each [ChildIntent] into a [ParentIntent].
 * @param build Topology builder receiving both [childStore] and [childContract].
 */
fun <ParentIntent : Any, ChildStore, ChildContract : BlokContract, ChildIntent : Any>
    TopologyScope.mountSubBlok(
        chronicle: Chronicle,
        namespace: String,
        childStore: ChildStore,
        childContract: ChildContract,
        liftIntent: (ChildIntent) -> ParentIntent,
        build: TopologyScope.(ChildStore, ChildContract) -> Unit,
    ) {
        mountSubBlok(
            chronicle = chronicle,
            namespace = namespace,
            childStore = childStore,
            liftIntent = liftIntent,
            childContract = childContract,
        ) { store ->
            build(store, childContract)
        }
    }

@Suppress("UNCHECKED_CAST")
private fun <ChildIntent : Any, ParentIntent : Any> liftSemanticNode(
    node: SemanticNode,
    liftIntent: (ChildIntent) -> ParentIntent,
): SemanticNode {
    return when (node) {
        is PrimitiveElementNode -> node.copy(
            onClick = node.onClick?.let { fn ->
                {
                    val res = fn()
                    (res as? ChildIntent)?.let(liftIntent) ?: res
                }
            },
            onInput = node.onInput?.let { fn ->
                { value ->
                    val res = fn(value)
                    (res as? ChildIntent)?.let(liftIntent) ?: res
                }
            },
            onChange = node.onChange?.let { fn ->
                { value ->
                    val res = fn(value)
                    (res as? ChildIntent)?.let(liftIntent) ?: res
                }
            },
            onClose = node.onClose?.let { fn ->
                {
                    val res = fn()
                    (res as? ChildIntent)?.let(liftIntent) ?: res
                }
            },
            onSubmit = node.onSubmit?.let { fn ->
                {
                    val res = fn()
                    (res as? ChildIntent)?.let(liftIntent) ?: res
                }
            },
            onCheckedChange = node.onCheckedChange?.let { fn ->
                { checked ->
                    val res = fn(checked)
                    (res as? ChildIntent)?.let(liftIntent) ?: res
                }
            },
            onFilesSelected = node.onFilesSelected?.let { fn ->
                { files ->
                    val res = fn(files)
                    (res as? ChildIntent)?.let(liftIntent) ?: res
                }
            },
            onEnter = node.onEnter?.let { fn ->
                {
                    val res = fn()
                    (res as? ChildIntent)?.let(liftIntent) ?: res
                }
            },
            children = node.children.map { liftSemanticNode(it, liftIntent) },
        )
        is SvgNode -> node.copy(
            children = node.children.map { liftSemanticNode(it, liftIntent) },
        )
        is RawHtmlNode -> node.copy(
            bindings = node.bindings.map { binding ->
                when (binding) {
                    is RawHtmlBinding.ActionBinding -> binding.copy(
                        onTrigger = {
                            val res = binding.onTrigger()
                            (res as? ChildIntent)?.let(liftIntent) ?: res
                        },
                    )
                    is RawHtmlBinding.InputBinding -> binding.copy(
                        onInput = { value ->
                            val res = binding.onInput(value)
                            (res as? ChildIntent)?.let(liftIntent) ?: res
                        },
                    )
                    is RawHtmlBinding.ChoiceBinding<*> -> liftChoiceBinding(binding, liftIntent)
                    else -> binding
                }
            },
            children = node.children.map { liftSemanticNode(it, liftIntent) },
        )
        is ConditionalNode -> node.copy(
            content = node.content.map { liftSemanticNode(it, liftIntent) },
        )
        is KeyedListNode<*> -> liftKeyedListNode(node, liftIntent)
        is SemanticIslandNode<*> -> liftIslandNode(node, liftIntent)
        is dev.blok.topology.DocumentRootNode -> node.copy(
            children = node.children.map { liftSemanticNode(it, liftIntent) },
        )
    }
}

@Suppress("UNCHECKED_CAST")
private fun <T, ChildIntent : Any, ParentIntent : Any> liftChoiceBinding(
    binding: RawHtmlBinding.ChoiceBinding<T>,
    liftIntent: (ChildIntent) -> ParentIntent,
): RawHtmlBinding.ChoiceBinding<T> = binding.copy(
    onSelect = { value ->
        val res = binding.onSelect(value)
        (res as? ChildIntent)?.let(liftIntent) ?: res
    },
)

private fun <T, ChildIntent : Any, ParentIntent : Any> liftKeyedListNode(
    node: KeyedListNode<T>,
    liftIntent: (ChildIntent) -> ParentIntent,
): KeyedListNode<T> = node.copy(
    renderItem = { key, itemSignal ->
        liftSemanticNode(node.renderItem(key, itemSignal), liftIntent)
    },
    itemContractAudit = node.itemContractAudit?.let { auditFn ->
        { key, itemSignal ->
            val res = auditFn(key, itemSignal)
            KeyedItemAuditResult(
                rootNode = liftSemanticNode(res.rootNode, liftIntent),
                itemContract = res.itemContract,
                boundHandles = res.boundHandles,
                mountedScopes = res.mountedScopes,
            )
        }
    },
)

private fun <Props, ChildIntent : Any, ParentIntent : Any> liftIslandNode(
    node: SemanticIslandNode<Props>,
    liftIntent: (ChildIntent) -> ParentIntent,
): SemanticIslandNode<Props> = node.copy(
    children = node.children.map { liftSemanticNode(it, liftIntent) },
)
