package dev.blok.components

import dev.blok.chronicle.Signal
import dev.blok.chronicle.asSignal
import dev.blok.chronicle.combine
import dev.blok.chronicle.combineAll
import dev.blok.chronicle.isConstant
import dev.blok.chronicle.map
import dev.blok.components.builder.accentCssVar
import dev.blok.components.builder.cardFrame
import dev.blok.components.builder.formatChartNumber
import dev.blok.components.builder.formatSvgCoord
import dev.blok.components.builder.proportionTrackSvg
import dev.blok.components.builder.requireNonBlankIfConstant
import dev.blok.components.builder.sanitizeSvgId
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
import dev.blok.primitives.showWhen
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
 * @param label Mandatory non-blank reactive accessible label describing the metric trend.
 * @param values Reactive ordered series of numeric samples plotted from inline-start to inline-end.
 * @param summary Optional reactive summary readout displayed beside [label] (e.g., `"+14.2%"`).
 * @param tone Reactive semantic [BadgeTone] resolving the stroke and gradient fill color token.
 * @param fillArea When `true`, renders a subtle vertical `linearGradient` area fill beneath the line.
 * @param width Logical inline width token of the SVG viewport (defaults to `100%`).
 * @param height Logical block height token of the SVG viewport (defaults to `48px`).
 * @param surfaceTone Reactive semantic [SurfaceTone] applied to the enclosing card surface.
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer surface.
 * @throws IllegalArgumentException if [label] is constant and blank.
 */
fun TopologyScope.sparkline(
    id: String,
    label: Signal<String>,
    values: Signal<List<Double>>,
    summary: Signal<String>? = null,
    tone: Signal<BadgeTone> = BadgeTone.Info.asSignal,
    fillArea: Boolean = true,
    width: LengthToken = Percent(100.0),
    height: LengthToken = Px(48),
    surfaceTone: Signal<SurfaceTone> = SurfaceTone.Surface1.asSignal,
    modifier: StyleModifier = StyleModifier.Empty,
) {
    requireNonBlankIfConstant(label) { "sparkline '$id' label must not be blank" }

    val strokeColorSignal: Signal<String?> = tone.map { it.accentCssVar() }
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

    cardFrame(
        id = id,
        tone = surfaceTone,
        padding = Space.Md,
        radius = Radii.Md,
        bordered = true,
        tag = "figure",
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
                        stop(offset = "0%", stopColor = tone.currentUntracked().accentCssVar(), stopOpacity = "0.32") {
                            attr("stop-color", strokeColorSignal)
                        }
                        stop(offset = "100%", stopColor = tone.currentUntracked().accentCssVar(), stopOpacity = "0.02") {
                            attr("stop-color", strokeColorSignal)
                        }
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
                strokeWidth = "2",
            ) {
                attr("stroke", strokeColorSignal)
                attr("points", pointsSignal)
                attr("stroke-linecap", "round")
                attr("stroke-linejoin", "round")
            }
        }
    }
}

/**
 * Single labeled horizontal bar entry rendered inside [barList].
 *
 * @property id Stable unique identifier suffix for this bar row.
 * @property label Non-blank reactive category or series label.
 * @property value Reactive numeric value determining bar length relative to the chart scale.
 * @property formattedValue Optional reactive formatted readout displayed at inline-end.
 * @property tone Reactive semantic [BadgeTone] controlling the SVG fill token for this bar.
 * @throws IllegalArgumentException if [id] is blank or [label] is constant and blank.
 */
data class BarListItem(
    val id: String,
    val label: Signal<String>,
    val value: Signal<Double>,
    val formattedValue: Signal<String>? = null,
    val tone: Signal<BadgeTone> = BadgeTone.Info.asSignal,
) {
    init {
        require(id.isNotBlank()) { "BarListItem.id must not be blank" }
        requireNonBlankIfConstant(label) { "BarListItem '$id' label must not be blank" }
    }
}

