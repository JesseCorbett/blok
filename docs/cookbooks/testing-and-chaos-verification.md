# Cookbook: Scenarios, `SemanticAuditor`, and `ChaosExplorer`

**Problem:** Waiting on headless Chrome and brittle Playwright selectors slows down the agent feedback loop and leaves rare multi-step state bugs untested.

**Solution:** Verify behavioral scenarios, accessibility/OKLCH contrast proofs, speculative diffs, and 100-timeline randomized state-space fuzzing on the JVM and Node.js in milliseconds.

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

## 2. Audit Both Dark and Light OKLCH Modes

```kotlin
@Test
fun bothDarkAndLightModesPassFullSemanticAndOklchContrastAudit() {
    val session = BlokSession(AegisMissionBlok.definition)

    val darkAudit = SemanticAuditor.audit(session.root, session.chronicle, AegisMissionBlok.definition.theme)
    assertTrue(darkAudit.passed, "Dark mode audit failed: ${darkAudit.violations}")

    session.dispatch(AegisIntent.ToggleTheme)
    val lightAudit = SemanticAuditor.audit(session.root, session.chronicle, AegisMissionBlok.definition.theme)
    assertTrue(lightAudit.passed, "Light mode audit failed: ${lightAudit.violations}")
}
```

---

## 3. Provide Rich `IntentDescriptor`s for `ChaosExplorer`

`ChaosExplorer` discovers valid transitions from your `IntentDescriptor` list. The better your `sampleIntents` generators reflect real user choices at the current state, the deeper `ChaosExplorer` explores:

```kotlin
IntentDescriptor("DispatchWorkstream", "Dispatch a queued workstream") { store ->
    store.tasks.value
        .filter { it.status == WorkstreamStatus.Queued || it.status == WorkstreamStatus.RolledBack }
        .map { AegisIntent.DispatchWorkstream(it.id) }
}
```

---

## 4. Run 100-Timeline Chaos Fuzzing in Tests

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
