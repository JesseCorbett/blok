@file:OptIn(BlokInternal::class)

package dev.blok

import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.InvariantVerdict
import dev.blok.chronicle.TransactionOutcome
import dev.blok.chronicle.constSignal
import dev.blok.spec.AutoIntentCatalogBuilder
import dev.blok.spec.AutoIntentCodec
import dev.blok.spec.BlokDefinition
import dev.blok.spec.BlokStore
import dev.blok.spec.ChaosExplorer
import dev.blok.spec.IncompleteIntentCoverageException
import dev.blok.style.ThemeMode
import dev.blok.style.ThemeSpec
import dev.blok.style.Tone
import kotlinx.serialization.Serializable
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@Serializable
private enum class ErgonomicGate {
    Security,
    Fuzzer,
    Canary,
}

@Serializable
private sealed interface ErgonomicIntent {
    @Serializable
    data object ToggleTheme : ErgonomicIntent

    @Serializable
    data class SetGate(val gate: ErgonomicGate) : ErgonomicIntent

    @Serializable
    data class SetDryRun(val enabled: Boolean) : ErgonomicIntent

    @Serializable
    data class ConfigureGate(val gate: ErgonomicGate, val enabled: Boolean) : ErgonomicIntent

    @Serializable
    data class AdjustBudget(val delta: Int) : ErgonomicIntent

    @Serializable
    data class UpdateSearchFilter(val query: String) : ErgonomicIntent
}

private class NamespacedBudgetStore(chronicle: Chronicle) : BlokStore(chronicle, namespace = "budget") {
    val maxTokenBudget by cell(100_000)
    val allocatedTokens by cell(25_000, label = "Explicitly Labeled Allocated")
    val themeMode by serializedCell(ThemeMode.Dark)
    val activeGate by serializedCell(ErgonomicGate.Security)
    val remainingBudget by computed { maxTokenBudget.value - allocatedTokens.value }
}

private class DefaultNamespaceStore(chronicle: Chronicle) : BlokStore(chronicle) {
    val canarySloHealthy by cell(false)
    val dryRunEnabled by serializedCell(true)
    val summaryText by computed { "healthy=${canarySloHealthy.value},dry=${dryRunEnabled.value}" }
}

class ErgonomicsTest {

    @Test
    fun blokStoreDerivesStableIdsReadableLabelsAndReactivity() {
        val chronicle = Chronicle()
        val store = NamespacedBudgetStore(chronicle)

        assertEquals("budget.maxTokenBudget", store.maxTokenBudget.id.value)
        assertEquals("Max Token Budget", store.maxTokenBudget.label)

        assertEquals("budget.allocatedTokens", store.allocatedTokens.id.value)
        assertEquals("Explicitly Labeled Allocated", store.allocatedTokens.label)

        assertEquals("budget.themeMode", store.themeMode.id.value)
        assertEquals("Theme Mode", store.themeMode.label)

        assertEquals("budget.activeGate", store.activeGate.id.value)
        assertEquals("Active Gate", store.activeGate.label)

        assertEquals("budget.remainingBudget", store.remainingBudget.id.value)
        assertEquals("Remaining Budget", store.remainingBudget.label)

        // All derived CellIds are distinct
        val cellIds = chronicle.inspectCells().map { it.cellId.value }
        assertEquals(cellIds.distinct().size, cellIds.size)
        assertTrue("budget.maxTokenBudget" in cellIds)
        assertTrue("budget.allocatedTokens" in cellIds)
        assertTrue("budget.themeMode" in cellIds)
        assertTrue("budget.activeGate" in cellIds)

        // serializedCell formats values as JSON via chronicle.json
        val themeInfo = chronicle.inspectCells().first { it.cellId.value == "budget.themeMode" }
        assertEquals("\"Dark\"", themeInfo.valueRepr)

        // Default namespace falls back to class simpleName ("DefaultNamespaceStore")
        val defaultChronicle = Chronicle()
        val defaultStore = DefaultNamespaceStore(defaultChronicle)
        assertEquals("DefaultNamespaceStore.canarySloHealthy", defaultStore.canarySloHealthy.id.value)
        assertEquals("Canary Slo Healthy", defaultStore.canarySloHealthy.label)
        assertEquals("DefaultNamespaceStore.dryRunEnabled", defaultStore.dryRunEnabled.id.value)
        assertEquals("DefaultNamespaceStore.summaryText", defaultStore.summaryText.id.value)

        // Anonymous object falls back cleanly to "store" when simpleName is null
        val anonChronicle = Chronicle()
        val anonStore = object : BlokStore(anonChronicle) {
            val itemCount by cell(3)
        }
        assertEquals("store.itemCount", anonStore.itemCount.id.value)
        assertEquals("Item Count", anonStore.itemCount.label)

        // Reactivity inside Chronicle: bindings & computeds track delegated cells accurately
        val observedRemaining = mutableListOf<Int>()
        val handle = chronicle.subscribeBinding("test.remaining") {
            observedRemaining += store.remainingBudget.value
        }
        assertEquals(listOf(75_000), observedRemaining)

        val outcome = chronicle.transact("RaiseBudget") {
            store.maxTokenBudget.set(120_000)
        }
        assertTrue(outcome is TransactionOutcome.Committed)
        assertEquals(listOf(75_000, 95_000), observedRemaining)
        assertEquals(95_000, chronicle.readNow { store.remainingBudget.value })

        handle.dispose()
    }

