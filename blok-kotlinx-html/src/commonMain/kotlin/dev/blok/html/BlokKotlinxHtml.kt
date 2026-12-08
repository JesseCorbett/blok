package dev.blok.html

import dev.blok.chronicle.NodeId
import dev.blok.chronicle.ReadScope
import dev.blok.chronicle.Signal
import dev.blok.contract.ActionHandle
import dev.blok.contract.Bound
import dev.blok.contract.ChoiceHandle
import dev.blok.contract.ChoiceHandleOption
import dev.blok.contract.HandleId
import dev.blok.contract.RangeFieldHandle
import dev.blok.contract.ReadoutHandle
import dev.blok.contract.TextFieldHandle
import dev.blok.style.StyleModifier
import dev.blok.style.SurfaceContext
import dev.blok.topology.RawHtmlBinding
import dev.blok.topology.RawHtmlNode
import dev.blok.topology.TopologyScope
import kotlinx.html.HTMLTag
import kotlinx.html.TagConsumer
import kotlinx.html.stream.appendHTML
import kotlin.math.roundToInt

/**
 * Lightweight derived [Signal] mapping a source signal through [transform] without requiring a
 * [dev.blok.chronicle.Chronicle] instance during declarative topology construction.
 */
internal class MappedHtmlSignal<S, T>(
    private val source: Signal<S>,
    override val label: String = source.label,
    private val transform: (S) -> T,
) : Signal<T> {
    override val signalId: String
        get() = "mapped:${source.signalId}"

    override fun currentUntracked(): T = transform(source.currentUntracked())

    override fun readTracked(scope: ReadScope): T = with(scope) { transform(source.value) }
}

/**
 * Explicit slot allocator and [RawHtmlBinding] registry for a single [RawHtmlNode].
 *
 * Generates deterministic `slot-0`, `slot-1`, ... markers on bound HTML elements and records
 * every bound [dev.blok.contract.ContractHandle] on the owning [TopologyScope] so
 * [dev.blok.spec.SemanticAuditor] can verify projection completeness.
 */
class RawHtmlBindingScope(
    private val topologyScope: TopologyScope,
    private val hostNodeId: NodeId,
) {
    private var slotCounter: Int = 0
    private val bindings: MutableList<RawHtmlBinding> = mutableListOf()
    private val boundHandleIds: MutableList<HandleId> = mutableListOf()
    private val deduplicatedHandles: MutableSet<HandleId> = linkedSetOf()

    /**
     * Returns the existing `data-blok-slot` key on [tag] if already assigned, or allocates
     * the next deterministic `"slot-<n>"` key and writes it onto [tag].
     */
    fun slotKeyFor(tag: HTMLTag): String {
        val existing = tag.attributes[SLOT_ATTR]
        if (!existing.isNullOrBlank()) {
            return existing
        }
        val key = "slot-${slotCounter++}"
        tag.attributes[SLOT_ATTR] = key
        return key
    }

    /**
     * Appends a [RawHtmlBinding] entry to this node's binding manifest.
     */
    fun registerBinding(binding: RawHtmlBinding) {
        bindings.add(binding)
    }

    /**
     * Records a bound [handleId] against [hostNodeId] on both this node and the enclosing [TopologyScope].
     */
    fun recordHandle(handleId: HandleId) {
        boundHandleIds.add(handleId)
        deduplicatedHandles.add(handleId)
        topologyScope.recordBoundHandle(handleId, hostNodeId)
    }

    /**
     * Records [handleId] at most once for multi-element controls (such as individual options of a
     * [ChoiceHandle]) so multiple option tags inside one [RawHtmlNode] count as one handle binding.
     */
    internal fun recordHandleOnce(handleId: HandleId) {
        if (deduplicatedHandles.add(handleId)) {
            boundHandleIds.add(handleId)
            topologyScope.recordBoundHandle(handleId, hostNodeId)
        }
    }

    /**
     * Returns an immutable snapshot of all [RawHtmlBinding]s registered in this scope.
     */
    fun bindingsSnapshot(): List<RawHtmlBinding> = bindings.toList()

    /**
     * Returns an immutable snapshot of all [HandleId]s recorded in this scope.
     */
    fun boundHandleIdsSnapshot(): List<HandleId> = boundHandleIds.toList()

    private companion object {
        const val SLOT_ATTR = "data-blok-slot"
    }
}

/**
 * Receiver-ergonomic binding context usable inside [rawHtml] (directly via [RawHtmlBuilder] or
 * via `with(bindingContext) { ... }`) so `HTMLTag` binding helpers do not need an explicit [scope] argument.
 */
