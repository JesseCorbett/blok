# GAP-003: Multiplatform Client Persistence (`localStorage`/`IndexedDB`) with SSR Hydration Reconciliation

| Field | Value |
| :--- | :--- |
| **ID** | `GAP-003` (formerly `GAP-C3`) |
| **Status** | Open |
| **Severity / Priority** | High (P1) — Offline-capable & client-persistent Blok apps without SSR mismatch |
| **Estimated Effort** | Large (1–2 engineering weeks) |
| **Affected Modules** | `:blok-core`, `:blok-runtime` |
| **Source** | Mochi Notes UI Stress Test |

---

## 1. Problem Statement & Concrete Stress-Test Evidence

Local-first and client-stateful web apps expect user edits, preferences, and drafts to survive page reloads in browser storage (`localStorage` or `IndexedDB`)—even when there is no user database or before a WebSocket sync session connects.

In the Mochi Notes reference app (`stress-test/reference-notes/app.js:4`, `L225-268`):
- On boot, `readPersistedState()` reads JSON from `window.localStorage.getItem('mochi_notes_app_v1')`, sanitizes every note (`sanitizeNote`), validates enum fields (`activeView`, `activeNotebook`, `sortBy`, `layout`), and seeds the app with persisted state—falling back to `createSampleNotes()` on first visit or storage error.
- After every mutation (note edit, checklist toggle, tag change, color switch, layout toggle, delete/restore), `persistState()` serializes the 7 persistent fields (`notes`, `selectedNoteId`, `activeView`, `activeNotebook`, `activeTag`, `sortBy`, `layout`) back to `localStorage`, while keeping ephemeral UI state (`searchQuery`, `isDrawerOpen`, `toast`, `modalAction`) in memory.

In the Blok clone (`stress-test/blok-notes-clone/`):
- `MochiStore.kt:15-80` already declares all persistent domain cells using `by serializedCell(...)` (`notes`, `activeView`, `activeNotebook`, `activeTag`, `sortOrder`, `layout`, `selectedNoteId`), while keeping transient UI drafts (`searchQuery`, `checklistDraft`, `tagDraft`, `isDrawerOpen`) as plain `by cell(...)`.
- However, `MochiServer.kt` renders SSR HTML from the deterministic `createSeedNotes(SEED_NOW_MS)` state (`MochiDomain.kt:5, 317`), and `Main.kt:38-45` boots a fresh `BlokSession(MochiAppBlok.definition)` and calls `mount.hydrate(...)` directly against that SSR DOM.
- Because Blok has no first-class persistence/reconciliation lifecycle, all edits in `:blok-notes-clone` live strictly in memory and vanish on page reload.

---

## 2. Current Blok Capabilities & Architectural Constraints

Blok already possesses strong building blocks for serialization and snapshot hydration, but lacks the client-storage driver and post-hydration reconciliation contract:

- **Typed Cell Serialization**: `BlokStore.serializedCell(...)` (`blok-core/src/commonMain/kotlin/dev/blok/spec/BlokStore.kt:61`) and `Chronicle.exportSerializedSnapshot()` / `Chronicle.importSerializedSnapshot(snapshotJson, baseRevision)` (`blok-core/src/commonMain/kotlin/dev/blok/chronicle/Chronicle.kt:1185-1250`) already serialize/deserialize `@Serializable` cells as `Map<String, String>`, surgically invalidate affected `Computed`s, and notify reactive DOM bindings.
- **MVCC Sync Rebase Pattern**: `MvccSyncClientController` (`blok-runtime/src/commonMain/kotlin/dev/blok/runtime/sync/MvccSyncClientController.kt:18-24`) already demonstrates hydrating an authoritative `InitialSync` snapshot onto a live `BlokSession` via `Chronicle.importSerializedSnapshot` and rebasing pre-connect local intents.
- **Deterministic Async Effects**: `EffectRuntime` and `AsyncChaosDriver` (`blok-core/src/commonMain/kotlin/dev/blok/effects/EffectInterpreter.kt:72, 368`) model async side effects deterministically across `jvm`, `js`, and `wasmJs`.
- **What is missing**:
  1. **No Persistence Policy on `BlokStore` Cells**: `exportSerializedSnapshot()` exports *every* `serializedCell` (including transient UI cells like `pendingModalAction`, `toast`, and `mobilePane` in `MochiStore.kt:60-71`). There is no cell-level opt-in (`PersistenceScope.Local`, `Session`, `None`) or schema version/migration hook.
  2. **No Hydration-Safe Two-Phase Reconciler**: Calling `importSerializedSnapshot()` *before* `SurgicalDomMount.hydrate()` breaks in-place DOM hydration whenever persisted client state diverges structurally from SSR HTML (e.g., different note count in `keyed` lists, active `showWhen` branch mismatch, or different selected note). Conversely, calling it *after* `hydrate()` without coordination causes a visible flash of seeded SSR state, lacks invariant validation (corrupted/stale storage could violate `DomainInvariant`s!), and has no policy for merging with `MvccSyncClientController` when both local persistence and `/agent/ws` server sync are active.
  3. **No Multiplatform Storage Abstraction**: `window.localStorage` is only touched internally in `SurgicalDomMount.kt:495-496` for reading `blok_agent_token`; there is no `commonMain` `ClientStorageAdapter` (with `InMemoryStorageAdapter` for JVM/`AsyncChaosDriver`, `LocalStorageAdapter` for JS/WasmJS, and async `IndexedDbStorageAdapter` for larger payloads).

