@file:OptIn(BlokInternal::class)

package dev.blok.primitives

import dev.blok.BlokInternal
import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.InvariantVerdict
import dev.blok.chronicle.NodeId
import dev.blok.chronicle.SimulationVerdict
import dev.blok.chronicle.asSignal
import dev.blok.chronicle.constSignal
import dev.blok.contract.ActionHandle
import dev.blok.contract.AutocompleteToken
import dev.blok.contract.BlokContract
import dev.blok.contract.BooleanFieldHandle
import dev.blok.contract.Bound
import dev.blok.contract.ChoiceHandle
import dev.blok.contract.ChoiceHandleOption
import dev.blok.contract.FileDropHandle
import dev.blok.contract.FormHandle
import dev.blok.contract.HandleId
import dev.blok.contract.ListHandle
import dev.blok.contract.MultiChoiceHandle
import dev.blok.contract.NavigationHandle
import dev.blok.contract.NumberFieldHandle
import dev.blok.contract.OverlayHandle
import dev.blok.contract.ProjectionId
import dev.blok.contract.SelectedFileMeta
import dev.blok.contract.TextFieldHandle
import dev.blok.spec.BlokDefinition
import dev.blok.spec.BlokStore
import dev.blok.spec.IntentCodec
import dev.blok.spec.SemanticAuditor
import dev.blok.style.FlexDirection
import dev.blok.style.MediaEnvironment
import dev.blok.style.MediaSignals
import dev.blok.style.SurfaceTone
import dev.blok.style.ThemeMode
import dev.blok.style.ThemeSpec
import dev.blok.topology.KeyedListNode
import dev.blok.topology.PrimitiveElementNode
import dev.blok.topology.SemanticNode
import dev.blok.topology.TopologyScope
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

private enum class CloudRegion {
    UsEast,
    EuWest,
    ApSouth,
}

private enum class AlertChannel {
    Email,
    Slack,
    PagerDuty,
}

private sealed interface ControlSuiteIntent {
    data class UpdateEmail(val value: String) : ControlSuiteIntent
    data class UpdateNotes(val value: String) : ControlSuiteIntent
    data class UpdateSearch(val value: String) : ControlSuiteIntent
    data class ToggleTerms(val accepted: Boolean) : ControlSuiteIntent
    data class ToggleAutoScale(val enabled: Boolean) : ControlSuiteIntent
    data class SelectRegion(val region: CloudRegion) : ControlSuiteIntent
    data class Navigate(val route: String) : ControlSuiteIntent
    data class SetChannels(val channels: Set<AlertChannel>) : ControlSuiteIntent
    data class SetReplicas(val count: Double) : ControlSuiteIntent
    data class SelectFiles(val files: List<SelectedFileMeta>) : ControlSuiteIntent
    data object TogglePopover : ControlSuiteIntent
    data object ClosePopover : ControlSuiteIntent
    data object SubmitSettings : ControlSuiteIntent
}

private object ControlSuiteIntentCodec : IntentCodec<ControlSuiteIntent> {
    override fun intentName(intent: ControlSuiteIntent): String = intent::class.simpleName ?: "Intent"
    override fun encodePayload(intent: ControlSuiteIntent): String = "{}"
    override fun decode(intentName: String, payloadJson: String): ControlSuiteIntent = ControlSuiteIntent.SubmitSettings
}

private class ControlSuiteStore(chronicle: Chronicle) : BlokStore(chronicle, "ctrl") {
    val email by cell("")
    val emailError by computed { if ("@" in email.value) null else "Enter a valid email" }
    val notes by cell("Initial release notes")
    val search by cell("")
    val acceptedTerms by cell(false)
    val termsError by computed { if (acceptedTerms.value) null else "You must accept the terms" }
    val autoScale by cell(true)
    val region by cell(CloudRegion.UsEast)
    val regionError by computed<String?> { null }
    val activeRoute by cell("/settings")
    val channels by cell(setOf(AlertChannel.Email))
    val replicas by cell(4.0)
    val replicasError by computed<String?> { null }
    val files by cell(emptyList<SelectedFileMeta>())
    val filesError by computed<String?> { null }
    val popoverOpen by cell(false)
    val formDirty by cell(false)
    val formValid by computed { "@" in email.value && acceptedTerms.value }
    val formSubmitting by cell(false)
    val submittedCount by cell(0)
    val themeMode by cell(ThemeMode.Dark)
}

