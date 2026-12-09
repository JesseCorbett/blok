package dev.blok.docs

import dev.blok.chronicle.Cell
import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.Computed
import dev.blok.chronicle.KeyedSignal
import dev.blok.chronicle.asSignal
import dev.blok.chronicle.constSignal
import dev.blok.components.BadgeTone
import dev.blok.components.StatItem
import dev.blok.components.bottomActionBar
import dev.blok.components.builder.ActionSpec
import dev.blok.components.metricCard
import dev.blok.components.statStrip
import dev.blok.components.statusBadge
import dev.blok.contract.ActionHandle
import dev.blok.contract.BlokContract
import dev.blok.contract.ChoiceHandle
import dev.blok.contract.ChoiceHandleOption
import dev.blok.contract.ProjectionId
import dev.blok.contract.ReadoutHandle
import dev.blok.contract.TextFieldHandle
import dev.blok.markup.blokMarkup
import dev.blok.primitives.ButtonVariant
import dev.blok.primitives.TextEmphasis
import dev.blok.primitives.TextTone
import dev.blok.primitives.button
import dev.blok.primitives.choiceGroup
import dev.blok.primitives.column
import dev.blok.primitives.containerBox
import dev.blok.primitives.heading
import dev.blok.primitives.row
import dev.blok.primitives.surface
import dev.blok.primitives.text
import dev.blok.primitives.textInput
import dev.blok.runtime.BlokSession
import dev.blok.runtime.browser.SurgicalDomMount
import dev.blok.runtime.browser.asDomElement
import dev.blok.runtime.browser.platformDomAdapter
import dev.blok.runtime.flight.RuntimeMode
import dev.blok.spec.AutoIntentCatalogBuilder
import dev.blok.spec.AutoIntentCodec
import dev.blok.spec.BlokDefinition
import dev.blok.spec.BlokStore
import dev.blok.style.FlexAlign
import dev.blok.style.FlexDirection
import dev.blok.style.FlexJustify
import dev.blok.style.Rem
import dev.blok.style.Space
import dev.blok.style.StyleModifier
import dev.blok.style.SurfaceTone
import dev.blok.style.TargetDensity
import dev.blok.style.ThemeMode
import kotlinx.browser.document
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.w3c.dom.HTMLButtonElement
import org.w3c.dom.HTMLElement

@Serializable
enum class TaskPriority(val label: String) {
    Low("Low"),
    Normal("Normal"),
    Critical("Critical"),
}

@Serializable
sealed interface SwapperIntent {
    @Serializable
    @SerialName("SetTitle")
    data class SetTitle(val title: String) : SwapperIntent

    @Serializable
    @SerialName("SetPriority")
    data class SetPriority(val priority: TaskPriority) : SwapperIntent

    @Serializable
    @SerialName("IncrementCompleted")
    data object IncrementCompleted : SwapperIntent

    @Serializable
    @SerialName("ResetCompleted")
    data object ResetCompleted : SwapperIntent

    @Serializable
    @SerialName("SetThemeMode")
    data class SetThemeMode(val mode: ThemeMode) : SwapperIntent
}

class SwapperStore(
    chronicle: Chronicle,
    initialThemeMode: ThemeMode,
) : BlokStore(chronicle, "swapper") {
    val themeMode: Cell<ThemeMode> by cell(initialThemeMode)
    val taskTitle: Cell<String> by cell("Ship Multi-Projection Contract")
    val priority: Cell<TaskPriority> by cell(TaskPriority.Normal)
    val completedCount: Cell<Int> by cell(3)

    val completedText: Computed<String> by computed { "${completedCount.value} tasks" }
    val priorityText: Computed<String> by computed { priority.value.label }
    val summaryText: Computed<String> by computed {
        "${taskTitle.value.ifBlank { "(untitled)" }} [${priority.value.label}]"
    }

    val revisionSignal: KeyedSignal<String> =
        chronicle.keyedSignal("swapper.revision", "Chronicle rev #0", "Chronicle Revision")
}

