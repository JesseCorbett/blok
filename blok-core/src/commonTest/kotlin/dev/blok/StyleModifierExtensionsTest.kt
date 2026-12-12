@file:OptIn(BlokInternal::class)

package dev.blok

import dev.blok.style.Breakpoint
import dev.blok.style.CssBorderStyle
import dev.blok.style.CssDisplay
import dev.blok.style.CssTextTransform
import dev.blok.style.MediaQuery
import dev.blok.style.Oklch
import dev.blok.style.ScopedStyleCollector
import dev.blok.style.SpaceToken
import dev.blok.style.StyleModifier
import dev.blok.style.ThemeSpec
import dev.blok.style.border
import dev.blok.style.borderBlockEnd
import dev.blok.style.borderInlineEnd
import dev.blok.style.centeredContainer
import dev.blok.style.chromelessField
import dev.blok.style.fillBlock
import dev.blok.style.flexFill
import dev.blok.style.hideAt
import dev.blok.style.square
import dev.blok.style.typography
import dev.blok.style.uppercaseLabel
import dev.blok.style.viewportPane
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StyleModifierExtensionsTest {

    private val theme = ThemeSpec.synthesize()

    @Test
    fun flexFillSetsFlexShorthandAndMinInlineZero() {
        val mod = StyleModifier.Empty.flexFill()
        assertEquals("1 1 auto", mod.baseOverride.flex)
        assertEquals("0", mod.baseOverride.minInlineSize)

        val css = ScopedStyleCollector.compileModifier(mod, theme)
        assertTrue(css.contains("flex: 1 1 auto !important;"))
        assertTrue(css.contains("min-inline-size: 0 !important;"))
    }

    @Test
    fun fillBlockSetsFullBlockSizeAndMinBlockZero() {
        val mod = StyleModifier.Empty.fillBlock()
        assertEquals("100%", mod.baseOverride.blockSize)
        assertEquals("0", mod.baseOverride.minBlockSize)

        val css = ScopedStyleCollector.compileModifier(mod, theme)
        assertTrue(css.contains("block-size: 100% !important;"))
        assertTrue(css.contains("min-block-size: 0 !important;"))
    }

    @Test
    fun viewportPaneUsesDynamicViewportHeightAndOverflowClip() {
        val mod = StyleModifier.Empty.viewportPane()
        assertEquals("100dvh", mod.baseOverride.blockSize)
        assertEquals(true, mod.baseOverride.overflowClip)

        val css = ScopedStyleCollector.compileModifier(mod, theme)
        assertTrue(css.contains("block-size: 100dvh !important;"))
        assertTrue(css.contains("overflow: clip !important;"))
        assertTrue(!css.contains("overflow: hidden"))
    }

    @Test
    fun squareSetsEqualLogicalDimensionsAndDisablesFlexShrink() {
        val mod = StyleModifier.Empty.square("36px")
        assertEquals("36px", mod.baseOverride.inlineSize)
        assertEquals("36px", mod.baseOverride.blockSize)
        assertEquals(0, mod.baseOverride.flexShrink)

        val css = ScopedStyleCollector.compileModifier(mod, theme)
        assertTrue(css.contains("inline-size: 36px !important;"))
        assertTrue(css.contains("block-size: 36px !important;"))
        assertTrue(css.contains("flex-shrink: 0 !important;"))

        assertFailsWith<IllegalArgumentException> { StyleModifier.Empty.square("10vw") }
        assertFailsWith<IllegalArgumentException> { StyleModifier.Empty.square("10vh") }
    }

    @Test
    fun centeredContainerConstrainsMaxInlineSizeAndCentersMarginInline() {
        val mod = StyleModifier.Empty.centeredContainer("820px")
        assertEquals("820px", mod.baseOverride.maxInlineSize)
        assertEquals("auto", mod.baseOverride.marginInline)

        val css = ScopedStyleCollector.compileModifier(mod, theme)
        assertTrue(css.contains("max-inline-size: 820px !important;"))
        assertTrue(css.contains("margin-inline: auto !important;"))

        assertFailsWith<IllegalArgumentException> { StyleModifier.Empty.centeredContainer("90vw") }
    }

    @Test
    fun typographyAppliesRequestedFieldsAndLeavesOmittedOnesNull() {
        val minimal = StyleModifier.Empty.typography("0.9rem")
        assertEquals("0.9rem", minimal.baseOverride.fontSize)
        assertNull(minimal.baseOverride.fontWeight)
        assertNull(minimal.baseOverride.letterSpacing)
        assertNull(minimal.baseOverride.textTransform)

        val full = StyleModifier.Empty.typography(
            size = "1.38rem",
            weight = 800,
            letterSpacing = "-0.02em",
            transform = CssTextTransform.Uppercase,
        )
        assertEquals("1.38rem", full.baseOverride.fontSize)
        assertEquals(800, full.baseOverride.fontWeight)
        assertEquals("-0.02em", full.baseOverride.letterSpacing)
        assertEquals(CssTextTransform.Uppercase, full.baseOverride.textTransform)

        val css = ScopedStyleCollector.compileModifier(full, theme)
        assertTrue(css.contains("font-size: 1.38rem !important;"))
        assertTrue(css.contains("font-weight: 800 !important;"))
        assertTrue(css.contains("letter-spacing: -0.02em !important;"))
        assertTrue(css.contains("text-transform: uppercase !important;"))

        assertFailsWith<IllegalArgumentException> { StyleModifier.Empty.typography("1rem", weight = 50) }
    }

    @Test
    fun uppercaseLabelAppliesDefaultsAndCustomOverrides() {
        val defaults = StyleModifier.Empty.uppercaseLabel()
        assertEquals("0.72rem", defaults.baseOverride.fontSize)
        assertEquals(800, defaults.baseOverride.fontWeight)
        assertEquals("0.08em", defaults.baseOverride.letterSpacing)
        assertEquals(CssTextTransform.Uppercase, defaults.baseOverride.textTransform)

        val css = ScopedStyleCollector.compileModifier(defaults, theme)
        assertTrue(css.contains("font-size: 0.72rem !important;"))
        assertTrue(css.contains("font-weight: 800 !important;"))
        assertTrue(css.contains("letter-spacing: 0.08em !important;"))
        assertTrue(css.contains("text-transform: uppercase !important;"))

        val custom = StyleModifier.Empty.uppercaseLabel(size = "0.68rem", weight = 700, letterSpacing = "0.1em")
        assertEquals("0.68rem", custom.baseOverride.fontSize)
        assertEquals(700, custom.baseOverride.fontWeight)
        assertEquals("0.1em", custom.baseOverride.letterSpacing)
        assertEquals(CssTextTransform.Uppercase, custom.baseOverride.textTransform)
    }

    @Test
    fun chromelessFieldStripsBorderBackgroundAndPadding() {
        val mod = StyleModifier.Empty.chromelessField()
        assertEquals(CssBorderStyle.None, mod.baseOverride.borderStyle)
        assertEquals("0", mod.baseOverride.borderWidth)
        assertEquals(0.0, mod.baseOverride.customBg?.alpha)
        assertEquals(SpaceToken.None, mod.padding)

        val css = ScopedStyleCollector.compileModifier(mod, theme)
        assertTrue(css.contains("border-style: none !important;"))
        assertTrue(css.contains("border-width: 0 !important;"))
        assertTrue(css.contains("background-color: oklch("))
        assertTrue(css.contains("/ 0"))
        assertTrue(css.contains("padding-block: 0 !important;"))
        assertTrue(css.contains("padding-inline: 0 !important;"))
    }

    @Test
    fun borderAppliesStyleWidthAndOptionalOklchColor() {
        val accent = Oklch(0.75, 0.04, 65.0)
        val dashed = StyleModifier.Empty.border("1.5px", CssBorderStyle.Dashed, accent)
        assertEquals(CssBorderStyle.Dashed, dashed.baseOverride.borderStyle)
        assertEquals("1.5px", dashed.baseOverride.borderWidth)
        assertEquals(accent, dashed.baseOverride.borderColor)

        val css = ScopedStyleCollector.compileModifier(dashed, theme)
        assertTrue(css.contains("border-style: dashed !important;"))
        assertTrue(css.contains("border-width: 1.5px !important;"))
        assertTrue(css.contains("border-color: ${accent.toCss()} !important;"))

        val noColor = StyleModifier.Empty.border()
        assertEquals(CssBorderStyle.Solid, noColor.baseOverride.borderStyle)
        assertEquals("1px", noColor.baseOverride.borderWidth)
        assertNull(noColor.baseOverride.borderColor)
    }

    @Test
    fun borderBlockEndAndBorderInlineEndEmitLogicalDividerRules() {
        val divider = Oklch(0.88, 0.02, 70.0)

        val bottom = StyleModifier.Empty.borderBlockEnd("1.5px", divider)
        assertEquals("1.5px", bottom.baseOverride.borderBlockEndWidth)
        assertEquals(divider, bottom.baseOverride.borderColor)
        val bottomCss = ScopedStyleCollector.compileModifier(bottom, theme)
        assertTrue(bottomCss.contains("border-block-end-style: solid !important;"))
        assertTrue(bottomCss.contains("border-block-end-width: 1.5px !important;"))
        assertTrue(bottomCss.contains("border-color: ${divider.toCss()} !important;"))

        val trailing = StyleModifier.Empty.borderInlineEnd("1px", divider)
        assertEquals("1px", trailing.baseOverride.borderInlineEndWidth)
        assertEquals(divider, trailing.baseOverride.borderColor)
        val trailingCss = ScopedStyleCollector.compileModifier(trailing, theme)
        assertTrue(trailingCss.contains("border-inline-end-style: solid !important;"))
        assertTrue(trailingCss.contains("border-inline-end-width: 1px !important;"))
        assertTrue(trailingCss.contains("border-color: ${divider.toCss()} !important;"))

        val defaultInlineEnd = StyleModifier.Empty.borderInlineEnd()
        assertEquals("1px", defaultInlineEnd.baseOverride.borderInlineEndWidth)
        assertNull(defaultInlineEnd.baseOverride.borderColor)
    }

    @Test
    fun hideAtEmitsMinWidthBreakpointDisplayNoneMediaRule() {
        val mod = StyleModifier.Empty.hideAt(Breakpoint.Md)
        assertEquals(1, mod.mediaRules.size)
        val rule = mod.mediaRules.single()
        assertEquals(MediaQuery.MinWidth(Breakpoint.Md), rule.query)
        assertEquals(CssDisplay.None, rule.override.display)

        val css = ScopedStyleCollector.compileModifier(mod, theme)
        assertTrue(css.contains("@media (min-width: ${theme.breakpoints.md.cssValue})"))
        assertTrue(css.contains("display: none !important;"))
    }
}
