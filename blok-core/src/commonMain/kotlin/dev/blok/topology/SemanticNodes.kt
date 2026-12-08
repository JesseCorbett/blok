package dev.blok.topology

import dev.blok.chronicle.Computed
import dev.blok.chronicle.NodeId
import dev.blok.chronicle.Signal
import dev.blok.chronicle.SimulationVerdict
import dev.blok.contract.BlokContract
import dev.blok.contract.HandleId
import dev.blok.contract.ProjectionId
import dev.blok.style.StyleModifier
import dev.blok.style.ThemeMode
import dev.blok.style.Tone
import kotlinx.serialization.Serializable

/**
 * Phantom heading depth markers preventing skipped heading levels (e.g. H1 -> H4) at compile time.
 */
sealed interface HeadingLevel {
    val rank: Int
}

data object H1 : HeadingLevel { override val rank: Int = 1 }
data object H2 : HeadingLevel { override val rank: Int = 2 }
data object H3 : HeadingLevel { override val rank: Int = 3 }
data object H4 : HeadingLevel { override val rank: Int = 4 }
data object H5 : HeadingLevel { override val rank: Int = 5 }
data object H6 : HeadingLevel { override val rank: Int = 6 }

@Serializable
enum class AutocompleteToken(val htmlValue: String) {
    Off("off"),
    Name("name"),
    Username("username"),
    Email("email"),
    Organization("organization"),
    OneTimeCode("one-time-code"),
}

@Serializable
enum class LayoutKind {
    Stack,
    Row,
    SplitGrid,
    AutoCardSubgrid,
    Panel,
    SearchLandmark,
}

@Serializable
enum class DialogCommand(val htmlCommand: String) {
    ShowModal("show-modal"),
    Close("close"),
}

@Serializable
enum class PopoverCommand(val htmlCommand: String) {
    Toggle("toggle-popover"),
    Show("show-popover"),
    Hide("hide-popover"),
}

/**
 * Strongly typed semantic UI tree. Zero raw HTML tags, zero raw CSS class strings.
 * Identical tree mounts surgically to real browser DOM (jsMain) or evaluates headlessly (jvmMain/commonMain).
 */
sealed interface SemanticNode {
    val id: NodeId
}

data class DocumentRootNode(
    override val id: NodeId,
    val title: Signal<String>,
    val themeMode: Signal<ThemeMode>,
    val header: HeaderLandmarkNode? = null,
    val main: MainLandmarkNode,
    val footer: FooterLandmarkNode? = null,
    val dialogs: List<ModalDialogNode> = emptyList(),
    val popovers: List<PopoverNode> = emptyList(),
    val contract: BlokContract? = null,
    val projectionId: ProjectionId = ProjectionId.Default,
    val boundHandles: Map<HandleId, List<NodeId>> = emptyMap(),
) : SemanticNode

data class HeaderLandmarkNode(
    override val id: NodeId,
    val children: List<SemanticNode>,
) : SemanticNode

data class MainLandmarkNode(
    override val id: NodeId,
    val headingId: String,
    val title: Signal<String>,
    val subtitle: Signal<String>? = null,
    val children: List<SemanticNode>,
) : SemanticNode

data class FooterLandmarkNode(
    override val id: NodeId,
    val children: List<SemanticNode>,
) : SemanticNode

data class SectionNode(
    override val id: NodeId,
    val headingLevel: Int,
    val heading: Signal<String>,
    val subtitle: Signal<String>? = null,
    val children: List<SemanticNode>,
    val modifier: StyleModifier = StyleModifier.Empty,
) : SemanticNode

data class LayoutContainerNode(
    override val id: NodeId,
    val kind: LayoutKind,
    val pushToEnd: Boolean = false,
    val children: List<SemanticNode>,
    val modifier: StyleModifier = StyleModifier.Empty,
) : SemanticNode

data class SubgridCardNode(
    override val id: NodeId,
    val headingLevel: Int,
    val title: Signal<String>,
    val tone: Signal<Tone>,
    val headerBadges: List<SemanticNode>,
    val body: List<SemanticNode>,
    val actions: List<SemanticNode>,
    val modifier: StyleModifier = StyleModifier.Empty,
) : SemanticNode

