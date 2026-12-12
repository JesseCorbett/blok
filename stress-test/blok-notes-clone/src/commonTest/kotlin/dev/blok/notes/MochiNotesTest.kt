package dev.blok.notes

import dev.blok.notes.model.DeleteModalAction
import dev.blok.notes.model.MAX_NOTE_TITLE_LENGTH
import dev.blok.notes.model.MobilePane
import dev.blok.notes.model.MochiAppBlok
import dev.blok.notes.model.MochiIntent
import dev.blok.notes.model.MochiIntentCodec
import dev.blok.notes.model.NoteColor
import dev.blok.notes.model.NoteLayout
import dev.blok.notes.model.NoteSortOrder
import dev.blok.notes.model.NoteViewFilter
import dev.blok.notes.model.NotebookId
import dev.blok.notes.model.normalizeTag
import dev.blok.notes.theme.MochiTheme
import dev.blok.runtime.BlokSession
import dev.blok.runtime.ChaosRequestDto
import dev.blok.spec.SemanticAuditor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MochiNotesTest {

    @Test
    fun mochiThemePassesAllOklchAndApcaContrastAudits() {
        val checks = MochiTheme.spec.auditAllTokenContrasts()
        assertTrue(
            checks.all { it.passed },
            "Expected all MochiTheme contrast checks to pass, failures=${checks.filterNot { it.passed }}",
        )
    }

    @Test
    fun seededWorkspaceMatchesPhase1ReferenceStateAndCounters() {
        val session = BlokSession(MochiAppBlok.definition)
        val store = session.store

        session.chronicle.readNow {
            assertEquals(6, store.allNotesCount.value)
            assertEquals(2, store.pinnedCount.value)
            assertEquals(3, store.favoritesCount.value)
            assertEquals(0, store.trashCount.value)
            assertEquals(2, store.personalCount.value)
            assertEquals(2, store.ideasCount.value)
            assertEquals(1, store.recipesCount.value)
            assertEquals(1, store.studyCount.value)
            assertEquals("note-sunday-routine", store.selectedNoteId.value)
            assertEquals(2, store.pinnedGroupNotes.value.size)
            assertEquals(4, store.otherGroupNotes.value.size)
            assertEquals(11, store.dailyJarSummary.value.completedTasks)
            assertEquals(21, store.dailyJarSummary.value.totalTasks)
            assertEquals(52, store.dailyJarSummary.value.progressPct)
            assertEquals("52% complete \u2014 10 left to go!", store.dailyJarSummary.value.caption)
        }
    }

    @Test
    fun normalizeTagMatchesSlugRules() {
        assertEquals("self-care", normalizeTag("  ##Self   Care!! "))
        assertEquals("app-idea", normalizeTag("App Idea"))
        assertEquals("", normalizeTag("   ###   "))
        assertEquals("a".repeat(26), normalizeTag("a".repeat(40)))
    }

    @Test
    fun noteLifecycleViewsFiltersTrashUndoChecklistAndTagsTransitionCleanly() {
        val session = BlokSession(MochiAppBlok.definition)
        val store = session.store

        // Filter by Favorites & search & Cozy Grid
        assertTrue(session.dispatch(MochiIntent.SelectView(NoteViewFilter.Favorites)).accepted)
        session.chronicle.readNow {
            assertEquals(3, store.filteredNotes.value.size)
        }
        assertTrue(session.dispatch(MochiIntent.SetSearchQuery("mochi")).accepted)
        session.chronicle.readNow {
            assertEquals(1, store.filteredNotes.value.size)
            assertEquals("note-strawberry-mochi", store.selectedNoteId.value)
        }
        assertTrue(session.dispatch(MochiIntent.SetLayout(NoteLayout.Grid)).accepted)
        assertTrue(session.dispatch(MochiIntent.SetSortOrder(NoteSortOrder.Title)).accepted)
        assertTrue(session.dispatch(MochiIntent.ResetFilters).accepted)

        // Create a new note and customize it
        assertTrue(session.dispatch(MochiIntent.SelectNotebook(NotebookId.Study)).accepted)
        assertTrue(session.dispatch(MochiIntent.CreateNote).accepted)
        val createdId = session.chronicle.readNow {
            val id = assertNotNull(store.selectedNoteId.value)
            assertEquals(NotebookId.Study, store.selectedNoteNotebook.value)
            assertEquals(NoteColor.Lavender, store.selectedNoteColor.value)
            assertEquals(MobilePane.Editor, store.mobilePane.value)
            assertEquals(7, store.allNotesCount.value)
            id
        }

        // Update title, body, checklist, and tags (including duplicate warning toast)
        assertTrue(session.dispatch(MochiIntent.UpdateSelectedTitle("X".repeat(200))).accepted)
        session.chronicle.readNow {
            assertEquals(MAX_NOTE_TITLE_LENGTH, store.selectedNoteTitle.value.length)
        }
        assertTrue(session.dispatch(MochiIntent.UpdateSelectedTitle("Tea Ceremony Notes")).accepted)
        assertTrue(session.dispatch(MochiIntent.UpdateChecklistDraft("Warm the chawan")).accepted)
        assertTrue(session.dispatch(MochiIntent.AddChecklistItem).accepted)
        session.chronicle.readNow {
            val note = assertNotNull(store.selectedNote.value)
            assertEquals(1, note.checklist.size)
            assertFalse(note.checklist.single().done)
        }
        val itemId = session.chronicle.readNow { store.selectedNoteChecklist.value.single().id }
        assertTrue(session.dispatch(MochiIntent.ToggleChecklistItem(itemId, true)).accepted)
        session.chronicle.readNow {
            assertTrue(store.selectedNoteChecklist.value.single().done)
        }
        assertTrue(session.dispatch(MochiIntent.UpdateTagDraft("#Matcha   Ceremony")).accepted)
        assertTrue(session.dispatch(MochiIntent.AddTag).accepted)
        assertTrue(session.dispatch(MochiIntent.UpdateTagDraft("matcha-ceremony")).accepted)
        assertTrue(session.dispatch(MochiIntent.AddTag).accepted)
        session.chronicle.readNow {
            assertEquals(listOf("matcha-ceremony"), store.selectedNoteTags.value)
            assertTrue(store.isToastVisible.value)
            assertEquals("Tag #matcha-ceremony is already on this note", store.toastMessage.value)
        }

        // Trash note via modal -> Undo toast restores it
        assertTrue(session.dispatch(MochiIntent.RequestDeleteSelectedNote).accepted)
        session.chronicle.readNow {
            assertTrue(store.isDeleteModalOpen.value)
            assertTrue(store.pendingModalAction.value is DeleteModalAction.TrashNote)
        }
        assertTrue(session.dispatch(MochiIntent.ConfirmDeleteModal).accepted)
        session.chronicle.readNow {
            assertFalse(store.isDeleteModalOpen.value)
            assertEquals(1, store.trashCount.value)
            assertTrue(store.hasToastUndo.value)
        }
        assertTrue(session.dispatch(MochiIntent.TriggerToastUndo).accepted)
        session.chronicle.readNow {
            assertEquals(0, store.trashCount.value)
            assertEquals(createdId, store.selectedNoteId.value)
            assertFalse(store.hasToastUndo.value)
        }

        // Trash again -> Trash view -> Empty Trash blocked before trashed, allowed when trashed
        assertTrue(session.dispatch(MochiIntent.RequestDeleteSelectedNote).accepted)
        assertTrue(session.dispatch(MochiIntent.ConfirmDeleteModal).accepted)
        assertTrue(session.dispatch(MochiIntent.SelectView(NoteViewFilter.Trash)).accepted)
        assertTrue(session.dispatch(MochiIntent.RequestEmptyTrash).accepted)
        assertTrue(session.dispatch(MochiIntent.ConfirmDeleteModal).accepted)
        session.chronicle.readNow {
            assertEquals(0, store.trashCount.value)
            assertNull(store.selectedNoteId.value)
        }
        // Empty Trash is now invariant-rejected when trash is empty, and Undo restores trashed note
        assertFalse(session.dispatch(MochiIntent.RequestEmptyTrash).accepted)
        assertTrue(session.dispatch(MochiIntent.TriggerToastUndo).accepted)
        session.chronicle.readNow {
            assertEquals(1, store.trashCount.value)
        }
    }

    @Test
    fun intentCodecRoundTripsSampleIntents() {
        val samples: List<MochiIntent> = listOf(
            MochiIntent.CreateNote,
            MochiIntent.SelectView(NoteViewFilter.Pinned),
            MochiIntent.SelectNotebook(NotebookId.Recipes),
            MochiIntent.ToggleTagFilter("weekend"),
            MochiIntent.SetSortOrder(NoteSortOrder.Title),
            MochiIntent.SetLayout(NoteLayout.Grid),
            MochiIntent.SetSelectedColor(NoteColor.Mint),
            MochiIntent.ToggleChecklistItem("sr-1", false),
            MochiIntent.RequestEmptyTrash,
            MochiIntent.TriggerToastUndo,
        )
        for (intent in samples) {
            val name = MochiIntentCodec.intentName(intent)
            val json = MochiIntentCodec.encodePayload(intent)
            val decoded = MochiIntentCodec.decode(name, json)
            assertEquals(intent, decoded)
        }
    }

    @Test
    fun semanticAuditorAndChaosExplorerVerifyCompleteProjectionCompliance() {
        val session = BlokSession(MochiAppBlok.definition)
        val initialAudit = SemanticAuditor.auditAllProjections(session.instance)
        for ((proj, report) in initialAudit) {
            assertTrue(
                report.passed,
                "Projection ${proj.value} failed SemanticAuditor: ${report.violations}",
            )
        }

        val chaosReport = session.runChaos(
            ChaosRequestDto(timelines = 40, stepsPerTimeline = 25, seed = 20261211L),
        )
        assertTrue(chaosReport.passed, "ChaosExplorer failed: ${chaosReport.failure}")
        assertEquals(40, chaosReport.timelinesExplored)
        assertTrue(chaosReport.acceptedIntents > 0)
        assertTrue(chaosReport.uniqueStatesVisited > 1)
    }
}
