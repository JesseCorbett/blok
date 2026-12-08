package dev.blok.runtime

import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.InvariantVerdict
import dev.blok.chronicle.constSignal
import dev.blok.runtime.flight.FlightRecorder
import dev.blok.runtime.flight.FlightTrace
import dev.blok.runtime.flight.RuntimeMode
import dev.blok.runtime.ssr.HtmlRenderer
import dev.blok.spec.BlokDefinition
import dev.blok.spec.IntentDescriptor
import dev.blok.spec.JsonIntentCodec
import dev.blok.spec.ScenarioRunner
import dev.blok.spec.ScenarioStep
import dev.blok.style.SpaceToken
import dev.blok.style.StyleModifier
import dev.blok.style.SurfaceElevation
import dev.blok.style.ThemeMode
import dev.blok.style.ThemeSpec
import dev.blok.style.Tone
import dev.blok.topology.AutocompleteToken
import dev.blok.topology.DialogCommand
import dev.blok.topology.KeyboardModel
import dev.blok.topology.LayoutKind
import dev.blok.topology.SegmentedOption
import dev.blok.topology.SemanticIslandManifest
import dev.blok.topology.section
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

@Serializable
private sealed interface FlightTestIntent {
    @Serializable
    data class SetNote(val text: String) : FlightTestIntent

    @Serializable
    data class AddTokens(val delta: Int) : FlightTestIntent

    @Serializable
    data object ToggleReady : FlightTestIntent

    @Serializable
    data object Deploy : FlightTestIntent

    @Serializable
    data object ToggleTheme : FlightTestIntent
}

@Serializable
private data class TestItem(val key: String, val label: String)

private class FlightTestStore(val chronicle: Chronicle) {
    val note = chronicle.cell("test.note", "Initial <safe> & \"quoted\" note", label = "Note")
    val tokens = chronicle.cell("test.tokens", 20, label = "Tokens")
    val ready = chronicle.cell("test.ready", false, label = "Ready")
    val deployed = chronicle.cell("test.deployed", false, label = "Deployed")
    val theme = chronicle.cell("test.theme", ThemeMode.Dark, label = "Theme")
    val items = chronicle.cell(
        "test.items",
        listOf(
            TestItem("alpha", "Alpha Node"),
            TestItem("beta", "Beta Node"),
        ),
        label = "Items",
    )
}

