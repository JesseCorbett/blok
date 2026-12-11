@file:OptIn(BlokInternal::class)

package dev.blok.markup

import dev.blok.BlokInternal
import dev.blok.chronicle.NodeId
import dev.blok.chronicle.ReadScope
import dev.blok.chronicle.Signal
import dev.blok.chronicle.constSignal
import dev.blok.contract.ActionHandle
import dev.blok.contract.BlokContract
import dev.blok.contract.ChoiceHandle
import dev.blok.contract.ContractHandle
import dev.blok.contract.HandleId
import dev.blok.contract.ListHandle
import dev.blok.contract.OverlayHandle
import dev.blok.contract.RangeFieldHandle
import dev.blok.contract.ReadoutHandle
import dev.blok.contract.TextFieldHandle
import dev.blok.style.SpaceToken
import dev.blok.style.StyleModifier
import dev.blok.style.SurfaceContext
import dev.blok.style.SurfaceTone
import dev.blok.style.contextFor
import dev.blok.topology.ConditionalNode
import dev.blok.topology.KeyedItemAuditResult
import dev.blok.topology.KeyedListNode
import dev.blok.topology.LayoutKind
import dev.blok.topology.PrimitiveElementNode
import dev.blok.topology.SemanticNode
import dev.blok.topology.TopologyScope
import kotlin.math.roundToInt

/**
 * Exception thrown when a Blok declarative markup template fails lexical parsing,
 * security allowlist validation, or [BlokContract] handle binding verification.
 *
 * @param message Human-readable diagnostic describing the parse or validation failure.
 * @property line Optional 1-based line number in the template where the error occurred.
 * @property column Optional 1-based column number in the template where the error occurred.
 */
class BlokMarkupException(
    message: String,
    val line: Int? = null,
    val column: Int? = null,
) : IllegalArgumentException(
    if (line != null && column != null) "$message (at line $line, column $column)" else message,
)

/**
 * Parsed AST node produced by [BlokMarkupCompiler.parse] prior to contract validation and
 * [SemanticNode] compilation.
 *
 * @property line 1-based line number where this AST node starts in the source template.
 * @property column 1-based column number where this AST node starts in the source template.
 */
sealed interface MarkupAstNode {
    val line: Int
    val column: Int

    /**
     * An element node (either a `<blok-*>` directive or an allowlisted pass-through HTML tag).
     *
     * @property tag Lowercase element tag name.
     * @property attributes Lowercase attribute map parsed from the opening tag.
     * @property children Ordered child [MarkupAstNode]s inside this element.
     * @property line 1-based line number of the opening tag.
     * @property column 1-based column number of the opening tag.
     */
    data class Element(
        val tag: String,
        val attributes: Map<String, String> = emptyMap(),
        val children: List<MarkupAstNode> = emptyList(),
        override val line: Int = 1,
        override val column: Int = 1,
    ) : MarkupAstNode

    /**
     * A text node which may contain `{{handle.id}}` inline readout interpolations.
     *
     * @property content Entity-decoded text content.
     * @property line 1-based line number where the text node starts.
     * @property column 1-based column number where the text node starts.
     */
    data class Text(
        val content: String,
        override val line: Int = 1,
        override val column: Int = 1,
    ) : MarkupAstNode
}

/**
 * Pure `:blok-core` declarative markup parser and compiler (`Option D`).
 *
 * Parses a safe HTML-like template string containing `<blok-*>` directives and allowlisted
 * pass-through HTML tags, strictly validates all bindings against a [BlokContract], rejects
 * forbidden tags/attributes (such as `<script>`, `<iframe>`, `style`, and `on*` handlers),
 * and compiles directly into `:blok-core` [SemanticNode] trees.
 */
object BlokMarkupCompiler {

    private val DIRECTIVE_TAGS: Set<String> = setOf(
        "blok-surface",
        "blok-row",
        "blok-column",
        "blok-grid",
        "blok-text",
        "blok-action",
        "blok-field",
        "blok-choice",
        "blok-if",
        "blok-keyed",
    )

    private val SAFE_HTML_TAGS: Set<String> = setOf(
        "div",
        "section",
        "header",
        "article",
        "p",
        "span",
        "h1",
        "h2",
        "h3",
        "h4",
        "h5",
        "h6",
        "ul",
        "li",
        "strong",
        "code",
        "hr",
        "details",
        "summary",
    )

    private val VOID_HTML_TAGS: Set<String> = setOf("hr")

    private val INLINE_TEXT_TAGS: Set<String> = setOf(
        "p",
        "span",
        "h1",
        "h2",
        "h3",
        "h4",
        "h5",
        "h6",
        "li",
        "strong",
        "code",
        "summary",
        "blok-text",
        "blok-action",
    )

    private val DIRECTIVE_ALLOWED_ATTRS: Map<String, Set<String>> = mapOf(
        "blok-surface" to setOf("tone", "padding"),
        "blok-row" to setOf("gap"),
        "blok-column" to setOf("gap"),
        "blok-grid" to setOf("columns", "gap"),
        "blok-text" to setOf("bind", "tone"),
        "blok-action" to setOf("bind", "variant", "label"),
        "blok-field" to setOf("bind", "label", "placeholder"),
        "blok-choice" to setOf("bind", "label"),
        "blok-if" to setOf("bind"),
        "blok-keyed" to setOf("bind", "empty"),
    )

    private val COMMON_SAFE_ATTRS: Set<String> = setOf(
        "id",
        "class",
        "role",
        "open",
        "title",
        "tabindex",
    )

    private val JAVASCRIPT_URI_REGEX = Regex("j\\s*a\\s*v\\s*a\\s*s\\s*c\\s*r\\s*i\\s*p\\s*t\\s*:", RegexOption.IGNORE_CASE)

    /**
     * Parses [template] into a list of validated [MarkupAstNode]s without requiring a [BlokContract].
     *
     * Rejects malformed markup, forbidden tags (`<script>`, `<iframe>`, etc.), inline `on*`
     * event attributes, raw `style` attributes, and unsafe attribute names immediately.
     *
     * @param template Declarative Blok markup template string to parse and allowlist-check.
     * @return Root list of parsed [MarkupAstNode]s in document order.
     * @throws BlokMarkupException if [template] contains malformed syntax, disallowed tags, or unsafe attributes.
     */
    fun parse(template: String): List<MarkupAstNode> = TemplateParser(template).parse()

