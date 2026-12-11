@file:OptIn(BlokInternal::class)

package dev.blok.primitives

import dev.blok.BlokInternal
import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.NodeId
import dev.blok.chronicle.Signal
import dev.blok.chronicle.asSignal
import dev.blok.chronicle.constSignal
import dev.blok.chronicle.map
import dev.blok.contract.BlokContract
import dev.blok.contract.Bound
import dev.blok.contract.ListHandle
import dev.blok.contract.HandleId
import dev.blok.contract.ProjectionId
import dev.blok.contract.ReadoutHandle
import dev.blok.spec.BlokDefinition
import dev.blok.spec.BlokStore
import dev.blok.spec.IntentCodec
import dev.blok.spec.SemanticAuditor
import dev.blok.style.AltText
import dev.blok.style.MediaFit
import dev.blok.style.Space
import dev.blok.style.SpaceToken
import dev.blok.style.StyleModifier
import dev.blok.style.SurfaceLayer
import dev.blok.style.SurfaceTone
import dev.blok.style.ThemeMode
import dev.blok.style.ThemeSpec
import dev.blok.topology.ConditionalNode
import dev.blok.topology.H2
import dev.blok.topology.H3
import dev.blok.topology.H4
import dev.blok.topology.H5
import dev.blok.topology.H6
import dev.blok.topology.HeadingLevel
import dev.blok.topology.KeyedListNode
import dev.blok.topology.PrimitiveElementNode
import dev.blok.topology.SemanticNode
import dev.blok.topology.TopologyScope
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private data class TableRowItem(
    val id: String,
    val name: String,
    val latencyMs: Int,
)

private sealed interface StructTestIntent {
    data object Refresh : StructTestIntent
    data class InspectRow(val rowId: String) : StructTestIntent
    data object ToggleSort : StructTestIntent
}

private object StructTestIntentCodec : IntentCodec<StructTestIntent> {
    override fun intentName(intent: StructTestIntent): String = when (intent) {
        StructTestIntent.Refresh -> "Refresh"
        is StructTestIntent.InspectRow -> "InspectRow"
        StructTestIntent.ToggleSort -> "ToggleSort"
    }

    override fun encodePayload(intent: StructTestIntent): String = "{}"

    override fun decode(intentName: String, payloadJson: String): StructTestIntent =
        StructTestIntent.Refresh
}

private class RowItemContract(
    rowId: String,
    rowSignal: Signal<TableRowItem>,
) : BlokContract() {
    val nameReadout = readout("row.name.$rowId", rowSignal.map { it.name })
    val inspect = action("row.inspect.$rowId") { StructTestIntent.InspectRow(rowId) }
}

private class StructTestStore(chronicle: Chronicle) : BlokStore(chronicle, "struct") {
    val themeMode by cell(ThemeMode.Dark)
    val showBanner by cell(true)
    val sortDir by cell(SortDirection.Ascending)
    val liveBusy by cell(false)
    val quotaValue by cell(64.5)
    val rows by cell(
        listOf(
            TableRowItem("svc-a", "Gateway", 12),
            TableRowItem("svc-b", "Ledger", 28),
        ),
    )
}

private class StructTestContract(store: StructTestStore) : BlokContract() {
    val refresh = action("refresh") { StructTestIntent.Refresh }
    val sortLatency = action("sort.latency") { StructTestIntent.ToggleSort }
    val bannerVisible = readout("banner.visible", store.showBanner, required = true)
    val serviceRows = list(
        id = "services",
        items = store.rows,
        keyOf = { it.id },
    ) { key, itemSig -> RowItemContract(key, itemSig) }
}

class StructuralPrimitivesTest {

