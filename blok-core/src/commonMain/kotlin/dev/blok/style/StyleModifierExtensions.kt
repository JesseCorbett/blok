package dev.blok.style

/** Transparent OKLCH color (`alpha = 0.0`) used by [chromelessField] to clear surface fills. */
private val TRANSPARENT_OKLCH: Oklch = Oklch(1.0, 0.0, 0.0, alpha = 0.0)

/**
 * Expands this flex item to claim remaining main-axis space while allowing it to shrink below its
 * intrinsic content width without causing horizontal overflow.
 *
 * Applies `flex: 1 1 auto` and `min-inline-size: 0`.
 *
 * @return Updated [StyleModifier].
 */
fun StyleModifier.flexFill(): StyleModifier =
    flex("1 1 auto").minInlineSize("0")

/**
 * Stretches this element to fill its parent's block (vertical) dimension while allowing nested
 * scroll or flex containers to shrink within bounded heights.
 *
 * Applies `block-size: 100%` and `min-block-size: 0`.
 *
 * @return Updated [StyleModifier].
 */
fun StyleModifier.fillBlock(): StyleModifier =
    blockSize("100%").minBlockSize("0")

/**
 * Sizes this pane to the full dynamic viewport block height (`100dvh`) and clips overflowing
 * descendants without breaking sticky positioning or accessible zoom.
 *
 * Applies `block-size: 100dvh` (never raw `vh`) and `overflow: clip` (never `overflow: hidden`).
 *
 * @return Updated [StyleModifier].
 */
fun StyleModifier.viewportPane(): StyleModifier =
    blockSize("100dvh").overflowClip()

/**
 * Gives this element equal inline and block dimensions and prevents flex ancestors from squishing
 * it (for example icon buttons, avatar badges, and status dots).
 *
 * Applies `inline-size: [size]`, `block-size: [size]`, and `flex-shrink: 0`.
 *
 * @param size Non-blank CSS length (must not use raw `vw` or `vh` units).
 * @return Updated [StyleModifier].
 * @throws IllegalArgumentException if [size] is blank, uses raw `vw`/`vh`, or contains disallowed characters.
 */
fun StyleModifier.square(size: String): StyleModifier =
    inlineSize(size).blockSize(size).flexShrink(0)

/**
 * Constrains this container's maximum inline size and centers it along the inline axis.
 *
 * Applies `max-inline-size: [maxInlineSize]` and `margin-inline: auto`.
 *
 * @param maxInlineSize Non-blank CSS length (must not use raw `vw` or `vh` units).
 * @return Updated [StyleModifier].
 * @throws IllegalArgumentException if [maxInlineSize] is blank, uses raw `vw`/`vh`, or contains disallowed characters.
 */
fun StyleModifier.centeredContainer(maxInlineSize: String): StyleModifier =
    maxInlineSize(maxInlineSize).marginInline("auto")

/**
 * Applies a cohesive set of typographic overrides in a single call.
 *
 * Applies `font-size: [size]`, plus optional `font-weight: [weight]`,
 * `letter-spacing: [letterSpacing]`, and `text-transform: [transform]`.
 *
 * @param size Non-blank CSS font-size length (must not use raw `vw` or `vh` units).
 * @param weight Optional numeric CSS font weight in `100..900`.
 * @param letterSpacing Optional non-blank CSS letter-spacing length.
 * @param transform Optional [CssTextTransform] value.
 * @return Updated [StyleModifier].
 * @throws IllegalArgumentException if any supplied value fails CSS validation or [weight] is out of `100..900`.
 */
fun StyleModifier.typography(
    size: String,
    weight: Int? = null,
    letterSpacing: String? = null,
    transform: CssTextTransform? = null,
): StyleModifier {
    var mod = fontSize(size)
    if (weight != null) mod = mod.fontWeight(weight)
    if (letterSpacing != null) mod = mod.letterSpacing(letterSpacing)
    if (transform != null) mod = mod.textTransform(transform)
    return mod
}

/**
 * Styles an uppercase, tracked section or eyebrow label (for example sidebar headings, form
 * group labels, and list section headers).
 *
 * Applies `font-size: [size]`, `font-weight: [weight]`, `letter-spacing: [letterSpacing]`, and
 * `text-transform: uppercase`.
 *
 * @param size Non-blank CSS font-size length (defaults to `"0.72rem"`).
 * @param weight Numeric CSS font weight in `100..900` (defaults to `800`).
 * @param letterSpacing Non-blank CSS letter-spacing length (defaults to `"0.08em"`).
 * @return Updated [StyleModifier].
 * @throws IllegalArgumentException if any supplied value fails CSS validation or [weight] is out of `100..900`.
 */