    /**
     * Parses [template], validates every directive and `{{handle.id}}` interpolation against
     * [contract], records every bound [HandleId] on [scope], and emits the resulting [SemanticNode]
     * tree under node ID [id] via [TopologyScope.addNode].
     *
     * @param scope Enclosing [TopologyScope] receiving the compiled root node and handle bindings.
     * @param id Stable node identifier for the compiled root wrapper node.
     * @param contract [BlokContract] whose declared handles validate all `bind` attributes and interpolations.
     * @param template Declarative Blok markup template string to compile.
     * @throws BlokMarkupException if parsing, allowlist checks, directive attributes, or contract handle
     *   lookups/type checks fail.
     */
    fun compile(
        scope: TopologyScope,
        id: String,
        contract: BlokContract,
        template: String,
    ) {
        val ast = parse(template)
        val compiler = TemplateCompiler(contract = contract, rootId = id)
        val compiled = compiler.compileChildren(scope, ast, pathPrefix = id, insideInlineContainer = false)
        scope.addNode(
            PrimitiveElementNode(
                id = NodeId(id),
                tag = "div",
                classes = listOf("blok-markup-root"),
                surfaceContext = scope.surfaceContext,
                children = compiled,
            ),
        )
    }

    private fun validateTagAndAttributes(
        tag: String,
        attributes: Map<String, String>,
        line: Int,
        column: Int,
    ) {
        if (tag !in DIRECTIVE_TAGS && tag !in SAFE_HTML_TAGS) {
            throw BlokMarkupException(
                "Forbidden or unsupported tag '<$tag>' in Blok markup",
                line,
                column,
            )
        }
        val directiveAttrs = DIRECTIVE_ALLOWED_ATTRS[tag]
        for ((attrName, attrValue) in attributes) {
            if (attrName.startsWith("on")) {
                throw BlokMarkupException(
                    "Forbidden inline event handler attribute '$attrName' on <$tag>",
                    line,
                    column,
                )
            }
            if (attrName == "style") {
                throw BlokMarkupException(
                    "Forbidden inline 'style' attribute on <$tag>; use <blok-surface> or layout directives",
                    line,
                    column,
                )
            }
            if (attrName == "srcdoc") {
                throw BlokMarkupException(
                    "Forbidden attribute '$attrName' on <$tag>",
                    line,
                    column,
                )
            }
            if (JAVASCRIPT_URI_REGEX.containsMatchIn(attrValue)) {
                throw BlokMarkupException(
                    "Forbidden 'javascript:' value in attribute '$attrName' on <$tag>",
                    line,
                    column,
                )
            }
            val isPrefixedSafe = attrName.startsWith("aria-") || attrName.startsWith("data-")
            val isCommonSafe = attrName in COMMON_SAFE_ATTRS
            val isDirectiveAttr = directiveAttrs != null && attrName in directiveAttrs
            if (!isPrefixedSafe && !isCommonSafe && !isDirectiveAttr) {
                throw BlokMarkupException(
                    "Unsupported or unsafe attribute '$attrName' on <$tag>",
                    line,
                    column,
                )
            }
        }
    }

    private class TemplateParser(private val input: String) {
        private var pos: Int = 0
        private var line: Int = 1
        private var column: Int = 1

        fun parse(): List<MarkupAstNode> {
            val roots = parseChildren(expectedClosingTag = null)
            return roots
        }

        private fun parseChildren(expectedClosingTag: String?): List<MarkupAstNode> {
            val nodes = mutableListOf<MarkupAstNode>()
            while (pos < input.length) {
                if (peekStartsWith("<!--")) {
                    skipComment()
                    continue
                }
                if (peekStartsWith("</")) {
                    val closeLine = line
                    val closeCol = column
                    advance(2)
                    skipWhitespace()
                    val closeTag = readIdentifier().lowercase()
                    skipWhitespace()
                    if (!consumeChar('>')) {
                        throw BlokMarkupException("Expected '>' in closing tag </$closeTag>", closeLine, closeCol)
                    }
                    if (expectedClosingTag == null) {
                        throw BlokMarkupException("Unexpected closing tag </$closeTag>", closeLine, closeCol)
                    }
                    if (closeTag != expectedClosingTag) {
                        throw BlokMarkupException(
                            "Mismatched closing tag </$closeTag>, expected </$expectedClosingTag>",
                            closeLine,
                            closeCol,
                        )
                    }
                    return nodes
                }
                if (currentChar() == '<') {
                    nodes.add(parseElement())
                } else {
                    val textLine = line
                    val textCol = column
                    val rawText = readUntil('<')
                    val decoded = decodeEntities(rawText)
                    val dropBlankNewline = decoded.isBlank() && ('\n' in decoded || '\r' in decoded || decoded.isEmpty())
                    if (!dropBlankNewline) {
                        nodes.add(MarkupAstNode.Text(decoded, textLine, textCol))
                    }
                }
            }
            if (expectedClosingTag != null) {
                throw BlokMarkupException("Unclosed tag <$expectedClosingTag>", line, column)
            }
            return nodes
        }

        private fun parseElement(): MarkupAstNode.Element {
            val startLine = line
            val startCol = column
            consumeChar('<')
            val tag = readIdentifier().lowercase()
            if (tag.isEmpty()) {
                throw BlokMarkupException("Expected tag name after '<'", startLine, startCol)
            }
            val attrs = linkedMapOf<String, String>()
            var selfClosing = false
            var closedStartTag = false
            while (pos < input.length) {
                skipWhitespace()
                if (peekStartsWith("/>")) {
                    advance(2)
                    selfClosing = true
                    closedStartTag = true
                    break
                }
                if (currentChar() == '>') {
                    advance(1)
                    closedStartTag = true
                    break
                }
                val attrLine = line
                val attrCol = column
                val attrName = readAttrName().lowercase()
                if (attrName.isEmpty()) {
                    throw BlokMarkupException("Invalid attribute syntax inside <$tag>", attrLine, attrCol)
                }
                skipWhitespace()
                val attrValue = if (pos < input.length && currentChar() == '=') {
                    advance(1)
                    skipWhitespace()
                    readAttrValue(attrLine, attrCol)
                } else {
                    ""
                }
                attrs[attrName] = attrValue
            }

            if (!closedStartTag) {
                throw BlokMarkupException("Unclosed start tag <$tag>", startLine, startCol)
            }

            validateTagAndAttributes(tag, attrs, startLine, startCol)

            val children = if (selfClosing || tag in VOID_HTML_TAGS) {
                emptyList()
            } else {
                parseChildren(expectedClosingTag = tag)
            }

            return MarkupAstNode.Element(
                tag = tag,
                attributes = attrs,
                children = children,
                line = startLine,
                column = startCol,
            )
        }

