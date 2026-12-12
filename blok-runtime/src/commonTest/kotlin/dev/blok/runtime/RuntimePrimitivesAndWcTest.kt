@file:OptIn(BlokInternal::class)

package dev.blok.runtime

import dev.blok.BlokInternal
import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.NodeId
import dev.blok.chronicle.TransactionOutcome
import dev.blok.chronicle.constSignal
import dev.blok.chronicle.map
import dev.blok.contract.ActionHandle
import dev.blok.contract.BlokContract
import dev.blok.contract.ProjectionId
import dev.blok.contract.ReadoutHandle
import dev.blok.contract.TextFieldHandle
import dev.blok.runtime.ssr.HtmlRenderer
import dev.blok.spec.AutoIntentCodec
import dev.blok.spec.BlokDefinition
import dev.blok.spec.IntentDescriptor
import dev.blok.style.SpaceToken
import dev.blok.style.StyleModifier
import dev.blok.style.SurfaceTone
import dev.blok.style.ThemeMode
import dev.blok.style.ThemeSpec
import dev.blok.style.contextFor
import dev.blok.topology.IslandIsolation
import dev.blok.topology.KeyboardModel
import dev.blok.topology.PrimitiveElementNode
import dev.blok.topology.RawHtmlBinding
import dev.blok.topology.RawHtmlNode
import dev.blok.topology.SemanticIslandManifest
import dev.blok.topology.SemanticIslandNode
import dev.blok.topology.SvgNode
import dev.blok.topology.SvgShapeNode
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@Serializable
private sealed interface PrimWcIntent {
    @Serializable
    data object Increment : PrimWcIntent

    @Serializable
    data class SetTitle(val text: String) : PrimWcIntent

    @Serializable
    data object ToggleChecked : PrimWcIntent

    @Serializable
    data object ToggleOpen : PrimWcIntent

    @Serializable
    data object ToggleTheme : PrimWcIntent
}

private class PrimWcStore(val chronicle: Chronicle) {
    val count = chronicle.cell("prim.count", 1, label = "Count")
    val title = chronicle.cell("prim.title", "Hello Blok", label = "Title")
    val checked = chronicle.cell("prim.checked", false, label = "Checked")
    val open = chronicle.cell("prim.open", false, label = "Open")
    val themeMode = chronicle.cell("prim.theme", ThemeMode.Dark, label = "Theme")
}

private class PrimWcContract(store: PrimWcStore) : BlokContract() {
    val increment: ActionHandle<PrimWcIntent> = action("act.inc") { PrimWcIntent.Increment }
    val titleInput: TextFieldHandle<PrimWcIntent> = textField("field.title", store.title) { PrimWcIntent.SetTitle(it) }
    val countReadout: ReadoutHandle<Int> = readout("read.count", store.count)
}

