@file:OptIn(BlokInternal::class)

package dev.blok.html

import dev.blok.BlokInternal
import dev.blok.chronicle.Computed
import dev.blok.chronicle.NodeId
import dev.blok.chronicle.ReadScope
import dev.blok.chronicle.Signal
import dev.blok.chronicle.SimulationVerdict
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
 *
 * @param S Source signal value type.
 * @param T Transformed signal value type.
 * @property source Underlying signal whose reads are forwarded and transformed.
 * @property label Human-readable diagnostic label for this derived signal.
 * @property transform Pure projection applied to values read from [source].
 */
internal class MappedHtmlSignal<S, T>(
    private val source: Signal<S>,
    override val label: String = source.label,
    private val transform: (S) -> T,
) : Signal<T> {
    @BlokInternal
    override val signalId: String
        get() = "mapped:${source.signalId}"

    override fun currentUntracked(): T = transform(source.currentUntracked())

    @BlokInternal
    override fun readTracked(scope: ReadScope): T = with(scope) { transform(source.value) }
}

/**
 * Explicit slot allocator and [RawHtmlBinding] registry for a single [RawHtmlNode].
 *
 * Generates deterministic `slot-0`, `slot-1`, ... markers on bound HTML elements and records
 * every bound [dev.blok.contract.ContractHandle] on the owning [TopologyScope] so
 * [dev.blok.spec.SemanticAuditor] can verify projection completeness.
 *
 * @param topologyScope Enclosing [TopologyScope] receiving bound handle registrations (`null` during
 *   SSR-only re-renders where topology handles were already recorded).
 * @param hostNodeId Stable [NodeId] of the owning [RawHtmlNode].
 * @param readScope Optional [ReadScope] used during SSR re-renders to read live signal values.
 */
class RawHtmlBindingScope @BlokInternal constructor(
    private val topologyScope: TopologyScope?,
    private val hostNodeId: NodeId,
    private val readScope: ReadScope? = null,
    private val cachedSlotGuards: MutableMap<String, Computed<SimulationVerdict>?> = mutableMapOf(),
) {
    private var slotCounter: Int = 0
    private val bindings: MutableList<RawHtmlBinding> = mutableListOf()
    private val boundHandleIds: MutableList<HandleId> = mutableListOf()
    private val deduplicatedHandles: MutableSet<HandleId> = linkedSetOf()

    /**
     * Reads [signal] through [readScope] when rendering inside an active SSR [ReadScope], or via
     * [Signal.currentUntracked] during initial topology construction.
     */
    internal fun <T> read(signal: Signal<T>): T =
        if (readScope != null) with(readScope) { signal.value } else signal.currentUntracked()

    /**
     * Returns the existing `data-blok-slot` key on [tag] if already assigned, or allocates
     * the next deterministic `"slot-<n>"` key and writes it onto [tag].
     *
     * @param tag Target `kotlinx.html` [HTMLTag] receiving the slot marker attribute.
     * @return Deterministic slot key string assigned to [tag].
     */
    @BlokInternal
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
     *
     * @param binding Reactive slot binding to register for hydration and runtime updates.
     */
    @BlokInternal
    fun registerBinding(binding: RawHtmlBinding) {
        bindings.add(binding)
    }

    /**
     * Records a bound [handleId] against [hostNodeId] on both this node and the enclosing [TopologyScope].
     *
     * @param handleId Contract [HandleId] bound inside this [RawHtmlNode].
     */
    @BlokInternal
    fun recordHandle(handleId: HandleId) {
        boundHandleIds.add(handleId)
        deduplicatedHandles.add(handleId)
        topologyScope?.recordBoundHandle(handleId, hostNodeId)
    }

    /**
     * Records [handleId] at most once for multi-element controls (such as individual options of a
     * [ChoiceHandle]) so multiple option tags inside one [RawHtmlNode] count as one handle binding.
     *
     * @param handleId Contract [HandleId] to record if not already registered on this node.
     */
    internal fun recordHandleOnce(handleId: HandleId) {
        if (deduplicatedHandles.add(handleId)) {
            boundHandleIds.add(handleId)
            topologyScope?.recordBoundHandle(handleId, hostNodeId)
        }
    }

    /**
     * Derives a fallback `SimulatedGuard` for [slotKey] from the enclosing [TopologyScope] when
     * an [ActionHandle] with `autoGuard = true` was not already wired by `BlokDefinition`.
     */
    internal fun <I : Any> guardForSlot(
        slotKey: String,
        produceIntent: () -> I,
    ): Computed<SimulationVerdict>? {
        if (slotKey in cachedSlotGuards) {
            return cachedSlotGuards[slotKey]
        }
        val derived = topologyScope?.guardFor("${hostNodeId.value}.$slotKey", produceIntent)
        cachedSlotGuards[slotKey] = derived
        return derived
    }

    /**
     * Returns an immutable snapshot of all [RawHtmlBinding]s registered in this scope.
     *
     * @return Immutable list of registered [RawHtmlBinding]s in registration order.
     */
    @BlokInternal
    fun bindingsSnapshot(): List<RawHtmlBinding> = bindings.toList()

    /**
     * Returns an immutable snapshot of all [HandleId]s recorded in this scope.
     *
     * @return Immutable list of bound [HandleId]s recorded on this [RawHtmlNode].
     */
    @BlokInternal
    fun boundHandleIdsSnapshot(): List<HandleId> = boundHandleIds.toList()

    private companion object {
        const val SLOT_ATTR = "data-blok-slot"
    }
}