private fun createFlightTestDefinition(): BlokDefinition<FlightTestStore, FlightTestIntent, Unit> {
    val codec = JsonIntentCodec(
        serializer = FlightTestIntent.serializer(),
        nameOf = {
            when (it) {
                is FlightTestIntent.SetNote -> "SetNote"
                is FlightTestIntent.AddTokens -> "AddTokens"
                FlightTestIntent.ToggleReady -> "ToggleReady"
                FlightTestIntent.Deploy -> "Deploy"
                FlightTestIntent.ToggleTheme -> "ToggleTheme"
            }
        },
    )

    return BlokDefinition(
        id = "blok.ssr.flight.test",
        description = "SSR & Flight Recorder verification blok",
        theme = ThemeSpec.synthesize(),
        intentCodec = codec,
        createStore = { FlightTestStore(it) },
        intentDescriptors = listOf(
            IntentDescriptor("SetNote", "Update note") { listOf(FlightTestIntent.SetNote("Updated")) },
            IntentDescriptor("AddTokens", "Add tokens") { listOf(FlightTestIntent.AddTokens(10)) },
            IntentDescriptor("ToggleReady", "Toggle ready") { listOf(FlightTestIntent.ToggleReady) },
            IntentDescriptor("Deploy", "Deploy") { listOf(FlightTestIntent.Deploy) },
            IntentDescriptor("ToggleTheme", "Toggle theme") { listOf(FlightTestIntent.ToggleTheme) },
        ),
        registerInvariants = { chronicle, store ->
            chronicle.registerInvariant("ready.required", "Must be ready before deploying") {
                if (store.deployed.value && !store.ready.value) {
                    InvariantVerdict.Fail("Cannot deploy while ready is false")
                } else {
                    InvariantVerdict.Pass
                }
            }
            chronicle.registerInvariant("tokens.bounds", "Tokens must remain within 0..100") {
                val t = store.tokens.value
                if (t < 0 || t > 100) {
                    InvariantVerdict.Fail("Tokens out of bounds: $t")
                } else {
                    InvariantVerdict.Pass
                }
            }
        },
        transition = { store, intent ->
            when (intent) {
                is FlightTestIntent.SetNote -> store.note.set(intent.text)
                is FlightTestIntent.AddTokens -> store.tokens.update { it + intent.delta }
                FlightTestIntent.ToggleReady -> store.ready.update { !it }
                FlightTestIntent.Deploy -> store.deployed.set(true)
                FlightTestIntent.ToggleTheme -> store.theme.update {
                    if (it == ThemeMode.Dark) ThemeMode.Light else ThemeMode.Dark
                }
            }
            emptyList()
        },
        titleSignal = { constSignal("SSR & Flight <Title>") },
        themeModeSignal = { it.theme },
        buildTopology = { store ->
            val c = store.chronicle
            header {
                row("header.row") {
                    badge("badge.mode", constSignal("SSR TEST"), constSignal(Tone.Cortex))
                    dialogInvoker(
                        id = "btn.open-help",
                        label = "Open Help",
                        targetDialogId = "dlg.help",
                        command = DialogCommand.ShowModal,
                    )
                }
            }

            main(
                headingId = "main-h1",
                title = constSignal("Mission <Control>"),
                subtitle = store.note,
            ) {
                section("sec.overview", "Overview") {
                    splitGrid("grid.stats") {
                        metricReadout(
                            id = "metric.tokens",
                            label = "Tokens",
                            value = c.computed("ui.tokensVal") { "${store.tokens.value}" },
                            tone = constSignal(Tone.Accent),
                        )
                        progressMeter(
                            id = "prog.tokens",
                            label = "Allocation",
                            current = c.computed("ui.progCur") { store.tokens.value.toDouble() },
                            max = constSignal(100.0),
                            valueText = c.computed("ui.progTxt") { "${store.tokens.value}/100" },
                        )
                    }

                    textField(
                        id = "field.note",
                        label = "Mission Note",
                        value = store.note,
                        autocomplete = AutocompleteToken.Off,
                        hint = "Enter mission note",
                        onInput = { FlightTestIntent.SetNote(it) },
                    )

                    rangeField(
                        id = "field.delta",
                        label = "Token Level",
                        value = store.tokens,
                        min = 0,
                        max = 100,
                        step = 5,
                        onChange = { FlightTestIntent.AddTokens(it - store.tokens.currentUntracked()) },
                    )

                    segmentedChoice(
                        id = "choice.theme",
                        groupLabel = "Color Theme",
                        selected = store.theme,
                        options = listOf(
                            SegmentedOption(ThemeMode.Dark, "Dark"),
                            SegmentedOption(ThemeMode.Light, "Light"),
                        ),
                        onSelect = { FlightTestIntent.ToggleTheme },
                    )

                    row("row.actions") {
                        actionTrigger("btn.ready", "Mark Ready", tone = Tone.Success) {
                            FlightTestIntent.ToggleReady
                        }
                        actionTrigger("btn.deploy", "Deploy Release", tone = Tone.Accent) {
                            FlightTestIntent.Deploy
                        }
                        inlinePopover(
                            invokerId = "btn.pop",
                            popoverId = "pop.info",
                            invokerLabel = "Info",
                            popoverAccessibleLabel = "Diagnostic info",
                        ) {
                            text("txt.pop", "Diagnostic snapshot")
                        }
                    }

                    showWhen("cond.ready", store.ready) {
                        text("txt.ready", "System ready for deployment")
                    }

                    semanticIsland(
                        id = "island.telemetry",
                        manifest = SemanticIslandManifest(
                            islandType = "sparkline",
                            role = "region",
                            accessibleName = constSignal("Token Sparkline"),
                            keyboardModel = KeyboardModel.None,
                        ),
                        props = store.tokens,
                        summaryText = c.computed("ui.islandSummary") { "Tokens=${store.tokens.value}" },
                        modifier = StyleModifier.Empty.padding(SpaceToken.Md).elevation(SurfaceElevation.Surface2),
                    )
                }

                section("sec.items", "Workstreams") {
                    keyedEach(
                        id = "list.items",
                        items = store.items,
                        keyOf = { it.key },
                        layout = LayoutKind.AutoCardSubgrid,
                    ) { key, itemSig ->
                        subgridCard(
                            id = "card.$key",
                            title = c.computed("card.$key.title") { itemSig.value.label },
                            body = {
                                text("card.$key.body", c.computed("card.$key.b") { "Item $key" })
                            },
                            actions = {
                                actionTrigger(
                                    id = "card.$key.act",
                                    label = constSignal("Ping $key"),
                                    accessibleName = constSignal("Ping $key"),
                                ) { FlightTestIntent.ToggleReady }
                            },
                        )
                    }
                }
            }

            footer {
                text("footer.txt", "Blok SSR Test Footer", subtle = true)
            }

            modalDialog(id = "dlg.help", title = constSignal("Help Dialog")) {
                text("dlg.body", "Modal body text")
            }
        },
    )
}