private fun createPrimWcDefinition(): BlokDefinition<PrimWcStore, PrimWcIntent, Unit> {
    val theme = ThemeSpec.synthesize()
    return BlokDefinition(
        id = "blok.primitives.wc.test",
        description = "Primitives, SVG, RawHtml, Embed, and Multi-Projection test blok",
        theme = theme,
        intentCodec = AutoIntentCodec(PrimWcIntent.serializer()),
        createStore = { PrimWcStore(it) },
        intentDescriptors = listOf(
            IntentDescriptor("Increment", "Increment counter") { listOf(PrimWcIntent.Increment) },
            IntentDescriptor("SetTitle", "Update title") { listOf(PrimWcIntent.SetTitle("Updated")) },
        ),
        registerInvariants = { _, _ -> },
        transition = { store, intent ->
            when (intent) {
                PrimWcIntent.Increment -> store.count.update { it + 1 }
                is PrimWcIntent.SetTitle -> store.title.set(intent.text)
                PrimWcIntent.ToggleChecked -> store.checked.update { !it }
                PrimWcIntent.ToggleOpen -> store.open.update { !it }
                PrimWcIntent.ToggleTheme -> store.themeMode.update {
                    if (it == ThemeMode.Dark) ThemeMode.Light else ThemeMode.Dark
                }
            }
            emptyList()
        },
        titleSignal = { it.title },
        themeModeSignal = { it.themeMode },
        contractFactory = { PrimWcContract(it) },
        defaultProjection = ProjectionId.Desktop,
        projections = mapOf(
            ProjectionId.Desktop to { store ->
                val c = contract as PrimWcContract
                val surface = theme.contextFor(SurfaceTone.Surface1)
                val countStr = store.chronicle.computed("ui.countStr") { "Count: ${store.count.value}" }
                val optBadgeAttr = store.chronicle.computed("ui.optBadge") {
                    if (store.count.value > 1) "elevated" else null
                }
                val dynBg = store.chronicle.computed("ui.dynBg") {
                    if (store.checked.value) "rebeccapurple" else null
                }
                val isDisabled = store.chronicle.computed("ui.dis") { store.count.value >= 5 }

                addNode(
                    PrimitiveElementNode(
                        id = NodeId("desktop.btn"),
                        tag = "button",
                        role = "button",
                        classes = listOf("blok-prim-button", "primary"),
                        staticAttrs = mapOf("type" to "button", "data-kind" to "cta", "data-blok-surface" to "surface1"),
                        dynamicAttrs = mapOf("data-tier" to optBadgeAttr),
                        inlineStyles = mapOf("font-weight" to "700"),
                        dynamicStyles = mapOf("background-color" to dynBg),
                        text = countStr,
                        disabled = isDisabled,
                        accessibleLabel = "Increment Desktop Counter",
                        boundHandleId = c.increment.id,
                        surfaceContext = surface,
                        modifier = StyleModifier.Empty.padding(SpaceToken.Sm),
                        onClick = { c.increment.intent() },
                    ),
                )
                recordBoundHandle(c.increment.id, NodeId("desktop.btn"))

                addNode(
                    PrimitiveElementNode(
                        id = NodeId("desktop.img"),
                        tag = "img",
                        staticAttrs = mapOf("src" to "/logo.png", "alt" to "Blok Logo"),
                    ),
                )
                addNode(
                    PrimitiveElementNode(
                        id = NodeId("desktop.hr"),
                        tag = "hr",
                    ),
                )
                addNode(
                    PrimitiveElementNode(
                        id = NodeId("desktop.br"),
                        tag = "br",
                    ),
                )
                addNode(
                    PrimitiveElementNode(
                        id = NodeId("desktop.input"),
                        tag = "input",
                        staticAttrs = mapOf("type" to "checkbox"),
                        inputValue = store.title,
                        checked = store.checked,
                        accessibleLabel = "Toggle state",
                        boundHandleId = c.titleInput.id,
                    ),
                )
                recordBoundHandle(c.titleInput.id, NodeId("desktop.input"))

                addNode(
                    PrimitiveElementNode(
                        id = NodeId("desktop.details"),
                        tag = "details",
                        open = store.open,
                        children = listOf(
                            PrimitiveElementNode(
                                id = NodeId("desktop.summary"),
                                tag = "summary",
                                text = constSignal("More info"),
                            ),
                            PrimitiveElementNode(NodeId("desktop.details.body"), tag = "p", text = store.title),
                        ),
                    ),
                )

                addNode(
                    SvgNode(
                        id = NodeId("desktop.svg"),
                        viewBox = "0 0 100 100",
                        accessibleLabel = "Progress ring",
                        classes = listOf("ring-svg"),
                        inlineStyles = mapOf("inline-size" to "48px"),
                        shapes = listOf(
                            SvgShapeNode(
                                tag = "g",
                                staticAttrs = mapOf("fill" to "none"),
                                children = listOf(
                                    SvgShapeNode(
                                        tag = "circle",
                                        staticAttrs = mapOf("cx" to "50", "cy" to "50"),
                                        dynamicAttrs = mapOf(
                                            "r" to store.chronicle.computed("ui.r") { "${10 + store.count.value}" },
                                        ),
                                    ),
                                    SvgShapeNode(
                                        tag = "text",
                                        staticAttrs = mapOf("x" to "50", "y" to "55"),
                                        text = countStr,
                                    ),
                                ),
                            ),
                        ),
                    ),
                )

                val rawEnabled = store.chronicle.computed("ui.rawEnabled") { store.count.value < 5 }
                addNode(
                    RawHtmlNode(
                        id = NodeId("desktop.raw"),
                        html = "<div class=\"card\"><span data-blok-slot=\"count\">Count: 1</span><input data-blok-slot=\"title\" value=\"Hello Blok\"><button data-blok-slot=\"inc\" aria-disabled=\"false\">+1</button></div>",
                        classes = listOf("raw-wrap"),
                        inlineStyles = mapOf("border" to "1px solid currentColor"),
                        boundHandleIds = listOf(c.countReadout.id),
                        bindings = listOf(
                            RawHtmlBinding.TextBinding("count", countStr),
                            RawHtmlBinding.AttrBinding("count", "data-tier", optBadgeAttr),
                            RawHtmlBinding.ClassToggleBinding("count", "is-checked", store.checked),
                            RawHtmlBinding.InputBinding(
                                slotKey = "title",
                                handleId = c.titleInput.id,
                                value = store.title,
                                onInput = { PrimWcIntent.SetTitle(it) },
                            ),
                            RawHtmlBinding.ActionBinding(
                                slotKey = "inc",
                                handleId = c.increment.id,
                                onTrigger = { PrimWcIntent.Increment },
                                enabled = rawEnabled,
                            ),
                        ),
                        renderHtml = {
                            val tierAttr = optBadgeAttr.value?.let { " data-tier=\"$it\"" } ?: ""
                            val classAttr = if (store.checked.value) " class=\"is-checked\"" else ""
                            val ariaDis = (!rawEnabled.value).toString()
                            "<div class=\"card\"><span data-blok-slot=\"count\"$classAttr$tierAttr>${countStr.value}</span><input data-blok-slot=\"title\" value=\"${store.title.value}\"><button data-blok-slot=\"inc\" aria-disabled=\"$ariaDis\">+1</button></div>"
                        },
                    ),
                )

                addNode(
                    SemanticIslandNode(
                        id = NodeId("desktop.island.shadow"),
                        manifest = SemanticIslandManifest(
                            islandType = "chart",
                            role = "img",
                            accessibleName = constSignal("Shadow Chart"),
                            keyboardModel = KeyboardModel.None,
                        ),
                        props = store.count,
                        summaryText = countStr,
                        isolation = IslandIsolation.Shadow,
                    ),
                )
                addNode(
                    SemanticIslandNode(
                        id = NodeId("desktop.island.light"),
                        manifest = SemanticIslandManifest(
                            islandType = "badge-strip",
                            role = "region",
                            accessibleName = constSignal("Light Strip"),
                            keyboardModel = KeyboardModel.None,
                        ),
                        props = store.count,
                        summaryText = countStr,
                        isolation = IslandIsolation.Light,
                    ),
                )
                recordBoundHandle(c.countReadout.id, NodeId("desktop.raw"))
            },
            ProjectionId.Mobile to { store ->
                val c = contract as PrimWcContract
                val countStr = store.chronicle.computed("ui.mob.count") { "Mobile Count: ${store.count.value}" }
                addNode(
                    PrimitiveElementNode(
                        id = NodeId("mobile.btn"),
                        tag = "button",
                        text = countStr,
                        accessibleLabel = "Mobile Increment",
                        boundHandleId = c.increment.id,
                        onClick = { c.increment.intent() },
                    ),
                )
                recordBoundHandle(c.increment.id, NodeId("mobile.btn"))
                addNode(
                    PrimitiveElementNode(
                        id = NodeId("mobile.input"),
                        tag = "input",
                        inputValue = store.title,
                        accessibleLabel = "Mobile Title",
                        boundHandleId = c.titleInput.id,
                    ),
                )
                recordBoundHandle(c.titleInput.id, NodeId("mobile.input"))
            },
            ProjectionId.Markup to { store ->
                val c = contract as PrimWcContract
                val mkVal = store.chronicle.computed("ui.mk.val") { "Markup:${store.count.value}" }
                addNode(
                    RawHtmlNode(
                        id = NodeId("markup.root"),
                        html = "<p data-blok-slot=\"val\">Markup:${store.count.currentUntracked()}</p>",
                        boundHandleIds = listOf(c.increment.id, c.titleInput.id),
                        bindings = listOf(
                            RawHtmlBinding.TextBinding("val", mkVal),
                        ),
                        renderHtml = {
                            "<p data-blok-slot=\"val\">${mkVal.value}</p>"
                        },
                    ),
                )
                recordBoundHandle(c.increment.id, NodeId("markup.root"))
                recordBoundHandle(c.titleInput.id, NodeId("markup.root"))
            },
        ),
    )
}

