package dev.blok.showcase.projections.markup

import dev.blok.BlokInternal
import dev.blok.chronicle.NodeId
import dev.blok.components.BadgeTone
import dev.blok.components.statusBadge
import dev.blok.markup.blokMarkup
import dev.blok.primitives.TextEmphasis
import dev.blok.primitives.TextTone
import dev.blok.primitives.row
import dev.blok.primitives.text
import dev.blok.showcase.contract.AegisContract
import dev.blok.showcase.model.AegisIntent
import dev.blok.showcase.state.AegisStore
import dev.blok.style.FlexAlign
import dev.blok.style.FlexJustify
import dev.blok.style.Space
import dev.blok.style.ThemeMode
import dev.blok.topology.PrimitiveElementNode
import dev.blok.topology.TopologyScope

/**
 * Experimental Option D projection for **Aegis Mission Control** compiled by `:blok-markup`
 * directly against [AegisContract].
 *
 * Demonstrates a compact, high-density ops console sharing the exact same live [dev.blok.chronicle.Chronicle]
 * state and handles as [dev.blok.contract.ProjectionId.Desktop] and [dev.blok.contract.ProjectionId.Mobile]
 * with zero state loss across projection swaps.
 */
@OptIn(BlokInternal::class)
internal fun TopologyScope.buildAegisMarkupProjection(
    store: AegisStore,
    contract: AegisContract,
) {
    row(id = "markup.header.row", gap = Space.Sm, align = FlexAlign.Center, justify = FlexJustify.Between, tag = "header") {
        statusBadge(
            id = "markup.badge.mode",
            label = "OPTION D • :blok-markup OPS CONSOLE",
            tone = BadgeTone.Info,
        )
        addNode(
            PrimitiveElementNode(
                id = NodeId("markup.action.toggle-theme"),
                tag = "button",
                classes = listOf("blok-prim-button", "blok-prim-button-secondary"),
                staticAttrs = mapOf("type" to "button"),
                text = store.chronicle.computed("markup.themeBtn") {
                    if (store.themeMode.value == ThemeMode.Dark) "Light Theme" else "Dark Theme"
                },
                accessibleLabel = "Toggle markup theme mode",
                interactive = true,
                onClick = { AegisIntent.ToggleTheme },
                surfaceContext = surfaceContext,
            ),
        )
    }

    run {
        val opsTemplate = """
            <blok-column gap="md">
              <blok-surface tone="elevated" padding="md">
                <section aria-label="Ops Telemetry Ribbon">
                  <blok-column gap="sm">
                    <blok-row gap="md">
                      <blok-text bind="aegis.status-readout" tone="accent" />
                      <blok-text bind="aegis.active-workstreams-readout" tone="primary" />
                    </blok-row>
                    <p>Cluster Allocation: <strong>{{aegis.budget-readout}}</strong> • Audit: <code>{{aegis.scan-status-readout}}</code></p>
                    <blok-choice bind="aegis.nav-route" label="Console Route" />
                  </blok-column>
                </section>
              </blok-surface>

              <blok-if bind="aegis.show-quorum">
                <blok-surface tone="surface" padding="md">
                  <section aria-label="Quorum Controls and Policy">
                    <blok-column gap="sm">
                      <h2>Quorum &amp; Rollback Console</h2>
                      <blok-grid columns="2" gap="md">
                        <blok-surface tone="surface2" padding="sm">
                          <blok-column gap="sm">
                            <blok-text tone="primary">Token &amp; Scan Controls</blok-text>
                            <blok-text bind="aegis.budget-readout" tone="accent" />
                            <blok-text bind="aegis.scan-status-readout" tone="muted" />
                            <blok-field bind="aegis.rollback-threshold" label="Auto-Rollback Threshold (%)" />
                          </blok-column>
                        </blok-surface>
                        <blok-surface tone="surface2" padding="sm">
                          <blok-column gap="sm">
                            <blok-text tone="primary">Release Dispatch</blok-text>
                            <blok-row gap="sm">
                              <blok-action bind="aegis.run-async-scan" variant="primary">Run Async Scan</blok-action>
                              <blok-action bind="aegis.approve-release" variant="secondary">Approve Canary Release</blok-action>
                              <blok-action bind="aegis.reset-incident" variant="danger">Rollback to Staging</blok-action>
                            </blok-row>
                          </blok-column>
                        </blok-surface>
                      </blok-grid>
                    </blok-column>
                  </section>
                </blok-surface>
              </blok-if>

              <blok-if bind="aegis.show-workstreams">
                <blok-surface tone="surface" padding="md">
                  <section aria-label="Workstream Ops Feed">
                    <blok-column gap="sm">
                      <h2>Agent Workstream Ops Feed</h2>
                      <blok-field bind="aegis.search-query" label="Search Workstreams" placeholder="Filter by title, module, or agent..." />
                      <blok-keyed bind="aegis.workstreams-list" empty="No workstreams match the current filter.">
                        <blok-surface tone="surface2" padding="sm">
                          <article>
                            <blok-row gap="md">
                              <blok-column gap="xs">
                                <blok-text bind="ws.title" tone="primary" />
                                <blok-text bind="ws.meta" tone="muted" />
                              </blok-column>
                              <blok-action bind="ws.advance" variant="secondary">Advance Stage</blok-action>
                            </blok-row>
                          </article>
                        </blok-surface>
                      </blok-keyed>
                    </blok-column>
                  </section>
                </blok-surface>
              </blok-if>
            </blok-column>
        """.trimIndent()

        blokMarkup(
            id = "aegis.markup.console",
            contract = contract,
            template = opsTemplate,
        )
    }

    row(id = "markup.footer.row", gap = Space.Sm, tag = "footer") {
        text(
            id = "markup.footer.note",
            content = "Option D :blok-markup Projection • Shared AegisContract & MVCC Chronicle",
            tone = TextTone.Secondary,
            emphasis = TextEmphasis.Code,
        )
    }
}
