package dev.blok.components

import dev.blok.chronicle.Signal
import dev.blok.chronicle.asSignal
import dev.blok.chronicle.combine
import dev.blok.chronicle.isConstant
import dev.blok.chronicle.map
import dev.blok.components.builder.EmptyRowContract
import dev.blok.components.builder.SemanticTone
import dev.blok.components.builder.cardFrame
import dev.blok.components.builder.proportionTrackSvg
import dev.blok.components.builder.requireNonBlankIfConstant
import dev.blok.components.builder.toSurfaceTone
import dev.blok.contract.BlokContract
import dev.blok.contract.Bound
import dev.blok.contract.ChoiceHandle
import dev.blok.contract.HandleId
import dev.blok.contract.ListHandle
import dev.blok.primitives.CellAlign
import dev.blok.primitives.ScrollAxis
import dev.blok.primitives.SortDirection
import dev.blok.primitives.TableHeaderScope
import dev.blok.primitives.TextEmphasis
import dev.blok.primitives.TextTone
import dev.blok.primitives.choiceGroup
import dev.blok.primitives.column
import dev.blok.primitives.grid
import dev.blok.primitives.row
import dev.blok.primitives.scrollBox
import dev.blok.primitives.showWhen
import dev.blok.primitives.surface
import dev.blok.primitives.table
import dev.blok.primitives.text
import dev.blok.style.FlexAlign
import dev.blok.style.FlexDirection
import dev.blok.style.FlexJustify
import dev.blok.style.Radii
import dev.blok.style.Rem
import dev.blok.style.RepeatAutoFit
import dev.blok.style.Space
import dev.blok.style.StyleModifier
import dev.blok.style.SurfaceTone
import dev.blok.topology.TopologyScope
import kotlin.math.roundToInt

/**
 * Semantic status tone shared across badges, progress indicators, banners, charts, toasts, and stat items.
 */
typealias BadgeTone = SemanticTone

/**
 * Descriptor for an individual metric cell rendered inside [statStrip].
 *
 * @property id Non-blank stable identifier suffix appended to the strip node ID.
 * @property label Non-blank reactive metric title.
 * @property value Reactive formatted metric value signal.
 * @property detail Optional reactive supporting caption signal.
 * @property tone Reactive semantic [BadgeTone] applied to the stat item surface.
 * @throws IllegalArgumentException if [id] is blank or [label] is constant and blank.
 */
data class StatItem(
    val id: String,
    val label: Signal<String>,
    val value: Signal<String>,
    val detail: Signal<String>? = null,
    val tone: Signal<BadgeTone> = BadgeTone.Neutral.asSignal,
) {
    init {
        require(id.isNotBlank()) { "StatItem.id must not be blank" }
        requireNonBlankIfConstant(label) { "StatItem '$id' label must not be blank" }
    }
}

/**
 * Simple text-only column descriptor for the legacy [dataTable] overload, mapping each typed
 * row item to plain display text.
 *
 * For interactive cells (status badges, links, row action buttons) or sortable columns, prefer
 * [DataTableColumn] with the Handle-First `ListHandle` [dataTable] overloads.
 *
 * @param T Row model type.
 * @property key Stable non-blank column key used in generated node IDs.
 * @property header Non-blank reactive column header label.
 * @property cellText Pure projection extracting display text from a row item.
 * @throws IllegalArgumentException if [key] is blank or [header] is constant and blank.
 */
data class DataColumn<T>(
    val key: String,
    val header: Signal<String>,
    val cellText: (T) -> String,
) {
    init {
        require(key.isNotBlank()) { "DataColumn.key must not be blank" }
        requireNonBlankIfConstant(header) { "DataColumn '$key' header must not be blank" }
    }
}