class RuntimePrimitivesAndWcTest {

    @Test
    fun htmlRendererRendersPrimitivesVoidTagsSvgRawHtmlAndIslandIsolation() {
        val def = createPrimWcDefinition()
        val session = BlokSession(def)

        val initialHtml = HtmlRenderer.renderDocument(session, includeSnapshotScript = false)

        // PrimitiveElementNode attributes, classes, styles, handle, text, and void tags
        assertTrue(initialHtml.contains("<button data-blok-node=\"desktop.btn\" data-blok-id=\"desktop.btn\" data-blok-handle=\"act.inc\""))
        assertTrue(initialHtml.contains("class=\"blok-prim-button primary\""))
        assertTrue(initialHtml.contains("role=\"button\""))
        assertTrue(initialHtml.contains("aria-label=\"Increment Desktop Counter\""))
        assertTrue(initialHtml.contains("data-blok-surface=\"surface1\""))
        assertTrue(initialHtml.contains("font-weight: 700"))
        assertTrue(initialHtml.contains(">Count: 1</button>"))
        assertFalse(initialHtml.contains("data-tier="), "Null dynamicAttr should be omitted")
        assertFalse(initialHtml.contains("background-color: rebeccapurple"), "Null dynamicStyle should be omitted")

        // Void tags MUST NOT have closing tags
        assertTrue(initialHtml.contains("<img data-blok-node=\"desktop.img\" data-blok-id=\"desktop.img\" src=\"/logo.png\" alt=\"Blok Logo\">"))
        assertFalse(initialHtml.contains("</img>"))
        assertTrue(initialHtml.contains("<hr data-blok-node=\"desktop.hr\" data-blok-id=\"desktop.hr\">"))
        assertFalse(initialHtml.contains("</hr>"))
        assertTrue(initialHtml.contains("<br data-blok-node=\"desktop.br\" data-blok-id=\"desktop.br\">"))
        assertFalse(initialHtml.contains("</br>"))
        assertTrue(initialHtml.contains("<input data-blok-node=\"desktop.input\" data-blok-id=\"desktop.input\" data-blok-handle=\"field.title\""))
        assertFalse(initialHtml.contains("</input>"))
        assertFalse(initialHtml.contains(" checked"), "checked=false should omit checked attribute")

        // SvgNode & recursive SvgShapeNode with dynamicAttrs + text
        assertTrue(initialHtml.contains("<svg viewBox=\"0 0 100 100\" data-blok-node=\"desktop.svg\" data-blok-id=\"desktop.svg\" role=\"img\" aria-label=\"Progress ring\" class=\"ring-svg\" style=\"inline-size: 48px\">"))
        assertTrue(initialHtml.contains("<circle cx=\"50\" cy=\"50\" r=\"11\"></circle>"))
        assertTrue(initialHtml.contains("<text x=\"50\" y=\"55\">Count: 1</text>"))

        // RawHtmlNode wrapper and slot value injection
        assertTrue(initialHtml.contains("<div data-blok-node=\"desktop.raw\" data-blok-id=\"desktop.raw\" data-blok-raw-html=\"true\" data-blok-handles=\"read.count\" class=\"raw-wrap\""))
        assertTrue(initialHtml.contains("<span data-blok-slot=\"count\">Count: 1</span>"))
        assertTrue(initialHtml.contains("<input data-blok-slot=\"title\" value=\"Hello Blok\">"))
        assertTrue(initialHtml.contains("<button data-blok-slot=\"inc\" aria-disabled=\"false\">+1</button>"))

        // SemanticIslandNode isolation attributes
        assertTrue(initialHtml.contains("data-blok-node=\"desktop.island.shadow\" data-blok-island=\"chart\" data-blok-isolation=\"shadow\""))
        assertTrue(initialHtml.contains("data-blok-node=\"desktop.island.light\" data-blok-island=\"badge-strip\" data-blok-isolation=\"light\""))

        // Mutate reactive signals and verify SSR updates cleanly
        assertTrue(session.dispatch(PrimWcIntent.Increment).accepted)
        assertTrue(session.dispatch(PrimWcIntent.ToggleChecked).accepted)
        assertTrue(session.dispatch(PrimWcIntent.ToggleOpen).accepted)
        assertTrue(session.dispatch(PrimWcIntent.SetTitle("Signal Updated")).accepted)

        val updatedHtml = HtmlRenderer.renderDocument(session, includeSnapshotScript = false)
        assertTrue(updatedHtml.contains("data-tier=\"elevated\""))
        assertTrue(updatedHtml.contains("background-color: rebeccapurple"))
        assertTrue(updatedHtml.contains(">Count: 2</button>"))
        assertTrue(updatedHtml.contains(" checked"))
        assertTrue(updatedHtml.contains("<details data-blok-node=\"desktop.details\" data-blok-id=\"desktop.details\" open>"))
        assertTrue(updatedHtml.contains("<circle cx=\"50\" cy=\"50\" r=\"12\"></circle>"))
        assertTrue(updatedHtml.contains("<span data-blok-slot=\"count\" class=\"is-checked\" data-tier=\"elevated\">Count: 2</span>"))
        assertTrue(updatedHtml.contains("<input data-blok-slot=\"title\" value=\"Signal Updated\">"))
    }

