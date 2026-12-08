package dev.blok.components

import dev.blok.chronicle.Signal
import dev.blok.chronicle.constSignal
import dev.blok.chronicle.map
import dev.blok.contract.ActionHandle
import dev.blok.contract.NavigationHandle
import dev.blok.primitives.ButtonVariant
import dev.blok.primitives.LinkVariant
import dev.blok.primitives.TextEmphasis
import dev.blok.primitives.TextTone
import dev.blok.primitives.button
import dev.blok.primitives.column
import dev.blok.primitives.containerBox
import dev.blok.primitives.divider
import dev.blok.primitives.grid
import dev.blok.primitives.heading
import dev.blok.primitives.link
import dev.blok.primitives.list
import dev.blok.primitives.row
import dev.blok.primitives.surface
import dev.blok.primitives.svg
import dev.blok.primitives.text
import dev.blok.style.FlexAlign
import dev.blok.style.FlexJustify
import dev.blok.style.LengthToken
import dev.blok.style.Percent
import dev.blok.style.Px
import dev.blok.style.Radii
import dev.blok.style.Rem
import dev.blok.style.RepeatAutoFit
import dev.blok.style.Space
import dev.blok.style.StyleModifier
import dev.blok.style.SurfaceTone
import dev.blok.topology.TopologyScope
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt

// -----------------------------------------------------------------------------
// Pure-SVG Analytics (Zero JS Libraries, SSR & Surgical Hydration Safe)
// -----------------------------------------------------------------------------

/**
 * Pure-SVG reactive trend sparkline composed strictly from `:blok-primitives` [surface], [row],
 * [text], and [svg] (`polyline` + optional `linearGradient` area `path`), using theme CSS custom
 * properties so it renders identically in JVM SSR and hydrates surgically with zero JS libraries.
 *
 * @param id Stable node identifier.
 * @param label Mandatory non-blank accessible label describing the metric trend.
 * @param values Reactive ordered series of numeric samples plotted from inline-start to inline-end.
 * @param summary Optional reactive summary readout displayed beside [label] (e.g., `"+14.2%"`).
 * @param tone Semantic [BadgeTone] resolving the stroke and gradient fill color token.
 * @param fillArea When `true`, renders a subtle vertical `linearGradient` area fill beneath the line.
 * @param width Logical inline width token of the SVG viewport (defaults to `100%`).
 * @param height Logical block height token of the SVG viewport (defaults to `48px`).
 * @param surfaceTone Semantic [SurfaceTone] applied to the enclosing card surface.
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer surface.
 * @throws IllegalArgumentException if [label] is blank.
 */
fun TopologyScope.sparkline(
    id: String,
    label: String,
    values: Signal<List<Double>>,
    summary: Signal<String>? = null,
    tone: BadgeTone = BadgeTone.Info,
    fillArea: Boolean = true,
    width: LengthToken = Percent(100.0),
    height: LengthToken = Px(48),
    surfaceTone: SurfaceTone = SurfaceTone.Surface1,
    modifier: StyleModifier = StyleModifier.Empty,
) {
    require(label.isNotBlank()) { "sparkline '$id' label must not be blank" }

    val strokeColor = tone.progressFillCssVar()
    val secondaryTone = secondaryTextToneFor(surfaceTone)
    val gradientId = "${sanitizeSvgId(id)}-area-grad"

    val pointsSignal: Signal<String?> = values.map { series ->
        val coords = computeSparklineCoords(series)
        coords.joinToString(" ") { (x, y) -> "${formatSvgCoord(x)},${formatSvgCoord(y)}" }
    }
    val areaPathSignal: Signal<String?> = values.map { series ->
        val coords = computeSparklineCoords(series)
        if (coords.isEmpty()) {
            ""
        } else {
            buildString {
                val (x0, y0) = coords.first()
                append("M ")
                append(formatSvgCoord(x0))
                append(' ')
                append(formatSvgCoord(y0))
                for (i in 1 until coords.size) {
                    val (xi, yi) = coords[i]
                    append(" L ")
                    append(formatSvgCoord(xi))
                    append(' ')
                    append(formatSvgCoord(yi))
                }
                val (xLast, _) = coords.last()
                append(" L ")
                append(formatSvgCoord(xLast))
                append(" 38 L ")
                append(formatSvgCoord(x0))
                append(" 38 Z")
            }
        }
    }

    surface(
        id = id,
        tone = surfaceTone,
        padding = Space.Md,
        radius = Radii.Md,
        bordered = true,
        tag = "figure",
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
                    tag = "figcaption",
                )
                if (summary != null) {
                    text(
                        id = "$id.summary",
                        content = summary,
                        tone = TextTone.Primary,
                        emphasis = TextEmphasis.Code,
                        tag = "span",
                    )
                }
            }
            svg(
                id = "$id.chart",
                viewBox = "0 0 120 40",
                accessibleLabel = label,
                inlineSize = width,
                blockSize = height,
            ) {
                if (fillArea) {
                    defs {
                        linearGradient(
                            id = gradientId,
                            x1 = "0",
                            y1 = "0",
                            x2 = "0",
                            y2 = "1",
                        ) {
                            stop(offset = "0%", stopColor = strokeColor, stopOpacity = "0.32")
                            stop(offset = "100%", stopColor = strokeColor, stopOpacity = "0.02")
                        }
                    }
                    path(
                        fill = "url(#$gradientId)",
                        stroke = "none",
                    ) {
                        attr("d", areaPathSignal)
                    }
                }
                polyline(
                    fill = "none",
                    stroke = strokeColor,
                    strokeWidth = "2",
                ) {
                    attr("points", pointsSignal)
                    attr("stroke-linecap", "round")
                    attr("stroke-linejoin", "round")
                }
            }
        }
    }
}

