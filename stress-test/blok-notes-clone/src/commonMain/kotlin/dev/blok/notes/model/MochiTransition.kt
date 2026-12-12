package dev.blok.notes.model

import dev.blok.chronicle.WriteScope

/**
 * Pure MVCC transition reducer for [MochiStore].
 *
 * All timestamps advance monotonically via [MochiStore.clockNowMs] inside [WriteScope] so
 * SSR, JS client hydration, `ChaosExplorer`, and MVCC time-travel remain 100% deterministic.
 */
internal fun transitionMochi(
    scope: WriteScope,
    store: MochiStore,
    intent: MochiIntent,
): List<Unit> = with(scope) {
    when (intent) {
        is MochiIntent.SelectView -> {
            store.activeView.set(intent.view)
            store.activeNotebook.set(null)
            store.isDrawerOpen.set(false)
            reconcileSelection(store)
        }

        is MochiIntent.SelectNotebook -> {
            val nextNotebook = if (store.activeNotebook.value == intent.notebook) null else intent.notebook
            store.activeNotebook.set(nextNotebook)
            if (store.activeView.value == NoteViewFilter.Trash) {
                store.activeView.set(NoteViewFilter.All)
            }
            store.isDrawerOpen.set(false)
            reconcileSelection(store)
        }

        is MochiIntent.ToggleTagFilter -> {
            val nextTag = if (store.activeTag.value == intent.tag) null else intent.tag
            store.activeTag.set(nextTag)
            if (store.activeView.value == NoteViewFilter.Trash && nextTag != null) {
                store.activeView.set(NoteViewFilter.All)
            }
            store.isDrawerOpen.set(false)
            reconcileSelection(store)
        }

        MochiIntent.ClearTagFilter -> {
            store.activeTag.set(null)
            reconcileSelection(store)
        }

        MochiIntent.ResetFilters -> {
            store.activeView.set(NoteViewFilter.All)
            store.activeNotebook.set(null)
            store.activeTag.set(null)
            store.searchQuery.set("")
            reconcileSelection(store)
        }

        is MochiIntent.SetSearchQuery -> {
            store.searchQuery.set(intent.query)
            reconcileSelection(store)
        }

        MochiIntent.ClearSearch -> {
            store.searchQuery.set("")
            reconcileSelection(store)
        }

        is MochiIntent.SetSortOrder -> {
            store.sortOrder.set(intent.sortOrder)
        }

        is MochiIntent.SetLayout -> {
            store.layout.set(intent.layout)
        }

        MochiIntent.OpenMobileDrawer -> {
            store.isDrawerOpen.set(true)
        }

        MochiIntent.CloseMobileDrawer -> {
            store.isDrawerOpen.set(false)
        }

        MochiIntent.CloseMobileEditor -> {
            store.mobilePane.set(MobilePane.List)
        }

        MochiIntent.CreateNote -> {
            val now = tickClock(store)
            val seq = store.nextNoteSeq.value
            store.nextNoteSeq.set(seq + 1)

            val notebook = store.activeNotebook.value ?: NotebookId.Personal
            val color = notebook.defaultColor
            val noteId = "note-new-$seq"
            val created = MochiNote(
                id = noteId,
                title = "",
                body = "",
                notebook = notebook,
                color = color,
                pinned = store.activeView.value == NoteViewFilter.Pinned,
                favorite = store.activeView.value == NoteViewFilter.Favorites,
                trashed = false,
                tags = store.activeTag.value?.let { listOf(it) } ?: emptyList(),
                checklist = emptyList(),
                createdAtMs = now,
                updatedAtMs = now,
            )
            store.notes.update { listOf(created) + it }
            if (store.activeView.value == NoteViewFilter.Trash) {
                store.activeView.set(NoteViewFilter.All)
            }
            store.searchQuery.set("")
            store.selectedNoteId.set(noteId)
            store.checklistDraft.set("")
            store.tagDraft.set("")
            store.isDrawerOpen.set(false)
            store.mobilePane.set(MobilePane.Editor)
        }

        is MochiIntent.SelectNote -> {
            if (store.notes.value.any { it.id == intent.noteId }) {
                store.selectedNoteId.set(intent.noteId)
                store.checklistDraft.set("")
                store.tagDraft.set("")
                store.mobilePane.set(MobilePane.Editor)
            }
        }

        is MochiIntent.UpdateSelectedTitle -> {
            mutateSelectedEditableNote(store, bumpClock = true) { note, now ->
                note.copy(
                    title = intent.title.take(MAX_NOTE_TITLE_LENGTH),
                    updatedAtMs = now,
                )
            }
        }

        is MochiIntent.UpdateSelectedBody -> {
            mutateSelectedEditableNote(store, bumpClock = true) { note, now ->
                note.copy(
                    body = intent.body,
                    updatedAtMs = now,
                )
            }
        }

        is MochiIntent.SetSelectedNotebook -> {
            val changed = mutateSelectedEditableNote(store, bumpClock = true) { note, now ->
                note.copy(
                    notebook = intent.notebook,
                    updatedAtMs = now,
                )
            }
            if (changed) {
                showToast(store, message = "Moved to ${intent.notebook.label}", undo = null)
            }
        }

        is MochiIntent.SetSelectedColor -> {
            mutateSelectedEditableNote(store, bumpClock = true) { note, now ->
                note.copy(
                    color = intent.color,
                    updatedAtMs = now,
                )
            }
        }

        is MochiIntent.ToggleNotePinned -> {
            toggleNoteFlag(store, intent.noteId) { note, now ->
                note.copy(pinned = !note.pinned, updatedAtMs = now)
            }
        }

        is MochiIntent.ToggleNoteFavorite -> {
            toggleNoteFlag(store, intent.noteId) { note, now ->
                note.copy(favorite = !note.favorite, updatedAtMs = now)
            }
        }

        MochiIntent.ToggleSelectedPinned -> {
            val id = store.selectedNoteId.value
            if (id != null) {
                toggleNoteFlag(store, id) { note, now ->
                    note.copy(pinned = !note.pinned, updatedAtMs = now)
                }
            }
        }

        MochiIntent.ToggleSelectedFavorite -> {
            val id = store.selectedNoteId.value
            if (id != null) {
                toggleNoteFlag(store, id) { note, now ->
                    note.copy(favorite = !note.favorite, updatedAtMs = now)
                }
            }
        }

        MochiIntent.DuplicateSelectedNote -> {
            val source = selectedEditableNote(store)
            if (source != null) {
                val now = tickClock(store)
                val noteSeq = store.nextNoteSeq.value
                store.nextNoteSeq.set(noteSeq + 1)

                var itemSeq = store.nextItemSeq.value
                val copiedChecklist = source.checklist.map { item ->
                    val copied = item.copy(id = "item-copy-${itemSeq++}")
                    copied
                }
                store.nextItemSeq.set(itemSeq)

                val baseTitle = source.title.trim().ifEmpty { "Untitled Note" }
                val suffix = " (Copy)"
                val maxBase = (MAX_NOTE_TITLE_LENGTH - suffix.length).coerceAtLeast(1)
                val copyTitle = (baseTitle.take(maxBase) + suffix).take(MAX_NOTE_TITLE_LENGTH)

                val copyId = "note-copy-$noteSeq"
                val copy = source.copy(
                    id = copyId,
                    title = copyTitle,
                    pinned = false,
                    trashed = false,
                    checklist = copiedChecklist,
                    createdAtMs = now,
                    updatedAtMs = now,
                )
                store.notes.update { current ->
                    val idx = current.indexOfFirst { it.id == source.id }
                    if (idx >= 0) {
                        current.toMutableList().apply { add(idx + 1, copy) }
                    } else {
                        listOf(copy) + current
                    }
                }
                store.selectedNoteId.set(copyId)
                showToast(store, message = "Note duplicated", undo = null)
            }
        }

        MochiIntent.RequestDeleteSelectedNote -> {
            val id = store.selectedNoteId.value
            val target = if (id != null) store.notes.value.firstOrNull { it.id == id } else null
            if (target != null) {
                val action = if (target.trashed) {
                    DeleteModalAction.DeleteForever(target.id)
                } else {
                    DeleteModalAction.TrashNote(target.id)
                }
                store.pendingModalAction.set(action)
            }
        }

        MochiIntent.RequestEmptyTrash -> {
            // Allowed only if trashed notes exist; enforced by invariant modal.action-valid.
            store.pendingModalAction.set(DeleteModalAction.EmptyTrash)
        }

        MochiIntent.CancelDeleteModal -> {
            store.pendingModalAction.set(null)
        }

        MochiIntent.ConfirmDeleteModal -> {
            when (val action = store.pendingModalAction.value) {
                is DeleteModalAction.TrashNote -> {
                    val target = store.notes.value.firstOrNull { it.id == action.noteId }
                    if (target != null) {
                        val prevView = store.activeView.value
                        val prevSelected = store.selectedNoteId.value
                        val now = tickClock(store)
                        val snapshot = TrashUndoSnapshot.RestoreTrashedNote(
                            noteId = target.id,
                            noteTitle = target.title,
                            previousSelectedNoteId = prevSelected,
                            previousView = prevView,
                            previousPinned = target.pinned,
                            previousUpdatedAtMs = target.updatedAtMs,
                        )
                        store.notes.update { list ->
                            list.map { n ->
                                if (n.id == target.id) {
                                    n.copy(trashed = true, pinned = false, updatedAtMs = now)
                                } else {
                                    n
                                }
                            }
                        }
                        store.pendingModalAction.set(null)
                        reconcileSelection(store)
                        if (store.mobilePane.value == MobilePane.Editor) {
                            store.mobilePane.set(MobilePane.List)
                        }
                        val label = target.title.ifBlank { "Untitled Note" }
                        showToast(store, message = "Moved \"$label\" to Trash", undo = snapshot)
                    } else {
                        store.pendingModalAction.set(null)
                    }
                }

                is DeleteModalAction.DeleteForever -> {
                    val idx = store.notes.value.indexOfFirst { it.id == action.noteId }
                    val target = if (idx >= 0) store.notes.value[idx] else null
                    val label = target?.title?.ifBlank { "Untitled Note" } ?: "note"
                    val prevSelected = store.selectedNoteId.value
                    val prevView = store.activeView.value
                    val prevNb = store.activeNotebook.value
                    store.notes.update { list -> list.filterNot { it.id == action.noteId } }
                    store.pendingModalAction.set(null)
                    reconcileSelection(store)
                    if (store.mobilePane.value == MobilePane.Editor) {
                        store.mobilePane.set(MobilePane.List)
                    }
                    val undo = target?.let {
                        TrashUndoSnapshot.RestoreDeletedForever(
                            note = it,
                            insertIndex = idx,
                            previousSelectedNoteId = prevSelected,
                            previousView = prevView,
                            previousNotebook = prevNb,
                        )
                    }
                    showToast(store, message = "Deleted \"$label\" forever", undo = undo)
                }

                DeleteModalAction.EmptyTrash -> {
                    val trashedSnapshots = store.notes.value.filter { it.trashed }
                    val removedCount = trashedSnapshots.size
                    val prevView = store.activeView.value
                    val prevNb = store.activeNotebook.value
                    store.notes.update { list -> list.filterNot { it.trashed } }
                    store.pendingModalAction.set(null)
                    reconcileSelection(store)
                    if (store.mobilePane.value == MobilePane.Editor) {
                        store.mobilePane.set(MobilePane.List)
                    }
                    val noun = if (removedCount == 1) "1 note" else "$removedCount notes"
                    val undo = if (trashedSnapshots.isNotEmpty()) {
                        TrashUndoSnapshot.RestoreEmptiedTrash(
                            notes = trashedSnapshots,
                            previousView = prevView,
                            previousNotebook = prevNb,
                        )
                    } else {
                        null
                    }
                    showToast(store, message = "Emptied Trash ($noun)", undo = undo)
                }

                null -> Unit
            }
        }

        MochiIntent.RestoreSelectedNote -> {
            val id = store.selectedNoteId.value
            val target = if (id != null) store.notes.value.firstOrNull { it.id == id && it.trashed } else null
            if (target != null) {
                val now = tickClock(store)
                store.notes.update { list ->
                    list.map { n ->
                        if (n.id == target.id) {
                            n.copy(trashed = false, updatedAtMs = now)
                        } else {
                            n
                        }
                    }
                }
                val curUndo = store.toast.value.undoSnapshot
                if (curUndo is TrashUndoSnapshot.RestoreTrashedNote && curUndo.noteId == target.id) {
                    store.toast.update { it.copy(undoSnapshot = null) }
                }
                store.activeNotebook.set(null)
                store.activeView.set(NoteViewFilter.All)
                store.selectedNoteId.set(target.id)
                val label = target.title.ifBlank { "Untitled Note" }
                showToast(store, message = "Restored \"$label\"", undo = null)
            }
        }

        MochiIntent.TriggerToastUndo -> {
            when (val snapshot = store.toast.value.undoSnapshot) {
                is TrashUndoSnapshot.RestoreTrashedNote -> {
                    store.notes.update { list ->
                        list.map { n ->
                            if (n.id == snapshot.noteId) {
                                n.copy(
                                    trashed = false,
                                    pinned = snapshot.previousPinned,
                                    updatedAtMs = snapshot.previousUpdatedAtMs,
                                )
                            } else {
                                n
                            }
                        }
                    }
                    if (snapshot.previousView != NoteViewFilter.Trash) {
                        store.activeView.set(snapshot.previousView)
                    }
                    store.selectedNoteId.set(snapshot.noteId)
                    val label = snapshot.noteTitle.ifBlank { "Untitled Note" }
                    showToast(store, message = "Restored \"$label\"", undo = null)
                }

                is TrashUndoSnapshot.RestoreDeletedForever -> {
                    store.notes.update { current ->
                        val idx = snapshot.insertIndex.coerceIn(0, current.size)
                        current.toMutableList().apply { add(idx, snapshot.note) }
                    }
                    store.activeView.set(snapshot.previousView)
                    store.activeNotebook.set(snapshot.previousNotebook)
                    store.selectedNoteId.set(snapshot.previousSelectedNoteId ?: snapshot.note.id)
                    val label = snapshot.note.title.ifBlank { "Untitled Note" }
                    showToast(store, message = "Restored \"$label\"", undo = null)
                }

                is TrashUndoSnapshot.RestoreEmptiedTrash -> {
                    store.notes.update { current -> current + snapshot.notes }
                    store.activeView.set(NoteViewFilter.Trash)
                    store.activeNotebook.set(snapshot.previousNotebook)
                    store.selectedNoteId.set(snapshot.notes.firstOrNull()?.id)
                    val n = snapshot.notes.size
                    showToast(store, message = "Restored $n trashed note${if (n == 1) "" else "s"}", undo = null)
                }

                null -> store.toast.update { it.copy(visible = false) }
            }
        }

        MochiIntent.DismissToast -> {
            store.toast.update { it.copy(visible = false, undoSnapshot = null) }
        }

        is MochiIntent.UpdateChecklistDraft -> {
            store.checklistDraft.set(intent.text.take(MAX_CHECKLIST_TEXT_LENGTH))
        }

        MochiIntent.AddChecklistItem -> {
            val clean = store.checklistDraft.value.trim().take(MAX_CHECKLIST_TEXT_LENGTH)
            if (clean.isNotEmpty()) {
                val seq = store.nextItemSeq.value
                val newItemId = "chk-$seq"
                val added = mutateSelectedEditableNote(store, bumpClock = true) { note, now ->
                    note.copy(
                        checklist = note.checklist + ChecklistItem(id = newItemId, text = clean, done = false),
                        updatedAtMs = now,
                    )
                }
                if (added) {
                    store.nextItemSeq.set(seq + 1)
                    store.checklistDraft.set("")
                }
            }
        }

        is MochiIntent.ToggleChecklistItem -> {
            mutateSelectedEditableNote(store, bumpClock = true) { note, now ->
                note.copy(
                    checklist = note.checklist.map { item ->
                        if (item.id == intent.itemId) item.copy(done = intent.done) else item
                    },
                    updatedAtMs = now,
                )
            }
        }

        is MochiIntent.RemoveChecklistItem -> {
            mutateSelectedEditableNote(store, bumpClock = true) { note, now ->
                note.copy(
                    checklist = note.checklist.filterNot { it.id == intent.itemId },
                    updatedAtMs = now,
                )
            }
        }

        is MochiIntent.UpdateTagDraft -> {
            store.tagDraft.set(intent.text.take(MAX_TAG_LENGTH + 2))
        }

        MochiIntent.AddTag -> {
            val clean = normalizeTag(store.tagDraft.value)
            val current = selectedEditableNote(store)
            when {
                current == null -> Unit
                clean.isEmpty() -> store.tagDraft.set("")
                clean in current.tags -> {
                    store.tagDraft.set("")
                    showToast(store, message = "Tag #$clean is already on this note", undo = null)
                }
                else -> {
                    mutateSelectedEditableNote(store, bumpClock = true) { note, now ->
                        note.copy(
                            tags = note.tags + clean,
                            updatedAtMs = now,
                        )
                    }
                    store.tagDraft.set("")
                }
            }
        }

        is MochiIntent.RemoveTag -> {
            val changed = mutateSelectedEditableNote(store, bumpClock = true) { note, now ->
                note.copy(
                    tags = note.tags.filterNot { it == intent.tag },
                    updatedAtMs = now,
                )
            }
            if (changed) {
                val tagFilter = store.activeTag.value
                if (tagFilter != null && store.notes.value.none { !it.trashed && tagFilter in it.tags }) {
                    store.activeTag.set(null)
                }
            }
        }

        is MochiIntent.SetThemeMode -> {
            store.themeMode.set(intent.mode)
        }
    }
    emptyList()
}

