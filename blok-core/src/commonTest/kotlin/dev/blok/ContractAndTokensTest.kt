@file:OptIn(BlokInternal::class)

package dev.blok

import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.InvariantVerdict
import dev.blok.chronicle.NodeId
import dev.blok.chronicle.ReadScope
import dev.blok.chronicle.Signal
import dev.blok.chronicle.SimulationVerdict
import dev.blok.chronicle.TransactionOutcome
import dev.blok.chronicle.constSignal
import dev.blok.chronicle.map
import dev.blok.contract.ActionHandle
import dev.blok.contract.BlokContract
import dev.blok.contract.Bound
import dev.blok.contract.ChoiceHandleOption
import dev.blok.contract.HandleId
import dev.blok.contract.ProjectionId
import dev.blok.spec.AuditSeverity
import dev.blok.spec.AutoIntentCodec
import dev.blok.spec.BlokDefinition
import dev.blok.spec.BlokStore
import dev.blok.spec.SemanticAuditor
import dev.blok.spec.mountSubBlok
import dev.blok.style.AltText
import dev.blok.style.Auto
import dev.blok.style.BlokTheme
import dev.blok.style.Calc
import dev.blok.style.Ch
import dev.blok.style.Clamp
import dev.blok.style.Cqi
import dev.blok.style.CssSynthesizer
import dev.blok.style.Dvh
import dev.blok.style.FitContent
import dev.blok.style.Fixed
import dev.blok.style.FlexAlign
import dev.blok.style.FlexDirection
import dev.blok.style.FlexJustify
import dev.blok.style.Fr
import dev.blok.style.LengthToken
import dev.blok.style.MaxContent
import dev.blok.style.MediaFit
import dev.blok.style.MinContent
import dev.blok.style.MinMax
import dev.blok.style.Oklch
import dev.blok.style.OverflowPolicy
import dev.blok.style.Percent
import dev.blok.style.Px
import dev.blok.style.Radii
import dev.blok.style.Rem
import dev.blok.style.RepeatAutoFill
import dev.blok.style.RepeatAutoFit
import dev.blok.style.Space
import dev.blok.style.SurfaceContext
import dev.blok.style.SurfaceLayer
import dev.blok.style.SurfaceTone
import dev.blok.style.ThemeMode
import dev.blok.style.ThemeSpec
import dev.blok.style.contextFor
import dev.blok.style.contrastLc
import dev.blok.topology.IslandIsolation
import dev.blok.topology.KeyboardModel
import dev.blok.topology.PrimitiveElementNode
import dev.blok.topology.RawHtmlBinding
import dev.blok.topology.RawHtmlNode
import dev.blok.topology.SemanticIslandManifest
import dev.blok.topology.SemanticIslandNode
import dev.blok.topology.SvgNode
import dev.blok.topology.SvgShapeNode
import dev.blok.topology.TopologyScope
import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@Serializable
private sealed interface CounterContractIntent {
    @Serializable
    data object Increment : CounterContractIntent

    @Serializable
    data class SetNote(val note: String) : CounterContractIntent
}

private class CounterContractStore(chronicle: Chronicle) : BlokStore(chronicle, "counter") {
    val count by cell(0)
    val note by cell("initial")
    val themeMode by serializedCell(ThemeMode.Dark)
}

private class CounterContract(store: CounterContractStore) : BlokContract() {
    val increment = action("increment", description = "Increment counter") {
        CounterContractIntent.Increment
    }
    val noteInput = textField("note", store.note, description = "Edit note") {
        CounterContractIntent.SetNote(it)
    }
    val countReadout = readout("count", store.count, description = "Current count")
}

private class MultiHandleContract(store: CounterContractStore) : BlokContract() {
    val step = rangeField("step", store.count, min = 0, max = 10, step = 1) {
        CounterContractIntent.Increment
    }
    val mode = choice(
        id = "mode",
        selected = store.themeMode,
        options = listOf(
            ChoiceHandleOption(ThemeMode.Dark, "Dark"),
            ChoiceHandleOption(ThemeMode.Light, "Light"),
        ),
    ) { CounterContractIntent.Increment }
    val helpOverlay = overlay("help", isOpen = constSignal(false), required = false) {
        CounterContractIntent.Increment
    }
    val itemList = list(
        id = "items",
        items = constSignal(listOf("a", "b")),
        keyOf = { it },
    ) { _, _ -> BlokContract() }
}

class ContractAndTokensTest {

