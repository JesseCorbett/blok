@file:OptIn(BlokInternal::class)

package dev.blok

import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.NodeId
import dev.blok.chronicle.constSignal
import dev.blok.chronicle.map
import dev.blok.contract.ActionHandle
import dev.blok.contract.BlokContract
import dev.blok.contract.HandleId
import dev.blok.contract.TextFieldHandle
import dev.blok.spec.AutoIntentCodec
import dev.blok.spec.BlokDefinition
import dev.blok.spec.IntentDescriptor
import dev.blok.spec.SemanticAuditor
import dev.blok.spec.mountSubBlok
import dev.blok.style.Breakpoint
import dev.blok.style.CssBorderStyle
import dev.blok.style.CssDisplay
import dev.blok.style.CssPosition
import dev.blok.style.CssSynthesizer
import dev.blok.style.CssTextDecoration
import dev.blok.style.CssTextTransform
import dev.blok.style.CustomToneSpec
import dev.blok.style.Oklch
import dev.blok.style.ScopedStyleCollector
import dev.blok.style.ShadowToken
import dev.blok.style.StyleModifier
import dev.blok.style.ThemeMode
import dev.blok.style.ThemeSpec
import dev.blok.style.applyTo
import dev.blok.style.contextForCustomTone
import dev.blok.topology.ConditionalNode
import dev.blok.topology.KeyedListNode
import dev.blok.topology.LayoutKind
import dev.blok.topology.PrimitiveElementNode
import dev.blok.topology.TopologyScope
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

@Serializable
private sealed interface Wave1Intent {
    @Serializable
    data object CreateNote : Wave1Intent

    @Serializable
    data object SelectCard : Wave1Intent

    @Serializable
    data class SetDraft(val value: String) : Wave1Intent

    @Serializable
    data object SubmitInline : Wave1Intent
}

private class Wave1Store(chronicle: Chronicle) {
    val title = chronicle.cell("w1.title", "Mochi Notes", label = "Title")
    val themeMode = chronicle.cell("w1.theme", ThemeMode.Light, label = "Theme")
    val draft = chronicle.cell("w1.draft", "", label = "Draft")
    val selected = chronicle.cell("w1.selected", false, label = "Selected")
    val createdCount = chronicle.cell("w1.created", 0, label = "CreatedCount")
}

private class SharedCtaContract(store: Wave1Store, allowMulti: Boolean) : BlokContract() {
    val createNote: ActionHandle<Wave1Intent> = action(
        id = "act.createNote",
        allowMultipleBindings = allowMulti,
        description = "Create a new note from any CTA",
    ) { Wave1Intent.CreateNote }

    val selectCard: ActionHandle<Wave1Intent> = action("act.selectCard") { Wave1Intent.SelectCard }

    val draftInput: TextFieldHandle<Wave1Intent> = textField(
        id = "field.draft",
        value = store.draft,
    ) { Wave1Intent.SetDraft(it) }

    val submitInline: ActionHandle<Wave1Intent> = action("act.submitInline") { Wave1Intent.SubmitInline }
}

class NeonWave1CoreTest {

