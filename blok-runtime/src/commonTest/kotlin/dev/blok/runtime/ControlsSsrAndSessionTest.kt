@file:OptIn(BlokInternal::class)

package dev.blok.runtime

import dev.blok.BlokInternal
import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.InvariantVerdict
import dev.blok.chronicle.NodeId
import dev.blok.chronicle.constSignal
import dev.blok.chronicle.map
import dev.blok.contract.AutocompleteToken
import dev.blok.contract.BlokContract
import dev.blok.contract.ChoiceHandleOption
import dev.blok.contract.ProjectionId
import dev.blok.contract.SelectedFileMeta
import dev.blok.runtime.ssr.HtmlRenderer
import dev.blok.spec.AutoIntentCodec
import dev.blok.spec.BlokDefinition
import dev.blok.spec.BlokStore
import dev.blok.spec.SemanticAuditor
import dev.blok.style.ThemeMode
import dev.blok.style.ThemeSpec
import dev.blok.topology.KeyedListNode
import dev.blok.topology.PrimitiveElementNode
import kotlinx.serialization.Serializable
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@Serializable
private sealed interface SsrFormIntent {
    @Serializable
    data class SetBio(val text: String) : SsrFormIntent

    @Serializable
    data class ToggleConsent(val accepted: Boolean) : SsrFormIntent

    @Serializable
    data class SelectPlan(val plan: String) : SsrFormIntent

    @Serializable
    data object NavigateHome : SsrFormIntent

    @Serializable
    data class AttachFiles(val files: List<SelectedFileMeta>) : SsrFormIntent

    @Serializable
    data object SubmitForm : SsrFormIntent
}

private class SsrFormStore(chronicle: Chronicle) : BlokStore(chronicle, "ssrform") {
    val bio by cell("Hello <Blok> & SSR")
    val consent by cell(false)
    val plan by cell("pro")
    val atHome by cell(true)
    val files by cell(emptyList<SelectedFileMeta>())
    val submitted by cell(false)
    val themeMode by cell(ThemeMode.Dark)
}

private class SsrFormContract(store: SsrFormStore) : BlokContract() {
    val bio = textField(
        id = "f.bio",
        value = store.bio,
        error = store.bio.map { if (it.isBlank()) "Bio cannot be blank" else null },
        hint = "Short profile summary",
        requiredField = true,
        autocomplete = AutocompleteToken.Off,
    ) { SsrFormIntent.SetBio(it) }

    val consent = booleanField(
        id = "f.consent",
        checked = store.consent,
    ) { SsrFormIntent.ToggleConsent(it) }

    val plan = choice(
        id = "f.plan",
        selected = store.plan,
        options = listOf(
            ChoiceHandleOption("free", "Free", "free"),
            ChoiceHandleOption("pro", "Pro", "pro"),
            ChoiceHandleOption("enterprise", "Enterprise", "enterprise"),
        ),
    ) { SsrFormIntent.SelectPlan(it) }

    val homeLink = navigation(
        id = "nav.home",
        href = "/",
        isCurrent = store.atHome,
        required = true,
    ) { SsrFormIntent.NavigateHome }

    val extLink = navigation<SsrFormIntent>(
        id = "nav.ext",
        href = "https://blok.dev",
        external = true,
        required = true,
    )

    val uploads = fileDrop(
        id = "f.uploads",
        selectedFiles = store.files,
        accept = listOf(".json"),
        multiple = true,
    ) { SsrFormIntent.AttachFiles(it) }

    val profileForm = form(
        id = "f.profile",
        valid = store.consent,
    ) { SsrFormIntent.SubmitForm }
}

class ControlsSsrAndSessionTest {

