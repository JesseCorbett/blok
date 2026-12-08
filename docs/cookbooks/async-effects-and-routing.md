# Cookbook: Async Effects, Routing, and Fractal Sub-Bloks

**Problem:** Real applications need asynchronous side effects (without stale-response races), URL-synchronized routing (without duplicating route guards), and reusable nested feature modules (without breaking heading levels or `SimulatedGuard`).

**Solution:** Pair post-commit `EffectRuntime` (`launchLatest`) with `BlokRouter` (`RouteCodec`) and `mountSubBlok` (`SubBlokSpec`).

---

## 1. Post-Commit Async Effects (`EffectHandler` + `launchLatest`)

In Blok, `transition` is strictly pure so `SimulatedGuard` can speculatively dry-run it. Return typed `Effect` values from `transition`, and interpret them only after `Chronicle.transact()` commits using `EffectRuntime`:

```kotlin
import dev.blok.effects.EffectHandler
import dev.blok.effects.EffectRuntime
import kotlinx.coroutines.delay

sealed interface AuditEffect {
    data class RunSecurityScan(val scanId: Int) : AuditEffect
}

val handler = EffectHandler<AuditEffect, AppIntent> { effect ->
    when (effect) {
        is AuditEffect.RunSecurityScan -> {
            // Supersedes any in-flight coroutine under key "security-scan"
            launchLatest("security-scan") {
                delay(150)
                // Checks coroutine liveness before dispatching back into Chronicle
                dispatch(AppIntent.CompleteSecurityScan(scanId = effect.scanId, passed = true))
            }
        }
    }
}
```

Bind the runtime to your `BlokInstance` inside a `CoroutineScope`:

```kotlin
val runtime = EffectRuntime.forInstance(
    scope = appScope,
    instance = session.instance,
    handler = handler,
)

// Dispatches through instance AND enqueues newly emitted effects ONLY if Committed:
runtime.dispatch(session.instance, AppIntent.StartSecurityScan)
```

Because `EffectContext.dispatch(...)` calls `currentCoroutineContext().ensureActive()`, a superseded `launchLatest("security-scan")` task can never commit stale results after cancellation.

---

## 2. Chronicle-Native Multi-Route Navigation (`BlokRouter`)

Keep the active route inside an MVCC `Cell` via `BlokRouter<R>` so route changes are transactional, time-travelable, and guardable by `DomainInvariant`s:

```kotlin
import dev.blok.routing.BlokRouter
import dev.blok.routing.RouteCodec
import dev.blok.spec.BlokStore
import kotlinx.serialization.Serializable

@Serializable
enum class AppRoute { Overview, Workstreams, Quorum }

object AppRouteCodec : RouteCodec<AppRoute> {
    override fun encodePath(route: AppRoute): String = when (route) {
        AppRoute.Overview -> "/overview"
        AppRoute.Workstreams -> "/workstreams"
        AppRoute.Quorum -> "/quorum"
    }

    override fun decodePath(path: String): AppRoute = when (path.trim().lowercase()) {
        "/workstreams" -> AppRoute.Workstreams
        "/quorum" -> AppRoute.Quorum
        else -> AppRoute.Overview
    }
}

class AppStore(chronicle: Chronicle) : BlokStore(chronicle, "app") {
    val router = BlokRouter(chronicle, initialRoute = AppRoute.Overview, codec = AppRouteCodec)
}
```

Inside `transition`, update the route using `with(store.router) { navigate(intent.route) }`. In the browser (`jsMain` or `wasmJsMain`), wire bidirectional History sync via `DomAdapter` without referencing `org.w3c.dom` in `commonMain`:

```kotlin
val dom = platformDomAdapter()
val unbindHistory = store.router.bindBrowserHistory(
    readPath = { dom.currentPathname() },
    pushPath = { path -> dom.historyPushState(path) },
    onPopState = { cb -> dom.onPopState(cb) },
    dispatchRouteIntent = { route -> session.dispatch(AppIntent.NavigateTo(route)) },
)
```

To conditionally render route views in your topology without losing existing DOM bindings, use `showWhen("view.quorum", chronicle.computed("ui.isQuorum") { store.router.route.value == AppRoute.Quorum }) { ... }`.

---

## 3. Fractal Composition (`SubBlokSpec` + `mountSubBlok`)

When a feature module owns its own `BlokStore` slice, invariants, and intents, package it as a `SubBlokSpec` and embed it inside a parent `FlowScope<H, ParentIntent>`:

```kotlin
import dev.blok.spec.BlokStore
import dev.blok.spec.SubBlokSpec
import dev.blok.spec.mountSubBlok
import dev.blok.topology.H3
import dev.blok.topology.section

@Serializable
sealed interface PolicyIntent {
    @Serializable data class SetMaxParallel(val limit: Int) : PolicyIntent
}

class PolicyStore(chronicle: Chronicle, ns: String) : BlokStore(chronicle, ns) {
    val maxParallel by cell(4)
}

val policySubBlok = SubBlokSpec<H3, AppStore, AppIntent, PolicyStore, PolicyIntent, Unit>(
    namespace = "policy",
    createChildStore = { chronicle, ns -> PolicyStore(chronicle, ns) },
    registerInvariants = { chronicle, childStore ->
        chronicle.registerInvariant("policy.parallel-range", "Parallel limit must stay in 1..16") {
            if (childStore.maxParallel.value in 1..16) InvariantVerdict.Pass
            else InvariantVerdict.Fail("Parallel limit ${childStore.maxParallel.value} outside 1..16.")
        }
    },
    liftIntent = { childIntent -> AppIntent.Policy(childIntent) },
) { childStore ->
    section("policy.sec", "Cluster Policy") {
        rangeField(
            id = "policy.max-parallel",
            label = "Max Parallel Verify",
            value = childStore.maxParallel,
            min = 1,
            max = 16,
            onChange = { PolicyIntent.SetMaxParallel(it) },
        )
    }
}
```

Mount it inside an `H3` scope (such as inside an `H2` `section`):

```kotlin
section("sec.governance", "Governance") { // opens FlowScope<H3, AppIntent>
    val policyStore = mountSubBlok(chronicle, policySubBlok)
}
```

`mountSubBlok` preserves the caller's compile-time heading level `H3` (so `policy.sec` emits `<h3>`), namespaces the child `SimulatedGuard` IDs (`policy.*`), and lifts every interactive node's intent into `AppIntent` for `SurgicalDomMount`, `HtmlRenderer`, and `SemanticAuditor`.
