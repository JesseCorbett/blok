package dev.blok.showcase

import dev.blok.contract.ProjectionId
import dev.blok.spec.BlokDefinition
import dev.blok.style.ThemeSpec
import dev.blok.topology.DocumentBuilder
import dev.blok.topology.TopologyScope

/**
 * Top-level Blok assembly for **Aegis Mission Control**.
 *
 * Wires together:
 * - [AegisModel.kt]: domain types, routes, exhaustive [AegisIntent]s, and [AegisEffect]s
 * - [AegisStore.kt]: `BlokStore`-delegated MVCC [Cell]s, [BlokRouter], and [Computed] signals
 * - [AegisContract.kt]: Handle-First typed UI contract shared across all projections
 * - [AegisClusterPolicySubBlok.kt]: embedded fractal Sub-Blok with heading inheritance & intent lifting
 * - [AegisLogic.kt]: `AutoIntentCodec`, `AutoIntentCatalogBuilder`, invariants, reducer, and `EffectHandler`
 * - [AegisTopology.kt]: `ProjectionId.Desktop` built with Primitives, Components, kotlinx.html & SVG
 * - [AegisMobileProjection.kt]: `ProjectionId.Mobile` thumb-friendly comfortable projection
 * - [AegisMarkupProjection.kt]: `ProjectionId.Markup` Option D `:blok-markup` ops console
 * - [AegisScenarios.kt]: embedded headless verification scenarios
 */
object AegisMissionBlok {

    val intentCodec = aegisIntentCodec

    val definition: BlokDefinition<AegisStore, AegisIntent, AegisEffect> =
        BlokDefinition<AegisStore, AegisIntent, AegisEffect>(
            id = "blok.aegis.mission-control",
            description = "Aegis Agent Fleet & Release Gate Orchestrator built 100% in Blok (Handle-First Contract, Multi-Projection Chronicle, Primitives, Components, SubBlok, BlokRouter, EffectRuntime, SemanticIsland, SimulatedGuard).",
            theme = ThemeSpec.synthesize(name = "Aegis OKLCH Precision", brandHue = 248.0, cortexHue = 305.0),
            intentCodec = intentCodec,
            createStore = { AegisStore(it) },
            intentDescriptors = aegisIntentDescriptors,
            registerInvariants = { chronicle, store -> registerAegisInvariants(chronicle, store) },
            transition = { store, intent -> applyAegisTransition(store, intent) },
            titleSignal = { store ->
                store.chronicle.computed("doc.title", "Document Title") {
                    "Aegis [${store.environment.value} • ${store.router.route.value.label}] | Blok Agent-Native Framework"
                }
            },
            themeModeSignal = { it.themeMode },
            contractFactory = { store -> AegisContract(store) },
            projections = mapOf(
                ProjectionId.Desktop to { store -> renderDesktopProjection(store) },
                ProjectionId.Mobile to { store -> renderMobileProjection(store) },
                ProjectionId.Markup to { store -> renderMarkupProjection(store) },
            ),
            defaultProjection = ProjectionId.Desktop,
            scenarios = buildAegisScenarios(),
            coalescePolicy = ::aegisCoalescePolicy,
        )
}

@Suppress("UNCHECKED_CAST")
private fun TopologyScope.renderDesktopProjection(store: AegisStore) {
    val docBuilder = this as DocumentBuilder<AegisIntent>
    val aegisContract = (contract as? AegisContract) ?: AegisContract(store)
    docBuilder.buildAegisDesktopProjection(store, aegisContract)
}

@Suppress("UNCHECKED_CAST")
private fun TopologyScope.renderMobileProjection(store: AegisStore) {
    val docBuilder = this as DocumentBuilder<AegisIntent>
    val aegisContract = (contract as? AegisContract) ?: AegisContract(store)
    docBuilder.buildAegisMobileProjection(store, aegisContract)
}

@Suppress("UNCHECKED_CAST")
private fun TopologyScope.renderMarkupProjection(store: AegisStore) {
    val docBuilder = this as DocumentBuilder<AegisIntent>
    val aegisContract = (contract as? AegisContract) ?: AegisContract(store)
    docBuilder.buildAegisMarkupProjection(store, aegisContract)
}
