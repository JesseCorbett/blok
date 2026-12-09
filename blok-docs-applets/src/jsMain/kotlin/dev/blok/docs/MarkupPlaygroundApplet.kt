package dev.blok.docs

import dev.blok.BlokInternal
import dev.blok.chronicle.Cell
import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.Computed
import dev.blok.chronicle.KeyedSignal
import dev.blok.chronicle.asSignal
import dev.blok.chronicle.constSignal
import dev.blok.components.BadgeTone
import dev.blok.components.statusBadge
import dev.blok.contract.ActionHandle
import dev.blok.contract.BlokContract
import dev.blok.contract.ChoiceHandle
import dev.blok.contract.ChoiceHandleOption
import dev.blok.contract.ProjectionId
import dev.blok.contract.RangeFieldHandle
import dev.blok.contract.ReadoutHandle
import dev.blok.contract.TextFieldHandle
import dev.blok.html.rawHtml
import dev.blok.markup.BlokMarkupCompiler
import dev.blok.markup.BlokMarkupException
import dev.blok.primitives.ButtonVariant
import dev.blok.primitives.TextEmphasis
import dev.blok.primitives.TextTone
import dev.blok.primitives.button
import dev.blok.primitives.column
import dev.blok.primitives.heading
import dev.blok.primitives.row
import dev.blok.primitives.surface
import dev.blok.primitives.text
import dev.blok.runtime.BlokSession
import dev.blok.runtime.browser.SurgicalDomMount
import dev.blok.runtime.browser.asDomElement
import dev.blok.runtime.browser.platformDomAdapter
import dev.blok.runtime.flight.RuntimeMode
import dev.blok.spec.AutoIntentCatalogBuilder
import dev.blok.spec.AutoIntentCodec
import dev.blok.spec.BlokDefinition
import dev.blok.spec.BlokStore
import dev.blok.spec.SemanticAuditor
import dev.blok.style.FlexAlign
import dev.blok.style.FlexJustify
import dev.blok.style.Space
import dev.blok.style.SurfaceTone
import dev.blok.style.ThemeMode
import dev.blok.topology.TopologyScope
import kotlinx.browser.document
import kotlinx.html.div
import kotlinx.html.label
import kotlinx.html.textArea
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.w3c.dom.HTMLElement

private val OPS_CARD_TEMPLATE = """
<blok-surface tone="elevated" padding="md">
  <blok-column gap="sm">
    <h2>Service: {{summary}}</h2>
    <blok-text bind="deploysReadout" tone="accent" />
    <blok-field bind="serviceName" label="Service Name" placeholder="edge-gateway" />
    <blok-field bind="replicas" label="Replicas (1..12)" />
    <blok-row gap="sm">
      <blok-action bind="deploy" variant="primary">Deploy Release</blok-action>
      <blok-action bind="reset" variant="secondary">Reset</blok-action>
    </blok-row>
  </blok-column>
</blok-surface>
""".trimIndent()

private val COMPACT_FORM_TEMPLATE = """
<blok-surface tone="surface" padding="sm">
  <blok-column gap="sm">
    <p>Target: <strong>{{summary}}</strong> ({{deploysReadout}})</p>
    <blok-grid columns="2" gap="sm">
      <blok-field bind="serviceName" label="Target" />
      <blok-field bind="replicas" label="Scale" />
    </blok-grid>
    <blok-choice bind="tierChoice" label="Environment Tier" />
    <blok-action bind="deploy" variant="primary">Apply Config</blok-action>
  </blok-column>
</blok-surface>
""".trimIndent()

private val INVALID_SCRIPT_TEMPLATE = """
<blok-surface tone="surface" padding="md">
  <blok-column gap="sm">
    <p>Attempting forbidden script tag:</p>
    <script>alert("xss")</script>
    <blok-action bind="unknownHandle">Click</blok-action>
  </blok-column>
</blok-surface>
""".trimIndent()

