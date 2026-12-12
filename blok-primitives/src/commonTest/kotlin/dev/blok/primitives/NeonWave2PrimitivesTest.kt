@file:OptIn(BlokInternal::class)

package dev.blok.primitives

import dev.blok.BlokInternal
import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.NodeId
import dev.blok.chronicle.Signal
import dev.blok.chronicle.asSignal
import dev.blok.chronicle.constSignal
import dev.blok.chronicle.map
import dev.blok.contract.ActionHandle
import dev.blok.contract.BlokContract
import dev.blok.contract.BooleanFieldHandle
import dev.blok.contract.Bound
import dev.blok.contract.ChoiceHandle
import dev.blok.contract.ChoiceHandleOption
import dev.blok.contract.ListHandle
import dev.blok.contract.OverlayHandle
import dev.blok.contract.ProjectionId
import dev.blok.contract.ReadoutHandle
import dev.blok.contract.TextFieldHandle
import dev.blok.spec.BlokDefinition
import dev.blok.spec.BlokStore
import dev.blok.spec.IntentCodec
import dev.blok.spec.SemanticAuditor
import dev.blok.style.CssBorderStyle
import dev.blok.style.CssTextDecoration
import dev.blok.style.CustomToneSpec
import dev.blok.style.Fr
import dev.blok.style.Oklch
import dev.blok.style.Px
import dev.blok.style.Radii
import dev.blok.style.Rem
import dev.blok.style.RepeatAutoFit
import dev.blok.style.Space
import dev.blok.style.StyleModifier
import dev.blok.style.SurfaceElevation
import dev.blok.style.SurfaceLayer
import dev.blok.style.SurfaceTone
import dev.blok.style.ThemeMode
import dev.blok.style.ThemeSpec
import dev.blok.topology.ConditionalNode
import dev.blok.topology.KeyedListNode
import dev.blok.topology.LayoutKind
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

private enum class PastelNoteColor {
    Butter,
    Mint,
    Peach,
}

private data class DemoNote(
    val id: String,
    val title: String,
    val color: PastelNoteColor,
    val pinned: Boolean,
)

private sealed interface NeonWave2Intent {
    data object CreateNote : NeonWave2Intent
    data object ToggleView : NeonWave2Intent
    data object SubmitNote : NeonWave2Intent
    data class SelectNote(val id: String) : NeonWave2Intent
    data class TogglePin(val id: String) : NeonWave2Intent
    data class UpdateTitle(val value: String) : NeonWave2Intent
    data object CommitQuickAdd : NeonWave2Intent
    data class UpdateBody(val value: String) : NeonWave2Intent
    data class SelectColor(val color: PastelNoteColor) : NeonWave2Intent
    data class SelectSort(val sort: String) : NeonWave2Intent
    data class ToggleChecklistItem(val checked: Boolean) : NeonWave2Intent
    data class ToggleInlineCheck(val checked: Boolean) : NeonWave2Intent
    data object CloseConfirm : NeonWave2Intent
}

private object NeonWave2IntentCodec : IntentCodec<NeonWave2Intent> {
    override fun intentName(intent: NeonWave2Intent): String = intent::class.simpleName ?: "Intent"
    override fun encodePayload(intent: NeonWave2Intent): String = "{}"
    override fun decode(intentName: String, payloadJson: String): NeonWave2Intent = NeonWave2Intent.CreateNote
}

private class NoteItemContract(
    noteId: String,
    noteSignal: Signal<DemoNote>,
) : BlokContract() {
    val select = action("note.select.$noteId") { NeonWave2Intent.SelectNote(noteId) }
    val togglePin = action("note.pin.$noteId") { NeonWave2Intent.TogglePin(noteId) }
    val titleReadout = readout("note.title.$noteId", noteSignal.map { it.title })
}

private class NeonWave2Store(chronicle: Chronicle) : BlokStore(chronicle, "nw2") {
    val themeMode by cell(ThemeMode.Light)
    val noteTitle by cell("Matcha Shopping List")
    val noteBody by cell("1. Ceremonial matcha\n2. Oat milk")
    val noteColor by cell(PastelNoteColor.Butter)
    val sortMode by cell("updated")
    val checklistDone by cell(false)
    val inlineCheckDone by cell(true)
    val readOnly by cell(false)
    val isPinned by cell(false)
    val gridLayout by cell<LayoutKind>(LayoutKind.Stack)
    val showBanner by cell(true)
    val dialogOpen by cell(false)
    val progress by cell(35.0)
    val progressMax by cell(100.0)
    val notes by cell(
        listOf(
            DemoNote("n1", "Grocery Run", PastelNoteColor.Butter, pinned = true),
            DemoNote("n2", "Tea Ceremony", PastelNoteColor.Mint, pinned = false),
        ),
    )
}

private class NeonWave2Contract(store: NeonWave2Store) : BlokContract() {
    val createNote: ActionHandle<NeonWave2Intent> = action(
        id = "act.create",
        allowMultipleBindings = true,
        description = "Create a new note",
    ) { NeonWave2Intent.CreateNote }

