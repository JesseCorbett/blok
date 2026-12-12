(() => {
  'use strict';

  const STORAGE_KEY = 'mochi_notes_app_v1';

  const COLORS = ['butter', 'peach', 'blush', 'lavender', 'mint', 'sky'];

  const NOTEBOOKS = {
    personal: { label: 'Personal', defaultColor: 'blush' },
    ideas: { label: 'Ideas', defaultColor: 'butter' },
    recipes: { label: 'Recipes', defaultColor: 'peach' },
    study: { label: 'Study', defaultColor: 'lavender' }
  };

  const VIEW_LABELS = {
    all: 'All Notes',
    pinned: 'Pinned',
    favorites: 'Favorites',
    trash: 'Trash'
  };

  const VALID_VIEWS = new Set(Object.keys(VIEW_LABELS));
  const VALID_SORTS = new Set(['updated', 'created', 'title']);
  const VALID_LAYOUTS = new Set(['list', 'grid']);

  const MINUTE = 60 * 1000;
  const HOUR = 60 * MINUTE;
  const DAY = 24 * HOUR;

  let idCounter = 0;

  function createId(prefix = 'id') {
    idCounter += 1;
    if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
      return `${prefix}-${crypto.randomUUID().slice(0, 8)}`;
    }
    return `${prefix}-${Date.now().toString(36)}-${idCounter.toString(36)}-${Math.random().toString(36).slice(2, 6)}`;
  }

  function createSampleNotes(now = Date.now()) {
    return [
      {
        id: 'note-sunday-routine',
        title: 'Sunday Morning Slow Routine',
        body: 'Ease into the weekend without checking messages first thing. Brew warm hojicha, stretch near the sunny window, and pick one cozy chapter to read.',
        notebook: 'personal',
        color: 'blush',
        pinned: true,
        favorite: true,
        trashed: false,
        trashedAt: null,
        createdAt: now - 4 * DAY,
        updatedAt: now - 14 * MINUTE,
        checklist: [
          { id: 'chk-101', text: 'Brew roasted hojicha latte', done: true },
          { id: 'chk-102', text: '10-minute sunny window stretch', done: true },
          { id: 'chk-103', text: 'Water the windowsill pothos', done: false },
          { id: 'chk-104', text: 'Write 3 gratitude lines', done: false }
        ],
        tags: ['morning', 'self-care', 'weekend']
      },
      {
        id: 'note-strawberry-mochi',
        title: 'Strawberry Daifuku Mochi',
        body: 'Soft, pillowy glutinous rice dough wrapped around sweet red bean paste and fresh strawberries. Dust hands lightly with potato starch while shaping.',
        notebook: 'recipes',
        color: 'peach',
        pinned: true,
        favorite: true,
        trashed: false,
        trashedAt: null,
        createdAt: now - 6 * DAY,
        updatedAt: now - 52 * MINUTE,
        checklist: [
          { id: 'chk-201', text: 'Hull & pat dry 6 ripe strawberries', done: true },
          { id: 'chk-202', text: 'Roll sweet anko paste into 20g balls', done: true },
          { id: 'chk-203', text: 'Steam shiratamako batter (2 min)', done: true },
          { id: 'chk-204', text: 'Wrap & chill for 15 minutes', done: true }
        ],
        tags: ['dessert', 'japanese', 'baking']
      },
      {
        id: 'note-stationery-shop',
        title: 'Cozy Stationery Shop Concepts',
        body: 'Brainstorming seasonal sticker sheets and pastel memo pads inspired by Japanese bakeries — cream puffs, melonpan, matcha rolls, and sleepy cat stamps.',
        notebook: 'ideas',
        color: 'butter',
        pinned: false,
        favorite: true,
        trashed: false,
        trashedAt: null,
        createdAt: now - 2 * HOUR,
        updatedAt: now - 2 * HOUR,
        checklist: [
          { id: 'chk-301', text: 'Sketch 4 pastel bakery mascots', done: true },
          { id: 'chk-302', text: 'Test matte vs glossy sticker paper', done: false },
          { id: 'chk-303', text: 'Pick 6 signature pastel inks', done: false }
        ],
        tags: ['design', 'app-idea', 'weekend']
      },
      {
        id: 'note-oklch-contrast',
        title: 'OKLCH Color Contrast Notes',
        body: 'Perceptual lightness (L) in OKLCH stays steady across hues, making pastel card palettes far easier to pair with crisp cocoa ink without muddy midtones.',
        notebook: 'study',
        color: 'lavender',
        pinned: false,
        favorite: false,
        trashed: false,
        trashedAt: null,
        createdAt: now - 2 * DAY,
        updatedAt: now - 5 * HOUR,
        checklist: [
          { id: 'chk-401', text: 'Verify WCAG AA 4.5:1 on tag pills', done: true },
          { id: 'chk-402', text: 'Compare APCA Lc on butter & sky cards', done: false },
          { id: 'chk-403', text: 'Document 6-swatch token matrix', done: false }
        ],
        tags: ['study', 'design']
      },
      {
        id: 'note-picnic-basket',
        title: 'Botanical Pond Picnic Basket',
        body: 'Meet Maya and Leo by the lotus pond around 4:30 PM. Pack the linen picnic blanket, chilled sparkling yuzu, and extra cloth napkins.',
        notebook: 'personal',
        color: 'mint',
        pinned: false,
        favorite: false,
        trashed: false,
        trashedAt: null,
        createdAt: now - 3 * DAY,
        updatedAt: now - 1 * DAY,
        checklist: [
          { id: 'chk-501', text: 'Honeycrisp apples & berries', done: true },
          { id: 'chk-502', text: 'Chilled yuzu sparkling water', done: true },
          { id: 'chk-503', text: 'Baguette & whipped herb butter', done: false },
          { id: 'chk-504', text: 'Pack plaid picnic blanket', done: false }
        ],
        tags: ['weekend', 'picnic']
      },
      {
        id: 'note-rainy-reading',
        title: 'Rainy Day Reading & Tea List',
        body: 'Cozy novellas and essays to curl up with next time it pours outside. Keep a pressed clover bookmark tucked inside the dust jacket.',
        notebook: 'ideas',
        color: 'sky',
        pinned: false,
        favorite: false,
        trashed: false,
        trashedAt: null,
        createdAt: now - 1 * DAY,
        updatedAt: now - 3 * DAY,
        checklist: [
          { id: 'chk-601', text: 'Before the Coffee Gets Cold', done: true },
          { id: 'chk-602', text: 'Days at the Morisaki Bookshop', done: false },
          { id: 'chk-603', text: 'Steep jasmine silver needle tea', done: false }
        ],
        tags: ['reading', 'self-care']
      }
    ];
  }

  function cloneNote(note) {
    return {
      ...note,
      checklist: Array.isArray(note.checklist) ? note.checklist.map((item) => ({ ...item })) : [],
      tags: Array.isArray(note.tags) ? [...note.tags] : []
    };
  }

  function normalizeTag(raw) {
    if (typeof raw !== 'string') return '';
    return raw
      .trim()
      .replace(/^#+/, '')
      .replace(/\s+/g, '-')
      .replace(/[^\p{L}\p{N}_-]/gu, '')
      .toLowerCase()
      .slice(0, 26);
  }

  function sanitizeNote(raw) {
    if (!raw || typeof raw !== 'object') return null;
    const now = Date.now();
    const notebook = NOTEBOOKS[raw.notebook] ? raw.notebook : 'personal';
    const color = COLORS.includes(raw.color) ? raw.color : NOTEBOOKS[notebook].defaultColor;
    const checklist = Array.isArray(raw.checklist)
      ? raw.checklist
          .filter((item) => item && typeof item.text === 'string' && item.text.trim().length > 0)
          .map((item) => ({
            id: typeof item.id === 'string' && item.id ? item.id : createId('chk'),
            text: item.text.trim(),
            done: Boolean(item.done)
          }))
      : [];

    const tagSet = new Set();
    const tags = [];
    if (Array.isArray(raw.tags)) {
      for (const entry of raw.tags) {
        const normalized = normalizeTag(entry);
        if (normalized && !tagSet.has(normalized)) {
          tagSet.add(normalized);
          tags.push(normalized);
        }
      }
    }

    return {
      id: typeof raw.id === 'string' && raw.id ? raw.id : createId('note'),
      title: typeof raw.title === 'string' ? raw.title : '',
      body: typeof raw.body === 'string' ? raw.body : '',
      notebook,
      color,
      pinned: Boolean(raw.pinned),
      favorite: Boolean(raw.favorite),
      trashed: Boolean(raw.trashed),
      trashedAt: typeof raw.trashedAt === 'number' ? raw.trashedAt : null,
      createdAt: typeof raw.createdAt === 'number' ? raw.createdAt : now,
      updatedAt: typeof raw.updatedAt === 'number' ? raw.updatedAt : now,
      checklist,
      tags
    };
  }

  function readPersistedState() {
    try {
      const raw = window.localStorage.getItem(STORAGE_KEY);
      if (!raw) return null;
      const parsed = JSON.parse(raw);
      if (!parsed || !Array.isArray(parsed.notes)) return null;
      const notes = parsed.notes.map(sanitizeNote).filter(Boolean);
      return {
        notes,
        selectedNoteId: typeof parsed.selectedNoteId === 'string' ? parsed.selectedNoteId : null,
        activeView: VALID_VIEWS.has(parsed.activeView) ? parsed.activeView : 'all',
        activeNotebook: parsed.activeNotebook && NOTEBOOKS[parsed.activeNotebook] ? parsed.activeNotebook : null,
        activeTag: typeof parsed.activeTag === 'string' && parsed.activeTag ? parsed.activeTag : null,
        sortBy: VALID_SORTS.has(parsed.sortBy) ? parsed.sortBy : 'updated',
        layout: VALID_LAYOUTS.has(parsed.layout) ? parsed.layout : 'list'
      };
    } catch {
      return null;
    }
  }

  function persistState() {
    try {
      const payload = {
        notes: state.notes,
        selectedNoteId: state.selectedNoteId,
        activeView: state.activeView,
        activeNotebook: state.activeNotebook,
        activeTag: state.activeTag,
        sortBy: state.sortBy,
        layout: state.layout
      };
      window.localStorage.setItem(STORAGE_KEY, JSON.stringify(payload));
    } catch {
      // Safe fallback when storage is unavailable or full.
    }
  }

  const saved = readPersistedState();
  const initialNotes = saved ? saved.notes : createSampleNotes();

  const state = {
    notes: initialNotes,
    selectedNoteId: saved ? saved.selectedNoteId : (initialNotes[0] ? initialNotes[0].id : null),
    activeView: saved ? saved.activeView : 'all',
    activeNotebook: saved ? saved.activeNotebook : null,
    activeTag: saved ? saved.activeTag : null,
    searchQuery: '',
    sortBy: saved ? saved.sortBy : 'updated',
    layout: saved ? saved.layout : 'list',
    isDrawerOpen: false,
    mobileView: 'list',
    modalAction: null,
    lastFocusedElement: null,
    undoEntry: null,
    toastTimerId: null
  };

  // DOM References
  const el = {
    appShell: document.getElementById('app-shell'),
    drawerBackdrop: document.getElementById('drawer-backdrop'),
    sidebar: document.getElementById('sidebar'),
    sidebarCloseBtn: document.getElementById('sidebar-close-btn'),
    newNoteBtn: document.getElementById('new-note-btn'),

    viewsNav: document.getElementById('views-nav'),
    notebooksNav: document.getElementById('notebooks-nav'),
    countViewAll: document.getElementById('count-view-all'),
    countViewPinned: document.getElementById('count-view-pinned'),
    countViewFavorites: document.getElementById('count-view-favorites'),
    countViewTrash: document.getElementById('count-view-trash'),
    countNbPersonal: document.getElementById('count-nb-personal'),
    countNbIdeas: document.getElementById('count-nb-ideas'),
    countNbRecipes: document.getElementById('count-nb-recipes'),
    countNbStudy: document.getElementById('count-nb-study'),

    sidebarTagsList: document.getElementById('sidebar-tags-list'),
    sidebarTagsEmpty: document.getElementById('sidebar-tags-empty'),
    clearTagFilterBtn: document.getElementById('clear-tag-filter-btn'),

    statNotesCount: document.getElementById('stat-notes-count'),
    statTasksDone: document.getElementById('stat-tasks-done'),
    statTasksBar: document.getElementById('stat-tasks-bar'),
    statSummaryCaption: document.getElementById('stat-summary-caption'),

    noteListPane: document.getElementById('note-list-pane'),
    mobileMenuBtn: document.getElementById('mobile-menu-btn'),
    mobileBarTitle: document.getElementById('mobile-bar-title'),
    mobileNewNoteBtn: document.getElementById('mobile-new-note-btn'),

    listHeading: document.getElementById('list-heading'),
    listCountBadge: document.getElementById('list-count-badge'),
    resetFilterBtn: document.getElementById('reset-filter-btn'),
    emptyTrashBtn: document.getElementById('empty-trash-btn'),

    searchInput: document.getElementById('search-input'),
    searchClearBtn: document.getElementById('search-clear-btn'),
    sortSelect: document.getElementById('sort-select'),
    layoutListBtn: document.getElementById('layout-list-btn'),
    layoutGridBtn: document.getElementById('layout-grid-btn'),

    pinnedGroup: document.getElementById('pinned-group'),
    pinnedGroupCount: document.getElementById('pinned-group-count'),
    pinnedNotesList: document.getElementById('pinned-notes-list'),
    otherGroup: document.getElementById('other-group'),
    otherGroupLabel: document.getElementById('other-group-label'),
    otherGroupCount: document.getElementById('other-group-count'),
    otherNotesList: document.getElementById('other-notes-list'),

    notesEmptyState: document.getElementById('notes-empty-state'),
    notesEmptyTitle: document.getElementById('notes-empty-title'),
    notesEmptySubtitle: document.getElementById('notes-empty-subtitle'),
    emptyNewNoteBtn: document.getElementById('empty-new-note-btn'),

    editorPane: document.getElementById('editor-pane'),
    editorEmptyState: document.getElementById('editor-empty-state'),
    editorEmptyBackBtn: document.getElementById('editor-empty-back-btn'),
    editorEmptyCreateBtn: document.getElementById('editor-empty-create-btn'),
    editorSurface: document.getElementById('editor-surface'),

    trashBanner: document.getElementById('trash-banner'),
    restoreNoteBtn: document.getElementById('restore-note-btn'),
    permanentDeleteBtn: document.getElementById('permanent-delete-btn'),

    mobileBackBtn: document.getElementById('mobile-back-btn'),
    editorNotebookDot: document.getElementById('editor-notebook-dot'),
    editorNotebookSelect: document.getElementById('editor-notebook-select'),
    colorSwatchPicker: document.getElementById('color-swatch-picker'),
    editorPinBtn: document.getElementById('editor-pin-btn'),
    editorFavBtn: document.getElementById('editor-fav-btn'),
    editorDuplicateBtn: document.getElementById('editor-duplicate-btn'),
    editorDeleteBtn: document.getElementById('editor-delete-btn'),

    editorTitleInput: document.getElementById('editor-title-input'),
    editorUpdatedAt: document.getElementById('editor-updated-at'),
    editorWordCount: document.getElementById('editor-word-count'),
    editorChecklistSummary: document.getElementById('editor-checklist-summary'),
    editorBodyInput: document.getElementById('editor-body-input'),

    checklistCountBadge: document.getElementById('checklist-count-badge'),
    checklistProgressFill: document.getElementById('checklist-progress-fill'),
    checklistItems: document.getElementById('checklist-items'),
    checklistAddForm: document.getElementById('checklist-add-form'),
    checklistAddInput: document.getElementById('checklist-add-input'),
    checklistAddBtn: document.getElementById('checklist-add-btn'),

    editorTagsList: document.getElementById('editor-tags-list'),
    tagAddForm: document.getElementById('tag-add-form'),
    tagAddInput: document.getElementById('tag-add-input'),
    tagAddBtn: document.getElementById('tag-add-btn'),

    deleteModalBackdrop: document.getElementById('delete-modal-backdrop'),
    deleteModalTitle: document.getElementById('delete-modal-title'),
    deleteModalMessage: document.getElementById('delete-modal-message'),
    deleteModalCancelBtn: document.getElementById('delete-modal-cancel-btn'),
    deleteModalConfirmBtn: document.getElementById('delete-modal-confirm-btn'),

    toast: document.getElementById('toast'),
    toastMessage: document.getElementById('toast-message'),
    toastUndoBtn: document.getElementById('toast-undo-btn'),
    toastCloseBtn: document.getElementById('toast-close-btn'),

    noteCardTemplate: document.getElementById('note-card-template'),
    checklistItemTemplate: document.getElementById('checklist-item-template'),
    editorTagTemplate: document.getElementById('editor-tag-template'),
    sidebarTagTemplate: document.getElementById('sidebar-tag-template')
  };

  // Helpers
  function getNoteById(id) {
    if (!id) return null;
    return state.notes.find((n) => n.id === id) || null;
  }

  function getSelectedNote() {
    return getNoteById(state.selectedNoteId);
  }

  function countWords(text) {
    const trimmed = (text || '').trim();
    if (!trimmed) return 0;
    return trimmed.split(/\s+/).length;
  }

  function getChecklistStats(note) {
    const list = note.checklist || [];
    const total = list.length;
    const done = list.reduce((acc, item) => acc + (item.done ? 1 : 0), 0);
    const pct = total > 0 ? Math.round((done / total) * 100) : 0;
    return { total, done, pct };
  }

  function formatRelativeTime(timestamp) {
    const diff = Math.max(0, Date.now() - timestamp);
    if (diff < 45 * 1000) return 'Just now';
    const mins = Math.floor(diff / MINUTE);
    if (mins < 60) return `${mins}m ago`;
    const hours = Math.floor(diff / HOUR);
    if (hours < 24) return `${hours}h ago`;
    const days = Math.floor(diff / DAY);
    if (days < 7) return `${days}d ago`;
    try {
      return new Intl.DateTimeFormat('en-US', { month: 'short', day: 'numeric' }).format(new Date(timestamp));
    } catch {
      return `${days}d ago`;
    }
  }

  function formatEditedLabel(timestamp) {
    const rel = formatRelativeTime(timestamp);
    return rel === 'Just now' ? 'Edited just now' : `Edited ${rel}`;
  }

  function getNoteExcerpt(note) {
    const body = (note.body || '').trim().replace(/\s+/g, ' ');
    if (body) return body;
    if (note.checklist && note.checklist.length > 0) {
      return note.checklist.map((item) => `${item.done ? '✓' : '○'} ${item.text}`).join(' · ');
    }
    return 'Empty note — tap to add thoughts or tasks';
  }

  function matchesSearch(note, query) {
    if (!query) return true;
    const q = query.trim().toLowerCase();
    if (!q) return true;
    const cleanQ = q.startsWith('#') ? q.slice(1) : q;

    if ((note.title || '').toLowerCase().includes(q)) return true;
    if ((note.body || '').toLowerCase().includes(q)) return true;
    if (NOTEBOOKS[note.notebook] && NOTEBOOKS[note.notebook].label.toLowerCase().includes(q)) return true;
    if (cleanQ && note.tags.some((t) => t.toLowerCase().includes(cleanQ))) return true;
    if (note.checklist.some((item) => item.text.toLowerCase().includes(q))) return true;
    return false;
  }

  function sortNotes(list, sortBy) {
    const copy = [...list];
    if (sortBy === 'created') {
      copy.sort((a, b) => b.createdAt - a.createdAt || b.updatedAt - a.updatedAt);
    } else if (sortBy === 'title') {
      copy.sort((a, b) => {
        const titleA = (a.title || 'Untitled Note').trim();
        const titleB = (b.title || 'Untitled Note').trim();
        const cmp = titleA.localeCompare(titleB, undefined, { sensitivity: 'base' });
        return cmp !== 0 ? cmp : b.updatedAt - a.updatedAt;
      });
    } else {
      copy.sort((a, b) => b.updatedAt - a.updatedAt || b.createdAt - a.createdAt);
    }
    return copy;
  }

  function getFilteredNotes() {
    let filtered = state.notes.filter((note) => {
      if (state.activeNotebook) {
        if (note.trashed || note.notebook !== state.activeNotebook) return false;
      } else if (state.activeView === 'trash') {
        if (!note.trashed) return false;
      } else if (state.activeView === 'pinned') {
        if (note.trashed || !note.pinned) return false;
      } else if (state.activeView === 'favorites') {
        if (note.trashed || !note.favorite) return false;
      } else {
        if (note.trashed) return false;
      }

      if (state.activeTag && !note.tags.includes(state.activeTag)) {
        return false;
      }

      if (!matchesSearch(note, state.searchQuery)) {
        return false;
      }

      return true;
    });

    return sortNotes(filtered, state.sortBy);
  }

  function ensureValidSelection(filteredNotes) {
    if (filteredNotes.length === 0) {
      state.selectedNoteId = null;
      return;
    }
    const existsInFiltered = filteredNotes.some((n) => n.id === state.selectedNoteId);
    if (!existsInFiltered) {
      if (state.activeView === 'trash' || state.activeNotebook || state.activeTag || state.searchQuery.trim()) {
        state.selectedNoteId = filteredNotes[0].id;
      } else {
        const pinnedFirst = filteredNotes.find((n) => n.pinned);
        state.selectedNoteId = pinnedFirst ? pinnedFirst.id : filteredNotes[0].id;
      }
    }
  }

  function getTagCounts() {
    const counts = new Map();
    for (const note of state.notes) {
      if (note.trashed) continue;
      for (const tag of note.tags) {
        counts.set(tag, (counts.get(tag) || 0) + 1);
      }
    }
    return Array.from(counts.entries()).sort((a, b) => b[1] - a[1] || a[0].localeCompare(b[0]));
  }

  function getCurrentHeading() {
    let base = VIEW_LABELS[state.activeView] || 'All Notes';
    if (state.activeNotebook && NOTEBOOKS[state.activeNotebook]) {
      base = NOTEBOOKS[state.activeNotebook].label;
    }
    if (state.activeTag) {
      if (!state.activeNotebook && state.activeView === 'all') {
        return `#${state.activeTag}`;
      }
      return `${base} · #${state.activeTag}`;
    }
    return base;
  }

  // Rendering
  function renderSidebar(tagEntries = getTagCounts()) {
    const activeNotes = state.notes.filter((n) => !n.trashed);
    const trashedNotes = state.notes.filter((n) => n.trashed);

    el.countViewAll.textContent = String(activeNotes.length);
    el.countViewPinned.textContent = String(activeNotes.filter((n) => n.pinned).length);
    el.countViewFavorites.textContent = String(activeNotes.filter((n) => n.favorite).length);
    el.countViewTrash.textContent = String(trashedNotes.length);

    const nbCounts = { personal: 0, ideas: 0, recipes: 0, study: 0 };
    for (const note of activeNotes) {
      if (Object.prototype.hasOwnProperty.call(nbCounts, note.notebook)) {
        nbCounts[note.notebook] += 1;
      }
    }
    el.countNbPersonal.textContent = String(nbCounts.personal);
    el.countNbIdeas.textContent = String(nbCounts.ideas);
    el.countNbRecipes.textContent = String(nbCounts.recipes);
    el.countNbStudy.textContent = String(nbCounts.study);

    const viewButtons = el.viewsNav.querySelectorAll('.nav-item[data-view]');
    for (const btn of viewButtons) {
      const isActive = !state.activeNotebook && btn.dataset.view === state.activeView;
      btn.classList.toggle('is-active', isActive);
      btn.setAttribute('aria-current', isActive ? 'page' : 'false');
    }

    const nbButtons = el.notebooksNav.querySelectorAll('.nav-item.notebook-item[data-notebook]');
    for (const btn of nbButtons) {
      const isActive = state.activeNotebook === btn.dataset.notebook;
      btn.classList.toggle('is-active', isActive);
      btn.setAttribute('aria-current', isActive ? 'page' : 'false');
    }

    // Tag filter chips
    if (state.activeTag && !tagEntries.some(([tag]) => tag === state.activeTag)) {
      state.activeTag = null;
    }

    el.sidebarTagsList.textContent = '';
    el.clearTagFilterBtn.hidden = !state.activeTag;
    el.sidebarTagsEmpty.hidden = tagEntries.length > 0;

    if (tagEntries.length > 0) {
      const frag = document.createDocumentFragment();
      for (const [tag, count] of tagEntries) {
        const clone = el.sidebarTagTemplate.content.cloneNode(true);
        const btn = clone.querySelector('.tag-filter-chip');
        const nameEl = clone.querySelector('.tag-filter-name');
        const countEl = clone.querySelector('.tag-filter-count');

        btn.dataset.tag = tag;
        const isActive = state.activeTag === tag;
        btn.classList.toggle('is-active', isActive);
        btn.setAttribute('aria-pressed', isActive ? 'true' : 'false');
        nameEl.textContent = `#${tag}`;
        countEl.textContent = String(count);
        frag.appendChild(clone);
      }
      el.sidebarTagsList.appendChild(frag);
    }

    // Daily Mochi Jar Summary
    let totalTasks = 0;
    let doneTasks = 0;
    for (const note of activeNotes) {
      const stats = getChecklistStats(note);
      totalTasks += stats.total;
      doneTasks += stats.done;
    }
    const pct = totalTasks > 0 ? Math.round((doneTasks / totalTasks) * 100) : 0;
    el.statNotesCount.textContent = String(activeNotes.length);
    el.statTasksDone.textContent = `${doneTasks}/${totalTasks}`;
    el.statTasksBar.style.width = `${pct}%`;

    if (activeNotes.length === 0) {
      el.statSummaryCaption.textContent = 'Jot down your first sweet note!';
    } else if (totalTasks === 0) {
      el.statSummaryCaption.textContent = 'Add checklist tasks to track progress!';
    } else if (doneTasks === totalTasks) {
      el.statSummaryCaption.textContent = `All ${totalTasks} tasks done — mochi-tastic!`;
    } else if (pct >= 50) {
      const remaining = totalTasks - doneTasks;
      el.statSummaryCaption.textContent = `${pct}% complete — ${remaining} left to go!`;
    } else {
      const remaining = totalTasks - doneTasks;
      el.statSummaryCaption.textContent = `${remaining} task${remaining === 1 ? '' : 's'} waiting in your jar.`;
    }
  }

  function createNoteCardElement(note) {
    const clone = el.noteCardTemplate.content.cloneNode(true);
    const card = clone.querySelector('.note-card');
    const nbPill = clone.querySelector('.note-card-notebook');
    const nbDot = clone.querySelector('.notebook-dot');
    const nbLabel = clone.querySelector('.note-card-notebook-label');
    const pinBtn = clone.querySelector('.note-card-pin-btn');
    const favBtn = clone.querySelector('.note-card-fav-btn');
    const titleEl = clone.querySelector('.note-card-title');
    const excerptEl = clone.querySelector('.note-card-excerpt');
    const tagsWrap = clone.querySelector('.note-card-tags');
    const chkBadge = clone.querySelector('.note-card-checklist-badge');
    const chkText = clone.querySelector('.note-card-checklist-text');
    const timeEl = clone.querySelector('.note-card-time');

    const isSelected = note.id === state.selectedNoteId;

    card.dataset.noteId = note.id;
    card.dataset.color = note.color;
    card.classList.toggle('is-selected', isSelected);
    card.classList.toggle('is-pinned', note.pinned);
    card.classList.toggle('is-favorite', note.favorite);
    card.classList.toggle('is-trashed', note.trashed);
    card.setAttribute('aria-selected', isSelected ? 'true' : 'false');

    const nbInfo = NOTEBOOKS[note.notebook] || NOTEBOOKS.personal;
    nbPill.dataset.notebook = note.notebook;
    nbDot.dataset.notebook = note.notebook;
    nbLabel.textContent = nbInfo.label;

    pinBtn.classList.toggle('is-active', note.pinned);
    pinBtn.setAttribute('aria-pressed', note.pinned ? 'true' : 'false');
    pinBtn.setAttribute('aria-label', note.pinned ? 'Unpin note' : 'Pin note');
    pinBtn.title = note.pinned ? 'Unpin note' : 'Pin note';
    pinBtn.disabled = note.trashed;
    pinBtn.hidden = note.trashed;

    favBtn.classList.toggle('is-active', note.favorite);
    favBtn.setAttribute('aria-pressed', note.favorite ? 'true' : 'false');
    favBtn.setAttribute('aria-label', note.favorite ? 'Remove from favorites' : 'Favorite note');
    favBtn.title = note.favorite ? 'Remove from favorites' : 'Favorite note';
    favBtn.disabled = note.trashed;
    favBtn.hidden = note.trashed;

    titleEl.textContent = note.title.trim() || 'Untitled Note';
    excerptEl.textContent = getNoteExcerpt(note);

    tagsWrap.textContent = '';
    const maxVisibleTags = 3;
    const visibleTags = note.tags.slice(0, maxVisibleTags);
    for (const tag of visibleTags) {
      const span = document.createElement('span');
      span.className = 'note-card-tag';
      span.textContent = `#${tag}`;
      tagsWrap.appendChild(span);
    }
    if (note.tags.length > maxVisibleTags) {
      const extraSpan = document.createElement('span');
      extraSpan.className = 'note-card-tag';
      extraSpan.textContent = `+${note.tags.length - maxVisibleTags}`;
      tagsWrap.appendChild(extraSpan);
    }

    const chkStats = getChecklistStats(note);
    if (chkStats.total > 0) {
      chkBadge.hidden = false;
      chkBadge.classList.toggle('is-complete', chkStats.done === chkStats.total);
      chkText.textContent = `${chkStats.done}/${chkStats.total}`;
    } else {
      chkBadge.hidden = true;
    }

    timeEl.textContent = formatRelativeTime(note.updatedAt);

    return card;
  }

  function renderNoteList(filteredNotes) {
    const heading = getCurrentHeading();
    el.listHeading.textContent = heading;
    el.listCountBadge.textContent = String(filteredNotes.length);
    el.mobileBarTitle.textContent = (state.activeView === 'all' && !state.activeNotebook && !state.activeTag)
      ? 'Mochi Notes'
      : heading;

    const hasSearch = state.searchQuery.trim().length > 0;
    const hasFilter = Boolean(
      hasSearch ||
      state.activeNotebook ||
      state.activeTag ||
      (state.activeView !== 'all' && state.activeView !== 'trash')
    );
    el.resetFilterBtn.hidden = !hasFilter;
    el.searchClearBtn.hidden = !hasSearch;

    const trashCount = state.notes.filter((n) => n.trashed).length;
    el.emptyTrashBtn.hidden = !(state.activeView === 'trash' && !state.activeNotebook && trashCount > 0);

    el.sortSelect.value = state.sortBy;
    el.noteListPane.dataset.layout = state.layout;
    const isGrid = state.layout === 'grid';
    el.layoutListBtn.classList.toggle('is-active', !isGrid);
    el.layoutListBtn.setAttribute('aria-pressed', isGrid ? 'false' : 'true');
    el.layoutGridBtn.classList.toggle('is-active', isGrid);
    el.layoutGridBtn.setAttribute('aria-pressed', isGrid ? 'true' : 'false');

    el.pinnedNotesList.textContent = '';
    el.otherNotesList.textContent = '';

    if (filteredNotes.length === 0) {
      el.pinnedGroup.hidden = true;
      el.otherGroup.hidden = true;
      el.notesEmptyState.hidden = false;

      if (state.activeView === 'trash' && !state.activeNotebook && !hasSearch && !state.activeTag) {
        el.notesEmptyTitle.textContent = 'Trash is empty';
        el.notesEmptySubtitle.textContent = 'Notes you move to Trash will wait here until you restore or delete them forever.';
        el.emptyNewNoteBtn.hidden = true;
      } else if (hasSearch || state.activeTag) {
        el.notesEmptyTitle.textContent = 'No matching notes';
        el.notesEmptySubtitle.textContent = 'Try another search term or clear your active filters to see more notes.';
        el.emptyNewNoteBtn.hidden = false;
      } else {
        el.notesEmptyTitle.textContent = 'No notes here yet';
        el.notesEmptySubtitle.textContent = 'Create a sweet pastel note or clear your filters to see your collection.';
        el.emptyNewNoteBtn.hidden = false;
      }
      return;
    }

    el.notesEmptyState.hidden = true;

    if (state.activeView === 'trash' && !state.activeNotebook) {
      el.pinnedGroup.hidden = true;
      el.otherGroup.hidden = false;
      el.otherGroupLabel.textContent = 'Trashed Notes';
      el.otherGroupCount.textContent = String(filteredNotes.length);

      const frag = document.createDocumentFragment();
      for (const note of filteredNotes) {
        frag.appendChild(createNoteCardElement(note));
      }
      el.otherNotesList.appendChild(frag);
      return;
    }

    const pinnedNotes = filteredNotes.filter((n) => n.pinned);
    const otherNotes = filteredNotes.filter((n) => !n.pinned);

    if (pinnedNotes.length > 0) {
      el.pinnedGroup.hidden = false;
      el.pinnedGroupCount.textContent = String(pinnedNotes.length);
      const pinnedFrag = document.createDocumentFragment();
      for (const note of pinnedNotes) {
        pinnedFrag.appendChild(createNoteCardElement(note));
      }
      el.pinnedNotesList.appendChild(pinnedFrag);
    } else {
      el.pinnedGroup.hidden = true;
    }

    if (otherNotes.length > 0) {
      el.otherGroup.hidden = false;
      el.otherGroupLabel.textContent = pinnedNotes.length > 0 ? 'Others' : 'Notes';
      el.otherGroupCount.textContent = String(otherNotes.length);
      const otherFrag = document.createDocumentFragment();
      for (const note of otherNotes) {
        otherFrag.appendChild(createNoteCardElement(note));
      }
      el.otherNotesList.appendChild(otherFrag);
    } else {
      el.otherGroup.hidden = true;
    }
  }

  function renderEditorMeta(note) {
    el.editorUpdatedAt.textContent = formatEditedLabel(note.updatedAt);
    const words = countWords(note.body);
    el.editorWordCount.textContent = `${words} word${words === 1 ? '' : 's'}`;

    const stats = getChecklistStats(note);
    if (stats.total === 0) {
      el.editorChecklistSummary.textContent = '0 tasks';
    } else {
      el.editorChecklistSummary.textContent = `${stats.done}/${stats.total} task${stats.total === 1 ? '' : 's'}`;
    }

    el.checklistCountBadge.textContent = `${stats.done}/${stats.total}`;
    el.checklistProgressFill.style.width = `${stats.pct}%`;
  }

  function renderChecklistItems(note) {
    el.checklistItems.textContent = '';
    const frag = document.createDocumentFragment();
    for (const item of note.checklist) {
      const clone = el.checklistItemTemplate.content.cloneNode(true);
      const li = clone.querySelector('.checklist-item');
      const checkbox = clone.querySelector('.checklist-checkbox');
      const textEl = clone.querySelector('.checklist-text');
      const removeBtn = clone.querySelector('.checklist-remove-btn');

      li.dataset.itemId = item.id;
      li.classList.toggle('is-checked', item.done);
      checkbox.checked = item.done;
      checkbox.disabled = note.trashed;
      checkbox.setAttribute('aria-label', `Mark "${item.text}" as ${item.done ? 'incomplete' : 'complete'}`);
      textEl.textContent = item.text;
      removeBtn.disabled = note.trashed;
      removeBtn.hidden = note.trashed;

      frag.appendChild(clone);
    }
    el.checklistItems.appendChild(frag);
  }

  function renderEditorTags(note) {
    el.editorTagsList.textContent = '';
    const frag = document.createDocumentFragment();
    for (const tag of note.tags) {
      const clone = el.editorTagTemplate.content.cloneNode(true);
      const chip = clone.querySelector('.editor-tag-chip');
      const label = clone.querySelector('.editor-tag-label');
      const removeBtn = clone.querySelector('.tag-remove-btn');

      chip.dataset.tag = tag;
      label.textContent = `#${tag}`;
      removeBtn.disabled = note.trashed;
      removeBtn.hidden = note.trashed;
      removeBtn.setAttribute('aria-label', `Remove tag ${tag}`);

      frag.appendChild(clone);
    }
    el.editorTagsList.appendChild(frag);
  }

  function renderEditor() {
    const note = getSelectedNote();
    if (!note) {
      el.editorEmptyState.hidden = false;
      el.editorSurface.hidden = true;
      return;
    }

    el.editorEmptyState.hidden = true;
    el.editorSurface.hidden = false;
    el.editorSurface.dataset.color = note.color;

    const isTrashed = note.trashed;
    el.trashBanner.hidden = !isTrashed;

    el.editorNotebookDot.dataset.notebook = note.notebook;
    el.editorNotebookSelect.value = note.notebook;
    el.editorNotebookSelect.disabled = isTrashed;

    const swatches = el.colorSwatchPicker.querySelectorAll('.color-swatch[data-color]');
    for (const swatch of swatches) {
      const active = swatch.dataset.color === note.color;
      swatch.classList.toggle('is-active', active);
      swatch.setAttribute('aria-checked', active ? 'true' : 'false');
      swatch.disabled = isTrashed;
    }

    el.editorPinBtn.classList.toggle('is-active', note.pinned);
    el.editorPinBtn.setAttribute('aria-pressed', note.pinned ? 'true' : 'false');
    el.editorPinBtn.setAttribute('aria-label', note.pinned ? 'Unpin note' : 'Pin note');
    el.editorPinBtn.title = note.pinned ? 'Unpin note' : 'Pin note';
    el.editorPinBtn.disabled = isTrashed;

    el.editorFavBtn.classList.toggle('is-active', note.favorite);
    el.editorFavBtn.setAttribute('aria-pressed', note.favorite ? 'true' : 'false');
    el.editorFavBtn.setAttribute('aria-label', note.favorite ? 'Remove from favorites' : 'Favorite note');
    el.editorFavBtn.title = note.favorite ? 'Remove from favorites' : 'Favorite note';
    el.editorFavBtn.disabled = isTrashed;

    el.editorDeleteBtn.setAttribute('aria-label', isTrashed ? 'Delete note forever' : 'Move note to Trash');
    el.editorDeleteBtn.title = isTrashed ? 'Delete forever' : 'Move to Trash';

    if (document.activeElement !== el.editorTitleInput) {
      el.editorTitleInput.value = note.title;
    }
    if (document.activeElement !== el.editorBodyInput) {
      el.editorBodyInput.value = note.body;
    }
    el.editorTitleInput.readOnly = isTrashed;
    el.editorBodyInput.readOnly = isTrashed;

    el.checklistAddInput.disabled = isTrashed;
    el.checklistAddBtn.disabled = isTrashed;
    el.tagAddInput.disabled = isTrashed;
    el.tagAddBtn.disabled = isTrashed;

    renderEditorMeta(note);
    renderChecklistItems(note);
    renderEditorTags(note);
  }

  function renderAll({ skipEditor = false } = {}) {
    const tagEntries = getTagCounts();
    if (state.activeTag && !tagEntries.some(([tag]) => tag === state.activeTag)) {
      state.activeTag = null;
    }

    const filteredNotes = getFilteredNotes();
    if (!skipEditor) {
      ensureValidSelection(filteredNotes);
    }
    renderSidebar(tagEntries);
    renderNoteList(filteredNotes);
    if (!skipEditor) {
      renderEditor();
    }
  }

  // Mobile Drawer & Pane Controls
  function setDrawerOpen(open) {
    state.isDrawerOpen = open;
    el.appShell.classList.toggle('is-drawer-open', open);
    el.sidebar.classList.toggle('is-open', open);
    el.drawerBackdrop.classList.toggle('is-open', open);
    el.drawerBackdrop.setAttribute('aria-hidden', open ? 'false' : 'true');
    el.mobileMenuBtn.setAttribute('aria-expanded', open ? 'true' : 'false');
  }

  function setMobileView(view) {
    state.mobileView = view === 'editor' ? 'editor' : 'list';
    el.appShell.dataset.mobileView = state.mobileView;
    el.appShell.classList.toggle('is-editor-open', state.mobileView === 'editor');
  }

  // Toast Notifications & Undo
  function hideToast() {
    if (state.toastTimerId) {
      window.clearTimeout(state.toastTimerId);
      state.toastTimerId = null;
    }
    state.undoEntry = null;
    el.toast.hidden = true;
  }

  function showToast(message, undoCallback = null) {
    if (state.toastTimerId) {
      window.clearTimeout(state.toastTimerId);
      state.toastTimerId = null;
    }
    state.undoEntry = typeof undoCallback === 'function' ? undoCallback : null;
    el.toastMessage.textContent = message;
    el.toastUndoBtn.hidden = !state.undoEntry;
    el.toast.hidden = false;

    state.toastTimerId = window.setTimeout(() => {
      hideToast();
    }, 5500);
  }

  // Delete Confirmation Modal
  function openDeleteModal({ title, message, confirmLabel, onConfirm }) {
    state.lastFocusedElement = document.activeElement instanceof HTMLElement ? document.activeElement : null;
    state.modalAction = onConfirm;
    el.deleteModalTitle.textContent = title;
    el.deleteModalMessage.textContent = message;
    el.deleteModalConfirmBtn.textContent = confirmLabel;
    el.deleteModalBackdrop.hidden = false;
    el.deleteModalCancelBtn.focus();
  }

  function closeDeleteModal({ restoreFocus = true } = {}) {
    el.deleteModalBackdrop.hidden = true;
    state.modalAction = null;
    if (restoreFocus && state.lastFocusedElement && document.contains(state.lastFocusedElement)) {
      state.lastFocusedElement.focus();
    }
    state.lastFocusedElement = null;
  }

  // Note Operations
  function createNewNote() {
    const now = Date.now();
    const notebook = state.activeNotebook && NOTEBOOKS[state.activeNotebook] ? state.activeNotebook : 'personal';
    const isPinnedView = !state.activeNotebook && state.activeView === 'pinned';
    const isFavView = !state.activeNotebook && state.activeView === 'favorites';

    if (!state.activeNotebook && state.activeView === 'trash') {
      state.activeView = 'all';
    }
    if (state.searchQuery.trim()) {
      state.searchQuery = '';
      el.searchInput.value = '';
    }

    const defaultColor = NOTEBOOKS[notebook].defaultColor;
    const activeCount = state.notes.filter((n) => !n.trashed).length;
    const color = activeCount === 0 ? defaultColor : COLORS[(COLORS.indexOf(defaultColor) + activeCount) % COLORS.length];

    const newNote = {
      id: createId('note'),
      title: '',
      body: '',
      notebook,
      color,
      pinned: isPinnedView,
      favorite: isFavView,
      trashed: false,
      trashedAt: null,
      createdAt: now,
      updatedAt: now,
      checklist: [],
      tags: state.activeTag ? [state.activeTag] : []
    };

    state.notes.unshift(newNote);
    state.selectedNoteId = newNote.id;
    setDrawerOpen(false);
    setMobileView('editor');
    persistState();
    renderAll();

    el.editorTitleInput.focus();
  }

  function togglePinNote(noteId) {
    const note = getNoteById(noteId);
    if (!note || note.trashed) return;
    note.pinned = !note.pinned;
    note.updatedAt = Date.now();
    persistState();
    renderAll();
  }

  function toggleFavoriteNote(noteId) {
    const note = getNoteById(noteId);
    if (!note || note.trashed) return;
    note.favorite = !note.favorite;
    note.updatedAt = Date.now();
    persistState();
    renderAll();
  }

  function duplicateNote(noteId) {
    const note = getNoteById(noteId);
    if (!note) return;
    const now = Date.now();
    const copy = cloneNote(note);
    copy.id = createId('note');
    copy.title = `${note.title.trim() || 'Untitled Note'} (Copy)`;
    copy.trashed = false;
    copy.trashedAt = null;
    copy.createdAt = now;
    copy.updatedAt = now;
    copy.checklist = copy.checklist.map((item) => ({ ...item, id: createId('chk') }));

    if (!state.activeNotebook && state.activeView === 'trash') {
      state.activeView = 'all';
    }

    state.notes.unshift(copy);
    state.selectedNoteId = copy.id;
    persistState();
    renderAll();
    showToast('Note duplicated');
  }

  function trashNote(noteId) {
    const note = getNoteById(noteId);
    if (!note || note.trashed) return;

    const prevTrashedAt = note.trashedAt;
    const prevSelectedId = state.selectedNoteId;
    const prevMobileView = state.mobileView;
    const titleLabel = note.title.trim() || 'Untitled Note';

    note.trashed = true;
    note.trashedAt = Date.now();

    if (state.mobileView === 'editor') {
      setMobileView('list');
    }

    persistState();
    renderAll();

    showToast(`Moved "${titleLabel}" to Trash`, () => {
      const target = getNoteById(noteId);
      if (!target) return;
      target.trashed = false;
      target.trashedAt = prevTrashedAt;
      state.selectedNoteId = prevSelectedId || target.id;
      if (state.activeView === 'trash' && !state.activeNotebook) {
        state.activeView = 'all';
      }
      setMobileView(prevMobileView);
      persistState();
      renderAll();
      showToast(`Restored "${titleLabel}"`);
    });
  }

  function restoreNote(noteId) {
    const note = getNoteById(noteId);
    if (!note || !note.trashed) return;

    const titleLabel = note.title.trim() || 'Untitled Note';
    note.trashed = false;
    note.trashedAt = null;
    note.updatedAt = Date.now();
    state.activeNotebook = null;
    state.activeView = 'all';
    state.selectedNoteId = note.id;

    persistState();
    renderAll();
    showToast(`Restored "${titleLabel}"`);
  }

  function permanentlyDeleteNote(noteId) {
    const index = state.notes.findIndex((n) => n.id === noteId);
    if (index === -1) return;

    const snapshot = cloneNote(state.notes[index]);
    const prevSelectedId = state.selectedNoteId;
    const prevView = state.activeView;
    const prevNotebook = state.activeNotebook;
    const titleLabel = snapshot.title.trim() || 'Untitled Note';

    state.notes.splice(index, 1);
    if (state.mobileView === 'editor') {
      setMobileView('list');
    }

    persistState();
    renderAll();

    showToast(`Deleted "${titleLabel}" forever`, () => {
      const restoreAt = Math.min(index, state.notes.length);
      state.notes.splice(restoreAt, 0, snapshot);
      state.activeView = prevView;
      state.activeNotebook = prevNotebook;
      state.selectedNoteId = prevSelectedId || snapshot.id;
      persistState();
      renderAll();
      showToast(`Restored "${titleLabel}"`);
    });
  }

  function emptyTrash() {
    const trashedSnapshots = state.notes.filter((n) => n.trashed).map(cloneNote);
    if (trashedSnapshots.length === 0) return;

    const count = trashedSnapshots.length;
    state.notes = state.notes.filter((n) => !n.trashed);
    if (state.mobileView === 'editor') {
      setMobileView('list');
    }

    persistState();
    renderAll();

    showToast(`Emptied Trash (${count} note${count === 1 ? '' : 's'})`, () => {
      state.notes.push(...trashedSnapshots);
      state.activeView = 'trash';
      state.activeNotebook = null;
      state.selectedNoteId = trashedSnapshots[0].id;
      persistState();
      renderAll();
      showToast(`Restored ${count} trashed note${count === 1 ? '' : 's'}`);
    });
  }

  function requestDeleteForNote(noteId) {
    const note = getNoteById(noteId);
    if (!note) return;
    const titleLabel = note.title.trim() || 'Untitled Note';

    if (note.trashed) {
      openDeleteModal({
        title: 'Delete note forever?',
        message: `"${titleLabel}" will be permanently removed from your notes.`,
        confirmLabel: 'Delete Forever',
        onConfirm: () => permanentlyDeleteNote(note.id)
      });
    } else {
      openDeleteModal({
        title: 'Move note to Trash?',
        message: `"${titleLabel}" will be moved to Trash. You can restore it or undo right away.`,
        confirmLabel: 'Move to Trash',
        onConfirm: () => trashNote(note.id)
      });
    }
  }

  function requestEmptyTrash() {
    const count = state.notes.filter((n) => n.trashed).length;
    if (count === 0) return;
    openDeleteModal({
      title: 'Empty Trash?',
      message: `${count} trashed note${count === 1 ? '' : 's'} will be permanently deleted.`,
      confirmLabel: 'Empty Trash',
      onConfirm: () => emptyTrash()
    });
  }

  function updateChecklistDomInPlace(note) {
    renderEditorMeta(note);
    renderSidebar();
    const filtered = getFilteredNotes();
    renderNoteList(filtered);
  }

  // Event Wiring
  function bindEvents() {
    // New Note triggers
    el.newNoteBtn.addEventListener('click', createNewNote);
    el.mobileNewNoteBtn.addEventListener('click', createNewNote);
    el.emptyNewNoteBtn.addEventListener('click', createNewNote);
    el.editorEmptyCreateBtn.addEventListener('click', createNewNote);

    // Mobile drawer
    el.mobileMenuBtn.addEventListener('click', () => setDrawerOpen(true));
    el.sidebarCloseBtn.addEventListener('click', () => setDrawerOpen(false));
    el.drawerBackdrop.addEventListener('click', () => setDrawerOpen(false));

    // Mobile back navigation
    el.mobileBackBtn.addEventListener('click', () => setMobileView('list'));
    el.editorEmptyBackBtn.addEventListener('click', () => setMobileView('list'));

    // Views navigation
    el.viewsNav.addEventListener('click', (e) => {
      const btn = e.target.closest('.nav-item[data-view]');
      if (!btn) return;
      const view = btn.dataset.view;
      if (!VALID_VIEWS.has(view)) return;

      state.activeView = view;
      state.activeNotebook = null;
      setDrawerOpen(false);
      persistState();
      renderAll();
    });

    // Notebooks navigation
    el.notebooksNav.addEventListener('click', (e) => {
      const btn = e.target.closest('.nav-item.notebook-item[data-notebook]');
      if (!btn) return;
      const nb = btn.dataset.notebook;
      if (!NOTEBOOKS[nb]) return;

      state.activeNotebook = nb;
      setDrawerOpen(false);
      persistState();
      renderAll();
    });

    // Sidebar tags
    el.sidebarTagsList.addEventListener('click', (e) => {
      const chip = e.target.closest('.tag-filter-chip[data-tag]');
      if (!chip) return;
      const tag = chip.dataset.tag;
      if (!tag) return;

      state.activeTag = state.activeTag === tag ? null : tag;
      if (state.activeTag && !state.activeNotebook && state.activeView === 'trash') {
        state.activeView = 'all';
      }
      setDrawerOpen(false);
      persistState();
      renderAll();
    });

    el.clearTagFilterBtn.addEventListener('click', () => {
      state.activeTag = null;
      persistState();
      renderAll();
    });

    // Reset filter & Empty Trash
    el.resetFilterBtn.addEventListener('click', () => {
      state.activeView = 'all';
      state.activeNotebook = null;
      state.activeTag = null;
      state.searchQuery = '';
      el.searchInput.value = '';
      persistState();
      renderAll();
    });

    el.emptyTrashBtn.addEventListener('click', requestEmptyTrash);

    // Search
    el.searchInput.addEventListener('input', () => {
      state.searchQuery = el.searchInput.value;
      renderAll();
    });

    el.searchClearBtn.addEventListener('click', () => {
      state.searchQuery = '';
      el.searchInput.value = '';
      renderAll();
      el.searchInput.focus();
    });

    // Sort & Layout
    el.sortSelect.addEventListener('change', () => {
      const val = el.sortSelect.value;
      if (!VALID_SORTS.has(val)) return;
      state.sortBy = val;
      persistState();
      renderAll();
    });

    el.layoutListBtn.addEventListener('click', () => {
      if (state.layout === 'list') return;
      state.layout = 'list';
      persistState();
      renderNoteList(getFilteredNotes());
    });

    el.layoutGridBtn.addEventListener('click', () => {
      if (state.layout === 'grid') return;
      state.layout = 'grid';
      persistState();
      renderNoteList(getFilteredNotes());
    });

    // Note Card Selection & Quick Actions (delegated on scroll area)
    const notesScrollArea = document.getElementById('notes-scroll-area');
    notesScrollArea.addEventListener('click', (e) => {
      const actionBtn = e.target.closest('.note-card-action-btn');
      const card = e.target.closest('.note-card[data-note-id]');
      if (!card) return;
      const noteId = card.dataset.noteId;

      if (actionBtn) {
        e.stopPropagation();
        if (actionBtn.dataset.action === 'toggle-pin') {
          togglePinNote(noteId);
        } else if (actionBtn.dataset.action === 'toggle-favorite') {
          toggleFavoriteNote(noteId);
        }
        return;
      }

      state.selectedNoteId = noteId;
      setMobileView('editor');
      persistState();
      renderAll();
    });

    notesScrollArea.addEventListener('keydown', (e) => {
      if (e.key !== 'Enter' && e.key !== ' ') return;
      if (e.target.closest('.note-card-action-btn')) return;
      const card = e.target.closest('.note-card[data-note-id]');
      if (!card) return;
      e.preventDefault();
      state.selectedNoteId = card.dataset.noteId;
      setMobileView('editor');
      persistState();
      renderAll();
    });

    // Editor Toolbar Actions
    el.editorNotebookSelect.addEventListener('change', () => {
      const note = getSelectedNote();
      const nextNb = el.editorNotebookSelect.value;
      if (!note || note.trashed || !NOTEBOOKS[nextNb]) return;

      note.notebook = nextNb;
      note.updatedAt = Date.now();

      if (state.activeNotebook && state.activeNotebook !== nextNb) {
        state.activeNotebook = nextNb;
        showToast(`Moved to ${NOTEBOOKS[nextNb].label}`);
      }

      persistState();
      renderAll();
    });

    el.colorSwatchPicker.addEventListener('click', (e) => {
      const swatch = e.target.closest('.color-swatch[data-color]');
      if (!swatch) return;
      const note = getSelectedNote();
      const color = swatch.dataset.color;
      if (!note || note.trashed || !COLORS.includes(color)) return;

      note.color = color;
      note.updatedAt = Date.now();
      persistState();
      renderAll();
    });

    el.colorSwatchPicker.addEventListener('keydown', (e) => {
      if (e.key !== 'ArrowRight' && e.key !== 'ArrowLeft') return;
      const note = getSelectedNote();
      if (!note || note.trashed) return;
      e.preventDefault();
      const idx = COLORS.indexOf(note.color);
      const delta = e.key === 'ArrowRight' ? 1 : -1;
      const nextColor = COLORS[(idx + delta + COLORS.length) % COLORS.length];
      note.color = nextColor;
      note.updatedAt = Date.now();
      persistState();
      renderAll();
      const nextSwatch = el.colorSwatchPicker.querySelector(`.color-swatch[data-color="${nextColor}"]`);
      if (nextSwatch) nextSwatch.focus();
    });

    el.editorPinBtn.addEventListener('click', () => {
      if (state.selectedNoteId) togglePinNote(state.selectedNoteId);
    });

    el.editorFavBtn.addEventListener('click', () => {
      if (state.selectedNoteId) toggleFavoriteNote(state.selectedNoteId);
    });

    el.editorDuplicateBtn.addEventListener('click', () => {
      if (state.selectedNoteId) duplicateNote(state.selectedNoteId);
    });

    el.editorDeleteBtn.addEventListener('click', () => {
      if (state.selectedNoteId) requestDeleteForNote(state.selectedNoteId);
    });

    el.restoreNoteBtn.addEventListener('click', () => {
      if (state.selectedNoteId) restoreNote(state.selectedNoteId);
    });

    el.permanentDeleteBtn.addEventListener('click', () => {
      if (state.selectedNoteId) requestDeleteForNote(state.selectedNoteId);
    });

    // Editor Title & Body Live Editing
    el.editorTitleInput.addEventListener('input', () => {
      const note = getSelectedNote();
      if (!note || note.trashed) return;
      note.title = el.editorTitleInput.value;
      note.updatedAt = Date.now();
      persistState();
      renderEditorMeta(note);
      renderAll({ skipEditor: true });
    });

    el.editorBodyInput.addEventListener('input', () => {
      const note = getSelectedNote();
      if (!note || note.trashed) return;
      note.body = el.editorBodyInput.value;
      note.updatedAt = Date.now();
      persistState();
      renderEditorMeta(note);
      renderAll({ skipEditor: true });
    });

    // Checklist Interactions
    el.checklistAddForm.addEventListener('submit', (e) => {
      e.preventDefault();
      const note = getSelectedNote();
      if (!note || note.trashed) return;
      const text = el.checklistAddInput.value.trim();
      if (!text) return;

      note.checklist.push({
        id: createId('chk'),
        text,
        done: false
      });
      note.updatedAt = Date.now();
      el.checklistAddInput.value = '';

      persistState();
      renderAll();
      el.checklistAddInput.focus();
    });

    el.checklistItems.addEventListener('change', (e) => {
      const checkbox = e.target.closest('.checklist-checkbox');
      if (!checkbox) return;
      const li = checkbox.closest('.checklist-item[data-item-id]');
      const note = getSelectedNote();
      if (!li || !note || note.trashed) return;

      const item = note.checklist.find((entry) => entry.id === li.dataset.itemId);
      if (!item) return;

      item.done = checkbox.checked;
      note.updatedAt = Date.now();
      li.classList.toggle('is-checked', item.done);
      checkbox.setAttribute('aria-label', `Mark "${item.text}" as ${item.done ? 'incomplete' : 'complete'}`);

      persistState();
      updateChecklistDomInPlace(note);
    });

    el.checklistItems.addEventListener('click', (e) => {
      const removeBtn = e.target.closest('.checklist-remove-btn');
      if (!removeBtn) return;
      const li = removeBtn.closest('.checklist-item[data-item-id]');
      const note = getSelectedNote();
      if (!li || !note || note.trashed) return;

      note.checklist = note.checklist.filter((entry) => entry.id !== li.dataset.itemId);
      note.updatedAt = Date.now();

      persistState();
      renderAll();
      el.checklistAddInput.focus();
    });

    // Editor Tag Interactions
    el.tagAddForm.addEventListener('submit', (e) => {
      e.preventDefault();
      const note = getSelectedNote();
      if (!note || note.trashed) return;

      const tag = normalizeTag(el.tagAddInput.value);
      if (!tag) {
        el.tagAddInput.value = '';
        return;
      }

      if (note.tags.includes(tag)) {
        el.tagAddInput.value = '';
        showToast(`Tag #${tag} is already on this note`);
        el.tagAddInput.focus();
        return;
      }

      note.tags.push(tag);
      note.updatedAt = Date.now();
      el.tagAddInput.value = '';

      persistState();
      renderAll();
      el.tagAddInput.focus();
    });

    el.editorTagsList.addEventListener('click', (e) => {
      const removeBtn = e.target.closest('.tag-remove-btn');
      if (!removeBtn) return;
      const chip = removeBtn.closest('.editor-tag-chip[data-tag]');
      const note = getSelectedNote();
      if (!chip || !note || note.trashed) return;

      const targetTag = chip.dataset.tag;
      note.tags = note.tags.filter((t) => t !== targetTag);
      note.updatedAt = Date.now();

      persistState();
      renderAll();
    });

    // Delete Modal Controls
    el.deleteModalCancelBtn.addEventListener('click', () => closeDeleteModal());

    el.deleteModalConfirmBtn.addEventListener('click', () => {
      const action = state.modalAction;
      closeDeleteModal({ restoreFocus: false });
      if (typeof action === 'function') {
        action();
      }
    });

    el.deleteModalBackdrop.addEventListener('click', (e) => {
      if (e.target === el.deleteModalBackdrop) {
        closeDeleteModal();
      }
    });

    // Toast Controls
    el.toastUndoBtn.addEventListener('click', () => {
      const undo = state.undoEntry;
      hideToast();
      if (typeof undo === 'function') {
        undo();
      }
    });

    el.toastCloseBtn.addEventListener('click', hideToast);

    // Global Keyboard Shortcuts
    document.addEventListener('keydown', (e) => {
      if (e.key === 'Escape') {
        if (!el.deleteModalBackdrop.hidden) {
          e.preventDefault();
          closeDeleteModal();
          return;
        }
        if (state.isDrawerOpen) {
          e.preventDefault();
          setDrawerOpen(false);
          el.mobileMenuBtn.focus();
          return;
        }
        if (document.activeElement === el.searchInput && el.searchInput.value.length > 0) {
          e.preventDefault();
          state.searchQuery = '';
          el.searchInput.value = '';
          renderAll();
        }
      }
    });
  }

  function init() {
    el.searchInput.value = state.searchQuery;
    setMobileView('list');
    setDrawerOpen(false);
    bindEvents();
    renderAll();
  }

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', init);
  } else {
    init();
  }
})();