fun StyleModifier.uppercaseLabel(
    size: String = "0.72rem",
    weight: Int = 800,
    letterSpacing: String = "0.08em",
): StyleModifier = typography(
    size = size,
    weight = weight,
    letterSpacing = letterSpacing,
    transform = CssTextTransform.Uppercase,
)

/**
 * Strips default border, background fill, and inner padding from an inline form control (such as
 * a search input, embedded `<select>`, or distraction-free `<textarea>` hosted inside a custom
 * shell).
 *
 * Applies `border-style: none`, `border-width: 0`, transparent OKLCH `background-color`
 * (`oklch(1 0 0 / 0)`), and `padding: 0` ([SpaceToken.None]).
 *
 * @return Updated [StyleModifier].
 */
fun StyleModifier.chromelessField(): StyleModifier =
    borderStyle(CssBorderStyle.None)
        .borderWidth("0")
        .customBg(TRANSPARENT_OKLCH)
        .padding(SpaceToken.None)

/**
 * Applies a uniform border around all four edges of this element.
 *
 * Applies `border-style: [style]`, `border-width: [width]`, and when [color] is non-null,
 * `border-color: [color]`.
 *
 * @param width Non-blank CSS border width (defaults to `"1px"`).
 * @param style CSS [CssBorderStyle] (defaults to [CssBorderStyle.Solid]).
 * @param color Optional OKLCH border color override.
 * @return Updated [StyleModifier].
 * @throws IllegalArgumentException if [width] is blank, uses raw `vw`/`vh`, or contains disallowed characters.
 */
fun StyleModifier.border(
    width: String = "1px",
    style: CssBorderStyle = CssBorderStyle.Solid,
    color: Oklch? = null,
): StyleModifier {
    var mod = borderStyle(style).borderWidth(width)
    if (color != null) mod = mod.borderColor(color)
    return mod
}

/**
 * Applies a logical block-end divider border (bottom edge in horizontal writing modes) without
 * drawing borders on the other three edges of an unbordered container.
 *
 * Applies `border-block-end-width: [width]` (with `border-block-end-style: solid` emitted by
 * scoped CSS compilation) and, when [color] is non-null, `border-color: [color]`.
 *
 * @param width Non-blank CSS border width (defaults to `"1px"`).
 * @param color Optional OKLCH border color override.
 * @return Updated [StyleModifier].
 * @throws IllegalArgumentException if [width] is blank, uses raw `vw`/`vh`, or contains disallowed characters.
 */
fun StyleModifier.borderBlockEnd(
    width: String = "1px",
    color: Oklch? = null,
): StyleModifier {
    var mod = borderBlockEndWidth(width)
    if (color != null) mod = mod.borderColor(color)
    return mod
}

/**
 * Applies a logical inline-end divider border (right edge in LTR, left edge in RTL) without
 * drawing borders on the other three edges of an unbordered container.
 *
 * Applies `border-inline-end-width: [width]` (with `border-inline-end-style: solid` emitted by
 * scoped CSS compilation) and, when [color] is non-null, `border-color: [color]`.
 *
 * @param width Non-blank CSS border width (defaults to `"1px"`).
 * @param color Optional OKLCH border color override.
 * @return Updated [StyleModifier].
 * @throws IllegalArgumentException if [width] is blank, uses raw `vw`/`vh`, or contains disallowed characters.
 */
fun StyleModifier.borderInlineEnd(
    width: String = "1px",
    color: Oklch? = null,
): StyleModifier {
    var mod = borderInlineEndWidth(width)
    if (color != null) mod = mod.borderColor(color)
    return mod
}

/**
 * Hides this element at and above [breakpoint] via a mobile-first `@media (min-width: ...)` rule
 * setting `display: none`.
 *
 * Useful for mobile-only navigation bars, drawer close buttons, back buttons, and modal scrims
 * that should disappear once the layout expands to desktop viewports.
 *
 * @param breakpoint Minimum [Breakpoint] at which this element is hidden.
 * @return Updated [StyleModifier].
 */
fun StyleModifier.hideAt(breakpoint: Breakpoint): StyleModifier =
    atBreakpoint(breakpoint) { display = CssDisplay.None }
