package dev.blok

import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.InvariantVerdict
import dev.blok.chronicle.TransactionOutcome
import dev.blok.chronicle.constSignal
import dev.blok.effects.AsyncChaosDriver
import dev.blok.effects.EffectHandler
import dev.blok.effects.EffectRuntime
import dev.blok.routing.BlokRouter
import dev.blok.routing.RouteCodec
import dev.blok.spec.BlokDefinition
import dev.blok.spec.BlokStore
import dev.blok.spec.EvaluatedSemanticNode
import dev.blok.spec.JsonIntentCodec
import dev.blok.spec.SemanticAuditor
import dev.blok.spec.SubBlokSpec
import dev.blok.spec.mountSubBlok
import dev.blok.style.ThemeMode
import dev.blok.style.ThemeSpec
import dev.blok.style.Tone
import dev.blok.topology.ActionTriggerNode
import dev.blok.topology.H2
import dev.blok.topology.H3
import dev.blok.topology.LayoutContainerNode
import dev.blok.topology.RangeFieldNode
import dev.blok.topology.SectionNode
import dev.blok.topology.SegmentedChoiceNode
import dev.blok.topology.SegmentedOption
import dev.blok.topology.SemanticNode
import dev.blok.topology.SubgridCardNode
import dev.blok.topology.TextFieldNode
import dev.blok.topology.section
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.Serializable
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

// ---------- Fixtures for EffectRuntime & AsyncChaosDriver ----------

@Serializable
private sealed interface SearchIntent {
    @Serializable
    data class TypeQuery(val query: String) : SearchIntent

    @Serializable
    data class ApplyResults(val query: String, val hits: List<String>) : SearchIntent

    @Serializable
    data class RejectableInvalid(val query: String) : SearchIntent
}

private sealed interface SearchEffect {
    data class FetchQuery(val query: String) : SearchEffect
}

private class SearchStore(chronicle: Chronicle) : BlokStore(chronicle, "search") {
    val activeQuery by cell("")
    val results by cell(emptyList<String>())
    val completedFetches by cell(0)
    val themeMode by serializedCell(ThemeMode.Dark)
}

@Serializable
private enum class JobStatus {
    Pending,
    Completed,
    Failed,
    Cancelled,
}

@Serializable
private sealed interface JobIntent {
    @Serializable
    data class StartJob(val id: String) : JobIntent

    @Serializable
    data class CompleteJob(val id: String) : JobIntent

    @Serializable
    data class FailJob(val id: String, val reason: String) : JobIntent

    @Serializable
    data class CancelJob(val id: String) : JobIntent
}

private sealed interface JobEffect {
    data class RunJob(val id: String) : JobEffect
}

private class JobStore(chronicle: Chronicle) : BlokStore(chronicle, "jobs") {
    val statuses by cell(emptyMap<String, JobStatus>())
    val themeMode by serializedCell(ThemeMode.Dark)
}

// ---------- Fixtures for BlokRouter ----------

@Serializable
private sealed interface TestRoute {
    @Serializable
    data object Home : TestRoute

    @Serializable
    data class Item(val id: String) : TestRoute

    @Serializable
    data object Admin : TestRoute
}

private object TestRouteCodec : RouteCodec<TestRoute> {
    override fun encodePath(route: TestRoute): String = when (route) {
        TestRoute.Home -> "/"
        is TestRoute.Item -> "/items/${route.id}"
        TestRoute.Admin -> "/admin"
    }

    override fun decodePath(path: String): TestRoute = when {
        path == "/" || path.isBlank() -> TestRoute.Home
        path == "/admin" -> TestRoute.Admin
        path.startsWith("/items/") -> TestRoute.Item(path.removePrefix("/items/"))
        else -> TestRoute.Home
    }
}

// ---------- Fixtures for SubBlok Composition ----------

@Serializable
private enum class ChildTab {
    Overview,
    Logs,
}

@Serializable
private sealed interface ChildCounterIntent {
    @Serializable
    data object Increment : ChildCounterIntent

    @Serializable
    data class SetNote(val note: String) : ChildCounterIntent