/**
 * Rich column descriptor for Handle-First semantic [dataTable], supporting plain text
 * projections, reactive string signals, sortable `aria-sort` headers, custom header controls,
 * and arbitrary per-row cell topologies bound to [ItemC] contract handles (such as status badges,
 * links, and row action buttons).
 *
 * @param T Row item model type.
 * @param ItemC Per-row [BlokContract] subtype exposed to cell builders.
 * @property key Stable non-blank column identifier used in generated node IDs and sort matching.
 * @property header Non-blank reactive column header label.
 * @property align Logical inline alignment applied to both `<th>` and `<td>` cells.
 * @property sortable Whether this column reports reactive `aria-sort` state when a `sortHandle` is bound.
 * @property sortKey Optional sort option key matched against [dev.blok.contract.ChoiceHandleOption.key]
 *   (defaults to [key]).
 * @property headerContent Optional custom header topology builder rendered inside `<th>` in place
 *   of plain [header] text.
 * @property cell Topology builder rendering the cell content inside `<td>` for each row.
 * @throws IllegalArgumentException if [key] is blank or [header] is constant and blank.
 */
class DataTableColumn<T, ItemC : BlokContract>(
    val key: String,
    val header: Signal<String>,
    val align: CellAlign = CellAlign.Start,
    val sortable: Boolean = false,
    val sortKey: String? = null,
    val headerContent: (TopologyScope.() -> Unit)? = null,
    val cell: TopologyScope.(item: Signal<T>, itemContract: ItemC) -> Unit,
) {
    init {
        require(key.isNotBlank()) { "DataTableColumn.key must not be blank" }
        requireNonBlankIfConstant(header) { "DataTableColumn.header must not be blank" }
    }

    /** Convenience factories for common text, reactive-text, and rich custom table columns. */
    companion object {
        /**
         * Creates a text column projecting each row model [T] to a display string.
         */
        fun <T, ItemC : BlokContract> text(
            key: String,
            header: Signal<String>,
            align: CellAlign = CellAlign.Start,
            sortable: Boolean = false,
            sortKey: String? = null,
            emphasis: TextEmphasis = TextEmphasis.Body,
            cellText: (T) -> String,
        ): DataTableColumn<T, ItemC> = DataTableColumn(
            key = key,
            header = header,
            align = align,
            sortable = sortable,
            sortKey = sortKey,
        ) { itemSignal, _ ->
            text(
                id = "${this.id}.$key.text",
                content = itemSignal.map(transform = cellText),
                tone = TextTone.Primary,
                emphasis = emphasis,
                tag = "span",
            )
        }

        /**
         * Creates a reactive text column derived directly from the row's [Signal].
         */
        fun <T, ItemC : BlokContract> reactiveText(
            key: String,
            header: Signal<String>,
            align: CellAlign = CellAlign.Start,
            sortable: Boolean = false,
            sortKey: String? = null,
            emphasis: TextEmphasis = TextEmphasis.Body,
            cellSignal: (Signal<T>) -> Signal<String>,
        ): DataTableColumn<T, ItemC> = DataTableColumn(
            key = key,
            header = header,
            align = align,
            sortable = sortable,
            sortKey = sortKey,
        ) { itemSignal, _ ->
            text(
                id = "${this.id}.$key.text",
                content = cellSignal(itemSignal),
                tone = TextTone.Primary,
                emphasis = emphasis,
                tag = "span",
            )
        }

        /**
         * Creates a rich custom column rendering arbitrary `:blok-primitives` or `:blok-components`
         * controls (badges, links, action buttons) against each row's reactive [Signal] and [ItemC]
         * contract.
         */
        fun <T, ItemC : BlokContract> custom(
            key: String,
            header: Signal<String>,
            align: CellAlign = CellAlign.Start,
            sortable: Boolean = false,
            sortKey: String? = null,
            headerContent: (TopologyScope.() -> Unit)? = null,
            cell: TopologyScope.(item: Signal<T>, itemContract: ItemC) -> Unit,
        ): DataTableColumn<T, ItemC> = DataTableColumn(
            key = key,
            header = header,
            align = align,
            sortable = sortable,
            sortKey = sortKey,
            headerContent = headerContent,
            cell = cell,
        )
    }
}

/**
 * Pill-shaped semantic status badge composed from `:blok-primitives` [surface] and [text].
 *
 * @param id Stable node identifier.
 * @param label Reactive badge text signal.
 * @param tone Reactive semantic [BadgeTone] resolving surface, ink, and border tokens.
 * @param modifier Token-governed [StyleModifier] overrides applied to the badge surface.
 */