    @Test
    fun autoIntentCodecRoundTripsWithFullShortAndOmittedTypeDiscriminator() {
        val codec = AutoIntentCodec(ErgonomicIntent.serializer())

        assertEquals(
            setOf("ToggleTheme", "SetGate", "SetDryRun", "ConfigureGate", "AdjustBudget", "UpdateSearchFilter"),
            codec.subtypeNames.toSet(),
        )
        assertEquals(6, codec.subtypeNames.size)

        val samples = listOf(
            ErgonomicIntent.ToggleTheme,
            ErgonomicIntent.SetGate(ErgonomicGate.Canary),
            ErgonomicIntent.SetDryRun(true),
            ErgonomicIntent.ConfigureGate(ErgonomicGate.Fuzzer, false),
            ErgonomicIntent.AdjustBudget(15_000),
            ErgonomicIntent.UpdateSearchFilter("mvcc"),
        )

        for (intent in samples) {
            val name = codec.intentName(intent)
            val encoded = codec.encodePayload(intent)
            assertEquals(intent, codec.decode(name, encoded))
            // Also decodes when intentName is empty and full "type" is present in payload
            assertEquals(intent, codec.decode("", encoded))
        }

        // Verify short intentName extraction without any handwritten `when`
        assertEquals("ToggleTheme", codec.intentName(ErgonomicIntent.ToggleTheme))
        assertEquals("AdjustBudget", codec.intentName(ErgonomicIntent.AdjustBudget(5)))

        // Decode when "type" field is omitted from payloadJson
        assertEquals(ErgonomicIntent.ToggleTheme, codec.decode("ToggleTheme", "{}"))
        assertEquals(ErgonomicIntent.ToggleTheme, codec.decode("ToggleTheme", ""))
        assertEquals(ErgonomicIntent.AdjustBudget(-42), codec.decode("AdjustBudget", """{"delta":-42}"""))
        assertEquals(ErgonomicIntent.SetGate(ErgonomicGate.Fuzzer), codec.decode("SetGate", """{"gate":"Fuzzer"}"""))
        assertEquals(
            ErgonomicIntent.ConfigureGate(ErgonomicGate.Canary, true),
            codec.decode("ConfigureGate", """{"gate":"Canary","enabled":true}"""),
        )

        // Decode when "type" field uses short subtype name instead of qualified serialName
        assertEquals(
            ErgonomicIntent.AdjustBudget(99),
            codec.decode("AdjustBudget", """{"type":"AdjustBudget","delta":99}"""),
        )

        // Unknown intent name without "type" fails clearly
        assertFailsWith<IllegalArgumentException> {
            codec.decode("NonExistentIntent", "{}")
        }
    }