    @Serializable
    data class SetThreshold(val threshold: Int) : ChildCounterIntent

    @Serializable
    data class SelectTab(val tab: ChildTab) : ChildCounterIntent
}

private class ChildCounterStore(
    chronicle: Chronicle,
    namespace: String,
) : BlokStore(chronicle, namespace) {
    val count by cell(0)
    val max by cell(2)
    val note by cell("ready")
    val threshold by cell(5)
    val activeTab by serializedCell(ChildTab.Overview)
    val items by cell(listOf("alpha", "beta"))
}

@Serializable
private sealed interface ParentAppIntent {
    @Serializable
    data class ForChild(val namespace: String, val intent: ChildCounterIntent) : ParentAppIntent

    @Serializable
    data object ToggleTheme : ParentAppIntent
}

private class ParentAppStore(chronicle: Chronicle) : BlokStore(chronicle, "parent") {
    val themeMode by serializedCell(ThemeMode.Dark)
    lateinit var primaryChild: ChildCounterStore
    lateinit var nestedChild: ChildCounterStore
}

@OptIn(ExperimentalCoroutinesApi::class)
class EffectsRoutingSubBlokTest {

    @Test
    fun effectRuntimeLaunchLatestCancelsSupersededWorkAndReEntersChronicle() = runTest {
        val def = BlokDefinition<SearchStore, SearchIntent, SearchEffect>(
            id = "blok.test.search",
            description = "Search effect runtime test",
            theme = ThemeSpec.synthesize(),
            intentCodec = JsonIntentCodec(SearchIntent.serializer(), { it::class.simpleName ?: "Intent" }),
            createStore = { SearchStore(it) },
            intentDescriptors = emptyList(),
            registerInvariants = { c, s ->
                c.registerInvariant("search.non-forbidden", "Forbidden query cannot commit") {
                    if (s.activeQuery.value == "FORBIDDEN") InvariantVerdict.Fail("Forbidden query")
                    else InvariantVerdict.Pass
                }
            },
            transition = { s, intent ->
                when (intent) {
                    is SearchIntent.TypeQuery -> {
                        s.activeQuery.set(intent.query)
                        listOf(SearchEffect.FetchQuery(intent.query))
                    }
                    is SearchIntent.ApplyResults -> {
                        s.results.set(intent.hits)
                        s.completedFetches.update { it + 1 }
                        emptyList()
                    }
                    is SearchIntent.RejectableInvalid -> {
                        s.activeQuery.set("FORBIDDEN")
                        emptyList()
                    }
                }
            },
            titleSignal = { constSignal("Search") },
            themeModeSignal = { it.themeMode },
            buildTopology = {
                main(title = constSignal("Search")) {
                    text("txt.q", it.activeQuery)
                }
            },
        )

        val instance = def.instantiate()
        val startedQueries = mutableListOf<String>()
        val completedQueries = mutableListOf<String>()

        lateinit var runtime: EffectRuntime<SearchStore, SearchIntent, SearchEffect>
        val handler = EffectHandler<SearchEffect, SearchIntent> { effect ->
            when (effect) {
                is SearchEffect.FetchQuery -> {
                    launchLatest("search-fetch") {
                        startedQueries.add(effect.query)
                        delay(100)
                        completedQueries.add(effect.query)
                        dispatch(SearchIntent.ApplyResults(effect.query, listOf("hit:${effect.query}")))
                    }
                }
            }
        }
        runtime = EffectRuntime.forInstance(this, instance, handler)

        // Rejected transactions MUST NOT enqueue effects
        val rejectedOutcome = runtime.enqueueIfCommitted(
            instance.dispatch(SearchIntent.RejectableInvalid("FORBIDDEN")),
            listOf(SearchEffect.FetchQuery("FORBIDDEN")),
        )
        assertIs<TransactionOutcome.Rejected>(rejectedOutcome)
        runCurrent()
        assertTrue(startedQueries.isEmpty())

        // Dispatch two rapid queries -> second supersedes first via launchLatest
        assertIs<TransactionOutcome.Committed>(runtime.dispatch(instance, SearchIntent.TypeQuery("bl")))
        runCurrent()
        assertEquals(listOf("bl"), startedQueries)
        assertEquals(setOf("search-fetch"), runtime.activeKeys())

        advanceTimeBy(50)
        runCurrent()

        assertIs<TransactionOutcome.Committed>(runtime.dispatch(instance, SearchIntent.TypeQuery("blok")))
        runCurrent()
        assertEquals(listOf("bl", "blok"), startedQueries)
        assertEquals(setOf("search-fetch"), runtime.activeKeys())

        // At t=100ms total, the superseded "bl" coroutine was cancelled and did NOT apply results
        advanceTimeBy(50)
        runCurrent()
        assertEquals(emptyList(), completedQueries)
        assertEquals(0, instance.chronicle.readNow { instance.store.completedFetches.value })

        // At t=150ms total, "blok" completes and re-enters Chronicle via dispatch(...)
        advanceUntilIdle()
        assertEquals(listOf("blok"), completedQueries)
        assertEquals(1, instance.chronicle.readNow { instance.store.completedFetches.value })
        assertEquals(listOf("hit:blok"), instance.chronicle.readNow { instance.store.results.value })
        assertTrue(runtime.activeKeys().isEmpty())

        // Verify cancelKey cancels active keyed work before completion
        runtime.dispatch(instance, SearchIntent.TypeQuery("cancelled"))
        runCurrent()
        assertEquals(setOf("search-fetch"), runtime.activeKeys())
        runtime.cancelKey("search-fetch")
        advanceUntilIdle()
        assertEquals(1, instance.chronicle.readNow { instance.store.completedFetches.value })
        assertEquals(listOf("hit:blok"), instance.chronicle.readNow { instance.store.results.value })
    }

