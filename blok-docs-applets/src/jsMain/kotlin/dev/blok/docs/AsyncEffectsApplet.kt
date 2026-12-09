package dev.blok.docs

import dev.blok.chronicle.Cell
import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.Computed
import dev.blok.chronicle.KeyedSignal
import dev.blok.chronicle.asSignal
import dev.blok.chronicle.constSignal
import dev.blok.components.BadgeTone
import dev.blok.components.alertBanner
import dev.blok.components.metricCard
import dev.blok.components.statusBadge
import dev.blok.contract.ActionHandle
import dev.blok.contract.BlokContract
import dev.blok.contract.ProjectionId
import dev.blok.contract.RangeFieldHandle
import dev.blok.contract.ReadoutHandle
import dev.blok.effects.EffectRuntime
import dev.blok.primitives.ButtonVariant
import dev.blok.primitives.TextEmphasis
import dev.blok.primitives.TextTone
import dev.blok.primitives.button
import dev.blok.primitives.codeBlock
import dev.blok.primitives.column
import dev.blok.primitives.grid
import dev.blok.primitives.heading
import dev.blok.primitives.rangeInput
import dev.blok.primitives.row
import dev.blok.primitives.surface
import dev.blok.primitives.text
import dev.blok.runtime.BlokSession
import dev.blok.runtime.browser.SurgicalDomMount
import dev.blok.runtime.browser.asDomElement
import dev.blok.runtime.browser.platformDomAdapter
import dev.blok.runtime.flight.FlightRecorder
import dev.blok.runtime.flight.RuntimeMode
import dev.blok.spec.AutoIntentCatalogBuilder
import dev.blok.spec.AutoIntentCodec
import dev.blok.spec.BlokDefinition
import dev.blok.spec.BlokStore
import dev.blok.spec.ScenarioStep
import dev.blok.style.FlexAlign
import dev.blok.style.FlexJustify
import dev.blok.style.Rem
import dev.blok.style.RepeatAutoFit
import dev.blok.style.Space
import dev.blok.style.SurfaceTone
import dev.blok.style.ThemeMode
import kotlinx.browser.document
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.w3c.dom.HTMLButtonElement
import org.w3c.dom.HTMLElement

@Serializable
enum class AsyncOpKind(val label: String) {
    DeployCanary("Deploy Canary"),
    SecurityScan("Run Security Scan"),
}

@Serializable
sealed interface AsyncDemoIntent {
    @Serializable
    @SerialName("SetDelayMs")
    data class SetDelayMs(val delayMs: Int) : AsyncDemoIntent

    @Serializable
    @SerialName("TriggerCanary")
    data object TriggerCanary : AsyncDemoIntent

    @Serializable
    @SerialName("TriggerScan")
    data object TriggerScan : AsyncDemoIntent

    @Serializable
    @SerialName("OperationCompleted")
    data class OperationCompleted(val runId: Int, val opLabel: String) : AsyncDemoIntent

    @Serializable
    @SerialName("ResetDemo")
    data object ResetDemo : AsyncDemoIntent

    @Serializable
    @SerialName("SetThemeMode")
    data class SetThemeMode(val mode: ThemeMode) : AsyncDemoIntent
}

sealed interface AsyncDemoEffect {
    data class RunOperation(
        val runId: Int,
        val kind: AsyncOpKind,
        val delayMs: Int,
    ) : AsyncDemoEffect
}

class AsyncEffectsStore(
    chronicle: Chronicle,
    initialThemeMode: ThemeMode,
) : BlokStore(chronicle, "async") {
    val themeMode: Cell<ThemeMode> by cell(initialThemeMode)
    val delayMs: Cell<Int> by cell(1200)
    val activeRunId: Cell<Int> by cell(0)
    val activeJobLabel: Cell<String> by cell("Idle")
    val statusMessage: Cell<String> by cell("Click 'Deploy Canary' then rapidly click 'Run Security Scan' to see launchLatest cancel stale work.")
    val completedCount: Cell<Int> by cell(0)
    val cancelledCount: Cell<Int> by cell(0)
    val nextRunSeq: Cell<Int> by cell(0)

    val completedDisplay: Computed<String> by computed { completedCount.value.toString() }
    val cancelledDisplay: Computed<String> by computed { cancelledCount.value.toString() }
    val delayDisplay: Computed<String> by computed { "${delayMs.value}ms" }

    val traceListSignal: KeyedSignal<String> =
        chronicle.keyedSignal("async.trace", "No transitions recorded yet (rev #0).", "FlightRecorder Trace")
}