    @Test
    fun htmlRendererRenderEmbedProducesOpenDeclarativeShadowDomWithoutMutations() {
        val def = createPrimWcDefinition()
        val session = BlokSession(def)
        assertTrue(session.dispatch(PrimWcIntent.Increment).accepted)

        val embedHtml = HtmlRenderer.renderEmbed(session)
        assertTrue(embedHtml.startsWith("<blok-embed data-blok-app=\"blok.primitives.wc.test\" data-blok-projection=\"desktop\" data-blok-theme=\"dark\">"))
        assertTrue(embedHtml.contains("<template shadowrootmode=\"open\">"))
        assertTrue(embedHtml.contains("<style>"))
        assertTrue(embedHtml.contains("@layer blok.reset"))
        assertTrue(embedHtml.contains(":host"))
        assertFalse(embedHtml.contains(":host-context"), "Must never emit :host-context")
        assertTrue(embedHtml.contains(">Count: 2</button>"))
        assertTrue(embedHtml.endsWith("</template></blok-embed>"))

        // Custom tag & projectionId renders that projection without changing session.activeProjectionId
        val mobileEmbed = HtmlRenderer.renderEmbed(
            session = session,
            tagName = "my-mobile-widget",
            projectionId = ProjectionId.Mobile,
        )
        assertTrue(mobileEmbed.startsWith("<my-mobile-widget data-blok-app=\"blok.primitives.wc.test\" data-blok-projection=\"mobile\""))
        assertTrue(mobileEmbed.contains(">Mobile Count: 2</button>"))
        assertEquals(ProjectionId.Desktop, session.activeProjectionId)
    }