    @Test
    fun htmlRendererRendersFormGuardTextareaSelectOptionsCheckboxLinksAndFileInputs() {
        val theme = ThemeSpec.synthesize()
        val def = BlokDefinition<SsrFormStore, SsrFormIntent, Unit>(
            id = "blok.ssr.controls",
            description = "SSR and session tests for form & control primitives",
            theme = theme,
            intentCodec = AutoIntentCodec(SsrFormIntent.serializer()),
            createStore = { SsrFormStore(it) },
            intentDescriptors = emptyList(),
            registerInvariants = { chronicle, store ->
                chronicle.registerInvariant("inv.consent", "Consent required to submit") {
                    if (store.submitted.value && !store.consent.value) {
                        InvariantVerdict.Fail("Must accept consent before submitting")
                    } else {
                        InvariantVerdict.Pass
                    }
                }
            },
            transition = { store, intent ->
                when (intent) {
                    is SsrFormIntent.SetBio -> store.bio.set(intent.text)
                    is SsrFormIntent.ToggleConsent -> store.consent.set(intent.accepted)
                    is SsrFormIntent.SelectPlan -> store.plan.set(intent.plan)
                    SsrFormIntent.NavigateHome -> store.atHome.set(true)
                    is SsrFormIntent.AttachFiles -> store.files.set(intent.files)
                    SsrFormIntent.SubmitForm -> store.submitted.set(true)
                }
                emptyList()
            },
            titleSignal = { constSignal("Controls SSR") },
            themeModeSignal = { it.themeMode },
            contractFactory = { SsrFormContract(it) },
            projections = mapOf(
                ProjectionId.Default to { _ ->
                    val c = contract as SsrFormContract

                    addNode(
                        PrimitiveElementNode(
                            id = NodeId("lnk.home"),
                            tag = "a",
                            classes = listOf("blok-prim-link"),
                            dynamicAttrs = mapOf(
                                "href" to c.homeLink.href,
                                "aria-current" to c.homeLink.isCurrent.map { if (it) "page" else null },
                            ),
                            text = constSignal("Home"),
                            onClick = { c.homeLink.onNavigate!!.invoke() },
                            interceptSpaNavigation = true,
                            boundHandleId = c.homeLink.id,
                            interactive = true,
                        ),
                    )
                    recordBoundHandle(c.homeLink.id, NodeId("lnk.home"))

                    addNode(
                        PrimitiveElementNode(
                            id = NodeId("lnk.ext"),
                            tag = "a",
                            classes = listOf("blok-prim-link"),
                            staticAttrs = mapOf("rel" to "noopener noreferrer"),
                            dynamicAttrs = mapOf("href" to c.extLink.href),
                            text = constSignal("Blok Docs"),
                            boundHandleId = c.extLink.id,
                            interactive = true,
                        ),
                    )
                    recordBoundHandle(c.extLink.id, NodeId("lnk.ext"))

                    addNode(
                        PrimitiveElementNode(
                            id = NodeId("frm.profile"),
                            tag = "form",
                            classes = listOf("blok-prim-form"),
                            staticAttrs = mapOf("novalidate" to ""),
                            guard = c.profileForm.guard,
                            showGuardHint = true,
                            onSubmit = { c.profileForm.onSubmit() },
                            boundHandleId = c.profileForm.id,
                            children = listOf(
                                PrimitiveElementNode(
                                    id = NodeId("ta.bio"),
                                    tag = "textarea",
                                    classes = listOf("blok-prim-textarea"),
                                    staticAttrs = mapOf("rows" to "4", "required" to "", "autocomplete" to "off"),
                                    dynamicAttrs = mapOf(
                                        "aria-invalid" to c.bio.error.map { if (!it.isNullOrBlank()) "true" else null },
                                        "aria-describedby" to c.bio.error.map { if (!it.isNullOrBlank()) "ta.bio.error" else "ta.bio.hint" },
                                    ),
                                    inputValue = c.bio.value,
                                    onInput = { c.bio.onInput(it) },
                                    boundHandleId = c.bio.id,
                                    interactive = true,
                                    accessibleLabel = "Bio",
                                ),
                                PrimitiveElementNode(
                                    id = NodeId("chk.consent"),
                                    tag = "input",
                                    staticAttrs = mapOf("type" to "checkbox"),
                                    checked = c.consent.checked,
                                    onCheckedChange = { c.consent.onToggle(it) },
                                    boundHandleId = c.consent.id,
                                    interactive = true,
                                    accessibleLabel = "Consent",
                                ),
                                PrimitiveElementNode(
                                    id = NodeId("sel.plan"),
                                    tag = "select",
                                    classes = listOf("blok-prim-select"),
                                    inputValue = c.plan.selected,
                                    onChange = { c.plan.onSelect(it) },
                                    boundHandleId = c.plan.id,
                                    interactive = true,
                                    accessibleLabel = "Plan",
                                    children = c.plan.options.map { opt ->
                                        PrimitiveElementNode(
                                            id = NodeId("sel.plan.${opt.key}"),
                                            tag = "option",
                                            staticAttrs = mapOf("value" to opt.key),
                                            text = constSignal(opt.label),
                                        )
                                    },
                                ),
                                PrimitiveElementNode(
                                    id = NodeId("file.uploads"),
                                    tag = "input",
                                    staticAttrs = mapOf("type" to "file", "accept" to ".json", "multiple" to ""),
                                    onFilesSelected = { c.uploads.onFilesSelected(it) },
                                    boundHandleId = c.uploads.id,
                                    interactive = true,
                                    accessibleLabel = "Upload JSON",
                                ),
                            ),
                        ),
                    )
                    recordBoundHandle(c.profileForm.id, NodeId("frm.profile"))
                    recordBoundHandle(c.bio.id, NodeId("ta.bio"))
                    recordBoundHandle(c.consent.id, NodeId("chk.consent"))
                    recordBoundHandle(c.plan.id, NodeId("sel.plan"))
                    recordBoundHandle(c.uploads.id, NodeId("file.uploads"))
                },
            ),
        )

        val session = BlokSession(def)
        val audit = SemanticAuditor.audit(session.root, session.chronicle, theme)
        assertTrue(audit.passed, "Expected SSR controls doc to pass audit: ${audit.violations}")

        val html1 = HtmlRenderer.renderDocument(session, includeSnapshotScript = false)

        // Form guard attributes & inline .blok-guard-hint inside <form>
        assertTrue(html1.contains("<form data-blok-node=\"frm.profile\""))
        assertTrue(html1.contains(" novalidate"))
        assertTrue(html1.contains("aria-disabled=\"true\""))
        assertTrue(html1.contains("data-blok-guard-status=\"blocked\""))
        assertTrue(html1.contains("<div class=\"blok-guard-hint\" data-blok-guard-for=\"frm.profile\" data-blocked=\"true\">[inv.consent] Must accept consent before submitting</div></form>"))

        // Textarea renders escaped inner content (not value="...")
        assertTrue(html1.contains("<textarea data-blok-node=\"ta.bio\""))
        assertTrue(html1.contains(">Hello &lt;Blok&gt; &amp; SSR</textarea>"))
        assertFalse(html1.contains("value=\"Hello &lt;Blok&gt;"))

        // Checkbox omits checked when false
        assertTrue(html1.contains("<input data-blok-node=\"chk.consent\""))
        assertFalse(html1.contains("data-blok-handle=\"f.consent\" type=\"checkbox\" checked"))

        // Select omits value="..." on <select> and sets boolean selected on matching <option>
        assertTrue(html1.contains("<select data-blok-node=\"sel.plan\""))
        assertFalse(html1.contains("data-blok-handle=\"f.plan\" class=\"blok-prim-select\" value="))
        assertTrue(html1.contains("<option data-blok-node=\"sel.plan.pro\" data-blok-id=\"sel.plan.pro\" value=\"pro\" selected>Pro</option>"))
        assertFalse(html1.contains("value=\"enterprise\" selected"))

        // Links: SPA aria-current="page" and external rel="noopener noreferrer"
        assertTrue(html1.contains("data-blok-node=\"lnk.home\""))
        assertTrue(html1.contains("href=\"/\""))
        assertTrue(html1.contains("aria-current=\"page\""))
        assertTrue(html1.contains(">Home</a>"))
        assertTrue(html1.contains("data-blok-node=\"lnk.ext\""))
        assertTrue(html1.contains("rel=\"noopener noreferrer\""))
        assertTrue(html1.contains("href=\"https://blok.dev\""))
        assertTrue(html1.contains(">Blok Docs</a>"))

        // File input boolean multiple attribute
        assertTrue(html1.contains("type=\"file\" accept=\".json\" multiple"))

        // Trigger controls via BlokSession
        assertFalse(session.triggerNode("frm.profile").accepted, "Blocked form submission must be rejected by invariant")
        assertTrue(session.triggerNode("chk.consent").accepted, "Checkbox trigger toggles consent to true")
        assertTrue(session.inputNode("sel.plan", "enterprise").accepted, "Select change updates plan")
        assertTrue(session.inputNode("ta.bio", "").accepted, "Textarea input updates bio to blank -> triggers aria-invalid")

        val html2 = HtmlRenderer.renderDocument(session, includeSnapshotScript = false)
        assertTrue(html2.contains("aria-invalid=\"true\""))
        assertTrue(html2.contains("aria-describedby=\"ta.bio.error\""))
        assertTrue(html2.contains("data-blok-handle=\"f.consent\" type=\"checkbox\" aria-label=\"Consent\" checked"))
        assertTrue(html2.contains("value=\"enterprise\" selected>Enterprise</option>"))
        assertFalse(html2.contains("value=\"pro\" selected"))
        assertTrue(html2.contains("data-blok-guard-status=\"allowed\""))
        assertTrue(html2.contains("<div class=\"blok-guard-hint\" data-blok-guard-for=\"frm.profile\" data-blocked=\"false\" hidden></div></form>"))

        // Now form submission succeeds!
        assertTrue(session.triggerNode("frm.profile").accepted)
        assertTrue(session.chronicle.readNow { session.store.submitted.value })

        // Explain includes checked causal proof
        val explanation = session.explain("chk.consent")
        assertTrue(explanation.found)
        assertTrue(explanation.causalProofs.isNotEmpty())
        assertEquals("checkbox", explanation.role)
    }

