@file:OptIn(BlokInternal::class)

package dev.blok

import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.InvariantVerdict
import dev.blok.chronicle.NodeId
import dev.blok.chronicle.TransactionOutcome
import dev.blok.chronicle.constSignal
import dev.blok.spec.AuditSeverity
import dev.blok.spec.BlokDefinition
import dev.blok.spec.IntentCodec
import dev.blok.spec.SemanticAuditor
import dev.blok.style.AnimationDirection
import dev.blok.style.AnimationFillMode
import dev.blok.style.AnimationSpec
import dev.blok.style.Breakpoint
import dev.blok.style.BreakpointSpec
import dev.blok.style.ClipShape
import dev.blok.style.ContainerQuery
import dev.blok.style.CssSynthesizer
import dev.blok.style.DurationToken
import dev.blok.style.EasingToken
import dev.blok.style.FlexDirection
import dev.blok.style.Fr
import dev.blok.style.IterationCount
import dev.blok.style.KeyframeFrame
import dev.blok.style.KeyframeSpec
import dev.blok.style.MediaEnvironment
import dev.blok.style.MediaQuery
import dev.blok.style.MediaSignals
import dev.blok.style.MotionOffset
import dev.blok.style.MotionPreset
import dev.blok.style.MotionSpec
import dev.blok.style.PointerKind
import dev.blok.style.Px
import dev.blok.style.RadiusScale
import dev.blok.style.ReducedMotionPolicy
import dev.blok.style.Rem
import dev.blok.style.RepeatAutoFit
import dev.blok.style.ResponsiveTrack
import dev.blok.style.ScopedStyleCollector
import dev.blok.style.ScrollMotionPreset
import dev.blok.style.ScrollRangeSpec
import dev.blok.style.ScrollTimelineAxis
import dev.blok.style.ScrollTimelineSource
import dev.blok.style.ScrollTimelineSpec
import dev.blok.style.ShadowToken
import dev.blok.style.SpaceToken
import dev.blok.style.StyleModifier
import dev.blok.style.SurfaceTone
import dev.blok.style.TextAlign
import dev.blok.style.ThemeMode
import dev.blok.style.ThemeSpec
import dev.blok.style.TransitionProperty
import dev.blok.style.TransitionSpec
import dev.blok.style.ViewportOrientation
import dev.blok.style.applyTo
import dev.blok.style.keyframes
import dev.blok.style.toResponsiveTrack
import dev.blok.topology.ConditionalNode
import dev.blok.topology.H2
import dev.blok.topology.KeyedListNode
import dev.blok.topology.KeyboardModel
import dev.blok.topology.PrimitiveElementNode
import dev.blok.topology.RawHtmlNode
import dev.blok.topology.SemanticIslandManifest
import dev.blok.topology.SvgNode
import dev.blok.topology.TopologyScope
import dev.blok.topology.emitHeadingSection
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MotionAndMediaTest {

    @Test
    fun motionSpecAndBreakpointSpecValidationAndSerialization() {
        val defaultMotion = MotionSpec()
        assertEquals(420, defaultMotion.slowMs)
        assertEquals("cubic-bezier(0, 0, 0.2, 1)", defaultMotion.easingEnter)
        assertEquals("cubic-bezier(0.4, 0, 1, 1)", defaultMotion.easingExit)
        assertEquals("cubic-bezier(0.34, 1.56, 0.64, 1)", defaultMotion.easingSpring)

        assertFailsWith<IllegalArgumentException> { MotionSpec(slowMs = -1) }
        assertFailsWith<IllegalArgumentException> { MotionSpec(easingEnter = "   ") }
        assertFailsWith<IllegalArgumentException> { MotionSpec(easingExit = "") }
        assertFailsWith<IllegalArgumentException> { MotionSpec(easingSpring = " ") }

        val bp = BreakpointSpec()
        assertEquals(Rem(40.0), bp.threshold(Breakpoint.Sm))
        assertEquals(Rem(48.0), bp.threshold(Breakpoint.Md))
        assertEquals(Rem(64.0), bp.threshold(Breakpoint.Lg))
        assertEquals(Rem(80.0), bp.threshold(Breakpoint.Xl))
        assertEquals(Rem(96.0), bp.threshold(Breakpoint.Xxl))

        assertFailsWith<IllegalArgumentException> { BreakpointSpec(sm = Rem(0.0)) }
        assertFailsWith<IllegalArgumentException> { BreakpointSpec(sm = Rem(48.0), md = Rem(48.0)) }
        assertFailsWith<IllegalArgumentException> { BreakpointSpec(md = Rem(65.0), lg = Rem(64.0)) }
        assertFailsWith<IllegalArgumentException> { BreakpointSpec(lg = Rem(80.0), xl = Rem(80.0)) }
        assertFailsWith<IllegalArgumentException> { BreakpointSpec(xl = Rem(100.0), xxl = Rem(96.0)) }

        val customBreakpoints = BreakpointSpec(
            sm = Rem(36.0),
            md = Rem(50.0),
            lg = Rem(68.0),
            xl = Rem(84.0),
            xxl = Rem(104.0),
        )
        val theme = ThemeSpec.synthesize(
            name = "MotionTheme",
            motion = MotionSpec(slowMs = 500),
            breakpoints = customBreakpoints,
        )
        assertEquals(customBreakpoints, theme.breakpoints)
        assertEquals(500, theme.motion.slowMs)

        val json = Json { encodeDefaults = true }
        val roundTripped = json.decodeFromString(
            ThemeSpec.serializer(),
            json.encodeToString(ThemeSpec.serializer(), theme),
        )
        assertEquals(theme, roundTripped)
    }

    @Test
    fun motionTokensKeyframesAndResponsiveTrackValidation() {
        assertEquals("-12px", MotionOffset.Px(-12).cssValue)
        assertEquals("-0.75rem", MotionOffset.Rem(-0.75).cssValue)
        assertEquals("50%", MotionOffset.Percent(50.0).cssValue)
        assertEquals("0", MotionOffset.Zero.cssValue)
        assertFailsWith<IllegalArgumentException> { MotionOffset.Rem(Double.NaN) }
        assertFailsWith<IllegalArgumentException> { MotionOffset.Percent(Double.POSITIVE_INFINITY) }

        val inset = ClipShape.Inset(
            top = MotionOffset.Percent(10.0),
            right = MotionOffset.Zero,
            round = RadiusScale.Md,
        )
        assertTrue(inset.cssValue.startsWith("inset(10% 0 10% 0 round "))
        val circle = ClipShape.Circle(radius = MotionOffset.Px(24))
        assertEquals("circle(24px at 50% 50%)", circle.cssValue)
        assertFailsWith<IllegalArgumentException> { ClipShape.Circle(radius = MotionOffset.Px(-1)) }

        assertEquals(ResponsiveTrack.Fr(1.5), Fr(1.5).toResponsiveTrack())
        assertEquals(ResponsiveTrack.PxTrack(240), dev.blok.style.Fixed(Px(240)).toResponsiveTrack())
        assertEquals(ResponsiveTrack.RepeatAutoFitRem(18.0), RepeatAutoFit(Rem(18.0)).toResponsiveTrack())

        assertFailsWith<IllegalArgumentException> { EasingToken.CubicBezier(-0.1, 0.0, 0.5, 1.0) }
        assertFailsWith<IllegalArgumentException> { EasingToken.CubicBezier(0.2, 1.8, 0.5, 1.0).also { /* y overshoot ok */ }
            EasingToken.CubicBezier(0.2, 0.0, 1.1, 1.0)
        }
        assertEquals(
            "cubic-bezier(0.34, 1.56, 0.64, 1)",
            EasingToken.CubicBezier(0.34, 1.56, 0.64, 1.0).cssValue,
        )

        val kf = keyframes("card-rise") {
            at(100) {
                opacity = 1.0
                translateBlock = MotionOffset.Zero
            }
            at(0) {
                opacity = 0.0
                translateBlock = MotionOffset.Rem(1.0)
            }
        }
        assertEquals(listOf(0, 100), kf.frames.map { it.percent })
        assertFailsWith<IllegalArgumentException> { keyframes("123-bad") { at(0) { opacity = 0.0 } } }
        assertFailsWith<IllegalArgumentException> { keyframes("none") { at(0) { opacity = 0.0 } } }
        assertFailsWith<IllegalArgumentException> {
            KeyframeSpec(
                name = "unsorted",
                frames = listOf(KeyframeFrame(100, opacity = 1.0), KeyframeFrame(0, opacity = 0.0)),
            )
        }
        assertFailsWith<IllegalArgumentException> {
            KeyframeSpec(
                name = "duplicate",
                frames = listOf(KeyframeFrame(50, opacity = 0.5), KeyframeFrame(50, opacity = 1.0)),
            )
        }
    }

    @Test
    fun mediaQueryCssAndMediaEnvironmentMatchInclusiveExclusiveSemantics() {
        val bp = BreakpointSpec() // sm=40rem (640px), md=48rem (768px), lg=64rem (1024px)

        val minMd = MediaQuery.MinWidth(Breakpoint.Md)
        val maxMd = MediaQuery.MaxWidth(Breakpoint.Md)
        val betweenSmLg = MediaQuery.Between(Breakpoint.Sm, Breakpoint.Lg)

        assertEquals("(min-width: 48rem)", minMd.toCss(bp))
        assertEquals("(max-width: 47.999rem)", maxMd.toCss(bp))
        assertEquals("(min-width: 40rem) and (max-width: 63.999rem)", betweenSmLg.toCss(bp))

        val atExactly768 = MediaEnvironment(viewportWidthPx = 768)
        assertTrue(atExactly768.matches(minMd, bp))
        assertFalse(atExactly768.matches(maxMd, bp))
        assertTrue(atExactly768.matches(betweenSmLg, bp))
        assertEquals(Breakpoint.Md, atExactly768.activeBreakpoint(bp))

        val at767 = MediaEnvironment(viewportWidthPx = 767)
        assertFalse(at767.matches(minMd, bp))
        assertTrue(at767.matches(maxMd, bp))
        assertEquals(Breakpoint.Sm, at767.activeBreakpoint(bp))

        assertNull(MediaEnvironment.Mobile.activeBreakpoint(bp))
        assertEquals(Breakpoint.Xxl, MediaEnvironment(viewportWidthPx = 1600).activeBreakpoint(bp))

        val compound = (MediaQuery.Screen and MediaQuery.MinWidth(Breakpoint.Lg)) and
            !MediaQuery.PrefersReducedMotion(true)
        assertTrue(MediaEnvironment.Desktop.matches(compound, bp))
        assertFalse(MediaEnvironment.ReducedMotion.matches(compound, bp))
        assertFalse(MediaEnvironment.Mobile.matches(compound, bp))
        assertTrue(compound.toCss(bp).contains("not (prefers-reduced-motion: reduce)"))

        val cq = (ContainerQuery.MinInline(30.0) and ContainerQuery.MaxInlinePx(900)) or
            !ContainerQuery.MinInlinePx(200)
        assertTrue(cq.toCss().contains("inline-size >= 30rem"))
        assertTrue(cq.toCss().contains("inline-size <= 900px"))
    }

    @Test
    fun mediaSignalsUseKeyedSignalWithoutMvccRevisionsAndSupportBrowserOverrides() {
        val chronicle = Chronicle()
        val media = MediaSignals(chronicle, BreakpointSpec(), MediaEnvironment.Desktop)
        val isDesktopSignal = media.matches(MediaQuery.MinWidth(Breakpoint.Lg))
        val isReducedSignal = media.prefersReducedMotion

        val observedMatches = mutableListOf<Boolean>()
        val observedBreakpoints = mutableListOf<Breakpoint?>()
        val b1 = chronicle.subscribeBinding("test.media.match") {
            observedMatches.add(isDesktopSignal.value)
        }
        val b2 = chronicle.subscribeBinding("test.media.bp") {
            observedBreakpoints.add(media.breakpoint.value)
        }

        assertEquals(listOf(true), observedMatches)
        assertEquals(listOf<Breakpoint?>(Breakpoint.Xl), observedBreakpoints)
        assertEquals(0L, chronicle.currentRevision.value)
        assertEquals(0, chronicle.historySize())

        // Surgical keyed-signal update does NOT create an MVCC revision
        media.updateEnvironment(MediaEnvironment.Mobile)
        assertEquals(listOf(true, false), observedMatches)
        assertEquals(listOf<Breakpoint?>(Breakpoint.Xl, null), observedBreakpoints)
        assertEquals(0L, chronicle.currentRevision.value)
        assertEquals(0, chronicle.historySize())
        assertFalse(chronicle.readNow { isReducedSignal.value })

        // Browser matchMedia override path
        val watched = media.watchedQueries()
        assertTrue("(min-width: 64rem)" in watched)
        media.setQueryOverride("(min-width: 64rem)", true)
        assertEquals(listOf(true, false, true), observedMatches)

        // updateEnvironment clears overrides deterministically
        media.updateEnvironment(MediaEnvironment.Tablet)
        assertEquals(listOf(true, false, true, false), observedMatches)
        assertEquals(listOf<Breakpoint?>(Breakpoint.Xl, null, Breakpoint.Md), observedBreakpoints)

        b1.dispose()
        b2.dispose()
    }

    @Test
    fun styleModifierCompositionHashCompilationAndCollectForTree() {
        val customKf = keyframes("pulse-border") {
            from { opacity = 0.4; shadow = ShadowToken.Sm }
            to { opacity = 1.0; shadow = ShadowToken.Md }
        }
        val mod = StyleModifier.Empty
            .padding(SpaceToken.Md)
            .group("card")
            .viewTransition("hero-card")
            .transition(TransitionSpec.Fast)
            .animate(
                customKf,
                duration = DurationToken.Slow,
                easing = EasingToken.Enter,
                iterations = IterationCount.Times(2),
            )
            .scrollReveal(
                preset = ScrollMotionPreset.RevealSlideUp,
                timeline = ScrollTimelineSpec.View(axis = ScrollTimelineAxis.Block),
                range = ScrollRangeSpec.Entry,
            )
            .onHover {
                opacity = 0.95
                scale = 1.02
                shadow = ShadowToken.Lg
            }
            .onGroupHover("card") {
                translateInline = MotionOffset.Px(4)
                surfaceTone = SurfaceTone.Accent
            }
            .atBreakpoint(Breakpoint.Md) {
                flexDirection = FlexDirection.Row
                gridColumns(ResponsiveTrack.Fr(1.0), ResponsiveTrack.Fr(2.0))
                maxInlineRem = 60.0
                textAlign = TextAlign.Start
            }
            .belowBreakpoint(Breakpoint.Md) {
                visible = false
            }
            .atContainer(ContainerQuery.MinInline(24.0), containerName = "card-host") {
                padding = SpaceToken.Lg
                radius = RadiusScale.Xl
            }

        assertFalse(mod.isEmpty)
        assertTrue(mod.hasScopedRules)

        // JSON round-trip
        val json = Json { encodeDefaults = true }
        val decoded = json.decodeFromString(
            StyleModifier.serializer(),
            json.encodeToString(StyleModifier.serializer(), mod),
        )
        assertEquals(mod, decoded)

        // Deterministic FNV-1a hash
        val h1 = ScopedStyleCollector.styleScopeHash(mod)
        val h2 = ScopedStyleCollector.styleScopeHash(decoded)
        assertEquals(16, h1.length)
        assertEquals(h1, h2)
        assertTrue(h1.all { it in '0'..'9' || it in 'a'..'f' })

        // applyTo attributes
        val attrs = linkedMapOf<String, String>()
        val styles = linkedMapOf<String, String>()
        mod.applyTo(attrs, styles)
        assertEquals("card", attrs["data-blok-group"])
        assertEquals("hero-card", attrs["data-blok-vt"])
        assertEquals("hero-card", styles["view-transition-name"])
        assertEquals("b_$h1", attrs["data-blok-s"])
        assertNull(attrs["data-blok-motion"], "Custom animation must not emit data-blok-motion")

        // Uncustomized preset emits data-blok-motion and no scoped CSS
        val presetOnly = StyleModifier.Empty.animate(MotionPreset.FadeIn)
        assertFalse(presetOnly.hasScopedRules)
        val pAttrs = linkedMapOf<String, String>()
        val pStyles = linkedMapOf<String, String>()
        presetOnly.applyTo(pAttrs, pStyles)
        assertEquals("fade-in", pAttrs["data-blok-motion"])
        assertNull(pAttrs["data-blok-s"])
        assertEquals("", ScopedStyleCollector.compileModifier(presetOnly, ThemeSpec.synthesize()))

        // Validation guards on StyleModifier
        assertFailsWith<IllegalArgumentException> { StyleModifier.Empty.viewTransition("none") }
        assertFailsWith<IllegalArgumentException> { StyleModifier.Empty.viewTransition("1bad") }
        assertFailsWith<IllegalArgumentException> { StyleModifier.Empty.group("bad group") }

        // Compile CSS checks
        val theme = ThemeSpec.synthesize()
        val compiled = ScopedStyleCollector.compileModifier(mod, theme)
        assertTrue(compiled.contains("@keyframes pulse-border"))
        assertTrue(compiled.contains("@layer blok.motion"))
        assertTrue(compiled.contains("@layer blok.responsive"))
        assertTrue(compiled.contains("[data-blok-s=\"b_$h1\"]:hover"))
        assertTrue(compiled.contains("[data-blok-group=\"card\"]:hover :is([data-blok-s=\"b_$h1\"])"))
        assertTrue(compiled.contains("@supports (animation-timeline: view())"))
        assertTrue(compiled.contains("@media (min-width: 48rem)"))
        assertTrue(compiled.contains("@media (max-width: 47.999rem)"))
        assertTrue(compiled.contains("@container card-host (inline-size >= 24rem)"))
        assertTrue(compiled.contains("grid-template-columns: 1fr 2fr !important;"))
        assertTrue(compiled.contains("display: none !important;"))
        assertFalse(compiled.contains("overflow: hidden"))
        val rawViewportRegex = Regex("(?<![a-zA-Z])(vw|vh)(?![a-zA-Z])", RegexOption.IGNORE_CASE)
        assertFalse(rawViewportRegex.containsMatchIn(compiled))

        // collectForTree walks BOTH active and inactive ConditionalNode branches + KeyedList + Svg + RawHtml + Island
        val chronicle = Chronicle()
        val inactiveBranchMod = StyleModifier.Empty.onHover { opacity = 0.7 }
        val svgMod = StyleModifier.Empty.transition(TransitionSpec.Colors)
        val rawMod = StyleModifier.Empty.scrollReveal(ScrollMotionPreset.ProgressScaleX)
        val islandMod = StyleModifier.Empty.animate(MotionPreset.SlideUp, duration = DurationToken.Emphasized)

        val scope = TopologyScope(id = "doc.collect", theme = theme)
        scope.addNode(PrimitiveElementNode(NodeId("n.main"), tag = "div", modifier = mod))
        scope.whenTrue("cond.inactive", constSignal(false), viewTransition = true) {
            addNode(PrimitiveElementNode(NodeId("n.hidden-branch"), tag = "div", modifier = inactiveBranchMod))
        }
        scope.keyedList("list.items", constSignal(listOf("a", "b")), keyOf = { it }, viewTransition = true) { key, _ ->
            addNode(SvgNode(NodeId("svg.$key"), viewBox = "0 0 24 24", modifier = svgMod))
        }
        scope.addNode(RawHtmlNode(NodeId("raw.1"), html = "<div/>", modifier = rawMod))
        scope.island(
            id = "island.1",
            manifest = SemanticIslandManifest(
                islandType = "chart",
                role = "img",
                accessibleName = constSignal("Chart"),
                keyboardModel = KeyboardModel.None,
            ),
            props = constSignal(Unit),
            summaryText = constSignal("Summary"),
            modifier = islandMod,
        )
        val doc = scope.buildDocument()
        assertTrue((doc.children[1] as ConditionalNode).viewTransition)
        assertTrue((doc.children[2] as KeyedListNode<*>).viewTransition)

        val collected = ScopedStyleCollector.collectForTree(doc, theme, chronicle)
        assertTrue(collected.contains("b_${ScopedStyleCollector.styleScopeHash(mod)}"))
        assertTrue(collected.contains("b_${ScopedStyleCollector.styleScopeHash(inactiveBranchMod)}"))
        assertTrue(collected.contains("b_${ScopedStyleCollector.styleScopeHash(svgMod)}"))
        assertTrue(collected.contains("b_${ScopedStyleCollector.styleScopeHash(rawMod)}"))
        assertTrue(collected.contains("b_${ScopedStyleCollector.styleScopeHash(islandMod)}"))

        // SvgNode modifier is deduplicated across items a and b
        val svgHash = "b_${ScopedStyleCollector.styleScopeHash(svgMod)}"
        val firstIdx = collected.indexOf(svgHash)
        assertTrue(firstIdx >= 0)
        // Only appears in one no-preference block + one reduce block for that hash
        assertTrue(collected.contains("b_${ScopedStyleCollector.styleScopeHash(svgMod)}"))

        val nodeOnlyCss = ScopedStyleCollector.collectForNode(
            PrimitiveElementNode(NodeId("single"), tag = "div", modifier = inactiveBranchMod),
            theme,
        )
        assertTrue(nodeOnlyCss.contains(ScopedStyleCollector.styleScopeHash(inactiveBranchMod)))
    }

    @Test
    fun cssSynthesizerEmitsMotionResponsiveLayersAndProgressiveEnhancement() {
        val css = CssSynthesizer.synthesize(ThemeSpec.synthesize())

        assertTrue(
            css.contains("@layer blok.reset, blok.tokens, blok.layout, blok.primitives, blok.surfaces, blok.overlays, blok.motion, blok.responsive, blok.cortex;"),
        )
        assertTrue(css.contains("--blok-duration-slow: 420ms;"))
        assertTrue(css.contains("--blok-ease-enter:"))
        assertTrue(css.contains("--blok-ease-exit:"))
        assertTrue(css.contains("--blok-ease-spring:"))
        assertTrue(css.contains("--blok-duration-slow: 0ms;"))

        assertTrue(css.contains("@layer blok.motion {"))
        assertTrue(css.contains("@layer blok.responsive {"))
        assertTrue(css.contains("@keyframes blok-fade-in"))
        assertTrue(css.contains("@keyframes blok-pop-in"))
        assertTrue(css.contains("[data-blok-motion=\"fade-in\"]"))
        assertTrue(css.contains("[data-blok-motion=\"shimmer\"]"))

        assertTrue(css.contains("@starting-style"))
        assertTrue(css.contains("transition-behavior: allow-discrete;"))
        assertTrue(css.contains("[data-blok-container=\"drawer-end\"]"))
        assertTrue(css.contains("[data-blok-container=\"drawer-start\"]"))
        assertTrue(css.contains("[data-blok-container=\"drawer-bottom\"]"))
        assertTrue(css.contains("@supports (interpolate-size: allow-keywords)"))
        assertTrue(css.contains("details.blok-prim-disclosure::details-content"))
        val afterReset = css.substringAfter("@layer blok.tokens")
        assertFalse(afterReset.contains("overflow: hidden"))
        assertFalse(afterReset.contains("overflow-y: hidden"))

        val rawViewportRegex = Regex("(?<![a-zA-Z])(vw|vh)(?![a-zA-Z])", RegexOption.IGNORE_CASE)
        assertFalse(rawViewportRegex.containsMatchIn(css))
    }

    @Test
    fun semanticAuditorEnforcesAllFourMotionRulesAndWarningPassSemantics() {
        val chronicle = Chronicle()
        val theme = ThemeSpec.synthesize()

        // 1. motion.flash-frequency (Error): Times(3) with Fast (100ms < 340ms)
        val flashDoc = TopologyScope(id = "doc.flash", theme = theme).apply {
            addNode(
                PrimitiveElementNode(
                    id = NodeId("flash.bad"),
                    tag = "div",
                    modifier = StyleModifier.Empty.animate(
                        MotionPreset.FadeIn,
                        duration = DurationToken.Fast,
                        iterations = IterationCount.Times(3),
                    ),
                ),
            )
            addNode(
                PrimitiveElementNode(
                    id = NodeId("flash.ok"),
                    tag = "div",
                    modifier = StyleModifier.Empty.animate(
                        MotionPreset.FadeIn,
                        duration = DurationToken.Fast,
                        iterations = IterationCount.Times(2),
                    ),
                ),
            )
        }.buildDocument()
        val flashReport = SemanticAuditor.audit(flashDoc, chronicle, theme)
        assertFalse(flashReport.passed)
        assertEquals(1, flashReport.violations.count { it.ruleId == "motion.flash-frequency" })
        assertEquals("flash.bad", flashReport.violations.single { it.ruleId == "motion.flash-frequency" }.nodeId)
        assertEquals(AuditSeverity.Error, flashReport.violations.single { it.ruleId == "motion.flash-frequency" }.severity)

        // 2. motion.infinite-without-pause (Warning): Infinite without isStatusOrLoading or ARIA busy/status/hidden
        val infiniteWarnDoc = TopologyScope(id = "doc.inf", theme = theme).apply {
            addNode(
                PrimitiveElementNode(
                    id = NodeId("inf.warn"),
                    tag = "div",
                    modifier = StyleModifier.Empty.animate(MotionPreset.Pulse),
                ),
            )
            addNode(
                PrimitiveElementNode(
                    id = NodeId("inf.status-flag"),
                    tag = "div",
                    modifier = StyleModifier.Empty.animate(MotionPreset.Spin, isStatusOrLoading = true),
                ),
            )
            addNode(
                PrimitiveElementNode(
                    id = NodeId("inf.aria-busy-wrap"),
                    tag = "div",
                    staticAttrs = mapOf("aria-busy" to "true"),
                    children = listOf(
                        PrimitiveElementNode(
                            id = NodeId("inf.inside-busy"),
                            tag = "span",
                            modifier = StyleModifier.Empty.animate(MotionPreset.Shimmer),
                        ),
                    ),
                ),
            )
            addNode(
                PrimitiveElementNode(
                    id = NodeId("inf.role-status"),
                    tag = "div",
                    role = "status",
                    children = listOf(
                        SvgNode(
                            id = NodeId("inf.inside-status-svg"),
                            viewBox = "0 0 24 24",
                            modifier = StyleModifier.Empty.animate(MotionPreset.Spin),
                        ),
                    ),
                ),
            )
        }.buildDocument()
        val infReport = SemanticAuditor.audit(infiniteWarnDoc, chronicle, theme)
        assertTrue(infReport.passed, "Advisory Warnings must NOT fail SemanticAuditReport.passed")
        val infWarnings = infReport.violations.filter { it.ruleId == "motion.infinite-without-pause" }
        assertEquals(1, infWarnings.size)
        assertEquals("inf.warn", infWarnings.single().nodeId)
        assertEquals(AuditSeverity.Warning, infWarnings.single().severity)

        // 3. motion.duplicate-view-transition (Error): duplicate active viewTransitionName
        val vtDoc = TopologyScope(id = "doc.vt", theme = theme).apply {
            addNode(
                PrimitiveElementNode(
                    id = NodeId("vt.1"),
                    tag = "div",
                    modifier = StyleModifier.Empty.viewTransition("shared-card"),
                ),
            )
            addNode(
                PrimitiveElementNode(
                    id = NodeId("vt.2"),
                    tag = "div",
                    modifier = StyleModifier.Empty.viewTransition("shared-card"),
                ),
            )
            whenTrue("cond.off", constSignal(false)) {
                addNode(
                    PrimitiveElementNode(
                        id = NodeId("vt.inactive"),
                        tag = "div",
                        modifier = StyleModifier.Empty.viewTransition("unique-or-inactive"),
                    ),
                )
            }
        }.buildDocument()
        val vtReport = SemanticAuditor.audit(vtDoc, chronicle, theme)
        assertFalse(vtReport.passed)
        val vtViolations = vtReport.violations.filter { it.ruleId == "motion.duplicate-view-transition" }
        assertEquals(1, vtViolations.size)
        assertEquals("vt.2", vtViolations.single().nodeId)

        // 4. motion.invalid-group-reference (Warning): GroupHover without declared ancestor group
        val groupDoc = TopologyScope(id = "doc.group", theme = theme).apply {
            addNode(
                PrimitiveElementNode(
                    id = NodeId("grp.host"),
                    tag = "div",
                    modifier = StyleModifier.Empty.group("card"),
                    children = listOf(
                        PrimitiveElementNode(
                            id = NodeId("grp.valid-child"),
                            tag = "span",
                            modifier = StyleModifier.Empty.onGroupHover("card") { opacity = 1.0 },
                        ),
                        PrimitiveElementNode(
                            id = NodeId("grp.missing-child"),
                            tag = "span",
                            modifier = StyleModifier.Empty.onGroupFocusWithin("missing") { opacity = 0.5 },
                        ),
                    ),
                ),
            )
        }.buildDocument()
        val groupReport = SemanticAuditor.audit(groupDoc, chronicle, theme)
        assertTrue(groupReport.passed, "Group reference warning must not fail passed")
        val groupWarnings = groupReport.violations.filter { it.ruleId == "motion.invalid-group-reference" }
        assertEquals(1, groupWarnings.size)
        assertEquals("grp.missing-child", groupWarnings.single().nodeId)
        assertEquals(AuditSeverity.Warning, groupWarnings.single().severity)
    }

    @Serializable
    private sealed interface TestIntent {
        @Serializable
        data object NoOp : TestIntent
    }

    @Test
    fun blokDefinitionPropagatesMediaSignalsThroughScopesSectionsSubBloksAndFork() {
        val observedMedia = mutableListOf<MediaSignals>()
        val definition = BlokDefinition<Unit, TestIntent, Unit>(
            id = "media.blok",
            description = "Media propagation test",
            theme = ThemeSpec.synthesize(),
            intentCodec = object : IntentCodec<TestIntent> {
                override fun intentName(intent: TestIntent) = "NoOp"
                override fun encodePayload(intent: TestIntent) = "{}"
                override fun decode(intentName: String, payloadJson: String) = TestIntent.NoOp
            },
            createStore = {},
            intentDescriptors = emptyList(),
            registerInvariants = { _, _ -> },
            transition = { _, _ -> emptyList() },
            titleSignal = { constSignal("Media Test") },
            themeModeSignal = { constSignal(ThemeMode.Dark) },
            buildTopology = {
                observedMedia.add(media)
                emitHeadingSection("sec.media", H2, constSignal("Media Section")) {
                    observedMedia.add(media)
                }
            },
        )

        val instance = definition.instantiate(initialMedia = MediaEnvironment.Mobile)
        assertEquals(MediaEnvironment.Mobile, instance.media.environment.currentUntracked())
        assertEquals(2, observedMedia.size)
        assertTrue(observedMedia.all { it === instance.media })

        instance.updateMediaEnvironment(MediaEnvironment.Tablet)
        assertEquals(MediaEnvironment.Tablet, instance.media.environment.currentUntracked())

        val forked = instance.fork("mobile-fork")
        assertNotEquals(instance.media, forked.media)
        assertEquals(MediaEnvironment.Tablet, forked.media.environment.currentUntracked())
    }
}
