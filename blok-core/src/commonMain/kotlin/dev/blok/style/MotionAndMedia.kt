package dev.blok.style

import dev.blok.BlokInternal
import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.roundToInt

private val CSS_IDENT_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9_-]*$")
private val FORBIDDEN_RAW_VIEWPORT_UNIT_REGEX = Regex(
    pattern = "(?:^|[^a-zA-Z])(vw|vh)(?:$|[^a-zA-Z])",
    option = RegexOption.IGNORE_CASE,
)

internal fun requireValidCssIdent(value: String, fieldName: String) {
    require(CSS_IDENT_REGEX.matches(value) && !value.equals("none", ignoreCase = true)) {
        "$fieldName must be a valid non-'none' CSS identifier matching ^[a-zA-Z][a-zA-Z0-9_-]*$, got '$value'"
    }
}

internal fun requireSafeCssValue(value: String, fieldName: String) {
    require(value.isNotBlank()) { "$fieldName must not be blank" }
    require(!FORBIDDEN_RAW_VIEWPORT_UNIT_REGEX.containsMatchIn(value)) {
        "$fieldName must not use raw 'vw' or 'vh' units (use dvh, svh, cqi, rem, px, or % instead): '$value'"
    }
    require(value.none { it == ';' || it == '{' || it == '}' || it == '<' || it == '>' || it == '\n' || it == '\r' }) {
        "$fieldName contains disallowed CSS syntax characters: '$value'"
    }
}

internal fun formatMotionNumber(value: Double): String {
    if (value == 0.0) return "0"
    val rounded = (value * 1000.0).roundToInt() / 1000.0
    if (rounded == 0.0) return "0"
    val asLong = rounded.toLong()
    return if (rounded == asLong.toDouble() && abs(rounded) < 1e15) {
        asLong.toString()
    } else {
        rounded.toString()
    }
}

/**
 * Signed CSS offset token for motion translations and clip shapes, permitting negative, zero,
 * and positive finite offsets while forbidding raw viewport units (`vw`/`vh`) and arbitrary CSS strings.
 */
@Serializable
sealed interface MotionOffset {
    /**
     * Serialized CSS `<length-percentage>` value emitted by [ScopedStyleCollector].
     */
    @BlokInternal
    val cssValue: String

    /** Zero offset (`0`). */
    @Serializable
    data object Zero : MotionOffset {
        @BlokInternal
        override val cssValue: String = "0"
    }

    /**
     * Signed pixel offset (`px`).
     *
     * @property value Offset in CSS pixels (may be negative for upward/startward translation).
     */
    @Serializable
    data class Px(val value: Int) : MotionOffset {
        @BlokInternal
        override val cssValue: String
            get() = "${value}px"
    }

    /**
     * Signed root-em offset (`rem`).
     *
     * @property value Finite offset in `rem` units (may be negative).
     * @throws IllegalArgumentException if [value] is non-finite.
     */
    @Serializable
    data class Rem(val value: Double) : MotionOffset {
        init {
            require(value.isFinite()) { "MotionOffset.Rem must be finite, got $value" }
        }

        @BlokInternal
        override val cssValue: String
            get() = "${formatMotionNumber(value)}rem"
    }

    /**
     * Signed percentage offset (`%`).
     *
     * @property value Finite offset percentage (may be negative).
     * @throws IllegalArgumentException if [value] is non-finite.
     */
    @Serializable
    data class Percent(val value: Double) : MotionOffset {
        init {
            require(value.isFinite()) { "MotionOffset.Percent must be finite, got $value" }
        }

        @BlokInternal
        override val cssValue: String
            get() = "${formatMotionNumber(value)}%"
    }
}

/**
 * Constrained elevation shadow scale mapped to OKLCH-tinted theme shadow custom properties.
 *
 * @property cssValue Internal CSS `box-shadow` expression emitted by [ScopedStyleCollector].
 */
@Serializable
enum class ShadowToken(
    @property:BlokInternal
    val cssValue: String,
) {
    /** No drop shadow (`none`). */
    None("none"),

    /** Subtle resting shadow (`--blok-shadow-sm`). */
    Sm("var(--blok-shadow-sm)"),

    /** Medium raised shadow (`--blok-shadow-md`). */
    Md("var(--blok-shadow-md)"),

    /** Large floating overlay shadow (`--blok-shadow-lg`). */
    Lg("var(--blok-shadow-lg)"),
}

/**
 * Serializable border-radius scale mapped to `--blok-radius-*` CSS custom properties.
 *
 * @property cssValue Internal CSS `border-radius` expression emitted by [ScopedStyleCollector].
 */
@Serializable
enum class RadiusScale(
    @property:BlokInternal
    val cssValue: String,
) {
    /** Square corners (`0`). */
    None("0"),

    /** Extra-small corner radius (`--blok-radius-xs`). */
    Xs("var(--blok-radius-xs, 0.25rem)"),

    /** Small corner radius (`--blok-radius-sm`). */
    Sm("var(--blok-radius-sm, 0.375rem)"),

    /** Medium corner radius (`--blok-radius-md`). */
    Md("var(--blok-radius-md, 0.625rem)"),

    /** Large corner radius (`--blok-radius-lg`). */
    Lg("var(--blok-radius-lg, 0.875rem)"),

    /** Extra-large corner radius (`--blok-radius-xl`). */
    Xl("var(--blok-radius-xl, 1.125rem)"),

    /** Adaptive interactive control radius (`--blok-radius-control`). */
    Control("var(--blok-radius-control, var(--blok-radius-md, 0.625rem))"),

    /** Adaptive surface container radius (`--blok-radius-surface`). */
    Surface("var(--blok-radius-surface, var(--blok-radius-lg, 0.875rem))"),

    /** Full capsule/pill radius (`9999px`). */
    Pill("9999px"),
}

/**
 * Logical text alignment token mapped to CSS `text-align`.
 *
 * @property cssValue Internal CSS `text-align` keyword.
 */
@Serializable
enum class TextAlign(
    @property:BlokInternal
    val cssValue: String,
) {
    /** Inline-start text alignment (`start`). */
    Start("start"),

    /** Centered text alignment (`center`). */
    Center("center"),

    /** Inline-end text alignment (`end`). */
    End("end"),
}

/**
 * Compositor-friendly CSS `clip-path` basic-shape token for reveal transitions and keyframes.
 */
@Serializable
sealed interface ClipShape {
    /**
     * Serialized CSS `clip-path` function string.
     */
    @BlokInternal
    val cssValue: String

    /**
     * Rectangular `inset(top right bottom left [round radius])` clip shape.
     *
     * @property top Top inset offset.
     * @property right Right inset offset.
     * @property bottom Bottom inset offset.
     * @property left Left inset offset.
     * @property round Optional corner radius applied to the clipped rectangle.
     */
    @Serializable
    data class Inset(
        val top: MotionOffset = MotionOffset.Zero,
        val right: MotionOffset = top,
        val bottom: MotionOffset = top,
        val left: MotionOffset = right,
        val round: RadiusScale? = null,
    ) : ClipShape {
        @OptIn(BlokInternal::class)
        @BlokInternal
        override val cssValue: String
            get() {
                val base = "inset(${top.cssValue} ${right.cssValue} ${bottom.cssValue} ${left.cssValue})"
                return if (round != null) {
                    "inset(${top.cssValue} ${right.cssValue} ${bottom.cssValue} ${left.cssValue} round ${round.cssValue})"
                } else {
                    base
                }
            }
    }

    /**
     * Circular `circle(radius at x y)` clip shape.
     *
     * @property radius Non-negative circle radius.
     * @property atX Horizontal center position.
     * @property atY Vertical center position.
     * @throws IllegalArgumentException if [radius] is negative.
     */
    @Serializable
    data class Circle(
        val radius: MotionOffset = MotionOffset.Percent(50.0),
        val atX: MotionOffset = MotionOffset.Percent(50.0),
        val atY: MotionOffset = MotionOffset.Percent(50.0),
    ) : ClipShape {
        init {
            when (radius) {
                is MotionOffset.Px -> require(radius.value >= 0) { "ClipShape.Circle radius must be >= 0, got ${radius.value}px" }
                is MotionOffset.Rem -> require(radius.value >= 0.0) { "ClipShape.Circle radius must be >= 0, got ${radius.value}rem" }
                is MotionOffset.Percent -> require(radius.value >= 0.0) { "ClipShape.Circle radius must be >= 0, got ${radius.value}%" }
                MotionOffset.Zero -> Unit
            }
        }

        @OptIn(BlokInternal::class)
        @BlokInternal
        override val cssValue: String
            get() = "circle(${radius.cssValue} at ${atX.cssValue} ${atY.cssValue})"
    }
}

/**
 * Serializable CSS Grid track specification used inside responsive [StyleOverride.gridColumns]
 * rules so [StyleModifier] remains fully serializable and free of raw CSS strings.
 */
@Serializable
sealed interface ResponsiveTrack {
    /**
     * Serialized CSS Grid track-sizing expression emitted by [ScopedStyleCollector].
     */
    @BlokInternal
    val cssValue: String

    /**
     * Flexible fraction track (`fr`).
     *
     * @property value Finite strictly positive fraction factor.
     * @throws IllegalArgumentException if [value] is non-finite or `<= 0.0`.
     */
    @Serializable
    data class Fr(val value: Double) : ResponsiveTrack {
        init {
            require(value.isFinite() && value > 0.0) { "ResponsiveTrack.Fr must be finite and > 0, got $value" }
        }

        @BlokInternal
        override val cssValue: String
            get() = "${formatMotionNumber(value)}fr"
    }

    /**
     * Fixed `rem` track.
     *
     * @property value Finite non-negative width in `rem`.
     * @throws IllegalArgumentException if [value] is non-finite or `< 0.0`.
     */
    @Serializable
    data class RemTrack(val value: Double) : ResponsiveTrack {
        init {
            require(value.isFinite() && value >= 0.0) { "ResponsiveTrack.RemTrack must be finite and >= 0, got $value" }
        }

        @BlokInternal
        override val cssValue: String
            get() = "${formatMotionNumber(value)}rem"
    }

    /**
     * Fixed `px` track.
     *
     * @property value Non-negative width in CSS pixels.
     * @throws IllegalArgumentException if [value] is `< 0`.
     */
    @Serializable
    data class PxTrack(val value: Int) : ResponsiveTrack {
        init {
            require(value >= 0) { "ResponsiveTrack.PxTrack must be >= 0, got $value" }
        }

        @BlokInternal
        override val cssValue: String
            get() = "${value}px"
    }

    /** Intrinsic `auto` track sizing. */
    @Serializable
    data object Auto : ResponsiveTrack {
        @BlokInternal
        override val cssValue: String = "auto"
    }