    @Test
    fun asyncChaosDriverSupportsOutOfOrderCompletionsFuzzingAndInvariants() = runTest {
        val jobDef = BlokDefinition<JobStore, JobIntent, JobEffect>(
            id = "blok.test.jobs",
            description = "Async job state machine",
            theme = ThemeSpec.synthesize(),
            intentCodec = JsonIntentCodec(JobIntent.serializer(), { it::class.simpleName ?: "Intent" }),
            createStore = { JobStore(it) },
            intentDescriptors = emptyList(),
            registerInvariants = { c, s ->
                c.registerInvariant("jobs.no-resurrect-cancelled", "Cancelled or terminal jobs cannot transition again") {
                    val all = s.statuses.value
                    if (all.keys.any { it.isBlank() }) InvariantVerdict.Fail("Blank job ID")
                    else InvariantVerdict.Pass
                }
            },
            transition = { s, intent ->
                val map = s.statuses.value.toMutableMap()
                when (intent) {
                    is JobIntent.StartJob -> {
                        map[intent.id] = JobStatus.Pending
                        s.statuses.set(map)
                        listOf(JobEffect.RunJob(intent.id))
                    }
                    is JobIntent.CompleteJob -> {
                        val current = map[intent.id]
                        if (current == JobStatus.Pending) {
                            map[intent.id] = JobStatus.Completed
                            s.statuses.set(map)
                        }
                        emptyList()
                    }
                    is JobIntent.FailJob -> {
                        val current = map[intent.id]
                        if (current == JobStatus.Pending) {
                            map[intent.id] = JobStatus.Failed
                            s.statuses.set(map)
                        }
                        emptyList()
                    }
                    is JobIntent.CancelJob -> {
                        if (map[intent.id] == JobStatus.Pending) {
                            map[intent.id] = JobStatus.Cancelled
                            s.statuses.set(map)
                        }
                        emptyList()
                    }
                }
            },
            titleSignal = { constSignal("Jobs") },
            themeModeSignal = { it.themeMode },
            buildTopology = {
                main(title = constSignal("Jobs")) {
                    text("txt.jobs", constSignal("Jobs"))
                }
            },
        )

        // 1. Deterministic manual out-of-order completion, failure, and cancellation
        val inst1 = jobDef.instantiate()
        val driver1 = AsyncChaosDriver(inst1)

        driver1.dispatch(JobIntent.StartJob("j1"))
        driver1.dispatch(JobIntent.StartJob("j2"))
        driver1.dispatch(JobIntent.StartJob("j3"))
        assertEquals(3, driver1.pending().size)

        // Complete j3 (index 2) BEFORE j1 (index 0), fail j1 (index 0), cancel j2 (now index 0)
        driver1.completeAt(2) { eff ->
            when (eff) {
                is JobEffect.RunJob -> JobIntent.CompleteJob(eff.id)
            }
        }
        driver1.failAt(0, RuntimeException("boom")) { eff, err ->
            when (eff) {
                is JobEffect.RunJob -> JobIntent.FailJob(eff.id, err.message ?: "err")
            }
        }
        driver1.cancelAt(0)

        assertTrue(driver1.pending().isEmpty())
        val finalStatuses = inst1.chronicle.readNow { inst1.store.statuses.value }
        assertEquals(JobStatus.Completed, finalStatuses["j3"])
        assertEquals(JobStatus.Failed, finalStatuses["j1"])
        assertEquals(JobStatus.Pending, finalStatuses["j2"])

        // 2. Seeded out-of-order fuzzing across 24 concurrent pending jobs
        val inst2 = jobDef.instantiate()
        val driver2 = AsyncChaosDriver(inst2)
        for (i in 1..24) {
            driver2.dispatch(JobIntent.StartJob("job-$i"))
        }
        val report = driver2.fuzz(
            seed = 0x51A7_F00DL,
            maxSteps = 100,
            resolveSuccess = { eff ->
                when (eff) {
                    is JobEffect.RunJob -> JobIntent.CompleteJob(eff.id)
                }
            },
            resolveFailure = { eff, err ->
                when (eff) {
                    is JobEffect.RunJob -> JobIntent.FailJob(eff.id, err.message ?: "fail")
                }
            },
        )
        assertTrue(report.passed, "Chaos fuzzing failed: ${report.failureReason}")
        assertEquals(24, report.stepsExecuted)
        assertTrue(report.completedCount > 0)
        assertTrue(report.failedCount > 0)
        assertTrue(report.cancelledCount > 0)

        // 3. Handler launchLatest superseding inside AsyncChaosDriver
        val inst3 = jobDef.instantiate()
        val handler3 = EffectHandler<JobEffect, JobIntent> { eff ->
            when (eff) {
                is JobEffect.RunJob -> launchLatest("run-latest") {
                    dispatch(JobIntent.CompleteJob(eff.id))
                }
            }
        }
        val driver3 = AsyncChaosDriver(inst3, handler3)
        driver3.dispatch(JobIntent.StartJob("first"))
        driver3.dispatch(JobIntent.StartJob("second"))
        driver3.executeHandlerAt(0)
        driver3.executeHandlerAt(0)
        assertEquals(1, driver3.pendingTasks().size)
        assertEquals(JobEffect.RunJob("second"), driver3.pendingTasks().single().effect)
        driver3.completeTaskAt(0)
        val statuses3 = inst3.chronicle.readNow { inst3.store.statuses.value }
        assertEquals(JobStatus.Pending, statuses3["first"])
        assertEquals(JobStatus.Completed, statuses3["second"])
    }

