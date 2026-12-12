package dev.blok.notes.model

import dev.blok.chronicle.Signal
import dev.blok.chronicle.map
import dev.blok.contract.ActionHandle
import dev.blok.contract.BlokContract
import dev.blok.contract.BooleanFieldHandle
import dev.blok.contract.ChoiceHandle
import dev.blok.contract.ChoiceHandleOption
import dev.blok.contract.ListHandle
import dev.blok.contract.OverlayHandle
import dev.blok.contract.ReadoutHandle
import dev.blok.contract.TextFieldHandle

/**
 * Nested per-tag contract inside the sidebar tag filter list.
 */
class SidebarTagItemContract(
    val tagKey: String,
) : BlokContract() {
    val toggleFilter: ActionHandle<MochiIntent.ToggleTagFilter> = action(
        id = "sidebar-tag.$tagKey.toggle",
        description = "Toggle sidebar filter for tag #$tagKey",
    ) {
        MochiIntent.ToggleTagFilter(tagKey)
    }
}

/**
 * Nested per-note contract for cards inside Pinned and Other/Trash note lists.
 */
class NoteCardContract(
    val noteId: String,
    val note: Signal<MochiNote>,
) : BlokContract() {
    private val editable: Signal<Boolean> = note.map { !it.trashed }

    val selectNote: ActionHandle<MochiIntent.SelectNote> = action(
        id = "note.$noteId.select",
        description = "Select note $noteId for viewing or editing",
    ) {
        MochiIntent.SelectNote(noteId)
    }

    val togglePin: ActionHandle<MochiIntent.ToggleNotePinned> = action(
        id = "note.$noteId.pin",
        additionalEnabled = editable,
        description = "Pin or unpin note $noteId",
    ) {
        MochiIntent.ToggleNotePinned(noteId)
    }

    val toggleFavorite: ActionHandle<MochiIntent.ToggleNoteFavorite> = action(
        id = "note.$noteId.favorite",
        additionalEnabled = editable,
        description = "Mark or unmark note $noteId as favorite",
    ) {
        MochiIntent.ToggleNoteFavorite(noteId)
    }
}

/**
 * Nested per-item contract for checklist rows inside the active note editor.
 */
class ChecklistItemContract(
    val itemId: String,
    val item: Signal<ChecklistItem>,
    editable: Signal<Boolean>,
) : BlokContract() {
    val toggleDone: BooleanFieldHandle<MochiIntent.ToggleChecklistItem> = booleanField(
        id = "checklist.$itemId.done",
        checked = item.map { it.done },
        enabled = editable,
        description = "Toggle completion for checklist item $itemId",
    ) { checked ->
        MochiIntent.ToggleChecklistItem(itemId, checked)
    }

    val remove: ActionHandle<MochiIntent.RemoveChecklistItem> = action(
        id = "checklist.$itemId.remove",
        additionalEnabled = editable,
        description = "Remove checklist item $itemId",
    ) {
        MochiIntent.RemoveChecklistItem(itemId)
    }
}

/**
 * Nested per-tag contract for removable `#tag` chips inside the active note editor.
 */
class EditorTagItemContract(
    val tagKey: String,
    editable: Signal<Boolean>,
) : BlokContract() {
    val remove: ActionHandle<MochiIntent.RemoveTag> = action(
        id = "editor-tag.$tagKey.remove",
        additionalEnabled = editable,
        description = "Remove tag #$tagKey from selected note",
    ) {
        MochiIntent.RemoveTag(tagKey)
    }
}

/**
 * Typed bijective behavioral contract for Mochi Notes.
 *
 * Every interactive control across the sidebar, note list, card actions, editor, delete modal,
 * and undo toast binds one handle from this contract so [dev.blok.spec.SemanticAuditor] enforces
 * 1:1 parity between declared domain capabilities and rendered interactive controls.
 */
class MochiContract(store: MochiStore) : BlokContract() {

    // --- Shared "+ New Note" CTA (bound across sidebar, mobile bar, list empty state, editor empty state) ---
    // Note: Wave 1 adds allowMultipleBindings = true on ActionHandle so this single shared CTA
    // passes SemanticAuditor across all 4 UI placements cleanly.
    val createNote: ActionHandle<MochiIntent.CreateNote> = action(
        id = "notes.create",
        allowMultipleBindings = true,
        description = "Create a new pastel note",
    ) {
        MochiIntent.CreateNote
    }

    // --- Sidebar navigation & responsive drawer ---

    val selectViewAll: ActionHandle<MochiIntent.SelectView> = action(
        id = "sidebar.view.all",
        description = "Show all active notes",
    ) { MochiIntent.SelectView(NoteViewFilter.All) }