    val toggleView: ActionHandle<NeonWave2Intent> = action(
        id = "act.toggleView",
        description = "Toggle grid or stack layout",
    ) { NeonWave2Intent.ToggleView }

    val submitNote: ActionHandle<NeonWave2Intent> = action(
        id = "act.submit",
        description = "Submit note form",
    ) { NeonWave2Intent.SubmitNote }

    val titleField: TextFieldHandle<NeonWave2Intent> = textField(
        id = "field.title",
        value = store.noteTitle,
    ) { NeonWave2Intent.UpdateTitle(it) }

    val commitQuickAdd: ActionHandle<NeonWave2Intent> = action(
        id = "act.commitQuickAdd",
        description = "Commit quick add item on Enter",
    ) { NeonWave2Intent.CommitQuickAdd }

    val bodyField: TextFieldHandle<NeonWave2Intent> = textField(
        id = "field.body",
        value = store.noteBody,
    ) { NeonWave2Intent.UpdateBody(it) }

    val colorChoice: ChoiceHandle<PastelNoteColor, NeonWave2Intent> = choice(
        id = "choice.color",
        selected = store.noteColor,
        options = listOf(
            ChoiceHandleOption(PastelNoteColor.Butter, "Butter Yellow", "butter"),
            ChoiceHandleOption(PastelNoteColor.Mint, "Mint Leaf", "mint"),
            ChoiceHandleOption(PastelNoteColor.Peach, "Peach Cream", "peach"),
        ),
    ) { NeonWave2Intent.SelectColor(it) }

    val sortChoice: ChoiceHandle<String, NeonWave2Intent> = choice(
        id = "choice.sort",
        selected = store.sortMode,
        options = listOf(
            ChoiceHandleOption("updated", "Recently Updated", "updated"),
            ChoiceHandleOption("title", "Title A–Z", "title"),
        ),
    ) { NeonWave2Intent.SelectSort(it) }

    val checklistToggle: BooleanFieldHandle<NeonWave2Intent> = booleanField(
        id = "field.check",
        checked = store.checklistDone,
    ) { NeonWave2Intent.ToggleChecklistItem(it) }

    val inlineCheckToggle: BooleanFieldHandle<NeonWave2Intent> = booleanField(
        id = "field.inlineCheck",
        checked = store.inlineCheckDone,
    ) { NeonWave2Intent.ToggleInlineCheck(it) }

    val bannerVisible: ReadoutHandle<Boolean> = readout(
        id = "ro.banner",
        value = store.showBanner,
        required = true,
    )

    val confirmDialog: OverlayHandle<NeonWave2Intent> = overlay(
        id = "ov.confirm",
        isOpen = store.dialogOpen,
        modal = true,
        required = true,
    ) { NeonWave2Intent.CloseConfirm }

    val noteList: ListHandle<DemoNote, NoteItemContract> = list(
        id = "list.notes",
        items = store.notes,
        keyOf = { it.id },
    ) { key, sig -> NoteItemContract(key, sig) }
}

private fun mochiTheme(): ThemeSpec {
    val cocoaInk = Oklch(0.24, 0.03, 45.0)
    return ThemeSpec.synthesize(
        name = "Mochi Pastel Test",
        customTones = mapOf(
            "butter" to CustomToneSpec(
                bg = Oklch(0.97, 0.045, 95.0),
                fg = cocoaInk,
                border = Oklch(0.84, 0.09, 90.0),
                accent = Oklch(0.72, 0.14, 85.0),
                bgGradientEnd = Oklch(0.995, 0.008, 95.0),
            ),
            "mint" to CustomToneSpec(
                bg = Oklch(0.96, 0.038, 155.0),
                fg = cocoaInk,
                border = Oklch(0.82, 0.08, 155.0),
                accent = Oklch(0.66, 0.13, 155.0),
            ),
            "peach" to CustomToneSpec(
                bg = Oklch(0.96, 0.042, 48.0),
                fg = cocoaInk,
                border = Oklch(0.84, 0.08, 48.0),
                accent = Oklch(0.70, 0.14, 42.0),
            ),
        ),
    )
}

class NeonWave2PrimitivesTest {

