package dev.blok.components

import dev.blok.chronicle.Signal
import dev.blok.chronicle.constSignal
import dev.blok.chronicle.map
import dev.blok.contract.ActionHandle
import dev.blok.contract.BlokContract
import dev.blok.contract.Bound
import dev.blok.contract.ChoiceHandle
import dev.blok.contract.ListHandle
import dev.blok.contract.ReadoutHandle
import dev.blok.primitives.ButtonVariant
import dev.blok.primitives.TextEmphasis
import dev.blok.primitives.TextTone
import dev.blok.primitives.button
import dev.blok.primitives.choiceGroup
import dev.blok.primitives.codeBlock
import dev.blok.primitives.column
import dev.blok.primitives.containerBox
import dev.blok.primitives.descriptionList
import dev.blok.primitives.divider
import dev.blok.primitives.heading
import dev.blok.primitives.keyed
import dev.blok.primitives.landmarkNav
import dev.blok.primitives.list
import dev.blok.primitives.row
import dev.blok.primitives.selectField
import dev.blok.primitives.showWhen
import dev.blok.primitives.surface
import dev.blok.primitives.svg
import dev.blok.primitives.text
import dev.blok.primitives.visuallyHidden
import dev.blok.style.FlexAlign
import dev.blok.style.FlexDirection
import dev.blok.style.FlexJustify
import dev.blok.style.LengthToken
import dev.blok.style.Px
import dev.blok.style.Radii
import dev.blok.style.Space
import dev.blok.style.StyleModifier
import dev.blok.style.SurfaceTone
import dev.blok.topology.LayoutKind
import dev.blok.topology.TopologyScope
import kotlin.math.roundToInt

// -----------------------------------------------------------------------------
// Pagination
// -----------------------------------------------------------------------------

/**
 * Accessible pagination bar rendered inside a semantic `<nav>` landmark, binding a reactive
 * [ReadoutHandle] summary (e.g., `"Showing 1–25 of 340"`), `Prev` / `Next` [ActionHandle]
 * buttons (automatically guarded by domain page bounds), and an optional page-size
 * [ChoiceHandle] rendered via [selectField].
 *
 * @param T Summary readout value type.
 * @param I Intent type dispatched by the bound handles.
 * @param id Stable node identifier.
 * @param summary Contract [ReadoutHandle] displaying the active page range or summary.
 * @param prevAction Contract [ActionHandle] navigating to the previous page.
 * @param nextAction Contract [ActionHandle] navigating to the next page.
 * @param pageSizeHandle Optional contract [ChoiceHandle] selecting items per page via [selectField].
 * @param pageSizeLabel Accessible label for the optional page-size dropdown.
 * @param prevLabel Visible label for the previous-page button (defaults to `"Previous"`).
 * @param nextLabel Visible label for the next-page button (defaults to `"Next"`).
 * @param ariaLabel Non-blank `<nav>` landmark label (defaults to `"Pagination"`).
 * @param modifier Token-governed [StyleModifier] overrides applied to the `<nav>` landmark.
 * @return [Bound] receipt confirming [summary] was bound to the topology.
 * @throws IllegalArgumentException if [ariaLabel], [prevLabel], [nextLabel], or [pageSizeLabel] is blank.
 */