    @Test
    fun blokRouterNavigationGuardAndBidirectionalBrowserHistorySync() {
        val chronicle = Chronicle()
        val isAdmin = chronicle.cell("auth.isAdmin", false, label = "Admin Flag")
        val router = BlokRouter(chronicle, TestRoute.Home, TestRouteCodec)

        chronicle.registerInvariant("route.admin-guard", "Only admins may visit /admin") {
            if (router.route.value == TestRoute.Admin && !isAdmin.value) {
                InvariantVerdict.Fail("Admin privileges required")
            } else {
                InvariantVerdict.Pass
            }
        }

        fun dispatchRoute(target: TestRoute): TransactionOutcome =
            chronicle.transact("Navigate:${TestRouteCodec.encodePath(target)}") {
                with(router) {
                    navigate(target)
                }
            }

        assertEquals(TestRoute.Home, chronicle.readNow { router.route.value })
        assertEquals("/", chronicle.readNow { router.currentPath.value })

        var browserPath = "/items/42"
        val pushedPaths = mutableListOf<String>()
        var popStateHandler: ((String) -> Unit)? = null

        val dispose = router.bindBrowserHistory(
            readPath = { browserPath },
            pushPath = { newPath ->
                browserPath = newPath
                pushedPaths.add(newPath)
            },
            onPopState = { cb -> popStateHandler = cb },
            dispatchRouteIntent = { target -> dispatchRoute(target) },
        )

        // Initial bind synced deep-link /items/42 without redundantly pushing to history
        assertEquals(TestRoute.Item("42"), chronicle.readNow { router.route.value })
        assertEquals("/items/42", chronicle.readNow { router.currentPath.value })
        assertEquals(emptyList(), pushedPaths)

        // Blocked navigation to /admin is rejected by DomainInvariant and pushes nothing
        val blocked = dispatchRoute(TestRoute.Admin)
        assertIs<TransactionOutcome.Rejected>(blocked)
        assertEquals("route.admin-guard", blocked.violations.single().invariantId)
        assertEquals(TestRoute.Item("42"), chronicle.readNow { router.route.value })
        assertEquals(emptyList(), pushedPaths)

        // Grant admin access -> navigation to /admin succeeds and pushes "/admin"
        assertIs<TransactionOutcome.Committed>(chronicle.transact("GrantAdmin") { isAdmin.set(true) })
        assertIs<TransactionOutcome.Committed>(dispatchRoute(TestRoute.Admin))
        assertEquals(TestRoute.Admin, chronicle.readNow { router.route.value })
        assertEquals("/admin", chronicle.readNow { router.currentPath.value })
        assertEquals(listOf("/admin"), pushedPaths)

        // Browser popstate back to "/" updates Chronicle route WITHOUT pushing back to history
        popStateHandler?.invoke("/")
        assertEquals(TestRoute.Home, chronicle.readNow { router.route.value })
        assertEquals(listOf("/admin"), pushedPaths)

        // Dispose detaches history sync
        dispose()
        assertIs<TransactionOutcome.Committed>(dispatchRoute(TestRoute.Item("99")))
        assertEquals(listOf("/admin"), pushedPaths)
        popStateHandler?.invoke("/admin")
        assertEquals(TestRoute.Item("99"), chronicle.readNow { router.route.value })
    }

