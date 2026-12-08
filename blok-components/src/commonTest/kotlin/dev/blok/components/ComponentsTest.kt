@file:OptIn(BlokInternal::class)

package dev.blok.components

import dev.blok.BlokInternal
import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.NodeId
import dev.blok.chronicle.constSignal
import dev.blok.contract.ActionHandle
import dev.blok.contract.BlokContract
import dev.blok.contract.Bound
import dev.blok.contract.ProjectionId
import dev.blok.contract.TextFieldHandle
import dev.blok.primitives.text
import dev.blok.spec.BlokDefinition
import dev.blok.spec.BlokStore
import dev.blok.spec.IntentCodec
import dev.blok.spec.SemanticAuditor
import dev.blok.style.SpaceToken
import dev.blok.style.StyleModifier
import dev.blok.style.SurfaceLayer
import dev.blok.style.SurfaceTone
import dev.blok.style.ThemeMode
import dev.blok.style.ThemeSpec
import dev.blok.topology.KeyedListNode
import dev.blok.topology.PrimitiveElementNode
import dev.blok.topology.SemanticNode
import dev.blok.topology.SvgNode
import dev.blok.topology.TopologyScope
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private data class WorkerRow(
    val id: String,
    val region: String,
    val status: String,
    val loadPct: String,
    val owner: String,
)

private sealed interface CompIntent {
    data class SetQuery(val value: String) : CompIntent
    data object PromoteCanary : CompIntent
    data object PauseCanary : CompIntent
    data object RunAudit : CompIntent
    data object ExportCsv : CompIntent
    data object SaveAll : CompIntent
    data object DiscardAll : CompIntent
}

private object CompIntentCodec : IntentCodec<CompIntent> {
    override fun intentName(intent: CompIntent): String = when (intent) {
        is CompIntent.SetQuery -> "SetQuery"
        CompIntent.PromoteCanary -> "PromoteCanary"
        CompIntent.PauseCanary -> "PauseCanary"
        CompIntent.RunAudit -> "RunAudit"
        CompIntent.ExportCsv -> "ExportCsv"
        CompIntent.SaveAll -> "SaveAll"
        CompIntent.DiscardAll -> "DiscardAll"
    }

    override fun encodePayload(intent: CompIntent): String = "{}"

    override fun decode(intentName: String, payloadJson: String): CompIntent = CompIntent.RunAudit
}

private class CompStore(chronicle: Chronicle) : BlokStore(chronicle, "comp") {
    val themeMode by cell(ThemeMode.Dark)
    val query by cell("")
    val statusLabel by cell("Rolling")
    val progressPct by cell(64)
    val metricValue by cell("99.94%")
    val metricDetail by cell("Last 24h")
    val alertMessage by cell("Canary rollout is healthy across 3 regions.")
    val activeWorkers by cell("12")
    val rows by cell(
        listOf(
            WorkerRow("w1", "us-east", "Healthy", "48%", "ops-a"),
            WorkerRow("w2", "eu-west", "Warming", "72%", "ops-b"),
        ),
    )
}

private class CompContract(store: CompStore) : BlokContract() {
    val search = textField<CompIntent>(
        id = "cmd.search",
        value = store.query,
        description = "Filter workstreams",
    ) { CompIntent.SetQuery(it) }

    val promote = action<CompIntent>(
        id = "work.promote",
        description = "Promote canary",
    ) { CompIntent.PromoteCanary }

    val pause = action<CompIntent>(
        id = "work.pause",
        description = "Pause canary",
    ) { CompIntent.PauseCanary }

    val runAudit = action<CompIntent>(
        id = "cmd.audit",
        description = "Run audit",
    ) { CompIntent.RunAudit }

    val exportCsv = action<CompIntent>(
        id = "cmd.export",
        description = "Export metrics",
    ) { CompIntent.ExportCsv }

    val saveAll = action<CompIntent>(
        id = "bar.save",
        description = "Save changes",
    ) { CompIntent.SaveAll }

    val discardAll = action<CompIntent>(
        id = "bar.discard",
        description = "Discard changes",
    ) { CompIntent.DiscardAll }
}

class ComponentsTest {

