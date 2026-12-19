<script lang="ts">
	import { onDestroy, tick } from 'svelte';
	import { goto } from '$app/navigation';
	import type { NoteId } from '$lib/data/ids';
	import { bookmarkNotes, readBookmark } from '$lib/logic/notes/bookmarks';
	import { removed, rewritten, type Embed } from '$lib/logic/notes/liveMarkdown';
	import { linesOf, withList, type NoteList, type NoteListItem } from '$lib/logic/notes/noteLists';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { shell } from '$lib/ui/context';
	import { download } from '$lib/ui/download';
	import { noteHref, rememberNoteView, sectionHref, taskHref } from '$lib/ui/navigation';
	import { fillTemplateDates, noteDate, noteShortcuts, templateShortcut, type ShortcutChoice, type TemplateChoice } from '$lib/logic/notes/templates';
	import { first } from '$lib/data/Flow';
	import { imageLine } from '$lib/logic/notes/noteImages';
	import { phone } from '$lib/ui/phone.svelte';
	import { providePictures } from './pictures';
	import { spaceStyle } from '$lib/ui/theme/palettes';
	import FormatBar from './FormatBar.svelte';
	import NoteEditor from './NoteEditor.svelte';
	import NotePreview from './NotePreview.svelte';
	import NoteTimeline from './NoteTimeline.svelte';
	import RenameDialog from './RenameDialog.svelte';
	import { forgetPlaces, keepPlace, mark, placeIn, readPlace, type NotePlace } from './notePlace';
	import { forgetModes, keepMode, readMode, type NoteMode, type Writing } from './noteModes';
	import { outline, type OutlinePoint } from '$lib/logic/notes/outline';
	import type { EditorPlace, FormatCommand, FormatState } from './codemirror';
	import type { LiveHandlers } from './live';
	import { printNote } from './printNote';
	import { NoteViewModel } from './NoteViewModel.svelte';
	import NoteHistoryDialog from '$lib/ui/cloud/NoteHistoryDialog.svelte';
	import ConfirmDialog from '$lib/ui/components/ConfirmDialog.svelte';
	import { projectIconName } from '$lib/ui/projects/projectIcons';
	import type { TaskId } from '$lib/data/ids';
	import { capTags, type Task } from '$lib/data/tasks/Task';
	import { parseTask } from '$lib/logic/add/activeCore.svelte';
	import { plainText } from '$lib/logic/notes/NoteLanguage';
	import { TASK_REF_OPEN, taskLinesIn, taskRefOf, withRefsAsTodos, withTaskBlockAt, withTaskLines, withoutRef } from '$lib/logic/notes/noteTaskRefs';
	import { dayOfMoment } from '$lib/logic/time';
	import { celebrateDone } from '$lib/ui/components/celebrate';
	import { ALL } from '$lib/ui/navigation';
	import { NoteTaskLookup, provideNoteTasks, type NoteTaskActions } from './noteTasks.svelte';
	import NoteTaskPanel from './NoteTaskPanel.svelte';
	import AttachTaskDialog from './AttachTaskDialog.svelte';

	type View = 'quick' | 'full';
	let {
		id,
		split = false,
		focused = true,
		view = 'full',
		onview = () => {},
		onback,
		onclose = undefined,
		onkeep = undefined,
		onsideBySide = undefined,
		startEditing = false
	}: {
		id: NoteId;
		/** The cursor in its text at once: a note just made. */
		startEditing?: boolean;
		/** One of two notes side by side: a smaller header. */
		split?: boolean;
		focused?: boolean;
		/** On the computer: over the list it was chosen in, to look at it quickly, or the whole page. */
		view?: View;
		/** The other view is asked for, writing (the cursor in the text) or not. */
		onview?: (v: View, editing: boolean) => void;
		onback: () => void;
		onclose?: () => void;
		onkeep?: () => void;
		onsideBySide?: () => void;
	} = $props();

	const { app, toast, openAdd } = shell();
	// svelte-ignore state_referenced_locally (a pane is made again for another note: see {#key})
	const vm = new NoteViewModel(app, id);
	onDestroy(() => void vm.dispose());
	const s = $derived(vm.uiState);
	// its pictures come from its space on Pallino Cloud, when this browser hasn't them
	const pictures = providePictures(app, () => s.note?.space ?? null);

	/*
	 * How the note is shown (NotesScreen.kt since 0.22): it opens drawn and ready to be written in, Live, or locked (only
	 * read, where its to-dos can still be ticked), as it was left in this browser; lists and bookmarks open locked. The
	 * lock at the top switches; ⋯ has Preview, Live and Markdown. Locked, it is the same editor drawn as Live, only read
	 * (codemirror.ts, live.ts): the two look alike by being one, and the lock keeps the place. A bookmark's locked view
	 * is its card and its notes (NotePreview).
	 */
	let mode = $state<NoteMode | null>(null);
	$effect(() => {
		const n = s.note;
		if (n && mode == null) mode = startEditing ? { ...readMode(id, n.type), locked: false } : readMode(id, n.type);
	});
	const editing = $derived(mode != null && !mode.locked);
	const writing = $derived<Writing>(mode?.writing ?? 'live');
	/** The cursor in the text: writing now, as the other view should go on. */
	let writingNow = $state(false);
	let menuOpen = $state(false);
	let historyOpen = $state(false);
	let renaming = $state(false);
	// the earlier texts are on Pallino Cloud: only signed in to a server that keeps them
	let versionsOn = $state(false);
	const stopAccount = app.cloud.observeAccount().subscribe((a) => {
		if (a.kind !== 'signedIn') versionsOn = false;
		else void app.cloud.capabilities().then((c) => (versionsOn = c?.versions === true));
	});
	onDestroy(stopAccount);

	/** What is written settled (its #tags, its &project), the page staying as it is: on leaving the text, before a menu. */
	function settle() {
		void vm.finishEditing();
	}

	/** The note locked (its preview, only read) or opened to be written, in [w]: kept for the next time. */
	function choose(locked: boolean, w: Writing = writing) {
		menuOpen = false;
		if (!mode) return;
		const wasEditing = editing;
		if (locked && editing) settle();
		// unlocked to write: a bookmark's editor comes where the cursor was left; a note's is there, where it was read
		if (!locked && !editing && s.note?.type === 'bookmark') startEditingHere();
		else if (!locked) autofocus = true;
		mode = { locked, writing: w };
		keepMode(id, mode);
		if (!locked && editor) {
			// the cursor in the text once it can be written in: where it was if in sight, else at what is being read
			if (wasEditing) editor.focus();
			else void tick().then(() => editor?.focusInSight());
		}
	}

	/**
	 * Its other view: what is written, and where, is kept first, so that another page finds it. The next note chosen in a
	 * list opens in it too.
	 */
	async function show(v: View) {
		if (v === view) return;
		rememberNoteView(v === 'full');
		if (keeping) keepNow();
		await vm.flush();
		onview(v, editing && writingNow);
	}

	// as on the phone, deleting a note asks first (it goes to the trash for 30 days, and Undo brings it back)
	let confirmDelete = $state(false);

	async function remove() {
		confirmDelete = false;
		menuOpen = false;
		const title = s.note?.title ?? '';
		const entry = await vm.delete();
		if (keeping) clearTimeout(keeping);
		keeping = null;
		forgetPlaces(id);
		forgetModes(id);
		onback();
		if (entry != null) toast(`Deleted “${title}”`, async () => void (await app.trash.restore(entry)));
	}

	/** A note made from this template, opened to write in it (App.kt, useTemplate). */
	async function useTemplate() {
		await vm.finishEditing();
		const made = await app.notes.useTemplate(id);
		if (!made) return;
		toast('Note created from template');
		void goto(noteHref(made.id, { edit: '1' }));
	}

	/** A copy of this note kept as a template; the note stays as it is. */
	async function saveAsTemplate() {
		menuOpen = false;
		await vm.flush();
		const template = await app.notes.saveAsTemplate(id);
		if (template) toast('Template saved', () => void goto(noteHref(template.id)), 'Open');
	}

	async function exportAs(format: 'pallino' | 'md') {
		menuOpen = false;
		// what was typed a moment ago is in the file too
		await vm.flush();
		const f = await vm.exportFile(format);
		if (f) download(f.name, f.text, format === 'md' ? 'text/markdown' : 'text/plain');
	}

	/** The note as a page of its own, to the browser's print: "Save as PDF" in Chrome. */
	async function exportPdf() {
		menuOpen = false;
		const n = s.note;
		if (!n) return;
		try {
			// a task's block printed as the to-do it stands for, ticked when the task is done
			await printNote({ title: s.note?.title ?? n.title, body: withRefsAsTodos(s.body, (t) => lookup.byId.get(t)?.done), type: n.type });
		} catch {
			toast("Couldn't prepare the note for printing");
		}
	}

	function onKeydown(e: KeyboardEvent) {
		if (!focused || document.querySelector('dialog[open]')) return;
		const target = e.target as HTMLElement;
		const inEditor = !!target.closest('.cm-editor');
		const inField = ['INPUT', 'TEXTAREA', 'SELECT'].includes(target.tagName) || inEditor;
		if (e.key === 'Escape') {
			// what the editor took (Ctrl F's panel closed) is done
			if (e.defaultPrevented) return;
			if (menuOpen) menuOpen = false;
			// out of the text, which is settled: Esc once more closes a note over its list
			else if (inEditor) (document.activeElement as HTMLElement | null)?.blur();
			else if (view === 'quick' && !split) onback();
			return;
		}
		// the editor draws only the lines in sight, and the browser's find wouldn't see the others: Ctrl F is the editor's
		if ((e.ctrlKey || e.metaKey) && !e.altKey && !e.shiftKey && e.key.toLowerCase() === 'f' && editor && !e.defaultPrevented) {
			e.preventDefault();
			editor.search();
			return;
		}
		// the browser's print would print the app around the note: Ctrl P prints the note, as Export as PDF
		if ((e.ctrlKey || e.metaKey) && !e.altKey && !e.shiftKey && e.key.toLowerCase() === 'p' && s.note) {
			e.preventDefault();
			void exportPdf();
			return;
		}
		// E: to write, unlocked, where the cursor was left
		if (!inField && !e.ctrlKey && !e.metaKey && !e.altKey && e.key === 'e' && s.note) {
			e.preventDefault();
			if (editing) editor?.focus();
			else choose(false);
		}
	}

	// ---- the shortcuts after "@" (ui/NoteShortcuts.kt): the dates, and the templates by name ----
	let templates = $state.raw<TemplateChoice[]>([]);
	const stopTemplates = app.notes.observeNoteHeaders().subscribe((all) => {
		templates = all.filter((n) => n.type === 'template').map((n) => ({ id: n.id, title: n.title, space: n.space, hasText: n.preview.trim() !== '' }));
	});
	onDestroy(stopTemplates);
	let editor = $state<{
		replace(from: number, to: number, insert: string): void;
		goTo(line: number): void;
		format(c: FormatCommand): void;
		edit(next: string, cursor?: number, focus?: boolean): void;
		focus(): void;
		current(): { text: string; from: number; to: number } | null;
		search(): void;
		focusInSight(): void;
	}>();
	/** What the cursor is in, for the bar. */
	let formatting = $state.raw<FormatState>({ line: 'text', marks: [] });
	// ---- pictures: chosen, pasted or dropped, each on its own line where the cursor is (NotesScreen.kt, pickPicture) ----
	let adding = $state(false);
	async function addPictures(files: File[]) {
		if (adding) return;
		adding = true;
		let unread = 0;
		try {
			for (const f of files) {
				const picture = await app.attachments.addImage(f);
				if (picture && editing) editor?.format({ insert: imageLine(picture.file) });
				else if (!picture) unread++;
			}
		} finally {
			adding = false;
		}
		if (unread > 0) toast(unread === 1 ? 'Couldn’t add that picture' : `Couldn’t add ${unread} pictures`);
	}
	let shortcuts = $state.raw<{ from: number; to: number; choices: ShortcutChoice[] } | null>(null);
	function onCursor(before: string | null, head: number) {
		const found = before == null ? null : noteShortcuts(before, templates, (id) => s.spaces.find((sp) => sp.id === id)?.name);
		shortcuts = found ? { from: head - before!.length + found.start, to: head, choices: found.choices } : null;
	}
	async function pick(c: ShortcutChoice) {
		const at = shortcuts;
		if (!at) return;
		const now = app.clock.now();
		let insert: string;
		if ('date' in c) insert = noteDate(c.date, now);
		else {
			const template = await first(app.notes.observeNote(c.template as NoteId));
			if (!template) return;
			// its "@date" and "@datetime" become today's
			insert = fillTemplateDates(template.body, now);
		}
		shortcuts = null;
		editor?.replace(at.from, at.to, insert);
	}

	// ---- a table drawn whole in Live, in its editor (EmbedPanel), coming down from the top ----
	/** The part open in its editor. */
	let panel = $state.raw<{ embed: Embed } | null>(null);
	// ---- tasks in the note (0.25): a task's block is the task itself, ticked and opened from the note ----
	const lookup = new NoteTaskLookup(app);
	onDestroy(() => lookup.destroy());
	/** The task open in its panel, from its block, and the title its line keeps. */
	let taskPanel = $state.raw<{ id: TaskId; kept: string } | null>(null);
	const noteTasks: NoteTaskActions = {
		task: (t) => lookup.byId.get(t),
		today: () => dayOfMoment(app.clock.now()),
		toggle: (t) => {
			const was = lookup.byId.get(t);
			if (!was) return;
			if (!was.done) celebrateDone(was.prio);
			void app.tasks.toggle(t);
		},
		open: (t, kept) => (taskPanel = { id: t, kept })
	};
	provideNoteTasks(noteTasks);

	/** The text as it is, and where the cursor is: the editor's when it is open, else the note's end. */
	function textHere(): { text: string; from: number; to: number } {
		const c = editor?.current();
		if (c) return c;
		const text = s.body;
		return { text, from: text.length, to: text.length };
	}
	/** [next] is the text: in the editor when it is open (one step for Ctrl Z), else saved as it is. */
	function writeText(next: string, cursor?: number) {
		if (editor) editor.edit(next, cursor);
		else vm.setBody(next);
	}
	const lineOf = (text: string, at: number) => text.slice(0, at).split('\n').length - 1;

	/** Task [t] in the note where [at] was: its block, the task attached to the note when it was to none, with its tags. */
	function putTask(t: Task, at: number, fresh: boolean) {
		const n = s.note;
		if (!n || n.type === 'template') return;
		const [next, end] = withTaskBlockAt(textHere().text, at, t.id, t.title);
		writeText(next, end);
		if (fresh) void app.tasks.update({ ...t, noteId: n.id, tags: capTags([...t.tags, ...n.tags]) });
		else if (t.noteId == null) void app.tasks.attachToNote(t.id, n.id);
	}

	/** Tasks → Attach task: where the cursor was when it was asked. */
	let attachAt = $state<number | null>(null);

	function onTasks(what: 'new' | 'attach' | 'make') {
		const n = s.note;
		if (!n || n.type === 'template') return toast('A template has no tasks: they are made from its notes');
		const here = textHere();
		if (what === 'new') {
			const at = here.from;
			openAdd('task', null, { space: n.space, project: n.projectId, onadded: (t) => putTask(t, at, true) });
		} else if (what === 'attach') attachAt = here.from;
		else void makeTasks(here);
	}

	/** Tasks → Make task: the selected lines (the cursor's) each a task, in the note's space, project and tags. */
	async function makeTasks(here: { text: string; from: number; to: number }) {
		const n = s.note;
		if (!n) return;
		const from = lineOf(here.text, here.from);
		const to = lineOf(here.text, here.to);
		const lines = taskLinesIn(here.text, from, to);
		if (lines.length === 0) return toast('Write something to do on the line first');
		const places = (await first(app.places.observePlaces())).map((p) => p.name);
		const settings = await first(app.settings.observeSettings());
		const made = new Map<number, { id: TaskId; title: string }>();
		for (const l of lines) {
			const parsed = parseTask(plainText(l.words), places, app.clock.now(), settings.dayParts).toTask(n.space);
			const t = await app.tasks.add({ ...parsed, noteId: n.id, projectId: n.projectId, done: l.done, source: l.words, tags: capTags([...parsed.tags, ...n.tags]) });
			made.set(l.line, { id: t.id, title: t.title });
		}
		toast(made.size === 1 ? `Task made: “${[...made.values()][0].title}”` : `${made.size} tasks made`);
		// written meanwhile: the lines made tasks go in all the same, where they were
		const mine = withTaskLines(here.text, lines, made).split('\n');
		const base = textHere().text;
		const theirs = base.split('\n');
		if (base === here.text) theirs.splice(0, theirs.length, ...mine);
		else for (let i = from; i <= to; i++) if (i < theirs.length && i < mine.length && taskRefOf(mine[i]) != null) theirs[i] = mine[i];
		const next = theirs.join('\n');
		const end = theirs.slice(0, to + 1).reduce((sum, l) => sum + l.length + 1, 0) - 1;
		writeText(next, Math.min(Math.max(end, 0), next.length));
	}

	const live: LiveHandlers = {
		open: (embed) => (panel = { embed }),
		list: (list) => {
			listFromWriting = writingNow;
			listPanel = list;
		},
		tasks: noteTasks,
		pictures
	};
	/** What the part's editor wrote, in the text: one step for Ctrl Z, the cursor in the text again. */
	function fromPanel(source: string | null, info = '') {
		const p = panel;
		panel = null;
		if (!p || !editor) return;
		const text = s.body;
		const next = source == null ? removed(p.embed, text) : rewritten(p.embed, text, source, info);
		if (next === text) return editor.focus();
		editor.edit(next);
		if (source == null) toast('Deleted', () => editor?.edit(text));
	}

	// ---- a list, from the button beside it in Live, in its panel (ListPanel), coming down from the top ----
	let listPanel = $state.raw<NoteList | null>(null);
	/** The text was being written when the panel opened: the cursor goes back in it. */
	let listFromWriting = false;
	/** What the list's panel made of its items, in the text: one step for Ctrl Z, the cursor by the words it was by. */
	function fromListPanel(items: NoteListItem[], doneLast: boolean) {
		const list = listPanel;
		listPanel = null;
		if (!list || !editor) return;
		const text = s.body;
		// the text changed under the panel: the list is not where it was
		const unchanged = text.length >= list.end && text.slice(list.start, list.end) === linesOf(list).join('\n');
		const next = unchanged ? withList(text, list, items, doneLast) : text;
		if (next !== text) editor.edit(next, undefined, listFromWriting);
		else if (listFromWriting) editor.focus();
	}

	// ---- where the note was left: it opens there, to read and to write (notePlace.ts) ----
	// svelte-ignore state_referenced_locally (a pane is made again for another note: see {#key})
	let place: NotePlace | null = readPlace(id);
	/** The lines in sight, from 0, in the preview or the editor: what the timeline shows. */
	let seen = $state.raw({ top: 0, bottom: 0 });
	let keeping: ReturnType<typeof setTimeout> | null = null;
	function keep(next: NotePlace) {
		place = next;
		if (keeping) clearTimeout(keeping);
		keeping = setTimeout(keepNow, 500);
	}
	function keepNow() {
		if (keeping) clearTimeout(keeping);
		keeping = null;
		if (place && !s.missing) keepPlace(id, place);
	}
	onDestroy(() => {
		if (keeping) keepNow();
	});
	/** The place, in the text as it is now; null for a note never left anywhere. */
	function here(): NotePlace | null {
		return place ? placeIn(place, s.body.split('\n')) : null;
	}
	/** Where the preview opens. A bookmark's notes are only a part of its text: they open at their start. */
	function previewStart(): number {
		const p = s.note?.type === 'bookmark' ? null : here();
		if (!p || p.top === 0) return 0;
		// an empty line between two blocks: the one after it
		const lines = s.body.split('\n');
		let top = p.top;
		while (top < lines.length - 1 && lines[top].trim() === '') top++;
		return top;
	}
	function onPreviewPlace(top: number, bottom: number) {
		seen = { top, bottom };
		if (s.note?.type === 'bookmark') return;
		if (place ? place.top !== top : top > 0) keep({ line: place?.line ?? top, column: place?.column ?? 0, mark: place?.mark ?? mark(s.body.split('\n')[top] ?? ''), top });
	}
	function onEditorPlace(p: EditorPlace) {
		seen = { top: p.top, bottom: p.bottom };
		keep({ line: p.line, column: p.column, top: p.top, mark: mark(p.words) });
	}
	/**
	 * Where the editor starts: where the cursor was left (Android 0.19), the text scrolled as it was; unlocked from the
	 * preview, where the cursor was if that is in sight, or at the part being read.
	 */
	let editorStart = $state.raw<{ line: number; column: number; top: number } | null>(null);
	/** The cursor in the text as the editor opens: a note just made, or one unlocked to write. */
	// svelte-ignore state_referenced_locally
	let autofocus = $state(startEditing);
	let started = false;
	$effect(() => {
		// the first time the editor is shown, locked or not: where it was left
		if (started || mode == null) return;
		started = true;
		if (!autofocus) editorStart = here();
	});
	function startEditingHere() {
		const p = here();
		if (s.note?.type === 'bookmark' || !p) editorStart = p;
		else if (p.line >= seen.top && (seen.bottom === 0 || p.line <= seen.bottom)) editorStart = { ...p, top: seen.top };
		else editorStart = { line: seen.top, column: 0, top: seen.top };
		started = true;
		autofocus = true;
	}
	// svelte-ignore state_referenced_locally
	if (startEditing) editorStart = place;

	// ---- the text in the middle of the window, not of the pane beside the sidebar (on the computer, one note on the
	// whole page: in the quick view the pane itself is in the middle of the window, NoteQuickView) ----
	let pageEl = $state<HTMLDivElement>();
	/** The room left and right of the text, in px, for it to be in the middle of the window; null: in the pane's. */
	let around = $state.raw<{ left: number; right: number } | null>(null);
	$effect(() => {
		const page = pageEl;
		if (!page || phone.current || split || view === 'quick') {
			around = null;
			return;
		}
		let last: { left: number; right: number } | null = null;
		const place = () => {
			const box = page.getBoundingClientRect();
			const style = getComputedStyle(page);
			const pad = parseFloat(style.getPropertyValue('--pad-x')) || 0;
			const column = parseFloat(style.getPropertyValue('--column')) || box.width;
			const width = Math.max(0, Math.min(column, box.width - 2 * pad));
			// where the text starts for its middle to be the window's, as near as there is room for
			const want = innerWidth / 2 - box.left - width / 2;
			const left = Math.round(Math.min(Math.max(pad, want), box.width - pad - width));
			const right = Math.max(pad, Math.round(box.width - left - width));
			// what was set is kept here, not read from [around]: the effect doesn't run again for what it sets
			if (last?.left !== left || last?.right !== right) around = last = { left, right };
		};
		place();
		const seen = new ResizeObserver(place);
		seen.observe(page);
		seen.observe(document.documentElement);
		addEventListener('resize', place);
		return () => {
			seen.disconnect();
			removeEventListener('resize', place);
		};
	});

	// ---- the timeline of a long note, on the computer ----
	let points = $state.raw<OutlinePoint[]>([]);
	let preview = $state<{ goTo(line: number, smooth?: boolean): void }>();
	$effect(() => {
		const body = s.body;
		if (phone.current || split || s.note?.type === 'bookmark') {
			points = [];
			return;
		}
		// a moment after the last key (or the note's opening), when the page is at rest
		let idle = 0;
		const read = () => void (points = outline(body, null));
		const timer = setTimeout(() => {
			if ('requestIdleCallback' in window) idle = requestIdleCallback(read, { timeout: 1500 });
			else read();
		}, 220);
		return () => {
			clearTimeout(timer);
			if (idle) cancelIdleCallback(idle);
		};
	});
	function goTo(line: number) {
		if (editor) editor.goTo(line);
		else preview?.goTo(line);
	}

	const bookmark = $derived(s.note?.type === 'bookmark' ? readBookmark(s.body) : null);
	/*
	 * A list made when lists were a kind of their own opens as a note: its text written in Live, its title its name
	 * (⋯ → Rename), as a note renamed. It stays a list in the data, for the phone that still has them.
	 */
	const KINDS = { note: 'note', list: 'note', bookmark: 'bookmark', template: 'template' } as const;
	const hint = 'Write in Markdown: # heading, - list, - [ ] to-do, **bold**, ==highlight==, #tag';
	const MODES: { locked: boolean; writing: Writing; name: string; what: string; icon: 'lock' | 'eye' | 'edit' }[] = [
		{ locked: true, writing: 'live', name: 'Preview', what: 'Read only, locked', icon: 'lock' },
		{ locked: false, writing: 'live', name: 'Live', what: 'Markdown rendered as you write', icon: 'eye' },
		{ locked: false, writing: 'markdown', name: 'Markdown', what: 'Written as it is', icon: 'edit' }
	];
