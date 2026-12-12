@file:OptIn(BlokInternal::class)

package dev.blok.components

import dev.blok.BlokInternal
import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.TransactionOutcome
import dev.blok.chronicle.asSignal
import dev.blok.chronicle.constSignal
import dev.blok.chronicle.map
import dev.blok.contract.ActionHandle
import dev.blok.contract.BlokContract
import dev.blok.contract.ListHandle
import dev.blok.contract.ProjectionId
import dev.blok.primitives.ButtonVariant
import dev.blok.primitives.TextEmphasis
import dev.blok.primitives.TextTone
import dev.blok.primitives.column
import dev.blok.primitives.keyed
import dev.blok.primitives.row
import dev.blok.primitives.svg
import dev.blok.primitives.text
import dev.blok.spec.BlokDefinition
import dev.blok.spec.BlokStore
import dev.blok.spec.EvaluatedSemanticNode
import dev.blok.spec.IntentCodec
import dev.blok.spec.SemanticAuditor
import dev.blok.style.CssPosition
import dev.blok.style.CustomToneSpec
import dev.blok.style.FlexAlign
import dev.blok.style.Oklch
import dev.blok.style.Px
import dev.blok.style.RadiusScale
import dev.blok.style.ScopedStyleCollector
import dev.blok.style.Space
import dev.blok.style.StyleModifier
import dev.blok.style.ThemeMode
import dev.blok.style.ThemeSpec
import dev.blok.topology.ConditionalNode
import dev.blok.topology.DocumentRootNode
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

private sealed interface Wave2ComponentIntent {
    data class ToggleFilter(val tag: String) : Wave2ComponentIntent
    data class RemoveTag(val tag: String) : Wave2ComponentIntent
    data object ToggleDualTag : Wave2ComponentIntent
    data object RemoveDualTag : Wave2ComponentIntent
    data object UndoToast : Wave2ComponentIntent
    data object DismissToast : Wave2ComponentIntent
    data object CreateFirstItem : Wave2ComponentIntent
    data object CreateRichItem : Wave2ComponentIntent
}

private object Wave2ComponentCodec : IntentCodec<Wave2ComponentIntent> {
    override fun intentName(intent: Wave2ComponentIntent): String = intent::class.simpleName ?: "Intent"
    override fun encodePayload(intent: Wave2ComponentIntent): String = "{}"
    override fun decode(intentName: String, payloadJson: String): Wave2ComponentIntent =
        Wave2ComponentIntent.DismissToast
}

private class Wave2ComponentStore(chronicle: Chronicle) : BlokStore(chronicle, "w2c") {
    val themeMode by cell(ThemeMode.Light)
    val filterSelected by cell(false)
    val filterCount by cell("3")
    val tagRemovable by cell(true)
    val dualSelected by cell(false)
    val toastVisible by cell(false)
    val toastMessage by cell("")
    val toastHasUndo by cell(true)
    val emptySubtitle by cell("Start by creating your first pastel note.")
    val undoCount by cell(0)
    val dismissCount by cell(0)
    val createdCount by cell(0)
}

private class Wave2ComponentContract(store: Wave2ComponentStore) : BlokContract() {
    val toggleWeekend: ActionHandle<Wave2ComponentIntent> = action(
        id = "tag.weekend.toggle",
        description = "Toggle weekend filter tag",
    ) { Wave2ComponentIntent.ToggleFilter("weekend") }

    val removeDraftTag: ActionHandle<Wave2ComponentIntent> = action(
        id = "tag.draft.remove",
        description = "Remove draft tag from note",
    ) { Wave2ComponentIntent.RemoveTag("draft") }

    val toggleDual: ActionHandle<Wave2ComponentIntent> = action(
        id = "tag.dual.toggle",
        description = "Toggle dual tag",
    ) { Wave2ComponentIntent.ToggleDualTag }

    val removeDual: ActionHandle<Wave2ComponentIntent> = action(
        id = "tag.dual.remove",
        description = "Remove dual tag",
    ) { Wave2ComponentIntent.RemoveDualTag }

    val undoToast: ActionHandle<Wave2ComponentIntent> = action(
        id = "toast.undo",
        additionalEnabled = store.toastHasUndo,
        description = "Undo last action",
    ) { Wave2ComponentIntent.UndoToast }

    val dismissToast: ActionHandle<Wave2ComponentIntent> = action(
        id = "toast.dismiss",
        description = "Dismiss floating notification",
    ) { Wave2ComponentIntent.DismissToast }