    @Test
    fun actionHandleAllowMultipleBindingsEnforcesStrictDefaultAndPermitsExplicitSharedCtas() {
        val chronicle = Chronicle()
        val store = Wave1Store(chronicle)
        val theme = ThemeSpec.synthesize()

        fun buildWith(allowMulti: Boolean) = TopologyScope(
            id = "doc.multi",
            theme = theme,
            contract = SharedCtaContract(store, allowMulti = allowMulti),
        ).apply {
            val c = contract as SharedCtaContract
            listOf("cta.sidebar" to "New Note", "cta.mobile" to "Create Note Mobile", "cta.empty" to "Start First Note").forEach { (btnId, label) ->
                addNode(
                    PrimitiveElementNode(
                        id = NodeId(btnId),
                        tag = "button",
                        staticAttrs = mapOf("type" to "button"),
                        text = constSignal(label),
                        boundHandleId = c.createNote.id,
                        interactive = true,
                        onClick = { c.createNote.intent() },
                    ),
                )
                recordBoundHandle(c.createNote.id, NodeId(btnId))
            }
            addNode(
                PrimitiveElementNode(
                    id = NodeId("card.1"),
                    tag = "article",
                    role = "button",
                    staticAttrs = mapOf("tabindex" to "0"),
                    accessibleLabel = "Open sample note",
                    boundHandleId = c.selectCard.id,
                    interactive = true,
                    ignoreNestedInteractiveClicks = true,
                    activateOnEnterOrSpace = true,
                    onClick = { c.selectCard.intent() },
                ),
            )
            recordBoundHandle(c.selectCard.id, NodeId("card.1"))
            addNode(
                PrimitiveElementNode(
                    id = NodeId("input.draft"),
                    tag = "input",
                    staticAttrs = mapOf("type" to "text"),
                    inputValue = c.draftInput.value,
                    accessibleLabel = "Quick add item",
                    boundHandleId = c.draftInput.id,
                    secondaryBoundHandleIds = listOf(c.submitInline.id),
                    interactive = true,
                    onInput = { c.draftInput.onInput(it) },
                    onEnter = { c.submitInline.intent() },
                ),
            )
            recordBoundHandle(c.draftInput.id, NodeId("input.draft"))
            recordBoundHandle(c.submitInline.id, NodeId("input.draft"))
        }.buildDocument()

        val strictReport = SemanticAuditor.audit(buildWith(allowMulti = false), chronicle, theme)
        assertFalse(strictReport.passed)
        assertTrue(strictReport.violations.any { it.ruleId == "contract.duplicate" && it.nodeId == "act.createNote" })

        val sharedReport = SemanticAuditor.audit(buildWith(allowMulti = true), chronicle, theme)
        assertTrue(sharedReport.passed, "Expected shared CTA audit to pass, got: ${sharedReport.violations}")
        assertTrue(sharedReport.violations.none { it.ruleId == "contract.duplicate" })
    }

    @Test
    fun customToneSpecSynthesizesCssVariablesAuditsContrastAndSupportsGradients() {
        val butterBg = Oklch(0.97, 0.045, 95.0)
        val butterEnd = Oklch(0.995, 0.008, 95.0)
        val cocoaInk = Oklch(0.24, 0.03, 45.0)
        val butterBorder = Oklch(0.84, 0.09, 90.0)
        val butterAccent = Oklch(0.72, 0.14, 85.0)

        val darkToastBg = Oklch(0.25, 0.025, 35.0)
        val darkToastFg = Oklch(0.97, 0.01, 60.0)
        val darkToastBorder = Oklch(0.38, 0.04, 35.0)
        val darkToastAccent = Oklch(0.82, 0.12, 355.0)

        val theme = ThemeSpec.synthesize(
            name = "Mochi Pastel",
            customTones = mapOf(
                "butter" to CustomToneSpec(
                    bg = butterBg,
                    fg = cocoaInk,
                    border = butterBorder,
                    accent = butterAccent,
                    bgGradientEnd = butterEnd,
                    gradientAngleDeg = 180,
                ),
                "toast-dark" to CustomToneSpec(
                    bg = darkToastBg,
                    fg = darkToastFg,
                    border = darkToastBorder,
                    accent = darkToastAccent,
                ),
            ),
        )

        val checks = theme.auditAllTokenContrasts()
        assertTrue(checks.any { it.pairName == "customTone.butter.fg/bg" && it.passed })
        assertTrue(checks.any { it.pairName == "customTone.butter.fg/bgGradientEnd" && it.passed })
        assertTrue(checks.any { it.pairName == "customTone.toast-dark.fg/bg" && it.passed })
        assertTrue(checks.all { it.passed }, "Expected all theme contrasts to pass: ${checks.filterNot { it.passed }}")

        val ctx = theme.contextForCustomTone("butter")
        assertEquals(butterBg, ctx.background)
        assertEquals(cocoaInk, ctx.foreground)
        assertEquals(butterAccent, ctx.accent)
        assertFailsWith<IllegalArgumentException> { theme.contextForCustomTone("missing") }

        val css = CssSynthesizer.synthesize(theme)
        assertTrue(css.contains("--blok-ct-butter-bg:"))
        assertTrue(css.contains("--blok-ct-butter-fg:"))
        assertTrue(css.contains("--blok-ct-butter-border:"))
        assertTrue(css.contains("--blok-ct-butter-accent:"))
        assertTrue(css.contains("--blok-ct-butter-bg-end:"))
        assertTrue(css.contains("--blok-ct-butter-bg-image: linear-gradient(180deg,"))
        assertTrue(css.contains("[data-blok-custom-tone=\"butter\"]"))
        assertTrue(css.contains("[data-blok-custom-tone=\"toast-dark\"]"))
        assertTrue(css.contains(".blok-root"))
        assertTrue(css.contains(".blok-contents"))
        assertTrue(css.contains(".blok-cols-grid"))
        assertTrue(css.contains("--blok-dialog-max-inline"))
        assertTrue(css.contains(".blok-prim-button-compact"))
        assertTrue(css.contains(".blok-prim-input-unstyled"))
        assertTrue(css.contains(".blok-prim-textarea-uncapped"))
        assertTrue(css.contains(".blok-prim-checkbox-strikethrough"))
        assertTrue(css.contains(".blok-prim-swatch"))
        assertTrue(css.contains(".blok-prim-progress-track"))

        // Low-contrast custom tone must fail contrast audit
        val badTheme = ThemeSpec.synthesize(
            name = "LowContrastCustom",
            customTones = mapOf(
                "washed" to CustomToneSpec(
                    bg = Oklch(0.95, 0.02, 90.0),
                    fg = Oklch(0.86, 0.02, 90.0),
                    border = Oklch(0.85, 0.02, 90.0),
                    accent = Oklch(0.75, 0.05, 90.0),
                ),
            ),
        )
        val badChecks = badTheme.auditAllTokenContrasts()
        assertTrue(badChecks.any { it.pairName == "customTone.washed.fg/bg" && !it.passed })

        // Invalid CSS ident key rejected
        assertFailsWith<IllegalArgumentException> {
            ThemeSpec.synthesize(
                customTones = mapOf(
                    "bad tone!" to CustomToneSpec(butterBg, cocoaInk, butterBorder, butterAccent),
                ),
            )
        }
    }