        private fun skipComment() {
            val startLine = line
            val startCol = column
            advance(4) // <!--
            val endIndex = input.indexOf("-->", pos)
            if (endIndex < 0) {
                throw BlokMarkupException("Unclosed HTML comment", startLine, startCol)
            }
            advance(endIndex + 3 - pos)
        }

        private fun readAttrValue(attrLine: Int, attrCol: Int): String {
            if (pos >= input.length) {
                throw BlokMarkupException("Unexpected end of template in attribute value", attrLine, attrCol)
            }
            val quote = currentChar()
            if (quote == '"' || quote == '\'') {
                advance(1)
                val sb = StringBuilder()
                while (pos < input.length && currentChar() != quote) {
                    sb.append(currentChar())
                    advance(1)
                }
                if (pos >= input.length) {
                    throw BlokMarkupException("Unterminated quoted attribute value", attrLine, attrCol)
                }
                advance(1)
                return decodeEntities(sb.toString())
            }
            val sb = StringBuilder()
            while (pos < input.length && !currentChar().isWhitespace() && currentChar() != '>' && !peekStartsWith("/>")) {
                sb.append(currentChar())
                advance(1)
            }
            return decodeEntities(sb.toString())
        }

        private fun readIdentifier(): String {
            val start = pos
            while (pos < input.length) {
                val c = currentChar()
                if (c.isLetterOrDigit() || c == '-' || c == '_' || c == ':') {
                    advance(1)
                } else {
                    break
                }
            }
            return input.substring(start, pos)
        }

        private fun readAttrName(): String {
            val start = pos
            while (pos < input.length) {
                val c = currentChar()
                if (c.isLetterOrDigit() || c == '-' || c == '_' || c == ':') {
                    advance(1)
                } else {
                    break
                }
            }
            return input.substring(start, pos)
        }

        private fun readUntil(stopChar: Char): String {
            val start = pos
            while (pos < input.length && currentChar() != stopChar) {
                advance(1)
            }
            return input.substring(start, pos)
        }

        private fun skipWhitespace() {
            while (pos < input.length && currentChar().isWhitespace()) {
                advance(1)
            }
        }

        private fun consumeChar(expected: Char): Boolean {
            if (pos < input.length && currentChar() == expected) {
                advance(1)
                return true
            }
            return false
        }

        private fun peekStartsWith(prefix: String): Boolean = input.startsWith(prefix, pos)

        private fun currentChar(): Char = input[pos]

        private fun advance(count: Int) {
            repeat(count) {
                if (pos < input.length) {
                    if (input[pos] == '\n') {
                        line++
                        column = 1
                    } else {
                        column++
                    }
                    pos++
                }
            }
        }
    }