    @Test
    fun reactiveDynamicModifierCustomToneAndUnboundedScrollBoxWorkAcrossLayoutAndDisplayPrimitives() {
        val chronicle = Chronicle()
        val theme = mochiTheme()
        val toneCell = chronicle.cell<String?>("tone", "butter")
        val selectedCell = chronicle.cell("selected", false)
        val strikethroughCell = chronicle.cell("strike", false)
        val dynMod = selectedCell.map { sel ->
            if (sel) {
                StyleModifier.Empty.ringWidth("2px").ringColor(Oklch(0.65, 0.14, 20.0))
            } else {
                StyleModifier.Empty
            }
        }
        val textMod = strikethroughCell.map { strike ->
            if (strike) StyleModifier.Empty.textDecoration(CssTextDecoration.LineThrough) else StyleModifier.Empty
        }

        val scope = TopologyScope(
            id = "doc.wave2.layout",
            theme = theme,
            themeMode = constSignal(ThemeMode.Light),
        )

        scope.surface(
            id = "surf.pastel",
            tone = SurfaceTone.Surface1.asSignal,
            customTone = toneCell,
            modifier = StyleModifier.Empty.borderStyle(CssBorderStyle.Solid),
            dynamicModifier = dynMod,
        ) {
            heading(id = "h.title", level = 2, text = "Pastel Card".asSignal, dynamicModifier = textMod)
            text(id = "t.body", content = "Checklist text".asSignal, dynamicModifier = textMod)
            divider(id = "div.line", dynamicModifier = dynMod)
            row(id = "r.bar", dynamicModifier = dynMod) {
                svg(id = "ic.dot", viewBox = "0 0 16 16", inlineSize = Px(16), blockSize = Px(16), dynamicModifier = dynMod) {
                    circle(cx = "8", cy = "8", r = "6", fill = "currentColor")
                }
            }
            column(id = "c.pane", dynamicModifier = dynMod) {
                scrollBox(id = "sb.flex", dynamicModifier = dynMod) {
                    text("sb.item", "Scrollable flex pane".asSignal)
                }
                scrollBox(id = "sb.capped", maxBlockSize = Rem(14.0), axis = ScrollAxis.Both) {
                    text("sb.capped.item", "Capped scroll".asSignal)
                }
            }
            grid(id = "g.list", columns = listOf(Fr(1.0), Fr(1.0)), dynamicModifier = dynMod) {
                text("g.list.c1", "A".asSignal)
            }
            grid(id = "g.single", columns = RepeatAutoFit(Rem(12.0)), dynamicModifier = dynMod) {
                text("g.single.c1", "B".asSignal)
            }
            grid(id = "g.sig", columns = constSignal(listOf(Fr(1.0))), dynamicModifier = dynMod) {
                text("g.sig.c1", "C".asSignal)
            }
        }

        val doc = scope.buildDocument()
        val report = SemanticAuditor.audit(doc, chronicle, theme)
        assertTrue(report.passed, "Expected layout & customTone doc to pass audit: ${report.violations}")
        assertTrue(report.violations.isEmpty(), "Expected zero warnings, got: ${report.violations}")

        val surf = doc.children.single() as PrimitiveElementNode
        assertNotNull(surf.dynamicModifier)
        assertNull(
            surf.staticAttrs["data-blok-s"],
            "Static data-blok-s must be omitted when dynamicModifier is attached so HtmlRenderer emits the merged hash",
        )
        assertEquals("butter", chronicle.readNow { surf.dynamicAttrs.getValue("data-blok-custom-tone").value })
        assertEquals("var(--blok-ct-butter-bg)", chronicle.readNow { surf.dynamicStyles.getValue("background-color").value })
        assertEquals("var(--blok-ct-butter-bg-image, none)", chronicle.readNow { surf.dynamicStyles.getValue("background-image").value })
        assertEquals(theme.customToneOrNull("butter")!!.bg, surf.surfaceContext?.background)

        // Reactively swap customTone to mint, then null -> SurfaceTone fallback
        chronicle.transact("SwapToMint") { toneCell.set("mint") }
        assertEquals("mint", chronicle.readNow { surf.dynamicAttrs.getValue("data-blok-custom-tone").value })
        assertEquals("var(--blok-ct-mint-bg)", chronicle.readNow { surf.dynamicStyles.getValue("background-color").value })
        assertEquals(theme.customToneOrNull("mint")!!.bg, chronicle.readNow { surf.dynamicSurfaceContext!!.value.background })

        chronicle.transact("ClearCustomTone") { toneCell.set(null) }
        assertNull(chronicle.readNow { surf.dynamicAttrs.getValue("data-blok-custom-tone").value })
        assertEquals("var(--blok-surface-1)", chronicle.readNow { surf.dynamicStyles.getValue("background-color").value })
        assertEquals("none", chronicle.readNow { surf.dynamicStyles.getValue("background-image").value })

        val byId = indexAllNodes(doc.children)
        assertNotNull(byId.getValue("h.title").dynamicModifier)
        assertNotNull(byId.getValue("t.body").dynamicModifier)
        assertNotNull(byId.getValue("div.line").dynamicModifier)
        assertNotNull(byId.getValue("r.bar").dynamicModifier)
        assertNotNull(byId.getValue("c.pane").dynamicModifier)
        assertNotNull(byId.getValue("g.list").dynamicModifier)
        assertNotNull(byId.getValue("g.single").dynamicModifier)
        assertNotNull(byId.getValue("g.sig").dynamicModifier)

        val svgNode = byId.getValue("r.bar").children.single() as SvgNode
        assertNotNull(svgNode.dynamicModifier)

        // scrollBox with default maxBlockSize = null has no hardcoded max-block-size cap
        val flexScroll = byId.getValue("sb.flex")
        assertNull(flexScroll.inlineStyles["max-block-size"])
        assertEquals("auto", flexScroll.inlineStyles["overflow-block"])
        assertEquals("contain", flexScroll.inlineStyles["overscroll-behavior"])
        assertEquals("0", flexScroll.inlineStyles["min-block-size"])
        assertNotNull(flexScroll.dynamicModifier)

        val cappedScroll = byId.getValue("sb.capped")
        assertEquals("14rem", cappedScroll.inlineStyles["max-block-size"])
        assertEquals("auto", cappedScroll.inlineStyles["overflow"])

        assertNoWave2CssFootguns(doc.children)
    }