open class RawHtmlContext(
    val bindingScope: RawHtmlBindingScope,
) {
    /**
     * Binds [signal] to this tag's text content and emits the initial SSR text value.
     *
     * Note: call any attribute/class bindings on this tag before calling [bindText], as emitting
     * tag content flushes the opening HTML tag in `kotlinx.html`.
     */
    fun HTMLTag.bindText(signal: Signal<String>) {
        bindText(bindingScope, signal)
    }

    /**
     * Binds a [ReadoutHandle] to this tag's text content using [ReadoutHandle.formatter] and
     * emits the initial formatted SSR text value.
     */
    fun <T> HTMLTag.bindReadout(handle: ReadoutHandle<T>): Bound<ReadoutHandle<T>> =
        bindReadout(bindingScope, handle)

    /**
     * Binds [signal] to HTML attribute [attrName], writing the initial SSR attribute when non-null.
     */
    fun HTMLTag.bindAttr(attrName: String, signal: Signal<String?>) {
        bindAttr(bindingScope, attrName, signal)
    }

    /**
     * Toggles CSS class [className] reactively from [active], adding it to the initial SSR `class`
     * attribute when `active` starts `true`.
     */
    fun HTMLTag.bindClass(className: String, active: Signal<Boolean>) {
        bindClass(bindingScope, className, active)
    }

    /**
     * Binds an [ActionHandle] trigger to this HTML tag and records its [Bound] receipt.
     */
    fun <I : Any> HTMLTag.bindAction(handle: ActionHandle<I>): Bound<ActionHandle<I>> =
        bindAction(bindingScope, handle)

    /**
     * Binds a [TextFieldHandle] to this input tag, setting its initial SSR `value` attribute.
     */
    fun <I : Any> HTMLTag.bindInput(handle: TextFieldHandle<I>): Bound<TextFieldHandle<I>> =
        bindInput(bindingScope, handle)

    /**
     * Binds a [RangeFieldHandle] to this input tag, writing `type="range"`, `min`, `max`, `step`,
     * and the initial SSR `value` attribute.
     */
    fun <I : Any> HTMLTag.bindRange(handle: RangeFieldHandle<I>): Bound<RangeFieldHandle<I>> =
        bindRange(bindingScope, handle)

    /**
     * Binds a [ChoiceHandle] to this container/select tag and records its [Bound] receipt.
     */
    fun <T, I : Any> HTMLTag.bindChoice(handle: ChoiceHandle<T, I>): Bound<ChoiceHandle<T, I>> =
        bindChoice(bindingScope, handle)

    /**
     * Binds a single [ChoiceHandleOption] belonging to [handle] to this tag (e.g. an option button or radio).
     */
    fun <T, I : Any> HTMLTag.bindChoiceOption(
        handle: ChoiceHandle<T, I>,
        option: ChoiceHandleOption<T>,
    ): Bound<ChoiceHandle<T, I>> = bindChoiceOption(bindingScope, handle, option)
}

/**
 * Builder receiver for [TopologyScope.rawHtml] combining a `kotlinx.html` [TagConsumer]
 * with [RawHtmlContext] binding helpers and the ambient [SurfaceContext].
 */
class RawHtmlBuilder internal constructor(
    val topologyScope: TopologyScope,
    bindingScope: RawHtmlBindingScope,
    val consumer: TagConsumer<StringBuilder>,
    val hostNodeId: NodeId,
) : RawHtmlContext(bindingScope), TagConsumer<StringBuilder> by consumer {
    /**
     * Explicit reference to this builder as a [RawHtmlContext] for use with `with(bindingContext) { ... }`.
     */
    val bindingContext: RawHtmlContext
        get() = this

    /**
     * Ambient [SurfaceContext] captured from the enclosing [TopologyScope].
     */
    val surfaceContext: SurfaceContext
        get() = topologyScope.surfaceContext
}

/**
 * Emits a [RawHtmlNode] built with `kotlinx.html` (`appendHTML(prettyPrint = false)`) while
 * preserving the enclosing [TopologyScope.surfaceContext] and recording all slot bindings and
 * bound [dev.blok.contract.ContractHandle]s.
 */
fun TopologyScope.rawHtml(
    id: String,
    classes: List<String> = emptyList(),
    modifier: StyleModifier = StyleModifier.Empty,
    block: RawHtmlBuilder.() -> Unit,
) {
    val hostNodeId = NodeId(id)
    val bindingScope = RawHtmlBindingScope(this, hostNodeId)
    val buffer = StringBuilder()
    val consumer = buffer.appendHTML(prettyPrint = false)
    val builder = RawHtmlBuilder(
        topologyScope = this,
        bindingScope = bindingScope,
        consumer = consumer,
        hostNodeId = hostNodeId,
    )
    builder.block()
    consumer.finalize()
    addNode(
        RawHtmlNode(
            id = hostNodeId,
            html = buffer.toString(),
            bindings = bindingScope.bindingsSnapshot(),
            surfaceContext = surfaceContext,
            boundHandleIds = bindingScope.boundHandleIdsSnapshot(),
            classes = classes,
            modifier = modifier,
        ),
    )
}