    private class TemplateCompiler(
        private val contract: BlokContract,
        private val rootId: String,
    ) {
        private var autoIdCounter: Int = 0

        fun compileChildren(
            scope: TopologyScope,
            nodes: List<MarkupAstNode>,
            pathPrefix: String,
            insideInlineContainer: Boolean,
        ): List<SemanticNode> {
            val result = mutableListOf<SemanticNode>()
            for ((index, ast) in nodes.withIndex()) {
                when (ast) {
                    is MarkupAstNode.Text -> {
                        val normalized = normalizeTextWhitespace(
                            text = ast.content,
                            isFirst = index == 0,
                            isLast = index == nodes.lastIndex,
                            insideInlineContainer = insideInlineContainer,
                        )
                        if (normalized.isNotEmpty() && (!normalized.isBlank() || insideInlineContainer)) {
                            val textId = NodeId("$pathPrefix.text.${autoIdCounter++}")
                            val signal = compileInterpolatedText(scope, textId, normalized, ast.line, ast.column)
                            result.add(
                                PrimitiveElementNode(
                                    id = textId,
                                    tag = "span",
                                    text = signal,
                                    surfaceContext = scope.surfaceContext,
                                ),
                            )
                        }
                    }
                    is MarkupAstNode.Element -> {
                        result.add(compileElement(scope, ast, pathPrefix))
                    }
                }
            }
            return result
        }

        private fun compileElement(
            scope: TopologyScope,
            el: MarkupAstNode.Element,
            pathPrefix: String,
        ): SemanticNode {
            val explicitId = el.attributes["id"]?.takeIf { it.isNotBlank() }
            val nodeIdStr = explicitId ?: "$pathPrefix.${el.tag}.${autoIdCounter++}"
            val nodeId = NodeId(nodeIdStr)
            return when (el.tag) {
                "blok-surface" -> compileSurface(scope, el, nodeId, nodeIdStr)
                "blok-row" -> compileLinearLayout(scope, el, nodeId, nodeIdStr, kind = "row", flexDir = "row")
                "blok-column" -> compileLinearLayout(scope, el, nodeId, nodeIdStr, kind = "column", flexDir = "column")
                "blok-grid" -> compileGridLayout(scope, el, nodeId, nodeIdStr)
                "blok-text" -> compileText(scope, el, nodeId)
                "blok-action" -> compileAction(scope, el, nodeId)
                "blok-field" -> compileField(scope, el, nodeId)
                "blok-choice" -> compileChoice(scope, el, nodeId, nodeIdStr)
                "blok-if" -> compileIf(scope, el, nodeId, nodeIdStr)
                "blok-keyed" -> compileKeyed(scope, el, nodeId, nodeIdStr)
                else -> compilePassThroughHtml(scope, el, nodeId, nodeIdStr)
            }
        }

        private fun compileSurface(
            scope: TopologyScope,
            el: MarkupAstNode.Element,
            nodeId: NodeId,
            nodeIdStr: String,
        ): SemanticNode {
            val toneAttr = el.attributes["tone"] ?: "surface"
            val surfaceTone = parseSurfaceTone(toneAttr, el.line, el.column)
            val paddingToken = el.attributes["padding"]?.let { parseSpaceToken(it, el.line, el.column) }
            val nextContext = scope.theme.contextFor(
                tone = surfaceTone,
                mode = scope.themeMode.currentUntracked(),
            )
            val children = scope.withSurface(nextContext) {
                compileChildren(this, el.children, nodeIdStr, insideInlineContainer = false)
            }
            val modifier = if (paddingToken != null) StyleModifier.Empty.padding(paddingToken) else StyleModifier.Empty
            return PrimitiveElementNode(
                id = nodeId,
                tag = "div",
                role = el.attributes["role"],
                classes = listOf("blok-surface", "blok-surface-${surfaceTone.name.lowercase()}") + parseClasses(el),
                staticAttrs = buildMap {
                    put("data-blok-surface", surfaceTone.name.lowercase())
                    putAll(passThroughAttrs(el, exclude = setOf("tone", "padding", "class", "role", "id")))
                },
                inlineStyles = buildMap {
                    if (paddingToken != null) put("padding", paddingToken.cssVar)
                },
                surfaceContext = nextContext,
                accessibleLabel = el.attributes["aria-label"],
                modifier = modifier,
                children = children,
            )
        }

        private fun compileLinearLayout(
            scope: TopologyScope,
            el: MarkupAstNode.Element,
            nodeId: NodeId,
            nodeIdStr: String,
            kind: String,
            flexDir: String,
        ): SemanticNode {
            val gapToken = el.attributes["gap"]?.let { parseSpaceToken(it, el.line, el.column) }
            val children = compileChildren(scope, el.children, nodeIdStr, insideInlineContainer = false)
            val modifier = if (gapToken != null) StyleModifier.Empty.gap(gapToken) else StyleModifier.Empty
            return PrimitiveElementNode(
                id = nodeId,
                tag = "div",
                role = el.attributes["role"],
                classes = listOf("blok-$kind") + parseClasses(el),
                staticAttrs = buildMap {
                    put("data-blok-layout", kind)
                    putAll(passThroughAttrs(el, exclude = setOf("gap", "class", "role", "id")))
                },
                inlineStyles = buildMap {
                    put("display", "flex")
                    put("flex-direction", flexDir)
                    if (gapToken != null) put("gap", gapToken.cssVar)
                },
                surfaceContext = scope.surfaceContext,
                accessibleLabel = el.attributes["aria-label"],
                modifier = modifier,
                children = children,
            )
        }

        private fun compileGridLayout(
            scope: TopologyScope,
            el: MarkupAstNode.Element,
            nodeId: NodeId,
            nodeIdStr: String,
        ): SemanticNode {
            val columnsAttr = el.attributes["columns"] ?: "auto"
            val templateCols = when {
                columnsAttr.equals("auto", ignoreCase = true) -> "repeat(auto-fit, minmax(min(100%, 16rem), 1fr))"
                else -> {
                    val count = columnsAttr.toIntOrNull()
                    if (count == null || count < 1) {
                        throw BlokMarkupException(
                            "Invalid <blok-grid columns=\"$columnsAttr\">; expected 'auto' or positive integer",
                            el.line,
                            el.column,
                        )
                    }
                    "repeat($count, minmax(0, 1fr))"
                }
            }
            val gapToken = el.attributes["gap"]?.let { parseSpaceToken(it, el.line, el.column) }
            val children = compileChildren(scope, el.children, nodeIdStr, insideInlineContainer = false)
            val modifier = if (gapToken != null) StyleModifier.Empty.gap(gapToken) else StyleModifier.Empty
            return PrimitiveElementNode(
                id = nodeId,
                tag = "div",
                role = el.attributes["role"],
                classes = listOf("blok-grid") + parseClasses(el),
                staticAttrs = buildMap {
                    put("data-blok-layout", "grid")
                    put("data-blok-columns", columnsAttr)
                    putAll(passThroughAttrs(el, exclude = setOf("columns", "gap", "class", "role", "id")))
                },
                inlineStyles = buildMap {
                    put("display", "grid")
                    put("grid-template-columns", templateCols)
                    if (gapToken != null) put("gap", gapToken.cssVar)
                },
                surfaceContext = scope.surfaceContext,
                accessibleLabel = el.attributes["aria-label"],
                modifier = modifier,
                children = children,
            )
        }

        private fun compileText(
            scope: TopologyScope,
            el: MarkupAstNode.Element,
            nodeId: NodeId,
        ): SemanticNode {
            val tone = el.attributes["tone"] ?: "primary"
            if (tone !in setOf("primary", "muted", "accent")) {
                throw BlokMarkupException(
                    "Invalid <blok-text tone=\"$tone\">; expected primary, muted, or accent",
                    el.line,
                    el.column,
                )
            }
            val bindAttr = el.attributes["bind"]
            val boundHandleId: HandleId?
            val textSignal: Signal<String>
            if (bindAttr != null) {
                if (el.children.any { it is MarkupAstNode.Element || (it is MarkupAstNode.Text && it.content.isNotBlank()) }) {
                    throw BlokMarkupException(
                        "<blok-text bind=\"$bindAttr\"> must not contain child content",
                        el.line,
                        el.column,
                    )
                }
                val readout = requireHandle<ReadoutHandle<*>>(bindAttr, "blok-text", el.line, el.column)
                scope.recordBoundHandle(readout.id, nodeId)
                boundHandleId = readout.id
                textSignal = readoutAsStringSignal(readout)
            } else {
                if (el.children.any { it is MarkupAstNode.Element }) {
                    throw BlokMarkupException(
                        "<blok-text> without 'bind' only supports text content and {{handle}} interpolation",
                        el.line,
                        el.column,
                    )
                }
                val raw = el.children.filterIsInstance<MarkupAstNode.Text>().joinToString("") { it.content }.trim()
                boundHandleId = null
                textSignal = compileInterpolatedText(scope, nodeId, raw, el.line, el.column)
            }

            return PrimitiveElementNode(
                id = nodeId,
                tag = "span",
                role = el.attributes["role"],
                classes = listOf("blok-text", "blok-tone-$tone") + parseClasses(el),
                staticAttrs = buildMap {
                    put("data-blok-tone", tone)
                    putAll(passThroughAttrs(el, exclude = setOf("bind", "tone", "class", "role", "id")))
                },
                text = textSignal,
                surfaceContext = scope.surfaceContext,
                boundHandleId = boundHandleId,
                accessibleLabel = el.attributes["aria-label"],
            )
        }

        private fun compileAction(
            scope: TopologyScope,
            el: MarkupAstNode.Element,
            nodeId: NodeId,
        ): SemanticNode {
            val bindAttr = el.attributes["bind"]
                ?: throw BlokMarkupException("<blok-action> requires a 'bind' attribute", el.line, el.column)
            val action = requireHandle<ActionHandle<*>>(bindAttr, "blok-action", el.line, el.column)
            val variant = el.attributes["variant"] ?: "primary"
            if (variant !in setOf("primary", "secondary", "danger")) {
                throw BlokMarkupException(
                    "Invalid <blok-action variant=\"$variant\">; expected primary, secondary, or danger",
                    el.line,
                    el.column,
                )
            }
            if (el.children.any { it is MarkupAstNode.Element }) {
                throw BlokMarkupException(
                    "<blok-action> label content cannot contain nested elements",
                    el.line,
                    el.column,
                )
            }
            val innerText = el.children.filterIsInstance<MarkupAstNode.Text>().joinToString("") { it.content }.trim()
            val labelText = innerText.ifBlank { el.attributes["label"]?.trim().orEmpty() }
            val ariaLabel = el.attributes["aria-label"]?.trim()
            if (labelText.isBlank() && ariaLabel.isNullOrBlank()) {
                throw BlokMarkupException(
                    "<blok-action bind=\"$bindAttr\"> must provide non-blank label text or aria-label",
                    el.line,
                    el.column,
                )
            }

            scope.recordBoundHandle(action.id, nodeId)
            val effectiveLabel = labelText.ifBlank { ariaLabel!! }
            val effectiveGuard = action.guard ?: if (action.autoGuard) {
                scope.guardFor(nodeId.value) { action.intent() }
            } else {
                null
            }
            val dynamicAttrs = linkedMapOf<String, Signal<String?>>()
            action.pending?.let { pendingSig ->
                dynamicAttrs["aria-busy"] = MappedMarkupSignal(pendingSig, "${action.id.value}:busy") {
                    if (it) "true" else null
                }
            }
            val disabledSignal = combineMarkupActionDisabled(action.additionalEnabled, action.pending)

            return PrimitiveElementNode(
                id = nodeId,
                tag = "button",
                role = "button",
                classes = listOf("blok-action", "blok-variant-$variant") + parseClasses(el),
                staticAttrs = buildMap {
                    put("type", "button")
                    put("data-blok-variant", variant)
                    putAll(passThroughAttrs(el, exclude = setOf("bind", "variant", "label", "class", "role", "id")))
                },
                dynamicAttrs = dynamicAttrs,
                text = constSignal(effectiveLabel),
                disabled = disabledSignal,
                guard = effectiveGuard,
                showGuardHint = action.showGuardHint && effectiveGuard != null,
                onClick = { action.intent() },
                surfaceContext = scope.surfaceContext,
                boundHandleId = action.id,
                interactive = true,
                accessibleLabel = ariaLabel ?: effectiveLabel,
            )
        }

        private fun compileField(
            scope: TopologyScope,
            el: MarkupAstNode.Element,
            nodeId: NodeId,
        ): SemanticNode {
            val bindAttr = el.attributes["bind"]
                ?: throw BlokMarkupException("<blok-field> requires a 'bind' attribute", el.line, el.column)
            val handle = lookupHandle(bindAttr, el.line, el.column)
            val placeholder = el.attributes["placeholder"]
            val resolvedLabel = el.attributes["label"]?.takeIf { it.isNotBlank() }
                ?: el.attributes["aria-label"]?.takeIf { it.isNotBlank() }
                ?: handle.description.takeIf { it.isNotBlank() }
                ?: handle.id.value

            return when (handle) {
                is TextFieldHandle<*> -> {
                    scope.recordBoundHandle(handle.id, nodeId)
                    PrimitiveElementNode(
                        id = nodeId,
                        tag = "input",
                        role = "textbox",
                        classes = listOf("blok-field", "blok-text-field") + parseClasses(el),
                        staticAttrs = buildMap {
                            put("type", "text")
                            put("aria-label", resolvedLabel)
                            if (placeholder != null) put("placeholder", placeholder)
                            putAll(passThroughAttrs(el, exclude = setOf("bind", "label", "placeholder", "class", "role", "id")))
                        },
                        inputValue = handle.value,
                        disabled = handle.enabled?.let { invertSignal(it) },
                        onInput = { value -> handle.onInput(value) },
                        surfaceContext = scope.surfaceContext,
                        boundHandleId = handle.id,
                        interactive = true,
                        accessibleLabel = resolvedLabel,
                    )
                }
                is RangeFieldHandle<*> -> {
                    scope.recordBoundHandle(handle.id, nodeId)
                    PrimitiveElementNode(
                        id = nodeId,
                        tag = "input",
                        role = "slider",
                        classes = listOf("blok-field", "blok-range-field") + parseClasses(el),
                        staticAttrs = buildMap {
                            put("type", "range")
                            put("min", handle.min.toString())
                            put("max", handle.max.toString())
                            put("step", handle.step.toString())
                            put("aria-label", resolvedLabel)
                            putAll(passThroughAttrs(el, exclude = setOf("bind", "label", "placeholder", "class", "role", "id")))
                        },
                        inputValue = MappedMarkupSignal(handle.value, handle.id.value) { it.toString() },
                        disabled = handle.enabled?.let { invertSignal(it) },
                        onInput = { raw -> invokeRangeChange(handle, raw) },
                        onChange = { raw -> invokeRangeChange(handle, raw) },
                        surfaceContext = scope.surfaceContext,
                        boundHandleId = handle.id,
                        interactive = true,
                        accessibleLabel = resolvedLabel,
                    )
                }
                else -> throw BlokMarkupException(
                    "<blok-field bind=\"$bindAttr\"> requires TextFieldHandle or RangeFieldHandle, but found ${handle::class.simpleName}",
                    el.line,
                    el.column,
                )
            }
        }

        private fun compileChoice(
            scope: TopologyScope,
            el: MarkupAstNode.Element,
            nodeId: NodeId,
            nodeIdStr: String,
        ): SemanticNode {
            val bindAttr = el.attributes["bind"]
                ?: throw BlokMarkupException("<blok-choice> requires a 'bind' attribute", el.line, el.column)
            val choice = requireHandle<ChoiceHandle<*, *>>(bindAttr, "blok-choice", el.line, el.column)
            scope.recordBoundHandle(choice.id, nodeId)
            val resolvedLabel = el.attributes["label"]?.takeIf { it.isNotBlank() }
                ?: el.attributes["aria-label"]?.takeIf { it.isNotBlank() }
                ?: choice.description.takeIf { it.isNotBlank() }
                ?: choice.id.value

            @Suppress("UNCHECKED_CAST")
            val typedChoice = choice as ChoiceHandle<Any?, Any>
            val optionNodes = typedChoice.options.map { opt ->
                PrimitiveElementNode(
                    id = NodeId("$nodeIdStr.opt.${opt.key}"),
                    tag = "button",
                    role = "button",
                    classes = listOf("blok-choice-option"),
                    staticAttrs = mapOf(
                        "type" to "button",
                        "data-blok-choice-key" to opt.key,
                    ),
                    dynamicAttrs = mapOf(
                        "aria-pressed" to MappedMarkupSignal(typedChoice.selected, "${choice.id.value}.${opt.key}") { selected ->
                            if (selected == opt.value) "true" else "false"
                        },
                    ),
                    text = constSignal(opt.label),
                    disabled = typedChoice.enabled?.let { invertSignal(it) },
                    onClick = { typedChoice.onSelect(opt.value) },
                    surfaceContext = scope.surfaceContext,
                    boundHandleId = choice.id,
                    interactive = true,
                    accessibleLabel = opt.label,
                )
            }

            return PrimitiveElementNode(
                id = nodeId,
                tag = "div",
                role = el.attributes["role"] ?: "group",
                classes = listOf("blok-choice") + parseClasses(el),
                staticAttrs = buildMap {
                    put("aria-label", resolvedLabel)
                    putAll(passThroughAttrs(el, exclude = setOf("bind", "label", "class", "role", "id")))
                },
                surfaceContext = scope.surfaceContext,
                boundHandleId = choice.id,
                accessibleLabel = resolvedLabel,
                children = optionNodes,
            )
        }

        private fun compileIf(
            scope: TopologyScope,
            el: MarkupAstNode.Element,
            nodeId: NodeId,
            nodeIdStr: String,
        ): SemanticNode {
            val bindAttr = el.attributes["bind"]
                ?: throw BlokMarkupException("<blok-if> requires a 'bind' attribute", el.line, el.column)
            val handle = lookupHandle(bindAttr, el.line, el.column)
            val conditionSignal: Signal<Boolean> = when (handle) {
                is OverlayHandle<*> -> handle.isOpen
                is ReadoutHandle<*> -> {
                    val sample = handle.value.currentUntracked()
                    if (sample !is Boolean) {
                        throw BlokMarkupException(
                            "<blok-if bind=\"$bindAttr\"> requires a Boolean ReadoutHandle or OverlayHandle, but value was ${sample?.let { it::class.simpleName } ?: "null"}",
                            el.line,
                            el.column,
                        )
                    }
                    @Suppress("UNCHECKED_CAST")
                    handle.value as Signal<Boolean>
                }
                else -> throw BlokMarkupException(
                    "<blok-if bind=\"$bindAttr\"> requires ReadoutHandle<Boolean> or OverlayHandle, but found ${handle::class.simpleName}",
                    el.line,
                    el.column,
                )
            }
            scope.recordBoundHandle(handle.id, nodeId)
            val content = compileChildren(scope, el.children, nodeIdStr, insideInlineContainer = false)
            return ConditionalNode(
                id = nodeId,
                condition = conditionSignal,
                content = content,
            )
        }

        private fun compileKeyed(
            scope: TopologyScope,
            el: MarkupAstNode.Element,
            nodeId: NodeId,
            nodeIdStr: String,
        ): SemanticNode {
            val bindAttr = el.attributes["bind"]
                ?: throw BlokMarkupException("<blok-keyed> requires a 'bind' attribute", el.line, el.column)
            val listHandle = requireHandle<ListHandle<*, *>>(bindAttr, "blok-keyed", el.line, el.column)
            scope.recordBoundHandle(listHandle.id, nodeId)
            val emptyMsg = el.attributes["empty"] ?: "No matching items."
            val capturedSurface: SurfaceContext = scope.surfaceContext
            val itemAst = el.children

            @Suppress("UNCHECKED_CAST")
            val typedList = listHandle as ListHandle<Any?, BlokContract>

            // Eagerly validate item template when at least one item is currently present.
            val currentItems = typedList.items.currentUntracked()
            if (currentItems.isNotEmpty()) {
                val sampleItem = currentItems.first()
                compileKeyedItem(
                    parentScope = scope,
                    typedList = typedList,
                    itemSignal = constSignal(sampleItem),
                    key = typedList.keyOf(sampleItem),
                    itemAst = itemAst,
                    nodeIdStr = nodeIdStr,
                    capturedSurface = capturedSurface,
                )
            }

            return KeyedListNode(
                id = nodeId,
                items = typedList.items,
                keyOf = typedList.keyOf,
                layout = LayoutKind.Stack,
                emptyMessage = emptyMsg,
                renderItem = { key, itemSignal ->
                    compileKeyedItem(
                        parentScope = scope,
                        typedList = typedList,
                        itemSignal = itemSignal,
                        key = key,
                        itemAst = itemAst,
                        nodeIdStr = nodeIdStr,
                        capturedSurface = capturedSurface,
                    ).rootNode
                },
                boundHandleId = typedList.id,
                itemContractAudit = { key, itemSignal ->
                    compileKeyedItem(
                        parentScope = scope,
                        typedList = typedList,
                        itemSignal = itemSignal,
                        key = key,
                        itemAst = itemAst,
                        nodeIdStr = nodeIdStr,
                        capturedSurface = capturedSurface,
                    )
                },
            )
        }

        private fun compileKeyedItem(
            parentScope: TopologyScope,
            typedList: ListHandle<Any?, BlokContract>,
            itemSignal: Signal<Any?>,
            key: String,
            itemAst: List<MarkupAstNode>,
            nodeIdStr: String,
            capturedSurface: SurfaceContext,
        ): KeyedItemAuditResult {
            val guardFactory = parentScope.activeGuardFactory()
            val itemContract = typedList.resolveItemContract(
                key = key,
                item = itemSignal,
                fallbackGuardFactory = guardFactory,
            )
            val itemScope = TopologyScope(
                id = "$nodeIdStr.item.$key",
                theme = parentScope.theme,
                contract = itemContract,
                projectionId = parentScope.projectionId,
                title = parentScope.title,
                themeMode = parentScope.themeMode,
                initialSurfaceContext = capturedSurface,
                guardFactory = guardFactory,
                sharedBoundHandles = linkedMapOf(),
                sharedMountedContractScopes = mutableListOf(),
                media = parentScope.media,
            )
            val itemCompiler = TemplateCompiler(contract = itemContract, rootId = "$rootId.$key")
            val compiled = itemCompiler.compileChildren(
                scope = itemScope,
                nodes = itemAst,
                pathPrefix = "$nodeIdStr.item.$key",
                insideInlineContainer = false,
            )
            val rootNode = compiled.singleOrNull() ?: PrimitiveElementNode(
                id = NodeId("$nodeIdStr.item.$key"),
                tag = "div",
                classes = listOf("blok-keyed-item"),
                surfaceContext = capturedSurface,
                children = compiled,
            )
            return KeyedItemAuditResult(
                rootNode = rootNode,
                itemContract = itemContract,
                boundHandles = itemScope.boundHandlesSnapshot(),
                mountedScopes = itemScope.mountedContractScopesSnapshot(),
            )
        }

        private fun compilePassThroughHtml(
            scope: TopologyScope,
            el: MarkupAstNode.Element,
            nodeId: NodeId,
            nodeIdStr: String,
        ): SemanticNode {
            val isInlineContainer = el.tag in INLINE_TEXT_TAGS
            val children = compileChildren(scope, el.children, nodeIdStr, insideInlineContainer = isInlineContainer)
            return PrimitiveElementNode(
                id = nodeId,
                tag = el.tag,
                role = el.attributes["role"],
                classes = parseClasses(el),
                staticAttrs = passThroughAttrs(el, exclude = setOf("class", "role", "id")),
                surfaceContext = scope.surfaceContext,
                accessibleLabel = el.attributes["aria-label"],
                children = children,
            )
        }

        private fun compileInterpolatedText(
            scope: TopologyScope,
            textNodeId: NodeId,
            text: String,
            line: Int,
            column: Int,
        ): Signal<String> {
            val firstIdx = text.indexOf("{{")
            if (firstIdx < 0) {
                return constSignal(text)
            }
            val segments = mutableListOf<TextSegment>()
            var cursor = 0
            while (cursor < text.length) {
                val start = text.indexOf("{{", cursor)
                if (start < 0) {
                    val tail = text.substring(cursor)
                    if (tail.isNotEmpty()) {
                        segments.add(TextSegment.Literal(tail))
                    }
                    break
                }
                if (start > cursor) {
                    segments.add(TextSegment.Literal(text.substring(cursor, start)))
                }
                val end = text.indexOf("}}", start + 2)
                if (end < 0) {
                    throw BlokMarkupException("Unclosed '{{' interpolation in text", line, column)
                }
                val expr = text.substring(start + 2, end).trim()
                if (expr.isBlank()) {
                    throw BlokMarkupException("Empty '{{}}' interpolation in text", line, column)
                }
                val readout = requireHandle<ReadoutHandle<*>>(expr, "interpolation '{{$expr}}'", line, column)
                scope.recordBoundHandle(readout.id, textNodeId)
                segments.add(TextSegment.Readout(readout))
                cursor = end + 2
            }

            if (segments.size == 1 && segments[0] is TextSegment.Readout) {
                val single = segments[0] as TextSegment.Readout
                return readoutAsStringSignal(single.handle)
            }
            return InterpolatedMarkupSignal(segments)
        }

        private fun lookupHandle(bindId: String, line: Int, column: Int): ContractHandle {
            if (bindId.isBlank()) {
                throw BlokMarkupException("Handle 'bind' attribute must not be blank", line, column)
            }
            return contract.handles[HandleId(bindId)]
                ?: throw BlokMarkupException(
                    "Unknown contract handle '$bindId' (available: ${contract.handles.keys.joinToString { it.value }})",
                    line,
                    column,
                )
        }

        private inline fun <reified H : ContractHandle> requireHandle(
            bindId: String,
            contextName: String,
            line: Int,
            column: Int,
        ): H {
            val handle = lookupHandle(bindId, line, column)
            if (handle !is H) {
                throw BlokMarkupException(
                    "Handle '$bindId' bound to $contextName must be ${H::class.simpleName}, but was ${handle::class.simpleName}",
                    line,
                    column,
                )
            }
            return handle
        }

        private fun parseSurfaceTone(value: String, line: Int, column: Int): SurfaceTone =
            when (value.lowercase()) {
                "canvas" -> SurfaceTone.Canvas
                "surface", "surface1", "surface-1" -> SurfaceTone.Surface1
                "surface2", "surface-2" -> SurfaceTone.Surface2
                "elevated" -> SurfaceTone.Elevated
                "neutral" -> SurfaceTone.Neutral
                "accent" -> SurfaceTone.Accent
                "brand-solid", "brandsolid" -> SurfaceTone.BrandSolid
                "info" -> SurfaceTone.Info
                "success" -> SurfaceTone.Success
                "warning" -> SurfaceTone.Warning
                "danger" -> SurfaceTone.Danger
                "cortex" -> SurfaceTone.Cortex
                else -> throw BlokMarkupException(
                    "Invalid <blok-surface tone=\"$value\">; expected canvas, surface, elevated, accent, brand-solid, info, neutral, success, warning, danger, or cortex",
                    line,
                    column,
                )
            }

        private fun parseSpaceToken(value: String, line: Int, column: Int): SpaceToken =
            when (value.lowercase()) {
                "none" -> SpaceToken.None
                "xs" -> SpaceToken.Xs
                "sm" -> SpaceToken.Sm
                "md" -> SpaceToken.Md
                "lg" -> SpaceToken.Lg
                "xl" -> SpaceToken.Xl
                "xxl" -> SpaceToken.Xxl
                else -> throw BlokMarkupException(
                    "Invalid spacing token '$value'; expected none, xs, sm, md, lg, xl, or xxl",
                    line,
                    column,
                )
            }

        private fun parseClasses(el: MarkupAstNode.Element): List<String> =
            el.attributes["class"]?.split(' ')?.filter { it.isNotBlank() }.orEmpty()

        private fun passThroughAttrs(el: MarkupAstNode.Element, exclude: Set<String>): Map<String, String> =
            el.attributes.filterKeys { it !in exclude }
    }