private fun WriteScope.tickClock(store: MochiStore): Long {
    val next = store.clockNowMs.value + 1_000L
    store.clockNowMs.set(next)
    return next
}

private fun WriteScope.selectedEditableNote(store: MochiStore): MochiNote? {
    val id = store.selectedNoteId.value ?: return null
    return store.notes.value.firstOrNull { it.id == id && !it.trashed }
}

private fun WriteScope.mutateSelectedEditableNote(
    store: MochiStore,
    bumpClock: Boolean,
    transform: (MochiNote, Long) -> MochiNote,
): Boolean {
    val target = selectedEditableNote(store) ?: return false
    val now = if (bumpClock) tickClock(store) else store.clockNowMs.value
    store.notes.update { list ->
        list.map { n -> if (n.id == target.id) transform(n, now) else n }
    }
    return true
}

private fun WriteScope.toggleNoteFlag(
    store: MochiStore,
    noteId: String,
    transform: (MochiNote, Long) -> MochiNote,
) {
    val target = store.notes.value.firstOrNull { it.id == noteId && !it.trashed } ?: return
    val now = tickClock(store)
    store.notes.update { list ->
        list.map { n -> if (n.id == target.id) transform(n, now) else n }
    }
    reconcileSelection(store)
}

private fun WriteScope.reconcileSelection(store: MochiStore) {
    val visible = filterAndSortNotes(
        notes = store.notes.value,
        activeView = store.activeView.value,
        activeNotebook = store.activeNotebook.value,
        activeTag = store.activeTag.value,
        searchQuery = store.searchQuery.value,
        sortOrder = store.sortOrder.value,
    )
    val currentId = store.selectedNoteId.value
    if (currentId == null || visible.none { it.id == currentId }) {
        store.selectedNoteId.set(visible.firstOrNull()?.id)
        store.checklistDraft.set("")
        store.tagDraft.set("")
    }
}

private fun WriteScope.showToast(
    store: MochiStore,
    message: String,
    undo: TrashUndoSnapshot?,
) {
    val seq = store.toast.value.sequence + 1L
    store.toast.set(
        MochiToastState(
            sequence = seq,
            visible = true,
            message = message,
            undoSnapshot = undo,
        ),
    )
}