/**
 * Convenience [sparkline] overload for a static [List] of numeric samples.
 *
 * @param id Stable node identifier.
 * @param label Mandatory non-blank accessible label describing the metric trend.
 * @param values Static ordered list of numeric samples.
 * @param summary Optional static summary readout displayed beside [label].
 * @param tone Semantic [BadgeTone] resolving the stroke and gradient fill color token.
 * @param fillArea When `true`, renders a vertical gradient area fill beneath the line.
 * @param width Logical inline width token of the SVG viewport.
 * @param height Logical block height token of the SVG viewport.
 * @param surfaceTone Semantic [SurfaceTone] applied to the outer card surface.
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer surface.
 */
fun TopologyScope.sparkline(
    id: String,
    label: String,
    values: List<Double>,
    summary: String? = null,
    tone: BadgeTone = BadgeTone.Info,
    fillArea: Boolean = true,
    width: LengthToken = Percent(100.0),
    height: LengthToken = Px(48),
    surfaceTone: SurfaceTone = SurfaceTone.Surface1,
    modifier: StyleModifier = StyleModifier.Empty,
) = sparkline(
    id = id,
    label = label,
    values = constSignal(values),
    summary = summary?.let { constSignal(it) },
    tone = tone,
    fillArea = fillArea,
    width = width,
    height = height,
    surfaceTone = surfaceTone,
    modifier = modifier,
)

/**
 * Single labeled horizontal bar entry rendered inside [barList].
 *
 * @property id Stable unique identifier suffix for this bar row.
 * @property label Non-blank category or series label.
 * @property value Reactive numeric value determining bar length relative to the chart scale.
 * @property formattedValue Optional reactive formatted readout displayed at inline-end.
 * @property tone Semantic [BadgeTone] controlling the SVG fill token for this bar.
 * @throws IllegalArgumentException if [id] or [label] is blank.
 */
data class BarListItem(
    val id: String,
    val label: String,
    val value: Signal<Double>,
    val formattedValue: Signal<String>? = null,
    val tone: BadgeTone = BadgeTone.Info,
) {
    init {
        require(id.isNotBlank()) { "BarListItem.id must not be blank" }
        require(label.isNotBlank()) { "BarListItem.label must not be blank" }
    }

    /**
     * Convenience constructor accepting a static numeric [value] and optional static [formattedValue].
     */
    constructor(
        id: String,
        label: String,
        value: Double,
        formattedValue: String? = null,
        tone: BadgeTone = BadgeTone.Info,
    ) : this(
        id = id,
        label = label,
        value = constSignal(value),
        formattedValue = formattedValue?.let { constSignal(it) },
        tone = tone,
    )
}