    val selectViewPinned: ActionHandle<MochiIntent.SelectView> = action(
        id = "sidebar.view.pinned",
        description = "Show pinned active notes",
    ) { MochiIntent.SelectView(NoteViewFilter.Pinned) }

    val selectViewFavorites: ActionHandle<MochiIntent.SelectView> = action(
        id = "sidebar.view.favorites",
        description = "Show favorite active notes",
    ) { MochiIntent.SelectView(NoteViewFilter.Favorites) }

    val selectViewTrash: ActionHandle<MochiIntent.SelectView> = action(
        id = "sidebar.view.trash",
        description = "Show trashed notes",
    ) { MochiIntent.SelectView(NoteViewFilter.Trash) }

    val selectNotebookPersonal: ActionHandle<MochiIntent.SelectNotebook> = action(
        id = "sidebar.notebook.personal",
        description = "Filter notes by Personal notebook",
    ) { MochiIntent.SelectNotebook(NotebookId.Personal) }

    val selectNotebookIdeas: ActionHandle<MochiIntent.SelectNotebook> = action(
        id = "sidebar.notebook.ideas",
        description = "Filter notes by Ideas notebook",
    ) { MochiIntent.SelectNotebook(NotebookId.Ideas) }

    val selectNotebookRecipes: ActionHandle<MochiIntent.SelectNotebook> = action(
        id = "sidebar.notebook.recipes",
        description = "Filter notes by Recipes notebook",
    ) { MochiIntent.SelectNotebook(NotebookId.Recipes) }

    val selectNotebookStudy: ActionHandle<MochiIntent.SelectNotebook> = action(
        id = "sidebar.notebook.study",
        description = "Filter notes by Study notebook",
    ) { MochiIntent.SelectNotebook(NotebookId.Study) }

    /** Convenience lookup mapping any [NotebookId] to its registered [ActionHandle]. */
    fun selectNotebookHandle(notebook: NotebookId): ActionHandle<MochiIntent.SelectNotebook> = when (notebook) {
        NotebookId.Personal -> selectNotebookPersonal
        NotebookId.Ideas -> selectNotebookIdeas
        NotebookId.Recipes -> selectNotebookRecipes
        NotebookId.Study -> selectNotebookStudy
    }

    /** Convenience lookup mapping any [NoteViewFilter] to its registered [ActionHandle]. */
    fun selectViewHandle(view: NoteViewFilter): ActionHandle<MochiIntent.SelectView> = when (view) {
        NoteViewFilter.All -> selectViewAll
        NoteViewFilter.Pinned -> selectViewPinned
        NoteViewFilter.Favorites -> selectViewFavorites
        NoteViewFilter.Trash -> selectViewTrash
    }

    val sidebarTagsList: ListHandle<TagCountEntry, SidebarTagItemContract> = list(
        id = "sidebar.tags",
        items = store.sidebarTags,
        keyOf = { it.tag },
        description = "Sidebar clickable tag filter badges",
    ) { key, _ ->
        SidebarTagItemContract(key)
    }

    val clearTagFilter: ActionHandle<MochiIntent.ClearTagFilter> = action(
        id = "sidebar.tag.clear",
        description = "Clear active sidebar tag filter",
    ) { MochiIntent.ClearTagFilter }

    val openMobileDrawer: ActionHandle<MochiIntent.OpenMobileDrawer> = action(
        id = "mobile.drawer.open",
        description = "Open mobile navigation drawer",
    ) { MochiIntent.OpenMobileDrawer }

    val closeMobileDrawer: ActionHandle<MochiIntent.CloseMobileDrawer> = action(
        id = "sidebar.drawer.close",
        description = "Close mobile navigation drawer",
    ) { MochiIntent.CloseMobileDrawer }

    val dismissDrawerBackdrop: ActionHandle<MochiIntent.CloseMobileDrawer> = action(
        id = "mobile.drawer.backdrop-close",
        description = "Dismiss mobile drawer by clicking backdrop",
    ) { MochiIntent.CloseMobileDrawer }

    val dailyJarReadout: ReadoutHandle<DailyJarSummary> = readout(
        id = "sidebar.daily-jar",
        value = store.dailyJarSummary,
        description = "Daily Mochi Jar notes and checklist completion summary",
    ) { summary ->
        "${summary.activeNotesCount} notes, ${summary.completedTasks}/${summary.totalTasks} tasks (${summary.progressPct}%)"
    }

    // --- Middle note list pane ---

    val resetFilters: ActionHandle<MochiIntent.ResetFilters> = action(
        id = "list.filters.reset",
        description = "Reset active view, notebook, tag, and search filters",
    ) { MochiIntent.ResetFilters }

