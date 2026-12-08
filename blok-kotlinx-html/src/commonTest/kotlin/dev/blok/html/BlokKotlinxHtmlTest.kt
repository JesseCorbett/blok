@file:OptIn(BlokInternal::class)

package dev.blok.html

import dev.blok.BlokInternal
import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.InvariantVerdict
import dev.blok.chronicle.NodeId
import dev.blok.chronicle.SimulationVerdict
import dev.blok.chronicle.constSignal
import dev.blok.contract.ActionHandle
import dev.blok.contract.BlokContract
import dev.blok.contract.Bound
import dev.blok.contract.ChoiceHandle
import dev.blok.contract.ChoiceHandleOption
import dev.blok.contract.HandleId
import dev.blok.contract.ProjectionId
import dev.blok.contract.RangeFieldHandle
import dev.blok.contract.ReadoutHandle
import dev.blok.contract.TextFieldHandle
import dev.blok.spec.BlokDefinition
import dev.blok.spec.BlokStore
import dev.blok.spec.IntentCodec
import dev.blok.spec.SemanticAuditor
import dev.blok.style.Oklch
import dev.blok.style.SpaceToken
import dev.blok.style.StyleModifier
import dev.blok.style.SurfaceContext
import dev.blok.style.SurfaceTone
import dev.blok.style.ThemeMode
import dev.blok.style.ThemeSpec
import dev.blok.style.contextFor
import dev.blok.topology.RawHtmlBinding
import dev.blok.topology.RawHtmlNode
import dev.blok.topology.TopologyScope
import kotlinx.html.button
import kotlinx.html.div
import kotlinx.html.input
import kotlinx.html.p
import kotlinx.html.span
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private sealed interface HtmlTestIntent {
    data object Deploy : HtmlTestIntent
    data class Rename(val name: String) : HtmlTestIntent
    data class SetReplicas(val count: Int) : HtmlTestIntent
    data class SetEnv(val env: String) : HtmlTestIntent
}

private class HtmlTestStore(chronicle: Chronicle) : BlokStore(chronicle, "html-test") {
    val serviceName by cell("gateway")
    val replicas by cell(3)
    val env by cell("staging")
    val active by cell(true)
    val badgeAttr by cell<String?>("live")
    val canDeploy by cell(true)
}

private class HtmlTestContract(store: HtmlTestStore) : BlokContract() {
    val deploy = action<HtmlTestIntent>(
        id = "deploy",
        additionalEnabled = store.canDeploy,
        description = "Deploy service",
    ) {
        HtmlTestIntent.Deploy
    }
    val serviceInput = textField<HtmlTestIntent>("serviceName", store.serviceName, description = "Service name") {
        HtmlTestIntent.Rename(it)
    }
    val replicasRange = rangeField<HtmlTestIntent>("replicas", store.replicas, min = 1, max = 10, step = 1) {
        HtmlTestIntent.SetReplicas(it)
    }
    val envChoice = choice<String, HtmlTestIntent>(
        id = "env",
        selected = store.env,
        options = listOf(
            ChoiceHandleOption("staging", "Staging"),
            ChoiceHandleOption("prod", "Production"),
        ),
    ) { HtmlTestIntent.SetEnv(it) }
    val summary = readout("summary", store.replicas) { "$it pods" }
}

class BlokKotlinxHtmlTest {

