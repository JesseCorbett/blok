# Cookbook: `SemanticIsland`s and Token-Governed `StyleModifier`s

**Problem:** Some UI regions (such as custom SVG visualizations or interactive canvases) need direct DOM/SVG rendering, while standard containers still need spacing, elevation, density, and grid-span customization without opening the door to arbitrary CSS strings.

**Solution:** Use `semanticIsland(...)` with a contract-verified `SemanticIslandManifest` + `WebIslandRenderer`, and style containers using the closed `StyleModifier` token API.

---

## 1. Declare a Contract-Verified `SemanticIsland`

Every `semanticIsland(...)` must declare a `SemanticIslandManifest` with a non-blank ARIA `role`, reactive `accessibleName`, `KeyboardModel`, `minTargetPx`, and reactive `summaryText` so `SemanticAuditor` and SSR can reason about it without executing browser JS:

```kotlin
import dev.blok.chronicle.constSignal
import dev.blok.style.SpaceToken
import dev.blok.style.StyleModifier
import dev.blok.style.SurfaceElevation
import dev.blok.style.Tone
import dev.blok.topology.KeyboardModel
import dev.blok.topology.SemanticIslandManifest

semanticIsland(
    id = "island.token-allocation",
    manifest = SemanticIslandManifest(
        islandType = "token-allocation-chart",
        role = "region",
        accessibleName = constSignal("Cluster Token Allocation Breakdown"),
        keyboardModel = KeyboardModel.None,
        minTargetPx = 36,
        tone = constSignal(Tone.Accent),
        usedContrastPairs = listOf("inkPrimary/surface2", "tone.Accent.ink/surface"),
    ),
    props = store.chartProps,
    summaryText = store.chartSummaryText,
    modifier = StyleModifier.Empty
        .padding(SpaceToken.Md)
        .elevation(SurfaceElevation.Surface2)
        .colSpan(2),
)
```

`SemanticAuditor` enforces `a11y.island-contract` automatically:
- Interactive ARIA roles (`button`, `slider`, `tablist`, `listbox`, `grid`, `application`, `textbox`, `combobox`, `switch`, `tab`, etc.) **cannot** use `KeyboardModel.None`.
- Every island must have a non-blank `role`, non-blank `accessibleName`, and `minTargetPx >= 24`.

---

## 2. Implement & Register `WebIslandRenderer` in the Browser

In `jsMain` / `wasmJsMain`, implement `WebIslandRenderer<Props>` and pass an `IslandRegistry` into `SurgicalDomMount`:

```kotlin
import dev.blok.chronicle.Chronicle
import dev.blok.runtime.browser.IslandRegistry
import dev.blok.runtime.browser.SurgicalDomMount
import dev.blok.runtime.browser.WebIslandRenderer
import dev.blok.topology.IslandMountHandle
import dev.blok.topology.SemanticIslandNode
import org.w3c.dom.HTMLElement

val chartRenderer = WebIslandRenderer<ChartProps> { host, node, chronicle, dispatchIntent ->
    // Create custom SVG/DOM elements once inside `host`
    val svg = host.ownerDocument!!.createElementNS("http://www.w3.org/2000/svg", "svg")
    host.appendChild(svg)

    object : IslandMountHandle {
        override fun patch(readScope: dev.blok.chronicle.ReadScope) {
            val currentProps = with(readScope) { node.props.value }
            // Surgically update SVG attributes/children from `currentProps`
            svg.setAttribute("aria-label", with(readScope) { node.summaryText.value })
        }

        override fun dispose() {
            host.innerHTML = ""
        }
    }
}

val islands = IslandRegistry.Empty.withRenderer("token-allocation-chart", chartRenderer)
val mount = SurgicalDomMount(session, host, islands = islands)
```

`SurgicalDomMount` wraps `handle.patch(this)` inside a `Chronicle.subscribeBinding(...)` scope, so the island re-patches **only** when the signals read inside `patch(readScope)` change—and falls back to rendering `summaryText` during JVM SSR (`HtmlRenderer`) or when no renderer is registered.

---

## 3. Compose Layout & Surfaces with `StyleModifier`

`StyleModifier` exposes only constrained design tokens (`SpaceToken`, `SurfaceElevation`, `TargetDensity`, positive `colSpan`, and non-blank `containerName`)—never raw CSS strings:

```kotlin
val cardHeaderMod = StyleModifier.Empty
    .padding(SpaceToken.Lg)
    .gap(SpaceToken.Sm)
    .elevation(SurfaceElevation.Surface1)
    .density(TargetDensity.Standard)

val featuredPanelMod = cardHeaderMod then StyleModifier.Empty
    .elevation(SurfaceElevation.Elevated)
    .colSpan(2)
    .container("telemetry-pane")
```

Attach modifiers directly to `section`, `stack`, `row`, `splitGrid`, `panel`, `searchRegion`, `subgridCard`, or `semanticIsland`:

```kotlin
panel("panel.telemetry", modifier = featuredPanelMod) {
    // Renders with data-blok-elev="elevated", data-blok-col-span="2",
    // data-blok-density="standard", --blok-pad, --blok-gap, and container-name
}
```

`CssSynthesizer` generates the matching rules inside `@layer blok.layout`, ensuring every modifier stays consistent with your OKLCH theme tokens and WCAG `>= 24px` target-size floor.