    @Test
    fun switchProjectionPreservesChronicleRevisionAndStateWhileUpdatingRootAndSnapshot() {
        val def = createPrimWcDefinition()
        val session = BlokSession(def)

        assertEquals(ProjectionId.Desktop, session.activeProjectionId)
        assertEquals(
            setOf(ProjectionId.Desktop, ProjectionId.Mobile, ProjectionId.Markup),
            session.availableProjections,
        )

        // Advance Chronicle state and revision
        assertTrue(session.dispatch(PrimWcIntent.Increment).accepted)
        assertTrue(session.dispatch(PrimWcIntent.Increment).accepted)
        assertTrue(session.dispatch(PrimWcIntent.SetTitle("Shared MVCC State")).accepted)

        val revBeforeSwitch = session.chronicle.currentRevision.value
        val historySizeBefore = session.chronicle.historySize()
        assertEquals(3L, revBeforeSwitch)
        assertEquals(3, historySizeBefore)

        // Switch projection -> must preserve Chronicle revision, history, and store state
        val mobileRoot = session.switchProjection(ProjectionId.Mobile)
        assertEquals(ProjectionId.Mobile, mobileRoot.projectionId)
        assertEquals(ProjectionId.Mobile, session.activeProjectionId)
        assertEquals(mobileRoot, session.root)
        assertEquals(revBeforeSwitch, session.chronicle.currentRevision.value)
        assertEquals(historySizeBefore, session.chronicle.historySize())
        assertEquals(3, session.chronicle.readNow { session.store.count.value })
        assertEquals("Shared MVCC State", session.chronicle.readNow { session.store.title.value })

        // Verify SSR and AgentSnapshot reflect the newly active projection
        val mobileHtml = HtmlRenderer.renderDocument(session, includeSnapshotScript = false)
        assertTrue(mobileHtml.contains("Mobile Count: 3"))
        assertFalse(mobileHtml.contains("desktop.btn"))

        val snap = session.snapshot(source = "test")
        assertEquals("mobile", snap.activeProjection)
        assertEquals(listOf("desktop", "mobile", "markup"), snap.availableProjections)
        assertEquals(3L, snap.revision)

        val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }
        val roundTripped = json.decodeFromString(
            AgentSnapshot.serializer(),
            json.encodeToString(AgentSnapshot.serializer(), snap),
        )
        assertEquals("mobile", roundTripped.activeProjection)
        assertEquals(listOf("desktop", "mobile", "markup"), roundTripped.availableProjections)