---

## 3. Why Deferred (Guardrails Preserved)

Directly reading `window.localStorage` inside `MochiStore` or `Main.kt` was explicitly prohibited (`#17 GAP-C3`) to protect four Blok guardrails (`AGENTS.md` §4):

1. **Zero-VDOM SSR/Hydration Structural Alignment**: `SurgicalDomMount.hydrate()` walks the SSR DOM in place against the initial Semantic IR topology. Mutating `MochiStore` from `localStorage` before `hydrate()` causes SSR/client topology divergence (mismatched `keyed` children and `showWhen` branches), breaking zero-VDOM hydration.
2. **Domain Invariant Integrity**: Browser storage is untrusted external input (hand-edited, truncated, quota-exceeded, or written by an older app schema). Hydrating raw JSON directly into cells without running `Chronicle`'s registered `DomainInvariant`s could boot the app into an illegal state.
3. **KMP Purity & Deterministic Headless Testing**: `commonMain` stores must never reference `kotlinx.browser.window.localStorage`. Storage reads, writes, corruption fallbacks, quota failures, and schema migrations must be fuzzable headlessly on JVM via `AsyncChaosDriver` and `ChaosExplorer`.
4. **Coexistence with Full-Stack MVCC Sync**: In full-stack Blok apps using `/agent/ws`, local client persistence must compose cleanly with `MvccSyncClientController` (e.g., local cache + optimistic offline queue, yielding to authoritative `InitialSync` on reconnect) rather than fighting over `Chronicle.importSerializedSnapshot`.

---

## 4. Proposed Design & Idiomatic API Sketch

Introduce a **cell-scoped, invariant-checked, two-phase persistence layer** in `:blok-core` and `:blok-runtime`.

### 4.1 Opt-In Cell Persistence & Schema Envelope (`:blok-core`)

```kotlin
// dev.blok.spec.Persistence
enum class PersistenceScope {
    /** Never persisted to browser storage (default). */
    None,
    /** Persisted across sessions (localStorage / IndexedDB). */
    Local,
    /** Persisted for the current tab session (sessionStorage). */
    Session,
}

data class PersistenceMigration(
    val fromVersion: Int,
    val toVersion: Int,
    val migrate: (Map<String, String>) -> Map<String, String>,
)

data class PersistenceSpec(
    val storageKey: String,
    val schemaVersion: Int = 1,
    val scope: PersistenceScope = PersistenceScope.Local,
    val debounceMs: Long = 150L,
    val migrations: List<PersistenceMigration> = emptyList(),
)
```

On `BlokStore` (`BlokStore.kt`), add an optional `persistence: PersistenceScope = PersistenceScope.None` parameter to `serializedCell(...)` (and `cell(...)` when a codec exists):

```kotlin
// In MochiStore.kt:
val notes: Cell<List<MochiNote>> by serializedCell(
    initial = createSeedNotes(SEED_NOW_MS),
    label = "Notes Collection",
    persistence = PersistenceScope.Local,
)
// Transient cells default to PersistenceScope.None:
val pendingModalAction: Cell<DeleteModalAction?> by serializedCell(
    initial = null,
    label = "Pending Delete Modal Action",
)
```

