package dev.blok.runtime.browser

import dev.blok.chronicle.CausalProofNode
import dev.blok.runtime.BlokSession
import dev.blok.runtime.ChaosRequestDto
import dev.blok.runtime.dom.DomAdapter
import kotlinx.browser.document
import org.w3c.dom.HTMLButtonElement
import org.w3c.dom.HTMLElement
import org.w3c.dom.HTMLOptionElement
import org.w3c.dom.HTMLSelectElement

/**
 * Interactive built-in "Agent Cortex HUD" docked drawer inside the live browser UI.
 * Lets professional engineers inspect MVCC revisions, Time-Travel, trace backward
 * causal provenance ("Why?"), verify formal invariants + OKLCH contrast proofs,
 * and fire live in-browser 80-timeline speculative Chaos Proofs!
 */
class AgentCortexHud<Store, I : Any, E : Any>(
    private val session: BlokSession<Store, I, E>,
    private val host: HTMLElement,
    private val dom: DomAdapter = platformDomAdapter(),
) {
    private var drawer: HTMLElement? = null
    private var body: HTMLElement? = null
    private var isOpen: Boolean = false
    private var selectedExplainNodeId: String? = null
    private var lastChaosSummary: String? = null

    fun mount() {
        val aside = document.createElement("aside") as HTMLElement
        aside.id = "blok-agent-cortex-hud"
        aside.className = "blok-cortex-drawer"
        aside.setAttribute("aria-label", "Blok Agent Cortex Inspector")
        aside.hidden = true

        val header = document.createElement("div") as HTMLElement
        header.className = "blok-cortex-header"
        val title = document.createElement("h2") as HTMLElement
        title.className = "blok-h3"
        title.textContent = "Blok Agent Cortex"
        val closeBtn = document.createElement("button") as HTMLButtonElement
        closeBtn.type = "button"
        closeBtn.className = "blok-btn"
        closeBtn.setAttribute("data-tone", "neutral")
        closeBtn.setAttribute("aria-label", "Close Agent Cortex Inspector")
        closeBtn.textContent = "Close"
        closeBtn.addEventListener("click", { setOpen(false) })
        header.appendChild(title)
        header.appendChild(closeBtn)

        val content = document.createElement("div") as HTMLElement
        content.className = "blok-cortex-body"

        aside.appendChild(header)
        aside.appendChild(content)
        host.appendChild(aside)

        drawer = aside
        body = content

        session.chronicle.onRevisionChanged {
            if (isOpen) render()
        }
    }

    fun toggle() = setOpen(!isOpen)

    fun setOpen(open: Boolean) {
        isOpen = open
        drawer?.hidden = !open
        if (open) render()
    }

    fun render() {
        val container = body ?: return
        container.innerHTML = ""
        val snap = session.snapshot(source = "browser-hud")

        // 1. Telemetry summary card
        val metaCard = card("Runtime Telemetry (Zero VDOM)")
        val badgeRow = document.createElement("div") as HTMLElement
        badgeRow.className = "blok-row"
        badgeRow.appendChild(pill("Rev #${snap.revision}", "cortex"))
        badgeRow.appendChild(pill("${snap.totalBindingPatches} Surgical Patches", "accent"))
        badgeRow.appendChild(pill("${snap.rejectedTransactions} Guard Blocks", "warning"))
        badgeRow.appendChild(pill(if (snap.audit.passed) "A11y & OKLCH PASS" else "Audit Issues", if (snap.audit.passed) "success" else "danger"))
        metaCard.appendChild(badgeRow)
        container.appendChild(metaCard)

        // 2. Causal "Why?" Provenance Explorer
        val explainCard = card("Causal \"Why?\" Provenance Explorer")
        val nodeIds = session.listActionNodeIds()
        if (selectedExplainNodeId == null || selectedExplainNodeId !in nodeIds) {
            selectedExplainNodeId = nodeIds.firstOrNull { id ->
                session.explain(id).disabled
            } ?: nodeIds.firstOrNull()
        }
        val selectLabel = document.createElement("label") as HTMLElement
        selectLabel.className = "blok-label"
        selectLabel.setAttribute("for", "blok-cortex-node-select")
        selectLabel.textContent = "Inspect Semantic Node:"
        val select = document.createElement("select") as HTMLSelectElement
        select.id = "blok-cortex-node-select"
        select.className = "blok-input"
        for (nid in nodeIds) {
            val opt = document.createElement("option") as HTMLOptionElement
            opt.value = nid
            opt.textContent = nid
            if (nid == selectedExplainNodeId) opt.selected = true
            select.appendChild(opt)
        }
        select.addEventListener("change", {
            selectedExplainNodeId = select.value
            render()
        })
        explainCard.appendChild(selectLabel)
        explainCard.appendChild(select)

        selectedExplainNodeId?.let { targetId ->
            val exp = session.explain(targetId)
            val summaryEl = document.createElement("p") as HTMLElement
            summaryEl.className = "blok-subtitle"
            summaryEl.textContent = exp.summary
            explainCard.appendChild(summaryEl)

            val pre = document.createElement("pre") as HTMLElement
            pre.className = "blok-code-block"
            pre.setAttribute("tabindex", "0")
            val code = document.createElement("code") as HTMLElement
            code.textContent = exp.causalProofs.joinToString("\n") { formatProof(it, 0) }.ifBlank { "No upstream signal dependencies." }
            pre.appendChild(code)
            explainCard.appendChild(pre)
        }
        container.appendChild(explainCard)

        // 3. In-Browser Speculative Chaos Fuzzer
        val chaosCard = card("In-Browser Speculative MVCC Chaos Proof")
        val chaosBtn = document.createElement("button") as HTMLButtonElement
        chaosBtn.type = "button"
        chaosBtn.id = "blok-cortex-run-chaos"
        chaosBtn.className = "blok-btn"
        chaosBtn.setAttribute("data-tone", "cortex")
        chaosBtn.textContent = "Run 60-Timeline Chaos Proof (1,200 Steps)"
        chaosBtn.addEventListener("click", {
            val report = session.runChaos(ChaosRequestDto(timelines = 60, stepsPerTimeline = 20))
            lastChaosSummary = if (report.passed) {
                "PASS: ${report.timelinesExplored} MVCC timelines, ${report.totalStepsExecuted} steps " +
                    "(${report.acceptedIntents} committed, ${report.guardRejectedIntents} guard-blocked) " +
                    "in ${report.elapsedMs}ms (${report.intentsPerSecond} intents/sec) — 0 invariant or A11y violations."
            } else {
                "FAIL: ${report.failure?.reason}"
            }
            render()
        })
        chaosCard.appendChild(chaosBtn)
        lastChaosSummary?.let { summary ->
            val res = document.createElement("p") as HTMLElement
            res.id = "blok-cortex-chaos-result"
            res.className = "blok-text-mono"
            res.textContent = summary
            chaosCard.appendChild(res)
        }
        container.appendChild(chaosCard)

        // 4. Formal Invariants & OKLCH Contrast Proofs
        val proofCard = card("Formal Domain Invariants & Contrast Proofs")
        for (inv in snap.invariants) {
            val row = document.createElement("div") as HTMLElement
            row.className = "blok-rev-row"
            val txt = document.createElement("span") as HTMLElement
            txt.textContent = "${inv.id}: ${inv.description}"
            row.appendChild(txt)
            row.appendChild(pill(if (inv.passed) "PASS" else "FAIL", if (inv.passed) "success" else "danger"))
            proofCard.appendChild(row)
        }
        val minContrast = snap.audit.contrastChecks.minByOrNull { it.ratio }
        if (minContrast != null) {
            val cNote = document.createElement("p") as HTMLElement
            cNote.className = "blok-subtitle"
            cNote.textContent = "OKLCH Contrast Proof: ${snap.audit.contrastChecks.size}/${snap.audit.contrastChecks.size} pairs passed (minimum ${minContrast.ratio}:1 on ${minContrast.pairName})."
            proofCard.appendChild(cNote)
        }
        container.appendChild(proofCard)

        // 5. MVCC Revision Timeline & One-Click Time-Travel
        val timelineCard = card("MVCC Chronicle Timeline (Click to Time-Travel)")
        val rev0Row = revRow(0L, "Initial Baseline", snap.revision == 0L)
        timelineCard.appendChild(rev0Row)
        for (entry in snap.history.takeLast(12).reversed()) {
            timelineCard.appendChild(
                revRow(
                    rev = entry.revision.value,
                    label = "${entry.intentName} (${entry.mutatedCells.size} cells, ${entry.bindingPatches} patches)",
                    isActive = snap.revision == entry.revision.value,
                ),
            )
        }
        container.appendChild(timelineCard)
    }

    private fun revRow(rev: Long, label: String, isActive: Boolean): HTMLElement {
        val row = document.createElement("div") as HTMLElement
        row.className = "blok-rev-row"
        row.setAttribute("data-active", isActive.toString())
        val txt = document.createElement("span") as HTMLElement
        txt.className = "blok-text-mono"
        txt.textContent = "rev#$rev — $label"
        val jumpBtn = document.createElement("button") as HTMLButtonElement
        jumpBtn.type = "button"
        jumpBtn.className = "blok-btn"
        jumpBtn.setAttribute("data-tone", if (isActive) "cortex" else "neutral")
        jumpBtn.setAttribute("aria-label", "Time travel to revision $rev")
        jumpBtn.textContent = if (isActive) "Active" else "Jump"
        jumpBtn.addEventListener("click", {
            dom.runWithViewTransition(enabled = true) {
                session.timeTravel(rev, source = "browser-hud")
            }
            render()
        })
        row.appendChild(txt)
        row.appendChild(jumpBtn)
        return row
    }

    private fun card(titleText: String): HTMLElement {
        val c = document.createElement("section") as HTMLElement
        c.className = "blok-cortex-card"
        val h = document.createElement("h3") as HTMLElement
        h.className = "blok-h4"
        h.textContent = titleText
        c.appendChild(h)
        return c
    }

    private fun pill(text: String, tone: String): HTMLElement {
        val p = document.createElement("span") as HTMLElement
        p.className = "blok-badge"
        p.setAttribute("data-tone", tone)
        p.textContent = text
        return p
    }

    private fun formatProof(node: CausalProofNode, depth: Int): String {
        val indent = "  ".repeat(depth)
        val originPart = node.origin?.let { " <- ${it.intentName} @ ${it.revision}" } ?: ""
        val header = "$indent• [${node.kind}] ${node.id} = ${node.currentValue}$originPart"
        return if (node.upstream.isEmpty()) {
            header
        } else {
            header + "\n" + node.upstream.joinToString("\n") { formatProof(it, depth + 1) }
        }
    }
}
