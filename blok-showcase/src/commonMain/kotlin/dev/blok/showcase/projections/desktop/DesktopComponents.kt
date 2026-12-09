package dev.blok.showcase.projections.desktop

import dev.blok.chronicle.asSignal
import dev.blok.chronicle.constSignal
import dev.blok.chronicle.map
import dev.blok.components.BadgeTone
import dev.blok.components.statusBadge
import dev.blok.primitives.ButtonVariant
import dev.blok.primitives.TextEmphasis
import dev.blok.primitives.TextTone
import dev.blok.primitives.button
import dev.blok.primitives.choiceGroup
import dev.blok.primitives.row
import dev.blok.primitives.surface
import dev.blok.primitives.text
import dev.blok.showcase.contract.AegisContract
import dev.blok.showcase.model.ReleaseEnvironment
import dev.blok.showcase.state.AegisStore
import dev.blok.style.FlexAlign
import dev.blok.style.FlexJustify
import dev.blok.style.Radii
import dev.blok.style.Space
import dev.blok.style.SurfaceTone
import dev.blok.style.ThemeMode
import dev.blok.topology.TopologyScope

/** Top bar with framework status pills, Handle-First route switcher, OKLCH theme toggle, and modal trigger. */
internal fun TopologyScope.buildDesktopHeader(
    store: AegisStore,
    contract: AegisContract,
) {
    val chronicle = store.chronicle
    surface(
        id = "landmark.header",
        tone = SurfaceTone.Surface1.asSignal,
        padding = Space.Md,
        radius = Radii.Md,
        tag = "header",
        ariaLabel = "Mission Control Header".asSignal,
    ) {
        row(id = "header.row", gap = Space.Md, align = FlexAlign.Center, justify = FlexJustify.Between) {
            row(id = "header.brand", gap = Space.Sm, align = FlexAlign.Center) {
                statusBadge(
                    id = "badge.framework",
                    label = "BLOK • MULTI-PROJECTION MVCC".asSignal,
                    tone = BadgeTone.Info.asSignal,
                )
                statusBadge(
                    id = "badge.active-env",
                    label = chronicle.computed("ui.envBadge") { "ENV: ${store.environment.value.name.uppercase()}" },
                    tone = store.environment.map { env ->
                        when (env) {
                            ReleaseEnvironment.Staging -> BadgeTone.Neutral
                            ReleaseEnvironment.Canary -> BadgeTone.Warning
                            ReleaseEnvironment.Production -> BadgeTone.Success
                        }
                    },
                )
                choiceGroup(
                    id = "nav.routes",
                    handle = contract.navRoute,
                    label = "Mission Control Views".asSignal,
                )
            }
            row(id = "header.controls", gap = Space.Sm, align = FlexAlign.Center) {
                button(
                    id = "action.toggle-theme",
                    handle = contract.toggleTheme,
                    label = chronicle.computed("ui.themeBtn") {
                        if (store.themeMode.value == ThemeMode.Dark) "Switch to Light OKLCH" else "Switch to Dark OKLCH"
                    },
                    accessibleLabel = chronicle.computed("ui.themeBtnAcc") {
                        if (store.themeMode.value == ThemeMode.Dark) "Switch to Light OKLCH theme" else "Switch to Dark OKLCH theme"
                    },
                    variant = ButtonVariant.Secondary.asSignal,
                )

                button(
                    id = "action.open-spawn-modal",
                    handle = contract.openSpawnModal,
                    label = "Spawn Workstream".asSignal,
                    accessibleLabel = constSignal("Spawn Workstream modal"),
                    variant = ButtonVariant.Primary.asSignal,
                )
            }
        }
    }
}

/** Footer landmark summarizing the active framework & agent control plane endpoints. */
internal fun TopologyScope.buildDesktopFooter() {
    row(id = "landmark.footer", gap = Space.Md, align = FlexAlign.Center, justify = FlexJustify.Between, tag = "footer") {
        text(
            id = "footer.credit",
            content = "Blok Experimental Kotlin Web Framework • Handle-First Contract + Multi-Projection Chronicle + OKLCH".asSignal,
            tone = TextTone.Secondary,
        )
        text(
            id = "footer.protocol",
            content = "Agent Protocol: window.__BLOK_AGENT__, /agent/snapshot & POST /mcp".asSignal,
            tone = TextTone.Secondary,
            emphasis = TextEmphasis.Code,
        )
    }
}
