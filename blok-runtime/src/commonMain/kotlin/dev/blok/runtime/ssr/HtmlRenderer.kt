package dev.blok.runtime.ssr

import dev.blok.chronicle.ReadScope
import dev.blok.chronicle.SimulationVerdict
import dev.blok.chronicle.constSignal
import dev.blok.runtime.AgentSnapshot
import dev.blok.runtime.BlokSession
import dev.blok.runtime.flight.RuntimeMode
import dev.blok.style.CssSynthesizer
import dev.blok.style.StyleModifier
import dev.blok.style.ThemeMode
import dev.blok.topology.ActionTriggerNode
import dev.blok.topology.BadgeNode
import dev.blok.topology.CodeSnippetNode
import dev.blok.topology.ConditionalNode
import dev.blok.topology.DialogInvokerNode
import dev.blok.topology.KeyedListNode
import dev.blok.topology.LayoutContainerNode
import dev.blok.topology.LayoutKind
import dev.blok.topology.MetricCardNode
import dev.blok.topology.ModalDialogNode
import dev.blok.topology.PopoverInvokerNode
import dev.blok.topology.PopoverNode
import dev.blok.topology.ProgressMeterNode
import dev.blok.topology.RangeFieldNode
import dev.blok.topology.SectionNode
import dev.blok.topology.SegmentedChoiceNode
import dev.blok.topology.SemanticIslandNode
import dev.blok.topology.SemanticNode
import dev.blok.topology.SubgridCardNode
import dev.blok.topology.TextFieldNode
import dev.blok.topology.TextNode
import kotlinx.serialization.json.Json

/**
 * Pure multiplatform HTML5 Server-Side Renderer (`commonMain`) that renders any [BlokSession]
 * semantic topology and synthesized OKLCH `@layer` stylesheet into deterministic, accessible HTML5
 * stamped with `data-blok-node` and `data-blok-key` attributes for zero-VDOM hydration.
 */