</script>

<svelte:window onkeydown={onKeydown} onpagehide={() => keeping && keepNow()} />

{#snippet edited()}
	{#if s.edited}<span class="edited">{s.edited}</span>{/if}
{/snippet}

{#if s.loaded && s.missing}
	<article class="pane missing" class:split>
		<p>This note isn't here any more.</p>
		<button class="edit" onclick={onback}>Back</button>
	</article>
{:else if s.note && mode}
	<!-- data-quiet: on the page's grey in high colour too (its edge in its space's colour), as in low colour -->
	<article
		class="pane"
		class:split
		class:edge={view === 'full' && !split && !phone.current}
		class:focused={split && focused}
		data-quiet=""
		style={spaceStyle(s.space)}
		aria-label={s.note.title}
	>
		<div class="bar">
			{#if !split && view === 'full'}
				<button class="round" aria-label="Back to notes" title="Back" onclick={onback}><Icon name="back" /></button>
			{/if}
			<a class="crumb" href={sectionHref('notes', { space: s.note.space, project: s.note.projectId })}>
				<span class="dot"></span><span class="crumb-name">{s.space?.name ?? ''}</span>{#if s.project}<Icon name="chevronRight" size={14} /><Icon name={projectIconName(s.project.icon)} size={14} /><span class="crumb-name">{s.project.name}</span>{/if}{#if s.note.type === 'template'}<span class="crumb-kind">· Template</span>{:else if s.note.archived}<span class="crumb-kind">· Archived</span>{/if}
			</a>
			<!-- locked, the note is only read: nothing written by a click that meant to select -->
			<button
				class="round push"
				class:on={!editing}
				aria-pressed={!editing}
				aria-label={editing ? 'Lock: read only' : 'Unlock to write'}
				title={editing ? 'Lock: read only' : 'Unlock to write (E)'}
				onclick={() => choose(editing)}><Icon name={editing ? 'unlock' : 'lock'} size={split ? 18 : 20} /></button
			>
			<div class="menu-wrap">
				<button
					class="round"
					aria-label="More"
					aria-expanded={menuOpen}
					onclick={() => {
						if (!menuOpen && editing) settle();
						menuOpen = !menuOpen;
					}}><Icon name="more" /></button
				>
				{#if menuOpen}
					<div class="menu" role="menu">
						{#if s.note.type !== 'template'}
							<!-- first, as on the phone (0.23): pinned at the top of Notes, or to the archive -->
							<div class="first" role="group" aria-label="Pin and archive">
								<!-- an archived note isn't pinned while it is in the archive (its pin waits for it) -->
								{#if !s.note.archived}
									<button
										role="menuitem"
										onclick={() => {
											menuOpen = false;
											vm.togglePin();
										}}><Icon name="pin" size={18} />{s.note.pinned ? 'Unpin' : 'Pin'}</button
									>
								{/if}
								<button role="menuitem" onclick={() => { menuOpen = false; void vm.archive(!s.note!.archived); toast(s.note!.archived ? 'Back from the archive' : 'Archived'); }}
									><Icon name="archive" size={18} />{s.note.archived ? 'Unarchive' : 'Archive'}</button
								>
							</div>
						{/if}
						<!-- how the note is shown: read (the lock), written rendered, written as Markdown -->
						<div class="modes" role="group" aria-label="Show as">
							{#each MODES as m (m.name)}
								{@const on = m.locked ? !editing : editing && writing === m.writing}
								<button role="menuitemradio" aria-checked={on} onclick={() => choose(m.locked, m.locked ? writing : m.writing)}
									><Icon name={m.icon} size={18} /><span class="mode-words"><span class="mode-name">{m.name}</span><span class="mode-what">{m.what}</span></span
									>{#if on}<Icon name="check" size={18} />{/if}</button
								>
							{/each}
						</div>
						<!-- its name: the file it is saved as, what Search and its tasks call it; never over its text -->
						<button
							role="menuitem"
							onclick={() => {
								menuOpen = false;
								renaming = true;
							}}><Icon name="edit" size={18} />Rename</button
						>
						{#if s.linkedTasks > 0}
							<button role="menuitem" onclick={() => goto(`/tasks?note=${id}`)}><Icon name="tasks" size={18} />{s.linkedTasks} {s.linkedTasks === 1 ? 'task' : 'tasks'}</button>
						{/if}
						{#if s.note.type !== 'template'}
							<button role="menuitem" onclick={saveAsTemplate}><Icon name="copy" size={18} />Save as template</button>
						{/if}
						<button role="menuitem" onclick={() => exportAs('md')}><Icon name="download" size={18} />Save as Markdown</button>
						<button role="menuitem" onclick={() => exportAs('pallino')}><Icon name="download" size={18} />Save as .pallino</button>
						<button role="menuitem" title="Ctrl P" onclick={exportPdf}><Icon name="printer" size={18} />Export as PDF…</button>
						{#if versionsOn}
							<button
								role="menuitem"
								onclick={() => {
									menuOpen = false;
									historyOpen = true;
								}}><Icon name="history" size={18} />History…</button
							>
						{/if}
						{#if s.projects.length > 0}
							<label class="move"
								><span>Project</span><select
									aria-label="Project"
									value={s.note.projectId ?? ''}
									onchange={(e) => {
										vm.setProject((e.currentTarget.value || null) as never);
										menuOpen = false;
									}}
								>
									<option value="">No project</option>
									{#each s.projects as p (p.id)}<option value={p.id}>{p.name}</option>{/each}
								</select></label
							>
						{/if}
						{#if s.spaces.length > 1}
							<label class="move"
								><span>Move to</span><select
									value={s.note.space}
									onchange={(e) => {
										vm.moveTo(e.currentTarget.value as never);
										menuOpen = false;
									}}
								>
									{#each s.spaces as sp (sp.id)}<option value={sp.id}>{sp.name}</option>{/each}
								</select></label
							>
						{/if}
						<button role="menuitem" class="danger" onclick={() => ((menuOpen = false), (confirmDelete = true))}><Icon name="trash" size={18} />Delete</button>
					</div>
				{/if}
			</div>
			{#if split}
				<button class="round" aria-label="Keep only this note" title="Keep only this note" onclick={onkeep}><Icon name="expand" size={18} /></button>
				<button class="round" aria-label="Close this note" title="Close this note" onclick={onclose}><Icon name="close" size={16} /></button>
			{:else if !phone.current}
				<span class="sep"></span>
				<button class="pill" title="Open another note side by side" aria-label="Side by side" onclick={onsideBySide}><Icon name="split" /><span class="words">Side by side</span></button>
				<!-- as the tasks' side or centre: the notes chosen next open as this one is left -->
				<div class="seg" role="group" aria-label="Open notes">
					<button aria-pressed={view === 'quick'} aria-label="Quick view" title="Quick view" onclick={() => show('quick')}><Icon name="centerPanel" size={20} /></button>
					<button aria-pressed={view === 'full'} aria-label="Whole page" title="Whole page" onclick={() => show('full')}><Icon name="expand" size={20} /></button>
				</div>
				{#if view === 'quick'}
					<button class="round" aria-label="Close" title="Close (Esc)" onclick={onback}><Icon name="close" size={18} /></button>
				{/if}
			{/if}
		</div>

		{#if s.note.type === 'template'}
			<div class="template">
				<p>Type <code>@{templateShortcut(s.note.title) || 'its-title'}</code> in a note to insert this template's Markdown. Use <code>&lt;!-- comments --&gt;</code> for instructions hidden in preview.</p>
				<button class="use" onclick={useTemplate}><Icon name="copy" size={18} />Use template</button>
			</div>
		{/if}

		<div
			class="page"
			class:editing
			bind:this={pageEl}
			style:--pad-left={around ? `${around.left}px` : null}
			style:--pad-right={around ? `${around.right}px` : null}
		>
			{#if editing || !bookmark}
				<!-- locked, the note's view to read (.preview), the same editor -->
				<div class="write" class:preview={!editing} data-scroller>
					<div class="meta">{@render edited()}</div>
					<div
						class="text"
						onfocusin={() => (writingNow = true)}
						onfocusout={(e) => {
							// the text left (not for the bar over it, nor the part's editor): what is written settles
							if (e.relatedTarget instanceof Node && e.currentTarget.closest('.pane')?.contains(e.relatedTarget)) return;
							writingNow = false;
							if (!panel && !listPanel) settle();
						}}
					>
						<NoteEditor
							bind:this={editor}
							text={s.body}
							onchange={(t) => vm.setBody(t)}
							placeholder={hint}
							oncursor={onCursor}
							start={editorStart}
							onplace={onEditorPlace}
							onformat={(f) => (formatting = f)}
							onpictures={addPictures}
							live={writing === 'live' || !editing ? live : null}
							editable={editing}
							{autofocus}
						/>
					</div>
				</div>
			{:else}
				<NotePreview
					bind:this={preview}
					start={previewStart()}
					onplace={onPreviewPlace}
					body={bookmark ? bookmarkNotes(s.body) : s.body}
					ontodo={bookmark ? undefined : (line) => vm.toggleTodo(line)}
				>
					{#snippet head()}
						<div class="head" class:bare={!bookmark}>
							{@render edited()}
							{#if bookmark}
								<a class="bookmark" href={bookmark.url} target="_blank" rel="noopener noreferrer nofollow">
									{#if bookmark.imageUrl}<img src={bookmark.imageUrl} alt="" referrerpolicy="no-referrer" />{/if}
									<span class="b-title">{bookmark.title}</span>
									{#if bookmark.description}<span class="b-desc">{bookmark.description}</span>{/if}
									<span class="b-url"><Icon name="link" size={14} />{bookmark.url}</span>
								</a>
							{/if}
						</div>
					{/snippet}
				</NotePreview>
			{/if}
		</div>

		{#if points.length > 0}<NoteTimeline {points} top={seen.top} onpick={goTo} />{/if}

		<!-- over the end of the text, that goes on under it -->
		{#if editing}
			<!-- the bar under the text, as in the middle of the window as it is (--shift) -->
			<div class="foot editing" style:--shift={around ? `${(around.left - around.right) / 2}px` : null}>
				{#if shortcuts}
					<div class="shortcuts" role="toolbar" aria-label="Shortcuts">
						{#each shortcuts.choices as c (c.label)}
							<!-- the editor keeps the focus: a click doesn't take it -->
							<button onmousedown={(e) => e.preventDefault()} onclick={() => void pick(c)}>{c.label}</button>
						{/each}
					</div>
				{/if}
				<div class="format">
					<FormatBar state={formatting} busy={adding} oncommand={(c) => editor?.format(c)} onpictures={addPictures} ontasks={s.note.type === 'template' ? undefined : onTasks} />
				</div>
			</div>
		{/if}
	</article>
{/if}

{#if panel}
	<!-- a table's editor, loaded when one is opened -->
	{#await import('$lib/ui/notes/EmbedPanel.svelte') then { default: EmbedPanel }}
		{#key panel}
			<EmbedPanel embed={panel.embed} ondone={(source, info) => fromPanel(source, info)} ondelete={() => fromPanel(null)} />
		{/key}
	{/await}
{/if}

{#if listPanel}
	<!-- a list's panel, loaded when one is opened -->
	{#await import('$lib/ui/notes/ListPanel.svelte') then { default: ListPanel }}
		{#key listPanel}
			<ListPanel list={listPanel} ondone={fromListPanel} />
		{/key}
	{/await}
{/if}

{#if taskPanel}
	{@const p = taskPanel}
	<NoteTaskPanel
		id={p.id}
		kept={p.kept}
		actions={noteTasks}
		onclose={() => (taskPanel = null)}
		onopen={() => {
			const task = p.id;
			taskPanel = null;
			void goto(taskHref(ALL, task));
		}}
		ontakeoff={() => {
			const task = p.id;
			taskPanel = null;
			writeText(withoutRef(textHere().text, task));
		}}
	/>
{/if}

{#if attachAt != null}
	{@const at = attachAt}
	<AttachTaskDialog
		tasks={[...lookup.byId.values()].filter((t) => !textHere().text.includes(`${TASK_REF_OPEN}${t.id}|`))}
		today={dayOfMoment(app.clock.now())}
		onclose={() => {
			attachAt = null;
			editor?.focus();
		}}
		onpick={(t) => {
			const where = at;
			attachAt = null;
			putTask(t, where, false);
		}}
	/>
{/if}

{#if renaming && s.note}
	<RenameDialog
		kind={KINDS[s.note.type]}
		name={s.autoTitle ? '' : s.note.title}
		fromText={s.textTitle}
		template={s.note.type === 'template'}
		onclose={() => (renaming = false)}
		onrename={(name) => {
			renaming = false;
			void vm.rename(name);
		}}
	/>
{/if}

{#if confirmDelete && s.note}
	<ConfirmDialog
		open
		title={`Delete “${s.note.title.trim() || 'Untitled'}”?`}
		message="It goes to the trash for 30 days, with the links its tasks had to it."
		choices={[{ label: 'Delete', danger: true, action: () => void remove() }]}
		onclose={() => (confirmDelete = false)}
	/>
{/if}

<NoteHistoryDialog noteId={id} open={historyOpen} onclose={() => (historyOpen = false)} />

<style>
	.shortcuts {
		grid-area: shortcuts;
		justify-self: center;
		max-width: 100%;
		display: flex;
		gap: 6px;
		overflow-x: auto;
		padding: 6px;
		border-radius: 20px;
		background: var(--float);
		box-shadow: var(--shadow-float);
		scrollbar-width: thin;
	}
	.shortcuts button {
		flex: none;
		border: 0;
		border-radius: 16px;
		height: 32px;
		padding: 0 12px;
		background: rgba(255, 255, 255, 0.16);
		color: inherit;
		font: inherit;
		font-size: 14px;
		cursor: pointer;
	}
	.shortcuts button:hover {
		background: rgba(255, 255, 255, 0.26);
	}
	:global(:root[data-colour='low']) .shortcuts button {
		background: color-mix(in srgb, var(--neutral-container) 88%, var(--text));
	}
	.template {
		display: flex;
		flex-wrap: wrap;
		align-items: center;
		gap: 12px 16px;
		margin: 14px 0 0;
		font-size: 14px;
		line-height: 1.4;
	}
	.template p {
		flex: 1 1 280px;
		margin: 0;
		opacity: 0.9;
	}
	.template code {
		font-family: var(--code-font);
		font-variant-ligatures: none;
		font-size: 13px;
		background: rgba(255, 255, 255, 0.16);
		border-radius: 6px;
		padding: 1px 5px;
	}
	.template .use {
		display: inline-flex;
		align-items: center;
		gap: 8px;
		height: 44px;
		padding: 0 18px;
		border-radius: 22px;
		border: 0;
		background: #fff;
		color: var(--main);
		font: inherit;
		font-weight: 700;
		font-size: 15px;
		cursor: pointer;
	}
	.pane {
		position: relative;
		container: pane / inline-size;
		flex: 1;
		min-width: 0;
		min-height: 0;
		border-radius: 28px;
		background: var(--main);
		color: #fff;
		/* the text goes to the bottom edge, under what floats there */
		padding: 22px 28px 0;
		--pad-x: 28px;
		--float: color-mix(in srgb, var(--main) 78%, black);
		--foot: 112px;
		display: flex;
		flex-direction: column;
		max-width: var(--pane-max, 900px);
		box-shadow: var(--pane-shadow, 0 18px 48px rgba(0, 0, 0, 0.35));
		--ground: var(--main);
		/* the colours of a diagram on it (NoteDiagrams.kt, diagramLook) */
		--diagram-fill: color-mix(in srgb, black 18%, var(--main));
		--diagram-accent: #fff;
		--md-size: 17px;
		--md-gap: 10px;
	}
	.pane.edge {
		border-radius: 0;
		max-width: none;
		box-shadow: none;
	}
	.pane.split {
		border-radius: 22px;
		padding: 16px 20px 0;
		--pad-x: 20px;
		--foot: 96px;
		max-width: none;
		box-shadow: none;
		--md-size: 17px;
		--md-gap: 10px;
	}
	.pane.split.focused {
		box-shadow: 0 0 0 3px rgba(255, 255, 255, 0.85);
	}
	.missing {
		align-items: center;
		justify-content: center;
		gap: 16px;
		background: var(--frame-deep);
	}
	.bar {
		display: flex;
		flex-wrap: wrap;
		align-items: center;
		gap: 10px;
	}
	/* one row: the crumb gets shorter */
	.pane:not(.split) .bar {
		flex-wrap: nowrap;
	}
	.split .bar {
		gap: 8px;
	}
	.round {
		width: 44px;
		height: 44px;
		border-radius: 50%;
		border: 0;
		background: rgba(0, 0, 0, 0.17);
		color: #fff;
		display: flex;
		align-items: center;
		justify-content: center;
		flex: none;
	}
	.split .round {
		width: 36px;
		height: 36px;
	}
	.round:hover,
	.pill:hover {
		background: rgba(0, 0, 0, 0.27);
	}
	.round.on {
		background: #fff;
		color: var(--main);
	}
	.push {
		margin-left: auto;
	}
	.crumb {
		height: 40px;
		padding: 0 16px;
		border-radius: 999px;
		background: rgba(0, 0, 0, 0.17);
		display: flex;
		align-items: center;
		gap: 10px;
		font-size: 15px;
		font-weight: 500;
		text-decoration: none;
		color: #fff;
		min-width: 0;
		white-space: nowrap;
	}
	.crumb-name {
		min-width: 0;
		overflow: hidden;
		text-overflow: ellipsis;
	}
	.split .crumb {
		height: 36px;
		padding: 0 14px;
		font-size: 14px;
		gap: 8px;
	}
	.crumb :global(.ico) {
		opacity: 0.7;
	}
	.dot {
		width: 8px;
		height: 8px;
		border-radius: 50%;
		background: #fff;
	}
	.sep {
		width: 1px;
		height: 28px;
		background: rgba(255, 255, 255, 0.3);
		margin: 0 4px;
	}
	.pill {
		height: 44px;
		padding: 0 16px;
		border-radius: 999px;
		border: 0;
		background: rgba(0, 0, 0, 0.17);
		color: #fff;
		display: flex;
		align-items: center;
		gap: 8px;
		font-size: 15px;
		font-weight: 500;
		flex: none;
		white-space: nowrap;
	}
	@container pane (max-width: 660px) {
		.pill {
			width: 44px;
			padding: 0;
			justify-content: center;
		}
		.pill .words {
			display: none;
		}
	}
	.menu-wrap {
		position: relative;
	}
	.menu {
		position: absolute;
		right: 0;
		top: 52px;
		z-index: 10;
		min-width: 230px;
		background: var(--elevated);
		color: var(--text);
		border-radius: 18px;
		box-shadow: 0 12px 36px rgba(0, 0, 0, 0.3);
		padding: 8px;
		display: flex;
		flex-direction: column;
	}
	.menu button {
		display: flex;
		align-items: center;
		gap: 12px;
		border: 0;
		background: none;
		padding: 10px 12px;
		border-radius: 12px;
		text-align: left;
		font-size: 15px;
	}
	.menu button:hover {
		background: var(--chip);
	}
	.menu .danger {
		color: var(--danger);
	}
	/* Pin and Archive, first: a line under them */
	.first {
		display: flex;
		flex-direction: column;
		padding-bottom: 6px;
		margin-bottom: 4px;
		border-bottom: 1px solid var(--line);
	}
	/* how the note is shown: Preview, Live, Markdown, the one it is in ticked */
	.modes {
		display: flex;
		flex-direction: column;
		padding-bottom: 6px;
		margin-bottom: 4px;
		border-bottom: 1px solid var(--line);
	}
	.mode-words {
		flex: 1;
		display: flex;
		flex-direction: column;
	}
	.menu .modes button[aria-checked='true'] .mode-name {
		font-weight: 700;
	}
	.mode-what {
		font-size: 12px;
		color: var(--muted);
	}
	.crumb-kind {
		opacity: 0.8;
	}
	.move {
		display: flex;
		align-items: center;
		gap: 10px;
		padding: 6px 12px;
		font-size: 15px;
	}
	.move select {
		flex: 1;
		border: 1px solid var(--line);
		border-radius: 10px;
		padding: 6px 8px;
		background: var(--surface);
	}
	/* the part that scrolls goes to the pane's edges, its bar at the right edge, right of the timeline; the text as
	   wide as it was (--column), the room beside it the scroller's own: in the middle of the window where there is
	   room (--pad-left, --pad-right, measured), else of the pane (--page-pad) */
	.page {
		--column: 680px;
		--page-pad: max(var(--pad-x), calc((100% - var(--column)) / 2));
		width: auto;
		margin: 10px calc(-1 * var(--pad-x)) 0;
		display: flex;
		flex-direction: column;
		flex: 1;
		min-height: 0;
	}
	.split .page {
		--column: 560px;
	}
	/* the title and its line, over the text: they go with it */
	.head {
		display: flex;
		flex-direction: column;
		gap: 18px;
		padding: 46px 0 18px;
	}
	.split .head {
		gap: 16px;
		padding: 34px 0 16px;
	}
	.write {
		flex: 1;
		min-height: 0;
		overflow-y: auto;
		display: flex;
		flex-direction: column;
		padding-inline: var(--pad-left, var(--page-pad)) var(--pad-right, var(--page-pad));
		scrollbar-width: thin;
		scrollbar-color: color-mix(in srgb, currentColor 35%, transparent) transparent;
		/* the page doesn't move when the text is at its end */
		overscroll-behavior: contain;
	}
	.write .head {
		flex: none;
	}
	/* the text, as tall as it is: what is around it scrolls */
	.text {
		flex: 1 0 auto;
		display: flex;
		flex-direction: column;
	}
	/* a note is its text: when it was edited, small, over it */
	.meta,
	.head.bare {
		padding: 30px 0 10px;
		gap: 0;
	}
	.meta .edited,
	.head.bare .edited {
		margin-top: 0;
	}
	.split .meta,
	.split .head.bare {
		padding-top: 22px;
	}
	.edge .page {
		--column: 760px;
	}
	.bookmark {
		display: flex;
		flex-direction: column;
		gap: 6px;
		padding: 14px 16px;
		border-radius: 16px;
		background: rgba(0, 0, 0, 0.17);
		color: #fff;
		text-decoration: none;
	}
	.bookmark img {
		width: 100%;
		max-height: 220px;
		object-fit: cover;
		border-radius: 12px;
	}
	.b-title {
		font-size: 18px;
		font-weight: 700;
	}
	.b-desc {
		opacity: 0.9;
	}
	.b-url {
		display: flex;
		align-items: center;
		gap: 6px;
		opacity: 0.8;
		font-size: 14px;
		overflow-wrap: anywhere;
	}
	.foot {
		position: absolute;
		z-index: 4;
		left: 28px;
		right: 28px;
		bottom: 24px;
		display: flex;
		justify-content: flex-end;
		/* what is under it can be touched where there is nothing of its own */
		pointer-events: none;
	}
	.foot > :global(*) {
		pointer-events: auto;
	}
	.split .foot {
		left: 20px;
		right: 20px;
		bottom: 18px;
	}
	/* writing: the bar in the middle; where there isn't room for it there, scrolling */
	.foot.editing {
		display: grid;
		grid-template: 'shortcuts shortcuts shortcuts' auto '. format .' auto / minmax(0, 1fr) auto minmax(0, 1fr);
		align-items: center;
		gap: 10px 12px;
	}
	.format {
		grid-area: format;
		transform: translateX(var(--shift, 0px));
		min-width: 0;
		display: flex;
		border-radius: 16px;
		background: var(--float);
		box-shadow: var(--shadow-float);
	}
	@container pane (max-width: 800px) {
		.foot.editing {
			grid-template: 'shortcuts' auto 'format' auto / minmax(0, 1fr);
		}
		.format {
			justify-self: start;
			max-width: 100%;
			transform: none;
		}
	}
	.edited {
		font-size: 14px;
		line-height: 1.3;
		margin-top: -10px;
		color: rgba(255, 255, 255, 0.8);
	}
	.edit {
		height: 52px;
		padding: 0 24px;
		border-radius: 999px;
		border: 0;
		background: #fff;
		color: var(--main);
		font-size: 17px;
		font-weight: 500;
		display: flex;
		align-items: center;
		gap: 10px;
		box-shadow: var(--shadow-float);
	}
	.split .edit {
		height: 46px;
		padding: 0 20px;
		font-size: 16px;
		gap: 8px;
	}
	/* the switch of the views, as the tasks' (TaskDetail.svelte): the one it is in, white */
	.seg {
		height: 44px;
		padding: 3px;
		border-radius: 999px;
		background: rgba(0, 0, 0, 0.17);
		display: flex;
		gap: 2px;
		flex: none;
	}
	.seg button {
		width: 44px;
		height: 38px;
		border-radius: 999px;
		border: 0;
		background: transparent;
		color: #fff;
		display: flex;
		align-items: center;
		justify-content: center;
	}
	.seg button[aria-pressed='true'] {
		background: #fff;
		color: var(--main);
		cursor: default;
	}
	.seg button:not([aria-pressed='true']):hover {
		background: rgba(0, 0, 0, 0.12);
	}
	/*
	 * Low colour, and in high colour too (data-quiet): the note on the page's grey with the page's text (ui/theme/Theme.kt,
	 * Space.header). The title is in the space's ink; its dot, a chosen button and Edit keep the space's colour. On a
	 * phone too: in its space's colour from edge to edge, as on Android, it was too loud.
	 */
	:global(:root[data-colour='low']) .pane,
	.pane[data-quiet] {
		--ground: var(--backdrop);
		--diagram-fill: var(--neutral-container);
		--diagram-accent: var(--main);
		--float: var(--neutral-container);
		background: var(--backdrop);
		color: var(--text);
		box-shadow: var(--pane-shadow, 0 12px 36px rgba(0, 0, 0, 0.14));
	}
	:global(:root[data-colour='low']) .pane.edge,
	:global(:root[data-colour='low']) .pane.split,
	.pane[data-quiet].edge,
	.pane[data-quiet].split:not(.focused) {
		box-shadow: none;
	}
	:global(:root[data-colour='low']) .pane.split.focused {
		box-shadow: 0 0 0 3px var(--main);
	}
	/*
	 * High colour on the grey: the edge is the space's colour, to be seen at a glance; one of two side by side is chosen
	 * with a white ring around it. On the whole page the edge is its area's (NoteScreen, NoteQuickView).
	 */
	:global(:root:not([data-colour])) .pane[data-quiet]:not(.edge) {
		border: 3px solid var(--main);
	}
	/*
	 * Extra high colour: the note on a soft gradient of its space's tint, from its top down (Space.noteBrush); what is on it
	 * takes a shade of the space's colour instead of the grey.
	 */
	:global(:root[data-colour='extra']) .pane[data-quiet] {
		--ground: var(--tint-faint);
		--float: color-mix(in srgb, var(--main) 14%, var(--tint));
		--diagram-fill: color-mix(in srgb, var(--main) 12%, var(--tint-faint));
		background: linear-gradient(180deg, var(--tint), var(--tint-faint));
	}
	:global(:root[data-colour='extra']) [data-quiet] .round,
	:global(:root[data-colour='extra']) [data-quiet] .pill,
	:global(:root[data-colour='extra']) [data-quiet] .crumb,
	:global(:root[data-colour='extra']) [data-quiet] .bookmark,
	:global(:root[data-colour='extra']) [data-quiet] .seg {
		background: color-mix(in srgb, var(--main) 14%, var(--tint));
		color: var(--ink);
	}
	:global(:root[data-colour='extra']) [data-quiet] .seg button {
		color: var(--ink);
	}
	:global(:root[data-colour='extra']) [data-quiet] .round:hover,
	:global(:root[data-colour='extra']) [data-quiet] .pill:hover,
	:global(:root[data-colour='extra']) [data-quiet] .seg button:not([aria-pressed='true']):hover {
		background: color-mix(in srgb, var(--main) 24%, var(--tint));
	}
	:global(:root[data-colour='low']) .round,
	:global(:root[data-colour='low']) .pill,
	:global(:root[data-colour='low']) .crumb,
	:global(:root[data-colour='low']) .bookmark,
	:global(:root[data-colour='low']) .seg,
	[data-quiet] .round,
	[data-quiet] .pill,
	[data-quiet] .crumb,
	[data-quiet] .bookmark,
	[data-quiet] .seg {
		background: var(--neutral-container);
		color: var(--text);
	}
	:global(:root[data-colour='low']) .seg button,
	[data-quiet] .seg button {
		color: var(--text);
	}
	:global(:root[data-colour='low']) .round:hover,
	:global(:root[data-colour='low']) .pill:hover,
	:global(:root[data-colour='low']) .seg button:not([aria-pressed='true']):hover,
	[data-quiet] .round:hover,
	[data-quiet] .pill:hover,
	[data-quiet] .seg button:not([aria-pressed='true']):hover {
		background: color-mix(in srgb, var(--neutral-container) 88%, var(--text));
	}
	:global(:root[data-colour='low']) .round.on,
	:global(:root[data-colour='low']) .edit,
	:global(:root[data-colour='low']) .seg button[aria-pressed='true'],
	:global(:root[data-colour='low']) .template .use,
	[data-quiet] .round.on,
	[data-quiet] .seg button[aria-pressed='true'],
	[data-quiet] .template .use {
		background: var(--main);
		color: #fff;
	}
	:global(:root[data-colour='low']) .template code,
	[data-quiet] .template code {
		background: var(--neutral-container);
	}
	:global(:root[data-colour='low']) .dot,
	[data-quiet] .dot {
		background: var(--main);
	}
	:global(:root[data-colour='low']) .sep,
	[data-quiet] .sep {
		background: color-mix(in srgb, var(--text) 18%, transparent);
	}
	:global(:root[data-colour='low']) .edited,
	[data-quiet] .edited {
		color: var(--muted);
	}
	@media (max-width: 860px) {
		/* to the edges of the screen: the space's colour is a band along its top, under the bar in that colour */
		:global(:root:not([data-colour='low'])) .pane[data-quiet]:not(.edge) {
			border: 0;
			box-shadow: inset 0 4px 0 var(--main);
		}
		.pane {
			padding: calc(16px + var(--safe-top)) 20px 0;
			--pad-x: 20px;
			--foot: calc(88px + var(--safe-bottom));
			border-radius: 0;
			max-width: none;
			box-shadow: none;
			--md-size: 17px;
		}
		.bar {
			flex-wrap: nowrap;
			gap: 8px;
		}
		.crumb {
			height: 40px;
			padding: 0 14px;
			gap: 7px;
			font-size: 14px;
		}
		.page {
			margin-top: 8px;
		}
		.head {
			gap: 14px;
			padding: 10px 0 14px;
		}
		.meta,
		.head.bare {
			padding: 6px 0 8px;
		}
		.foot {
			left: 16px;
			right: 16px;
			bottom: calc(14px + var(--safe-bottom));
		}
		.edit {
			height: 48px;
			font-size: 16px;
		}
		/* over the keyboard: one row, the bar scrolling under a finger */
		.foot.editing {
			grid-template: 'shortcuts' auto 'format' auto / minmax(0, 1fr);
			gap: 8px;
		}
		.format {
			max-width: 100%;
			justify-self: start;
		}
		.edited {
			font-size: 13px;
			margin-top: -8px;
		}
	}
</style>