    val emptyTrash: ActionHandle<MochiIntent.RequestEmptyTrash> = action(
        id = "list.trash.empty",
        description = "Open confirmation modal to permanently empty Trash",
    ) { MochiIntent.RequestEmptyTrash }

    val searchQuery: TextFieldHandle<MochiIntent.SetSearchQuery> = textField(
        id = "list.search",
        value = store.searchQuery,
        description = "Search notes by title, content, notebook, tags, or checklist",
    ) { query ->
        MochiIntent.SetSearchQuery(query)
    }

    val clearSearch: ActionHandle<MochiIntent.ClearSearch> = action(
        id = "list.search.clear",
        description = "Clear note search query",
    ) { MochiIntent.ClearSearch }

    val sortOrder: ChoiceHandle<NoteSortOrder, MochiIntent.SetSortOrder> = choice(
        id = "list.sort",
        selected = store.sortOrder,
        options = NoteSortOrder.entries.map { ChoiceHandleOption(it, it.label, it.slug) },
        description = "Choose sort order for visible notes",
    ) { order ->
        MochiIntent.SetSortOrder(order)
    }

    val selectLayoutList: ActionHandle<MochiIntent.SetLayout> = action(
        id = "list.layout.list",
        description = "Switch note collection to vertical list view",
    ) { MochiIntent.SetLayout(NoteLayout.List) }

    val selectLayoutGrid: ActionHandle<MochiIntent.SetLayout> = action(
        id = "list.layout.grid",
        description = "Switch note collection to 2-column cozy grid view",
    ) { MochiIntent.SetLayout(NoteLayout.Grid) }

    val pinnedNotesList: ListHandle<MochiNote, NoteCardContract> = list(
        id = "list.pinned-notes",
        items = store.pinnedGroupNotes,
        keyOf = { it.id },
        description = "Pinned notes collection",
    ) { key, itemSig ->
        NoteCardContract(key, itemSig)
    }

    val otherNotesList: ListHandle<MochiNote, NoteCardContract> = list(
        id = "list.other-notes",
        items = store.otherGroupNotes,
        keyOf = { it.id },
        description = "Unpinned or trashed notes collection",
    ) { key, itemSig ->
        NoteCardContract(key, itemSig)
    }

    // --- Right note editor pane ---

    val editorEmptyMobileBack: ActionHandle<MochiIntent.CloseMobileEditor> = action(
        id = "editor.empty.mobile-back",
        description = "Return to note list on mobile when no note is open",
    ) { MochiIntent.CloseMobileEditor }

    val mobileBackToList: ActionHandle<MochiIntent.CloseMobileEditor> = action(
        id = "editor.toolbar.mobile-back",
        description = "Return from active editor to note list on mobile",
    ) { MochiIntent.CloseMobileEditor }

    val restoreNote: ActionHandle<MochiIntent.RestoreSelectedNote> = action(
        id = "editor.trash.restore",
        additionalEnabled = store.selectedNoteTrashed,
        description = "Restore the selected note out of Trash",
    ) { MochiIntent.RestoreSelectedNote }

    val trashBannerDeleteForever: ActionHandle<MochiIntent.RequestDeleteSelectedNote> = action(
        id = "editor.trash.delete-forever",
        additionalEnabled = store.selectedNoteTrashed,
        description = "Request permanent deletion of selected trashed note",
    ) { MochiIntent.RequestDeleteSelectedNote }

    val editorNotebook: ChoiceHandle<NotebookId, MochiIntent.SetSelectedNotebook> = choice(
        id = "editor.notebook",
        selected = store.selectedNoteNotebook,
        options = NotebookId.entries.map { ChoiceHandleOption(it, it.label, it.slug) },
        enabled = store.selectedNoteEditable,
        description = "Assign active note to a notebook",
    ) { notebook ->
        MochiIntent.SetSelectedNotebook(notebook)
    }

    val editorColor: ChoiceHandle<NoteColor, MochiIntent.SetSelectedColor> = choice(
        id = "editor.color",
        selected = store.selectedNoteColor,
        options = NoteColor.entries.map { ChoiceHandleOption(it, it.displayName, it.slug) },
        enabled = store.selectedNoteEditable,
        description = "Choose pastel paper color theme for the active note",
    ) { color ->
        MochiIntent.SetSelectedColor(color)
    }

    val editorTogglePin: ActionHandle<MochiIntent.ToggleSelectedPinned> = action(
        id = "editor.pin",
        additionalEnabled = store.selectedNoteEditable,
        description = "Pin or unpin the active note",
    ) { MochiIntent.ToggleSelectedPinned }