    @Test
    fun rawHtmlRendersSsrMarkersBindingsAndPassesSemanticAuditor() {
        val chronicle = Chronicle()
        val store = HtmlTestStore(chronicle)
        val contract = HtmlTestContract(store)
        val theme = ThemeSpec.synthesize()

        var deployReceipt: Bound<ActionHandle<HtmlTestIntent>>? = null
        var inputReceipt: Bound<TextFieldHandle<HtmlTestIntent>>? = null
        var rangeReceipt: Bound<RangeFieldHandle<HtmlTestIntent>>? = null
        var choiceReceipt: Bound<ChoiceHandle<String, HtmlTestIntent>>? = null
        var readoutReceipt: Bound<ReadoutHandle<Int>>? = null

        val scope = TopologyScope(
            id = "doc.html",
            theme = theme,
            contract = contract,
            projectionId = ProjectionId.Markup,
        )

        scope.withSurface(theme.contextFor(SurfaceTone.Surface1)) {
            rawHtml(
                id = "deploy.panel",
                classes = listOf("panel"),
                modifier = StyleModifier.Empty.padding(SpaceToken.Md),
            ) {
                div("card") {
                    span {
                        bindClass("is-active", store.active)
                        bindAttr("data-status", store.badgeAttr)
                        bindText(store.serviceName)
                    }
                    p {
                        readoutReceipt = bindReadout(contract.summary)
                    }
                    input {
                        inputReceipt = bindInput(contract.serviceInput)
                    }
                    input {
                        rangeReceipt = bindRange(contract.replicasRange)
                    }
                    div {
                        choiceReceipt = bindChoice(contract.envChoice)
                    }
                    with(bindingContext) {
                        button {
                            deployReceipt = bindAction(contract.deploy)
                            +"Deploy"
                        }
                    }
                }
            }
        }

        val doc = scope.buildDocument()
        assertEquals(1, doc.children.size)
        val rawNode = doc.children.single() as RawHtmlNode
        assertEquals(NodeId("deploy.panel"), rawNode.id)
        assertEquals(listOf("panel"), rawNode.classes)
        assertEquals(SpaceToken.Md, rawNode.modifier.padding)
        assertEquals(theme.contextFor(SurfaceTone.Surface1), rawNode.surfaceContext)

        // Receipts & bound handle tracking on DocumentRootNode
        assertEquals(contract.deploy.id, deployReceipt?.handleId)
        assertEquals(contract.serviceInput.id, inputReceipt?.handleId)
        assertEquals(contract.replicasRange.id, rangeReceipt?.handleId)
        assertEquals(contract.envChoice.id, choiceReceipt?.handleId)
        assertEquals(contract.summary.id, readoutReceipt?.handleId)

        assertEquals(
            setOf(
                contract.deploy.id,
                contract.serviceInput.id,
                contract.replicasRange.id,
                contract.envChoice.id,
                contract.summary.id,
            ),
            doc.boundHandles.keys,
        )
        assertEquals(listOf(NodeId("deploy.panel")), doc.boundHandles[contract.deploy.id])

        // SSR HTML output contains deterministic slot markers and initial values
        val html = rawNode.html
        assertTrue(html.contains("data-blok-slot=\"slot-0\""), "Expected slot-0 in $html")
        assertTrue(html.contains("class=\"is-active\""), "Expected initial active class in $html")
        assertTrue(html.contains("data-status=\"live\""), "Expected initial attr in $html")
        assertTrue(html.contains(">gateway</span>"), "Expected initial text in $html")
        assertTrue(html.contains("data-blok-slot=\"slot-1\""), "Expected slot-1 in $html")
        assertTrue(html.contains(">3 pods</p>"), "Expected formatted readout in $html")
        assertTrue(html.contains("value=\"gateway\""), "Expected initial input value in $html")
        assertTrue(html.contains("type=\"range\""), "Expected range type in $html")
        assertTrue(html.contains("min=\"1\""), "Expected min=1 in $html")
        assertTrue(html.contains("max=\"10\""), "Expected max=10 in $html")
        assertTrue(html.contains("step=\"1\""), "Expected step=1 in $html")
        assertTrue(html.contains("value=\"3\""), "Expected initial range value in $html")
        assertTrue(html.contains("data-blok-selected=\"staging\""), "Expected initial choice attr in $html")
        assertTrue(html.contains(">Deploy</button>"), "Expected action button in $html")

        // Verify reactive bindings reflect Chronicle mutations
        val textBinding = rawNode.bindings.filterIsInstance<RawHtmlBinding.TextBinding>()
            .first { it.slotKey == "slot-0" }
        val readoutBinding = rawNode.bindings.filterIsInstance<RawHtmlBinding.TextBinding>()
            .first { it.slotKey == "slot-1" }
        val classBinding = rawNode.bindings.filterIsInstance<RawHtmlBinding.ClassToggleBinding>().single()
        val attrBinding = rawNode.bindings.filterIsInstance<RawHtmlBinding.AttrBinding>().single()
        val inputBindings = rawNode.bindings.filterIsInstance<RawHtmlBinding.InputBinding>()
        val actionBinding = rawNode.bindings.filterIsInstance<RawHtmlBinding.ActionBinding>().single()
        val choiceBindings = rawNode.bindings.filterIsInstance<RawHtmlBinding.ChoiceBinding<*>>()

        assertEquals(2, choiceBindings.size)
        assertEquals(HtmlTestIntent.Deploy, actionBinding.onTrigger())

        val textInputBinding = inputBindings.first { it.handleId == contract.serviceInput.id }
        val rangeInputBinding = inputBindings.first { it.handleId == contract.replicasRange.id }
        assertEquals(HtmlTestIntent.Rename("api"), textInputBinding.onInput("api"))
        assertEquals(HtmlTestIntent.SetReplicas(10), rangeInputBinding.onInput("99")) // clamped to max=10
        assertEquals(HtmlTestIntent.SetReplicas(1), rangeInputBinding.onInput("-5")) // clamped to min=1

        chronicle.transact("update-all") {
            store.serviceName.set("edge-proxy")
            store.replicas.set(7)
            store.active.set(false)
            store.badgeAttr.set(null)
            store.canDeploy.set(false)
        }

        chronicle.readNow {
            assertEquals("edge-proxy", textBinding.text.value)
            assertEquals("7 pods", readoutBinding.text.value)
            assertFalse(classBinding.active.value)
            assertNull(attrBinding.value.value)
            assertFalse(assertNotNull(actionBinding.enabled).value)
            assertEquals("7", rangeInputBinding.value.value)
        }

        val auditReport = SemanticAuditor.audit(doc, chronicle, theme)
        assertTrue(auditReport.passed, "Expected audit pass, got ${auditReport.violations}")
    }