    /**
     * Bounded `minmax(minRem, maxTrack)` track.
     *
     * @property minRem Finite non-negative minimum width in `rem`.
     * @property maxTrack Upper bound [ResponsiveTrack].
     * @throws IllegalArgumentException if [minRem] is non-finite or `< 0.0`.
     */
    @Serializable
    data class MinMaxRem(
        val minRem: Double,
        val maxTrack: ResponsiveTrack,
    ) : ResponsiveTrack {
        init {
            require(minRem.isFinite() && minRem >= 0.0) {
                "ResponsiveTrack.MinMaxRem minRem must be finite and >= 0, got $minRem"
            }
        }

        @OptIn(BlokInternal::class)
        @BlokInternal
        override val cssValue: String
            get() = "minmax(${formatMotionNumber(minRem)}rem, ${maxTrack.cssValue})"
    }

    /**
     * Overflow-safe responsive `repeat(auto-fit, minmax(min(100%, minRem), 1fr))` column list.
     *
     * @property minRem Finite non-negative minimum column width in `rem`.
     * @throws IllegalArgumentException if [minRem] is non-finite or `< 0.0`.
     */
    @Serializable
    data class RepeatAutoFitRem(val minRem: Double) : ResponsiveTrack {
        init {
            require(minRem.isFinite() && minRem >= 0.0) {
                "ResponsiveTrack.RepeatAutoFitRem minRem must be finite and >= 0, got $minRem"
            }
        }

        @BlokInternal
        override val cssValue: String
            get() = "repeat(auto-fit, minmax(min(100%, ${formatMotionNumber(minRem)}rem), 1fr))"
    }
}

/**
 * Converts a supported [TrackSize] into a serializable [ResponsiveTrack] for use in responsive
 * [StyleOverride.gridColumns] declarations.
 *
 * Supports [Fr], [Auto], [Fixed] with [Rem] or [Px], [MinMax] with [Rem] lower bound, and
 * [RepeatAutoFit] with [Rem] minimum track.
 *
 * @return Equivalent serializable [ResponsiveTrack].
 * @throws IllegalArgumentException if this [TrackSize] uses non-serializable or unsupported bounds.
 */
fun TrackSize.toResponsiveTrack(): ResponsiveTrack = when (this) {
    is Fr -> ResponsiveTrack.Fr(value)
    Auto -> ResponsiveTrack.Auto
    is Fixed -> when (val len = length) {
        is Rem -> ResponsiveTrack.RemTrack(len.value)
        is Px -> ResponsiveTrack.PxTrack(len.value)
        else -> throw IllegalArgumentException(
            "TrackSize.Fixed(${len::class.simpleName}) cannot be converted to ResponsiveTrack; use Rem or Px.",
        )
    }
    is MinMax -> when (val minLen = min) {
        is Rem -> ResponsiveTrack.MinMaxRem(minLen.value, max.toResponsiveTrack())
        else -> throw IllegalArgumentException(
            "TrackSize.MinMax(${minLen::class.simpleName}) cannot be converted to ResponsiveTrack; use Rem.",
        )
    }
    is RepeatAutoFit -> when (val minLen = minTrack) {
        is Rem -> ResponsiveTrack.RepeatAutoFitRem(minLen.value)
        else -> throw IllegalArgumentException(
            "TrackSize.RepeatAutoFit(${minLen::class.simpleName}) cannot be converted to ResponsiveTrack; use Rem.",
        )
    }
    else -> throw IllegalArgumentException(
        "TrackSize '${this::class.simpleName}' cannot be converted to @Serializable ResponsiveTrack.",
    )
}

/**
 * Theme-governed transition/animation duration token.
 */
@Serializable
sealed interface DurationToken {
    /**
     * Serialized CSS time value (`0ms`, `var(--blok-duration-*)`, or `<n>ms`).
     */
    @BlokInternal
    val cssValue: String

    /**
     * Resolves the numeric duration in milliseconds against [motion] for headless audits
     * (such as `motion.flash-frequency`) and reduced-motion slowdown synthesis.
     */
    @BlokInternal
    fun resolveMs(motion: MotionSpec): Int

    /** Zero-duration instant change (`0ms`). */
    @Serializable
    data object Instant : DurationToken {
        @BlokInternal
        override val cssValue: String = "0ms"

        @BlokInternal
        override fun resolveMs(motion: MotionSpec): Int = 0
    }

    /** Micro-interaction duration backed by `--blok-duration-fast`. */
    @Serializable
    data object Fast : DurationToken {
        @BlokInternal
        override val cssValue: String = "var(--blok-duration-fast)"

        @BlokInternal
        override fun resolveMs(motion: MotionSpec): Int = motion.fastMs
    }

    /** Standard UI transition duration backed by `--blok-duration-normal`. */
    @Serializable
    data object Normal : DurationToken {
        @BlokInternal
        override val cssValue: String = "var(--blok-duration-normal)"

        @BlokInternal
        override fun resolveMs(motion: MotionSpec): Int = motion.normalMs
    }

    /** Emphasized layout/overlay duration backed by `--blok-duration-emphasized`. */
    @Serializable
    data object Emphasized : DurationToken {
        @BlokInternal
        override val cssValue: String = "var(--blok-duration-emphasized)"

        @BlokInternal
        override fun resolveMs(motion: MotionSpec): Int = motion.emphasizedMs
    }

    /** Deliberate/ambient motion duration backed by `--blok-duration-slow`. */
    @Serializable
    data object Slow : DurationToken {
        @BlokInternal
        override val cssValue: String = "var(--blok-duration-slow)"

        @BlokInternal
        override fun resolveMs(motion: MotionSpec): Int = motion.slowMs
    }

    /**
     * Explicit duration in milliseconds.
     *
     * @property value Non-negative duration in milliseconds.
     * @throws IllegalArgumentException if [value] is `< 0`.
     */
    @Serializable
    data class Ms(val value: Int) : DurationToken {
        init {
            require(value >= 0) { "DurationToken.Ms must be >= 0, got $value" }
        }

        @BlokInternal
        override val cssValue: String
            get() = "${value}ms"

        @BlokInternal
        override fun resolveMs(motion: MotionSpec): Int = value
    }
}

/**
 * Theme-governed CSS timing-function token.
 */
@Serializable
sealed interface EasingToken {
    /**
     * Serialized CSS timing function expression emitted by [ScopedStyleCollector].
     */
    @BlokInternal
    val cssValue: String

    /** Standard easing curve (`--blok-ease-standard`). */
    @Serializable
    data object Standard : EasingToken {
        @BlokInternal
        override val cssValue: String = "var(--blok-ease-standard)"
    }

    /** Decelerating entry curve (`--blok-ease-enter`). */
    @Serializable
    data object Enter : EasingToken {
        @BlokInternal
        override val cssValue: String = "var(--blok-ease-enter)"
    }

    /** Accelerating exit curve (`--blok-ease-exit`). */
    @Serializable
    data object Exit : EasingToken {
        @BlokInternal
        override val cssValue: String = "var(--blok-ease-exit)"
    }

    /** Overshoot spring curve (`--blok-ease-spring`). */
    @Serializable
    data object Spring : EasingToken {
        @BlokInternal
        override val cssValue: String = "var(--blok-ease-spring)"
    }

    /** Constant velocity (`linear`). */
    @Serializable
    data object Linear : EasingToken {
        @BlokInternal
        override val cssValue: String = "linear"
    }

    /** Symmetric ease (`ease-in-out`). */
    @Serializable
    data object EaseInOut : EasingToken {
        @BlokInternal
        override val cssValue: String = "ease-in-out"
    }

    /**
     * Custom cubic Bézier timing function `cubic-bezier(x1, y1, x2, y2)`.
     *
     * @property x1 First control point X coordinate in `0.0..1.0`.
     * @property y1 Finite first control point Y coordinate (may overshoot `[0.0, 1.0]`).
     * @property x2 Second control point X coordinate in `0.0..1.0`.
     * @property y2 Finite second control point Y coordinate (may overshoot `[0.0, 1.0]`).
     * @throws IllegalArgumentException if `x1`/`x2` are outside `0.0..1.0` or any coordinate is non-finite.
     */
    @Serializable
    data class CubicBezier(
        val x1: Double,
        val y1: Double,
        val x2: Double,
        val y2: Double,
    ) : EasingToken {
        init {
            require(x1.isFinite() && x1 in 0.0..1.0) { "CubicBezier.x1 must be finite in 0.0..1.0, got $x1" }
            require(y1.isFinite()) { "CubicBezier.y1 must be finite, got $y1" }
            require(x2.isFinite() && x2 in 0.0..1.0) { "CubicBezier.x2 must be finite in 0.0..1.0, got $x2" }
            require(y2.isFinite()) { "CubicBezier.y2 must be finite, got $y2" }
        }

        @BlokInternal
        override val cssValue: String
            get() = "cubic-bezier(${formatMotionNumber(x1)}, ${formatMotionNumber(y1)}, ${formatMotionNumber(x2)}, ${formatMotionNumber(y2)})"
    }
}

/**
 * Safe CSS transition property groups excluding layout-thrashing properties and CSS `all`.
 *
 * @property cssProperties Exact CSS property names transitioned for this group.
 * @property isSpatial Whether any property in this group performs spatial movement or clipping.
 */
@Serializable
enum class TransitionProperty(
    @property:BlokInternal
    val cssProperties: List<String>,
    @property:BlokInternal
    val isSpatial: Boolean,
) {
    /** Color and SVG paint properties (`color`, `background-color`, `border-color`, `fill`, `stroke`). */
    Colors(listOf("color", "background-color", "border-color", "fill", "stroke"), isSpatial = false),

    /** Element opacity (`opacity`). */
    Opacity(listOf("opacity"), isSpatial = false),

    /** Compositor transform properties (`transform`, `translate`, `scale`, `rotate`). */
    Transform(listOf("transform", "translate", "scale", "rotate"), isSpatial = true),

    /** Box shadow elevation (`box-shadow`). */
    Shadow(listOf("box-shadow"), isSpatial = false),

    /** Clip-path reveal geometry (`clip-path`). */
    ClipPath(listOf("clip-path"), isSpatial = true),

    /** Non-spatial visual properties (colors, opacity, and box-shadow). */
    Visual(listOf("color", "background-color", "border-color", "opacity", "box-shadow"), isSpatial = false),

    /** Standard interactive feedback properties (colors, opacity, shadow, transform, translate, scale). */
    Interactive(
        listOf("color", "background-color", "border-color", "opacity", "box-shadow", "transform", "translate", "scale"),
        isSpatial = true,
    ),

    /** All safe compositor/paint properties (never raw `all` or layout box geometry). */
    AllSafe(
        listOf(
            "color",
            "background-color",
            "border-color",
            "opacity",
            "box-shadow",
            "transform",
            "translate",
            "scale",
            "rotate",
            "clip-path",
        ),
        isSpatial = true,
    ),
}