class AsyncEffectsContract(store: AsyncEffectsStore) : BlokContract() {
    val delaySlider: RangeFieldHandle<AsyncDemoIntent> = rangeField<AsyncDemoIntent>(
        id = "async.delay",
        value = store.delayMs,
        min = 200,
        max = 2400,
        step = 200,
        description = "Simulated async operation delay in milliseconds",
        onChange = { AsyncDemoIntent.SetDelayMs(it) },
    )
    val deployCanary: ActionHandle<AsyncDemoIntent> = action<AsyncDemoIntent>(
        id = "async.canary",
        description = "Launch Deploy Canary async effect",
        intent = { AsyncDemoIntent.TriggerCanary },
    )
    val securityScan: ActionHandle<AsyncDemoIntent> = action<AsyncDemoIntent>(
        id = "async.scan",
        description = "Launch Run Security Scan async effect",
        intent = { AsyncDemoIntent.TriggerScan },
    )
    val resetDemo: ActionHandle<AsyncDemoIntent> = action<AsyncDemoIntent>(
        id = "async.reset",
        description = "Reset async demo counters",
        intent = { AsyncDemoIntent.ResetDemo },
    )
    val statusReadout: ReadoutHandle<String> = readout(
        id = "async.readout.status",
        value = store.statusMessage,
        description = "Async effect status message",
    )
}

internal fun mountAsyncEffectsApplet(hostEl: HTMLElement, initialThemeMode: ThemeMode): MountedApplet {
    val definition = createAsyncEffectsDefinition(initialThemeMode)
    val session = BlokSession(definition)
    val dom = platformDomAdapter()

    val effectScope = CoroutineScope(SupervisorJob())
    var suppressEffects = false
    val effectRuntime = EffectRuntime.forInstance(
        scope = effectScope,
        instance = session.instance,
    ) { effect ->
        when (effect) {
            is AsyncDemoEffect.RunOperation -> {
                launchLatest("async-demo-op") {
                    try {
                        delay(effect.delayMs.toLong())
                        dispatch(AsyncDemoIntent.OperationCompleted(effect.runId, effect.kind.label))
                    } catch (ce: CancellationException) {
                        throw ce
                    }
                }
            }
        }
    }
    val unsubEffects = session.instance.onEffectsCommitted { effects ->
        if (!suppressEffects) {
            effectRuntime.enqueue(effects)
        }
    }

    hostEl.innerHTML = ""
    val toolbar = (document.createElement("div") as HTMLElement).apply {
        className = "blok-applet-toolbar"
    }
    val toolbarTitle = (document.createElement("span") as HTMLElement).apply {
        className = "blok-label"
        textContent = "Chronicle Snapshot & FlightRecorder Controls"
    }
    val toolbarActions = (document.createElement("div") as HTMLElement).apply {
        className = "blok-row"
    }
    val undoBtn = (document.createElement("button") as HTMLButtonElement).apply {
        type = "button"
        className = "blok-btn"
        setAttribute("data-tone", "cortex")
        textContent = "Time-Travel Undo"
    }
    val replayBtn = (document.createElement("button") as HTMLButtonElement).apply {
        type = "button"
        className = "blok-btn"
        setAttribute("data-tone", "accent")
        textContent = "Replay Trace"
    }
    val revIndicator = (document.createElement("span") as HTMLElement).apply {
        className = "blok-badge"
        setAttribute("data-tone", "info")
        textContent = "rev #0"
    }

    fun refreshTraceAndToolbar() {
        val rev = session.chronicle.currentRevision.value
        val trace = FlightRecorder.exportTrace(session)
        revIndicator.textContent = "rev #$rev (${trace.entries.size} entries)"
        undoBtn.disabled = rev <= 0L
        replayBtn.disabled = trace.entries.isEmpty()

        val traceText = if (trace.entries.isEmpty()) {
            "No transitions recorded yet (rev #0)."
        } else {
            trace.entries.joinToString("\n") { entry ->
                val marker = if (entry.revision == rev) " <-- CURRENT" else ""
                "rev #${entry.revision}: ${entry.intentName} ${entry.payloadJson}$marker"
            }
        }
        session.store.traceListSignal.updateValue(traceText)
    }

    undoBtn.addEventListener("click", {
        val currentRev = session.chronicle.currentRevision.value
        if (currentRev > 0L) {
            effectRuntime.cancelAll()
            session.timeTravel(currentRev - 1L)
            refreshTraceAndToolbar()
        }
    })

    replayBtn.addEventListener("click", {
        val traceJson = FlightRecorder.exportJson(session)
        val scenario = FlightRecorder.toScenario<AsyncEffectsStore, AsyncDemoIntent>(
            traceJson = traceJson,
            intentCodec = session.definition.intentCodec,
            name = "Async Effects Replay",
        )
        val dispatchSteps = scenario.steps.filterIsInstance<ScenarioStep.Dispatch<AsyncEffectsStore, AsyncDemoIntent>>()
        if (dispatchSteps.isEmpty()) return@addEventListener

        effectRuntime.cancelAll()
        replayBtn.disabled = true
        effectScope.launch {
            suppressEffects = true
            try {
                session.timeTravel(0L)
                refreshTraceAndToolbar()
                for (step in dispatchSteps) {
                    delay(320L)
                    session.dispatch(step.intent)
                    refreshTraceAndToolbar()
                }
            } finally {
                suppressEffects = false
                refreshTraceAndToolbar()
            }
        }
    })

    toolbarActions.appendChild(revIndicator)
    toolbarActions.appendChild(undoBtn)
    toolbarActions.appendChild(replayBtn)
    toolbar.appendChild(toolbarTitle)
    toolbar.appendChild(toolbarActions)

    val stage = (document.createElement("div") as HTMLElement).apply {
        className = "blok-applet-stage"
    }
    hostEl.appendChild(toolbar)
    hostEl.appendChild(stage)

    refreshTraceAndToolbar()
    val unsubRev = session.chronicle.onRevisionChanged {
        refreshTraceAndToolbar()
    }

    val stageDom = stage.asDomElement()
    val mount = SurgicalDomMount(
        session = session,
        host = stageDom,
        dom = dom,
        manageDocumentGlobals = false,
        themeHostElement = hostEl.asDomElement(),
    )
    mount.mount(onToggleCortex = null, runtimeMode = RuntimeMode.Production)

    return object : MountedApplet {
        override fun setThemeMode(mode: ThemeMode) {
            session.dispatch(AsyncDemoIntent.SetThemeMode(mode))
        }

        override fun dispose() {
            unsubRev()
            unsubEffects()
            effectRuntime.cancelAll()
            effectScope.cancel()
            mount.dispose()
        }
    }
}

