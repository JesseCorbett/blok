package dev.blok.components

import dev.blok.BlokInternal
import dev.blok.chronicle.ReadScope
import dev.blok.chronicle.Signal
import dev.blok.chronicle.constSignal
import dev.blok.chronicle.map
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
import dev.blok.primitives.svg
import dev.blok.primitives.table
import dev.blok.primitives.text
import dev.blok.style.FlexAlign
import dev.blok.style.FlexDirection
import dev.blok.style.FlexJustify
import dev.blok.style.Percent
import dev.blok.style.Px
import dev.blok.style.Radii
import dev.blok.style.Rem
import dev.blok.style.RepeatAutoFit
import dev.blok.style.Space
import dev.blok.style.StyleModifier
import dev.blok.style.SurfaceTone
import dev.blok.topology.TopologyScope
import kotlin.math.roundToInt

/**
 * Semantic status tone shared across badges, progress indicators, banners, and stat items.
 */
enum class BadgeTone {
    /** Neutral informational surface without semantic urgency. */
    Neutral,

    /** Soft tinted informational emphasis backed by [SurfaceTone.Info]. */
    Info,

    /** Positive completion or healthy verification state. */
    Success,

    /** Caution or attention-required state. */
    Warning,

    /** Error, failure, or destructive risk state. */
    Danger,
}

/**
 * Descriptor for an individual metric cell rendered inside [statStrip].
 *
 * @property id Stable identifier suffix appended to the strip node ID.
 * @property label Human-readable metric title.
 * @property value Reactive formatted metric value signal.
 * @property detail Optional reactive supporting caption signal.
 * @property tone Semantic [BadgeTone] applied to the stat item surface.
 */
data class StatItem(
    val id: String,
    val label: String,
    val value: Signal<String>,
    val detail: Signal<String>? = null,
    val tone: BadgeTone = BadgeTone.Neutral,
)

/**
 * Simple text-only column descriptor for the legacy [dataTable] overload, mapping each typed
 * row item to plain display text.
 *
 * For interactive cells (status badges, links, row action buttons) or sortable columns, prefer
 * [DataTableColumn] with the Handle-First `ListHandle` [dataTable] overloads.
 *
 * @param T Row model type.
 * @property key Stable column key used in generated node IDs.
 * @property header Column header label.
 * @property cellText Pure projection extracting display text from a row item.
 */
data class DataColumn<T>(
    val key: String,
    val header: String,
    val cellText: (T) -> String,
)

/**
 * Rich column descriptor for Handle-First semantic [dataTable], supporting plain text
 * projections, reactive string signals, sortable `aria-sort` headers, custom header controls,
 * and arbitrary per-row cell topologies bound to [ItemC] contract handles (such as status badges,
 * links, and row action buttons).
 *
 * @param T Row item model type.
 * @param ItemC Per-row [BlokContract] subtype exposed to cell builders.
 * @property key Stable non-blank column identifier used in generated node IDs and sort matching.
 * @property header Non-blank column header label.
 * @property align Logical inline alignment applied to both `<th>` and `<td>` cells.
 * @property sortable Whether this column reports reactive `aria-sort` state when a `sortHandle` is bound.
 * @property sortKey Optional sort option key matched against [dev.blok.contract.ChoiceHandleOption.key]
 *   (defaults to [key]).
 * @property headerContent Optional custom header topology builder rendered inside `<th>` in place
 *   of plain [header] text.
 * @property cell Topology builder rendering the cell content inside `<td>` for each row.
 * @throws IllegalArgumentException if [key] or [header] is blank.
 */
