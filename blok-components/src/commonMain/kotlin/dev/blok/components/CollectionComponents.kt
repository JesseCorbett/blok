package dev.blok.components

import dev.blok.chronicle.Signal
import dev.blok.chronicle.asSignal
import dev.blok.chronicle.combine
import dev.blok.chronicle.constSignal
import dev.blok.chronicle.isConstant
import dev.blok.chronicle.map
import dev.blok.components.builder.accentCssVar
import dev.blok.components.builder.cardFrame
import dev.blok.components.builder.cardHeader
import dev.blok.components.builder.requireNonBlankIfConstant
import dev.blok.components.builder.toSurfaceTone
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
import dev.blok.primitives.iconButton
import dev.blok.primitives.keyed
import dev.blok.primitives.landmarkNav
import dev.blok.primitives.list
import dev.blok.primitives.richButton
import dev.blok.primitives.row
import dev.blok.primitives.selectField
import dev.blok.primitives.showWhen
import dev.blok.primitives.surface
import dev.blok.primitives.svg
import dev.blok.primitives.text
import dev.blok.primitives.visuallyHidden
import dev.blok.style.CssDisplay
import dev.blok.style.FlexAlign
import dev.blok.style.FlexDirection
import dev.blok.style.FlexJustify
import dev.blok.style.LengthToken
import dev.blok.style.Px
import dev.blok.style.Radii
import dev.blok.style.RadiusScale
import dev.blok.style.Space
import dev.blok.style.StyleModifier
import dev.blok.style.SurfaceTone
import dev.blok.style.TextAlign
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
 * @param pageSizeLabel Reactive accessible label for the optional page-size dropdown.
 * @param prevLabel Reactive visible label for the previous-page button (defaults to `"Previous"`).
 * @param nextLabel Reactive visible label for the next-page button (defaults to `"Next"`).
 * @param ariaLabel Non-blank reactive `<nav>` landmark label (defaults to `"Pagination"`).
 * @param modifier Token-governed [StyleModifier] overrides applied to the `<nav>` landmark.
 * @return [Bound] receipt confirming [summary] was bound to the topology.
 * @throws IllegalArgumentException if [ariaLabel], [prevLabel], [nextLabel], or [pageSizeLabel] is constant and blank.
 */
