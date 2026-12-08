# Cookbook: Keyed Lists, Filtering, and Atomic Sorting

**Problem:** Re-rendering a filtered or sorted list with Virtual DOM or `innerHTML` destroys child DOM elements—resetting focus, scroll position, and CSS animations. Furthermore, repeating `"Dispatch"` buttons across N cards breaks screen-reader navigation because every button sounds identical.

**Solution:** Project a sorted `Computed<List<T>>` into `keyedEach(...)` + `subgridCard(...)` with disambiguated `accessibleName`s.

---

## 1. Build a Reactive Filter + Sort Projection

Keep filter/sort parameters in `Cell`s and derive the ordered list in a `Computed`:

```kotlin
val visibleWorkstreams = chronicle.computed("fleet.visibleWorkstreams") {
    val q = searchQuery.value.trim().lowercase()
    val filtered = tasks.value.filter { task ->
        q.isEmpty() || task.title.lowercase().contains(q) || task.moduleName.lowercase().contains(q)
    }
    when (sortOrder.value) {
        WorkstreamSort.PriorityOrder -> filtered.sortedWith(compareBy<AgentWorkstream> { it.priority.rank }.thenBy { it.id })
        WorkstreamSort.TokenCostDesc -> filtered.sortedWith(compareByDescending<AgentWorkstream> { it.tokenCost }.thenBy { it.id })
        WorkstreamSort.LifecycleStage -> filtered.sortedWith(compareBy<AgentWorkstream> { it.status.ordinal }.thenBy { it.priority.rank })
    }
}
```

## 2. Wire `<search>` Controls + `keyedEach`

Wrap search and segmented filter/sort controls in `searchRegion(...)` (which emits a semantic `<search>` landmark), then pass `visibleWorkstreams` to `keyedEach`:

```kotlin
searchRegion("search.workstreams") {
    textField(
        id = "field.search-workstreams",
        label = "Search workstreams",
        value = store.searchQuery,
        isSearch = true,
        onInput = { AegisIntent.SetSearchQuery(it) },
    )
    segmentedChoice(
        id = "choice.sort-order",
        groupLabel = "Sort workstreams",
        selected = store.sortOrder,
        options = listOf(
            SegmentedOption(WorkstreamSort.PriorityOrder, "By Priority", "Sort By Priority"),
            SegmentedOption(WorkstreamSort.TokenCostDesc, "By Token Cost", "Sort By Token Cost"),
            SegmentedOption(WorkstreamSort.LifecycleStage, "By Stage", "Sort By Stage"),
        ),
        onSelect = { AegisIntent.SetSortOrder(it) },
    )
}

keyedEach(
    id = "list.workstreams",
    items = store.visibleWorkstreams,
    keyOf = { it.id },
    layout = LayoutKind.AutoCardSubgrid,
    emptyMessage = "No agent workstreams match the current filter.",
) { key, itemSig ->
    // `itemSig` is a reactive Signal<AgentWorkstream> scoped to this key!
    buildWorkstreamCard(store, key, itemSig)
}
```

When `sortOrder` changes, `SurgicalDomMount` keeps existing card DOM nodes alive and repositions them via **`Element.moveBefore()`** (falling back to `insertBefore()` on browsers without `moveBefore`), preserving focus and animations.

## 3. Disambiguate Repeated Card Actions

Never give every card's button the same accessible name (`"Dispatch Agent"`). Include the item's title so `SemanticAuditor`'s `a11y.disambiguated-actions` rule passes and screen-reader users can tell controls apart:

```kotlin
actionTrigger(
    id = "action.dispatch.$key",
    label = constSignal("Dispatch Agent"),
    accessibleName = chronicle.computed("card.$key.dispAcc") {
        "Dispatch Agent for ${itemSig.value.title}"
    },
    tone = constSignal(Tone.Accent),
) { AegisIntent.DispatchWorkstream(key) }
```
