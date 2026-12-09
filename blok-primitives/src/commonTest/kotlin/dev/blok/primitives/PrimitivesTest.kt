@file:OptIn(BlokInternal::class)

package dev.blok.primitives

import dev.blok.BlokInternal
import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.InvariantVerdict
import dev.blok.chronicle.NodeId
import dev.blok.chronicle.Signal
import dev.blok.chronicle.SimulationVerdict
import dev.blok.chronicle.TransactionOutcome
import dev.blok.chronicle.asSignal
import dev.blok.chronicle.constSignal
import dev.blok.chronicle.map
import dev.blok.contract.ActionHandle
import dev.blok.contract.BlokContract
import dev.blok.contract.Bound
import dev.blok.contract.ChoiceHandle
import dev.blok.contract.ChoiceHandleOption
import dev.blok.contract.HandleId
import dev.blok.contract.ListHandle
import dev.blok.contract.OverlayHandle
import dev.blok.contract.ProjectionId
import dev.blok.contract.RangeFieldHandle
import dev.blok.contract.ReadoutHandle
import dev.blok.contract.TextFieldHandle
import dev.blok.spec.BlokDefinition
import dev.blok.spec.BlokStore
import dev.blok.spec.IntentCodec
import dev.blok.spec.SemanticAuditor
import dev.blok.style.AltText
import dev.blok.style.ApcaContrastTier
import dev.blok.style.Ch
import dev.blok.style.FlexAlign
import dev.blok.style.FlexDirection
import dev.blok.style.FlexJustify
import dev.blok.style.Fr
import dev.blok.style.MediaFit
import dev.blok.style.Oklch
import dev.blok.style.Px
import dev.blok.style.Radii
import dev.blok.style.Rem
import dev.blok.style.RepeatAutoFit
import dev.blok.style.Space
import dev.blok.style.SurfaceContext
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

private enum class DensityChoice {
    Compact,
    Standard,
}

private sealed interface PrimTestIntent {
    data object Deploy : PrimTestIntent
    data class UpdateQuery(val query: String) : PrimTestIntent
    data class SetThreshold(val value: Int) : PrimTestIntent
    data class SelectDensity(val density: DensityChoice) : PrimTestIntent
    data object CloseOverlay : PrimTestIntent
    data class ToggleItem(val itemId: String) : PrimTestIntent
}

private object PrimTestIntentCodec : IntentCodec<PrimTestIntent> {
    override fun intentName(intent: PrimTestIntent): String = when (intent) {
        PrimTestIntent.Deploy -> "Deploy"
        is PrimTestIntent.UpdateQuery -> "UpdateQuery"
        is PrimTestIntent.SetThreshold -> "SetThreshold"
        is PrimTestIntent.SelectDensity -> "SelectDensity"
        PrimTestIntent.CloseOverlay -> "CloseOverlay"
        is PrimTestIntent.ToggleItem -> "ToggleItem"
    }

    override fun encodePayload(intent: PrimTestIntent): String = "{}"

    override fun decode(intentName: String, payloadJson: String): PrimTestIntent =
        PrimTestIntent.Deploy
}

private class PrimItemContract(
    itemId: String,
    itemSignal: Signal<String>,
) : BlokContract() {
    val label = readout("item.label.$itemId", itemSignal.map { it.uppercase() })
    val toggle = action("item.toggle.$itemId") { PrimTestIntent.ToggleItem(itemId) }
}

private class PrimTestStore(chronicle: Chronicle) : BlokStore(chronicle, "prim") {
    val query by cell("")
    val threshold by cell(42)
    val density by cell(DensityChoice.Standard)
    val dialogOpen by cell(true)
    val popoverOpen by cell(false)
    val deployEnabled by cell(true)
    val deployPending by cell(false)
    val themeMode by cell(ThemeMode.Dark)
    val items by cell(listOf("alpha", "beta"))
}

private class PrimTestContract(store: PrimTestStore) : BlokContract() {
    val deploy = action<PrimTestIntent>(
        id = "deploy",
        additionalEnabled = store.deployEnabled,
        pending = store.deployPending,
        description = "Deploy cluster",
    ) { PrimTestIntent.Deploy }

    val queryInput = textField<PrimTestIntent>(
        id = "query",
        value = store.query,
        description = "Filter query",
    ) { PrimTestIntent.UpdateQuery(it) }

    val thresholdSlider = rangeField<PrimTestIntent>(
        id = "threshold",
        value = store.threshold,
        min = 0,
        max = 100,
        step = 5,
        description = "Alert threshold",
    ) { PrimTestIntent.SetThreshold(it) }

    val densityChoice = choice<DensityChoice, PrimTestIntent>(
        id = "density",
        selected = store.density,
        options = listOf(
            ChoiceHandleOption(DensityChoice.Compact, "Compact", "compact"),
            ChoiceHandleOption(DensityChoice.Standard, "Standard", "standard"),
        ),
        description = "Layout density",
    ) { PrimTestIntent.SelectDensity(it) }

    val confirmDialog = overlay<PrimTestIntent>(
        id = "confirm.dialog",
        isOpen = store.dialogOpen,
        modal = true,
        required = true,
    ) { PrimTestIntent.CloseOverlay }

    val helpPopover = overlay<PrimTestIntent>(
        id = "help.popover",
        isOpen = store.popoverOpen,
        modal = false,
        required = true,
    ) { PrimTestIntent.CloseOverlay }

    val thresholdReadout = readout(
        id = "threshold.readout",
        value = store.threshold,
        required = true,
    ) { "$it%" }