fun <T, I : Any> TopologyScope.paginationBar(
    id: String,
    summary: ReadoutHandle<T>,
    prevAction: ActionHandle<I>,
    nextAction: ActionHandle<I>,
    pageSizeHandle: ChoiceHandle<Int, I>? = null,
    pageSizeLabel: Signal<String> = "Rows per page".asSignal,
    prevLabel: Signal<String> = "Previous".asSignal,
    nextLabel: Signal<String> = "Next".asSignal,
    ariaLabel: Signal<String> = "Pagination".asSignal,
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<ReadoutHandle<T>> = renderPaginationBar(
    id = id,
    summarySlot = {
        text(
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

/**
 * Convenience [paginationBar] overload accepting a plain reactive [Signal] summary string
 * instead of a [ReadoutHandle].
 */
fun <I : Any> TopologyScope.paginationBar(
    id: String,
    summary: Signal<String>,
    prevAction: ActionHandle<I>,
    nextAction: ActionHandle<I>,
    pageSizeHandle: ChoiceHandle<Int, I>? = null,
    pageSizeLabel: Signal<String> = "Rows per page".asSignal,
    prevLabel: Signal<String> = "Previous".asSignal,
    nextLabel: Signal<String> = "Next".asSignal,
    ariaLabel: Signal<String> = "Pagination".asSignal,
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

private fun <I : Any, R> TopologyScope.renderPaginationBar(
    id: String,
    summarySlot: TopologyScope.() -> R,
    prevAction: ActionHandle<I>,
    nextAction: ActionHandle<I>,
    pageSizeHandle: ChoiceHandle<Int, I>?,
    pageSizeLabel: Signal<String>,
    prevLabel: Signal<String>,
    nextLabel: Signal<String>,
    ariaLabel: Signal<String>,
    modifier: StyleModifier,
): R {
    requireNonBlankIfConstant(ariaLabel) { "paginationBar '$id' ariaLabel must not be blank" }
    requireNonBlankIfConstant(prevLabel) { "paginationBar '$id' prevLabel must not be blank" }
    requireNonBlankIfConstant(nextLabel) { "paginationBar '$id' nextLabel must not be blank" }
    if (pageSizeHandle != null) {
        requireNonBlankIfConstant(pageSizeLabel) { "paginationBar '$id' pageSizeLabel must not be blank" }
    }

    return landmarkNav(id = id, ariaLabel = ariaLabel, modifier = modifier) {
        surface(
            id = "$id.bar",
            tone = SurfaceTone.Surface1.asSignal,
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
                val receipt = summarySlot()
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
                        variant = ButtonVariant.Secondary.asSignal,
                    )
                    button(
                        id = "$id.next",
                        handle = nextAction,
                        label = nextLabel,
                        variant = ButtonVariant.Secondary.asSignal,
                    )
                }
                receipt
            }
        }
    }
}

// -----------------------------------------------------------------------------
// Empty State
// -----------------------------------------------------------------------------

/**
 * Actionable zero-data panel composed from `:blok-primitives` [surface], centered [column],
 * optional decorative [icon] slot, [dev.blok.primitives.heading], supporting [description], and
 * optional Handle-First primary and secondary call-to-action buttons.
 *
 * @param I Covariant intent type dispatched by optional CTA [ActionHandle]s.
 * @param id Stable node identifier.
 * @param title Non-blank reactive empty-state headline.
 * @param description Reactive explanation describing why no items are shown or how to recover.
 * @param primaryAction Optional contract [ActionHandle] bound to the primary recovery CTA button.
 * @param primaryLabel Reactive label for [primaryAction] (must be non-null and non-blank when [primaryAction] is non-null).
 * @param secondaryAction Optional contract [ActionHandle] bound to a secondary button.
 * @param secondaryLabel Reactive label for [secondaryAction] (must be non-null and non-blank when [secondaryAction] is non-null).
 * @param icon Optional decorative icon builder (for example a `:blok-primitives` [svg] graphic).
 * @param tone Reactive semantic [SurfaceTone] applied to the empty-state card.
 * @param headingLevel Semantic heading rank (`1..6`, defaults to `2`).
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer surface.
 * @throws IllegalArgumentException if [title] is constant and blank or an action is provided without a valid label.
 */
fun <I : Any> TopologyScope.emptyState(
    id: String,
    title: Signal<String>,
    description: Signal<String>,
    primaryAction: ActionHandle<I>? = null,
    primaryLabel: Signal<String>? = null,
    secondaryAction: ActionHandle<I>? = null,
    secondaryLabel: Signal<String>? = null,
    icon: (TopologyScope.() -> Unit)? = null,
    tone: Signal<SurfaceTone> = SurfaceTone.Surface1.asSignal,
    headingLevel: Int = 2,
    modifier: StyleModifier = StyleModifier.Empty,
) {
    requireNonBlankIfConstant(title) { "emptyState '$id' title must not be blank" }
    if (primaryAction != null) {
        require(primaryLabel != null) {
            "emptyState '$id' primaryLabel must not be null when primaryAction is provided"
        }
        requireNonBlankIfConstant(primaryLabel) {
            "emptyState '$id' primaryLabel must not be blank when primaryAction is provided"
        }
    }
    if (secondaryAction != null) {
        require(secondaryLabel != null) {
            "emptyState '$id' secondaryLabel must not be null when secondaryAction is provided"
        }
        requireNonBlankIfConstant(secondaryLabel) {
            "emptyState '$id' secondaryLabel must not be blank when secondaryAction is provided"
        }
    }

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
            icon?.invoke(this)
            heading(
                id = "$id.title",
                level = headingLevel,
                text = title,
                tone = TextTone.Primary,
            )
            text(
                id = "$id.description",
                content = description,
                tone = TextTone.Secondary,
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
                            variant = ButtonVariant.Secondary.asSignal,
                        )
                    }
                    if (primaryAction != null && primaryLabel != null) {
                        button(
                            id = "$id.primary",
                            handle = primaryAction,
                            label = primaryLabel,
                            variant = ButtonVariant.Primary.asSignal,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Lightweight centered empty-state view composed strictly from `:blok-primitives` [column],
 * optional decorative [illustration], [heading] or prominent [text] title, optional reactive
 * [subtitle], and an optional Handle-First primary CTA ([button] or [richButton] when
 * [actionContent] is supplied).
 *
 * Unlike [emptyState], [emptyStateView] does not wrap its content in a bordered `<section>` card
 * or force a heading rank, allowing it to sit cleanly inside list panes, editor backdrops,
 * drawers, or cards without introducing redundant borders or heading-sequence conflicts.
 *
 * @param id Non-blank stable node identifier.
 * @param title Non-blank reactive empty-state headline.
 * @param subtitle Optional reactive supporting copy rendered beneath [title] (omitted when blank).
 * @param illustration Optional decorative illustration or icon builder rendered above [title].
 * @param headingLevel Optional semantic heading rank (`1..6`). When `null` (default), renders
 *   [title] as bold [TextEmphasis.Lead] paragraph copy so heading hierarchy stays undisturbed.
 * @param actionHandle Optional contract [ActionHandle] bound to the recovery CTA button.
 * @param actionLabel Reactive non-blank label for [actionHandle] (required when [actionHandle] is
 *   non-null; used as visible button text or `aria-label` when [actionContent] is provided).
 * @param actionVariant Reactive [ButtonVariant] applied to the CTA button (defaults to [ButtonVariant.Primary]).
 * @param actionModifier Token-governed [StyleModifier] overrides applied to the CTA button.
 * @param actionContent Optional rich topology builder rendered inside a [richButton] for the CTA
 *   (for example a leading plus icon paired with text); when `null`, renders a standard [button].
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer centered [column].
 * @param dynamicModifier Optional reactive [Signal] of [StyleModifier] layered on top of [modifier].
 * @throws IllegalArgumentException if [id] is blank, [title] is constant and blank, [headingLevel]
 *   is outside `1..6`, or [actionHandle] is provided without a valid non-blank [actionLabel].
 */
fun TopologyScope.emptyStateView(
    id: String,
    title: Signal<String>,
    subtitle: Signal<String>? = null,
    illustration: (TopologyScope.() -> Unit)? = null,
    headingLevel: Int? = null,
    actionHandle: ActionHandle<*>? = null,
    actionLabel: Signal<String>? = null,
    actionVariant: Signal<ButtonVariant> = ButtonVariant.Primary.asSignal,
    actionModifier: StyleModifier = StyleModifier.Empty,
    actionContent: (TopologyScope.() -> Unit)? = null,
    modifier: StyleModifier = StyleModifier.Empty,
    dynamicModifier: Signal<StyleModifier>? = null,
) {
    require(id.isNotBlank()) { "emptyStateView id must not be blank" }
    requireNonBlankIfConstant(title) { "emptyStateView '$id' title must not be blank" }
    if (headingLevel != null) {
        require(headingLevel in 1..6) {
            "emptyStateView '$id' headingLevel must be in 1..6, got $headingLevel"
        }
    }
    if (actionHandle != null) {
        require(actionLabel != null) {
            "emptyStateView '$id' actionLabel must not be null when actionHandle is provided"
        }
        requireNonBlankIfConstant(actionLabel) {
            "emptyStateView '$id' actionLabel must not be blank when actionHandle is provided"
        }
    }

    val containerModifier = StyleModifier.Empty
        .maxInlineSize("22rem")
        .marginInline("auto")
        .textAlign(TextAlign.Center)
        .then(modifier)

    column(
        id = id,
        gap = Space.Sm,
        align = FlexAlign.Center,
        justify = FlexJustify.Center,
        padding = Space.Lg,
        modifier = containerModifier,
        dynamicModifier = dynamicModifier,
    ) {
        illustration?.invoke(this)
        if (headingLevel != null) {
            heading(
                id = "$id.title",
                level = headingLevel,
                text = title,
                tone = TextTone.Primary,
            )
        } else {
            text(
                id = "$id.title",
                content = title,
                tone = TextTone.Primary,
                emphasis = TextEmphasis.Lead,
                tag = "p",
                modifier = StyleModifier.Empty.fontWeight(700),
            )
        }
        if (subtitle != null) {
            showWhen(
                id = "$id.subtitle.show",
                condition = subtitle.map { it.isNotBlank() },
                flat = true,
            ) {
                text(
                    id = "$id.subtitle",
                    content = subtitle,
                    tone = TextTone.Secondary,
                    emphasis = TextEmphasis.Body,
                    tag = "p",
                )
            }
        }
        if (actionHandle != null && actionLabel != null) {
            if (actionContent != null) {
                richButton(
                    id = "$id.action",
                    handle = actionHandle,
                    accessibleLabel = actionLabel,
                    variant = actionVariant,
                    modifier = actionModifier,
                    content = actionContent,
                )
            } else {
                button(
                    id = "$id.action",
                    handle = actionHandle,
                    label = actionLabel,
                    variant = actionVariant,
                    modifier = actionModifier,
                )
            }
        }
    }
}

// -----------------------------------------------------------------------------
// Filter Chip Bar
// -----------------------------------------------------------------------------

/**
 * Active filter chip descriptor rendered inside [filterChipBar].
 *
 * @param I Covariant intent type dispatched when the chip's remove trigger is activated.
 * @property id Stable unique chip identifier suffix.
 * @property label Non-blank reactive human-readable filter description (e.g., `"Region: us-east"`).
 * @property removeAction Contract [ActionHandle] dispatched to remove this active filter.
 * @property tone Reactive semantic [BadgeTone] applied to the chip pill surface.
 * @throws IllegalArgumentException if [id] is blank or [label] is constant and blank.
 */
data class FilterChip<out I : Any>(
    val id: String,
    val label: Signal<String>,
    val removeAction: ActionHandle<I>,
    val tone: Signal<BadgeTone> = BadgeTone.Neutral.asSignal,
) {
    init {
        require(id.isNotBlank()) { "FilterChip.id must not be blank" }
        requireNonBlankIfConstant(label) { "FilterChip '$id' label must not be blank" }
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
 * @param clearAllLabel Non-blank reactive label for [clearAllAction] (defaults to `"Clear all"`).
 * @param ariaLabel Non-blank reactive accessible region label (defaults to `"Active filters"`).
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer container.
 * @throws IllegalArgumentException if [ariaLabel] or [clearAllLabel] (when [clearAllAction] is non-null) is constant and blank.
 */
fun <I : Any> TopologyScope.filterChipBar(
    id: String,
    chips: List<FilterChip<I>>,
    clearAllAction: ActionHandle<I>? = null,
    clearAllLabel: Signal<String> = "Clear all".asSignal,
    ariaLabel: Signal<String> = "Active filters".asSignal,
    modifier: StyleModifier = StyleModifier.Empty,
) {
    renderFilterChipBarShell(
        id = id,
        clearAllAction = clearAllAction,
        clearAllLabel = clearAllLabel,
        ariaLabel = ariaLabel,
        modifier = modifier,
    ) {
        row(
            id = "$id.chips",
            gap = Space.Xs,
            align = FlexAlign.Center,
            wrap = true,
        ) {
            for (chip in chips) {
                renderFilterChipPill(
                    chipNodeId = "$id.chip.${chip.id}",
                    label = chip.label,
                    tone = chip.tone,
                    removeAction = chip.removeAction,
                )
            }
        }
    }
}

/**
 * Reactive [ListHandle]-backed [filterChipBar] rendering keyed filter pills whose per-item
 * remove [ActionHandle]s live on [ItemC] and reconcile surgically as filters are added or removed.
 */
fun <T, ItemC : BlokContract, I : Any> TopologyScope.filterChipBar(
    id: String,
    handle: ListHandle<T, ItemC>,
    labelOf: (T) -> String,
    removeActionOf: (ItemC) -> ActionHandle<I>,
    toneOf: (T) -> BadgeTone = { BadgeTone.Neutral },
    clearAllAction: ActionHandle<I>? = null,
    clearAllLabel: Signal<String> = "Clear all".asSignal,
    emptyText: String = "No active filters.",
    ariaLabel: Signal<String> = "Active filters".asSignal,
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<ListHandle<T, ItemC>> = renderFilterChipBarShell(
    id = id,
    clearAllAction = clearAllAction,
    clearAllLabel = clearAllLabel,
    ariaLabel = ariaLabel,
    modifier = modifier,
) {
    keyed(
        id = "$id.chips",
        handle = handle,
        layout = LayoutKind.Row,
        emptyText = emptyText,
    ) { key, itemSignal, itemContract ->
        renderFilterChipPill(
            chipNodeId = "$id.chip.$key",
            label = itemSignal.map(transform = labelOf),
            tone = itemSignal.map(transform = toneOf),
            removeAction = removeActionOf(itemContract),
        )
    }
}

private fun <I : Any, R> TopologyScope.renderFilterChipBarShell(
    id: String,
    clearAllAction: ActionHandle<I>?,
    clearAllLabel: Signal<String>,
    ariaLabel: Signal<String>,
    modifier: StyleModifier,
    chipsSlot: TopologyScope.() -> R,
): R {
    requireNonBlankIfConstant(ariaLabel) { "filterChipBar '$id' ariaLabel must not be blank" }
    if (clearAllAction != null) {
        requireNonBlankIfConstant(clearAllLabel) { "filterChipBar '$id' clearAllLabel must not be blank" }
    }

    return surface(
        id = id,
        tone = SurfaceTone.Surface1.asSignal,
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
            val result = chipsSlot()
            if (clearAllAction != null) {
                button(
                    id = "$id.clear",
                    handle = clearAllAction,
                    label = clearAllLabel,
                    variant = ButtonVariant.Ghost.asSignal,
                )
            }
            result
        }
    }
}

private fun <I : Any> TopologyScope.renderFilterChipPill(
    chipNodeId: String,
    label: Signal<String>,
    tone: Signal<BadgeTone>,
    removeAction: ActionHandle<I>,
) {
    surface(
        id = chipNodeId,
        tone = tone.map { it.toSurfaceTone() },
        padding = Space.Xs,
        radius = Radii.Pill,
        bordered = true,
        tag = "span",
    ) {
        row(
            id = "$chipNodeId.inner",
            gap = Space.Xs,
            align = FlexAlign.Center,
            wrap = false,
        ) {
            text(
                id = "$chipNodeId.label",
                content = label,
                tone = TextTone.Primary,
                emphasis = TextEmphasis.Label,
                tag = "span",
            )
            button(
                id = "$chipNodeId.remove",
                handle = removeAction,
                label = "×".asSignal,
                variant = ButtonVariant.Ghost.asSignal,
                accessibleLabel = label.map { "Remove $it" },
            )
        }
    }
}

// -----------------------------------------------------------------------------
// Tag Chip
// -----------------------------------------------------------------------------

/**
 * Versatile zero-privilege colored pill chip supporting static display, selectable filter toggle,
 * removable editor tag, or combined selectable + removable modes, composed strictly from
 * `:blok-primitives` [surface], [richButton], [iconButton], [row], [text], and [svg].
 *
 * Rendering modes:
 * - **Selectable filter chip** (`onClick != null && onRemove == null`): binds [onClick] directly
 *   via a pill-shaped `richButton(compact = true, pressed = selected)` carrying [label] and
 *   optional trailing [count].
 * - **Removable tag pill** (`onClick == null && onRemove != null`): renders a pill [surface]
 *   containing [label], optional trailing [count], and a WCAG-compliant `>= 24px` compact
 *   [iconButton] bound to [onRemove].
 * - **Selectable + removable pill** (`onClick != null && onRemove != null`): renders a pill
 *   [surface] hosting a compact [richButton] (`"$id.select"`, `pressed = selected`) alongside a
 *   sibling compact [iconButton] (`"$id.remove"`), avoiding nested `<button>` elements.
 * - **Static pill badge** (`onClick == null && onRemove == null`): renders a non-interactive pill
 *   [surface] displaying [label] and optional trailing [count].
 *
 * @param id Non-blank stable node identifier.
 * @param label Non-blank reactive chip text (for example `"#weekend"`).
 * @param count Optional trailing reactive badge text (for example `"3"`), omitted when blank.
 * @param customTone Optional reactive custom tone key registered in `ThemeSpec.customTones`
 *   (takes visual precedence over [tone] when non-null).
 * @param tone Reactive semantic [SurfaceTone] used when [customTone] is `null` (defaults to
 *   [SurfaceTone.Surface2], automatically upgrading to [SurfaceTone.Accent] while [selected] is `true`).
 * @param selected Reactive selected/pressed state bound to `aria-pressed` when [onClick] is provided.
 * @param onClick Optional contract [ActionHandle] making this chip a toggleable filter button.
 * @param onRemove Optional contract [ActionHandle] adding a compact `>= 24px` remove [iconButton].
 * @param removeAccessibleLabel Optional reactive `aria-label` for the remove button (defaults to `"Remove <label>"`).
 * @param removeEnabled Reactive enabled gate combined with [onRemove]'s contract guards (defaults to `true`).
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer chip element.
 * @param dynamicModifier Optional reactive [Signal] of [StyleModifier] layered on top of [modifier].
 * @throws IllegalArgumentException if [id] is blank or [label] / [removeAccessibleLabel] is constant and blank.
 */
fun TopologyScope.tagChip(
    id: String,
    label: Signal<String>,
    count: Signal<String>? = null,
    customTone: Signal<String?> = constSignal(null),
    tone: Signal<SurfaceTone> = SurfaceTone.Surface2.asSignal,
    selected: Signal<Boolean> = constSignal(false),
    onClick: ActionHandle<*>? = null,
    onRemove: ActionHandle<*>? = null,
    removeAccessibleLabel: Signal<String>? = null,
    removeEnabled: Signal<Boolean> = constSignal(true),
    modifier: StyleModifier = StyleModifier.Empty,
    dynamicModifier: Signal<StyleModifier>? = null,
) {
    require(id.isNotBlank()) { "tagChip id must not be blank" }
    requireNonBlankIfConstant(label) { "tagChip '$id' label must not be blank" }
    if (onRemove != null && removeAccessibleLabel != null) {
        requireNonBlankIfConstant(removeAccessibleLabel) {
            "tagChip '$id' removeAccessibleLabel must not be blank"
        }
    }

    val effectiveTone: Signal<SurfaceTone> = if (selected.isConstant && !selected.currentUntracked()) {
        tone
    } else {
        combine(tone, selected) { baseTone, isSelected ->
            if (isSelected && baseTone == SurfaceTone.Surface2) SurfaceTone.Accent else baseTone
        }
    }

    val clickAccessibleLabel: Signal<String> = if (count == null) {
        label
    } else {
        combine(label, count) { lbl, cnt ->
            if (cnt.isBlank()) lbl else "$lbl ($cnt)"
        }
    }

    if (onClick != null && onRemove == null) {
        if (customTone.isConstant && dynamicModifier == null) {
            val toneName = customTone.currentUntracked()?.takeIf { it.isNotBlank() }
            val staticButtonMod = StyleModifier.Empty
                .radius(RadiusScale.Pill)
                .let { if (toneName != null) it.customTone(toneName) else it }
                .then(modifier)
            richButton(
                id = id,
                handle = onClick,
                accessibleLabel = clickAccessibleLabel,
                variant = ButtonVariant.Secondary.asSignal,
                tone = effectiveTone,
                pressed = selected,
                compact = true,
                modifier = staticButtonMod,
            ) {
                renderTagChipLabelAndCount(id = id, label = label, count = count)
            }
        } else {
            val mergedDynamicMod = combine(
                customTone,
                dynamicModifier ?: constSignal(StyleModifier.Empty),
            ) { toneName, dyn ->
                val trimmed = toneName?.takeIf { it.isNotBlank() }
                StyleModifier.Empty
                    .radius(RadiusScale.Pill)
                    .let { if (trimmed != null) it.customTone(trimmed) else it }
                    .then(modifier)
                    .then(dyn)
            }
            richButton(
                id = id,
                handle = onClick,
                accessibleLabel = clickAccessibleLabel,
                variant = ButtonVariant.Secondary.asSignal,
                tone = effectiveTone,
                pressed = selected,
                compact = true,
                dynamicModifier = mergedDynamicMod,
            ) {
                renderTagChipLabelAndCount(id = id, label = label, count = count)
            }
        }
        return
    }

    val surfaceCustomTone: Signal<String?>? = if (customTone.isConstant && customTone.currentUntracked().isNullOrBlank()) {
        null
    } else {
        customTone
    }
    val pillModifier = StyleModifier.Empty
        .display(CssDisplay.InlineFlex)
        .then(modifier)

    surface(
        id = id,
        tone = effectiveTone,
        customTone = surfaceCustomTone,
        padding = Space.Xs,
        radius = Radii.Pill,
        bordered = true,
        tag = "span",
        modifier = pillModifier,
        dynamicModifier = dynamicModifier,
    ) {
        row(
            id = "$id.inner",
            gap = Space.Xs,
            align = FlexAlign.Center,
            wrap = false,
        ) {
            if (onClick != null) {
                richButton(
                    id = "$id.select",
                    handle = onClick,
                    accessibleLabel = clickAccessibleLabel,
                    variant = ButtonVariant.Ghost.asSignal,
                    pressed = selected,
                    compact = true,
                    modifier = StyleModifier.Empty.radius(RadiusScale.Pill),
                ) {
                    renderTagChipLabelAndCount(id = id, label = label, count = count)
                }
            } else {
                renderTagChipLabelAndCount(id = id, label = label, count = count)
            }
            if (onRemove != null) {
                val resolvedRemoveLabel = removeAccessibleLabel ?: label.map { "Remove $it" }
                iconButton(
                    id = "$id.remove",
                    handle = onRemove,
                    accessibleLabel = resolvedRemoveLabel,
                    variant = ButtonVariant.Ghost.asSignal,
                    enabled = removeEnabled,
                    compact = true,
                    modifier = StyleModifier.Empty.radius(RadiusScale.Pill),
                ) {
                    svg(
                        id = "$id.remove.icon",
                        viewBox = "0 0 16 16",
                        accessibleLabel = null,
                        inlineSize = Px(12),
                        blockSize = Px(12),
                    ) {
                        path(
                            d = "M 4 4 L 12 12 M 12 4 L 4 12",
                            fill = "none",
                            stroke = "currentColor",
                            strokeWidth = "2",
                            strokeLinecap = "round",
                        )
                    }
                }
            }
        }
    }
}

private fun TopologyScope.renderTagChipLabelAndCount(
    id: String,
    label: Signal<String>,
    count: Signal<String>?,
) {
    row(
        id = "$id.content",
        gap = Space.Xs,
        align = FlexAlign.Center,
        wrap = false,
    ) {
        text(
            id = "$id.label",
            content = label,
            tone = TextTone.Primary,
            emphasis = TextEmphasis.Label,
            tag = "span",
        )
        if (count != null) {
            showWhen(
                id = "$id.count.show",
                condition = count.map { it.isNotBlank() },
                flat = true,
            ) {
                text(
                    id = "$id.count",
                    content = count,
                    tone = TextTone.Primary,
                    emphasis = TextEmphasis.Label,
                    tag = "span",
                    modifier = StyleModifier.Empty.opacity(0.78),
                )
            }
        }
    }
}

// -----------------------------------------------------------------------------
// Description Card & Key-Value Grid
// -----------------------------------------------------------------------------

/**
 * Single metadata entry rendered inside [keyValueGrid] and [descriptionCard] using semantic
 * `<dt>` / `<dd>` pairs, optionally pairing the detail value with a disambiguated copy
 * [ActionHandle] button or custom rich detail slot.
 *
 * @param I Covariant intent type dispatched by optional [copyAction].
 * @property id Stable unique entry identifier suffix.
 * @property label Non-blank reactive term label rendered inside `<dt>`.
 * @property value Reactive string signal rendered inside `<dd>` when [content] is `null`.
 * @property emphasis Typographic [TextEmphasis] applied to [value] (for example [TextEmphasis.Code]).
 * @property copyAction Optional contract [ActionHandle] bound to a per-entry copy button.
 * @property copyLabel Reactive visible button label for [copyAction] (defaults to `"Copy"`).
 * @property content Optional custom topology builder rendered inside `<dd>` instead of [value].
 * @throws IllegalArgumentException if [id] is blank or [label]/[copyLabel] is constant and blank.
 */
class KeyValueItem<out I : Any>(
    val id: String,
    val label: Signal<String>,
    val value: Signal<String> = "".asSignal,
    val emphasis: TextEmphasis = TextEmphasis.Body,
    val copyAction: ActionHandle<I>? = null,
    val copyLabel: Signal<String> = "Copy".asSignal,
    val content: (TopologyScope.() -> Unit)? = null,
) {
    init {
        require(id.isNotBlank()) { "KeyValueItem.id must not be blank" }
        requireNonBlankIfConstant(label) { "KeyValueItem '$id' label must not be blank" }
        if (copyAction != null) {
            requireNonBlankIfConstant(copyLabel) { "KeyValueItem '$id' copyLabel must not be blank" }
        }
    }

    /** Convenience factories for constructing read-only and copyable [KeyValueItem]s. */
    companion object {
        /**
         * Creates a static text [KeyValueItem] with no action handle.
         */
        fun text(
            id: String,
            label: Signal<String>,
            value: Signal<String>,
            emphasis: TextEmphasis = TextEmphasis.Body,
        ): KeyValueItem<Nothing> = KeyValueItem(
            id = id,
            label = label,
            value = value,
            emphasis = emphasis,
        )

        /**
         * Creates a reactive text [KeyValueItem] with no action handle.
         */
        fun reactive(
            id: String,
            label: Signal<String>,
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
         */
        fun <I : Any> copyable(
            id: String,
            label: Signal<String>,
            value: Signal<String>,
            copyAction: ActionHandle<I>,
            copyLabel: Signal<String> = "Copy".asSignal,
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
                                    variant = ButtonVariant.Ghost.asSignal,
                                    accessibleLabel = combine(item.copyLabel, item.label) { copy, lbl -> "$copy $lbl" },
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
 * @param title Non-blank reactive card heading.
 * @param items Non-empty ordered list of [KeyValueItem] metadata entries.
 * @param subtitle Optional reactive supporting description under [title].
 * @param columns Number of grid columns inside the `<dl>` (defaults to `2`).
 * @param tone Reactive semantic [SurfaceTone] applied to the card surface.
 * @param headingLevel Semantic heading rank (`1..6`, defaults to `2`).
 * @param badgeText Optional reactive [statusBadge] label rendered in the card header.
 * @param badgeTone Reactive semantic [BadgeTone] applied when [badgeText] is provided.
 * @param modifier Token-governed [StyleModifier] overrides applied to the card surface.
 * @throws IllegalArgumentException if [title] is constant and blank, [items] is empty, or [columns] is `< 1`.
 */
fun <I : Any> TopologyScope.descriptionCard(
    id: String,
    title: Signal<String>,
    items: List<KeyValueItem<I>>,
    subtitle: Signal<String>? = null,
    columns: Int = 2,
    tone: Signal<SurfaceTone> = SurfaceTone.Surface1.asSignal,
    headingLevel: Int = 2,
    badgeText: Signal<String>? = null,
    badgeTone: Signal<BadgeTone> = BadgeTone.Neutral.asSignal,
    modifier: StyleModifier = StyleModifier.Empty,
) {
    requireNonBlankIfConstant(title) { "descriptionCard '$id' title must not be blank" }
    require(items.isNotEmpty()) { "descriptionCard '$id' requires at least one KeyValueItem" }

    cardFrame(
        id = id,
        tone = tone,
        padding = Space.Md,
        radius = Radii.Md,
        bordered = true,
        tag = "section",
        ariaLabel = title,
        stackGap = Space.Md,
        modifier = modifier,
    ) {
        cardHeader(
            id = id,
            title = title,
            subtitle = subtitle,
            headingLevel = headingLevel,
            trailing = badgeText?.let { lbl ->
                {
                    statusBadge(
                        id = "$id.badge",
                        label = lbl,
                        tone = badgeTone,
                    )
                }
            },
        )
        divider(id = "$id.divider")
        keyValueGrid(
            id = "$id.dl",
            items = items,
            columns = columns,
            gap = Space.Md,
        )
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
 * @param Step Domain step identifier type.
 * @property id Stable unique identifier suffix for this step.
 * @property step Domain value identifying this step.
 * @property title Non-blank reactive human-readable step title.
 * @property description Optional reactive concise explanation of what happens in this step.
 * @property status Optional explicit reactive [StepStatus] signal overriding positional status.
 * @throws IllegalArgumentException if [id] is blank or [title] is constant and blank.
 */
data class StepItem<Step>(
    val id: String,
    val step: Step,
    val title: Signal<String>,
    val description: Signal<String>? = null,
    val status: Signal<StepStatus>? = null,
) {
    init {
        require(id.isNotBlank()) { "StepItem.id must not be blank" }
        requireNonBlankIfConstant(title) { "StepItem '$id' title must not be blank" }
    }
}

/**
 * Interactive multi-step progress indicator bound to a [ChoiceHandle], rendering a contract-bound
 * step selector ([choiceGroup]) alongside a semantic ordered `<ol>` ([list]) whose step status
 * badges (`Complete`, `Current`, `Upcoming`, `Blocked`) and screen-reader `"Current step"`
 * marker update reactively as the active step changes.
 */
fun <Step, I : Any> TopologyScope.stepper(
    id: String,
    steps: List<StepItem<Step>>,
    stepHandle: ChoiceHandle<Step, I>,
    selectorLabel: Signal<String> = "Select step".asSignal,
    ariaLabel: Signal<String> = "Steps".asSignal,
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<ChoiceHandle<Step, I>> {
    require(steps.isNotEmpty()) { "stepper '$id' requires at least one StepItem" }
    requireNonBlankIfConstant(selectorLabel) { "stepper '$id' selectorLabel must not be blank" }
    requireNonBlankIfConstant(ariaLabel) { "stepper '$id' ariaLabel must not be blank" }

    return landmarkNav(id = id, ariaLabel = ariaLabel, modifier = modifier) {
        column(id = "$id.stack", gap = Space.Sm) {
            val receipt = choiceGroup(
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
            receipt
        }
    }
}

/**
 * Read-only multi-step progress indicator bound to a [ReadoutHandle], rendering a semantic
 * ordered `<ol>` ([list]) with `aria-current="step"` on the active `<li>`, reactive step statuses
 * (`Complete`, `Current`, `Upcoming`, `Blocked`), and a screen-reader `"Current step"` indicator.
 */
fun <Step> TopologyScope.stepper(
    id: String,
    steps: List<StepItem<Step>>,
    currentStep: ReadoutHandle<Step>,
    ariaLabel: Signal<String> = "Progress steps".asSignal,
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<ReadoutHandle<Step>> {
    require(steps.isNotEmpty()) { "stepper '$id' requires at least one StepItem" }
    requireNonBlankIfConstant(ariaLabel) { "stepper '$id' ariaLabel must not be blank" }

    return landmarkNav(id = id, ariaLabel = ariaLabel, modifier = modifier) {
        column(id = "$id.stack", gap = Space.Sm) {
            val receipt = text(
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
            receipt
        }
    }
}

/**
 * Multi-step wizard header panel composing a titled [surface], reactive step-counter [statusBadge],
 * completion [progressBar], and interactive [ChoiceHandle]-bound [stepper].
 */
fun <Step, I : Any> TopologyScope.wizardHeader(
    id: String,
    title: Signal<String>,
    steps: List<StepItem<Step>>,
    stepHandle: ChoiceHandle<Step, I>,
    subtitle: Signal<String>? = null,
    selectorLabel: Signal<String> = "Wizard steps".asSignal,
    navAriaLabel: Signal<String> = title.map { "$it steps" },
    tone: Signal<SurfaceTone> = SurfaceTone.Surface1.asSignal,
    headingLevel: Int = 2,
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<ChoiceHandle<Step, I>> {
    requireNonBlankIfConstant(title) { "wizardHeader '$id' title must not be blank" }
    require(steps.isNotEmpty()) { "wizardHeader '$id' requires at least one StepItem" }

    return renderWizardHeaderFrame(
        id = id,
        title = title,
        subtitle = subtitle,
        steps = steps,
        activeStep = stepHandle.selected,
        tone = tone,
        headingLevel = headingLevel,
        modifier = modifier,
    ) {
        stepper(
            id = "$id.stepper",
            steps = steps,
            stepHandle = stepHandle,
            selectorLabel = selectorLabel,
            ariaLabel = navAriaLabel,
        )
    }
}

/**
 * Read-only [wizardHeader] overload bound to a [ReadoutHandle] for linear or externally driven
 * multi-step workflows (such as deployment pipelines or verification runs).
 */
fun <Step> TopologyScope.wizardHeader(
    id: String,
    title: Signal<String>,
    steps: List<StepItem<Step>>,
    currentStep: ReadoutHandle<Step>,
    subtitle: Signal<String>? = null,
    navAriaLabel: Signal<String> = title.map { "$it steps" },
    tone: Signal<SurfaceTone> = SurfaceTone.Surface1.asSignal,
    headingLevel: Int = 2,
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<ReadoutHandle<Step>> {
    requireNonBlankIfConstant(title) { "wizardHeader '$id' title must not be blank" }
    require(steps.isNotEmpty()) { "wizardHeader '$id' requires at least one StepItem" }

    return renderWizardHeaderFrame(
        id = id,
        title = title,
        subtitle = subtitle,
        steps = steps,
        activeStep = currentStep.value,
        tone = tone,
        headingLevel = headingLevel,
        modifier = modifier,
    ) {
        stepper(
            id = "$id.stepper",
            steps = steps,
            currentStep = currentStep,
            ariaLabel = navAriaLabel,
        )
    }
}

private fun <Step, R> TopologyScope.renderWizardHeaderFrame(
    id: String,
    title: Signal<String>,
    subtitle: Signal<String>?,
    steps: List<StepItem<Step>>,
    activeStep: Signal<Step>,
    tone: Signal<SurfaceTone>,
    headingLevel: Int,
    modifier: StyleModifier,
    stepperSlot: TopologyScope.() -> R,
): R {
    val counterSignal = activeStep.map { active ->
        val idx = steps.indexOfFirst { it.step == active }.coerceAtLeast(0)
        "Step ${idx + 1} of ${steps.size}"
    }
    val pctSignal = activeStep.map { active ->
        val idx = steps.indexOfFirst { it.step == active }.coerceAtLeast(0)
        (((idx + 1).toDouble() / steps.size.toDouble()) * 100.0).roundToInt().coerceIn(0, 100)
    }

    return cardFrame(
        id = id,
        tone = tone,
        padding = Space.Lg,
        radius = Radii.Md,
        bordered = true,
        tag = "section",
        ariaLabel = title,
        stackGap = Space.Md,
        modifier = modifier,
    ) {
        cardHeader(
            id = id,
            title = title,
            subtitle = subtitle,
            headingLevel = headingLevel,
            trailing = {
                statusBadge(
                    id = "$id.counter",
                    label = counterSignal,
                    tone = BadgeTone.Info.asSignal,
                )
            },
        )
        progressBar(
            id = "$id.progress",
            label = title.map { "$it progress" },
            value = pctSignal,
            max = 100.asSignal,
            suffix = "%".asSignal,
            tone = BadgeTone.Info.asSignal,
        )
        stepperSlot()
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

            item(
                id = "$id.${stepItem.id}",
                ariaCurrent = resolvedStatus.map { if (it == StepStatus.Current) "step" else null },
            ) {
                surface(
                    id = "$id.${stepItem.id}.card",
                    tone = SurfaceTone.Surface1.asSignal,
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
                                content = stepItem.title.map { "${index + 1}. $it" },
                                tone = TextTone.Primary,
                                emphasis = TextEmphasis.Label,
                                tag = "span",
                            )
                            stepItem.description?.let { descSig ->
                                if (descSig.isConstant) {
                                    if (descSig.currentUntracked().isNotBlank()) {
                                        text(
                                            id = "$id.${stepItem.id}.desc",
                                            content = descSig,
                                            tone = TextTone.Secondary,
                                            emphasis = TextEmphasis.Caption,
                                            tag = "p",
                                        )
                                    }
                                } else {
                                    showWhen(
                                        id = "$id.${stepItem.id}.desc.show",
                                        condition = descSig.map { it.isNotBlank() },
                                    ) {
                                        text(
                                            id = "$id.${stepItem.id}.desc",
                                            content = descSig,
                                            tone = TextTone.Secondary,
                                            emphasis = TextEmphasis.Caption,
                                            tag = "p",
                                        )
                                    }
                                }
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
                                    text = "Current step".asSignal,
                                )
                            }
                            statusBadge(
                                id = "$id.${stepItem.id}.status",
                                label = resolvedStatus.map { it.displayLabel() },
                                tone = resolvedStatus.map { it.toBadgeTone() },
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
 * @property timestamp Reactive human-readable timestamp rendered inside a semantic `<time>` element.
 * @property actor Reactive human, service, or agent name displayed in an actor [statusBadge].
 * @property actorTone Reactive semantic [BadgeTone] applied to the actor badge and timeline marker dot.
 * @property title Non-blank reactive event headline.
 * @property detail Optional reactive descriptive body copy explaining the event.
 * @property diffSnippet Optional reactive monospace diff or payload snippet rendered via [codeBlock].
 * @property diffLanguage Optional syntax language hint for [diffSnippet] (defaults to `"diff"`).
 * @throws IllegalArgumentException if [id] is blank or constant [timestamp]/[actor]/[title] is blank.
 */
data class TimelineEntry(
    val id: String,
    val timestamp: Signal<String>,
    val actor: Signal<String>,
    val actorTone: Signal<BadgeTone> = BadgeTone.Neutral.asSignal,
    val title: Signal<String>,
    val detail: Signal<String>? = null,
    val diffSnippet: Signal<String>? = null,
    val diffLanguage: String? = "diff",
) {
    init {
        require(id.isNotBlank()) { "TimelineEntry.id must not be blank" }
        requireNonBlankIfConstant(timestamp) { "TimelineEntry '$id' timestamp must not be blank" }
        requireNonBlankIfConstant(actor) { "TimelineEntry '$id' actor must not be blank" }
        requireNonBlankIfConstant(title) { "TimelineEntry '$id' title must not be blank" }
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
 * @param title Optional reactive heading displayed above the feed.
 * @param emptyTitle Reactive fallback heading when [entries] is empty (defaults to `"No activity"`).
 * @param emptyMessage Reactive fallback description when [entries] is empty.
 * @param headingLevel Semantic heading rank for [title] (defaults to `2`).
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer container.
 */
fun TopologyScope.timelineFeed(
    id: String,
    entries: List<TimelineEntry>,
    title: Signal<String>? = null,
    emptyTitle: Signal<String> = "No activity".asSignal,
    emptyMessage: Signal<String> = "No events have been recorded yet.".asSignal,
    headingLevel: Int = 2,
    modifier: StyleModifier = StyleModifier.Empty,
) {
    val regionLabel = title?.map { it.ifBlank { "Timeline" } } ?: "Timeline".asSignal

    cardFrame(
        id = id,
        tone = SurfaceTone.Surface1.asSignal,
        padding = Space.Md,
        radius = Radii.Md,
        bordered = true,
        tag = "section",
        ariaLabel = regionLabel,
        stackGap = Space.Md,
        modifier = modifier,
    ) {
        if (title != null) {
            if (title.isConstant) {
                if (title.currentUntracked().isNotBlank()) {
                    heading(
                        id = "$id.title",
                        level = headingLevel,
                        text = title,
                        tone = TextTone.Primary,
                    )
                }
            } else {
                showWhen(id = "$id.title.show", condition = title.map { it.isNotBlank() }) {
                    heading(
                        id = "$id.title",
                        level = headingLevel,
                        text = title,
                        tone = TextTone.Primary,
                    )
                }
            }
        }
        if (entries.isEmpty()) {
            emptyState<Nothing>(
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

/**
 * Semantic alias for [timelineFeed] pre-configured for operational audit trails and activity logs.
 */
fun TopologyScope.activityLog(
    id: String,
    entries: List<TimelineEntry>,
    title: Signal<String> = "Activity Log".asSignal,
    emptyTitle: Signal<String> = "No activity yet".asSignal,
    emptyMessage: Signal<String> = "Audit events will appear here as actions commit.".asSignal,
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
    cardFrame(
        id = "$entryId.card",
        tone = SurfaceTone.Surface2.asSignal,
        padding = Space.Md,
        radius = Radii.Md,
        bordered = true,
        tag = "article",
        ariaLabel = entry.title,
        stackGap = Space.Xs,
    ) {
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
                    ) {
                        attr("fill", entry.actorTone.map { it.accentCssVar() })
                    }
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
        entry.detail?.let { detailSig ->
            if (detailSig.isConstant) {
                if (detailSig.currentUntracked().isNotBlank()) {
                    text(
                        id = "$entryId.detail",
                        content = detailSig,
                        tone = TextTone.Secondary,
                        emphasis = TextEmphasis.Body,
                        tag = "p",
                    )
                }
            } else {
                showWhen(id = "$entryId.detail.show", condition = detailSig.map { it.isNotBlank() }) {
                    text(
                        id = "$entryId.detail",
                        content = detailSig,
                        tone = TextTone.Secondary,
                        emphasis = TextEmphasis.Body,
                        tag = "p",
                    )
                }
            }
        }
        entry.diffSnippet?.let { diffSig ->
            if (diffSig.isConstant) {
                if (diffSig.currentUntracked().isNotBlank()) {
                    codeBlock(
                        id = "$entryId.diff",
                        code = diffSig,
                        language = entry.diffLanguage,
                    )
                }
            } else {
                showWhen(id = "$entryId.diff.show", condition = diffSig.map { it.isNotBlank() }) {
                    codeBlock(
                        id = "$entryId.diff",
                        code = diffSig,
                        language = entry.diffLanguage,
                    )
                }
            }
        }
    }
}