/**
 * Policy governing how a transition, animation, or scroll motion degrades when the user requests
 * `@media (prefers-reduced-motion: reduce)`.
 */
@Serializable
enum class ReducedMotionPolicy {
    /** Completely disables the transition or animation under reduced motion. */
    Disable,

    /** Replaces spatial motion with an opacity-only fade under reduced motion. */
    FadeOnly,

    /** Slows down duration to a gentle pace under reduced motion. */
    SlowDown,

    /** Preserves non-spatial color/opacity/shadow transitions while suppressing spatial movement. */
    PreserveNonSpatial,
}

/**
 * Declarative CSS transition specification for [StyleModifier.transition].
 *
 * @property properties Non-empty list of safe [TransitionProperty] groups to transition.
 * @property duration Transition duration token.
 * @property easing Transition timing function token.
 * @property delay Optional start delay token.
 * @property reducedMotion Degradation policy under `prefers-reduced-motion: reduce`.
 * @throws IllegalArgumentException if [properties] is empty.
 */
@Serializable
data class TransitionSpec(
    val properties: List<TransitionProperty> = listOf(TransitionProperty.Interactive),
    val duration: DurationToken = DurationToken.Normal,
    val easing: EasingToken = EasingToken.Standard,
    val delay: DurationToken = DurationToken.Instant,
    val reducedMotion: ReducedMotionPolicy = ReducedMotionPolicy.PreserveNonSpatial,
) {
    init {
        require(properties.isNotEmpty()) { "TransitionSpec.properties must not be empty" }
    }

    companion object {
        /** Fast micro-interaction preset (`Fast`, `Standard` easing). */
        val Fast: TransitionSpec = TransitionSpec(
            properties = listOf(TransitionProperty.Interactive),
            duration = DurationToken.Fast,
            easing = EasingToken.Standard,
        )

        /** Default interactive preset (`Normal`, `Standard` easing). */
        val Standard: TransitionSpec = TransitionSpec(
            properties = listOf(TransitionProperty.Interactive),
            duration = DurationToken.Normal,
            easing = EasingToken.Standard,
        )

        /** Emphasized state transition preset (`Emphasized`, `Enter` easing). */
        val Emphasized: TransitionSpec = TransitionSpec(
            properties = listOf(TransitionProperty.Interactive),
            duration = DurationToken.Emphasized,
            easing = EasingToken.Enter,
        )

        /** Non-spatial color-only transition preset (`Fast`, `Colors`). */
        val Colors: TransitionSpec = TransitionSpec(
            properties = listOf(TransitionProperty.Colors),
            duration = DurationToken.Fast,
            easing = EasingToken.Standard,
        )
    }
}

/**
 * Built-in compositor-safe motion presets pre-synthesized in [CssSynthesizer].
 *
 * @property kebabName Suffix used in `data-blok-motion="<kebabName>"` and `blok-<kebabName>` `@keyframes`.
 * @property defaultDuration Default [DurationToken] for this preset.
 * @property defaultEasing Default [EasingToken] for this preset.
 * @property defaultIterations Default [IterationCount] for this preset.
 * @property defaultFillMode Default [AnimationFillMode] for this preset.
 * @property isSpatial Whether this preset animates spatial position, scale, or rotation.
 */
@Serializable
enum class MotionPreset(
    @property:BlokInternal
    val kebabName: String,
    val defaultDuration: DurationToken,
    val defaultEasing: EasingToken,
    val defaultIterations: IterationCount,
    val defaultFillMode: AnimationFillMode,
    @property:BlokInternal
    val isSpatial: Boolean,
) {
    /** Smooth opacity fade-in (`0 -> 1`). */
    FadeIn("fade-in", DurationToken.Normal, EasingToken.Enter, IterationCount.Times(1), AnimationFillMode.Both, false),

    /** Upward entrance with fade (`translateY(+0.75rem) -> 0`). */
    SlideUp("slide-up", DurationToken.Normal, EasingToken.Enter, IterationCount.Times(1), AnimationFillMode.Both, true),

    /** Downward entrance with fade (`translateY(-0.75rem) -> 0`). */
    SlideDown("slide-down", DurationToken.Normal, EasingToken.Enter, IterationCount.Times(1), AnimationFillMode.Both, true),

    /** Inline-start entrance with fade. */
    SlideInStart("slide-in-start", DurationToken.Normal, EasingToken.Enter, IterationCount.Times(1), AnimationFillMode.Both, true),

    /** Inline-end entrance with fade. */
    SlideInEnd("slide-in-end", DurationToken.Normal, EasingToken.Enter, IterationCount.Times(1), AnimationFillMode.Both, true),

    /** Subtle scale-up entrance (`0.95 -> 1.0`). */
    ScaleIn("scale-in", DurationToken.Normal, EasingToken.Enter, IterationCount.Times(1), AnimationFillMode.Both, true),

    /** Spring-eased pop-in entrance (`0.9 -> 1.0`). */
    PopIn("pop-in", DurationToken.Emphasized, EasingToken.Spring, IterationCount.Times(1), AnimationFillMode.Both, true),

    /** Continuous 360-degree rotation (`1000ms`, linear, infinite). */
    Spin("spin", DurationToken.Ms(1000), EasingToken.Linear, IterationCount.Infinite, AnimationFillMode.None, true),

    /** Gentle ambient opacity pulse (`1600ms`, ease-in-out, infinite). */
    Pulse("pulse", DurationToken.Ms(1600), EasingToken.EaseInOut, IterationCount.Infinite, AnimationFillMode.None, false),

    /** Loading shimmer opacity cycle (`1800ms`, linear, infinite). */
    Shimmer("shimmer", DurationToken.Ms(1800), EasingToken.Linear, IterationCount.Infinite, AnimationFillMode.None, false),
}

/**
 * Repetition count for CSS keyframe animations.
 */
@Serializable
sealed interface IterationCount {
    /**
     * Serialized CSS `animation-iteration-count` value.
     */
    @BlokInternal
    val cssValue: String

    /**
     * Finite repetition count (`>= 1`).
     *
     * @property count Number of times the animation runs (`>= 1`).
     * @throws IllegalArgumentException if [count] is `< 1`.
     */
    @Serializable
    data class Times(val count: Int) : IterationCount {
        init {
            require(count >= 1) { "IterationCount.Times must be >= 1, got $count" }
        }

        @BlokInternal
        override val cssValue: String
            get() = count.toString()
    }

    /** Infinite repetition (`infinite`). */
    @Serializable
    data object Infinite : IterationCount {
        @BlokInternal
        override val cssValue: String = "infinite"
    }
}

/**
 * CSS `animation-direction` playback direction.
 *
 * @property cssValue Internal CSS keyword.
 */
@Serializable
enum class AnimationDirection(
    @property:BlokInternal
    val cssValue: String,
) {
    /** Plays forward on every iteration (`normal`). */
    Normal("normal"),

    /** Plays backward on every iteration (`reverse`). */
    Reverse("reverse"),

    /** Alternates forward then backward (`alternate`). */
    Alternate("alternate"),

    /** Alternates backward then forward (`alternate-reverse`). */
    AlternateReverse("alternate-reverse"),
}

/**
 * CSS `animation-fill-mode` specifying style retention before and after animation execution.
 *
 * @property cssValue Internal CSS keyword.
 */
@Serializable
enum class AnimationFillMode(
    @property:BlokInternal
    val cssValue: String,
) {
    /** Styles apply only while playing (`none`). */
    None("none"),

    /** Retains final keyframe styles after completion (`forwards`). */
    Forwards("forwards"),

    /** Applies initial keyframe styles during any delay (`backwards`). */
    Backwards("backwards"),

    /** Applies both [Backwards] and [Forwards] (`both`). */
    Both("both"),
}

/**
 * Single compositor-safe keyframe stop inside a [KeyframeSpec].
 *
 * Strictly restricts animated properties to compositor-friendly transforms, opacity, clip-path,
 * shadows, and surface tones—forbidding layout-thrashing properties (`width`, `height`, `top`, `left`).
 *
 * @property percent Keyframe stop offset in `0..100`.
 * @property opacity Optional opacity in `0.0..1.0`.
 * @property translateInline Optional inline-axis translation offset.
 * @property translateBlock Optional block-axis translation offset.
 * @property scale Optional uniform scale factor (`>= 0.0`).
 * @property rotateDeg Optional rotation angle in degrees.
 * @property clipPath Optional [ClipShape] value.
 * @property shadow Optional [ShadowToken] elevation shadow.
 * @property toneSurface Optional [SurfaceTone] background surface token.
 * @throws IllegalArgumentException if [percent], [opacity], [scale], or [rotateDeg] are out of range or non-finite.
 */
@Serializable
data class KeyframeFrame(
    val percent: Int,
    val opacity: Double? = null,
    val translateInline: MotionOffset? = null,
    val translateBlock: MotionOffset? = null,
    val scale: Double? = null,
    val rotateDeg: Double? = null,
    val clipPath: ClipShape? = null,
    val shadow: ShadowToken? = null,
    val toneSurface: SurfaceTone? = null,
) {
    init {
        require(percent in 0..100) { "KeyframeFrame.percent must be in 0..100, got $percent" }
        opacity?.let { require(it.isFinite() && it in 0.0..1.0) { "KeyframeFrame.opacity must be in 0.0..1.0, got $it" } }
        scale?.let { require(it.isFinite() && it >= 0.0) { "KeyframeFrame.scale must be finite and >= 0, got $it" } }
        rotateDeg?.let { require(it.isFinite()) { "KeyframeFrame.rotateDeg must be finite, got $it" } }
    }

    @BlokInternal
    internal val isSpatial: Boolean
        get() = translateInline != null || translateBlock != null || scale != null || rotateDeg != null || clipPath != null
}

/**
 * Validated custom `@keyframes` specification containing strictly ordered, unique [KeyframeFrame]s.
 *
 * @property name Valid CSS identifier matching `^[a-zA-Z][a-zA-Z0-9_-]*$` (and not `"none"`).
 * @property frames Non-empty list of [KeyframeFrame]s with strictly ascending unique [KeyframeFrame.percent] stops.
 * @throws IllegalArgumentException if [name] is invalid or [frames] are empty, unsorted, or contain duplicate percentages.
 */