    val createFirst: ActionHandle<Wave2ComponentIntent> = action(
        id = "empty.create",
        description = "Create first item",
    ) { Wave2ComponentIntent.CreateFirstItem }

    val createRich: ActionHandle<Wave2ComponentIntent> = action(
        id = "empty.createRich",
        description = "Create rich item",
    ) { Wave2ComponentIntent.CreateRichItem }
}

private fun wave2TestTheme(): ThemeSpec {
    val cocoaInk = Oklch(0.24, 0.022, 35.0)
    val warmWhite = Oklch(0.992, 0.004, 75.0)
    return ThemeSpec.synthesize(
        name = "Wave 2B Component Test Theme",
        customTones = mapOf(
            "tag-berry" to CustomToneSpec(
                bg = Oklch(0.94, 0.045, 5.0),
                fg = Oklch(0.32, 0.12, 8.0),
                border = Oklch(0.84, 0.08, 6.0),
                accent = Oklch(0.52, 0.18, 6.0),
            ),
            "tag-active" to CustomToneSpec(
                bg = Oklch(0.91, 0.075, 5.0),
                fg = Oklch(0.28, 0.13, 8.0),
                border = Oklch(0.75, 0.12, 6.0),
                accent = Oklch(0.50, 0.19, 6.0),
            ),
            "tag-mint" to CustomToneSpec(
                bg = Oklch(0.95, 0.04, 155.0),
                fg = cocoaInk,
                border = Oklch(0.82, 0.08, 155.0),
                accent = Oklch(0.62, 0.13, 155.0),
            ),
            "toast-dark" to CustomToneSpec(
                bg = Oklch(0.25, 0.02, 35.0),
                fg = warmWhite,
                border = Oklch(0.36, 0.025, 35.0),
                accent = Oklch(0.88, 0.12, 95.0),
            ),
        ),
    )
}

private fun findNode(root: SemanticNode, id: String): SemanticNode? {
    if (root.id.value == id) return root
    return when (root) {
        is DocumentRootNode -> root.children.firstNotNullOfOrNull { findNode(it, id) }
        is PrimitiveElementNode -> root.children.firstNotNullOfOrNull { findNode(it, id) }
        is ConditionalNode -> root.content.firstNotNullOfOrNull { findNode(it, id) }
        else -> null
    }
}

private fun findEvaluated(
    node: EvaluatedSemanticNode,
    id: String,
): EvaluatedSemanticNode? {
    if (node.id == id) return node
    return node.children.firstNotNullOfOrNull { findEvaluated(it, id) }
}

private fun buildWave2Definition(
    theme: ThemeSpec = wave2TestTheme(),
    body: TopologyScope.(Wave2ComponentStore, Wave2ComponentContract) -> Unit,
): BlokDefinition<Wave2ComponentStore, Wave2ComponentIntent, Unit> = BlokDefinition(
    id = "wave2-components-test",
    description = "Wave 2B tagChip, floatingToast, and emptyStateView test suite",
    theme = theme,
    intentCodec = Wave2ComponentCodec,
    createStore = { Wave2ComponentStore(it) },
    intentDescriptors = emptyList(),
    registerInvariants = { _, _ -> },
    transition = { store, intent ->
        when (intent) {
            is Wave2ComponentIntent.ToggleFilter -> store.filterSelected.update { !it }
            is Wave2ComponentIntent.RemoveTag -> Unit
            Wave2ComponentIntent.ToggleDualTag -> store.dualSelected.update { !it }
            Wave2ComponentIntent.RemoveDualTag -> Unit
            Wave2ComponentIntent.UndoToast -> {
                store.undoCount.update { it + 1 }
                store.toastVisible.set(false)
            }
            Wave2ComponentIntent.DismissToast -> {
                store.dismissCount.update { it + 1 }
                store.toastVisible.set(false)
            }
            Wave2ComponentIntent.CreateFirstItem,
            Wave2ComponentIntent.CreateRichItem,
            -> store.createdCount.update { it + 1 }
        }
        emptyList()
    },
    titleSignal = { constSignal("Wave 2B Component Test") },
    themeModeSignal = { it.themeMode },
    contractFactory = { Wave2ComponentContract(it) },
    projections = mapOf(
        ProjectionId.Default to { store ->
            val contract = contract as Wave2ComponentContract
            body(store, contract)
        },
    ),
)

class NeonWave2ComponentsTest {

