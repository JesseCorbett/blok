package dev.blok.notes.model

import kotlinx.serialization.Serializable

/** Deterministic seed reference timestamp matching SSR + initial JS hydration cleanly. */
const val SEED_NOW_MS: Long = 1_765_440_000_000L

private const val MINUTE_MS: Long = 60_000L
private const val HOUR_MS: Long = 60 * MINUTE_MS
private const val DAY_MS: Long = 24 * HOUR_MS

/** Maximum character length enforced on note titles (`maxlength="140"`). */
const val MAX_NOTE_TITLE_LENGTH: Int = 140

/** Maximum character length enforced on checklist draft/items (`maxlength="160"`). */
const val MAX_CHECKLIST_TEXT_LENGTH: Int = 160

/** Maximum character length enforced on normalized tag slugs. */
const val MAX_TAG_LENGTH: Int = 26

/**
 * Six pastel surface palettes matching Mochi Notes card and editor paper themes.
 *
 * @property slug Stable lowercase key (`butter`, `peach`, `blush`, `lavender`, `mint`, `sky`).
 * @property displayName Human-readable color name shown in swatch labels and accessibility descriptions.
 * @property customToneKey Custom tone identifier registered on [dev.blok.notes.theme.MochiThemeSpec].
 */
@Serializable
enum class NoteColor(
    val slug: String,
    val displayName: String,
    val customToneKey: String,
) {
    Butter("butter", "Butter", "mochi-butter"),
    Peach("peach", "Peach", "mochi-peach"),
    Blush("blush", "Blush", "mochi-blush"),
    Lavender("lavender", "Lavender", "mochi-lavender"),
    Mint("mint", "Mint", "mochi-mint"),
    Sky("sky", "Sky", "mochi-sky"),
}

/**
 * Four Mochi Notes notebooks with default pastel assignment for newly created notes.
 *
 * @property slug Stable lowercase notebook key.
 * @property label Human-readable notebook name.
 * @property defaultColor Default [NoteColor] assigned when creating a note inside this notebook.
 * @property customToneKey Custom tone identifier registered on [dev.blok.notes.theme.MochiThemeSpec].
 */
@Serializable
enum class NotebookId(
    val slug: String,
    val label: String,
    val defaultColor: NoteColor,
    val customToneKey: String,
) {
    Personal("personal", "Personal", NoteColor.Blush, "notebook-personal"),
    Ideas("ideas", "Ideas", NoteColor.Butter, "notebook-ideas"),
    Recipes("recipes", "Recipes", NoteColor.Peach, "notebook-recipes"),
    Study("study", "Study", NoteColor.Lavender, "notebook-study"),
}

/** Primary sidebar view filters. */
@Serializable
enum class NoteViewFilter(val slug: String, val label: String) {
    All("all", "All Notes"),
    Pinned("pinned", "Pinned"),
    Favorites("favorites", "Favorites"),
    Trash("trash", "Trash"),
}

/** Supported sorting orders for the middle note list pane. */
@Serializable
enum class NoteSortOrder(val slug: String, val label: String) {
    Updated("updated", "Recently Updated"),
    Created("created", "Newest Created"),
    Title("title", "Title (A\u2013Z)"),
}

/** List vs Cozy Grid layout toggle for the note cards collection. */
@Serializable
enum class NoteLayout(val slug: String, val label: String) {
    List("list", "List View"),
    Grid("grid", "Cozy Grid"),
}

/** Active mobile pane (`<= 900px`) when switching between List and Editor views. */
@Serializable
enum class MobilePane {
    List,
    Editor,
}

/**
 * Typed confirmation modal targets supported by Mochi Notes.
 */
@Serializable
sealed interface DeleteModalAction {
    /** Move the identified active note to Trash (reversible via Undo toast or Restore). */
    @Serializable
    data class TrashNote(val noteId: String) : DeleteModalAction

    /** Permanently erase a note that is already in Trash. */
    @Serializable
    data class DeleteForever(val noteId: String) : DeleteModalAction

    /** Permanently erase every note currently in Trash. */
    @Serializable
    data object EmptyTrash : DeleteModalAction
}

/**
 * Single checklist item stored inside a [MochiNote].
 */
