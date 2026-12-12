package dev.blok.notes.model

import dev.blok.chronicle.Cell
import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.Computed
import dev.blok.spec.BlokStore
import dev.blok.style.ThemeMode

/**
 * Authoritative MVCC state container for Mochi Notes built on [BlokStore] & [Chronicle].
 *
 * Every UI projection, MCP tool call, and headless chaos scenario derives reactively from these
 * cells and [Computed] signals.
 */
class MochiStore(chronicle: Chronicle) : BlokStore(chronicle, namespace = "mochi") {
    val notes: Cell<List<MochiNote>> by serializedCell(
        initial = createSeedNotes(SEED_NOW_MS),
        label = "Notes Collection",
    )
    val activeView: Cell<NoteViewFilter> by serializedCell(
        initial = NoteViewFilter.All,
        label = "Active View",
    )
    val activeNotebook: Cell<NotebookId?> by serializedCell(
        initial = null,
        label = "Active Notebook Filter",
    )
    val activeTag: Cell<String?> by serializedCell(
        initial = null,
        label = "Active Tag Filter",
    )
    val searchQuery: Cell<String> by cell(
        initial = "",
        label = "Search Query",
    )
    val sortOrder: Cell<NoteSortOrder> by serializedCell(
        initial = NoteSortOrder.Updated,
        label = "Sort Order",
    )
    val layout: Cell<NoteLayout> by serializedCell(
        initial = NoteLayout.List,
        label = "List Layout",
    )
    val selectedNoteId: Cell<String?> by serializedCell(
        initial = "note-sunday-routine",
        label = "Selected Note ID",
    )
    val checklistDraft: Cell<String> by cell(
        initial = "",
        label = "Checklist Draft",
    )
    val tagDraft: Cell<String> by cell(
        initial = "",
        label = "Tag Draft",
    )
    val isDrawerOpen: Cell<Boolean> by cell(
        initial = false,
        label = "Mobile Drawer Open",
    )
    val mobilePane: Cell<MobilePane> by serializedCell(
        initial = MobilePane.List,
        label = "Active Mobile Pane",
    )
    val pendingModalAction: Cell<DeleteModalAction?> by serializedCell(
        initial = null,
        label = "Pending Delete Modal Action",
    )
    val toast: Cell<MochiToastState> by serializedCell(
        initial = MochiToastState(),
        label = "Toast Notification",
    )
    val clockNowMs: Cell<Long> by cell(
        initial = SEED_NOW_MS,
        label = "Deterministic Clock Ms",
    )
    val nextNoteSeq: Cell<Int> by cell(
        initial = 1,
        label = "Next Note Sequence",
    )
    val nextItemSeq: Cell<Int> by cell(
        initial = 1,
        label = "Next Checklist Sequence",
    )
    val themeMode: Cell<ThemeMode> by serializedCell(
        initial = ThemeMode.Light,
        label = "Theme Mode",
    )

    // --- Derived sidebar counters & summaries ---

    val allNotesCount: Computed<Int> by computed("All Active Notes Count") {
        notes.value.count { !it.trashed }
    }

    val pinnedCount: Computed<Int> by computed("Pinned Notes Count") {
        notes.value.count { !it.trashed && it.pinned }
    }

    val favoritesCount: Computed<Int> by computed("Favorite Notes Count") {
        notes.value.count { !it.trashed && it.favorite }
    }

    val trashCount: Computed<Int> by computed("Trashed Notes Count") {
        notes.value.count { it.trashed }
    }

    val personalCount: Computed<Int> by computed("Personal Notebook Count") {
        notes.value.count { !it.trashed && it.notebook == NotebookId.Personal }
    }

    val ideasCount: Computed<Int> by computed("Ideas Notebook Count") {
        notes.value.count { !it.trashed && it.notebook == NotebookId.Ideas }
    }

    val recipesCount: Computed<Int> by computed("Recipes Notebook Count") {
        notes.value.count { !it.trashed && it.notebook == NotebookId.Recipes }
    }