private class ControlSuiteContract(store: ControlSuiteStore) : BlokContract() {
    val settingsForm: FormHandle<ControlSuiteIntent> = form(
        id = "form.settings",
        dirty = store.formDirty,
        valid = store.formValid,
        submitting = store.formSubmitting,
        description = "Cluster settings form",
    ) { ControlSuiteIntent.SubmitSettings }

    val email: TextFieldHandle<ControlSuiteIntent> = textField(
        id = "field.email",
        value = store.email,
        error = store.emailError,
        hint = "Alerts are sent here",
        requiredField = true,
        autocomplete = AutocompleteToken.Email,
    ) { ControlSuiteIntent.UpdateEmail(it) }

    val notes: TextFieldHandle<ControlSuiteIntent> = textField(
        id = "field.notes",
        value = store.notes,
        hint = "Optional deployment notes",
        autocomplete = AutocompleteToken.Off,
    ) { ControlSuiteIntent.UpdateNotes(it) }

    val search: TextFieldHandle<ControlSuiteIntent> = textField(
        id = "field.search",
        value = store.search,
        autocomplete = AutocompleteToken.Search,
    ) { ControlSuiteIntent.UpdateSearch(it) }

    val terms: BooleanFieldHandle<ControlSuiteIntent> = booleanField(
        id = "field.terms",
        checked = store.acceptedTerms,
    ) { ControlSuiteIntent.ToggleTerms(it) }

    val autoScale: BooleanFieldHandle<ControlSuiteIntent> = booleanField(
        id = "field.autoscale",
        checked = store.autoScale,
    ) { ControlSuiteIntent.ToggleAutoScale(it) }

    val region: ChoiceHandle<CloudRegion, ControlSuiteIntent> = choice(
        id = "field.region",
        selected = store.region,
        options = listOf(
            ChoiceHandleOption(CloudRegion.UsEast, "US East (Virginia)", "us-east"),
            ChoiceHandleOption(CloudRegion.EuWest, "EU West (Dublin)", "eu-west"),
            ChoiceHandleOption(CloudRegion.ApSouth, "AP South (Mumbai)", "ap-south"),
        ),
    ) { ControlSuiteIntent.SelectRegion(it) }

    val settingsLink: NavigationHandle<ControlSuiteIntent> = navigation(
        id = "nav.settings",
        href = "/settings",
        isCurrent = store.activeRoute.map { it == "/settings" },
        required = true,
    ) { ControlSuiteIntent.Navigate("/settings") }

    val docsLink: NavigationHandle<ControlSuiteIntent> = navigation(
        id = "nav.docs",
        href = "https://blok.dev/docs",
        external = true,
        required = true,
    )

    val channels: MultiChoiceHandle<AlertChannel, ControlSuiteIntent> = multiChoice(
        id = "field.channels",
        selected = store.channels,
        options = listOf(
            ChoiceHandleOption(AlertChannel.Email, "Email", "email"),
            ChoiceHandleOption(AlertChannel.Slack, "Slack", "slack"),
            ChoiceHandleOption(AlertChannel.PagerDuty, "PagerDuty", "pagerduty"),
        ),
    ) { ControlSuiteIntent.SetChannels(it) }

    val replicas: NumberFieldHandle<ControlSuiteIntent> = numberField(
        id = "field.replicas",
        value = store.replicas,
        min = 1.0,
        max = 10.0,
        step = 1.0,
        error = store.replicasError,
        hint = "Between 1 and 10 replicas",
    ) { ControlSuiteIntent.SetReplicas(it) }

    val traceFiles: FileDropHandle<ControlSuiteIntent> = fileDrop(
        id = "field.files",
        selectedFiles = store.files,
        accept = listOf(".json", "text/csv"),
        multiple = false,
        maxBytes = 1_048_576L,
        error = store.filesError,
    ) { ControlSuiteIntent.SelectFiles(it) }

