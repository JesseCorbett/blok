# Glossary

An A–Z reference of core Blok concepts, types, and runtime components.

---

### `ActionTriggerNode` / `actionTrigger(...)`
An interactive button primitive bound to an `Intent` producer. Automatically wires a reactive **SimulatedGuard** (`Computed<SimulationVerdict>`) that manages `aria-disabled`, `aria-description`, and causal explanations with zero manual `disabled = ...` expressions.

### `AgentCortexHud`
The docked in-browser inspector drawer (`<aside aria-label="Blok Agent Cortex Inspector">`) displaying live MVCC telemetry, causal `"Why?"` provenance trees, formal invariant & OKLCH contrast proofs, one-click Time-Travel, and an in-browser `ChaosExplorer` runner.

### `AgentSnapshot`
The serializable Semantic Twin JSON returned by `BlokSession.snapshot()`, `window.__BLOK_AGENT__.snapshot()`, and `GET /agent/snapshot`. Contains current revision, cell snapshots with causal origins, invariant statuses, `SemanticAuditReport`, revision history, intent catalog, and the evaluated semantic UI tree.

### `BlokDefinition<Store, I, E>`
The atomic vertical specification of a Blok application or feature. Co-locates the reactive store factory, `IntentCodec`, `IntentDescriptor` catalog, `DomainInvariant`s, pure transition reducer, `ThemeSpec`, phantom-typed `SemanticNode` topology, and embedded `BlokScenario` proofs.

### `BlokSession<Store, I, E>`
A mounted runtime session wrapping a `BlokInstance`. Provides the identical semantic API (`snapshot`, `explain`, `dispatch`, `triggerNode`, `inputNode`, `simulate`, `timeTravel`, `runChaos`) across JVM tests, Ktor server twins, and the browser.

### `CausalOrigin`
Provenance stamp stored on every `Cell<T>` recording which `RevisionId`, `intentName`, and `intentSummary` last mutated it, along with `previousValueRepr` and `newValueRepr`.

### `CausalProofNode`
A node in the backward dependency DAG returned by `Chronicle.explainSignal()` and `BlokSession.explain(nodeId)`. Traces a UI element's state (e.g., a blocked `SimulatedGuard`) back through `Computed` signals to leaf `Cell`s and their `CausalOrigin`s.

### `Cell<T>`
An addressable, serializable, MVCC-versioned reactive state variable owned by `Chronicle`. Replaces component-local `useState` hooks.

### `ChaosExplorer`
Deterministic seeded multi-timeline state-space fuzzer in `blok-core`. Forks `N` MVCC timelines, executes randomized valid `Intent` sequences from registered `IntentDescriptor`s, verifies zero state leakage on rejected transactions, checks all domain invariants and `SemanticAuditor` rules, and delta-debug shrinks any failing trace.

### `Chronicle`
Blok's pure-Kotlin MVCC transactional reactive engine. Manages `Cell`s, `Computed`s, surgical bindings, atomic invariant-checked `transact()` commits, zero-mutation `dryRun()` overlays, raw snapshot exports/imports for `fork()`, and `timeTravel()`.

### `Computed<T>`
A lazy, memoized derived signal whose upstream `Cell` and `Computed` dependencies are tracked dynamically on every read.

### `CssSynthesizer`
Compiles a verified `ThemeSpec` and Blok's layout/surface/overlay/cortex primitives into a structured `@layer` CSS stylesheet using CSS Custom Properties (`--blok-*`), logical properties, CSS Subgrid, `@container` queries, and reduced-motion rules.

### `DomainInvariant`
A named formal predicate (`ReadScope.() -> InvariantVerdict`) registered on `Chronicle`. Evaluated atomically before every commit *and* during every `SimulatedGuard` dry-run.

### `DryRunOverlay` (`Chronicle.dryRun`)
A throwaway in-memory write map used by `SimulatedGuard`. Reads untouched cells through the caller's `ReadScope` (so reactive subscriptions stay accurate), evaluates all `DomainInvariant`s against tentative writes, and discards the overlay without mutating live state.

### `Intent` & `IntentDescriptor`
`Intent` is the application's exhaustive `@Serializable sealed interface` of legal mutations. `IntentDescriptor` pairs each intent type with a human/agent summary and symbolic `sampleIntents` generators used for discovery and `ChaosExplorer` fuzzing.

### `KeyedListNode` / `keyedEach(...)`
A reactive keyed collection primitive. On the browser (`SurgicalDomMount`), it reconciles item identity across reorders/filters using atomic `Element.moveBefore()` (with `insertBefore` fallback) so DOM state and focus are preserved.

### `Oklch` & `ThemeSpec`
Perceptual color representation (`l`, `c`, `h`, `alpha`) with pure-Kotlin sRGB conversion, WCAG 2.1 contrast calculation, and `ensureContrast()` binary search. `ThemeSpec.synthesize()` derives contrast-proven Dark and Light palettes automatically.

### Phantom Heading Levels (`H1`..`H6`)
Compile-time marker types implementing `HeadingLevel` on `FlowScope<H, I>`. `main` starts at `H2`, and each nested `section(...)` advances the scope's phantom type by one rank (`H2` → `H3` → ... → `H6`), making skipped headings a compile error.

### `SemanticAuditor`
Headless UI/accessibility/contrast proof engine verifying 7 built-in rules (`a11y.single-main`, `a11y.heading-sequence`, `a11y.accessible-names`, `a11y.label-in-name`, `a11y.disambiguated-actions`, `visual.oklch-contrast`, `visual.target-size`).

### `SimulatedGuard`
The reactive `Computed<SimulationVerdict>` automatically attached to every `ActionTriggerNode`. Eliminates duplicated UI `disabled = ...` conditions by running the real transition and domain invariants in a microsecond MVCC dry-run.

### `SurgicalDomMount`
Blok's zero-VDOM Kotlin/JS browser renderer. Mounts semantic HTML elements once and attaches fine-grained `Chronicle` bindings directly to individual text nodes, attributes, CSS custom properties, dialogs, popovers, and keyed containers.

### `WindowAgentBridge`
Installs `window.__BLOK_AGENT__` in the browser and maintains a WebSocket connection to `/agent/ws` on the Ktor server so external agents can inspect, explain, speculatively simulate, time-travel, and drive the live browser tab over JSON.
