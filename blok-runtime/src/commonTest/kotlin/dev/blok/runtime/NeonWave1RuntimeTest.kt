@file:OptIn(BlokInternal::class)

package dev.blok.runtime

import dev.blok.BlokInternal
import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.NodeId
import dev.blok.chronicle.constSignal
import dev.blok.chronicle.map
import dev.blok.contract.ActionHandle
import dev.blok.contract.BlokContract
import dev.blok.contract.ChoiceHandle
import dev.blok.contract.ChoiceHandleOption
import dev.blok.contract.TextFieldHandle
import dev.blok.runtime.ssr.HtmlRenderer
import dev.blok.spec.AutoIntentCodec
import dev.blok.spec.BlokDefinition
import dev.blok.spec.IntentDescriptor
import dev.blok.spec.SemanticAuditor
import dev.blok.style.CssDisplay
import dev.blok.style.CustomToneSpec
import dev.blok.style.Oklch
import dev.blok.style.ScopedStyleCollector
import dev.blok.style.StyleModifier
import dev.blok.style.ThemeMode
import dev.blok.style.ThemeSpec
import dev.blok.topology.ConditionalNode
import dev.blok.topology.KeyedListNode
import dev.blok.topology.LayoutKind
import dev.blok.topology.PrimitiveElementNode
import kotlinx.serialization.Serializable
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@Serializable
private sealed interface RuntimeWave1Intent {
    @Serializable
    data object ToggleGrid : RuntimeWave1Intent

    @Serializable
    data object ToggleReadOnly : RuntimeWave1Intent

    @Serializable
    data class SelectColor(val color: String) : RuntimeWave1Intent

    @Serializable
    data class UpdateTagDraft(val value: String) : RuntimeWave1Intent

    @Serializable
    data object CommitTag : RuntimeWave1Intent
}

private class RuntimeWave1Store(chronicle: Chronicle) {
    val title = chronicle.cell("rw1.title", "Mochi Notes", label = "Title")
    val themeMode = chronicle.cell("rw1.theme", ThemeMode.Light, label = "Theme")
    val gridMode = chronicle.cell("rw1.grid", true, label = "GridMode")
    val readOnly = chronicle.cell("rw1.ro", false, label = "ReadOnly")
    val activeColor = chronicle.cell("rw1.color", "butter", label = "ActiveColor")
    val tagDraft = chronicle.cell("rw1.tagDraft", "", label = "TagDraft")
    val tags = chronicle.cell("rw1.tags", listOf("work", "tea"), label = "Tags")
}

private class RuntimeWave1Contract(store: RuntimeWave1Store) : BlokContract() {
    val toggleGrid: ActionHandle<RuntimeWave1Intent> = action(
        id = "act.toggleGrid",
        allowMultipleBindings = true,
    ) { RuntimeWave1Intent.ToggleGrid }

    val colorChoice: ChoiceHandle<String, RuntimeWave1Intent> = choice(
        id = "choice.color",
        selected = store.activeColor,
        options = listOf(
            ChoiceHandleOption("butter", "Butter"),
            ChoiceHandleOption("peach", "Peach"),
        ),
    ) { RuntimeWave1Intent.SelectColor(it) }

    val tagDraft: TextFieldHandle<RuntimeWave1Intent> = textField(
        id = "field.tagDraft",
        value = store.tagDraft,
    ) { RuntimeWave1Intent.UpdateTagDraft(it) }

    val commitTag: ActionHandle<RuntimeWave1Intent> = action("act.commitTag") { RuntimeWave1Intent.CommitTag }
}