    @Test
    fun tokenAlgebraCoversLengthsTracksPoliciesAndRejectsViewportFootguns() {
        assertEquals("0", Space.None.cssValue)
        assertTrue(Space.Xs.cssValue.contains("--blok-space-1"))
        assertTrue(Space.Sm.cssValue.contains("--blok-space-2"))
        assertTrue(Space.Md.cssValue.contains("--blok-space-3"))
        assertTrue(Space.Lg.cssValue.contains("--blok-space-4"))
        assertTrue(Space.Xl.cssValue.contains("--blok-space-5"))
        assertTrue(Space.Xxl.cssValue.contains("--blok-space-6"))

        assertEquals("12px", Px(12).cssValue)
        assertFailsWith<IllegalArgumentException> { Px(-1) }
        assertEquals("1.5rem", Rem(1.5).cssValue)
        assertEquals("50%", Percent(50.0).cssValue)
        assertEquals("65ch", Ch(65.0).cssValue)
        assertEquals("100dvh", Dvh(100.0).cssValue)
        assertEquals("40cqi", Cqi(40.0).cssValue)
        assertEquals("clamp(1rem, 4cqi, 3rem)", Clamp(Rem(1.0), Cqi(4.0), Rem(3.0)).cssValue)

        // Custom open LengthToken implementation
        val custom = object : LengthToken {
            override val cssValue: String = "3lh"
        }
        assertEquals("3lh", custom.cssValue)

        // Calc allows dvh / cqi / % / rem and rejects vw / vh
        assertEquals("calc(100dvh - 4rem)", Calc("100dvh - 4rem").cssValue)
        assertEquals("calc(50% + 2cqi)", Calc("50% + 2cqi").cssValue)
        assertFailsWith<IllegalArgumentException> { Calc("50vw") }
        assertFailsWith<IllegalArgumentException> { Calc("100vh - 2rem") }
        assertFailsWith<IllegalArgumentException> { Calc("100% - 12VW") }
        assertFailsWith<IllegalArgumentException> { Calc("   ") }

        // TrackSize algebra
        assertEquals("2fr", Fr(2.0).cssValue)
        assertEquals("200px", Fixed(Px(200)).cssValue)
        assertEquals("minmax(12rem, 1fr)", MinMax(Rem(12.0), Fr(1.0)).cssValue)
        assertEquals("auto", Auto.cssValue)
        assertEquals("min-content", MinContent.cssValue)
        assertEquals("max-content", MaxContent.cssValue)
        assertEquals("fit-content(24ch)", FitContent(Ch(24.0)).cssValue)
        assertEquals("repeat(auto-fit, minmax(min(100%, 16rem), 1fr))", RepeatAutoFit(Rem(16.0)).cssValue)
        assertEquals("repeat(auto-fill, minmax(min(100%, 14rem), 1fr))", RepeatAutoFill(Rem(14.0)).cssValue)

        // Radii & Enums
        assertEquals("0", Radii.None.cssValue)
        assertTrue(Radii.Sm.cssValue.contains("--blok-radius-sm"))
        assertTrue(Radii.Md.cssValue.contains("--blok-radius-md"))
        assertTrue(Radii.Lg.cssValue.contains("--blok-radius-lg"))
        assertEquals("9999px", Radii.Pill.cssValue)

        assertEquals(listOf("visible", "clip", "auto"), OverflowPolicy.entries.map { it.cssValue })
        assertFalse(OverflowPolicy.entries.any { it.cssValue == "hidden" })
        assertEquals("flex-start", FlexAlign.Start.cssValue)
        assertEquals("space-between", FlexJustify.Between.cssValue)
        assertEquals("column", FlexDirection.Column.cssValue)
        assertEquals("cover", MediaFit.Cover.cssValue)
        assertEquals(AltText.Decorative, AltText.Decorative)
        assertEquals("Diagram", AltText.Description("Diagram").text)
        assertEquals(40, SurfaceLayer.Modal.zRank)
        assertEquals("popover", SurfaceLayer.Popover.cssLayerName)

        // SurfaceContext & APCA contrast
        val theme: BlokTheme = ThemeSpec.synthesize()
        for (mode in ThemeMode.entries) {
            for (tone in SurfaceTone.entries) {
                val ctx = theme.contextFor(tone, SurfaceLayer.Raised, mode = mode)
                assertEquals(tone, ctx.tone)
                assertEquals(SurfaceLayer.Raised, ctx.layer)
                assertTrue(
                    abs(ctx.contrastLc()) >= 35.0,
                    "Expected strong APCA contrast on $mode/$tone, got ${ctx.contrastLc()}",
                )
            }
        }
    }