    val itemList = list(
        id = "items",
        items = store.items,
        keyOf = { it },
    ) { key, itemSig -> PrimItemContract(key, itemSig) }
}

class PrimitivesTest {

    @Test
    fun layoutPrimitivesPropagateSurfaceContextAndAvoidCssFootguns() {
        val theme = ThemeSpec.synthesize()
        val scope = TopologyScope(id = "doc.layout", theme = theme)

        scope.surface(
            id = "surf.outer",
            tone = SurfaceTone.Surface2.asSignal,
            layer = SurfaceLayer.Raised,
            padding = Space.Lg,
            radius = Radii.Lg,
            ariaLabel = "Outer Panel".asSignal,
        ) {
            row(
                id = "row.main",
                gap = Space.Md,
                align = FlexAlign.Center,
                justify = FlexJustify.Between,
                wrap = true,
                padding = Space.Sm,
            ) {
                column(id = "col.left", gap = Space.Xs, padding = Space.Xs) {
                    text("col.label", "Nested".asSignal)
                }
                divider("div.vert", vertical = true)
                spacer("sp.1", Space.Sm)
            }

            grid(
                id = "grid.tracks",
                columns = listOf(Fr(1.0), Fr(2.0)),
                gap = Space.Md,
                rowGap = Space.Sm,
            ) {
                subgrid(id = "sub.1", spanColumns = 2, gap = Space.Xs) {
                    text("sub.text", "Aligned".asSignal)
                }
            }

            grid(id = "grid.autofit", columns = RepeatAutoFit(Rem(16.0))) {
                text("autofit.item", "Card".asSignal)
            }

            scrollBox(id = "scroll.panel", maxBlockSize = Rem(20.0), axis = ScrollAxis.Block) {
                text("scroll.body", "Scrollable content".asSignal)
            }

            containerBox(
                id = "container.main",
                containerName = "card-shell",
                maxInlineSize = Ch(65.0),
                center = true,
                padding = Space.Md,
            ) {
                divider("div.horiz", vertical = false)
            }
        }

        val doc = scope.buildDocument()
        val outer = doc.children.single() as PrimitiveElementNode
        assertEquals("section", outer.tag)
        assertEquals("surface2", outer.staticAttrs["data-blok-surface"])
        assertEquals("raised", outer.staticAttrs["data-blok-layer"])
        assertEquals("Outer Panel", outer.staticAttrs["aria-label"])
        assertEquals(SurfaceTone.Surface2, outer.surfaceContext?.tone)
        assertEquals(SurfaceLayer.Raised, outer.surfaceContext?.layer)
        assertNotNull(outer.inlineStyles["padding-block"])
        assertNotNull(outer.inlineStyles["padding-inline"])
        assertNotNull(outer.inlineStyles["border-radius"])
        assertNotNull(outer.inlineStyles["background"])
        assertNotNull(outer.inlineStyles["color"])

        val rowNode = outer.children[0] as PrimitiveElementNode
        assertEquals("flex", rowNode.inlineStyles["display"])
        assertEquals("row", rowNode.inlineStyles["flex-direction"])
        assertEquals("wrap", rowNode.inlineStyles["flex-wrap"])
        assertEquals("0", rowNode.inlineStyles["min-inline-size"])

        val colNode = rowNode.children[0] as PrimitiveElementNode
        assertEquals("flex", colNode.inlineStyles["display"])
        assertEquals("column", colNode.inlineStyles["flex-direction"])
        assertEquals("0", colNode.inlineStyles["min-inline-size"])
        assertEquals(SurfaceTone.Surface2, colNode.surfaceContext?.tone)

        val vertDivider = rowNode.children[1] as PrimitiveElementNode
        assertEquals("separator", vertDivider.role)
        assertEquals("vertical", vertDivider.staticAttrs["aria-orientation"])

        val spacerNode = rowNode.children[2] as PrimitiveElementNode
        assertEquals("true", spacerNode.staticAttrs["aria-hidden"])

        val tracksGrid = outer.children[1] as PrimitiveElementNode
        assertEquals("grid", tracksGrid.inlineStyles["display"])
        assertEquals("1fr 2fr", tracksGrid.inlineStyles["grid-template-columns"])
        assertEquals("0", tracksGrid.inlineStyles["min-inline-size"])

        val subgridNode = tracksGrid.children[0] as PrimitiveElementNode
        assertEquals("subgrid", subgridNode.inlineStyles["grid-template-columns"])
        assertEquals("span 2", subgridNode.inlineStyles["grid-column"])

        val autoFitGrid = outer.children[2] as PrimitiveElementNode
        assertEquals("repeat(auto-fit, minmax(min(100%, 16rem), 1fr))", autoFitGrid.inlineStyles["grid-template-columns"])

        val scrollNode = outer.children[3] as PrimitiveElementNode
        assertEquals("auto", scrollNode.inlineStyles["overflow-block"])
        assertEquals("contain", scrollNode.inlineStyles["overscroll-behavior"])
        assertFalse(scrollNode.inlineStyles.values.any { it.contains("hidden") })

        val containerNode = outer.children[4] as PrimitiveElementNode
        assertEquals("inline-size", containerNode.inlineStyles["container-type"])
        assertEquals("card-shell", containerNode.inlineStyles["container-name"])
        assertEquals("65ch", containerNode.inlineStyles["max-inline-size"])
        assertEquals("auto", containerNode.inlineStyles["margin-inline"])

        val horizDivider = containerNode.children[0] as PrimitiveElementNode
        assertEquals("hr", horizDivider.tag)

        assertNoCssFootguns(doc.children)
    }