    @Test
    fun tagChipSupportsStaticSelectableRemovableAndCombinedModesAndPassesAudit() {
        val theme = wave2TestTheme()
        val instance = buildWave2Definition(theme) { store, contract ->
            column(id = "chips.demo", gap = Space.Sm) {
                // 1. Static pill badge (no onClick, no onRemove)
                tagChip(
                    id = "chip.static",
                    label = "#recipes".asSignal,
                    count = "5".asSignal,
                    customTone = constSignal("tag-mint"),
                )

                // 2. Selectable sidebar filter chip with reactive count, customTone & dynamicModifier
                tagChip(
                    id = "chip.filter",
                    label = "#weekend".asSignal,
                    count = store.filterCount,
                    customTone = store.filterSelected.map { if (it) "tag-active" else "tag-berry" },
                    selected = store.filterSelected,
                    onClick = contract.toggleWeekend,
                    dynamicModifier = store.filterSelected.map { sel ->
                        if (sel) {
                            StyleModifier.Empty.ringWidth("2px").ringColor(Oklch(0.52, 0.18, 6.0))
                        } else {
                            StyleModifier.Empty
                        }
                    },
                )

                // 3. Removable editor tag pill with reactive removeEnabled
                tagChip(
                    id = "chip.removable",
                    label = "#draft".asSignal,
                    customTone = constSignal("tag-berry"),
                    onRemove = contract.removeDraftTag,
                    removeAccessibleLabel = "Remove #draft tag".asSignal,
                    removeEnabled = store.tagRemovable,
                )

                // 4. Combined selectable + removable pill (no nested buttons!)
                tagChip(
                    id = "chip.dual",
                    label = "#focus".asSignal,
                    count = "2".asSignal,
                    selected = store.dualSelected,
                    onClick = contract.toggleDual,
                    onRemove = contract.removeDual,
                )

                // Bind remaining contract handles so full bijective audit passes
                floatingToast(
                    id = "unused.toast",
                    visible = store.toastVisible,
                    message = store.toastMessage,
                    actionLabel = "Undo".asSignal,
                    actionHandle = contract.undoToast,
                    dismissHandle = contract.dismissToast,
                )
                emptyStateView(
                    id = "unused.empty1",
                    title = "Empty".asSignal,
                    actionHandle = contract.createFirst,
                    actionLabel = "Create".asSignal,
                )
                emptyStateView(
                    id = "unused.empty2",
                    title = "Empty Rich".asSignal,
                    actionHandle = contract.createRich,
                    actionLabel = "Create Rich".asSignal,
                )
            }
        }.instantiate()

        val chronicle = instance.chronicle
        val store = instance.store
        val root = instance.document

        // Audit initial state (0 errors, 0 warnings)
        val initialAudit = SemanticAuditor.audit(root, chronicle, theme)
        assertTrue(initialAudit.passed, "Expected clean audit: ${initialAudit.violations}")
        assertTrue(initialAudit.violations.isEmpty(), "Expected 0 warnings/errors: ${initialAudit.violations}")

        // 1. Verify static pill badge
        val staticNode = findNode(root, "chip.static") as PrimitiveElementNode
        assertEquals("span", staticNode.tag)
        assertEquals("tag-mint", staticNode.staticAttrs["data-blok-custom-tone"])
        assertNull(staticNode.onClick)
        assertNotNull(findNode(root, "chip.static.label"))
        assertNotNull(findNode(root, "chip.static.count"))

        // 2. Verify selectable filter chip
        val filterNode = findNode(root, "chip.filter") as PrimitiveElementNode
        assertEquals("button", filterNode.tag)
        assertEquals(24, filterNode.minTargetPx)
        assertTrue("blok-prim-button-compact" in filterNode.classes)
        assertEquals("false", chronicle.readNow { filterNode.dynamicAttrs["aria-pressed"]?.value })
        assertEquals("#weekend (3)", chronicle.readNow { filterNode.dynamicAttrs["aria-label"]?.value })
        assertEquals(Wave2ComponentIntent.ToggleFilter("weekend"), filterNode.onClick?.invoke())

        // Mutate selected state -> aria-pressed & dynamicModifier update reactively
        val tx = chronicle.transact("select-filter") {
            store.filterSelected.set(true)
            store.filterCount.set("")
        }
        assertTrue(tx is TransactionOutcome.Committed)
        assertEquals("true", chronicle.readNow { filterNode.dynamicAttrs["aria-pressed"]?.value })
        assertEquals("#weekend", chronicle.readNow { filterNode.dynamicAttrs["aria-label"]?.value })
        val selectedCss = ScopedStyleCollector.collectForTree(root, theme, chronicle)
        assertTrue(selectedCss.contains("--blok-ct-tag-active-bg"), "Expected active custom tone CSS: $selectedCss")
        val selectedAudit = SemanticAuditor.audit(root, chronicle, theme)
        assertTrue(selectedAudit.passed && selectedAudit.violations.isEmpty(), "Audit failed: ${selectedAudit.violations}")

        // 3. Verify removable pill
        val removableSurface = findNode(root, "chip.removable") as PrimitiveElementNode
        assertEquals("span", removableSurface.tag)
        val removeBtn = findNode(root, "chip.removable.remove") as PrimitiveElementNode
        assertEquals("button", removeBtn.tag)
        assertEquals(24, removeBtn.minTargetPx)
        assertEquals("Remove #draft tag", removeBtn.staticAttrs["aria-label"])
        assertFalse(chronicle.readNow { removeBtn.disabled?.value == true })
        assertEquals(Wave2ComponentIntent.RemoveTag("draft"), removeBtn.onClick?.invoke())
        assertTrue(findNode(root, "chip.removable.remove.icon") is SvgNode)

        // Toggle removeEnabled -> false disables remove trigger
        chronicle.transact("disable-remove") { store.tagRemovable.set(false) }
        assertTrue(chronicle.readNow { removeBtn.disabled?.value == true })

        // 4. Verify combined selectable + removable chip (outer span, sibling buttons — never nested)
        val dualSurface = findNode(root, "chip.dual") as PrimitiveElementNode
        assertEquals("span", dualSurface.tag)
        val dualSelect = findNode(root, "chip.dual.select") as PrimitiveElementNode
        val dualRemove = findNode(root, "chip.dual.remove") as PrimitiveElementNode
        assertEquals("button", dualSelect.tag)
        assertEquals("button", dualRemove.tag)
        assertEquals(24, dualSelect.minTargetPx)
        assertEquals(24, dualRemove.minTargetPx)
        assertEquals("Remove #focus", dualRemove.staticAttrs["aria-label"])
        assertEquals(Wave2ComponentIntent.ToggleDualTag, dualSelect.onClick?.invoke())
        assertEquals(Wave2ComponentIntent.RemoveDualTag, dualRemove.onClick?.invoke())
    }