    @Test
    fun blokContractRegistersHandlesInOrderRejectsDuplicatesAndSupportsReceipts() {
        val chronicle = Chronicle()
        val store = CounterContractStore(chronicle)
        val contract = CounterContract(store)

        assertEquals(
            listOf(HandleId("increment"), HandleId("note"), HandleId("count")),
            contract.handles.keys.toList(),
        )
        assertFalse(contract.increment.allowMultipleBindings)
        assertFalse(contract.noteInput.allowMultipleBindings)
        assertTrue(contract.countReadout.allowMultipleBindings)

        val receipt: Bound<ActionHandle<CounterContractIntent>> = Bound(contract.increment.id)
        assertEquals(HandleId("increment"), receipt.handleId)

        val multi = MultiHandleContract(store)
        assertEquals(4, multi.handles.size)

        // Duplicate handle ID throws IllegalArgumentException
        assertFailsWith<IllegalArgumentException> {
            object : BlokContract() {
                val first = action("dup") { CounterContractIntent.Increment }
                val second = textField("dup", store.note) { CounterContractIntent.SetNote(it) }
            }
        }

        // Standard ProjectionIds
        assertEquals("default", ProjectionId.Default.value)
        assertEquals("desktop", ProjectionId.Desktop.value)
        assertEquals("mobile", ProjectionId.Mobile.value)
        assertEquals("markup", ProjectionId.Markup.value)
    }

    @Test
    fun multiProjectionSwitchingPreservesChronicleStateAndRevision() {
        val def = buildMultiProjectionCounterDef()
        val instance = def.instantiate()

        assertEquals(ProjectionId.Desktop, instance.activeProjectionId)
        assertEquals(setOf(ProjectionId.Desktop, ProjectionId.Mobile, ProjectionId.Markup), instance.availableProjections)
        assertEquals(ProjectionId.Desktop, instance.document.projectionId)

        // Mutate state on Desktop projection
        val tx1 = instance.dispatch(CounterContractIntent.Increment)
        assertTrue(tx1 is TransactionOutcome.Committed)
        val tx2 = instance.dispatch(CounterContractIntent.SetNote("updated"))
        assertTrue(tx2 is TransactionOutcome.Committed)
        val revBeforeSwitch = instance.chronicle.currentRevision
        assertEquals(2L, revBeforeSwitch.value)

        val observedSwitches = mutableListOf<ProjectionId>()
        val disposeListener = instance.onProjectionChanged { id, _ -> observedSwitches.add(id) }

        // Build another projection without switching
        val markupPreview = instance.buildDocument(ProjectionId.Markup)
        assertEquals(ProjectionId.Markup, markupPreview.projectionId)
        assertEquals(ProjectionId.Desktop, instance.activeProjectionId)
        assertTrue(observedSwitches.isEmpty())

        // Switch projection -> zero Chronicle mutation, listener notified, document updated
        val mobileDoc = instance.switchProjection(ProjectionId.Mobile)
        assertEquals(ProjectionId.Mobile, instance.activeProjectionId)
        assertEquals(ProjectionId.Mobile, instance.document.projectionId)
        assertEquals(ProjectionId.Mobile, instance.root.projectionId)
        assertEquals(mobileDoc, instance.document)
        assertEquals(listOf(ProjectionId.Mobile), observedSwitches)
        assertEquals(revBeforeSwitch, instance.chronicle.currentRevision)
        assertEquals(1, instance.chronicle.readNow { instance.store.count.value })
        assertEquals("updated", instance.chronicle.readNow { instance.store.note.value })

        disposeListener()
        instance.switchProjection(ProjectionId.Desktop)
        assertEquals(listOf(ProjectionId.Mobile), observedSwitches)

        assertFailsWith<IllegalArgumentException> {
            instance.switchProjection(ProjectionId("nonexistent"))
        }
    }

