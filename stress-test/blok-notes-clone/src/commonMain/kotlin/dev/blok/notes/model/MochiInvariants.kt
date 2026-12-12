package dev.blok.notes.model

import dev.blok.chronicle.Chronicle
import dev.blok.chronicle.InvariantVerdict

/**
 * Registers domain invariants on [chronicle] for Mochi Notes.
 *
 * These invariants enforce structural consistency across every MVCC transaction and automatically
 * drive [dev.blok.chronicle.SimulatedGuard] readiness on guarded controls (such as Empty Trash,
 * Restore Note, Duplicate Note, and Delete Modal confirmation).
 */
internal fun registerMochiInvariants(chronicle: Chronicle, store: MochiStore) {
    chronicle.registerInvariant(
        id = "notes.unique-ids",
        description = "Every note must have a unique non-blank identifier",
    ) {
        val list = store.notes.value
        if (list.any { it.id.isBlank() } || list.map { it.id }.distinct().size != list.size) {
            InvariantVerdict.Fail("Duplicate or blank note ID detected.")
        } else {
            InvariantVerdict.Pass
        }
    }

    chronicle.registerInvariant(
        id = "notes.title-limit",
        description = "Note title length must not exceed $MAX_NOTE_TITLE_LENGTH characters",
    ) {
        val offending = store.notes.value.firstOrNull { it.title.length > MAX_NOTE_TITLE_LENGTH }
        if (offending != null) {
            InvariantVerdict.Fail("Note '${offending.id}' title exceeds $MAX_NOTE_TITLE_LENGTH characters.")
        } else {
            InvariantVerdict.Pass
        }
    }

    chronicle.registerInvariant(
        id = "notes.trashed-never-pinned",
        description = "Trashed notes must never remain pinned",
    ) {
        val pinnedTrash = store.notes.value.firstOrNull { it.trashed && it.pinned }
        if (pinnedTrash != null) {
            InvariantVerdict.Fail("Trashed note '${pinnedTrash.id}' cannot stay pinned.")
        } else {
            InvariantVerdict.Pass
        }
    }

    chronicle.registerInvariant(
        id = "notes.unique-normalized-tags",
        description = "Tags within a single note must be non-blank, normalized, and unique",
    ) {
        for (note in store.notes.value) {
            if (note.tags.any { it.isBlank() } || note.tags.distinct().size != note.tags.size) {
                return@registerInvariant InvariantVerdict.Fail("Note '${note.id}' has duplicate or blank tags.")
            }
        }
        InvariantVerdict.Pass
    }

    chronicle.registerInvariant(
        id = "notes.unique-checklist-ids",
        description = "Checklist item IDs within a single note must be distinct",
    ) {
        for (note in store.notes.value) {
            if (note.checklist.any { it.id.isBlank() } || note.checklist.map { it.id }.distinct().size != note.checklist.size) {
                return@registerInvariant InvariantVerdict.Fail("Note '${note.id}' contains duplicate or blank checklist IDs.")
            }
        }
        InvariantVerdict.Pass
    }

    chronicle.registerInvariant(
        id = "modal.action-valid",
        description = "Pending confirmation modal must reference a valid existing note or non-empty trash",
    ) {
        when (val action = store.pendingModalAction.value) {
            is DeleteModalAction.TrashNote -> {
                val target = store.notes.value.firstOrNull { it.id == action.noteId }
                if (target == null || target.trashed) {
                    InvariantVerdict.Fail("Cannot trash missing or already-trashed note '${action.noteId}'.")
                } else {
                    InvariantVerdict.Pass
                }
            }
            is DeleteModalAction.DeleteForever -> {
                val target = store.notes.value.firstOrNull { it.id == action.noteId }
                if (target == null || !target.trashed) {
                    InvariantVerdict.Fail("Cannot permanently delete non-trashed or missing note '${action.noteId}'.")
                } else {
                    InvariantVerdict.Pass
                }
            }
            DeleteModalAction.EmptyTrash -> {
                if (store.notes.value.none { it.trashed }) {
                    InvariantVerdict.Fail("Trash is already empty.")
                } else {
                    InvariantVerdict.Pass
                }
            }
            null -> InvariantVerdict.Pass
        }
    }

    chronicle.registerInvariant(
        id = "toast.undo-valid",
        description = "Undo toast snapshot must remain consistent with current notes collection",
    ) {
        when (val undo = store.toast.value.undoSnapshot) {
            is TrashUndoSnapshot.RestoreTrashedNote -> {
                val target = store.notes.value.firstOrNull { it.id == undo.noteId }
                if (target == null || !target.trashed) {
                    return@registerInvariant InvariantVerdict.Fail("Undo snapshot target '${undo.noteId}' is no longer in Trash.")
                }
            }
            is TrashUndoSnapshot.RestoreDeletedForever -> {
                if (store.notes.value.any { it.id == undo.note.id }) {
                    return@registerInvariant InvariantVerdict.Fail("Deleted note '${undo.note.id}' already exists.")
                }
            }
            is TrashUndoSnapshot.RestoreEmptiedTrash -> {
                if (undo.notes.isEmpty() || undo.notes.any { snap -> store.notes.value.any { it.id == snap.id } }) {
                    return@registerInvariant InvariantVerdict.Fail("Empty-trash undo snapshot is invalid.")
                }
            }
            null -> Unit
        }
        InvariantVerdict.Pass
    }
}