    @Test
    fun allComponentsBindContractReactToSignalsAndPassSemanticAuditor() {
        val theme = ThemeSpec.synthesize()
        val capturedCommandReceipt = mutableListOf<Bound<TextFieldHandle<CompIntent>>>()
        val capturedWorkstreamReceipt = mutableListOf<Bound<ActionHandle<CompIntent>>>()

        val definition = BlokDefinition<CompStore, CompIntent, Unit>(
            id = "blok.components.suite",
            description = "Full component library verification",
            theme = theme,
            intentCodec = CompIntentCodec,
            createStore = { CompStore(it) },
            intentDescriptors = emptyList(),
            registerInvariants = { _, _ -> },
            transition = { store, intent ->
                when (intent) {
                    is CompIntent.SetQuery -> store.query.set(intent.value)
                    CompIntent.PromoteCanary -> {
                        store.statusLabel.set("Promoted")
                        store.progressPct.set(100)
                        store.alertMessage.set("Canary promoted to 100%.")
                    }
                    CompIntent.PauseCanary -> store.statusLabel.set("Paused")
                    CompIntent.RunAudit -> store.activeWorkers.set("16")
                    CompIntent.ExportCsv -> store.metricDetail.set("Exported just now")
                    CompIntent.SaveAll -> store.metricValue.set("100.0%")
                    CompIntent.DiscardAll -> store.rows.set(emptyList())
                }
                emptyList()
            },
            titleSignal = { constSignal("Operations Console") },
            themeModeSignal = { it.themeMode },
            contractFactory = { CompContract(it) },
            projections = mapOf(
                ProjectionId.Default to { store ->
                    val c = contract as CompContract
                    capturedCommandReceipt += commandBar(
                        id = "cmd.bar",
                        searchHandle = c.search,
                        searchLabel = "Filter",
                        searchPlaceholder = "Search workers...",
                        actions = listOf(
                            c.runAudit to "Run Audit",
                            c.exportCsv to "Export CSV",
                        ),
                    )
                    statusBadge(
                        id = "badge.reactive",
                        label = store.statusLabel,
                        tone = BadgeTone.Info,
                    )
                    statusBadge(
                        id = "badge.static",
                        label = "OKLCH Verified",
                        tone = BadgeTone.Success,
                    )
                    alertBanner(
                        id = "alert.reactive",
                        title = "Rollout Status",
                        message = store.alertMessage,
                        tone = BadgeTone.Warning,
                    )
                    alertBanner(
                        id = "alert.static",
                        title = "Zero Privilege",
                        message = "All components compose blok-primitives only.",
                        tone = BadgeTone.Neutral,
                    )
                    metricCard(
                        id = "metric.uptime",
                        label = "Cluster Uptime",
                        value = store.metricValue,
                        detail = store.metricDetail,
                        tone = SurfaceTone.Surface2,
                        badgeText = store.statusLabel,
                        badgeTone = BadgeTone.Success,
                    )
                    progressBar(
                        id = "prog.rollout",
                        label = "Rollout Completion",
                        value = store.progressPct,
                        max = 100,
                        suffix = "%",
                        tone = BadgeTone.Info,
                    )
                    statStrip(
                        id = "stats.main",
                        items = listOf(
                            StatItem(
                                id = "workers",
                                label = "Active Workers",
                                value = store.activeWorkers,
                                detail = constSignal("3 availability zones"),
                                tone = BadgeTone.Info,
                            ),
                            StatItem(
                                id = "errors",
                                label = "Error Budget",
                                value = constSignal("0.02%"),
                                tone = BadgeTone.Success,
                            ),
                        ),
                    )
                    capturedWorkstreamReceipt += workstreamCard(
                        id = "ws.canary",
                        title = "Canary Wave 3",
                        subtitle = "Progressive traffic shift",
                        statusLabel = store.statusLabel,
                        statusTone = BadgeTone.Info,
                        progress = store.progressPct,
                        primaryAction = c.promote,
                        primaryLabel = "Promote",
                        secondaryAction = c.pause,
                        secondaryLabel = "Pause",
                    )
                    dataTable(
                        id = "tbl.workers",
                        caption = "Regional Workers",
                        items = store.rows,
                        columns = listOf(
                            DataColumn("id", "ID") { it.id },
                            DataColumn("region", "Region") { it.region },
                            DataColumn("status", "Status") { it.status },
                            DataColumn("load", "Load") { it.loadPct },
                            DataColumn("owner", "Owner") { it.owner },
                        ),
                        keyOf = { it.id },
                        emptyText = "No active workers.",
                    )
                    accordionGroup(
                        id = "acc.runbooks",
                        items = listOf(
                            AccordionItem(
                                id = "rollback",
                                title = "Rollback Procedure",
                                initiallyOpen = true,
                            ) {
                                text("acc.rollback.txt", "Pause rollout and drain canary pods.")
                            },
                            AccordionItem(
                                id = "escalation",
                                title = "Escalation Policy",
                                initiallyOpen = false,
                            ) {
                                text("acc.esc.txt", "Page on-call SRE lead.")
                            },
                        ),
                    )
                    bottomActionBar(
                        id = "bar.bottom",
                        actions = listOf(
                            c.saveAll to "Save Changes",
                            c.discardAll to "Discard Changes",
                        ),
                    )
                },
            ),
        )

        val instance = definition.instantiate()
        val chronicle = instance.chronicle
        val doc = instance.document
        val c = instance.contract as CompContract

        // Clean SemanticAuditor pass (0 violations)
        val report = SemanticAuditor.audit(doc, chronicle, theme)
        assertTrue(report.passed, "Expected zero audit violations, got: ${report.violations}")
        assertEquals(0, report.violations.size)

        // Bound<H> receipts and document handle registry
        assertEquals(Bound<TextFieldHandle<CompIntent>>(c.search.id), capturedCommandReceipt.single())
        assertEquals(Bound<ActionHandle<CompIntent>>(c.promote.id), capturedWorkstreamReceipt.single())
        assertEquals(listOf(NodeId("cmd.bar.search")), doc.boundHandles[c.search.id])
        assertEquals(listOf(NodeId("cmd.bar.action.0")), doc.boundHandles[c.runAudit.id])
        assertEquals(listOf(NodeId("cmd.bar.action.1")), doc.boundHandles[c.exportCsv.id])
        assertEquals(listOf(NodeId("ws.canary.primary")), doc.boundHandles[c.promote.id])
        assertEquals(listOf(NodeId("ws.canary.secondary")), doc.boundHandles[c.pause.id])
        assertEquals(listOf(NodeId("bar.bottom.action.0")), doc.boundHandles[c.saveAll.id])
        assertEquals(listOf(NodeId("bar.bottom.action.1")), doc.boundHandles[c.discardAll.id])

        // Inspect structural primitives produced by components
        val nodesById = flattenNodes(doc.children).associateBy { it.id.value }

        val badgeReactiveSurface = nodesById.getValue("badge.reactive") as PrimitiveElementNode
        assertEquals(SurfaceTone.Info, badgeReactiveSurface.surfaceContext?.tone)
        assertEquals("info", badgeReactiveSurface.staticAttrs["data-blok-surface"])
        val badgeReactiveText = nodesById.getValue("badge.reactive.label") as PrimitiveElementNode
        assertEquals("Rolling", chronicle.readNow { badgeReactiveText.text!!.value })

        val metricVal = nodesById.getValue("metric.uptime.value") as PrimitiveElementNode
        assertEquals("99.94%", chronicle.readNow { metricVal.text!!.value })

        val progressReadout = nodesById.getValue("prog.rollout.readout") as PrimitiveElementNode
        assertEquals("64%", chronicle.readNow { progressReadout.text!!.value })
        val progressSvg = nodesById.getValue("prog.rollout.track") as SvgNode
        val fillRect = progressSvg.shapes[1]
        assertEquals("var(--blok-tone-info-border)", fillRect.staticAttrs["fill"])
        assertEquals("64", chronicle.readNow { fillRect.dynamicAttrs.getValue("width").value })
        assertEquals("64", chronicle.readNow { fillRect.dynamicAttrs.getValue("aria-valuenow").value })

        // Wide dataTable (> 3 columns) wraps body in scrollBox
        val tableScroll = nodesById["tbl.workers.scroll"] as? PrimitiveElementNode
        assertNotNull(tableScroll, "Wide table with 5 columns should wrap inside scrollBox")
        val keyedRows = nodesById.getValue("tbl.workers.rows") as KeyedListNode<*>
        assertEquals(2, chronicle.readNow { keyedRows.items.value.size })

        // Accordion group produces native <details> with open attribute on first item only
        val accOpen = nodesById.getValue("acc.runbooks.rollback") as PrimitiveElementNode
        val accClosed = nodesById.getValue("acc.runbooks.escalation") as PrimitiveElementNode
        assertEquals("details", accOpen.tag)
        assertEquals("", accOpen.staticAttrs["open"])
        assertEquals("details", accClosed.tag)
        assertNull(accClosed.staticAttrs["open"])

        // Bottom action bar uses SurfaceLayer.Sticky and TargetDensity.Comfortable (44px)
        val bottomBar = nodesById.getValue("bar.bottom") as PrimitiveElementNode
        assertEquals(SurfaceLayer.Sticky, bottomBar.surfaceContext?.layer)
        assertEquals("44px", bottomBar.inlineStyles["--blok-target-min"])
        val primaryBarBtn = nodesById.getValue("bar.bottom.action.0") as PrimitiveElementNode
        assertEquals("44px", primaryBarBtn.inlineStyles["--blok-target-min"])

        // Verify subscribeBinding tracks DerivedComponentSignal dependencies across transactions
        val observedWidths = mutableListOf<String?>()
        val widthBinding = chronicle.subscribeBinding("test.prog.width") {
            observedWidths += fillRect.dynamicAttrs.getValue("width").value
        }

        // Dispatch intents and verify reactive signal propagation
        instance.dispatch(CompIntent.PromoteCanary)
        assertEquals("Promoted", chronicle.readNow { badgeReactiveText.text!!.value })
        assertEquals("100%", chronicle.readNow { progressReadout.text!!.value })
        assertEquals("100", chronicle.readNow { fillRect.dynamicAttrs.getValue("width").value })
        assertEquals("100", chronicle.readNow { fillRect.dynamicAttrs.getValue("aria-valuenow").value })
        assertEquals(listOf<String?>("64", "100"), observedWidths)
        widthBinding.dispose()

        val alertMsg = nodesById.getValue("alert.reactive.message") as PrimitiveElementNode
        assertEquals("Canary promoted to 100%.", chronicle.readNow { alertMsg.text!!.value })

        instance.dispatch(CompIntent.RunAudit)
        val statWorkers = nodesById.getValue("stats.main.workers.value") as PrimitiveElementNode
        assertEquals("16", chronicle.readNow { statWorkers.text!!.value })

        instance.dispatch(CompIntent.SaveAll)
        assertEquals("100.0%", chronicle.readNow { metricVal.text!!.value })

        // Clear rows via DiscardAll and verify keyed table empties cleanly & still audits with 0 errors
        instance.dispatch(CompIntent.DiscardAll)
        assertEquals(0, chronicle.readNow { keyedRows.items.value.size })
        val postClearAudit = SemanticAuditor.audit(doc, chronicle, theme)
        assertTrue(postClearAudit.passed, "Audit should pass after reactive updates: ${postClearAudit.violations}")

        // Verify zero CSS footguns across the entire tree
        assertNoCssFootguns(doc.children)
    }