    val editorToggleFavorite: ActionHandle<MochiIntent.ToggleSelectedFavorite> = action(
        id = "editor.favorite",
        additionalEnabled = store.selectedNoteEditable,
        description = "Toggle favorite star/heart on the active note",
    ) { MochiIntent.ToggleSelectedFavorite }

    val duplicateNote: ActionHandle<MochiIntent.DuplicateSelectedNote> = action(
        id = "editor.duplicate",
        additionalEnabled = store.selectedNoteEditable,
        description = "Create a copy of the active note",
    ) { MochiIntent.DuplicateSelectedNote }

    val deleteNote: ActionHandle<MochiIntent.RequestDeleteSelectedNote> = action(
        id = "editor.delete",
        additionalEnabled = store.hasSelectedNote,
        description = "Move active note to Trash or request permanent deletion",
    ) { MochiIntent.RequestDeleteSelectedNote }

    val noteTitle: TextFieldHandle<MochiIntent.UpdateSelectedTitle> = textField(
        id = "editor.title",
        value = store.selectedNoteTitle,
        description = "Edit selected note title",
    ) { title ->
        MochiIntent.UpdateSelectedTitle(title)
    }

    val noteBody: TextFieldHandle<MochiIntent.UpdateSelectedBody> = textField(
        id = "editor.body",
        value = store.selectedNoteBody,
        description = "Edit selected note body",
    ) { body ->
        MochiIntent.UpdateSelectedBody(body)
    }

    val checklistItemsList: ListHandle<ChecklistItem, ChecklistItemContract> = list(
        id = "editor.checklist-items",
        items = store.selectedNoteChecklist,
        keyOf = { it.id },
        description = "Checklist items inside the active note",
    ) { key, itemSig ->
        ChecklistItemContract(key, itemSig, store.selectedNoteEditable)
    }

    val checklistDraft: TextFieldHandle<MochiIntent.UpdateChecklistDraft> = textField(
        id = "editor.checklist-draft",
        value = store.checklistDraft,
        enabled = store.selectedNoteEditable,
        description = "New checklist item input",
    ) { text ->
        MochiIntent.UpdateChecklistDraft(text)
    }

    val addChecklistItem: ActionHandle<MochiIntent.AddChecklistItem> = action(
        id = "editor.checklist-add",
        allowMultipleBindings = true,
        additionalEnabled = store.selectedNoteEditable,
        description = "Append draft task to active note checklist",
    ) { MochiIntent.AddChecklistItem }

    val editorTagsList: ListHandle<String, EditorTagItemContract> = list(
        id = "editor.tags",
        items = store.selectedNoteTags,
        keyOf = { it },
        description = "Tag chips attached to active note",
    ) { key, _ ->
        EditorTagItemContract(key, store.selectedNoteEditable)
    }

    val tagDraft: TextFieldHandle<MochiIntent.UpdateTagDraft> = textField(
        id = "editor.tag-draft",
        value = store.tagDraft,
        enabled = store.selectedNoteEditable,
        description = "New tag input",
    ) { text ->
        MochiIntent.UpdateTagDraft(text)
    }

    val addTag: ActionHandle<MochiIntent.AddTag> = action(
        id = "editor.tag-add",
        allowMultipleBindings = true,
        additionalEnabled = store.selectedNoteEditable,
        description = "Normalize and attach draft tag to active note",
    ) { MochiIntent.AddTag }

    // --- Delete confirmation modal & undo toast ---

    val deleteModal: OverlayHandle<MochiIntent.CancelDeleteModal> = overlay(
        id = "modal.delete",
        isOpen = store.isDeleteModalOpen,
        modal = true,
        required = true,
        description = "Confirmation dialog for Trashing, Deleting Forever, or Emptying Trash",
    ) { MochiIntent.CancelDeleteModal }

    val cancelDeleteModal: ActionHandle<MochiIntent.CancelDeleteModal> = action(
        id = "modal.delete.cancel",
        description = "Cancel destructive note/trash action",
    ) { MochiIntent.CancelDeleteModal }

    val confirmDeleteModal: ActionHandle<MochiIntent.ConfirmDeleteModal> = action(
        id = "modal.delete.confirm",
        description = "Confirm pending Trash or permanent deletion action",
    ) { MochiIntent.ConfirmDeleteModal }

    val undoToastAction: ActionHandle<MochiIntent.TriggerToastUndo> = action(
        id = "toast.undo",
        additionalEnabled = store.hasToastUndo,
        description = "Undo last Trash action from toast notification",
    ) { MochiIntent.TriggerToastUndo }

    val dismissToast: ActionHandle<MochiIntent.DismissToast> = action(
        id = "toast.dismiss",
        description = "Dismiss floating notification toast",
    ) { MochiIntent.DismissToast }
}