@Serializable
enum class EnvTier(val label: String) {
    Dev("Dev"),
    Staging("Staging"),
    Prod("Prod"),
}

@Serializable
sealed interface PlaygroundIntent {
    @Serializable
    @SerialName("SetTemplate")
    data class SetTemplate(val template: String) : PlaygroundIntent

    @Serializable
    @SerialName("LoadOpsCard")
    data object LoadOpsCard : PlaygroundIntent

    @Serializable
    @SerialName("LoadCompactForm")
    data object LoadCompactForm : PlaygroundIntent

    @Serializable
    @SerialName("LoadInvalidScript")
    data object LoadInvalidScript : PlaygroundIntent

    @Serializable
    @SerialName("SetServiceName")
    data class SetServiceName(val name: String) : PlaygroundIntent

    @Serializable
    @SerialName("SetReplicas")
    data class SetReplicas(val count: Int) : PlaygroundIntent

    @Serializable
    @SerialName("SetTier")
    data class SetTier(val tier: EnvTier) : PlaygroundIntent

    @Serializable
    @SerialName("DeployService")
    data object DeployService : PlaygroundIntent

    @Serializable
    @SerialName("ResetService")
    data object ResetService : PlaygroundIntent

    @Serializable
    @SerialName("SetThemeMode")
    data class SetThemeMode(val mode: ThemeMode) : PlaygroundIntent
}

class PlaygroundStore(
    chronicle: Chronicle,
    initialThemeMode: ThemeMode,
) : BlokStore(chronicle, "playground") {
    val themeMode: Cell<ThemeMode> by cell(initialThemeMode)
    val templateText: Cell<String> by cell(OPS_CARD_TEMPLATE)
    val serviceName: Cell<String> by cell("edge-gateway")
    val replicas: Cell<Int> by cell(3)
    val tier: Cell<EnvTier> by cell(EnvTier.Staging)
    val deployCount: Cell<Int> by cell(0)

    val summaryText: Computed<String> by computed {
        "${serviceName.value.ifBlank { "unnamed" }} (${replicas.value} replicas · ${tier.value.label})"
    }
    val deploysText: Computed<String> by computed {
        "Deploys committed: ${deployCount.value}"
    }

    val compileBadgeSignal: KeyedSignal<String> =
        chronicle.keyedSignal("playground.compile.badge", "Compiled · 0 Audit Errors", "Compile Status")
}