    @Test
    fun semanticAuditorEnforcesContractsPrimitivesAndAllProjections() {
        val def = buildMultiProjectionCounterDef()
        val instance = def.instantiate()

        val allReports = SemanticAuditor.auditAllProjections(instance)
        assertEquals(setOf(ProjectionId.Desktop, ProjectionId.Mobile, ProjectionId.Markup), allReports.keys)
        for ((projId, report) in allReports) {
            assertTrue(report.passed, "Projection '${projId.value}' failed audit: ${report.violations}")
        }

        // Unbound required handle -> contract.unbound Error
        val unboundDef = buildMultiProjectionCounterDef(omitNoteInMobile = true)
        val unboundInstance = unboundDef.instantiate()
        val unboundAll = SemanticAuditor.auditAllProjections(unboundInstance)
        assertTrue(unboundAll.getValue(ProjectionId.Desktop).passed)
        val mobileFail = unboundAll.getValue(ProjectionId.Mobile)
        assertFalse(mobileFail.passed)
        assertTrue(
            mobileFail.violations.any {
                it.ruleId == "contract.unbound" &&
                    it.nodeId == "note" &&
                    it.severity == AuditSeverity.Error
            },
            "Expected contract.unbound error for 'note', got ${mobileFail.violations}",
        )

        // Duplicate binding on non-multi-binding handle -> contract.duplicate Error
        val dupDef = buildMultiProjectionCounterDef(duplicateIncrementInMobile = true)
        val dupInstance = dupDef.instantiate()
        val dupReport = SemanticAuditor.audit(
            dupInstance.buildDocument(ProjectionId.Mobile),
            dupInstance.chronicle,
            dupDef.theme,
        )
        assertFalse(dupReport.passed)
        assertTrue(
            dupReport.violations.any {
                it.ruleId == "contract.duplicate" &&
                    it.nodeId == "increment" &&
                    it.severity == AuditSeverity.Error
            },
            "Expected contract.duplicate error for 'increment', got ${dupReport.violations}",
        )

        // Primitive auditing: img-alt, a11y-label, contrast
        val chronicle = Chronicle()
        val theme = ThemeSpec.synthesize()
        val lowContrastSurface = SurfaceContext(
            tone = SurfaceTone.Surface1,
            background = Oklch(0.42, 0.0, 0.0),
            foreground = Oklch(0.45, 0.0, 0.0),
            accent = Oklch(0.6, 0.1, 250.0),
        )
        val badScope = TopologyScope(id = "doc.prim", theme = theme)
        badScope.addNode(
            PrimitiveElementNode(
                id = NodeId("img.missing-alt"),
                tag = "img",
                staticAttrs = mapOf("src" to "/logo.png"),
            ),
        )
        badScope.addNode(
            PrimitiveElementNode(
                id = NodeId("img.decorative-ok"),
                tag = "img",
                staticAttrs = mapOf("src" to "/sep.png", "alt" to ""),
            ),
        )
        badScope.addNode(
            PrimitiveElementNode(
                id = NodeId("img.aria-hidden-ok"),
                tag = "img",
                staticAttrs = mapOf("src" to "/icon.png", "aria-hidden" to "true"),
            ),
        )
        badScope.addNode(
            PrimitiveElementNode(
                id = NodeId("btn.unlabeled"),
                tag = "button",
                interactive = true,
                onClick = {},
            ),
        )
        badScope.addNode(
            PrimitiveElementNode(
                id = NodeId("btn.nested-text-ok"),
                tag = "button",
                interactive = true,
                children = listOf(PrimitiveElementNode(NodeId("btn.nested-text"), tag = "span", text = constSignal("Save"))),
            ),
        )
        badScope.addNode(
            PrimitiveElementNode(
                id = NodeId("box.bad-contrast"),
                tag = "div",
                surfaceContext = lowContrastSurface,
            ),
        )
        badScope.addNode(
            SvgNode(
                id = NodeId("svg.bad-contrast"),
                viewBox = "0 0 24 24",
                shapes = listOf(SvgShapeNode("circle", mapOf("cx" to "12", "cy" to "12", "r" to "10"))),
                surfaceContext = lowContrastSurface,
            ),
        )
        badScope.addNode(
            RawHtmlNode(
                id = NodeId("html.bad-contrast"),
                html = "<div data-blok-slot=\"msg\">hi</div>",
                surfaceContext = lowContrastSurface,
            ),
        )

        val primReport = SemanticAuditor.audit(badScope.buildDocument(), chronicle, theme)
        assertFalse(primReport.passed)
        assertTrue(primReport.violations.any { it.ruleId == "primitive.img-alt" && it.nodeId == "img.missing-alt" })
        assertFalse(primReport.violations.any { it.nodeId == "img.decorative-ok" })
        assertFalse(primReport.violations.any { it.nodeId == "img.aria-hidden-ok" })
        assertTrue(primReport.violations.any { it.ruleId == "primitive.a11y-label" && it.nodeId == "btn.unlabeled" })
        assertFalse(primReport.violations.any { it.nodeId == "btn.nested-text-ok" })
        assertTrue(primReport.violations.any { it.ruleId == "primitive.contrast" && it.nodeId == "box.bad-contrast" })
        assertTrue(primReport.violations.any { it.ruleId == "primitive.contrast" && it.nodeId == "svg.bad-contrast" })
        assertTrue(primReport.violations.any { it.ruleId == "primitive.contrast" && it.nodeId == "html.bad-contrast" })
    }