    @Test
    fun explicitScopeExtensionHelpersAndChoiceOptionsWorkAndAuditFailuresAreDetected() {
        val chronicle = Chronicle()
        val store = HtmlTestStore(chronicle)
        val contract = HtmlTestContract(store)
        val theme = ThemeSpec.synthesize()

        // Valid multi-option choice via explicit scope functions
        val validScope = TopologyScope(
            id = "doc.explicit",
            theme = theme,
            contract = contract,
            projectionId = ProjectionId.Markup,
        )
        validScope.rawHtml("controls") {
            span { bindReadout(bindingScope, contract.summary) }
            input { bindInput(bindingScope, contract.serviceInput) }
            input { bindRange(bindingScope, contract.replicasRange) }
            button {
                bindAction(bindingScope, contract.deploy)
                +"Ship"
            }
            for (opt in contract.envChoice.options) {
                button {
                    bindChoiceOption(bindingScope, contract.envChoice, opt)
                    +opt.label
                }
            }
        }
        val validDoc = validScope.buildDocument()
        val validReport = SemanticAuditor.audit(validDoc, chronicle, theme)
        assertTrue(validReport.passed, "Expected valid audit, got ${validReport.violations}")
        val rawHtml = (validDoc.children.single() as RawHtmlNode).html
        assertTrue(rawHtml.contains("aria-pressed=\"true\""))
        assertTrue(rawHtml.contains("aria-pressed=\"false\""))

        // Low-contrast SurfaceContext + missing required handles fail SemanticAuditor
        val badSurface = SurfaceContext(
            tone = SurfaceTone.Surface1,
            background = Oklch(0.45, 0.0, 0.0),
            foreground = Oklch(0.47, 0.0, 0.0),
            accent = Oklch(0.6, 0.1, 250.0),
        )
        val badScope = TopologyScope(
            id = "doc.bad",
            theme = theme,
            contract = contract,
            projectionId = ProjectionId.Markup,
        )
        badScope.withSurface(badSurface) {
            rawHtml("bad.panel") {
                button {
                    bindAction(contract.deploy)
                    +"Deploy"
                }
            }
        }
        val badReport = SemanticAuditor.audit(badScope.buildDocument(), chronicle, theme)
        assertFalse(badReport.passed)
        assertTrue(badReport.violations.any { it.ruleId == "primitive.contrast" && it.nodeId == "bad.panel" })
        assertTrue(badReport.violations.any { it.ruleId == "contract.unbound" && it.nodeId == "serviceName" })
    }