class PlaygroundContract(store: PlaygroundStore) : BlokContract() {
    val templateInput: TextFieldHandle<PlaygroundIntent> = textField<PlaygroundIntent>(
        id = "templateInput",
        value = store.templateText,
        required = false,
        description = "Declarative Blok markup source",
        onInput = { PlaygroundIntent.SetTemplate(it) },
    )
    val loadOpsCard: ActionHandle<PlaygroundIntent> = action<PlaygroundIntent>(
        id = "loadOpsCard",
        required = false,
        description = "Load Ops Card template",
        intent = { PlaygroundIntent.LoadOpsCard },
    )
    val loadCompactForm: ActionHandle<PlaygroundIntent> = action<PlaygroundIntent>(
        id = "loadCompactForm",
        required = false,
        description = "Load Compact Form template",
        intent = { PlaygroundIntent.LoadCompactForm },
    )
    val loadInvalidScript: ActionHandle<PlaygroundIntent> = action<PlaygroundIntent>(
        id = "loadInvalidScript",
        required = false,
        description = "Load invalid script security test template",
        intent = { PlaygroundIntent.LoadInvalidScript },
    )
    val serviceName: TextFieldHandle<PlaygroundIntent> = textField<PlaygroundIntent>(
        id = "serviceName",
        value = store.serviceName,
        required = false,
        description = "Target microservice name",
        onInput = { PlaygroundIntent.SetServiceName(it) },
    )
    val replicas: RangeFieldHandle<PlaygroundIntent> = rangeField<PlaygroundIntent>(
        id = "replicas",
        value = store.replicas,
        min = 1,
        max = 12,
        step = 1,
        required = false,
        description = "Replica count slider",
        onChange = { PlaygroundIntent.SetReplicas(it) },
    )
    val tierChoice: ChoiceHandle<EnvTier, PlaygroundIntent> = choice<EnvTier, PlaygroundIntent>(
        id = "tierChoice",
        selected = store.tier,
        options = EnvTier.entries.map { ChoiceHandleOption(it, it.label, it.name.lowercase()) },
        required = false,
        description = "Deployment tier",
        onSelect = { PlaygroundIntent.SetTier(it) },
    )
    val deploy: ActionHandle<PlaygroundIntent> = action<PlaygroundIntent>(
        id = "deploy",
        required = false,
        description = "Trigger simulated deployment",
        intent = { PlaygroundIntent.DeployService },
    )
    val reset: ActionHandle<PlaygroundIntent> = action<PlaygroundIntent>(
        id = "reset",
        required = false,
        description = "Reset deployment counter",
        intent = { PlaygroundIntent.ResetService },
    )
    val summary: ReadoutHandle<String> = readout(
        id = "summary",
        value = store.summaryText,
        required = false,
        description = "Formatted service summary",
    )
    val deploysReadout: ReadoutHandle<String> = readout(
        id = "deploysReadout",
        value = store.deploysText,
        required = false,
        description = "Deployment counter readout",
    )
}