/**
 * Horizontal labeled bar chart composed strictly from `:blok-primitives` [surface], [list],
 * [row], [text], and pure-SVG proportional bars with reactive width attributes.
 *
 * @param id Stable node identifier.
 * @param items Non-empty ordered list of [BarListItem] rows to display.
 * @param title Optional heading rendered above the bar list.
 * @param maxValue Optional explicit positive upper scale bound; when `null`, derives the scale
 *   from the maximum current value across [items].
 * @param headingLevel Semantic heading rank for [title] (`1..6`, defaults to `3`).
 * @param surfaceTone Semantic [SurfaceTone] applied to the enclosing card surface.
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer surface.
 * @throws IllegalArgumentException if [items] is empty or [maxValue] is non-positive/non-finite.
 */
fun TopologyScope.barList(
    id: String,
    items: List<BarListItem>,
    title: String? = null,
    maxValue: Double? = null,
    headingLevel: Int = 3,
    surfaceTone: SurfaceTone = SurfaceTone.Surface1,
    modifier: StyleModifier = StyleModifier.Empty,
) {
    require(items.isNotEmpty()) { "barList '$id' requires at least one BarListItem" }
    maxValue?.let {
        require(it.isFinite() && it > 0.0) { "barList '$id' maxValue must be finite and > 0, got $it" }
    }

    val scaleMax = maxValue ?: items
        .maxOf { it.value.currentUntracked().coerceAtLeast(0.0) }
        .let { if (it > 0.0) it else 1.0 }
    val secondaryTone = secondaryTextToneFor(surfaceTone)
    val regionLabel = title?.takeIf { it.isNotBlank() } ?: "Bar chart"

    surface(
        id = id,
        tone = surfaceTone,
        padding = Space.Md,
        radius = Radii.Md,
        bordered = true,
        tag = "section",
        ariaLabel = regionLabel,
        modifier = modifier,
    ) {
        column(id = "$id.stack", gap = Space.Sm) {
            if (!title.isNullOrBlank()) {
                heading(
                    id = "$id.title",
                    level = headingLevel,
                    text = title,
                    tone = TextTone.Primary,
                )
            }
            list(id = "$id.list", ordered = false, gap = Space.Sm) {
                for (entry in items) {
                    val widthPctSignal: Signal<String?> = entry.value.map { raw ->
                        val clamped = raw.coerceAtLeast(0.0)
                        val pct = ((clamped / scaleMax) * 100.0).coerceIn(0.0, 100.0)
                        formatSvgCoord(pct)
                    }
                    val readoutSignal = entry.formattedValue ?: entry.value.map { formatChartNumber(it) }

                    item(id = "$id.${entry.id}") {
                        column(id = "$id.${entry.id}.stack", gap = Space.Xs) {
                            row(
                                id = "$id.${entry.id}.header",
                                gap = Space.Sm,
                                align = FlexAlign.Center,
                                justify = FlexJustify.Between,
                            ) {
                                text(
                                    id = "$id.${entry.id}.label",
                                    content = entry.label,
                                    tone = TextTone.Primary,
                                    emphasis = TextEmphasis.Label,
                                    tag = "span",
                                )
                                text(
                                    id = "$id.${entry.id}.value",
                                    content = readoutSignal,
                                    tone = secondaryTone,
                                    emphasis = TextEmphasis.Code,
                                    tag = "span",
                                )
                            }
                            svg(
                                id = "$id.${entry.id}.bar",
                                viewBox = "0 0 100 8",
                                accessibleLabel = "${entry.label} proportion bar",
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
                                    fill = entry.tone.progressFillCssVar(),
                                ) {
                                    attr("width", widthPctSignal)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Pure-SVG circular donut ring gauge (`stroke-dasharray` / reactive `stroke-dashoffset`) with a
 * centered reactive percentage/readout `<text>` element and semantic `<figure>` / `<figcaption>`
 * labeling.
 *
 * @param id Stable node identifier.
 * @param label Mandatory non-blank caption describing what the ring measures.
 * @param value Reactive numeric measurement clamped into `0.0..max`.
 * @param max Positive maximum scale value (defaults to `100.0`).
 * @param centerLabel Optional reactive text rendered inside the ring center (defaults to integer percentage).
 * @param detail Optional supporting caption rendered below [label].
 * @param tone Semantic [BadgeTone] controlling the ring stroke token.
 * @param size Logical inline and block size of the square SVG ring (defaults to `112px`).
 * @param surfaceTone Semantic [SurfaceTone] applied to the enclosing figure card.
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer surface.
 * @throws IllegalArgumentException if [label] is blank or [max] is non-positive/non-finite.
 */
fun TopologyScope.donutMeter(
    id: String,
    label: String,
    value: Signal<Double>,
    max: Double = 100.0,
    centerLabel: Signal<String>? = null,
    detail: Signal<String>? = null,
    tone: BadgeTone = BadgeTone.Info,
    size: LengthToken = Px(112),
    surfaceTone: SurfaceTone = SurfaceTone.Surface1,
    modifier: StyleModifier = StyleModifier.Empty,
) {
    require(label.isNotBlank()) { "donutMeter '$id' label must not be blank" }
    require(max.isFinite() && max > 0.0) { "donutMeter '$id' max must be finite and > 0, got $max" }

    val radius = 40.0
    val circumference = 2.0 * PI * radius
    val dashArray = formatSvgCoord(circumference)
    val dashOffsetSignal: Signal<String?> = value.map { current ->
        val ratio = (current / max).coerceIn(0.0, 1.0)
        formatSvgCoord(circumference * (1.0 - ratio))
    }
    val resolvedCenterLabel = centerLabel ?: value.map { current ->
        val pct = ((current / max).coerceIn(0.0, 1.0) * 100.0).roundToInt()
        "$pct%"
    }
    val secondaryTone = secondaryTextToneFor(surfaceTone)

    surface(
        id = id,
        tone = surfaceTone,
        padding = Space.Md,
        radius = Radii.Md,
        bordered = true,
        tag = "figure",
        ariaLabel = label,
        modifier = modifier,
    ) {
        column(
            id = "$id.stack",
            gap = Space.Xs,
            align = FlexAlign.Center,
        ) {
            svg(
                id = "$id.ring",
                viewBox = "0 0 100 100",
                accessibleLabel = label,
                inlineSize = size,
                blockSize = size,
            ) {
                circle(
                    cx = "50",
                    cy = "50",
                    r = "40",
                    fill = "none",
                    stroke = "var(--blok-surface-2)",
                    strokeWidth = "10",
                )
                circle(
                    cx = "50",
                    cy = "50",
                    r = "40",
                    fill = "none",
                    stroke = tone.progressFillCssVar(),
                    strokeWidth = "10",
                    transform = "rotate(-90 50 50)",
                ) {
                    attr("stroke-dasharray", dashArray)
                    attr("stroke-dashoffset", dashOffsetSignal)
                    attr("stroke-linecap", "round")
                }
                svgText(
                    x = "50",
                    y = "50",
                    text = resolvedCenterLabel,
                    fill = "var(--blok-surface-fg, var(--blok-ink-primary))",
                    fontSize = "18",
                    textAnchor = "middle",
                    dominantBaseline = "central",
                ) {
                    attr("font-weight", "700")
                }
            }
            text(
                id = "$id.label",
                content = label,
                tone = TextTone.Primary,
                emphasis = TextEmphasis.Label,
                tag = "figcaption",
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
 * Convenience [donutMeter] overload accepting a static [Double] measurement value.
 *
 * @param id Stable node identifier.
 * @param label Mandatory non-blank caption describing what the ring measures.
 * @param value Static numeric measurement clamped into `0.0..max`.
 * @param max Positive maximum scale value (defaults to `100.0`).
 * @param centerLabel Optional static text rendered inside the ring center.
 * @param detail Optional supporting caption rendered below [label].
 * @param tone Semantic [BadgeTone] controlling the ring stroke token.
 * @param size Logical inline and block size of the square SVG ring.
 * @param surfaceTone Semantic [SurfaceTone] applied to the outer figure card.
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer surface.
 */
fun TopologyScope.donutMeter(
    id: String,
    label: String,
    value: Double,
    max: Double = 100.0,
    centerLabel: String? = null,
    detail: String? = null,
    tone: BadgeTone = BadgeTone.Info,
    size: LengthToken = Px(112),
    surfaceTone: SurfaceTone = SurfaceTone.Surface1,
    modifier: StyleModifier = StyleModifier.Empty,
) = donutMeter(
    id = id,
    label = label,
    value = constSignal(value),
    max = max,
    centerLabel = centerLabel?.let { constSignal(it) },
    detail = detail?.let { constSignal(it) },
    tone = tone,
    size = size,
    surfaceTone = surfaceTone,
    modifier = modifier,
)

// -----------------------------------------------------------------------------
// Marketing & Landing Page Components
// -----------------------------------------------------------------------------

/**
 * Contract-bound call-to-action trigger accepted by marketing components ([heroSection] and
 * [pricingTierCard]), supporting both [ActionHandle] `<button>` triggers and crawlable
 * [NavigationHandle] button-styled `<a>` links.
 *
 * @param I Intent type dispatched by the underlying contract handle.
 */
sealed interface CtaTrigger<I : Any> {
    /** Non-blank visible CTA label. */
    val label: String

    /**
     * Action-backed `<button>` CTA trigger bound to an [ActionHandle].
     *
     * @param I Intent type dispatched when clicked.
     * @property handle Contract [ActionHandle] wired to the CTA button.
     * @property label Non-blank visible button text.
     * @throws IllegalArgumentException if [label] is blank.
     */
    data class Action<I : Any>(
        val handle: ActionHandle<I>,
        override val label: String,
    ) : CtaTrigger<I> {
        init {
            require(label.isNotBlank()) { "CtaTrigger.Action label must not be blank" }
        }
    }

    /**
     * Navigation-backed `<a href>` CTA trigger bound to a [NavigationHandle] and styled as a
     * button via [LinkVariant.Button].
     *
     * @param I Intent type dispatched on plain left-click SPA navigation when configured.
     * @property handle Contract [NavigationHandle] wired to the CTA link.
     * @property label Non-blank visible link text.
     * @throws IllegalArgumentException if [label] is blank.
     */
    data class Link<I : Any>(
        val handle: NavigationHandle<I>,
        override val label: String,
    ) : CtaTrigger<I> {
        init {
            require(label.isNotBlank()) { "CtaTrigger.Link label must not be blank" }
        }
    }
}

/**
 * Product landing-page hero section featuring an optional eyebrow [statusBadge], display
 * [heading], lead value-proposition copy, Handle-First primary and optional secondary CTAs
 * ([CtaTrigger.Action] or [CtaTrigger.Link]), and an optional responsive visual [media] slot.
 *
 * @param I Intent type dispatched by the bound CTA handles.
 * @param id Stable node identifier.
 * @param title Non-blank display headline.
 * @param lead Non-blank introductory lead copy.
 * @param primaryCta Optional primary call-to-action trigger.
 * @param secondaryCta Optional secondary call-to-action trigger.
 * @param eyebrow Optional eyebrow pill badge label displayed above [title].
 * @param eyebrowTone Semantic [BadgeTone] applied to [eyebrow].
 * @param headingLevel Semantic heading rank for [title] (`1..6`, defaults to `1`).
 * @param tone Semantic [SurfaceTone] establishing the hero surface context.
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer surface.
 * @param media Optional visual slot (for example an [dev.blok.primitives.img], `picture`, or
 *   interactive preview card) arranged beside the copy on wide containers and stacked below on narrow ones.
 * @throws IllegalArgumentException if [title] or [lead] is blank.
 */
fun <I : Any> TopologyScope.heroSection(
    id: String,
    title: String,
    lead: String,
    primaryCta: CtaTrigger<I>? = null,
    secondaryCta: CtaTrigger<I>? = null,
    eyebrow: String? = null,
    eyebrowTone: BadgeTone = BadgeTone.Info,
    headingLevel: Int = 1,
    tone: SurfaceTone = SurfaceTone.Surface1,
    modifier: StyleModifier = StyleModifier.Empty,
    media: (TopologyScope.() -> Unit)? = null,
) {
    require(title.isNotBlank()) { "heroSection '$id' title must not be blank" }
    require(lead.isNotBlank()) { "heroSection '$id' lead must not be blank" }

    val secondaryTone = secondaryTextToneFor(tone)

    val renderCopyBlock: TopologyScope.() -> Unit = {
        column(id = "$id.copy", gap = Space.Md, align = FlexAlign.Start) {
            if (!eyebrow.isNullOrBlank()) {
                statusBadge(
                    id = "$id.eyebrow",
                    label = eyebrow,
                    tone = eyebrowTone,
                )
            }
            heading(
                id = "$id.title",
                level = headingLevel,
                text = title,
                tone = TextTone.Primary,
            )
            text(
                id = "$id.lead",
                content = lead,
                tone = secondaryTone,
                emphasis = TextEmphasis.Lead,
                tag = "p",
            )
            if (primaryCta != null || secondaryCta != null) {
                row(
                    id = "$id.actions",
                    gap = Space.Sm,
                    align = FlexAlign.Center,
                    wrap = true,
                ) {
                    if (primaryCta != null) {
                        renderCtaTrigger(
                            id = "$id.cta.primary",
                            cta = primaryCta,
                            buttonVariant = ButtonVariant.Primary,
                        )
                    }
                    if (secondaryCta != null) {
                        renderCtaTrigger(
                            id = "$id.cta.secondary",
                            cta = secondaryCta,
                            buttonVariant = ButtonVariant.Secondary,
                        )
                    }
                }
            }
        }
    }

    surface(
        id = id,
        tone = tone,
        padding = Space.Xxl,
        radius = Radii.Lg,
        bordered = true,
        tag = "section",
        ariaLabel = title,
        modifier = modifier,
    ) {
        containerBox(id = "$id.container", containerName = "hero") {
            if (media != null) {
                grid(
                    id = "$id.layout",
                    columns = RepeatAutoFit(Rem(18.0)),
                    gap = Space.Xl,
                    align = FlexAlign.Center,
                ) {
                    renderCopyBlock()
                    column(
                        id = "$id.media",
                        gap = Space.Sm,
                        align = FlexAlign.Stretch,
                        content = media,
                    )
                }
            } else {
                renderCopyBlock()
            }
        }
    }
}

/**
 * Single capability card descriptor rendered inside [featureGrid].
 *
 * @property id Stable unique identifier suffix for this feature card.
 * @property title Non-blank feature title.
 * @property description Non-blank concise explanation of the capability.
 * @property badge Optional short badge pill shown in the card header (e.g., `"Zero-JS"`).
 * @property badgeTone Semantic [BadgeTone] applied to [badge].
 * @property icon Optional decorative icon builder (such as a `:blok-primitives` [svg]).
 * @throws IllegalArgumentException if [id], [title], or [description] is blank.
 */
data class FeatureItem(
    val id: String,
    val title: String,
    val description: String,
    val badge: String? = null,
    val badgeTone: BadgeTone = BadgeTone.Info,
    val icon: (TopologyScope.() -> Unit)? = null,
) {
    init {
        require(id.isNotBlank()) { "FeatureItem.id must not be blank" }
        require(title.isNotBlank()) { "FeatureItem.title must not be blank" }
        require(description.isNotBlank()) { "FeatureItem.description must not be blank" }
    }
}

/**
 * Responsive auto-fit grid of product capability cards composed from `:blok-primitives` [grid],
 * [surface], optional icon slots, [heading], and [text].
 *
 * @param id Stable node identifier.
 * @param items Non-empty ordered list of [FeatureItem] cards.
 * @param minCardWidth Minimum inline card width before wrapping onto fewer columns (defaults to `16rem`).
 * @param headingLevel Semantic heading rank for card titles (`1..6`, defaults to `3`).
 * @param tone Semantic [SurfaceTone] applied to each feature card surface.
 * @param modifier Token-governed [StyleModifier] overrides applied to the grid container.
 * @throws IllegalArgumentException if [items] is empty.
 */
fun TopologyScope.featureGrid(
    id: String,
    items: List<FeatureItem>,
    minCardWidth: LengthToken = Rem(16.0),
    headingLevel: Int = 3,
    tone: SurfaceTone = SurfaceTone.Surface1,
    modifier: StyleModifier = StyleModifier.Empty,
) {
    require(items.isNotEmpty()) { "featureGrid '$id' requires at least one FeatureItem" }

    val secondaryTone = secondaryTextToneFor(tone)

    grid(
        id = id,
        columns = RepeatAutoFit(minCardWidth),
        gap = Space.Md,
        modifier = modifier,
    ) {
        for (item in items) {
            surface(
                id = "$id.${item.id}",
                tone = tone,
                padding = Space.Lg,
                radius = Radii.Md,
                bordered = true,
                tag = "article",
                ariaLabel = item.title,
            ) {
                column(id = "$id.${item.id}.stack", gap = Space.Sm) {
                    if (item.icon != null || !item.badge.isNullOrBlank()) {
                        row(
                            id = "$id.${item.id}.top",
                            gap = Space.Sm,
                            align = FlexAlign.Center,
                            justify = FlexJustify.Between,
                        ) {
                            item.icon?.invoke(this)
                            if (!item.badge.isNullOrBlank()) {
                                statusBadge(
                                    id = "$id.${item.id}.badge",
                                    label = item.badge,
                                    tone = item.badgeTone,
                                )
                            }
                        }
                    }
                    heading(
                        id = "$id.${item.id}.title",
                        level = headingLevel,
                        text = item.title,
                        tone = TextTone.Primary,
                    )
                    text(
                        id = "$id.${item.id}.description",
                        content = item.description,
                        tone = secondaryTone,
                        emphasis = TextEmphasis.Body,
                        tag = "p",
                    )
                }
            }
        }
    }
}

/**
 * Structured pricing plan descriptor rendered by [pricingTierCard].
 *
 * @property id Stable unique tier identifier suffix.
 * @property name Non-blank plan name (e.g., `"Starter"`, `"Pro"`, `"Enterprise"`).
 * @property price Reactive price readout signal (e.g., `"$49"` or `"Custom"`).
 * @property billingPeriod Optional billing interval suffix (e.g., `"/ month"`).
 * @property summary Optional concise description of who this tier serves.
 * @property highlightBadge Optional highlight pill label (e.g., `"Most Popular"`).
 * @property highlightTone Semantic [BadgeTone] applied to [highlightBadge].
 * @property featured When `true`, renders with elevated surface contrast and primary CTA emphasis.
 * @property features Non-empty ordered list of included plan capabilities.
 * @throws IllegalArgumentException if [id] or [name] is blank, or if [features] is empty.
 */
data class PricingTier(
    val id: String,
    val name: String,
    val price: Signal<String>,
    val billingPeriod: String? = null,
    val summary: String? = null,
    val highlightBadge: String? = null,
    val highlightTone: BadgeTone = BadgeTone.Info,
    val featured: Boolean = false,
    val features: List<String>,
) {
    init {
        require(id.isNotBlank()) { "PricingTier.id must not be blank" }
        require(name.isNotBlank()) { "PricingTier.name must not be blank" }
        require(features.isNotEmpty()) { "PricingTier '$id' requires at least one feature" }
    }

    /**
     * Convenience constructor accepting a static [price] string.
     */
    constructor(
        id: String,
        name: String,
        price: String,
        billingPeriod: String? = null,
        summary: String? = null,
        highlightBadge: String? = null,
        highlightTone: BadgeTone = BadgeTone.Info,
        featured: Boolean = false,
        features: List<String>,
    ) : this(
        id = id,
        name = name,
        price = constSignal(price),
        billingPeriod = billingPeriod,
        summary = summary,
        highlightBadge = highlightBadge,
        highlightTone = highlightTone,
        featured = featured,
        features = features,
    )
}

/**
 * Pricing tier card composed from `:blok-primitives` [surface], optional highlight [statusBadge],
 * tier [heading], reactive price readout, included capability [list], and a Handle-First
 * [CtaTrigger] (`ActionHandle` button or `NavigationHandle` link).
 *
 * @param I Intent type dispatched by [cta].
 * @param id Stable node identifier.
 * @param tier Structured [PricingTier] metadata and feature list.
 * @param cta Contract-bound [CtaTrigger] for selecting or inquiring about this tier.
 * @param headingLevel Semantic heading rank for the tier name (`1..6`, defaults to `3`).
 * @param modifier Token-governed [StyleModifier] overrides applied to the card surface.
 */
fun <I : Any> TopologyScope.pricingTierCard(
    id: String,
    tier: PricingTier,
    cta: CtaTrigger<I>,
    headingLevel: Int = 3,
    modifier: StyleModifier = StyleModifier.Empty,
) {
    val cardTone = if (tier.featured) SurfaceTone.Surface2 else SurfaceTone.Surface1
    val secondaryTone = secondaryTextToneFor(cardTone)

    surface(
        id = id,
        tone = cardTone,
        padding = Space.Lg,
        radius = Radii.Lg,
        bordered = true,
        tag = "article",
        ariaLabel = "${tier.name} pricing tier",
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
                heading(
                    id = "$id.name",
                    level = headingLevel,
                    text = tier.name,
                    tone = TextTone.Primary,
                )
                if (!tier.highlightBadge.isNullOrBlank()) {
                    statusBadge(
                        id = "$id.badge",
                        label = tier.highlightBadge,
                        tone = tier.highlightTone,
                    )
                }
            }
            if (!tier.summary.isNullOrBlank()) {
                text(
                    id = "$id.summary",
                    content = tier.summary,
                    tone = secondaryTone,
                    emphasis = TextEmphasis.Caption,
                    tag = "p",
                )
            }
            row(
                id = "$id.pricing",
                gap = Space.Xs,
                align = FlexAlign.Baseline,
                wrap = true,
            ) {
                text(
                    id = "$id.price",
                    content = tier.price,
                    tone = TextTone.Primary,
                    emphasis = TextEmphasis.Lead,
                    tag = "p",
                )
                if (!tier.billingPeriod.isNullOrBlank()) {
                    text(
                        id = "$id.period",
                        content = tier.billingPeriod,
                        tone = secondaryTone,
                        emphasis = TextEmphasis.Caption,
                        tag = "span",
                    )
                }
            }
            divider(id = "$id.divider")
            list(id = "$id.features", ordered = false, gap = Space.Xs) {
                tier.features.forEachIndexed { idx, feature ->
                    item(id = "$id.feature.$idx") {
                        text(
                            id = "$id.feature.$idx.text",
                            content = feature,
                            tone = TextTone.Primary,
                            emphasis = TextEmphasis.Body,
                            tag = "span",
                        )
                    }
                }
            }
            renderCtaTrigger(
                id = "$id.cta",
                cta = cta,
                buttonVariant = if (tier.featured) ButtonVariant.Primary else ButtonVariant.Secondary,
            )
        }
    }
}

// -----------------------------------------------------------------------------
// Private Helpers
// -----------------------------------------------------------------------------

private fun <I : Any> TopologyScope.renderCtaTrigger(
    id: String,
    cta: CtaTrigger<I>,
    buttonVariant: ButtonVariant,
) {
    when (cta) {
        is CtaTrigger.Action -> button(
            id = id,
            handle = cta.handle,
            label = cta.label,
            variant = buttonVariant,
        )
        is CtaTrigger.Link -> link(
            id = id,
            handle = cta.handle,
            label = cta.label,
            variant = LinkVariant.Button,
        )
    }
}

private fun computeSparklineCoords(series: List<Double>): List<Pair<Double, Double>> {
    val finite = series.filter { it.isFinite() }
    if (finite.isEmpty()) return emptyList()
    if (finite.size == 1) return listOf(2.0 to 20.0, 118.0 to 20.0)
    val minV = finite.min()
    val maxV = finite.max()
    val span = maxV - minV
    val count = finite.size
    return List(count) { idx ->
        val x = 2.0 + (idx.toDouble() / (count - 1).toDouble()) * 116.0
        val y = if (span == 0.0) {
            20.0
        } else {
            36.0 - ((finite[idx] - minV) / span) * 32.0
        }
        x to y
    }
}

private fun formatSvgCoord(value: Double): String {
    if (!value.isFinite()) return "0"
    val tenths = (value * 10.0).roundToInt()
    val whole = tenths / 10
    val frac = abs(tenths % 10)
    return if (frac == 0) {
        whole.toString()
    } else if (tenths < 0 && whole == 0) {
        "-0.$frac"
    } else {
        "$whole.$frac"
    }
}

private fun formatChartNumber(value: Double): String {
    if (!value.isFinite()) return "0"
    val asLong = value.toLong()
    return if (value == asLong.toDouble() && abs(value) < 1e15) {
        asLong.toString()
    } else {
        formatSvgCoord(value)
    }
}

private fun sanitizeSvgId(raw: String): String = buildString(raw.length) {
    for (ch in raw.trim()) {
        append(if (ch.isLetterOrDigit() || ch == '-' || ch == '_') ch else '-')
    }
}.trim('-').ifEmpty { "svg" }
