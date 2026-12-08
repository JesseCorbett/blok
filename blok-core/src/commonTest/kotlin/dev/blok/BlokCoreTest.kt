@file:OptIn(BlokInternal::class)

package dev.blok

import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.ChronicleConfig
import dev.blok.chronicle.CoalescePolicy
import dev.blok.chronicle.InvariantVerdict
import dev.blok.chronicle.RevisionId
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
        assertTrue(report.uniqueStatesVisited > 1, "ChaosExplorer must track unique visited state fingerprints")

        // Now build a deliberately flawed Blok with ambiguous duplicate button names
        val flawedDef = buildCounterBlok(ambiguousButtonNames = true)
        val flawedReport = ChaosExplorer.explore(flawedDef, timelines = 5, stepsPerTimeline = 5, seed = 99L, auditEveryNSteps = 1)
        assertFalse(flawedReport.passed, "ChaosExplorer must catch ambiguous accessible button names")
        assertNotNull(flawedReport.failure)
        assertTrue(flawedReport.failure.reason.contains("a11y.disambiguated-actions"))
    }

    @Test
    fun boundedRingBufferEvictsOldRevisionsAndTimeTravelReconstructsFromCheckpoints() {
        val chronicle = Chronicle(
            config = ChronicleConfig(maxHistoryEntries = 6, checkpointInterval = 3),
        )
        val counter = chronicle.cell("counter", 0)
        val mirror = chronicle.cell("mirror", 0)

        for (step in 1..10) {
            val outcome = chronicle.transact("Step$step") {
                counter.set(step)
                if (step % 2 == 0) mirror.set(step * 10)
            }
            assertTrue(outcome is TransactionOutcome.Committed)
        }

        assertEquals(6, chronicle.historySize())
        assertTrue(chronicle.checkpointCount() in 1..4)
        assertEquals(5L, chronicle.history.first().revision.value)
        assertEquals(10L, chronicle.history.last().revision.value)

        // Evicted revisions (0..4) must not be reachable
        for (evicted in 0L..4L) {
            assertFalse(chronicle.timeTravel(RevisionId(evicted)), "Revision $evicted should be evicted")
        }

        // All retained revisions (5..10) reconstruct exact values & origins from prior checkpoint + deltas
        val expectedMirrors = mapOf(
            5L to 40,
            6L to 60,
            7L to 60,
            8L to 80,
            9L to 80,
            10L to 100,
        )
        for (rev in listOf(7L, 5L, 10L, 6L, 9L, 8L)) {
            assertTrue(chronicle.timeTravel(RevisionId(rev)), "Revision $rev should be retained")
            assertEquals(rev.toInt(), chronicle.readNow { counter.value })
            assertEquals(expectedMirrors[rev], chronicle.readNow { mirror.value })
            assertEquals("Step$rev", chronicle.inspectCells().first { it.cellId.value == "counter" }.lastOrigin?.intentName)
        }

        // Also test maxHistoryEntries < checkpointInterval (anchor checkpoint advances across evictions)
        val smallWindow = Chronicle(
            config = ChronicleConfig(maxHistoryEntries = 3, checkpointInterval = 10),
        )
        val item = smallWindow.cell("item", 0)
        for (i in 1..12) {
            smallWindow.transact("Set$i") { item.set(i) }
        }
        assertEquals(3, smallWindow.historySize())
        assertTrue(smallWindow.checkpointCount() >= 1)
        assertFalse(smallWindow.timeTravel(RevisionId(9L)))
        assertTrue(smallWindow.timeTravel(RevisionId(10L)))
        assertEquals(10, smallWindow.readNow { item.value })
        assertTrue(smallWindow.timeTravel(RevisionId(12L)))
        assertEquals(12, smallWindow.readNow { item.value })
    }

    @Test
    fun coalescingMergesRapidTransactionsWhileUpdatingBindingsImmediately() {
        val chronicle = Chronicle()
        val slider = chronicle.cell("slider", 0)
        val observed = mutableListOf<Int>()
        val handle = chronicle.subscribeBinding("slider.obs") {
            observed += slider.value
        }
        assertEquals(listOf(0), observed)

        chronicle.transact("Init") { slider.set(1) }
        assertEquals(1L, chronicle.currentRevision.value)

        // Consecutive coalesced transactions within window merge into rev#2
        val policy = CoalescePolicy(key = "slider.drag", windowMs = 10_000L)
        chronicle.transact("Drag", """{"v":2}""", coalescePolicy = policy) { slider.set(2) }
        chronicle.transact("Drag", """{"v":3}""", coalescePolicy = policy) { slider.set(3) }
        chronicle.transact("Drag", """{"v":4}""", coalescePolicy = policy) { slider.set(4) }

        assertEquals(2L, chronicle.currentRevision.value)
        assertEquals(2, chronicle.historySize())
        // Surgical binding ran immediately for every single update (0 -> 1 -> 2 -> 3 -> 4)
        assertEquals(listOf(0, 1, 2, 3, 4), observed)

        val mergedEntry = chronicle.history.last()
        val delta = mergedEntry.mutatedCells.single()
        assertEquals("1", delta.before)
        assertEquals("4", delta.after)
        assertEquals("1", slider.lastOrigin?.previousValueRepr)
        assertEquals("4", slider.lastOrigin?.newValueRepr)

        // Different coalesce key or expired window creates a new revision
        chronicle.transact("Other", coalescePolicy = CoalescePolicy("other", windowMs = 10_000L)) { slider.set(5) }
        assertEquals(3L, chronicle.currentRevision.value)
        chronicle.transact("Expired", coalescePolicy = CoalescePolicy("other", windowMs = -1L)) { slider.set(6) }
        assertEquals(4L, chronicle.currentRevision.value)

        assertTrue(chronicle.timeTravel(RevisionId(1L)))
        assertEquals(1, chronicle.readNow { slider.value })
        assertTrue(chronicle.timeTravel(RevisionId(2L)))
        assertEquals(4, chronicle.readNow { slider.value })
        handle.dispose()

        // Verify BlokDefinition coalescePolicy wiring through BlokInstance.dispatch
        val def = buildCounterBlok(
            coalescePolicy = { intent ->
                if (intent is CounterIntent.Add) CoalescePolicy("counter.add", windowMs = 10_000L) else null
            },
        )
        val instance = def.instantiate()
        instance.dispatch(CounterIntent.Add(2))
        instance.dispatch(CounterIntent.Add(2))
        assertEquals(1L, instance.chronicle.currentRevision.value)
        assertEquals(4, instance.chronicle.readNow { instance.store.count.value })
        instance.dispatch(CounterIntent.ToggleTheme)
        assertEquals(2L, instance.chronicle.currentRevision.value)
    }

    @Test
    fun dependencyIndexedInvariantsSkipUnrelatedTransactions() {
        val chronicle = Chronicle()
        val cellA = chronicle.cell("a", 0)
        val cellB = chronicle.cell("b", 0)

        chronicle.registerInvariant("inv.a", "a >= 0") {
            if (cellA.value >= 0) InvariantVerdict.Pass else InvariantVerdict.Fail("a < 0")
        }
        chronicle.registerInvariant("inv.b", "b >= 0") {
            if (cellB.value >= 0) InvariantVerdict.Pass else InvariantVerdict.Fail("b < 0")
        }

        // First transaction: both invariants have empty trackedCells -> both run (2 evaluations)
        chronicle.transact("UpdateA1") { cellA.set(1) }
        assertEquals(2L, chronicle.invariantEvaluationsCount)

        // Second transaction touching only cellA: inv.b skipped -> only 1 evaluation
        chronicle.transact("UpdateA2") { cellA.set(2) }
        assertEquals(3L, chronicle.invariantEvaluationsCount)

        // dryRun touching only cellB: inv.a skipped -> only 1 evaluation
        val dry = chronicle.dryRun("DryB") { cellB.set(5) }
        assertTrue(dry is SimulationVerdict.Allowed)
        assertEquals(4L, chronicle.invariantEvaluationsCount)

        // auditCurrentInvariants evaluates ALL invariants regardless of overlay
        val auditViolations = chronicle.auditCurrentInvariants()
        assertTrue(auditViolations.isEmpty())
        assertEquals(6L, chronicle.invariantEvaluationsCount)
    }

    @Test
    fun graphDisposalAndKeyedSignalBypassMvccAndNotifySurgicalBindings() {
        val chronicle = Chronicle()
        val row1 = chronicle.keyedSignal("row.1", "alpha")
        val row2 = chronicle.keyedSignal("row.2", "beta")
        val derived1 = chronicle.computed("derived.row1") { "item:${row1.value}" }

        assertEquals(1, chronicle.activeComputedCount())
        assertEquals(2, chronicle.activeKeyedSignalCount())

        val seenRow1 = mutableListOf<String>()
        val seenRow2 = mutableListOf<String>()
        val h1 = chronicle.subscribeBinding("bind.row1") { seenRow1 += derived1.value }
        val h2 = chronicle.subscribeBinding("bind.row2") { seenRow2 += row2.value }

        assertEquals(listOf("item:alpha"), seenRow1)
        assertEquals(listOf("beta"), seenRow2)

        // KeyedSignal updateValue triggers dependent computed & binding without MVCC history entry
        val patches = row1.updateValue("alpha-2")
        assertEquals(1, patches)
        assertEquals(0, chronicle.historySize())
        assertEquals(0L, chronicle.currentRevision.value)
        assertEquals(listOf("item:alpha", "item:alpha-2"), seenRow1)
        assertEquals(listOf("beta"), seenRow2)

        // Disposing computed and keyed signal cleans up Chronicle registries
        assertTrue(chronicle.disposeComputed(derived1.id))
        assertFalse(chronicle.disposeComputed(derived1.id))
        assertEquals(0, chronicle.activeComputedCount())

        row1.dispose()
        assertEquals(1, chronicle.activeKeyedSignalCount())
        assertEquals(0, row1.updateValue("alpha-3"))

        h1.dispose()
        h2.dispose()
        row2.dispose()
    }

    @Test
    fun serializedSnapshotExportImportAndBaselineSurviveEviction() {
        val chronicle = Chronicle(
            config = ChronicleConfig(maxHistoryEntries = 2, checkpointInterval = 2),
        )
        val count = chronicle.serializedCell("test.count", 1)
        val title = chronicle.cell("test.title", "init")
        val flag = chronicle.cell("test.flag", false)

        chronicle.transact("S1") {
            count.set(10)
            flag.set(true)
        }
        chronicle.transact("S2") { title.set("mid") }
        chronicle.transact("S3") { count.set(20) }
        chronicle.transact("S4") { title.set("end") }

        // Revisions 1 and 2 evicted; retained history is [3, 4], so baseline is rev#2
        assertEquals(2L, chronicle.baselineRevision.value)
        val baseline = chronicle.exportBaselineSerializedSnapshot()
        assertEquals("10", baseline["test.count"])
        assertEquals("\"mid\"", baseline["test.title"])
        assertEquals("true", baseline["test.flag"])

        val current = chronicle.exportSerializedSnapshot()
        assertEquals("20", current["test.count"])
        assertEquals("\"end\"", current["test.title"])
        assertEquals("true", current["test.flag"])

        // Hydrate a fresh Chronicle (with reactive binding + unknown extra key in payload)
        val target = Chronicle()
        val tCount = target.serializedCell("test.count", 0)
        val tTitle = target.cell("test.title", "")
        val tFlag = target.cell("test.flag", false)
        var observedCount = -1
        val handle = target.subscribeBinding("obs.count") { observedCount = tCount.value }
        assertEquals(0, observedCount)

        val applied = target.importSerializedSnapshot(
            snapshotJson = current + ("unknown.cell" to "123"),
            baseRevision = RevisionId(4L),
        )
        assertEquals(3, applied)
        assertEquals(4L, target.currentRevision.value)
        assertEquals(4L, target.baselineRevision.value)
        assertEquals(20, observedCount)
        assertEquals(20, target.readNow { tCount.value })
        assertEquals("end", target.readNow { tTitle.value })
        assertTrue(target.readNow { tFlag.value })
        handle.dispose()
    }

    private fun buildCounterBlok(
        ambiguousButtonNames: Boolean = false,
        coalescePolicy: (CounterIntent) -> CoalescePolicy? = { null },
    ): BlokDefinition<CounterStore, CounterIntent, Unit> {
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
            buildTopology = { _ ->
                addNode(
                    dev.blok.topology.PrimitiveElementNode(
                        id = dev.blok.chronicle.NodeId("btn.add-six"),
                        tag = "button",
                        text = constSignal(if (ambiguousButtonNames) "Edit" else "Add 6"),
                        accessibleLabel = if (ambiguousButtonNames) "Edit" else "Add 6 to counter",
                        interactive = true,
                        guard = guardFor("btn.add-six") { CounterIntent.Add(6) },
                        onClick = { CounterIntent.Add(6) },
                    ),
                )
                addNode(
                    dev.blok.topology.PrimitiveElementNode(
                        id = dev.blok.chronicle.NodeId("btn.add-two"),
                        tag = "button",
                        text = constSignal(if (ambiguousButtonNames) "Edit" else "Add 2"),
                        accessibleLabel = if (ambiguousButtonNames) "Edit" else "Add 2 to counter",
                        interactive = true,
                        guard = guardFor("btn.add-two") { CounterIntent.Add(2) },
                        onClick = { CounterIntent.Add(2) },
                    ),
                )
            },
            coalescePolicy = coalescePolicy,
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

    @Test
    fun shortCircuitInvariantRetainsPreviouslyTrackedCellsAndFiresOnGuardedBranchMutation() {
        val chronicle = Chronicle()
        val bypass = chronicle.cell("guard.bypass", false)
        val limit = chronicle.cell("guard.limit", 5)

        chronicle.registerInvariant(
            id = "short.circuit.limit",
            description = "When bypass is false, limit must remain <= 10",
        ) {
            if (bypass.value || limit.value <= 10) {
                InvariantVerdict.Pass
            } else {
                InvariantVerdict.Fail("Limit ${limit.value} exceeds 10 while bypass is false")
            }
        }

        // Rev 1: bypass is false -> invariant reads both bypass and limit
        val tx1 = chronicle.transact("BumpLimitSafe") { limit.set(8) }
        assertTrue(tx1 is TransactionOutcome.Committed)
        val inv = chronicle.registeredInvariants.single { it.id == "short.circuit.limit" }
        assertTrue(bypass.id in inv.trackedCells && limit.id in inv.trackedCells)

        // Rev 2: enable bypass -> short-circuits after reading bypass, MUST NOT lose limit
        val tx2 = chronicle.transact("EnableBypass") { bypass.set(true) }
        assertTrue(tx2 is TransactionOutcome.Committed)
        assertTrue(
            limit.id in inv.trackedCells,
            "Short-circuiting Pass must union trackedCells instead of clearing previously discovered dependencies",
        )

        // Rewind to Rev 1 (bypass = false, limit = 8) without re-running invariants
        assertTrue(chronicle.timeTravel(dev.blok.chronicle.RevisionId(1L)))
        assertEquals(false, chronicle.readNow { bypass.value })

        // Mutating ONLY the guarded branch cell (limit) MUST still trigger the invariant and reject
        val violatingTx = chronicle.transact("ViolateLimit") { limit.set(25) }
        assertTrue(
            violatingTx is TransactionOutcome.Rejected,
            "Short-circuit invariant must still fire when guarded branch cell mutates after rewind",
        )
        assertEquals("short.circuit.limit", violatingTx.violations.single().invariantId)
        assertEquals(8, chronicle.readNow { limit.value })
    }
}
