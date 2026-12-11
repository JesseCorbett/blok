package dev.blok.components.builder

import dev.blok.chronicle.Computed
import dev.blok.chronicle.Signal
import dev.blok.chronicle.SimulationVerdict
import dev.blok.chronicle.asSignal
import dev.blok.chronicle.isConstant
import dev.blok.chronicle.map
import dev.blok.components.alertBanner
import dev.blok.primitives.TextEmphasis
import dev.blok.primitives.TextTone
import dev.blok.primitives.column
import dev.blok.primitives.divider
import dev.blok.primitives.heading
import dev.blok.primitives.row
import dev.blok.primitives.showWhen
import dev.blok.primitives.spacer
import dev.blok.primitives.surface
import dev.blok.primitives.svg
import dev.blok.primitives.text
import dev.blok.style.FlexAlign
import dev.blok.style.FlexJustify
import dev.blok.style.LengthToken
import dev.blok.style.Percent
import dev.blok.style.Px
import dev.blok.style.Radii
import dev.blok.style.RadiusToken
import dev.blok.style.Space
import dev.blok.style.StyleModifier
import dev.blok.style.SurfaceTone
import dev.blok.topology.TopologyScope
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Eagerly validates that a constant [Signal] string is non-blank during topology assembly.
 *
 * @param value Reactive or constant string [Signal] to validate.
 * @param message Lazy error message builder invoked when [value] is constant and blank.
 * @throws IllegalArgumentException if [value] is constant and blank.
 */
fun requireNonBlankIfConstant(value: Signal<String>, message: () -> String) {
    if (value.isConstant) {
        require(value.currentUntracked().isNotBlank(), message)
    }
}

/**
 * Standard bordered card frame composing `:blok-primitives` [surface] and an inner vertical
 * [column] stack (`"$id.stack"`), returning whatever value [content] produces.
 *
 * @param R Result type returned by [content].
 * @param id Stable node identifier for the outer [surface].
 * @param tone Reactive semantic [SurfaceTone] establishing the card surface context.
 * @param padding Logical padding inside the card surface.
 * @param radius Corner radius token.
 * @param bordered Whether to draw a 1px token-backed border.
 * @param tag HTML element tag for the outer surface (defaults to `"section"`).
 * @param ariaLabel Optional reactive `aria-label` attached to the outer surface.
 * @param stackGap Vertical spacing token inside `"$id.stack"`.
 * @param modifier Token-governed [StyleModifier] overrides applied to the outer surface.
 * @param content Child topology builder executing inside `"$id.stack"`.
 * @return Result returned by [content].
 */
fun <R> TopologyScope.cardFrame(
    id: String,
    tone: Signal<SurfaceTone> = SurfaceTone.Surface1.asSignal,
    padding: LengthToken = Space.Md,
    radius: RadiusToken = Radii.Md,
    bordered: Boolean = true,
    tag: String = "section",
    ariaLabel: Signal<String>? = null,
    stackGap: LengthToken = Space.Md,
    modifier: StyleModifier = StyleModifier.Empty,
    content: TopologyScope.() -> R,
): R = surface(
    id = id,
    tone = tone,
    padding = padding,
    radius = radius,
    bordered = bordered,
    tag = tag,
    ariaLabel = ariaLabel,
    modifier = modifier,
) {
    column(id = "$id.stack", gap = stackGap, content = content)
}

/**
 * Standard card header row (`"$id.header"`) pairing a title + optional subtitle stack
 * (`"$id.titles"`) with an optional trailing badge or control slot.
 *
 * @param id Base component node identifier (`"$id.header"`, `"$id.titles"`, `"$id.title"`, `"$id.subtitle"`).
 * @param title Reactive non-blank heading text signal.
 * @param subtitle Optional reactive subtitle signal (omitted when constant and blank, or toggled via [showWhen] when reactive).
 * @param headingLevel Semantic heading rank (`1..6`, defaults to `2`).
 * @param wrap Whether header items wrap on narrow containers (defaults to `true`).
 * @param trailing Optional trailing topology builder (such as a `statusBadge` or close button).
 */