        // Switch to Markup projection and verify state still preserved
        val markupRoot = session.switchProjection(ProjectionId.Markup)
        assertEquals(ProjectionId.Markup, markupRoot.projectionId)
        assertEquals(revBeforeSwitch, session.chronicle.currentRevision.value)
        val markupHtml = HtmlRenderer.renderDocument(session, includeSnapshotScript = false)
        assertTrue(markupHtml.contains("Markup:3"))
    }

    @Test
    fun htmlRendererEmitsSurfaceSecondaryInkTokenAvoidsDuplicateSurfaceAttrAndRendersReactiveSvgLabel() {
        val theme = ThemeSpec.precision()
        val def = BlokDefinition<PrimWcStore, PrimWcIntent, Unit>(
            id = "blok.ssr.tokens.test",
            description = "Verify SSR secondary surface ink token, surface attr dedup, and dynamic SVG aria-label",
            theme = theme,
            intentCodec = AutoIntentCodec(PrimWcIntent.serializer()),
            createStore = { PrimWcStore(it) },
            intentDescriptors = emptyList(),
            registerInvariants = { _, _ -> },
            transition = { store, intent ->
                if (intent is PrimWcIntent.SetTitle) store.title.set(intent.text)
                emptyList()
            },
            titleSignal = { constSignal("SSR Tokens") },
            themeModeSignal = { it.themeMode },
            buildTopology = { store ->
                val toneCell = store.chronicle.computed("ui.surfCtx") {
                    val t = if (store.checked.value) SurfaceTone.Danger else SurfaceTone.Info
                    theme.contextFor(t, mode = store.themeMode.value)
                }
                // Explicit static data-blok-surface + surfaceContext must NOT duplicate data-blok-surface
                addNode(
                    PrimitiveElementNode(
                        id = NodeId("sec.explicit"),
                        tag = "section",
                        staticAttrs = mapOf("data-blok-surface" to "info"),
                        surfaceContext = theme.contextFor(SurfaceTone.Info),
                    ),
                )
                // dynamicSurfaceContext with explicit data-blok-surface emits --blok-surface-fg-secondary & data-blok-surface
                addNode(
                    PrimitiveElementNode(
                        id = NodeId("sec.dynamic"),
                        tag = "section",
                        dynamicAttrs = mapOf("data-blok-surface" to toneCell.map { it.tone.name.lowercase() }),
                        surfaceContext = theme.contextFor(SurfaceTone.Info),
                        dynamicSurfaceContext = toneCell,
                    ),
                )
                // Reactive SvgNode.dynamicAccessibleLabel renders & updates aria-label in SSR
                addNode(
                    SvgNode(
                        id = NodeId("svg.dynamicLabel"),
                        viewBox = "0 0 24 24",
                        dynamicAccessibleLabel = store.title.map { "Gauge: $it" },
                    ),
                )
            },
        )
        val session = BlokSession(def)
        val htmlBefore = HtmlRenderer.renderDocument(session, includeSnapshotScript = false)

        val explicitTag = htmlBefore.substringAfter("<section data-blok-node=\"sec.explicit\"").substringBefore(">")
        assertEquals(
            1,
            Regex("data-blok-surface=").findAll(explicitTag).count(),
            "Explicit data-blok-surface must not be emitted twice: $explicitTag",
        )
        assertTrue(
            explicitTag.contains("--blok-surface-fg-secondary:"),
            "Expected --blok-surface-fg-secondary on surface element: $explicitTag",
        )

        val dynTag = htmlBefore.substringAfter("<section data-blok-node=\"sec.dynamic\"").substringBefore(">")
        assertTrue(dynTag.contains("data-blok-surface=\"info\""))
        assertTrue(dynTag.contains("--blok-surface-fg-secondary:"))

        val svgTagBefore = htmlBefore.substringAfter("data-blok-node=\"svg.dynamicLabel\"").substringBefore(">")
        assertTrue(svgTagBefore.contains("aria-label=\"Gauge: Hello Blok\""), "Expected initial SVG aria-label: $svgTagBefore")

        assertTrue(
            session.chronicle.transact("ToggleCheckedAndTitle") {
                session.store.checked.set(true)
                session.store.title.set("Updated")
            } is TransactionOutcome.Committed,
        )
        val htmlAfter = HtmlRenderer.renderDocument(session, includeSnapshotScript = false)
        val dynTagAfter = htmlAfter.substringAfter("<section data-blok-node=\"sec.dynamic\"").substringBefore(">")
        val svgTagAfter = htmlAfter.substringAfter("data-blok-node=\"svg.dynamicLabel\"").substringBefore(">")
        assertTrue(dynTagAfter.contains("data-blok-surface=\"danger\""))
        assertTrue(svgTagAfter.contains("aria-label=\"Gauge: Updated\""), "Expected updated SVG aria-label: $svgTagAfter")
    }
}
