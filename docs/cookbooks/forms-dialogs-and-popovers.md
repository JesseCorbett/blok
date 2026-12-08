# Cookbook: Forms, Native Dialogs, and Popovers

**Problem:** Modal dialogs, popovers, and form inputs often break keyboard focus trapping, light-dismiss, screen-reader labeling, or WCAG 2.5.3 Label-in-Name rules.

**Solution:** Use Blok's semantic overlay and form primitives, which emit modern native HTML elements (`<dialog closedby="any">`, `[popover="auto"]`, Invoker Commands, `<label for>`, and hints above inputs) with feature-detected browser fallbacks.

---

## 1. Native Modal Dialogs (`modalDialog` + `dialogInvoker`)

Declare a `dialogInvoker` inside any `FlowScope` (for example in the header) and its matching `modalDialog` on `DocumentBuilder`:

```kotlin
// Invoker button in header:
dialogInvoker(
    id = "action.open-spawn-modal",
    label = "Spawn Workstream",
    accessibleName = "Spawn Workstream modal",
    targetDialogId = "dialog.spawn-workstream",
    command = DialogCommand.ShowModal,
    tone = Tone.Accent,
    onInvokeIntent = { AegisIntent.OpenSpawnModal },
)

// Native <dialog closedby="any"> on DocumentBuilder:
modalDialog(
    id = "dialog.spawn-workstream",
    title = constSignal("Spawn New Agent Workstream"),
    openWhen = store.createDialogOpen,
    onDismissIntent = { AegisIntent.CloseSpawnModal },
) {
    // Dialog content opens at H2 with its own independent window context
}
```

### Important WCAG 2.5.3 Rule (Label in Name)
Notice that `label = "Spawn Workstream"` is a substring of `accessibleName = "Spawn Workstream modal"`. If you wrote `label = "+ Spawn Workstream"` without `+` in `accessibleName`, `SemanticAuditor` will immediately reject it under `a11y.label-in-name` so voice-control users can still activate the button by speaking its visible label.

---

## 2. Accessible Form Controls & Live Pre-Flight

Inside `modalDialog`, combine `textField`, `rangeField`, `segmentedChoice`, a live `Computed` pre-flight preview, and a `SimulatedGuard`-protected submit trigger:

```kotlin
textField(
    id = "field.draft-title",
    label = "Workstream Title",
    value = store.draftTitle,
    autocomplete = AutocompleteToken.Off,
    hint = "Describe the semantic feature or invariant (minimum 4 characters).",
    placeholder = "e.g. Zero-Copy Binary Wire Codec",
    error = store.draftTitleError,
    required = true,
    onInput = { AegisIntent.UpdateDraftTitle(it) },
)

rangeField(
    id = "field.draft-tokens",
    label = "Token Allocation Budget",
    value = store.draftTokens,
    min = 8_000,
    max = 40_000,
    step = 2_000,
    hint = "Tokens reserved once the agent is dispatched.",
    onChange = { AegisIntent.UpdateDraftTokens(it) },
)

actionTrigger(
    id = "action.submit-workstream",
    label = "Create Queued Workstream",
    accessibleName = "Create Queued Workstream",
    tone = Tone.Success,
) { AegisIntent.SubmitNewWorkstream }
```

`SurgicalDomMount` automatically:
- Connects `<label for="input-...">` to `<input id="input-...">`.
- Renders hints *above* the `<input>` so browser autofill popovers never cover help text, and links them via `aria-describedby`.
- Sets `aria-invalid="true"` and appends the error element ID to `aria-describedby` whenever `error` is non-null.

---

## 3. Lightweight Popovers (`inlinePopover`)

For non-modal contextual inspection (like workstream spec details on a card), use `inlinePopover`:

```kotlin
inlinePopover(
    invokerId = "action.inspect.$key",
    popoverId = "popover.inspect.$key",
    invokerLabel = "Spec Details",
    invokerAccessibleName = "Spec Details for ${itemSig.currentUntracked().title}",
    popoverAccessibleLabel = "Workstream specification for $key",
    tone = Tone.Cortex,
) {
    text(
        id = "pop.$key.summary",
        text = chronicle.computed("pop.$key.txt") {
            val w = itemSig.value
            "ID: ${w.id} | Agent: ${w.ownerAgent} | Cost: ${w.tokenCost} tokens"
        },
        mono = true,
    )
}
```

Blok renders `[popover="auto"]` + `commandfor`/`command="toggle-popover"` with a progressive JS fallback when `commandForElement` or `popover` is unavailable.