    private sealed interface TextSegment {
        data class Literal(val text: String) : TextSegment
        data class Readout(val handle: ReadoutHandle<*>) : TextSegment
    }

    private class MappedMarkupSignal<S, T>(
        private val source: Signal<S>,
        override val label: String,
        private val transform: (S) -> T,
    ) : Signal<T> {
        @BlokInternal
        override val signalId: String
            get() = "markup:${source.signalId}"

        override fun currentUntracked(): T = transform(source.currentUntracked())

        @BlokInternal
        override fun readTracked(scope: ReadScope): T = with(scope) { transform(source.value) }
    }

    private class InterpolatedMarkupSignal(
        private val segments: List<TextSegment>,
    ) : Signal<String> {
        @BlokInternal
        override val signalId: String = "markup:interpolated"

        override val label: String = "interpolated"

        override fun currentUntracked(): String = renderSegments { formatReadout(it) }

        @BlokInternal
        override fun readTracked(scope: ReadScope): String = with(scope) {
            renderSegments { formatReadoutTracked(it) }
        }

        private inline fun renderSegments(formatSegment: (ReadoutHandle<*>) -> String): String = buildString {
            for (segment in segments) {
                when (segment) {
                    is TextSegment.Literal -> append(segment.text)
                    is TextSegment.Readout -> append(formatSegment(segment.handle))
                }
            }
        }
    }