    val studyCount: Computed<Int> by computed("Study Notebook Count") {
        notes.value.count { !it.trashed && it.notebook == NotebookId.Study }
    }

    /** Reactive helper returning the active note count for [notebook]. */
    fun notebookCountSignal(notebook: NotebookId): Computed<Int> = when (notebook) {
        NotebookId.Personal -> personalCount
        NotebookId.Ideas -> ideasCount
        NotebookId.Recipes -> recipesCount
        NotebookId.Study -> studyCount
    }

    val sidebarTags: Computed<List<TagCountEntry>> by computed("Sidebar Tags") {
        val counts = linkedMapOf<String, Int>()
        for (note in notes.value) {
            if (!note.trashed) {
                for (tag in note.tags) {
                    counts[tag] = (counts[tag] ?: 0) + 1
                }
            }
        }
        counts.entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .map { TagCountEntry(tag = it.key, count = it.value) }
    }

    val hasSidebarTags: Computed<Boolean> by computed("Has Sidebar Tags") {
        sidebarTags.value.isNotEmpty()
    }

    val hasActiveTagFilter: Computed<Boolean> by computed("Has Active Tag Filter") {
        activeTag.value != null
    }

    val dailyJarSummary: Computed<DailyJarSummary> by computed("Daily Mochi Jar Summary") {
        val active = notes.value.filter { !it.trashed }
        val totalTasks = active.sumOf { it.checklist.size }
        val completedTasks = active.sumOf { n -> n.checklist.count { it.done } }
        val pct = computeJarProgressPct(completedTasks, totalTasks)
        DailyJarSummary(
            activeNotesCount = active.size,
            completedTasks = completedTasks,
            totalTasks = totalTasks,
            progressPct = pct,
            caption = computeDailyJarCaption(active.size, completedTasks, totalTasks),
        )
    }

    // --- Derived middle list pane notes, groups & headers ---

    val filteredNotes: Computed<List<MochiNote>> by computed("Filtered Notes") {
        filterAndSortNotes(
            notes = notes.value,
            activeView = activeView.value,
            activeNotebook = activeNotebook.value,
            activeTag = activeTag.value,
            searchQuery = searchQuery.value,
            sortOrder = sortOrder.value,
        )
    }

    val pinnedGroupNotes: Computed<List<MochiNote>> by computed("Pinned Group Notes") {
        if (activeView.value == NoteViewFilter.Trash) {
            emptyList()
        } else {
            filteredNotes.value.filter { it.pinned }
        }
    }

    val otherGroupNotes: Computed<List<MochiNote>> by computed("Other Group Notes") {
        if (activeView.value == NoteViewFilter.Trash) {
            filteredNotes.value
        } else {
            filteredNotes.value.filter { !it.pinned }
        }
    }

    val showPinnedGroup: Computed<Boolean> by computed("Show Pinned Group") {
        pinnedGroupNotes.value.isNotEmpty()
    }

    val showOtherGroup: Computed<Boolean> by computed("Show Other Group") {
        otherGroupNotes.value.isNotEmpty()
    }

    val otherGroupHeading: Computed<String> by computed("Other Group Heading") {
        when {
            activeView.value == NoteViewFilter.Trash -> "TRASHED NOTES"
            pinnedGroupNotes.value.isNotEmpty() -> "OTHERS"
            else -> "NOTES"
        }
    }

    val isNotesEmpty: Computed<Boolean> by computed("Notes List Empty") {
        filteredNotes.value.isEmpty()
    }

    val hasSearchQuery: Computed<Boolean> by computed("Has Search Query") {
        searchQuery.value.isNotEmpty()
    }

    val isGridLayout: Computed<Boolean> by computed("Is Grid Layout") {
        layout.value == NoteLayout.Grid
    }

