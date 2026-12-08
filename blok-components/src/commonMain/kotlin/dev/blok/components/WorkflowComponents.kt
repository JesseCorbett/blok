package dev.blok.components

import dev.blok.chronicle.Signal
import dev.blok.contract.ActionHandle
import dev.blok.contract.Bound
import dev.blok.contract.TextFieldHandle
import dev.blok.primitives.ButtonVariant
import dev.blok.primitives.TextEmphasis
import dev.blok.primitives.TextTone
import dev.blok.primitives.button
import dev.blok.primitives.column
import dev.blok.primitives.divider
import dev.blok.primitives.heading
import dev.blok.primitives.row
import dev.blok.primitives.surface
import dev.blok.primitives.text
import dev.blok.primitives.textInput
import dev.blok.style.FlexAlign
import dev.blok.style.FlexJustify
import dev.blok.style.Radii
import dev.blok.style.Space
import dev.blok.style.StyleModifier
import dev.blok.style.SurfaceTone
import dev.blok.topology.TopologyScope

/**
 * Operational workflow card displaying a title, subtitle, reactive [statusBadge], reactive
 * [progressBar], and Handle-First primary (plus optional secondary) action buttons.
 *
 * @param I Intent type dispatched by the bound [ActionHandle]s.
 * @param id Stable node identifier.
 * @param title Non-blank card heading.
 * @param subtitle Secondary descriptive subtitle (omitted if blank).
 * @param statusLabel Reactive status badge text signal.
 * @param statusTone Semantic [BadgeTone] applied to both the status badge and progress bar.
 * @param progress Reactive integer completion percentage (`0..100`).
 * @param primaryAction Contract [ActionHandle] bound to the primary call-to-action button.
 * @param primaryLabel Non-blank label for the primary action button.
 * @param secondaryAction Optional contract [ActionHandle] bound to a secondary button.
 * @param secondaryLabel Label for [secondaryAction] (must be non-blank when [secondaryAction] is non-null).
 * @param modifier Token-governed [StyleModifier] overrides applied to the card surface.
 * @return [Bound] receipt confirming [primaryAction] was bound to the topology.
 * @throws IllegalArgumentException if [title] or [primaryLabel] is blank, or if [secondaryAction]
 *   is provided with a null or blank [secondaryLabel].
 */
fun <I : Any> TopologyScope.workstreamCard(
    id: String,
    title: String,
    subtitle: String,
    statusLabel: Signal<String>,
    statusTone: BadgeTone = BadgeTone.Info,
    progress: Signal<Int>,
    primaryAction: ActionHandle<I>,
    primaryLabel: String,
    secondaryAction: ActionHandle<I>? = null,
    secondaryLabel: String? = null,
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<ActionHandle<I>> {
    require(title.isNotBlank()) { "workstreamCard '$id' title must not be blank" }
    require(primaryLabel.isNotBlank()) { "workstreamCard '$id' primaryLabel must not be blank" }
    if (secondaryAction != null) {
        require(!secondaryLabel.isNullOrBlank()) {
            "workstreamCard '$id' secondaryLabel must not be blank when secondaryAction is provided"
        }
    }

    var primaryReceipt: Bound<ActionHandle<I>>? = null

    surface(
        id = id,
        tone = SurfaceTone.Surface1,
        padding = Space.Md,
        radius = Radii.Md,
        bordered = true,
        tag = "article",
        ariaLabel = title,
        modifier = modifier,
    ) {
        column(id = "$id.stack", gap = Space.Md) {
            row(
                id = "$id.header",
                gap = Space.Sm,
                align = FlexAlign.Center,
                justify = FlexJustify.Between,
            ) {
                column(id = "$id.titles", gap = Space.Xs) {
                    heading(
                        id = "$id.title",
                        level = 2,
                        text = title,
                        tone = TextTone.Primary,
                    )
                    if (subtitle.isNotBlank()) {
                        text(
                            id = "$id.subtitle",
                            content = subtitle,
                            tone = TextTone.Secondary,
                            emphasis = TextEmphasis.Caption,
                            tag = "p",
                        )
                    }
                }
                statusBadge(
                    id = "$id.status",
                    label = statusLabel,
                    tone = statusTone,
                )
            }

            progressBar(
                id = "$id.progress",
                label = "Progress",
                value = progress,
                max = 100,
                suffix = "%",
                tone = statusTone,
            )

            divider(id = "$id.divider")

            row(
                id = "$id.actions",
                gap = Space.Sm,
                align = FlexAlign.Center,
                justify = FlexJustify.End,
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
                primaryReceipt = button(
                    id = "$id.primary",
                    handle = primaryAction,
                    label = primaryLabel,
                    variant = ButtonVariant.Primary,
                )
            }
        }
    }

    return checkNotNull(primaryReceipt) { "workstreamCard '$id' failed to bind primaryAction" }
}

/**
 * Search-and-action command bar rendered inside a `<search>` landmark surface, binding a
 * [TextFieldHandle] via [textInput] alongside optional [ActionHandle] buttons.
 *
 * @param I Intent type dispatched by the bound handles.
 * @param id Stable node identifier.
 * @param searchHandle Contract [TextFieldHandle] bound to the search input.
 * @param searchLabel Non-blank accessible field label for the search input.
 * @param searchPlaceholder Placeholder hint shown inside the search input.
 * @param actions Optional `(handle, label)` action buttons rendered alongside the search input.
 * @param modifier Token-governed [StyleModifier] overrides applied to the search bar surface.
 * @return [Bound] receipt confirming [searchHandle] was bound to the topology.
 * @throws IllegalArgumentException if [searchLabel] is blank.
 */
fun <I : Any> TopologyScope.commandBar(
    id: String,
    searchHandle: TextFieldHandle<I>,
    searchLabel: String = "Filter",
    searchPlaceholder: String = "Search...",
    actions: List<Pair<ActionHandle<I>, String>> = emptyList(),
    modifier: StyleModifier = StyleModifier.Empty,
): Bound<TextFieldHandle<I>> {
    var searchReceipt: Bound<TextFieldHandle<I>>? = null

    surface(
        id = id,
        tone = SurfaceTone.Surface2,
        padding = Space.Md,
        radius = Radii.Md,
        bordered = true,
        tag = "search",
        ariaLabel = searchLabel,
        modifier = modifier,
    ) {
        row(
            id = "$id.row",
            gap = Space.Md,
            align = FlexAlign.End,
            justify = FlexJustify.Between,
            wrap = true,
        ) {
            searchReceipt = textInput(
                id = "$id.search",
                handle = searchHandle,
                label = searchLabel,
                placeholder = searchPlaceholder,
                inputType = "search",
            )
            if (actions.isNotEmpty()) {
                row(
                    id = "$id.actions",
                    gap = Space.Sm,
                    align = FlexAlign.Center,
                    wrap = true,
                ) {
                    actions.forEachIndexed { index, (handle, label) ->
                        val variant = if (index == 0) ButtonVariant.Primary else ButtonVariant.Secondary
                        button(
                            id = "$id.action.$index",
                            handle = handle,
                            label = label,
                            variant = variant,
                        )
                    }
                }
            }
        }
    }

    return checkNotNull(searchReceipt) { "commandBar '$id' failed to bind searchHandle" }
}