    @Test
    fun floatingToastEmitsPoliteLiveRegionFixedOverlayUndoAndDismissAndPassesAudit() {
        val theme = wave2TestTheme()
        val instance = buildWave2Definition(theme) { store, contract ->
            column(id = "toast.demo", gap = Space.Sm) {
                // Keep non-toast handles bound cleanly
                tagChip(id = "t1", label = "#a".asSignal, onClick = contract.toggleWeekend)
                tagChip(id = "t2", label = "#b".asSignal, onRemove = contract.removeDraftTag)
                tagChip(id = "t3", label = "#c".asSignal, onClick = contract.toggleDual, onRemove = contract.removeDual)
                emptyStateView(
                    id = "e1",
                    title = "Empty 1".asSignal,
                    actionHandle = contract.createFirst,
                    actionLabel = "Create 1".asSignal,
                )
                emptyStateView(
                    id = "e2",
                    title = "Empty 2".asSignal,
                    actionHandle = contract.createRich,
                    actionLabel = "Create 2".asSignal,
                )

                floatingToast(
                    id = "app.toast",
                    visible = store.toastVisible,
                    message = store.toastMessage,
                    customTone = constSignal("toast-dark"),
                    actionLabel = "Undo".asSignal,
                    actionHandle = contract.undoToast,
                    showAction = store.toastHasUndo,
                    dismissHandle = contract.dismissToast,
                    dismissAccessibleLabel = "Dismiss toast notification".asSignal,
                    leadingContent = {
                        svg(
                            id = "app.toast.dot",
                            viewBox = "0 0 8 8",
                            accessibleLabel = null,
                            inlineSize = Px(8),
                            blockSize = Px(8),
                        ) {
                            circle(cx = "4", cy = "4", r = "4", fill = "currentColor")
                        }
                    },
                    actionModifier = StyleModifier.Empty.customFg(Oklch(0.89, 0.14, 95.0)),
                )
            }
        }.instantiate()

        val chronicle = instance.chronicle
        val store = instance.store
        val root = instance.document

        // While hidden: live region exists with role="status", toast surface is not in evaluated tree,
        // and bijective contract accounting STILL passes cleanly.
        val hiddenAudit = SemanticAuditor.audit(root, chronicle, theme)
        assertTrue(hiddenAudit.passed && hiddenAudit.violations.isEmpty(), "Hidden audit failed: ${hiddenAudit.violations}")

        val liveRegionNode = findNode(root, "app.toast.live") as PrimitiveElementNode
        assertEquals("status", liveRegionNode.role)
        assertEquals("polite", liveRegionNode.staticAttrs["aria-live"])
        assertEquals("true", liveRegionNode.staticAttrs["aria-atomic"])

        val hiddenTree = SemanticAuditor.evaluateTree(root, chronicle)
        assertNotNull(findEvaluated(hiddenTree, "app.toast.live"))
        assertNull(findEvaluated(hiddenTree, "app.toast"))

        // Show toast with Undo + Dismiss
        chronicle.transact("show-toast") {
            store.toastVisible.set(true)
            store.toastMessage.set("Moved \"Grocery List\" to Trash")
            store.toastHasUndo.set(true)
        }

        val visibleAudit = SemanticAuditor.audit(root, chronicle, theme)
        assertTrue(visibleAudit.passed && visibleAudit.violations.isEmpty(), "Visible audit failed: ${visibleAudit.violations}")

        val visibleTree = SemanticAuditor.evaluateTree(root, chronicle)
        assertNotNull(findEvaluated(visibleTree, "app.toast"))
        assertEquals(
            "Moved \"Grocery List\" to Trash",
            findEvaluated(visibleTree, "app.toast.message")?.label,
        )
        assertNotNull(findEvaluated(visibleTree, "app.toast.action"))
        assertNotNull(findEvaluated(visibleTree, "app.toast.dismiss"))

        // Verify fixed positioning & custom tone on toast surface
        val toastSurface = findNode(root, "app.toast") as PrimitiveElementNode
        assertEquals(CssPosition.Fixed, toastSurface.modifier.baseOverride.position)
        assertEquals("1.25rem", toastSurface.modifier.baseOverride.insetBlockEnd)
        assertEquals("1.25rem", toastSurface.modifier.baseOverride.insetInlineEnd)
        assertEquals(60, toastSurface.modifier.baseOverride.zIndex)
        assertEquals("toast-dark", toastSurface.staticAttrs["data-blok-custom-tone"])

        val scopedCss = ScopedStyleCollector.collectForTree(root, theme, chronicle)
        assertTrue(scopedCss.contains("position: fixed"), "Expected fixed positioning CSS: $scopedCss")
        assertTrue(scopedCss.contains("inset-block-end: 1.25rem"), "Expected bottom inset CSS: $scopedCss")
        assertTrue(scopedCss.contains("inset-inline-end: 1.25rem"), "Expected right inset CSS: $scopedCss")

        // Verify Undo & Dismiss actions dispatch contract intents
        val actionBtn = findNode(root, "app.toast.action") as PrimitiveElementNode
        val dismissBtn = findNode(root, "app.toast.dismiss") as PrimitiveElementNode
        assertEquals(24, actionBtn.minTargetPx)
        assertEquals(24, dismissBtn.minTargetPx)
        assertEquals("Dismiss toast notification", dismissBtn.staticAttrs["aria-label"])
        assertEquals(Wave2ComponentIntent.UndoToast, actionBtn.onClick?.invoke())
        assertEquals(Wave2ComponentIntent.DismissToast, dismissBtn.onClick?.invoke())

        // Hide Undo action via showAction while toast stays visible
        chronicle.transact("hide-undo") { store.toastHasUndo.set(false) }
        val noUndoTree = SemanticAuditor.evaluateTree(root, chronicle)
        assertNotNull(findEvaluated(noUndoTree, "app.toast"))
        assertNull(findEvaluated(noUndoTree, "app.toast.action"))
        assertNotNull(findEvaluated(noUndoTree, "app.toast.dismiss"))
        val noUndoAudit = SemanticAuditor.audit(root, chronicle, theme)
        assertTrue(noUndoAudit.passed && noUndoAudit.violations.isEmpty(), "No-undo audit failed: ${noUndoAudit.violations}")

        // Also audit under Dark mode
        chronicle.transact("dark-mode") { store.themeMode.set(ThemeMode.Dark) }
        val darkAudit = SemanticAuditor.audit(root, chronicle, theme)
        assertTrue(darkAudit.passed && darkAudit.violations.isEmpty(), "Dark audit failed: ${darkAudit.violations}")

        // Verify standalone default-tone (SurfaceTone.Elevated) message-only floatingToast with custom inset override
        val standaloneChronicle = Chronicle()
        val standaloneScope = TopologyScope(id = "doc.toast.standalone", theme = ThemeSpec.synthesize())
        standaloneScope.floatingToast(
            id = "simple.toast",
            visible = constSignal(true),
            message = "Saved changes".asSignal,
            modifier = StyleModifier.Empty.insetBlockEnd("2rem").zIndex(80),
        )
        val standaloneDoc = standaloneScope.buildDocument()
        val standaloneAudit = SemanticAuditor.audit(standaloneDoc, standaloneChronicle, ThemeSpec.synthesize())
        assertTrue(standaloneAudit.passed && standaloneAudit.violations.isEmpty(), "Standalone toast audit failed: ${standaloneAudit.violations}")
        val simpleSurface = findNode(standaloneDoc, "simple.toast") as PrimitiveElementNode
        assertEquals("2rem", simpleSurface.modifier.baseOverride.insetBlockEnd)
        assertEquals(80, simpleSurface.modifier.baseOverride.zIndex)
        assertNull(findNode(standaloneDoc, "simple.toast.action"))
        assertNull(findNode(standaloneDoc, "simple.toast.dismiss"))
    }