    @Test
    fun lightModeAndEdgeCasesPassAuditAndEnforceGuards() {
        val chronicle = Chronicle()
        val theme = ThemeSpec.synthesize()
        val valueCell = chronicle.cell("edge.prog", 150)
        val rowsCell = chronicle.cell("edge.rows", listOf("alpha"))
        val scope = TopologyScope(
            id = "doc.edge",
            theme = theme,
            themeMode = constSignal(ThemeMode.Light),
        )

        // Clamping test (> max and < 0) and non-100 max scaling
        scope.progressBar(
            id = "prog.clamped",
            label = "Quota",
            value = valueCell,
            max = 80,
            suffix = "%",
            tone = BadgeTone.Danger,
        )
        scope.progressBar(
            id = "prog.units",
            label = "Shards",
            value = constSignal(3),
            max = 5,
            suffix = "/5",
            tone = BadgeTone.Success,
        )

        // Narrow table (<= 3 columns) should NOT emit a scrollBox wrapper
        scope.dataTable(
            id = "tbl.narrow",
            caption = "Narrow Table",
            items = rowsCell,
            columns = listOf(DataColumn("name", "Name") { it }),
            keyOf = { it },
            modifier = StyleModifier.Empty.padding(SpaceToken.Sm),
        )

        val doc = scope.buildDocument()
        val audit = SemanticAuditor.audit(doc, chronicle, theme)
        assertTrue(audit.passed, "Expected light-mode edge cases to pass audit: ${audit.violations}")

        val nodesById = flattenNodes(doc.children).associateBy { it.id.value }
        val clampedSvg = nodesById.getValue("prog.clamped.track") as SvgNode
        val clampedRect = clampedSvg.shapes[1]
        assertEquals("100", chronicle.readNow { clampedRect.dynamicAttrs.getValue("width").value })
        assertEquals("80", chronicle.readNow { clampedRect.dynamicAttrs.getValue("aria-valuenow").value })

        chronicle.transact("ClampNegative") { valueCell.set(-12) }
        assertEquals("0", chronicle.readNow { clampedRect.dynamicAttrs.getValue("width").value })
        assertEquals("0", chronicle.readNow { clampedRect.dynamicAttrs.getValue("aria-valuenow").value })

        val unitsReadout = nodesById.getValue("prog.units.readout") as PrimitiveElementNode
        assertEquals("3/5", chronicle.readNow { unitsReadout.text!!.value })

        assertNull(nodesById["tbl.narrow.scroll"])
        assertNotNull(nodesById["tbl.narrow.rows"])

        // Parameter validation guards
        assertFailsWith<IllegalArgumentException> {
            scope.metricCard("bad.metric", label = "   ", value = constSignal("1"))
        }
        assertFailsWith<IllegalArgumentException> {
            scope.progressBar("bad.prog", label = "CPU", value = constSignal(10), max = 0)
        }
        assertFailsWith<IllegalArgumentException> {
            scope.alertBanner("bad.alert", title = "", message = "Oops")
        }
        assertFailsWith<IllegalArgumentException> {
            scope.statStrip("bad.strip", emptyList())
        }
        assertFailsWith<IllegalArgumentException> {
            scope.dataTable(
                id = "bad.table",
                caption = "Empty Cols",
                items = constSignal(emptyList<String>()),
                columns = emptyList(),
                keyOf = { it },
            )
        }
        assertFailsWith<IllegalArgumentException> {
            scope.bottomActionBar<CompIntent>("bad.bar", emptyList())
        }
        assertFailsWith<IllegalArgumentException> {
            scope.accordionGroup("bad.acc", emptyList())
        }
        val dummyAction = ActionHandle<CompIntent>(
            id = dev.blok.contract.HandleId("dummy.action"),
            intent = { CompIntent.RunAudit },
        )
        assertFailsWith<IllegalArgumentException> {
            scope.workstreamCard(
                id = "bad.ws",
                title = "Valid",
                subtitle = "",
                statusLabel = constSignal("Ok"),
                progress = constSignal(50),
                primaryAction = dummyAction,
                primaryLabel = "Go",
                secondaryAction = dummyAction,
                secondaryLabel = "   ",
            )
        }
    }