private fun createRuntimeWave1Definition(): BlokDefinition<RuntimeWave1Store, RuntimeWave1Intent, Unit> {
    val theme = ThemeSpec.synthesize(
        name = "Mochi Runtime",
        customTones = mapOf(
            "butter" to CustomToneSpec(
                bg = Oklch(0.97, 0.045, 95.0),
                fg = Oklch(0.24, 0.03, 45.0),
                border = Oklch(0.84, 0.09, 90.0),
                accent = Oklch(0.72, 0.14, 85.0),
                bgGradientEnd = Oklch(0.995, 0.008, 95.0),
            ),
            "peach" to CustomToneSpec(
                bg = Oklch(0.95, 0.045, 55.0),
                fg = Oklch(0.24, 0.03, 45.0),
                border = Oklch(0.82, 0.09, 50.0),
                accent = Oklch(0.68, 0.15, 45.0),
            ),
        ),
    )
    return BlokDefinition(
        id = "blok.wave1.runtime",
        description = "Wave 1 full-bleed, favicon, reactive modifier, flat conditional, Columns(2), and input tests",
        theme = theme,
        intentCodec = AutoIntentCodec(RuntimeWave1Intent.serializer()),
        createStore = { RuntimeWave1Store(it) },
        intentDescriptors = listOf(
            IntentDescriptor("ToggleGrid", "Toggle 2-col grid") { listOf(RuntimeWave1Intent.ToggleGrid) },
            IntentDescriptor("ToggleReadOnly", "Toggle readonly") { listOf(RuntimeWave1Intent.ToggleReadOnly) },
            IntentDescriptor("SelectColor", "Select color") { listOf(RuntimeWave1Intent.SelectColor("peach")) },
            IntentDescriptor("UpdateTagDraft", "Update draft") { listOf(RuntimeWave1Intent.UpdateTagDraft("mochi")) },
            IntentDescriptor("CommitTag", "Commit tag") { listOf(RuntimeWave1Intent.CommitTag) },
        ),
        registerInvariants = { _, _ -> },
        transition = { store, intent ->
            when (intent) {
                RuntimeWave1Intent.ToggleGrid -> store.gridMode.update { !it }
                RuntimeWave1Intent.ToggleReadOnly -> store.readOnly.update { !it }
                is RuntimeWave1Intent.SelectColor -> store.activeColor.set(intent.color)
                is RuntimeWave1Intent.UpdateTagDraft -> store.tagDraft.set(intent.value)
                RuntimeWave1Intent.CommitTag -> {
                    val trimmed = store.tagDraft.value.trim()
                    if (trimmed.isNotEmpty()) {
                        store.tags.update { it + trimmed }
                        store.tagDraft.set("")
                    }
                }
            }
            emptyList()
        },
        titleSignal = { it.title },
        themeModeSignal = { it.themeMode },
        contractFactory = { RuntimeWave1Contract(it) },
        fullBleedShell = true,
        buildTopology = { store ->
            val c = contract as RuntimeWave1Contract
            val layoutSig = store.gridMode.map("layout.sig") { isGrid ->
                if (isGrid) LayoutKind.Columns(2) else LayoutKind.Stack
            }
            val surfaceModSig = store.activeColor.map("surface.mod") { color ->
                StyleModifier.Empty.customTone(color).display(CssDisplay.Flex)
            }

            addNode(
                PrimitiveElementNode(
                    id = NodeId("pane.sidebar"),
                    tag = "aside",
                    children = listOf(
                        PrimitiveElementNode(id = NodeId("brand.title"), tag = "h1", text = store.title),
                        PrimitiveElementNode(
                            id = NodeId("btn.grid.sidebar"),
                            tag = "button",
                            staticAttrs = mapOf("type" to "button"),
                            text = constSignal("Toggle Sidebar Grid"),
                            boundHandleId = c.toggleGrid.id,
                            interactive = true,
                            onClick = { c.toggleGrid.intent() },
                        ),
                    ),
                ),
            )
            recordBoundHandle(c.toggleGrid.id, NodeId("btn.grid.sidebar"))

            addNode(
                PrimitiveElementNode(
                    id = NodeId("pane.editor"),
                    tag = "main",
                    dynamicModifier = surfaceModSig,
                    children = listOf(
                        PrimitiveElementNode(
                            id = NodeId("btn.grid.editor"),
                            tag = "button",
                            staticAttrs = mapOf("type" to "button"),
                            text = constSignal("Toggle Editor Grid"),
                            boundHandleId = c.toggleGrid.id,
                            interactive = true,
                            onClick = { c.toggleGrid.intent() },
                        ),
                        PrimitiveElementNode(
                            id = NodeId("swatch.group"),
                            tag = "div",
                            role = "radiogroup",
                            classes = listOf("blok-prim-swatch-group"),
                            accessibleLabel = "Note color",
                            children = c.colorChoice.options.map { opt ->
                                PrimitiveElementNode(
                                    id = NodeId("swatch.${opt.key}"),
                                    tag = "button",
                                    role = "radio",
                                    classes = listOf("blok-prim-swatch"),
                                    staticAttrs = mapOf("type" to "button"),
                                    dynamicAttrs = mapOf(
                                        "aria-checked" to c.colorChoice.selected.map { (it == opt.value).toString() },
                                    ),
                                    accessibleLabel = opt.label,
                                    boundHandleId = c.colorChoice.id,
                                    interactive = true,
                                    minTargetPx = 24,
                                    onClick = { c.colorChoice.onSelect(opt.value) },
                                )
                            },
                        ),
                        PrimitiveElementNode(
                            id = NodeId("input.tag"),
                            tag = "input",
                            classes = listOf("blok-prim-input", "blok-prim-input-unstyled"),
                            staticAttrs = mapOf("type" to "text", "maxlength" to "28"),
                            inputValue = c.tagDraft.value,
                            readOnly = store.readOnly,
                            accessibleLabel = "Add tag",
                            boundHandleId = c.tagDraft.id,
                            secondaryBoundHandleIds = listOf(c.commitTag.id),
                            interactive = true,
                            onInput = { c.tagDraft.onInput(it) },
                            onEnter = { c.commitTag.intent() },
                        ),
                        PrimitiveElementNode(
                            id = NodeId("progress.bar"),
                            tag = "div",
                            role = "progressbar",
                            classes = listOf("blok-prim-progress-track"),
                            staticAttrs = mapOf(
                                "aria-valuemin" to "0",
                                "aria-valuemax" to "10",
                                "aria-valuenow" to "4",
                                "aria-label" to "Checklist progress",
                            ),
                            children = listOf(
                                PrimitiveElementNode(
                                    id = NodeId("progress.fill"),
                                    tag = "div",
                                    classes = listOf("blok-prim-progress-fill"),
                                    inlineStyles = mapOf("inline-size" to "40%"),
                                ),
                            ),
                        ),
                        ConditionalNode(
                            id = NodeId("cond.badge"),
                            condition = store.gridMode,
                            flat = true,
                            content = listOf(
                                PrimitiveElementNode(id = NodeId("badge.txt"), tag = "span", text = constSignal("2-Col")),
                            ),
                        ),
                        KeyedListNode(
                            id = NodeId("list.tags"),
                            items = store.tags,
                            keyOf = { it },
                            layout = LayoutKind.Stack,
                            layoutSignal = layoutSig,
                            suppressEmptyText = true,
                            renderItem = { key, sig ->
                                PrimitiveElementNode(
                                    id = NodeId("tag.$key"),
                                    tag = "span",
                                    text = sig,
                                )
                            },
                        ),
                    ),
                ),
            )
            recordBoundHandle(c.toggleGrid.id, NodeId("btn.grid.editor"))
            recordBoundHandle(c.colorChoice.id, NodeId("swatch.group"))
            recordBoundHandle(c.tagDraft.id, NodeId("input.tag"))
            recordBoundHandle(c.commitTag.id, NodeId("input.tag"))
        },
    )
}