/**
 * Horizontal labeled bar chart composed strictly from `:blok-primitives` [surface], [list],
 * [row], [text], and pure-SVG proportional bars with reactive width attributes and reactive
 * dynamic scale recalculation.
 *
 * @param id Stable node identifier.
 * @param items Non-empty ordered list of [BarListItem] rows to display.
 * @param title Optional reactive heading rendered above the bar list.
 * @param maxValue Optional explicit reactive positive upper scale bound; when `null`, derives the
 *   scale reactively across all [items] via [combineAll].
 * @param headingLevel Semantic heading rank for [title] (`1..6`, defaults to `3`).
 * @param surfaceTone Reactive semantic [SurfaceTone] applied to the enclosing card surface.
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer surface.
 * @throws IllegalArgumentException if [items] is empty or [maxValue] is constant and non-positive/non-finite.
 */
fun TopologyScope.barList(
    id: String,
    items: List<BarListItem>,
    title: Signal<String>? = null,
    maxValue: Signal<Double>? = null,
    headingLevel: Int = 3,
    surfaceTone: Signal<SurfaceTone> = SurfaceTone.Surface1.asSignal,
    modifier: StyleModifier = StyleModifier.Empty,
) {
    require(items.isNotEmpty()) { "barList '$id' requires at least one BarListItem" }
    if (maxValue != null && maxValue.isConstant) {
        val m = maxValue.currentUntracked()
        require(m.isFinite() && m > 0.0) { "barList '$id' maxValue must be finite and > 0, got $m" }
    }

    val scaleMaxSignal: Signal<Double> = maxValue?.map { m ->
        if (m.isFinite() && m > 0.0) m else 1.0
    } ?: combineAll(items.map { it.value }, label = "$id.scaleMax") { values ->
        values.maxOf { it.coerceAtLeast(0.0) }.let { if (it > 0.0) it else 1.0 }
    }
    val regionLabel = title?.map { it.ifBlank { "Bar chart" } } ?: "Bar chart".asSignal

    cardFrame(
        id = id,
        tone = surfaceTone,
        padding = Space.Md,
        radius = Radii.Md,
        bordered = true,
        tag = "section",
        ariaLabel = regionLabel,
        stackGap = Space.Sm,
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
        list(id = "$id.list", ordered = false, gap = Space.Sm) {
            for (entry in items) {
                val widthPctSignal: Signal<String?> = combine(entry.value, scaleMaxSignal) { raw, scaleMax ->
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
                                tone = TextTone.Secondary,
                                emphasis = TextEmphasis.Code,
                                tag = "span",
                            )
                        }
                        proportionTrackSvg(
                            id = "$id.${entry.id}.bar",
                            accessibleLabel = entry.label.map { "$it proportion bar" },
                            widthPct = widthPctSignal,
                            tone = entry.tone,
                        )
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
 * @param label Mandatory non-blank reactive caption describing what the ring measures.
 * @param value Reactive numeric measurement clamped into `0.0..max`.
 * @param max Reactive positive maximum scale value (defaults to `100.0`).
 * @param centerLabel Optional reactive text rendered inside the ring center (defaults to integer percentage).
 * @param detail Optional reactive supporting caption rendered below [label].
 * @param tone Reactive semantic [BadgeTone] controlling the ring stroke token.
 * @param size Logical inline and block size of the square SVG ring (defaults to `112px`).
 * @param surfaceTone Reactive semantic [SurfaceTone] applied to the enclosing figure card.
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer surface.
 * @throws IllegalArgumentException if [label] is constant and blank or [max] is constant and non-positive/non-finite.
 */
fun TopologyScope.donutMeter(
    id: String,
    label: Signal<String>,
    value: Signal<Double>,
    max: Signal<Double> = 100.0.asSignal,
    centerLabel: Signal<String>? = null,
    detail: Signal<String>? = null,
    tone: Signal<BadgeTone> = BadgeTone.Info.asSignal,
    size: LengthToken = Px(112),
    surfaceTone: Signal<SurfaceTone> = SurfaceTone.Surface1.asSignal,
    modifier: StyleModifier = StyleModifier.Empty,
) {
    requireNonBlankIfConstant(label) { "donutMeter '$id' label must not be blank" }
    if (max.isConstant) {
        val m = max.currentUntracked()
        require(m.isFinite() && m > 0.0) { "donutMeter '$id' max must be finite and > 0, got $m" }
    }

    val radius = 40.0
    val circumference = 2.0 * PI * radius
    val dashArray = formatSvgCoord(circumference)
    val dashOffsetSignal: Signal<String?> = combine(value, max) { current, m ->
        val safeMax = if (m.isFinite() && m > 0.0) m else 1.0
        val ratio = (current / safeMax).coerceIn(0.0, 1.0)
        formatSvgCoord(circumference * (1.0 - ratio))
    }
    val resolvedCenterLabel = centerLabel ?: combine(value, max) { current, m ->
        val safeMax = if (m.isFinite() && m > 0.0) m else 1.0
        val pct = ((current / safeMax).coerceIn(0.0, 1.0) * 100.0).roundToInt()
        "$pct%"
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
                    strokeWidth = "10",
                    transform = "rotate(-90 50 50)",
                ) {
                    attr("stroke", tone.map { it.accentCssVar() })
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
                    tone = TextTone.Secondary,
                    emphasis = TextEmphasis.Caption,
                    tag = "p",
                )
            }
        }
    }
}