    @Test
    fun contentMediaAndReactiveSvgPrimitivesRenderAndAuditCleanly() {
        val chronicle = Chronicle()
        val theme = ThemeSpec.synthesize()
        val progressPath = chronicle.cell("svg.path", "M 0 10 L 50 10")
        val progressWidth = chronicle.cell<String?>("svg.width", "50")
        val labelSig = chronicle.cell("svg.label", "50%")
        val imgSrc = chronicle.cell("img.src", "/hero-1.png")

        val scope = TopologyScope(id = "doc.media", theme = theme)
        scope.heading(id = "h.low", level = 0, text = "Clamped Low".asSignal)
        scope.heading(id = "h.high", level = 9, text = "Clamped High".asSignal, tone = TextTone.Accent)
        scope.text(id = "t.body", content = "Details".asSignal, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
        scope.codeBlock(id = "code.1", code = constSignal("val x = 1"), language = "kotlin")
        scope.img(
            id = "img.hero",
            src = imgSrc,
            alt = AltText.Description("Cluster topology diagram"),
            fit = MediaFit.Contain,
            aspectRatio = "16 / 9",
        )
        scope.img(
            id = "img.deco",
            src = "/divider.png".asSignal,
            alt = AltText.Decorative,
            lazy = false,
        )
        scope.video(
            id = "vid.demo",
            src = constSignal("/demo.mp4"),
            poster = "/poster.jpg",
            accessibleLabel = "Product walkthrough video".asSignal,
            muted = true,
        )
        scope.svg(
            id = "svg.gauge",
            viewBox = "0 0 100 20",
            accessibleLabel = "Progress gauge".asSignal,
            inlineSize = Px(200),
            blockSize = Px(40),
        ) {
            defs {
                linearGradient(id = "grad", x1 = "0%", y1 = "0%", x2 = "100%", y2 = "0%") {
                    stop(offset = "0%", stopColor = "var(--blok-tone-accent-surface)")
                    stop(offset = "100%", stopColor = "var(--blok-tone-success-surface)")
                }
            }
            group(id = "gauge-group") {
                rect(x = "0", y = "0", height = "20", fill = "url(#grad)") {
                    attr("width", progressWidth)
                }
                path(stroke = "var(--blok-ink-primary)", strokeWidth = "2") {
                    attr("d", progressPath.map { it })
                }
                circle(cx = "50", cy = "10", r = "4", fill = "currentColor")
                line(x1 = "0", y1 = "19", x2 = "100", y2 = "19", stroke = "currentColor")
                polyline(points = "0,10 50,5 100,10", stroke = "currentColor")
                polygon(points = "0,0 10,0 5,5", fill = "currentColor")
                svgText(x = "50", y = "14", text = labelSig, textAnchor = "middle")
            }
        }

        val doc = scope.buildDocument()
        val report = SemanticAuditor.audit(doc, chronicle, theme)
        assertTrue(report.passed, "Expected media & svg tree to pass audit: ${report.violations}")

        val hLow = doc.children[0] as PrimitiveElementNode
        val hHigh = doc.children[1] as PrimitiveElementNode
        assertEquals("h1", hLow.tag)
        assertEquals("h6", hHigh.tag)

        val codeNode = doc.children[3] as PrimitiveElementNode
        assertEquals("pre", codeNode.tag)
        assertEquals("kotlin", codeNode.staticAttrs["data-language"])
        assertEquals("auto", codeNode.inlineStyles["overflow-inline"])
        assertEquals("code", (codeNode.children.single() as PrimitiveElementNode).tag)

        val heroImg = doc.children[4] as PrimitiveElementNode
        assertEquals("Cluster topology diagram", heroImg.staticAttrs["alt"])
        assertEquals("lazy", heroImg.staticAttrs["loading"])
        assertEquals("block", heroImg.inlineStyles["display"])
        assertEquals("100%", heroImg.inlineStyles["max-inline-size"])

        val decoImg = doc.children[5] as PrimitiveElementNode
        assertEquals("", decoImg.staticAttrs["alt"])
        assertEquals("true", decoImg.staticAttrs["aria-hidden"])
        assertNull(decoImg.staticAttrs["loading"])

        val svgNode = doc.children[7] as SvgNode
        assertEquals("0 0 100 20", svgNode.viewBox)
        assertEquals("Progress gauge", svgNode.accessibleLabel)
        assertEquals(2, svgNode.shapes.size)

        val group = svgNode.shapes[1]
        assertEquals("g", group.tag)
        val rect = group.children[0]
        assertEquals("50", chronicle.readNow { rect.dynamicAttrs.getValue("width").value })

        chronicle.transact("ResizeGauge") {
            progressWidth.set("80")
            labelSig.set("80%")
        }
        assertEquals("80", chronicle.readNow { rect.dynamicAttrs.getValue("width").value })
        assertEquals("80%", chronicle.readNow { group.children[6].text!!.value })

        assertNoCssFootguns(doc.children)
    }

    @Test
    fun handleFirstControlsBindContractReturnReceiptsAndPassSemanticAuditor() {
        val chronicle = Chronicle()
        val theme = ThemeSpec.synthesize()
        val capturedReceipts = mutableListOf<Any>()

        val def = BlokDefinition<PrimTestStore, PrimTestIntent, Unit>(
            id = "blok.prim.test",
            description = "Handle-First primitives test",
            theme = theme,
            intentCodec = PrimTestIntentCodec,
            createStore = { PrimTestStore(it) },
            intentDescriptors = emptyList(),
            registerInvariants = { _, _ -> },
            transition = { store, intent ->
                when (intent) {
                    PrimTestIntent.Deploy -> store.deployPending.set(true)
                    is PrimTestIntent.UpdateQuery -> store.query.set(intent.query)
                    is PrimTestIntent.SetThreshold -> store.threshold.set(intent.value)
                    is PrimTestIntent.SelectDensity -> store.density.set(intent.density)
                    PrimTestIntent.CloseOverlay -> {
                        store.dialogOpen.set(false)
                        store.popoverOpen.set(false)
                    }
                    is PrimTestIntent.ToggleItem -> Unit
                }
                emptyList()
            },
            titleSignal = { constSignal("Primitives Console") },
            themeModeSignal = { it.themeMode },
            contractFactory = { PrimTestContract(it) },
            projections = mapOf(
                ProjectionId.Default to { _ ->
                    val c = contract as PrimTestContract
                    surface("surf.root", tone = SurfaceTone.Surface1.asSignal) {
                        val bDeploy: Bound<ActionHandle<PrimTestIntent>> =
                            button("btn.deploy", c.deploy, "Deploy".asSignal, variant = ButtonVariant.Primary.asSignal)
                        val bQuery: Bound<TextFieldHandle<PrimTestIntent>> =
                            textInput("inp.query", c.queryInput, label = "Filter".asSignal, placeholder = "Search...".asSignal)
                        val bRange: Bound<RangeFieldHandle<PrimTestIntent>> =
                            rangeInput("rng.threshold", c.thresholdSlider, label = "Threshold".asSignal, valueSuffix = "%".asSignal)
                        val bChoice: Bound<ChoiceHandle<DensityChoice, PrimTestIntent>> =
                            choiceGroup("grp.density", c.densityChoice, label = "Density".asSignal, layout = FlexDirection.Row)
                        val bReadout1: Bound<ReadoutHandle<Int>> =
                            text("txt.threshold.1", c.thresholdReadout, tone = TextTone.Accent, emphasis = TextEmphasis.Label)
                        val bReadout2: Bound<ReadoutHandle<Int>> =
                            text("txt.threshold.2", c.thresholdReadout, tone = TextTone.Primary)
                        val bDialog: Bound<OverlayHandle<PrimTestIntent>> =
                            dialog("dlg.confirm", c.confirmDialog, title = "Confirm Deploy".asSignal) {
                                text("dlg.msg", "Ready to deploy?".asSignal)
                            }
                        val bPopover: Bound<OverlayHandle<PrimTestIntent>> =
                            popover("pop.help", c.helpPopover, label = "Threshold Help".asSignal) {
                                text("pop.msg", "Sets alert percentage.".asSignal)
                            }
                        disclosure("disc.advanced", summary = "Advanced Options".asSignal, initiallyOpen = true) {
                            text("disc.body", "More settings".asSignal)
                        }
                        val bKeyed: Bound<ListHandle<String, PrimItemContract>> =
                            keyed("list.items", c.itemList, emptyText = "Empty") { key, _, itemContract ->
                                row("item.row.$key") {
                                    text("item.lbl.$key", itemContract.label)
                                    button("item.btn.$key", itemContract.toggle, "Toggle $key".asSignal)
                                }
                            }
                        capturedReceipts.addAll(
                            listOf(
                                bDeploy,
                                bQuery,
                                bRange,
                                bChoice,
                                bReadout1,
                                bReadout2,
                                bDialog,
                                bPopover,
                                bKeyed,
                            ),
                        )
                    }
                },
            ),
        )

        val instance = def.instantiate(chronicle)
        val doc = instance.document
        val report = SemanticAuditor.audit(doc, chronicle, theme)
        assertTrue(report.passed, "Expected full Handle-First primitives doc to pass audit: ${report.violations}")
        assertEquals(9, capturedReceipts.size)

        // Verify bound handle receipts & registrations
        val c = instance.contract as PrimTestContract
        assertEquals(listOf(NodeId("btn.deploy")), doc.boundHandles[c.deploy.id])
        assertEquals(listOf(NodeId("inp.query")), doc.boundHandles[c.queryInput.id])
        assertEquals(listOf(NodeId("rng.threshold")), doc.boundHandles[c.thresholdSlider.id])
        assertEquals(listOf(NodeId("grp.density")), doc.boundHandles[c.densityChoice.id])
        assertEquals(listOf(NodeId("txt.threshold.1"), NodeId("txt.threshold.2")), doc.boundHandles[c.thresholdReadout.id])
        assertEquals(listOf(NodeId("dlg.confirm")), doc.boundHandles[c.confirmDialog.id])
        assertEquals(listOf(NodeId("pop.help")), doc.boundHandles[c.helpPopover.id])
        assertEquals(listOf(NodeId("list.items")), doc.boundHandles[c.itemList.id])

        // Verify button disabled derivation (enabled = true, pending = false -> not disabled; pending = true -> disabled)
        val rootSurface = doc.children.single() as PrimitiveElementNode
        val deployBtn = rootSurface.children[0] as PrimitiveElementNode
        assertEquals(false, chronicle.readNow { deployBtn.disabled!!.value })
        assertEquals(PrimTestIntent.Deploy, deployBtn.onClick!!.invoke())

        chronicle.transact("MarkPending") {
            instance.store.deployPending.set(true)
        }
        assertEquals(true, chronicle.readNow { deployBtn.disabled!!.value })
        assertEquals("true", chronicle.readNow { deployBtn.dynamicAttrs.getValue("aria-busy").value })

        // Verify rangeInput & choiceGroup reactivity
        val rangeField = (rootSurface.children[2] as PrimitiveElementNode).children[1] as PrimitiveElementNode
        assertEquals("0", rangeField.staticAttrs["min"])
        assertEquals("100", rangeField.staticAttrs["max"])
        assertEquals("5", rangeField.staticAttrs["step"])
        assertEquals(PrimTestIntent.SetThreshold(85), rangeField.onInput!!.invoke("85"))
        assertEquals(PrimTestIntent.SetThreshold(85), rangeField.onChange!!.invoke("85"))
        assertEquals(PrimTestIntent.SetThreshold(100), rangeField.onInput!!.invoke("150"))

        val choiceFieldset = rootSurface.children[3] as PrimitiveElementNode
        assertEquals("fieldset", choiceFieldset.tag)
        val compactBtn = choiceFieldset.children[1] as PrimitiveElementNode
        val standardBtn = choiceFieldset.children[2] as PrimitiveElementNode
        assertEquals("false", chronicle.readNow { compactBtn.dynamicAttrs.getValue("aria-pressed").value })
        assertEquals("true", chronicle.readNow { standardBtn.dynamicAttrs.getValue("aria-pressed").value })
        assertEquals(PrimTestIntent.SelectDensity(DensityChoice.Compact), compactBtn.onClick!!.invoke())

        // Verify dialog & popover surface layers
        val dialogNode = rootSurface.children[6] as PrimitiveElementNode
        assertEquals("dialog", dialogNode.tag)
        assertEquals("any", dialogNode.staticAttrs["closedby"])
        assertEquals(SurfaceLayer.Modal, dialogNode.surfaceContext?.layer)

        val popoverNode = rootSurface.children[7] as PrimitiveElementNode
        assertEquals("auto", popoverNode.staticAttrs["popover"])
        assertEquals(SurfaceLayer.Popover, popoverNode.surfaceContext?.layer)

        // Verify disclosure
        val disclosureNode = rootSurface.children[8] as PrimitiveElementNode
        assertEquals("details", disclosureNode.tag)
        assertEquals("", disclosureNode.staticAttrs["open"])
        assertEquals("summary", (disclosureNode.children[0] as PrimitiveElementNode).tag)

        // Verify keyed list passes reactive Signal<T> + ItemC to renderItem and updates in place via KeyedSignal
        val keyedNode = rootSurface.children[9] as KeyedListNode<*>
        @Suppress("UNCHECKED_CAST")
        val typedKeyed = keyedNode as KeyedListNode<String>
        val keyedItemSignal = chronicle.keyedSignal("test.item.alpha", "alpha")
        val renderedAlpha = typedKeyed.renderItem("alpha", keyedItemSignal) as PrimitiveElementNode
        assertEquals("item.row.alpha", renderedAlpha.id.value)
        val alphaLabel = renderedAlpha.children[0] as PrimitiveElementNode
        val alphaBtn = renderedAlpha.children[1] as PrimitiveElementNode
        assertEquals("ALPHA", chronicle.readNow { alphaLabel.text!!.value })
        assertNotNull(alphaBtn.guard, "Per-item button should inherit auto-derived SimulatedGuard")
        keyedItemSignal.updateValue("alpha-v2")
        assertEquals("ALPHA-V2", chronicle.readNow { alphaLabel.text!!.value })
        keyedItemSignal.dispose()

        assertNoCssFootguns(doc.children)
    }

    @Test
    fun semanticAuditorDetectsMissingOrDuplicateHandleBindings() {
        val chronicle = Chronicle()
        val theme = ThemeSpec.synthesize()
        val store = PrimTestStore(chronicle)
        val contract = PrimTestContract(store)

        // Missing required handles -> contract.unbound
        val missingScope = TopologyScope(
            id = "doc.missing",
            theme = theme,
            contract = contract,
        )
        missingScope.button("btn.only", contract.deploy, "Deploy".asSignal)
        val missingReport = SemanticAuditor.audit(missingScope.buildDocument(), chronicle, theme)
        assertFalse(missingReport.passed)
        assertTrue(missingReport.violations.any { it.ruleId == "contract.unbound" && it.nodeId == "query" })

        // Duplicate binding on ActionHandle -> contract.duplicate
        val dupScope = TopologyScope(
            id = "doc.dup",
            theme = theme,
            contract = contract,
        )
        dupScope.button("btn.1", contract.deploy, "Deploy 1".asSignal)
        dupScope.button("btn.2", contract.deploy, "Deploy 2".asSignal)
        val dupReport = SemanticAuditor.audit(dupScope.buildDocument(), chronicle, theme)
        assertFalse(dupReport.passed)
        assertTrue(dupReport.violations.any { it.ruleId == "contract.duplicate" && it.nodeId == "deploy" })

        // Modifier validation & blank label guard
        assertFailsWith<IllegalArgumentException> {
            dupScope.textInput("inp.bad", contract.queryInput, label = "   ".asSignal)
        }
        assertFailsWith<IllegalArgumentException> {
            dupScope.grid("grid.empty", emptyList()) {}
        }
    }

    @Test
    fun derivedPrimitiveSignalsFireSubscribeBindingOnCellTransaction() {
        val chronicle = Chronicle()
        val theme = ThemeSpec.synthesize()
        val store = PrimTestStore(chronicle)
        val contract = PrimTestContract(store)
        val scope = TopologyScope(id = "doc.reactive", theme = theme, contract = contract)

        scope.surface("surf.reactive", tone = SurfaceTone.Surface1.asSignal) {
            button("btn.deploy", contract.deploy, "Deploy".asSignal)
            rangeInput("rng.threshold", contract.thresholdSlider, label = "Threshold".asSignal, valueSuffix = "%".asSignal)
            choiceGroup("grp.density", contract.densityChoice, label = "Density".asSignal)
            text("txt.threshold", contract.thresholdReadout)
        }

        val doc = scope.buildDocument()
        val rootSurface = doc.children.single() as PrimitiveElementNode
        val deployBtn = rootSurface.children[0] as PrimitiveElementNode
        val rangeField = (rootSurface.children[1] as PrimitiveElementNode).children[1] as PrimitiveElementNode
        val compactBtn = (rootSurface.children[2] as PrimitiveElementNode).children[1] as PrimitiveElementNode
        val thresholdText = rootSurface.children[3] as PrimitiveElementNode

        val disabledLog = mutableListOf<Boolean>()
        val rangeValueLog = mutableListOf<String>()
        val choicePressedLog = mutableListOf<String?>()
        val readoutLog = mutableListOf<String>()

        val h1 = chronicle.subscribeBinding("bind.disabled") { disabledLog.add(deployBtn.disabled!!.value) }
        val h2 = chronicle.subscribeBinding("bind.range") { rangeValueLog.add(rangeField.inputValue!!.value) }
        val h3 = chronicle.subscribeBinding("bind.choice") {
            choicePressedLog.add(compactBtn.dynamicAttrs.getValue("aria-pressed").value)
        }
        val h4 = chronicle.subscribeBinding("bind.readout") { readoutLog.add(thresholdText.text!!.value) }

        assertEquals(listOf(false), disabledLog)
        assertEquals(listOf("42"), rangeValueLog)
        assertEquals(listOf<String?>("false"), choicePressedLog)
        assertEquals(listOf("42%"), readoutLog)

        chronicle.transact("UpdateControls") {
            store.deployPending.set(true)
            store.threshold.set(75)
            store.density.set(DensityChoice.Compact)
        }

        assertEquals(listOf(false, true), disabledLog)
        assertEquals(listOf("42", "75"), rangeValueLog)
        assertEquals(listOf<String?>("false", "true"), choicePressedLog)
        assertEquals(listOf("42%", "75%"), readoutLog)

        chronicle.transact("ClearPending") {
            store.deployPending.set(false)
        }
        assertEquals(listOf(false, true, false), disabledLog)

        chronicle.transact("DisableDeploy") {
            store.deployEnabled.set(false)
        }
        assertEquals(listOf(false, true, false, true), disabledLog)

        h1.dispose()
        h2.dispose()
        h3.dispose()
        h4.dispose()
    }

    @Test
    fun primaryButtonBrandSolidInfoSurfaceAndTypographyApcaTiersWorkCleanly() {
        val chronicle = Chronicle()
        val store = PrimTestStore(chronicle)
        val contract = PrimTestContract(store)
        val theme = ThemeSpec.saasClean()
        val scope = TopologyScope(id = "doc.brand-and-apca", theme = theme, contract = contract)

        scope.surface(id = "surf.info", tone = SurfaceTone.Info.asSignal) {
            heading(id = "h.hero", level = 1, text = "Hero Title".asSignal)
            heading(id = "h.sub", level = 3, text = "Subsection".asSignal)
            text(id = "t.body", content = "Primary body text".asSignal, tone = TextTone.Primary, emphasis = TextEmphasis.Body)
            text(id = "t.label", content = "Tag label".asSignal, tone = TextTone.Primary, emphasis = TextEmphasis.Label)
            text(id = "t.secondary", content = "Supporting caption".asSignal, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
            button(id = "btn.primary", handle = contract.deploy, label = "Deploy Now".asSignal, variant = ButtonVariant.Primary.asSignal)
        }
        scope.surface(id = "surf.solid", tone = SurfaceTone.BrandSolid.asSignal) {
            text(id = "t.on-solid", content = "Brand Callout".asSignal, tone = TextTone.Primary, emphasis = TextEmphasis.Body)
        }

        val doc = scope.buildDocument()
        val infoSurf = doc.children[0] as PrimitiveElementNode
        assertEquals("info", infoSurf.staticAttrs["data-blok-surface"])
        assertEquals("var(--blok-tone-info-surface)", infoSurf.inlineStyles["background"])
        assertEquals("var(--blok-tone-info-ink)", infoSurf.inlineStyles["color"])
        assertEquals(ApcaContrastTier.NonText, infoSurf.contrastTier)

        val h1Node = infoSurf.children[0] as PrimitiveElementNode
        val h3Node = infoSurf.children[1] as PrimitiveElementNode
        val bodyNode = infoSurf.children[2] as PrimitiveElementNode
        val labelNode = infoSurf.children[3] as PrimitiveElementNode
        val secondaryNode = infoSurf.children[4] as PrimitiveElementNode
        val primaryBtn = infoSurf.children[5] as PrimitiveElementNode

        assertEquals(ApcaContrastTier.LargeHeading, h1Node.contrastTier)
        assertEquals(ApcaContrastTier.UiControlOrHeading, h3Node.contrastTier)
        assertEquals(ApcaContrastTier.BodyText, bodyNode.contrastTier)
        assertEquals(ApcaContrastTier.UiControlOrHeading, labelNode.contrastTier)
        assertEquals(ApcaContrastTier.UiControlOrHeading, secondaryNode.contrastTier)

        assertEquals("var(--blok-brand-solid-surface)", primaryBtn.inlineStyles["--blok-btn-bg"])
        assertEquals("var(--blok-brand-solid-surface-hover)", primaryBtn.inlineStyles["--blok-btn-bg-hover"])
        assertEquals("var(--blok-brand-solid-surface-active)", primaryBtn.inlineStyles["--blok-btn-bg-active"])
        assertEquals("var(--blok-brand-solid-ink)", primaryBtn.inlineStyles["--blok-btn-fg"])
        assertEquals(SurfaceTone.BrandSolid, primaryBtn.surfaceContext?.tone)
        assertEquals(ApcaContrastTier.UiControlOrHeading, primaryBtn.contrastTier)

        val solidSurf = doc.children[1] as PrimitiveElementNode
        assertEquals("brandsolid", solidSurf.staticAttrs["data-blok-surface"])
        assertEquals("var(--blok-brand-solid-surface)", solidSurf.inlineStyles["background"])
        assertEquals("var(--blok-brand-solid-ink)", solidSurf.inlineStyles["color"])

        // Verify font-size-aware APCA audit through :blok-primitives DSL on a ~52 |Lc| surface
        val bg = Oklch(0.18, 0.0, 0.0)
        var lo = bg.l
        var hi = 1.0
        repeat(40) {
            val mid = (lo + hi) / 2.0
            if (kotlin.math.abs(Oklch(mid, 0.0, 0.0).apcaContrast(bg)) >= 52.0) hi = mid else lo = mid
        }
        val midSurface = SurfaceContext(
            tone = SurfaceTone.Surface1,
            background = bg,
            foreground = Oklch(hi, 0.0, 0.0),
            accent = Oklch(0.7, 0.1, 250.0),
        )
        val tierScope = TopologyScope(id = "doc.tier-check", theme = theme, initialSurfaceContext = midSurface)
        tierScope.heading(id = "tier.h1", level = 1, text = "Large Heading".asSignal)
        tierScope.heading(id = "tier.h2", level = 2, text = "Second Heading".asSignal)
        tierScope.heading(id = "tier.h3", level = 3, text = "Small Heading".asSignal)
        tierScope.text(id = "tier.body", content = "Small body copy".asSignal, emphasis = TextEmphasis.Body)
        tierScope.divider(id = "tier.div")

        val tierReport = SemanticAuditor.audit(tierScope.buildDocument(), chronicle, theme)
        val failedIds = tierReport.violations.filter { it.ruleId == "primitive.contrast" }.map { it.nodeId }.toSet()
        assertFalse("tier.h1" in failedIds)
        assertFalse("tier.h2" in failedIds)
        assertFalse("tier.div" in failedIds)
        assertTrue("tier.h3" in failedIds)
        assertTrue("tier.body" in failedIds)
    }

    @Test
    fun semanticAuditorChecksItemContractUnboundDuplicateAndUnregisteredInteractiveInKeyedList() {
        val chronicle = Chronicle()
        val theme = ThemeSpec.synthesize()
        val store = PrimTestStore(chronicle)
        val contract = PrimTestContract(store)

        // 1. Missing required handle on ItemC -> contract.unbound
        val missingItemScope = TopologyScope(id = "doc.item.missing", theme = theme, contract = contract)
        missingItemScope.keyed("list.items", contract.itemList) { key, _, itemContract ->
            text("item.lbl.$key", itemContract.label)
            // Intentionally omit itemContract.toggle (required = true)
        }
        val missingReport = SemanticAuditor.audit(missingItemScope.buildDocument(), chronicle, theme)
        assertTrue(
            missingReport.violations.any { it.ruleId == "contract.unbound" && it.nodeId == "item.toggle.alpha" },
            "Expected contract.unbound on ItemC toggle handle, got ${missingReport.violations}",
        )

        // 2. Duplicate handle on ItemC -> contract.duplicate
        val dupItemScope = TopologyScope(id = "doc.item.dup", theme = theme, contract = contract)
        dupItemScope.keyed("list.items", contract.itemList) { key, _, itemContract ->
            row("item.row.$key") {
                button("item.btn1.$key", itemContract.toggle, "Toggle 1 $key".asSignal)
                button("item.btn2.$key", itemContract.toggle, "Toggle 2 $key".asSignal)
            }
        }
        val dupReport = SemanticAuditor.audit(dupItemScope.buildDocument(), chronicle, theme)
        assertTrue(
            dupReport.violations.any { it.ruleId == "contract.duplicate" && it.nodeId == "item.toggle.alpha" },
            "Expected contract.duplicate on ItemC toggle handle, got ${dupReport.violations}",
        )

        // 3. Unregistered interactive button inside ItemC -> contract.unregistered-interactive
        val rogueItemScope = TopologyScope(id = "doc.item.rogue", theme = theme, contract = contract)
        rogueItemScope.keyed("list.items", contract.itemList) { key, _, itemContract ->
            row("item.row.$key") {
                button("item.btn.$key", itemContract.toggle, "Toggle $key".asSignal)
                addNode(
                    PrimitiveElementNode(
                        id = NodeId("item.rogue.$key"),
                        tag = "button",
                        text = constSignal("Rogue $key"),
                        interactive = true,
                        onClick = { PrimTestIntent.Deploy },
                    ),
                )
            }
        }
        val rogueReport = SemanticAuditor.audit(rogueItemScope.buildDocument(), chronicle, theme)
        assertTrue(
            rogueReport.violations.any { it.ruleId == "contract.unregistered-interactive" && it.nodeId == "item.rogue.alpha" },
            "Expected contract.unregistered-interactive inside ItemC, got ${rogueReport.violations}",
        )
    }

    @Test
    fun reactiveSurfaceToneButtonVariantAriaLabelAndContainerReturnValuesWorkEndToEnd() {
        val chronicle = Chronicle()
        val theme = ThemeSpec.precision()
        val store = PrimTestStore(chronicle)
        val contract = PrimTestContract(store)
        val dynamicTone = chronicle.cell("surf.tone", SurfaceTone.Surface1)
        val dynamicVariant = chronicle.cell("btn.variant", ButtonVariant.Secondary)
        val dynamicAria = chronicle.cell("surf.aria", "Initial panel")

        val scope = TopologyScope(id = "doc.reactive.prim", theme = theme, contract = contract)
        // Generic <R> return value directly from surface -> row without mutable receipt var
        val directReceipt: Bound<ActionHandle<PrimTestIntent>> = scope.surface(
            id = "surf.dyn",
            tone = dynamicTone,
            ariaLabel = dynamicAria,
        ) {
            row(id = "row.dyn") {
                button(
                    id = "btn.dyn",
                    handle = contract.deploy,
                    label = "Run".asSignal,
                    variant = dynamicVariant,
                )
            }
        }
        scope.surface(id = "surf.const", tone = SurfaceTone.Surface2.asSignal, ariaLabel = "Static".asSignal) {
            button(
                id = "btn.const",
                handle = contract.deploy,
                label = "Static Run".asSignal,
                variant = ButtonVariant.Ghost.asSignal,
                accessibleLabel = "Run static action".asSignal,
            )
        }
        // Satisfy remaining contract handles in scope for clean SemanticAuditor pass
        scope.textInput("inp.sat", contract.queryInput, label = "Filter".asSignal)
        scope.rangeInput("rng.sat", contract.thresholdSlider, label = "Threshold".asSignal)
        scope.choiceGroup("grp.sat", contract.densityChoice, label = "Density".asSignal)
        scope.text("txt.sat", contract.thresholdReadout)
        scope.dialog("dlg.sat", contract.confirmDialog, title = "Confirm".asSignal) {
            text("dlg.sat.t", "Body".asSignal)
        }
        scope.popover("pop.sat", contract.helpPopover, label = "Help".asSignal) {
            text("pop.sat.t", "Help".asSignal)
        }

        val doc = scope.buildDocument()
        assertEquals(contract.deploy.id, directReceipt.handleId)

        val dynSurf = doc.children[0] as PrimitiveElementNode
        assertNotNull(dynSurf.dynamicSurfaceContext)
        assertEquals("surface1", chronicle.readNow { dynSurf.dynamicAttrs.getValue("data-blok-surface").value })
        assertEquals("Initial panel", chronicle.readNow { dynSurf.dynamicAttrs.getValue("aria-label").value })
        val dynRow = dynSurf.children[0] as PrimitiveElementNode
        val dynBtn = dynRow.children[0] as PrimitiveElementNode
        assertEquals("secondary", chronicle.readNow { dynBtn.dynamicAttrs.getValue("data-variant").value })
        assertFalse(dynBtn.dynamicAttrs.containsKey("aria-label"))

        // ConstantSignal route goes to staticAttrs / inlineStyles with zero dynamic bindings for tone/variant/aria-label
        val constSurf = doc.children[1] as PrimitiveElementNode
        assertNull(constSurf.dynamicSurfaceContext)
        assertEquals("surface2", constSurf.staticAttrs["data-blok-surface"])
        assertEquals("Static", constSurf.staticAttrs["aria-label"])
        assertFalse(constSurf.dynamicAttrs.containsKey("data-blok-surface"))
        val constBtn = constSurf.children[0] as PrimitiveElementNode
        assertEquals("ghost", constBtn.staticAttrs["data-variant"])
        assertEquals("Run static action", constBtn.staticAttrs["aria-label"])
        assertFalse(constBtn.dynamicAttrs.containsKey("data-variant"))

        assertTrue(chronicle.transact("SwitchSurfaceAndVariant") {
            dynamicTone.set(SurfaceTone.Danger)
            dynamicVariant.set(ButtonVariant.Primary)
            dynamicAria.set("Danger panel")
        } is TransactionOutcome.Committed)

        assertEquals("danger", chronicle.readNow { dynSurf.dynamicAttrs.getValue("data-blok-surface").value })
        assertEquals("Danger panel", chronicle.readNow { dynSurf.dynamicAttrs.getValue("aria-label").value })
        assertEquals(SurfaceTone.Danger, chronicle.readNow { dynSurf.dynamicSurfaceContext!!.value.tone })
        assertEquals("primary", chronicle.readNow { dynBtn.dynamicAttrs.getValue("data-variant").value })
    }

    private fun assertNoCssFootguns(nodes: List<SemanticNode>) {
        val rawHexRegex = Regex("#[0-9a-fA-F]{3,8}")
        val viewportUnitRegex = Regex("(?<![a-zA-Z])(vw|vh)(?![a-zA-Z])", RegexOption.IGNORE_CASE)
        val physicalMarginPadding = setOf(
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
                        assertFalse(lowerProp in physicalMarginPadding, "Physical property '$prop' forbidden on ${node.id.value}")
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
