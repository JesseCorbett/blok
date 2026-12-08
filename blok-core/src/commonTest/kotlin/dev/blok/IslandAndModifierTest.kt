@file:OptIn(BlokInternal::class)

package dev.blok

import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.SimulationVerdict
import dev.blok.chronicle.constSignal
import dev.blok.spec.EvaluatedSemanticNode
import dev.blok.spec.SemanticAuditor
import dev.blok.style.CssSynthesizer
import dev.blok.style.SpaceToken
import dev.blok.style.StyleModifier
import dev.blok.style.SurfaceElevation
import dev.blok.style.TargetDensity
import dev.blok.style.ThemeMode
import dev.blok.style.ThemeSpec
import dev.blok.style.Tone
import dev.blok.chronicle.NodeId
import dev.blok.topology.DocumentRootNode
import dev.blok.topology.IntentGuardFactory
import dev.blok.topology.KeyboardModel
import dev.blok.topology.PrimitiveElementNode
import dev.blok.topology.SemanticIslandManifest
import dev.blok.topology.SemanticIslandNode
import dev.blok.topology.TopologyScope
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class IslandAndModifierTest {

    @Test
    fun styleModifierFluentCompositionAndSerializationRoundTrip() {
        assertTrue(StyleModifier.Empty.isEmpty)

        val base = StyleModifier.Empty
            .padding(SpaceToken.Md)
            .gap(SpaceToken.Sm)
            .elevation(SurfaceElevation.Surface1)
            .density(TargetDensity.Compact)

        val overrideMod = StyleModifier.Empty
            .elevation(SurfaceElevation.Elevated)
            .colSpan(2)
            .container("telemetry-pane")

        val composed = base then overrideMod
        assertFalse(composed.isEmpty)
        assertEquals(SpaceToken.Md, composed.padding)
        assertEquals(SpaceToken.Sm, composed.gap)
        assertEquals(SurfaceElevation.Elevated, composed.elevation)
        assertEquals(2, composed.colSpan)
        assertEquals(TargetDensity.Compact, composed.density)
        assertEquals("telemetry-pane", composed.containerName)

        assertEquals("0", SpaceToken.None.cssVar)
        assertEquals("var(--blok-space-3)", SpaceToken.Md.cssVar)
        assertEquals("elevated", SurfaceElevation.Elevated.attrValue)
        assertEquals("var(--blok-surface-2)", SurfaceElevation.Surface2.cssVar)

        val encoded = Json.encodeToString(StyleModifier.serializer(), composed)
        val decoded = Json.decodeFromString(StyleModifier.serializer(), encoded)
        assertEquals(composed, decoded)

        assertFailsWith<IllegalArgumentException> { StyleModifier(colSpan = 0) }
        assertFailsWith<IllegalArgumentException> { StyleModifier(containerName = "   ") }
    }

    @Test
    fun cssSynthesizerEmitsLayoutModifierHooksInsideBlokLayoutLayer() {
        val css = CssSynthesizer.synthesize(ThemeSpec.synthesize())
        val layoutStart = css.indexOf("@layer blok.layout {")
        val surfacesStart = css.indexOf("@layer blok.surfaces {")
        assertTrue(layoutStart >= 0, "Expected @layer blok.layout block")
        assertTrue(surfacesStart > layoutStart, "Expected @layer blok.surfaces after @layer blok.layout")

        val layoutBlock = css.substring(layoutStart, surfacesStart)
        assertTrue(layoutBlock.contains("[data-blok-elev=\"canvas\"]"))
        assertTrue(layoutBlock.contains("[data-blok-elev=\"surface-1\"]"))
        assertTrue(layoutBlock.contains("[data-blok-elev=\"surface-2\"]"))
        assertTrue(layoutBlock.contains("[data-blok-elev=\"elevated\"]"))
        assertTrue(layoutBlock.contains("[data-blok-density=\"compact\"]"))
        assertTrue(layoutBlock.contains("[data-blok-density=\"standard\"]"))
        assertTrue(layoutBlock.contains("[data-blok-density=\"comfortable\"]"))
        assertTrue(layoutBlock.contains("[data-blok-col-span]"))
        assertTrue(layoutBlock.contains("--blok-pad"))
        assertTrue(layoutBlock.contains("--blok-gap"))
        assertTrue(layoutBlock.contains(".blok-island"))
    }

    @Test
    fun topologyDslAttachesStyleModifiersAcrossContainersCardsAndIslands() {
        val chronicle = Chronicle()
        val sectionMod = StyleModifier.Empty.gap(SpaceToken.Lg)
        val panelMod = StyleModifier.Empty.padding(SpaceToken.Xl).elevation(SurfaceElevation.Surface2)
        val cardMod = StyleModifier.Empty.colSpan(2).density(TargetDensity.Comfortable)
        val islandMod = StyleModifier.Empty.padding(SpaceToken.Sm).container("chart-box")

        val doc = buildTestDocument(chronicle) {
            addNode(
                PrimitiveElementNode(
                    id = NodeId("sec.mod"),
                    tag = "section",
                    modifier = sectionMod,
                    children = buildChildNodes {
                        addNode(
                            PrimitiveElementNode(
                                id = NodeId("panel.mod"),
                                tag = "div",
                                modifier = panelMod,
                                children = buildChildNodes {
                                    addNode(
                                        PrimitiveElementNode(
                                            id = NodeId("card.mod"),
                                            tag = "article",
                                            modifier = cardMod,
                                            children = listOf(
                                                PrimitiveElementNode(NodeId("card.body"), tag = "p", text = constSignal("Body")),
                                                PrimitiveElementNode(
                                                    id = NodeId("btn.card"),
                                                    tag = "button",
                                                    text = constSignal("Inspect"),
                                                    accessibleLabel = "Inspect",
                                                    interactive = true,
                                                    onClick = { "inspect" },
                                                ),
                                            ),
                                        ),
                                    )
                                    island(
                                        id = "island.spark",
                                        manifest = SemanticIslandManifest(
                                            islandType = "sparkline",
                                            role = "img",
                                            accessibleName = constSignal("Throughput sparkline"),
                                            keyboardModel = KeyboardModel.None,
                                        ),
                                        props = constSignal(listOf(10, 20, 30)),
                                        summaryText = constSignal("Range 10 to 30"),
                                        modifier = islandMod,
                                    )
                                },
                            ),
                        )
                    },
                ),
            )
        }

        val sec = doc.children.single() as PrimitiveElementNode
        assertEquals(sectionMod, sec.modifier)
        val panel = sec.children.single() as PrimitiveElementNode
        assertEquals(panelMod, panel.modifier)
        val card = panel.children[0] as PrimitiveElementNode
        assertEquals(cardMod, card.modifier)
        val island = panel.children[1] as SemanticIslandNode<*>
        assertEquals(islandMod, island.modifier)
    }

    @Test
    fun semanticAuditorPassesCompliantNonInteractiveAndInteractiveIslands() {
        val chronicle = Chronicle()
        val theme = ThemeSpec.synthesize()
        val doc = buildTestDocument(chronicle) {
            island(
                id = "island.chart",
                manifest = SemanticIslandManifest(
                    islandType = "latency-chart",
                    role = "img",
                    accessibleName = constSignal("Latency p99 chart over last hour"),
                    keyboardModel = KeyboardModel.None,
                    minTargetPx = 36,
                    tone = constSignal(Tone.Accent),
                ),
                props = constSignal(mapOf("p99" to 42)),
                summaryText = constSignal("p99 latency 42ms, steady trend"),
            )
            island(
                id = "island.matrix",
                manifest = SemanticIslandManifest(
                    islandType = "dependency-grid",
                    role = "grid",
                    accessibleName = constSignal("Module dependency matrix"),
                    keyboardModel = KeyboardModel.RovingTabindex,
                    minTargetPx = 36,
                    tone = constSignal(Tone.Neutral),
                ),
                props = constSignal(4),
                summaryText = constSignal("4x4 dependency matrix"),
                slots = {
                    addNode(
                        PrimitiveElementNode(
                            id = NodeId("btn.matrix-reset"),
                            tag = "button",
                            text = constSignal("Reset Matrix"),
                            accessibleLabel = "Reset Matrix",
                            interactive = true,
                            onClick = { "reset" },
                        ),
                    )
                },
            )
        }

        val report = SemanticAuditor.audit(doc, chronicle, theme)
        assertTrue(report.passed, "Expected compliant islands to pass audit, got ${report.violations}")

        val tree = SemanticAuditor.evaluateTree(doc, chronicle, theme.targetDensity)
        val chartNode = findNode(tree, "island.chart")
        assertNotNull(chartNode)
        assertEquals("SemanticIsland:latency-chart", chartNode.kind)
        assertEquals("img", chartNode.role)
        assertEquals("Latency p99 chart over last hour", chartNode.accessibleName)
        assertEquals("p99 latency 42ms, steady trend", chartNode.valueText)
        assertEquals(36, chartNode.minTargetPx)

        val matrixNode = findNode(tree, "island.matrix")
        assertNotNull(matrixNode)
        assertEquals("SemanticIsland:dependency-grid", matrixNode.kind)
        assertEquals("grid", matrixNode.role)
        assertEquals("RovingTabindex", matrixNode.keyboardModel)
        assertEquals(1, matrixNode.children.size)
    }

    @Test
    fun semanticAuditorRejectsInvalidIslandContracts() {
        val chronicle = Chronicle()
        val theme = ThemeSpec.synthesize()

        // 1. Blank accessibleName
        val blankNameDoc = buildTestDocument(chronicle) {
            island(
                id = "island.no-name",
                manifest = SemanticIslandManifest(
                    islandType = "chart",
                    role = "img",
                    accessibleName = constSignal("   "),
                    keyboardModel = KeyboardModel.None,
                ),
                props = constSignal(1),
                summaryText = constSignal("1 point"),
            )
        }
        val blankNameReport = SemanticAuditor.audit(blankNameDoc, chronicle, theme)
        assertFalse(blankNameReport.passed)
        assertTrue(
            blankNameReport.violations.any {
                it.ruleId == "a11y.accessible-names" && it.nodeId == "island.no-name"
            },
            "Expected a11y.accessible-names violation, got ${blankNameReport.violations}",
        )

        // 2. Target size < 24px
        val tinyTargetDoc = buildTestDocument(chronicle) {
            island(
                id = "island.tiny",
                manifest = SemanticIslandManifest(
                    islandType = "knob",
                    role = "slider",
                    accessibleName = constSignal("Gain control"),
                    keyboardModel = KeyboardModel.ArrowNavigation,
                    minTargetPx = 18,
                ),
                props = constSignal(50),
                summaryText = constSignal("50%"),
            )
        }
        val tinyTargetReport = SemanticAuditor.audit(tinyTargetDoc, chronicle, theme)
        assertFalse(tinyTargetReport.passed)
        assertTrue(
            tinyTargetReport.violations.any {
                it.ruleId == "visual.target-size" && it.nodeId == "island.tiny"
            },
            "Expected visual.target-size violation, got ${tinyTargetReport.violations}",
        )

        // 3. Interactive island role with KeyboardModel.None and blank role
        val badKeyboardAndRoleDoc = buildTestDocument(chronicle) {
            island(
                id = "island.bad-kbd",
                manifest = SemanticIslandManifest(
                    islandType = "tabs",
                    role = "tablist",
                    accessibleName = constSignal("Workspace tabs"),
                    keyboardModel = KeyboardModel.None,
                ),
                props = constSignal(listOf("A", "B")),
                summaryText = constSignal("2 tabs"),
            )
            island(
                id = "island.no-role",
                manifest = SemanticIslandManifest(
                    islandType = "canvas",
                    role = "",
                    accessibleName = constSignal("Blank role widget"),
                    keyboardModel = KeyboardModel.InteractiveWidget,
                ),
                props = constSignal(Unit),
                summaryText = constSignal("Empty"),
            )
        }
        val badContractReport = SemanticAuditor.audit(badKeyboardAndRoleDoc, chronicle, theme)
        assertFalse(badContractReport.passed)
        assertTrue(
            badContractReport.violations.any {
                it.ruleId == "a11y.island-contract" && it.nodeId == "island.bad-kbd"
            },
            "Expected a11y.island-contract violation for interactive island with KeyboardModel.None, got ${badContractReport.violations}",
        )
        assertTrue(
            badContractReport.violations.any {
                it.ruleId == "a11y.island-contract" && it.nodeId == "island.no-role"
            },
            "Expected a11y.island-contract violation for blank role, got ${badContractReport.violations}",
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
        node: EvaluatedSemanticNode,
        id: String,
    ): EvaluatedSemanticNode? {
        if (node.id == id) return node
        for (child in node.children) {
            val found = findNode(child, id)
            if (found != null) return found
        }
        return null
    }
}