@Serializable
data class ChecklistItem(
    val id: String,
    val text: String,
    val done: Boolean = false,
)

/**
 * Domain model for a single Mochi note.
 */
@Serializable
data class MochiNote(
    val id: String,
    val title: String,
    val body: String,
    val notebook: NotebookId,
    val color: NoteColor,
    val pinned: Boolean = false,
    val favorite: Boolean = false,
    val trashed: Boolean = false,
    val tags: List<String> = emptyList(),
    val checklist: List<ChecklistItem> = emptyList(),
    val createdAtMs: Long,
    val updatedAtMs: Long,
)

/**
 * Serializable snapshot enabling deterministic MVCC Undo across Trash, Delete Forever, and Empty Trash.
 */
@Serializable
sealed interface TrashUndoSnapshot {
    @Serializable
    data class RestoreTrashedNote(
        val noteId: String,
        val noteTitle: String,
        val previousSelectedNoteId: String?,
        val previousView: NoteViewFilter,
        val previousPinned: Boolean,
        val previousUpdatedAtMs: Long,
    ) : TrashUndoSnapshot

    @Serializable
    data class RestoreDeletedForever(
        val note: MochiNote,
        val insertIndex: Int,
        val previousSelectedNoteId: String?,
        val previousView: NoteViewFilter,
        val previousNotebook: NotebookId?,
    ) : TrashUndoSnapshot

    @Serializable
    data class RestoreEmptiedTrash(
        val notes: List<MochiNote>,
        val previousView: NoteViewFilter,
        val previousNotebook: NotebookId?,
    ) : TrashUndoSnapshot
}

/**
 * State of the single floating Undo / feedback toast banner.
 */
@Serializable
data class MochiToastState(
    val sequence: Long = 0L,
    val visible: Boolean = false,
    val message: String = "",
    val undoSnapshot: TrashUndoSnapshot? = null,
) {
    val hasUndo: Boolean get() = undoSnapshot != null
}

/** Aggregated tag badge entry sorted for sidebar display. */
@Serializable
data class TagCountEntry(
    val tag: String,
    val count: Int,
)

/** Aggregated metrics & encouragement copy for the sidebar Daily Mochi Jar card. */
@Serializable
data class DailyJarSummary(
    val activeNotesCount: Int,
    val completedTasks: Int,
    val totalTasks: Int,
    val progressPct: Int,
    val caption: String,
)

/** Presentation summary for the middle note list pane header. */
@Serializable
data class NoteListHeaderSummary(
    val heading: String,
    val countLabel: String,
    val hasActiveFilter: Boolean,
    val canEmptyTrash: Boolean,
)

/** Presentation copy for the delete confirmation modal. */
@Serializable
data class DeleteModalCopy(
    val title: String,
    val body: String,
    val confirmLabel: String,
)

/**
 * Normalizes user-entered tag text into a clean lowercase slug (at most [MAX_TAG_LENGTH] chars),
 * stripping leading `#`, turning internal whitespace runs into hyphens, and dropping non-slug glyphs.
 */
fun normalizeTag(raw: String): String {
    val trimmed = raw.trim().dropWhile { it == '#' }.trim()
    if (trimmed.isEmpty()) return ""
    val sb = StringBuilder(trimmed.length)
    var prevWasDash = false
    for (ch in trimmed) {
        when {
            ch.isWhitespace() -> {
                if (sb.isNotEmpty() && !prevWasDash) {
                    sb.append('-')
                    prevWasDash = true
                }
            }
            ch.isLetterOrDigit() || ch == '_' || ch == '-' -> {
                sb.append(ch.lowercaseChar())
                prevWasDash = ch == '-'
            }
        }
    }
    return sb.toString().trim('-').take(MAX_TAG_LENGTH)
}

/** Counts whitespace-delimited words in [text]. */
fun countWords(text: String): Int {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return 0
    var count = 0
    var inWord = false
    for (ch in trimmed) {
        if (ch.isWhitespace()) {
            inWord = false
        } else if (!inWord) {
            inWord = true
            count++
        }
    }
    return count
}

