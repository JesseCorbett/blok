package dev.blok.showcase.projections.desktop

import dev.blok.primitives.column
import dev.blok.showcase.contract.AegisContract
import dev.blok.showcase.state.AegisStore
import dev.blok.style.Space
import dev.blok.topology.TopologyScope

/**
 * Desktop projection (`ProjectionId.Desktop`) for **Aegis Mission Control**.
 *
 * Read top-to-bottom, this defines the full desktop page layout:
 * 1. [buildDesktopHeader] — brand badges, route switcher, theme toggle, spawn modal trigger
 * 2. [buildTelemetrySection] — KPI cards, `rawHtml` telemetry ribbon, sparkline, budget presets, `SemanticIsland`
 * 3. [buildQuorumSection] — route-guarded safety gates, async security scan, release promotion & Policy Sub-Blok
 * 4. [buildWorkstreamMatrixSection] — route-guarded search/filter/sort controls & keyed workstream card matrix
 * 5. [buildDesktopFooter] & [buildSpawnWorkstreamDialog]
 */
internal fun TopologyScope.buildAegisDesktopProjection(
    store: AegisStore,
    contract: AegisContract,
) {
    column(id = "desktop.root", gap = Space.Lg) {
        buildDesktopHeader(store, contract)
        buildTelemetrySection(store, contract)

        whenTrue(
            id = "route.quorum-view",
            condition = contract.showQuorumSignal,
        ) {
            buildQuorumSection(store, contract)
        }

        whenTrue(
            id = "route.workstreams-view",
            condition = contract.showWorkstreamsSignal,
        ) {
            buildWorkstreamMatrixSection(store, contract)
        }

        buildDesktopFooter()
        buildSpawnWorkstreamDialog(store, contract)
    }
}
