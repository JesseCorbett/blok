package dev.blok.components

import dev.blok.chronicle.Signal
import dev.blok.chronicle.asSignal
import dev.blok.chronicle.map
import dev.blok.components.builder.ActionSpec
import dev.blok.components.builder.actionButtonRow
import dev.blok.components.builder.cardFrame
import dev.blok.components.builder.requireNonBlankIfConstant
import dev.blok.components.builder.toSurfaceTone
import dev.blok.primitives.TextEmphasis
import dev.blok.primitives.TextTone
import dev.blok.primitives.column
import dev.blok.primitives.disclosure
import dev.blok.primitives.surface
import dev.blok.primitives.text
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
 * @property id Non-blank stable identifier suffix appended to the group node ID.
 * @property title Non-blank reactive summary trigger text shown on the collapsed header.
 * @property initiallyOpen Whether this accordion section starts expanded.
 * @property content Child topology builder rendered inside the disclosure body.
 * @throws IllegalArgumentException if [id] is blank or [title] is constant and blank.
 */
data class AccordionItem(
    val id: String,
    val title: Signal<String>,
    val initiallyOpen: Boolean = false,
    val content: TopologyScope.() -> Unit,
) {
    init {
        require(id.isNotBlank()) { "AccordionItem.id must not be blank" }
        requireNonBlankIfConstant(title) { "AccordionItem '$id' title must not be blank" }
    }
}

/**
 * Semantic feedback banner displaying a prominent [title] and reactive [message] on a
 * tone-matched [surface] with verified ink contrast.
 *
 * @param id Stable node identifier.
 * @param title Non-blank reactive banner heading text.
 * @param message Reactive message body signal.
 * @param tone Reactive semantic [BadgeTone] controlling banner surface, ink, and border tokens.
 * @param modifier Token-governed [StyleModifier] overrides applied to the banner surface.
 * @throws IllegalArgumentException if [title] is constant and blank.
 */
fun TopologyScope.alertBanner(
    id: String,
    title: Signal<String>,
    message: Signal<String>,
    tone: Signal<BadgeTone> = BadgeTone.Info.asSignal,
    modifier: StyleModifier = StyleModifier.Empty,
) {
    requireNonBlankIfConstant(title) { "alertBanner '$id' title must not be blank" }

    cardFrame(
        id = id,
        tone = tone.map { it.toSurfaceTone() },
        padding = Space.Md,
        radius = Radii.Md,
        bordered = true,
        tag = "section",
        ariaLabel = title,
        stackGap = Space.Xs,
        modifier = modifier,
    ) {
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

/**
 * Sticky mobile-friendly bottom action bar placed on [SurfaceLayer.Sticky] with
 * [TargetDensity.Comfortable] touch targets (`>= 44px`). When an [ActionSpec] leaves
 * [ActionSpec.variant] unset, the first action renders as [dev.blok.primitives.ButtonVariant.Primary]
 * and subsequent actions render as [dev.blok.primitives.ButtonVariant.Secondary].
 *
 * @param I Intent type dispatched by the bound [ActionSpec] handles.
 * @param id Stable node identifier.
 * @param actions Non-empty list of [ActionSpec] descriptors bound inside the bar.
 * @param modifier Token-governed [StyleModifier] overrides composed over comfortable density.
 * @throws IllegalArgumentException if [actions] is empty.
 */
fun <I : Any> TopologyScope.bottomActionBar(
    id: String,
    actions: List<ActionSpec<I>>,
    modifier: StyleModifier = StyleModifier.Empty,
) {
    require(actions.isNotEmpty()) { "bottomActionBar '$id' requires at least one action" }

    val comfortableDensity = StyleModifier.Empty.density(TargetDensity.Comfortable)
    val barModifier = comfortableDensity.then(modifier)

    surface(
        id = id,
        tone = SurfaceTone.Elevated.asSignal,
        layer = SurfaceLayer.Sticky,
        padding = Space.Sm,
        radius = Radii.Md,
        bordered = true,
        tag = "nav",
        ariaLabel = "Action bar".asSignal,
        modifier = barModifier,
    ) {
        actionButtonRow(
            id = "$id.row",
            actions = actions,
            itemIdPrefix = id,
            justify = FlexJustify.End,
            buttonModifier = comfortableDensity,
        )
    }
}

/**
 * Vertical group of native `<details>` progressive-disclosure sections composed with
 * `:blok-primitives` [column], [surface], and [disclosure].
 *
 * @param id Stable node identifier.
 * @param items Non-empty list of [AccordionItem] sections to render.
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer column.
 * @throws IllegalArgumentException if [items] is empty.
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
                tone = SurfaceTone.Surface1.asSignal,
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