    @Test
    fun islandIsolationDefaultsToShadowAndSupportsLightAndPrimitivesLayerCss() {
        val theme = ThemeSpec.synthesize()
        val scope = TopologyScope(id = "doc.islands", theme = theme)
        val manifest = SemanticIslandManifest(
            islandType = "chart",
            role = "img",
            accessibleName = constSignal("Metrics chart"),
            keyboardModel = KeyboardModel.None,
        )

        scope.island(
            id = "island.default",
            manifest = manifest,
            props = constSignal(1),
            summaryText = constSignal("1 point"),
        )
        scope.island(
            id = "island.light",
            manifest = manifest,
            props = constSignal(2),
            summaryText = constSignal("2 points"),
            isolation = IslandIsolation.Light,
        )

        val doc = scope.buildDocument()
        val defaultIsland = doc.children[0] as SemanticIslandNode<*>
        val lightIsland = doc.children[1] as SemanticIslandNode<*>
        assertEquals(IslandIsolation.Shadow, defaultIsland.isolation)
        assertEquals(IslandIsolation.Light, lightIsland.isolation)

        val css = CssSynthesizer.synthesize(theme)
        assertTrue(css.contains("@layer blok.reset, blok.tokens, blok.layout, blok.primitives, blok.surfaces, blok.overlays, blok.motion, blok.responsive, blok.cortex;"))
        assertTrue(css.contains("@layer blok.primitives {"))
        assertTrue(css.contains("img, video, svg {"))
        assertTrue(css.contains(".blok-prim-button"))
        assertTrue(css.contains(".blok-prim-input"))
        assertTrue(css.contains(".blok-prim-scroll"))
        assertTrue(css.contains(".blok-prim-dialog::backdrop"))
        assertTrue(css.contains("--blok-surface-bg"))
        assertTrue(css.contains("--blok-surface-fg"))
    }

    @Test
    fun customDerivedSignalTracksDependenciesAndReadsOverlayWrites() {
        val chronicle = Chronicle()
        val count = chronicle.cell("derived.count", 1)
        val suffix = chronicle.cell("derived.suffix", "x")
        val derived = object : Signal<String> {
            override val signalId: String = "custom:derived"
            override val label: String = "customDerived"
            override fun currentUntracked(): String =
                "${count.currentUntracked()}:${suffix.currentUntracked()}"
            override fun readTracked(scope: ReadScope): String = with(scope) {
                "${count.value}:${suffix.value}"
            }
        }

        chronicle.registerInvariant("derived.non-bad", "Derived signal must not end with :bad") {
            if (derived.value.endsWith(":bad")) {
                InvariantVerdict.Fail("bad suffix")
            } else {
                InvariantVerdict.Pass
            }
        }

        val observed = mutableListOf<String>()
        val handle = chronicle.subscribeBinding("binding.derived") {
            observed.add(derived.value)
        }
        assertEquals(listOf("1:x"), observed)

        val okOutcome = chronicle.transact("Increment") {
            count.set(2)
        }
        assertTrue(okOutcome is TransactionOutcome.Committed)
        assertEquals(listOf("1:x", "2:x"), observed)

        val rejectedOutcome = chronicle.transact("BadSuffix") {
            suffix.set("bad")
        }
        assertTrue(rejectedOutcome is TransactionOutcome.Rejected)
        assertEquals(listOf("1:x", "2:x"), observed)

        val suffixOutcome = chronicle.transact("GoodSuffix") {
            suffix.set("y")
        }
        assertTrue(suffixOutcome is TransactionOutcome.Committed)
        assertEquals(listOf("1:x", "2:x", "2:y"), observed)

        handle.dispose()
    }

