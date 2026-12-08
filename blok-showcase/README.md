# Aegis Mission Control (`:blok-showcase`)

Reference multiplatform application demonstrating Blok's architecture end-to-end across JVM SSR, Kotlin/JS, and Kotlin/WasmJs.

## Start Here

If you are opening Aegis for the first time, read the codebase in this order:

1. **[`AegisMissionBlok.kt`](src/commonMain/kotlin/dev/blok/showcase/AegisMissionBlok.kt)** — The single top-level `BlokDefinition` wiring store, invariants, reducer, contract, projections, and scenarios together.
2. **`model/` (`dev.blok.showcase.model`)** — Pure serializable types with zero store or UI dependencies:
   - `AegisDomain.kt` — Enums, `AgentWorkstream`, and `TokenChartProps`
   - `AegisRouting.kt` — `AegisRoute` & `AegisRouteCodec`
   - `AegisIntents.kt` — Exhaustive `AegisIntent` & `ClusterPolicyIntent` catalogs
   - `AegisEffects.kt` — Explicit `AegisEffect` side-effect values
3. **`state/` (`dev.blok.showcase.state`)** — The MVCC business-logic core:
   - `AegisStore.kt` — `BlokStore`-delegated cells, derived `Computed` signals, and initial seed workstreams
   - `AegisInvariants.kt` — Formal invariants (MVCC transaction guards + UI `SimulatedGuard` predicates)
   - `AegisTransition.kt` — Pure exhaustive `WriteScope` state reducer
   - `AegisIntentCatalog.kt` — `AutoIntentCodec`, `AutoIntentCatalogBuilder`, `IntentAuthority`, and `CoalescePolicy`
   - `AegisEffectHandler.kt` — Post-commit async `EffectHandler`
   - `AegisScenarios.kt` — Headless behavioral proof scenarios
4. **`contract/` (`dev.blok.showcase.contract`)** — Typed Handle-First UI contract shared across all three projections:
   - `AegisContract.kt` — Controls, readouts, route visibility signals, and keyed list handles
5. **`subblok/` (`dev.blok.showcase.subblok`)** — Fractal Sub-Blok mounted inside the Quorum section:
   - `ClusterPolicyLogic.kt` — Isolated `ClusterPolicyStore`, invariants, and reducer
   - `ClusterPolicyView.kt` — Sub-Blok UI builder mounted via `mountSubBlok`
6. **`projections/` (`dev.blok.showcase.projections.*`)** — Pure deterministic UI views over `AegisContract`:
   - `desktop/` — `AegisDesktopProjection.kt` + section files (`DesktopComponents.kt`, `TelemetrySection.kt`, `QuorumSection.kt`, `WorkstreamsSection.kt`, `SpawnWorkstreamDialog.kt`)
   - `mobile/AegisMobileProjection.kt` — `ProjectionId.Mobile` (`TargetDensity.Comfortable`)
   - `markup/AegisMarkupProjection.kt` — `ProjectionId.Markup` (`:blok-markup` Option D ops console)

## Platform Entrypoints

- **Browser (`webMain`, `jsMain`, `wasmJsMain`)**:
  - `src/webMain/kotlin/dev/blok/showcase/browser/AegisBrowserBoot.kt` — Shared hydration, projection switcher, history sync, `EffectRuntime`, HUD, and `WindowAgentBridge`
  - `src/webMain/kotlin/dev/blok/showcase/browser/TokenAllocationChartRenderer.kt` — Open Shadow DOM `SemanticIsland` renderer
  - `src/jsMain/kotlin/dev/blok/showcase/Main.kt` & `src/wasmJsMain/kotlin/dev/blok/showcase/WasmMain.kt`
- **JVM Server (`jvmMain/.../server/`)**:
  - `Server.kt` — Ktor CIO entrypoint & `configureBlokServer`
  - `AgentBridgeRoutes.kt` — `/agent/ws` MVCC sync, `/agent/*` Control Plane, and `POST /mcp`
  - `SsrAndAssetRoutes.kt` — JVM SSR routes (`/`, `/overview`, `/workstreams`, `/quorum`) & JS/Wasm asset serving
  - `ServerAuth.kt` — Bearer token & same-origin WebSocket auth
  - `McpStdioMain.kt` — Stdio MCP server entrypoint

## Running & Verifying

```bash
# Run headless JVM + NodeJS tests, SemanticAuditor, and ChaosExplorer
./gradlew :blok-showcase:check

# Boot SSR + JS + Wasm server on http://127.0.0.1:8080
./gradlew :blok-showcase:runServer
```
