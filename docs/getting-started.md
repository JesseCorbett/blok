# Getting Started with Blok

This guide takes you from a fresh clone to running the **Aegis Mission Control** showcase, executing multi-target JVM/JS/Wasm proofs, and writing your first self-verifying `Blok` from scratch.

---

## 1. Prerequisites

- **JDK 21+** (Temurin 21 or 25 recommended; `gradle.properties` pins the Gradle daemon JVM and each module configures `jvmToolchain(21)`).
- **Gradle Wrapper** (`./gradlew`, included in the repository).
- Node.js / Yarn / Binaryen are provisioned automatically by the Kotlin Multiplatform Gradle plugin.

---

## 2. Run the Showcase & Multi-Target Proofs

Verify all three modules (`:blok-core`, `:blok-runtime`, `:blok-showcase`) across JVM, JS Node, and WasmJS Node, and build the production browser bundle:

```bash
./gradlew check :blok-showcase:jsBrowserDistribution
```

Start the Ktor server hosting **Aegis Mission Control** and the live Agent Control Plane:

```bash
./gradlew :blok-showcase:runServer
```

Open **`http://localhost:8080`** in your browser and click **Agent Cortex** in the header to inspect live MVCC revisions, Time-Travel, trace causal `"Why?"` graphs, and run an in-browser 60-timeline Chaos Proof.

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

### Step 2 — Declare Fine-Grained `Cell`s and `Computed` Signals

Never hide state in closures or component hooks. Put every slice in a named `Cell<T>` owned by `Chronicle`:

```kotlin
import dev.blok.chronicle.Chronicle
import dev.blok.style.ThemeMode

class QuotaStore(val chronicle: Chronicle) {
    val used = chronicle.serializedCell("quota.used", 0, label = "Allocated Units")
    val limit = chronicle.serializedCell("quota.limit", 10, label = "Quota Limit")
    val themeMode = chronicle.serializedCell("ui.themeMode", ThemeMode.Dark, label = "Theme Mode")

    val remaining = chronicle.computed("quota.remaining", label = "Remaining Units") {
        limit.value - used.value
    }
}
```

### Step 3 — Assemble `BlokDefinition` (Invariants, Reducer, Topology, Scenarios)

Notice that the `"Allocate +4"` button below has **zero** `disabled = ...` code. The `quota.bounds` invariant simultaneously prevents invalid MVCC commits *and* automatically disables the button via `SimulatedGuard` once `used + 4 > limit`:

```kotlin
import dev.blok.chronicle.InvariantVerdict
import dev.blok.chronicle.constSignal
import dev.blok.spec.BlokDefinition
import dev.blok.spec.BlokScenario
import dev.blok.spec.IntentDescriptor
import dev.blok.spec.JsonIntentCodec
import dev.blok.spec.ScenarioStep
import dev.blok.style.ThemeMode
import dev.blok.style.ThemeSpec
import dev.blok.style.Tone
import dev.blok.topology.section

object QuotaBlok {
    val codec = JsonIntentCodec(
        serializer = QuotaIntent.serializer(),
        nameOf = {
            when (it) {
                is QuotaIntent.Allocate -> "Allocate"
                is QuotaIntent.Release -> "Release"
                QuotaIntent.ToggleTheme -> "ToggleTheme"
            }
        },
    )

    val definition = BlokDefinition<QuotaStore, QuotaIntent, Unit>(
        id = "example.quota",
        description = "Minimal invariant-driven quota allocator",
        theme = ThemeSpec.synthesize(name = "Quota Theme", brandHue = 240.0),
        intentCodec = codec,
        createStore = { QuotaStore(it) },
        intentDescriptors = listOf(
            IntentDescriptor("Allocate", "Allocate quota units") { listOf(QuotaIntent.Allocate(4)) },
            IntentDescriptor("Release", "Release quota units") { listOf(QuotaIntent.Release(4)) },
            IntentDescriptor("ToggleTheme", "Toggle Dark/Light theme") { listOf(QuotaIntent.ToggleTheme) },
        ),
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
                        value = store.chronicle.computed("ui.rem") { "${store.remaining.value} / ${store.limit.value}" },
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

### Step 4 — Verify Headlessly on JVM (Zero Browser Required)

```kotlin
import dev.blok.spec.ChaosExplorer
import dev.blok.spec.ScenarioRunner
import kotlin.test.Test
import kotlin.test.assertTrue

class QuotaBlokTest {
    @Test
    fun verifyScenariosAndChaos() {
        ScenarioRunner.runAll(QuotaBlok.definition).forEach {
            assertTrue(it.passed, it.failureReason)
        }
        val report = ChaosExplorer.explore(QuotaBlok.definition, timelines = 50, stepsPerTimeline = 20)
        assertTrue(report.passed, report.failure?.reason)
    }
}
```

### Step 5 — Mount in the Browser (`jsMain`)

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

    mount.mount(onToggleCortex = { hud.toggle() })
    hud.mount()
    WindowAgentBridge(session, hud).install()
}
```

---

## Next Steps

- Learn the six core ideas behind Blok in [Introduction to Concepts](concepts.md).
- Explore working patterns in the [Cookbooks](cookbooks/invariant-driven-ui.md).
- Inspect the modular **Aegis Mission Control** showcase in `blok-showcase/src/commonMain/kotlin/dev/blok/showcase/AegisMissionBlok.kt`.
