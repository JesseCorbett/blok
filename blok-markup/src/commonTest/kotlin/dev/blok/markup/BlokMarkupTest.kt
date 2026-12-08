@file:OptIn(BlokInternal::class)

package dev.blok.markup

import dev.blok.BlokInternal
import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.NodeId
import dev.blok.chronicle.Signal
import dev.blok.chronicle.constSignal
import dev.blok.contract.BlokContract
import dev.blok.contract.ChoiceHandleOption
import dev.blok.contract.HandleId
import dev.blok.contract.ProjectionId
import dev.blok.spec.BlokStore
import dev.blok.spec.SemanticAuditor
import dev.blok.style.SpaceToken
import dev.blok.style.SurfaceTone
import dev.blok.style.ThemeSpec
import dev.blok.style.contextFor
import dev.blok.topology.ConditionalNode
import dev.blok.topology.KeyedListNode
import dev.blok.topology.PrimitiveElementNode
import dev.blok.topology.SemanticNode
import dev.blok.topology.TopologyScope
import kotlinx.html.article
import kotlinx.html.code
import kotlinx.html.div
import kotlinx.html.h2
import kotlinx.html.p
import kotlinx.html.section
import kotlinx.html.strong
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private sealed interface MarkupTestIntent {
    data object Deploy : MarkupTestIntent
    data class SetTitle(val title: String) : MarkupTestIntent
    data class SetWorkers(val count: Int) : MarkupTestIntent
    data class SetTier(val tier: String) : MarkupTestIntent
    data object ToggleDetails : MarkupTestIntent
    data class RemoveItem(val itemId: String) : MarkupTestIntent
}

private data class ServiceItem(val id: String, val name: String)

private class MarkupItemContract(
    key: String,
    item: Signal<ServiceItem>,
) : BlokContract() {
    val itemName = readout("itemName", item.map { it.name })
    val removeItem = action("removeItem", description = "Remove $key") {
        MarkupTestIntent.RemoveItem(key)
    }
}

private class MarkupTestStore(chronicle: Chronicle) : BlokStore(chronicle, "markup-test") {
    val title by cell("api-edge")
    val workers by cell(4)
    val tier by cell("pro")
    val showAdvanced by cell(true)
    val modalOpen by cell(false)
    val items by cell(
        listOf(
            ServiceItem("svc-1", "Auth"),
            ServiceItem("svc-2", "Billing"),
        ),
    )
}

private class MarkupTestContract(store: MarkupTestStore) : BlokContract() {
    val deploy = action("deploy", description = "Deploy stack") { MarkupTestIntent.Deploy }
    val titleField = textField("title", store.title, description = "Service title") {
        MarkupTestIntent.SetTitle(it)
    }
    val workersField = rangeField("workers", store.workers, min = 1, max = 16, step = 1) {
        MarkupTestIntent.SetWorkers(it)
    }
    val tierChoice = choice(
        id = "tier",
        selected = store.tier,
        options = listOf(
            ChoiceHandleOption("free", "Free"),
            ChoiceHandleOption("pro", "Pro"),
        ),
    ) { MarkupTestIntent.SetTier(it) }
    val workerSummary = readout("workerSummary", store.workers) { "$it workers" }
    val advancedFlag = readout("advancedFlag", store.showAdvanced)
    val detailsOverlay = overlay("detailsOverlay", store.modalOpen) { MarkupTestIntent.ToggleDetails }
    val services = list(
        id = "services",
        items = store.items,
        keyOf = { it.id },
    ) { key, itemSig -> MarkupItemContract(key, itemSig) }
}

class BlokMarkupTest {