    val openHelp: ActionHandle<ControlSuiteIntent> = action(
        id = "act.open-help",
    ) { ControlSuiteIntent.TogglePopover }

    val helpPopover: OverlayHandle<ControlSuiteIntent> = overlay(
        id = "ov.help",
        isOpen = store.popoverOpen,
        modal = false,
        required = true,
    ) { ControlSuiteIntent.ClosePopover }
}

class FormAndControlPrimitivesTest {

    @Suppress("DEPRECATION")
    @Test
    fun allPart1AndPart2ControlPrimitivesBindCorrectlyAndPassStrictSemanticAudit() {
        val theme = ThemeSpec.synthesize()
        val receipts = mutableListOf<Any>()

        val def = BlokDefinition<ControlSuiteStore, ControlSuiteIntent, Unit>(
            id = "blok.controls.full",
            description = "Full Part 1 + Part 2 control primitives test",
            theme = theme,
            intentCodec = ControlSuiteIntentCodec,
            createStore = { ControlSuiteStore(it) },
            intentDescriptors = emptyList(),
            registerInvariants = { chronicle, store ->
                chronicle.registerInvariant("inv.submit.valid", "Submission requires valid email and terms") {
                    if (store.submittedCount.value > 0 && ("@" !in store.email.value || !store.acceptedTerms.value)) {
                        InvariantVerdict.Fail("Must enter email and accept terms")
                    } else {
                        InvariantVerdict.Pass
                    }
                }
            },
            transition = { store, intent ->
                when (intent) {
                    is ControlSuiteIntent.UpdateEmail -> {
                        store.email.set(intent.value)
                        store.formDirty.set(true)
                    }
                    is ControlSuiteIntent.UpdateNotes -> store.notes.set(intent.value)
                    is ControlSuiteIntent.UpdateSearch -> store.search.set(intent.value)
                    is ControlSuiteIntent.ToggleTerms -> store.acceptedTerms.set(intent.accepted)
                    is ControlSuiteIntent.ToggleAutoScale -> store.autoScale.set(intent.enabled)
                    is ControlSuiteIntent.SelectRegion -> store.region.set(intent.region)
                    is ControlSuiteIntent.Navigate -> store.activeRoute.set(intent.route)
                    is ControlSuiteIntent.SetChannels -> store.channels.set(intent.channels)
                    is ControlSuiteIntent.SetReplicas -> store.replicas.set(intent.count)
                    is ControlSuiteIntent.SelectFiles -> store.files.set(intent.files)
                    ControlSuiteIntent.TogglePopover -> store.popoverOpen.update { !it }
                    ControlSuiteIntent.ClosePopover -> store.popoverOpen.set(false)
                    ControlSuiteIntent.SubmitSettings -> store.submittedCount.update { it + 1 }
                }
                emptyList()
            },
            titleSignal = { constSignal("Cluster Settings") },
            themeModeSignal = { it.themeMode },
            contractFactory = { ControlSuiteContract(it) },
            projections = mapOf(
                ProjectionId.Default to { store ->
                    val c = contract as ControlSuiteContract
                    surface("surf.settings", tone = SurfaceTone.Surface1.asSignal) {
                        val bNavSpa: Bound<NavigationHandle<ControlSuiteIntent>> =
                            link("lnk.settings", c.settingsLink, label = "Settings".asSignal, variant = LinkVariant.Nav.asSignal)
                        val bNavExt: Bound<NavigationHandle<ControlSuiteIntent>> =
                            link("lnk.docs", c.docsLink, label = "Documentation".asSignal, variant = LinkVariant.Inline.asSignal)
                        val bHelpBtn: Bound<ActionHandle<ControlSuiteIntent>> =
                            button("btn.help", c.openHelp, label = "Anchor Help".asSignal, anchorId = "btn.help")
                        val bHelpPop: Bound<OverlayHandle<ControlSuiteIntent>> =
                            popover("pop.help", c.helpPopover, label = "Anchored Help".asSignal, anchorId = "btn.help") {
                                text("pop.help.body", "Tethered via CSS Anchor Positioning.".asSignal)
                            }
                        val bForm: Bound<FormHandle<ControlSuiteIntent>> = form("frm.settings", c.settingsForm) {
                            val bEmail: Bound<TextFieldHandle<ControlSuiteIntent>> = textInput(
                                id = "inp.email",
                                handle = c.email,
                                label = "Contact Email".asSignal,
                                placeholder = "ops@blok.dev".asSignal,
                                kind = InputKind.Email,
                            )
                            val bSearch: Bound<TextFieldHandle<ControlSuiteIntent>> = textInput(
                                id = "inp.search",
                                handle = c.search,
                                label = "Quick Search".asSignal,
                                placeholder = "Search settings...".asSignal,
                                inputType = "search",
                            )
                            val bNotes: Bound<TextFieldHandle<ControlSuiteIntent>> = textArea(
                                id = "ta.notes",
                                handle = c.notes,
                                label = "Deployment Notes".asSignal,
                                placeholder = "Add rollout context...".asSignal,
                                rows = 5,
                            )
                            val bTerms: Bound<BooleanFieldHandle<ControlSuiteIntent>> = checkbox(
                                id = "chk.terms",
                                handle = c.terms,
                                label = "Accept deployment terms".asSignal,
                                hint = "Required before production rollout".asSignal,
                                error = store.termsError,
                            )
                            val bSwitch: Bound<BooleanFieldHandle<ControlSuiteIntent>> = switchToggle(
                                id = "sw.autoscale",
                                handle = c.autoScale,
                                label = "Enable autoscaling".asSignal,
                                hint = "Automatically adjusts replica count".asSignal,
                            )
                            val bRegion: Bound<ChoiceHandle<CloudRegion, ControlSuiteIntent>> = selectField(
                                id = "sel.region",
                                handle = c.region,
                                label = "Primary Region".asSignal,
                                hint = "Select lowest-latency region".asSignal,
                                error = store.regionError,
                            )
                            val bChannels: Bound<MultiChoiceHandle<AlertChannel, ControlSuiteIntent>> = checkboxGroup(
                                id = "chkgrp.channels",
                                handle = c.channels,
                                label = "Alert Channels".asSignal,
                                showSelectAll = true,
                                layout = FlexDirection.Row,
                            )
                            val bReplicas: Bound<NumberFieldHandle<ControlSuiteIntent>> = numberInput(
                                id = "num.replicas",
                                handle = c.replicas,
                                label = "Replica Count".asSignal,
                                placeholder = "4".asSignal,
                                unitSuffix = "pods".asSignal,
                            )
                            val bFiles: Bound<FileDropHandle<ControlSuiteIntent>> = fileDropZone(
                                id = "file.trace",
                                handle = c.traceFiles,
                                label = "Flight Recorder Trace".asSignal,
                                hint = "Upload a JSON trace file".asSignal,
                            )
                            receipts.addAll(
                                listOf(bEmail, bSearch, bNotes, bTerms, bSwitch, bRegion, bChannels, bReplicas, bFiles),
                            )
                        }
                        receipts.addAll(listOf(bNavSpa, bNavExt, bHelpBtn, bHelpPop, bForm))
                    }
                },
            ),
        )

        val instance = def.instantiate()
        val chronicle = instance.chronicle
        val doc = instance.document
        val report = SemanticAuditor.audit(doc, chronicle, theme)
        assertTrue(report.passed, "Expected full controls document to pass SemanticAuditor: ${report.violations}")
        assertEquals(14, receipts.size)

        val byId = indexNodes(doc.children)

        // 1. Form + SimulatedGuard
        val formNode = byId.getValue("frm.settings")
        assertEquals("form", formNode.tag)
        assertEquals("", formNode.staticAttrs["novalidate"])
        assertNotNull(formNode.guard)
        assertIs<SimulationVerdict.Blocked>(chronicle.readNow { formNode.guard!!.value })
        assertEquals(ControlSuiteIntent.SubmitSettings, formNode.onSubmit!!.invoke())
        assertEquals("false", chronicle.readNow { formNode.dynamicAttrs.getValue("data-valid").value })

        // 2. Upgraded textInput with InputKind.Email, hint, error, requiredField, autocomplete
        val emailNode = byId.getValue("inp.email")
        assertEquals("email", emailNode.staticAttrs["type"])
        assertEquals("email", emailNode.staticAttrs["inputmode"])
        assertEquals("email", emailNode.staticAttrs["autocomplete"])
        assertEquals("", emailNode.staticAttrs["required"])
        assertEquals("true", emailNode.staticAttrs["aria-required"])
        assertEquals("true", chronicle.readNow { emailNode.dynamicAttrs.getValue("aria-invalid").value })
        assertEquals("inp.email.hint inp.email.error", chronicle.readNow { emailNode.dynamicAttrs.getValue("aria-describedby").value })

        // Backward-compatible inputType="search" overload
        val searchNode = byId.getValue("inp.search")
        assertEquals("search", searchNode.staticAttrs["type"])
        assertEquals("search", searchNode.staticAttrs["inputmode"])
        assertEquals("search", searchNode.staticAttrs["autocomplete"])

        // 3. textArea
        val areaNode = byId.getValue("ta.notes")
        assertEquals("textarea", areaNode.tag)
        assertEquals("5", areaNode.staticAttrs["rows"])
        assertEquals("block", areaNode.inlineStyles["resize"])
        assertEquals("Initial release notes", chronicle.readNow { areaNode.inputValue!!.value })
        assertEquals(ControlSuiteIntent.UpdateNotes("Updated"), areaNode.onInput!!.invoke("Updated"))

        // 4. checkbox
        val chkNode = byId.getValue("chk.terms")
        val chkLabel = byId.getValue("chk.terms.label")
        assertEquals("checkbox", chkNode.staticAttrs["type"])
        assertEquals("var(--blok-target-min, 36px)", chkLabel.inlineStyles["min-block-size"])
        assertEquals(false, chronicle.readNow { chkNode.checked!!.value })
        assertEquals("true", chronicle.readNow { chkNode.dynamicAttrs.getValue("aria-invalid").value })
        assertEquals(ControlSuiteIntent.ToggleTerms(true), chkNode.onCheckedChange!!.invoke(true))

        // 5. switchToggle
        val swNode = byId.getValue("sw.autoscale")
        assertEquals("button", swNode.tag)
        assertEquals("switch", swNode.role)
        assertEquals("true", chronicle.readNow { swNode.dynamicAttrs.getValue("aria-checked").value })
        assertEquals(ControlSuiteIntent.ToggleAutoScale(false), swNode.onClick!!.invoke())

        // 6. selectField
        val selNode = byId.getValue("sel.region")
        assertEquals("select", selNode.tag)
        assertEquals("us-east", chronicle.readNow { selNode.inputValue!!.value })
        assertEquals(3, selNode.children.size)
        val euOpt = byId.getValue("sel.region.option.eu-west")
        assertNull(chronicle.readNow { euOpt.dynamicAttrs.getValue("selected").value })
        assertEquals(ControlSuiteIntent.SelectRegion(CloudRegion.EuWest), selNode.onChange!!.invoke("eu-west"))

        // 7. link (SPA & external)
        val spaLink = byId.getValue("lnk.settings")
        assertEquals("a", spaLink.tag)
        assertTrue(spaLink.interceptSpaNavigation)
        assertEquals("/settings", spaLink.staticAttrs["href"])
        assertEquals("page", chronicle.readNow { spaLink.dynamicAttrs.getValue("aria-current").value })
        assertNull(spaLink.staticAttrs["rel"])
        assertEquals(ControlSuiteIntent.Navigate("/settings"), spaLink.onClick!!.invoke())

        val extLink = byId.getValue("lnk.docs")
        assertEquals("a", extLink.tag)
        assertFalse(extLink.interceptSpaNavigation)
        assertNull(extLink.onClick)
        assertEquals("noopener noreferrer", extLink.staticAttrs["rel"])
        assertEquals("https://blok.dev/docs", extLink.staticAttrs["href"])

        // 8. checkboxGroup with tri-state Select All
        val selectAllNode = byId.getValue("chkgrp.channels.select-all")
        // Initially 1 of 3 selected -> indeterminate=true, checked=false, aria-checked="mixed"
        assertFalse(chronicle.readNow { selectAllNode.checked!!.value })
        assertTrue(chronicle.readNow { selectAllNode.indeterminate!!.value })
        assertEquals("mixed", chronicle.readNow { selectAllNode.dynamicAttrs.getValue("aria-checked").value })

        // Select all -> checked=true, indeterminate=false, aria-checked="true"
        val selectAllIntent = selectAllNode.onCheckedChange!!.invoke(true) as ControlSuiteIntent.SetChannels
        assertEquals(AlertChannel.entries.toSet(), selectAllIntent.channels)
        instance.dispatch(selectAllIntent)
        assertTrue(chronicle.readNow { selectAllNode.checked!!.value })
        assertFalse(chronicle.readNow { selectAllNode.indeterminate!!.value })
        assertEquals("true", chronicle.readNow { selectAllNode.dynamicAttrs.getValue("aria-checked").value })

        // Clear all -> checked=false, indeterminate=false, aria-checked="false"
        val clearAllIntent = selectAllNode.onCheckedChange!!.invoke(false) as ControlSuiteIntent.SetChannels
        assertTrue(clearAllIntent.channels.isEmpty())
        instance.dispatch(clearAllIntent)
        assertFalse(chronicle.readNow { selectAllNode.checked!!.value })
        assertFalse(chronicle.readNow { selectAllNode.indeterminate!!.value })
        assertEquals("false", chronicle.readNow { selectAllNode.dynamicAttrs.getValue("aria-checked").value })

        // Toggle single option
        val slackOpt = byId.getValue("chkgrp.channels.option.slack")
        assertEquals(ControlSuiteIntent.SetChannels(setOf(AlertChannel.Slack)), slackOpt.onCheckedChange!!.invoke(true))

        // 9. Anchored popover + button anchorId
        val helpBtn = byId.getValue("btn.help")
        val helpPop = byId.getValue("pop.help")
        assertEquals("--blok-anchor-btn-help", helpBtn.inlineStyles["anchor-name"])
        assertEquals("--blok-anchor-btn-help", helpBtn.staticAttrs["data-blok-anchor-name"])
        assertEquals("--blok-anchor-btn-help", helpPop.inlineStyles["position-anchor"])
        assertEquals("--blok-anchor-btn-help", helpPop.staticAttrs["data-blok-anchor"])

        // 10. numberInput (intermediate typing resilience + clamping + stepper bounds)
        val numInput = byId.getValue("num.replicas")
        val numDec = byId.getValue("num.replicas.dec")
        val numInc = byId.getValue("num.replicas.inc")
        assertEquals("number", numInput.staticAttrs["type"])
        assertEquals("decimal", numInput.staticAttrs["inputmode"])
        assertEquals("1", numInput.staticAttrs["min"])
        assertEquals("10", numInput.staticAttrs["max"])
        assertEquals("4", chronicle.readNow { numInput.inputValue!!.value })
        assertEquals(Unit, numInput.onInput!!.invoke(""))
        assertEquals(Unit, numInput.onInput!!.invoke("-"))
        assertEquals(Unit, numInput.onInput!!.invoke("abc"))
        assertEquals(ControlSuiteIntent.SetReplicas(10.0), numInput.onInput!!.invoke("99"))
        assertEquals(ControlSuiteIntent.SetReplicas(1.0), numInput.onInput!!.invoke("-5"))
        assertEquals(ControlSuiteIntent.SetReplicas(3.0), numDec.onClick!!.invoke())
        assertEquals(ControlSuiteIntent.SetReplicas(5.0), numInc.onClick!!.invoke())
        instance.dispatch(ControlSuiteIntent.SetReplicas(1.0))
        assertTrue(chronicle.readNow { numDec.disabled!!.value })
        assertFalse(chronicle.readNow { numInc.disabled!!.value })

        // 11. fileDropZone (accept, single-file clamping, reactive summary)
        val fileInput = byId.getValue("file.trace")
        val fileDrop = byId.getValue("file.trace.dropzone")
        val filePrompt = byId.getValue("file.trace.prompt")
        assertEquals("file", fileInput.staticAttrs["type"])
        assertEquals(".json,text/csv", fileInput.staticAttrs["accept"])
        assertNull(fileInput.staticAttrs["multiple"])
        val f1 = SelectedFileMeta("a.json", "application/json", 512L)
        val f2 = SelectedFileMeta("b.json", "application/json", 1024L)
        val fileIntent = fileDrop.onFilesSelected!!.invoke(listOf(f1, f2)) as ControlSuiteIntent.SelectFiles
        assertEquals(listOf(f1), fileIntent.files, "multiple=false should clamp dropped files to 1")
        instance.dispatch(fileIntent)
        assertTrue(chronicle.readNow { filePrompt.text!!.value }.contains("a.json"))

        // 12. Mutate email + terms -> errors clear & form guard flips to Allowed!
        instance.dispatch(ControlSuiteIntent.UpdateEmail("ops@blok.dev"))
        instance.dispatch(ControlSuiteIntent.ToggleTerms(true))
        assertNull(chronicle.readNow { emailNode.dynamicAttrs.getValue("aria-invalid").value })
        assertEquals("inp.email.hint", chronicle.readNow { emailNode.dynamicAttrs.getValue("aria-describedby").value })
        assertIs<SimulationVerdict.Allowed>(chronicle.readNow { formNode.guard!!.value })

        // Guardrail check: zero overflow: hidden or raw vw/vh on any emitted primitive
        assertNoControlCssFootguns(doc.children)
    }