// -----------------------------------------------------------------------------
// Marketing & Landing Page Components
// -----------------------------------------------------------------------------

/**
 * Contract-bound call-to-action trigger accepted by marketing components ([heroSection] and
 * [pricingTierCard]), supporting both [ActionHandle] `<button>` triggers and crawlable
 * [NavigationHandle] button-styled `<a>` links.
 *
 * @param I Covariant intent type dispatched by the underlying contract handle.
 */
sealed interface CtaTrigger<out I : Any> {
    /** Non-blank reactive visible CTA label. */
    val label: Signal<String>

    /**
     * Action-backed `<button>` CTA trigger bound to an [ActionHandle].
     *
     * @param I Covariant intent type dispatched when clicked.
     * @property handle Contract [ActionHandle] wired to the CTA button.
     * @property label Non-blank reactive visible button text.
     * @throws IllegalArgumentException if [label] is constant and blank.
     */
    data class Action<out I : Any>(
        val handle: ActionHandle<I>,
        override val label: Signal<String>,
    ) : CtaTrigger<I> {
        init {
            requireNonBlankIfConstant(label) { "CtaTrigger.Action label must not be blank" }
        }
    }

    /**
     * Navigation-backed `<a href>` CTA trigger bound to a [NavigationHandle] and styled as a
     * button via [LinkVariant.Button].
     *
     * @param I Covariant intent type dispatched on plain left-click SPA navigation when configured.
     * @property handle Contract [NavigationHandle] wired to the CTA link.
     * @property label Non-blank reactive visible link text.
     * @throws IllegalArgumentException if [label] is constant and blank.
     */
    data class Link<out I : Any>(
        val handle: NavigationHandle<I>,
        override val label: Signal<String>,
    ) : CtaTrigger<I> {
        init {
            requireNonBlankIfConstant(label) { "CtaTrigger.Link label must not be blank" }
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
 * @param title Non-blank reactive display headline.
 * @param lead Non-blank reactive introductory lead copy.
 * @param primaryCta Optional primary call-to-action trigger.
 * @param secondaryCta Optional secondary call-to-action trigger.
 * @param eyebrow Optional reactive eyebrow pill badge label displayed above [title].
 * @param eyebrowTone Reactive semantic [BadgeTone] applied to [eyebrow].
 * @param headingLevel Semantic heading rank for [title] (`1..6`, defaults to `1`).
 * @param tone Reactive semantic [SurfaceTone] establishing the hero surface context.
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer surface.
 * @param media Optional visual slot arranged beside the copy on wide containers and stacked below on narrow ones.
 * @throws IllegalArgumentException if [title] or [lead] is constant and blank.
 */
fun <I : Any> TopologyScope.heroSection(
    id: String,
    title: Signal<String>,
    lead: Signal<String>,
    primaryCta: CtaTrigger<I>? = null,
    secondaryCta: CtaTrigger<I>? = null,
    eyebrow: Signal<String>? = null,
    eyebrowTone: Signal<BadgeTone> = BadgeTone.Info.asSignal,
    headingLevel: Int = 1,
    tone: Signal<SurfaceTone> = SurfaceTone.Surface1.asSignal,
    modifier: StyleModifier = StyleModifier.Empty,
    media: (TopologyScope.() -> Unit)? = null,
) {
    requireNonBlankIfConstant(title) { "heroSection '$id' title must not be blank" }
    requireNonBlankIfConstant(lead) { "heroSection '$id' lead must not be blank" }

    val renderCopyBlock: TopologyScope.() -> Unit = {
        column(id = "$id.copy", gap = Space.Md, align = FlexAlign.Start) {
            if (eyebrow != null) {
                if (eyebrow.isConstant) {
                    if (eyebrow.currentUntracked().isNotBlank()) {
                        statusBadge(
                            id = "$id.eyebrow",
                            label = eyebrow,
                            tone = eyebrowTone,
                        )
                    }
                } else {
                    showWhen(id = "$id.eyebrow.show", condition = eyebrow.map { it.isNotBlank() }) {
                        statusBadge(
                            id = "$id.eyebrow",
                            label = eyebrow,
                            tone = eyebrowTone,
                        )
                    }
                }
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
                tone = TextTone.Secondary,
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
 * @property title Non-blank reactive feature title.
 * @property description Non-blank reactive concise explanation of the capability.
 * @property badge Optional reactive short badge pill shown in the card header (e.g., `"Zero-JS"`).
 * @property badgeTone Reactive semantic [BadgeTone] applied to [badge].
 * @property icon Optional decorative icon builder (such as a `:blok-primitives` [svg]).
 * @throws IllegalArgumentException if [id] is blank or [title]/[description] is constant and blank.
 */
data class FeatureItem(
    val id: String,
    val title: Signal<String>,
    val description: Signal<String>,
    val badge: Signal<String>? = null,
    val badgeTone: Signal<BadgeTone> = BadgeTone.Info.asSignal,
    val icon: (TopologyScope.() -> Unit)? = null,
) {
    init {
        require(id.isNotBlank()) { "FeatureItem.id must not be blank" }
        requireNonBlankIfConstant(title) { "FeatureItem '$id' title must not be blank" }
        requireNonBlankIfConstant(description) { "FeatureItem '$id' description must not be blank" }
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
 * @param tone Reactive semantic [SurfaceTone] applied to each feature card surface.
 * @param modifier Token-governed [StyleModifier] overrides applied to the grid container.
 * @throws IllegalArgumentException if [items] is empty.
 */
fun TopologyScope.featureGrid(
    id: String,
    items: List<FeatureItem>,
    minCardWidth: LengthToken = Rem(16.0),
    headingLevel: Int = 3,
    tone: Signal<SurfaceTone> = SurfaceTone.Surface1.asSignal,
    modifier: StyleModifier = StyleModifier.Empty,
) {
    require(items.isNotEmpty()) { "featureGrid '$id' requires at least one FeatureItem" }

    grid(
        id = id,
        columns = RepeatAutoFit(minCardWidth),
        gap = Space.Md,
        modifier = modifier,
    ) {
        for (item in items) {
            cardFrame(
                id = "$id.${item.id}",
                tone = tone,
                padding = Space.Lg,
                radius = Radii.Md,
                bordered = true,
                tag = "article",
                ariaLabel = item.title,
                stackGap = Space.Sm,
            ) {
                val showTopRow = item.icon != null ||
                    (item.badge != null && !(item.badge.isConstant && item.badge.currentUntracked().isBlank()))
                if (showTopRow) {
                    row(
                        id = "$id.${item.id}.top",
                        gap = Space.Sm,
                        align = FlexAlign.Center,
                        justify = FlexJustify.Between,
                    ) {
                        item.icon?.invoke(this)
                        item.badge?.let { badgeSig ->
                            if (badgeSig.isConstant) {
                                statusBadge(
                                    id = "$id.${item.id}.badge",
                                    label = badgeSig,
                                    tone = item.badgeTone,
                                )
                            } else {
                                showWhen(
                                    id = "$id.${item.id}.badge.show",
                                    condition = badgeSig.map { it.isNotBlank() },
                                ) {
                                    statusBadge(
                                        id = "$id.${item.id}.badge",
                                        label = badgeSig,
                                        tone = item.badgeTone,
                                    )
                                }
                            }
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
                    tone = TextTone.Secondary,
                    emphasis = TextEmphasis.Body,
                    tag = "p",
                )
            }
        }
    }
}

/**
 * Structured pricing plan descriptor rendered by [pricingTierCard].
 *
 * @property id Stable unique tier identifier suffix.
 * @property name Non-blank reactive plan name (e.g., `"Starter"`, `"Pro"`, `"Enterprise"`).
 * @property price Reactive price readout signal (e.g., `"$49"` or `"Custom"`).
 * @property billingPeriod Optional reactive billing interval suffix (e.g., `"/ month"`).
 * @property summary Optional reactive concise description of who this tier serves.
 * @property highlightBadge Optional reactive highlight pill label (e.g., `"Most Popular"`).
 * @property highlightTone Reactive semantic [BadgeTone] applied to [highlightBadge].
 * @property featured When `true`, renders with elevated surface contrast and primary CTA emphasis.
 * @property features Non-empty ordered list of reactive included plan capabilities.
 * @throws IllegalArgumentException if [id] is blank, [name] is constant and blank, or [features] is empty.
 */
data class PricingTier(
    val id: String,
    val name: Signal<String>,
    val price: Signal<String>,
    val billingPeriod: Signal<String>? = null,
    val summary: Signal<String>? = null,
    val highlightBadge: Signal<String>? = null,
    val highlightTone: Signal<BadgeTone> = BadgeTone.Info.asSignal,
    val featured: Boolean = false,
    val features: List<Signal<String>>,
) {
    init {
        require(id.isNotBlank()) { "PricingTier.id must not be blank" }
        requireNonBlankIfConstant(name) { "PricingTier '$id' name must not be blank" }
        require(features.isNotEmpty()) { "PricingTier '$id' requires at least one feature" }
    }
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

    cardFrame(
        id = id,
        tone = cardTone.asSignal,
        padding = Space.Lg,
        radius = Radii.Lg,
        bordered = true,
        tag = "article",
        ariaLabel = tier.name.map { "$it pricing tier" },
        stackGap = Space.Md,
        modifier = modifier,
    ) {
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
            tier.highlightBadge?.let { badgeSig ->
                if (badgeSig.isConstant) {
                    if (badgeSig.currentUntracked().isNotBlank()) {
                        statusBadge(
                            id = "$id.badge",
                            label = badgeSig,
                            tone = tier.highlightTone,
                        )
                    }
                } else {
                    showWhen(id = "$id.badge.show", condition = badgeSig.map { it.isNotBlank() }) {
                        statusBadge(
                            id = "$id.badge",
                            label = badgeSig,
                            tone = tier.highlightTone,
                        )
                    }
                }
            }
        }
        tier.summary?.let { sumSig ->
            if (sumSig.isConstant) {
                if (sumSig.currentUntracked().isNotBlank()) {
                    text(
                        id = "$id.summary",
                        content = sumSig,
                        tone = TextTone.Secondary,
                        emphasis = TextEmphasis.Caption,
                        tag = "p",
                    )
                }
            } else {
                showWhen(id = "$id.summary.show", condition = sumSig.map { it.isNotBlank() }) {
                    text(
                        id = "$id.summary",
                        content = sumSig,
                        tone = TextTone.Secondary,
                        emphasis = TextEmphasis.Caption,
                        tag = "p",
                    )
                }
            }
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
            tier.billingPeriod?.let { periodSig ->
                if (periodSig.isConstant) {
                    if (periodSig.currentUntracked().isNotBlank()) {
                        text(
                            id = "$id.period",
                            content = periodSig,
                            tone = TextTone.Secondary,
                            emphasis = TextEmphasis.Caption,
                            tag = "span",
                        )
                    }
                } else {
                    showWhen(id = "$id.period.show", condition = periodSig.map { it.isNotBlank() }) {
                        text(
                            id = "$id.period",
                            content = periodSig,
                            tone = TextTone.Secondary,
                            emphasis = TextEmphasis.Caption,
                            tag = "span",
                        )
                    }
                }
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
            variant = buttonVariant.asSignal,
        )
        is CtaTrigger.Link -> link(
            id = id,
            handle = cta.handle,
            label = cta.label,
            variant = LinkVariant.Button.asSignal,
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