data class KeyedListNode<T>(
    override val id: NodeId,
    val items: Signal<List<T>>,
    val keyOf: (T) -> String,
    val layout: LayoutKind = LayoutKind.AutoCardSubgrid,
    val emptyMessage: String = "No matching items.",
    val renderItem: (key: String, itemSignal: Signal<T>) -> SemanticNode,
) : SemanticNode

data class TextNode(
    override val id: NodeId,
    val text: Signal<String>,
    val subtle: Boolean = false,
    val mono: Boolean = false,
) : SemanticNode

data class BadgeNode(
    override val id: NodeId,
    val text: Signal<String>,
    val tone: Signal<Tone>,
) : SemanticNode

data class MetricCardNode(
    override val id: NodeId,
    val label: String,
    val value: Signal<String>,
    val tone: Signal<Tone>,
    val deltaHint: Signal<String>? = null,
) : SemanticNode

data class ProgressMeterNode(
    override val id: NodeId,
    val label: String,
    val current: Signal<Double>,
    val max: Signal<Double>,
    val valueText: Signal<String>,
    val tone: Signal<Tone>,
) : SemanticNode

data class CodeSnippetNode(
    override val id: NodeId,
    val caption: String,
    val code: Signal<String>,
) : SemanticNode

/**
 * Invariant-governed action button powered by [SimulatedGuard].
 * Never duplicates `disabled = ...` expressions in UI code.
 */
data class ActionTriggerNode<I : Any>(
    override val id: NodeId,
    val label: Signal<String>,
    val accessibleName: Signal<String>,
    val tone: Signal<Tone>,
    val guard: Computed<SimulationVerdict>,
    val produceIntent: () -> I,
    val showGuardHint: Boolean = true,
    val useViewTransition: Boolean = true,
    val focusAfterId: String? = null,
) : SemanticNode

data class DialogInvokerNode(
    override val id: NodeId,
    val label: Signal<String>,
    val accessibleName: Signal<String>,
    val targetDialogId: String,
    val command: DialogCommand,
    val tone: Signal<Tone>,
    val onInvokeIntent: (() -> Any)? = null,
) : SemanticNode

data class ModalDialogNode(
    override val id: NodeId,
    val title: Signal<String>,
    val openWhen: Signal<Boolean>? = null,
    val onDismissIntent: (() -> Any)? = null,
    val children: List<SemanticNode>,
) : SemanticNode

data class PopoverInvokerNode(
    override val id: NodeId,
    val label: Signal<String>,
    val accessibleName: Signal<String>,
    val targetPopoverId: String,
    val command: PopoverCommand = PopoverCommand.Toggle,
    val tone: Signal<Tone>,
) : SemanticNode

data class PopoverNode(
    override val id: NodeId,
    val accessibleLabel: String,
    val children: List<SemanticNode>,
) : SemanticNode

data class TextFieldNode<I : Any>(
    override val id: NodeId,
    val label: String,
    val value: Signal<String>,
    val autocomplete: AutocompleteToken,
    val hint: String? = null,
    val placeholder: String? = null,
    val error: Signal<String?> = dev.blok.chronicle.constSignal(null),
    val required: Boolean = false,
    val isSearch: Boolean = false,
    val onInputIntent: (String) -> I,
) : SemanticNode

data class RangeFieldNode<I : Any>(
    override val id: NodeId,
    val label: String,
    val value: Signal<Int>,
    val min: Int,
    val max: Int,
    val step: Int,
    val hint: String? = null,
    val onChangeIntent: (Int) -> I,
) : SemanticNode

data class SegmentedOption<T>(
    val value: T,
    val label: String,
    val accessibleName: String = label,
)

data class SegmentedChoiceNode<T, I : Any>(
    override val id: NodeId,
    val groupLabel: String,
    val selected: Signal<T>,
    val options: List<SegmentedOption<T>>,
    val onSelectIntent: (T) -> I,
    val useViewTransition: Boolean = false,
) : SemanticNode

data class ConditionalNode(
    override val id: NodeId,
    val condition: Signal<Boolean>,
    val content: List<SemanticNode>,
    val keepAlive: Boolean = false,
) : SemanticNode

/**
 * Open escape hatch for custom visualizations, canvases, or domain widgets that
 * adhere to an auditable [SemanticIslandManifest] accessibility contract.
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