@Serializable
data class KeyframeSpec(
    val name: String,
    val frames: List<KeyframeFrame>,
) {
    init {
        requireValidCssIdent(name, "KeyframeSpec.name")
        require(frames.isNotEmpty()) { "KeyframeSpec '$name' must contain at least one frame" }
        for (i in frames.indices) {
            if (i > 0) {
                require(frames[i - 1].percent < frames[i].percent) {
                    "KeyframeSpec '$name' frames must have strictly ascending unique percents, " +
                        "found ${frames[i - 1].percent}% followed by ${frames[i].percent}%"
                }
            }
        }
    }
}

/**
 * DSL marker isolating keyframe and style-override builder receivers.
 */
@DslMarker
annotation class BlokStyleDsl

/**
 * Mutable frame builder inside [keyframes] DSL blocks.
 */
@BlokStyleDsl
class KeyframeFrameBuilder {
    /** Opacity in `0.0..1.0`. */
    var opacity: Double? = null

    /** Inline-axis translation offset. */
    var translateInline: MotionOffset? = null

    /** Block-axis translation offset. */
    var translateBlock: MotionOffset? = null

    /** Uniform scale factor (`>= 0.0`). */
    var scale: Double? = null

    /** Rotation angle in degrees. */
    var rotateDeg: Double? = null

    /** Basic `clip-path` shape. */
    var clipPath: ClipShape? = null

    /** Elevation drop shadow token. */
    var shadow: ShadowToken? = null

    /** Semantic surface tone token. */
    var toneSurface: SurfaceTone? = null

    internal fun build(percent: Int): KeyframeFrame = KeyframeFrame(
        percent = percent,
        opacity = opacity,
        translateInline = translateInline,
        translateBlock = translateBlock,
        scale = scale,
        rotateDeg = rotateDeg,
        clipPath = clipPath,
        shadow = shadow,
        toneSurface = toneSurface,
    )
}

/**
 * DSL builder constructing a sorted, validated [KeyframeSpec].
 */
@BlokStyleDsl
class KeyframeBuilder(private val name: String) {
    private val framesByPercent = linkedMapOf<Int, KeyframeFrame>()

    /**
     * Defines the keyframe stop at [percent]% (`0..100`).
     *
     * @param percent Stop percentage in `0..100`.
     * @param block Frame property configuration lambda.
     * @throws IllegalArgumentException if [percent] is outside `0..100` or already defined.
     */
    fun at(percent: Int, block: KeyframeFrameBuilder.() -> Unit) {
        require(percent in 0..100) { "Keyframe stop percent must be in 0..100, got $percent" }
        require(percent !in framesByPercent) { "Duplicate keyframe stop at $percent% in '$name'" }
        val builder = KeyframeFrameBuilder().apply(block)
        framesByPercent[percent] = builder.build(percent)
    }

    /** Convenience shorthand for `at(0, block)`. */
    fun from(block: KeyframeFrameBuilder.() -> Unit) = at(0, block)

    /** Convenience shorthand for `at(100, block)`. */
    fun to(block: KeyframeFrameBuilder.() -> Unit) = at(100, block)

    internal fun build(): KeyframeSpec = KeyframeSpec(
        name = name,
        frames = framesByPercent.values.sortedBy { it.percent },
    )
}

/**
 * Declaratively constructs a validated [KeyframeSpec] with compositor-safe properties.
 *
 * @param name Valid CSS `@keyframes` identifier (`^[a-zA-Z][a-zA-Z0-9_-]*$`).
 * @param block Builder block defining keyframe stops via [KeyframeBuilder.at], `from`, and `to`.
 * @return Validated [KeyframeSpec].
 */
fun keyframes(name: String, block: KeyframeBuilder.() -> Unit): KeyframeSpec =
    KeyframeBuilder(name).apply(block).build()

/**
 * Declarative keyframe animation specification attached to [StyleModifier.animation].
 */
@Serializable
sealed interface AnimationSpec {
    /** Animation duration token. */
    val duration: DurationToken

    /** Animation timing function token. */
    val easing: EasingToken

    /** Initial delay before starting. */
    val delay: DurationToken

    /** Repetition count (`Times(n)` or `Infinite`). */
    val iterations: IterationCount

    /** Playback direction across iterations. */
    val direction: AnimationDirection

    /** Fill mode before delay and after completion. */
    val fillMode: AnimationFillMode

    /** Reduced-motion fallback policy. */
    val reducedMotion: ReducedMotionPolicy

    /**
     * Explicitly marks an infinite animation as a loading/status indicator so
     * [dev.blok.spec.SemanticAuditor] (`motion.infinite-without-pause`) recognizes it as intentional
     * without requiring an ancestor `aria-busy`/`role="status"`/`role="progressbar"` attribute.
     */
    val isStatusOrLoading: Boolean

    /**
     * Animation referencing a built-in [MotionPreset].
     */
    @Serializable
    data class Preset(
        val preset: MotionPreset,
        override val duration: DurationToken = preset.defaultDuration,
        override val easing: EasingToken = preset.defaultEasing,
        override val delay: DurationToken = DurationToken.Instant,
        override val iterations: IterationCount = preset.defaultIterations,
        override val direction: AnimationDirection = AnimationDirection.Normal,
        override val fillMode: AnimationFillMode = preset.defaultFillMode,
        override val reducedMotion: ReducedMotionPolicy = ReducedMotionPolicy.FadeOnly,
        override val isStatusOrLoading: Boolean = false,
    ) : AnimationSpec

    /**
     * Animation referencing a custom [KeyframeSpec].
     */
    @Serializable
    data class Custom(
        val keyframe: KeyframeSpec,
        override val duration: DurationToken = DurationToken.Normal,
        override val easing: EasingToken = EasingToken.Standard,
        override val delay: DurationToken = DurationToken.Instant,
        override val iterations: IterationCount = IterationCount.Times(1),
        override val direction: AnimationDirection = AnimationDirection.Normal,
        override val fillMode: AnimationFillMode = AnimationFillMode.Both,
        override val reducedMotion: ReducedMotionPolicy = ReducedMotionPolicy.FadeOnly,
        override val isStatusOrLoading: Boolean = false,
    ) : AnimationSpec

    /**
     * Returns `true` when this spec is a [Preset] using all default timing/iteration/fill/policy
     * values, allowing rendering directly via `[data-blok-motion="..."]` without per-node scoped CSS.
     */
    @OptIn(BlokInternal::class)
    @BlokInternal
    fun isUncustomizedPreset(): Boolean {
        if (this !is Preset) return false
        return duration == preset.defaultDuration &&
            easing == preset.defaultEasing &&
            delay == DurationToken.Instant &&
            iterations == preset.defaultIterations &&
            direction == AnimationDirection.Normal &&
            fillMode == preset.defaultFillMode &&
            reducedMotion == ReducedMotionPolicy.FadeOnly
    }
}

/**
 * Scroll timeline axis for CSS scroll-driven `scroll()` and `view()` timelines.
 *
 * @property cssValue Internal CSS axis keyword.
 */
@Serializable
enum class ScrollTimelineAxis(
    @property:BlokInternal
    val cssValue: String,
) {
    /** Block-axis scroll progress (`block`). */
    Block("block"),

    /** Inline-axis scroll progress (`inline`). */
    Inline("inline"),

    /** Physical horizontal scroll progress (`x`). */
    X("x"),

    /** Physical vertical scroll progress (`y`). */
    Y("y"),
}

/**
 * Scroll container source for CSS `scroll(<source> <axis>)` timelines.
 *
 * @property cssValue Internal CSS source keyword.
 */
@Serializable
enum class ScrollTimelineSource(
    @property:BlokInternal
    val cssValue: String,
) {
    /** Nearest ancestor scroll container (`nearest`). */
    Nearest("nearest"),

    /** Document root viewport scroll container (`root`). */
    Root("root"),

    /** The animated element's own scrollport (`self`). */
    Self("self"),
}

/**
 * Timeline binding specification for CSS scroll-driven animations.
 */
@Serializable
sealed interface ScrollTimelineSpec {
    /**
     * Serialized CSS `animation-timeline` function expression.
     */
    @BlokInternal
    val cssValue: String

    /**
     * Progress tied to a scroll container's scroll offset (`scroll(source axis)`).
     *
     * @property source Scroller lookup strategy.
     * @property axis Tracked scroll axis.
     */
    @Serializable
    data class Scroll(
        val source: ScrollTimelineSource = ScrollTimelineSource.Nearest,
        val axis: ScrollTimelineAxis = ScrollTimelineAxis.Block,
    ) : ScrollTimelineSpec {
        @OptIn(BlokInternal::class)
        @BlokInternal
        override val cssValue: String
            get() = "scroll(${source.cssValue} ${axis.cssValue})"
    }

    /**
     * Progress tied to the subject element's visibility inside its nearest scroller (`view(axis [inset])`).
     *
     * @property axis Tracked scroll axis.
     * @property insetStart Optional start inset offset.
     * @property insetEnd Optional end inset offset.
     */
    @Serializable
    data class View(
        val axis: ScrollTimelineAxis = ScrollTimelineAxis.Block,
        val insetStart: MotionOffset? = null,
        val insetEnd: MotionOffset? = null,
    ) : ScrollTimelineSpec {
        @OptIn(BlokInternal::class)
        @BlokInternal
        override val cssValue: String
            get() {
                val insetPart = when {
                    insetStart != null && insetEnd != null -> " ${insetStart.cssValue} ${insetEnd.cssValue}"
                    insetStart != null -> " ${insetStart.cssValue}"
                    insetEnd != null -> " 0 ${insetEnd.cssValue}"
                    else -> ""
                }
                return "view(${axis.cssValue}$insetPart)"
            }
    }
}

/**
 * Named timeline attachment range for `view()` scroll-driven animations (`animation-range`).
 *
 * @property cssValue Internal CSS `animation-range` value.
 */
@Serializable
enum class ScrollRangeSpec(
    @property:BlokInternal
    val cssValue: String,
) {
    /** Runs while the element enters the scrollport (`entry 0% entry 100%`). */
    Entry("entry 0% entry 100%"),

    /** Runs across the full entry-to-exit traversal (`cover`). */
    Cover("cover"),

    /** Runs while the element is fully contained inside the scrollport (`contain`). */
    Contain("contain"),

    /** Runs while the element exits the scrollport (`exit 0% exit 100%`). */
    Exit("exit 0% exit 100%"),
}

/**
 * Built-in scroll-driven animation presets synthesized inside [CssSynthesizer].
 *
 * @property kebabName Suffix used for `blok-scroll-<kebabName>` `@keyframes`.
 */