class NeonWave1RuntimeTest {

    @Test
    fun renderDocumentFullBleedFaviconFlatConditionalColumnsAndDynamicModifier() {
        val session = BlokSession(createRuntimeWave1Definition())
        val favicon = "data:image/svg+xml,<svg xmlns='http://www.w3.org/2000/svg'/>"
        val html = HtmlRenderer.renderDocument(
            session = session,
            includeSnapshotScript = false,
            faviconHref = favicon,
        )

        // Full-bleed shell omits .blok-main and #blok-main-heading
        assertTrue(html.contains("<div class=\"blok-root\" data-blok-root=\"blok.wave1.runtime\" data-blok-full-bleed=\"true\">"))
        assertFalse(html.contains("class=\"blok-main\""))
        assertFalse(html.contains("id=\"blok-main-heading\""))
        assertTrue(html.contains("<main data-blok-node=\"pane.editor\""))

        // Favicon emitted in <head>
        assertTrue(html.contains("<link rel=\"icon\" href=\"data:image/svg+xml,&lt;svg xmlns=&#39;http://www.w3.org/2000/svg&#39;/&gt;\">"))

        // Flat conditional uses blok-contents
        assertTrue(html.contains("<div class=\"blok-contents\" data-blok-node=\"cond.badge\">"))

        // KeyedListNode with reactive LayoutKind.Columns(2) and suppressEmptyText = true
        assertTrue(html.contains("class=\"blok-cols-grid\" data-blok-node=\"list.tags\""))
        assertTrue(html.contains("grid-template-columns: repeat(2, minmax(0, 1fr))"))
        assertFalse(html.contains("No matching items."))

        // Dynamic modifier emits data-blok-custom-tone + data-blok-s + scoped CSS
        val butterMod = StyleModifier.Empty.customTone("butter").display(CssDisplay.Flex)
        val butterHash = ScopedStyleCollector.styleScopeHash(butterMod)
        assertTrue(html.contains("data-blok-custom-tone=\"butter\""))
        assertTrue(html.contains("data-blok-s=\"b_$butterHash\""))
        assertTrue(html.contains("[data-blok-s=\"b_$butterHash\"]"))

        // Reactive switch to peach updates SSR custom tone & hash, and toggling grid switches to blok-stack
        session.dispatch(RuntimeWave1Intent.SelectColor("peach"))
        session.dispatch(RuntimeWave1Intent.ToggleGrid)
        session.dispatch(RuntimeWave1Intent.ToggleReadOnly)
        val htmlAfter = HtmlRenderer.renderDocument(session, includeSnapshotScript = false)
        assertFalse(htmlAfter.contains("<link rel=\"icon\""))
        assertTrue(htmlAfter.contains("data-blok-custom-tone=\"peach\""))
        assertTrue(htmlAfter.contains("class=\"blok-stack\" data-blok-node=\"list.tags\""))
        assertFalse(htmlAfter.contains("grid-template-columns: repeat(2, minmax(0, 1fr))"))
        assertTrue(htmlAfter.contains(" readonly"))

        // Audit passes in both states
        val audit = SemanticAuditor.audit(session.root, session.chronicle, session.definition.theme)
        assertTrue(audit.passed, "Expected SemanticAuditor to pass, got: ${audit.violations}")
    }

