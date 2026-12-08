@file:OptIn(BlokInternal::class)

package dev.blok.showcase

import dev.blok.BlokInternal
import dev.blok.chronicle.TransactionOutcome
import dev.blok.contract.ProjectionId
import dev.blok.effects.AsyncChaosDriver
import dev.blok.effects.EffectRuntime
import dev.blok.runtime.BlokSession
import dev.blok.runtime.ChaosRequestDto
import dev.blok.runtime.DispatchRequestDto
import dev.blok.runtime.SimulateRequestDto
import dev.blok.runtime.flight.FlightRecorder
import dev.blok.runtime.sync.IntentAuthority
import dev.blok.showcase.model.AegisEffect
import dev.blok.showcase.model.AegisIntent
import dev.blok.showcase.model.AegisRoute
import dev.blok.showcase.model.ClusterPolicyIntent
import dev.blok.showcase.model.ReleaseEnvironment
import dev.blok.showcase.model.SafetyGate
import dev.blok.showcase.state.AegisStore
import dev.blok.showcase.state.aegisIntentAuthority
import dev.blok.showcase.state.createAegisEffectHandler
import dev.blok.spec.EvaluatedSemanticNode
import dev.blok.spec.ScenarioRunner
import dev.blok.spec.SemanticAuditor
import dev.blok.topology.ConditionalNode
import dev.blok.topology.PrimitiveElementNode
import dev.blok.topology.SemanticNode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class AegisMissionTest {

    @Test
    fun allEmbeddedScenariosPassWithZeroAuditViolations() {
        val results = ScenarioRunner.runAll(AegisMissionBlok.definition)
        assertTrue(results.isNotEmpty())
        for (res in results) {
            assertTrue(res.passed, "Scenario '${res.scenarioName}' failed: ${res.failureReason}")
        }
    }

    @Test
    fun bothDarkAndLightModesPassFullSemanticAndOklchContrastAudit() {
        val session = BlokSession(AegisMissionBlok.definition)

        val darkAudit = SemanticAuditor.audit(session.root, session.chronicle, AegisMissionBlok.definition.theme)
        assertTrue(darkAudit.passed, "Dark mode audit failed: ${darkAudit.violations}")

        session.dispatch(AegisIntent.ToggleTheme)
        val lightAudit = SemanticAuditor.audit(session.root, session.chronicle, AegisMissionBlok.definition.theme)
        assertTrue(lightAudit.passed, "Light mode audit failed: ${lightAudit.violations}")
    }

    @Test
    fun simulatedGuardExplainsProductionBlockAndSpeculativeUnlock() {
        val session = BlokSession(AegisMissionBlok.definition)

        val prodExplain = session.explain("action.promote-production")
        assertTrue(prodExplain.found)
        assertTrue(prodExplain.disabled, "Production promotion should be auto-blocked initially")
        assertTrue(prodExplain.guardReason?.contains("production.quorum") == true)

        // Speculatively simulate unlocking Production without mutating live session
        val codec = AegisMissionBlok.intentCodec
        val sim = session.simulate(
            SimulateRequestDto(
                intents = listOf(
                    AegisIntent.ToggleSafetyGate(SafetyGate.SpecFuzzer),
                    AegisIntent.ToggleSafetyGate(SafetyGate.CanarySlo),
                    AegisIntent.CompleteVerification("ws-oklch"),
                    AegisIntent.CompleteVerification("ws-subgrid"),
                ).map { DispatchRequestDto(codec.intentName(it), codec.encodePayload(it)) },
            ),
        )
        assertTrue(sim.allAccepted)
        assertTrue("action.promote-production" in sim.semanticDiff.newlyUnlockedActions)
        assertTrue(sim.auditPassedAfter)
        assertEquals(0L, session.chronicle.currentRevision.value, "Live revision must remain 0 after speculative simulation")
        assertFalse(session.chronicle.readNow { session.store.specFuzzerPassed.value })
    }

    @Test
    fun chaosExplorerProves100Timelines2000StepsWithZeroViolations() {
        val session = BlokSession(AegisMissionBlok.definition)
        val report = session.runChaos(ChaosRequestDto(timelines = 100, stepsPerTimeline = 20, seed = 20261207L))
        assertTrue(report.passed, "ChaosExplorer failed: ${report.failure}")
        assertEquals(100, report.timelinesExplored)
        assertEquals(2000, report.totalStepsExecuted)
        assertTrue(report.acceptedIntents > 0)
        assertTrue(report.guardRejectedIntents > 0)
        assertTrue(report.uniqueStatesVisited > 1)
    }

    @Test
    fun blokStoreDelegatesAndAutoIntentCodecAndCatalogAreComplete() {
        val session = BlokSession(AegisMissionBlok.definition)
        assertEquals("aegis.themeMode", session.store.themeMode.id.value)
        assertEquals("aegis.maxTokenBudget", session.store.maxTokenBudget.id.value)
        assertEquals("policy.strictCanaryMode", session.store.clusterPolicy.strictCanaryMode.id.value)

        val descriptorNames = AegisMissionBlok.definition.intentDescriptors.map { it.name }.toSet()
        assertTrue("ToggleTheme" in descriptorNames)
        assertTrue("NavigateTo" in descriptorNames)
        assertTrue("StartAsyncSecurityScan" in descriptorNames)
        assertTrue("CompleteAsyncSecurityScan" in descriptorNames)
        assertTrue("ClusterPolicy" in descriptorNames)

        val codec = AegisMissionBlok.intentCodec
        val samples = listOf(
            AegisIntent.ToggleTheme,
            AegisIntent.NavigateTo(AegisRoute.Quorum),
            AegisIntent.SetTokenBudgetCap(140_000),
            AegisIntent.ToggleSafetyGate(SafetyGate.SpecFuzzer),
            AegisIntent.PromoteEnvironment(ReleaseEnvironment.Canary),
            AegisIntent.EmergencyRollback,
            AegisIntent.StartAsyncSecurityScan,
            AegisIntent.CompleteAsyncSecurityScan(1, true),
            AegisIntent.ClusterPolicy(ClusterPolicyIntent.ToggleStrictCanary),
            AegisIntent.SetSearchQuery("oklch"),
        )
        for (intent in samples) {
            val name = codec.intentName(intent)
            val payload = codec.encodePayload(intent)
            assertEquals(intent, codec.decode(name, payload))
        }
        // AutoIntentCodec also decodes payloads that omit the "type" discriminator
        assertEquals(AegisIntent.ToggleTheme, codec.decode("ToggleTheme", "{}"))
        assertEquals(AegisIntent.StartAsyncSecurityScan, codec.decode("StartAsyncSecurityScan", ""))
        assertEquals(
            AegisIntent.NavigateTo(AegisRoute.Workstreams),
            codec.decode("NavigateTo", """{"route":"Workstreams"}"""),
        )
    }

    @Test
    fun blokRouterSwitchesRoutesPassesAuditAndSyncsBrowserHistory() {
        val session = BlokSession(AegisMissionBlok.definition)
        assertEquals(AegisRoute.Overview, session.chronicle.readNow { session.store.router.route.value })
        assertTrue(session.explain("action.promote-production").found)
        assertTrue(session.explain("list.workstreams").found)

        // Workstreams route hides Quorum and keeps Workstreams + Telemetry passing audit
        assertTrue(session.dispatch(AegisIntent.NavigateTo(AegisRoute.Workstreams)).accepted)
        assertEquals("/workstreams", session.chronicle.readNow { session.store.router.currentPath.value })
        assertFalse(session.explain("action.promote-production").found)
        assertTrue(session.explain("list.workstreams").found)
        val wsAudit = SemanticAuditor.audit(session.root, session.chronicle, AegisMissionBlok.definition.theme)
        assertTrue(wsAudit.passed, "Workstreams route audit failed: ${wsAudit.violations}")

        // Quorum route hides Workstreams and keeps Quorum + Policy Sub-Blok passing audit
        assertTrue(session.dispatch(AegisIntent.NavigateTo(AegisRoute.Quorum)).accepted)
        assertEquals("/quorum", session.chronicle.readNow { session.store.router.currentPath.value })
        assertTrue(session.explain("action.promote-production").found)
        assertFalse(session.explain("list.workstreams").found)
        val quorumAudit = SemanticAuditor.audit(session.root, session.chronicle, AegisMissionBlok.definition.theme)
        assertTrue(quorumAudit.passed, "Quorum route audit failed: ${quorumAudit.violations}")

        // Bidirectional browser history sync test
        var browserPath = "/workstreams"
        val pushed = mutableListOf<String>()
        var popHandler: ((String) -> Unit)? = null
        val dispose = session.store.router.bindBrowserHistory(
            readPath = { browserPath },
            pushPath = { newPath ->
                browserPath = newPath
                pushed.add(newPath)
            },
            onPopState = { cb -> popHandler = cb },
            dispatchRouteIntent = { target -> session.dispatch(AegisIntent.NavigateTo(target)) },
        )

        assertEquals(AegisRoute.Workstreams, session.chronicle.readNow { session.store.router.route.value })
        assertEquals(emptyList(), pushed)

        assertTrue(session.dispatch(AegisIntent.NavigateTo(AegisRoute.Overview)).accepted)
        assertEquals(listOf("/overview"), pushed)

        popHandler?.invoke("/quorum")
        assertEquals(AegisRoute.Quorum, session.chronicle.readNow { session.store.router.route.value })
        assertEquals(listOf("/overview"), pushed)

        dispose()
    }

    @Test
    fun clusterPolicySubBlokInheritsHeadingLevelAndLiftsIntentsAndGuards() {
        val session = BlokSession(AegisMissionBlok.definition)
        val evalTree = SemanticAuditor.evaluateTree(session.root, session.chronicle, AegisMissionBlok.definition.theme.targetDensity)

        val policyCardTitleEval = findEvaluatedNode(evalTree, "policy.card.title")
        assertNotNull(policyCardTitleEval)
        assertEquals(3, policyCardTitleEval.headingRank, "Embedded SubBlok card heading inside H2 section must be H3")

        val strictBtnNode = findSemanticNode(session.root.children, "policy.toggle-strict-canary")
        assertIs<PrimitiveElementNode>(strictBtnNode)
        assertEquals(
            AegisIntent.ClusterPolicy(ClusterPolicyIntent.ToggleStrictCanary),
            strictBtnNode.onClick?.invoke(),
        )

        // Promote to Canary (securityAuditPassed=true, specFuzzerPassed=false).
        // Strict Canary toggle must now be auto-blocked by SimulatedGuard [policy.strict-canary].
        assertTrue(session.dispatch(AegisIntent.PromoteEnvironment(ReleaseEnvironment.Canary)).accepted)
        val strictExplainBlocked = session.explain("policy.toggle-strict-canary")
        assertTrue(strictExplainBlocked.found)
        assertTrue(strictExplainBlocked.disabled)
        assertTrue(strictExplainBlocked.guardReason?.contains("policy.strict-canary") == true)

        // Passing SpecFuzzer unlocks Strict Canary policy toggle
        assertTrue(session.dispatch(AegisIntent.ToggleSafetyGate(SafetyGate.SpecFuzzer)).accepted)
        val strictExplainUnlocked = session.explain("policy.toggle-strict-canary")
        assertFalse(strictExplainUnlocked.disabled)
        assertTrue(session.dispatch(AegisIntent.ClusterPolicy(ClusterPolicyIntent.ToggleStrictCanary)).accepted)
        assertTrue(session.chronicle.readNow { session.store.clusterPolicy.strictCanaryMode.value })
    }

    @Test
    fun tokenAllocationChartIslandMeetsSemanticAuditorContractAndUpdatesReactively() {
        val session = BlokSession(AegisMissionBlok.definition)
        val tree = SemanticAuditor.evaluateTree(session.root, session.chronicle, AegisMissionBlok.definition.theme.targetDensity)

        val islandNode = findEvaluatedNode(tree, "island.token-allocation")
        assertNotNull(islandNode)
        assertEquals("SemanticIsland:token-allocation-chart", islandNode.kind)
        assertEquals("region", islandNode.role)
        assertEquals("InteractiveWidget", islandNode.keyboardModel)
        assertEquals(36, islandNode.minTargetPx)
        assertTrue(islandNode.valueText?.contains("78000 of 100000") == true)

        assertTrue(session.dispatch(AegisIntent.SetTokenBudgetCap(140_000)).accepted)
        val props = session.chronicle.readNow { session.store.tokenChartProps.value }
        assertEquals(140_000, props.maxBudget)
        assertEquals(78_000, props.allocatedTokens)
        assertEquals(6, props.bars.size)
    }

    @Test
    fun asyncSecurityScanEffectRuntimeAndAsyncChaosDriverVerifySafety() {
        // 1. EffectRuntime executes post-commit RunSecurityAuditScan and re-enters Chronicle
        val session1 = BlokSession(AegisMissionBlok.definition)
        assertTrue(session1.dispatch(AegisIntent.ToggleSafetyGate(SafetyGate.SecurityAudit)).accepted)
        assertFalse(session1.chronicle.readNow { session1.store.securityAuditPassed.value })

        val runtime = EffectRuntime.forInstance(
            scope = CoroutineScope(Dispatchers.Unconfined),
            instance = session1.instance,
            handler = createAegisEffectHandler(scanDurationMs = 0L),
        )
        assertIs<TransactionOutcome.Committed>(
            runtime.dispatch(session1.instance, AegisIntent.StartAsyncSecurityScan),
        )
        assertTrue(session1.chronicle.readNow { session1.store.securityAuditPassed.value })
        assertEquals<Int?>(null, session1.chronicle.readNow { session1.store.activeScanId.value })
        assertTrue(session1.chronicle.readNow { session1.store.lastScanStatus.value }.contains("PASSED"))

        // 2. AsyncChaosDriver captures pending async scan effects, tests superseding & Canary invariant rejection
        val session2 = BlokSession(AegisMissionBlok.definition)
        val driver = AsyncChaosDriver(session2.instance)
        assertIs<TransactionOutcome.Committed>(
            driver.dispatch(AegisIntent.PromoteEnvironment(ReleaseEnvironment.Canary)),
        )
        assertIs<TransactionOutcome.Committed>(
            driver.dispatch(AegisIntent.StartAsyncSecurityScan),
        )
        assertIs<TransactionOutcome.Committed>(
            driver.dispatch(AegisIntent.StartAsyncSecurityScan),
        )

        val scanEffects = driver.pending().filter { it.effect is AegisEffect.RunSecurityAuditScan }
        assertEquals(2, scanEffects.size)

        // Completing scan #1 out-of-order is safely ignored because scan #2 superseded activeScanId
        driver.completeAt(driver.pending().indexOfFirst { it.effect == AegisEffect.RunSecurityAuditScan(1) }) { eff ->
            val scan = eff as? AegisEffect.RunSecurityAuditScan ?: return@completeAt null
            AegisIntent.CompleteAsyncSecurityScan(scan.scanId, passed = false)
        }
        assertTrue(session2.chronicle.readNow { session2.store.securityAuditPassed.value })

        // Fuzz remaining pending effects with failures/cancellations — canary.gate must hold at every step
        val chaosReport = driver.fuzz(
            seed = 0xAE615L,
            maxSteps = 32,
            resolveSuccess = { eff ->
                when (eff) {
                    is AegisEffect.RunSecurityAuditScan -> AegisIntent.CompleteAsyncSecurityScan(eff.scanId, passed = false)
                    is AegisEffect.AuditTelemetryEvent -> null
                }
            },
            resolveFailure = { eff, _ ->
                when (eff) {
                    is AegisEffect.RunSecurityAuditScan -> AegisIntent.CompleteAsyncSecurityScan(eff.scanId, passed = false)
                    is AegisEffect.AuditTelemetryEvent -> null
                }
            },
        )
        assertTrue(chaosReport.passed, "AsyncChaosDriver failed: ${chaosReport.failureReason}")
        assertTrue(session2.chronicle.readNow { session2.store.securityAuditPassed.value })
    }

    @Test
    fun flightRecorderReplaysAegisSessionDeterministically() {
        val session = BlokSession(AegisMissionBlok.definition)
        assertTrue(session.dispatch(AegisIntent.NavigateTo(AegisRoute.Quorum)).accepted)
        assertTrue(session.dispatch(AegisIntent.ClusterPolicy(ClusterPolicyIntent.SetMaxParallelVerify(3))).accepted)
        assertTrue(session.dispatch(AegisIntent.ToggleSafetyGate(SafetyGate.SpecFuzzer)).accepted)
        assertTrue(session.dispatch(AegisIntent.ToggleSafetyGate(SafetyGate.CanarySlo)).accepted)
        assertTrue(session.dispatch(AegisIntent.CompleteVerification("ws-oklch")).accepted)
        assertTrue(session.dispatch(AegisIntent.CompleteVerification("ws-subgrid")).accepted)
        assertTrue(session.dispatch(AegisIntent.PromoteEnvironment(ReleaseEnvironment.Production)).accepted)
        assertTrue(session.dispatch(AegisIntent.NavigateTo(AegisRoute.Overview)).accepted)

        val traceJson = FlightRecorder.exportJson(session)
        val scenario = FlightRecorder.toScenario<AegisStore, AegisIntent>(
            traceJson = traceJson,
            intentCodec = AegisMissionBlok.intentCodec,
            name = "Aegis Production Promotion Flight Replay",
        )

        val replayResult = ScenarioRunner.runScenario(AegisMissionBlok.definition, scenario)
        assertTrue(replayResult.passed, "Flight replay failed: ${replayResult.failureReason}")
        assertEquals(9, replayResult.stepsExecuted)
    }

    @Test
    fun coalescePolicyAndIntentAuthorityClassificationWorkAsDesigned() {
        val session = BlokSession(AegisMissionBlok.definition)
        assertTrue(session.dispatch(AegisIntent.SetSearchQuery("o")).accepted)
        assertTrue(session.dispatch(AegisIntent.SetSearchQuery("ok")).accepted)
        assertTrue(session.dispatch(AegisIntent.SetSearchQuery("oklch")).accepted)

        assertEquals(1, session.chronicle.historySize(), "Rapid SetSearchQuery calls within 400ms must coalesce")
        assertEquals("oklch", session.chronicle.readNow { session.store.searchQuery.value })

        assertEquals(IntentAuthority.Local, aegisIntentAuthority(AegisIntent.ToggleTheme))
        assertEquals(IntentAuthority.Local, aegisIntentAuthority(AegisIntent.NavigateTo(AegisRoute.Workstreams)))
        assertEquals(IntentAuthority.Local, aegisIntentAuthority(AegisIntent.SetSearchQuery("mvcc")))
        assertEquals(IntentAuthority.Authoritative, aegisIntentAuthority(AegisIntent.PromoteEnvironment(ReleaseEnvironment.Production)))
        assertEquals(IntentAuthority.Authoritative, aegisIntentAuthority(AegisIntent.StartAsyncSecurityScan))
        assertEquals(IntentAuthority.Authoritative, aegisIntentAuthority(AegisIntent.ClusterPolicy(ClusterPolicyIntent.ToggleStrictCanary)))
    }

    @Test
    fun allThreeProjectionsPassSemanticAuditorWithZeroErrors() {
        val session = BlokSession(AegisMissionBlok.definition)
        assertEquals(ProjectionId.Desktop, session.activeProjectionId)
        assertEquals(
            setOf(ProjectionId.Desktop, ProjectionId.Mobile, ProjectionId.Markup),
            session.availableProjections,
        )

        val darkReports = SemanticAuditor.auditAllProjections(session.instance)
        assertEquals(3, darkReports.size)
        for ((projId, report) in darkReports) {
            assertTrue(report.passed, "Dark projection '${projId.value}' failed audit: ${report.violations}")
        }

        assertTrue(session.dispatch(AegisIntent.ToggleTheme).accepted)
        val lightReports = SemanticAuditor.auditAllProjections(session.instance)
        assertEquals(3, lightReports.size)
        for ((projId, report) in lightReports) {
            assertTrue(report.passed, "Light projection '${projId.value}' failed audit: ${report.violations}")
        }
    }

    @Test
    fun liveProjectionSwappingPreservesChronicleCellsAndRevisionWithZeroStateLoss() {
        val session = BlokSession(AegisMissionBlok.definition)
        assertEquals(ProjectionId.Desktop, session.activeProjectionId)

        // Mutate state in Desktop
        assertTrue(session.dispatch(AegisIntent.SetSearchQuery("oklch")).accepted)
        assertTrue(session.dispatch(AegisIntent.NavigateTo(AegisRoute.Quorum)).accepted)
        assertTrue(session.dispatch(AegisIntent.ClusterPolicy(ClusterPolicyIntent.SetAutoRollbackThreshold(75))).accepted)
        assertTrue(session.dispatch(AegisIntent.ToggleSafetyGate(SafetyGate.SpecFuzzer)).accepted)

        val revAfterDesktop = session.chronicle.currentRevision.value
        val cellsAfterDesktop = session.chronicle.inspectCells().associate { it.cellId.value to it.valueRepr }

        // Swap to Mobile — Chronicle revision & every cell must remain identical
        session.switchProjection(ProjectionId.Mobile)
        assertEquals(ProjectionId.Mobile, session.activeProjectionId)
        assertEquals(revAfterDesktop, session.chronicle.currentRevision.value)
        assertEquals(cellsAfterDesktop, session.chronicle.inspectCells().associate { it.cellId.value to it.valueRepr })
        val mobileAudit = SemanticAuditor.audit(session.root, session.chronicle, AegisMissionBlok.definition.theme)
        assertTrue(mobileAudit.passed, "Mobile projection audit failed: ${mobileAudit.violations}")

        // Mutate state in Mobile
        assertTrue(session.dispatch(AegisIntent.SetSearchQuery("mvcc")).accepted)
        assertTrue(session.dispatch(AegisIntent.ClusterPolicy(ClusterPolicyIntent.SetAutoRollbackThreshold(90))).accepted)
        assertTrue(session.dispatch(AegisIntent.PromoteEnvironment(ReleaseEnvironment.Canary)).accepted)

        val revAfterMobile = session.chronicle.currentRevision.value
        val cellsAfterMobile = session.chronicle.inspectCells().associate { it.cellId.value to it.valueRepr }

        // Swap to Markup (Option D) — Chronicle revision & every cell must remain identical
        session.switchProjection(ProjectionId.Markup)
        assertEquals(ProjectionId.Markup, session.activeProjectionId)
        assertEquals(revAfterMobile, session.chronicle.currentRevision.value)
        assertEquals(cellsAfterMobile, session.chronicle.inspectCells().associate { it.cellId.value to it.valueRepr })
        val markupAudit = SemanticAuditor.audit(session.root, session.chronicle, AegisMissionBlok.definition.theme)
        assertTrue(markupAudit.passed, "Markup projection audit failed: ${markupAudit.violations}")

        // Verify typed store cells directly
        session.chronicle.readNow {
            assertEquals("mvcc", session.store.searchQuery.value)
            assertEquals(90, session.store.clusterPolicy.autoRollbackThresholdPct.value)
            assertEquals(ReleaseEnvironment.Canary, session.store.environment.value)
            assertEquals(AegisRoute.Quorum, session.store.router.route.value)
            assertTrue(session.store.specFuzzerPassed.value)
        }

        // Swap back to Desktop and verify SimulatedGuard still works on the preserved state
        session.switchProjection(ProjectionId.Desktop)
        assertEquals(ProjectionId.Desktop, session.activeProjectionId)
        assertEquals(revAfterMobile, session.chronicle.currentRevision.value)
        assertTrue(session.explain("action.promote-production").disabled)
    }

    @Test
    fun approveReleaseUsesAutoDerivedSimulatedGuardAndWorkstreamItemsUpdateReactively() {
        val session = BlokSession(AegisMissionBlok.definition)

        // Initially Security Audit passes & ws-mvcc is InRelease -> approveRelease is Allowed
        val initialCanary = session.explain("action.promote-canary")
        assertTrue(initialCanary.found)
        assertFalse(initialCanary.disabled, "Canary promotion should be auto-allowed initially")
        assertNotNull(initialCanary.predictedImpact)

        // Failing Security Audit auto-blocks approveRelease via canary.gate (zero manual enabled lambda!)
        assertTrue(session.dispatch(AegisIntent.ToggleSafetyGate(SafetyGate.SecurityAudit)).accepted)
        val blockedBySecurity = session.explain("action.promote-canary")
        assertTrue(blockedBySecurity.disabled, "Canary promotion must auto-block when Security Audit fails")
        assertTrue(blockedBySecurity.guardReason?.contains("canary.gate") == true)

        // Re-passing Security Audit unlocks Canary; enabling Strict Canary while SpecFuzzer=false auto-blocks via policy.strict-canary
        assertTrue(session.dispatch(AegisIntent.ToggleSafetyGate(SafetyGate.SecurityAudit)).accepted)
        assertFalse(session.explain("action.promote-canary").disabled)
        assertTrue(session.dispatch(AegisIntent.ClusterPolicy(ClusterPolicyIntent.ToggleStrictCanary)).accepted)
        val blockedByStrict = session.explain("action.promote-canary")
        assertTrue(blockedByStrict.disabled, "Canary promotion must auto-block under Strict Canary without SpecFuzzer")
        assertTrue(blockedByStrict.guardReason?.contains("policy.strict-canary") == true)

        // Reactive per-item contract updates in place via KeyedSignal without remounting DOM nodes
        val contract = session.instance.contract as dev.blok.showcase.contract.AegisContract
        val initialItem = session.chronicle.readNow { session.store.tasks.value.first { it.id == "ws-oklch" } }
        val itemKeyed = session.chronicle.keyedSignal("test.ws-oklch", initialItem)
        val itemContract = contract.workstreamsList.resolveItemContract("ws-oklch", itemKeyed)
        assertEquals("Synthesizing", session.chronicle.readNow { itemContract.status.value.value })
        assertTrue(session.chronicle.readNow { itemContract.advance.additionalEnabled!!.value })

        itemKeyed.updateValue(initialItem.copy(status = dev.blok.showcase.model.WorkstreamStatus.InRelease))
        assertEquals("InRelease", session.chronicle.readNow { itemContract.status.value.value })
        assertTrue(session.chronicle.readNow { itemContract.meta.value.value }.startsWith("InRelease"))
        assertFalse(session.chronicle.readNow { itemContract.advance.additionalEnabled!!.value })
        itemKeyed.dispose()

        // SSR emits aria-disabled="true" (no native disabled), aria-description, data-blok-impact, and .blok-guard-hint
        val ssrHtml = dev.blok.runtime.ssr.HtmlRenderer.renderDocument(session, includeSnapshotScript = false)
        val prodBtnTag = ssrHtml.substringAfter("<button data-blok-node=\"action.promote-production\"").substringBefore(">")
        assertTrue(prodBtnTag.contains("aria-disabled=\"true\""), "Expected aria-disabled=true: $prodBtnTag")
        assertFalse(prodBtnTag.contains(" disabled"), "Must NOT emit native disabled: $prodBtnTag")
        assertTrue(prodBtnTag.contains("aria-description=\"[production.quorum]"), "Expected aria-description: $prodBtnTag")
        assertTrue(
            ssrHtml.contains("<span class=\"blok-guard-hint\" data-blok-guard-for=\"action.promote-production\" data-blocked=\"true\">"),
            "Expected inline .blok-guard-hint for blocked Production button",
        )
        assertFalse(
            ssrHtml.contains("data-blok-guard-wrap=\"action.toggle-theme\""),
            "Unguarded toggle-theme button (autoGuard=false, showGuardHint=false) must not emit guard hint wrapper",
        )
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
                is PrimitiveElementNode -> findSemanticNode(node.children, targetId)
                is ConditionalNode -> findSemanticNode(node.content, targetId)
                else -> null
            }
            if (nested != null) return nested
        }
        return null
    }
}
