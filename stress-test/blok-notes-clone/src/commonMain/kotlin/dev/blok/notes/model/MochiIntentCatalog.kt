package dev.blok.notes.model

import dev.blok.spec.AutoIntentCatalogBuilder
import dev.blok.spec.AutoIntentCodec
import dev.blok.spec.IntentDescriptor

/**
 * Automatic JSON codec for every [MochiIntent] variant.
 */
internal val MochiIntentCodec: AutoIntentCodec<MochiIntent> = AutoIntentCodec(MochiIntent.serializer())

/**
 * Exhaustive, compiler/SerialDescriptor-verified intent catalog for Mochi Notes used by
 * MCP schema discovery and headless [dev.blok.spec.ChaosExplorer] fuzzing.
 */
internal fun buildMochiIntentDescriptors(): List<IntentDescriptor<MochiStore, MochiIntent>> =
    AutoIntentCatalogBuilder<MochiStore, MochiIntent>(MochiIntent.serializer())
        .provide<MochiIntent.SelectNote>("Select a visible note by ID") { store ->
            store.notes.value.map { MochiIntent.SelectNote(it.id) }
        }
        .provide<MochiIntent.ToggleNotePinned>("Toggle pin state for an active note") { store ->
            store.notes.value.filterNot { it.trashed }.map { MochiIntent.ToggleNotePinned(it.id) }
        }
        .provide<MochiIntent.ToggleNoteFavorite>("Toggle favorite state for an active note") { store ->
            store.notes.value.filterNot { it.trashed }.map { MochiIntent.ToggleNoteFavorite(it.id) }
        }
        .provide<MochiIntent.ToggleTagFilter>("Toggle sidebar tag filter") { store ->
            val tags = store.sidebarTags.value.map { it.tag }
            if (tags.isEmpty()) emptyList() else tags.take(3).map { MochiIntent.ToggleTagFilter(it) }
        }
        .provide<MochiIntent.SetSearchQuery>("Set note list search query") { _ ->
            listOf(
                MochiIntent.SetSearchQuery(""),
                MochiIntent.SetSearchQuery("mochi"),
                MochiIntent.SetSearchQuery("design"),
            )
        }
        .provide<MochiIntent.UpdateSelectedTitle>("Update active note title") { _ ->
            listOf(
                MochiIntent.UpdateSelectedTitle("Updated Mochi Note"),
                MochiIntent.UpdateSelectedTitle("Strawberry Tea Recipe"),
            )
        }
        .provide<MochiIntent.UpdateSelectedBody>("Update active note body") { _ ->
            listOf(
                MochiIntent.UpdateSelectedBody("Warm cream notes updated during chaos verification."),
            )
        }
        .provide<MochiIntent.UpdateChecklistDraft>("Update checklist draft text") { _ ->
            listOf(
                MochiIntent.UpdateChecklistDraft(""),
                MochiIntent.UpdateChecklistDraft("Steep roasted hojicha"),
            )
        }
        .provide<MochiIntent.ToggleChecklistItem>("Toggle checklist item completion") { store ->
            val selected = store.selectedNote.value ?: return@provide emptyList()
            selected.checklist.map { item -> MochiIntent.ToggleChecklistItem(item.id, !item.done) }
        }
        .provide<MochiIntent.RemoveChecklistItem>("Remove checklist item from active note") { store ->
            val selected = store.selectedNote.value ?: return@provide emptyList()
            selected.checklist.take(1).map { item -> MochiIntent.RemoveChecklistItem(item.id) }
        }
        .provide<MochiIntent.UpdateTagDraft>("Update tag draft input") { _ ->
            listOf(
                MochiIntent.UpdateTagDraft(""),
                MochiIntent.UpdateTagDraft("#cozy-study"),
            )
        }
        .provide<MochiIntent.RemoveTag>("Remove a tag from active note") { store ->
            val selected = store.selectedNote.value ?: return@provide emptyList()
            selected.tags.take(1).map { tag -> MochiIntent.RemoveTag(tag) }
        }
        .buildAndVerifyComplete()