    @Test
    fun blokContractAutoDerivesSimulatedGuardsAndPropagatesToListItemsAndSubBloks() {
        class ItemContract(key: String, item: Signal<String>) : BlokContract() {
            val label = readout("item.label", item.map { it.uppercase() })
            val bump = action("item.bump") { CounterContractIntent.Increment }
        }

        class SubContract : BlokContract() {
            val subInc = action("sub.inc") { CounterContractIntent.Increment }
        }

        class GuardedContract(store: CounterContractStore) : BlokContract() {
            val increment = action("increment", description = "Increment with autoGuard") {
                CounterContractIntent.Increment
            }
            val unguarded = action("unguarded", autoGuard = false, showGuardHint = false, required = false) {
                CounterContractIntent.Increment
            }
            val items = list(
                id = "items",
                items = constSignal(listOf("one")),
                keyOf = { it },
                required = false,
            ) { key, itemSig -> ItemContract(key, itemSig) }
        }

        val def = BlokDefinition<CounterContractStore, CounterContractIntent, Unit>(
            id = "blok.autoguard.test",
            description = "Auto-derived SimulatedGuard in BlokContract",
            theme = ThemeSpec.synthesize(),
            intentCodec = AutoIntentCodec(CounterContractIntent.serializer()),
            createStore = { CounterContractStore(it) },
            intentDescriptors = emptyList(),
            registerInvariants = { chronicle, store ->
                chronicle.registerInvariant("count.cap", "Count must remain <= 1") {
                    if (store.count.value > 1) InvariantVerdict.Fail("Count cap exceeded")
                    else InvariantVerdict.Pass
                }
            },
            transition = { store, intent ->
                when (intent) {
                    CounterContractIntent.Increment -> store.count.update { it + 1 }
                    is CounterContractIntent.SetNote -> store.note.set(intent.note)
                }
                emptyList()
            },
            titleSignal = { constSignal("AutoGuard") },
            themeModeSignal = { it.themeMode },
            contractFactory = { GuardedContract(it) },
            projections = mapOf(
                ProjectionId.Default to { store ->
                    val c = contract as GuardedContract
                    val btnId = NodeId("btn.inc")
                    addNode(
                        PrimitiveElementNode(
                            id = btnId,
                            tag = "button",
                            text = constSignal("Inc"),
                            boundHandleId = c.increment.id,
                            guard = c.increment.guard,
                            interactive = true,
                            onClick = { c.increment.intent() },
                        ),
                    )
                    recordBoundHandle(c.increment.id, btnId)

                    mountSubBlok(
                        chronicle = store.chronicle,
                        namespace = "child",
                        childStore = store,
                        childContract = SubContract(),
                        liftIntent = { ci: CounterContractIntent -> ci },
                    ) { _, subC ->
                        val subBtnId = NodeId("child.btn.inc")
                        addNode(
                            PrimitiveElementNode(
                                id = subBtnId,
                                tag = "button",
                                text = constSignal("Sub Inc"),
                                boundHandleId = subC.subInc.id,
                                guard = subC.subInc.guard,
                                interactive = true,
                                onClick = { subC.subInc.intent() },
                            ),
                        )
                        recordBoundHandle(subC.subInc.id, subBtnId)
                    }
                },
            ),
        )

        val instance = def.instantiate()
        val c = instance.contract as GuardedContract

        // Root ActionHandle with autoGuard=true gets auto-populated guard; autoGuard=false stays null
        val rootGuard = c.increment.guard
        assertTrue(rootGuard != null, "Expected BlokDefinition.instantiate to auto-bind ActionHandle.guard")
        assertTrue(c.unguarded.guard == null, "Expected autoGuard=false to leave guard null")
        assertTrue(instance.chronicle.readNow { rootGuard.value } is SimulationVerdict.Allowed)

        // ListHandle propagates guardFactory to per-item contracts
        val itemSignal = instance.chronicle.keyedSignal("k.one", "one")
        val itemContract = c.items.resolveItemContract("one", itemSignal)
        assertTrue(itemContract.bump.guard != null, "Expected ListHandle to propagate guardFactory to ItemC")
        assertEquals("ONE", instance.chronicle.readNow { itemContract.label.value.value })
        itemSignal.updateValue("updated")
        assertEquals("UPDATED", instance.chronicle.readNow { itemContract.label.value.value })

        // Mounted SubBlok contract inherits lifted guardFactory and passes strict bijection audit
        val auditBefore = SemanticAuditor.audit(instance.root, instance.chronicle, def.theme)
        assertTrue(auditBefore.passed, "Expected valid audit before increment: ${auditBefore.violations}")
        val subScope = instance.root.mountedContractScopes.single()
        val subContract = subScope.contract as SubContract
        assertTrue(subContract.subInc.guard != null, "Expected mountSubBlok to attach guardFactory to child contract")

        // Reaching cap blocks root, item, and SubBlok guards simultaneously!
        assertTrue(instance.dispatch(CounterContractIntent.Increment) is TransactionOutcome.Committed)
        val rootVerdict = instance.chronicle.readNow { rootGuard.value }
        val itemVerdict = instance.chronicle.readNow { itemContract.bump.guard!!.value }
        val subVerdict = instance.chronicle.readNow { subContract.subInc.guard!!.value }
        assertTrue(rootVerdict is SimulationVerdict.Blocked && rootVerdict.primaryReason.contains("count.cap"))
        assertTrue(itemVerdict is SimulationVerdict.Blocked && itemVerdict.primaryReason.contains("count.cap"))
        assertTrue(subVerdict is SimulationVerdict.Blocked && subVerdict.primaryReason.contains("count.cap"))
        itemSignal.dispose()
    }