    @Test
    fun rawHtmlSsrRendererUpdatesAllSlotsIncludingClassToggleWithoutRegex() {
        val chronicle = Chronicle()
        val store = HtmlTestStore(chronicle)
        val contract = HtmlTestContract(store)
        val theme = ThemeSpec.synthesize()

        val scope = TopologyScope(
            id = "doc.ssr.rerender",
            theme = theme,
            contract = contract,
            projectionId = ProjectionId.Markup,
        )
        scope.rawHtml("panel.ssr") {
            span {
                bindClass("is-active", store.active)
                bindAttr("data-status", store.badgeAttr)
                bindText(store.serviceName)
            }
            p { bindReadout(contract.summary) }
            input { bindInput(contract.serviceInput) }
            input { bindRange(contract.replicasRange) }
            for (opt in contract.envChoice.options) {
                button {
                    bindChoiceOption(contract.envChoice, opt)
                    +opt.label
                }
            }
            button {
                bindAction(contract.deploy)
                +"Deploy"
            }
        }

        val rawNode = scope.buildDocument().children.single() as RawHtmlNode
        val renderer = assertNotNull(rawNode.renderHtml, "rawHtml must attach SSR renderHtml callback")

        // Initial render has active class, data-status, staging pressed
        val before = chronicle.readNow { renderer() }
        assertTrue(before.contains("class=\"is-active\""), "Expected is-active initially: $before")
        assertTrue(before.contains("data-status=\"live\""))
        assertTrue(before.contains(">gateway</span>"))
        assertTrue(before.contains(">3 pods</p>"))
        assertTrue(before.contains("value=\"gateway\""))
        assertTrue(before.contains("value=\"3\""))

        // Mutate state: active=false, badgeAttr=null, serviceName, replicas, env=prod, canDeploy=false
        chronicle.transact("mutate-ssr") {
            store.active.set(false)
            store.badgeAttr.set(null)
            store.serviceName.set("edge-router")
            store.replicas.set(8)
            store.env.set("prod")
            store.canDeploy.set(false)
        }

        val after = chronicle.readNow { renderer() }
        assertFalse(after.contains("is-active"), "ClassToggleBinding false must omit is-active: $after")
        assertFalse(after.contains("data-status="), "Null AttrBinding must omit data-status: $after")
        assertTrue(after.contains(">edge-router</span>"))
        assertTrue(after.contains(">8 pods</p>"))
        assertTrue(after.contains("value=\"edge-router\""))
        assertTrue(after.contains("value=\"8\""))
        assertTrue(after.contains("data-blok-choice-key=\"prod\"") && after.contains("aria-pressed=\"true\""))
        assertTrue(after.contains("aria-disabled=\"true\""), "Expected aria-disabled=true on disabled action: $after")
        assertFalse(after.contains("disabled=\"disabled\""), "Action button must use aria-disabled, not native disabled: $after")

        // Toggle active back to true and verify class re-appears
        chronicle.transact("reactivate") { store.active.set(true) }
        val reactivated = chronicle.readNow { renderer() }
        assertTrue(reactivated.contains("class=\"is-active\""), "Expected is-active restored: $reactivated")
    }

