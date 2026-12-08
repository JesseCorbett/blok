# Blok Documentation

Welcome to the **`Blok`** documentation — a practical guide to building stateful, invariant-verified, full-stack Kotlin Multiplatform (`jvm` + `js` + `wasmJs`) web applications designed for professional software engineers collaborating with coding agents.

## Documentation Map

```text
docs/
├── README.md                                  ← You are here
├── getting-started.md                         ← Run the showcase (JS, Wasm, MCP) & build your first Blok
├── concepts.md                                ← Mental models: Chronicle, BlokStore, SimulatedGuard, OKLCH/APCA, Effects, SSR, MCP
├── glossary.md                                ← A–Z reference of Blok terminology and core types
└── cookbooks/
    ├── invariant-driven-ui.md                 ← Replace manual `disabled = ...` booleans with SimulatedGuard
    ├── forms-dialogs-and-popovers.md          ← Accessible forms, native `<dialog closedby="any">`, and `[popover]`
    ├── keyed-lists-and-sorting.md             ← Subgrid cards, search/filter, and atomic `Element.moveBefore()`
    ├── async-effects-and-routing.md           ← Post-commit EffectRuntime (`launchLatest`), BlokRouter, and mountSubBlok
    ├── semantic-islands-and-modifiers.md      ← Contract-verified SemanticIsland, WebIslandRenderer, and StyleModifier
    ├── ssr-mvcc-sync-and-mcp.md               ← JVM SSR HtmlRenderer + hydrate(), Dual-Mode MVCC sync, Production mode, & MCP
    ├── testing-and-chaos-verification.md      ← Scenarios, AutoIntentCatalogBuilder, APCA/TargetDensity, ChaosExplorer, AsyncChaosDriver, FlightRecorder
    └── agent-cortex-protocol.md               ← Bearer auth, multi-tab ?sessionId=..., window.__BLOK_AGENT__, HTTP /agent/*, and MCP (HTTP + stdio)
```

## Recommended Reading Path

1. **New to Blok?** Start with [Getting Started](getting-started.md) to run the showcase and build a minimal quota allocator `Blok` from scratch.
2. **Want the mental model?** Read [Introduction to Concepts](concepts.md) (and keep the [Glossary](glossary.md) handy).
3. **Solving a specific UI, async, SSR, or verification task?** Jump straight into the Cookbooks:
   - [Invariant-Driven UI (`SimulatedGuard`)](cookbooks/invariant-driven-ui.md)
   - [Forms, Native Dialogs, and Popovers](cookbooks/forms-dialogs-and-popovers.md)
   - [Keyed Lists, Filtering, and Atomic Sorting](cookbooks/keyed-lists-and-sorting.md)
   - [Async Effects, Routing, and Fractal Sub-Bloks](cookbooks/async-effects-and-routing.md)
   - [`SemanticIsland`s and Token-Governed `StyleModifier`s](cookbooks/semantic-islands-and-modifiers.md)
   - [JVM SSR Hydration, Dual-Mode MVCC Sync, Production Mode, and Native MCP](cookbooks/ssr-mvcc-sync-and-mcp.md)
   - [Scenarios, `SemanticAuditor`, `ChaosExplorer`, `AsyncChaosDriver`, and `FlightRecorder`](cookbooks/testing-and-chaos-verification.md)
   - [Using the Live `AgentCortex` Protocol](cookbooks/agent-cortex-protocol.md)
4. **Want low-level architecture diagrams?** See [ARCHITECTURE.md](../ARCHITECTURE.md) at the repository root.