    @Test
    fun semanticAuditorEnforcesStrictBijectionForPrimitivesRawHtmlDetailsItemAndSubBlokContracts() {
        val chronicle = Chronicle()
        val store = CounterContractStore(chronicle)
        val contract = CounterContract(store)
        val theme = ThemeSpec.synthesize()

        val scope = TopologyScope(id = "doc.strict", theme = theme, contract = contract)
        // Valid registered bindings for required handles
        scope.addNode(
            PrimitiveElementNode(
                id = NodeId("ok.inc"),
                tag = "button",
                text = constSignal("Increment"),
                boundHandleId = contract.increment.id,
                interactive = true,
                onClick = { contract.increment.intent() },
            ),
        )
        scope.recordBoundHandle(contract.increment.id, NodeId("ok.inc"))
        scope.addNode(
            PrimitiveElementNode(
                id = NodeId("ok.note"),
                tag = "input",
                inputValue = contract.noteInput.value,
                boundHandleId = contract.noteInput.id,
                interactive = true,
                accessibleLabel = "Note",
                onInput = { contract.noteInput.onInput(it) },
            ),
        )
        scope.recordBoundHandle(contract.noteInput.id, NodeId("ok.note"))

        // Exempt pure local chrome (<details>/<summary>) must NOT fail strict bijection
        scope.addNode(
            PrimitiveElementNode(
                id = NodeId("ok.details"),
                tag = "details",
                children = listOf(
                    PrimitiveElementNode(id = NodeId("ok.summary"), tag = "summary", text = constSignal("More info")),
                ),
            ),
        )

        // Violation 1: Interactive PrimitiveElementNode missing boundHandleId
        scope.addNode(
            PrimitiveElementNode(
                id = NodeId("rogue.btn"),
                tag = "button",
                text = constSignal("Smuggled Action"),
                interactive = true,
                onClick = { CounterContractIntent.Increment },
            ),
        )

        // Violation 2: Interactive PrimitiveElementNode with unregistered HandleId
        scope.addNode(
            PrimitiveElementNode(
                id = NodeId("unknown.btn"),
                tag = "button",
                text = constSignal("Unknown Handle Action"),
                boundHandleId = HandleId("does.not.exist"),
                interactive = true,
                onClick = { CounterContractIntent.Increment },
            ),
        )

        // Violation 3: Interactive RawHtmlBindings missing or unregistered handleIds
        scope.addNode(
            RawHtmlNode(
                id = NodeId("rogue.raw"),
                html = "<button data-blok-slot=\"a\">Go</button><input data-blok-slot=\"b\" /><button data-blok-slot=\"c\">Opt</button>",
                bindings = listOf(
                    RawHtmlBinding.ActionBinding(slotKey = "a", handleId = null, onTrigger = { CounterContractIntent.Increment }),
                    RawHtmlBinding.InputBinding(slotKey = "b", handleId = HandleId("fake.input"), value = store.note, onInput = { CounterContractIntent.SetNote(it) }),
                    RawHtmlBinding.ChoiceBinding(slotKey = "c", handleId = null, selected = store.themeMode, value = ThemeMode.Dark, onSelect = { CounterContractIntent.Increment }),
                ),
            ),
        )

        // Violation 4: Mounted SubBlok with its own contract missing a required handle & having a rogue button
        class StrictSubContract : BlokContract() {
            val requiredSubAction = action("sub.required") { CounterContractIntent.Increment }
        }
        scope.mountSubBlok(
            chronicle = chronicle,
            namespace = "strictsub",
            childStore = store,
            childContract = StrictSubContract(),
            liftIntent = { ci: CounterContractIntent -> ci },
        ) { _, _ ->
            addNode(
                PrimitiveElementNode(
                    id = NodeId("strictsub.rogue"),
                    tag = "button",
                    text = constSignal("Rogue Sub Button"),
                    interactive = true,
                    onClick = { CounterContractIntent.Increment },
                ),
            )
        }

        val report = SemanticAuditor.audit(scope.buildDocument(), chronicle, theme)
        assertFalse(report.passed)
        assertTrue(report.violations.any { it.ruleId == "contract.unregistered-interactive" && it.nodeId == "rogue.btn" })
        assertTrue(report.violations.any { it.ruleId == "contract.unregistered-interactive" && it.nodeId == "unknown.btn" })
        assertTrue(report.violations.any { it.ruleId == "contract.unregistered-interactive" && it.nodeId == "rogue.raw#a" })
        assertTrue(report.violations.any { it.ruleId == "contract.unregistered-interactive" && it.nodeId == "rogue.raw#b" })
        assertTrue(report.violations.any { it.ruleId == "contract.unregistered-interactive" && it.nodeId == "rogue.raw#c" })
        assertTrue(report.violations.any { it.ruleId == "contract.unregistered-interactive" && it.nodeId == "strictsub.rogue" })
        assertTrue(report.violations.any { it.ruleId == "contract.unbound" && it.nodeId == "sub.required" })
        assertFalse(report.violations.any { it.nodeId == "ok.details" || it.nodeId == "ok.summary" })
    }