    @Test
    fun pureStringBlokMarkupCompilesAllDirectivesPropagatesSurfaceAndPassesAuditor() {
        val chronicle = Chronicle()
        val store = MarkupTestStore(chronicle)
        val contract = MarkupTestContract(store)
        val theme = ThemeSpec.synthesize()

        val template = """
            <!-- Comment ignored -->
            <blok-surface tone="elevated" padding="lg">
              <section class="panel" aria-label="Control Deck">
                <h2>Service Control</h2>
                <p>Status: <strong>{{workerSummary}}</strong> ready</p>
                <blok-row gap="md">
                  <blok-text bind="workerSummary" tone="accent" />
                  <blok-text>Static note</blok-text>
                </blok-row>
                <blok-column gap="sm">
                  <blok-field bind="title" label="Service Name" placeholder="Enter service" />
                  <blok-field bind="workers" label="Worker Count" />
                  <blok-choice bind="tier" label="Plan Tier" />
                </blok-column>
                <blok-grid columns="2" gap="sm">
                  <blok-action bind="deploy" variant="primary">Deploy Now</blok-action>
                </blok-grid>
                <blok-if bind="advancedFlag">
                  <details open>
                    <summary>Advanced</summary>
                    <code>mode=strict</code>
                  </details>
                </blok-if>
                <blok-if bind="detailsOverlay">
                  <p>Overlay visible</p>
                </blok-if>
                <hr />
                <blok-keyed bind="services" empty="No services">
                  <article class="service-row">
                    <blok-text bind="itemName" />
                    <blok-action bind="removeItem" variant="danger">Remove</blok-action>
                  </article>
                </blok-keyed>
              </section>
            </blok-surface>
        """.trimIndent()

        val ast = BlokMarkupCompiler.parse(template)
        assertEquals(1, ast.size)
        val surfaceAst = ast.single() as MarkupAstNode.Element
        assertEquals("blok-surface", surfaceAst.tag)
        assertEquals("elevated", surfaceAst.attributes["tone"])

        val scope = TopologyScope(
            id = "doc.markup",
            theme = theme,
            contract = contract,
            projectionId = ProjectionId.Markup,
        )
        scope.blokMarkup("markup.view", contract, template)

        val doc = scope.buildDocument()
        val audit = SemanticAuditor.audit(doc, chronicle, theme)
        assertTrue(audit.passed, "Expected audit pass, got violations: ${audit.violations}")

        // Verify all required handles were recorded
        assertTrue(contract.deploy.id in doc.boundHandles)
        assertTrue(contract.titleField.id in doc.boundHandles)
        assertTrue(contract.workersField.id in doc.boundHandles)
        assertTrue(contract.tierChoice.id in doc.boundHandles)
        assertTrue(contract.services.id in doc.boundHandles)
        assertTrue(contract.workerSummary.id in doc.boundHandles)

        // Verify SurfaceContext propagated from <blok-surface tone="elevated">
        val rootNode = doc.children.single() as PrimitiveElementNode
        val surfaceNode = rootNode.children.single() as PrimitiveElementNode
        val expectedElevated = theme.contextFor(SurfaceTone.Elevated)
        assertEquals(expectedElevated, surfaceNode.surfaceContext)
        assertEquals(SpaceToken.Lg, surfaceNode.modifier.padding)

        val sectionNode = surfaceNode.children.single() as PrimitiveElementNode
        assertEquals("section", sectionNode.tag)
        assertEquals(expectedElevated, sectionNode.surfaceContext)

        // Verify {{workerSummary}} interpolation updates reactively
        val allNodes = flattenNodes(rootNode)
        val statusParagraph = allNodes.filterIsInstance<PrimitiveElementNode>()
            .first { it.tag == "p" && it.children.any { c -> c is PrimitiveElementNode && c.tag == "strong" } }
        val strongNode = statusParagraph.children.filterIsInstance<PrimitiveElementNode>().single { it.tag == "strong" }
        val interpolatedText = strongNode.children.filterIsInstance<PrimitiveElementNode>().single()
        assertEquals("4 workers", chronicle.readNow { interpolatedText.text!!.value })

        // Verify TextField, RangeField, Action, and Choice handlers
        val titleNode = allNodes.filterIsInstance<PrimitiveElementNode>()
            .first { it.boundHandleId == contract.titleField.id }
        assertEquals("textbox", titleNode.role)
        assertEquals(MarkupTestIntent.SetTitle("billing"), titleNode.onInput?.invoke("billing"))

        val rangeNode = allNodes.filterIsInstance<PrimitiveElementNode>()
            .first { it.boundHandleId == contract.workersField.id }
        assertEquals("slider", rangeNode.role)
        assertEquals("1", rangeNode.staticAttrs["min"])
        assertEquals("16", rangeNode.staticAttrs["max"])
        assertEquals(MarkupTestIntent.SetWorkers(16), rangeNode.onChange?.invoke("50")) // clamped

        val actionNode = allNodes.filterIsInstance<PrimitiveElementNode>()
            .first { it.boundHandleId == contract.deploy.id }
        assertEquals("button", actionNode.tag)
        assertEquals(MarkupTestIntent.Deploy, actionNode.onClick?.invoke())

        val choiceNode = allNodes.filterIsInstance<PrimitiveElementNode>()
            .first { it.boundHandleId == contract.tierChoice.id }
        assertEquals(2, choiceNode.children.size)
        val freeBtn = choiceNode.children[0] as PrimitiveElementNode
        val proBtn = choiceNode.children[1] as PrimitiveElementNode
        chronicle.readNow {
            assertEquals("false", freeBtn.dynamicAttrs["aria-pressed"]?.value)
            assertEquals("true", proBtn.dynamicAttrs["aria-pressed"]?.value)
        }
        assertEquals(MarkupTestIntent.SetTier("free"), freeBtn.onClick?.invoke())

        // Verify ConditionalNode & KeyedListNode
        val conditionals = allNodes.filterIsInstance<ConditionalNode>()
        assertEquals(2, conditionals.size)
        assertTrue(chronicle.readNow { conditionals[0].condition.value })
        assertFalse(chronicle.readNow { conditionals[1].condition.value })

        val keyedList = allNodes.filterIsInstance<KeyedListNode<*>>().single()
        assertEquals("No services", keyedList.emptyMessage)
        @Suppress("UNCHECKED_CAST")
        val typedKeyed = keyedList as KeyedListNode<ServiceItem>
        val liveItemSig = chronicle.keyedSignal("svc-1", ServiceItem("svc-1", "Auth"))
        val firstRenderedItem = typedKeyed.renderItem("svc-1", liveItemSig) as PrimitiveElementNode
        assertEquals("article", firstRenderedItem.tag)
        val itemNameNode = firstRenderedItem.children.filterIsInstance<PrimitiveElementNode>()
            .first { it.boundHandleId == HandleId("itemName") }
        assertEquals("Auth", chronicle.readNow { itemNameNode.text!!.value })
        liveItemSig.updateValue(ServiceItem("svc-1", "Auth v2"))
        assertEquals("Auth v2", chronicle.readNow { itemNameNode.text!!.value })
        val itemAction = firstRenderedItem.children.filterIsInstance<PrimitiveElementNode>()
            .first { it.boundHandleId == HandleId("removeItem") }
        assertEquals(MarkupTestIntent.RemoveItem("svc-1"), itemAction.onClick?.invoke())
        liveItemSig.dispose()

        // Mutate Chronicle and verify live interpolation & conditional signal updates
        chronicle.transact("scale-and-hide") {
            store.workers.set(8)
            store.showAdvanced.set(false)
        }
        chronicle.readNow {
            assertEquals("8 workers", interpolatedText.text!!.value)
            assertFalse(conditionals[0].condition.value)
        }
    }

