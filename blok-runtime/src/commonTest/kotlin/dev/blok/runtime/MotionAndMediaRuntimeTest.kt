@file:OptIn(BlokInternal::class)

package dev.blok.runtime

import dev.blok.BlokInternal
import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.NodeId
import dev.blok.chronicle.constSignal
import dev.blok.chronicle.map
import dev.blok.contract.ActionHandle
import dev.blok.contract.BlokContract
import dev.blok.contract.ProjectionId
import dev.blok.runtime.ssr.HtmlRenderer
import dev.blok.spec.AutoIntentCodec
import dev.blok.spec.BlokDefinition
import dev.blok.spec.IntentDescriptor
import dev.blok.spec.SemanticAuditor
import dev.blok.style.Breakpoint
import dev.blok.style.MediaEnvironment
import dev.blok.style.MediaQuery
import dev.blok.style.MotionPreset
import dev.blok.style.PointerKind
import dev.blok.style.ScopedStyleCollector
import dev.blok.style.SpaceToken
import dev.blok.style.StyleModifier
import dev.blok.style.SurfaceTone
import dev.blok.style.ThemeMode
import dev.blok.style.ThemeSpec
import dev.blok.style.TransitionSpec
import dev.blok.style.ViewportOrientation
import dev.blok.style.applyTo
import dev.blok.topology.ConditionalNode
import dev.blok.topology.IslandIsolation
import dev.blok.topology.KeyboardModel
import dev.blok.topology.PrimitiveElementNode
import dev.blok.topology.RawHtmlBinding
import dev.blok.topology.RawHtmlNode
import dev.blok.topology.SemanticIslandManifest
import dev.blok.topology.SemanticIslandNode
import dev.blok.topology.SvgNode
import dev.blok.topology.SvgShapeNode
import kotlinx.serialization.Serializable
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@Serializable
private sealed interface MotionMediaIntent {
    @Serializable
    data object TogglePanel : MotionMediaIntent
}

private class MotionMediaStore(val chronicle: Chronicle) {
    val showPanel = chronicle.cell("mm.showPanel", false, label = "ShowPanel")
    val title = chronicle.cell("mm.title", "Motion & Media Test", label = "Title")
    val themeMode = chronicle.cell("mm.theme", ThemeMode.Dark, label = "Theme")
}

private class MotionMediaContract : BlokContract() {
    val toggle: ActionHandle<MotionMediaIntent> = action("act.toggle") { MotionMediaIntent.TogglePanel }
}

