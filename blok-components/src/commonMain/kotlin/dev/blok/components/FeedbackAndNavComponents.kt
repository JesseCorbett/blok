package dev.blok.components

import dev.blok.chronicle.Signal
import dev.blok.chronicle.constSignal
import dev.blok.contract.ActionHandle
import dev.blok.primitives.ButtonVariant
import dev.blok.primitives.TextEmphasis
import dev.blok.primitives.TextTone
import dev.blok.primitives.button
import dev.blok.primitives.column
import dev.blok.primitives.disclosure
import dev.blok.primitives.row
import dev.blok.primitives.surface
import dev.blok.primitives.text
import dev.blok.style.FlexAlign
import dev.blok.style.FlexJustify
import dev.blok.style.Radii
import dev.blok.style.Space
import dev.blok.style.StyleModifier
import dev.blok.style.SurfaceLayer
import dev.blok.style.SurfaceTone
import dev.blok.style.TargetDensity
import dev.blok.topology.TopologyScope

/**
 * Item descriptor for [accordionGroup] backed by a native `<details>` [disclosure] primitive.
 *
 * @property id Stable identifier suffix appended to the group node ID.
 * @property title Non-blank summary trigger text shown on the collapsed header.
 * @property initiallyOpen Whether this accordion section starts expanded.
 * @property content Child topology builder rendered inside the disclosure body.
 */
data class AccordionItem(
    val id: String,
    val title: String,
    val initiallyOpen: Boolean = false,
    val content: TopologyScope.() -> Unit,
)

/**
 * Semantic feedback banner displaying a prominent [title] and reactive [message] on a
 * tone-matched [surface] with verified ink contrast.
 *
 * @param id Stable node identifier.
 * @param title Non-blank banner heading text.
 * @param message Reactive message body signal.
 * @param tone Semantic [BadgeTone] controlling banner surface, ink, and border tokens.
 * @param modifier Token-governed [StyleModifier] overrides applied to the banner surface.
 * @throws IllegalArgumentException if [title] is blank.
 */
fun TopologyScope.alertBanner(
    id: String,
    title: String,
    message: Signal<String>,
    tone: BadgeTone = BadgeTone.Info,
    modifier: StyleModifier = StyleModifier.Empty,
) {
    require(title.isNotBlank()) { "alertBanner '$id' title must not be blank" }

    surface(
        id = id,
        tone = tone.toSurfaceTone(),
        padding = Space.Md,
        radius = Radii.Md,
        bordered = true,
        tag = "section",
        ariaLabel = title,
        modifier = modifier,
    ) {
        column(id = "$id.stack", gap = Space.Xs) {
            text(
                id = "$id.title",
                content = title,
                tone = TextTone.Primary,
                emphasis = TextEmphasis.Label,
                tag = "p",
            )
            text(
                id = "$id.message",
                content = message,
                tone = TextTone.Primary,
                emphasis = TextEmphasis.Body,
                tag = "p",
            )
        }
    }
}

/**
 * Convenience [alertBanner] overload for a static [String] message.
 *
 * @param id Stable node identifier.
 * @param title Non-blank banner heading text.
 * @param message Static banner body text.
 * @param tone Semantic [BadgeTone] controlling banner surface, ink, and border tokens.
 * @param modifier Token-governed [StyleModifier] overrides applied to the banner surface.
 * @throws IllegalArgumentException if [title] is blank.
 */
fun TopologyScope.alertBanner(
    id: String,
    title: String,
    message: String,
    tone: BadgeTone = BadgeTone.Info,
    modifier: StyleModifier = StyleModifier.Empty,
) = alertBanner(
    id = id,
    title = title,
    message = constSignal(message),
    tone = tone,
    modifier = modifier,
)

/**
 * Sticky mobile-friendly bottom action bar placed on [SurfaceLayer.Sticky] with
 * [TargetDensity.Comfortable] touch targets (`>= 44px`). The first action renders as
 * [ButtonVariant.Primary] and subsequent actions render as [ButtonVariant.Secondary].
 *
 * @param I Intent type dispatched by the bound [ActionHandle]s.
 * @param id Stable node identifier.
 * @param actions Non-empty list of `(handle, label)` pairs bound inside the bar.
 * @param modifier Token-governed [StyleModifier] overrides composed over comfortable density.
 * @throws IllegalArgumentException if [actions] is empty.
 */
fun <I : Any> TopologyScope.bottomActionBar(
    id: String,
    actions: List<Pair<ActionHandle<I>, String>>,
    modifier: StyleModifier = StyleModifier.Empty,
) {
    require(actions.isNotEmpty()) { "bottomActionBar '$id' requires at least one action" }

    val comfortableDensity = StyleModifier.Empty.density(TargetDensity.Comfortable)
    val barModifier = comfortableDensity.then(modifier)

    surface(
        id = id,
        tone = SurfaceTone.Elevated,
        layer = SurfaceLayer.Sticky,
        padding = Space.Sm,
        radius = Radii.Md,
        bordered = true,
        tag = "nav",
        ariaLabel = "Action bar",
        modifier = barModifier,
    ) {
        row(
            id = "$id.row",
            gap = Space.Sm,
            align = FlexAlign.Center,
            justify = FlexJustify.End,
            wrap = true,
        ) {
            actions.forEachIndexed { index, (handle, label) ->
                val variant = if (index == 0) ButtonVariant.Primary else ButtonVariant.Secondary
                button(
                    id = "$id.action.$index",
                    handle = handle,
                    label = label,
                    variant = variant,
                    modifier = comfortableDensity,
                )
            }
        }
    }
}

/**
 * Vertical group of native `<details>` progressive-disclosure sections composed with
 * `:blok-primitives` [column], [surface], and [disclosure].
 *
 * @param id Stable node identifier.
 * @param items Non-empty list of [AccordionItem] sections to render.
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer column.
 * @throws IllegalArgumentException if [items] is empty or any [AccordionItem.title] is blank.
 */
fun TopologyScope.accordionGroup(
    id: String,
    items: List<AccordionItem>,
    modifier: StyleModifier = StyleModifier.Empty,
) {
    require(items.isNotEmpty()) { "accordionGroup '$id' requires at least one AccordionItem" }

    column(id = id, gap = Space.Sm, modifier = modifier) {
        for (item in items) {
            surface(
                id = "$id.${item.id}.card",
                tone = SurfaceTone.Surface1,
                padding = Space.Sm,
                radius = Radii.Md,
                bordered = true,
                tag = "div",
            ) {
                disclosure(
                    id = "$id.${item.id}",
                    summary = item.title,
                    initiallyOpen = item.initiallyOpen,
                ) {
                    column(
                        id = "$id.${item.id}.body",
                        gap = Space.Xs,
                        padding = Space.Sm,
                        content = item.content,
                    )
                }
            }
        }
    }
}