fun TopologyScope.statusBadge(
    id: String,
    label: Signal<String>,
    tone: Signal<BadgeTone> = BadgeTone.Neutral.asSignal,
    modifier: StyleModifier = StyleModifier.Empty,
) {
    surface(
        id = id,
        tone = tone.map { it.toSurfaceTone() },
        padding = Space.Xs,
        radius = Radii.Pill,
        bordered = true,
        tag = "span",
        modifier = modifier,
    ) {
        text(
            id = "$id.label",
            content = label,
            tone = TextTone.Primary,
            emphasis = TextEmphasis.Label,
            tag = "span",
        )
    }
}

/**
 * Surface-backed metric readout card displaying a label, reactive primary value, optional
 * [detail] caption, and optional [statusBadge].
 *
 * @param id Stable node identifier.
 * @param label Non-blank reactive metric title.
 * @param value Reactive formatted metric value signal.
 * @param detail Optional reactive secondary detail signal.
 * @param tone Reactive semantic [SurfaceTone] establishing the card's [dev.blok.style.SurfaceContext].
 * @param badgeText Optional reactive badge label rendered in the card header.
 * @param badgeTone Reactive semantic [BadgeTone] applied when [badgeText] is provided.
 * @param modifier Token-governed [StyleModifier] overrides applied to the card surface.
 * @throws IllegalArgumentException if [label] is constant and blank.
 */
fun TopologyScope.metricCard(
    id: String,
    label: Signal<String>,
    value: Signal<String>,
    detail: Signal<String>? = null,
    tone: Signal<SurfaceTone> = SurfaceTone.Surface1.asSignal,
    badgeText: Signal<String>? = null,
    badgeTone: Signal<BadgeTone> = BadgeTone.Neutral.asSignal,
    modifier: StyleModifier = StyleModifier.Empty,
) {
    requireNonBlankIfConstant(label) { "metricCard '$id' label must not be blank" }

    cardFrame(
        id = id,
        tone = tone,
        padding = Space.Md,
        radius = Radii.Md,
        bordered = true,
        tag = "article",
        ariaLabel = label,
        stackGap = Space.Xs,
        modifier = modifier,
    ) {
        row(
            id = "$id.header",
            gap = Space.Sm,
            align = FlexAlign.Center,
            justify = FlexJustify.Between,
        ) {
            text(
                id = "$id.label",
                content = label,
                tone = TextTone.Secondary,
                emphasis = TextEmphasis.Label,
                tag = "span",
            )
            if (badgeText != null) {
                statusBadge(
                    id = "$id.badge",
                    label = badgeText,
                    tone = badgeTone,
                )
            }
        }
        text(
            id = "$id.value",
            content = value,
            tone = TextTone.Primary,
            emphasis = TextEmphasis.Lead,
            tag = "p",
        )
        if (detail != null) {
            text(
                id = "$id.detail",
                content = detail,
                tone = TextTone.Secondary,
                emphasis = TextEmphasis.Caption,
                tag = "p",
            )
        }
    }
}

/**
 * Reactive progress indicator composed with `:blok-primitives` [column], [row], [text], and
 * an accessible [dev.blok.primitives.svg] gauge bar whose width and `aria-valuenow` track [value]
 * against [max].
 *
 * @param id Stable node identifier.
 * @param label Non-blank reactive accessible label for the progress bar.
 * @param value Reactive integer progress value signal (clamped to `0..max`).
 * @param max Reactive positive maximum scale value (defaults to `100`).
 * @param suffix Reactive unit suffix appended to the numeric readout (defaults to `"%"`).
 * @param tone Reactive semantic [BadgeTone] controlling the fill bar token.
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer column.
 * @throws IllegalArgumentException if [label] is constant and blank or [max] is constant and `<= 0`.
 */