    private fun flattenNodes(nodes: List<SemanticNode>): List<SemanticNode> {
        val result = mutableListOf<SemanticNode>()
        fun visit(node: SemanticNode) {
            result += node
            if (node is PrimitiveElementNode) {
                node.children.forEach(::visit)
            }
        }
        nodes.forEach(::visit)
        return result
    }

    private fun assertNoCssFootguns(nodes: List<SemanticNode>) {
        val rawHexRegex = Regex("#[0-9a-fA-F]{3,8}")
        val viewportUnitRegex = Regex("(?<![a-zA-Z])(vw|vh)(?![a-zA-Z])", RegexOption.IGNORE_CASE)
        val physicalProps = setOf(
            "margin-left",
            "margin-right",
            "padding-left",
            "padding-right",
            "border-left",
            "border-right",
            "left",
            "right",
        )

        fun walk(node: SemanticNode) {
            when (node) {
                is PrimitiveElementNode -> {
                    for ((prop, value) in node.inlineStyles) {
                        val lowerProp = prop.lowercase()
                        val lowerVal = value.lowercase()
                        assertFalse(lowerProp == "z-index", "Numeric z-index forbidden on ${node.id.value}")
                        assertFalse(lowerProp == "float", "CSS float forbidden on ${node.id.value}")
                        assertFalse(lowerProp in physicalProps, "Physical property '$prop' forbidden on ${node.id.value}")
                        assertFalse(
                            lowerProp == "overflow" && lowerVal == "hidden",
                            "overflow: hidden forbidden on ${node.id.value}",
                        )
                        assertFalse(
                            viewportUnitRegex.containsMatchIn(value),
                            "Raw vw/vh forbidden on ${node.id.value}: $prop=$value",
                        )
                        assertFalse(
                            rawHexRegex.containsMatchIn(value),
                            "Raw hex color forbidden on ${node.id.value}: $prop=$value",
                        )
                    }
                    node.children.forEach(::walk)
                }
                is SvgNode -> {
                    for ((prop, value) in node.inlineStyles) {
                        assertFalse(rawHexRegex.containsMatchIn(value), "Raw hex forbidden in svg style: $prop=$value")
                        assertFalse(viewportUnitRegex.containsMatchIn(value), "Raw vw/vh forbidden in svg style: $prop=$value")
                    }
                }
                else -> Unit
            }
        }

        nodes.forEach(::walk)
    }
}
