# Blok Documentation

Welcome to the **`Blok`** documentation — a practical guide to building stateful, invariant-verified, browser-first Kotlin web applications designed for professional software engineers collaborating with coding agents.

## Documentation Map

```text
docs/
├── README.md                                  ← You are here
├── getting-started.md                         ← Build & run your first Blok app in 10 minutes
├── concepts.md                                ← Mental models: Chronicle, SimulatedGuard, Phantom Topology, OKLCH, Chaos, Cortex
├── glossary.md                                ← A–Z reference of Blok terminology and core types
└── cookbooks/
    ├── invariant-driven-ui.md                 ← Replace manual `disabled = ...` booleans with SimulatedGuard
    ├── forms-dialogs-and-popovers.md          ← Accessible forms, native `<dialog closedby="any">`, and `[popover]`
    ├── keyed-lists-and-sorting.md             ← Subgrid cards, search/filter, and atomic `Element.moveBefore()`
    ├── testing-and-chaos-verification.md      ← Embedded scenarios, SemanticAuditor, and 100-timeline ChaosExplorer
    └── agent-cortex-protocol.md               ← Inspect, explain, speculatively fork, and drive live browser tabs
```

## Recommended Reading Path

1. **New to Blok?** Start with [Getting Started](getting-started.md) to run the showcase and build a minimal quota allocator `Blok` from scratch.
2. **Want the mental model?** Read [Introduction to Concepts](concepts.md) (and keep the [Glossary](glossary.md) handy).
3. **Solving a specific UI or verification task?** Jump straight into the [Cookbooks](cookbooks/invariant-driven-ui.md).
4. **Want low-level architecture diagrams?** See [ARCHITECTURE.md](../ARCHITECTURE.md) at the repository root.