fun TopologyScope.progressBar(
    id: String,
    label: Signal<String>,
    value: Signal<Int>,
    max: Signal<Int> = 100.asSignal,
    suffix: Signal<String> = "%".asSignal,
    tone: Signal<BadgeTone> = BadgeTone.Info.asSignal,
    modifier: StyleModifier = StyleModifier.Empty,
) {
    requireNonBlankIfConstant(label) { "progressBar '$id' label must not be blank" }
    if (max.isConstant) {
        val m = max.currentUntracked()
        require(m > 0) { "progressBar '$id' max must be > 0, got $m" }
    }

    val widthSignal: Signal<String?> = combine(value, max) { current, m ->
        val safeMax = m.coerceAtLeast(1)
        val clamped = current.coerceIn(0, safeMax)
        val pct = ((clamped.toDouble() / safeMax.toDouble()) * 100.0).coerceIn(0.0, 100.0)
        pct.roundToInt().toString()
    }
    val valueNowSignal: Signal<String?> = combine(value, max) { current, m ->
        current.coerceIn(0, m.coerceAtLeast(1)).toString()
    }
    val valueMaxSignal: Signal<String?> = max.map { it.coerceAtLeast(1).toString() }
    val readoutSignal = combine(value, combine(max, suffix) { m, s -> m to s }) { current, (m, sfx) ->
        val safeMax = m.coerceAtLeast(1)
        val clamped = current.coerceIn(0, safeMax)
        if (sfx == "%" && safeMax != 100) {
            val pct = ((clamped.toDouble() / safeMax.toDouble()) * 100.0).coerceIn(0.0, 100.0).roundToInt()
            "$pct%"
        } else if (sfx.isNotEmpty()) {
            "$clamped$sfx"
        } else {
            "$clamped / $safeMax"
        }
    }

    column(id = id, gap = Space.Xs, modifier = modifier) {
        row(
            id = "$id.header",
            gap = Space.Sm,
            align = FlexAlign.Center,
            justify = FlexJustify.Between,
        ) {
            text(
                id = "$id.label",
                content = label,
                tone = TextTone.Primary,
                emphasis = TextEmphasis.Label,
                tag = "span",
            )
            text(
                id = "$id.readout",
                content = readoutSignal,
                tone = TextTone.Secondary,
                emphasis = TextEmphasis.Code,
                tag = "span",
            )
        }
        proportionTrackSvg(
            id = "$id.track",
            accessibleLabel = label.map { "$it progress" },
            widthPct = widthSignal,
            tone = tone,
            ariaMin = "0",
            ariaMax = valueMaxSignal,
            ariaNow = valueNowSignal,
        )
    }
}

/**
 * Responsive auto-fit horizontal strip of [StatItem] metric cards built with `:blok-primitives`
 * [grid] and [metricCard].
 *
 * @param id Stable node identifier.
 * @param items Non-empty list of [StatItem] descriptors rendered as cards in the strip.
 * @param modifier Token-governed [StyleModifier] overrides applied to the grid container.
 * @throws IllegalArgumentException if [items] is empty or any [StatItem.label] is constant and blank.
 */
fun TopologyScope.statStrip(
    id: String,
    items: List<StatItem>,
    modifier: StyleModifier = StyleModifier.Empty,
) {
    require(items.isNotEmpty()) { "statStrip '$id' requires at least one StatItem" }

    grid(
        id = id,
        columns = RepeatAutoFit(Rem(12.0)),
        gap = Space.Sm,
        modifier = modifier,
    ) {
        for (item in items) {
            val cardTone = item.tone.map { t ->
                if (t == BadgeTone.Neutral) SurfaceTone.Surface2 else t.toSurfaceTone()
            }
            metricCard(
                id = "$id.${item.id}",
                label = item.label,
                value = item.value,
                detail = item.detail,
                tone = cardTone,
            )
        }
    }
}