internal fun mountMarkupPlaygroundApplet(hostEl: HTMLElement, initialThemeMode: ThemeMode): MountedApplet {
    val dom = platformDomAdapter()
    val editorDefinition = createPlaygroundDefinition(initialThemeMode)
    val session = BlokSession(editorDefinition)

    hostEl.innerHTML = ""
    val outerShell = (document.createElement("div") as HTMLElement).apply {
        className = "blok-shell"
    }
    val layoutGrid = (document.createElement("div") as HTMLElement).apply {
        className = "blok-main"
    }
    val splitGrid = (document.createElement("div") as HTMLElement).apply {
        className = "blok-split-grid"
    }
    val editorStage = (document.createElement("div") as HTMLElement)
    val rightPane = (document.createElement("section") as HTMLElement).apply {
        className = "blok-panel blok-stack"
    }
    val rightHeading = (document.createElement("h2") as HTMLElement).apply {
        className = "blok-h2"
        textContent = "Live Compiled :blok-markup Output"
    }
    val diagBox = (document.createElement("pre") as HTMLElement).apply {
        className = "blok-code-block"
        style.display = "none"
        style.whiteSpace = "pre-wrap"
    }
    val previewStage = (document.createElement("div") as HTMLElement)
    rightPane.appendChild(rightHeading)
    rightPane.appendChild(diagBox)
    rightPane.appendChild(previewStage)

    splitGrid.appendChild(editorStage)
    splitGrid.appendChild(rightPane)
    layoutGrid.appendChild(splitGrid)
    outerShell.appendChild(layoutGrid)
    hostEl.appendChild(outerShell)

    val editorMount = SurgicalDomMount(
        session = session,
        host = editorStage.asDomElement(),
        dom = dom,
        manageDocumentGlobals = false,
        themeHostElement = outerShell.asDomElement(),
    )
    editorMount.mount(onToggleCortex = null, runtimeMode = RuntimeMode.Production)

    val previewMount = SurgicalDomMount(
        session = session,
        host = previewStage.asDomElement(),
        dom = dom,
        manageDocumentGlobals = false,
        themeHostElement = outerShell.asDomElement(),
    )

    var lastCompiledTemplate: String? = null
    @OptIn(BlokInternal::class)
    fun compileAndRenderPreview(force: Boolean = false) {
        val currentTemplate = session.chronicle.readNow { session.store.templateText.value }
        if (!force && currentTemplate == lastCompiledTemplate) {
            return
        }
        lastCompiledTemplate = currentTemplate

        val activeContract = session.instance.contract ?: PlaygroundContract(session.store)
        try {
            val scope = TopologyScope(
                id = "docs.markup-playground.preview",
                theme = DocsAppletTheme,
                contract = activeContract,
                projectionId = ProjectionId.Markup,
                title = constSignal("Compiled Template"),
                themeMode = session.store.themeMode,
            )
            BlokMarkupCompiler.compile(scope, "playground.compiled", activeContract, currentTemplate)
            val doc = scope.buildDocument()
            val audit = SemanticAuditor.audit(doc, session.chronicle, DocsAppletTheme)
            if (audit.passed) {
                session.store.compileBadgeSignal.updateValue("Compiled · 0 Audit Errors")
                diagBox.style.display = "none"
                diagBox.textContent = ""
            } else {
                session.store.compileBadgeSignal.updateValue("Compiled · ${audit.violations.size} Audit Issue(s)")
                diagBox.style.display = "block"
                diagBox.style.color = "var(--blok-tone-warning-ink)"
                diagBox.style.borderColor = "var(--blok-tone-warning-border)"
                diagBox.textContent = audit.violations.joinToString("\n") { "[${it.ruleId}] ${it.nodeId}: ${it.message}" }
            }
            previewMount.remountProjection(doc)
        } catch (ex: BlokMarkupException) {
            session.store.compileBadgeSignal.updateValue("Rejected: BlokMarkupException")
            diagBox.style.display = "block"
            diagBox.style.color = "var(--blok-tone-danger-ink)"
            diagBox.style.borderColor = "var(--blok-tone-danger-border)"
            val loc = if (ex.line != null && ex.column != null) " (line ${ex.line}, col ${ex.column})" else ""
            diagBox.textContent = "BlokMarkupException$loc:\n${ex.message}"
            previewStage.innerHTML = ""
        } catch (t: Throwable) {
            session.store.compileBadgeSignal.updateValue("Compile Error")
            diagBox.style.display = "block"
            diagBox.style.color = "var(--blok-tone-danger-ink)"
            diagBox.style.borderColor = "var(--blok-tone-danger-border)"
            diagBox.textContent = t.message ?: t.toString()
            previewStage.innerHTML = ""
        }
    }

    fun syncThemeAttr(mode: ThemeMode) {
        val attr = if (mode == ThemeMode.Dark) "dark" else "light"
        outerShell.setAttribute("data-blok-theme", attr)
        hostEl.setAttribute("data-blok-theme", attr)
    }

    syncThemeAttr(initialThemeMode)
    compileAndRenderPreview(force = true)

    val unsubRev = session.chronicle.onRevisionChanged {
        val mode = session.chronicle.readNow { session.store.themeMode.value }
        syncThemeAttr(mode)
        compileAndRenderPreview(force = false)
    }

    return object : MountedApplet {
        override fun setThemeMode(mode: ThemeMode) {
            session.dispatch(PlaygroundIntent.SetThemeMode(mode))
            syncThemeAttr(mode)
        }

        override fun dispose() {
            unsubRev()
            previewMount.dispose()
            editorMount.dispose()
        }
    }
}