private fun createMotionMediaDefinition(): BlokDefinition<MotionMediaStore, MotionMediaIntent, Unit> {
    val theme = ThemeSpec.synthesize()
    return BlokDefinition(
        id = "blok.motion.media.runtime.test",
        description = "Tests SSR scoped CSS, Shadow DOM embed scoped CSS, live MediaSignals, and SemanticAuditor",
        theme = theme,
        intentCodec = AutoIntentCodec(MotionMediaIntent.serializer()),
        createStore = { MotionMediaStore(it) },
        intentDescriptors = listOf(
            IntentDescriptor("TogglePanel", "Toggle optional panel") { listOf(MotionMediaIntent.TogglePanel) },
        ),
        registerInvariants = { _, _ -> },
        transition = { store, intent ->
            when (intent) {
                MotionMediaIntent.TogglePanel -> store.showPanel.update { !it }
            }
            emptyList()
        },
        titleSignal = { it.title },
        themeModeSignal = { it.themeMode },
        contractFactory = { MotionMediaContract() },
        defaultProjection = ProjectionId.Desktop,
        projections = mapOf(
            ProjectionId.Desktop to { store ->
                val c = contract as MotionMediaContract
                val groupMod = StyleModifier.Empty.group("cardGroup")
                val cardMod = StyleModifier.Empty
                    .transition(TransitionSpec.Standard)
                    .onHover { scale = 1.02 }
                    .belowBreakpoint(Breakpoint.Md) { padding = SpaceToken.Sm }
                val cardAttrs = linkedMapOf("type" to "button")
                val cardStyles = linkedMapOf<String, String>()
                cardMod.applyTo(cardAttrs, cardStyles)

                val mediaText = media.environment.map("mm.viewportSummary") { env ->
                    val bp = env.activeBreakpoint(theme.breakpoints)?.name ?: "Xs"
                    "bp=$bp;reduced=${env.prefersReducedMotion};scheme=${env.prefersColorScheme.name}"
                }

                val iconMod = StyleModifier.Empty
                    .animate(MotionPreset.Spin, isStatusOrLoading = true)
                    .onGroupHover("cardGroup") { opacity = 0.9 }

                addNode(
                    PrimitiveElementNode(
                        id = NodeId("mm.group"),
                        tag = "div",
                        classes = listOf("blok-stack"),
                        modifier = groupMod,
                        children = listOf(
                            PrimitiveElementNode(
                                id = NodeId("mm.toggle"),
                                tag = "button",
                                role = "button",
                                classes = listOf("blok-prim-button"),
                                staticAttrs = cardAttrs,
                                inlineStyles = cardStyles,
                                text = mediaText,
                                accessibleLabel = "Toggle motion panel",
                                boundHandleId = c.toggle.id,
                                modifier = cardMod,
                                onClick = { c.toggle.intent() },
                            ),
                            SvgNode(
                                id = NodeId("mm.svg"),
                                viewBox = "0 0 24 24",
                                accessibleLabel = "Spinner icon",
                                modifier = iconMod,
                                shapes = listOf(
                                    SvgShapeNode(
                                        tag = "circle",
                                        staticAttrs = mapOf("cx" to "12", "cy" to "12", "r" to "10"),
                                    ),
                                ),
                            ),
                        ),
                    ),
                )
                recordBoundHandle(c.toggle.id, NodeId("mm.toggle"))

                val inactiveBranchMod = StyleModifier.Empty
                    .viewTransition("detailPanel")
                    .animate(MotionPreset.SlideUp)
                    .atBreakpoint(Breakpoint.Lg) { gap = SpaceToken.Lg }
                addNode(
                    ConditionalNode(
                        id = NodeId("mm.panel"),
                        condition = store.showPanel,
                        viewTransition = true,
                        content = listOf(
                            PrimitiveElementNode(
                                id = NodeId("mm.panel.body"),
                                tag = "p",
                                text = constSignal("Panel body"),
                                modifier = inactiveBranchMod,
                            ),
                        ),
                    ),
                )

                val rawMod = StyleModifier.Empty.atMedia(MediaQuery.PrefersReducedMotion(true)) {
                    opacity = 0.85
                }
                addNode(
                    RawHtmlNode(
                        id = NodeId("mm.raw"),
                        html = "<span data-blok-slot=\"status\">Ready</span>",
                        modifier = rawMod,
                        bindings = listOf(RawHtmlBinding.TextBinding("status", constSignal("Ready"))),
                    ),
                )

                val islandMod = StyleModifier.Empty.onFocusVisible { surfaceTone = SurfaceTone.Surface2 }
                addNode(
                    SemanticIslandNode(
                        id = NodeId("mm.island"),
                        manifest = SemanticIslandManifest(
                            islandType = "telemetry",
                            role = "region",
                            accessibleName = constSignal("Telemetry Island"),
                            keyboardModel = KeyboardModel.None,
                        ),
                        props = store.showPanel,
                        summaryText = constSignal("Telemetry ready"),
                        modifier = islandMod,
                        isolation = IslandIsolation.Shadow,
                    ),
                )
            },
        ),
    )
}