    @Test
    fun phantomTypedSectionsAdvanceFromH2ToH6SaturateAndPropagateHandles() {
        val chronicle = Chronicle()
        val theme = ThemeSpec.precision()
        val store = StructTestStore(chronicle)
        val contract = StructTestContract(store)
        val dynamicTitle = chronicle.cell("sec.title", "Level 3 Dynamic")

        val observedLevels = mutableListOf<HeadingLevel>()
        val scope = TopologyScope(id = "doc.sections", theme = theme, contract = contract)

        scope.section(id = "sec.h2", title = "Primary Section".asSignal, tone = SurfaceTone.Surface1.asSignal) {
            observedLevels.add(headingLevel)
            text("sec.h2.intro", "Root section copy.".asSignal)
            section(id = "sec.h3", title = dynamicTitle, padding = Space.Sm) {
                observedLevels.add(headingLevel)
                section(id = "sec.h4", title = "Fourth Level".asSignal) {
                    observedLevels.add(headingLevel)
                    section(id = "sec.h5", title = "Fifth Level".asSignal) {
                        observedLevels.add(headingLevel)
                        section(id = "sec.h6", title = "Sixth Level".asSignal) {
                            observedLevels.add(headingLevel)
                            section(id = "sec.h6.sat", title = "Saturated Sixth Level".asSignal) {
                                observedLevels.add(headingLevel)
                                button("btn.deep.refresh", contract.refresh, "Refresh Deep".asSignal)
                            }
                        }
                    }
                }
            }
        }

        assertEquals(listOf<HeadingLevel>(H2, H3, H4, H5, H6, H6), observedLevels)

        val doc = scope.buildDocument()
        assertEquals(listOf(NodeId("btn.deep.refresh")), doc.boundHandles[contract.refresh.id])

        val s2 = doc.children.single() as PrimitiveElementNode
        assertEquals("section", s2.tag)
        assertEquals("sec.h2.heading", s2.staticAttrs["aria-labelledby"])
        assertEquals("surface1", s2.staticAttrs["data-blok-surface"])
        assertEquals(SurfaceTone.Surface1, s2.surfaceContext?.tone)
        val h2 = s2.children[0] as PrimitiveElementNode
        assertEquals("h2", h2.tag)
        assertEquals("sec.h2.heading", h2.staticAttrs["id"])

        val s3 = s2.children[2] as PrimitiveElementNode
        val h3 = s3.children[0] as PrimitiveElementNode
        assertEquals("h3", h3.tag)
        assertEquals("Level 3 Dynamic", chronicle.readNow { h3.text!!.value })

        val s4 = s3.children[1] as PrimitiveElementNode
        assertEquals("h4", (s4.children[0] as PrimitiveElementNode).tag)
        val s5 = s4.children[1] as PrimitiveElementNode
        assertEquals("h5", (s5.children[0] as PrimitiveElementNode).tag)
        val s6 = s5.children[1] as PrimitiveElementNode
        assertEquals("h6", (s6.children[0] as PrimitiveElementNode).tag)
        val s6Sat = s6.children[1] as PrimitiveElementNode
        assertEquals("h6", (s6Sat.children[0] as PrimitiveElementNode).tag)

        // Blank title rejected
        assertFailsWith<IllegalArgumentException> {
            scope.section("sec.blank", "   ".asSignal) {}
        }

        // Audit heading hierarchy on standalone (no contract) document
        val standalone = TopologyScope(id = "doc.sections.audit", theme = theme)
        standalone.section("a", "Section A".asSignal) {
            section("b", "Section B".asSignal) {
                section("c", "Section C".asSignal) {
                    text("c.txt", "Nested body".asSignal)
                }
            }
        }
        val report = SemanticAuditor.audit(standalone.buildDocument(), chronicle, theme)
        assertTrue(report.passed, "Expected phantom sections to pass audit: ${report.violations}")
        assertNoCssFootguns(doc.children)
    }