@Serializable
enum class ScrollMotionPreset(
    @property:BlokInternal
    val kebabName: String,
) {
    /** Opacity reveal (`0 -> 1`). */
    RevealFade("reveal-fade"),

    /** Upward reveal with opacity (`translateY(+1.5rem) -> 0`). */
    RevealSlideUp("reveal-slide-up"),

    /** Scale-in reveal with opacity (`scale(0.94) -> 1`). */
    RevealScaleIn("reveal-scale-in"),

    /** Horizontal progress bar scaling (`scaleX(0) -> scaleX(1)` from start origin). */
    ProgressScaleX("progress-scale-x"),
}

/**
 * Declarative scroll-driven animation specification compiled inside `@supports (animation-timeline: view())`
 * and `@media (prefers-reduced-motion: no-preference)`.
 *
 * @property preset Built-in [ScrollMotionPreset] keyframe curve.
 * @property timeline [ScrollTimelineSpec] binding scroll or view progress.
 * @property range [ScrollRangeSpec] governing `animation-range` for `view()` timelines.
 * @property reducedMotion Degradation policy when reduced motion is requested.
 */
@Serializable
data class ScrollMotionSpec(
    val preset: ScrollMotionPreset = ScrollMotionPreset.RevealFade,
    val timeline: ScrollTimelineSpec = ScrollTimelineSpec.View(),
    val range: ScrollRangeSpec = ScrollRangeSpec.Entry,
    val reducedMotion: ReducedMotionPolicy = ReducedMotionPolicy.Disable,
)

/**
 * Target pseudo-class or ancestor group interaction trigger for [StateStyleRule].
 */
@Serializable
sealed interface InteractiveState {
    /** Element `:hover` (when enabled). */
    @Serializable
    data object Hover : InteractiveState

    /** Element `:focus-visible` keyboard focus indicator state. */
    @Serializable
    data object FocusVisible : InteractiveState

    /** Element `:active` pressed state (when enabled). */
    @Serializable
    data object Active : InteractiveState

    /** Element `:focus-within` when any descendant receives focus. */
    @Serializable
    data object FocusWithin : InteractiveState

    /**
     * Triggered when an ancestor declaring `StyleModifier.group(groupName)` is hovered.
     *
     * @property groupName Valid CSS identifier matching an ancestor's `data-blok-group`.
     * @throws IllegalArgumentException if [groupName] is not a valid non-`'none'` CSS identifier.
     */
    @Serializable
    data class GroupHover(val groupName: String) : InteractiveState {
        init {
            requireValidCssIdent(groupName, "InteractiveState.GroupHover.groupName")
        }
    }

    /**
     * Triggered when an ancestor declaring `StyleModifier.group(groupName)` matches `:focus-within`.
     *
     * @property groupName Valid CSS identifier matching an ancestor's `data-blok-group`.
     * @throws IllegalArgumentException if [groupName] is not a valid non-`'none'` CSS identifier.
     */
    @Serializable
    data class GroupFocusWithin(val groupName: String) : InteractiveState {
        init {
            requireValidCssIdent(groupName, "InteractiveState.GroupFocusWithin.groupName")
        }
    }
}

/**
 * CSS `position` scheme token for [StyleOverride] and [StyleModifier].
 *
 * @property cssValue Internal CSS `position` keyword.
 */
@Serializable
enum class CssPosition(
    @property:BlokInternal
    val cssValue: String,
) {
    /** Positioned relative to normal flow (`relative`). */
    Relative("relative"),

    /** Positioned relative to the viewport (`fixed`). */
    Fixed("fixed"),

    /** Hybrid relative/fixed positioning within its scroll container (`sticky`). */
    Sticky("sticky"),

    /** Positioned relative to the nearest positioned ancestor (`absolute`). */
    Absolute("absolute"),
}

/**
 * Constrained CSS `display` mode token for [StyleOverride] and [StyleModifier].
 *
 * @property cssValue Internal CSS `display` keyword.
 */
@Serializable
enum class CssDisplay(
    @property:BlokInternal
    val cssValue: String,
) {
    /** Removes the element from visual layout and accessibility tree (`none`). */
    None("none"),

    /** Standard block-level container (`block`). */
    Block("block"),

    /** Block-level flex container (`flex`). */
    Flex("flex"),

    /** Inline-level flex container (`inline-flex`). */
    InlineFlex("inline-flex"),

    /** Replaces the element box with its children in the parent layout (`contents`). */
    Contents("contents"),
}

/**
 * Constrained CSS `border-style` token for [StyleOverride] and [StyleModifier].
 *
 * @property cssValue Internal CSS `border-style` keyword.
 */
@Serializable
enum class CssBorderStyle(
    @property:BlokInternal
    val cssValue: String,
) {
    /** Continuous solid border (`solid`). */
    Solid("solid"),

    /** Dashed border for add-item dropzones or trashed cards (`dashed`). */
    Dashed("dashed"),

    /** Removes border stroke (`none`). */
    None("none"),
}

/**
 * Constrained CSS `text-transform` token for [StyleOverride] and [StyleModifier].
 *
 * @property cssValue Internal CSS `text-transform` keyword.
 */
@Serializable
enum class CssTextTransform(
    @property:BlokInternal
    val cssValue: String,
) {
    /** Natural character casing (`none`). */
    None("none"),

    /** All-caps section header casing (`uppercase`). */
    Uppercase("uppercase"),
}

/**
 * Constrained CSS `text-decoration-line` token for [StyleOverride] and [StyleModifier].
 *
 * @property cssValue Internal CSS `text-decoration` keyword.
 */
@Serializable
enum class CssTextDecoration(
    @property:BlokInternal
    val cssValue: String,
) {
    /** No text decoration line (`none`). */
    None("none"),

    /** Strikethrough line for completed checklist items (`line-through`). */
    LineThrough("line-through"),
}

/**
 * Validated 2-stop OKLCH CSS `linear-gradient(...)` specification for [StyleOverride] and [StyleModifier].
 *
 * @property start Starting OKLCH color stop.
 * @property end Ending OKLCH color stop.
 * @property angleDeg Gradient direction angle in degrees (defaults to `180`, top-to-bottom).
 */
@Serializable
data class LinearGradientSpec(
    val start: Oklch,
    val end: Oklch,
    val angleDeg: Int = 180,
) {
    /** Serialized CSS `linear-gradient(...)` expression. */
    @BlokInternal
    val cssValue: String
        get() = "linear-gradient(${angleDeg}deg, ${start.toCss()}, ${end.toCss()})"
}

/**
 * Token-governed visual and layout overrides applied directly via [StyleModifier.baseOverride]
 * or conditionally by [StateStyleRule], [MediaStyleRule], and [ContainerStyleRule].
 *
 * Rejects raw `vw`/`vh` viewport units and disallowed CSS syntax characters while preferring CSS
 * logical properties (`inline-size`, `block-size`, `inset-block-*`, `inset-inline-*`,
 * `border-inline-start-*`, `overflow: clip`).
 *
 * @throws IllegalArgumentException if any numeric bound, CSS identifier, or safe length check is violated.
 */
