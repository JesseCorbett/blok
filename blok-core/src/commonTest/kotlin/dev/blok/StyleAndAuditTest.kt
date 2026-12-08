@file:OptIn(BlokInternal::class)

package dev.blok

import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.SimulationVerdict
import dev.blok.chronicle.constSignal
import dev.blok.spec.SemanticAuditor
import dev.blok.style.CssSynthesizer
import dev.blok.style.Oklch
import dev.blok.style.Srgb
import dev.blok.style.TargetDensity
import dev.blok.style.ThemeMode
import dev.blok.style.ThemeSpec
import dev.blok.style.Tone
import dev.blok.chronicle.NodeId
import dev.blok.topology.DocumentRootNode
import dev.blok.topology.IntentGuardFactory
import dev.blok.topology.PrimitiveElementNode
import dev.blok.topology.TopologyScope
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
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