    @Test
    fun emptyStateViewSupportsPlainRichAndInformationalVariantsAndPassesAudit() {
        val theme = wave2TestTheme()
        val instance = buildWave2Definition(theme) { store, contract ->
            column(id = "empty.demo", gap = Space.Md) {
                // Keep other handles bound cleanly
                tagChip(id = "e.t1", label = "#a".asSignal, onClick = contract.toggleWeekend)
                tagChip(id = "e.t2", label = "#b".asSignal, onRemove = contract.removeDraftTag)
                tagChip(id = "e.t3", label = "#c".asSignal, onClick = contract.toggleDual, onRemove = contract.removeDual)
                floatingToast(
                    id = "e.toast",
                    visible = store.toastVisible,
                    message = store.toastMessage,
                    actionLabel = "Undo".asSignal,
                    actionHandle = contract.undoToast,
                    dismissHandle = contract.dismissToast,
                )

                // 1. Frameless centered empty state (default paragraph title + reactive subtitle + plain CTA)
                emptyStateView(
                    id = "list.empty",
                    title = "No notes match this filter".asSignal,
                    subtitle = store.emptySubtitle,
                    illustration = {
                        svg(
                            id = "list.empty.art",
                            viewBox = "0 0 48 48",
                            accessibleLabel = null,
                            inlineSize = Px(48),
                            blockSize = Px(48),
                        ) {
                            circle(cx = "24", cy = "24", r = "20", fill = "var(--blok-surface-2)")
                        }
                    },
                    actionHandle = contract.createFirst,
                    actionLabel = "New Note".asSignal,
                )

                // 2. Editor empty state with headingLevel = 2 and richButton CTA
                emptyStateView(
                    id = "editor.empty",
                    title = "Select a note".asSignal,
                    subtitle = "Pick a note from the list or start a fresh one.".asSignal,
                    headingLevel = 2,
                    actionHandle = contract.createRich,
                    actionLabel = "Create a new pastel note".asSignal,
                    actionVariant = ButtonVariant.Primary.asSignal,
                    actionModifier = StyleModifier.Empty.radius(RadiusScale.Pill),
                    actionContent = {
                        row(id = "editor.empty.cta.row", gap = Space.Xs, align = FlexAlign.Center) {
                            svg(
                                id = "editor.empty.cta.plus",
                                viewBox = "0 0 16 16",
                                accessibleLabel = null,
                                inlineSize = Px(14),
                                blockSize = Px(14),
                            ) {
                                path(d = "M 8 3 L 8 13 M 3 8 L 13 8", stroke = "currentColor", strokeWidth = "2")
                            }
                            text(
                                id = "editor.empty.cta.label",
                                content = "New Note".asSignal,
                                tone = TextTone.Primary,
                                emphasis = TextEmphasis.Label,
                                tag = "span",
                            )
                        }
                    },
                )

                // 3. Informational empty state without CTA or subtitle
                emptyStateView(
                    id = "trash.empty",
                    title = "Trash is empty".asSignal,
                )
            }
        }.instantiate()

        val chronicle = instance.chronicle
        val store = instance.store
        val root = instance.document

        val audit = SemanticAuditor.audit(root, chronicle, theme)
        assertTrue(audit.passed && audit.violations.isEmpty(), "EmptyStateView audit failed: ${audit.violations}")

        // 1. Plain emptyStateView
        val listTitle = findNode(root, "list.empty.title") as PrimitiveElementNode
        assertEquals("p", listTitle.tag)
        assertNotNull(findNode(root, "list.empty.art"))
        val listAction = findNode(root, "list.empty.action") as PrimitiveElementNode
        assertEquals("button", listAction.tag)
        assertEquals(Wave2ComponentIntent.CreateFirstItem, listAction.onClick?.invoke())

        // Reactive subtitle toggles off cleanly when blank
        val evalWithSub = SemanticAuditor.evaluateTree(root, chronicle)
        assertEquals(
            "Start by creating your first pastel note.",
            findEvaluated(evalWithSub, "list.empty.subtitle")?.label,
        )
        chronicle.transact("clear-subtitle") { store.emptySubtitle.set("") }
        val evalNoSub = SemanticAuditor.evaluateTree(root, chronicle)
        assertNull(findEvaluated(evalNoSub, "list.empty.subtitle"))

        // 2. Heading + richButton emptyStateView
        val editorTitle = findNode(root, "editor.empty.title") as PrimitiveElementNode
        assertEquals("h2", editorTitle.tag)
        val editorAction = findNode(root, "editor.empty.action") as PrimitiveElementNode
        assertEquals("button", editorAction.tag)
        assertEquals("Create a new pastel note", editorAction.staticAttrs["aria-label"])
        assertEquals(Wave2ComponentIntent.CreateRichItem, editorAction.onClick?.invoke())
        assertNotNull(findNode(root, "editor.empty.cta.plus"))

        // 3. Informational emptyStateView
        assertNotNull(findNode(root, "trash.empty.title"))
        assertNull(findNode(root, "trash.empty.subtitle"))
        assertNull(findNode(root, "trash.empty.action"))
    }