/**
 * Handle-First semantic HTML `<table>` component composed strictly from `:blok-primitives`
 * [surface], [table], `thead`, `tbodyKeyed`, `tr`, `th`, `td`, [choiceGroup], and [scrollBox],
 * supporting sortable `aria-sort` column headers, rich per-row [ItemC] contract cells (badges,
 * links, row actions), and optional custom empty-state content.
 *
 * Tables with more than 3 columns automatically wrap inside a [scrollBox] (`ScrollAxis.Both`)
 * so wide tabular views scroll cleanly without horizontal clipping.
 *
 * @param T Row model type.
 * @param ItemC Per-row [BlokContract] subtype instantiated for each keyed row.
 * @param SortCol Domain type representing sortable columns in [sortHandle].
 * @param I Intent type dispatched by [sortHandle].
 * @param id Stable node identifier.
 * @param caption Mandatory non-blank reactive table caption rendered in `<caption>`.
 * @param handle Contract [ListHandle] providing reactive rows, stable keys, and per-row [ItemC] contracts.
 * @param columns Non-empty list of [DataTableColumn] descriptors projecting headers and cells.
 * @param sortHandle Contract [ChoiceHandle] selecting the active sort column; bound via [choiceGroup]
 *   and synchronized reactively with `aria-sort` on matching sortable `<th>` headers.
 * @param sortDirection Reactive [SortDirection] applied to the currently active sort column.
 * @param sortLabel Non-blank reactive accessible legend label for the sort selector.
 * @param emptyMessage Fallback message rendered in a spanning table row when [handle] has no rows.
 * @param emptyContent Optional rich empty-state builder (such as [emptyState]) rendered when [handle] is empty.
 * @param captionVisuallyHidden Whether to visually hide `<caption>` while keeping it available to screen readers.
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer table surface.
 * @return [Bound] receipt confirming [handle] was bound to the topology.
 * @throws IllegalArgumentException if [caption] or [sortLabel] is constant and blank, or if [columns] is empty.
 */
