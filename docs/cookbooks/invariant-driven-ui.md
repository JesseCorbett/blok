# Cookbook: Invariant-Driven UI (`SimulatedGuard`)

**Problem:** In traditional frontend apps, you write validation logic in your reducer/backend and then duplicate it as `disabled={...}` booleans across buttons—causing drift and leaving disabled buttons unable to explain *why* they are blocked.

**Solution:** Define the rule once as a `DomainInvariant` on `Chronicle`, and let `actionTrigger` automatically derive its UI state via `SimulatedGuard`.

---

## 1. Register Formal Domain Invariants

In `registerInvariants`, read `Cell`s and `Computed`s through the `ReadScope` receiver and return `InvariantVerdict.Pass` or `InvariantVerdict.Fail(...)`:

```kotlin
chronicle.registerInvariant(
    id = "budget.ceiling",
    description = "Allocated agent tokens must never exceed cluster budget ceiling",
) {
    val used = store.allocatedTokens.value
    val cap = store.maxTokenBudget.value
    if (used > cap) {
        InvariantVerdict.Fail("Allocated $used tokens exceeds budget cap $cap (deficit ${used - cap}).")
    } else {
        InvariantVerdict.Pass
    }
}
```

## 2. Bind `actionTrigger` Directly to the Intent

In your topology DSL (`AegisTopology.kt`), do **not** compute `disabled`:

```kotlin
actionTrigger(
    id = "action.cap-60k",
    label = "Cap 60k",
    accessibleName = "Set cluster token Cap 60k",
    tone = Tone.Neutral,
) { AegisIntent.SetTokenBudgetCap(60_000) }
```

When `allocatedTokens` is `78,000`:
- `SimulatedGuard` dry-runs `SetTokenBudgetCap(60_000)` inside a throwaway `DryRunOverlay`.
- `budget.ceiling` returns `InvariantVerdict.Fail(...)`.
- `SurgicalDomMount` automatically sets `aria-disabled="true"` (preserving keyboard focusability per WCAG), sets `aria-description`, and renders the inline guard hint: `[budget.ceiling] Allocated 78000 tokens exceeds budget cap 60000 (deficit 18000).`
- As soon as enough workstreams are deallocated so `allocatedTokens <= 60_000`, the `SimulatedGuard` `Computed` invalidates and re-enables `"Cap 60k"` automatically.

## 3. Inspecting Causal Provenance (`explain`)

Any `SimulatedGuard` can be traced backward to the exact cells and intents responsible:

```kotlin
val explanation = session.explain("action.promote-production")
println(explanation.summary)
// "Node 'action.promote-production' is BLOCKED by SimulatedGuard: [production.quorum] ..."
```

## Pitfalls to Avoid

1. **Keep `transition` pure:** Because `SimulatedGuard` runs `transition` speculatively inside `dryRun()`, never perform external side effects (network calls, console logs, mutating external singletons) inside `transition`. Return `Effect` values instead—they are only collected when `Chronicle.transact()` commits.
2. **Don't hide hints on critical gated actions:** Leave `showGuardHint = true` (the default) on domain-gated actions so users immediately see why an action is blocked. Set `showGuardHint = false` only on pure UI toggles like `ToggleTheme` that have no invariants.
