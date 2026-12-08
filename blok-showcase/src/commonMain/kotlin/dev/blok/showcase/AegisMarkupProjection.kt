package dev.blok.showcase

import dev.blok.chronicle.constSignal
import dev.blok.markup.blokMarkup
import dev.blok.topology.DocumentBuilder

/**
 * Experimental Option D projection for **Aegis Mission Control** compiled by `:blok-markup`
 * directly against [AegisContract].
 *
 * Demonstrates a compact, high-density ops console sharing the exact same live [dev.blok.chronicle.Chronicle]
 * state and handles as [dev.blok.contract.ProjectionId.Desktop] and [dev.blok.contract.ProjectionId.Mobile] with zero state loss
 * across projection swaps.
 */
internal fun DocumentBuilder<AegisIntent>.buildAegisMarkupProjection(
    store: AegisStore,
    contract: AegisContract,
) {
    header {
        row("markup.header.row") {
            badge(
                id = "markup.badge.mode",
                text = constSignal("OPTION D • :blok-markup OPS CONSOLE"),
                tone = constSignal(dev.blok.style.Tone.Cortex),
            )
            actionTrigger(
                id = "markup.action.toggle-theme",
                label = store.chronicle.computed("markup.themeBtn") {
                    if (store.themeMode.value == dev.blok.style.ThemeMode.Dark) "Light Theme" else "Dark Theme"
                },
                accessibleName = store.chronicle.computed("markup.themeAcc") {
                    if (store.themeMode.value == dev.blok.style.ThemeMode.Dark) "Switch to Light Theme" else "Switch to Dark Theme"
                },
                tone = constSignal(dev.blok.style.Tone.Neutral),
                showGuardHint = false,
            ) { AegisIntent.ToggleTheme }
        }
    }

    main(
        id = "markup.main",
        title = constSignal("Aegis Ops Console (Markup Projection)"),
        subtitle = constSignal("Declarative <blok-*> template compiled against AegisContract with zero VDOM and zero state loss."),
    ) {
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

    footer {
        row("markup.footer.row") {
            text(
                id = "markup.footer.note",
                literal = "Option D :blok-markup Projection • Shared AegisContract & MVCC Chronicle",
                subtle = true,
                mono = true,
            )
        }
    }
}