    @Test
    fun tagChipInsideKeyedProducesIdenticalNodeStructureForConstSsrAndReactiveHydrationSignals() {
        data class SidebarTagEntry(val key: String, val count: Int)
        class TagEntryContract(val key: String) : BlokContract() {
            val toggle = action("sidebar-tag.$key.toggle") { Wave2ComponentIntent.ToggleFilter(key) }
        }

        fun describeShape(node: SemanticNode): String = when (node) {
            is DocumentRootNode -> "Doc(${node.children.joinToString(",") { describeShape(it) }})"
            is PrimitiveElementNode ->
                "Elem:${node.id.value}<${node.tag}>[${node.children.joinToString(",") { describeShape(it) }}]"
            is ConditionalNode ->
                "Cond:${node.id.value}(flat=${node.flat})[${node.content.joinToString(",") { describeShape(it) }}]"
            is SvgNode -> "Svg:${node.id.value}"
            else -> node::class.simpleName ?: "Other"
        }

        val chronicle = Chronicle()
        val theme = wave2TestTheme()
        val tagsCell = chronicle.cell("tags", listOf(SidebarTagEntry("weekend", 3)))
        val selectedTagCell = chronicle.cell<String?>("selectedTag", null)
        val itemContract = TagEntryContract("weekend")

        // Build a KeyedListNode using tagChip with itemSignal-derived label & count
        val scope = TopologyScope(id = "doc.keyed.tagchip", theme = theme)
        val listHandle = ListHandle(
            id = dev.blok.contract.HandleId("sidebar.tags"),
            items = tagsCell,
            keyOf = { it.key },
            itemContract = { key, _ -> TagEntryContract(key) },
            description = "Sidebar tag filters",
        )
        scope.keyed(
            id = "sidebar.tags.list",
            handle = listHandle,
            layout = LayoutKind.Row,
        ) { key, itemSignal, contract ->
            tagChip(
                id = "tag.$key",
                label = itemSignal.map { "#${it.key}" },
                count = itemSignal.map { it.count.toString() },
                customTone = constSignal("tag-berry"),
                selected = selectedTagCell.map { it == key },
                onClick = contract.toggle,
            )
        }

        val doc = scope.buildDocument()
        @Suppress("UNCHECKED_CAST")
        val keyedNode = findNode(doc, "sidebar.tags.list") as KeyedListNode<SidebarTagEntry>

        // SSR renders keyed items with constSignal(item) -> count.isConstant == true
        val ssrItemNode = keyedNode.renderItem("weekend", constSignal(SidebarTagEntry("weekend", 3)))
        // Hydration renders keyed items with a reactive Signal -> count.isConstant == false
        val reactiveItemCell = chronicle.cell("hydrated.item", SidebarTagEntry("weekend", 3))
        val hydratedItemNode = keyedNode.renderItem("weekend", reactiveItemCell)

        assertEquals(
            describeShape(ssrItemNode),
            describeShape(hydratedItemNode),
            "SSR (constSignal) and hydrated (reactive Signal) tagChip inside keyed must produce identical node structure",
        )
        // Confirm the count wrapper is explicitly a flat ConditionalNode in both paths
        val countShow = findNode(ssrItemNode, "tag.weekend.count.show") as? ConditionalNode
        assertNotNull(countShow, "Expected flat ConditionalNode for tagChip count in SSR tree")
        assertTrue(countShow.flat)

        // Also verify emptyStateView produces identical structure for constant vs reactive subtitle
        val staticEmptyScope = TopologyScope(id = "doc.empty.static", theme = theme)
        staticEmptyScope.emptyStateView(
            id = "empty.cmp",
            title = "Nothing here".asSignal,
            subtitle = constSignal("Add an item."),
        )
        val reactiveSubCell = chronicle.cell("empty.sub", "Add an item.")
        val reactiveEmptyScope = TopologyScope(id = "doc.empty.reactive", theme = theme)
        reactiveEmptyScope.emptyStateView(
            id = "empty.cmp",
            title = "Nothing here".asSignal,
            subtitle = reactiveSubCell,
        )
        assertEquals(
            describeShape(staticEmptyScope.buildDocument()),
            describeShape(reactiveEmptyScope.buildDocument()),
            "Constant and reactive subtitle in emptyStateView must produce identical node structure",
        )
        assertNotNull(itemContract.toggle)
    }

