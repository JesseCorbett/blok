package dev.blok.docs

import dev.blok.chronicle.Cell
import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.Computed
import dev.blok.chronicle.InvariantVerdict
import dev.blok.chronicle.KeyedSignal
import dev.blok.chronicle.asSignal
import dev.blok.chronicle.constSignal
import dev.blok.contract.ActionHandle
import dev.blok.contract.BlokContract
import dev.blok.contract.ProjectionId
import dev.blok.contract.RangeFieldHandle
import dev.blok.contract.ReadoutHandle
import dev.blok.components.BadgeTone
import dev.blok.components.alertBanner
import dev.blok.components.metricCard
import dev.blok.components.progressBar
import dev.blok.components.statusBadge
import dev.blok.primitives.ButtonVariant
import dev.blok.primitives.TextEmphasis
import dev.blok.primitives.TextTone
import dev.blok.primitives.button
import dev.blok.primitives.column
import dev.blok.primitives.grid
import dev.blok.primitives.heading
import dev.blok.primitives.rangeInput
import dev.blok.primitives.row
import dev.blok.primitives.surface
import dev.blok.primitives.svg
import dev.blok.primitives.text
import dev.blok.runtime.BlokSession
import dev.blok.spec.AutoIntentCatalogBuilder
import dev.blok.spec.AutoIntentCodec
import dev.blok.spec.BlokDefinition
import dev.blok.spec.BlokStore
import dev.blok.style.FlexAlign
import dev.blok.style.FlexJustify
import dev.blok.style.Px
import dev.blok.style.RepeatAutoFit
import dev.blok.style.Rem
import dev.blok.style.Space
import dev.blok.style.SpaceToken
import dev.blok.style.StyleModifier
import dev.blok.style.SurfaceTone
import dev.blok.style.ThemeMode
import kotlinx.browser.window
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.w3c.dom.HTMLElement
import org.w3c.dom.events.Event

@Serializable
sealed interface QuotaIntent {
    @Serializable
    @SerialName("SetGpu")
    data class SetGpu(val pct: Int) : QuotaIntent

    @Serializable
    @SerialName("SetCpu")
    data class SetCpu(val pct: Int) : QuotaIntent

    @Serializable
    @SerialName("SetMem")
    data class SetMem(val pct: Int) : QuotaIntent

    @Serializable
    @SerialName("ApplyBalanced")
    data object ApplyBalanced : QuotaIntent

    @Serializable
    @SerialName("ApplyAiBurst")
    data object ApplyAiBurst : QuotaIntent

    @Serializable
    @SerialName("ResetQuota")
    data object ResetQuota : QuotaIntent

    @Serializable
    @SerialName("TestOvercommit")
    data object TestOvercommit : QuotaIntent

    @Serializable
    @SerialName("SetThemeMode")
    data class SetThemeMode(val mode: ThemeMode) : QuotaIntent
}

class QuotaStore(
    chronicle: Chronicle,
    initialThemeMode: ThemeMode,
) : BlokStore(chronicle, "quota") {
    val themeMode: Cell<ThemeMode> by cell(initialThemeMode)
    val gpuPct: Cell<Int> by cell(40)
    val cpuPct: Cell<Int> by cell(30)
    val memPct: Cell<Int> by cell(20)
    val revisionStep: Cell<Int> by cell(0)
    val policyNote: Cell<String> by cell("All invariants satisfied: 90% allocated, 10% headroom.")

    val totalPct: Computed<Int> by computed { gpuPct.value + cpuPct.value + memPct.value }
    val headroomPct: Computed<Int> by computed { (100 - totalPct.value).coerceAtLeast(0) }
    val gpuDisplay: Computed<String> by computed { "${gpuPct.value}%" }
    val cpuDisplay: Computed<String> by computed { "${cpuPct.value}%" }
    val memDisplay: Computed<String> by computed { "${memPct.value}%" }
    val totalDisplay: Computed<String> by computed { "${totalPct.value}% / 100% (${headroomPct.value}% free)" }

    val gpuWidthAttr: Computed<String?> by computed { "${(gpuPct.value * 4).coerceIn(0, 400)}" }
    val cpuXAttr: Computed<String?> by computed { "${(gpuPct.value * 4).coerceIn(0, 400)}" }
    val cpuWidthAttr: Computed<String?> by computed { "${(cpuPct.value * 4).coerceIn(0, 400)}" }
    val memXAttr: Computed<String?> by computed { "${((gpuPct.value + cpuPct.value) * 4).coerceIn(0, 400)}" }
    val memWidthAttr: Computed<String?> by computed { "${(memPct.value * 4).coerceIn(0, 400)}" }
    val svgSummaryLabel: Computed<String> by computed {
        "GPU ${gpuPct.value}% · CPU ${cpuPct.value}% · MEM ${memPct.value}% · Free ${headroomPct.value}%"
    }

    val invariantBadgeSignal: KeyedSignal<String> =
        chronicle.keyedSignal("quota.inv.badge", "PASS · 90% <= 100%", "Invariant Badge")
    val revisionBadgeSignal: KeyedSignal<String> =
        chronicle.keyedSignal("quota.rev.badge", "rev #0 · 0 rejected", "Revision Counter")
    val liveStatusSignal: KeyedSignal<String> =
        chronicle.keyedSignal("quota.live.status", "All invariants satisfied: 90% allocated, 10% headroom.", "Live Status")
}