    @Test
    fun landmarksListsAndDescriptionListsRenderValidSemanticsAndAuditCleanly() {
        val chronicle = Chronicle()
        val theme = ThemeSpec.saasClean()
        val statusDetail = chronicle.cell("dl.status", "Healthy")

        val scope = TopologyScope(id = "doc.landmarks", theme = theme)
        scope.mainShell(
            id = "app.shell",
            header = {
                landmarkNav(id = "nav.primary", ariaLabel = "Primary".asSignal) {
                    text("nav.brand", "Blok Console".asSignal)
                }
            },
            footer = {
                landmarkNav(id = "nav.footer", ariaLabel = "Footer".asSignal) {
                    text("nav.copy", "Blok Framework".asSignal)
                }
            },
        ) {
            aside(id = "aside.filters", ariaLabel = "Filter Sidebar".asSignal, tone = SurfaceTone.Surface2.asSignal) {
                text("aside.title", "Filters".asSignal)
            }
            article(id = "art.summary", ariaLabel = "Cluster Summary".asSignal, tone = SurfaceTone.Surface1.asSignal) {
                list(id = "list.bullets", ordered = false, gap = Space.Sm) {
                    item("li.1") { text("li.1.txt", "MVCC Chronicle".asSignal) }
                    item("li.2") { text("li.2.txt", "Zero-VDOM Hydration".asSignal) }
                }
                list(id = "list.steps", ordered = true, gap = Space.Xs) {
                    item("step.1") { text("step.1.txt", "Declare contract".asSignal) }
                    item("step.2") { text("step.2.txt", "Project primitives".asSignal) }
                }
                descriptionList(id = "dl.meta", columns = 2, gap = Space.Md) {
                    entry("meta.region", term = "Region".asSignal, detail = "us-west-2".asSignal)
                    entry("meta.status", term = "Status".asSignal, detail = statusDetail)
                    entry("meta.custom", term = "Runtime".asSignal) {
                        text("meta.custom.val", "KMP JVM + JS + Wasm".asSignal)
                    }
                }
            }
        }

        val doc = scope.buildDocument()
        val report = SemanticAuditor.audit(doc, chronicle, theme)
        assertTrue(report.passed, "Expected landmarks & lists to pass audit: ${report.violations}")

        val shell = doc.children.single() as PrimitiveElementNode
        assertEquals("100dvh", shell.inlineStyles["min-block-size"])
        assertEquals("header", (shell.children[0] as PrimitiveElementNode).tag)
        assertEquals("main", (shell.children[1] as PrimitiveElementNode).tag)
        assertEquals("footer", (shell.children[2] as PrimitiveElementNode).tag)

        val main = shell.children[1] as PrimitiveElementNode
        val asideNode = main.children[0] as PrimitiveElementNode
        assertEquals("aside", asideNode.tag)
        assertEquals("Filter Sidebar", asideNode.staticAttrs["aria-label"])
        assertEquals(SurfaceTone.Surface2, asideNode.surfaceContext?.tone)

        val articleNode = main.children[1] as PrimitiveElementNode
        assertEquals("article", articleNode.tag)
        val ulNode = articleNode.children[0] as PrimitiveElementNode
        assertEquals("ul", ulNode.tag)
        assertEquals(2, ulNode.children.size)
        assertTrue(ulNode.children.all { (it as PrimitiveElementNode).tag == "li" })

        val olNode = articleNode.children[1] as PrimitiveElementNode
        assertEquals("ol", olNode.tag)

        val dlNode = articleNode.children[2] as PrimitiveElementNode
        assertEquals("dl", dlNode.tag)
        assertEquals("repeat(2, minmax(0, 1fr))", dlNode.inlineStyles["grid-template-columns"])
        assertEquals(3, dlNode.children.size)
        val reactiveEntry = dlNode.children[1] as PrimitiveElementNode
        val dt = reactiveEntry.children[0] as PrimitiveElementNode
        val dd = reactiveEntry.children[1] as PrimitiveElementNode
        assertEquals("dt", dt.tag)
        assertEquals("dd", dd.tag)
        assertEquals("Healthy", chronicle.readNow { dd.text!!.value })

        chronicle.transact("DegradeStatus") { statusDetail.set("Degraded") }
        assertEquals("Degraded", chronicle.readNow { dd.text!!.value })

        // Duplicate landmarkNav labels must fail a11y.nav-distinct-labels
        val dupNavScope = TopologyScope(id = "doc.dup-nav", theme = theme)
        dupNavScope.landmarkNav("nav.a", "Main".asSignal) { text("nav.a.t", "A".asSignal) }
        dupNavScope.landmarkNav("nav.b", "Main".asSignal) { text("nav.b.t", "B".asSignal) }
        val dupNavReport = SemanticAuditor.audit(dupNavScope.buildDocument(), chronicle, theme)
        assertFalse(dupNavReport.passed)
        assertTrue(dupNavReport.violations.any { it.ruleId == "a11y.nav-distinct-labels" })

        // Validation guards
        assertFailsWith<IllegalArgumentException> { scope.landmarkNav("nav.bad", " ".asSignal) {} }
        assertFailsWith<IllegalArgumentException> { scope.aside("aside.bad", "".asSignal) {} }
        assertFailsWith<IllegalArgumentException> { scope.descriptionList("dl.bad", columns = 0) {} }

        assertNoCssFootguns(doc.children)
    }