    @Test
    fun htmlRendererRendersKeyedTableBodyAsValidHtml5TbodyWithDirectTrChildren() {
        val theme = ThemeSpec.synthesize()

        class KeyedTableStore(chronicle: Chronicle) : BlokStore(chronicle, "keyedtbl") {
            val rows by cell(listOf("alpha", "beta"))
            val themeMode by cell(ThemeMode.Dark)
        }

        val def = BlokDefinition<KeyedTableStore, SsrFormIntent, Unit>(
            id = "blok.ssr.keyed-table",
            description = "SSR verification for KeyedListNode with containerTag=tbody",
            theme = theme,
            intentCodec = AutoIntentCodec(SsrFormIntent.serializer()),
            createStore = { KeyedTableStore(it) },
            intentDescriptors = emptyList(),
            registerInvariants = { _, _ -> },
            transition = { _, _ -> emptyList() },
            titleSignal = { constSignal("Keyed Table SSR") },
            themeModeSignal = { it.themeMode },
            projections = mapOf(
                ProjectionId.Default to { store ->
                    addNode(
                        PrimitiveElementNode(
                            id = NodeId("tbl.main"),
                            tag = "table",
                            children = listOf(
                                PrimitiveElementNode(
                                    id = NodeId("tbl.caption"),
                                    tag = "caption",
                                    text = constSignal("Services"),
                                ),
                                KeyedListNode(
                                    id = NodeId("tbl.rows"),
                                    items = store.rows,
                                    keyOf = { it },
                                    emptyMessage = "No rows.",
                                    containerTag = "tbody",
                                    emptyColSpan = 2,
                                    renderItem = { key, itemSig ->
                                        PrimitiveElementNode(
                                            id = NodeId("tbl.row.$key"),
                                            tag = "tr",
                                            children = listOf(
                                                PrimitiveElementNode(
                                                    id = NodeId("tbl.row.$key.cell"),
                                                    tag = "td",
                                                    text = itemSig,
                                                ),
                                            ),
                                        )
                                    },
                                ),
                            ),
                        ),
                    )
                },
            ),
        )

        val session = BlokSession(def)
        val htmlWithRows = HtmlRenderer.renderDocument(session, includeSnapshotScript = false)
        val tbodyStart = htmlWithRows.indexOf("<tbody data-blok-node=\"tbl.rows\">")
        assertTrue(tbodyStart >= 0, "Expected <tbody data-blok-node=\"tbl.rows\"> in SSR HTML")
        val tbodyEnd = htmlWithRows.indexOf("</tbody>", tbodyStart)
        assertTrue(tbodyEnd > tbodyStart, "Expected closing </tbody> in SSR HTML")
        val tbodySegment = htmlWithRows.substring(tbodyStart, tbodyEnd + "</tbody>".length)

        // Direct <tr children inside <tbody>, no <div> wrapper, no nested <tbody>, no .blok-stack class
        assertTrue(tbodySegment.startsWith("<tbody data-blok-node=\"tbl.rows\"><tr class=\"blok-empty-row\" hidden><td colspan=\"2\" class=\"blok-subtitle\">No rows.</td></tr><tr "))
        assertTrue(tbodySegment.contains("data-blok-key=\"alpha\""))
        assertTrue(tbodySegment.contains("data-blok-key=\"beta\""))
        assertFalse(tbodySegment.contains("<div"), "Keyed <tbody> must never contain a <div>: $tbodySegment")
        assertFalse(tbodySegment.contains("blok-stack"), "Keyed <tbody> must not apply flex .blok-stack class: $tbodySegment")
        assertEquals(1, tbodySegment.split("<tbody").size - 1, "Must emit a single <tbody>, never nested")

        // When emptied, the empty fallback row is visible inside <tbody>
        session.chronicle.transact("ClearRows") {
            session.store.rows.set(emptyList())
        }
        val htmlEmpty = HtmlRenderer.renderDocument(session, includeSnapshotScript = false)
        assertTrue(
            htmlEmpty.contains("<tbody data-blok-node=\"tbl.rows\"><tr class=\"blok-empty-row\"><td colspan=\"2\" class=\"blok-subtitle\">No rows.</td></tr></tbody>"),
            "Expected visible empty row inside <tbody> when list is empty",
        )
    }
}