/**
 * Attaches a `data-blok-slot` marker, registers a [RawHtmlBinding.TextBinding] for [signal],
 * and renders the initial SSR text inside this [HTMLTag].
 *
 * Call attribute/class bindings on this tag before [bindText], because writing text content
 * flushes the opening tag in `kotlinx.html`.
 */
fun HTMLTag.bindText(
    scope: RawHtmlBindingScope,
    signal: Signal<String>,
) {
    val slotKey = scope.slotKeyFor(this)
    scope.registerBinding(RawHtmlBinding.TextBinding(slotKey = slotKey, text = signal))
    consumer.onTagContent(signal.currentUntracked())
}

/**
 * Attaches a `data-blok-slot` marker, binds [handle] via [RawHtmlBinding.TextBinding] using
 * [ReadoutHandle.formatter], records the handle binding on [scope], renders initial SSR text,
 * and returns a [Bound] receipt.
 */
fun <T> HTMLTag.bindReadout(
    scope: RawHtmlBindingScope,
    handle: ReadoutHandle<T>,
): Bound<ReadoutHandle<T>> {
    val slotKey = scope.slotKeyFor(this)
    val formattedSignal = MappedHtmlSignal(
        source = handle.value,
        label = handle.id.value,
        transform = handle.formatter,
    )
    scope.registerBinding(RawHtmlBinding.TextBinding(slotKey = slotKey, text = formattedSignal))
    scope.recordHandle(handle.id)
    consumer.onTagContent(formattedSignal.currentUntracked())
    return Bound(handle.id)
}

/**
 * Attaches a `data-blok-slot` marker, registers a [RawHtmlBinding.AttrBinding] for [attrName],
 * and writes the initial attribute value during SSR if [signal] currently evaluates non-null.
 */
fun HTMLTag.bindAttr(
    scope: RawHtmlBindingScope,
    attrName: String,
    signal: Signal<String?>,
) {
    require(attrName.isNotBlank()) { "Attribute name must not be blank" }
    require(!attrName.equals("data-blok-slot", ignoreCase = true)) {
        "Cannot bind over reserved 'data-blok-slot' marker attribute"
    }
    val slotKey = scope.slotKeyFor(this)
    scope.registerBinding(
        RawHtmlBinding.AttrBinding(
            slotKey = slotKey,
            attrName = attrName,
            value = signal,
        ),
    )
    val initial = signal.currentUntracked()
    if (initial != null) {
        attributes[attrName] = initial
    }
}

/**
 * Attaches a `data-blok-slot` marker, registers a [RawHtmlBinding.ClassToggleBinding] for
 * [className], and includes [className] in the initial SSR `class` attribute if [active] is `true`.
 */
fun HTMLTag.bindClass(
    scope: RawHtmlBindingScope,
    className: String,
    active: Signal<Boolean>,
) {
    require(className.isNotBlank()) { "Class name must not be blank" }
    val slotKey = scope.slotKeyFor(this)
    scope.registerBinding(
        RawHtmlBinding.ClassToggleBinding(
            slotKey = slotKey,
            className = className,
            active = active,
        ),
    )
    if (active.currentUntracked()) {
        val existing = attributes["class"]?.split(' ')?.filter { it.isNotBlank() }.orEmpty()
        if (className !in existing) {
            attributes["class"] = (existing + className).joinToString(" ")
        }
    }
}

/**
 * Attaches a `data-blok-slot` marker, registers a [RawHtmlBinding.ActionBinding] for [handle],
 * applies `disabled` for SSR when `handle.enabled` is currently `false`, records the handle
 * binding, and returns a [Bound] receipt.
 */
fun <I : Any> HTMLTag.bindAction(
    scope: RawHtmlBindingScope,
    handle: ActionHandle<I>,
): Bound<ActionHandle<I>> {
    val slotKey = scope.slotKeyFor(this)
    applyDisabledAttribute(handle.enabled)
    if (handle.pending?.currentUntracked() == true) {
        attributes["aria-busy"] = "true"
    }
    scope.registerBinding(
        RawHtmlBinding.ActionBinding(
            slotKey = slotKey,
            handleId = handle.id,
            onTrigger = handle.intent,
            enabled = handle.enabled,
        ),
    )
    scope.recordHandle(handle.id)
    return Bound(handle.id)
}

/**
 * Attaches a `data-blok-slot` marker, registers a [RawHtmlBinding.InputBinding] for [handle],
 * writes the initial SSR `value` attribute, and returns a [Bound] receipt.
 */