class QuotaContract(store: QuotaStore) : BlokContract() {
    val gpuSlider: RangeFieldHandle<QuotaIntent> = rangeField<QuotaIntent>(
        id = "quota.gpu",
        value = store.gpuPct,
        min = 0,
        max = 100,
        step = 5,
        description = "GPU compute allocation percent",
        onChange = { QuotaIntent.SetGpu(it) },
    )
    val cpuSlider: RangeFieldHandle<QuotaIntent> = rangeField<QuotaIntent>(
        id = "quota.cpu",
        value = store.cpuPct,
        min = 0,
        max = 100,
        step = 5,
        description = "CPU worker allocation percent",
        onChange = { QuotaIntent.SetCpu(it) },
    )
    val memSlider: RangeFieldHandle<QuotaIntent> = rangeField<QuotaIntent>(
        id = "quota.mem",
        value = store.memPct,
        min = 0,
        max = 100,
        step = 5,
        description = "Memory pool allocation percent",
        onChange = { QuotaIntent.SetMem(it) },
    )
    val balancedPreset: ActionHandle<QuotaIntent> = action<QuotaIntent>(
        id = "quota.preset.balanced",
        description = "Apply 35/35/20 balanced allocation",
        intent = { QuotaIntent.ApplyBalanced },
    )
    val aiBurstPreset: ActionHandle<QuotaIntent> = action<QuotaIntent>(
        id = "quota.preset.aiburst",
        description = "Apply 65/20/15 AI burst allocation",
        intent = { QuotaIntent.ApplyAiBurst },
    )
    val resetPreset: ActionHandle<QuotaIntent> = action<QuotaIntent>(
        id = "quota.preset.reset",
        description = "Reset quota allocation to 40/30/20",
        intent = { QuotaIntent.ResetQuota },
    )
    val testOvercommit: ActionHandle<QuotaIntent> = action<QuotaIntent>(
        id = "quota.test.overcommit",
        autoGuard = false,
        showGuardHint = false,
        description = "Attempt invalid 115% allocation to demonstrate DomainInvariant rollback",
        intent = { QuotaIntent.TestOvercommit },
    )
    val totalReadout: ReadoutHandle<String> = readout(
        id = "quota.readout.total",
        value = store.totalDisplay,
        description = "Total cluster allocation readout",
    )
    val revisionReadout: ReadoutHandle<String> = readout(
        id = "quota.readout.revision",
        value = store.revisionBadgeSignal,
        description = "Chronicle revision and rejection counter",
    )
}