On `Chronicle`, expose `exportPersistedSnapshot(scope: PersistenceScope): Map<String, String>` and a **transactional** `importAndValidateSnapshot(...)` that decodes persisted cells inside a `Chronicle.transact` / `dryRun` gate, runs every registered `DomainInvariant`, and atomically rejects & falls back to seed state (emitting a structured `PersistenceEvent.CorruptedOrInvalid`) if any invariant fails or decoding throws.

### 4.2 Multiplatform Adapter & Two-Phase Hydration Reconciler (`:blok-runtime`)

```kotlin
// dev.blok.runtime.persistence.ClientStorageAdapter (commonMain)
interface ClientStorageAdapter {
    suspend fun read(key: String): String?
    suspend fun write(key: String, payload: String)
    suspend fun remove(key: String)
}
// Implementations:
// - InMemoryClientStorage (commonMain — deterministic JVM & AsyncChaosDriver testing)
// - LocalStorageAdapter / SessionStorageAdapter (webMain — JS & WasmJS)
// - IndexedDbStorageAdapter (webMain — async large-payload storage)
```

**Two-Phase SSR Hydration Lifecycle in `SurgicalDomMount`**:

1. **Phase 1 — Structural Hydration (`hydrate()`)**: Hydrate the SSR DOM against the exact deterministic seed state (`RevisionId(0)`), attaching all reactive subscriptions and event listeners with zero mismatch.
2. **Phase 2 — Post-Hydration Storage Reconciliation (`PersistenceController.reconcileAfterHydrate()`)**:
   - Immediately after `hydrate()` completes (before the first paint for synchronous `LocalStorageAdapter`, or asynchronously via `EffectRuntime` for `IndexedDbStorageAdapter`), read the persisted `PersistedEnvelope(schemaVersion, savedAtMs, cells)`.
   - Run any chained `PersistenceMigration`s to reach `spec.schemaVersion`.
   - Apply via `Chronicle.importAndValidateSnapshot(...)` inside a single surgical batch (optionally wrapped in `dom.withViewTransition` only when explicitly enabled; default off on boot to avoid startup flicker).
   - Because `SurgicalDomMount` is already hydrated, keyed lists (`Element.moveBefore()`), conditional branches, and attributes patch surgically in one frame without remounting the document shell.
   - Subscribe to `Chronicle.onRevisionChanged` (filtering for dirty cells matching `PersistenceScope`) with debounced writes, plus a `pagehide` / `visibilitychange` flush hook and `storage` event listener for cross-tab sync.
   - If `MvccSyncClientController` is also attached, mark locally hydrated cells as provisional cache until `SyncEnvelope.InitialSync` reconciles authoritative server cells.

---

## 5. Acceptance & Verification Criteria

1. **Invariant & Corruption Safety (`:blok-core`)**:
   - Corrupted JSON, unknown cell IDs, missing fields, schema downgrades, and payloads violating any `DomainInvariant` must safely roll back to seed state with zero uncaught exceptions.
   - `SemanticAuditor` verifies persisted-cell hydration leaves zero contract/a11y/contrast violations across all projections.
2. **Deterministic Async Fuzzing (`AsyncChaosDriver` / `ChaosExplorer`)**:
   - Test concurrent edits interleaved with delayed `IndexedDbStorageAdapter` reads, write failures (`QuotaExceededError`), and cross-tab storage updates under `AsyncChaosDriver` on JVM.
   - Verify `ChaosExplorer` runs remain 100% deterministic with `InMemoryClientStorage`.
3. **SSR & Hydration Parity**:
   - Verify `SurgicalDomMount.hydrate()` logs zero hydration mismatch warnings when client `localStorage` contains modified notes, deleted notes, switched layout (`Grid`), or different active filters compared to SSR HTML.
4. **Multi-Target Tests (`jvm`, `js`, `wasmJs`)**:
   - Unit tests across `jvm`, `js`, and `wasmJs` for `PersistenceScope` filtering, migration chains, invariant rejection, and debounce flushing.
   - Live browser E2E test in `:blok-notes-clone` verifying edits survive full page reload in both JS and WasmJS bundles without console errors.
5. **Documentation (`AGENTS.md` §6)**:
   - KDoc on `PersistenceScope`, `PersistenceSpec`, `PersistenceMigration`, `ClientStorageAdapter`, and `PersistenceController`.
   - Update `ARCHITECTURE.md`, `docs/docs/ssr-mvcc-and-mcp.html`, `docs/docs/router-and-effects.html`, and regenerate `docs/api/` via `./gradlew buildDocsSite`.
