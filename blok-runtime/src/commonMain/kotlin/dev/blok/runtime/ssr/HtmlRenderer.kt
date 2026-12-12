@file:OptIn(BlokInternal::class)

package dev.blok.runtime.ssr

import dev.blok.BlokInternal
import dev.blok.chronicle.ReadScope
import dev.blok.chronicle.SimulationVerdict
import dev.blok.chronicle.constSignal
import dev.blok.contract.ProjectionId
import dev.blok.runtime.AgentSnapshot
import dev.blok.runtime.BlokSession
import dev.blok.runtime.flight.RuntimeMode
import dev.blok.style.AnimationSpec
import dev.blok.style.CssSynthesizer
import dev.blok.style.ScopedStyleCollector
import dev.blok.style.StyleModifier
import dev.blok.style.SurfaceContext
import dev.blok.style.ThemeMode
import dev.blok.style.cssTokens
import dev.blok.topology.ConditionalNode
import dev.blok.topology.DocumentRootNode
import dev.blok.topology.KeyedListNode
import dev.blok.topology.LayoutKind
import dev.blok.topology.PrimitiveElementNode
import dev.blok.topology.RawHtmlNode
import dev.blok.topology.SemanticIslandNode
import dev.blok.topology.SemanticNode
import dev.blok.topology.SvgNode
import dev.blok.topology.SvgShapeNode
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

    private val VOID_HTML_TAGS: Set<String> = setOf(
        "area", "base", "br", "col", "embed", "hr", "img",
        "input", "link", "meta", "param", "source", "track", "wbr",
    )

    private val BOOLEAN_HTML_ATTRS: Set<String> = setOf(
        "novalidate", "required", "multiple", "selected", "checked", "open", "disabled", "hidden", "readonly",
    )

    private val SAFE_TAG_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9-]*$")

    /**
     * Scopes a synthesized Blok stylesheet for safe usage inside an Open Shadow Root
     * without relying on `:host-context(...)`.
     *
     * @param synthesizedCss Raw stylesheet emitted by [CssSynthesizer.synthesize].
     * @return Shadow-DOM-compatible stylesheet targeting `:host` and `.blok-shell` theme attributes.
     */
    @BlokInternal
    fun scopeCssForShadowRoot(synthesizedCss: String): String {
        val scoped = synthesizedCss
            .replace(":root,", ":root, :host,")
            .replace(":root[data-blok-theme=\"dark\"]", ":root[data-blok-theme=\"dark\"], :host([data-blok-theme=\"dark\"]), .blok-shell[data-blok-theme=\"dark\"], .blok-root[data-blok-theme=\"dark\"]")
            .replace(":root[data-blok-theme=\"light\"]", ":root[data-blok-theme=\"light\"], :host([data-blok-theme=\"light\"]), .blok-shell[data-blok-theme=\"light\"], .blok-root[data-blok-theme=\"light\"]")
        return buildString(scoped.length + 256) {
            append(scoped)
            append("\n:host { display: block; color-scheme: dark light; font-family: ui-sans-serif, system-ui, -apple-system, BlinkMacSystemFont, \"Segoe UI\", Roboto, sans-serif; line-height: 1.5; }\n")
        }
    }

    /**
     * Renders an exported standalone embed custom element (default `<blok-embed>`) using
     * Open Declarative Shadow DOM (`<template shadowrootmode="open">`) with scoped styles
     * and full semantic Blok markup inside.
     *
     * @param Store Domain store type of [session].
     * @param I Intent type of [session].
     * @param E Async effect type of [session].
     * @param session Live [BlokSession] whose semantic topology will be rendered.
     * @param tagName Hyphenated custom element tag name (defaults to `"blok-embed"` if invalid).
     * @param projectionId Optional projection to render; defaults to [BlokSession.activeProjectionId].
     * @param includeStyles `true` to inline shadow-scoped synthesized CSS inside `<style>`.
     * @return Standalone HTML fragment containing the custom element and Declarative Shadow DOM template.
     */
    fun <Store, I : Any, E : Any> renderEmbed(
        session: BlokSession<Store, I, E>,
        tagName: String = "blok-embed",
        projectionId: ProjectionId? = null,
        includeStyles: Boolean = true,
    ): String {
        val targetProjection = projectionId ?: session.activeProjectionId
        val targetRoot = if (targetProjection == session.activeProjectionId) {
            session.root
        } else {
            session.instance.buildDocument(targetProjection)
        }
        val safeTag = tagName.lowercase().let { candidate ->
            if (candidate.contains('-') && SAFE_TAG_REGEX.matches(candidate)) candidate else "blok-embed"
        }
        val css = if (includeStyles) {
            val baseCss = scopeCssForShadowRoot(CssSynthesizer.synthesize(session.definition.theme))
            val scopedCss = ScopedStyleCollector.collectForTree(targetRoot, session.definition.theme, session.chronicle)
            val combined = if (scopedCss.isNotBlank()) "$baseCss\n$scopedCss" else baseCss
            combined.replace("</style", "<\\/style", ignoreCase = true)
        } else {
            null
        }

        return session.chronicle.readNow {
            val modeAttr = if (targetRoot.themeMode.value == ThemeMode.Dark) "dark" else "light"
            val sb = StringBuilder(8192)
            sb.append('<').append(safeTag)
                .append(" data-blok-app=\"").append(escapeAttr(session.definition.id))
                .append("\" data-blok-projection=\"").append(escapeAttr(targetProjection.value))
                .append("\" data-blok-theme=\"").append(escapeAttr(modeAttr))
                .append("\">")
            sb.append("<template shadowrootmode=\"open\">")
            if (css != null) {
                sb.append("<style>").append(css).append("</style>")
            }
            appendBlokShell(sb, targetRoot, themeModeAttr = modeAttr)
            sb.append("</template>")
            sb.append("</").append(safeTag).append('>')
            sb.toString()
        }
    }

    /**
     * Renders a complete HTML5 document (`<!DOCTYPE html>...`) for [session], including the
     * synthesized OKLCH `@layer` stylesheet, accessible shell markup stamped for in-place
     * hydration, optional serialized `#blok-snapshot` JSON script, and client bundle `<script>`.
     *
     * @param Store Domain store type of [session].
     * @param I Intent type of [session].
     * @param E Async effect type of [session].
     * @param session Live [BlokSession] to render.
     * @param scriptSrc URL path for the client JS or WasmJS bootstrap script tag.
     * @param includeSnapshotScript `true` to embed an initial `<script id="blok-snapshot" type="application/json">` payload.
     * @param runtimeMode Execution mode emitted into `<meta name="blok-runtime-mode">`.
     * @param faviconHref Optional URL or data URI emitted as `<link rel="icon" href="...">` inside `<head>`.
     * @return Complete HTML5 document string ready to serve over HTTP.
     */
    fun <Store, I : Any, E : Any> renderDocument(
        session: BlokSession<Store, I, E>,
        scriptSrc: String = "/blok-showcase.js",
        includeSnapshotScript: Boolean = true,
        runtimeMode: RuntimeMode = RuntimeMode.Development,
        faviconHref: String? = null,
    ): String {
        val root = session.root
        val css = CssSynthesizer.synthesize(session.definition.theme)
            .replace("</style", "<\\/style", ignoreCase = true)
        val scopedCss = ScopedStyleCollector.collectForTree(root, session.definition.theme, session.chronicle)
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
            if (!faviconHref.isNullOrBlank()) {
                sb.append("<link rel=\"icon\" href=\"")
                sb.append(escapeAttr(faviconHref))
                sb.append("\">")
            }
            sb.append("<style id=\"blok-synthesized-css\">")
            sb.append(css)
            sb.append("</style>")
            if (scopedCss.isNotEmpty()) {
                sb.append("<style id=\"blok-scoped-css\">")
                sb.append(scopedCss)
                sb.append("</style>")
            }
            sb.append("</head>")
            sb.append("<body>")
            sb.append("<div id=\"blok-app\">")
            appendBlokShell(sb, root, themeModeAttr = null)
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

    private fun ReadScope.appendBlokShell(
        sb: StringBuilder,
        root: DocumentRootNode,
        themeModeAttr: String?,
    ) {
        if (root.fullBleedShell) {
            sb.append("<div class=\"blok-root\" data-blok-root=\"")
            sb.append(escapeAttr(root.id.value))
            sb.append("\" data-blok-full-bleed=\"true\"")
            if (themeModeAttr != null) {
                sb.append(" data-blok-theme=\"").append(escapeAttr(themeModeAttr)).append('"')
            }
            sb.append('>')
            for (child in root.children) {
                appendNode(sb, child)
            }
            sb.append("</div>") // .blok-root
        } else {
            sb.append("<div class=\"blok-shell\" data-blok-root=\"")
            sb.append(escapeAttr(root.id.value))
            sb.append('"')
            if (themeModeAttr != null) {
                sb.append(" data-blok-theme=\"").append(escapeAttr(themeModeAttr)).append('"')
            }
            sb.append('>')

            // Skip link (WCAG 2.4.1)
            sb.append("<a class=\"blok-skip-link visually-hidden\" href=\"#blok-main-heading\">Skip to main content</a>")

            sb.append("<main class=\"blok-main\" data-blok-node=\"landmark.main\">")
            sb.append("<div class=\"blok-stack\">")
            sb.append("<h1 id=\"blok-main-heading\" class=\"blok-h1\" tabindex=\"-1\">")
            sb.append(escapeHtml(root.title.value))
            sb.append("</h1>")
            sb.append("</div>")
            for (child in root.children) {
                appendNode(sb, child)
            }
            sb.append("</main>")

            sb.append("</div>") // .blok-shell
        }

        // Centralized live announcer regions
        sb.append("<div class=\"visually-hidden\" aria-live=\"polite\" aria-atomic=\"true\" id=\"blok-live-polite\"></div>")
        sb.append("<div class=\"visually-hidden\" aria-live=\"assertive\" aria-atomic=\"true\" id=\"blok-live-assertive\"></div>")
    }

    private fun ReadScope.appendNode(
        sb: StringBuilder,
        node: SemanticNode,
        keyAttr: String? = null,
        parentSelectValue: String? = null,
    ) {
        when (node) {
            is DocumentRootNode -> {
                for (child in node.children) appendNode(sb, child)
            }

            is KeyedListNode<*> -> {
                @Suppress("UNCHECKED_CAST")
                val typed = node as KeyedListNode<Any?>
                val safeTag = sanitizeTagName(typed.containerTag, defaultTag = "div")
                val isTableBody = safeTag.equals("tbody", ignoreCase = true)
                val currentItems = typed.items.value
                val effectiveLayout = typed.layoutSignal?.value ?: typed.layout
                sb.append('<').append(safeTag)
                val layoutStyles = linkedMapOf<String, String>()
                if (!isTableBody) {
                    val containerClass = when (effectiveLayout) {
                        LayoutKind.AutoCardSubgrid -> "blok-card-subgrid-host"
                        LayoutKind.SplitGrid -> "blok-split-grid"
                        LayoutKind.Row -> "blok-row"
                        is LayoutKind.Columns -> {
                            layoutStyles["grid-template-columns"] = "repeat(${effectiveLayout.count}, minmax(0, 1fr))"
                            layoutStyles["--blok-grid-cols"] = effectiveLayout.count.toString()
                            "blok-cols-grid"
                        }
                        LayoutKind.Stack -> "blok-stack"
                    }
                    sb.append(" class=\"").append(containerClass).append('"')
                }
                sb.append(" data-blok-node=\"").append(escapeAttr(typed.id.value)).append('"')
                appendKeyAttr(sb, keyAttr)
                appendCombinedStylesAndModifier(
                    sb = sb,
                    modifier = typed.modifier,
                    inlineStyles = layoutStyles,
                    dynamicStyles = emptyMap(),
                    surfaceContext = null,
                )
                sb.append('>')

                if (!typed.suppressEmptyText) {
                    if (isTableBody) {
                        val colSpan = (typed.emptyColSpan ?: 999).coerceAtLeast(1)
                        sb.append("<tr class=\"blok-empty-row\"")
                        if (currentItems.isNotEmpty()) sb.append(" hidden")
                        sb.append("><td colspan=\"").append(colSpan)
                            .append("\" class=\"blok-subtitle\">")
                            .append(escapeHtml(typed.emptyMessage))
                            .append("</td></tr>")
                    } else {
                        sb.append("<p class=\"blok-subtitle\"")
                        if (currentItems.isNotEmpty()) sb.append(" hidden")
                        sb.append('>')
                        sb.append(escapeHtml(typed.emptyMessage))
                        sb.append("</p>")
                    }
                }

                for (item in currentItems) {
                    val key = typed.keyOf(item)
                    val semNode = typed.renderItem(key, constSignal(item))
                    appendNode(sb, semNode, keyAttr = key)
                }
                sb.append("</").append(safeTag).append('>')
            }

            is ConditionalNode -> {
                val visible = node.condition.value
                val condClass = if (node.flat) "blok-contents" else "blok-stack"
                sb.append("<div class=\"").append(condClass).append("\" data-blok-node=\"")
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
                val effectiveIslandMod = node.dynamicModifier?.value?.let { dyn ->
                    if (node.modifier.isEmpty) dyn else node.modifier then dyn
                } ?: node.modifier
                sb.append("<div class=\"blok-island\" data-blok-node=\"")
                    .append(escapeAttr(node.id.value))
                    .append("\" data-blok-island=\"").append(escapeAttr(node.manifest.islandType))
                    .append("\" data-blok-isolation=\"").append(escapeAttr(node.isolation.name.lowercase()))
                    .append("\" data-blok-keyboard-model=\"")
                    .append(escapeAttr(node.manifest.keyboardModel.name.lowercase())).append('"')
                if (node.manifest.role.isNotBlank()) {
                    sb.append(" role=\"").append(escapeAttr(node.manifest.role)).append('"')
                }
                appendKeyAttr(sb, keyAttr)
                appendStyleModifier(sb, effectiveIslandMod)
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

            is PrimitiveElementNode -> appendPrimitiveElement(sb, node, keyAttr, parentSelectValue)

            is SvgNode -> appendSvgNode(sb, node, keyAttr)

            is RawHtmlNode -> appendRawHtmlNode(sb, node, keyAttr)
        }
    }

    private fun ReadScope.appendPrimitiveElement(
        sb: StringBuilder,
        node: PrimitiveElementNode,
        keyAttr: String?,
        parentSelectValue: String? = null,
    ) {
        val safeTag = sanitizeTagName(node.tag, defaultTag = "div")
        val lowerTag = safeTag.lowercase()
        val isVoid = lowerTag in VOID_HTML_TAGS
        val isTextarea = lowerTag == "textarea"
        val isSelect = lowerTag == "select"
        val isOption = lowerTag == "option"
        val isForm = lowerTag == "form"

        val attrs = linkedMapOf<String, String?>()
        for ((k, v) in node.staticAttrs) {
            attrs[k] = if (v.isEmpty() && k.lowercase() in BOOLEAN_HTML_ATTRS) null else v
        }
        for ((k, sig) in node.dynamicAttrs) {
            val v = sig.value
            if (v != null) {
                attrs[k] = if (v.isEmpty() && k.lowercase() in BOOLEAN_HTML_ATTRS) null else v
            } else {
                attrs.remove(k)
            }
        }

        node.role?.takeIf { it.isNotBlank() }?.let { role ->
            if (!attrs.containsKey("role")) attrs["role"] = role
        }
        node.accessibleLabel?.takeIf { it.isNotBlank() }?.let { lbl ->
            if (!attrs.containsKey("aria-label")) attrs["aria-label"] = lbl
        }
        if (node.classes.isNotEmpty()) {
            val existingClasses = attrs["class"]?.split(" ")?.filter { it.isNotBlank() }.orEmpty()
            val merged = (existingClasses + node.classes).distinct().joinToString(" ")
            if (merged.isNotBlank()) attrs["class"] = merged
        }
        val selectCurrentValue = if (isSelect) node.inputValue?.value else null
        if (!isTextarea && !isSelect) {
            node.inputValue?.let { attrs["value"] = it.value }
        }
        if (isOption && parentSelectValue != null) {
            val optVal = attrs["value"] ?: node.text?.value
            if (optVal == parentSelectValue) {
                attrs["selected"] = null
            } else {
                attrs.remove("selected")
            }
        }
        node.checked?.let { sig ->
            if (sig.value) attrs["checked"] = null else attrs.remove("checked")
        }
        node.readOnly?.let { sig ->
            if (sig.value) attrs["readonly"] = null else attrs.remove("readonly")
        }
        val isButton = lowerTag == "button"
        val guardVerdict = node.guard?.value
        val isDisabled = (node.disabled?.value == true) || (guardVerdict != null && !guardVerdict.isAllowed)
        if (isButton || isForm) {
            attrs.remove("disabled")
            if (isDisabled) attrs["aria-disabled"] = "true" else attrs.remove("aria-disabled")
        } else {
            if (isDisabled) attrs["disabled"] = null else attrs.remove("disabled")
        }
        if (guardVerdict != null) {
            attrs["data-blok-guard-status"] = if (guardVerdict.isAllowed) "allowed" else "blocked"
            when (guardVerdict) {
                is SimulationVerdict.Blocked -> {
                    attrs["aria-description"] = guardVerdict.primaryReason
                    attrs["title"] = guardVerdict.primaryReason
                    attrs.remove("data-blok-impact")
                }
                is SimulationVerdict.Allowed -> {
                    attrs["data-blok-impact"] = guardVerdict.summary
                    attrs.remove("aria-description")
                    attrs.remove("title")
                }
            }
        }
        node.open?.let { sig ->
            if (sig.value) attrs["open"] = null else attrs.remove("open")
        }

        val inlineFromAttr = attrs.remove("style")
        val renderButtonGuardHintWrap = isButton && node.showGuardHint && guardVerdict != null
        val renderFormGuardHint = isForm && node.showGuardHint && guardVerdict != null
        if (renderButtonGuardHintWrap) {
            sb.append("<span class=\"blok-action-wrap\" data-blok-guard-wrap=\"")
                .append(escapeAttr(node.id.value)).append('"')
            appendKeyAttr(sb, keyAttr)
            sb.append(" style=\"display: inline-flex; flex-direction: column; gap: var(--blok-space-1, 0.25rem); align-items: flex-start; min-inline-size: 0\">")
        }

        sb.append('<').append(safeTag)
            .append(" data-blok-node=\"").append(escapeAttr(node.id.value)).append('"')
            .append(" data-blok-id=\"").append(escapeAttr(node.id.value)).append('"')
        node.boundHandleId?.let { handleId ->
            sb.append(" data-blok-handle=\"").append(escapeAttr(handleId.value)).append('"')
        }
        if (!renderButtonGuardHintWrap) {
            appendKeyAttr(sb, keyAttr)
        }

        for ((k, v) in attrs) {
            val safeAttrName = sanitizeAttrName(k) ?: continue
            if (safeAttrName == "data-blok-node" || safeAttrName == "data-blok-id" || safeAttrName == "data-blok-handle" || safeAttrName == "data-blok-key") {
                continue
            }
            if (v == null) {
                sb.append(' ').append(safeAttrName)
            } else {
                sb.append(' ').append(safeAttrName).append("=\"").append(escapeAttr(v)).append('"')
            }
        }

        val dynamicStyleValues = linkedMapOf<String, String>()
        for ((prop, sig) in node.dynamicStyles) {
            val v = sig.value
            if (v != null) dynamicStyleValues[prop] = v
        }
        val effectiveSurface = node.dynamicSurfaceContext?.value ?: node.surfaceContext
        val effectiveModifier = node.dynamicModifier?.value?.let { dyn ->
            if (node.modifier.isEmpty) dyn else node.modifier then dyn
        } ?: node.modifier
        appendCombinedStylesAndModifier(
            sb = sb,
            modifier = effectiveModifier,
            inlineStyles = node.inlineStyles,
            dynamicStyles = dynamicStyleValues,
            surfaceContext = effectiveSurface,
            extraRawStyle = inlineFromAttr,
            hasExplicitSurfaceAttr = "data-blok-surface" in attrs,
            existingAttrs = attrs.keys,
        )
        sb.append('>')

        if (!isVoid) {
            if (isTextarea) {
                val content = node.inputValue?.value ?: node.text?.value
                if (content != null) sb.append(escapeHtml(content))
            } else {
                node.text?.let { sb.append(escapeHtml(it.value)) }
            }
            for (child in node.children) {
                appendNode(sb, child, parentSelectValue = selectCurrentValue)
            }
            if (renderFormGuardHint) {
                sb.append("<div class=\"blok-guard-hint\" data-blok-guard-for=\"")
                    .append(escapeAttr(node.id.value)).append('"')
                when (guardVerdict) {
                    is SimulationVerdict.Blocked -> {
                        sb.append(" data-blocked=\"true\">")
                            .append(escapeHtml(guardVerdict.primaryReason))
                    }
                    is SimulationVerdict.Allowed -> {
                        sb.append(" data-blocked=\"false\" hidden>")
                    }
                }
                sb.append("</div>")
            }
            sb.append("</").append(safeTag).append('>')
        }
        if (renderButtonGuardHintWrap) {
            sb.append("<span class=\"blok-guard-hint\" data-blok-guard-for=\"")
                .append(escapeAttr(node.id.value)).append('"')
            when (guardVerdict) {
                is SimulationVerdict.Blocked -> {
                    sb.append(" data-blocked=\"true\">")
                        .append(escapeHtml(guardVerdict.primaryReason))
                }
                is SimulationVerdict.Allowed -> {
                    sb.append(" data-blocked=\"false\" hidden>")
                }
            }
            sb.append("</span></span>")
        }
    }

    private fun ReadScope.appendSvgNode(
        sb: StringBuilder,
        node: SvgNode,
        keyAttr: String?,
    ) {
        sb.append("<svg viewBox=\"").append(escapeAttr(node.viewBox)).append('"')
            .append(" data-blok-node=\"").append(escapeAttr(node.id.value)).append('"')
            .append(" data-blok-id=\"").append(escapeAttr(node.id.value)).append('"')
        val label = node.dynamicAccessibleLabel?.value ?: node.accessibleLabel
        if (label.isNullOrBlank()) {
            sb.append(" role=\"presentation\" aria-hidden=\"true\"")
        } else {
            sb.append(" role=\"img\" aria-label=\"").append(escapeAttr(label)).append('"')
        }
        if (node.classes.isNotEmpty()) {
            sb.append(" class=\"").append(escapeAttr(node.classes.joinToString(" "))).append('"')
        }
        val effectiveSvgMod = node.dynamicModifier?.value?.let { dyn ->
            if (node.modifier.isEmpty) dyn else node.modifier then dyn
        } ?: node.modifier
        appendKeyAttr(sb, keyAttr)
        appendCombinedStylesAndModifier(
            sb = sb,
            modifier = effectiveSvgMod,
            inlineStyles = node.inlineStyles,
            dynamicStyles = emptyMap(),
            surfaceContext = node.surfaceContext,
        )
        sb.append('>')
        for (shape in node.shapes) {
            appendSvgShape(sb, shape)
        }
        for (child in node.children) {
            appendNode(sb, child)
        }
        sb.append("</svg>")
    }

    private fun ReadScope.appendSvgShape(
        sb: StringBuilder,
        shape: SvgShapeNode,
    ) {
        val safeTag = sanitizeTagName(shape.tag, defaultTag = "g")
        val attrs = linkedMapOf<String, String>()
        attrs.putAll(shape.staticAttrs)
        for ((k, sig) in shape.dynamicAttrs) {
            val v = sig.value
            if (v != null) attrs[k] = v else attrs.remove(k)
        }
        sb.append('<').append(safeTag)
        for ((k, v) in attrs) {
            val safeAttrName = sanitizeAttrName(k) ?: continue
            sb.append(' ').append(safeAttrName).append("=\"").append(escapeAttr(v)).append('"')
        }
        sb.append('>')
        shape.text?.let { sb.append(escapeHtml(it.value)) }
        for (child in shape.children) {
            appendSvgShape(sb, child)
        }
        sb.append("</").append(safeTag).append('>')
    }

    private fun ReadScope.appendRawHtmlNode(
        sb: StringBuilder,
        node: RawHtmlNode,
        keyAttr: String?,
    ) {
        sb.append("<div data-blok-node=\"").append(escapeAttr(node.id.value)).append('"')
            .append(" data-blok-id=\"").append(escapeAttr(node.id.value)).append('"')
            .append(" data-blok-raw-html=\"true\"")
        if (node.boundHandleIds.isNotEmpty()) {
            sb.append(" data-blok-handles=\"")
                .append(escapeAttr(node.boundHandleIds.joinToString(",") { it.value }))
                .append('"')
        }
        if (node.classes.isNotEmpty()) {
            sb.append(" class=\"").append(escapeAttr(node.classes.joinToString(" "))).append('"')
        }
        val effectiveRawMod = node.dynamicModifier?.value?.let { dyn ->
            if (node.modifier.isEmpty) dyn else node.modifier then dyn
        } ?: node.modifier
        appendKeyAttr(sb, keyAttr)
        appendCombinedStylesAndModifier(
            sb = sb,
            modifier = effectiveRawMod,
            inlineStyles = node.inlineStyles,
            dynamicStyles = emptyMap(),
            surfaceContext = node.surfaceContext,
        )
        sb.append('>')
        sb.append(node.renderHtml?.invoke(this) ?: node.html)
        for (child in node.children) {
            appendNode(sb, child)
        }
        sb.append("</div>")
    }

    private fun appendCombinedStylesAndModifier(
        sb: StringBuilder,
        modifier: StyleModifier,
        inlineStyles: Map<String, String>,
        dynamicStyles: Map<String, String>,
        surfaceContext: SurfaceContext?,
        extraRawStyle: String? = null,
        hasExplicitSurfaceAttr: Boolean = false,
        existingAttrs: Set<String> = emptySet(),
    ) {
        val styleMap = linkedMapOf<String, String>()
        if (surfaceContext != null && hasExplicitSurfaceAttr) {
            val tone = surfaceContext.tone
            val tokens = tone.cssTokens()
            styleMap["--blok-surface-bg"] = tokens.bg
            styleMap["--blok-surface-fg"] = tokens.fg
            styleMap["--blok-surface-fg-secondary"] = tokens.fgSecondary
            styleMap["--blok-surface-accent"] = tokens.accent
        }
        if (!modifier.isEmpty) {
            modifier.padding?.let { pad ->
                if ("data-blok-pad" !in existingAttrs) {
                    sb.append(" data-blok-pad=\"").append(escapeAttr(pad.name.lowercase())).append('"')
                }
                styleMap["--blok-pad"] = pad.cssVar
            }
            modifier.gap?.let { gap ->
                if ("data-blok-gap" !in existingAttrs) {
                    sb.append(" data-blok-gap=\"").append(escapeAttr(gap.name.lowercase())).append('"')
                }
                styleMap["--blok-gap"] = gap.cssVar
            }
            modifier.elevation?.let { elev ->
                if ("data-blok-elev" !in existingAttrs) {
                    sb.append(" data-blok-elev=\"").append(escapeAttr(elev.attrValue)).append('"')
                }
            }
            modifier.colSpan?.let { span ->
                if ("data-blok-col-span" !in existingAttrs) {
                    sb.append(" data-blok-col-span=\"").append(span).append('"')
                }
                styleMap["--blok-col-span"] = span.toString()
            }
            modifier.density?.let { density ->
                if ("data-blok-density" !in existingAttrs) {
                    sb.append(" data-blok-density=\"").append(escapeAttr(density.name.lowercase())).append('"')
                }
            }
            modifier.containerName?.let { name ->
                if ("data-blok-container" !in existingAttrs) {
                    sb.append(" data-blok-container=\"").append(escapeAttr(name)).append('"')
                }
                styleMap["container-name"] = name
                styleMap["container-type"] = "inline-size"
            }
            modifier.groupName?.let { name ->
                if ("data-blok-group" !in existingAttrs) {
                    sb.append(" data-blok-group=\"").append(escapeAttr(name)).append('"')
                }
            }
            modifier.viewTransitionName?.let { name ->
                if ("data-blok-vt" !in existingAttrs) {
                    sb.append(" data-blok-vt=\"").append(escapeAttr(name)).append('"')
                }
                styleMap["view-transition-name"] = name
            }
            modifier.animation?.let { anim ->
                if (anim is AnimationSpec.Preset && anim.isUncustomizedPreset() && "data-blok-motion" !in existingAttrs) {
                    sb.append(" data-blok-motion=\"").append(escapeAttr(anim.preset.kebabName)).append('"')
                }
            }
            modifier.baseOverride.customTone?.let { toneName ->
                if ("data-blok-custom-tone" !in existingAttrs) {
                    sb.append(" data-blok-custom-tone=\"").append(escapeAttr(toneName)).append('"')
                }
            }
            if (modifier.hasScopedRules && "data-blok-s" !in existingAttrs) {
                sb.append(" data-blok-s=\"b_").append(ScopedStyleCollector.styleScopeHash(modifier)).append('"')
            }
        }
        styleMap.putAll(inlineStyles)
        styleMap.putAll(dynamicStyles)
        if (styleMap.isNotEmpty() || !extraRawStyle.isNullOrBlank()) {
            val styleStr = buildString {
                if (!extraRawStyle.isNullOrBlank()) {
                    append(extraRawStyle.trim().trimEnd(';'))
                    if (styleMap.isNotEmpty()) append("; ")
                }
                styleMap.entries.forEachIndexed { idx, (k, v) ->
                    if (idx > 0) append("; ")
                    append(k).append(": ").append(v)
                }
            }
            sb.append(" style=\"").append(escapeAttr(styleStr)).append('"')
        }
    }

    private fun sanitizeTagName(raw: String, defaultTag: String): String {
        val trimmed = raw.trim()
        return if (SAFE_TAG_REGEX.matches(trimmed)) trimmed else defaultTag
    }

    private fun sanitizeAttrName(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        for (ch in trimmed) {
            val ok = ch.isLetterOrDigit() || ch == '-' || ch == '_' || ch == ':' || ch == '.'
            if (!ok) return null
        }
        return trimmed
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
        modifier.groupName?.let { name ->
            sb.append(" data-blok-group=\"").append(escapeAttr(name)).append('"')
        }
        modifier.viewTransitionName?.let { name ->
            sb.append(" data-blok-vt=\"").append(escapeAttr(name)).append('"')
            styleDecl.append("view-transition-name: ").append(name).append("; ")
        }
        modifier.animation?.let { anim ->
            if (anim is AnimationSpec.Preset && anim.isUncustomizedPreset()) {
                sb.append(" data-blok-motion=\"").append(escapeAttr(anim.preset.kebabName)).append('"')
            }
        }
        modifier.baseOverride.customTone?.let { toneName ->
            sb.append(" data-blok-custom-tone=\"").append(escapeAttr(toneName)).append('"')
        }
        if (modifier.hasScopedRules) {
            sb.append(" data-blok-s=\"b_").append(ScopedStyleCollector.styleScopeHash(modifier)).append('"')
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