fun <T, I : Any> TopologyScope.paginationBar(
    id: String,
    summary: ReadoutHandle<T>,
    prevAction: ActionHandle<I>,
    nextAction: ActionHandle<I>,
    pageSizeHandle: ChoiceHandle<Int, I>? = null,
    pageSizeLabel: String = "Rows per page",
    prevLabel: String = "Previous",
    nextLabel: String = "Next",
    ariaLabel: String = "Pagination",
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<ReadoutHandle<T>> {
    var summaryReceipt: Bound<ReadoutHandle<T>>? = null
    renderPaginationBar(
        id = id,
        summarySlot = {
            summaryReceipt = text(
                id = "$id.summary",
                handle = summary,
                tone = TextTone.Secondary,
                emphasis = TextEmphasis.Caption,
                tag = "p",
            )
        },
        prevAction = prevAction,
        nextAction = nextAction,
        pageSizeHandle = pageSizeHandle,
        pageSizeLabel = pageSizeLabel,
        prevLabel = prevLabel,
        nextLabel = nextLabel,
        ariaLabel = ariaLabel,
        modifier = modifier,
    )
    return checkNotNull(summaryReceipt) { "paginationBar '$id' failed to bind summary ReadoutHandle" }
}

/**
 * Convenience [paginationBar] overload accepting a plain reactive [Signal] summary string
 * instead of a [ReadoutHandle].
 *
 * @param I Intent type dispatched by the bound handles.
 * @param id Stable node identifier.
 * @param summary Reactive summary text signal (e.g., `"Page 1 of 12"`).
 * @param prevAction Contract [ActionHandle] navigating to the previous page.
 * @param nextAction Contract [ActionHandle] navigating to the next page.
 * @param pageSizeHandle Optional contract [ChoiceHandle] selecting items per page via [selectField].
 * @param pageSizeLabel Accessible label for the optional page-size dropdown.
 * @param prevLabel Visible label for the previous-page button.
 * @param nextLabel Visible label for the next-page button.
 * @param ariaLabel Non-blank `<nav>` landmark label (defaults to `"Pagination"`).
 * @param modifier Token-governed [StyleModifier] overrides applied to the `<nav>` landmark.
 */
fun <I : Any> TopologyScope.paginationBar(
    id: String,
    summary: Signal<String>,
    prevAction: ActionHandle<I>,
    nextAction: ActionHandle<I>,
    pageSizeHandle: ChoiceHandle<Int, I>? = null,
    pageSizeLabel: String = "Rows per page",
    prevLabel: String = "Previous",
    nextLabel: String = "Next",
    ariaLabel: String = "Pagination",
    modifier: StyleModifier = StyleModifier.Empty,
) {
    renderPaginationBar(
        id = id,
        summarySlot = {
            text(
                id = "$id.summary",
                content = summary,
                tone = TextTone.Secondary,
                emphasis = TextEmphasis.Caption,
                tag = "p",
            )
        },
        prevAction = prevAction,
        nextAction = nextAction,
        pageSizeHandle = pageSizeHandle,
        pageSizeLabel = pageSizeLabel,
        prevLabel = prevLabel,
        nextLabel = nextLabel,
        ariaLabel = ariaLabel,
        modifier = modifier,
    )
}

private fun <I : Any> TopologyScope.renderPaginationBar(
    id: String,
    summarySlot: TopologyScope.() -> Unit,
    prevAction: ActionHandle<I>,
    nextAction: ActionHandle<I>,
    pageSizeHandle: ChoiceHandle<Int, I>?,
    pageSizeLabel: String,
    prevLabel: String,
    nextLabel: String,
    ariaLabel: String,
    modifier: StyleModifier,
) {
    require(ariaLabel.isNotBlank()) { "paginationBar '$id' ariaLabel must not be blank" }
    require(prevLabel.isNotBlank()) { "paginationBar '$id' prevLabel must not be blank" }
    require(nextLabel.isNotBlank()) { "paginationBar '$id' nextLabel must not be blank" }
    if (pageSizeHandle != null) {
        require(pageSizeLabel.isNotBlank()) { "paginationBar '$id' pageSizeLabel must not be blank" }
    }

    landmarkNav(id = id, ariaLabel = ariaLabel, modifier = modifier) {
        surface(
            id = "$id.bar",
            tone = SurfaceTone.Surface1,
            padding = Space.Sm,
            radius = Radii.Md,
            bordered = true,
            tag = "div",
        ) {
            row(
                id = "$id.row",
                gap = Space.Md,
                align = FlexAlign.Center,
                justify = FlexJustify.Between,
                wrap = true,
            ) {
                summarySlot()
                row(
                    id = "$id.controls",
                    gap = Space.Sm,
                    align = FlexAlign.Center,
                    wrap = true,
                ) {
                    if (pageSizeHandle != null) {
                        selectField(
                            id = "$id.pageSize",
                            handle = pageSizeHandle,
                            label = pageSizeLabel,
                        )
                    }
                    button(
                        id = "$id.prev",
                        handle = prevAction,
                        label = prevLabel,
                        variant = ButtonVariant.Secondary,
                    )
                    button(
                        id = "$id.next",
                        handle = nextAction,
                        label = nextLabel,
                        variant = ButtonVariant.Secondary,
                    )
                }
            }
        }
    }
}

// -----------------------------------------------------------------------------
// Empty State
// -----------------------------------------------------------------------------

/**
 * Actionable zero-data panel composed from `:blok-primitives` [surface], centered [column],
 * optional decorative [icon] slot, [heading], supporting [description], and optional Handle-First
 * primary and secondary call-to-action buttons.
 *
 * @param I Intent type dispatched by optional CTA [ActionHandle]s.
 * @param id Stable node identifier.
 * @param title Non-blank empty-state headline.
 * @param description Reactive explanation describing why no items are shown or how to recover.
 * @param primaryAction Optional contract [ActionHandle] bound to the primary recovery CTA button.
 * @param primaryLabel Label for [primaryAction] (must be non-blank when [primaryAction] is non-null).
 * @param secondaryAction Optional contract [ActionHandle] bound to a secondary button.
 * @param secondaryLabel Label for [secondaryAction] (must be non-blank when [secondaryAction] is non-null).
 * @param icon Optional decorative icon builder (for example a `:blok-primitives` [svg] graphic).
 * @param tone Semantic [SurfaceTone] applied to the empty-state card.
 * @param headingLevel Semantic heading rank (`1..6`, defaults to `2`).
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer surface.
 * @throws IllegalArgumentException if [title] is blank or an action is provided with a blank label.
 */
fun <I : Any> TopologyScope.emptyState(
    id: String,
    title: String,
    description: Signal<String>,
    primaryAction: ActionHandle<I>? = null,
    primaryLabel: String? = null,
    secondaryAction: ActionHandle<I>? = null,
    secondaryLabel: String? = null,
    icon: (TopologyScope.() -> Unit)? = null,
    tone: SurfaceTone = SurfaceTone.Surface1,
    headingLevel: Int = 2,
    modifier: StyleModifier = StyleModifier.Empty,
) {
    require(title.isNotBlank()) { "emptyState '$id' title must not be blank" }
    if (primaryAction != null) {
        require(!primaryLabel.isNullOrBlank()) {
            "emptyState '$id' primaryLabel must not be blank when primaryAction is provided"
        }
    }
    if (secondaryAction != null) {
        require(!secondaryLabel.isNullOrBlank()) {
            "emptyState '$id' secondaryLabel must not be blank when secondaryAction is provided"
        }
    }

    val secondaryTone = secondaryTextToneFor(tone)

    surface(
        id = id,
        tone = tone,
        padding = Space.Xl,
        radius = Radii.Md,
        bordered = true,
        tag = "section",
        ariaLabel = title,
        modifier = modifier,
    ) {
        column(
            id = "$id.stack",
            gap = Space.Md,
            align = FlexAlign.Center,
        ) {
            if (icon != null) {
                icon()
            }
            heading(
                id = "$id.title",
                level = headingLevel,
                text = title,
                tone = TextTone.Primary,
            )
            text(
                id = "$id.description",
                content = description,
                tone = secondaryTone,
                emphasis = TextEmphasis.Body,
                tag = "p",
            )
            if (primaryAction != null || secondaryAction != null) {
                row(
                    id = "$id.actions",
                    gap = Space.Sm,
                    align = FlexAlign.Center,
                    justify = FlexJustify.Center,
                    wrap = true,
                ) {
                    if (secondaryAction != null && secondaryLabel != null) {
                        button(
                            id = "$id.secondary",
                            handle = secondaryAction,
                            label = secondaryLabel,
                            variant = ButtonVariant.Secondary,
                        )
                    }
                    if (primaryAction != null && primaryLabel != null) {
                        button(
                            id = "$id.primary",
                            handle = primaryAction,
                            label = primaryLabel,
                            variant = ButtonVariant.Primary,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Convenience [emptyState] overload accepting a static [String] description and optional CTA
 * [ActionHandle]s.
 *
 * @param I Intent type dispatched by optional CTA handles.
 * @param id Stable node identifier.
 * @param title Non-blank empty-state headline.
 * @param description Static supporting message.
 * @param primaryAction Optional primary CTA [ActionHandle].
 * @param primaryLabel Label for [primaryAction].
 * @param secondaryAction Optional secondary CTA [ActionHandle].
 * @param secondaryLabel Label for [secondaryAction].
 * @param icon Optional decorative icon builder.
 * @param tone Semantic [SurfaceTone] applied to the card.
 * @param headingLevel Semantic heading rank (`1..6`, defaults to `2`).
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer surface.
 */
fun <I : Any> TopologyScope.emptyState(
    id: String,
    title: String,
    description: String,
    primaryAction: ActionHandle<I>? = null,
    primaryLabel: String? = null,
    secondaryAction: ActionHandle<I>? = null,
    secondaryLabel: String? = null,
    icon: (TopologyScope.() -> Unit)? = null,
    tone: SurfaceTone = SurfaceTone.Surface1,
    headingLevel: Int = 2,
    modifier: StyleModifier = StyleModifier.Empty,
) = emptyState(
    id = id,
    title = title,
    description = constSignal(description),
    primaryAction = primaryAction,
    primaryLabel = primaryLabel,
    secondaryAction = secondaryAction,
    secondaryLabel = secondaryLabel,
    icon = icon,
    tone = tone,
    headingLevel = headingLevel,
    modifier = modifier,
)

/**
 * Non-generic informational [emptyState] overload with no interactive CTA handles.
 *
 * @param id Stable node identifier.
 * @param title Non-blank empty-state headline.
 * @param description Static supporting message.
 * @param icon Optional decorative icon builder.
 * @param tone Semantic [SurfaceTone] applied to the card.
 * @param headingLevel Semantic heading rank (`1..6`, defaults to `2`).
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer surface.
 */
fun TopologyScope.emptyState(
    id: String,
    title: String,
    description: String,
    icon: (TopologyScope.() -> Unit)? = null,
    tone: SurfaceTone = SurfaceTone.Surface1,
    headingLevel: Int = 2,
    modifier: StyleModifier = StyleModifier.Empty,
) = emptyState<Nothing>(
    id = id,
    title = title,
    description = constSignal(description),
    primaryAction = null,
    primaryLabel = null,
    secondaryAction = null,
    secondaryLabel = null,
    icon = icon,
    tone = tone,
    headingLevel = headingLevel,
    modifier = modifier,
)

// -----------------------------------------------------------------------------
// Filter Chip Bar
// -----------------------------------------------------------------------------

/**
 * Active filter chip descriptor rendered inside [filterChipBar].
 *
 * @param I Intent type dispatched when the chip's remove trigger is activated.
 * @property id Stable unique chip identifier suffix.
 * @property label Non-blank human-readable filter description (e.g., `"Region: us-east"`).
 * @property removeAction Contract [ActionHandle] dispatched to remove this active filter.
 * @property tone Semantic [BadgeTone] applied to the chip pill surface.
 * @throws IllegalArgumentException if [id] or [label] is blank.
 */
data class FilterChip<I : Any>(
    val id: String,
    val label: String,
    val removeAction: ActionHandle<I>,
    val tone: BadgeTone = BadgeTone.Neutral,
) {
    init {
        require(id.isNotBlank()) { "FilterChip.id must not be blank" }
        require(label.isNotBlank()) { "FilterChip.label must not be blank" }
    }
}

/**
 * Wrapping horizontal bar of active [FilterChip] pills—each pairing its label with a
 * disambiguated remove [ActionHandle] button (`aria-label="Remove <label>"`)—plus an optional
 * `"Clear all"` [ActionHandle] button.
 *
 * @param I Intent type dispatched by chip remove and clear-all actions.
 * @param id Stable node identifier.
 * @param chips Ordered list of active [FilterChip] descriptors.
 * @param clearAllAction Optional contract [ActionHandle] clearing all active filters.
 * @param clearAllLabel Non-blank label for [clearAllAction] (defaults to `"Clear all"`).
 * @param ariaLabel Non-blank accessible region label (defaults to `"Active filters"`).
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer container.
 * @throws IllegalArgumentException if [ariaLabel] is blank or [clearAllAction] has a blank label.
 */
fun <I : Any> TopologyScope.filterChipBar(
    id: String,
    chips: List<FilterChip<I>>,
    clearAllAction: ActionHandle<I>? = null,
    clearAllLabel: String = "Clear all",
    ariaLabel: String = "Active filters",
    modifier: StyleModifier = StyleModifier.Empty,
) {
    require(ariaLabel.isNotBlank()) { "filterChipBar '$id' ariaLabel must not be blank" }
    if (clearAllAction != null) {
        require(clearAllLabel.isNotBlank()) { "filterChipBar '$id' clearAllLabel must not be blank" }
    }

    surface(
        id = id,
        tone = SurfaceTone.Surface1,
        padding = Space.Sm,
        radius = Radii.Md,
        bordered = true,
        tag = "section",
        ariaLabel = ariaLabel,
        modifier = modifier,
    ) {
        row(
            id = "$id.row",
            gap = Space.Sm,
            align = FlexAlign.Center,
            justify = FlexJustify.Between,
            wrap = true,
        ) {
            row(
                id = "$id.chips",
                gap = Space.Xs,
                align = FlexAlign.Center,
                wrap = true,
            ) {
                for (chip in chips) {
                    surface(
                        id = "$id.chip.${chip.id}",
                        tone = chip.tone.toSurfaceTone(),
                        padding = Space.Xs,
                        radius = Radii.Pill,
                        bordered = true,
                        tag = "span",
                    ) {
                        row(
                            id = "$id.chip.${chip.id}.inner",
                            gap = Space.Xs,
                            align = FlexAlign.Center,
                            wrap = false,
                        ) {
                            text(
                                id = "$id.chip.${chip.id}.label",
                                content = chip.label,
                                tone = TextTone.Primary,
                                emphasis = TextEmphasis.Label,
                                tag = "span",
                            )
                            button(
                                id = "$id.chip.${chip.id}.remove",
                                handle = chip.removeAction,
                                label = "×",
                                variant = ButtonVariant.Ghost,
                                accessibleLabel = constSignal("Remove ${chip.label}"),
                            )
                        }
                    }
                }
            }
            if (clearAllAction != null) {
                button(
                    id = "$id.clear",
                    handle = clearAllAction,
                    label = clearAllLabel,
                    variant = ButtonVariant.Ghost,
                )
            }
        }
    }
}

/**
 * Reactive [ListHandle]-backed [filterChipBar] rendering keyed filter pills whose per-item
 * remove [ActionHandle]s live on [ItemC] and reconcile surgically as filters are added or removed.
 *
 * @param T Filter item model type.
 * @param ItemC Per-filter [BlokContract] exposing the item's remove [ActionHandle].
 * @param I Intent type dispatched by remove and optional clear-all actions.
 * @param id Stable node identifier.
 * @param handle Contract [ListHandle] supplying the active filter items and per-item contracts.
 * @param labelOf Pure projection producing the visible chip label for each filter item.
 * @param removeActionOf Selector extracting the remove [ActionHandle] from each item's [ItemC].
 * @param toneOf Optional semantic [BadgeTone] selector per filter item.
 * @param clearAllAction Optional contract [ActionHandle] clearing all active filters.
 * @param clearAllLabel Label for [clearAllAction] (defaults to `"Clear all"`).
 * @param emptyText Message displayed when no filters are active.
 * @param ariaLabel Non-blank accessible region label (defaults to `"Active filters"`).
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer container.
 * @return [Bound] receipt confirming [handle] was bound to the topology.
 */
fun <T, ItemC : BlokContract, I : Any> TopologyScope.filterChipBar(
    id: String,
    handle: ListHandle<T, ItemC>,
    labelOf: (T) -> String,
    removeActionOf: (ItemC) -> ActionHandle<I>,
    toneOf: (T) -> BadgeTone = { BadgeTone.Neutral },
    clearAllAction: ActionHandle<I>? = null,
    clearAllLabel: String = "Clear all",
    emptyText: String = "No active filters.",
    ariaLabel: String = "Active filters",
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<ListHandle<T, ItemC>> {
    require(ariaLabel.isNotBlank()) { "filterChipBar '$id' ariaLabel must not be blank" }
    if (clearAllAction != null) {
        require(clearAllLabel.isNotBlank()) { "filterChipBar '$id' clearAllLabel must not be blank" }
    }

    var listReceipt: Bound<ListHandle<T, ItemC>>? = null

    surface(
        id = id,
        tone = SurfaceTone.Surface1,
        padding = Space.Sm,
        radius = Radii.Md,
        bordered = true,
        tag = "section",
        ariaLabel = ariaLabel,
        modifier = modifier,
    ) {
        row(
            id = "$id.row",
            gap = Space.Sm,
            align = FlexAlign.Center,
            justify = FlexJustify.Between,
            wrap = true,
        ) {
            listReceipt = keyed(
                id = "$id.chips",
                handle = handle,
                layout = LayoutKind.Row,
                emptyText = emptyText,
            ) { key, itemSignal, itemContract ->
                val tone = toneOf(itemSignal.currentUntracked())
                val labelSig = itemSignal.map(transform = labelOf)
                surface(
                    id = "$id.chip.$key",
                    tone = tone.toSurfaceTone(),
                    padding = Space.Xs,
                    radius = Radii.Pill,
                    bordered = true,
                    tag = "span",
                ) {
                    row(
                        id = "$id.chip.$key.inner",
                        gap = Space.Xs,
                        align = FlexAlign.Center,
                        wrap = false,
                    ) {
                        text(
                            id = "$id.chip.$key.label",
                            content = labelSig,
                            tone = TextTone.Primary,
                            emphasis = TextEmphasis.Label,
                            tag = "span",
                        )
                        button(
                            id = "$id.chip.$key.remove",
                            handle = removeActionOf(itemContract),
                            label = "×",
                            variant = ButtonVariant.Ghost,
                            accessibleLabel = labelSig.map { "Remove $it" },
                        )
                    }
                }
            }
            if (clearAllAction != null) {
                button(
                    id = "$id.clear",
                    handle = clearAllAction,
                    label = clearAllLabel,
                    variant = ButtonVariant.Ghost,
                )
            }
        }
    }

    return checkNotNull(listReceipt) { "filterChipBar '$id' failed to bind ListHandle" }
}

// -----------------------------------------------------------------------------
// Description Card & Key-Value Grid
// -----------------------------------------------------------------------------

/**
 * Single metadata entry rendered inside [keyValueGrid] and [descriptionCard] using semantic
 * `<dt>` / `<dd>` pairs, optionally pairing the detail value with a disambiguated copy
 * [ActionHandle] button or custom rich detail slot.
 *
 * @param I Intent type dispatched by optional [copyAction].
 * @property id Stable unique entry identifier suffix.
 * @property label Non-blank term label rendered inside `<dt>`.
 * @property value Reactive string signal rendered inside `<dd>` when [content] is `null`.
 * @property emphasis Typographic [TextEmphasis] applied to [value] (for example [TextEmphasis.Code]).
 * @property copyAction Optional contract [ActionHandle] bound to a per-entry copy button.
 * @property copyLabel Visible button label for [copyAction] (defaults to `"Copy"`).
 * @property content Optional custom topology builder rendered inside `<dd>` instead of [value].
 * @throws IllegalArgumentException if [id] or [label] is blank, or if [copyAction] has a blank [copyLabel].
 */
class KeyValueItem<I : Any>(
    val id: String,
    val label: String,
    val value: Signal<String> = constSignal(""),
    val emphasis: TextEmphasis = TextEmphasis.Body,
    val copyAction: ActionHandle<I>? = null,
    val copyLabel: String = "Copy",
    val content: (TopologyScope.() -> Unit)? = null,
) {
    init {
        require(id.isNotBlank()) { "KeyValueItem.id must not be blank" }
        require(label.isNotBlank()) { "KeyValueItem.label must not be blank" }
        if (copyAction != null) {
            require(copyLabel.isNotBlank()) { "KeyValueItem '$id' copyLabel must not be blank" }
        }
    }

    /** Convenience factories for constructing read-only and copyable [KeyValueItem]s. */
    companion object {
        /**
         * Creates a static text [KeyValueItem] with no action handle.
         *
         * @param id Stable unique entry identifier suffix.
         * @param label Non-blank term label.
         * @param value Static detail text.
         * @param emphasis Typographic [TextEmphasis] for [value].
         * @return Read-only [KeyValueItem].
         */
        fun text(
            id: String,
            label: String,
            value: String,
            emphasis: TextEmphasis = TextEmphasis.Body,
        ): KeyValueItem<Nothing> = KeyValueItem(
            id = id,
            label = label,
            value = constSignal(value),
            emphasis = emphasis,
        )

        /**
         * Creates a reactive text [KeyValueItem] with no action handle.
         *
         * @param id Stable unique entry identifier suffix.
         * @param label Non-blank term label.
         * @param value Reactive detail text signal.
         * @param emphasis Typographic [TextEmphasis] for [value].
         * @return Read-only reactive [KeyValueItem].
         */
        fun reactive(
            id: String,
            label: String,
            value: Signal<String>,
            emphasis: TextEmphasis = TextEmphasis.Body,
        ): KeyValueItem<Nothing> = KeyValueItem(
            id = id,
            label = label,
            value = value,
            emphasis = emphasis,
        )

        /**
         * Creates a copyable [KeyValueItem] pairing a reactive [value] with a copy [ActionHandle].
         *
         * @param I Intent type dispatched by [copyAction].
         * @param id Stable unique entry identifier suffix.
         * @param label Non-blank term label.
         * @param value Reactive detail text signal.
         * @param copyAction Contract [ActionHandle] dispatched when the copy button is clicked.
         * @param copyLabel Visible label for the copy button (defaults to `"Copy"`).
         * @param emphasis Typographic [TextEmphasis] for [value] (defaults to [TextEmphasis.Code]).
         * @return Interactive copyable [KeyValueItem].
         */
        fun <I : Any> copyable(
            id: String,
            label: String,
            value: Signal<String>,
            copyAction: ActionHandle<I>,
            copyLabel: String = "Copy",
            emphasis: TextEmphasis = TextEmphasis.Code,
        ): KeyValueItem<I> = KeyValueItem(
            id = id,
            label = label,
            value = value,
            emphasis = emphasis,
            copyAction = copyAction,
            copyLabel = copyLabel,
        )
    }
}

/**
 * Responsive container-query `<dl>` / `<dt>` / `<dd>` metadata grid composed from `:blok-primitives`
 * [containerBox] and [descriptionList], supporting optional per-entry `"Copy"` [ActionHandle]
 * buttons with automatically disambiguated accessible labels.
 *
 * @param I Intent type dispatched by optional per-entry copy handles.
 * @param id Stable node identifier for the `<dl>` element.
 * @param items Non-empty ordered list of [KeyValueItem] metadata entries.
 * @param columns Number of grid columns (`>= 1`, defaults to `2`).
 * @param gap Spacing token between grid entries.
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer container.
 * @throws IllegalArgumentException if [items] is empty or [columns] is `< 1`.
 */
fun <I : Any> TopologyScope.keyValueGrid(
    id: String,
    items: List<KeyValueItem<I>>,
    columns: Int = 2,
    gap: LengthToken = Space.Md,
    modifier: StyleModifier = StyleModifier.Empty,
) {
    require(items.isNotEmpty()) { "keyValueGrid '$id' requires at least one KeyValueItem" }
    require(columns >= 1) { "keyValueGrid '$id' columns must be >= 1, got $columns" }

    containerBox(
        id = "$id.container",
        containerName = "kv-grid",
        modifier = modifier,
    ) {
        descriptionList(
            id = id,
            columns = columns,
            gap = gap,
        ) {
            for (item in items) {
                val customSlot = item.content
                val copyHandle = item.copyAction
                if (customSlot == null && copyHandle == null && item.emphasis == TextEmphasis.Body) {
                    entry(
                        id = "$id.${item.id}",
                        term = item.label,
                        detail = item.value,
                    )
                } else {
                    entry(
                        id = "$id.${item.id}",
                        term = item.label,
                    ) {
                        row(
                            id = "$id.${item.id}.row",
                            gap = Space.Sm,
                            align = FlexAlign.Center,
                            justify = FlexJustify.Between,
                            wrap = true,
                        ) {
                            if (customSlot != null) {
                                customSlot()
                            } else {
                                text(
                                    id = "$id.${item.id}.value",
                                    content = item.value,
                                    tone = TextTone.Primary,
                                    emphasis = item.emphasis,
                                    tag = "span",
                                )
                            }
                            if (copyHandle != null) {
                                button(
                                    id = "$id.${item.id}.copy",
                                    handle = copyHandle,
                                    label = item.copyLabel,
                                    variant = ButtonVariant.Ghost,
                                    accessibleLabel = constSignal("${item.copyLabel} ${item.label}"),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Titled [surface] card wrapping a semantic [keyValueGrid] (`<dl>/<dt>/<dd>`) for entity detail
 * summaries, receipts, deployment manifests, and audit metadata.
 *
 * @param I Intent type dispatched by optional per-entry copy handles.
 * @param id Stable node identifier.
 * @param title Non-blank card heading.
 * @param items Non-empty ordered list of [KeyValueItem] metadata entries.
 * @param subtitle Optional supporting description under [title].
 * @param columns Number of grid columns inside the `<dl>` (defaults to `2`).
 * @param tone Semantic [SurfaceTone] applied to the card surface.
 * @param headingLevel Semantic heading rank (`1..6`, defaults to `2`).
 * @param badgeText Optional reactive [statusBadge] label rendered in the card header.
 * @param badgeTone Semantic [BadgeTone] applied when [badgeText] is provided.
 * @param modifier Token-governed [StyleModifier] overrides applied to the card surface.
 * @throws IllegalArgumentException if [title] is blank, [items] is empty, or [columns] is `< 1`.
 */
fun <I : Any> TopologyScope.descriptionCard(
    id: String,
    title: String,
    items: List<KeyValueItem<I>>,
    subtitle: String? = null,
    columns: Int = 2,
    tone: SurfaceTone = SurfaceTone.Surface1,
    headingLevel: Int = 2,
    badgeText: Signal<String>? = null,
    badgeTone: BadgeTone = BadgeTone.Neutral,
    modifier: StyleModifier = StyleModifier.Empty,
) {
    require(title.isNotBlank()) { "descriptionCard '$id' title must not be blank" }
    require(items.isNotEmpty()) { "descriptionCard '$id' requires at least one KeyValueItem" }

    val secondaryTone = secondaryTextToneFor(tone)

    surface(
        id = id,
        tone = tone,
        padding = Space.Md,
        radius = Radii.Md,
        bordered = true,
        tag = "section",
        ariaLabel = title,
        modifier = modifier,
    ) {
        column(id = "$id.stack", gap = Space.Md) {
            row(
                id = "$id.header",
                gap = Space.Sm,
                align = FlexAlign.Center,
                justify = FlexJustify.Between,
                wrap = true,
            ) {
                column(id = "$id.titles", gap = Space.Xs) {
                    heading(
                        id = "$id.title",
                        level = headingLevel,
                        text = title,
                        tone = TextTone.Primary,
                    )
                    if (!subtitle.isNullOrBlank()) {
                        text(
                            id = "$id.subtitle",
                            content = subtitle,
                            tone = secondaryTone,
                            emphasis = TextEmphasis.Caption,
                            tag = "p",
                        )
                    }
                }
                if (badgeText != null) {
                    statusBadge(
                        id = "$id.badge",
                        label = badgeText,
                        tone = badgeTone,
                    )
                }
            }
            divider(id = "$id.divider")
            keyValueGrid(
                id = "$id.dl",
                items = items,
                columns = columns,
                gap = Space.Md,
            )
        }
    }
}

// -----------------------------------------------------------------------------
// Stepper & Wizard Header
// -----------------------------------------------------------------------------

/**
 * Lifecycle state of an individual step inside [stepper] and [wizardHeader].
 */
enum class StepStatus {
    /** Step has finished successfully. */
    Complete,

    /** Step is currently active. */
    Current,

    /** Step has not yet been reached. */
    Upcoming,

    /** Step cannot currently proceed (e.g., blocked by a domain invariant or `SimulatedGuard`). */
    Blocked,
}

/**
 * Step descriptor rendered inside [stepper] and [wizardHeader].
 *
 * When [status] is omitted (`null`), [stepper] derives [StepStatus.Complete],
 * [StepStatus.Current], or [StepStatus.Upcoming] reactively from the active step position.
 * Supplying an explicit [status] signal enables domain-driven [StepStatus.Blocked] indicators
 * (for example, mapped from an [ActionHandle.guard] `SimulationVerdict`).
 *
 * @param Step Domain step identifier type.
 * @property id Stable unique identifier suffix for this step.
 * @property step Domain value identifying this step.
 * @property title Non-blank human-readable step title.
 * @property description Optional concise explanation of what happens in this step.
 * @property status Optional explicit reactive [StepStatus] signal overriding positional status.
 * @throws IllegalArgumentException if [id] or [title] is blank.
 */
data class StepItem<Step>(
    val id: String,
    val step: Step,
    val title: String,
    val description: String? = null,
    val status: Signal<StepStatus>? = null,
) {
    init {
        require(id.isNotBlank()) { "StepItem.id must not be blank" }
        require(title.isNotBlank()) { "StepItem.title must not be blank" }
    }
}

/**
 * Interactive multi-step progress indicator bound to a [ChoiceHandle], rendering a contract-bound
 * step selector ([choiceGroup]) alongside a semantic ordered `<ol>` ([list]) whose step status
 * badges (`Complete`, `Current`, `Upcoming`, `Blocked`) and screen-reader `"Current step"`
 * marker update reactively as the active step changes.
 *
 * Note: Because `:blok-components` is strictly zero-privilege over `:blok-primitives` public APIs,
 * active-step state is announced via `aria-pressed` on the bound [choiceGroup] option, a reactive
 * `"Current"` [statusBadge], and a [visuallyHidden] `"Current step"` indicator inside the active
 * `<li>`.
 *
 * @param Step Domain step identifier type.
 * @param I Intent type dispatched when a step is selected.
 * @param id Stable node identifier.
 * @param steps Non-empty ordered list of [StepItem] descriptors.
 * @param stepHandle Contract [ChoiceHandle] controlling the active step.
 * @param selectorLabel Non-blank `<legend>` label for the interactive step selector.
 * @param ariaLabel Non-blank `<nav>` landmark label (defaults to `"Steps"`).
 * @param modifier Token-governed [StyleModifier] overrides applied to the `<nav>` landmark.
 * @return [Bound] receipt confirming [stepHandle] was bound to the topology.
 * @throws IllegalArgumentException if [steps] is empty or [ariaLabel]/[selectorLabel] is blank.
 */
fun <Step, I : Any> TopologyScope.stepper(
    id: String,
    steps: List<StepItem<Step>>,
    stepHandle: ChoiceHandle<Step, I>,
    selectorLabel: String = "Select step",
    ariaLabel: String = "Steps",
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<ChoiceHandle<Step, I>> {
    require(steps.isNotEmpty()) { "stepper '$id' requires at least one StepItem" }
    require(selectorLabel.isNotBlank()) { "stepper '$id' selectorLabel must not be blank" }
    require(ariaLabel.isNotBlank()) { "stepper '$id' ariaLabel must not be blank" }

    var choiceReceipt: Bound<ChoiceHandle<Step, I>>? = null

    landmarkNav(id = id, ariaLabel = ariaLabel, modifier = modifier) {
        column(id = "$id.stack", gap = Space.Sm) {
            choiceReceipt = choiceGroup(
                id = "$id.selector",
                handle = stepHandle,
                label = selectorLabel,
                layout = FlexDirection.Row,
            )
            renderOrderedStepList(
                id = "$id.list",
                steps = steps,
                activeStep = stepHandle.selected,
            )
        }
    }

    return checkNotNull(choiceReceipt) { "stepper '$id' failed to bind ChoiceHandle" }
}

/**
 * Read-only multi-step progress indicator bound to a [ReadoutHandle], rendering a semantic
 * ordered `<ol>` ([list]) with `aria-current="step"` on the active `<li>`, reactive step statuses
 * (`Complete`, `Current`, `Upcoming`, `Blocked`), and a screen-reader `"Current step"` indicator.
 *
 * @param Step Domain step identifier type.
 * @param id Stable node identifier.
 * @param steps Non-empty ordered list of [StepItem] descriptors.
 * @param currentStep Contract [ReadoutHandle] exposing the active step.
 * @param ariaLabel Non-blank `<nav>` landmark label (defaults to `"Progress steps"`).
 * @param modifier Token-governed [StyleModifier] overrides applied to the `<nav>` landmark.
 * @return [Bound] receipt confirming [currentStep] was bound to the topology.
 * @throws IllegalArgumentException if [steps] is empty or [ariaLabel] is blank.
 */
fun <Step> TopologyScope.stepper(
    id: String,
    steps: List<StepItem<Step>>,
    currentStep: ReadoutHandle<Step>,
    ariaLabel: String = "Progress steps",
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<ReadoutHandle<Step>> {
    require(steps.isNotEmpty()) { "stepper '$id' requires at least one StepItem" }
    require(ariaLabel.isNotBlank()) { "stepper '$id' ariaLabel must not be blank" }

    var readoutReceipt: Bound<ReadoutHandle<Step>>? = null

    landmarkNav(id = id, ariaLabel = ariaLabel, modifier = modifier) {
        column(id = "$id.stack", gap = Space.Sm) {
            readoutReceipt = text(
                id = "$id.current",
                handle = currentStep,
                tone = TextTone.Secondary,
                emphasis = TextEmphasis.Label,
                tag = "p",
            )
            renderOrderedStepList(
                id = "$id.list",
                steps = steps,
                activeStep = currentStep.value,
            )
        }
    }

    return checkNotNull(readoutReceipt) { "stepper '$id' failed to bind ReadoutHandle" }
}

/**
 * Multi-step wizard header panel composing a titled [surface], reactive step-counter [statusBadge],
 * completion [progressBar], and interactive [ChoiceHandle]-bound [stepper].
 *
 * @param Step Domain step identifier type.
 * @param I Intent type dispatched when a step is selected.
 * @param id Stable node identifier.
 * @param title Non-blank wizard heading.
 * @param steps Non-empty ordered list of [StepItem] descriptors.
 * @param stepHandle Contract [ChoiceHandle] controlling the active step.
 * @param subtitle Optional supporting description displayed below [title].
 * @param selectorLabel Non-blank label for the embedded step selector.
 * @param navAriaLabel Non-blank `<nav>` landmark label for the embedded [stepper].
 * @param tone Semantic [SurfaceTone] applied to the wizard header surface.
 * @param headingLevel Semantic heading rank (`1..6`, defaults to `2`).
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer surface.
 * @return [Bound] receipt confirming [stepHandle] was bound to the topology.
 * @throws IllegalArgumentException if [title] is blank or [steps] is empty.
 */
fun <Step, I : Any> TopologyScope.wizardHeader(
    id: String,
    title: String,
    steps: List<StepItem<Step>>,
    stepHandle: ChoiceHandle<Step, I>,
    subtitle: String? = null,
    selectorLabel: String = "Wizard steps",
    navAriaLabel: String = "$title steps",
    tone: SurfaceTone = SurfaceTone.Surface1,
    headingLevel: Int = 2,
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<ChoiceHandle<Step, I>> {
    require(title.isNotBlank()) { "wizardHeader '$id' title must not be blank" }
    require(steps.isNotEmpty()) { "wizardHeader '$id' requires at least one StepItem" }

    var receipt: Bound<ChoiceHandle<Step, I>>? = null
    renderWizardHeaderFrame(
        id = id,
        title = title,
        subtitle = subtitle,
        steps = steps,
        activeStep = stepHandle.selected,
        tone = tone,
        headingLevel = headingLevel,
        modifier = modifier,
    ) {
        receipt = stepper(
            id = "$id.stepper",
            steps = steps,
            stepHandle = stepHandle,
            selectorLabel = selectorLabel,
            ariaLabel = navAriaLabel,
        )
    }
    return checkNotNull(receipt) { "wizardHeader '$id' failed to bind ChoiceHandle" }
}

/**
 * Read-only [wizardHeader] overload bound to a [ReadoutHandle] for linear or externally driven
 * multi-step workflows (such as deployment pipelines or verification runs).
 *
 * @param Step Domain step identifier type.
 * @param id Stable node identifier.
 * @param title Non-blank wizard heading.
 * @param steps Non-empty ordered list of [StepItem] descriptors.
 * @param currentStep Contract [ReadoutHandle] exposing the active step.
 * @param subtitle Optional supporting description displayed below [title].
 * @param navAriaLabel Non-blank `<nav>` landmark label for the embedded [stepper].
 * @param tone Semantic [SurfaceTone] applied to the wizard header surface.
 * @param headingLevel Semantic heading rank (`1..6`, defaults to `2`).
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer surface.
 * @return [Bound] receipt confirming [currentStep] was bound to the topology.
 * @throws IllegalArgumentException if [title] is blank or [steps] is empty.
 */
fun <Step> TopologyScope.wizardHeader(
    id: String,
    title: String,
    steps: List<StepItem<Step>>,
    currentStep: ReadoutHandle<Step>,
    subtitle: String? = null,
    navAriaLabel: String = "$title steps",
    tone: SurfaceTone = SurfaceTone.Surface1,
    headingLevel: Int = 2,
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<ReadoutHandle<Step>> {
    require(title.isNotBlank()) { "wizardHeader '$id' title must not be blank" }
    require(steps.isNotEmpty()) { "wizardHeader '$id' requires at least one StepItem" }

    var receipt: Bound<ReadoutHandle<Step>>? = null
    renderWizardHeaderFrame(
        id = id,
        title = title,
        subtitle = subtitle,
        steps = steps,
        activeStep = currentStep.value,
        tone = tone,
        headingLevel = headingLevel,
        modifier = modifier,
    ) {
        receipt = stepper(
            id = "$id.stepper",
            steps = steps,
            currentStep = currentStep,
            ariaLabel = navAriaLabel,
        )
    }
    return checkNotNull(receipt) { "wizardHeader '$id' failed to bind ReadoutHandle" }
}

private fun <Step> TopologyScope.renderWizardHeaderFrame(
    id: String,
    title: String,
    subtitle: String?,
    steps: List<StepItem<Step>>,
    activeStep: Signal<Step>,
    tone: SurfaceTone,
    headingLevel: Int,
    modifier: StyleModifier,
    stepperSlot: TopologyScope.() -> Unit,
) {
    val secondaryTone = secondaryTextToneFor(tone)
    val counterSignal = activeStep.map { active ->
        val idx = steps.indexOfFirst { it.step == active }.coerceAtLeast(0)
        "Step ${idx + 1} of ${steps.size}"
    }
    val pctSignal = activeStep.map { active ->
        val idx = steps.indexOfFirst { it.step == active }.coerceAtLeast(0)
        (((idx + 1).toDouble() / steps.size.toDouble()) * 100.0).roundToInt().coerceIn(0, 100)
    }

    surface(
        id = id,
        tone = tone,
        padding = Space.Lg,
        radius = Radii.Md,
        bordered = true,
        tag = "section",
        ariaLabel = title,
        modifier = modifier,
    ) {
        column(id = "$id.stack", gap = Space.Md) {
            row(
                id = "$id.header",
                gap = Space.Sm,
                align = FlexAlign.Center,
                justify = FlexJustify.Between,
                wrap = true,
            ) {
                column(id = "$id.titles", gap = Space.Xs) {
                    heading(
                        id = "$id.title",
                        level = headingLevel,
                        text = title,
                        tone = TextTone.Primary,
                    )
                    if (!subtitle.isNullOrBlank()) {
                        text(
                            id = "$id.subtitle",
                            content = subtitle,
                            tone = secondaryTone,
                            emphasis = TextEmphasis.Caption,
                            tag = "p",
                        )
                    }
                }
                statusBadge(
                    id = "$id.counter",
                    label = counterSignal,
                    tone = BadgeTone.Info,
                )
            }
            progressBar(
                id = "$id.progress",
                label = "$title progress",
                value = pctSignal,
                max = 100,
                suffix = "%",
                tone = BadgeTone.Info,
            )
            stepperSlot()
        }
    }
}

private fun <Step> TopologyScope.renderOrderedStepList(
    id: String,
    steps: List<StepItem<Step>>,
    activeStep: Signal<Step>,
) {
    list(id = id, ordered = true, gap = Space.Sm) {
        steps.forEachIndexed { index, stepItem ->
            val resolvedStatus: Signal<StepStatus> = stepItem.status ?: activeStep.map { active ->
                val activeIdx = steps.indexOfFirst { it.step == active }
                when {
                    activeIdx < 0 -> StepStatus.Upcoming
                    index < activeIdx -> StepStatus.Complete
                    index == activeIdx -> StepStatus.Current
                    else -> StepStatus.Upcoming
                }
            }
            val initialTone = resolvedStatus.currentUntracked().toBadgeTone()

            item(
                id = "$id.${stepItem.id}",
                ariaCurrent = resolvedStatus.map { if (it == StepStatus.Current) "step" else null },
            ) {
                surface(
                    id = "$id.${stepItem.id}.card",
                    tone = SurfaceTone.Surface1,
                    padding = Space.Sm,
                    radius = Radii.Sm,
                    bordered = true,
                    tag = "div",
                ) {
                    row(
                        id = "$id.${stepItem.id}.row",
                        gap = Space.Sm,
                        align = FlexAlign.Center,
                        justify = FlexJustify.Between,
                        wrap = true,
                    ) {
                        column(id = "$id.${stepItem.id}.body", gap = Space.Xs) {
                            text(
                                id = "$id.${stepItem.id}.title",
                                content = "${index + 1}. ${stepItem.title}",
                                tone = TextTone.Primary,
                                emphasis = TextEmphasis.Label,
                                tag = "span",
                            )
                            if (!stepItem.description.isNullOrBlank()) {
                                text(
                                    id = "$id.${stepItem.id}.desc",
                                    content = stepItem.description,
                                    tone = TextTone.Secondary,
                                    emphasis = TextEmphasis.Caption,
                                    tag = "p",
                                )
                            }
                        }
                        row(
                            id = "$id.${stepItem.id}.status.wrap",
                            gap = Space.Xs,
                            align = FlexAlign.Center,
                        ) {
                            showWhen(
                                id = "$id.${stepItem.id}.current.sr",
                                condition = resolvedStatus.map { it == StepStatus.Current },
                            ) {
                                visuallyHidden(
                                    id = "$id.${stepItem.id}.current.text",
                                    text = "Current step",
                                )
                            }
                            statusBadge(
                                id = "$id.${stepItem.id}.status",
                                label = resolvedStatus.map { it.displayLabel() },
                                tone = initialTone,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun StepStatus.displayLabel(): String = when (this) {
    StepStatus.Complete -> "Complete"
    StepStatus.Current -> "Current"
    StepStatus.Upcoming -> "Upcoming"
    StepStatus.Blocked -> "Blocked"
}

private fun StepStatus.toBadgeTone(): BadgeTone = when (this) {
    StepStatus.Complete -> BadgeTone.Success
    StepStatus.Current -> BadgeTone.Info
    StepStatus.Upcoming -> BadgeTone.Neutral
    StepStatus.Blocked -> BadgeTone.Danger
}

// -----------------------------------------------------------------------------
// Timeline Feed & Activity Log
// -----------------------------------------------------------------------------

/**
 * Single chronological audit or activity record rendered inside [timelineFeed] and [activityLog].
 *
 * @property id Stable unique entry identifier suffix.
 * @property timestamp Human-readable timestamp rendered inside a semantic `<time>` element.
 * @property actor Human, service, or agent name displayed in an actor [statusBadge].
 * @property actorTone Semantic [BadgeTone] applied to the actor badge and timeline marker dot.
 * @property title Non-blank event headline.
 * @property detail Optional descriptive body copy explaining the event.
 * @property diffSnippet Optional monospace diff or payload snippet rendered via [codeBlock].
 * @property diffLanguage Optional syntax language hint for [diffSnippet] (defaults to `"diff"`).
 * @throws IllegalArgumentException if [id], [timestamp], [actor], or [title] is blank.
 */
data class TimelineEntry(
    val id: String,
    val timestamp: String,
    val actor: String,
    val actorTone: BadgeTone = BadgeTone.Neutral,
    val title: String,
    val detail: String? = null,
    val diffSnippet: String? = null,
    val diffLanguage: String? = "diff",
) {
    init {
        require(id.isNotBlank()) { "TimelineEntry.id must not be blank" }
        require(timestamp.isNotBlank()) { "TimelineEntry.timestamp must not be blank" }
        require(actor.isNotBlank()) { "TimelineEntry.actor must not be blank" }
        require(title.isNotBlank()) { "TimelineEntry.title must not be blank" }
    }
}

/**
 * Chronological vertical timeline rendered as a semantic ordered `<ol>` ([list]), displaying a
 * decorative marker dot, actor [statusBadge], semantic `<time>` timestamp, event title, optional
 * detail copy, and optional monospace [codeBlock] diff snippets.
 *
 * When [entries] is empty, renders an [emptyState] fallback with [emptyMessage].
 *
 * @param id Stable node identifier.
 * @param entries Ordered list of [TimelineEntry] records.
 * @param title Optional heading displayed above the feed.
 * @param emptyTitle Fallback heading when [entries] is empty (defaults to `"No activity"`).
 * @param emptyMessage Fallback description when [entries] is empty.
 * @param headingLevel Semantic heading rank for [title] (defaults to `2`).
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer container.
 */
fun TopologyScope.timelineFeed(
    id: String,
    entries: List<TimelineEntry>,
    title: String? = null,
    emptyTitle: String = "No activity",
    emptyMessage: String = "No events have been recorded yet.",
    headingLevel: Int = 2,
    modifier: StyleModifier = StyleModifier.Empty,
) {
    val regionLabel = title?.takeIf { it.isNotBlank() } ?: "Timeline"

    surface(
        id = id,
        tone = SurfaceTone.Surface1,
        padding = Space.Md,
        radius = Radii.Md,
        bordered = true,
        tag = "section",
        ariaLabel = regionLabel,
        modifier = modifier,
    ) {
        column(id = "$id.stack", gap = Space.Md) {
            if (!title.isNullOrBlank()) {
                heading(
                    id = "$id.title",
                    level = headingLevel,
                    text = title,
                    tone = TextTone.Primary,
                )
            }
            if (entries.isEmpty()) {
                emptyState(
                    id = "$id.empty",
                    title = emptyTitle,
                    description = emptyMessage,
                    headingLevel = (headingLevel + 1).coerceAtMost(6),
                )
            } else {
                list(id = "$id.list", ordered = true, gap = Space.Md) {
                    for (entry in entries) {
                        item(id = "$id.${entry.id}") {
                            renderTimelineEntryCard(
                                entryId = "$id.${entry.id}",
                                entry = entry,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Semantic alias for [timelineFeed] pre-configured for operational audit trails and activity logs.
 *
 * @param id Stable node identifier.
 * @param entries Ordered list of [TimelineEntry] records.
 * @param title Non-blank heading displayed above the activity log (defaults to `"Activity Log"`).
 * @param emptyTitle Fallback heading when [entries] is empty.
 * @param emptyMessage Fallback description when [entries] is empty.
 * @param headingLevel Semantic heading rank for [title] (defaults to `2`).
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer container.
 */
fun TopologyScope.activityLog(
    id: String,
    entries: List<TimelineEntry>,
    title: String = "Activity Log",
    emptyTitle: String = "No activity yet",
    emptyMessage: String = "Audit events will appear here as actions commit.",
    headingLevel: Int = 2,
    modifier: StyleModifier = StyleModifier.Empty,
) = timelineFeed(
    id = id,
    entries = entries,
    title = title,
    emptyTitle = emptyTitle,
    emptyMessage = emptyMessage,
    headingLevel = headingLevel,
    modifier = modifier,
)

private fun TopologyScope.renderTimelineEntryCard(
    entryId: String,
    entry: TimelineEntry,
) {
    surface(
        id = "$entryId.card",
        tone = SurfaceTone.Surface2,
        padding = Space.Md,
        radius = Radii.Md,
        bordered = true,
        tag = "article",
        ariaLabel = entry.title,
    ) {
        column(id = "$entryId.stack", gap = Space.Xs) {
            row(
                id = "$entryId.meta",
                gap = Space.Sm,
                align = FlexAlign.Center,
                justify = FlexJustify.Between,
                wrap = true,
            ) {
                row(
                    id = "$entryId.actor.wrap",
                    gap = Space.Xs,
                    align = FlexAlign.Center,
                    wrap = false,
                ) {
                    svg(
                        id = "$entryId.dot",
                        viewBox = "0 0 12 12",
                        accessibleLabel = null,
                        inlineSize = Px(10),
                        blockSize = Px(10),
                    ) {
                        circle(
                            cx = "6",
                            cy = "6",
                            r = "5",
                            fill = entry.actorTone.progressFillCssVar(),
                        )
                    }
                    statusBadge(
                        id = "$entryId.actor",
                        label = entry.actor,
                        tone = entry.actorTone,
                    )
                }
                text(
                    id = "$entryId.time",
                    content = entry.timestamp,
                    tone = TextTone.Secondary,
                    emphasis = TextEmphasis.Code,
                    tag = "time",
                )
            }
            text(
                id = "$entryId.title",
                content = entry.title,
                tone = TextTone.Primary,
                emphasis = TextEmphasis.Label,
                tag = "p",
            )
            if (!entry.detail.isNullOrBlank()) {
                text(
                    id = "$entryId.detail",
                    content = entry.detail,
                    tone = TextTone.Secondary,
                    emphasis = TextEmphasis.Body,
                    tag = "p",
                )
            }
            if (!entry.diffSnippet.isNullOrBlank()) {
                codeBlock(
                    id = "$entryId.diff",
                    code = entry.diffSnippet,
                    language = entry.diffLanguage,
                )
            }
        }
    }
}
