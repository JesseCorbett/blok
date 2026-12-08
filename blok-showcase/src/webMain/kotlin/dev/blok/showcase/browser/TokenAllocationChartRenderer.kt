package dev.blok.showcase.browser

import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.ReadScope
import dev.blok.runtime.browser.WebIslandRenderer
import dev.blok.showcase.model.AegisIntent
import dev.blok.showcase.model.TokenChartProps
import dev.blok.showcase.model.WorkstreamStatus
import dev.blok.topology.IslandMountHandle
import dev.blok.topology.SemanticIslandNode
import kotlinx.browser.document
import org.w3c.dom.Element
import org.w3c.dom.HTMLElement
import org.w3c.dom.events.KeyboardEvent

/**
 * Shared browser [WebIslandRenderer] (Kotlin/JS & Kotlin/WasmJs) for the
 * `token-allocation-chart` [SemanticIslandNode].
 *
 * Renders an interactive, WCAG-accessible SVG bar breakdown of cluster token usage
 * where clicking or activating any bar filters workstreams by that module.
 */
object TokenAllocationChartRenderer : WebIslandRenderer<TokenChartProps> {

    private const val SVG_NS = "http://www.w3.org/2000/svg"

    override fun mount(
        host: HTMLElement,
        node: SemanticIslandNode<TokenChartProps>,
        chronicle: Chronicle,
        dispatchIntent: (Any) -> Unit,
    ): IslandMountHandle {
        val canvas = document.createElement("div") as HTMLElement
        canvas.className = "blok-stack"
        canvas.setAttribute("data-blok-island-canvas", node.manifest.islandType)
        host.appendChild(canvas)

        return object : IslandMountHandle {
            override fun patch(readScope: ReadScope) {
                val props = with(readScope) { node.props.value }
                val summary = with(readScope) { node.summaryText.value }
                renderChart(canvas, props, summary, dispatchIntent)
            }

            override fun dispose() {
                canvas.textContent = ""
                canvas.parentNode?.removeChild(canvas)
            }
        }
    }

    private fun renderChart(
        canvas: HTMLElement,
        props: TokenChartProps,
        summary: String,
        dispatchIntent: (Any) -> Unit,
    ) {
        canvas.textContent = ""

        val headerRow = document.createElement("div") as HTMLElement
        headerRow.className = "blok-row"
        val caption = document.createElement("p") as HTMLElement
        caption.className = "blok-subtitle"
        caption.textContent = "$summary (Click any bar to filter by module)"
        headerRow.appendChild(caption)
        if (props.selectedQuery.isNotBlank()) {
            val clearBtn = document.createElement("button") as HTMLElement
            clearBtn.className = "blok-btn blok-row-end"
            clearBtn.setAttribute("type", "button")
            clearBtn.setAttribute("data-tone", "neutral")
            clearBtn.setAttribute("aria-label", "Clear chart module filter '${props.selectedQuery}'")
            clearBtn.textContent = "Clear Chart Filter (${props.selectedQuery})"
            clearBtn.addEventListener("click", {
                dispatchIntent(AegisIntent.SetSearchQuery(""))
            })
            headerRow.appendChild(clearBtn)
        }
        canvas.appendChild(headerRow)

        val bars = props.bars
        val rowHeight = 32
        val topPad = 14
        val height = (topPad + bars.size * rowHeight + 16).coerceAtLeast(64)
        val labelWidth = 190.0
        val chartWidth = 360.0
        val maxVal = maxOf(
            props.maxBudget.coerceAtLeast(1),
            bars.maxOfOrNull { it.tokenCost } ?: 1,
        ).toDouble()

        val svg = svgEl("svg")
        svg.setAttribute("viewBox", "0 0 640 $height")
        svg.setAttribute("width", "100%")
        svg.setAttribute("role", "img")
        svg.setAttribute("aria-label", summary)
        svg.setAttribute("style", "display:block;max-inline-size:100%;overflow:visible;")

        bars.forEachIndexed { idx, bar ->
            val y = topPad + idx * rowHeight
            val barWidth = ((bar.tokenCost.toDouble() / maxVal) * chartWidth).coerceIn(8.0, chartWidth)
            val isSelected = props.selectedQuery.equals(bar.moduleName, ignoreCase = true)
            val nextQuery = if (isSelected) "" else bar.moduleName

            val fillColor = when (bar.status) {
                WorkstreamStatus.InRelease -> "var(--blok-tone-success-accent)"
                WorkstreamStatus.Verified -> "var(--blok-tone-accent-accent)"
                WorkstreamStatus.Synthesizing -> "var(--blok-tone-warning-accent)"
                WorkstreamStatus.Queued -> "var(--blok-border-strong)"
                WorkstreamStatus.RolledBack -> "var(--blok-tone-danger-accent)"
            }

            val group = svgEl("g")
            group.setAttribute("role", "button")
            group.setAttribute("tabindex", "0")
            group.setAttribute(
                "aria-label",
                "Filter by ${bar.moduleName}: ${bar.title} (${bar.tokenCost} tokens, ${bar.status.name})",
            )
            group.setAttribute("style", "cursor:pointer;")

            val activate: () -> Unit = {
                dispatchIntent(AegisIntent.SetSearchQuery(nextQuery))
            }
            group.addEventListener("click", { activate() })
            group.addEventListener("keydown", { ev ->
                val key = (ev as? KeyboardEvent)?.key
                if (key == "Enter" || key == " ") {
                    ev.preventDefault()
                    activate()
                }
            })

            val label = svgEl("text")
            label.setAttribute("x", "0")
            label.setAttribute("y", "${y + 15}")
            label.setAttribute("fill", "var(--blok-ink-primary)")
            label.setAttribute("font-size", "12")
            label.setAttribute("font-family", "var(--blok-font-mono)")
            label.textContent = "${bar.id} (${bar.moduleName})"
            group.appendChild(label)

            val track = svgEl("rect")
            track.setAttribute("x", "$labelWidth")
            track.setAttribute("y", "${y + 2}")
            track.setAttribute("width", "$chartWidth")
            track.setAttribute("height", "18")
            track.setAttribute("rx", "4")
            track.setAttribute("fill", "var(--blok-surface-2)")
            if (isSelected) {
                track.setAttribute("stroke", "var(--blok-focus-ring)")
                track.setAttribute("stroke-width", "2")
            }
            group.appendChild(track)

            val rect = svgEl("rect")
            rect.setAttribute("x", "$labelWidth")
            rect.setAttribute("y", "${y + 2}")
            rect.setAttribute("width", "$barWidth")
            rect.setAttribute("height", "18")
            rect.setAttribute("rx", "4")
            rect.setAttribute("fill", fillColor)
            if (!bar.consumesBudget) {
                rect.setAttribute("fill-opacity", "0.55")
            }
            group.appendChild(rect)

            val costText = svgEl("text")
            costText.setAttribute("x", "${labelWidth + chartWidth + 10}")
            costText.setAttribute("y", "${y + 15}")
            costText.setAttribute("fill", "var(--blok-ink-secondary)")
            costText.setAttribute("font-size", "12")
            costText.setAttribute("font-family", "var(--blok-font-mono)")
            val budgetTag = if (bar.consumesBudget) "" else " (queued)"
            costText.textContent = "${bar.tokenCost / 1000}k$budgetTag"
            group.appendChild(costText)

            svg.appendChild(group)
        }

        canvas.appendChild(svg)
    }

    private fun svgEl(tag: String): Element = document.createElementNS(SVG_NS, tag)
}