    private fun buildMultiProjectionCounterDef(
        omitNoteInMobile: Boolean = false,
        duplicateIncrementInMobile: Boolean = false,
    ): BlokDefinition<CounterContractStore, CounterContractIntent, Unit> {
        return BlokDefinition(
            id = "blok.counter.contract",
            description = "Multi-projection counter contract test",
            theme = ThemeSpec.synthesize(),
            intentCodec = AutoIntentCodec(CounterContractIntent.serializer()),
            createStore = { CounterContractStore(it) },
            intentDescriptors = emptyList(),
            registerInvariants = { _, _ -> },
            transition = { store, intent ->
                when (intent) {
                    CounterContractIntent.Increment -> store.count.update { it + 1 }
                    is CounterContractIntent.SetNote -> store.note.set(intent.note)
                }
                emptyList()
            },
            titleSignal = { constSignal("Counter") },
            themeModeSignal = { it.themeMode },
            contractFactory = { CounterContract(it) },
            defaultProjection = ProjectionId.Desktop,
            projections = mapOf(
                ProjectionId.Desktop to { store ->
                    val c = contract as CounterContract
                    withSurface(theme.contextFor(SurfaceTone.Surface1)) {
                        val children = buildChildNodes {
                            val incId = NodeId("desktop.inc")
                            addNode(
                                PrimitiveElementNode(
                                    id = incId,
                                    tag = "button",
                                    text = constSignal("Increment"),
                                    boundHandleId = c.increment.id,
                                    interactive = true,
                                    surfaceContext = surfaceContext,
                                    onClick = { c.increment.intent() },
                                ),
                            )
                            recordBoundHandle(c.increment.id, incId)

                            val noteId = NodeId("desktop.note")
                            addNode(
                                PrimitiveElementNode(
                                    id = noteId,
                                    tag = "input",
                                    inputValue = c.noteInput.value,
                                    boundHandleId = c.noteInput.id,
                                    interactive = true,
                                    accessibleLabel = "Note",
                                    onInput = { v -> c.noteInput.onInput(v) },
                                ),
                            )
                            recordBoundHandle(c.noteInput.id, noteId)

                            // Multi-binding ReadoutHandle bound twice cleanly
                            val readout1 = NodeId("desktop.readout-1")
                            val readout2 = NodeId("desktop.readout-2")
                            addNode(PrimitiveElementNode(readout1, tag = "span", text = constSignal("Count")))
                            addNode(PrimitiveElementNode(readout2, tag = "span", text = constSignal("Count copy")))
                            recordBoundHandle(c.countReadout.id, readout1)
                            recordBoundHandle(c.countReadout.id, readout2)
                        }
                        children.forEach { addNode(it) }
                    }
                },
                ProjectionId.Mobile to { _ ->
                    val c = contract as CounterContract
                    val incId = NodeId("mobile.inc")
                    addNode(
                        PrimitiveElementNode(
                            id = incId,
                            tag = "button",
                            text = constSignal("+1"),
                            boundHandleId = c.increment.id,
                            interactive = true,
                        ),
                    )
                    recordBoundHandle(c.increment.id, incId)
                    if (duplicateIncrementInMobile) {
                        val dupId = NodeId("mobile.inc-dup")
                        addNode(
                            PrimitiveElementNode(
                                id = dupId,
                                tag = "button",
                                text = constSignal("+1 again"),
                                boundHandleId = c.increment.id,
                                interactive = true,
                            ),
                        )
                        recordBoundHandle(c.increment.id, dupId)
                    }
                    if (!omitNoteInMobile) {
                        val noteId = NodeId("mobile.note")
                        addNode(
                            PrimitiveElementNode(
                                id = noteId,
                                tag = "input",
                                inputValue = c.noteInput.value,
                                boundHandleId = c.noteInput.id,
                                interactive = true,
                                accessibleLabel = "Mobile Note",
                            ),
                        )
                        recordBoundHandle(c.noteInput.id, noteId)
                    }
                },
                ProjectionId.Markup to { _ ->
                    val c = contract as CounterContract
                    val rawId = NodeId("markup.root")
                    addNode(
                        RawHtmlNode(
                            id = rawId,
                            html = "<button data-blok-slot=\"inc\">+</button><input data-blok-slot=\"note\" />",
                            bindings = listOf(
                                RawHtmlBinding.ActionBinding("inc", c.increment.id, { c.increment.intent() }),
                                RawHtmlBinding.InputBinding("note", c.noteInput.id, c.noteInput.value, { c.noteInput.onInput(it) }),
                            ),
                            boundHandleIds = listOf(c.increment.id, c.noteInput.id),
                            surfaceContext = surfaceContext,
                        ),
                    )
                    recordBoundHandle(c.increment.id, rawId)
                    recordBoundHandle(c.noteInput.id, rawId)
                },
            ),
        )
    }
}
