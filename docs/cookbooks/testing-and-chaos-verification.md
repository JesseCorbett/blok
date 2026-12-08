# Cookbook: Scenarios, `SemanticAuditor`, `ChaosExplorer`, `AsyncChaosDriver`, and `FlightRecorder`

**Problem:** Waiting on headless Chrome and brittle Playwright selectors slows down the agent feedback loop and leaves rare multi-step state bugs, async race conditions, contrast regressions, and production trace replays untested.

**Solution:** Verify behavioral scenarios, exhaustive intent catalogs, OKLCH + APCA contrast + measured geometry proofs, 100-timeline `ChaosExplorer` runs, deterministic `AsyncChaosDriver` fuzzing, and `FlightRecorder` replays on the JVM, JS Node, and WasmJS Node in milliseconds.

---

## 1. Write Co-Located `BlokScenario`s

Attach scenarios directly to your `BlokDefinition` (`AegisScenarios.kt`) and execute them via `ScenarioRunner.runAll(...)`:

```kotlin
BlokScenario(
    name = "Budget ceiling blocks over-allocation",
    steps = listOf(
        ScenarioStep.AssertNoAuditViolations(),
        ScenarioStep.Dispatch(
            intent = AegisIntent.SetTokenBudgetCap(60_000),
            expectAccepted = false,
            expectViolationId = "budget.ceiling",
        ),
        ScenarioStep.Dispatch(AegisIntent.SetTokenBudgetCap(140_000), expectAccepted = true),
        ScenarioStep.Dispatch(AegisIntent.DispatchWorkstream("ws-dialog"), expectAccepted = true),
        ScenarioStep.AssertState("Active synthesizing count is 3") { it.activeSynthesizingCount.value == 3 },
        ScenarioStep.AssertNoAuditViolations(),
    ),
)
```

---

## 2. Verify Exhaustive Intent Coverage (`AutoIntentCatalogBuilder`)

Use `AutoIntentCatalogBuilder` so adding a new sealed `Intent` variant without descriptor coverage fails immediately at initialization/test time with `IncompleteIntentCoverageException`:

```kotlin
val descriptors = AutoIntentCatalogBuilder<AegisStore, AegisIntent>(AegisIntent.serializer())
    .provide<AegisIntent.SetTokenBudgetCap>("Adjust token budget ceiling") {
        listOf(AegisIntent.SetTokenBudgetCap(60_000), AegisIntent.SetTokenBudgetCap(100_000), AegisIntent.SetTokenBudgetCap(140_000))
    }
    .provide<AegisIntent.DispatchWorkstream>("Dispatch queued workstream") { store ->
        store.tasks.value
            .filter { it.status == WorkstreamStatus.Queued || it.status == WorkstreamStatus.RolledBack }
            .map { AegisIntent.DispatchWorkstream(it.id) }
    }
    .ignore<AegisIntent.UpdateDraftTitle>("UI-only draft text input")
    .buildAndVerifyComplete()
```

Zero-argument `data object`, `Boolean`, `Enum`, and bounded product variants (such as `ToggleTheme`, `ToggleSafetyGate`, `NavigateTo`) are synthesized automatically from `SerialDescriptor`!

---

## 3. Audit OKLCH Contrast, APCA `Lc`, `TargetDensity`, and Measured Geometry

`SemanticAuditor.audit(...)` checks both Dark and Light palettes, populates both WCAG 2.1 ratio and APCA perceptual lightness contrast `apcaLc` on every `ContrastAuditEntry`, enforces `TargetDensity` (`Compact(28)`, `Standard(36)`, `Comfortable(44)`), and optionally verifies live browser bounding boxes (`measuredTargets`):

```kotlin
@Test
fun darkLightContrastApcaAndMeasuredTargetsPassAudit() {
    val session = BlokSession(AegisMissionBlok.definition)
    val theme = AegisMissionBlok.definition.theme

    val darkAudit = SemanticAuditor.audit(session.root, session.chronicle, theme)
    assertTrue(darkAudit.passed, "Dark mode audit failed: ${darkAudit.violations}")
    assertTrue(darkAudit.contrastChecks.all { kotlin.math.abs(it.apcaLc) > 0.0 })

    // Verify measured browser geometry respects WCAG 2.5.8 (>= 24x24px)
    val measuredAudit = SemanticAuditor.audit(
        root = session.root,
        chronicle = session.chronicle,
        theme = theme,
        measuredTargets = mapOf("action.promote-production" to (180.0 to 36.0)),
    )
    assertTrue(measuredAudit.passed)

    session.dispatch(AegisIntent.ToggleTheme)
    val lightAudit = SemanticAuditor.audit(session.root, session.chronicle, theme)
    assertTrue(lightAudit.passed, "Light mode audit failed: ${lightAudit.violations}")
}
```

---

## 4. Run 100-Timeline `ChaosExplorer` Fuzzing

```kotlin
@Test
fun chaosExplorerProves100Timelines2000StepsWithZeroViolations() {
    val session = BlokSession(AegisMissionBlok.definition)
    val report = session.runChaos(
        ChaosRequestDto(timelines = 100, stepsPerTimeline = 20, seed = 20261207L),
    )
    assertTrue(report.passed, "ChaosExplorer failed: ${report.failure}")
}
```

If any sequence triggers a post-commit invariant failure, leaks state on a rejected transaction, or violates any `SemanticAuditor` rule, `ChaosExplorer` delta-debug shrinks the trace and populates `report.failure.shrunkIntentSequence` with the minimal reproducer.

---

## 5. Fuzz Async Effects Deterministically (`AsyncChaosDriver`)

`AsyncChaosDriver` captures post-commit `Effect`s without wall-clock threads, lets you complete/fail/cancel them in arbitrary orders, and runs a seeded PRNG `fuzz(...)` loop asserting all `DomainInvariant`s after every step:

```kotlin
@Test
fun asyncChaosDriverVerifiesOutOfOrderCompletionsAndFailures() {
    val instance = MyAsyncBlok.definition.instantiate()
    val driver = AsyncChaosDriver(instance)

    driver.dispatch(MyIntent.StartJob("job-1"))
    driver.dispatch(MyIntent.StartJob("job-2"))

    val report = driver.fuzz(
        seed = 0xC4A05L,
        maxSteps = 128,
        resolveSuccess = { effect -> MyIntent.CompleteJob(effect.id) },
        resolveFailure = { effect, err -> MyIntent.FailJob(effect.id, err.message ?: "error") },
    )
    assertTrue(report.passed, report.failureReason)
}
```

---

## 6. Replay Production Traces with `FlightRecorder.toScenario(...)`

Export any live or test `BlokSession` history as portable JSON and replay it deterministically through `ScenarioRunner` (including a trailing `AssertNoAuditViolations` check):

```kotlin
val traceJson = FlightRecorder.exportJson(session)

val replayScenario = FlightRecorder.toScenario<AegisStore, AegisIntent>(
    traceJson = traceJson,
    intentCodec = AegisMissionBlok.intentCodec,
    name = "Captured Production Trace Replay",
)
val result = ScenarioRunner.runScenario(AegisMissionBlok.definition, replayScenario)
assertTrue(result.passed, result.failureReason)
```