object HtmlRenderer {
    private val snapshotJsonCodec: Json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    fun <Store, I : Any, E : Any> renderDocument(
        session: BlokSession<Store, I, E>,
        scriptSrc: String = "/blok-showcase.js",
        includeSnapshotScript: Boolean = true,
        runtimeMode: RuntimeMode = RuntimeMode.Development,
    ): String {
        val root = session.root
        val css = CssSynthesizer.synthesize(session.definition.theme)
            .replace("</style", "<\\/style", ignoreCase = true)

        val snapshotScriptContent = if (includeSnapshotScript) {
            val snap = session.snapshot(source = "jvm-ssr")
            snapshotJsonCodec.encodeToString(AgentSnapshot.serializer(), snap)
                .replace("</script", "<\\/script", ignoreCase = true)
        } else {
            null
        }

        return session.chronicle.readNow {
            val modeAttr = if (root.themeMode.value == ThemeMode.Dark) "dark" else "light"
            val docTitle = root.title.value
            val runtimeModeAttr = runtimeMode.name.lowercase()
            val sb = StringBuilder(8192)

            sb.append("<!DOCTYPE html>")
            sb.append("<html lang=\"en\" data-blok-theme=\"")
            sb.append(escapeAttr(modeAttr))
            sb.append("\">")
            sb.append("<head>")
            sb.append("<meta charset=\"utf-8\">")
            sb.append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">")
            sb.append("<meta name=\"blok-runtime-mode\" content=\"")
            sb.append(escapeAttr(runtimeModeAttr))
            sb.append("\">")
            sb.append("<title>")
            sb.append(escapeHtml(docTitle))
            sb.append("</title>")
            sb.append("<style id=\"blok-synthesized-css\">")
            sb.append(css)
            sb.append("</style>")
            sb.append("</head>")
            sb.append("<body>")
            sb.append("<div id=\"blok-app\">")
            sb.append("<div class=\"blok-shell\" data-blok-root=\"")
            sb.append(escapeAttr(root.id.value))
            sb.append("\">")

            // Skip link (WCAG 2.4.1)
            sb.append("<a class=\"blok-skip-link visually-hidden\" href=\"#")
            sb.append(escapeAttr(root.main.headingId))
            sb.append("\">Skip to main content</a>")

            // Header landmark
            root.header?.let { h ->
                sb.append("<header class=\"blok-header\" data-blok-node=\"")
                sb.append(escapeAttr(h.id.value))
                sb.append("\">")
                sb.append("<div class=\"blok-row\">")
                for (child in h.children) {
                    appendNode(sb, child)
                }
                sb.append("</div>")
                sb.append("</header>")
            }

            // Single mandatory <main> landmark + <h1>
            sb.append("<main class=\"blok-main\" data-blok-node=\"")
            sb.append(escapeAttr(root.main.id.value))
            sb.append("\">")
            sb.append("<div class=\"blok-stack\">")
            sb.append("<h1 id=\"")
            sb.append(escapeAttr(root.main.headingId))
            sb.append("\" class=\"blok-h1\" tabindex=\"-1\">")
            sb.append(escapeHtml(root.main.title.value))
            sb.append("</h1>")
            root.main.subtitle?.let { sub ->
                sb.append("<p class=\"blok-subtitle\">")
                sb.append(escapeHtml(sub.value))
                sb.append("</p>")
            }
            sb.append("</div>")
            for (child in root.main.children) {
                appendNode(sb, child)
            }
            sb.append("</main>")

            // Footer landmark
            root.footer?.let { f ->
                sb.append("<footer class=\"blok-footer\" data-blok-node=\"")
                sb.append(escapeAttr(f.id.value))
                sb.append("\">")
                for (child in f.children) {
                    appendNode(sb, child)
                }
                sb.append("</footer>")
            }

            sb.append("</div>") // .blok-shell

            // Native <dialog closedby="any"> modals outside <main>
            for (dlg in root.dialogs) {
                appendDialog(sb, dlg)
            }

            // Native [popover="auto"] surfaces
            for (pop in root.popovers) {
                appendPopover(sb, pop)
            }

            // Centralized live announcer regions
            sb.append("<div class=\"visually-hidden\" aria-live=\"polite\" aria-atomic=\"true\" id=\"blok-live-polite\"></div>")
            sb.append("<div class=\"visually-hidden\" aria-live=\"assertive\" aria-atomic=\"true\" id=\"blok-live-assertive\"></div>")

            sb.append("</div>") // #blok-app

            if (snapshotScriptContent != null) {
                sb.append("<script id=\"blok-snapshot\" type=\"application/json\">")
                sb.append(snapshotScriptContent)
                sb.append("</script>")
            }
            sb.append("<script src=\"")
            sb.append(escapeAttr(scriptSrc))
            sb.append("\"></script>")
            sb.append("</body>")
            sb.append("</html>")

            sb.toString()
        }
    }

    private fun ReadScope.appendDialog(
        sb: StringBuilder,
        dlg: ModalDialogNode,
    ) {
        val dlgId = escapeAttr(dlg.id.value)
        val titleId = escapeAttr("${dlg.id.value}-title")
        sb.append("<dialog id=\"").append(dlgId)
            .append("\" class=\"blok-dialog\" data-blok-node=\"").append(dlgId)
            .append("\" aria-labelledby=\"").append(titleId)
            .append("\" closedby=\"any\">")
        sb.append("<div class=\"blok-stack\">")
        sb.append("<div class=\"blok-row\">")
        sb.append("<h2 id=\"").append(titleId).append("\" class=\"blok-h2\">")
        sb.append(escapeHtml(dlg.title.value))
        sb.append("</h2>")
        sb.append("<button type=\"button\" class=\"blok-btn blok-row-end\" data-tone=\"neutral\" aria-label=\"Close dialog\" commandfor=\"")
            .append(dlgId)
            .append("\" command=\"close\">Close</button>")
        sb.append("</div>")
        for (child in dlg.children) {
            appendNode(sb, child)
        }
        sb.append("</div>")
        sb.append("</dialog>")
    }

    private fun ReadScope.appendPopover(
        sb: StringBuilder,
        pop: PopoverNode,
    ) {
        val popId = escapeAttr(pop.id.value)
        sb.append("<div id=\"").append(popId)
            .append("\" class=\"blok-popover\" popover=\"auto\" aria-label=\"")
            .append(escapeAttr(pop.accessibleLabel))
            .append("\" data-blok-node=\"").append(popId).append("\">")
        for (child in pop.children) {
            appendNode(sb, child)
        }
        sb.append("</div>")
    }

    private fun ReadScope.appendNode(
        sb: StringBuilder,
        node: SemanticNode,
        keyAttr: String? = null,
    ) {
        when (node) {
            is SectionNode -> {
                sb.append("<section class=\"blok-section\" data-blok-node=\"")
                sb.append(escapeAttr(node.id.value)).append('"')
                appendKeyAttr(sb, keyAttr)
                appendStyleModifier(sb, node.modifier)
                sb.append('>')
                sb.append("<div class=\"blok-section-header\">")
                val level = node.headingLevel.coerceIn(2, 6)
                sb.append("<h").append(level).append(" class=\"blok-h").append(level).append("\">")
                sb.append(escapeHtml(node.heading.value))
                sb.append("</h").append(level).append('>')
                node.subtitle?.let { sub ->
                    sb.append("<p class=\"blok-subtitle\">")
                    sb.append(escapeHtml(sub.value))
                    sb.append("</p>")
                }
                sb.append("</div>")
                for (child in node.children) {
                    appendNode(sb, child)
                }
                sb.append("</section>")
            }

            is LayoutContainerNode -> {
                val tag = if (node.kind == LayoutKind.SearchLandmark) "search" else "div"
                val baseClass = when (node.kind) {
                    LayoutKind.Stack -> "blok-stack"
                    LayoutKind.Row -> "blok-row"
                    LayoutKind.SplitGrid -> "blok-split-grid"
                    LayoutKind.AutoCardSubgrid -> "blok-card-subgrid-host"
                    LayoutKind.Panel -> "blok-panel blok-stack"
                    LayoutKind.SearchLandmark -> "blok-panel blok-row"
                }
                val cls = if (node.pushToEnd) "$baseClass blok-row-end" else baseClass
                sb.append('<').append(tag).append(" class=\"").append(cls)
                    .append("\" data-blok-node=\"").append(escapeAttr(node.id.value)).append('"')
                appendKeyAttr(sb, keyAttr)
                appendStyleModifier(sb, node.modifier)
                sb.append('>')
                for (child in node.children) {
                    appendNode(sb, child)
                }
                sb.append("</").append(tag).append('>')
            }

            is SubgridCardNode -> {
                val tone = node.tone.value.name.lowercase()
                sb.append("<article class=\"blok-subgrid-card\" data-blok-node=\"")
                    .append(escapeAttr(node.id.value))
                    .append("\" data-tone=\"").append(escapeAttr(tone)).append('"')
                appendKeyAttr(sb, keyAttr)
                appendStyleModifier(sb, node.modifier)
                sb.append('>')

                sb.append("<div class=\"blok-row\">")
                val level = node.headingLevel.coerceIn(2, 6)
                sb.append("<h").append(level).append(" class=\"blok-h").append(level).append("\">")
                sb.append(escapeHtml(node.title.value))
                sb.append("</h").append(level).append('>')
                sb.append("<div class=\"blok-row blok-row-end\">")
                for (b in node.headerBadges) appendNode(sb, b)
                sb.append("</div>")
                sb.append("</div>")

                sb.append("<div class=\"blok-stack\">")
                for (b in node.body) appendNode(sb, b)
                sb.append("</div>")

                sb.append("<div class=\"blok-row blok-card-actions\">")
                for (a in node.actions) appendNode(sb, a)
                sb.append("</div>")

                sb.append("</article>")
            }

            is KeyedListNode<*> -> {
                @Suppress("UNCHECKED_CAST")
                val typed = node as KeyedListNode<Any?>
                val containerClass = when (typed.layout) {
                    LayoutKind.AutoCardSubgrid -> "blok-card-subgrid-host"
                    LayoutKind.SplitGrid -> "blok-split-grid"
                    LayoutKind.Row -> "blok-row"
                    else -> "blok-stack"
                }
                val currentItems = typed.items.value
                sb.append("<div class=\"").append(containerClass)
                    .append("\" data-blok-node=\"").append(escapeAttr(typed.id.value)).append('"')
                appendKeyAttr(sb, keyAttr)
                sb.append('>')

                sb.append("<p class=\"blok-subtitle\"")
                if (currentItems.isNotEmpty()) sb.append(" hidden")
                sb.append('>')
                sb.append(escapeHtml(typed.emptyMessage))
                sb.append("</p>")

                for (item in currentItems) {
                    val key = typed.keyOf(item)
                    val semNode = typed.renderItem(key, constSignal(item))
                    appendNode(sb, semNode, keyAttr = key)
                }
                sb.append("</div>")
            }

            is TextNode -> {
                val cls = buildString {
                    if (node.subtle) append("blok-subtitle ")
                    if (node.mono) append("blok-text-mono")
                }.trim()
                sb.append("<p")
                if (cls.isNotEmpty()) {
                    sb.append(" class=\"").append(cls).append('"')
                }
                sb.append(" data-blok-node=\"").append(escapeAttr(node.id.value)).append('"')
                appendKeyAttr(sb, keyAttr)
                sb.append('>')
                sb.append(escapeHtml(node.text.value))
                sb.append("</p>")
            }

            is BadgeNode -> {
                val tone = node.tone.value.name.lowercase()
                sb.append("<span class=\"blok-badge\" data-blok-node=\"")
                    .append(escapeAttr(node.id.value))
                    .append("\" data-tone=\"").append(escapeAttr(tone)).append('"')
                appendKeyAttr(sb, keyAttr)
                sb.append('>')
                sb.append(escapeHtml(node.text.value))
                sb.append("</span>")
            }

            is MetricCardNode -> {
                val tone = node.tone.value.name.lowercase()
                sb.append("<div class=\"blok-metric\" data-blok-node=\"")
                    .append(escapeAttr(node.id.value))
                    .append("\" data-tone=\"").append(escapeAttr(tone)).append('"')
                appendKeyAttr(sb, keyAttr)
                sb.append('>')
                sb.append("<span class=\"blok-metric-label\">").append(escapeHtml(node.label)).append("</span>")
                sb.append("<span class=\"blok-metric-value\">").append(escapeHtml(node.value.value)).append("</span>")
                node.deltaHint?.let { delta ->
                    sb.append("<span class=\"blok-metric-delta\">").append(escapeHtml(delta.value)).append("</span>")
                }
                sb.append("</div>")
            }

            is ProgressMeterNode -> {
                val cur = node.current.value
                val mx = node.max.value.coerceAtLeast(1.0)
                val clamped = cur.coerceIn(0.0, mx)
                val tone = node.tone.value.name.lowercase()
                val progId = escapeAttr("prog-${node.id.value}")
                sb.append("<div class=\"blok-progress-wrap\" data-blok-node=\"")
                    .append(escapeAttr(node.id.value))
                    .append("\" data-tone=\"").append(escapeAttr(tone)).append('"')
                appendKeyAttr(sb, keyAttr)
                sb.append('>')
                sb.append("<div class=\"blok-row\">")
                sb.append("<label class=\"blok-label\" for=\"").append(progId).append("\">")
                sb.append(escapeHtml(node.label))
                sb.append("</label>")
                sb.append("<span class=\"blok-subtitle blok-row-end blok-text-mono\">")
                sb.append(escapeHtml(node.valueText.value))
                sb.append("</span>")
                sb.append("</div>")
                sb.append("<progress id=\"").append(progId).append("\" class=\"blok-progress\" max=\"")
                    .append(mx).append("\" value=\"").append(clamped).append("\"></progress>")
                sb.append("</div>")
            }

            is CodeSnippetNode -> {
                val capId = escapeAttr("cap-${node.id.value}")
                sb.append("<figure class=\"blok-stack\" data-blok-node=\"")
                    .append(escapeAttr(node.id.value)).append('"')
                appendKeyAttr(sb, keyAttr)
                sb.append('>')
                sb.append("<figcaption id=\"").append(capId).append("\" class=\"blok-label\">")
                sb.append(escapeHtml(node.caption))
                sb.append("</figcaption>")
                sb.append("<pre class=\"blok-code-block\" role=\"region\" aria-labelledby=\"")
                    .append(capId).append("\" tabindex=\"0\"><code>")
                sb.append(escapeHtml(node.code.value))
                sb.append("</code></pre>")
                sb.append("</figure>")
            }

            is ActionTriggerNode<*> -> {
                val lbl = node.label.value
                val acc = node.accessibleName.value
                val tone = node.tone.value.name.lowercase()
                val verdict = node.guard.value
                val nodeIdAttr = escapeAttr(node.id.value)
                val hintId = "${node.id.value}-guard-hint"

                sb.append("<div class=\"blok-button-wrap\"")
                appendKeyAttr(sb, keyAttr)
                sb.append('>')
                sb.append("<button type=\"button\" id=\"").append(nodeIdAttr)
                    .append("\" class=\"blok-btn\" data-blok-node=\"").append(nodeIdAttr)
                    .append("\" aria-label=\"").append(escapeAttr(acc))
                    .append("\" data-tone=\"").append(escapeAttr(tone)).append('"')
                when (verdict) {
                    is SimulationVerdict.Allowed -> {
                        sb.append(" aria-disabled=\"false\" data-blok-impact=\"")
                            .append(escapeAttr(verdict.summary)).append('"')
                    }
                    is SimulationVerdict.Blocked -> {
                        sb.append(" aria-disabled=\"true\" aria-description=\"")
                            .append(escapeAttr(verdict.primaryReason)).append('"')
                        if (node.showGuardHint) {
                            sb.append(" aria-describedby=\"").append(escapeAttr(hintId)).append('"')
                        }
                    }
                }
                sb.append('>')
                sb.append(escapeHtml(lbl))
                sb.append("</button>")
                if (node.showGuardHint) {
                    sb.append("<span id=\"").append(escapeAttr(hintId)).append("\" class=\"blok-guard-hint\"")
                    when (verdict) {
                        is SimulationVerdict.Allowed -> {
                            sb.append(" data-blocked=\"false\" hidden></span>")
                        }
                        is SimulationVerdict.Blocked -> {
                            sb.append(" data-blocked=\"true\">")
                            sb.append(escapeHtml(verdict.primaryReason))
                            sb.append("</span>")
                        }
                    }
                }
                sb.append("</div>")
            }

            is DialogInvokerNode -> {
                val lbl = node.label.value
                val acc = node.accessibleName.value
                val tone = node.tone.value.name.lowercase()
                sb.append("<button type=\"button\" class=\"blok-btn\" data-blok-node=\"")
                    .append(escapeAttr(node.id.value))
                    .append("\" commandfor=\"").append(escapeAttr(node.targetDialogId))
                    .append("\" command=\"").append(escapeAttr(node.command.htmlCommand))
                    .append("\" aria-label=\"").append(escapeAttr(acc))
                    .append("\" data-tone=\"").append(escapeAttr(tone)).append('"')
                appendKeyAttr(sb, keyAttr)
                sb.append('>')
                sb.append(escapeHtml(lbl))
                sb.append("</button>")
            }

            is PopoverInvokerNode -> {
                val lbl = node.label.value
                val acc = node.accessibleName.value
                val tone = node.tone.value.name.lowercase()
                sb.append("<button type=\"button\" class=\"blok-btn\" data-blok-node=\"")
                    .append(escapeAttr(node.id.value))
                    .append("\" commandfor=\"").append(escapeAttr(node.targetPopoverId))
                    .append("\" command=\"").append(escapeAttr(node.command.htmlCommand))
                    .append("\" aria-label=\"").append(escapeAttr(acc))
                    .append("\" data-tone=\"").append(escapeAttr(tone)).append('"')
                appendKeyAttr(sb, keyAttr)
                sb.append('>')
                sb.append(escapeHtml(lbl))
                sb.append("</button>")
            }

            is TextFieldNode<*> -> {
                val inputId = "input-${node.id.value}"
                val inputIdAttr = escapeAttr(inputId)
                val describedBy = mutableListOf<String>()
                sb.append("<div class=\"blok-field\" data-blok-node=\"")
                    .append(escapeAttr(node.id.value)).append('"')
                appendKeyAttr(sb, keyAttr)
                sb.append('>')
                sb.append("<label class=\"blok-label\" for=\"").append(inputIdAttr).append("\">")
                sb.append(escapeHtml(node.label))
                sb.append("</label>")
                node.hint?.let { h ->
                    val hintId = "$inputId-hint"
                    sb.append("<span id=\"").append(escapeAttr(hintId)).append("\" class=\"blok-field-hint\">")
                    sb.append(escapeHtml(h))
                    sb.append("</span>")
                    describedBy.add(hintId)
                }
                val currentValue = node.value.value
                val err = node.error.value
                val errId = "$inputId-err"
                sb.append("<input id=\"").append(inputIdAttr).append("\" class=\"blok-input\" type=\"")
                    .append(if (node.isSearch) "search" else "text")
                    .append("\" autocomplete=\"").append(escapeAttr(node.autocomplete.htmlValue)).append('"')
                if (node.required) sb.append(" required")
                node.placeholder?.let { ph ->
                    sb.append(" placeholder=\"").append(escapeAttr(ph)).append('"')
                }
                sb.append(" value=\"").append(escapeAttr(currentValue)).append('"')
                if (err != null) {
                    sb.append(" aria-invalid=\"true\" aria-describedby=\"")
                        .append(escapeAttr((describedBy + errId).joinToString(" "))).append('"')
                } else if (describedBy.isNotEmpty()) {
                    sb.append(" aria-describedby=\"").append(escapeAttr(describedBy.joinToString(" "))).append('"')
                }
                sb.append('>')
                sb.append("<span id=\"").append(escapeAttr(errId)).append("\" class=\"blok-field-error\"")
                if (err == null) {
                    sb.append(" hidden></span>")
                } else {
                    sb.append('>').append(escapeHtml(err)).append("</span>")
                }
                sb.append("</div>")
            }

            is RangeFieldNode<*> -> {
                val inputId = "range-${node.id.value}"
                val inputIdAttr = escapeAttr(inputId)
                val currentValue = node.value.value
                sb.append("<div class=\"blok-field\" data-blok-node=\"")
                    .append(escapeAttr(node.id.value)).append('"')
                appendKeyAttr(sb, keyAttr)
                sb.append('>')
                sb.append("<div class=\"blok-row\">")
                sb.append("<label class=\"blok-label\" for=\"").append(inputIdAttr).append("\">")
                sb.append(escapeHtml(node.label))
                sb.append("</label>")
                sb.append("<span class=\"blok-text-mono blok-row-end\">").append(currentValue).append("</span>")
                sb.append("</div>")
                node.hint?.let { h ->
                    sb.append("<span id=\"").append(inputIdAttr).append("-hint\" class=\"blok-field-hint\">")
                    sb.append(escapeHtml(h))
                    sb.append("</span>")
                }
                sb.append("<input id=\"").append(inputIdAttr).append("\" type=\"range\" min=\"")
                    .append(node.min).append("\" max=\"").append(node.max)
                    .append("\" step=\"").append(node.step).append('"')
                if (node.hint != null) {
                    sb.append(" aria-describedby=\"").append(inputIdAttr).append("-hint\"")
                }
                sb.append(" value=\"").append(currentValue).append("\">")
                sb.append("</div>")
            }

            is SegmentedChoiceNode<*, *> -> {
                @Suppress("UNCHECKED_CAST")
                val typed = node as SegmentedChoiceNode<Any?, *>
                val current = typed.selected.value
                sb.append("<div class=\"blok-segmented\" role=\"group\" aria-label=\"")
                    .append(escapeAttr(typed.groupLabel))
                    .append("\" data-blok-node=\"").append(escapeAttr(typed.id.value)).append('"')
                appendKeyAttr(sb, keyAttr)
                sb.append('>')
                for (opt in typed.options) {
                    sb.append("<button type=\"button\" class=\"blok-segmented-btn\" aria-label=\"")
                        .append(escapeAttr(opt.accessibleName))
                        .append("\" aria-pressed=\"").append(opt.value == current).append("\">")
                    sb.append(escapeHtml(opt.label))
                    sb.append("</button>")
                }
                sb.append("</div>")
            }

            is ConditionalNode -> {
                val visible = node.condition.value
                sb.append("<div class=\"blok-stack\" data-blok-node=\"")
                    .append(escapeAttr(node.id.value)).append('"')
                appendKeyAttr(sb, keyAttr)
                if (!visible) sb.append(" hidden")
                sb.append('>')
                if (node.keepAlive || visible) {
                    for (child in node.content) {
                        appendNode(sb, child)
                    }
                }
                sb.append("</div>")
            }

            is SemanticIslandNode<*> -> {
                val accName = node.manifest.accessibleName.value
                val tone = node.manifest.tone.value.name.lowercase()
                val summary = node.summaryText.value
                sb.append("<div class=\"blok-island\" data-blok-node=\"")
                    .append(escapeAttr(node.id.value))
                    .append("\" data-blok-island=\"").append(escapeAttr(node.manifest.islandType))
                    .append("\" data-blok-keyboard-model=\"")
                    .append(escapeAttr(node.manifest.keyboardModel.name.lowercase())).append('"')
                if (node.manifest.role.isNotBlank()) {
                    sb.append(" role=\"").append(escapeAttr(node.manifest.role)).append('"')
                }
                appendKeyAttr(sb, keyAttr)
                appendStyleModifier(sb, node.modifier)
                sb.append(" aria-label=\"").append(escapeAttr(accName))
                    .append("\" data-tone=\"").append(escapeAttr(tone)).append("\">")
                sb.append("<p class=\"blok-subtitle\" data-blok-island-fallback=\"")
                    .append(escapeAttr(node.manifest.islandType)).append("\">")
                sb.append(escapeHtml(summary))
                sb.append("</p>")
                for (child in node.children) {
                    appendNode(sb, child)
                }
                sb.append("</div>")
            }

            else -> {
                sb.append("<div data-blok-node=\"").append(escapeAttr(node.id.value)).append('"')
                appendKeyAttr(sb, keyAttr)
                sb.append("></div>")
            }
        }
    }

    private fun appendKeyAttr(sb: StringBuilder, keyAttr: String?) {
        if (keyAttr != null) {
            sb.append(" data-blok-key=\"").append(escapeAttr(keyAttr)).append('"')
        }
    }

    private fun appendStyleModifier(sb: StringBuilder, modifier: StyleModifier) {
        if (modifier.isEmpty) return
        val styleDecl = StringBuilder()
        modifier.padding?.let { pad ->
            sb.append(" data-blok-pad=\"").append(escapeAttr(pad.name.lowercase())).append('"')
            styleDecl.append("--blok-pad: ").append(pad.cssVar).append("; ")
        }
        modifier.gap?.let { gap ->
            sb.append(" data-blok-gap=\"").append(escapeAttr(gap.name.lowercase())).append('"')
            styleDecl.append("--blok-gap: ").append(gap.cssVar).append("; ")
        }
        modifier.elevation?.let { elev ->
            sb.append(" data-blok-elev=\"").append(escapeAttr(elev.attrValue)).append('"')
        }
        modifier.colSpan?.let { span ->
            sb.append(" data-blok-col-span=\"").append(span).append('"')
            styleDecl.append("--blok-col-span: ").append(span).append("; ")
        }
        modifier.density?.let { density ->
            sb.append(" data-blok-density=\"").append(escapeAttr(density.name.lowercase())).append('"')
        }
        modifier.containerName?.let { name ->
            sb.append(" data-blok-container=\"").append(escapeAttr(name)).append('"')
            styleDecl.append("container-name: ").append(name).append("; container-type: inline-size; ")
        }
        if (styleDecl.isNotEmpty()) {
            sb.append(" style=\"").append(escapeAttr(styleDecl.toString().trimEnd())).append('"')
        }
    }

    private fun escapeHtml(raw: String): String {
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            when (ch) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun escapeAttr(raw: String): String {
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            when (ch) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                '"' -> sb.append("&quot;")
                '\'' -> sb.append("&#39;")
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }
}