    private fun <T> readoutAsStringSignal(handle: ReadoutHandle<T>): Signal<String> =
        MappedMarkupSignal(handle.value, handle.id.value, handle.formatter)

    private fun <T> formatReadout(handle: ReadoutHandle<T>): String =
        handle.formatter(handle.value.currentUntracked())

    private fun <T> ReadScope.formatReadoutTracked(handle: ReadoutHandle<T>): String =
        handle.formatter(handle.value.value)

    private fun invertSignal(source: Signal<Boolean>): Signal<Boolean> =
        MappedMarkupSignal(source, "${source.label}:inverted") { !it }

    private fun combineMarkupActionDisabled(
        additionalEnabled: Signal<Boolean>?,
        pending: Signal<Boolean>?,
    ): Signal<Boolean>? = when {
        additionalEnabled == null && pending == null -> null
        additionalEnabled != null && pending == null -> invertSignal(additionalEnabled)
        additionalEnabled == null && pending != null -> pending
        else -> object : Signal<Boolean> {
            @BlokInternal
            override val signalId: String
                get() = "markup-disabled:${additionalEnabled!!.signalId}:${pending!!.signalId}"

            override val label: String
                get() = "${additionalEnabled!!.label}/${pending!!.label}"

            override fun currentUntracked(): Boolean =
                !additionalEnabled!!.currentUntracked() || pending!!.currentUntracked()

            @BlokInternal
            override fun readTracked(scope: ReadScope): Boolean = with(scope) {
                !additionalEnabled!!.value || pending!!.value
            }
        }
    }