    @Test
    fun bindActionConsumesAutoDerivedSimulatedGuardWithAriaDisabledAndImpactAttrs() {
        val codec = object : IntentCodec<HtmlTestIntent> {
            override fun intentName(intent: HtmlTestIntent): String = intent::class.simpleName ?: "Intent"
            override fun encodePayload(intent: HtmlTestIntent): String = "{}"
            override fun decode(intentName: String, payloadJson: String): HtmlTestIntent = HtmlTestIntent.Deploy
        }
        val def = BlokDefinition<HtmlTestStore, HtmlTestIntent, Unit>(
            id = "blok.html.guard.test",
            description = "bindAction SimulatedGuard verification",
            theme = ThemeSpec.synthesize(),
            intentCodec = codec,
            createStore = { HtmlTestStore(it) },
            intentDescriptors = emptyList(),
            registerInvariants = { chronicle, store ->
                chronicle.registerInvariant("replicas.min-5", "Need >= 5 replicas before deploy") {
                    if (!store.active.value && store.replicas.value < 5) {
                        InvariantVerdict.Fail("Need at least 5 replicas to deploy")
                    } else {
                        InvariantVerdict.Pass
                    }
                }
            },
            transition = { store, intent ->
                when (intent) {
                    HtmlTestIntent.Deploy -> store.active.set(false)
                    is HtmlTestIntent.Rename -> store.serviceName.set(intent.name)
                    is HtmlTestIntent.SetReplicas -> store.replicas.set(intent.count)
                    is HtmlTestIntent.SetEnv -> store.env.set(intent.env)
                }
                emptyList()
            },
            titleSignal = { constSignal("HTML Guard") },
            themeModeSignal = { constSignal(ThemeMode.Dark) },
            contractFactory = { HtmlTestContract(it) },
            projections = mapOf(
                ProjectionId.Default to { _ ->
                    val c = contract as HtmlTestContract
                    rawHtml("guarded.panel") {
                        button {
                            bindAction(c.deploy)
                            +"Deploy"
                        }
                        input { bindInput(c.serviceInput) }
                        input { bindRange(c.replicasRange) }
                        div { bindChoice(c.envChoice) }
                    }
                },
            ),
        )

        val instance = def.instantiate()
        val rawNode = instance.document.children.single() as RawHtmlNode
        val html = rawNode.html
        val actionBinding = rawNode.bindings.filterIsInstance<RawHtmlBinding.ActionBinding>().single()

        // Blocked initially (replicas=3 < 5): uses aria-disabled="true" (NOT native disabled) + aria-description
        assertTrue(html.contains("aria-disabled=\"true\""), "Expected aria-disabled=true in $html")
        assertFalse(html.contains("disabled=\"disabled\""), "Must NOT emit native disabled on guarded action button: $html")
        assertTrue(html.contains("aria-description=\"[replicas.min-5]"), "Expected aria-description reason in $html")
        assertTrue(html.contains("data-blok-guard-status=\"blocked\""), "Expected blocked guard status in $html")
        assertTrue(html.contains("data-blok-guard-hint=\"true\""), "Expected guard hint marker in $html")
        assertNotNull(actionBinding.guard)
        assertTrue(instance.chronicle.readNow { actionBinding.guard!!.value } is SimulationVerdict.Blocked)
        assertFalse(instance.chronicle.readNow { actionBinding.enabled!!.value })

        // Raising replicas to 5 unlocks the guard reactively and surfaces data-blok-impact on SSR re-render too
        instance.dispatch(HtmlTestIntent.SetReplicas(5))
        assertTrue(instance.chronicle.readNow { actionBinding.guard!!.value } is SimulationVerdict.Allowed)
        assertTrue(instance.chronicle.readNow { actionBinding.enabled!!.value })

        val rerenderedHtml = instance.chronicle.readNow { assertNotNull(rawNode.renderHtml)() }
        assertFalse(rerenderedHtml.contains("aria-disabled=\"true\""), "Expected unlocked action via renderHtml: $rerenderedHtml")
        assertTrue(rerenderedHtml.contains("data-blok-guard-status=\"allowed\""), "Expected allowed status via renderHtml: $rerenderedHtml")
        assertTrue(rerenderedHtml.contains("data-blok-impact="), "Expected data-blok-impact via renderHtml: $rerenderedHtml")

        val unlockedDoc = instance.buildDocument()
        val unlockedHtml = (unlockedDoc.children.single() as RawHtmlNode).html
        assertFalse(unlockedHtml.contains("aria-disabled=\"true\""), "Expected unlocked action button: $unlockedHtml")
        assertTrue(unlockedHtml.contains("data-blok-guard-status=\"allowed\""), "Expected allowed guard status: $unlockedHtml")
        assertTrue(unlockedHtml.contains("data-blok-impact="), "Expected data-blok-impact on allowed button: $unlockedHtml")
    }
}