class SwapperContract(store: SwapperStore) : BlokContract() {
    val taskTitle: TextFieldHandle<SwapperIntent> = textField<SwapperIntent>(
        id = "swapper.title",
        value = store.taskTitle,
        description = "Task title shared across projections",
        onInput = { SwapperIntent.SetTitle(it) },
    )
    val priority: ChoiceHandle<TaskPriority, SwapperIntent> = choice<TaskPriority, SwapperIntent>(
        id = "swapper.priority",
        selected = store.priority,
        options = TaskPriority.entries.map { ChoiceHandleOption(it, it.label, it.name.lowercase()) },
        description = "Task priority selector",
        onSelect = { SwapperIntent.SetPriority(it) },
    )
    val completeTask: ActionHandle<SwapperIntent> = action<SwapperIntent>(
        id = "swapper.complete",
        description = "Increment completion counter",
        intent = { SwapperIntent.IncrementCompleted },
    )
    val resetCounter: ActionHandle<SwapperIntent> = action<SwapperIntent>(
        id = "swapper.reset",
        description = "Reset completion counter to zero",
        intent = { SwapperIntent.ResetCompleted },
    )
    val titleReadout: ReadoutHandle<String> = readout(
        id = "swapper.readout.title",
        value = store.taskTitle,
        description = "Current task title",
    )
    val priorityReadout: ReadoutHandle<String> = readout(
        id = "swapper.readout.priority",
        value = store.priorityText,
        description = "Current priority label",
    )
    val completedReadout: ReadoutHandle<String> = readout(
        id = "swapper.readout.completed",
        value = store.completedText,
        description = "Completed task count",
    )
    val revisionReadout: ReadoutHandle<String> = readout(
        id = "swapper.readout.revision",
        value = store.revisionSignal,
        description = "Live Chronicle revision badge",
    )
}

internal fun mountProjectionSwapperApplet(hostEl: HTMLElement, initialThemeMode: ThemeMode): MountedApplet {
    val definition = createProjectionSwapperDefinition(initialThemeMode)
    val session = BlokSession(definition)
    val dom = platformDomAdapter()

    hostEl.innerHTML = ""
    val toolbar = (document.createElement("div") as HTMLElement).apply {
        className = "blok-applet-toolbar"
    }
    val leftGroup = (document.createElement("div") as HTMLElement).apply {
        className = "blok-row"
    }
    val titleLabel = (document.createElement("span") as HTMLElement).apply {
        className = "blok-label"
        textContent = "Projection:"
    }
    val switcherGroup = (document.createElement("div") as HTMLElement).apply {
        className = "blok-segmented"
        setAttribute("role", "group")
        setAttribute("aria-label", "Select live UI projection")
    }
    val revBadge = (document.createElement("span") as HTMLElement).apply {
        className = "blok-badge"
        setAttribute("data-tone", "cortex")
        textContent = "Chronicle rev #0 · 0 loss"
    }

    val projections = listOf(
        ProjectionId.Desktop to "Desktop (Primitives)",
        ProjectionId.Mobile to "Mobile (Thumb + BottomBar)",
        ProjectionId.Markup to "Markup (Option D)",
    )
    val buttonsByProj = linkedMapOf<ProjectionId, HTMLButtonElement>()

    fun syncSwitcherState(active: ProjectionId) {
        for ((projId, btn) in buttonsByProj) {
            btn.setAttribute("aria-pressed", (projId == active).toString())
        }
        val rev = session.chronicle.currentRevision.value
        revBadge.textContent = "Chronicle rev #$rev · ${active.value}"
        session.store.revisionSignal.updateValue("Chronicle rev #$rev · ${active.value}")
    }

    for ((projId, label) in projections) {
        val btn = (document.createElement("button") as HTMLButtonElement).apply {
            type = "button"
            className = "blok-segmented-btn"
            textContent = label
            setAttribute("aria-pressed", (projId == session.activeProjectionId).toString())
            addEventListener("click", {
                session.switchProjection(projId)
                syncSwitcherState(projId)
            })
        }
        buttonsByProj[projId] = btn
        switcherGroup.appendChild(btn)
    }

    leftGroup.appendChild(titleLabel)
    leftGroup.appendChild(switcherGroup)
    toolbar.appendChild(leftGroup)
    toolbar.appendChild(revBadge)

    val stage = (document.createElement("div") as HTMLElement).apply {
        className = "blok-applet-stage"
    }
    hostEl.appendChild(toolbar)
    hostEl.appendChild(stage)

    val unsubRev = session.chronicle.onRevisionChanged {
        syncSwitcherState(session.activeProjectionId)
    }
    val unsubProj = session.instance.onProjectionChanged { active, _ ->
        syncSwitcherState(active)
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
            session.dispatch(SwapperIntent.SetThemeMode(mode))
        }

        override fun dispose() {
            unsubRev()
            unsubProj()
            mount.dispose()
        }
    }
}