/** Formats a relative elapsed time label against [nowMs] (`"Just now"`, `"14m ago"`, `"2h ago"`, `"3d ago"`). */
fun formatRelativeTime(timestampMs: Long, nowMs: Long): String {
    val diff = (nowMs - timestampMs).coerceAtLeast(0L)
    if (diff < 45_000L) return "Just now"
    val mins = diff / MINUTE_MS
    if (mins < 60L) return "${mins}m ago"
    val hours = diff / HOUR_MS
    if (hours < 24L) return "${hours}h ago"
    val days = diff / DAY_MS
    if (days < 30L) return "${days}d ago"
    val months = (days / 30L).coerceAtLeast(1L)
    return "${months}mo ago"
}

/** Produces a clean card excerpt matching reference `app.js` `getNoteExcerpt`. */
fun buildNoteExcerpt(note: MochiNote): String {
    val collapsedBody = note.body
        .trim()
        .replace(Regex("\\s+"), " ")
    if (collapsedBody.isNotEmpty()) {
        return collapsedBody
    }
    if (note.checklist.isNotEmpty()) {
        return note.checklist.joinToString(" \u00b7 ") { item ->
            val mark = if (item.done) "\u2713" else "\u25cb"
            "$mark ${item.text}"
        }
    }
    return "Empty note \u2014 tap to add thoughts or tasks"
}

/** Rounded completion percentage (`Math.round` semantics, matching reference `app.js`). */
fun computeJarProgressPct(completedTasks: Int, totalTasks: Int): Int =
    if (totalTasks <= 0) 0 else ((completedTasks * 200 + totalTasks) / (2 * totalTasks)).coerceIn(0, 100)

/** Produces the sidebar Daily Mochi Jar caption, copied verbatim from reference `app.js` L624-636. */
fun computeDailyJarCaption(activeNotes: Int, completedTasks: Int, totalTasks: Int): String {
    val pct = computeJarProgressPct(completedTasks, totalTasks)
    val remaining = totalTasks - completedTasks
    return when {
        activeNotes == 0 -> "Jot down your first sweet note!"
        totalTasks == 0 -> "Add checklist tasks to track progress!"
        completedTasks == totalTasks -> "All $totalTasks tasks done \u2014 mochi-tastic!"
        pct >= 50 -> "$pct% complete \u2014 $remaining left to go!"
        else -> "$remaining task${if (remaining == 1) "" else "s"} waiting in your jar."
    }
}

/** Resolves deterministic cyclic palette slot index (`0..4`) for tag badges. */
fun tagPaletteIndex(tag: String): Int {
    val hash = tag.fold(0) { acc, ch -> (acc * 31 + ch.code) and 0x7FFF_FFFF }
    return hash % 5
}