@Serializable
data class StyleOverride(
    val padding: SpaceToken? = null,
    val gap: SpaceToken? = null,
    val elevation: SurfaceElevation? = null,
    val colSpan: Int? = null,
    val density: TargetDensity? = null,
    val visible: Boolean? = null,
    val flexDirection: FlexDirection? = null,
    val flexAlign: FlexAlign? = null,
    val flexJustify: FlexJustify? = null,
    val flexWrap: Boolean? = null,
    val gridColumns: List<ResponsiveTrack>? = null,
    val order: Int? = null,
    val maxInlineRem: Double? = null,
    val textAlign: TextAlign? = null,
    val opacity: Double? = null,
    val translateInline: MotionOffset? = null,
    val translateBlock: MotionOffset? = null,
    val scale: Double? = null,
    val rotateDeg: Double? = null,
    val shadow: ShadowToken? = null,
    val radius: RadiusScale? = null,
    val surfaceTone: SurfaceTone? = null,
    val customTone: String? = null,
    val customBg: Oklch? = null,
    val customFg: Oklch? = null,
    val borderColor: Oklch? = null,
    val customAccent: Oklch? = null,
    val linearGradient: LinearGradientSpec? = null,
    val inlineSize: String? = null,
    val minInlineSize: String? = null,
    val maxInlineSize: String? = null,
    val blockSize: String? = null,
    val minBlockSize: String? = null,
    val maxBlockSize: String? = null,
    val flex: String? = null,
    val flexGrow: Int? = null,
    val flexShrink: Int? = null,
    val alignSelf: String? = null,
    val marginInlineStart: String? = null,
    val marginInline: String? = null,
    val overflowClip: Boolean? = null,
    val overflowBlockAuto: Boolean? = null,
    val position: CssPosition? = null,
    val insetBlockStart: String? = null,
    val insetBlockEnd: String? = null,
    val insetInlineStart: String? = null,
    val insetInlineEnd: String? = null,
    val zIndex: Int? = null,
    val display: CssDisplay? = null,
    val borderStyle: CssBorderStyle? = null,
    val borderWidth: String? = null,
    val borderInlineStartWidth: String? = null,
    val borderInlineStartColor: Oklch? = null,
    val borderInlineEndWidth: String? = null,
    val borderBlockEndWidth: String? = null,
    val ringWidth: String? = null,
    val ringColor: Oklch? = null,
    val backdropBlur: String? = null,
    val fontSize: String? = null,
    val fontWeight: Int? = null,
    val letterSpacing: String? = null,
    val textTransform: CssTextTransform? = null,
    val textDecoration: CssTextDecoration? = null,
    val lineClamp: Int? = null,
) {
    init {
        colSpan?.let { require(it >= 1) { "StyleOverride.colSpan must be >= 1, got $it" } }
        gridColumns?.let { require(it.isNotEmpty()) { "StyleOverride.gridColumns must not be empty when specified" } }
        maxInlineRem?.let {
            require(it.isFinite() && it >= 0.0) { "StyleOverride.maxInlineRem must be finite and >= 0, got $it" }
        }
        opacity?.let {
            require(it.isFinite() && it in 0.0..1.0) { "StyleOverride.opacity must be in 0.0..1.0, got $it" }
        }
        scale?.let {
            require(it.isFinite() && it >= 0.0) { "StyleOverride.scale must be finite and >= 0, got $it" }
        }
        rotateDeg?.let {
            require(it.isFinite()) { "StyleOverride.rotateDeg must be finite, got $it" }
        }
        customTone?.let { requireValidCssIdent(it, "StyleOverride.customTone") }
        inlineSize?.let { requireSafeCssValue(it, "StyleOverride.inlineSize") }
        minInlineSize?.let { requireSafeCssValue(it, "StyleOverride.minInlineSize") }
        maxInlineSize?.let { requireSafeCssValue(it, "StyleOverride.maxInlineSize") }
        blockSize?.let { requireSafeCssValue(it, "StyleOverride.blockSize") }
        minBlockSize?.let { requireSafeCssValue(it, "StyleOverride.minBlockSize") }
        maxBlockSize?.let { requireSafeCssValue(it, "StyleOverride.maxBlockSize") }
        flex?.let { requireSafeCssValue(it, "StyleOverride.flex") }
        flexGrow?.let { require(it >= 0) { "StyleOverride.flexGrow must be >= 0, got $it" } }
        flexShrink?.let { require(it >= 0) { "StyleOverride.flexShrink must be >= 0, got $it" } }
        alignSelf?.let { requireSafeCssValue(it, "StyleOverride.alignSelf") }
        marginInlineStart?.let { requireSafeCssValue(it, "StyleOverride.marginInlineStart") }
        marginInline?.let { requireSafeCssValue(it, "StyleOverride.marginInline") }
        insetBlockStart?.let { requireSafeCssValue(it, "StyleOverride.insetBlockStart") }
        insetBlockEnd?.let { requireSafeCssValue(it, "StyleOverride.insetBlockEnd") }
        insetInlineStart?.let { requireSafeCssValue(it, "StyleOverride.insetInlineStart") }
        insetInlineEnd?.let { requireSafeCssValue(it, "StyleOverride.insetInlineEnd") }
        borderWidth?.let { requireSafeCssValue(it, "StyleOverride.borderWidth") }
        borderInlineStartWidth?.let { requireSafeCssValue(it, "StyleOverride.borderInlineStartWidth") }
        borderInlineEndWidth?.let { requireSafeCssValue(it, "StyleOverride.borderInlineEndWidth") }
        borderBlockEndWidth?.let { requireSafeCssValue(it, "StyleOverride.borderBlockEndWidth") }
        ringWidth?.let { requireSafeCssValue(it, "StyleOverride.ringWidth") }
        backdropBlur?.let { requireSafeCssValue(it, "StyleOverride.backdropBlur") }
        fontSize?.let { requireSafeCssValue(it, "StyleOverride.fontSize") }
        fontWeight?.let { require(it in 100..900) { "StyleOverride.fontWeight must be in 100..900, got $it" } }
        letterSpacing?.let { requireSafeCssValue(it, "StyleOverride.letterSpacing") }
        lineClamp?.let { require(it >= 1) { "StyleOverride.lineClamp must be >= 1, got $it" } }
    }

    /**
     * Returns `true` when every field on this [StyleOverride] is `null`.
     */
    @BlokInternal
    val isEmpty: Boolean
        get() = this == Empty

    /**
     * Layers [other] on top of `this`, preferring non-null properties from [other].
     *
     * @param other Higher-precedence [StyleOverride].
     * @return Combined [StyleOverride].
     */
    fun merge(other: StyleOverride): StyleOverride {
        if (other == Empty) return this
        if (this == Empty) return other
        return StyleOverride(
            padding = other.padding ?: padding,
            gap = other.gap ?: gap,
            elevation = other.elevation ?: elevation,
            colSpan = other.colSpan ?: colSpan,
            density = other.density ?: density,
            visible = other.visible ?: visible,
            flexDirection = other.flexDirection ?: flexDirection,
            flexAlign = other.flexAlign ?: flexAlign,
            flexJustify = other.flexJustify ?: flexJustify,
            flexWrap = other.flexWrap ?: flexWrap,
            gridColumns = other.gridColumns ?: gridColumns,
            order = other.order ?: order,
            maxInlineRem = other.maxInlineRem ?: maxInlineRem,
            textAlign = other.textAlign ?: textAlign,
            opacity = other.opacity ?: opacity,
            translateInline = other.translateInline ?: translateInline,
            translateBlock = other.translateBlock ?: translateBlock,
            scale = other.scale ?: scale,
            rotateDeg = other.rotateDeg ?: rotateDeg,
            shadow = other.shadow ?: shadow,
            radius = other.radius ?: radius,
            surfaceTone = other.surfaceTone ?: surfaceTone,
            customTone = other.customTone ?: customTone,
            customBg = other.customBg ?: customBg,
            customFg = other.customFg ?: customFg,
            borderColor = other.borderColor ?: borderColor,
            customAccent = other.customAccent ?: customAccent,
            linearGradient = other.linearGradient ?: linearGradient,
            inlineSize = other.inlineSize ?: inlineSize,
            minInlineSize = other.minInlineSize ?: minInlineSize,
            maxInlineSize = other.maxInlineSize ?: maxInlineSize,
            blockSize = other.blockSize ?: blockSize,
            minBlockSize = other.minBlockSize ?: minBlockSize,
            maxBlockSize = other.maxBlockSize ?: maxBlockSize,
            flex = other.flex ?: flex,
            flexGrow = other.flexGrow ?: flexGrow,
            flexShrink = other.flexShrink ?: flexShrink,
            alignSelf = other.alignSelf ?: alignSelf,
            marginInlineStart = other.marginInlineStart ?: marginInlineStart,
            marginInline = other.marginInline ?: marginInline,
            overflowClip = other.overflowClip ?: overflowClip,
            overflowBlockAuto = other.overflowBlockAuto ?: overflowBlockAuto,
            position = other.position ?: position,
            insetBlockStart = other.insetBlockStart ?: insetBlockStart,
            insetBlockEnd = other.insetBlockEnd ?: insetBlockEnd,
            insetInlineStart = other.insetInlineStart ?: insetInlineStart,
            insetInlineEnd = other.insetInlineEnd ?: insetInlineEnd,
            zIndex = other.zIndex ?: zIndex,
            display = other.display ?: display,
            borderStyle = other.borderStyle ?: borderStyle,
            borderWidth = other.borderWidth ?: borderWidth,
            borderInlineStartWidth = other.borderInlineStartWidth ?: borderInlineStartWidth,
            borderInlineStartColor = other.borderInlineStartColor ?: borderInlineStartColor,
            borderInlineEndWidth = other.borderInlineEndWidth ?: borderInlineEndWidth,
            borderBlockEndWidth = other.borderBlockEndWidth ?: borderBlockEndWidth,
            ringWidth = other.ringWidth ?: ringWidth,
            ringColor = other.ringColor ?: ringColor,
            backdropBlur = other.backdropBlur ?: backdropBlur,
            fontSize = other.fontSize ?: fontSize,
            fontWeight = other.fontWeight ?: fontWeight,
            letterSpacing = other.letterSpacing ?: letterSpacing,
            textTransform = other.textTransform ?: textTransform,
            textDecoration = other.textDecoration ?: textDecoration,
            lineClamp = other.lineClamp ?: lineClamp,
        )
    }

    companion object {
        /** Neutral identity [StyleOverride] with all fields unset. */
        val Empty: StyleOverride = StyleOverride()
    }
}

/**
 * Mutable DSL builder for constructing [StyleOverride] instances inside `base`, `onHover`,
 * `atMedia`, `atBreakpoint`, `belowBreakpoint`, and `atContainer` blocks.
 */
@BlokStyleDsl
class StyleOverrideBuilder {
    /** Inner padding override. */
    var padding: SpaceToken? = null

    /** Child spacing gap override. */
    var gap: SpaceToken? = null

    /** Surface elevation tier override. */
    var elevation: SurfaceElevation? = null

    /** Grid column span override (`>= 1`). */
    var colSpan: Int? = null

    /** Interactive touch-target density override. */
    var density: TargetDensity? = null

    /** Visibility override (`false` applies `display: none`). */
    var visible: Boolean? = null

    /** Flex container direction override. */
    var flexDirection: FlexDirection? = null

    /** Flex cross-axis alignment override. */
    var flexAlign: FlexAlign? = null

    /** Flex main-axis justification override. */
    var flexJustify: FlexJustify? = null

    /** Flex wrap override (`true` -> `wrap`, `false` -> `nowrap`). */
    var flexWrap: Boolean? = null

    /** CSS Grid column tracks override. */
    var gridColumns: List<ResponsiveTrack>? = null

    /** Flex/Grid item visual order override. */
    var order: Int? = null

    /** Maximum inline width in `rem`. */
    var maxInlineRem: Double? = null

    /** Logical text alignment override. */
    var textAlign: TextAlign? = null

    /** Element opacity override (`0.0..1.0`). */
    var opacity: Double? = null

    /** Inline-axis translation offset override. */
    var translateInline: MotionOffset? = null

    /** Block-axis translation offset override. */
    var translateBlock: MotionOffset? = null

    /** Uniform scale factor override (`>= 0.0`). */
    var scale: Double? = null

    /** Rotation angle in degrees override. */
    var rotateDeg: Double? = null

    /** Elevation drop shadow override. */
    var shadow: ShadowToken? = null

    /** Border radius override. */
    var radius: RadiusScale? = null

    /** Surface tone override. */
    var surfaceTone: SurfaceTone? = null

    /** Named [CustomToneSpec] key registered in `ThemeSpec.customTones`. */
    var customTone: String? = null

    /** Direct OKLCH background color override. */
    var customBg: Oklch? = null

    /** Direct OKLCH foreground color override. */
    var customFg: Oklch? = null

    /** Direct OKLCH border color override. */
    var borderColor: Oklch? = null

    /** Alias for [borderColor]. */
    var customBorderColor: Oklch?
        get() = borderColor
        set(value) {
            borderColor = value
        }

    /** Direct OKLCH accent color override (`accent-color` / `--blok-surface-accent`). */
    var customAccent: Oklch? = null

    /** 2-stop OKLCH `linear-gradient` background image override. */
    var linearGradient: LinearGradientSpec? = null

    /** Logical `inline-size` CSS length (never raw `vw`/`vh`). */
    var inlineSize: String? = null

    /** Logical `min-inline-size` CSS length. */
    var minInlineSize: String? = null

    /** Logical `max-inline-size` CSS length. */
    var maxInlineSize: String? = null

    /** Logical `block-size` CSS length (use `dvh`, never raw `vh`). */
    var blockSize: String? = null

    /** Logical `min-block-size` CSS length. */
    var minBlockSize: String? = null

    /** Logical `max-block-size` CSS length. */
    var maxBlockSize: String? = null

    /** CSS `flex` shorthand (e.g., `"1 1 auto"` or `"1"`). */
    var flex: String? = null

    /** CSS `flex-grow` factor (`>= 0`). */
    var flexGrow: Int? = null

    /** CSS `flex-shrink` factor (`>= 0`). */
    var flexShrink: Int? = null

    /** CSS `align-self` alignment keyword (e.g., `"stretch"`, `"center"`). */
    var alignSelf: String? = null