fun TopologyScope.cardHeader(
    id: String,
    title: Signal<String>,
    subtitle: Signal<String>? = null,
    headingLevel: Int = 2,
    wrap: Boolean = true,
    trailing: (TopologyScope.() -> Unit)? = null,
) {
    row(
        id = "$id.header",
        gap = Space.Sm,
        align = FlexAlign.Center,
        justify = FlexJustify.Between,
        wrap = wrap,
    ) {
        column(id = "$id.titles", gap = Space.Xs) {
            heading(
                id = "$id.title",
                level = headingLevel,
                text = title,
                tone = TextTone.Primary,
            )
            if (subtitle != null) {
                if (subtitle.isConstant) {
                    if (subtitle.currentUntracked().isNotBlank()) {
                        text(
                            id = "$id.subtitle",
                            content = subtitle,
                            tone = TextTone.Secondary,
                            emphasis = TextEmphasis.Caption,
                            tag = "p",
                        )
                    }
                } else {
                    showWhen(
                        id = "$id.subtitle.show",
                        condition = subtitle.map { it.isNotBlank() },
                    ) {
                        text(
                            id = "$id.subtitle",
                            content = subtitle,
                            tone = TextTone.Secondary,
                            emphasis = TextEmphasis.Caption,
                            tag = "p",
                        )
                    }
                }
            }
        }
        trailing?.invoke(this)
    }
}

/**
 * Standard card or dialog footer action row pairing an optional leading [divider] with an
 * end-aligned wrapping [row].
 *
 * @param R Result type returned by [content].
 * @param id Base component node identifier.
 * @param showDivider Whether to emit a horizontal [divider] before the action row.
 * @param dividerId Node identifier for the divider (defaults to `"$id.divider"`).
 * @param rowId Node identifier for the action row (defaults to `"$id.actions"`).
 * @param justify Main-axis alignment for footer controls (defaults to [FlexJustify.End]).
 * @param content Child topology builder populating footer action buttons.
 * @return Result returned by [content].
 */
fun <R> TopologyScope.actionFooterRow(
    id: String,
    showDivider: Boolean = true,
    dividerId: String = "$id.divider",
    rowId: String = "$id.actions",
    justify: FlexJustify = FlexJustify.End,
    content: TopologyScope.() -> R,
): R {
    if (showDivider) {
        divider(id = dividerId)
    }
    return row(
        id = rowId,
        gap = Space.Sm,
        align = FlexAlign.Center,
        justify = justify,
        wrap = true,
        content = content,
    )
}

/**
 * Renders reactive `SimulatedGuard` feedback banners (`alertBanner` wrapped in `showWhen`) for a
 * [Computed] [SimulationVerdict]:
 * - When [showAllowedImpact] is `true`, renders an impact preview banner whenever the verdict is
 *   [SimulationVerdict.Allowed] with a non-blank summary.
 * - Whenever the verdict is [SimulationVerdict.Blocked], renders a danger banner joining all
 *   violated invariant reasons with `" • "` (or [SimulationVerdict.Blocked.primaryReason] when single).
 *
 * @param id Base node identifier prefix.
 * @param guard Reactive [Computed] [SimulationVerdict] evaluated by `Chronicle.dryRun`.
 * @param blockedTitle Reactive non-blank heading for the blocked-guard banner.
 * @param blockedId Node identifier for the blocked `showWhen` wrapper (defaults to `"$id.blocked"`).
 * @param showAllowedImpact Whether to surface allowed-action impact summaries.
 * @param impactTitle Reactive non-blank heading for the allowed impact preview banner.
 * @param impactId Node identifier for the impact `showWhen` wrapper (defaults to `"$id.impact"`).
 * @param impactTone Reactive [SemanticTone] applied to the allowed impact preview banner.
 */
fun TopologyScope.guardAlertBanners(
    id: String,
    guard: Computed<SimulationVerdict>,
    blockedTitle: Signal<String>,
    blockedId: String = "$id.blocked",
    showAllowedImpact: Boolean = false,
    impactTitle: Signal<String> = "Predicted impact".asSignal,
    impactId: String = "$id.impact",
    impactTone: Signal<SemanticTone> = SemanticTone.Info.asSignal,
) {
    if (showAllowedImpact) {
        val hasAllowedSummary = guard.map(label = "$impactId.allowed") { verdict ->
            verdict is SimulationVerdict.Allowed && verdict.summary.isNotBlank()
        }
        val allowedSummary = guard.map(label = "$impactId.summary") { verdict ->
            (verdict as? SimulationVerdict.Allowed)?.summary.orEmpty()
        }
        showWhen(id = impactId, condition = hasAllowedSummary) {
            alertBanner(
                id = "$impactId.banner",
                title = impactTitle,
                message = allowedSummary,
                tone = impactTone,
            )
        }
    }

    val isBlocked = guard.map(label = "$blockedId.flag") { verdict ->
        verdict is SimulationVerdict.Blocked
    }
    val blockedReason = guard.map(label = "$blockedId.reason") { verdict ->
        when (verdict) {
            is SimulationVerdict.Blocked -> {
                if (verdict.violations.size > 1) {
                    verdict.violations.joinToString(" • ") { it.message }
                } else {
                    verdict.primaryReason
                }
            }
            is SimulationVerdict.Allowed -> ""
        }
    }
    showWhen(id = blockedId, condition = isBlocked) {
        alertBanner(
            id = "$blockedId.banner",
            title = blockedTitle,
            message = blockedReason,
            tone = SemanticTone.Danger.asSignal,
        )
    }
}