/**
 * Receiver-ergonomic binding context usable inside [rawHtml] (directly via [RawHtmlBuilder] or
 * via `with(bindingContext) { ... }`) so `HTMLTag` binding helpers do not need an explicit
 * [bindingScope] argument.
 *
 * @property bindingScope Underlying [RawHtmlBindingScope] tracking slot allocations and contract handles.
 */
open class RawHtmlContext(
    @BlokInternal val bindingScope: RawHtmlBindingScope,
) {
    /**
     * Binds [signal] to this tag's text content and emits the initial SSR text value.
     *
     * Note: call any attribute/class bindings on this tag before calling [bindText], as emitting
     * tag content flushes the opening HTML tag in `kotlinx.html`.
     *
     * @param signal Reactive text signal synchronized with this element's text content.
     */
    fun HTMLTag.bindText(signal: Signal<String>) {
        bindText(bindingScope, signal)
    }

    /**
     * Binds a [ReadoutHandle] to this tag's text content using [ReadoutHandle.formatter] and
     * emits the initial formatted SSR text value.
     *
     * @param T Value type carried by [handle].
     * @param handle Contract [ReadoutHandle] bound to this element's text content.
     * @return [Bound] receipt confirming [handle] was bound to this [RawHtmlNode].
     */
    fun <T> HTMLTag.bindReadout(handle: ReadoutHandle<T>): Bound<ReadoutHandle<T>> =
        bindReadout(bindingScope, handle)

    /**
     * Binds [signal] to HTML attribute [attrName], writing the initial SSR attribute when non-null.
     *
     * @param attrName Non-blank HTML attribute name (must not be `"data-blok-slot"`).
     * @param signal Reactive attribute value signal; emitting `null` removes the attribute.
     * @throws IllegalArgumentException if [attrName] is blank or targets the reserved `"data-blok-slot"` attribute.
     */
    fun HTMLTag.bindAttr(attrName: String, signal: Signal<String?>) {
        bindAttr(bindingScope, attrName, signal)
    }

    /**
     * Toggles CSS class [className] reactively from [active], adding it to the initial SSR `class`
     * attribute when `active` starts `true`.
     *
     * @param className Non-blank CSS class name to toggle.
     * @param active Reactive boolean signal controlling class presence.
     * @throws IllegalArgumentException if [className] is blank.
     */
    fun HTMLTag.bindClass(className: String, active: Signal<Boolean>) {
        bindClass(bindingScope, className, active)
    }

    /**
     * Binds an [ActionHandle] trigger to this HTML tag and records its [Bound] receipt.
     *
     * @param I Intent type produced by [handle].
     * @param handle Contract [ActionHandle] wired to this element's activation event.
     * @return [Bound] receipt confirming [handle] was bound to this [RawHtmlNode].
     */
    fun <I : Any> HTMLTag.bindAction(handle: ActionHandle<I>): Bound<ActionHandle<I>> =
        bindAction(bindingScope, handle)

    /**
     * Binds a [TextFieldHandle] to this input tag, setting its initial SSR `value` attribute.
     *
     * @param I Intent type produced by [handle].
     * @param handle Contract [TextFieldHandle] providing reactive value, enabled state, and input dispatch.
     * @return [Bound] receipt confirming [handle] was bound to this [RawHtmlNode].
     */
    fun <I : Any> HTMLTag.bindInput(handle: TextFieldHandle<I>): Bound<TextFieldHandle<I>> =
        bindInput(bindingScope, handle)

    /**
     * Binds a [RangeFieldHandle] to this input tag, writing `type="range"`, `min`, `max`, `step`,
     * and the initial SSR `value` attribute.
     *
     * @param I Intent type produced by [handle].
     * @param handle Contract [RangeFieldHandle] providing bounds, step, reactive value, and change dispatch.
     * @return [Bound] receipt confirming [handle] was bound to this [RawHtmlNode].
     */
    fun <I : Any> HTMLTag.bindRange(handle: RangeFieldHandle<I>): Bound<RangeFieldHandle<I>> =
        bindRange(bindingScope, handle)

    /**
     * Binds a [ChoiceHandle] to this container/select tag and records its [Bound] receipt.
     *
     * @param T Option value type.
     * @param I Intent type produced by [handle].
     * @param handle Contract [ChoiceHandle] providing options, current selection, and selection dispatch.
     * @return [Bound] receipt confirming [handle] was bound to this [RawHtmlNode].
     */
    fun <T, I : Any> HTMLTag.bindChoice(handle: ChoiceHandle<T, I>): Bound<ChoiceHandle<T, I>> =
        bindChoice(bindingScope, handle)

    /**
     * Binds a single [ChoiceHandleOption] belonging to [handle] to this tag (e.g. an option button or radio).
     *
     * @param T Option value type.
     * @param I Intent type produced by [handle].
     * @param handle Contract [ChoiceHandle] owning [option].
     * @param option Individual [ChoiceHandleOption] represented by this tag.
     * @return [Bound] receipt confirming [handle] was bound to this [RawHtmlNode].
     */
    fun <T, I : Any> HTMLTag.bindChoiceOption(
        handle: ChoiceHandle<T, I>,
        option: ChoiceHandleOption<T>,
    ): Bound<ChoiceHandle<T, I>> = bindChoiceOption(bindingScope, handle, option)
}

