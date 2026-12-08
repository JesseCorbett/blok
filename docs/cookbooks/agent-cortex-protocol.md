# Cookbook: Using the Live `AgentCortex` Protocol

**Problem:** Coding agents debugging a live browser app normally have to parse messy HTML, guess CSS selectors, and mutate live UI state just to see what happens next.

**Solution:** Use `window.__BLOK_AGENT__`, the in-browser `AgentCortexHud`, and the Ktor `/agent/*` HTTP endpoints bridged over `/agent/ws`.

---

## 1. In Browser DevTools Console (`window.__BLOK_AGENT__`)

When any Blok app mounts with `WindowAgentBridge`, `window.__BLOK_AGENT__` is immediately available:

```js
// Inspect full Semantic Twin, cells, invariants, and A11y/OKLCH audit
window.__BLOK_AGENT__.snapshot()

// Ask WHY "Promote to Production" is currently disabled
window.__BLOK_AGENT__.explain("action.promote-production")

// Simulate clicking an action node by its semantic ID
window.__BLOK_AGENT__.clickNode("action.promote-canary")

// Time-travel backward or forward to any revision
window.__BLOK_AGENT__.timeTravel(0)

// Open or close the Agent Cortex HUD drawer programmatically
window.__BLOK_AGENT__.toggleHud()
```

---

## 2. From a Terminal / Coding Agent via Ktor Control Plane

Start the server (`./gradlew :blok-showcase:runServer`) and open `http://localhost:8080` in a browser tab. All `/agent/*` requests automatically proxy over WebSocket (`/agent/ws`) to the live browser tab (and fall back cleanly to the JVM headless twin when no tab is connected):

### Check Connection & Health
```bash
curl -s http://localhost:8080/api/health
```

### Snapshot Live Browser State (`source: "browser-live"`)
```bash
curl -s http://localhost:8080/agent/snapshot | jq '{source, revision, themeMode, auditPassed: .audit.passed}'
```

### Trace Backward Causal Provenance (`explain`)
```bash
curl -s http://localhost:8080/agent/explain/action.promote-production
```

### Dispatch a Typed Intent to the Live Browser Tab
```bash
curl -s -X POST http://localhost:8080/agent/dispatch \
  -H 'Content-Type: application/json' \
  -d '{
    "intentName": "PromoteEnvironment",
    "payloadJson": "{\"type\":\"dev.blok.showcase.AegisIntent.PromoteEnvironment\",\"target\":\"Canary\"}"
  }'
```

### Speculatively Simulate Intents Without Mutating Live State
Forks the live browser's MVCC state in memory, executes a multi-step intent sequence, diffs which UI actions unlock or block, and discards the fork with zero DOM mutations:

```bash
curl -s -X POST http://localhost:8080/agent/simulate \
  -H 'Content-Type: application/json' \
  -d '{
    "intents": [
      {"intentName":"ToggleSafetyGate","payloadJson":"{\"type\":\"dev.blok.showcase.AegisIntent.ToggleSafetyGate\",\"gate\":\"SpecFuzzer\"}"},
      {"intentName":"ToggleSafetyGate","payloadJson":"{\"type\":\"dev.blok.showcase.AegisIntent.ToggleSafetyGate\",\"gate\":\"CanarySlo\"}"},
      {"intentName":"CompleteVerification","payloadJson":"{\"type\":\"dev.blok.showcase.AegisIntent.CompleteVerification\",\"taskId\":\"ws-oklch\"}"},
      {"intentName":"CompleteVerification","payloadJson":"{\"type\":\"dev.blok.showcase.AegisIntent.CompleteVerification\",\"taskId\":\"ws-subgrid\"}"}
    ]
  }'
```

### Time-Travel & On-Demand Chaos Fuzzing
```bash
# Jump live browser back to revision 0
curl -s -X POST http://localhost:8080/agent/time-travel \
  -H 'Content-Type: application/json' \
  -d '{"revision": 0}'

# Run 60-timeline / 1,200-step ChaosExplorer inside the live browser
curl -s -X POST http://localhost:8080/agent/chaos \
  -H 'Content-Type: application/json' \
  -d '{"timelines": 60, "stepsPerTimeline": 20, "seed": 42}'
```