    @Test
    fun expandedStyleModifierCompilesLogicalPropertiesRejectsRawViewportUnitsAndRoundTripsJson() {
        val pinkStart = Oklch(0.74, 0.16, 3.0)
        val pinkEnd = Oklch(0.66, 0.19, 8.0)
        val ringCol = Oklch(0.68, 0.18, 5.0)
        val stripeCol = Oklch(0.72, 0.15, 85.0)

        val mod = StyleModifier.Empty
            .customTone("butter")
            .inlineSize("262px")
            .minInlineSize("240px")
            .maxInlineSize("820px")
            .blockSize("100dvh")
            .minBlockSize("0")
            .maxBlockSize("100dvh")
            .flex("1 1 auto")
            .flexGrow(1)
            .flexShrink(0)
            .flexWrap(true)
            .alignSelf("stretch")
            .marginInlineStart("auto")
            .marginInline("auto")
            .overflowClip(true)
            .overflowBlockAuto(true)
            .position(CssPosition.Sticky)
            .insetBlockStart("0")
            .insetInlineEnd("1rem")
            .zIndex(20)
            .display(CssDisplay.Flex)
            .order(2)
            .borderStyle(CssBorderStyle.Dashed)
            .borderWidth("1.5px")
            .borderInlineStartWidth("4px")
            .borderInlineStartColor(stripeCol)
            .borderInlineEndWidth("1px")
            .borderBlockEndWidth("1px")
            .ringWidth("2.5px")
            .ringColor(ringCol)
            .shadow(ShadowToken.Md)
            .backdropBlur("6px")
            .fontSize("1.72rem")
            .fontWeight(800)
            .letterSpacing("0.08em")
            .textTransform(CssTextTransform.Uppercase)
            .textDecoration(CssTextDecoration.LineThrough)
            .lineClamp(2)
            .linearGradient(pinkStart, pinkEnd, 135)
            .belowBreakpoint(Breakpoint.Md) {
                position = CssPosition.Fixed
                insetBlockStart = "0"
                insetBlockEnd = "0"
                insetInlineStart = "0"
                zIndex = 30
                display = CssDisplay.Contents
                order = 1
            }

        assertFalse(mod.isEmpty)
        assertTrue(mod.hasScopedRules)

        // JSON serialization round-trip
        val json = Json { encodeDefaults = true }
        val roundTripped = json.decodeFromString(
            StyleModifier.serializer(),
            json.encodeToString(StyleModifier.serializer(), mod),
        )
        assertEquals(mod, roundTripped)

        // applyTo emits data-blok-custom-tone and data-blok-s
        val attrs = linkedMapOf<String, String>()
        val styles = linkedMapOf<String, String>()
        mod.applyTo(attrs, styles)
        assertEquals("butter", attrs["data-blok-custom-tone"])
        assertEquals("b_${ScopedStyleCollector.styleScopeHash(mod)}", attrs["data-blok-s"])

        // Compile CSS and check logical properties & guardrails
        val compiled = ScopedStyleCollector.compileModifier(mod, ThemeSpec.synthesize())
        assertTrue(compiled.contains("inline-size: 262px !important;"))
        assertTrue(compiled.contains("block-size: 100dvh !important;"))
        assertTrue(compiled.contains("overflow: clip !important;"))
        assertTrue(compiled.contains("overflow-block: auto !important;"))
        assertTrue(compiled.contains("border-style: dashed !important;"))
        assertTrue(compiled.contains("border-inline-start-width: 4px !important;"))
        assertTrue(compiled.contains("border-inline-end-width: 1px !important;"))
        assertTrue(compiled.contains("border-block-end-width: 1px !important;"))
        assertTrue(compiled.contains("box-shadow: 0 0 0 2.5px "))
        assertTrue(compiled.contains("var(--blok-shadow-md) !important;"))
        assertTrue(compiled.contains("backdrop-filter: blur(6px) !important;"))
        assertTrue(compiled.contains("font-size: 1.72rem !important;"))
        assertTrue(compiled.contains("font-weight: 800 !important;"))
        assertTrue(compiled.contains("letter-spacing: 0.08em !important;"))
        assertTrue(compiled.contains("text-transform: uppercase !important;"))
        assertTrue(compiled.contains("text-decoration: line-through !important;"))
        assertTrue(compiled.contains("-webkit-line-clamp: 2 !important;"))
        assertTrue(compiled.contains("background-image: linear-gradient(135deg,"))
        assertTrue(compiled.contains("position: fixed !important;"))
        assertTrue(compiled.contains("display: contents !important;"))
        assertFalse(compiled.contains("overflow: hidden"))
        val rawViewportRegex = Regex("(?<![a-zA-Z])(vw|vh)(?![a-zA-Z])", RegexOption.IGNORE_CASE)
        assertFalse(rawViewportRegex.containsMatchIn(compiled))

        // Validation guards reject raw vw/vh and CSS injection
        assertFailsWith<IllegalArgumentException> { StyleModifier.Empty.blockSize("100vh") }
        assertFailsWith<IllegalArgumentException> { StyleModifier.Empty.inlineSize("50vw") }
        assertFailsWith<IllegalArgumentException> { StyleModifier.Empty.inlineSize("200px; color: red") }
        assertFailsWith<IllegalArgumentException> { StyleModifier.Empty.lineClamp(0) }
        assertFailsWith<IllegalArgumentException> { StyleModifier.Empty.fontWeight(50) }
        assertFailsWith<IllegalArgumentException> { LayoutKind.Columns(0) }

        // Composition merges baseOverride cleanly
        val merged = StyleModifier.Empty.inlineSize("262px").fontWeight(600) then
            StyleModifier.Empty.fontWeight(800).zIndex(40)
        assertEquals("262px", merged.baseOverride.inlineSize)
        assertEquals(800, merged.baseOverride.fontWeight)
        assertEquals(40, merged.baseOverride.zIndex)
    }