fun <T, ItemC : BlokContract, SortCol, I : Any> TopologyScope.dataTable(
    id: String,
    caption: Signal<String>,
    handle: ListHandle<T, ItemC>,
    columns: List<DataTableColumn<T, ItemC>>,
    sortHandle: ChoiceHandle<SortCol, I>,
    sortDirection: Signal<SortDirection> = SortDirection.Ascending.asSignal,
    sortLabel: Signal<String> = "Sort by".asSignal,
    emptyMessage: String = "No rows.",
    emptyContent: (TopologyScope.() -> Unit)? = null,
    captionVisuallyHidden: Boolean = false,
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<ListHandle<T, ItemC>> {
    requireNonBlankIfConstant(sortLabel) { "dataTable '$id' sortLabel must not be blank" }
    return renderSemanticDataTable(
        id = id,
        caption = caption,
        handle = handle,
        columns = columns,
        sortToolbar = {
            choiceGroup(
                id = "$id.sort",
                handle = sortHandle,
                label = sortLabel,
                layout = FlexDirection.Row,
            )
        },
        sortSignalForColumn = { col ->
            val targetKey = col.sortKey ?: col.key
            val matchesOption = col.sortable ||
                col.sortKey != null ||
                sortHandle.options.any { it.key.equals(targetKey, ignoreCase = true) }
            if (matchesOption) {
                combine(sortHandle.selected, sortDirection) { activeSort, dir ->
                    val activeKey = sortHandle.options
                        .firstOrNull { it.value == activeSort }
                        ?.key
                        ?: activeSort.toString()
                    if (activeKey.equals(targetKey, ignoreCase = true)) {
                        dir
                    } else {
                        SortDirection.None
                    }
                }
            } else {
                null
            }
        },
        emptyMessage = emptyMessage,
        emptyContent = emptyContent,
        captionVisuallyHidden = captionVisuallyHidden,
        modifier = modifier,
    )
}

/**
 * Handle-First semantic HTML `<table>` component without a sort handle, supporting rich per-row
 * [ItemC] contract cells (badges, links, row actions) and optional custom empty-state content.
 */
fun <T, ItemC : BlokContract> TopologyScope.dataTable(
    id: String,
    caption: Signal<String>,
    handle: ListHandle<T, ItemC>,
    columns: List<DataTableColumn<T, ItemC>>,
    emptyMessage: String = "No rows.",
    emptyContent: (TopologyScope.() -> Unit)? = null,
    captionVisuallyHidden: Boolean = false,
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<ListHandle<T, ItemC>> = renderSemanticDataTable(
    id = id,
    caption = caption,
    handle = handle,
    columns = columns,
    sortToolbar = null,
    sortSignalForColumn = { null },
    emptyMessage = emptyMessage,
    emptyContent = emptyContent,
    captionVisuallyHidden = captionVisuallyHidden,
    modifier = modifier,
)

/**
 * Backward-compatible simple text-only [dataTable] overload projecting a reactive [items] signal
 * through plain [DataColumn] descriptors onto real semantic HTML `<table>` primitives.
 */
fun <T> TopologyScope.dataTable(
    id: String,
    caption: Signal<String>,
    items: Signal<List<T>>,
    columns: List<DataColumn<T>>,
    keyOf: (T) -> String,
    emptyText: String = "No rows.",
    modifier: StyleModifier = StyleModifier.Empty,
) {
    requireNonBlankIfConstant(caption) { "dataTable '$id' caption must not be blank" }
    require(columns.isNotEmpty()) { "dataTable '$id' requires at least one DataColumn" }

    val rowListHandle = ListHandle(
        id = HandleId("$id.rows"),
        items = items,
        keyOf = keyOf,
        itemContract = { _, _ -> EmptyRowContract },
        required = false,
        description = "${caption.currentUntracked()} rows",
    )
    val richColumns = columns.map { col ->
        DataTableColumn.text<T, EmptyRowContract>(
            key = col.key,
            header = col.header,
            cellText = col.cellText,
        )
    }

    dataTable(
        id = id,
        caption = caption,
        handle = rowListHandle,
        columns = richColumns,
        emptyMessage = emptyText,
        modifier = modifier,
    )
}

private fun <T, ItemC : BlokContract> TopologyScope.renderSemanticDataTable(
    id: String,
    caption: Signal<String>,
    handle: ListHandle<T, ItemC>,
    columns: List<DataTableColumn<T, ItemC>>,
    sortToolbar: (TopologyScope.() -> Unit)?,
    sortSignalForColumn: (DataTableColumn<T, ItemC>) -> Signal<SortDirection>?,
    emptyMessage: String,
    emptyContent: (TopologyScope.() -> Unit)?,
    captionVisuallyHidden: Boolean,
    modifier: StyleModifier,
): Bound<ListHandle<T, ItemC>> {
    requireNonBlankIfConstant(caption) { "dataTable '$id' caption must not be blank" }
    require(columns.isNotEmpty()) { "dataTable '$id' requires at least one column" }

    fun TopologyScope.renderTableElement(): Bound<ListHandle<T, ItemC>> = table(
        id = "$id.table",
        caption = caption,
        captionVisuallyHidden = captionVisuallyHidden,
    ) {
        thead(id = "$id.thead") {
            tr(id = "$id.header") {
                for (col in columns) {
                    val sortSig = sortSignalForColumn(col)
                    val customHeader = col.headerContent
                    if (customHeader != null) {
                        th(
                            id = "$id.col.${col.key}",
                            scope = TableHeaderScope.Col,
                            sort = sortSig,
                            align = col.align,
                            content = customHeader,
                        )
                    } else {
                        th(
                            id = "$id.col.${col.key}",
                            label = col.header,
                            scope = TableHeaderScope.Col,
                            sort = sortSig,
                            align = col.align,
                        )
                    }
                }
            }
        }
        tbodyKeyed(
            id = "$id.rows",
            handle = handle,
            emptyText = emptyMessage,
            emptyColSpan = columns.size,
        ) { rowKey, itemSignal, itemContract ->
            tr(id = "$id.row.$rowKey") {
                for (col in columns) {
                    td(
                        id = "$id.row.$rowKey.${col.key}",
                        align = col.align,
                    ) {
                        col.cell(this, itemSignal, itemContract)
                    }
                }
            }
        }
    }

    return surface(
        id = id,
        tone = SurfaceTone.Surface1.asSignal,
        padding = Space.Md,
        radius = Radii.Md,
        bordered = true,
        tag = "section",
        ariaLabel = caption,
        modifier = modifier,
    ) {
        column(id = "$id.wrapper", gap = Space.Sm) {
            if (sortToolbar != null) {
                row(
                    id = "$id.toolbar",
                    gap = Space.Sm,
                    align = FlexAlign.Center,
                    justify = FlexJustify.Between,
                    wrap = true,
                ) {
                    sortToolbar()
                }
            }
            val boundReceipt = if (columns.size > 3) {
                scrollBox(
                    id = "$id.scroll",
                    maxBlockSize = Rem(28.0),
                    axis = ScrollAxis.Both,
                ) {
                    renderTableElement()
                }
            } else {
                renderTableElement()
            }
            if (emptyContent != null) {
                showWhen(
                    id = "$id.empty",
                    condition = handle.items.map { it.isEmpty() },
                ) {
                    emptyContent()
                }
            }
            boundReceipt
        }
    }
}
