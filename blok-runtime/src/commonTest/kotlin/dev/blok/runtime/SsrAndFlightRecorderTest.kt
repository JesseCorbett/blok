@file:OptIn(BlokInternal::class)

package dev.blok.runtime

import dev.blok.BlokInternal
import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.ChronicleConfig
import dev.blok.chronicle.InvariantVerdict
import dev.blok.chronicle.constSignal
import dev.blok.runtime.flight.FlightRecorder
import dev.blok.runtime.flight.FlightTrace
import dev.blok.runtime.flight.RuntimeMode
import dev.blok.runtime.ssr.HtmlRenderer
import dev.blok.spec.BlokDefinition
import dev.blok.spec.BlokStore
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
import dev.blok.chronicle.NodeId
import dev.blok.topology.KeyboardModel
import dev.blok.topology.LayoutKind
import dev.blok.topology.PrimitiveElementNode
import dev.blok.topology.SemanticIslandManifest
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
            addNode(
                PrimitiveElementNode(
                    id = NodeId("sec.overview"),
                    tag = "section",
                    children = buildChildNodes {
                        addNode(PrimitiveElementNode(NodeId("txt.note"), tag = "p", text = store.note))
                        addNode(
                            PrimitiveElementNode(
                                id = NodeId("field.note"),
                                tag = "input",
                                staticAttrs = mapOf("type" to "text", "autocomplete" to "off"),
                                inputValue = store.note,
                                accessibleLabel = "Mission Note",
                                interactive = true,
                                onInput = { FlightTestIntent.SetNote(it) },
                            ),
                        )
                        addNode(
                            PrimitiveElementNode(
                                id = NodeId("field.delta"),
                                tag = "input",
                                staticAttrs = mapOf("type" to "range", "min" to "0", "max" to "100", "step" to "5"),
                                inputValue = c.computed("ui.tokStr") { store.tokens.value.toString() },
                                accessibleLabel = "Token Level",
                                interactive = true,
                                onChange = { raw ->
                                    FlightTestIntent.AddTokens((raw.toIntOrNull() ?: 0) - store.tokens.currentUntracked())
                                },
                            ),
                        )
                        addNode(
                            PrimitiveElementNode(
                                id = NodeId("btn.ready"),
                                tag = "button",
                                staticAttrs = mapOf("type" to "button"),
                                text = constSignal("Mark Ready"),
                                accessibleLabel = "Mark Ready",
                                interactive = true,
                                guard = guardFor("btn.ready") { FlightTestIntent.ToggleReady },
                                onClick = { FlightTestIntent.ToggleReady },
                            ),
                        )
                        addNode(
                            PrimitiveElementNode(
                                id = NodeId("btn.deploy"),
                                tag = "button",
                                staticAttrs = mapOf("type" to "button"),
                                text = constSignal("Deploy Release"),
                                accessibleLabel = "Deploy Release",
                                interactive = true,
                                guard = guardFor("btn.deploy") { FlightTestIntent.Deploy },
                                onClick = { FlightTestIntent.Deploy },
                            ),
                        )
                        addNode(
                            PrimitiveElementNode(
                                id = NodeId("pop.info"),
                                tag = "div",
                                staticAttrs = mapOf("popover" to "auto"),
                                accessibleLabel = "Diagnostic info",
                                children = listOf(
                                    PrimitiveElementNode(NodeId("txt.pop"), tag = "p", text = constSignal("Diagnostic snapshot")),
                                ),
                            ),
                        )
                        whenTrue("cond.ready", store.ready) {
                            addNode(PrimitiveElementNode(NodeId("txt.ready"), tag = "p", text = constSignal("System ready for deployment")))
                        }
                        island(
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
                    },
                ),
            )
            addNode(
                PrimitiveElementNode(
                    id = NodeId("sec.items"),
                    tag = "section",
                    children = buildChildNodes {
                        keyedList(
                            id = "list.items",
                            items = store.items,
                            keyOf = { it.key },
                            layout = LayoutKind.AutoCardSubgrid,
                        ) { key, itemSig ->
                            addNode(
                                PrimitiveElementNode(
                                    id = NodeId("card.$key"),
                                    tag = "article",
                                    children = listOf(
                                        PrimitiveElementNode(NodeId("card.$key.title"), tag = "h3", text = c.computed("card.$key.title") { itemSig.value.label }),
                                        PrimitiveElementNode(NodeId("card.$key.body"), tag = "p", text = c.computed("card.$key.b") { "Item $key" }),
                                    ),
                                ),
                            )
                        }
                    },
                ),
            )
            addNode(
                PrimitiveElementNode(
                    id = NodeId("dlg.help"),
                    tag = "dialog",
                    staticAttrs = mapOf("closedby" to "any"),
                    accessibleLabel = "Help Dialog",
                    children = listOf(
                        PrimitiveElementNode(NodeId("dlg.body"), tag = "p", text = constSignal("Modal body text")),
                    ),
                ),
            )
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
        assertTrue(html.contains("<main class=\"blok-main\" data-blok-node=\"landmark.main\">"))
        assertTrue(html.contains("<h1 id=\"blok-main-heading\" class=\"blok-h1\" tabindex=\"-1\">SSR &amp; Flight &lt;Title&gt;</h1>"))
        assertTrue(html.contains("<section data-blok-node=\"sec.overview\""))
        assertTrue(html.contains("<article data-blok-node=\"card.alpha\""))
        assertTrue(html.contains("data-blok-key=\"alpha\""))
        assertTrue(html.contains("data-blok-key=\"beta\""))
        assertTrue(html.contains("<button data-blok-node=\"btn.deploy\""))
        assertTrue(html.contains("<input data-blok-node=\"field.note\""))
        assertTrue(html.contains("<input data-blok-node=\"field.delta\""))
        assertTrue(html.contains("<dialog data-blok-node=\"dlg.help\""))
        assertTrue(html.contains("popover=\"auto\""))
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

    @Test
    fun flightRecorderEvictionCapturesBaselineSnapshotAndReplaysMidSessionDeterministically() {
        val def = createFlightTestDefinition()

        // Test both checkpointInterval <= maxHistoryEntries and checkpointInterval > maxHistoryEntries
        for (checkpointInterval in listOf(2, 10)) {
            val boundedChronicle = Chronicle(
                config = ChronicleConfig(maxHistoryEntries = 3, checkpointInterval = checkpointInterval),
            )
            val session = BlokSession(def, def.instantiate(chronicle = boundedChronicle))

            // Early revisions (1..3) will be evicted when revisions 4..6 commit:
            // Rev 1 sets ready=true, which is REQUIRED by invariant `ready.required` for rev 6's Deploy!
            assertTrue(session.dispatch(FlightTestIntent.ToggleReady).accepted) // rev 1 (evicted)
            assertTrue(session.dispatch(FlightTestIntent.AddTokens(15)).accepted) // rev 2 (evicted): tokens=35
            assertTrue(session.dispatch(FlightTestIntent.SetNote("Pre-eviction note")).accepted) // rev 3 (evicted)
            assertTrue(session.dispatch(FlightTestIntent.AddTokens(10)).accepted) // rev 4 (retained): tokens=45
            assertTrue(session.dispatch(FlightTestIntent.AddTokens(5)).accepted) // rev 5 (retained): tokens=50
            assertTrue(session.dispatch(FlightTestIntent.Deploy).accepted) // rev 6 (retained): requires ready=true!

            val trace = FlightRecorder.exportTrace(session)
            assertEquals(3L, trace.initialRevision, "checkpointInterval=$checkpointInterval")
            assertEquals(6L, trace.currentRevision)
            assertEquals(3, trace.entries.size)
            assertEquals(listOf("AddTokens", "AddTokens", "Deploy"), trace.entries.map { it.intentName })
            assertTrue(trace.baselineCellsJson.isNotEmpty(), "Post-eviction trace must include baselineCellsJson")
            assertEquals("true", trace.baselineCellsJson["test.ready"])
            assertEquals("35", trace.baselineCellsJson["test.tokens"])

            val exportedJson = FlightRecorder.exportJson(session)
            var replayedTokens = -1
            var replayedReady = false
            var replayedDeployed = false
            var replayedNote = ""
            var replayedRev = -1L

            val replayResult = FlightRecorder.replay(
                definition = def,
                traceJson = exportedJson,
                name = "Evicted Flight Replay (cp=$checkpointInterval)",
            ) { replayed ->
                replayedTokens = replayed.chronicle.readNow { replayed.store.tokens.value }
                replayedReady = replayed.chronicle.readNow { replayed.store.ready.value }
                replayedDeployed = replayed.chronicle.readNow { replayed.store.deployed.value }
                replayedNote = replayed.chronicle.readNow { replayed.store.note.value }
                replayedRev = replayed.chronicle.currentRevision.value
            }
            assertTrue(replayResult.passed, "Post-eviction replay failed (cp=$checkpointInterval): ${replayResult.failureReason}")
            assertEquals(50, replayedTokens)
            assertTrue(replayedReady)
            assertTrue(replayedDeployed)
            assertEquals("Pre-eviction note", replayedNote)
            assertEquals(6L, replayedRev)
        }
    }

    @Test
    fun flightRecorderToScenarioHydratesBaselineForBlokStoreWithScenarioRunner() {
        class EvictBlokStore(chronicle: Chronicle) : BlokStore(chronicle, "evict") {
            val ready by serializedCell(false)
            val tokens by serializedCell(10)
            val deployed by serializedCell(false)
            val theme by serializedCell(ThemeMode.Dark)
        }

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
        val def = BlokDefinition<EvictBlokStore, FlightTestIntent, Unit>(
            id = "blok.evict.store.test",
            description = "BlokStore eviction replay test",
            theme = ThemeSpec.synthesize(),
            intentCodec = codec,
            createStore = { EvictBlokStore(it) },
            intentDescriptors = emptyList(),
            registerInvariants = { chronicle, store ->
                chronicle.registerInvariant("ready.required", "Must be ready before deploying") {
                    if (store.deployed.value && !store.ready.value) {
                        InvariantVerdict.Fail("Not ready")
                    } else {
                        InvariantVerdict.Pass
                    }
                }
            },
            transition = { store, intent ->
                when (intent) {
                    FlightTestIntent.ToggleReady -> store.ready.update { !it }
                    is FlightTestIntent.AddTokens -> store.tokens.update { it + intent.delta }
                    FlightTestIntent.Deploy -> store.deployed.set(true)
                    FlightTestIntent.ToggleTheme -> store.theme.update {
                        if (it == ThemeMode.Dark) ThemeMode.Light else ThemeMode.Dark
                    }
                    is FlightTestIntent.SetNote -> Unit
                }
                emptyList()
            },
            titleSignal = { constSignal("Evict Store") },
            themeModeSignal = { it.theme },
        )

        val bounded = Chronicle(config = ChronicleConfig(maxHistoryEntries = 2, checkpointInterval = 2))
        val session = BlokSession(def, def.instantiate(chronicle = bounded))
        assertTrue(session.dispatch(FlightTestIntent.ToggleReady).accepted) // rev 1 (evicted)
        assertTrue(session.dispatch(FlightTestIntent.AddTokens(20)).accepted) // rev 2 (evicted)
        assertTrue(session.dispatch(FlightTestIntent.AddTokens(5)).accepted) // rev 3 (retained)
        assertTrue(session.dispatch(FlightTestIntent.Deploy).accepted) // rev 4 (retained, needs ready=true!)

        val exported = FlightRecorder.exportJson(session)
        val scenario = FlightRecorder.toScenario<EvictBlokStore, FlightTestIntent>(
            traceJson = exported,
            intentCodec = def.intentCodec,
            name = "ScenarioRunner Post-Eviction Replay",
        )
        val scenarioResult = ScenarioRunner.runScenario(def, scenario)
        assertTrue(scenarioResult.passed, "ScenarioRunner post-eviction replay failed: ${scenarioResult.failureReason}")
    }

    @Test
    fun htmlRendererRendersRawHtmlClassToggleBindingViaRenderHtmlWithoutRegex() {
        val codec = JsonIntentCodec(
            serializer = FlightTestIntent.serializer(),
            nameOf = {
                when (it) {
                    FlightTestIntent.ToggleReady -> "ToggleReady"
                    else -> "Other"
                }
            },
        )
        val def = BlokDefinition<FlightTestStore, FlightTestIntent, Unit>(
            id = "blok.raw.class.ssr",
            description = "ClassToggleBinding SSR test",
            theme = ThemeSpec.synthesize(),
            intentCodec = codec,
            createStore = { FlightTestStore(it) },
            intentDescriptors = emptyList(),
            registerInvariants = { _, _ -> },
            transition = { store, intent ->
                if (intent == FlightTestIntent.ToggleReady) store.ready.update { !it }
                emptyList()
            },
            titleSignal = { constSignal("ClassToggle SSR") },
            themeModeSignal = { it.theme },
            buildTopology = { store ->
                addNode(
                    dev.blok.topology.RawHtmlNode(
                        id = NodeId("raw.badge"),
                        html = "<span data-blok-slot=\"slot-0\">Standby</span>",
                        bindings = listOf(
                            dev.blok.topology.RawHtmlBinding.ClassToggleBinding("slot-0", "is-ready", store.ready),
                        ),
                        renderHtml = {
                            val cls = if (store.ready.value) " class=\"is-ready\"" else ""
                            val label = if (store.ready.value) "Ready" else "Standby"
                            "<span data-blok-slot=\"slot-0\"$cls>$label</span>"
                        },
                    ),
                )
            },
        )

        val session = BlokSession(def)
        val before = HtmlRenderer.renderDocument(session, includeSnapshotScript = false)
        assertTrue(before.contains("<span data-blok-slot=\"slot-0\">Standby</span>"))
        assertFalse(before.contains("is-ready"))

        assertTrue(session.dispatch(FlightTestIntent.ToggleReady).accepted)
        val after = HtmlRenderer.renderDocument(session, includeSnapshotScript = false)
        assertTrue(after.contains("<span data-blok-slot=\"slot-0\" class=\"is-ready\">Ready</span>"))
    }

    @Test
    fun htmlRendererRendersGuardedButtonsWithAriaDisabledDescriptionImpactAndHintWithoutNativeDisabled() {
        val def = createFlightTestDefinition()
        val session = BlokSession(def)

        val blockedHtml = HtmlRenderer.renderDocument(session, includeSnapshotScript = false)
        val deployTag = blockedHtml.substringAfter("<button data-blok-node=\"btn.deploy\"").substringBefore(">")
        assertTrue(deployTag.contains("aria-disabled=\"true\""), "Expected aria-disabled=true on blocked button: $deployTag")
        assertFalse(deployTag.contains(" disabled"), "Guarded button must NOT emit native disabled: $deployTag")
        assertTrue(deployTag.contains("data-blok-guard-status=\"blocked\""), "Expected blocked guard status: $deployTag")
        assertTrue(deployTag.contains("aria-description=\"[ready.required]"), "Expected aria-description reason: $deployTag")

        val readyTag = blockedHtml.substringAfter("<button data-blok-node=\"btn.ready\"").substringBefore(">")
        assertFalse(readyTag.contains("aria-disabled=\"true\""), "Allowed button should not be aria-disabled: $readyTag")
        assertTrue(readyTag.contains("data-blok-guard-status=\"allowed\""), "Expected allowed guard status: $readyTag")
        assertTrue(readyTag.contains("data-blok-impact="), "Expected data-blok-impact on allowed button: $readyTag")

        // Mark ready -> btn.deploy unlocks in SSR with data-blok-impact and no aria-disabled
        assertTrue(session.dispatch(FlightTestIntent.ToggleReady).accepted)
        val unlockedHtml = HtmlRenderer.renderDocument(session, includeSnapshotScript = false)
        val unlockedDeployTag = unlockedHtml.substringAfter("<button data-blok-node=\"btn.deploy\"").substringBefore(">")
        assertFalse(unlockedDeployTag.contains("aria-disabled=\"true\""), "Unlocked button must clear aria-disabled: $unlockedDeployTag")
        assertTrue(unlockedDeployTag.contains("data-blok-guard-status=\"allowed\""), "Unlocked button must show allowed status: $unlockedDeployTag")
        assertTrue(unlockedDeployTag.contains("data-blok-impact="), "Unlocked button must expose data-blok-impact: $unlockedDeployTag")
    }
}
