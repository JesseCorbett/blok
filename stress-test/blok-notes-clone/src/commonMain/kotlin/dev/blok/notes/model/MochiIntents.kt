package dev.blok.notes.model

import dev.blok.style.ThemeMode
import kotlinx.serialization.Serializable

/**
 * Exhaustive catalog of every state mutation accepted by Mochi Notes.
 *
 * Every interactive control across the sidebar, note list, card actions, editor,
 * delete confirmation dialog, and undo toast dispatches one of these serializable variants.
 */
@Serializable
sealed interface MochiIntent {
    // --- Sidebar navigation, filters, search, sort & layout ---

    @Serializable
    data class SelectView(val view: NoteViewFilter) : MochiIntent

    @Serializable
    data class SelectNotebook(val notebook: NotebookId) : MochiIntent

    @Serializable
    data class ToggleTagFilter(val tag: String) : MochiIntent

    @Serializable
    data object ClearTagFilter : MochiIntent

    @Serializable
    data object ResetFilters : MochiIntent

    @Serializable
    data class SetSearchQuery(val query: String) : MochiIntent

    @Serializable
    data object ClearSearch : MochiIntent

    @Serializable
    data class SetSortOrder(val sortOrder: NoteSortOrder) : MochiIntent

    @Serializable
    data class SetLayout(val layout: NoteLayout) : MochiIntent

    // --- Responsive mobile drawer & pane navigation ---

    @Serializable
    data object OpenMobileDrawer : MochiIntent

    @Serializable
    data object CloseMobileDrawer : MochiIntent

    @Serializable
    data object CloseMobileEditor : MochiIntent

    // --- Note lifecycle & selection ---

    @Serializable
    data object CreateNote : MochiIntent

    @Serializable
    data class SelectNote(val noteId: String) : MochiIntent

    @Serializable
    data class UpdateSelectedTitle(val title: String) : MochiIntent

    @Serializable
    data class UpdateSelectedBody(val body: String) : MochiIntent

    @Serializable
    data class SetSelectedNotebook(val notebook: NotebookId) : MochiIntent

    @Serializable
    data class SetSelectedColor(val color: NoteColor) : MochiIntent

    @Serializable
    data class ToggleNotePinned(val noteId: String) : MochiIntent

    @Serializable
    data class ToggleNoteFavorite(val noteId: String) : MochiIntent

    @Serializable
    data object ToggleSelectedPinned : MochiIntent

    @Serializable
    data object ToggleSelectedFavorite : MochiIntent

    @Serializable
    data object DuplicateSelectedNote : MochiIntent

    // --- Trash, restore, delete confirmation modal & toast undo ---

    @Serializable
    data object RequestDeleteSelectedNote : MochiIntent

    @Serializable
    data object RequestEmptyTrash : MochiIntent

    @Serializable
    data object CancelDeleteModal : MochiIntent

    @Serializable
    data object ConfirmDeleteModal : MochiIntent

    @Serializable
    data object RestoreSelectedNote : MochiIntent

    @Serializable
    data object TriggerToastUndo : MochiIntent

    @Serializable
    data object DismissToast : MochiIntent

    // --- Checklist CRUD inside active note ---

    @Serializable
    data class UpdateChecklistDraft(val text: String) : MochiIntent

    @Serializable
    data object AddChecklistItem : MochiIntent

    @Serializable
    data class ToggleChecklistItem(val itemId: String, val done: Boolean) : MochiIntent

    @Serializable
    data class RemoveChecklistItem(val itemId: String) : MochiIntent

    // --- Tag CRUD inside active note ---

    @Serializable
    data class UpdateTagDraft(val text: String) : MochiIntent

    @Serializable
    data object AddTag : MochiIntent

    @Serializable
    data class RemoveTag(val tag: String) : MochiIntent

    // --- Optional Blok platform theme sync ---

    @Serializable
    data class SetThemeMode(val mode: ThemeMode) : MochiIntent
}