internal fun mountHeroQuotaApplet(hostEl: HTMLElement, initialThemeMode: ThemeMode): MountedApplet {
    val definition = createHeroQuotaDefinition(initialThemeMode)
    val session = BlokSession(definition)

    fun syncTelemetry(wasRejected: Boolean = false) {
        val store = session.store
        val rev = session.chronicle.currentRevision.value
        val rejected = session.chronicle.rejectedTransactionCount
        val total = session.chronicle.readNow { store.totalPct.value }
        val note = session.chronicle.readNow { store.policyNote.value }
        store.revisionBadgeSignal.updateValue("rev #$rev · $rejected rejected")
        if (wasRejected) {
            store.invariantBadgeSignal.updateValue("REJECTED (115% > 100%) · Rolled back")
            store.liveStatusSignal.updateValue(
                "DomainInvariant 'quota.total-max-100' rejected TestOvercommit (55+35+25=115% > 100%). State preserved at $total%.",
            )
        } else {
            val prefix = if (note.startsWith("Clamped")) "CLAMPED" else "PASS"
            store.invariantBadgeSignal.updateValue("$prefix · $total% <= 100%")
            store.liveStatusSignal.updateValue(note)
        }
    }

    var lastRejectedCount = session.chronicle.rejectedTransactionCount
    val unsubRev = session.chronicle.onRevisionChanged {
        lastRejectedCount = session.chronicle.rejectedTransactionCount
        syncTelemetry(wasRejected = false)
    }

    val refreshAfterDomEvent: (Event) -> Unit = {
        window.setTimeout({
            val currentRejected = session.chronicle.rejectedTransactionCount
            if (currentRejected > lastRejectedCount) {
                lastRejectedCount = currentRejected
                syncTelemetry(wasRejected = true)
            }
            null
        }, 0)
    }
    hostEl.addEventListener("click", refreshAfterDomEvent)
    hostEl.addEventListener("change", refreshAfterDomEvent)

    return mountAppletSession(
        hostEl = hostEl,
        session = session,
        onSetThemeMode = { mode -> session.dispatch(QuotaIntent.SetThemeMode(mode)) },
        onDisposeExtra = {
            unsubRev()
            hostEl.removeEventListener("click", refreshAfterDomEvent)
            hostEl.removeEventListener("change", refreshAfterDomEvent)
        },
    )
}

