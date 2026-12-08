# Getting Started with Blok

This guide takes you from a fresh clone to running the **Aegis Mission Control** showcase (JS + SSR and Kotlin/WasmJS), executing multi-target JVM/JS/Wasm proofs, connecting over MCP, and writing your first self-verifying `Blok` from scratch.

---

## 1. Prerequisites

- **JDK 21+** (Temurin 21 or 25 recommended; `gradle.properties` pins the Gradle daemon JVM and each module configures `jvmToolchain(21)`).
- **Gradle Wrapper** (`./gradlew`, included in the repository).
- Node.js / Yarn / Binaryen are provisioned automatically by the Kotlin Multiplatform Gradle plugin.

---

## 2. Run the Showcase, WasmJS Bundle, & Multi-Target Proofs

Verify all three modules (`:blok-core`, `:blok-runtime`, `:blok-showcase`) across JVM, JS Node, and WasmJS Node, and build both the Kotlin/JS and Kotlin/WasmJS production browser distributions:

```bash
./gradlew check :blok-showcase:jsBrowserDistribution :blok-showcase:wasmJsBrowserDistribution
```

Start the Ktor server hosting **Aegis Mission Control** (JVM SSR HTML + JS hydration, `/wasm`, WebSocket MVCC sync, Bearer-authenticated Agent Control Plane, and `POST /mcp`):

```bash
# Optional: set an explicit token (otherwise a random token is printed in the startup banner)
# For local-only unsecured testing, set BLOK_AGENT_AUTH=disabled
export BLOK_AGENT_TOKEN="dev-local-token"
./gradlew :blok-showcase:runServer
```

- Open **`http://127.0.0.1:8080`** for JVM SSR HTML + Kotlin/JS surgical hydration (or **`http://127.0.0.1:8080/wasm`** for the Kotlin/WasmJS runtime).
- Click **`Agent Cortex`** in the header to inspect live MVCC revisions, MVCC sync status, Time-Travel, causal `"Why?"` graphs, export Flight Recorder traces, and run in-browser Chaos Proofs.
- Or launch the local MCP `stdio` server directly: `./gradlew -q :blok-showcase:runMcpStdio`.

---

## 3. Build Your First `Blok` (Step by Step)

Every feature in Blok is composed of explicit, co-located pieces wired into a single `BlokDefinition<Store, I, E>`.

### Step 1 — Define Serializable Intents

Every mutation must be a typed, serializable value rather than an ad-hoc callback:

```kotlin
package com.example.quota

import kotlinx.serialization.Serializable

@Serializable
sealed interface QuotaIntent {
    @Serializable data class Allocate(val amount: Int) : QuotaIntent
    @Serializable data class Release(val amount: Int) : QuotaIntent
    @Serializable data object ToggleTheme : QuotaIntent
}
```

### Step 2 — Declare a `BlokStore` with Delegates

Subclass `BlokStore(chronicle, namespace)` and use `by serializedCell(...)` and `by computed { ... }` so stable IDs (`"quota.used"`) and readable labels are derived automatically:

```kotlin
import dev.blok.chronicle.Chronicle
import dev.blok.spec.BlokStore
import dev.blok.style.ThemeMode

class QuotaStore(chronicle: Chronicle) : BlokStore(chronicle, namespace = "quota") {
    val used by serializedCell(0, label = "Allocated Units")
    val limit by serializedCell(10, label = "Quota Limit")
    val themeMode by serializedCell(ThemeMode.Dark, label = "Theme Mode")

    val remaining by computed(label = "Remaining Units") {
        limit.value - used.value
    }
    val remainingLabel by computed {
        "${remaining.value} / ${limit.value}"
    }
}
```

### Step 3 — Assemble `BlokDefinition` (`AutoIntentCodec` + `AutoIntentCatalogBuilder`)

Notice that the `"Allocate +4"` button below has **zero** `disabled = ...` code. The `quota.bounds` invariant simultaneously prevents invalid MVCC commits *and* automatically disables the button via `SimulatedGuard` once `used + 4 > limit`:

```kotlin
import dev.blok.chronicle.InvariantVerdict
import dev.blok.chronicle.constSignal
import dev.blok.spec.AutoIntentCatalogBuilder
import dev.blok.spec.AutoIntentCodec
import dev.blok.spec.BlokDefinition
import dev.blok.spec.BlokScenario
import dev.blok.spec.ScenarioStep
import dev.blok.style.TargetDensity
import dev.blok.style.ThemeMode
import dev.blok.style.ThemeSpec
import dev.blok.style.Tone
import dev.blok.topology.section

object QuotaBlok {
    val codec = AutoIntentCodec(QuotaIntent.serializer())

    val descriptors = AutoIntentCatalogBuilder<QuotaStore, QuotaIntent>(QuotaIntent.serializer())
        .provide<QuotaIntent.Allocate>("Allocate quota units") { listOf(QuotaIntent.Allocate(4)) }
        .provide<QuotaIntent.Release>("Release quota units") { listOf(QuotaIntent.Release(4)) }
        // ToggleTheme is a `data object`, so AutoIntentCatalogBuilder synthesizes & verifies it automatically!
        .buildAndVerifyComplete()

    val definition = BlokDefinition<QuotaStore, QuotaIntent, Unit>(
        id = "example.quota",
        description = "Minimal invariant-driven quota allocator",
        theme = ThemeSpec.synthesize(
            name = "Quota Theme",
            brandHue = 240.0,
            targetDensity = TargetDensity.Standard,
        ),
        intentCodec = codec,
        createStore = { QuotaStore(it) },
        intentDescriptors = descriptors,
        registerInvariants = { chronicle, store ->
            chronicle.registerInvariant("quota.bounds", "Used units must stay in [0, limit]") {
                when {
                    store.used.value < 0 -> InvariantVerdict.Fail("Cannot release below 0 units.")
                    store.used.value > store.limit.value ->
                        InvariantVerdict.Fail("Requested ${store.used.value} units exceeds limit ${store.limit.value}.")
                    else -> InvariantVerdict.Pass
                }
            }
        },
        transition = { store, intent ->
            when (intent) {
                is QuotaIntent.Allocate -> store.used.update { it + intent.amount }
                is QuotaIntent.Release -> store.used.update { it - intent.amount }
                QuotaIntent.ToggleTheme -> store.themeMode.update {
                    if (it == ThemeMode.Dark) ThemeMode.Light else ThemeMode.Dark
                }
            }
            emptyList()
        },
        titleSignal = { constSignal("Quota Allocator") },
        themeModeSignal = { it.themeMode },
        buildTopology = { store ->
            main(title = constSignal("Quota Allocator")) {
                section("sec.controls", "Allocation Controls") {
                    metricReadout(
                        id = "metric.remaining",
                        label = "Remaining Capacity",
                        value = store.remainingLabel,
                        tone = constSignal(Tone.Accent),
                    )
                    row("row.actions") {
                        actionTrigger("btn.allocate", "Allocate +4", tone = Tone.Accent) {
                            QuotaIntent.Allocate(4)
                        }
                        actionTrigger("btn.release", "Release -4", tone = Tone.Danger) {
                            QuotaIntent.Release(4)
                        }
                    }
                }
            }
        },
        scenarios = listOf(
            BlokScenario(
                name = "Cannot exceed quota limit",
                steps = listOf(
                    ScenarioStep.AssertNoAuditViolations(),
                    ScenarioStep.Dispatch(QuotaIntent.Allocate(4), expectAccepted = true),
                    ScenarioStep.Dispatch(QuotaIntent.Allocate(4), expectAccepted = true),
                    ScenarioStep.Dispatch(
                        intent = QuotaIntent.Allocate(4),
                        expectAccepted = false,
                        expectViolationId = "quota.bounds",
                    ),
                ),
            ),
        ),
    )
}
```

### Step 4 — Verify Headlessly (Scenarios, Chaos, & Flight Recorder Replay)

```kotlin
import dev.blok.runtime.BlokSession
import dev.blok.runtime.flight.FlightRecorder
import dev.blok.spec.ChaosExplorer
import dev.blok.spec.ScenarioRunner
import kotlin.test.Test
import kotlin.test.assertTrue

class QuotaBlokTest {
    @Test
    fun verifyScenariosChaosAndFlightReplay() {
        ScenarioRunner.runAll(QuotaBlok.definition).forEach {
            assertTrue(it.passed, it.failureReason)
        }
        val report = ChaosExplorer.explore(QuotaBlok.definition, timelines = 50, stepsPerTimeline = 20)
        assertTrue(report.passed, report.failure?.reason)

        val session = BlokSession(QuotaBlok.definition)
        session.dispatch(QuotaIntent.Allocate(4))
        val traceJson = FlightRecorder.exportJson(session)
        val replay = FlightRecorder.toScenario<QuotaStore, QuotaIntent>(traceJson, QuotaBlok.codec)
        assertTrue(ScenarioRunner.runScenario(QuotaBlok.definition, replay).passed)
    }
}
```

### Step 5 — Hydrate or Mount in the Browser (`jsMain` / `wasmJsMain`)

```kotlin
import dev.blok.runtime.BlokSession
import dev.blok.runtime.browser.AgentCortexHud
import dev.blok.runtime.browser.SurgicalDomMount
import dev.blok.runtime.browser.WindowAgentBridge
import kotlinx.browser.document
import org.w3c.dom.HTMLElement

fun bootQuota() {
    val host = document.getElementById("blok-app") as HTMLElement
    val session = BlokSession(QuotaBlok.definition)
    val mount = SurgicalDomMount(session, host)
    val hud = AgentCortexHud(session, document.body ?: host)

    // Hydrates JVM SSR DOM in-place if present, or falls back seamlessly to mount()
    mount.hydrate(onToggleCortex = { hud.toggle() })
    hud.mount()
    WindowAgentBridge(session, hud).install()
}
```

---

## Next Steps

- Learn the architectural pillars behind Blok in [Introduction to Concepts](concepts.md).
- Explore working patterns in the [Cookbooks](README.md).
- Inspect the modular **Aegis Mission Control** showcase in `blok-showcase/src/commonMain/kotlin/dev/blok/showcase/AegisMissionBlok.kt`.