    @Test
    fun semanticTableSupportsAriaSortStaticRowsAndReactiveKeyedListHandleRows() {
        val chronicle = Chronicle()
        val theme = ThemeSpec.precision()
        var boundRowsReceipt: Bound<ListHandle<TableRowItem, RowItemContract>>? = null

        val def = BlokDefinition<StructTestStore, StructTestIntent, Unit>(
            id = "blok.struct.table",
            description = "Semantic table test",
            theme = theme,
            intentCodec = StructTestIntentCodec,
            createStore = { StructTestStore(it) },
            intentDescriptors = emptyList(),
            registerInvariants = { _, _ -> },
            transition = { store, intent ->
                when (intent) {
                    StructTestIntent.ToggleSort -> {
                        store.sortDir.set(
                            if (store.sortDir.currentUntracked() == SortDirection.Ascending) {
                                SortDirection.Descending
                            } else {
                                SortDirection.Ascending
                            },
                        )
                    }
                    else -> Unit
                }
                emptyList()
            },
            titleSignal = { constSignal("Services Table") },
            themeModeSignal = { it.themeMode },
            contractFactory = { StructTestContract(it) },
            projections = mapOf(
                ProjectionId.Default to { store ->
                    val c = contract as StructTestContract
                    showWhen("cond.banner", c.bannerVisible) {
                        text("banner.msg", "All systems nominal".asSignal)
                    }
                    button("btn.refresh", c.refresh, "Refresh".asSignal)
                    table(
                        id = "tbl.services",
                        caption = "Service Latencies".asSignal,
                        captionVisuallyHidden = false,
                    ) {
                        thead("tbl.head") {
                            tr("tbl.head.row") {
                                th("th.service", label = "Service".asSignal, scope = TableHeaderScope.Col)
                                th(
                                    id = "th.latency",
                                    scope = TableHeaderScope.Col,
                                    sort = store.sortDir,
                                    align = CellAlign.End,
                                ) {
                                    button("btn.sort.latency", c.sortLatency, "Latency (ms)".asSignal)
                                }
                                th("th.actions", label = "Actions".asSignal, scope = TableHeaderScope.Col, align = CellAlign.End)
                            }
                        }
                        tbody("tbl.body") {
                            boundRowsReceipt = keyed(
                                id = "tbl.rows",
                                handle = c.serviceRows,
                                emptyText = "No active services.",
                            ) { key, itemSig, itemContract ->
                                tr("tbl.row.$key") {
                                    th("tbl.row.$key.name", label = itemSig.map { it.name }, scope = TableHeaderScope.Row)
                                    td("tbl.row.$key.lat", align = CellAlign.End) {
                                        text("tbl.row.$key.lat.txt", itemSig.map { "${it.latencyMs}ms" })
                                    }
                                    td("tbl.row.$key.act", align = CellAlign.End) {
                                        button("tbl.row.$key.btn", itemContract.inspect, "Inspect $key".asSignal)
                                    }
                                }
                            }
                        }
                        tfoot("tbl.foot") {
                            tr("tbl.foot.row") {
                                td("tbl.foot.summary", colSpan = 3) {
                                    text("tbl.foot.txt", "2 services monitored".asSignal)
                                }
                            }
                        }
                    }
                },
            ),
        )

        val instance = def.instantiate(chronicle)
        val doc = instance.document
        val report = SemanticAuditor.audit(doc, chronicle, theme)
        assertTrue(report.passed, "Expected semantic table document to pass audit: ${report.violations}")

        val c = instance.contract as StructTestContract
        assertNotNull(boundRowsReceipt)
        assertEquals(c.serviceRows.id, boundRowsReceipt.handleId)
        assertEquals(listOf(NodeId("tbl.rows")), doc.boundHandles[c.serviceRows.id])
        assertEquals(listOf(NodeId("cond.banner")), doc.boundHandles[c.bannerVisible.id])

        val tableNode = doc.children[2] as PrimitiveElementNode
        assertEquals("table", tableNode.tag)
        val captionNode = tableNode.children[0] as PrimitiveElementNode
        assertEquals("caption", captionNode.tag)
        assertEquals("Service Latencies", chronicle.readNow { captionNode.text!!.value })

        val theadNode = tableNode.children[1] as PrimitiveElementNode
        val headRow = theadNode.children[0] as PrimitiveElementNode
        val latencyTh = headRow.children[1] as PrimitiveElementNode
        assertEquals("col", latencyTh.staticAttrs["scope"])
        assertEquals("ascending", chronicle.readNow { latencyTh.dynamicAttrs.getValue("aria-sort").value })

        chronicle.transact("FlipSort") {
            instance.store.sortDir.set(SortDirection.Descending)
        }
        assertEquals("descending", chronicle.readNow { latencyTh.dynamicAttrs.getValue("aria-sort").value })

        chronicle.transact("ClearSort") {
            instance.store.sortDir.set(SortDirection.None)
        }
        assertEquals("none", chronicle.readNow { latencyTh.dynamicAttrs.getValue("aria-sort").value })

        // Verify keyed row emits a single KeyedListNode(containerTag = "tbody") directly under <table>
        // and updates reactively via KeyedSignal (no wrapper <tbody> or <div>)
        @Suppress("UNCHECKED_CAST")
        val keyedRows = tableNode.children[2] as KeyedListNode<TableRowItem>
        assertEquals("tbody", keyedRows.containerTag)
        val rowSignal = chronicle.keyedSignal("row.svc-a", TableRowItem("svc-a", "Gateway", 12))
        val renderedTr = keyedRows.renderItem("svc-a", rowSignal) as PrimitiveElementNode
        assertEquals("tr", renderedTr.tag)
        val rowHeader = renderedTr.children[0] as PrimitiveElementNode
        assertEquals("th", rowHeader.tag)
        assertEquals("row", rowHeader.staticAttrs["scope"])
        assertEquals("Gateway", chronicle.readNow { rowHeader.text!!.value })
        rowSignal.updateValue(TableRowItem("svc-a", "Edge Gateway", 9))
        assertEquals("Edge Gateway", chronicle.readNow { rowHeader.text!!.value })
        rowSignal.dispose()

        // Verify TableScope.tbodyKeyed emits KeyedListNode(containerTag = "tbody", emptyColSpan = 2) directly
        val directKeyedScope = TopologyScope(id = "doc.direct-keyed-table", theme = theme, contract = c)
        directKeyedScope.table("tbl.direct", caption = "Direct Keyed Table".asSignal) {
            tbodyKeyed("tbl.direct.rows", c.serviceRows, emptyText = "Empty", emptyColSpan = 2) { key, itemSig, itemContract ->
                tr("tbl.direct.row.$key") {
                    td("tbl.direct.row.$key.name") { text("tbl.direct.row.$key.name.txt", itemSig.map { it.name }) }
                    td("tbl.direct.row.$key.act") { button("tbl.direct.row.$key.btn", itemContract.inspect, "Inspect $key".asSignal) }
                }
            }
        }
        val directTable = directKeyedScope.buildDocument().children.single() as PrimitiveElementNode
        @Suppress("UNCHECKED_CAST")
        val directTbody = directTable.children[1] as KeyedListNode<TableRowItem>
        assertEquals("tbody", directTbody.containerTag)
        assertEquals(2, directTbody.emptyColSpan)

        // Visually-hidden caption & static rows
        val staticScope = TopologyScope(id = "doc.static-table", theme = theme)
        staticScope.table("tbl.static", caption = "Hidden Caption".asSignal, captionVisuallyHidden = true) {
            tbody("tbl.static.body") {
                tr("tbl.static.r1") {
                    td("tbl.static.c1") { text("tbl.static.c1.t", "Cell".asSignal) }
                }
            }
        }
        val staticTable = staticScope.buildDocument().children.single() as PrimitiveElementNode
        assertTrue("visually-hidden" in (staticTable.children[0] as PrimitiveElementNode).classes)

        assertFailsWith<IllegalArgumentException> {
            staticScope.table("tbl.bad", caption = "   ".asSignal) {}
        }

        assertNoCssFootguns(doc.children)
    }