private fun createPlaygroundDefinition(
    initialThemeMode: ThemeMode,
): BlokDefinition<PlaygroundStore, PlaygroundIntent, Unit> {
    val codec = AutoIntentCodec(PlaygroundIntent.serializer())
    val descriptors = AutoIntentCatalogBuilder<PlaygroundStore, PlaygroundIntent>(PlaygroundIntent.serializer())
        .provide<PlaygroundIntent.SetTemplate>("Update markup template") { listOf(PlaygroundIntent.SetTemplate(OPS_CARD_TEMPLATE)) }
        .provide<PlaygroundIntent.SetServiceName>("Update service name") { listOf(PlaygroundIntent.SetServiceName("api")) }
        .provide<PlaygroundIntent.SetReplicas>("Update replica count") { listOf(PlaygroundIntent.SetReplicas(4)) }
        .buildAndVerifyComplete()

    return BlokDefinition<PlaygroundStore, PlaygroundIntent, Unit>(
        id = "docs.markup-playground",
        description = "Interactive Option D :blok-markup live compiler and SemanticAuditor diagnostics playground.",
        theme = DocsAppletTheme,
        intentCodec = codec,
        createStore = { chronicle -> PlaygroundStore(chronicle, initialThemeMode) },
        intentDescriptors = descriptors,
        registerInvariants = { _, _ -> },
        transition = { store, intent ->
            when (intent) {
                is PlaygroundIntent.SetTemplate -> store.templateText.set(intent.template)
                PlaygroundIntent.LoadOpsCard -> store.templateText.set(OPS_CARD_TEMPLATE)
                PlaygroundIntent.LoadCompactForm -> store.templateText.set(COMPACT_FORM_TEMPLATE)
                PlaygroundIntent.LoadInvalidScript -> store.templateText.set(INVALID_SCRIPT_TEMPLATE)
                is PlaygroundIntent.SetServiceName -> store.serviceName.set(intent.name)
                is PlaygroundIntent.SetReplicas -> store.replicas.set(intent.count.coerceIn(1, 12))
                is PlaygroundIntent.SetTier -> store.tier.set(intent.tier)
                PlaygroundIntent.DeployService -> store.deployCount.update { it + 1 }
                PlaygroundIntent.ResetService -> store.deployCount.set(0)
                is PlaygroundIntent.SetThemeMode -> store.themeMode.set(intent.mode)
            }
            emptyList()
        },
        titleSignal = { constSignal("Option D :blok-markup Live Editor") },
        themeModeSignal = { it.themeMode },
        contractFactory = { PlaygroundContract(it) },
        projections = mapOf(
            ProjectionId.Default to { store ->
                val c = contract as PlaygroundContract
                surface("playground.editor.panel", tone = SurfaceTone.Surface1.asSignal, padding = Space.Md) {
                    column("playground.editor.col", gap = Space.Sm) {
                        row("playground.editor.head", justify = FlexJustify.Between, align = FlexAlign.Center) {
                            heading("playground.editor.h2", level = 2, text = "Template Source".asSignal)
                            statusBadge("playground.compile.badge", store.compileBadgeSignal, tone = BadgeTone.Info.asSignal)
                        }
                        row("playground.presets", gap = Space.Sm) {
                            button("playground.btn.ops", c.loadOpsCard, "Ops Card".asSignal, variant = ButtonVariant.Primary.asSignal)
                            button("playground.btn.compact", c.loadCompactForm, "Compact Form".asSignal, variant = ButtonVariant.Secondary.asSignal)
                            button("playground.btn.invalid", c.loadInvalidScript, "Invalid <script> Test".asSignal, variant = ButtonVariant.Danger.asSignal)
                        }
                        rawHtml("playground.editor.textarea.raw") {
                            div("blok-field") {
                                label("blok-label") {
                                    attributes["for"] = "playground-markup-source"
                                    +"Edit <blok-*> Markup"
                                }
                                textArea(rows = "12", classes = "blok-input blok-text-mono") {
                                    attributes["id"] = "playground-markup-source"
                                    attributes["style"] = "min-block-size:14rem;resize:vertical;"
                                    bindInput(c.templateInput)
                                    +OPS_CARD_TEMPLATE
                                }
                            }
                        }
                        text(
                            "playground.handles.hint",
                            "Available handles: serviceName, replicas, tierChoice, deploy, reset, summary, deploysReadout".asSignal,
                            tone = TextTone.Secondary,
                            emphasis = TextEmphasis.Caption,
                        )
                    }
                }
            },
        ),
    )
}