    @Test
    fun autoIntentCatalogBuilderSynthesizesFiniteVariantsAndEnforcesCompleteCoverage() {
        // 1. Omitting non-synthesizable variants throws IncompleteIntentCoverageException naming exact variants
        val incompleteEx = assertFailsWith<IncompleteIntentCoverageException> {
            AutoIntentCatalogBuilder<NamespacedBudgetStore, ErgonomicIntent>(ErgonomicIntent.serializer())
                .buildAndVerifyComplete()
        }
        assertEquals(listOf("AdjustBudget", "UpdateSearchFilter"), incompleteEx.missingSubtypes)
        assertTrue(incompleteEx.message?.contains("AdjustBudget") == true)
        assertTrue(incompleteEx.message?.contains("UpdateSearchFilter") == true)

        // 2. Providing one and leaving the other still names the exact remaining missing variant
        val partialEx = assertFailsWith<IncompleteIntentCoverageException> {
            AutoIntentCatalogBuilder<NamespacedBudgetStore, ErgonomicIntent>(ErgonomicIntent.serializer())
                .provide<ErgonomicIntent.AdjustBudget>("Adjust token budget") {
                    listOf(ErgonomicIntent.AdjustBudget(10_000), ErgonomicIntent.AdjustBudget(-10_000))
                }
                .buildAndVerifyComplete()
        }
        assertEquals(listOf("UpdateSearchFilter"), partialEx.missingSubtypes)

        // 3. Covering AdjustBudget via provide() and UpdateSearchFilter via ignore() succeeds and auto-synthesizes finite variants
        val catalog = AutoIntentCatalogBuilder<NamespacedBudgetStore, ErgonomicIntent>(ErgonomicIntent.serializer())
            .provide<ErgonomicIntent.AdjustBudget>("Adjust token budget") {
                listOf(ErgonomicIntent.AdjustBudget(10_000), ErgonomicIntent.AdjustBudget(-10_000))
            }
            .ignore<ErgonomicIntent.UpdateSearchFilter>("UI-only search box")
            .buildAndVerifyComplete()

        assertEquals(
            setOf("ToggleTheme", "SetGate", "SetDryRun", "ConfigureGate", "AdjustBudget"),
            catalog.map { it.name }.toSet(),
        )
        assertEquals(5, catalog.size)

        val chronicle = Chronicle()
        val store = NamespacedBudgetStore(chronicle)
        chronicle.readNow {
            val byName = catalog.associateBy { it.name }

            assertEquals(listOf(ErgonomicIntent.ToggleTheme), byName.getValue("ToggleTheme").sampleIntents(this, store))
            assertEquals(
                ErgonomicGate.entries.map { ErgonomicIntent.SetGate(it) },
                byName.getValue("SetGate").sampleIntents(this, store),
            )
            assertEquals(
                listOf(ErgonomicIntent.SetDryRun(false), ErgonomicIntent.SetDryRun(true)),
                byName.getValue("SetDryRun").sampleIntents(this, store),
            )
            assertEquals(
                ErgonomicGate.entries.size * 2,
                byName.getValue("ConfigureGate").sampleIntents(this, store).size,
            )
            assertEquals(
                listOf(ErgonomicIntent.AdjustBudget(10_000), ErgonomicIntent.AdjustBudget(-10_000)),
                byName.getValue("AdjustBudget").sampleIntents(this, store),
            )
        }

        // 4. End-to-end integration with BlokDefinition + ChaosExplorer
        val def = BlokDefinition<NamespacedBudgetStore, ErgonomicIntent, Unit>(
            id = "blok.ergonomics.test",
            description = "Ergonomics integration test blok",
            theme = ThemeSpec.synthesize(),
            intentCodec = AutoIntentCodec(ErgonomicIntent.serializer()),
            createStore = { NamespacedBudgetStore(it) },
            intentDescriptors = catalog,
            registerInvariants = { c, s ->
                c.registerInvariant("budget.non-negative", "Max budget must remain >= allocated") {
                    if (s.remainingBudget.value >= 0) InvariantVerdict.Pass
                    else InvariantVerdict.Fail("Remaining budget negative: ${s.remainingBudget.value}")
                }
            },
            transition = { s, intent ->
                when (intent) {
                    ErgonomicIntent.ToggleTheme -> s.themeMode.update {
                        if (it == ThemeMode.Dark) ThemeMode.Light else ThemeMode.Dark
                    }
                    is ErgonomicIntent.SetGate -> s.activeGate.set(intent.gate)
                    is ErgonomicIntent.SetDryRun -> Unit
                    is ErgonomicIntent.ConfigureGate -> s.activeGate.set(intent.gate)
                    is ErgonomicIntent.AdjustBudget -> s.maxTokenBudget.update { it + intent.delta }
                    is ErgonomicIntent.UpdateSearchFilter -> Unit
                }
                emptyList()
            },
            titleSignal = { constSignal("Ergonomics Test") },
            themeModeSignal = { it.themeMode },
            buildTopology = { _ ->
                addNode(
                    dev.blok.topology.PrimitiveElementNode(
                        id = dev.blok.chronicle.NodeId("btn.toggle-theme"),
                        tag = "button",
                        text = constSignal("Toggle Theme"),
                        accessibleLabel = "Toggle theme mode",
                        interactive = true,
                        guard = guardFor("btn.toggle-theme") { ErgonomicIntent.ToggleTheme },
                        onClick = { ErgonomicIntent.ToggleTheme },
                    ),
                )
            },
        )

        val report = ChaosExplorer.explore(def, timelines = 12, stepsPerTimeline = 8, seed = 42L)
        assertTrue(report.passed, "ChaosExplorer failed: ${report.failure}")
        assertFalse(report.intentCoverage.isEmpty())
    }
}