    @Test
    fun visuallyHiddenLiveRegionAndShowWhenWireAriaAndConditionalLifecycle() {
        val chronicle = Chronicle()
        val theme = ThemeSpec.editorial()
        val store = StructTestStore(chronicle)
        val contract = StructTestContract(store)
        val srText = chronicle.cell("sr.status", "3 items selected")

        val scope = TopologyScope(id = "doc.a11y", theme = theme, contract = contract)
        scope.visuallyHidden("sr.only", srText)
        scope.visuallyHidden("sr.static", "Static screen reader context".asSignal)
        scope.liveRegion(
            id = "live.status",
            politeness = LivePoliteness.Polite,
            atomic = true,
            busy = store.liveBusy,
        ) {
            text("live.status.msg", "Syncing...".asSignal)
        }
        scope.liveRegion(
            id = "live.alert",
            politeness = LivePoliteness.Assertive,
            atomic = false,
        ) {
            text("live.alert.msg", "Connection lost".asSignal)
        }
        val receipt: Bound<ReadoutHandle<Boolean>> = scope.showWhen(
            id = "cond.readout",
            handle = contract.bannerVisible,
            keepAlive = true,
        ) {
            text("cond.readout.msg", "Visible banner".asSignal)
        }
        scope.showWhen(id = "cond.signal", condition = store.showBanner, keepAlive = false) {
            text("cond.signal.msg", "Lazy branch".asSignal)
        }

        val doc = scope.buildDocument()
        assertEquals(contract.bannerVisible.id, receipt.handleId)
        assertEquals(listOf(NodeId("cond.readout")), doc.boundHandles[contract.bannerVisible.id])

        val srNode = doc.children[0] as PrimitiveElementNode
        assertEquals("span", srNode.tag)
        assertEquals(listOf("visually-hidden"), srNode.classes)
        assertEquals("3 items selected", chronicle.readNow { srNode.text!!.value })

        val politeNode = doc.children[2] as PrimitiveElementNode
        assertEquals("status", politeNode.role)
        assertEquals("polite", politeNode.staticAttrs["aria-live"])
        assertEquals("true", politeNode.staticAttrs["aria-atomic"])
        assertEquals("false", chronicle.readNow { politeNode.dynamicAttrs.getValue("aria-busy").value })

        chronicle.transact("SetBusy") { store.liveBusy.set(true) }
        assertEquals("true", chronicle.readNow { politeNode.dynamicAttrs.getValue("aria-busy").value })

        val alertNode = doc.children[3] as PrimitiveElementNode
        assertEquals("alert", alertNode.role)
        assertEquals("assertive", alertNode.staticAttrs["aria-live"])
        assertEquals("false", alertNode.staticAttrs["aria-atomic"])

        val condKeepAlive = doc.children[4] as ConditionalNode
        assertTrue(condKeepAlive.keepAlive)
        val condLazy = doc.children[5] as ConditionalNode
        assertFalse(condLazy.keepAlive)

        assertNoCssFootguns(doc.children)
    }