private fun createHeroQuotaDefinition(initialThemeMode: ThemeMode): BlokDefinition<QuotaStore, QuotaIntent, Unit> {
    val codec = AutoIntentCodec(QuotaIntent.serializer())
    val descriptors = AutoIntentCatalogBuilder<QuotaStore, QuotaIntent>(QuotaIntent.serializer())
        .provide<QuotaIntent.SetGpu>("Set GPU allocation") { listOf(QuotaIntent.SetGpu(50)) }
        .provide<QuotaIntent.SetCpu>("Set CPU allocation") { listOf(QuotaIntent.SetCpu(25)) }
        .provide<QuotaIntent.SetMem>("Set Memory allocation") { listOf(QuotaIntent.SetMem(15)) }
        .buildAndVerifyComplete()

    return BlokDefinition<QuotaStore, QuotaIntent, Unit>(
        id = "docs.hero-quota",
        description = "Interactive MVCC Resource Quota Allocator governed by Chronicle DomainInvariants.",
        theme = DocsAppletTheme,
        intentCodec = codec,
        createStore = { chronicle -> QuotaStore(chronicle, initialThemeMode) },
        intentDescriptors = descriptors,
        registerInvariants = { chronicle, store ->
            chronicle.registerInvariant(
                id = "quota.total-max-100",
                description = "GPU + CPU + Memory allocation must remain within 0..100%",
            ) {
                val g = store.gpuPct.value
                val c = store.cpuPct.value
                val m = store.memPct.value
                val sum = g + c + m
                if (g !in 0..100 || c !in 0..100 || m !in 0..100 || sum > 100) {
                    InvariantVerdict.Fail("Allocation $g% + $c% + $m% = $sum% exceeds 100% cap.")
                } else {
                    InvariantVerdict.Pass
                }
            }
        },
        transition = { store, intent ->
            when (intent) {
                is QuotaIntent.SetGpu -> {
                    val requested = intent.pct.coerceIn(0, 100)
                    val others = store.cpuPct.value + store.memPct.value
                    val clamped = requested.coerceAtMost((100 - others).coerceAtLeast(0))
                    store.gpuPct.set(clamped)
                    store.revisionStep.update { it + 1 }
                    val total = clamped + others
                    if (clamped < requested) {
                        store.policyNote.set("Clamped GPU $requested% -> $clamped% to enforce 100% total cap ($total% used).")
                    } else {
                        store.policyNote.set("All invariants satisfied: $total% allocated, ${100 - total}% headroom.")
                    }
                }
                is QuotaIntent.SetCpu -> {
                    val requested = intent.pct.coerceIn(0, 100)
                    val others = store.gpuPct.value + store.memPct.value
                    val clamped = requested.coerceAtMost((100 - others).coerceAtLeast(0))
                    store.cpuPct.set(clamped)
                    store.revisionStep.update { it + 1 }
                    val total = clamped + others
                    if (clamped < requested) {
                        store.policyNote.set("Clamped CPU $requested% -> $clamped% to enforce 100% total cap ($total% used).")
                    } else {
                        store.policyNote.set("All invariants satisfied: $total% allocated, ${100 - total}% headroom.")
                    }
                }
                is QuotaIntent.SetMem -> {
                    val requested = intent.pct.coerceIn(0, 100)
                    val others = store.gpuPct.value + store.cpuPct.value
                    val clamped = requested.coerceAtMost((100 - others).coerceAtLeast(0))
                    store.memPct.set(clamped)
                    store.revisionStep.update { it + 1 }
                    val total = clamped + others
                    if (clamped < requested) {
                        store.policyNote.set("Clamped Memory $requested% -> $clamped% to enforce 100% total cap ($total% used).")
                    } else {
                        store.policyNote.set("All invariants satisfied: $total% allocated, ${100 - total}% headroom.")
                    }
                }
                QuotaIntent.ApplyBalanced -> {
                    store.gpuPct.set(35)
                    store.cpuPct.set(35)
                    store.memPct.set(20)
                    store.revisionStep.update { it + 1 }
                    store.policyNote.set("Applied Balanced preset (35% GPU / 35% CPU / 20% Memory = 90%).")
                }
                QuotaIntent.ApplyAiBurst -> {
                    store.gpuPct.set(65)
                    store.cpuPct.set(20)
                    store.memPct.set(15)
                    store.revisionStep.update { it + 1 }
                    store.policyNote.set("Applied AI Burst preset (65% GPU / 20% CPU / 15% Memory = 100%).")
                }
                QuotaIntent.ResetQuota -> {
                    store.gpuPct.set(40)
                    store.cpuPct.set(30)
                    store.memPct.set(20)
                    store.revisionStep.update { it + 1 }
                    store.policyNote.set("Reset to baseline (40% GPU / 30% CPU / 20% Memory = 90%).")
                }
                QuotaIntent.TestOvercommit -> {
                    // Intentionally violates quota.total-max-100 (115% > 100%) so Chronicle rolls back atomically.
                    store.gpuPct.set(55)
                    store.cpuPct.set(35)
                    store.memPct.set(25)
                }
                is QuotaIntent.SetThemeMode -> store.themeMode.set(intent.mode)
            }
            emptyList()
        },
        titleSignal = { constSignal("Chronicle Quota Allocator") },
        themeModeSignal = { it.themeMode },
        contractFactory = { QuotaContract(it) },
        projections = mapOf(
            ProjectionId.Default to { store ->
                val c = contract as QuotaContract
                column("quota.root", gap = Space.Md) {
                    row("quota.header.row", justify = FlexJustify.Between, align = FlexAlign.Center) {
                        text(
                            "quota.subtitle",
                            "MVCC invariant: GPU + CPU + Memory <= 100%".asSignal,
                            tone = TextTone.Secondary,
                            emphasis = TextEmphasis.Caption,
                        )
                        row("quota.badges", gap = Space.Sm) {
                            statusBadge("quota.inv.badge", store.invariantBadgeSignal, tone = BadgeTone.Success.asSignal)
                            statusBadge("quota.rev.badge", store.revisionBadgeSignal, tone = BadgeTone.Info.asSignal)
                        }
                    }

                    surface("quota.bar.surface", tone = SurfaceTone.Surface1.asSignal, padding = Space.Md) {
                        column("quota.bar.col", gap = Space.Sm) {
                            row("quota.bar.head", justify = FlexJustify.Between) {
                                heading("quota.bar.title", level = 2, text = "Live Cluster Allocation".asSignal)
                                text("quota.total.readout", c.totalReadout, tone = TextTone.Accent, emphasis = TextEmphasis.Code)
                            }
                            svg(
                                id = "quota.stacked.svg",
                                viewBox = "0 0 400 28",
                                accessibleLabel = "Stacked GPU, CPU, and Memory quota allocation bar".asSignal,
                                blockSize = Px(28),
                            ) {
                                rect(x = "0", y = "2", width = "400", height = "24", rx = "6", fill = "var(--blok-surface-2)")
                                rect(
                                    x = "0",
                                    y = "2",
                                    height = "24",
                                    rx = "4",
                                    fill = "var(--blok-tone-accent-border)",
                                    dynamicAttrs = mapOf("width" to store.gpuWidthAttr),
                                )
                                rect(
                                    y = "2",
                                    height = "24",
                                    fill = "var(--blok-tone-success-border)",
                                    dynamicAttrs = mapOf(
                                        "x" to store.cpuXAttr,
                                        "width" to store.cpuWidthAttr,
                                    ),
                                )
                                rect(
                                    y = "2",
                                    height = "24",
                                    fill = "var(--blok-tone-warning-border)",
                                    dynamicAttrs = mapOf(
                                        "x" to store.memXAttr,
                                        "width" to store.memWidthAttr,
                                    ),
                                )
                                svgText(
                                    x = "200",
                                    y = "18",
                                    text = store.svgSummaryLabel,
                                    fill = "var(--blok-ink-primary)",
                                    fontSize = "11",
                                    textAnchor = "middle",
                                )
                            }
                            progressBar(
                                id = "quota.total.progress",
                                label = "Total Capacity Committed".asSignal,
                                value = store.totalPct,
                                max = 100.asSignal,
                                suffix = "%".asSignal,
                                tone = BadgeTone.Info.asSignal,
                            )
                        }
                    }

                    grid(
                        id = "quota.metrics.grid",
                        columns = RepeatAutoFit(Rem(11.0)),
                        gap = Space.Sm,
                    ) {
                        metricCard(
                            id = "quota.metric.gpu",
                            label = "GPU Pool".asSignal,
                            value = store.gpuDisplay,
                            detail = constSignal("Inference & training"),
                            tone = SurfaceTone.Surface1.asSignal,
                            badgeText = constSignal("ACCENT"),
                            badgeTone = BadgeTone.Info.asSignal,
                        )
                        metricCard(
                            id = "quota.metric.cpu",
                            label = "CPU Pool".asSignal,
                            value = store.cpuDisplay,
                            detail = constSignal("Control plane"),
                            tone = SurfaceTone.Surface1.asSignal,
                            badgeText = constSignal("COMPUTE"),
                            badgeTone = BadgeTone.Success.asSignal,
                        )
                        metricCard(
                            id = "quota.metric.mem",
                            label = "Memory Pool".asSignal,
                            value = store.memDisplay,
                            detail = constSignal("KV cache"),
                            tone = SurfaceTone.Surface1.asSignal,
                            badgeText = constSignal("RAM"),
                            badgeTone = BadgeTone.Warning.asSignal,
                        )
                    }

                    surface("quota.controls.surface", tone = SurfaceTone.Surface2.asSignal, padding = Space.Md) {
                        column("quota.controls.col", gap = Space.Sm) {
                            grid(
                                id = "quota.sliders.grid",
                                columns = RepeatAutoFit(Rem(12.0)),
                                gap = Space.Md,
                            ) {
                                rangeInput("quota.slider.gpu", c.gpuSlider, label = "GPU Allocation".asSignal, valueSuffix = "%".asSignal)
                                rangeInput("quota.slider.cpu", c.cpuSlider, label = "CPU Allocation".asSignal, valueSuffix = "%".asSignal)
                                rangeInput("quota.slider.mem", c.memSlider, label = "Memory Allocation".asSignal, valueSuffix = "%".asSignal)
                            }
                            row("quota.presets.row", gap = Space.Sm) {
                                button("quota.btn.balanced", c.balancedPreset, "Balanced".asSignal, variant = ButtonVariant.Secondary.asSignal)
                                button("quota.btn.aiburst", c.aiBurstPreset, "AI Burst".asSignal, variant = ButtonVariant.Primary.asSignal)
                                button("quota.btn.reset", c.resetPreset, "Reset".asSignal, variant = ButtonVariant.Ghost.asSignal)
                                button("quota.btn.overcommit", c.testOvercommit, "Test 115% Overcommit".asSignal, variant = ButtonVariant.Danger.asSignal)
                            }
                        }
                    }

                    alertBanner(
                        id = "quota.invariant.banner",
                        title = "Chronicle Invariant Guard".asSignal,
                        message = store.liveStatusSignal,
                        tone = BadgeTone.Info.asSignal,
                    )
                    text("quota.rev.footer", c.revisionReadout, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
                }
            },
        ),
    )
}
