@file:OptIn(BlokInternal::class)

package dev.blok

import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.Signal
import dev.blok.chronicle.SimulationVerdict
import dev.blok.chronicle.TransactionOutcome
import dev.blok.chronicle.asSignal
import dev.blok.chronicle.combine
import dev.blok.chronicle.combineAll
import dev.blok.chronicle.constSignal
import dev.blok.chronicle.isConstant
import dev.blok.chronicle.map
import dev.blok.contract.ActionHandle
import dev.blok.contract.BlokContract
import dev.blok.spec.AuditSeverity
import dev.blok.spec.SemanticAuditor
import dev.blok.style.ApcaContrastTier
import dev.blok.style.Ch
import dev.blok.style.ColorProfile
import dev.blok.style.CssSynthesizer
import dev.blok.style.InteractionSpec
import dev.blok.style.MotionSpec
import dev.blok.style.Oklch
import dev.blok.style.Radii
import dev.blok.style.Rem
import dev.blok.style.ShapeProfile
import dev.blok.style.SpacingSpec
import dev.blok.style.Srgb
import dev.blok.style.SurfaceContext
import dev.blok.style.SurfaceStyle
import dev.blok.style.SurfaceTone
import dev.blok.style.TargetDensity
import dev.blok.style.ThemeMode
import dev.blok.style.ThemeSpec
import dev.blok.style.Tone
import dev.blok.style.TypeScale
import dev.blok.style.TypographySpec
import dev.blok.style.contextFor
import dev.blok.style.cssTokens
import dev.blok.style.usesPrimaryForSecondaryText
import dev.blok.chronicle.NodeId
import dev.blok.topology.DocumentRootNode
import dev.blok.topology.H1
import dev.blok.topology.H2
import dev.blok.topology.H3
import dev.blok.topology.H4
import dev.blok.topology.H5
import dev.blok.topology.H6
import dev.blok.topology.HeadingLevel
import dev.blok.topology.HeadingSectionScope
import dev.blok.topology.IntentGuardFactory
import dev.blok.topology.NextHeading
import dev.blok.topology.PrimitiveElementNode
import dev.blok.topology.TopologyScope
import dev.blok.topology.autoSection
import dev.blok.topology.emitAtH2Section
import dev.blok.topology.emitHeadingSection
import dev.blok.topology.next
import kotlinx.serialization.json.Json
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class StyleAndAuditTest {

    @Test
    fun outOfGamutOklchMapsToSrgbByReducingChromaAndPreservingLightnessAndHue() {
        val outOfGamut = Oklch(l = 0.7, c = 0.37, h = 145.0)
        val srgb = outOfGamut.toSrgb()

        assertTrue(srgb.r in 0.0..1.0)
        assertTrue(srgb.g in 0.0..1.0)
        assertTrue(srgb.b in 0.0..1.0)

        // Round-trip the mapped sRGB back to OKLCH to verify L and h are preserved
        val roundTrip = srgbToOklch(srgb)
        assertTrue(
            abs(roundTrip.l - 0.7) < 0.015,
            "Expected gamut-mapped lightness ~0.7, got ${roundTrip.l}",
        )
        assertTrue(
            abs(roundTrip.h - 145.0) < 2.0,
            "Expected gamut-mapped hue ~145.0, got ${roundTrip.h}",
        )
        assertTrue(
            roundTrip.c < outOfGamut.c,
            "Expected chroma to be reduced from ${outOfGamut.c}, got ${roundTrip.c}",
        )

        // toCss() still emits oklch(...)
        val cssVal = outOfGamut.toCss()
        assertTrue(cssVal.startsWith("oklch("), "Expected oklch(...) CSS output, got $cssVal")
        assertTrue(cssVal.contains("0.37"), "Expected original chroma in oklch(...) CSS output, got $cssVal")

        // Neutral endpoints
        assertEquals("#000000", Oklch(0.0, 0.2, 120.0).toSrgb().toHex())
        assertEquals("#ffffff", Oklch(1.0, 0.2, 120.0).toSrgb().toHex())
    }

    @Test
    fun apcaContrastComputesSignedLcAndPopulatesAuditEntries() {
        val black = Oklch(0.0, 0.0, 0.0)
        val white = Oklch(1.0, 0.0, 0.0)

        val darkOnLight = black.apcaContrast(white)
        assertTrue(darkOnLight > 100.0, "Expected dark-on-light APCA Lc > 100, got $darkOnLight")

        val lightOnDark = white.apcaContrast(black)
        assertTrue(lightOnDark < -100.0, "Expected light-on-dark APCA Lc < -100, got $lightOnDark")

        assertEquals(0.0, black.apcaContrast(black))

        val theme = ThemeSpec.synthesize()
        val entries = theme.auditAllTokenContrasts()
        assertTrue(entries.isNotEmpty())
        assertTrue(entries.all { abs(it.apcaLc) > 0.0 }, "All token pairs should report non-zero APCA Lc")

        val lightInk = entries.first { it.mode == ThemeMode.Light && it.pairName == "inkPrimary/canvas" }
        assertTrue(lightInk.apcaLc > 60.0, "Expected positive APCA Lc >= 60 for light inkPrimary/canvas, got ${lightInk.apcaLc}")

        val darkInk = entries.first { it.mode == ThemeMode.Dark && it.pairName == "inkPrimary/canvas" }
        assertTrue(darkInk.apcaLc < -60.0, "Expected negative APCA Lc <= -60 for dark inkPrimary/canvas, got ${darkInk.apcaLc}")
    }

    @Test
    fun cssSynthesizerEmitsRealSubgridAndTargetDensityTokens() {
        val compactTheme = ThemeSpec.synthesize(targetDensity = TargetDensity.Compact)
        val compactCss = CssSynthesizer.synthesize(compactTheme)

        assertTrue(compactCss.contains("@supports (grid-template-rows: subgrid)"))
        assertTrue(compactCss.contains("grid-row: span 3;"))
        assertTrue(compactCss.contains("grid-template-rows: auto 1fr auto;"))
        assertTrue(compactCss.contains("grid-template-rows: subgrid;"))
        assertTrue(compactCss.contains("container: card / inline-size;"))
        assertTrue(compactCss.contains("--blok-target-min: 28px;"))
        assertTrue(compactCss.contains("min-block-size: var(--blok-target-min, 36px);"))

        val comfortableCss = CssSynthesizer.synthesize(
            ThemeSpec.synthesize(targetDensity = TargetDensity.Comfortable),
        )
        assertTrue(comfortableCss.contains("--blok-target-min: 44px;"))
    }

    @Test
    fun semanticAuditorEnforcesScopedDisambiguatedActionsInDialogsAndPopovers() {
        val chronicle = Chronicle()
        val theme = ThemeSpec.synthesize()

        // Duplicate button names inside an open <dialog> must fail
        val dupInDialog = buildTestDocument(chronicle) {
            addNode(
                PrimitiveElementNode(
                    id = NodeId("btn.main"),
                    tag = "button",
                    text = constSignal("Save"),
                    accessibleLabel = "Save main",
                    interactive = true,
                    onClick = { "save" },
                ),
            )
            addNode(
                PrimitiveElementNode(
                    id = NodeId("dlg.confirm"),
                    tag = "dialog",
                    open = constSignal(true),
                    accessibleLabel = "Confirm Dialog",
                    children = listOf(
                        PrimitiveElementNode(
                            id = NodeId("btn.dlg-1"),
                            tag = "button",
                            text = constSignal("Confirm"),
                            accessibleLabel = "Confirm",
                            interactive = true,
                            onClick = { "confirm1" },
                        ),
                        PrimitiveElementNode(
                            id = NodeId("btn.dlg-2"),
                            tag = "button",
                            text = constSignal("Confirm"),
                            accessibleLabel = "Confirm",
                            interactive = true,
                            onClick = { "confirm2" },
                        ),
                    ),
                ),
            )
        }
        val dialogReport = SemanticAuditor.audit(dupInDialog, chronicle, theme)
        assertFalse(dialogReport.passed)
        assertTrue(
            dialogReport.violations.any {
                it.ruleId == "a11y.disambiguated-actions" && it.nodeId == "btn.dlg-2"
            },
            "Expected disambiguated-actions violation inside dialog, got ${dialogReport.violations}",
        )

        // Duplicate button names inside a popover surface must fail
        val dupInPopover = buildTestDocument(chronicle) {
            addNode(
                PrimitiveElementNode(
                    id = NodeId("btn.main"),
                    tag = "button",
                    text = constSignal("Save"),
                    accessibleLabel = "Save main",
                    interactive = true,
                    onClick = { "save" },
                ),
            )
            addNode(
                PrimitiveElementNode(
                    id = NodeId("pop.actions"),
                    tag = "div",
                    role = "region",
                    staticAttrs = mapOf("popover" to "auto"),
                    accessibleLabel = "Quick Actions",
                    children = listOf(
                        PrimitiveElementNode(
                            id = NodeId("btn.pop-1"),
                            tag = "button",
                            text = constSignal("Apply"),
                            accessibleLabel = "Apply",
                            interactive = true,
                            onClick = { "apply1" },
                        ),
                        PrimitiveElementNode(
                            id = NodeId("btn.pop-2"),
                            tag = "button",
                            text = constSignal("Apply"),
                            accessibleLabel = "Apply",
                            interactive = true,
                            onClick = { "apply2" },
                        ),
                    ),
                ),
            )
        }
        val popoverReport = SemanticAuditor.audit(dupInPopover, chronicle, theme)
        assertFalse(popoverReport.passed)
        assertTrue(
            popoverReport.violations.any {
                it.ruleId == "a11y.disambiguated-actions" && it.nodeId == "btn.pop-2"
            },
            "Expected disambiguated-actions violation inside popover, got ${popoverReport.violations}",
        )

        // Same button name across distinct scopes (main, dialog, popover) must pass
        val distinctScopes = buildTestDocument(chronicle) {
            addNode(
                PrimitiveElementNode(
                    id = NodeId("btn.main-close"),
                    tag = "button",
                    text = constSignal("Close"),
                    accessibleLabel = "Close",
                    interactive = true,
                    onClick = { "closeMain" },
                ),
            )
            addNode(
                PrimitiveElementNode(
                    id = NodeId("dlg.1"),
                    tag = "dialog",
                    open = constSignal(true),
                    accessibleLabel = "Dialog 1",
                    children = listOf(
                        PrimitiveElementNode(
                            id = NodeId("btn.dlg-close"),
                            tag = "button",
                            text = constSignal("Close"),
                            accessibleLabel = "Close",
                            interactive = true,
                            onClick = { "closeDlg" },
                        ),
                    ),
                ),
            )
            addNode(
                PrimitiveElementNode(
                    id = NodeId("pop.1"),
                    tag = "div",
                    role = "region",
                    staticAttrs = mapOf("popover" to "auto"),
                    accessibleLabel = "Popover 1",
                    children = listOf(
                        PrimitiveElementNode(
                            id = NodeId("btn.pop-close"),
                            tag = "button",
                            text = constSignal("Close"),
                            accessibleLabel = "Close",
                            interactive = true,
                            onClick = { "closePop" },
                        ),
                    ),
                ),
            )
        }
        val scopedReport = SemanticAuditor.audit(distinctScopes, chronicle, theme)
        assertTrue(
            scopedReport.passed,
            "Expected unique button names per scope to pass, violations: ${scopedReport.violations}",
        )
    }

    @Test
    fun semanticAuditorPropagatesTargetDensityAndDetectsSmallMeasuredTargets() {
        val chronicle = Chronicle()
        val doc = buildTestDocument(chronicle) {
            addNode(
                PrimitiveElementNode(
                    id = NodeId("btn.ok"),
                    tag = "button",
                    text = constSignal("OK"),
                    accessibleLabel = "OK",
                    interactive = true,
                    onClick = { "ok" },
                ),
            )
        }

        val compactTree = SemanticAuditor.evaluateTree(doc, chronicle, TargetDensity.Compact)
        val okNode = findNode(compactTree, "btn.ok")
        assertEquals(28, okNode?.minTargetPx)

        val comfortableTheme = ThemeSpec.synthesize(targetDensity = TargetDensity.Comfortable)
        val passReport = SemanticAuditor.audit(
            doc,
            chronicle,
            comfortableTheme,
            measuredTargets = mapOf("btn.ok" to (24.0 to 24.0)),
        )
        assertTrue(passReport.passed, "Expected 24x24 measured target to pass: ${passReport.violations}")

        val failReport = SemanticAuditor.audit(
            doc,
            chronicle,
            comfortableTheme,
            measuredTargets = mapOf("btn.ok" to (23.5 to 36.0)),
        )
        assertFalse(failReport.passed)
        assertTrue(
            failReport.violations.any { it.ruleId == "visual.target-size" && it.nodeId == "btn.ok" },
            "Expected visual.target-size violation for <24px target, got ${failReport.violations}",
        )
    }

    @Test
    fun ensureApcaContrastSolvesBothPolaritiesAndPreservesPassingColors() {
        val darkBg = Oklch(0.18, 0.02, 250.0)
        val dimText = Oklch(0.35, 0.08, 250.0)
        val solvedLight = dimText.ensureApcaContrast(darkBg, minAbsLc = 75.0)
        assertTrue(
            solvedLight.apcaContrast(darkBg) <= -75.0,
            "Expected light-on-dark APCA Lc <= -75, got ${solvedLight.apcaContrast(darkBg)}",
        )
        assertEquals(250.0, solvedLight.h)

        val lightBg = Oklch(0.96, 0.01, 75.0)
        val washedText = Oklch(0.75, 0.06, 28.0)
        val solvedDark = washedText.ensureApcaContrast(lightBg, minAbsLc = 75.0)
        assertTrue(
            solvedDark.apcaContrast(lightBg) >= 75.0,
            "Expected dark-on-light APCA Lc >= 75, got ${solvedDark.apcaContrast(lightBg)}",
        )
        assertEquals(28.0, solvedDark.h)

        // Already-passing pair returns the original color untouched
        val crispInk = Oklch(0.98, 0.005, 250.0)
        assertEquals(crispInk, crispInk.ensureApcaContrast(darkBg, minAbsLc = 60.0))

        // Mid-tone solid button background chooses higher-contrast APCA polarity
        val midBrand = Oklch(0.48, 0.17, 162.0)
        val midInk = Oklch(0.50, 0.05, 162.0).ensureApcaContrast(midBrand, minAbsLc = 60.0)
        assertTrue(
            abs(midInk.apcaContrast(midBrand)) >= 60.0,
            "Expected |Lc| >= 60 on mid-tone brand surface, got ${midInk.apcaContrast(midBrand)}",
        )

        assertFailsWith<IllegalArgumentException> {
            dimText.ensureApcaContrast(darkBg, minAbsLc = -5.0)
        }
    }

    @Test
    fun allSevenThemeDimensionsValidationAndJsonRoundTrip() {
        val custom = ThemeSpec.synthesize(
            name = "Acme Cloud",
            colors = ColorProfile(
                brandHue = 162.0,
                neutralHue = 220.0,
                neutralChromaScale = 0.25,
                surfaceContrastStep = 0.05,
                infoHue = 235.0,
                successHue = 148.0,
                warningHue = 78.0,
                dangerHue = 24.0,
                cortexHue = 302.0,
            ),
            typography = TypographySpec(
                fontSans = "'Inter', system-ui, sans-serif",
                fontDisplay = "'Plus Jakarta Sans', system-ui, sans-serif",
                fontMono = "'JetBrains Mono', monospace",
                baseSizeRem = 1.0,
                scale = TypeScale.MajorThird,
                headingWeight = 700,
                headingTracking = "-0.025em",
                lineMeasureCh = 66,
            ),
            shape = ShapeProfile.Soft,
            spacing = SpacingSpec(
                baseUnitRem = 0.25,
                densityScale = 0.85,
                pageMaxInline = Rem(80.0),
                proseMaxInline = Ch(64.0),
                sidebarInline = Rem(15.0),
            ),
            surfaceStyle = SurfaceStyle.LayeredElevated,
            borderWidthPx = 2,
            motion = MotionSpec(
                fastMs = 90,
                normalMs = 170,
                emphasizedMs = 260,
                easingStandard = "cubic-bezier(0.2, 0, 0, 1)",
                enableViewTransitions = false,
            ),
            interaction = InteractionSpec(
                hoverLightnessDelta = 0.04,
                activeLightnessDelta = 0.075,
                focusRingWidthPx = 4,
                focusRingOffsetPx = 3,
            ),
            targetDensity = TargetDensity.Compact,
        )

        val checks = custom.auditAllTokenContrasts()
        assertTrue(checks.all { it.passed }, "Custom theme failed contrast checks: ${checks.filterNot { it.passed }}")

        // Distinct Tone.Info vs Tone.Accent
        assertNotEquals(
            custom.dark.tones.getValue(Tone.Accent).surface.h,
            custom.dark.tones.getValue(Tone.Info).surface.h,
        )
        assertEquals(SurfaceTone.Info, custom.contextFor(SurfaceTone.Info).tone)
        assertEquals(SurfaceTone.BrandSolid, custom.contextFor(SurfaceTone.BrandSolid).tone)

        // Radii helper tokens
        assertTrue(Radii.Xs.cssValue.contains("--blok-radius-xs"))
        assertTrue(Radii.Xl.cssValue.contains("--blok-radius-xl"))
        assertTrue(Radii.Control.cssValue.contains("--blok-radius-control"))
        assertTrue(Radii.Surface.cssValue.contains("--blok-radius-surface"))

        // JSON serialization round-trip preserves all 7 dimensions
        val json = Json { encodeDefaults = true }
        val encoded = json.encodeToString(ThemeSpec.serializer(), custom)
        val decoded = json.decodeFromString(ThemeSpec.serializer(), encoded)
        assertEquals(custom, decoded)

        // Validation guards
        assertFailsWith<IllegalArgumentException> { TypographySpec(baseSizeRem = 0.75) }
        assertFailsWith<IllegalArgumentException> { ColorProfile(neutralChromaScale = 1.5) }
        assertFailsWith<IllegalArgumentException> { ColorProfile(neutralChromaScale = -0.1) }
        assertFailsWith<IllegalArgumentException> { SpacingSpec(densityScale = 0.5) }
        assertFailsWith<IllegalArgumentException> { MotionSpec(fastMs = -10) }
        assertFailsWith<IllegalArgumentException> { InteractionSpec(hoverLightnessDelta = 0.5) }
        assertFailsWith<IllegalArgumentException> {
            ThemeSpec.synthesize(borderWidthPx = 3)
        }
    }

    @Test
    fun allFourPresetsAndHueSweepPassFullWcagApcaAndHoverActiveAudits() {
        val presets = listOf(
            ThemeSpec.precision(),
            ThemeSpec.editorial(),
            ThemeSpec.saasClean(),
            ThemeSpec.touchKiosk(),
        )
        for (preset in presets) {
            val entries = preset.auditAllTokenContrasts()
            val failures = entries.filterNot { it.passed }
            assertTrue(
                failures.isEmpty(),
                "Preset '${preset.name}' failed contrast audit: $failures",
            )
            // Verify Dark hover/active shift L upward and Light hover/active shift L downward
            assertTrue(preset.dark.surface1Hover.l > preset.dark.surface1.l)
            assertTrue(preset.dark.surface1Active.l > preset.dark.surface1Hover.l)
            assertTrue(preset.light.surface1Hover.l < preset.light.surface1.l)
            assertTrue(preset.light.surface1Active.l < preset.light.surface1Hover.l)

            for (tone in Tone.entries) {
                val darkPair = preset.dark.tones.getValue(tone)
                val lightPair = preset.light.tones.getValue(tone)
                assertTrue(darkPair.surfaceHover.l > darkPair.surface.l)
                assertTrue(darkPair.surfaceActive.l > darkPair.surfaceHover.l)
                assertTrue(lightPair.surfaceHover.l < lightPair.surface.l)
                assertTrue(lightPair.surfaceActive.l < lightPair.surfaceHover.l)
            }
        }

        // Preset-specific properties
        val saas = ThemeSpec.saasClean()
        assertEquals(0.0, saas.dark.canvas.c, "saasClean should have pure achromatic neutrals")
        assertEquals(0.0, saas.light.surface1.c, "saasClean should have pure achromatic neutrals")
        assertEquals(SurfaceStyle.SubtleShadow, saas.surfaceStyle)

        val kiosk = ThemeSpec.touchKiosk()
        assertEquals(TargetDensity.Comfortable, kiosk.targetDensity)
        assertEquals(ShapeProfile.PillControls, kiosk.shape)
        assertEquals(SurfaceStyle.HighContrastBordered, kiosk.surfaceStyle)
        assertEquals(2, kiosk.borderWidthPx)
        assertTrue(kiosk.dark.borderSubtle.contrastRatio(kiosk.dark.surface1) >= 3.0)
        assertTrue(kiosk.light.borderSubtle.contrastRatio(kiosk.light.surface1) >= 3.0)

        val precision = ThemeSpec.precision()
        assertEquals(SurfaceStyle.FlatBordered, precision.surfaceStyle)
        assertTrue(precision.dark.borderSubtle.contrastRatio(precision.dark.surface1) >= 3.0)
        assertTrue(precision.light.borderSubtle.contrastRatio(precision.light.surface1) >= 3.0)

        val editorial = ThemeSpec.editorial()
        assertEquals(ShapeProfile.Crisp, editorial.shape)
        assertTrue(editorial.typography.fontDisplay.contains("serif"))

        // Sweep brand hues across the full 360° OKLCH wheel
        for (hue in listOf(0.0, 45.0, 85.0, 145.0, 195.0, 250.0, 310.0, 350.0)) {
            val swept = ThemeSpec.synthesize(
                name = "Sweep-$hue",
                colors = ColorProfile(brandHue = hue, neutralHue = hue, neutralChromaScale = 0.5),
                surfaceStyle = SurfaceStyle.FlatBordered,
            )
            val failed = swept.auditAllTokenContrasts().filterNot { it.passed }
            assertTrue(failed.isEmpty(), "Hue $hue failed contrast audit: $failed")
        }
    }

    @Test
    fun cssSynthesizerEmitsAllSevenDimensionsZeroRawVwAndPerceptualHoverTokens() {
        val rawViewportUnitRegex = Regex("(?<![a-zA-Z])(vw|vh)(?![a-zA-Z])", RegexOption.IGNORE_CASE)
        val themes = listOf(
            ThemeSpec.precision(),
            ThemeSpec.editorial(),
            ThemeSpec.saasClean(),
            ThemeSpec.touchKiosk(),
            ThemeSpec.synthesize(
                name = "Tight Spacing",
                spacing = SpacingSpec(densityScale = 0.75),
                motion = MotionSpec(enableViewTransitions = false),
                surfaceStyle = SurfaceStyle.LayeredElevated,
                targetDensity = TargetDensity.Compact,
            ),
        )

        for (theme in themes) {
            val css = CssSynthesizer.synthesize(theme)
            assertFalse(
                rawViewportUnitRegex.containsMatchIn(css),
                "Theme '${theme.name}' CSS must contain zero raw vw/vh units",
            )
            assertFalse(
                css.contains("brightness("),
                "Theme '${theme.name}' CSS must not use filter: brightness(...) hover hack",
            )
            // Dimension 1: colors, Tone.Info, brandSolid, hover/active, inkMuted
            assertTrue(css.contains("--blok-tone-info-surface:"))
            assertTrue(css.contains("--blok-tone-info-surface-hover:"))
            assertTrue(css.contains("--blok-tone-info-surface-active:"))
            assertTrue(css.contains("--blok-brand-solid-surface:"))
            assertTrue(css.contains("--blok-brand-solid-surface-hover:"))
            assertTrue(css.contains("--blok-brand-solid-surface-active:"))
            assertTrue(css.contains("--blok-brand-solid-ink:"))
            assertTrue(css.contains("--blok-ink-muted:"))
            assertTrue(css.contains("--blok-surface-1-hover:"))
            assertTrue(css.contains("--blok-surface-1-active:"))
            assertTrue(css.contains("--blok-surface-2-hover:"))
            assertTrue(css.contains("--blok-surface-2-active:"))
            assertTrue(css.contains("[data-tone=\"info\"]"))
            // Dimension 2: fluid typography with cqi
            assertTrue(css.contains("--blok-font-sans:"))
            assertTrue(css.contains("--blok-font-display:"))
            assertTrue(css.contains("--blok-font-mono:"))
            assertTrue(css.contains("--blok-text-xs:"))
            assertTrue(css.contains("--blok-text-3xl:"))
            assertTrue(css.contains("cqi"))
            // Dimension 3: shape
            assertTrue(css.contains("--blok-radius-xs:"))
            assertTrue(css.contains("--blok-radius-xl:"))
            assertTrue(css.contains("--blok-radius-control:"))
            assertTrue(css.contains("--blok-radius-surface:"))
            // Dimension 4: spacing & layout widths
            assertTrue(css.contains("--blok-space-1:"))
            assertTrue(css.contains("--blok-space-8:"))
            assertTrue(css.contains("--blok-page-max-inline:"))
            assertTrue(css.contains("--blok-prose-max-inline:"))
            assertTrue(css.contains("--blok-sidebar-inline:"))
            // Dimension 5: elevation & borders
            assertTrue(css.contains("--blok-border-width:"))
            assertTrue(css.contains("--blok-shadow-sm:"))
            assertTrue(css.contains("--blok-shadow-lg:"))
            // Dimension 6: motion & reduced-motion zeroing
            assertTrue(css.contains("--blok-duration-fast:"))
            assertTrue(css.contains("--blok-duration-normal:"))
            assertTrue(css.contains("--blok-duration-emphasized:"))
            assertTrue(css.contains("--blok-ease-standard:"))
            assertTrue(css.contains("--blok-duration-fast: 0ms;"))
            assertTrue(css.contains("--blok-duration-normal: 0ms;"))
            assertTrue(css.contains("--blok-duration-emphasized: 0ms;"))
            // Dimension 7: interaction & media queries
            assertTrue(css.contains("--blok-focus-width:"))
            assertTrue(css.contains("--blok-focus-offset:"))
            assertTrue(css.contains("@media (prefers-contrast: more)"))
            assertTrue(css.contains("@media (pointer: coarse)"))
            assertTrue(css.contains("--blok-target-min: 44px;"))
        }

        // PillControls adapts radius-control, control inline padding, and focus offset
        val kioskCss = CssSynthesizer.synthesize(ThemeSpec.touchKiosk())
        assertTrue(kioskCss.contains("--blok-radius-control: 9999px;"))
        assertTrue(kioskCss.contains("--blok-control-pad-inline: calc(var(--blok-space-4) + 0.25rem);"))
        assertTrue(kioskCss.contains("--blok-focus-offset: 4px;"))
        assertTrue(kioskCss.contains("--blok-border-width: 2px;"))
        assertTrue(kioskCss.contains("--blok-shadow-sm: none;"))

        // SubtleShadow emits OKLCH-tinted shadows
        val saasCss = CssSynthesizer.synthesize(ThemeSpec.saasClean())
        assertTrue(saasCss.contains("--blok-shadow-md: 0 6px 18px oklch("))

        // Tight densityScale still preserves WCAG 2.5.8 target floor >= 24px
        val tightCss = CssSynthesizer.synthesize(themes.last())
        assertTrue(tightCss.contains("--blok-target-min: 28px;"))
    }

    @Test
    fun semanticAuditorEnforcesFontSizeAwareApcaContrastTiers() {
        val chronicle = Chronicle()
        val theme = ThemeSpec.precision()
        val bg = Oklch(0.18, 0.0, 0.0)

        fun surfaceWithTargetLc(targetLc: Double): SurfaceContext {
            // Find an exact foreground L whose |Lc| against bg is within [targetLc, targetLc + 2]
            var lo = bg.l
            var hi = 1.0
            repeat(40) {
                val mid = (lo + hi) / 2.0
                if (abs(Oklch(mid, 0.0, 0.0).apcaContrast(bg)) >= targetLc) {
                    hi = mid
                } else {
                    lo = mid
                }
            }
            val fg = Oklch(hi, 0.0, 0.0)
            return SurfaceContext(
                tone = SurfaceTone.Surface1,
                background = bg,
                foreground = fg,
                accent = Oklch(0.7, 0.1, 250.0),
            )
        }

        val lc65 = surfaceWithTargetLc(65.0) // Passes UiControlOrHeading (>=60), fails BodyText (>=75)
        val lc50 = surfaceWithTargetLc(50.0) // Passes LargeHeading (>=45), fails UiControlOrHeading (>=60)
        val lc35 = surfaceWithTargetLc(35.0) // Passes NonText (>=30), fails LargeHeading (>=45)
        val lc20 = surfaceWithTargetLc(20.0) // Fails even NonText (>=30)

        val doc = buildTestDocument(chronicle) {
            // |Lc| ~ 65: body text fails (>=75), button/h3 passes (>=60)
            addNode(
                PrimitiveElementNode(
                    id = NodeId("txt.body-65"),
                    tag = "p",
                    text = constSignal("Body copy"),
                    surfaceContext = lc65,
                    contrastTier = ApcaContrastTier.BodyText,
                ),
            )
            addNode(
                PrimitiveElementNode(
                    id = NodeId("btn.ui-65"),
                    tag = "button",
                    text = constSignal("Action 65"),
                    interactive = true,
                    surfaceContext = lc65,
                    contrastTier = ApcaContrastTier.UiControlOrHeading,
                ),
            )

            // |Lc| ~ 50: h1 passes (>=45), h3 fails (>=60)
            addNode(
                PrimitiveElementNode(
                    id = NodeId("h1.50"),
                    tag = "h1",
                    text = constSignal("Hero Heading"),
                    surfaceContext = lc50,
                ),
            )
            addNode(
                PrimitiveElementNode(
                    id = NodeId("h2.ok"),
                    tag = "h2",
                    text = constSignal("Sub Heading"),
                    surfaceContext = lc50,
                ),
            )
            addNode(
                PrimitiveElementNode(
                    id = NodeId("h3.50"),
                    tag = "h3",
                    text = constSignal("Small Heading"),
                    surfaceContext = lc50,
                ),
            )

            // |Lc| ~ 35: non-text divider passes (>=30), h2 fails (>=45)
            addNode(
                PrimitiveElementNode(
                    id = NodeId("div.nontext-35"),
                    tag = "hr",
                    surfaceContext = lc35,
                ),
            )
            addNode(
                PrimitiveElementNode(
                    id = NodeId("h2.35"),
                    tag = "h2",
                    text = constSignal("Dim H2"),
                    surfaceContext = lc35,
                ),
            )

            // |Lc| ~ 20: non-text divider fails (>=30)
            addNode(
                PrimitiveElementNode(
                    id = NodeId("div.nontext-20"),
                    tag = "hr",
                    surfaceContext = lc20,
                ),
            )
        }

        val report = SemanticAuditor.audit(doc, chronicle, theme)
        assertFalse(report.passed)

        val contrastViolations = report.violations.filter { it.ruleId == "primitive.contrast" }
        assertTrue(contrastViolations.all { it.severity == AuditSeverity.Error })

        val failedIds = contrastViolations.map { it.nodeId }.toSet()
        assertTrue("txt.body-65" in failedIds, "BodyText at |Lc| ~65 must fail (<75): $failedIds")
        assertFalse("btn.ui-65" in failedIds, "UiControlOrHeading at |Lc| ~65 must pass (>=60): $failedIds")
        assertFalse("h1.50" in failedIds, "h1 LargeHeading at |Lc| ~50 must pass (>=45): $failedIds")
        assertFalse("h2.ok" in failedIds, "h2 LargeHeading at |Lc| ~50 must pass (>=45): $failedIds")
        assertTrue("h3.50" in failedIds, "h3 UiControlOrHeading at |Lc| ~50 must fail (<60): $failedIds")
        assertFalse("div.nontext-35" in failedIds, "NonText divider at |Lc| ~35 must pass (>=30): $failedIds")
        assertTrue("h2.35" in failedIds, "h2 LargeHeading at |Lc| ~35 must fail (<45): $failedIds")
        assertTrue("div.nontext-20" in failedIds, "NonText divider at |Lc| ~20 must fail (<30): $failedIds")
    }

    @Test
    fun phantomHeadingLevelHierarchyAndEmitHeadingSectionProgressMonotonically() {
        assertEquals(listOf(1, 2, 3, 4, 5, 6), listOf(H1, H2, H3, H4, H5, H6).map(HeadingLevel::rank))
        assertEquals(H2, H1.next())
        assertEquals(H3, H2.next())
        assertEquals(H4, H3.next())
        assertEquals(H5, H4.next())
        assertEquals(H6, H5.next())
        assertEquals(H6, H6.next())

        assertEquals(H2, NextHeading.FromH1.next)
        assertEquals(H3, NextHeading.FromH2.next)
        assertEquals(H4, NextHeading.FromH3.next)
        assertEquals(H5, NextHeading.FromH4.next)
        assertEquals(H6, NextHeading.FromH5.next)
        assertEquals(H6, NextHeading.FromH6.next)

        val chronicle = Chronicle()
        val theme = ThemeSpec.precision()
        val observedLevels = mutableListOf<HeadingLevel>()
        val doc = buildTestDocument(chronicle) {
            emitHeadingSection("sec.root", H2, constSignal("Overview")) {
                observedLevels.add(headingLevel)
                emitHeadingSection("sec.sub", NextHeading.FromH2.next, constSignal("Details")) {
                    observedLevels.add(headingLevel)
                    emitHeadingSection("sec.leaf", NextHeading.FromH3.next, constSignal("Metrics")) {
                        observedLevels.add(headingLevel)
                    }
                }
            }
        }

        assertEquals(listOf<HeadingLevel>(H2, H3, H4), observedLevels)
        val rootSection = doc.children.single() as PrimitiveElementNode
        assertEquals("section", rootSection.tag)
        assertEquals("sec.root.heading", rootSection.staticAttrs["aria-labelledby"])
        val h2 = rootSection.children[0] as PrimitiveElementNode
        assertEquals("h2", h2.tag)
        assertEquals("sec.root.heading", h2.staticAttrs["id"])
        val subSection = rootSection.children[1] as PrimitiveElementNode
        assertEquals("h3", (subSection.children[0] as PrimitiveElementNode).tag)
        val leafSection = subSection.children[1] as PrimitiveElementNode
        assertEquals("h4", (leafSection.children[0] as PrimitiveElementNode).tag)

        val report = SemanticAuditor.audit(doc, chronicle, theme)
        assertTrue(report.passed, "Expected valid heading section hierarchy to pass: ${report.violations}")
    }

    @Test
    fun semanticAuditorEnforcesNavDistinctLabelsRule() {
        val chronicle = Chronicle()
        val theme = ThemeSpec.precision()

        // 1. Single <nav> without label passes
        val singleNav = buildTestDocument(chronicle) {
            addNode(
                PrimitiveElementNode(
                    id = NodeId("nav.only"),
                    tag = "nav",
                ),
            )
        }
        assertTrue(SemanticAuditor.audit(singleNav, chronicle, theme).passed)

        // 2. Two <nav> landmarks with distinct aria-label and aria-labelledby pass
        val distinctNavs = buildTestDocument(chronicle) {
            addNode(
                PrimitiveElementNode(
                    id = NodeId("nav.primary"),
                    tag = "nav",
                    staticAttrs = mapOf("aria-label" to "Primary"),
                ),
            )
            addNode(
                PrimitiveElementNode(
                    id = NodeId("nav.breadcrumb"),
                    tag = "nav",
                    staticAttrs = mapOf("aria-labelledby" to "crumb-heading"),
                ),
            )
        }
        val distinctReport = SemanticAuditor.audit(distinctNavs, chronicle, theme)
        assertTrue(distinctReport.passed, "Expected distinct nav landmarks to pass: ${distinctReport.violations}")

        // 3. Two <nav> landmarks where one is missing aria-label (even with child text) fails
        val missingLabelNavs = buildTestDocument(chronicle) {
            addNode(
                PrimitiveElementNode(
                    id = NodeId("nav.primary"),
                    tag = "nav",
                    staticAttrs = mapOf("aria-label" to "Primary"),
                ),
            )
            addNode(
                PrimitiveElementNode(
                    id = NodeId("nav.unlabeled"),
                    tag = "nav",
                    children = listOf(
                        PrimitiveElementNode(
                            id = NodeId("nav.unlabeled.txt"),
                            tag = "span",
                            text = constSignal("Child Text Should Not Count As Nav Label"),
                        ),
                    ),
                ),
            )
        }
        val missingReport = SemanticAuditor.audit(missingLabelNavs, chronicle, theme)
        assertFalse(missingReport.passed)
        assertTrue(
            missingReport.violations.any { it.ruleId == "a11y.nav-distinct-labels" && it.nodeId == "nav.unlabeled" },
            "Expected a11y.nav-distinct-labels violation on nav.unlabeled, got ${missingReport.violations}",
        )

        // 4. Two <nav> landmarks sharing duplicate label (case-insensitive) fail
        val duplicateNavs = buildTestDocument(chronicle) {
            addNode(
                PrimitiveElementNode(
                    id = NodeId("nav.top"),
                    tag = "nav",
                    staticAttrs = mapOf("aria-label" to "Site Navigation"),
                ),
            )
            addNode(
                PrimitiveElementNode(
                    id = NodeId("nav.bottom"),
                    tag = "nav",
                    staticAttrs = mapOf("aria-label" to "site navigation"),
                ),
            )
        }
        val duplicateReport = SemanticAuditor.audit(duplicateNavs, chronicle, theme)
        assertFalse(duplicateReport.passed)
        assertTrue(
            duplicateReport.violations.any { it.ruleId == "a11y.nav-distinct-labels" && it.nodeId == "nav.bottom" },
            "Expected a11y.nav-distinct-labels violation on duplicate nav.bottom, got ${duplicateReport.violations}",
        )
    }

    @Test
    fun semanticAuditorInfersStructuralRolesAndAuditsPictureImgAltAndSingleMain() {
        val chronicle = Chronicle()
        val theme = ThemeSpec.precision()
        val quotaCell = chronicle.cell("meter.quota", "72")

        val validDoc = buildTestDocument(chronicle) {
            addNode(
                PrimitiveElementNode(
                    id = NodeId("shell.main"),
                    tag = "main",
                    children = listOf(
                        PrimitiveElementNode(
                            id = NodeId("sec.named"),
                            tag = "section",
                            staticAttrs = mapOf("aria-labelledby" to "sec.named.h"),
                        ),
                        PrimitiveElementNode(
                            id = NodeId("sec.unnamed"),
                            tag = "section",
                        ),
                        PrimitiveElementNode(
                            id = NodeId("art.1"),
                            tag = "article",
                        ),
                        PrimitiveElementNode(
                            id = NodeId("aside.1"),
                            tag = "aside",
                            staticAttrs = mapOf("aria-label" to "Inspector"),
                        ),
                        PrimitiveElementNode(
                            id = NodeId("ul.1"),
                            tag = "ul",
                            children = listOf(PrimitiveElementNode(id = NodeId("li.1"), tag = "li")),
                        ),
                        PrimitiveElementNode(
                            id = NodeId("dl.1"),
                            tag = "dl",
                            children = listOf(
                                PrimitiveElementNode(id = NodeId("dt.1"), tag = "dt", text = constSignal("Key")),
                                PrimitiveElementNode(id = NodeId("dd.1"), tag = "dd", text = constSignal("Value")),
                            ),
                        ),
                        PrimitiveElementNode(
                            id = NodeId("tbl.1"),
                            tag = "table",
                            children = listOf(
                                PrimitiveElementNode(id = NodeId("cap.1"), tag = "caption", text = constSignal("Stats")),
                                PrimitiveElementNode(
                                    id = NodeId("thead.1"),
                                    tag = "thead",
                                    children = listOf(
                                        PrimitiveElementNode(
                                            id = NodeId("tr.1"),
                                            tag = "tr",
                                            children = listOf(
                                                PrimitiveElementNode(id = NodeId("th.col"), tag = "th", staticAttrs = mapOf("scope" to "col"), text = constSignal("Col")),
                                                PrimitiveElementNode(id = NodeId("th.row"), tag = "th", staticAttrs = mapOf("scope" to "row"), text = constSignal("Row")),
                                                PrimitiveElementNode(id = NodeId("td.1"), tag = "td", text = constSignal("42")),
                                            ),
                                        ),
                                    ),
                                ),
                            ),
                        ),
                        PrimitiveElementNode(
                            id = NodeId("meter.1"),
                            tag = "meter",
                            staticAttrs = mapOf("min" to "0", "max" to "100"),
                            dynamicAttrs = mapOf("value" to quotaCell),
                            accessibleLabel = "Quota",
                        ),
                        PrimitiveElementNode(
                            id = NodeId("pic.1"),
                            tag = "picture",
                            children = listOf(
                                PrimitiveElementNode(id = NodeId("pic.src"), tag = "source", staticAttrs = mapOf("srcset" to "/a.avif")),
                                PrimitiveElementNode(id = NodeId("pic.img"), tag = "img", staticAttrs = mapOf("src" to "/a.png", "alt" to "Architecture diagram")),
                            ),
                        ),
                    ),
                ),
            )
        }

        val evaluated = SemanticAuditor.evaluateTree(validDoc, chronicle)
        assertEquals("main", findNode(evaluated, "shell.main")?.role)
        assertEquals("region", findNode(evaluated, "sec.named")?.role)
        assertEquals("generic", findNode(evaluated, "sec.unnamed")?.role)
        assertEquals("article", findNode(evaluated, "art.1")?.role)
        assertEquals("complementary", findNode(evaluated, "aside.1")?.role)
        assertEquals("list", findNode(evaluated, "ul.1")?.role)
        assertEquals("listitem", findNode(evaluated, "li.1")?.role)
        assertEquals("list", findNode(evaluated, "dl.1")?.role)
        assertEquals("term", findNode(evaluated, "dt.1")?.role)
        assertEquals("definition", findNode(evaluated, "dd.1")?.role)
        assertEquals("table", findNode(evaluated, "tbl.1")?.role)
        assertEquals("caption", findNode(evaluated, "cap.1")?.role)
        assertEquals("rowgroup", findNode(evaluated, "thead.1")?.role)
        assertEquals("row", findNode(evaluated, "tr.1")?.role)
        assertEquals("columnheader", findNode(evaluated, "th.col")?.role)
        assertEquals("rowheader", findNode(evaluated, "th.row")?.role)
        assertEquals("cell", findNode(evaluated, "td.1")?.role)
        assertEquals("meter", findNode(evaluated, "meter.1")?.role)
        assertEquals("72", findNode(evaluated, "meter.1")?.valueText)
        assertEquals("group", findNode(evaluated, "pic.1")?.role)
        assertEquals("img", findNode(evaluated, "pic.img")?.role)
        assertEquals("Architecture diagram", findNode(evaluated, "pic.img")?.accessibleName)

        val validReport = SemanticAuditor.audit(validDoc, chronicle, theme)
        assertTrue(validReport.passed, "Expected valid structural tree to pass: ${validReport.violations}")

        // Invalid: duplicate <main>, <picture> missing <img>, and <picture> with missing alt on <img>
        val invalidDoc = buildTestDocument(chronicle) {
            addNode(PrimitiveElementNode(id = NodeId("main.1"), tag = "main"))
            addNode(PrimitiveElementNode(id = NodeId("main.2"), tag = "main"))
            addNode(
                PrimitiveElementNode(
                    id = NodeId("pic.no-img"),
                    tag = "picture",
                    children = listOf(
                        PrimitiveElementNode(id = NodeId("pic.no-img.src"), tag = "source", staticAttrs = mapOf("srcset" to "/a.avif")),
                    ),
                ),
            )
            addNode(
                PrimitiveElementNode(
                    id = NodeId("pic.bad-alt"),
                    tag = "picture",
                    children = listOf(
                        PrimitiveElementNode(id = NodeId("pic.bad-alt.img"), tag = "img", staticAttrs = mapOf("src" to "/a.png")),
                    ),
                ),
            )
        }
        val invalidReport = SemanticAuditor.audit(invalidDoc, chronicle, theme)
        assertFalse(invalidReport.passed)
        assertTrue(invalidReport.violations.any { it.ruleId == "a11y.single-main" })
        assertTrue(invalidReport.violations.any { it.ruleId == "primitive.img-alt" && it.nodeId == "pic.no-img" })
        assertTrue(invalidReport.violations.any { it.ruleId == "primitive.img-alt" && it.nodeId == "pic.bad-alt.img" })
    }

    @Test
    fun semanticAuditorTreatsOnSubmitOnCheckedChangeAndOnFilesSelectedAsInteractive() {
        val chronicle = Chronicle()
        val theme = ThemeSpec.synthesize()
        val contract = object : dev.blok.contract.BlokContract() {}

        val scope = TopologyScope(
            id = "doc.interactive-callbacks",
            theme = theme,
            contract = contract,
            title = constSignal("Interactive Callbacks"),
            themeMode = constSignal(ThemeMode.Dark),
        )
        scope.addNode(
            PrimitiveElementNode(
                id = NodeId("frm.unregistered"),
                tag = "form",
                accessibleLabel = "Unregistered form",
                onSubmit = { "submit" },
            ),
        )
        scope.addNode(
            PrimitiveElementNode(
                id = NodeId("chk.unregistered"),
                tag = "div",
                accessibleLabel = "Unregistered toggle",
                onCheckedChange = { "toggle:$it" },
            ),
        )
        scope.addNode(
            PrimitiveElementNode(
                id = NodeId("drop.unregistered"),
                tag = "div",
                accessibleLabel = "Unregistered drop",
                onFilesSelected = { "files:${it.size}" },
            ),
        )

        val report = SemanticAuditor.audit(scope.buildDocument(), chronicle, theme)
        assertFalse(report.passed, "Expected unregistered callback nodes to fail audit")
        val unregisteredNodeIds = report.violations
            .filter { it.ruleId == "contract.unregistered-interactive" }
            .map { it.nodeId }
            .toSet()
        assertEquals(
            setOf("frm.unregistered", "chk.unregistered", "drop.unregistered"),
            unregisteredNodeIds,
        )
    }

    @Test
    fun constantSignalsFoldThroughMapCombineCombineAllAndSubscribeBindingIsNoOp() {
        val chronicle = Chronicle()
        val constantText = "Deploy".asSignal
        val constantNum = 2.asSignal
        assertTrue(constantText.isConstant)
        assertTrue(constantNum.isConstant)

        val mappedConst = constantText.map { "$it Now" }
        assertTrue(mappedConst.isConstant)
        assertEquals("Deploy Now", mappedConst.currentUntracked())

        val combinedConst = combine(constantText, constantNum) { s, n -> "$s#$n" }
        assertTrue(combinedConst.isConstant)
        assertEquals("Deploy#2", combinedConst.currentUntracked())

        val combinedAllConst = combineAll(listOf("a".asSignal, "b".asSignal, "c".asSignal)) { it.joinToString("-") }
        assertTrue(combinedAllConst.isConstant)
        assertEquals("a-b-c", combinedAllConst.currentUntracked())

        val count = chronicle.cell("core.count", 1)
        val mixedCombine = combine(constantText, count) { prefix, n -> "$prefix:$n" }
        val mixedAll = combineAll(listOf(count.map { it.toString() }, constantText)) { it.joinToString("/") }
        assertFalse(mixedCombine.isConstant)
        assertFalse(mixedAll.isConstant)

        var constEvaluations = 0
        val constSub = chronicle.subscribeBinding("const.binding") {
            constEvaluations += 1
            mappedConst.value
        }
        assertEquals(1, constEvaluations)

        val reactiveObserved = mutableListOf<String>()
        val reactiveSub = chronicle.subscribeBinding("reactive.binding") {
            reactiveObserved.add("${mixedCombine.value}|${mixedAll.value}")
        }
        assertEquals(listOf("Deploy:1|1/Deploy"), reactiveObserved)

        assertTrue(chronicle.transact("bump") { count.set(2) } is TransactionOutcome.Committed)
        // Constant-only binding had zero tracked dependencies so must not re-fire on cell mutation
        assertEquals(1, constEvaluations)
        assertEquals(listOf("Deploy:1|1/Deploy", "Deploy:2|2/Deploy"), reactiveObserved)

        constSub.dispose()
        reactiveSub.dispose()
    }

    @Test
    fun covariantContractHandlesAndSurfaceTokensAndAutoSectionWorkCleanly() {
        val subHandle: ActionHandle<String> = object : BlokContract() {
            val save = action("save") { "save" }
        }.save
        val widened: ActionHandle<Any> = subHandle
        assertEquals("save", widened.intent())

        for (tone in SurfaceTone.entries) {
            val tokens = tone.cssTokens()
            assertTrue(tokens.bg.isNotBlank())
            assertTrue(tokens.fg.isNotBlank())
            assertTrue(tokens.fgSecondary.isNotBlank())
            assertTrue(tokens.accent.isNotBlank())
            assertTrue(tokens.border.isNotBlank())
            if (tone.usesPrimaryForSecondaryText()) {
                assertEquals(tokens.fg, tokens.fgSecondary)
            }
        }

        val chronicle = Chronicle()
        val theme = ThemeSpec.precision()
        val observed = mutableListOf<String>()
        val doc = buildTestDocument(chronicle) {
            autoSection("auto.root", "Root".asSignal) {
                observed.add("root:${(this as? HeadingSectionScope<*>)?.headingLevel?.rank}")
            }
            emitAtH2Section("at.h2", "Parent H2".asSignal) {
                autoSection("auto.child", "Child H3".asSignal) {
                    observed.add("child:${(this as? HeadingSectionScope<*>)?.headingLevel?.rank}")
                }
                val customResult = autoSection("auto.custom", "Custom H3".asSignal, tone = SurfaceTone.BrandSolid.asSignal) {
                    "custom-result"
                }
                assertEquals("custom-result", customResult)
            }
        }
        assertEquals(listOf("root:2", "child:3"), observed)
        val atH2 = doc.children[1] as PrimitiveElementNode
        val childH3Section = atH2.children[1] as PrimitiveElementNode
        assertEquals("h3", (childH3Section.children[0] as PrimitiveElementNode).tag)
        val report = SemanticAuditor.audit(doc, chronicle, theme)
        assertTrue(report.passed, "autoSection document should pass audit: ${report.violations}")
    }

    private fun buildTestDocument(
        chronicle: Chronicle,
        block: TopologyScope.() -> Unit,
    ): DocumentRootNode {
        val factory = object : IntentGuardFactory<String> {
            override val chronicle: Chronicle = chronicle
            override fun guardFor(nodeId: String, produceIntent: () -> String) =
                chronicle.computed("guard.$nodeId") {
                    SimulationVerdict.Allowed(predictedDeltas = emptyList(), summary = "ok") as SimulationVerdict
                }
        }
        val scope = TopologyScope(
            id = "doc.test",
            title = constSignal("Test Document"),
            themeMode = constSignal(ThemeMode.Dark),
            guardFactory = factory,
        )
        scope.block()
        return scope.buildDocument()
    }

    private fun findNode(
        node: dev.blok.spec.EvaluatedSemanticNode,
        id: String,
    ): dev.blok.spec.EvaluatedSemanticNode? {
        if (node.id == id) return node
        for (child in node.children) {
            val found = findNode(child, id)
            if (found != null) return found
        }
        return null
    }

    private fun srgbToOklch(srgb: Srgb): Oklch {
        fun toLinear(c: Double): Double =
            if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)

        val r = toLinear(srgb.r)
        val g = toLinear(srgb.g)
        val b = toLinear(srgb.b)

        val l = max(0.0, 0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b).pow(1.0 / 3.0)
        val m = max(0.0, 0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b).pow(1.0 / 3.0)
        val s = max(0.0, 0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b).pow(1.0 / 3.0)

        val okL = 0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s
        val okA = 1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s
        val okB = 0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s

        val okC = hypot(okA, okB)
        var okH = atan2(okB, okA) * 180.0 / PI
        if (okH < 0.0) okH += 360.0
        return Oklch(okL, okC, okH)
    }
}