    @Test
    fun partTwoPrimitivesAspectBoxPictureInlineTextMeterAndStickyBoxPassAllThemePresets() {
        val chronicle = Chronicle()
        val store = StructTestStore(chronicle)
        val contract = StructTestContract(store)
        val dynamicCode = chronicle.cell("inline.code", "Cmd+K")
        val meterValueText = store.quotaValue.map { "${it}% used" }

        val presets = listOf(
            ThemeSpec.precision(),
            ThemeSpec.editorial(),
            ThemeSpec.saasClean(),
            ThemeSpec.touchKiosk(),
        )

        for (theme in presets) {
            for (mode in listOf(ThemeMode.Dark, ThemeMode.Light)) {
                val scope = TopologyScope(
                    id = "doc.part2.${theme.name}.${mode.name}",
                    theme = theme,
                    themeMode = constSignal(mode),
                )
                scope.stickyBox(
                    id = "sticky.toolbar",
                    insetBlockStart = Space.Sm,
                    layer = SurfaceLayer.Sticky,
                    tone = SurfaceTone.Surface1.asSignal,
                    modifier = StyleModifier.Empty.padding(SpaceToken.Sm),
                ) {
                    text("sticky.title", "Pinned Header".asSignal)
                }
                scope.aspectBox(id = "box.hero", ratio = "16 / 9") {
                    picture(
                        id = "pic.hero",
                        sources = listOf(
                            PictureSource(
                                srcset = "/hero-dark.avif 1x, /hero-dark@2x.avif 2x",
                                media = "(prefers-color-scheme: dark)",
                                type = "image/avif",
                            ),
                            PictureSource(
                                srcset = "/hero.webp",
                                type = "image/webp",
                            ),
                        ),
                        fallbackSrc = "/hero.jpg".asSignal,
                        alt = AltText.Description("Blok reactive architecture overview"),
                        widthPx = 1280,
                        heightPx = 720,
                        fit = MediaFit.Cover,
                    )
                }
                scope.picture(
                    id = "pic.decorative",
                    sources = emptyList(),
                    fallbackSrc = "/pattern.png".asSignal,
                    alt = AltText.Decorative,
                    lazy = false,
                )
                scope.inlineText(id = "rich.shortcut", emphasis = TextEmphasis.Body, tone = TextTone.Primary) {
                    text("Press ".asSignal)
                    kbd(dynamicCode)
                    text(" to open ".asSignal)
                    strong("Command Palette".asSignal)
                    text(", run ".asSignal)
                    code("./gradlew check".asSignal)
                    text(", review ".asSignal)
                    em("audit reports".asSignal)
                    text(", highlight ".asSignal)
                    mark("warnings".asSignal)
                    text(", or read ".asSignal)
                    externalLink("Blok Docs".asSignal, "https://blok.dev/docs")
                    text(".".asSignal)
                }
                scope.meter(
                    id = "meter.quota",
                    value = store.quotaValue,
                    min = 0.0,
                    max = 100.0,
                    low = 30.0,
                    high = 80.0,
                    optimum = 50.0,
                    label = "Token Quota".asSignal,
                    valueText = meterValueText,
                )

                val doc = scope.buildDocument()
                val report = SemanticAuditor.audit(doc, chronicle, theme)
                assertTrue(
                    report.passed,
                    "Part 2 primitives failed audit for theme=${theme.name}, mode=${mode.name}: ${report.violations}",
                )
                assertNoCssFootguns(doc.children)
            }
        }

        // Detailed structural assertions on a single instance
        val theme = ThemeSpec.precision()
        val scope = TopologyScope(id = "doc.part2.detail", theme = theme)
        scope.stickyBox("sticky.1", insetBlockStart = Space.Md, layer = SurfaceLayer.Overlay, tone = SurfaceTone.Elevated.asSignal) {
            text("sticky.1.txt", "Overlay Sticky".asSignal)
        }
        scope.aspectBox("aspect.1", ratio = "4 / 3") {
            picture(
                id = "pic.1",
                sources = listOf(PictureSource("/img.avif", media = "(min-width: 48rem)", type = "image/avif")),
                fallbackSrc = "/img.png".asSignal,
                alt = AltText.Description("Dashboard screenshot"),
                widthPx = 800,
                heightPx = 600,
            )
        }
        scope.inlineText("inline.1", tag = "span") {
            text("Visit ".asSignal)
            externalLink("Example".asSignal, "https://example.com")
        }
        scope.meter(
            id = "meter.1",
            value = store.quotaValue,
            min = 0.0,
            max = 100.0,
            low = 25.0,
            high = 75.0,
            optimum = 50.0,
            label = "Disk Utilization".asSignal,
            valueText = meterValueText,
        )

        val doc = scope.buildDocument()

        val stickyNode = doc.children[0] as PrimitiveElementNode
        assertEquals("sticky", stickyNode.inlineStyles["position"])
        assertEquals(Space.Md.cssValue, stickyNode.inlineStyles["inset-block-start"])
        assertEquals(SurfaceLayer.Overlay.zRank.toString(), stickyNode.inlineStyles["z-index"])
        assertEquals("overlay", stickyNode.staticAttrs["data-blok-layer"])
        assertEquals(SurfaceTone.Elevated, stickyNode.surfaceContext?.tone)

        val aspectNode = doc.children[1] as PrimitiveElementNode
        assertEquals("4 / 3", aspectNode.inlineStyles["aspect-ratio"])
        assertEquals("clip", aspectNode.inlineStyles["overflow"])
        assertFalse(aspectNode.inlineStyles.values.any { it.contains("hidden") })

        val pictureNode = aspectNode.children[0] as PrimitiveElementNode
        assertEquals("picture", pictureNode.tag)
        val sourceNode = pictureNode.children[0] as PrimitiveElementNode
        assertEquals("source", sourceNode.tag)
        assertEquals("/img.avif", sourceNode.staticAttrs["srcset"])
        assertEquals("(min-width: 48rem)", sourceNode.staticAttrs["media"])
        assertEquals("image/avif", sourceNode.staticAttrs["type"])
        val imgNode = pictureNode.children[1] as PrimitiveElementNode
        assertEquals("img", imgNode.tag)
        assertEquals("Dashboard screenshot", imgNode.staticAttrs["alt"])
        assertEquals("800", imgNode.staticAttrs["width"])
        assertEquals("600", imgNode.staticAttrs["height"])
        assertEquals("lazy", imgNode.staticAttrs["loading"])

        val inlineNode = doc.children[2] as PrimitiveElementNode
        assertEquals("span", inlineNode.tag)
        val linkNode = inlineNode.children[1] as PrimitiveElementNode
        assertEquals("a", linkNode.tag)
        assertEquals("https://example.com", linkNode.staticAttrs["href"])
        assertEquals("_blank", linkNode.staticAttrs["target"])
        assertEquals("noopener noreferrer", linkNode.staticAttrs["rel"])
        assertEquals("true", linkNode.staticAttrs["data-blok-external"])

        val meterField = doc.children[3] as PrimitiveElementNode
        val meterHeader = meterField.children[0] as PrimitiveElementNode
        val meterLabel = meterHeader.children[0] as PrimitiveElementNode
        assertEquals("label", meterLabel.tag)
        assertEquals("meter.1", meterLabel.staticAttrs["for"])
        val meterEl = meterField.children[1] as PrimitiveElementNode
        assertEquals("meter", meterEl.tag)
        assertEquals("0", meterEl.staticAttrs["min"])
        assertEquals("100", meterEl.staticAttrs["max"])
        assertEquals("25", meterEl.staticAttrs["low"])
        assertEquals("75", meterEl.staticAttrs["high"])
        assertEquals("50", meterEl.staticAttrs["optimum"])
        assertEquals("64.5", chronicle.readNow { meterEl.dynamicAttrs.getValue("value").value })
        assertEquals("64.5% used", chronicle.readNow { meterEl.dynamicAttrs.getValue("aria-valuetext").value })

        chronicle.transact("UpdateMeter") { store.quotaValue.set(92.5) }
        assertEquals("92.5", chronicle.readNow { meterEl.dynamicAttrs.getValue("value").value })
        assertEquals("92.5% used", chronicle.readNow { meterEl.dynamicAttrs.getValue("aria-valuetext").value })

        // Verify externalLink inside contracted document passes SemanticAuditor without triggering contract.unregistered-interactive
        val contractedScope = TopologyScope(id = "doc.contracted.link", theme = theme, contract = contract)
        contractedScope.button("b.ref", contract.refresh, "Refresh".asSignal)
        contractedScope.button("b.sort", contract.sortLatency, "Sort".asSignal)
        contractedScope.showWhen("b.vis", contract.bannerVisible) {
            inlineText("b.inline") {
                text("See ".asSignal)
                externalLink("Reference".asSignal, "https://blok.dev")
            }
        }
        contractedScope.keyed("b.rows", contract.serviceRows) { key, _, itemContract ->
            button("b.row.$key", itemContract.inspect, "Inspect $key".asSignal)
        }
        val contractedReport = SemanticAuditor.audit(contractedScope.buildDocument(), chronicle, theme)
        assertTrue(
            contractedReport.passed,
            "External link in inlineText should not fail contract audit: ${contractedReport.violations}",
        )

        // Validation guards
        assertFailsWith<IllegalArgumentException> { scope.aspectBox("bad.ratio", "  ") {} }
        assertFailsWith<IllegalArgumentException> { PictureSource(srcset = "   ") }
        assertFailsWith<IllegalArgumentException> {
            scope.picture("bad.alt", emptyList(), "/a.png".asSignal, AltText.Description("   "))
        }
        assertFailsWith<IllegalArgumentException> {
            scope.picture("bad.w", emptyList(), "/a.png".asSignal, AltText.Decorative, widthPx = 0)
        }
        assertFailsWith<IllegalArgumentException> {
            scope.inlineText("bad.xss") { externalLink("Click".asSignal, "javascript:alert(1)") }
        }
        assertFailsWith<IllegalArgumentException> {
            scope.meter("bad.bounds", value = 10.0.asSignal, min = 50.0, max = 10.0, label = "Bad".asSignal)
        }
        assertFailsWith<IllegalArgumentException> {
            scope.meter("bad.lowhigh", value = 10.0.asSignal, min = 0.0, max = 100.0, low = 80.0, high = 20.0, label = "Bad".asSignal)
        }
    }