/** Creates the 6 seeded Mochi Notes, copied verbatim from reference `app.js` `createSampleNotes`. */
fun createSeedNotes(baseNowMs: Long = SEED_NOW_MS): List<MochiNote> = listOf(
    MochiNote(
        id = "note-sunday-routine",
        title = "Sunday Morning Slow Routine",
        body = "Ease into the weekend without checking messages first thing. Brew warm hojicha, stretch near the sunny window, and pick one cozy chapter to read.",
        notebook = NotebookId.Personal,
        color = NoteColor.Blush,
        pinned = true,
        favorite = true,
        tags = listOf("morning", "self-care", "weekend"),
        checklist = listOf(
            ChecklistItem("chk-101", "Brew roasted hojicha latte", done = true),
            ChecklistItem("chk-102", "10-minute sunny window stretch", done = true),
            ChecklistItem("chk-103", "Water the windowsill pothos", done = false),
            ChecklistItem("chk-104", "Write 3 gratitude lines", done = false),
        ),
        createdAtMs = baseNowMs - 4 * DAY_MS,
        updatedAtMs = baseNowMs - 14 * MINUTE_MS,
    ),
    MochiNote(
        id = "note-strawberry-mochi",
        title = "Strawberry Daifuku Mochi",
        body = "Soft, pillowy glutinous rice dough wrapped around sweet red bean paste and fresh strawberries. Dust hands lightly with potato starch while shaping.",
        notebook = NotebookId.Recipes,
        color = NoteColor.Peach,
        pinned = true,
        favorite = true,
        tags = listOf("dessert", "japanese", "baking"),
        checklist = listOf(
            ChecklistItem("chk-201", "Hull & pat dry 6 ripe strawberries", done = true),
            ChecklistItem("chk-202", "Roll sweet anko paste into 20g balls", done = true),
            ChecklistItem("chk-203", "Steam shiratamako batter (2 min)", done = true),
            ChecklistItem("chk-204", "Wrap & chill for 15 minutes", done = true),
        ),
        createdAtMs = baseNowMs - 6 * DAY_MS,
        updatedAtMs = baseNowMs - 52 * MINUTE_MS,
    ),
    MochiNote(
        id = "note-stationery-shop",
        title = "Cozy Stationery Shop Concepts",
        body = "Brainstorming seasonal sticker sheets and pastel memo pads inspired by Japanese bakeries \u2014 cream puffs, melonpan, matcha rolls, and sleepy cat stamps.",
        notebook = NotebookId.Ideas,
        color = NoteColor.Butter,
        pinned = false,
        favorite = true,
        tags = listOf("design", "app-idea", "weekend"),
        checklist = listOf(
            ChecklistItem("chk-301", "Sketch 4 pastel bakery mascots", done = true),
            ChecklistItem("chk-302", "Test matte vs glossy sticker paper", done = false),
            ChecklistItem("chk-303", "Pick 6 signature pastel inks", done = false),
        ),
        createdAtMs = baseNowMs - 2 * HOUR_MS,
        updatedAtMs = baseNowMs - 2 * HOUR_MS,
    ),
    MochiNote(
        id = "note-oklch-contrast",
        title = "OKLCH Color Contrast Notes",
        body = "Perceptual lightness (L) in OKLCH stays steady across hues, making pastel card palettes far easier to pair with crisp cocoa ink without muddy midtones.",
        notebook = NotebookId.Study,
        color = NoteColor.Lavender,
        pinned = false,
        favorite = false,
        tags = listOf("study", "design"),
        checklist = listOf(
            ChecklistItem("chk-401", "Verify WCAG AA 4.5:1 on tag pills", done = true),
            ChecklistItem("chk-402", "Compare APCA Lc on butter & sky cards", done = false),
            ChecklistItem("chk-403", "Document 6-swatch token matrix", done = false),
        ),
        createdAtMs = baseNowMs - 2 * DAY_MS,
        updatedAtMs = baseNowMs - 5 * HOUR_MS,
    ),
    MochiNote(
        id = "note-picnic-basket",
        title = "Botanical Pond Picnic Basket",
        body = "Meet Maya and Leo by the lotus pond around 4:30 PM. Pack the linen picnic blanket, chilled sparkling yuzu, and extra cloth napkins.",
        notebook = NotebookId.Personal,
        color = NoteColor.Mint,
        pinned = false,
        favorite = false,
        tags = listOf("weekend", "picnic"),
        checklist = listOf(
            ChecklistItem("chk-501", "Honeycrisp apples & berries", done = true),
            ChecklistItem("chk-502", "Chilled yuzu sparkling water", done = true),
            ChecklistItem("chk-503", "Baguette & whipped herb butter", done = false),
            ChecklistItem("chk-504", "Pack plaid picnic blanket", done = false),
        ),
        createdAtMs = baseNowMs - 3 * DAY_MS,
        updatedAtMs = baseNowMs - 1 * DAY_MS,
    ),
    MochiNote(
        id = "note-rainy-reading",
        title = "Rainy Day Reading & Tea List",
        body = "Cozy novellas and essays to curl up with next time it pours outside. Keep a pressed clover bookmark tucked inside the dust jacket.",
        notebook = NotebookId.Ideas,
        color = NoteColor.Sky,
        pinned = false,
        favorite = false,
        tags = listOf("reading", "self-care"),
        checklist = listOf(
            ChecklistItem("chk-601", "Before the Coffee Gets Cold", done = true),
            ChecklistItem("chk-602", "Days at the Morisaki Bookshop", done = false),
            ChecklistItem("chk-603", "Steep jasmine silver needle tea", done = false),
        ),
        createdAtMs = baseNowMs - 1 * DAY_MS,
        updatedAtMs = baseNowMs - 3 * DAY_MS,
    ),
)
