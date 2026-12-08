package dev.blok

import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.InvariantVerdict
import dev.blok.chronicle.SimulationVerdict
import dev.blok.chronicle.TransactionOutcome
import dev.blok.chronicle.constSignal
import dev.blok.spec.BlokDefinition
import dev.blok.spec.ChaosExplorer
import dev.blok.spec.IntentDescriptor
import dev.blok.spec.JsonIntentCodec
import dev.blok.spec.SemanticAuditor
import dev.blok.style.CssSynthesizer
import dev.blok.style.Oklch
import dev.blok.style.ThemeMode
import dev.blok.style.ThemeSpec
import dev.blok.style.Tone
import dev.blok.topology.section
import kotlinx.serialization.Serializable
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@Serializable
private sealed interface CounterIntent {
    @Serializable
    data class Add(val delta: Int) : CounterIntent

    @Serializable
    data class SetCap(val cap: Int) : CounterIntent

    @Serializable
    data object ToggleTheme : CounterIntent
}

private class CounterStore(chronicle: Chronicle) {
    val count = chronicle.cell("counter.count", 0, label = "Count")
    val cap = chronicle.cell("counter.cap", 10, label = "Maximum Cap")
    val theme = chronicle.cell("ui.theme", ThemeMode.Dark, label = "Theme Mode")
    val remaining = chronicle.computed("counter.remaining", "Remaining Capacity") {
        cap.value - count.value
    }
}

class BlokCoreTest {

    @Test
    fun mvccTransactionRollbackAndTimeTravel() {
        val chronicle = Chronicle()
        val count = chronicle.cell("count", 2)
        val cap = chronicle.cell("cap", 5)

        chronicle.registerInvariant("cap.limit", "Count must not exceed cap") {
            if (count.value <= cap.value) InvariantVerdict.Pass
            else InvariantVerdict.Fail("Count ${count.value} exceeds cap ${cap.value}")
        }

        val ok = chronicle.transact("Increment", """{"delta":2}""") {
            count.update { it + 2 }
        }
        assertTrue(ok is TransactionOutcome.Committed)
        assertEquals(4, chronicle.readNow { count.value })
        assertEquals(1L, chronicle.currentRevision.value)

        // Attempt violating invariant -> must reject and leave state untouched
        val rejected = chronicle.transact("IncrementOverflow", """{"delta":5}""") {
            count.update { it + 5 }
        }
        assertTrue(rejected is TransactionOutcome.Rejected)
        assertEquals("cap.limit", rejected.violations.single().invariantId)
        assertEquals(4, chronicle.readNow { count.value })
        assertEquals(1L, chronicle.currentRevision.value)

        // Time travel back to rev#0
        assertTrue(chronicle.timeTravel(dev.blok.chronicle.RevisionId(0L)))
        assertEquals(2, chronicle.readNow { count.value })

        // Time travel forward to rev#1
        assertTrue(chronicle.timeTravel(dev.blok.chronicle.RevisionId(1L)))
        assertEquals(4, chronicle.readNow { count.value })
    }

    @Test
    fun simulatedGuardReactivelyUpdatesAndExplainsCausalLineage() {
        val def = buildCounterBlok()
        val instance = def.instantiate()

        // Find the Add(+6) trigger guard via semantic evaluation
        val tree1 = SemanticAuditor.evaluateTree(instance.root, instance.chronicle)
        val addSixBefore = findNode(tree1, "btn.add-six")
        assertNotNull(addSixBefore)
        assertFalse(addSixBefore.disabled, "Add(+6) should be allowed when count=0, cap=10")

        // Dispatch Add(+6) -> count=6, cap=10 -> second Add(+6) would be 12 > 10, so guard must auto-block!
        val commit = instance.dispatch(CounterIntent.Add(6))
        assertTrue(commit is TransactionOutcome.Committed)

        val tree2 = SemanticAuditor.evaluateTree(instance.root, instance.chronicle)
        val addSixAfter = findNode(tree2, "btn.add-six")
        assertNotNull(addSixAfter)
        assertTrue(addSixAfter.disabled, "SimulatedGuard must auto-block Add(+6) when count=6, cap=10")
        assertTrue(addSixAfter.guardReason?.contains("cap.limit") == true)

        // Causal explanation of remaining computed traces back to Add(+6) at rev#1
        val proof = instance.chronicle.explainSignal(instance.store.remaining)
        assertEquals("Computed", proof.kind)
        assertEquals("4", proof.currentValue)
        val countOrigin = proof.upstream.first { it.id == "counter.count" }.origin
        assertNotNull(countOrigin)
        assertEquals("Add", countOrigin.intentName)
        assertEquals(1L, countOrigin.revision.value)
    }