private fun createPlainDefinition(): BlokDefinition<MotionMediaStore, MotionMediaIntent, Unit> {
    val theme = ThemeSpec.synthesize()
    return BlokDefinition(
        id = "blok.plain.runtime.test",
        description = "No scoped CSS rules",
        theme = theme,
        intentCodec = AutoIntentCodec(MotionMediaIntent.serializer()),
        createStore = { MotionMediaStore(it) },
        intentDescriptors = listOf(
            IntentDescriptor("TogglePanel", "Toggle optional panel") { listOf(MotionMediaIntent.TogglePanel) },
        ),
        registerInvariants = { _, _ -> },
        transition = { _, _ -> emptyList() },
        titleSignal = { it.title },
        themeModeSignal = { it.themeMode },
        contractFactory = { MotionMediaContract() },
        defaultProjection = ProjectionId.Desktop,
        projections = mapOf(
            ProjectionId.Desktop to { _ ->
                val c = contract as MotionMediaContract
                addNode(
                    PrimitiveElementNode(
                        id = NodeId("plain.toggle"),
                        tag = "button",
                        role = "button",
                        staticAttrs = mapOf("type" to "button"),
                        text = constSignal("Plain toggle"),
                        accessibleLabel = "Plain toggle",
                        boundHandleId = c.toggle.id,
                        onClick = { c.toggle.intent() },
                    ),
                )
                recordBoundHandle(c.toggle.id, NodeId("plain.toggle"))
            },
        ),
    )
}

class MotionAndMediaRuntimeTest {

    @Test
    fun renderDocumentEmitsScopedCssRightAfterSynthesizedCssAndCoversInactiveBranches() {
        val session = BlokSession(createMotionMediaDefinition())
        val html = HtmlRenderer.renderDocument(session, includeSnapshotScript = false)

        val synthCloseIdx = html.indexOf("<style id=\"blok-synthesized-css\">")
        val scopedIdx = html.indexOf("<style id=\"blok-scoped-css\">")
        assertTrue(synthCloseIdx >= 0, "Expected #blok-synthesized-css in SSR HTML")
        assertTrue(scopedIdx > synthCloseIdx, "Expected #blok-scoped-css right after #blok-synthesized-css")
        assertTrue(html.contains("</style><style id=\"blok-scoped-css\">"))

        val cardMod = StyleModifier.Empty
            .transition(TransitionSpec.Standard)
            .onHover { scale = 1.02 }
            .belowBreakpoint(Breakpoint.Md) { padding = SpaceToken.Sm }
        val inactiveBranchMod = StyleModifier.Empty
            .viewTransition("detailPanel")
            .animate(MotionPreset.SlideUp)
            .atBreakpoint(Breakpoint.Lg) { gap = SpaceToken.Lg }

        val cardHash = ScopedStyleCollector.styleScopeHash(cardMod)
        val inactiveHash = ScopedStyleCollector.styleScopeHash(inactiveBranchMod)
        assertTrue(html.contains("data-blok-s=\"b_$cardHash\""), "Expected data-blok-s on button")
        assertTrue(html.contains("[data-blok-s=\"b_$cardHash\"]"), "Expected scoped rule for button")
        assertTrue(html.contains("[data-blok-s=\"b_$inactiveHash\"]"), "Expected scoped rule for inactive ConditionalNode branch")
        assertTrue(html.contains("data-blok-group=\"cardGroup\""), "Expected data-blok-group attribute")
        assertTrue(html.contains("data-blok-motion=\"spin\""), "Expected data-blok-motion on SvgNode")
        assertTrue(html.contains("data-blok-s=\"b_${ScopedStyleCollector.styleScopeHash(StyleModifier.Empty.atMedia(MediaQuery.PrefersReducedMotion(true)) { opacity = 0.85 })}\""))
        assertTrue(html.contains("data-blok-s=\"b_${ScopedStyleCollector.styleScopeHash(StyleModifier.Empty.onFocusVisible { surfaceTone = SurfaceTone.Surface2 })}\""))
    }

    @Test
    fun renderDocumentOmitsScopedCssWhenNoScopedRulesExist() {
        val session = BlokSession(createPlainDefinition())
        val html = HtmlRenderer.renderDocument(session, includeSnapshotScript = false)
        assertTrue(html.contains("<style id=\"blok-synthesized-css\">"))
        assertFalse(html.contains("id=\"blok-scoped-css\""))
    }