    @Test
    fun allWave2ControlsSwatchPickerProgressTrackInteractiveSurfaceKeyedAndDialogPassStrictSemanticAudit() {
        val theme = mochiTheme()
        val receipts = mutableListOf<Any>()

        val def = BlokDefinition<NeonWave2Store, NeonWave2Intent, Unit>(
            id = "blok.neon.wave2",
            description = "Comprehensive Wave 2 primitives integration test",
            theme = theme,
            intentCodec = NeonWave2IntentCodec,
            createStore = { NeonWave2Store(it) },
            intentDescriptors = emptyList(),
            registerInvariants = { _, _ -> },
            transition = { store, intent ->
                when (intent) {
                    NeonWave2Intent.CreateNote -> Unit
                    NeonWave2Intent.ToggleView -> store.gridLayout.update {
                        if (it is LayoutKind.Columns) LayoutKind.Stack else LayoutKind.Columns(2)
                    }
                    NeonWave2Intent.SubmitNote -> Unit
                    is NeonWave2Intent.SelectNote -> Unit
                    is NeonWave2Intent.TogglePin -> store.isPinned.update { !it }
                    is NeonWave2Intent.UpdateTitle -> store.noteTitle.set(intent.value)
                    NeonWave2Intent.CommitQuickAdd -> store.noteTitle.set("")
                    is NeonWave2Intent.UpdateBody -> store.noteBody.set(intent.value)
                    is NeonWave2Intent.SelectColor -> store.noteColor.set(intent.color)
                    is NeonWave2Intent.SelectSort -> store.sortMode.set(intent.sort)
                    is NeonWave2Intent.ToggleChecklistItem -> store.checklistDone.set(intent.checked)
                    is NeonWave2Intent.ToggleInlineCheck -> store.inlineCheckDone.set(intent.checked)
                    NeonWave2Intent.CloseConfirm -> store.dialogOpen.set(false)
                }
                emptyList()
            },
            titleSignal = { constSignal("Mochi Notes") },
            themeModeSignal = { it.themeMode },
            contractFactory = { NeonWave2Contract(it) },
            projections = mapOf(
                ProjectionId.Default to { store ->
                    val c = contract as NeonWave2Contract
                    val activeCustomTone = store.noteColor.map { it.name.lowercase() }
                    val pinMod = store.isPinned.map { pinned ->
                        if (pinned) StyleModifier.Empty.customAccent(Oklch(0.62, 0.16, 15.0)) else StyleModifier.Empty
                    }

                    // 1. Upgraded button (submit, compact, pressed, dynamicModifier)
                    receipts += button(
                        id = "btn.submit",
                        handle = c.submitNote,
                        label = "Save".asSignal,
                        variant = ButtonVariant.Primary.asSignal,
                        submit = true,
                        compact = true,
                        pressed = store.isPinned,
                        dynamicModifier = pinMod,
                    )

                    // 2. richButton (SVG icon + text + badge pill, tone override, compact = false)
                    receipts += richButton(
                        id = "btn.create.rich",
                        handle = c.createNote,
                        accessibleLabel = "Create New Note".asSignal,
                        variant = ButtonVariant.Primary.asSignal,
                        tone = SurfaceTone.Accent.asSignal,
                        pressed = store.isPinned,
                        dynamicModifier = pinMod,
                    ) {
                        svg(id = "ic.plus", viewBox = "0 0 24 24", inlineSize = Px(16), blockSize = Px(16)) {
                            path(d = "M12 5v14M5 12h14", stroke = "currentColor", strokeWidth = "2")
                        }
                        text("btn.create.lbl", "New Note".asSignal, tag = "span")
                    }

                    // 3. iconButton (defaults compact = true, ButtonVariant.Ghost)
                    receipts += iconButton(
                        id = "btn.toggle.view",
                        handle = c.toggleView,
                        accessibleLabel = "Toggle Grid View".asSignal,
                        pressed = store.gridLayout.map { it is LayoutKind.Columns },
                    ) {
                        svg(id = "ic.grid", viewBox = "0 0 24 24", inlineSize = Px(16), blockSize = Px(16)) {
                            rect(x = "3", y = "3", width = "7", height = "7", fill = "currentColor")
                        }
                    }

                    // 4. Form primitive ergonomics: hideLabel, unstyled, readOnly, maxLength, onEnterAction, uncappedHeight, strikethrough
                    receipts += textInput(
                        id = "inp.title",
                        handle = c.titleField,
                        label = "Note title".asSignal,
                        placeholder = "Untitled note".asSignal,
                        hideLabel = true,
                        unstyled = true,
                        readOnly = store.readOnly,
                        maxLength = 120,
                        onEnterAction = c.commitQuickAdd,
                        dynamicModifier = pinMod,
                    )

                    receipts += textArea(
                        id = "ta.body",
                        handle = c.bodyField,
                        label = "Note body".asSignal,
                        placeholder = "Write something...".asSignal,
                        rows = 6,
                        hideLabel = true,
                        unstyled = true,
                        readOnly = store.readOnly,
                        maxLength = 5000,
                        uncappedHeight = true,
                        dynamicModifier = pinMod,
                    )

                    receipts += selectField(
                        id = "sel.sort",
                        handle = c.sortChoice,
                        label = "Sort notes".asSignal,
                        hideLabel = true,
                        unstyled = true,
                        dynamicModifier = pinMod,
                    )

                    receipts += checkbox(
                        id = "chk.strike",
                        handle = c.checklistToggle,
                        label = "Buy ceremonial matcha".asSignal,
                        readOnly = store.readOnly,
                        strikethroughWhenChecked = true,
                        dynamicModifier = pinMod,
                    )

                    receipts += checkbox(
                        id = "chk.inline",
                        handle = c.inlineCheckToggle,
                        label = "Toggle inline task".asSignal,
                        hideLabel = true,
                        readOnly = store.readOnly,
                        dynamicModifier = pinMod,
                    )

                    // 5. swatchPicker
                    receipts += swatchPicker(
                        id = "swatches.note",
                        handle = c.colorChoice,
                        options = listOf(
                            SwatchOption(
                                value = PastelNoteColor.Butter,
                                label = "Butter Yellow",
                                color = Oklch(0.95, 0.06, 95.0),
                                borderColor = Oklch(0.80, 0.10, 90.0),
                            ),
                            SwatchOption(
                                value = PastelNoteColor.Mint,
                                label = "Mint Leaf",
                                color = Oklch(0.94, 0.05, 155.0),
                                borderColor = Oklch(0.78, 0.09, 155.0),
                            ),
                            SwatchOption(
                                value = PastelNoteColor.Peach,
                                label = "Peach Cream",
                                color = Oklch(0.94, 0.055, 48.0),
                            ),
                        ),
                        selected = store.noteColor,
                        accessibleLabel = "Choose note color".asSignal,
                        disabled = store.readOnly,
                    )

                    // 6. progressTrack
                    progressTrack(
                        id = "prog.checklist",
                        value = store.progress,
                        max = store.progressMax,
                        accessibleLabel = "Checklist completion".asSignal,
                        tone = SurfaceTone.Success.asSignal,
                        customTone = activeCustomTone,
                        height = "0.5rem",
                    )

                    // 7. showWhen(flat = true) — both ReadoutHandle and Signal overloads
                    receipts += showWhen(id = "cond.banner.ro", handle = c.bannerVisible, flat = true) {
                        text("cond.banner.ro.txt", "Flat readout branch".asSignal)
                    }
                    showWhen(id = "cond.banner.sig", condition = store.showBanner, flat = true) {
                        text("cond.banner.sig.txt", "Flat signal branch".asSignal)
                    }

                    // 8. keyed with reactive LayoutKind + suppressEmptyText + interactiveSurface cards + nested iconButton
                    receipts += keyed(
                        id = "list.notes.keyed",
                        handle = c.noteList,
                        layout = store.gridLayout,
                        suppressEmptyText = true,
                        modifier = StyleModifier.Empty.gap(dev.blok.style.SpaceToken.Md),
                    ) { key, itemSig, itemContract ->
                        interactiveSurface(
                            id = "card.$key",
                            handle = itemContract.select,
                            accessibleLabel = itemSig.map { "Open note ${it.title}" },
                            tag = "article",
                            customTone = itemSig.map { it.color.name.lowercase() },
                            padding = Space.Md,
                            radius = Radii.Lg,
                            elevation = SurfaceElevation.Surface1,
                            dynamicModifier = itemSig.map { n ->
                                if (n.pinned) StyleModifier.Empty.ringWidth("2px") else StyleModifier.Empty
                            },
                        ) {
                            row("card.$key.hdr") {
                                text("card.$key.title", itemContract.titleReadout, emphasis = TextEmphasis.Label)
                                iconButton(
                                    id = "card.$key.pin",
                                    handle = itemContract.togglePin,
                                    accessibleLabel = itemSig.map { if (it.pinned) "Unpin ${it.title}" else "Pin ${it.title}" },
                                    pressed = itemSig.map { it.pinned },
                                ) {
                                    svg(id = "card.$key.pin.ic", viewBox = "0 0 16 16", inlineSize = Px(14), blockSize = Px(14)) {
                                        circle(cx = "8", cy = "8", r = "4", fill = "currentColor")
                                    }
                                }
                            }
                        }
                    }

                    // 9. dialog with maxInlineSize and dynamicModifier
                    receipts += dialog(
                        id = "dlg.confirm",
                        handle = c.confirmDialog,
                        title = "Delete Note".asSignal,
                        maxInlineSize = "28rem",
                        dynamicModifier = pinMod,
                    ) {
                        text("dlg.confirm.msg", "Move this note to Trash?".asSignal)
                    }
                },
            ),
        )

        val instance = def.instantiate()
        val chronicle = instance.chronicle
        val doc = instance.document

        // Strict SemanticAuditor verification: zero errors AND zero warnings!
        val report = SemanticAuditor.audit(doc, chronicle, theme)
        assertTrue(report.passed, "Expected Wave 2 integration doc to pass SemanticAuditor: ${report.violations}")
        assertTrue(report.violations.isEmpty(), "Expected zero audit warnings/errors, got: ${report.violations}")
        assertEquals(12, receipts.size)

        val c = instance.contract as NeonWave2Contract
        // Verify secondary handle bound via textInput(onEnterAction = ...)
        assertEquals(listOf(NodeId("inp.title")), doc.boundHandles[c.titleField.id])
        assertEquals(listOf(NodeId("inp.title")), doc.boundHandles[c.commitQuickAdd.id])

        val byId = indexAllNodes(doc.children)

        // 1. Upgraded button
        val submitBtn = byId.getValue("btn.submit")
        assertEquals("submit", submitBtn.staticAttrs["type"])
        assertTrue("blok-prim-button-compact" in submitBtn.classes)
        assertEquals(24, submitBtn.minTargetPx)
        assertEquals("false", chronicle.readNow { submitBtn.dynamicAttrs.getValue("aria-pressed").value })
        assertNotNull(submitBtn.dynamicModifier)

        // 2. richButton
        val richBtn = byId.getValue("btn.create.rich")
        assertEquals("button", richBtn.staticAttrs["type"])
        assertEquals("Create New Note", richBtn.staticAttrs["aria-label"])
        assertEquals(SurfaceTone.Accent, richBtn.surfaceContext?.tone)
        assertEquals(2, richBtn.children.size)
        assertTrue(richBtn.children[0] is SvgNode)
        assertEquals(SurfaceTone.Accent, (richBtn.children[1] as PrimitiveElementNode).surfaceContext?.tone)

        // 3. iconButton
        val iconBtn = byId.getValue("btn.toggle.view")
        assertEquals("ghost", iconBtn.staticAttrs["data-variant"])
        assertTrue("blok-prim-button-compact" in iconBtn.classes)
        assertEquals(24, iconBtn.minTargetPx)
        assertEquals("Toggle Grid View", iconBtn.staticAttrs["aria-label"])
        assertEquals("false", chronicle.readNow { iconBtn.dynamicAttrs.getValue("aria-pressed").value })

        // 4. Form ergonomics
        val titleInput = byId.getValue("inp.title")
        assertNull(byId["inp.title.field"], "hideLabel=true must omit .blok-field wrapper")
        assertNull(byId["inp.title.label"], "hideLabel=true must omit visible <label>")
        assertEquals("Note title", titleInput.staticAttrs["aria-label"])
        assertTrue("blok-prim-input-unstyled" in titleInput.classes)
        assertEquals("120", titleInput.staticAttrs["maxlength"])
        assertNotNull(titleInput.readOnly)
        assertNotNull(titleInput.onEnter)
        assertEquals(NeonWave2Intent.CommitQuickAdd, titleInput.onEnter!!.invoke())
        assertEquals(listOf(c.commitQuickAdd.id), titleInput.secondaryBoundHandleIds)
        assertNull(titleInput.inlineStyles["min-block-size"])
        assertNotNull(titleInput.dynamicModifier)

        val bodyArea = byId.getValue("ta.body")
        assertNull(byId["ta.body.field"])
        assertEquals("Note body", bodyArea.staticAttrs["aria-label"])
        assertTrue("blok-prim-textarea-unstyled" in bodyArea.classes)
        assertTrue("blok-prim-textarea-uncapped" in bodyArea.classes)
        assertEquals("5000", bodyArea.staticAttrs["maxlength"])
        assertNull(bodyArea.inlineStyles["max-block-size"], "uncappedHeight=true must omit max-block-size: 24rem")
        assertNotNull(bodyArea.readOnly)

        val sortSelect = byId.getValue("sel.sort")
        assertNull(byId["sel.sort.field"])
        assertEquals("Sort notes", sortSelect.staticAttrs["aria-label"])
        assertTrue("blok-prim-select-unstyled" in sortSelect.classes)
        assertNull(sortSelect.inlineStyles["min-block-size"])

        val strikeLabel = byId.getValue("chk.strike.label")
        assertTrue("blok-prim-checkbox-strikethrough" in strikeLabel.classes)
        val strikeInput = byId.getValue("chk.strike")
        assertNotNull(strikeInput.readOnly)
        assertEquals(NeonWave2Intent.ToggleChecklistItem(true), strikeInput.onCheckedChange!!.invoke(true))
        // When readOnly flips true, checkbox toggle becomes a safe no-op
        chronicle.transact("EnableReadOnly") { instance.store.readOnly.set(true) }
        assertEquals(Unit, strikeInput.onCheckedChange!!.invoke(true))
        chronicle.transact("DisableReadOnly") { instance.store.readOnly.set(false) }

        val inlineChk = byId.getValue("chk.inline")
        assertNull(byId["chk.inline.field"])
        assertNull(byId["chk.inline.label"])
        assertEquals("Toggle inline task", inlineChk.staticAttrs["aria-label"])
        assertEquals(24, inlineChk.minTargetPx)

        // 5. swatchPicker
        val swatchGroup = byId.getValue("swatches.note")
        assertEquals("radiogroup", swatchGroup.role)
        assertTrue("blok-prim-swatch-group" in swatchGroup.classes)
        assertEquals("Choose note color", swatchGroup.staticAttrs["aria-label"])
        assertEquals(3, swatchGroup.children.size)

        val butterSwatch = byId.getValue("swatches.note.swatch.butter")
        val mintSwatch = byId.getValue("swatches.note.swatch.mint")
        assertEquals("radio", butterSwatch.role)
        assertTrue("blok-prim-swatch" in butterSwatch.classes)
        assertEquals(24, butterSwatch.minTargetPx)
        assertEquals("Butter Yellow", butterSwatch.staticAttrs["aria-label"])
        assertEquals("true", chronicle.readNow { butterSwatch.dynamicAttrs.getValue("aria-checked").value })
        assertEquals("false", chronicle.readNow { mintSwatch.dynamicAttrs.getValue("aria-checked").value })
        assertNotNull(butterSwatch.inlineStyles["--blok-swatch-bg"])
        assertNotNull(butterSwatch.inlineStyles["--blok-swatch-border"])
        assertEquals(NeonWave2Intent.SelectColor(PastelNoteColor.Mint), mintSwatch.onClick!!.invoke())

        instance.dispatch(NeonWave2Intent.SelectColor(PastelNoteColor.Mint))
        assertEquals("false", chronicle.readNow { butterSwatch.dynamicAttrs.getValue("aria-checked").value })
        assertEquals("true", chronicle.readNow { mintSwatch.dynamicAttrs.getValue("aria-checked").value })

        // 6. progressTrack
        val progTrack = byId.getValue("prog.checklist")
        assertEquals("progressbar", progTrack.role)
        assertTrue("blok-prim-progress-track" in progTrack.classes)
        assertEquals("0", progTrack.staticAttrs["aria-valuemin"])
        assertEquals("100", chronicle.readNow { progTrack.dynamicAttrs.getValue("aria-valuemax").value })
        assertEquals("35", chronicle.readNow { progTrack.dynamicAttrs.getValue("aria-valuenow").value })
        assertEquals("Checklist completion", progTrack.staticAttrs["aria-label"])
        assertEquals("0.5rem", progTrack.inlineStyles["--blok-progress-height"])
        val progFill = byId.getValue("prog.checklist.fill")
        assertTrue("blok-prim-progress-fill" in progFill.classes)
        assertEquals("35%", chronicle.readNow { progFill.dynamicStyles.getValue("inline-size").value })
        assertEquals("var(--blok-ct-mint-accent)", chronicle.readNow { progFill.dynamicStyles.getValue("--blok-progress-fill-bg").value })

        // Verify SemanticAuditor.evaluateTree surfaces progressbar valueText
        val evalTree = SemanticAuditor.evaluateTree(doc, chronicle, theme.targetDensity)
        val evalProg = evalTree.children.first { it.id == "prog.checklist" }
        assertEquals("progressbar", evalProg.role)
        assertEquals("35", evalProg.valueText)

        // 7. showWhen(flat = true)
        val conds = doc.children.filterIsInstance<ConditionalNode>().associateBy { it.id.value }
        assertTrue(conds.getValue("cond.banner.ro").flat)
        assertTrue(conds.getValue("cond.banner.sig").flat)

        // 8. Reactive keyed list + interactiveSurface
        @Suppress("UNCHECKED_CAST")
        val keyedNotes = doc.children.filterIsInstance<KeyedListNode<DemoNote>>().single { it.id.value == "list.notes.keyed" }
        assertTrue(keyedNotes.suppressEmptyText)
        assertNotNull(keyedNotes.layoutSignal)
        assertEquals(LayoutKind.Stack, chronicle.readNow { keyedNotes.layoutSignal!!.value })
        instance.dispatch(NeonWave2Intent.ToggleView)
        assertEquals(LayoutKind.Columns(2), chronicle.readNow { keyedNotes.layoutSignal!!.value })

        val sampleNote = DemoNote("n1", "Grocery Run", PastelNoteColor.Butter, pinned = true)
        val renderedCard = keyedNotes.renderItem("n1", constSignal(sampleNote)) as PrimitiveElementNode
        assertEquals("article", renderedCard.tag)
        assertEquals("button", renderedCard.role)
        assertEquals("0", renderedCard.staticAttrs["tabindex"])
        assertTrue(renderedCard.ignoreNestedInteractiveClicks)
        assertTrue(renderedCard.activateOnEnterOrSpace)
        assertEquals("Open note Grocery Run", renderedCard.accessibleLabel)
        assertEquals("surface-1", renderedCard.staticAttrs["data-blok-elev"])
        assertEquals(NeonWave2Intent.SelectNote("n1"), renderedCard.onClick!!.invoke())

        // 9. dialog with maxInlineSize
        val dlg = byId.getValue("dlg.confirm")
        assertEquals("28rem", dlg.inlineStyles["--blok-dialog-max-inline"])
        assertNotNull(dlg.dynamicModifier)

        assertNoWave2CssFootguns(doc.children)
    }