    @Test
    fun fullBleedShellCompactTargetProgressBarAndDynamicModifierAuditCleanly() {
        val theme = ThemeSpec.synthesize()
        val def = BlokDefinition<Wave1Store, Wave1Intent, Unit>(
            id = "mochi.fullbleed",
            description = "Full-bleed multi-pane test",
            theme = theme,
            intentCodec = AutoIntentCodec(Wave1Intent.serializer()),
            createStore = { Wave1Store(it) },
            intentDescriptors = listOf(
                IntentDescriptor("CreateNote", "Create note") { listOf(Wave1Intent.CreateNote) },
                IntentDescriptor("SelectCard", "Select card") { listOf(Wave1Intent.SelectCard) },
                IntentDescriptor("SetDraft", "Set draft") { listOf(Wave1Intent.SetDraft("hi")) },
                IntentDescriptor("SubmitInline", "Submit inline") { listOf(Wave1Intent.SubmitInline) },
            ),
            registerInvariants = { _, _ -> },
            transition = { store, intent ->
                when (intent) {
                    Wave1Intent.CreateNote -> store.createdCount.update { it + 1 }
                    Wave1Intent.SelectCard -> store.selected.update { !it }
                    is Wave1Intent.SetDraft -> store.draft.set(intent.value)
                    Wave1Intent.SubmitInline -> store.draft.set("")
                }
                emptyList()
            },
            titleSignal = { it.title },
            themeModeSignal = { it.themeMode },
            fullBleedShell = true,
            buildTopology = { store ->
                val dynamicCardMod = store.selected.map("card.mod") { isSel ->
                    if (isSel) StyleModifier.Empty.ringWidth("2.5px").ringColor(Oklch(0.68, 0.18, 5.0))
                    else StyleModifier.Empty
                }
                addNode(
                    PrimitiveElementNode(
                        id = NodeId("shell.aside"),
                        tag = "aside",
                        children = listOf(
                            PrimitiveElementNode(id = NodeId("brand.h1"), tag = "h1", text = constSignal("Mochi Notes")),
                        ),
                    ),
                )
                addNode(
                    PrimitiveElementNode(
                        id = NodeId("shell.main"),
                        tag = "main",
                        dynamicModifier = dynamicCardMod,
                        children = listOf(
                            PrimitiveElementNode(id = NodeId("sec.h2"), tag = "h2", text = constSignal("Editor")),
                            PrimitiveElementNode(
                                id = NodeId("btn.compact"),
                                tag = "button",
                                staticAttrs = mapOf("type" to "button"),
                                classes = listOf("blok-prim-button", "blok-prim-button-compact"),
                                accessibleLabel = "Pin note",
                                interactive = true,
                                minTargetPx = 24,
                                onClick = { Wave1Intent.SelectCard },
                            ),
                            PrimitiveElementNode(
                                id = NodeId("progress.checklist"),
                                tag = "div",
                                role = "progressbar",
                                classes = listOf("blok-prim-progress-track"),
                                staticAttrs = mapOf(
                                    "aria-valuemin" to "0",
                                    "aria-valuemax" to "4",
                                    "aria-valuenow" to "2",
                                    "aria-label" to "Checklist progress",
                                ),
                            ),
                        ),
                    ),
                )
                whenTrue("cond.flat", store.selected, flat = true) {
                    addNode(PrimitiveElementNode(id = NodeId("cond.child"), tag = "span", text = constSignal("Selected")))
                }
                keyedList(
                    id = "notes.grid",
                    items = constSignal(listOf("n1", "n2")),
                    keyOf = { it },
                    layout = LayoutKind.Columns(2),
                    suppressEmptyText = true,
                ) { key, _ ->
                    addNode(PrimitiveElementNode(id = NodeId("note.$key"), tag = "article", text = constSignal(key)))
                }
            },
        )

        val instance = def.instantiate()
        assertTrue(instance.root.fullBleedShell)
        assertTrue((instance.root.children[2] as ConditionalNode).flat)
        val listNode = instance.root.children[3] as KeyedListNode<*>
        assertEquals(LayoutKind.Columns(2), listNode.layout)
        assertTrue(listNode.suppressEmptyText)

        val report = SemanticAuditor.audit(instance.root, instance.chronicle, theme)
        assertTrue(report.passed, "Expected full-bleed audit to pass, got: ${report.violations}")

        val evalTree = SemanticAuditor.evaluateTree(instance.root, instance.chronicle, theme.targetDensity)
        val mainEval = evalTree.children[1]
        assertEquals(24, mainEval.children[1].minTargetPx)
        assertEquals("2", mainEval.children[2].valueText)

        // Dynamic modifier rules collected when selected flips to true
        val cssBefore = ScopedStyleCollector.collectForTree(instance.root, theme, instance.chronicle)
        assertEquals("", cssBefore)
        instance.dispatch(Wave1Intent.SelectCard)
        val cssAfter = ScopedStyleCollector.collectForTree(instance.root, theme, instance.chronicle)
        assertTrue(cssAfter.contains("box-shadow: 0 0 0 2.5px"))

        // Sub-24px minTargetPx must fail visual.target-size
        val tooSmallDoc = TopologyScope(id = "doc.small", theme = theme).apply {
            addNode(
                PrimitiveElementNode(
                    id = NodeId("btn.tiny"),
                    tag = "button",
                    accessibleLabel = "Tiny",
                    interactive = true,
                    minTargetPx = 19,
                    onClick = { Wave1Intent.SelectCard },
                ),
            )
        }.buildDocument()
        val smallReport = SemanticAuditor.audit(tooSmallDoc, instance.chronicle, theme)
        assertFalse(smallReport.passed)
        assertTrue(smallReport.violations.any { it.ruleId == "visual.target-size" && it.nodeId == "btn.tiny" })
    }

