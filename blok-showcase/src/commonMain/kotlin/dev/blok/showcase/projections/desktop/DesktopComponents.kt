package dev.blok.showcase.projections.desktop

import dev.blok.BlokInternal
import dev.blok.chronicle.NodeId
import dev.blok.chronicle.Signal
import dev.blok.chronicle.constSignal
import dev.blok.components.BadgeTone
import dev.blok.components.statusBadge
import dev.blok.primitives.ButtonVariant
import dev.blok.primitives.TextEmphasis
import dev.blok.primitives.TextTone
import dev.blok.primitives.choiceGroup
import dev.blok.primitives.row
import dev.blok.primitives.surface
import dev.blok.primitives.text
import dev.blok.showcase.contract.AegisContract
import dev.blok.showcase.model.AegisIntent
import dev.blok.showcase.model.ReleaseEnvironment
import dev.blok.showcase.state.AegisStore
import dev.blok.style.FlexAlign
import dev.blok.style.FlexJustify
import dev.blok.style.Radii
import dev.blok.style.Space
import dev.blok.style.SurfaceTone
import dev.blok.style.ThemeMode
import dev.blok.topology.PrimitiveElementNode
import dev.blok.topology.TopologyScope

/**
 * Emits a `SimulatedGuard`-wired `<button>` whose `aria-disabled` state and causal failure
 * explanation are automatically derived from [dev.blok.showcase.state.registerAegisInvariants].
 */
@OptIn(BlokInternal::class)
internal fun TopologyScope.guardedButton(
    id: String,
    label: Signal<String>,
    accessibleLabel: Signal<String>? = null,
    variant: ButtonVariant = ButtonVariant.Secondary,
    guarded: Boolean = true,
    onClick: () -> AegisIntent,
) {
    val styles = linkedMapOf(
        "min-block-size" to "var(--blok-target-min, 36px)",
        "min-inline-size" to "var(--blok-target-min, 36px)",
    )
    when (variant) {
        ButtonVariant.Primary -> {
            styles["background"] = "var(--blok-tone-accent-surface)"
            styles["color"] = "var(--blok-tone-accent-ink)"
            styles["border-color"] = "var(--blok-tone-accent-border)"
        }
        ButtonVariant.Secondary -> {
            styles["background"] = "var(--blok-surface-bg, var(--blok-surface-1))"
            styles["color"] = "var(--blok-surface-fg, var(--blok-ink-primary))"
            styles["border-color"] = "var(--blok-border-strong)"
        }
        ButtonVariant.Danger -> {
            styles["background"] = "var(--blok-tone-danger-surface)"
            styles["color"] = "var(--blok-tone-danger-ink)"
            styles["border-color"] = "var(--blok-tone-danger-border)"
        }
        ButtonVariant.Ghost -> {
            styles["background"] = "transparent"
            styles["color"] = "var(--blok-surface-fg, var(--blok-ink-primary))"
            styles["border-color"] = "transparent"
        }
    }
    val dynAttrs = linkedMapOf<String, Signal<String?>>()
    accessibleLabel?.let { dynAttrs["aria-label"] = it }

    addNode(
        PrimitiveElementNode(
            id = NodeId(id),
            tag = "button",
            classes = listOf("blok-prim-button", "blok-prim-button-${variant.name.lowercase()}"),
            staticAttrs = mapOf("type" to "button", "data-variant" to variant.name.lowercase()),
            dynamicAttrs = dynAttrs,
            inlineStyles = styles,
            text = label,
            guard = if (guarded) guardFor(id, onClick) else null,
            onClick = onClick,
            surfaceContext = surfaceContext,
            interactive = true,
        ),
    )
}

/** Top bar with framework status pills, Handle-First route switcher, OKLCH theme toggle, and modal trigger. */
internal fun TopologyScope.buildDesktopHeader(
    store: AegisStore,
    contract: AegisContract,
) {
    val chronicle = store.chronicle
    surface(
        id = "landmark.header",
        tone = SurfaceTone.Surface1,
        padding = Space.Md,
        radius = Radii.Md,
        tag = "header",
        ariaLabel = "Mission Control Header",
    ) {
        row(id = "header.row", gap = Space.Md, align = FlexAlign.Center, justify = FlexJustify.Between) {
            row(id = "header.brand", gap = Space.Sm, align = FlexAlign.Center) {
                statusBadge(
                    id = "badge.framework",
                    label = "BLOK • MULTI-PROJECTION MVCC",
                    tone = BadgeTone.Info,
                )
                statusBadge(
                    id = "badge.active-env",
                    label = chronicle.computed("ui.envBadge") { "ENV: ${store.environment.value.name.uppercase()}" },
                    tone = when (store.environment.currentUntracked()) {
                        ReleaseEnvironment.Staging -> BadgeTone.Neutral
                        ReleaseEnvironment.Canary -> BadgeTone.Warning
                        ReleaseEnvironment.Production -> BadgeTone.Success
                    },
                )
                choiceGroup(
                    id = "nav.routes",
                    handle = contract.navRoute,
                    label = "Mission Control Views",
                )
            }
            row(id = "header.controls", gap = Space.Sm, align = FlexAlign.Center) {
                guardedButton(
                    id = "action.toggle-theme",
                    label = chronicle.computed("ui.themeBtn") {
                        if (store.themeMode.value == ThemeMode.Dark) "Switch to Light OKLCH" else "Switch to Dark OKLCH"
                    },
                    accessibleLabel = chronicle.computed("ui.themeBtnAcc") {
                        if (store.themeMode.value == ThemeMode.Dark) "Switch to Light OKLCH theme" else "Switch to Dark OKLCH theme"
                    },
                    variant = ButtonVariant.Secondary,
                    guarded = false,
                ) { AegisIntent.ToggleTheme }

                guardedButton(
                    id = "action.open-spawn-modal",
                    label = constSignal("Spawn Workstream"),
                    accessibleLabel = constSignal("Spawn Workstream modal"),
                    variant = ButtonVariant.Primary,
                    guarded = false,
                ) { AegisIntent.OpenSpawnModal }
            }
        }
    }
}

/** Footer landmark summarizing the active framework & agent control plane endpoints. */
internal fun TopologyScope.buildDesktopFooter() {
    row(id = "landmark.footer", gap = Space.Md, align = FlexAlign.Center, justify = FlexJustify.Between, tag = "footer") {
        text(
            id = "footer.credit",
            content = "Blok Experimental Kotlin Web Framework • Handle-First Contract + Multi-Projection Chronicle + OKLCH",
            tone = TextTone.Secondary,
        )
        text(
            id = "footer.protocol",
            content = "Agent Protocol: window.__BLOK_AGENT__, /agent/snapshot & POST /mcp",
            tone = TextTone.Secondary,
            emphasis = TextEmphasis.Code,
        )
    }
}