    @Test
    fun keyedDynamicModifierAndValidationGuardsEnforceSafetyInvariants() {
        val chronicle = Chronicle()
        val theme = mochiTheme()
        val store = NeonWave2Store(chronicle)
        val contract = NeonWave2Contract(store)
        val listModCell = chronicle.cell("list.mod", StyleModifier.Empty)

        val scope = TopologyScope(id = "doc.guards", theme = theme)

        // Reactive dynamicModifier on keyed wraps list cleanly without losing ListHandle binding
        scope.keyed(
            id = "list.dyn",
            handle = contract.noteList,
            layout = LayoutKind.Columns(2),
            suppressEmptyText = true,
            dynamicModifier = listModCell,
        ) { key, _, itemContract ->
            button("dyn.btn.$key", itemContract.select, "Open $key".asSignal)
        }

        val doc = scope.buildDocument()
        val host = doc.children.single() as PrimitiveElementNode
        assertEquals("list.dyn.host", host.id.value)
        assertNotNull(host.dynamicModifier)
        val innerKeyed = host.children.single() as KeyedListNode<*>
        assertEquals("list.dyn", innerKeyed.id.value)
        assertEquals(LayoutKind.Columns(2), innerKeyed.layout)
        assertTrue(innerKeyed.suppressEmptyText)
        assertEquals(listOf(NodeId("list.dyn")), doc.boundHandles[contract.noteList.id])

        // Validation guards
        assertFailsWith<IllegalArgumentException> {
            scope.richButton("bad.rich", contract.createNote, accessibleLabel = "  ".asSignal) {}
        }
        assertFailsWith<IllegalArgumentException> {
            scope.iconButton("bad.icon", contract.createNote, accessibleLabel = "".asSignal) {}
        }
        assertFailsWith<IllegalArgumentException> {
            scope.interactiveSurface("bad.surf", contract.createNote, accessibleLabel = "   ".asSignal) {}
        }
        assertFailsWith<IllegalArgumentException> {
            scope.textInput("bad.inp", contract.titleField, label = "  ".asSignal, hideLabel = true)
        }
        assertFailsWith<IllegalArgumentException> {
            scope.textInput("bad.maxlen", contract.titleField, label = "Title".asSignal, maxLength = 0)
        }
        assertFailsWith<IllegalArgumentException> {
            scope.textArea("bad.ta", contract.bodyField, label = "".asSignal, hideLabel = true)
        }
        assertFailsWith<IllegalArgumentException> {
            scope.selectField("bad.sel", contract.sortChoice, label = " ".asSignal, hideLabel = true)
        }
        assertFailsWith<IllegalArgumentException> {
            scope.checkbox("bad.chk", contract.checklistToggle, label = " ".asSignal, hideLabel = true)
        }
        assertFailsWith<IllegalArgumentException> {
            SwatchOption(PastelNoteColor.Butter, "   ", Oklch(0.95, 0.05, 95.0))
        }
        assertFailsWith<IllegalArgumentException> {
            scope.swatchPicker("bad.sw.empty", contract.colorChoice, options = emptyList(), accessibleLabel = "Color".asSignal)
        }
        assertFailsWith<IllegalArgumentException> {
            scope.swatchPicker(
                "bad.sw.lbl",
                contract.colorChoice,
                options = listOf(SwatchOption(PastelNoteColor.Butter, "Butter", Oklch(0.95, 0.05, 95.0))),
                accessibleLabel = " ".asSignal,
            )
        }
        assertFailsWith<IllegalArgumentException> {
            scope.progressTrack("bad.prog.lbl", value = 50.0.asSignal, accessibleLabel = " ".asSignal)
        }
        assertFailsWith<IllegalArgumentException> {
            scope.progressTrack("bad.prog.vh", value = 50.0.asSignal, accessibleLabel = "Load".asSignal, height = "2vh")
        }
        assertFailsWith<IllegalArgumentException> {
            scope.dialog("bad.dlg.vw", contract.confirmDialog, title = "Confirm".asSignal, maxInlineSize = "80vw") {}
        }
    }

    private fun indexAllNodes(nodes: List<SemanticNode>): Map<String, PrimitiveElementNode> {
        val out = linkedMapOf<String, PrimitiveElementNode>()
        fun walk(list: List<SemanticNode>) {
            for (n in list) {
                when (n) {
                    is PrimitiveElementNode -> {
                        out[n.id.value] = n
                        walk(n.children)
                    }
                    is ConditionalNode -> walk(n.content)
                    else -> Unit
                }
            }
        }
        walk(nodes)
        return out
    }

    private fun assertNoWave2CssFootguns(nodes: List<SemanticNode>) {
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