    val listHeaderSummary: Computed<NoteListHeaderSummary> by computed("Note List Header Summary") {
        val view = activeView.value
        val nb = activeNotebook.value
        val tag = activeTag.value
        val q = searchQuery.value
        val count = filteredNotes.value.size
        val base = when {
            nb != null -> nb.label
            else -> view.label
        }
        val heading = if (tag != null) {
            if (nb == null && view == NoteViewFilter.All) "#$tag" else "$base \u00b7 #$tag"
        } else {
            base
        }
        val countLabel = if (count == 1) "1 note" else "$count notes"
        val hasFilter = nb != null || tag != null || q.isNotBlank() ||
            (view != NoteViewFilter.All && view != NoteViewFilter.Trash)
        NoteListHeaderSummary(
            heading = heading,
            countLabel = countLabel,
            hasActiveFilter = hasFilter,
            canEmptyTrash = view == NoteViewFilter.Trash && trashCount.value > 0,
        )
    }

    // --- Derived editor pane state ---

    val selectedNote: Computed<MochiNote?> by computed("Selected Note") {
        val id = selectedNoteId.value ?: return@computed null
        notes.value.firstOrNull { it.id == id }
    }

    val hasSelectedNote: Computed<Boolean> by computed("Has Selected Note") {
        selectedNote.value != null
    }

    val hasNoSelectedNote: Computed<Boolean> by computed("No Selected Note") {
        selectedNote.value == null
    }

    val selectedNoteTrashed: Computed<Boolean> by computed("Selected Note Is Trashed") {
        selectedNote.value?.trashed == true
    }

    val selectedNoteEditable: Computed<Boolean> by computed("Selected Note Is Editable") {
        val n = selectedNote.value
        n != null && !n.trashed
    }

    val selectedNotePinned: Computed<Boolean> by computed("Selected Note Pinned") {
        selectedNote.value?.pinned == true
    }

    val selectedNoteFavorite: Computed<Boolean> by computed("Selected Note Favorite") {
        selectedNote.value?.favorite == true
    }

    val selectedNoteTitle: Computed<String> by computed("Selected Note Title") {
        selectedNote.value?.title.orEmpty()
    }

    val selectedNoteBody: Computed<String> by computed("Selected Note Body") {
        selectedNote.value?.body.orEmpty()
    }

    val selectedNoteNotebook: Computed<NotebookId> by computed("Selected Note Notebook") {
        selectedNote.value?.notebook ?: NotebookId.Personal
    }

    val selectedNoteColor: Computed<NoteColor> by computed("Selected Note Color") {
        selectedNote.value?.color ?: NoteColor.Butter
    }

    val selectedNoteTags: Computed<List<String>> by computed("Selected Note Tags") {
        selectedNote.value?.tags.orEmpty()
    }

    val selectedNoteChecklist: Computed<List<ChecklistItem>> by computed("Selected Note Checklist") {
        selectedNote.value?.checklist.orEmpty()
    }

    val selectedChecklistSummary: Computed<String> by computed("Selected Checklist Badge") {
        val items = selectedNoteChecklist.value
        val done = items.count { it.done }
        "$done/${items.size}"
    }

    val selectedChecklistDone: Computed<Int> by computed("Selected Checklist Done Count") {
        selectedNoteChecklist.value.count { it.done }
    }

    val selectedChecklistTotal: Computed<Int> by computed("Selected Checklist Total Count") {
        selectedNoteChecklist.value.size
    }

    val selectedWordCountLabel: Computed<String> by computed("Selected Word Count Label") {
        val words = countWords(selectedNoteBody.value)
        if (words == 1) "1 word" else "$words words"
    }

    val selectedEditedLabel: Computed<String> by computed("Selected Edited Time Label") {
        val n = selectedNote.value ?: return@computed ""
        val rel = formatRelativeTime(n.updatedAtMs, clockNowMs.value)
        if (rel == "Just now") "Edited just now" else "Edited $rel"
    }

    val isMobileEditorActive: Computed<Boolean> by computed("Mobile Editor Active") {
        mobilePane.value == MobilePane.Editor && selectedNote.value != null
    }

    // --- Modal & toast computed views ---

    val isDeleteModalOpen: Computed<Boolean> by computed("Delete Modal Open") {
        pendingModalAction.value != null
    }