private fun createProjectionSwapperDefinition(
    initialThemeMode: ThemeMode,
): BlokDefinition<SwapperStore, SwapperIntent, Unit> {
    val codec = AutoIntentCodec(SwapperIntent.serializer())
    val descriptors = AutoIntentCatalogBuilder<SwapperStore, SwapperIntent>(SwapperIntent.serializer())
        .provide<SwapperIntent.SetTitle>("Update task title") { listOf(SwapperIntent.SetTitle("Verify Swap")) }
        .buildAndVerifyComplete()

    return BlokDefinition<SwapperStore, SwapperIntent, Unit>(
        id = "docs.projection-swapper",
        description = "1 Chronicle + 1 BlokContract rendered across Desktop, Mobile, and Option D Markup projections.",
        theme = DocsAppletTheme,
        intentCodec = codec,
        createStore = { chronicle -> SwapperStore(chronicle, initialThemeMode) },
        intentDescriptors = descriptors,
        registerInvariants = { _, _ -> },
        transition = { store, intent ->
            when (intent) {
                is SwapperIntent.SetTitle -> store.taskTitle.set(intent.title)
                is SwapperIntent.SetPriority -> store.priority.set(intent.priority)
                SwapperIntent.IncrementCompleted -> store.completedCount.update { it + 1 }
                SwapperIntent.ResetCompleted -> store.completedCount.set(0)
                is SwapperIntent.SetThemeMode -> store.themeMode.set(intent.mode)
            }
            emptyList()
        },
        titleSignal = { constSignal("Multi-Projection Swapper") },
        themeModeSignal = { it.themeMode },
        contractFactory = { SwapperContract(it) },
        defaultProjection = ProjectionId.Desktop,
        projections = mapOf(
            ProjectionId.Desktop to { store ->
                val c = contract as SwapperContract
                column("swap.desktop.root", gap = Space.Md) {
                    row("swap.desktop.head", justify = FlexJustify.Between, align = FlexAlign.Center) {
                        heading("swap.desktop.h2", level = 2, text = "Desktop Projection (Primitives + Components)".asSignal)
                        statusBadge("swap.desktop.rev", store.revisionSignal, tone = BadgeTone.Info.asSignal)
                    }
                    statStrip(
                        id = "swap.desktop.stats",
                        items = listOf(
                            StatItem("stat.title", "Active Task".asSignal, store.taskTitle, tone = BadgeTone.Neutral.asSignal),
                            StatItem("stat.prio", "Priority".asSignal, store.priorityText, tone = BadgeTone.Warning.asSignal),
                            StatItem("stat.done", "Completed".asSignal, store.completedText, tone = BadgeTone.Success.asSignal),
                        ),
                    )
                    surface("swap.desktop.form", tone = SurfaceTone.Surface1.asSignal, padding = Space.Md) {
                        column("swap.desktop.form.col", gap = Space.Sm) {
                            textInput("swap.desktop.inp.title", c.taskTitle, label = "Task Title".asSignal, placeholder = "Enter task...".asSignal)
                            choiceGroup("swap.desktop.grp.prio", c.priority, label = "Priority".asSignal, layout = FlexDirection.Row)
                            row("swap.desktop.actions", gap = Space.Sm) {
                                button("swap.desktop.btn.complete", c.completeTask, "Complete Task (+1)".asSignal, variant = ButtonVariant.Primary.asSignal)
                                button("swap.desktop.btn.reset", c.resetCounter, "Reset Counter".asSignal, variant = ButtonVariant.Ghost.asSignal)
                            }
                        }
                    }
                    text("swap.desktop.readout", c.revisionReadout, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
                }
            },
            ProjectionId.Mobile to { store ->
                val c = contract as SwapperContract
                containerBox(
                    id = "swap.mobile.box",
                    maxInlineSize = Rem(28.0),
                    center = true,
                    modifier = StyleModifier.Empty.density(TargetDensity.Comfortable),
                ) {
                    column("swap.mobile.col", gap = Space.Md) {
                        row("swap.mobile.head", justify = FlexJustify.Between, align = FlexAlign.Center) {
                            heading("swap.mobile.h2", level = 2, text = "Mobile Thumb Projection".asSignal)
                            statusBadge("swap.mobile.rev", store.revisionSignal, tone = BadgeTone.Success.asSignal)
                        }
                        metricCard(
                            id = "swap.mobile.card",
                            label = "Completed Work".asSignal,
                            value = store.completedText,
                            detail = store.summaryText,
                            tone = SurfaceTone.Surface1.asSignal,
                            badgeText = store.priorityText,
                            badgeTone = BadgeTone.Warning.asSignal,
                        )
                        surface("swap.mobile.form", tone = SurfaceTone.Surface2.asSignal, padding = Space.Md) {
                            column("swap.mobile.form.col", gap = Space.Md) {
                                textInput("swap.mobile.inp.title", c.taskTitle, label = "Task Title".asSignal)
                                choiceGroup("swap.mobile.grp.prio", c.priority, label = "Priority".asSignal, layout = FlexDirection.Column)
                            }
                        }
                        text("swap.mobile.readout", c.revisionReadout, tone = TextTone.Secondary, emphasis = TextEmphasis.Caption)
                        bottomActionBar(
                            id = "swap.mobile.bottombar",
                            actions = listOf(
                                ActionSpec(c.completeTask, "Complete (+1)".asSignal),
                                ActionSpec(c.resetCounter, "Reset".asSignal),
                            ),
                        )
                    }
                }
            },
            ProjectionId.Markup to { _ ->
                val c = contract as SwapperContract
                blokMarkup(
                    id = "swap.markup.view",
                    contract = c,
                    template = """
                        <blok-surface tone="elevated" padding="md">
                          <blok-column gap="md">
                            <blok-row gap="sm">
                              <h2>Option D: Compact Markup Projection</h2>
                              <blok-text bind="swapper.readout.revision" tone="accent" />
                            </blok-row>
                            <p>Task: <strong>{{swapper.readout.title}}</strong> · Priority: <strong>{{swapper.readout.priority}}</strong> · Done: <strong>{{swapper.readout.completed}}</strong></p>
                            <blok-field bind="swapper.title" label="Task Title" placeholder="Enter task..." />
                            <blok-choice bind="swapper.priority" label="Priority" />
                            <blok-row gap="sm">
                              <blok-action bind="swapper.complete" variant="primary">Complete Task (+1)</blok-action>
                              <blok-action bind="swapper.reset" variant="secondary">Reset Counter</blok-action>
                            </blok-row>
                          </blok-column>
                        </blok-surface>
                    """.trimIndent(),
                )
            },
        ),
    )
}