/**
 * Builder receiver for [TopologyScope.rawHtml] combining a `kotlinx.html` [TagConsumer]
 * with [RawHtmlContext] binding helpers and the ambient [SurfaceContext].
 *
 * @property topologyScope Enclosing [TopologyScope] into which the built [RawHtmlNode] is emitted.
 * @property consumer Underlying `kotlinx.html` [TagConsumer] writing HTML into a [StringBuilder].
 * @property hostNodeId Stable [NodeId] assigned to the resulting [RawHtmlNode].
 */
class RawHtmlBuilder internal constructor(
    @BlokInternal val topologyScope: TopologyScope,
    bindingScope: RawHtmlBindingScope,
    @BlokInternal val consumer: TagConsumer<StringBuilder>,
    @BlokInternal val hostNodeId: NodeId,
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
 * preserving the enclosing [SurfaceContext] and recording all slot bindings and
 * bound [dev.blok.contract.ContractHandle]s.
 *
 * @param id Stable node identifier for the emitted [RawHtmlNode].
 * @param classes Optional CSS classes attached to the host wrapper element.
 * @param modifier Token-governed [StyleModifier] overrides attached to the host wrapper.
 * @param block `kotlinx.html` + [RawHtmlContext] builder block producing HTML and slot bindings.
 */
fun TopologyScope.rawHtml(
    id: String,
    classes: List<String> = emptyList(),
    modifier: StyleModifier = StyleModifier.Empty,
    block: RawHtmlBuilder.() -> Unit,
) {
    val hostNodeId = NodeId(id)
    val slotGuards = mutableMapOf<String, Computed<SimulationVerdict>?>()
    val bindingScope = RawHtmlBindingScope(this, hostNodeId, cachedSlotGuards = slotGuards)

    fun renderFragment(activeScope: RawHtmlBindingScope): String {
        val buffer = StringBuilder()
        val consumer = buffer.appendHTML(prettyPrint = false)
        val builder = RawHtmlBuilder(
            topologyScope = this,
            bindingScope = activeScope,
            consumer = consumer,
            hostNodeId = hostNodeId,
        )
        builder.block()
        consumer.finalize()
        return buffer.toString()
    }

    val initialHtml = renderFragment(bindingScope)
    val ssrRenderer: ReadScope.() -> String = {
        val ssrScope = RawHtmlBindingScope(
            topologyScope = null,
            hostNodeId = hostNodeId,
            readScope = this,
            cachedSlotGuards = slotGuards,
        )
        renderFragment(ssrScope)
    }
    addNode(
        RawHtmlNode(
            id = hostNodeId,
            html = initialHtml,
            bindings = bindingScope.bindingsSnapshot(),
            surfaceContext = surfaceContext,
            boundHandleIds = bindingScope.boundHandleIdsSnapshot(),
            classes = classes,
            modifier = modifier,
            renderHtml = ssrRenderer,
        ),
    )
}

/**
 * Attaches a `data-blok-slot` marker, registers a [RawHtmlBinding.TextBinding] for [signal],
 * and renders the initial SSR text inside this [HTMLTag].
 *
 * Call attribute/class bindings on this tag before [bindText], because writing text content
 * flushes the opening tag in `kotlinx.html`.
 *
 * @param scope Active [RawHtmlBindingScope] tracking slots for the enclosing [RawHtmlNode].
 * @param signal Reactive text signal synchronized with this element's text content.
 */
fun HTMLTag.bindText(
    scope: RawHtmlBindingScope,
    signal: Signal<String>,
) {
    val slotKey = scope.slotKeyFor(this)
    scope.registerBinding(RawHtmlBinding.TextBinding(slotKey = slotKey, text = signal))
    consumer.onTagContent(scope.read(signal))
}

/**
 * Attaches a `data-blok-slot` marker, binds [handle] via [RawHtmlBinding.TextBinding] using
 * [ReadoutHandle.formatter], records the handle binding on [scope], renders initial SSR text,
 * and returns a [Bound] receipt.
 *
 * @param T Value type carried by [handle].
 * @param scope Active [RawHtmlBindingScope] tracking slots and handles for the enclosing [RawHtmlNode].
 * @param handle Contract [ReadoutHandle] bound to this element's text content.
 * @return [Bound] receipt confirming [handle] was bound to the enclosing [RawHtmlNode].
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
    consumer.onTagContent(scope.read(formattedSignal))
    return Bound(handle.id)
}

/**
 * Attaches a `data-blok-slot` marker, registers a [RawHtmlBinding.AttrBinding] for [attrName],
 * and writes the initial attribute value during SSR if [signal] currently evaluates non-null.
 *
 * @param scope Active [RawHtmlBindingScope] tracking slots for the enclosing [RawHtmlNode].
 * @param attrName Non-blank HTML attribute name (must not be `"data-blok-slot"`).
 * @param signal Reactive attribute value signal; emitting `null` removes the attribute.
 * @throws IllegalArgumentException if [attrName] is blank or targets the reserved `"data-blok-slot"` attribute.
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
    val initial = scope.read(signal)
    if (initial != null) {
        attributes[attrName] = initial
    } else {
        attributes.remove(attrName)
    }
}

/**
 * Attaches a `data-blok-slot` marker, registers a [RawHtmlBinding.ClassToggleBinding] for
 * [className], and includes (or removes) [className] in the initial SSR `class` attribute
 * according to [active].
 *
 * @param scope Active [RawHtmlBindingScope] tracking slots for the enclosing [RawHtmlNode].
 * @param className Non-blank CSS class name to toggle.
 * @param active Reactive boolean signal controlling class presence.
 * @throws IllegalArgumentException if [className] is blank.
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
    val existing = attributes["class"]?.split(' ')?.filter { it.isNotBlank() }.orEmpty()
    if (scope.read(active)) {
        if (className !in existing) {
            attributes["class"] = (existing + className).joinToString(" ")
        }
    } else if (className in existing) {
        val filtered = existing.filterNot { it == className }
        if (filtered.isEmpty()) attributes.remove("class") else attributes["class"] = filtered.joinToString(" ")
    }
}

/**
 * Attaches a `data-blok-slot` marker, registers a [RawHtmlBinding.ActionBinding] for [handle],
 * applies accessible `aria-disabled="true"` (keeping the control keyboard-focusable rather than
 * native `disabled`), `aria-description` / `data-blok-impact` / `data-blok-guard-status` from
 * [ActionHandle.guard], `aria-busy` from [ActionHandle.pending], and `data-blok-guard-hint` when
 * [ActionHandle.showGuardHint] is enabled, records the handle binding, and returns a [Bound] receipt.
 *
 * @param I Intent type produced by [handle].
 * @param scope Active [RawHtmlBindingScope] tracking slots and handles for the enclosing [RawHtmlNode].
 * @param handle Contract [ActionHandle] wired to this element's activation event.
 * @return [Bound] receipt confirming [handle] was bound to the enclosing [RawHtmlNode].
 */
fun <I : Any> HTMLTag.bindAction(
    scope: RawHtmlBindingScope,
    handle: ActionHandle<I>,
): Bound<ActionHandle<I>> {
    val slotKey = scope.slotKeyFor(this)
    val effectiveGuard = handle.guard ?: if (handle.autoGuard) {
        scope.guardForSlot(slotKey) { handle.intent() }
    } else {
        null
    }
    val verdict = effectiveGuard?.let { scope.read(it) }
    val pendingNow = handle.pending?.let { scope.read(it) } == true
    val additionalDisabled = handle.additionalEnabled?.let { scope.read(it) } == false
    val isDisabled = (verdict is SimulationVerdict.Blocked) || additionalDisabled || pendingNow
    if (isDisabled) {
        attributes["aria-disabled"] = "true"
    } else {
        attributes.remove("aria-disabled")
    }
    if (pendingNow) {
        attributes["aria-busy"] = "true"
    } else {
        attributes.remove("aria-busy")
    }
    if (verdict != null) {
        attributes["data-blok-guard-status"] = if (verdict.isAllowed) "allowed" else "blocked"
        when (verdict) {
            is SimulationVerdict.Blocked -> {
                attributes["aria-description"] = verdict.primaryReason
                attributes["title"] = verdict.primaryReason
                attributes.remove("data-blok-impact")
            }
            is SimulationVerdict.Allowed -> {
                attributes["data-blok-impact"] = verdict.summary
                attributes.remove("aria-description")
                attributes.remove("title")
            }
        }
    }
    if (handle.showGuardHint && effectiveGuard != null) {
        attributes["data-blok-guard-hint"] = "true"
    }
    val combinedEnabled = combineActionEnabledSignal(
        guard = effectiveGuard,
        additionalEnabled = handle.additionalEnabled,
        pending = handle.pending,
    )
    scope.registerBinding(
        RawHtmlBinding.ActionBinding(
            slotKey = slotKey,
            handleId = handle.id,
            onTrigger = handle.intent,
            enabled = combinedEnabled,
            guard = effectiveGuard,
            pending = handle.pending,
            showGuardHint = handle.showGuardHint,
        ),
    )
    scope.recordHandle(handle.id)
    return Bound(handle.id)
}

/**
 * Attaches a `data-blok-slot` marker, registers a [RawHtmlBinding.InputBinding] for [handle],
 * writes the initial SSR `value` attribute, and returns a [Bound] receipt.
 *
 * @param I Intent type produced by [handle].
 * @param scope Active [RawHtmlBindingScope] tracking slots and handles for the enclosing [RawHtmlNode].
 * @param handle Contract [TextFieldHandle] providing reactive value, enabled state, and input dispatch.
 * @return [Bound] receipt confirming [handle] was bound to the enclosing [RawHtmlNode].
 */
fun <I : Any> HTMLTag.bindInput(
    scope: RawHtmlBindingScope,
    handle: TextFieldHandle<I>,
): Bound<TextFieldHandle<I>> {
    val slotKey = scope.slotKeyFor(this)
    applyDisabledAttribute(scope, handle.enabled)
    attributes["value"] = scope.read(handle.value)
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
 *
 * @param I Intent type produced by [handle].
 * @param scope Active [RawHtmlBindingScope] tracking slots and handles for the enclosing [RawHtmlNode].
 * @param handle Contract [RangeFieldHandle] providing bounds, step, reactive value, and change dispatch.
 * @return [Bound] receipt confirming [handle] was bound to the enclosing [RawHtmlNode].
 */
fun <I : Any> HTMLTag.bindRange(
    scope: RawHtmlBindingScope,
    handle: RangeFieldHandle<I>,
): Bound<RangeFieldHandle<I>> {
    val slotKey = scope.slotKeyFor(this)
    applyDisabledAttribute(scope, handle.enabled)
    attributes["type"] = "range"
    attributes["min"] = handle.min.toString()
    attributes["max"] = handle.max.toString()
    attributes["step"] = handle.step.toString()
    attributes["value"] = scope.read(handle.value).toString()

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
 *
 * @param T Option value type.
 * @param I Intent type produced by [handle].
 * @param scope Active [RawHtmlBindingScope] tracking slots and handles for the enclosing [RawHtmlNode].
 * @param handle Contract [ChoiceHandle] providing options, current selection, and selection dispatch.
 * @return [Bound] receipt confirming [handle] was bound to the enclosing [RawHtmlNode].
 */
fun <T, I : Any> HTMLTag.bindChoice(
    scope: RawHtmlBindingScope,
    handle: ChoiceHandle<T, I>,
): Bound<ChoiceHandle<T, I>> {
    val slotKey = scope.slotKeyFor(this)
    applyDisabledAttribute(scope, handle.enabled)
    val current = scope.read(handle.selected)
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
 *
 * @param T Option value type.
 * @param I Intent type produced by [handle].
 * @param scope Active [RawHtmlBindingScope] tracking slots and handles for the enclosing [RawHtmlNode].
 * @param handle Contract [ChoiceHandle] owning [option].
 * @param option Individual [ChoiceHandleOption] represented by this tag.
 * @return [Bound] receipt confirming [handle] was bound to the enclosing [RawHtmlNode].
 */
fun <T, I : Any> HTMLTag.bindChoiceOption(
    scope: RawHtmlBindingScope,
    handle: ChoiceHandle<T, I>,
    option: ChoiceHandleOption<T>,
): Bound<ChoiceHandle<T, I>> {
    val slotKey = scope.slotKeyFor(this)
    applyDisabledAttribute(scope, handle.enabled)
    val selectedNow = scope.read(handle.selected) == option.value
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

private fun HTMLTag.applyDisabledAttribute(scope: RawHtmlBindingScope, enabled: Signal<Boolean>?) {
    if (enabled != null && !scope.read(enabled)) {
        attributes["disabled"] = "disabled"
    }
}

private fun combineActionEnabledSignal(
    guard: Computed<SimulationVerdict>?,
    additionalEnabled: Signal<Boolean>?,
    pending: Signal<Boolean>?,
): Signal<Boolean>? {
    if (guard == null && pending == null) return additionalEnabled
    return CombinedHtmlActionEnabledSignal(guard, additionalEnabled, pending)
}

private class CombinedHtmlActionEnabledSignal(
    private val guard: Computed<SimulationVerdict>?,
    private val additionalEnabled: Signal<Boolean>?,
    private val pending: Signal<Boolean>?,
) : Signal<Boolean> {
    @BlokInternal
    override val signalId: String
        get() = "html-enabled:${guard?.signalId}:${additionalEnabled?.signalId}:${pending?.signalId}"

    override val label: String
        get() = listOfNotNull(guard?.label, additionalEnabled?.label, pending?.label).joinToString("/")

    override fun currentUntracked(): Boolean {
        val guardAllowed = guard?.currentUntracked()?.isAllowed ?: true
        val extra = additionalEnabled?.currentUntracked() ?: true
        val isPending = pending?.currentUntracked() ?: false
        return guardAllowed && extra && !isPending
    }

    @BlokInternal
    override fun readTracked(scope: ReadScope): Boolean = with(scope) {
        val guardAllowed = guard?.value?.isAllowed ?: true
        val extra = additionalEnabled?.value ?: true
        val isPending = pending?.value ?: false
        guardAllowed && extra && !isPending
    }
}