private fun createAsyncEffectsDefinition(
    initialThemeMode: ThemeMode,
): BlokDefinition<AsyncEffectsStore, AsyncDemoIntent, AsyncDemoEffect> {
    val codec = AutoIntentCodec(AsyncDemoIntent.serializer())
    val descriptors = AutoIntentCatalogBuilder<AsyncEffectsStore, AsyncDemoIntent>(AsyncDemoIntent.serializer())
        .provide<AsyncDemoIntent.SetDelayMs>("Configure simulated delay") { listOf(AsyncDemoIntent.SetDelayMs(1000)) }
        .provide<AsyncDemoIntent.OperationCompleted>("Complete async operation") {
            listOf(AsyncDemoIntent.OperationCompleted(runId = 1, opLabel = "Deploy Canary"))
        }
        .buildAndVerifyComplete()

    return BlokDefinition<AsyncEffectsStore, AsyncDemoIntent, AsyncDemoEffect>(
        id = "docs.async-effects",
        description = "Interactive EffectRuntime launchLatest cancellation & FlightRecorder time-travel demo.",
        theme = DocsAppletTheme,
        intentCodec = codec,
        createStore = { chronicle -> AsyncEffectsStore(chronicle, initialThemeMode) },
        intentDescriptors = descriptors,
        registerInvariants = { _, _ -> },
        transition = { store, intent ->
            when (intent) {
                is AsyncDemoIntent.SetDelayMs -> {
                    store.delayMs.set(intent.delayMs.coerceIn(200, 2400))
                    emptyList()
                }
                AsyncDemoIntent.TriggerCanary -> {
                    val prevLabel = store.activeJobLabel.value
                    val nextId = store.nextRunSeq.value + 1
                    store.nextRunSeq.set(nextId)
                    if (prevLabel != "Idle") {
                        store.cancelledCount.update { it + 1 }
                        store.statusMessage.set("launchLatest cancelled '$prevLabel'; running #$nextId Deploy Canary (${store.delayMs.value}ms)...")
                    } else {
                        store.statusMessage.set("Launched #$nextId Deploy Canary (${store.delayMs.value}ms)...")
                    }
                    store.activeRunId.set(nextId)
                    store.activeJobLabel.set("Deploy Canary #$nextId")
                    listOf(AsyncDemoEffect.RunOperation(nextId, AsyncOpKind.DeployCanary, store.delayMs.value))
                }
                AsyncDemoIntent.TriggerScan -> {
                    val prevLabel = store.activeJobLabel.value
                    val nextId = store.nextRunSeq.value + 1
                    store.nextRunSeq.set(nextId)
                    if (prevLabel != "Idle") {
                        store.cancelledCount.update { it + 1 }
                        store.statusMessage.set("launchLatest cancelled '$prevLabel'; running #$nextId Security Scan (${store.delayMs.value}ms)...")
                    } else {
                        store.statusMessage.set("Launched #$nextId Run Security Scan (${store.delayMs.value}ms)...")
                    }
                    store.activeRunId.set(nextId)
                    store.activeJobLabel.set("Security Scan #$nextId")
                    listOf(AsyncDemoEffect.RunOperation(nextId, AsyncOpKind.SecurityScan, store.delayMs.value))
                }
                is AsyncDemoIntent.OperationCompleted -> {
                    if (intent.runId == store.activeRunId.value || store.activeRunId.value == 0) {
                        store.completedCount.update { it + 1 }
                        store.activeJobLabel.set("Idle")
                        store.statusMessage.set("Completed #${intent.runId} ${intent.opLabel} cleanly!")
                    }
                    emptyList()
                }
                AsyncDemoIntent.ResetDemo -> {
                    store.activeJobLabel.set("Idle")
                    store.completedCount.set(0)
                    store.cancelledCount.set(0)
                    store.statusMessage.set("Demo counters reset.")
                    emptyList()
                }
                is AsyncDemoIntent.SetThemeMode -> {
                    store.themeMode.set(intent.mode)
                    emptyList()
                }
            }
        },
        titleSignal = { constSignal("EffectRuntime (launchLatest) & FlightRecorder") },
        themeModeSignal = { it.themeMode },
        contractFactory = { AsyncEffectsContract(it) },
        projections = mapOf(
            ProjectionId.Default to { store ->
                val c = contract as AsyncEffectsContract
                column("async.root", gap = Space.Md) {
                    row("async.head", justify = FlexJustify.Between, align = FlexAlign.Center) {
                        text(
                            "async.sub",
                            "Keyed latest-wins coroutines + deterministic MVCC FlightTrace".asSignal,
                            tone = TextTone.Secondary,
                            emphasis = TextEmphasis.Caption,
                        )
                        statusBadge("async.job.badge", store.activeJobLabel, tone = BadgeTone.Info.asSignal)
                    }

                    grid("async.metrics", columns = RepeatAutoFit(Rem(11.0)), gap = Space.Sm) {
                        metricCard(
                            id = "async.card.completed",
                            label = "Completed".asSignal,
                            value = store.completedDisplay,
                            detail = constSignal("Committed post-delay"),
                            tone = SurfaceTone.Surface1.asSignal,
                            badgeTone = BadgeTone.Success.asSignal,
                        )
                        metricCard(
                            id = "async.card.cancelled",
                            label = "Cancelled Stale".asSignal,
                            value = store.cancelledDisplay,
                            detail = constSignal("Superseded by launchLatest"),
                            tone = SurfaceTone.Surface1.asSignal,
                            badgeTone = BadgeTone.Warning.asSignal,
                        )
                        metricCard(
                            id = "async.card.delay",
                            label = "Configured Delay".asSignal,
                            value = store.delayDisplay,
                            detail = constSignal("Simulated latency"),
                            tone = SurfaceTone.Surface1.asSignal,
                        )
                    }

                    surface("async.ctrl.surface", tone = SurfaceTone.Surface2.asSignal, padding = Space.Md) {
                        column("async.ctrl.col", gap = Space.Sm) {
                            rangeInput("async.rng.delay", c.delaySlider, label = "Effect Latency".asSignal, valueSuffix = "ms".asSignal)
                            row("async.ctrl.btns", gap = Space.Sm) {
                                button("async.btn.canary", c.deployCanary, "Deploy Canary".asSignal, variant = ButtonVariant.Primary.asSignal)
                                button("async.btn.scan", c.securityScan, "Run Security Scan".asSignal, variant = ButtonVariant.Secondary.asSignal)
                                button("async.btn.reset", c.resetDemo, "Reset Counters".asSignal, variant = ButtonVariant.Ghost.asSignal)
                            }
                        }
                    }

                    alertBanner(
                        id = "async.status.banner",
                        title = "EffectRuntime Status".asSignal,
                        message = store.statusMessage,
                        tone = BadgeTone.Info.asSignal,
                    )
                    text("async.status.readout", c.statusReadout, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)

                    surface("async.trace.surface", tone = SurfaceTone.Surface1.asSignal, padding = Space.Md) {
                        column("async.trace.col", gap = Space.Xs) {
                            heading("async.trace.h2", level = 2, text = "Live FlightRecorder Trace".asSignal)
                            codeBlock("async.trace.code", store.traceListSignal, language = "text")
                        }
                    }
                }
            },
        ),
    )
}
