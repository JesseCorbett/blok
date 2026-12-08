package dev.blok.components

import dev.blok.chronicle.Signal
import dev.blok.chronicle.constSignal
import dev.blok.chronicle.map
import dev.blok.contract.HandleId
import dev.blok.contract.ListHandle
import dev.blok.primitives.ScrollAxis
import dev.blok.primitives.TextEmphasis
import dev.blok.primitives.TextTone
import dev.blok.primitives.column
import dev.blok.primitives.grid
import dev.blok.primitives.keyed
import dev.blok.primitives.row
import dev.blok.primitives.scrollBox
import dev.blok.primitives.surface
import dev.blok.primitives.svg
import dev.blok.primitives.text
import dev.blok.style.FlexAlign
import dev.blok.style.FlexJustify
import dev.blok.style.Fr
import dev.blok.style.MinMax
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
 * Column descriptor for [dataTable] mapping each typed row item to cell display text.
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
 * Accessible, reactive keyed data table composed from `:blok-primitives` [surface], [grid],
 * [column], [text], and [keyed], automatically wrapped in a [scrollBox] when there are more
 * than 3 columns so wide tables scroll cleanly without overflow clipping.
 *
 * @param T Row model type.
 * @param id Stable node identifier.
 * @param caption Non-blank table caption displayed above the header row.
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

    val trackSizes = columns.map { MinMax(Rem(8.0), Fr(1.0)) }
    val rowListHandle = ListHandle(
        id = HandleId("$id.rows"),
        items = items,
        keyOf = keyOf,
        itemContract = { _, _ -> EmptyRowContract },
        required = false,
        description = "$caption rows",
    )

    val renderGridBody: TopologyScope.() -> Unit = {
        column(id = "$id.table", gap = Space.Xs) {
            surface(
                id = "$id.header.surface",
                tone = SurfaceTone.Surface2,
                padding = Space.Sm,
                radius = Radii.Sm,
                bordered = false,
                tag = "div",
            ) {
                grid(
                    id = "$id.header",
                    columns = trackSizes,
                    gap = Space.Sm,
                    align = FlexAlign.Center,
                ) {
                    for (col in columns) {
                        text(
                            id = "$id.col.${col.key}",
                            content = col.header,
                            tone = TextTone.Secondary,
                            emphasis = TextEmphasis.Label,
                            tag = "span",
                        )
                    }
                }
            }
            keyed(
                id = "$id.rows",
                handle = rowListHandle,
                emptyText = emptyText,
            ) { rowKey, itemSignal, _ ->
                surface(
                    id = "$id.row.$rowKey",
                    tone = SurfaceTone.Surface1,
                    padding = Space.Sm,
                    radius = Radii.Sm,
                    bordered = true,
                    tag = "div",
                ) {
                    grid(
                        id = "$id.row.$rowKey.cells",
                        columns = trackSizes,
                        gap = Space.Sm,
                        align = FlexAlign.Center,
                    ) {
                        for (col in columns) {
                            text(
                                id = "$id.row.$rowKey.${col.key}",
                                content = itemSignal.map { col.cellText(it) },
                                tone = TextTone.Primary,
                                emphasis = TextEmphasis.Body,
                                tag = "span",
                            )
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
            text(
                id = "$id.caption",
                content = caption,
                tone = TextTone.Primary,
                emphasis = TextEmphasis.Label,
                tag = "p",
            )
            if (columns.size > 3) {
                scrollBox(
                    id = "$id.scroll",
                    maxBlockSize = Rem(28.0),
                    axis = ScrollAxis.Both,
                ) {
                    renderGridBody()
                }
            } else {
                renderGridBody()
            }
        }
    }
}
