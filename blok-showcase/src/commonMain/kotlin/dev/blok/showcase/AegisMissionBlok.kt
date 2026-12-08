package dev.blok.showcase

import dev.blok.contract.ProjectionId
import dev.blok.showcase.contract.AegisContract
import dev.blok.showcase.model.AegisEffect
import dev.blok.showcase.model.AegisIntent
import dev.blok.showcase.projections.desktop.buildAegisDesktopProjection
import dev.blok.showcase.projections.markup.buildAegisMarkupProjection
import dev.blok.showcase.projections.mobile.buildAegisMobileProjection
import dev.blok.showcase.state.AegisStore
import dev.blok.showcase.state.aegisCoalescePolicy
import dev.blok.showcase.state.aegisIntentCodec
import dev.blok.showcase.state.aegisIntentDescriptors
import dev.blok.showcase.state.applyAegisTransition
import dev.blok.showcase.state.buildAegisScenarios
import dev.blok.showcase.state.registerAegisInvariants
import dev.blok.spec.BlokDefinition
import dev.blok.style.ThemeSpec
import dev.blok.topology.TopologyScope

/**
 * **START HERE** — Top-level Blok assembly for **Aegis Mission Control**.
 *
 * This file wires together every layer of the application into [definition]. To explore the
 * codebase in order:
 *
 * 1. `model/` — Pure serializable domain types, routes, intents, and effects:
 *    - `model/AegisDomain.kt`: enums, `AgentWorkstream`, and `TokenChartProps`
 *    - `model/AegisRouting.kt`: `AegisRoute` & `AegisRouteCodec`
 *    - `model/AegisIntents.kt`: `AegisIntent` & lifted `ClusterPolicyIntent`
 *    - `model/AegisEffects.kt`: `AegisEffect`
 * 2. `state/` — Business rules, MVCC store, invariants, reducer, and verification:
 *    - `state/AegisStore.kt`: `BlokStore` cells, derived `Computed` signals, and seed data
 *    - `state/AegisInvariants.kt`: formal `DomainInvariant`s (MVCC atomicity + `SimulatedGuard`)
 *    - `state/AegisTransition.kt`: pure exhaustive `WriteScope` state transition reducer
 *    - `state/AegisIntentCatalog.kt`: `AutoIntentCodec`, `AutoIntentCatalogBuilder`, sync authority & coalescing
 *    - `state/AegisEffectHandler.kt`: deterministic post-commit async `EffectHandler`
 *    - `state/AegisScenarios.kt`: embedded headless behavioral proof scenarios
 * 3. `contract/` — Typed UI contract shared across all three projections:
 *    - `contract/AegisContract.kt`: Handle-First controls, readouts, and keyed list handles
 * 4. `subblok/` — Fractal Sub-Blok mounted inside Quorum:
 *    - `subblok/ClusterPolicyLogic.kt` & `subblok/ClusterPolicyView.kt`
 * 5. `projections/` — Pure deterministic UI views over `AegisContract`:
 *    - `projections/desktop/`: `AegisDesktopProjection.kt` + per-section builders (`TelemetrySection`, `QuorumSection`, `WorkstreamsSection`, `SpawnWorkstreamDialog`)
 *    - `projections/mobile/AegisMobileProjection.kt`
 *    - `projections/markup/AegisMarkupProjection.kt`
 */
object AegisMissionBlok {

    val intentCodec = aegisIntentCodec

    val definition: BlokDefinition<AegisStore, AegisIntent, AegisEffect> = BlokDefinition(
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

private fun TopologyScope.renderDesktopProjection(store: AegisStore) {
    val aegisContract = (contract as? AegisContract) ?: AegisContract(store)
    buildAegisDesktopProjection(store, aegisContract)
}

private fun TopologyScope.renderMobileProjection(store: AegisStore) {
    val aegisContract = (contract as? AegisContract) ?: AegisContract(store)
    buildAegisMobileProjection(store, aegisContract)
}

private fun TopologyScope.renderMarkupProjection(store: AegisStore) {
    val aegisContract = (contract as? AegisContract) ?: AegisContract(store)
    buildAegisMarkupProjection(store, aegisContract)
}