    @Test
    fun oklchThemeGuaranteesWcagContrastInBothModesAndSynthesizesCss() {
        val theme = ThemeSpec.synthesize("Precision Test", brandHue = 245.0, cortexHue = 305.0)
        val checks = theme.auditAllTokenContrasts()
        assertTrue(checks.isNotEmpty())
        val failed = checks.filterNot { it.passed }
        assertTrue(failed.isEmpty(), "Expected all OKLCH token contrasts to pass, failed: $failed")

        val lowContrastBg = Oklch(0.22, 0.02, 240.0)
        val adjusted = Oklch(0.25, 0.14, 240.0).ensureContrast(lowContrastBg, 4.5)
        assertTrue(adjusted.contrastRatio(lowContrastBg) >= 4.5)

        val css = CssSynthesizer.synthesize(theme)
        assertTrue(css.contains("@layer blok.reset, blok.tokens, blok.layout"))
        assertTrue(css.contains("@container card"))
        assertTrue(css.contains("prefers-reduced-motion: reduce"))
    }

    @Test
    fun semanticAuditorDetectsAmbiguousButtonsAndChaosExplorerVerifiesValidBlok() {
        val validDef = buildCounterBlok()
        val report = ChaosExplorer.explore(validDef, timelines = 35, stepsPerTimeline = 15, seed = 1337L)
        assertTrue(report.passed, "Valid Blok should pass ChaosExplorer: ${report.failure}")
        assertEquals(35 * 15, report.totalStepsExecuted)
        assertTrue(report.guardRejectedIntents > 0, "Fuzzer should exercise invariant-rejected paths")

        // Now build a deliberately flawed Blok with ambiguous duplicate button names
        val flawedDef = buildCounterBlok(ambiguousButtonNames = true)
        val flawedReport = ChaosExplorer.explore(flawedDef, timelines = 5, stepsPerTimeline = 5, seed = 99L, auditEveryNSteps = 1)
        assertFalse(flawedReport.passed, "ChaosExplorer must catch ambiguous accessible button names")
        assertNotNull(flawedReport.failure)
        assertTrue(flawedReport.failure.reason.contains("a11y.disambiguated-actions"))
    }

    private fun buildCounterBlok(ambiguousButtonNames: Boolean = false): BlokDefinition<CounterStore, CounterIntent, Unit> {
        val codec = JsonIntentCodec(
            serializer = CounterIntent.serializer(),
            nameOf = {
                when (it) {
                    is CounterIntent.Add -> "Add"
                    is CounterIntent.SetCap -> "SetCap"
                    CounterIntent.ToggleTheme -> "ToggleTheme"
                }
            },
        )
        return BlokDefinition(
            id = "blok.counter.test",
            description = "Test counter blok",
            theme = ThemeSpec.synthesize(),
            intentCodec = codec,
            createStore = { CounterStore(it) },
            intentDescriptors = listOf(
                IntentDescriptor("Add", "Add delta") { listOf(CounterIntent.Add(2), CounterIntent.Add(6), CounterIntent.Add(-2)) },
                IntentDescriptor("SetCap", "Update cap") { listOf(CounterIntent.SetCap(5), CounterIntent.SetCap(15)) },
                IntentDescriptor("ToggleTheme", "Switch theme") { listOf(CounterIntent.ToggleTheme) },
            ),
            registerInvariants = { chronicle, store ->
                chronicle.registerInvariant("cap.limit", "Count stays within [0, cap]") {
                    when {
                        store.count.value < 0 -> InvariantVerdict.Fail("Count cannot be negative")
                        store.count.value > store.cap.value -> InvariantVerdict.Fail("Count ${store.count.value} exceeds cap ${store.cap.value}")
                        else -> InvariantVerdict.Pass
                    }
                }
            },
            transition = { store, intent ->
                when (intent) {
                    is CounterIntent.Add -> store.count.update { it + intent.delta }
                    is CounterIntent.SetCap -> store.cap.set(intent.cap)
                    CounterIntent.ToggleTheme -> store.theme.update {
                        if (it == ThemeMode.Dark) ThemeMode.Light else ThemeMode.Dark
                    }
                }
                emptyList()
            },
            titleSignal = { constSignal("Counter Test") },
            themeModeSignal = { it.theme },
            buildTopology = { store ->
                main(title = constSignal("Counter Topology")) {
                    section("sec.controls", "Controls") {
                        actionTrigger(
                            id = "btn.add-six",
                            label = if (ambiguousButtonNames) "Edit" else "Add 6",
                            accessibleName = if (ambiguousButtonNames) "Edit" else "Add 6 to counter",
                            tone = Tone.Accent,
                        ) { CounterIntent.Add(6) }

                        actionTrigger(
                            id = "btn.add-two",
                            label = if (ambiguousButtonNames) "Edit" else "Add 2",
                            accessibleName = if (ambiguousButtonNames) "Edit" else "Add 2 to counter",
                            tone = Tone.Success,
                        ) { CounterIntent.Add(2) }
                    }
                }
            },
        )
    }

    private fun findNode(
        node: dev.blok.spec.EvaluatedSemanticNode,
        id: String,
    ): dev.blok.spec.EvaluatedSemanticNode? {
        if (node.id == id) return node
        for (child in node.children) {
            val found = findNode(child, id)
            if (found != null) return found
        }
        return null
    }
}