/**
 * Reduced-motion-safe surface-token placeholder block used inside `loadingState` and
 * `skeletonCard`.
 *
 * @param id Stable node identifier for the placeholder surface (`"$id.fill"` for inner spacer).
 * @param tone Reactive [SurfaceTone] contrasting with the enclosing container.
 * @param padding Logical inner padding token.
 * @param spacerSize Size token applied to the inner [spacer].
 * @param radius Corner radius token.
 * @param modifier Token-governed [StyleModifier] overrides applied to the placeholder [surface].
 */
fun TopologyScope.skeletonBlock(
    id: String,
    tone: Signal<SurfaceTone>,
    padding: LengthToken = Space.Sm,
    spacerSize: LengthToken = padding,
    radius: RadiusToken = Radii.Sm,
    modifier: StyleModifier = StyleModifier.Empty,
) {
    surface(
        id = id,
        tone = tone,
        padding = padding,
        radius = radius,
        bordered = false,
        tag = "div",
        modifier = modifier,
    ) {
        spacer(id = "$id.fill", size = spacerSize)
    }
}

/**
 * Pure-SVG `100 x 8` horizontal proportion bar track shared by `progressBar` and `barList`.
 *
 * @param id Stable node identifier for the `<svg>` element.
 * @param accessibleLabel Reactive non-blank accessible label for the track.
 * @param widthPct Reactive percentage width string (`"0"`..`"100"`).
 * @param tone Reactive [SemanticTone] controlling the indicator fill token.
 * @param ariaMin Optional static `aria-valuemin` attribute attached to the indicator `<rect>`.
 * @param ariaMax Optional reactive `aria-valuemax` attribute attached to the indicator `<rect>`.
 * @param ariaNow Optional reactive `aria-valuenow` attribute attached to the indicator `<rect>`.
 */
fun TopologyScope.proportionTrackSvg(
    id: String,
    accessibleLabel: Signal<String>,
    widthPct: Signal<String?>,
    tone: Signal<SemanticTone>,
    ariaMin: String? = null,
    ariaMax: Signal<String?>? = null,
    ariaNow: Signal<String?>? = null,
) {
    svg(
        id = id,
        viewBox = "0 0 100 8",
        accessibleLabel = accessibleLabel,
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
        ) {
            attr("fill", tone.map { it.accentCssVar() })
            attr("width", widthPct)
            if (ariaMin != null) attr("aria-valuemin", ariaMin)
            if (ariaMax != null) attr("aria-valuemax", ariaMax)
            if (ariaNow != null) attr("aria-valuenow", ariaNow)
        }
    }
}

/**
 * Formats an SVG coordinate rounded to one decimal place without locale-dependent separators.
 *
 * @param value Numeric SVG coordinate value.
 * @return Deterministic decimal string (`"0"` for non-finite inputs).
 */
fun formatSvgCoord(value: Double): String {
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

/**
 * Formats a numeric chart readout cleanly, dropping `.0` on integral values.
 *
 * @param value Numeric chart value.
 * @return Formatted readout string (`"0"` for non-finite inputs).
 */
fun formatChartNumber(value: Double): String {
    if (!value.isFinite()) return "0"
    val asLong = value.toLong()
    return if (value == asLong.toDouble() && abs(value) < 1e15) {
        asLong.toString()
    } else {
        formatSvgCoord(value)
    }
}

/**
 * Sanitizes an arbitrary node ID into a valid SVG `id` token for `<linearGradient>` / `<defs>`.
 *
 * @param raw Raw identifier string.
 * @return Sanitized SVG-safe identifier (`"svg"` when empty).
 */
fun sanitizeSvgId(raw: String): String = buildString(raw.length) {
    for (ch in raw.trim()) {
        append(if (ch.isLetterOrDigit() || ch == '-' || ch == '_') ch else '-')
    }
}.trim('-').ifEmpty { "svg" }