    @Test
    fun showWhenAndTbodyKeyedForwardViewTransitionFlag() {
        val chronicle = Chronicle()
        val theme = ThemeSpec.synthesize()
        val visibleCell = chronicle.cell("visible", true)
        val readout = ReadoutHandle<Boolean>(id = HandleId("ro.vis"), value = visibleCell)
        val rowsHandle = ListHandle<TableRowItem, RowItemContract>(
            id = HandleId("tbl.vt.rows"),
            items = constSignal(listOf(TableRowItem("r1", "gateway", 12))),
            keyOf = { it.id },
            itemContract = { key, itemSig -> RowItemContract(key, itemSig) },
        )

        val scope = TopologyScope(id = "doc.vt.struct", theme = theme)
        scope.showWhen(id = "sw.sig.default", condition = visibleCell) {
            text("sw.sig.default.txt", "A".asSignal)
        }
        scope.showWhen(id = "sw.sig.vt", condition = visibleCell, viewTransition = true) {
            text("sw.sig.vt.txt", "B".asSignal)
        }
        scope.showWhen(id = "sw.ro.default", handle = readout) {
            text("sw.ro.default.txt", "C".asSignal)
        }
        scope.showWhen(id = "sw.ro.vt", handle = readout, viewTransition = true) {
            text("sw.ro.vt.txt", "D".asSignal)
        }
        scope.table(id = "tbl.vt", caption = "Rows".asSignal) {
            tbodyKeyed(id = "tbl.vt.body.default", handle = rowsHandle) { key, _, rowContract ->
                tr(id = "tbl.vt.def.$key") {
                    td(id = "tbl.vt.def.$key.c") { text("tbl.vt.def.$key.txt", rowContract.nameReadout.value) }
                }
            }
            tbodyKeyed(id = "tbl.vt.body.vt", handle = rowsHandle, viewTransition = true) { key, _, rowContract ->
                tr(id = "tbl.vt.row.$key") {
                    td(id = "tbl.vt.row.$key.c") { text("tbl.vt.row.$key.txt", rowContract.nameReadout.value) }
                }
            }
        }

        val doc = scope.buildDocument()
        val conditionals = doc.children.filterIsInstance<ConditionalNode>().associateBy { it.id.value }
        assertFalse(conditionals.getValue("sw.sig.default").viewTransition)
        assertTrue(conditionals.getValue("sw.sig.vt").viewTransition)
        assertFalse(conditionals.getValue("sw.ro.default").viewTransition)
        assertTrue(conditionals.getValue("sw.ro.vt").viewTransition)

        val tableNode = doc.children.filterIsInstance<PrimitiveElementNode>().single { it.id.value == "tbl.vt" }
        val keyedBodies = tableNode.children.filterIsInstance<KeyedListNode<*>>().associateBy { it.id.value }
        assertFalse(keyedBodies.getValue("tbl.vt.body.default").viewTransition)
        assertTrue(keyedBodies.getValue("tbl.vt.body.vt").viewTransition)
    }

    private fun assertNoCssFootguns(nodes: List<SemanticNode>) {
        val rawViewportRegex = Regex("(?:^|[^a-zA-Z])(vw|vh)(?:$|[^a-zA-Z])", RegexOption.IGNORE_CASE)
        for (node in nodes) {
            when (node) {
                is PrimitiveElementNode -> {
                    for ((prop, value) in node.inlineStyles) {
                        assertFalse(
                            prop.startsWith("overflow") && value.contains("hidden", ignoreCase = true),
                            "Node '${node.id.value}' must never emit overflow: hidden ($prop: $value)",
                        )
                        assertFalse(
                            rawViewportRegex.containsMatchIn(value),
                            "Node '${node.id.value}' must never emit raw vw/vh units ($prop: $value)",
                        )
                    }
                    assertNoCssFootguns(node.children)
                }
                is ConditionalNode -> assertNoCssFootguns(node.content)
                else -> Unit
            }
        }
    }
}