    /** Logical `margin-inline-start` CSS length or `"auto"`. */
    var marginInlineStart: String? = null

    /** Logical `margin-inline` CSS length or `"auto"`. */
    var marginInline: String? = null

    /** When `true`, emits `overflow: clip` (never `overflow: hidden`); when `false`, `overflow: visible`. */
    var overflowClip: Boolean? = null

    /** When `true`, enables block-axis scrolling (`overflow-block: auto; overscroll-behavior: contain; min-block-size: 0`). */
    var overflowBlockAuto: Boolean? = null

    /** CSS `position` scheme (`Relative`, `Fixed`, `Sticky`, `Absolute`). */
    var position: CssPosition? = null

    /** Logical `inset-block-start` CSS length. */
    var insetBlockStart: String? = null

    /** Logical `inset-block-end` CSS length. */
    var insetBlockEnd: String? = null

    /** Logical `inset-inline-start` CSS length. */
    var insetInlineStart: String? = null

    /** Logical `inset-inline-end` CSS length. */
    var insetInlineEnd: String? = null

    /** CSS stacking `z-index` integer. */
    var zIndex: Int? = null

    /** CSS `display` mode (`None`, `Block`, `Flex`, `InlineFlex`, `Contents`). */
    var display: CssDisplay? = null

    /** CSS `border-style` (`Solid`, `Dashed`, `None`). */
    var borderStyle: CssBorderStyle? = null

    /** CSS `border-width` length (e.g., `"1.5px"` or `"2px"`). */
    var borderWidth: String? = null

    /** Logical `border-inline-start-width` length (e.g., `"4px"` for card accent stripe). */
    var borderInlineStartWidth: String? = null

    /** Logical `border-inline-start-color` OKLCH color. */
    var borderInlineStartColor: Oklch? = null

    /** Logical `border-inline-end-width` length (e.g., `"1px"` pane divider). */
    var borderInlineEndWidth: String? = null

    /** Logical `border-block-end-width` length (e.g., `"1px"` toolbar divider). */
    var borderBlockEndWidth: String? = null

    /** Outer focus/selection ring thickness rendered via `box-shadow: 0 0 0 <ringWidth> <ringColor>`. */
    var ringWidth: String? = null

    /** OKLCH color for the outer ring rendered by [ringWidth]. */
    var ringColor: Oklch? = null

    /** CSS `backdrop-filter: blur(<radius>)` length (e.g., `"6px"`). */
    var backdropBlur: String? = null

    /** CSS `font-size` length (e.g., `"1.72rem"` or `"0.79rem"`). */
    var fontSize: String? = null

    /** Numeric CSS `font-weight` (`100..900`). */
    var fontWeight: Int? = null

    /** CSS `letter-spacing` length (e.g., `"0.08em"`). */
    var letterSpacing: String? = null

    /** CSS `text-transform` (`None`, `Uppercase`). */
    var textTransform: CssTextTransform? = null

    /** CSS `text-decoration` (`None`, `LineThrough`). */
    var textDecoration: CssTextDecoration? = null

    /** Maximum number of visible lines (`>= 1`) clamped with `-webkit-line-clamp` and `overflow: clip`. */
    var lineClamp: Int? = null

    /** Convenience setter configuring a 2-stop OKLCH [linearGradient]. */
    fun linearGradient(start: Oklch, end: Oklch, angleDeg: Int = 180) {
        linearGradient = LinearGradientSpec(start = start, end = end, angleDeg = angleDeg)
    }

    /** Convenience setter accepting vararg [ResponsiveTrack] items for [gridColumns]. */
    fun gridColumns(vararg tracks: ResponsiveTrack) {
        gridColumns = tracks.toList()
    }

    /** Convenience setter converting vararg [TrackSize] items to [ResponsiveTrack] for [gridColumns]. */
    fun gridColumns(vararg tracks: TrackSize) {
        gridColumns = tracks.map { it.toResponsiveTrack() }
    }

    internal fun build(): StyleOverride = StyleOverride(
        padding = padding,
        gap = gap,
        elevation = elevation,
        colSpan = colSpan,
        density = density,
        visible = visible,
        flexDirection = flexDirection,
        flexAlign = flexAlign,
        flexJustify = flexJustify,
        flexWrap = flexWrap,
        gridColumns = gridColumns,
        order = order,
        maxInlineRem = maxInlineRem,
        textAlign = textAlign,
        opacity = opacity,
        translateInline = translateInline,
        translateBlock = translateBlock,
        scale = scale,
        rotateDeg = rotateDeg,
        shadow = shadow,
        radius = radius,
        surfaceTone = surfaceTone,
        customTone = customTone,
        customBg = customBg,
        customFg = customFg,
        borderColor = borderColor,
        customAccent = customAccent,
        linearGradient = linearGradient,
        inlineSize = inlineSize,
        minInlineSize = minInlineSize,
        maxInlineSize = maxInlineSize,
        blockSize = blockSize,
        minBlockSize = minBlockSize,
        maxBlockSize = maxBlockSize,
        flex = flex,
        flexGrow = flexGrow,
        flexShrink = flexShrink,
        alignSelf = alignSelf,
        marginInlineStart = marginInlineStart,
        marginInline = marginInline,
        overflowClip = overflowClip,
        overflowBlockAuto = overflowBlockAuto,
        position = position,
        insetBlockStart = insetBlockStart,
        insetBlockEnd = insetBlockEnd,
        insetInlineStart = insetInlineStart,
        insetInlineEnd = insetInlineEnd,
        zIndex = zIndex,
        display = display,
        borderStyle = borderStyle,
        borderWidth = borderWidth,
        borderInlineStartWidth = borderInlineStartWidth,
        borderInlineStartColor = borderInlineStartColor,
        borderInlineEndWidth = borderInlineEndWidth,
        borderBlockEndWidth = borderBlockEndWidth,
        ringWidth = ringWidth,
        ringColor = ringColor,
        backdropBlur = backdropBlur,
        fontSize = fontSize,
        fontWeight = fontWeight,
        letterSpacing = letterSpacing,
        textTransform = textTransform,
        textDecoration = textDecoration,
        lineClamp = lineClamp,
    )
}

/**
 * Rule pairing an [InteractiveState] selector with a [StyleOverride].
 *
 * @property state Interactive trigger state.
 * @property override Style declarations applied while [state] matches.
 */
@Serializable
data class StateStyleRule(
    val state: InteractiveState,
    val override: StyleOverride,
)

/**
 * Rule pairing a [MediaQuery] condition with a responsive [StyleOverride].
 *
 * @property query CSS `@media` condition.
 * @property override Style declarations applied when [query] matches.
 */
@Serializable
data class MediaStyleRule(
    val query: MediaQuery,
    val override: StyleOverride,
)

/**
 * Rule pairing a [ContainerQuery] condition (optionally scoped to [containerName]) with a [StyleOverride].
 *
 * @property query CSS `@container` inline-size condition.
 * @property containerName Optional target CSS container name declared via `StyleModifier.container`.
 * @property override Style declarations applied when [query] matches.
 * @throws IllegalArgumentException if [containerName] is non-null and not a valid CSS identifier.
 */
@Serializable
data class ContainerStyleRule(
    val query: ContainerQuery,
    val containerName: String? = null,
    val override: StyleOverride,
) {
    init {
        containerName?.let { requireValidCssIdent(it, "ContainerStyleRule.containerName") }
    }
}

/**
 * Primary input pointer accuracy classification matching CSS `(pointer: ...)` media feature.
 *
 * @property cssValue Internal CSS media feature keyword.
 */
@Serializable
enum class PointerKind(
    @property:BlokInternal
    val cssValue: String,
) {
    /** No primary pointing device (`none`). */
    None("none"),

    /** Limited-accuracy pointing device such as touch (`coarse`). */
    Coarse("coarse"),

    /** Accurate pointing device such as mouse or trackpad (`fine`). */
    Fine("fine"),
}

/**
 * Viewport aspect orientation classification matching CSS `(orientation: ...)` media feature.
 *
 * @property cssValue Internal CSS media feature keyword.
 */
@Serializable
enum class ViewportOrientation(
    @property:BlokInternal
    val cssValue: String,
) {
    /** Viewport height >= width (`portrait`). */
    Portrait("portrait"),

    /** Viewport width > height (`landscape`). */
    Landscape("landscape"),
}

/**
 * Type-safe, serializable CSS `@media` query algebra evaluated identically by
 * [ScopedStyleCollector] (`@media`), [MediaEnvironment.matches], and browser `window.matchMedia`.
 *
 * **Inclusive vs. Exclusive Breakpoint Semantics:**
 * - [MinWidth] is **inclusive** (`viewportWidthRem >= threshold(breakpoint)`), emitting
 *   `(min-width: <threshold>rem)`.
 * - [MaxWidth] is **exclusive** (`viewportWidthRem < threshold(breakpoint)`), emitting
 *   `(max-width: <threshold - 0.001>rem)` so `belowBreakpoint(bp)` and `atBreakpoint(bp)` are
 *   mutually exclusive with zero overlap at the exact breakpoint boundary.
 * - [Between] is inclusive of [min] and exclusive of [max] (`[min, max)`).
 * - Explicit [MinRem], [MaxRem], [MinPx], and [MaxPx] follow standard inclusive CSS `min-width`
 *   (`>=`) and `max-width` (`<=`) semantics.
 */
@Serializable
sealed interface MediaQuery {
    /** Combines `this` and [other] with logical `AND`. */
    infix fun and(other: MediaQuery): MediaQuery = when {
        this is And && other is And -> And(this.queries + other.queries)
        this is And -> And(this.queries + other)
        other is And -> And(listOf(this) + other.queries)
        else -> And(listOf(this, other))
    }

    /** Combines `this` and [other] with logical `OR`. */
    infix fun or(other: MediaQuery): MediaQuery = when {
        this is Or && other is Or -> Or(this.queries + other.queries)
        this is Or -> Or(this.queries + other)
        other is Or -> Or(listOf(this) + other.queries)
        else -> Or(listOf(this, other))
    }

    /** Negates `this` media query. */
    operator fun not(): MediaQuery = if (this is Not) this.query else Not(this)