    @Test
    fun newControlsEnforceBijectiveAuditAndNonBlankLabels() {
        val chronicle = Chronicle()
        val theme = ThemeSpec.synthesize()
        val store = ControlSuiteStore(chronicle)
        val contract = ControlSuiteContract(store)

        val scope = TopologyScope(id = "doc.missing.controls", theme = theme, contract = contract)
        scope.checkbox("chk.only", contract.terms, label = "Accept".asSignal)
        val report = SemanticAuditor.audit(scope.buildDocument(), chronicle, theme)
        assertFalse(report.passed)
        assertTrue(report.violations.any { it.ruleId == "contract.unbound" && it.nodeId == "form.settings" })
        assertTrue(report.violations.any { it.ruleId == "contract.unbound" && it.nodeId == "field.channels" })
        assertTrue(report.violations.any { it.ruleId == "contract.unbound" && it.nodeId == "field.replicas" })
        assertTrue(report.violations.any { it.ruleId == "contract.unbound" && it.nodeId == "field.files" })

        assertFailsWith<IllegalArgumentException> { scope.checkbox("bad.chk", contract.terms, label = " ".asSignal) }
        assertFailsWith<IllegalArgumentException> { scope.switchToggle("bad.sw", contract.autoScale, label = "".asSignal) }
        assertFailsWith<IllegalArgumentException> { scope.textArea("bad.ta", contract.notes, label = "  ".asSignal) }
        assertFailsWith<IllegalArgumentException> { scope.textArea("bad.ta2", contract.notes, label = "Notes".asSignal, rows = 0) }
        assertFailsWith<IllegalArgumentException> { scope.selectField("bad.sel", contract.region, label = "".asSignal) }
        assertFailsWith<IllegalArgumentException> { scope.link("bad.lnk", contract.settingsLink, label = " ".asSignal) }
        assertFailsWith<IllegalArgumentException> { scope.checkboxGroup("bad.grp", contract.channels, label = "".asSignal) }
        assertFailsWith<IllegalArgumentException> { scope.numberInput("bad.num", contract.replicas, label = "".asSignal) }
        assertFailsWith<IllegalArgumentException> { scope.fileDropZone("bad.file", contract.traceFiles, label = "".asSignal) }
    }