    @Test
    fun pureMarkupRejectsForbiddenTagsAttributesUnknownHandlesAndTypeMismatches() {
        val chronicle = Chronicle()
        val store = MarkupTestStore(chronicle)
        val contract = MarkupTestContract(store)
        val scope = TopologyScope(id = "doc.err", theme = ThemeSpec.synthesize(), contract = contract)

        // Forbidden tags
        assertFailsWith<BlokMarkupException> {
            scope.blokMarkup("bad1", contract, "<script>alert(1)</script>")
        }
        assertFailsWith<BlokMarkupException> {
            scope.blokMarkup("bad2", contract, "<iframe srcdoc=\"hi\"></iframe>")
        }
        // Forbidden inline event handler & inline style
        assertFailsWith<BlokMarkupException> {
            scope.blokMarkup("bad3", contract, "<div onclick=\"evil()\">Hi</div>")
        }
        assertFailsWith<BlokMarkupException> {
            scope.blokMarkup("bad4", contract, "<div style=\"color:red\">Hi</div>")
        }
        // Unknown handle in directive and interpolation
        assertFailsWith<BlokMarkupException> {
            scope.blokMarkup("bad5", contract, "<blok-action bind=\"missing\">Go</blok-action>")
        }
        assertFailsWith<BlokMarkupException> {
            scope.blokMarkup("bad6", contract, "<p>Value: {{missing}}</p>")
        }
        // Mismatched handle types
        assertFailsWith<BlokMarkupException> {
            scope.blokMarkup("bad7", contract, "<blok-action bind=\"title\">Go</blok-action>")
        }
        assertFailsWith<BlokMarkupException> {
            scope.blokMarkup("bad8", contract, "<blok-field bind=\"deploy\" label=\"Nope\" />")
        }
        assertFailsWith<BlokMarkupException> {
            scope.blokMarkup("bad9", contract, "<blok-if bind=\"workerSummary\"><p>Int is not bool</p></blok-if>")
        }
        assertFailsWith<BlokMarkupException> {
            scope.blokMarkup("bad10", contract, "<blok-keyed bind=\"title\"><p>Not a list</p></blok-keyed>")
        }
        assertFailsWith<BlokMarkupException> {
            scope.blokMarkup(
                "bad11",
                contract,
                "<blok-keyed bind=\"services\"><blok-action bind=\"unknownItemAction\">X</blok-action></blok-keyed>",
            )
        }
        // Unclosed / mismatched tag
        assertFailsWith<BlokMarkupException> {
            BlokMarkupCompiler.parse("<div><span></div>")
        }
    }