class DataTableColumn<T, ItemC : BlokContract>(
    val key: String,
    val header: String,
    val align: CellAlign = CellAlign.Start,
    val sortable: Boolean = false,
    val sortKey: String? = null,
    val headerContent: (TopologyScope.() -> Unit)? = null,
    val cell: TopologyScope.(item: Signal<T>, itemContract: ItemC) -> Unit,
) {
    init {
        require(key.isNotBlank()) { "DataTableColumn.key must not be blank" }
        require(header.isNotBlank()) { "DataTableColumn.header must not be blank" }
    }

    /** Convenience factories for common text, reactive-text, and rich custom table columns. */
    companion object {
        /**
         * Creates a text column projecting each row model [T] to a display string.
         *
         * @param T Row item model type.
         * @param ItemC Per-row [BlokContract] subtype.
         * @param key Stable non-blank column key.
         * @param header Non-blank column header label.
         * @param align Logical inline cell alignment.
         * @param sortable Whether this column emits `aria-sort` when bound to a sort handle.
         * @param sortKey Optional explicit sort option key (defaults to [key]).
         * @param emphasis Typographic [TextEmphasis] applied to cell text.
         * @param cellText Pure projection from row model [T] to display text.
         * @return Configured [DataTableColumn].
         */
        fun <T, ItemC : BlokContract> text(
            key: String,
            header: String,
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
         *
         * @param T Row item model type.
         * @param ItemC Per-row [BlokContract] subtype.
         * @param key Stable non-blank column key.
         * @param header Non-blank column header label.
         * @param align Logical inline cell alignment.
         * @param sortable Whether this column emits `aria-sort` when bound to a sort handle.
         * @param sortKey Optional explicit sort option key (defaults to [key]).
         * @param emphasis Typographic [TextEmphasis] applied to cell text.
         * @param cellSignal Projection producing a reactive [Signal] of cell display text.
         * @return Configured [DataTableColumn].
         */
        fun <T, ItemC : BlokContract> reactiveText(
            key: String,
            header: String,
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
         *
         * @param T Row item model type.
         * @param ItemC Per-row [BlokContract] subtype.
         * @param key Stable non-blank column key.
         * @param header Non-blank column header label.
         * @param align Logical inline cell alignment.
         * @param sortable Whether this column emits `aria-sort` when bound to a sort handle.
         * @param sortKey Optional explicit sort option key (defaults to [key]).
         * @param headerContent Optional custom header cell builder.
         * @param cell Rich topology builder invoked inside `<td>` for each row.
         * @return Configured [DataTableColumn].
         */
        fun <T, ItemC : BlokContract> custom(
            key: String,
            header: String,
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
 * @param tone Semantic [BadgeTone] resolving surface, ink, and border tokens.
 * @param modifier Token-governed [StyleModifier] overrides applied to the badge surface.
 */
fun TopologyScope.statusBadge(
    id: String,
    label: Signal<String>,
    tone: BadgeTone = BadgeTone.Neutral,
    modifier: StyleModifier = StyleModifier.Empty,
) {
    surface(
        id = id,
        tone = tone.toSurfaceTone(),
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
 * Convenience [statusBadge] overload for static [String] labels.
 *
 * @param id Stable node identifier.
 * @param label Static badge label text.
 * @param tone Semantic [BadgeTone] resolving surface, ink, and border tokens.
 * @param modifier Token-governed [StyleModifier] overrides applied to the badge surface.
 */
fun TopologyScope.statusBadge(
    id: String,
    label: String,
    tone: BadgeTone = BadgeTone.Neutral,
    modifier: StyleModifier = StyleModifier.Empty,
) = statusBadge(
    id = id,
    label = constSignal(label),
    tone = tone,
    modifier = modifier,
)

/**
 * Surface-backed metric readout card displaying a label, reactive primary value, optional
 * [detail] caption, and optional [statusBadge].
 *
 * @param id Stable node identifier.
 * @param label Non-blank metric title.
 * @param value Reactive formatted metric value signal.
 * @param detail Optional reactive secondary detail signal.
 * @param tone Semantic [SurfaceTone] establishing the card's [dev.blok.style.SurfaceContext].
 * @param badgeText Optional reactive badge label rendered in the card header.
 * @param badgeTone Semantic [BadgeTone] applied when [badgeText] is provided.
 * @param modifier Token-governed [StyleModifier] overrides applied to the card surface.
 * @throws IllegalArgumentException if [label] is blank.
 */
fun TopologyScope.metricCard(
    id: String,
    label: String,
    value: Signal<String>,
    detail: Signal<String>? = null,
    tone: SurfaceTone = SurfaceTone.Surface1,
    badgeText: Signal<String>? = null,
    badgeTone: BadgeTone = BadgeTone.Neutral,
    modifier: StyleModifier = StyleModifier.Empty,
) {
    require(label.isNotBlank()) { "metricCard '$id' label must not be blank" }
    val secondaryTone = secondaryTextToneFor(tone)

    surface(
        id = id,
        tone = tone,
        padding = Space.Md,
        radius = Radii.Md,
        bordered = true,
        tag = "article",
        ariaLabel = label,
        modifier = modifier,
    ) {
        column(id = "$id.stack", gap = Space.Xs) {
            row(
                id = "$id.header",
                gap = Space.Sm,
                align = FlexAlign.Center,
                justify = FlexJustify.Between,
            ) {
                text(
                    id = "$id.label",
                    content = label,
                    tone = secondaryTone,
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
                    tone = secondaryTone,
                    emphasis = TextEmphasis.Caption,
                    tag = "p",
                )
            }
        }
    }
}

/**
 * Reactive progress indicator composed with `:blok-primitives` [column], [row], [text], and
 * an accessible [svg] gauge bar whose width and `aria-valuenow` track [value] against [max].
 *
 * @param id Stable node identifier.
 * @param label Non-blank accessible label for the progress bar.
 * @param value Reactive integer progress value signal (clamped to `0..max`).
 * @param max Positive maximum scale value (defaults to `100`).
 * @param suffix Unit suffix appended to the numeric readout (defaults to `"%"`).
 * @param tone Semantic [BadgeTone] controlling the fill bar token.
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer column.
 * @throws IllegalArgumentException if [label] is blank or [max] is less than or equal to `0`.
 */
fun TopologyScope.progressBar(
    id: String,
    label: String,
    value: Signal<Int>,
    max: Int = 100,
    suffix: String = "%",
    tone: BadgeTone = BadgeTone.Info,
    modifier: StyleModifier = StyleModifier.Empty,
) {
    require(label.isNotBlank()) { "progressBar '$id' label must not be blank" }
    require(max > 0) { "progressBar '$id' max must be > 0, got $max" }

    val widthSignal = value.mapComponentSignal<Int, String?> { current ->
        val clamped = current.coerceIn(0, max)
        val pct = ((clamped.toDouble() / max.toDouble()) * 100.0).coerceIn(0.0, 100.0)
        pct.roundToInt().toString()
    }
    val valueNowSignal = value.mapComponentSignal<Int, String?> { current ->
        current.coerceIn(0, max).toString()
    }
    val readoutSignal = value.mapComponentSignal { current ->
        val clamped = current.coerceIn(0, max)
        if (suffix == "%" && max != 100) {
            val pct = ((clamped.toDouble() / max.toDouble()) * 100.0).coerceIn(0.0, 100.0).roundToInt()
            "$pct%"
        } else if (suffix.isNotEmpty()) {
            "$clamped$suffix"
        } else {
            "$clamped / $max"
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
        svg(
            id = "$id.track",
            viewBox = "0 0 100 8",
            accessibleLabel = "$label progress",
            inlineSize = Percent(100.0),
            blockSize = Px(8),
        ) {
            rect(
                x = "0",
                y = "0",
                width = "100",
                height = "8",
                rx = "4",
                fill = "var(--blok-surface-2)",
            )
            rect(
                x = "0",
                y = "0",
                height = "8",
                rx = "4",
                fill = tone.progressFillCssVar(),
            ) {
                attr("width", widthSignal)
                attr("aria-valuemin", "0")
                attr("aria-valuemax", max.toString())
                attr("aria-valuenow", valueNowSignal)
            }
        }
    }
}

/**
 * Responsive auto-fit horizontal strip of [StatItem] metric cards built with `:blok-primitives`
 * [grid] and [metricCard].
 *
 * @param id Stable node identifier.
 * @param items Non-empty list of [StatItem] descriptors rendered as cards in the strip.
 * @param modifier Token-governed [StyleModifier] overrides applied to the grid container.
 * @throws IllegalArgumentException if [items] is empty or any [StatItem.label] is blank.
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
            val cardTone = if (item.tone == BadgeTone.Neutral) {
                SurfaceTone.Surface2
            } else {
                item.tone.toSurfaceTone()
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
 * @param caption Mandatory non-blank table caption rendered in `<caption>`.
 * @param handle Contract [ListHandle] providing reactive rows, stable keys, and per-row [ItemC] contracts.
 * @param columns Non-empty list of [DataTableColumn] descriptors projecting headers and cells.
 * @param sortHandle Contract [ChoiceHandle] selecting the active sort column; bound via [choiceGroup]
 *   and synchronized reactively with `aria-sort` on matching sortable `<th>` headers.
 * @param sortDirection Reactive [SortDirection] applied to the currently active sort column.
 * @param sortLabel Non-blank accessible legend label for the sort selector.
 * @param emptyMessage Fallback message rendered in a spanning table row when [handle] has no rows.
 * @param emptyContent Optional rich empty-state builder (such as [emptyState]) rendered when [handle] is empty.
 * @param captionVisuallyHidden Whether to visually hide `<caption>` while keeping it available to screen readers.
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer table surface.
 * @return [Bound] receipt confirming [handle] was bound to the topology.
 * @throws IllegalArgumentException if [caption] or [sortLabel] is blank, or if [columns] is empty.
 */
fun <T, ItemC : BlokContract, SortCol, I : Any> TopologyScope.dataTable(
    id: String,
    caption: String,
    handle: ListHandle<T, ItemC>,
    columns: List<DataTableColumn<T, ItemC>>,
    sortHandle: ChoiceHandle<SortCol, I>,
    sortDirection: Signal<SortDirection> = constSignal(SortDirection.Ascending),
    sortLabel: String = "Sort by",
    emptyMessage: String = "No rows.",
    emptyContent: (TopologyScope.() -> Unit)? = null,
    captionVisuallyHidden: Boolean = false,
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<ListHandle<T, ItemC>> {
    require(sortLabel.isNotBlank()) { "dataTable '$id' sortLabel must not be blank" }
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
                combineTableSignals(sortHandle.selected, sortDirection) { activeSort, dir ->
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
 *
 * @param T Row model type.
 * @param ItemC Per-row [BlokContract] subtype instantiated for each keyed row.
 * @param id Stable node identifier.
 * @param caption Mandatory non-blank table caption rendered in `<caption>`.
 * @param handle Contract [ListHandle] providing reactive rows, stable keys, and per-row [ItemC] contracts.
 * @param columns Non-empty list of [DataTableColumn] descriptors projecting headers and cells.
 * @param emptyMessage Fallback message rendered in a spanning table row when [handle] has no rows.
 * @param emptyContent Optional rich empty-state builder (such as [emptyState]) rendered when [handle] is empty.
 * @param captionVisuallyHidden Whether to visually hide `<caption>` while keeping it available to screen readers.
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer table surface.
 * @return [Bound] receipt confirming [handle] was bound to the topology.
 * @throws IllegalArgumentException if [caption] is blank or [columns] is empty.
 */
fun <T, ItemC : BlokContract> TopologyScope.dataTable(
    id: String,
    caption: String,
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
 *
 * Tables with more than 3 columns automatically wrap inside a [scrollBox] (`"$id.scroll"`) so
 * wide views scroll cleanly without overflow clipping.
 *
 * @param T Row model type.
 * @param id Stable node identifier.
 * @param caption Non-blank table caption rendered in `<caption>`.
 * @param items Reactive list signal supplying table rows.
 * @param columns Non-empty column definitions projecting each row into cell strings.
 * @param keyOf Pure function producing a unique stable key for each row item.
 * @param emptyText Message displayed when [items] is empty.
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer table surface.
 * @throws IllegalArgumentException if [caption] is blank or [columns] is empty.
 */
fun <T> TopologyScope.dataTable(
    id: String,
    caption: String,
    items: Signal<List<T>>,
    columns: List<DataColumn<T>>,
    keyOf: (T) -> String,
    emptyText: String = "No rows.",
    modifier: StyleModifier = StyleModifier.Empty,
) {
    require(caption.isNotBlank()) { "dataTable '$id' caption must not be blank" }
    require(columns.isNotEmpty()) { "dataTable '$id' requires at least one DataColumn" }

    val rowListHandle = ListHandle(
        id = HandleId("$id.rows"),
        items = items,
        keyOf = keyOf,
        itemContract = { _, _ -> EmptyRowContract },
        required = false,
        description = "$caption rows",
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
    caption: String,
    handle: ListHandle<T, ItemC>,
    columns: List<DataTableColumn<T, ItemC>>,
    sortToolbar: (TopologyScope.() -> Unit)?,
    sortSignalForColumn: (DataTableColumn<T, ItemC>) -> Signal<SortDirection>?,
    emptyMessage: String,
    emptyContent: (TopologyScope.() -> Unit)?,
    captionVisuallyHidden: Boolean,
    modifier: StyleModifier,
): Bound<ListHandle<T, ItemC>> {
    require(caption.isNotBlank()) { "dataTable '$id' caption must not be blank" }
    require(columns.isNotEmpty()) { "dataTable '$id' requires at least one column" }

    var listReceipt: Bound<ListHandle<T, ItemC>>? = null

    val renderTableElement: TopologyScope.() -> Unit = {
        table(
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
            listReceipt = tbodyKeyed(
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
    }

    surface(
        id = id,
        tone = SurfaceTone.Surface1,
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
            if (columns.size > 3) {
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
        }
    }

    return checkNotNull(listReceipt) { "dataTable '$id' failed to bind ListHandle" }
}

private fun <A, B, R> combineTableSignals(
    first: Signal<A>,
    second: Signal<B>,
    transform: (A, B) -> R,
): Signal<R> = CombinedTableSignal(first, second, transform)

@OptIn(BlokInternal::class)
private class CombinedTableSignal<A, B, R>(
    private val first: Signal<A>,
    private val second: Signal<B>,
    private val transform: (A, B) -> R,
) : Signal<R> {
    @BlokInternal
    override val signalId: String get() = "table-combined:${first.signalId}:${second.signalId}"

    override val label: String get() = "${first.label}+${second.label}"

    override fun currentUntracked(): R = transform(first.currentUntracked(), second.currentUntracked())

    @BlokInternal
    override fun readTracked(scope: ReadScope): R = with(scope) {
        transform(first.value, second.value)
    }
}