    @Test
    fun mountSubBlokLiftsOnEnterCallbacks() {
        val chronicle = Chronicle()
        val scope = TopologyScope(id = "doc.sub", theme = ThemeSpec.synthesize())
        scope.mountSubBlok(
            chronicle = chronicle,
            namespace = "child",
            childStore = Unit,
            liftIntent = { _: String -> Wave1Intent.SubmitInline },
        ) {
            addNode(
                PrimitiveElementNode(
                    id = NodeId("child.input"),
                    tag = "input",
                    accessibleLabel = "Add tag",
                    onEnter = { "raw-child-intent" },
                ),
            )
        }
        val doc = scope.buildDocument()
        val liftedInput = doc.children.single() as PrimitiveElementNode
        assertEquals(Wave1Intent.SubmitInline, liftedInput.onEnter?.invoke())
    }

    @Test
    fun regressionFwBug3FwBug4AndFwBug5CssOrderingPadIsolationAndTopLevelScopedRules() {
        val theme = ThemeSpec.synthesize()
        val css = CssSynthesizer.synthesize(theme)

        // FW-BUG-3: unpadded .blok-stack / .blok-row / .blok-cols-grid / .blok-split-grid must NOT inherit --blok-pad
        val layoutStart = css.indexOf("@layer blok.layout {")
        val surfacesStart = css.indexOf("@layer blok.surfaces {")
        val layoutBlock = css.substring(layoutStart, surfacesStart)
        assertFalse(
            layoutBlock.contains("padding: var(--blok-pad, 0);"),
            "Unpadded layout containers must not inherit --blok-pad from ancestors",
        )
        assertTrue(layoutBlock.contains("[data-blok-pad] {\n    padding: var(--blok-pad);"))

        // FW-BUG-4: .blok-prim-select-unstyled must come AFTER .blok-prim-select and set appearance: none
        val selectIdx = css.indexOf(".blok-prim-select {")
        val unstyledSelectIdx = css.indexOf(".blok-prim-select.blok-prim-select-unstyled")
        assertTrue(selectIdx >= 0, "Expected .blok-prim-select rule")
        assertTrue(
            unstyledSelectIdx > selectIdx,
            "Expected .blok-prim-select-unstyled after .blok-prim-select so it overrides base select chrome",
        )
        val unstyledBlock = css.substring(unstyledSelectIdx, css.indexOf(".blok-prim-link {"))
        assertTrue(unstyledBlock.contains("appearance: none;"))
        assertTrue(unstyledBlock.contains("-webkit-appearance: none;"))

        // FW-BUG-5: Top-level StyleModifier.padding/gap/elevation/colSpan/density compile into ScopedStyleCollector
        val padGapMod = dev.blok.style.StyleModifier.Empty
            .padding(dev.blok.style.SpaceToken.Xs)
            .gap(dev.blok.style.SpaceToken.Sm)
            .colSpan(2)
            .density(dev.blok.style.TargetDensity.Compact)
        assertTrue(padGapMod.hasScopedRules)
        val compiled = ScopedStyleCollector.compileModifier(padGapMod, theme)
        assertTrue(compiled.contains("padding-block: var(--blok-space-1) !important;"))
        assertTrue(compiled.contains("padding-inline: var(--blok-space-1) !important;"))
        assertTrue(compiled.contains("gap: var(--blok-space-2) !important;"))
        assertTrue(compiled.contains("grid-column: span 2 !important;"))
        assertTrue(compiled.contains("--blok-target-min: 28px !important;"))

        // Dynamic modifier carrying top-level .padding() is collected by collectForTree
        val chronicle = Chronicle()
        val dynMod = constSignal(
            dev.blok.style.StyleModifier.Empty.padding(dev.blok.style.SpaceToken.Sm),
        )
        val doc = TopologyScope(id = "doc.fw5", theme = theme).apply {
            addNode(
                PrimitiveElementNode(
                    id = NodeId("badge.dynpad"),
                    tag = "span",
                    dynamicModifier = dynMod,
                ),
            )
        }.buildDocument()
        val treeCss = ScopedStyleCollector.collectForTree(doc, theme, chronicle)
        assertTrue(treeCss.contains("padding-block: var(--blok-space-2) !important;"))
    }
}