class SsrAndFlightRecorderTest {

    @Test
    fun htmlRendererProducesValidHtml5WithSynthesizedCssNodeIdsAndEscapedSnapshot() {
        val def = createFlightTestDefinition()
        val session = BlokSession(def)
        // Inject a string containing </script> and HTML metacharacters to verify escaping
        val res = session.dispatch(FlightTestIntent.SetNote("Payload </script><img src=x onerror=alert(1)> & \"test\""))
        assertTrue(res.accepted)

        val html = HtmlRenderer.renderDocument(
            session = session,
            scriptSrc = "/custom-bundle.js",
            includeSnapshotScript = true,
            runtimeMode = RuntimeMode.Production,
        )

        // Valid HTML5 doctype, theme attribute, meta tags, synthesized CSS
        assertTrue(html.startsWith("<!DOCTYPE html><html lang=\"en\" data-blok-theme=\"dark\">"))
        assertTrue(html.contains("<meta charset=\"utf-8\">"))
        assertTrue(html.contains("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">"))
        assertTrue(html.contains("<meta name=\"blok-runtime-mode\" content=\"production\">"))
        assertTrue(html.contains("<title>SSR &amp; Flight &lt;Title&gt;</title>"))
        assertTrue(html.contains("<style id=\"blok-synthesized-css\">"))
        assertTrue(html.contains("@layer blok.reset"))

        // Semantic landmarks, controls, and data-blok-node / data-blok-key attributes
        assertTrue(html.contains("<div id=\"blok-app\">"))
        assertTrue(html.contains("<div class=\"blok-shell\" data-blok-root=\"blok.ssr.flight.test\">"))
        assertTrue(html.contains("<header class=\"blok-header\" data-blok-node=\"landmark.header\">"))
        assertTrue(html.contains("<main class=\"blok-main\" data-blok-node=\"landmark.main\">"))
        assertTrue(html.contains("<h1 id=\"main-h1\" class=\"blok-h1\" tabindex=\"-1\">Mission &lt;Control&gt;</h1>"))
        assertTrue(html.contains("<section class=\"blok-section\" data-blok-node=\"sec.overview\">"))
        assertTrue(html.contains("<article class=\"blok-subgrid-card\" data-blok-node=\"card.alpha\""))
        assertTrue(html.contains("data-blok-key=\"alpha\""))
        assertTrue(html.contains("data-blok-key=\"beta\""))
        assertTrue(html.contains("<progress id=\"prog-prog.tokens\""))
        assertTrue(html.contains("<button type=\"button\" id=\"btn.deploy\""))
        assertTrue(html.contains("<input id=\"input-field.note\""))
        assertTrue(html.contains("<input id=\"range-field.delta\" type=\"range\""))
        assertTrue(html.contains("<dialog id=\"dlg.help\" class=\"blok-dialog\" data-blok-node=\"dlg.help\""))
        assertTrue(html.contains("popover=\"auto\""))
        assertTrue(html.contains("<footer class=\"blok-footer\" data-blok-node=\"landmark.footer\">"))
        assertTrue(html.contains("id=\"blok-live-polite\""))
        assertTrue(html.contains("id=\"blok-live-assertive\""))

        // HTML escaping for untrusted text in rendered DOM body
        val bodyHtml = html.substringBefore("<script id=\"blok-snapshot\"")
        assertFalse(bodyHtml.contains("<img src=x onerror=alert(1)>"))
        assertTrue(bodyHtml.contains("&lt;img src=x onerror=alert(1)&gt;"))

        // Embedded snapshot script with </script escaped as <\/script
        assertTrue(html.contains("<script id=\"blok-snapshot\" type=\"application/json\">"))
        assertTrue(html.contains("<\\/script"))
        assertFalse(html.contains("</script><img"))
        val snapStart = html.indexOf("<script id=\"blok-snapshot\" type=\"application/json\">") +
            "<script id=\"blok-snapshot\" type=\"application/json\">".length
        val snapEnd = html.indexOf("</script>", startIndex = snapStart)
        assertTrue(snapEnd > snapStart)
        val embeddedJson = html.substring(snapStart, snapEnd)
        val decodedSnapshot = Json { ignoreUnknownKeys = true }.decodeFromString(
            AgentSnapshot.serializer(),
            embeddedJson,
        )
        assertEquals("jvm-ssr", decodedSnapshot.source)
        assertEquals("blok.ssr.flight.test", decodedSnapshot.blokId)
        assertEquals(1L, decodedSnapshot.revision)

        // Script tag at end of body
        assertTrue(html.contains("<script src=\"/custom-bundle.js\"></script></body></html>"))

        // includeSnapshotScript = false omits blok-snapshot
        val noSnapHtml = HtmlRenderer.renderDocument(session, includeSnapshotScript = false)
        assertFalse(noSnapHtml.contains("id=\"blok-snapshot\""))
    }

    @Test
    fun flightRecorderRoundTripReplaysMultiStepSessionDeterministically() {
        val def = createFlightTestDefinition()
        val session = BlokSession(def)

        // Rejected intent must NOT appear in committed FlightRecorder trace
        val blocked = session.dispatch(FlightTestIntent.Deploy)
        assertFalse(blocked.accepted)

        // Committed multi-step sequence
        assertTrue(session.dispatch(FlightTestIntent.SetNote("Flight phase 1")).accepted)
        assertTrue(session.dispatch(FlightTestIntent.AddTokens(25)).accepted)
        assertTrue(session.dispatch(FlightTestIntent.ToggleReady).accepted)
        assertTrue(session.dispatch(FlightTestIntent.Deploy).accepted)
        assertTrue(session.dispatch(FlightTestIntent.ToggleTheme).accepted)

        val trace: FlightTrace = FlightRecorder.exportTrace(session)
        assertEquals("blok.ssr.flight.test", trace.blokId)
        assertEquals(0L, trace.initialRevision)
        assertEquals(5L, trace.currentRevision)
        assertEquals(5, trace.entries.size)
        assertEquals(listOf("SetNote", "AddTokens", "ToggleReady", "Deploy", "ToggleTheme"), trace.entries.map { it.intentName })

        val exportedJson = FlightRecorder.exportJson(session)
        val scenario = FlightRecorder.toScenario<FlightTestStore, FlightTestIntent>(
            traceJson = exportedJson,
            intentCodec = def.intentCodec,
            name = "Deterministic Flight Replay",
        )
        assertEquals("Deterministic Flight Replay", scenario.name)
        assertEquals(6, scenario.steps.size)
        assertIs<ScenarioStep.AssertNoAuditViolations<FlightTestStore, FlightTestIntent>>(scenario.steps.last())

        val aliasScenario = FlightRecorder.fromFlightRecorder<FlightTestStore, FlightTestIntent>(
            traceJson = exportedJson,
            intentCodec = def.intentCodec,
        )
        assertEquals(scenario.steps.size, aliasScenario.steps.size)

        val result = ScenarioRunner.runScenario(def, scenario)
        assertTrue(result.passed, "Flight replay failed: ${result.failureReason}")
        assertEquals(6, result.stepsExecuted)

        // Verify RuntimeMode values
        assertEquals(listOf(RuntimeMode.Development, RuntimeMode.Production), RuntimeMode.entries)
    }
}