    @Test
    fun disclosureClassDialogPopoverInlineStylesAndKeyedViewTransitionAndMediaPropagation() {
        val chronicle = Chronicle()
        val theme = ThemeSpec.synthesize()
        val media = MediaSignals(chronicle, initial = MediaEnvironment.Mobile)

        val itemName = chronicle.keyedSignal("item.name", "alpha")
        val itemHandle = ListHandle<String, BlokContract>(
            id = HandleId("items"),
            items = constSignal(listOf("alpha")),
            keyOf = { it },
            itemContract = { _, _ -> object : BlokContract() {} },
        )
        val dialogOverlay = OverlayHandle<ControlSuiteIntent>(
            id = HandleId("dlg.ov"),
            isOpen = constSignal(false),
            onClose = { ControlSuiteIntent.ClosePopover },
            modal = true,
        )
        val popoverOverlay = OverlayHandle<ControlSuiteIntent>(
            id = HandleId("pop.ov"),
            isOpen = constSignal(false),
            onClose = { ControlSuiteIntent.ClosePopover },
            modal = false,
        )

        val scope = TopologyScope(
            id = "doc.motion.controls",
            theme = theme,
            media = media,
        )

        scope.disclosure(id = "disc.1", summary = "Details".asSignal) {
            text("disc.body", "Hidden details".asSignal)
        }
        scope.dialog(id = "dlg.1", handle = dialogOverlay, title = "Confirm".asSignal) {
            text("dlg.body", "Dialog body".asSignal)
        }
        scope.popover(id = "pop.1", handle = popoverOverlay, label = "Menu".asSignal) {
            text("pop.body", "Popover body".asSignal)
        }
        scope.keyed(id = "list.default", handle = itemHandle) { key, _, _ ->
            text("item.default.$key", itemName)
        }

        var capturedItemMedia: MediaSignals? = null
        scope.keyed(id = "list.vt", handle = itemHandle, viewTransition = true) { key, _, _ ->
            capturedItemMedia = this.media
            text("item.vt.$key", itemName)
        }

        val doc = scope.buildDocument()
        val nodes = indexNodes(doc.children)

        val discNode = nodes.getValue("disc.1")
        assertEquals("details", discNode.tag)
        assertTrue("blok-prim-disclosure" in discNode.classes)

        val dlgNode = nodes.getValue("dlg.1")
        assertFalse("display" in dlgNode.inlineStyles)
        assertFalse("opacity" in dlgNode.inlineStyles)

        val popNode = nodes.getValue("pop.1")
        assertFalse("display" in popNode.inlineStyles)
        assertFalse("opacity" in popNode.inlineStyles)

        val defaultKeyed = doc.children.filterIsInstance<KeyedListNode<*>>().first { it.id.value == "list.default" }
        assertFalse(defaultKeyed.viewTransition)

        @Suppress("UNCHECKED_CAST")
        val vtKeyed = doc.children.filterIsInstance<KeyedListNode<String>>().first { it.id.value == "list.vt" }
        assertTrue(vtKeyed.viewTransition)
        vtKeyed.renderItem("alpha", itemName)
        assertSame(media, capturedItemMedia, "keyed item scope must inherit parent TopologyScope.media")
        itemName.dispose()
    }

    private fun indexNodes(nodes: List<SemanticNode>): Map<String, PrimitiveElementNode> {
        val out = linkedMapOf<String, PrimitiveElementNode>()
        fun walk(list: List<SemanticNode>) {
            for (n in list) {
                if (n is PrimitiveElementNode) {
                    out[n.id.value] = n
                    walk(n.children)
                }
            }
        }
        walk(nodes)
        return out
    }

    private fun assertNoControlCssFootguns(nodes: List<SemanticNode>) {
        val rawViewportRegex = Regex("\\d+(?:\\.\\d+)?(?:vw|vh)\\b")
        fun walk(list: List<SemanticNode>) {
            for (node in list) {
                if (node is PrimitiveElementNode) {
                    for ((prop, value) in node.inlineStyles) {
                        assertFalse(
                            prop.startsWith("overflow") && value.contains("hidden"),
                            "Node '${node.id.value}' must not use overflow: hidden ($prop: $value)",
                        )
                        assertFalse(
                            rawViewportRegex.containsMatchIn(value),
                            "Node '${node.id.value}' must not use raw vw/vh ($prop: $value)",
                        )
                    }
                    walk(node.children)
                }
            }
        }
        walk(nodes)
    }
}