    @Test
    fun wave2ComponentsRejectInvalidConfigurationEagerly() {
        val theme = wave2TestTheme()

        fun buildWith(block: TopologyScope.(Wave2ComponentStore, Wave2ComponentContract) -> Unit) {
            buildWave2Definition(theme, block).instantiate()
        }

        // tagChip validations
        assertFailsWith<IllegalArgumentException> {
            buildWith { _, _ -> tagChip(id = " ", label = "#ok".asSignal) }
        }
        assertFailsWith<IllegalArgumentException> {
            buildWith { _, _ -> tagChip(id = "chip", label = "   ".asSignal) }
        }
        assertFailsWith<IllegalArgumentException> {
            buildWith { _, c ->
                tagChip(
                    id = "chip",
                    label = "#tag".asSignal,
                    onRemove = c.removeDraftTag,
                    removeAccessibleLabel = "".asSignal,
                )
            }
        }

        // floatingToast validations
        assertFailsWith<IllegalArgumentException> {
            buildWith { s, _ ->
                floatingToast(id = "", visible = s.toastVisible, message = s.toastMessage)
            }
        }
        assertFailsWith<IllegalArgumentException> {
            buildWith { s, c ->
                floatingToast(
                    id = "toast",
                    visible = s.toastVisible,
                    message = s.toastMessage,
                    actionHandle = c.undoToast,
                    actionLabel = null,
                )
            }
        }
        assertFailsWith<IllegalArgumentException> {
            buildWith { s, c ->
                floatingToast(
                    id = "toast",
                    visible = s.toastVisible,
                    message = s.toastMessage,
                    dismissHandle = c.dismissToast,
                    dismissAccessibleLabel = " ".asSignal,
                )
            }
        }

        // emptyStateView validations
        assertFailsWith<IllegalArgumentException> {
            buildWith { _, _ -> emptyStateView(id = "", title = "Empty".asSignal) }
        }
        assertFailsWith<IllegalArgumentException> {
            buildWith { _, _ -> emptyStateView(id = "empty", title = " ".asSignal) }
        }
        assertFailsWith<IllegalArgumentException> {
            buildWith { _, _ -> emptyStateView(id = "empty", title = "Empty".asSignal, headingLevel = 7) }
        }
        assertFailsWith<IllegalArgumentException> {
            buildWith { _, c ->
                emptyStateView(
                    id = "empty",
                    title = "Empty".asSignal,
                    actionHandle = c.createFirst,
                    actionLabel = null,
                )
            }
        }
    }
}