    /**
     * Compiles this [MediaQuery] into a CSS media query string using [breakpoints] for named
     * breakpoint thresholds, matching both `@media` rules and `window.matchMedia(...)`.
     *
     * @param breakpoints Active [BreakpointSpec] resolving [Breakpoint] thresholds.
     * @return Valid CSS media query expression.
     */
    @BlokInternal
    fun toCss(breakpoints: BreakpointSpec = BreakpointSpec()): String = when (this) {
        is MinWidth -> "(min-width: ${formatMotionNumber(breakpoints.threshold(breakpoint).value)}rem)"
        is MaxWidth -> "(max-width: ${formatMotionNumber(breakpoints.threshold(breakpoint).value - 0.001)}rem)"
        is Between -> {
            val lo = formatMotionNumber(breakpoints.threshold(min).value)
            val hi = formatMotionNumber(breakpoints.threshold(max).value - 0.001)
            "(min-width: ${lo}rem) and (max-width: ${hi}rem)"
        }
        is MinRem -> "(min-width: ${formatMotionNumber(rem)}rem)"
        is MaxRem -> "(max-width: ${formatMotionNumber(rem)}rem)"
        is MinPx -> "(min-width: ${px}px)"
        is MaxPx -> "(max-width: ${px}px)"
        is PrefersReducedMotion -> "(prefers-reduced-motion: ${if (reduced) "reduce" else "no-preference"})"
        is PrefersColorScheme -> "(prefers-color-scheme: ${if (mode == ThemeMode.Dark) "dark" else "light"})"
        is PrefersContrast -> "(prefers-contrast: ${if (more) "more" else "no-preference"})"
        is ForcedColors -> "(forced-colors: ${if (active) "active" else "none"})"
        is Pointer -> "(pointer: ${kind.cssValue})"
        is HoverCapability -> "(hover: ${if (canHover) "hover" else "none"})"
        is Orientation -> "(orientation: ${orientation.cssValue})"
        Print -> "print"
        Screen -> "screen"
        is And -> queries.joinToString(" and ") { it.toNestedCss(breakpoints) }
        is Or -> queries.joinToString(", ") { it.toCss(breakpoints) }
        is Not -> when (query) {
            Print -> "not print"
            Screen -> "not screen"
            is Or -> "not all and (${query.toNestedCss(breakpoints)})"
            else -> "not all and ${query.toNestedCss(breakpoints)}"
        }
    }

    @OptIn(BlokInternal::class)
    private fun toNestedCss(breakpoints: BreakpointSpec): String = when (this) {
        is Or -> "(${queries.joinToString(" or ") { it.toNestedCss(breakpoints) }})"
        is And -> "(${queries.joinToString(" and ") { it.toNestedCss(breakpoints) }})"
        is Not -> "(not ${query.toNestedCss(breakpoints)})"
        else -> toCss(breakpoints)
    }

    /** Inclusive minimum viewport width matching `viewportWidthRem >= threshold(breakpoint)`. */
    @Serializable
    data class MinWidth(val breakpoint: Breakpoint) : MediaQuery

    /**
     * Exclusive maximum viewport width matching `viewportWidthRem < threshold(breakpoint)`.
     * Emits `(max-width: <threshold - 0.001>rem)` so adjacent breakpoint rules never overlap.
     */
    @Serializable
    data class MaxWidth(val breakpoint: Breakpoint) : MediaQuery

    /**
     * Half-open viewport width range `[min, max)` matching `threshold(min) <= viewportWidthRem < threshold(max)`.
     *
     * @throws IllegalArgumentException if [min] is not strictly smaller than [max].
     */
    @Serializable
    data class Between(val min: Breakpoint, val max: Breakpoint) : MediaQuery {
        init {
            require(min.ordinal < max.ordinal) {
                "MediaQuery.Between requires min < max, got min=$min, max=$max"
            }
        }
    }

    /** Inclusive minimum viewport width in `rem` (`>= rem`). */
    @Serializable
    data class MinRem(val rem: Double) : MediaQuery {
        init {
            require(rem.isFinite() && rem >= 0.0) { "MediaQuery.MinRem must be finite and >= 0, got $rem" }
        }
    }

    /** Inclusive maximum viewport width in `rem` (`<= rem`). */
    @Serializable
    data class MaxRem(val rem: Double) : MediaQuery {
        init {
            require(rem.isFinite() && rem > 0.0) { "MediaQuery.MaxRem must be finite and > 0, got $rem" }
        }
    }

    /** Inclusive minimum viewport width in `px` (`>= px`). */
    @Serializable
    data class MinPx(val px: Int) : MediaQuery {
        init {
            require(px >= 0) { "MediaQuery.MinPx must be >= 0, got $px" }
        }
    }

    /** Inclusive maximum viewport width in `px` (`<= px`). */
    @Serializable
    data class MaxPx(val px: Int) : MediaQuery {
        init {
            require(px >= 0) { "MediaQuery.MaxPx must be >= 0, got $px" }
        }
    }

    /** User reduced-motion preference (`prefers-reduced-motion: reduce | no-preference`). */
    @Serializable
    data class PrefersReducedMotion(val reduced: Boolean = true) : MediaQuery

    /** User color-scheme preference (`prefers-color-scheme: dark | light`). */
    @Serializable
    data class PrefersColorScheme(val mode: ThemeMode) : MediaQuery

    /** User contrast preference (`prefers-contrast: more | no-preference`). */
    @Serializable
    data class PrefersContrast(val more: Boolean = true) : MediaQuery

    /** OS forced-colors mode (`forced-colors: active | none`). */
    @Serializable
    data class ForcedColors(val active: Boolean = true) : MediaQuery

    /** Primary input pointer accuracy (`pointer: none | coarse | fine`). */
    @Serializable
    data class Pointer(val kind: PointerKind) : MediaQuery

    /** Primary input hover capability (`hover: hover | none`). */
    @Serializable
    data class HoverCapability(val canHover: Boolean = true) : MediaQuery

    /** Viewport orientation (`orientation: portrait | landscape`). */
    @Serializable
    data class Orientation(val orientation: ViewportOrientation) : MediaQuery

    /** Print media type (`print`). */
    @Serializable
    data object Print : MediaQuery

    /** Screen media type (`screen`). */
    @Serializable
    data object Screen : MediaQuery

    /** Logical conjunction of non-empty [queries]. */
    @Serializable
    data class And(val queries: List<MediaQuery>) : MediaQuery {
        init {
            require(queries.isNotEmpty()) { "MediaQuery.And must not be empty" }
        }
    }

    /** Logical disjunction of non-empty [queries]. */
    @Serializable
    data class Or(val queries: List<MediaQuery>) : MediaQuery {
        init {
            require(queries.isNotEmpty()) { "MediaQuery.Or must not be empty" }
        }
    }

    /** Logical negation of [query]. */
    @Serializable
    data class Not(val query: MediaQuery) : MediaQuery
}

/**
 * Type-safe, serializable CSS `@container` inline-size query algebra.
 */
@Serializable
sealed interface ContainerQuery {
    /** Combines `this` and [other] with logical `AND`. */
    infix fun and(other: ContainerQuery): ContainerQuery = when {
        this is And && other is And -> And(this.queries + other.queries)
        this is And -> And(this.queries + other)
        other is And -> And(listOf(this) + other.queries)
        else -> And(listOf(this, other))
    }

    /** Combines `this` and [other] with logical `OR`. */
    infix fun or(other: ContainerQuery): ContainerQuery = when {
        this is Or && other is Or -> Or(this.queries + other.queries)
        this is Or -> Or(this.queries + other)
        other is Or -> Or(listOf(this) + other.queries)
        else -> Or(listOf(this, other))
    }

    /** Negates `this` container query. */
    operator fun not(): ContainerQuery = if (this is Not) this.query else Not(this)

    /**
     * Compiles this [ContainerQuery] into a CSS `@container` size-query condition.
     */
    @BlokInternal
    fun toCss(): String = when (this) {
        is MinInline -> "(inline-size >= ${formatMotionNumber(rem)}rem)"
        is MaxInline -> "(inline-size <= ${formatMotionNumber(rem)}rem)"
        is MinInlinePx -> "(inline-size >= ${px}px)"
        is MaxInlinePx -> "(inline-size <= ${px}px)"
        is BetweenInline ->
            "(inline-size >= ${formatMotionNumber(minRem)}rem) and (inline-size <= ${formatMotionNumber(maxRem)}rem)"
        is And -> queries.joinToString(" and ") { it.toNestedCss() }
        is Or -> queries.joinToString(" or ") { it.toNestedCss() }
        is Not -> "(not ${query.toNestedCss()})"
    }

    @OptIn(BlokInternal::class)
    private fun toNestedCss(): String = when (this) {
        is And, is Or -> "(${toCss()})"
        else -> toCss()
    }

    /** Minimum container inline size in `rem` (`inline-size >= rem`). */
    @Serializable
    data class MinInline(val rem: Double) : ContainerQuery {
        init {
            require(rem.isFinite() && rem >= 0.0) { "ContainerQuery.MinInline must be finite and >= 0, got $rem" }
        }
    }

    /** Maximum container inline size in `rem` (`inline-size <= rem`). */
    @Serializable
    data class MaxInline(val rem: Double) : ContainerQuery {
        init {
            require(rem.isFinite() && rem > 0.0) { "ContainerQuery.MaxInline must be finite and > 0, got $rem" }
        }
    }

    /** Minimum container inline size in `px` (`inline-size >= px`). */
    @Serializable
    data class MinInlinePx(val px: Int) : ContainerQuery {
        init {
            require(px >= 0) { "ContainerQuery.MinInlinePx must be >= 0, got $px" }
        }
    }

    /** Maximum container inline size in `px` (`inline-size <= px`). */
    @Serializable
    data class MaxInlinePx(val px: Int) : ContainerQuery {
        init {
            require(px >= 0) { "ContainerQuery.MaxInlinePx must be >= 0, got $px" }
        }
    }

    /** Closed container inline-size range `[minRem, maxRem]` in `rem`. */
    @Serializable
    data class BetweenInline(val minRem: Double, val maxRem: Double) : ContainerQuery {
        init {
            require(minRem.isFinite() && minRem >= 0.0) {
                "ContainerQuery.BetweenInline minRem must be finite and >= 0, got $minRem"
            }
            require(maxRem.isFinite() && maxRem > minRem) {
                "ContainerQuery.BetweenInline requires maxRem > minRem, got min=$minRem, max=$maxRem"
            }
        }
    }

    /** Logical conjunction of non-empty [queries]. */
    @Serializable
    data class And(val queries: List<ContainerQuery>) : ContainerQuery {
        init {
            require(queries.isNotEmpty()) { "ContainerQuery.And must not be empty" }
        }
    }

    /** Logical disjunction of non-empty [queries]. */
    @Serializable
    data class Or(val queries: List<ContainerQuery>) : ContainerQuery {
        init {
            require(queries.isNotEmpty()) { "ContainerQuery.Or must not be empty" }
        }
    }

    /** Logical negation of [query]. */
    @Serializable
    data class Not(val query: ContainerQuery) : ContainerQuery
}