    @Test
    fun kotlinxHtmlDslCompilesIdenticallyToStringMarkupAndPassesSemanticAuditor() {
        val chronicle = Chronicle()
        val store = MarkupTestStore(chronicle)
        val contract = MarkupTestContract(store)
        val theme = ThemeSpec.synthesize()

        val renderedString = blokMarkupString {
            blokSurface(tone = SurfaceTone.Accent, padding = SpaceToken.Md) {
                section("deck") {
                    h2 { +"Cluster" }
                    p {
                        +"Total: "
                        strong { +"{{workerSummary}}" }
                    }
                    blokRow(gap = SpaceToken.Sm) {
                        blokText(contract.workerSummary, tone = "accent")
                        blokAction(contract.deploy, label = "Deploy")
                    }
                    blokColumn(gap = SpaceToken.Sm) {
                        blokField(contract.titleField, label = "Title", placeholder = "service")
                        blokField(contract.workersField, label = "Workers")
                        blokChoice(contract.tierChoice, label = "Tier")
                    }
                    blokGrid(columns = 2, gap = SpaceToken.Sm) {
                        blokIf(contract.advancedFlag) {
                            div {
                                code { +"strict" }
                            }
                        }
                    }
                    blokKeyed(contract.services, empty = "Empty") {
                        article {
                            blokText(HandleId("itemName"))
                            blokAction(HandleId("removeItem"), label = "Remove", variant = "danger")
                        }
                    }
                }
            }
        }

        assertTrue(renderedString.contains("<blok-surface tone=\"accent\" padding=\"md\">"))
        assertTrue(renderedString.contains("<blok-action bind=\"deploy\" variant=\"primary\">Deploy</blok-action>"))
        assertTrue(renderedString.contains("<blok-keyed bind=\"services\" empty=\"Empty\">"))

        val scopeFromDsl = TopologyScope(
            id = "doc.dsl",
            theme = theme,
            contract = contract,
            projectionId = ProjectionId.Markup,
        )
        scopeFromDsl.blokMarkupHtml("dsl.view", contract) {
            blokSurface(tone = SurfaceTone.Accent, padding = SpaceToken.Md) {
                section("deck") {
                    h2 { +"Cluster" }
                    p {
                        +"Total: "
                        strong { +"{{workerSummary}}" }
                    }
                    blokRow(gap = SpaceToken.Sm) {
                        blokText(contract.workerSummary, tone = "accent")
                        blokAction(contract.deploy, label = "Deploy")
                    }
                    blokColumn(gap = SpaceToken.Sm) {
                        blokField(contract.titleField, label = "Title", placeholder = "service")
                        blokField(contract.workersField, label = "Workers")
                        blokChoice(contract.tierChoice, label = "Tier")
                    }
                    blokGrid(columns = 2, gap = SpaceToken.Sm) {
                        blokIf(contract.advancedFlag) {
                            div {
                                code { +"strict" }
                            }
                        }
                    }
                    blokKeyed(contract.services, empty = "Empty") {
                        article {
                            blokText(HandleId("itemName"))
                            blokAction(HandleId("removeItem"), label = "Remove", variant = "danger")
                        }
                    }
                }
            }
        }

        val scopeFromString = TopologyScope(
            id = "doc.dsl",
            theme = theme,
            contract = contract,
            projectionId = ProjectionId.Markup,
        )
        scopeFromString.blokMarkup("dsl.view", contract, renderedString)

        val dslDoc = scopeFromDsl.buildDocument()
        val strDoc = scopeFromString.buildDocument()

        assertEquals(strDoc.boundHandles.keys, dslDoc.boundHandles.keys)
        val dslSurface = (dslDoc.children.single() as PrimitiveElementNode).children.single() as PrimitiveElementNode
        val strSurface = (strDoc.children.single() as PrimitiveElementNode).children.single() as PrimitiveElementNode
        assertEquals(theme.contextFor(SurfaceTone.Accent), dslSurface.surfaceContext)
        assertEquals(strSurface.surfaceContext, dslSurface.surfaceContext)

        val audit = SemanticAuditor.audit(dslDoc, chronicle, theme)
        assertTrue(audit.passed, "Expected DSL markup audit pass, got ${audit.violations}")

        // Verify unbound required handle triggers contract.unbound
        val incompleteScope = TopologyScope(
            id = "doc.incomplete",
            theme = theme,
            contract = contract,
            projectionId = ProjectionId.Markup,
        )
        incompleteScope.blokMarkupHtml("incomplete.view", contract) {
            blokAction(contract.deploy, label = "Deploy")
        }
        val incompleteAudit = SemanticAuditor.audit(incompleteScope.buildDocument(), chronicle, theme)
        assertFalse(incompleteAudit.passed)
        assertTrue(incompleteAudit.violations.any { it.ruleId == "contract.unbound" && it.nodeId == "title" })
    }

    private fun flattenNodes(root: SemanticNode): List<SemanticNode> {
        val out = mutableListOf<SemanticNode>()
        fun visit(node: SemanticNode) {
            out.add(node)
            when (node) {
                is PrimitiveElementNode -> node.children.forEach(::visit)
                is ConditionalNode -> node.content.forEach(::visit)
                else -> Unit
            }
        }
        visit(root)
        return out
    }
}
