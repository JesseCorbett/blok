package dev.blok.showcase

import dev.blok.spec.BlokDefinition
import dev.blok.style.ThemeSpec

/**
 * Top-level Blok assembly for **Aegis Mission Control**.
 *
 * Wires together the five focused pieces of the showcase:
 * - [AegisModel.kt]: domain types, exhaustive [AegisIntent]s, and [AegisEffect]s
 * - [AegisStore.kt]: fine-grained MVCC [Cell]s and memoized [Computed] signals
 * - [AegisLogic.kt]: formal [DomainInvariant]s, intent codec/generators, and pure reducer
 * - [AegisTopology.kt]: phantom-typed Semantic Topology & [SimulatedGuard] UI bindings
 * - [AegisScenarios.kt]: embedded headless verification scenarios
 */
object AegisMissionBlok {

    val intentCodec = aegisIntentCodec

    val definition: BlokDefinition<AegisStore, AegisIntent, AegisEffect> =
        BlokDefinition<AegisStore, AegisIntent, AegisEffect>(
            id = "blok.aegis.mission-control",
            description = "Aegis Agent Fleet & Release Gate Orchestrator built 100% in Blok (Zero VDOM, Zero Hooks, SimulatedGuard Invariant UI).",
            // Derives mathematically contrast-proven (>= 4.5:1) Dark & Light palettes in perceptual OKLCH space.
            theme = ThemeSpec.synthesize(name = "Aegis OKLCH Precision", brandHue = 248.0, cortexHue = 305.0),
            intentCodec = intentCodec,
            createStore = { AegisStore(it) },
            intentDescriptors = aegisIntentDescriptors,
            registerInvariants = { chronicle, store -> registerAegisInvariants(chronicle, store) },
            transition = { store, intent -> applyAegisTransition(store, intent) },
            titleSignal = { store ->
                store.chronicle.computed("doc.title", "Document Title") {
                    "Aegis [${store.environment.value}] | Blok Agent-Native Framework"
                }
            },
            themeModeSignal = { it.themeMode },
            buildTopology = { store -> buildAegisTopology(store) },
            scenarios = buildAegisScenarios(),
        )
}