    @Test
    fun renderEmbedIncludesScopedCssInsideDeclarativeShadowDomStyleBlock() {
        val session = BlokSession(createMotionMediaDefinition())
        val embed = HtmlRenderer.renderEmbed(session, tagName = "motion-widget", includeStyles = true)

        assertTrue(embed.contains("<template shadowrootmode=\"open\"><style>"))
        val styleEnd = embed.indexOf("</style>")
        assertTrue(styleEnd > 0)
        val styleContent = embed.substring(embed.indexOf("<style>") + 7, styleEnd)
        assertTrue(styleContent.contains("@layer blok.motion"))
        assertTrue(styleContent.contains("@layer blok.responsive"))

        val cardHash = ScopedStyleCollector.styleScopeHash(
            StyleModifier.Empty
                .transition(TransitionSpec.Standard)
                .onHover { scale = 1.02 }
                .belowBreakpoint(Breakpoint.Md) { padding = SpaceToken.Sm },
        )
        assertTrue(styleContent.contains("[data-blok-s=\"b_$cardHash\"]"))

        val noStyleEmbed = HtmlRenderer.renderEmbed(session, tagName = "motion-widget", includeStyles = false)
        assertFalse(noStyleEmbed.contains("<style>"))
    }

    @Test
    fun mediaSignalsUpdateReactivelyWithoutMutatingChronicleRevisionOrHistory() {
        val session = BlokSession(createMotionMediaDefinition())
        val isDesktopQuery = session.media.matches(MediaQuery.MinWidth(Breakpoint.Lg))
        val isCompactQuery = session.media.matches(MediaQuery.MaxWidth(Breakpoint.Md))

        val initialRev = session.chronicle.currentRevision.value
        val initialHistorySize = session.chronicle.history.size

        assertEquals(Breakpoint.Xl, session.chronicle.readNow { session.media.breakpoint.value })
        assertTrue(session.chronicle.readNow { isDesktopQuery.value })
        assertFalse(session.chronicle.readNow { isCompactQuery.value })
        assertEquals(PointerKind.Fine, session.chronicle.readNow { session.media.pointer.value })
        assertTrue(session.chronicle.readNow { session.media.canHover.value })
        assertEquals(ViewportOrientation.Landscape, session.chronicle.readNow { session.media.orientation.value })

        session.updateMediaEnvironment(MediaEnvironment.Mobile)
        assertEquals(null, session.chronicle.readNow { session.media.breakpoint.value })
        assertFalse(session.chronicle.readNow { isDesktopQuery.value })
        assertTrue(session.chronicle.readNow { isCompactQuery.value })
        assertEquals(PointerKind.Coarse, session.chronicle.readNow { session.media.pointer.value })
        assertFalse(session.chronicle.readNow { session.media.canHover.value })
        assertEquals(ViewportOrientation.Portrait, session.chronicle.readNow { session.media.orientation.value })

        session.updateMediaEnvironment(MediaEnvironment.ReducedMotion.copy(prefersColorScheme = ThemeMode.Light))
        assertTrue(session.chronicle.readNow { session.media.prefersReducedMotion.value })
        assertEquals(ThemeMode.Light, session.chronicle.readNow { session.media.prefersColorScheme.value })
        assertTrue(session.chronicle.readNow { isDesktopQuery.value })

        assertEquals(initialRev, session.chronicle.currentRevision.value)
        assertEquals(initialHistorySize, session.chronicle.history.size)

        val audit = SemanticAuditor.audit(session.root, session.chronicle, session.definition.theme)
        assertTrue(audit.passed, "Expected SemanticAuditor to pass, violations=${audit.violations}")
        assertTrue(audit.violations.isEmpty(), "Expected zero audit violations, got ${audit.violations}")
    }
}