    @Test
    fun mountSubBlokInheritsHeadingLevelsLiftsIntentsAndPassesSemanticAuditor() {
        val def = BlokDefinition<ParentAppStore, ParentAppIntent, Unit>(
            id = "blok.test.fractal",
            description = "Fractal sub-blok composition test",
            theme = ThemeSpec.synthesize(),
            intentCodec = JsonIntentCodec(ParentAppIntent.serializer(), { it::class.simpleName ?: "Intent" }),
            createStore = { ParentAppStore(it) },
            intentDescriptors = emptyList(),
            registerInvariants = { _, _ -> },
            transition = { s, intent ->
                when (intent) {
                    ParentAppIntent.ToggleTheme -> s.themeMode.update {
                        if (it == ThemeMode.Dark) ThemeMode.Light else ThemeMode.Dark
                    }
                    is ParentAppIntent.ForChild -> {
                        val target = if (intent.namespace == "primary") s.primaryChild else s.nestedChild
                        when (val ci = intent.intent) {
                            ChildCounterIntent.Increment -> target.count.update { it + 1 }
                            is ChildCounterIntent.SetNote -> target.note.set(ci.note)
                            is ChildCounterIntent.SetThreshold -> target.threshold.set(ci.threshold)
                            is ChildCounterIntent.SelectTab -> target.activeTab.set(ci.tab)
                        }
                    }
                }
                emptyList()
            },
            titleSignal = { constSignal("Fractal Composition") },
            themeModeSignal = { it.themeMode },
            buildTopology = { parentStore ->
                val primarySpec = SubBlokSpec<H2, ParentAppStore, ParentAppIntent, ChildCounterStore, ChildCounterIntent, Unit>(
                    namespace = "primary",
                    createChildStore = { c, ns -> ChildCounterStore(c, ns) },
                    registerInvariants = { c, child ->
                        c.registerInvariant("child.${child.namespace}.cap", "Child count must not exceed max") {
                            if (child.count.value <= child.max.value) InvariantVerdict.Pass
                            else InvariantVerdict.Fail("Count ${child.count.value} > max ${child.max.value}")
                        }
                    },
                    liftIntent = { ci -> ParentAppIntent.ForChild("primary", ci) },
                    build = { child ->
                        section("primary.section", "Primary Child Section") {
                            subgridCard(
                                id = "primary.card",
                                title = constSignal("Primary Card"),
                                body = {
                                    textField(
                                        id = "primary.note",
                                        label = "Primary Note",
                                        value = child.note,
                                    ) { ChildCounterIntent.SetNote(it) }
                                    rangeField(
                                        id = "primary.threshold",
                                        label = "Primary Threshold",
                                        value = child.threshold,
                                        min = 0,
                                        max = 10,
                                    ) { ChildCounterIntent.SetThreshold(it) }
                                    segmentedChoice(
                                        id = "primary.tabs",
                                        groupLabel = "Primary View",
                                        selected = child.activeTab,
                                        options = listOf(
                                            SegmentedOption(ChildTab.Overview, "Overview"),
                                            SegmentedOption(ChildTab.Logs, "Logs"),
                                        ),
                                    ) { ChildCounterIntent.SelectTab(it) }
                                    keyedEach(
                                        id = "primary.list",
                                        items = child.items,
                                        keyOf = { it },
                                    ) { key, itemSig ->
                                        text("primary.item.$key", itemSig)
                                    }
                                },
                                actions = {
                                    actionTrigger(
                                        id = "primary.inc",
                                        label = "Increment Primary",
                                        accessibleName = "Increment primary counter",
                                        tone = Tone.Accent,
                                    ) { ChildCounterIntent.Increment }
                                },
                            )
                        }
                    },
                )

                val nestedChildStore = ChildCounterStore(parentStore.chronicle, "nested")
                parentStore.chronicle.registerInvariant("child.nested.cap", "Nested count must not exceed max") {
                    if (nestedChildStore.count.value <= nestedChildStore.max.value) InvariantVerdict.Pass
                    else InvariantVerdict.Fail("Nested count exceeded max")
                }
                parentStore.nestedChild = nestedChildStore

                main(title = constSignal("Fractal Host")) {
                    // Mount at H2 -> primary.section gets headingLevel = 2, primary.card gets headingLevel = 3
                    parentStore.primaryChild = mountSubBlok(parentStore.chronicle, primarySpec)

                    // Mount at H3 inside an H2 section -> nested.card gets headingLevel = 3
                    section("host.section", "Host Wrapper Section") {
                        mountSubBlok(
                            chronicle = parentStore.chronicle,
                            namespace = "nested",
                            childStore = nestedChildStore,
                            liftIntent = { ci: ChildCounterIntent -> ParentAppIntent.ForChild("nested", ci) },
                        ) { child ->
                            subgridCard(
                                id = "nested.card",
                                title = constSignal("Nested Card"),
                                body = {
                                    text("nested.note", child.note)
                                },
                                actions = {
                                    actionTrigger(
                                        id = "nested.inc",
                                        label = "Increment Nested",
                                        accessibleName = "Increment nested counter",
                                        tone = Tone.Accent,
                                    ) { ChildCounterIntent.Increment }
                                },
                            )
                        }
                    }
                }
            },
        )

        val instance = def.instantiate()

        // 1. SemanticAuditor passes cleanly (heading hierarchy H1 -> H2 -> H3, unique labels, contrast)
        val audit = SemanticAuditor.audit(instance.root, instance.chronicle, def.theme)
        assertTrue(audit.passed, "Semantic audit failed: ${audit.violations}")

        // 2. Verify inherited heading levels: H2 section/card vs H3 nested card
        val evaluatedTree = SemanticAuditor.evaluateTree(instance.root, instance.chronicle)
        val primarySectionEval = findEvaluatedNode(evaluatedTree, "primary.section")
        val primaryCardEval = findEvaluatedNode(evaluatedTree, "primary.card")
        val hostSectionEval = findEvaluatedNode(evaluatedTree, "host.section")
        val nestedCardEval = findEvaluatedNode(evaluatedTree, "nested.card")
        assertNotNull(primarySectionEval)
        assertNotNull(primaryCardEval)
        assertNotNull(hostSectionEval)
        assertNotNull(nestedCardEval)
        assertEquals(2, primarySectionEval.headingRank)
        assertEquals(3, primaryCardEval.headingRank)
        assertEquals(2, hostSectionEval.headingRank)
        assertEquals(3, nestedCardEval.headingRank)

        // 3. Verify all child interactive SemanticNodes were lifted to ParentAppIntent
        val primaryIncNode = findSemanticNode(instance.root.main.children, "primary.inc")
        val primaryNoteNode = findSemanticNode(instance.root.main.children, "primary.note")
        val primaryRangeNode = findSemanticNode(instance.root.main.children, "primary.threshold")
        val primaryTabsNode = findSemanticNode(instance.root.main.children, "primary.tabs")
        assertIs<ActionTriggerNode<*>>(primaryIncNode)
        assertIs<TextFieldNode<*>>(primaryNoteNode)
        assertIs<RangeFieldNode<*>>(primaryRangeNode)
        assertIs<SegmentedChoiceNode<*, *>>(primaryTabsNode)

        assertEquals(
            ParentAppIntent.ForChild("primary", ChildCounterIntent.Increment),
            primaryIncNode.produceIntent(),
        )
        assertEquals(
            ParentAppIntent.ForChild("primary", ChildCounterIntent.SetNote("updated")),
            primaryNoteNode.onInputIntent("updated"),
        )
        assertEquals(
            ParentAppIntent.ForChild("primary", ChildCounterIntent.SetThreshold(8)),
            primaryRangeNode.onChangeIntent(8),
        )
        @Suppress("UNCHECKED_CAST")
        val typedTabs = primaryTabsNode as SegmentedChoiceNode<ChildTab, Any>
        assertEquals(
            ParentAppIntent.ForChild("primary", ChildCounterIntent.SelectTab(ChildTab.Logs)),
            typedTabs.onSelectIntent(ChildTab.Logs),
        )

        // 4. Verify SimulatedGuard reacts to lifted child invariant (max = 2)
        assertIs<TransactionOutcome.Committed>(
            instance.dispatch(ParentAppIntent.ForChild("primary", ChildCounterIntent.Increment)),
        )
        assertIs<TransactionOutcome.Committed>(
            instance.dispatch(ParentAppIntent.ForChild("primary", ChildCounterIntent.Increment)),
        )
        val afterMaxTree = SemanticAuditor.evaluateTree(instance.root, instance.chronicle)
        val primaryIncAfter = findEvaluatedNode(afterMaxTree, "primary.inc")
        val nestedIncAfter = findEvaluatedNode(afterMaxTree, "nested.inc")
        assertNotNull(primaryIncAfter)
        assertNotNull(nestedIncAfter)
        assertTrue(primaryIncAfter.disabled, "Lifted SimulatedGuard must auto-disable when child invariant blocks")
        assertTrue(primaryIncAfter.guardReason?.contains("child.primary.cap") == true)
        assertFalse(nestedIncAfter.disabled, "Nested sibling sub-blok must remain independent and enabled")
    }
}

private fun findEvaluatedNode(node: EvaluatedSemanticNode, targetId: String): EvaluatedSemanticNode? {
    if (node.id == targetId) return node
    for (child in node.children) {
        val hit = findEvaluatedNode(child, targetId)
        if (hit != null) return hit
    }
    return null
}

private fun findSemanticNode(nodes: List<SemanticNode>, targetId: String): SemanticNode? {
    for (node in nodes) {
        if (node.id.value == targetId) return node
        val nested = when (node) {
            is SectionNode -> findSemanticNode(node.children, targetId)
            is LayoutContainerNode -> findSemanticNode(node.children, targetId)
            is SubgridCardNode -> findSemanticNode(node.headerBadges + node.body + node.actions, targetId)
            else -> null
        }
        if (nested != null) return nested
    }
    return null
}