    val deleteModalCopy: Computed<DeleteModalCopy> by computed("Delete Modal Copy") {
        when (val action = pendingModalAction.value) {
            is DeleteModalAction.TrashNote -> {
                val noteTitle = notes.value.firstOrNull { it.id == action.noteId }?.title?.ifBlank { "Untitled Note" }
                    ?: "this note"
                DeleteModalCopy(
                    title = "Move note to Trash?",
                    body = "\"$noteTitle\" will be moved to Trash. You can restore it or undo right away.",
                    confirmLabel = "Move to Trash",
                )
            }
            is DeleteModalAction.DeleteForever -> {
                val noteTitle = notes.value.firstOrNull { it.id == action.noteId }?.title?.ifBlank { "Untitled Note" }
                    ?: "this note"
                DeleteModalCopy(
                    title = "Delete note forever?",
                    body = "\"$noteTitle\" will be permanently removed from your notes.",
                    confirmLabel = "Delete Forever",
                )
            }
            DeleteModalAction.EmptyTrash -> {
                val n = trashCount.value
                val noun = if (n == 1) "1 trashed note" else "$n trashed notes"
                DeleteModalCopy(
                    title = "Empty Trash?",
                    body = "All $noun will be permanently deleted. This action cannot be undone.",
                    confirmLabel = "Empty Trash",
                )
            }
            null -> DeleteModalCopy(
                title = "Confirm action",
                body = "",
                confirmLabel = "Confirm",
            )
        }
    }

    val isToastVisible: Computed<Boolean> by computed("Toast Visible") {
        toast.value.visible
    }

    val hasToastUndo: Computed<Boolean> by computed("Toast Has Undo") {
        val t = toast.value
        t.visible && t.hasUndo
    }

    val toastMessage: Computed<String> by computed("Toast Message") {
        toast.value.message
    }
}

/** Pure filter + sort pipeline shared between [MochiStore] and [MochiTransition]. */
internal fun filterAndSortNotes(
    notes: List<MochiNote>,
    activeView: NoteViewFilter,
    activeNotebook: NotebookId?,
    activeTag: String?,
    searchQuery: String,
    sortOrder: NoteSortOrder,
): List<MochiNote> {
    val normalizedQuery = searchQuery.trim().lowercase()
    val filtered = notes.filter { note ->
        val matchesView = when (activeView) {
            NoteViewFilter.All -> !note.trashed
            NoteViewFilter.Pinned -> !note.trashed && note.pinned
            NoteViewFilter.Favorites -> !note.trashed && note.favorite
            NoteViewFilter.Trash -> note.trashed
        }
        if (!matchesView) return@filter false
        if (activeView != NoteViewFilter.Trash && activeNotebook != null && note.notebook != activeNotebook) {
            return@filter false
        }
        if (activeView != NoteViewFilter.Trash && activeTag != null && activeTag !in note.tags) {
            return@filter false
        }
        if (normalizedQuery.isNotEmpty()) {
            val cleanTagQuery = if (normalizedQuery.startsWith('#')) normalizedQuery.drop(1) else normalizedQuery
            val hit = note.title.lowercase().contains(normalizedQuery) ||
                note.body.lowercase().contains(normalizedQuery) ||
                note.notebook.label.lowercase().contains(normalizedQuery) ||
                (cleanTagQuery.isNotEmpty() && note.tags.any { it.lowercase().contains(cleanTagQuery) }) ||
                note.checklist.any { it.text.lowercase().contains(normalizedQuery) }
            if (!hit) return@filter false
        }
        true
    }
    return when (sortOrder) {
        NoteSortOrder.Updated -> filtered.sortedWith(
            compareByDescending<MochiNote> { it.updatedAtMs }.thenByDescending { it.createdAtMs },
        )
        NoteSortOrder.Created -> filtered.sortedWith(
            compareByDescending<MochiNote> { it.createdAtMs }.thenByDescending { it.updatedAtMs },
        )
        NoteSortOrder.Title -> filtered.sortedWith(
            compareBy<MochiNote> { it.title.trim().ifEmpty { "Untitled Note" }.lowercase() }
                .thenByDescending { it.updatedAtMs },
        )
    }
}