    private fun invokeRangeChange(handle: RangeFieldHandle<*>, raw: String): Any {
        val parsed = raw.trim().toIntOrNull()
            ?: raw.trim().toDoubleOrNull()?.roundToInt()
            ?: handle.value.currentUntracked()
        return handle.onChange(parsed.coerceIn(handle.min, handle.max))
    }

    private fun normalizeTextWhitespace(
        text: String,
        isFirst: Boolean,
        isLast: Boolean,
        insideInlineContainer: Boolean,
    ): String {
        val collapsed = text.replace(WHITESPACE_RUN_REGEX, " ")
        return when {
            !insideInlineContainer -> collapsed.trim()
            isFirst && isLast -> collapsed.trim()
            isFirst -> collapsed.trimStart()
            isLast -> collapsed.trimEnd()
            else -> collapsed
        }
    }

    private val WHITESPACE_RUN_REGEX = Regex("\\s+")

    private fun decodeEntities(text: String): String {
        if ('&' !in text) return text
        val sb = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            if (text[i] == '&') {
                val semi = text.indexOf(';', i + 1)
                if (semi > i + 1 && semi - i <= 10) {
                    val entity = text.substring(i + 1, semi)
                    val decoded = when (entity) {
                        "amp" -> "&"
                        "lt" -> "<"
                        "gt" -> ">"
                        "quot" -> "\""
                        "apos", "#39" -> "'"
                        else -> decodeNumericEntity(entity)
                    }
                    if (decoded != null) {
                        sb.append(decoded)
                        i = semi + 1
                        continue
                    }
                }
            }
            sb.append(text[i])
            i++
        }
        return sb.toString()
    }

    private fun decodeNumericEntity(entity: String): String? {
        if (!entity.startsWith("#")) return null
        val codePoint = if (entity.startsWith("#x", ignoreCase = true)) {
            entity.substring(2).toIntOrNull(16)
        } else {
            entity.substring(1).toIntOrNull(10)
        } ?: return null
        if (codePoint !in 1..0xFFFF) return null
        return Char(codePoint).toString()
    }
}

/**
 * Compiles a declarative Blok HTML-like [template] against [contract] into `:blok-core`
 * [SemanticNode]s attached to this [TopologyScope] under node ID [id].
 *
 * @param id Stable node identifier for the compiled markup root wrapper.
 * @param contract [BlokContract] validating every directive binding and interpolation in [template].
 * @param template Declarative Blok markup template string.
 * @throws BlokMarkupException if [template] fails lexical parsing, allowlist checks, or contract verification.
 */
fun TopologyScope.blokMarkup(
    id: String,
    contract: BlokContract,
    template: String,
) {
    BlokMarkupCompiler.compile(this, id, contract, template)
}