fun <I : Any> HTMLTag.bindInput(
    scope: RawHtmlBindingScope,
    handle: TextFieldHandle<I>,
): Bound<TextFieldHandle<I>> {
    val slotKey = scope.slotKeyFor(this)
    applyDisabledAttribute(handle.enabled)
    attributes["value"] = handle.value.currentUntracked()
    scope.registerBinding(
        RawHtmlBinding.InputBinding(
            slotKey = slotKey,
            handleId = handle.id,
            value = handle.value,
            onInput = handle.onInput,
            enabled = handle.enabled,
        ),
    )
    scope.recordHandle(handle.id)
    return Bound(handle.id)
}

/**
 * Attaches a `data-blok-slot` marker, sets `type="range"`, `min`, `max`, `step`, and initial
 * `value` attributes, registers a [RawHtmlBinding.InputBinding] converting string input to clamped
 * integers, and returns a [Bound] receipt.
 */
fun <I : Any> HTMLTag.bindRange(
    scope: RawHtmlBindingScope,
    handle: RangeFieldHandle<I>,
): Bound<RangeFieldHandle<I>> {
    val slotKey = scope.slotKeyFor(this)
    applyDisabledAttribute(handle.enabled)
    attributes["type"] = "range"
    attributes["min"] = handle.min.toString()
    attributes["max"] = handle.max.toString()
    attributes["step"] = handle.step.toString()
    attributes["value"] = handle.value.currentUntracked().toString()

    val stringValue = MappedHtmlSignal(
        source = handle.value,
        label = handle.id.value,
    ) { it.toString() }

    scope.registerBinding(
        RawHtmlBinding.InputBinding(
            slotKey = slotKey,
            handleId = handle.id,
            value = stringValue,
            onInput = { raw ->
                val parsed = raw.trim().toIntOrNull()
                    ?: raw.trim().toDoubleOrNull()?.roundToInt()
                    ?: handle.value.currentUntracked()
                handle.onChange(parsed.coerceIn(handle.min, handle.max))
            },
            enabled = handle.enabled,
        ),
    )
    scope.recordHandle(handle.id)
    return Bound(handle.id)
}

/**
 * Attaches a `data-blok-slot` marker and `data-blok-selected` SSR marker for [handle], registers
 * [RawHtmlBinding.ChoiceBinding] entries for each option in [ChoiceHandle.options], records
 * the handle binding once, and returns a [Bound] receipt.
 */
fun <T, I : Any> HTMLTag.bindChoice(
    scope: RawHtmlBindingScope,
    handle: ChoiceHandle<T, I>,
): Bound<ChoiceHandle<T, I>> {
    val slotKey = scope.slotKeyFor(this)
    applyDisabledAttribute(handle.enabled)
    val current = handle.selected.currentUntracked()
    val currentKey = handle.options.firstOrNull { it.value == current }?.key ?: current.toString()
    attributes["data-blok-selected"] = currentKey

    for (option in handle.options) {
        scope.registerBinding(
            RawHtmlBinding.ChoiceBinding(
                slotKey = slotKey,
                handleId = handle.id,
                selected = handle.selected,
                value = option.value,
                onSelect = handle.onSelect,
                enabled = handle.enabled,
            ),
        )
    }
    scope.recordHandleOnce(handle.id)
    return Bound(handle.id)
}

/**
 * Binds an individual [option] tag (for example a button inside a custom choice group) to [handle],
 * setting `aria-pressed` for SSR and recording the [ChoiceHandle] at most once per [RawHtmlNode].
 */
fun <T, I : Any> HTMLTag.bindChoiceOption(
    scope: RawHtmlBindingScope,
    handle: ChoiceHandle<T, I>,
    option: ChoiceHandleOption<T>,
): Bound<ChoiceHandle<T, I>> {
    val slotKey = scope.slotKeyFor(this)
    applyDisabledAttribute(handle.enabled)
    val selectedNow = handle.selected.currentUntracked() == option.value
    attributes["aria-pressed"] = selectedNow.toString()
    attributes["data-blok-choice-key"] = option.key
    scope.registerBinding(
        RawHtmlBinding.ChoiceBinding(
            slotKey = slotKey,
            handleId = handle.id,
            selected = handle.selected,
            value = option.value,
            onSelect = handle.onSelect,
            enabled = handle.enabled,
        ),
    )
    scope.recordHandleOnce(handle.id)
    return Bound(handle.id)
}

private fun HTMLTag.applyDisabledAttribute(enabled: Signal<Boolean>?) {
    if (enabled?.currentUntracked() == false) {
        attributes["disabled"] = "disabled"
    }
}