    @Test
    fun blokSessionRespectsReadOnlyAndSupportsPressEnterNode() {
        val session = BlokSession(createRuntimeWave1Definition())

        val inputOk = session.inputNode("input.tag", "matcha")
        assertTrue(inputOk.accepted)
        assertEquals("matcha", session.chronicle.readNow { session.store.tagDraft.value })

        val enterOk = session.pressEnterNode("input.tag")
        assertTrue(enterOk.accepted)
        assertEquals("", session.chronicle.readNow { session.store.tagDraft.value })
        assertEquals(listOf("work", "tea", "matcha"), session.chronicle.readNow { session.store.tags.value })

        // Flip readOnly on: edits and Enter must be blocked
        session.dispatch(RuntimeWave1Intent.ToggleReadOnly)
        val inputBlocked = session.inputNode("input.tag", "blocked")
        assertFalse(inputBlocked.accepted)
        val enterBlocked = session.pressEnterNode("input.tag")
        assertFalse(enterBlocked.accepted)
        assertEquals("", session.chronicle.readNow { session.store.tagDraft.value })
    }

    @Test
    fun regressionFwBug1HtmlRendererOnlyEmitsSurfaceAttrsOnExplicitSurfacesAndPreservesCustomToneVars() {
        val theme = ThemeSpec.synthesize(
            name = "FW1 Theme",
            customTones = mapOf(
                "blush" to CustomToneSpec(
                    bg = Oklch(0.96, 0.04, 10.0),
                    fg = Oklch(0.24, 0.03, 20.0),
                    border = Oklch(0.84, 0.07, 10.0),
                    accent = Oklch(0.66, 0.16, 12.0),
                ),
            ),
        )
        val def = BlokDefinition<RuntimeWave1Store, RuntimeWave1Intent, Unit>(
            id = "blok.fw1.surface",
            description = "FW-BUG-1 regression test",
            theme = theme,
            intentCodec = AutoIntentCodec(RuntimeWave1Intent.serializer()),
            createStore = { RuntimeWave1Store(it) },
            intentDescriptors = emptyList(),
            registerInvariants = { _, _ -> },
            transition = { _, _ -> emptyList() },
            titleSignal = { it.title },
            themeModeSignal = { it.themeMode },
            fullBleedShell = true,
            buildTopology = { _ ->
                val blushCtx = dev.blok.style.SurfaceContext(
                    tone = dev.blok.style.SurfaceTone.Neutral,
                    background = Oklch(0.96, 0.04, 10.0),
                    foreground = Oklch(0.24, 0.03, 20.0),
                    accent = Oklch(0.66, 0.16, 12.0),
                )
                addNode(
                    PrimitiveElementNode(
                        id = NodeId("surf.blush"),
                        tag = "section",
                        staticAttrs = mapOf("data-blok-surface" to "neutral", "data-blok-custom-tone" to "blush"),
                        inlineStyles = mapOf("--blok-surface-bg" to "var(--blok-ct-blush-bg)"),
                        surfaceContext = blushCtx,
                        children = listOf(
                            // Inherited surfaceContext WITHOUT explicit data-blok-surface must NOT stamp surface attr/vars
                            PrimitiveElementNode(
                                id = NodeId("child.row"),
                                tag = "div",
                                surfaceContext = blushCtx,
                                children = listOf(
                                    PrimitiveElementNode(
                                        id = NodeId("child.label"),
                                        tag = "span",
                                        text = constSignal("Label"),
                                        surfaceContext = blushCtx,
                                    ),
                                ),
                            ),
                        ),
                    ),
                )
            },
        )
        val session = BlokSession(def)
        val html = HtmlRenderer.renderDocument(session, includeSnapshotScript = false)

        val surfaceTag = html.substringAfter("<section data-blok-node=\"surf.blush\"").substringBefore(">")
        assertTrue(surfaceTag.contains("data-blok-surface=\"neutral\""))
        assertTrue(
            surfaceTag.contains("--blok-surface-bg: var(--blok-ct-blush-bg)"),
            "Explicit inlineStyles custom-tone var must win over default SurfaceTone var: $surfaceTag",
        )

        val rowTag = html.substringAfter("<div data-blok-node=\"child.row\"").substringBefore(">")
        assertFalse(rowTag.contains("data-blok-surface"), "Inherited surfaceContext child must not emit data-blok-surface: $rowTag")
        assertFalse(rowTag.contains("--blok-surface-bg"), "Inherited surfaceContext child must not emit --blok-surface-bg: $rowTag")

        val labelTag = html.substringAfter("<span data-blok-node=\"child.label\"").substringBefore(">")
        assertFalse(labelTag.contains("data-blok-surface"), "Inherited surfaceContext span must not emit data-blok-surface: $labelTag")
        assertFalse(labelTag.contains("--blok-surface-bg"), "Inherited surfaceContext span must not emit --blok-surface-bg: $labelTag")
    }
}
