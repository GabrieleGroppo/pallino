<script lang="ts">
	import { onDestroy, tick, type Snippet } from 'svelte';
	import { goto } from '$app/navigation';
	import type { NoteId } from '$lib/data/ids';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { shell } from '$lib/ui/context';
	import { download, withoutPictures } from '$lib/ui/download';
	import { noteHref, taskHref } from '$lib/ui/navigation';
	import { templateShortcut } from '$lib/logic/notes/templates';
	import { first } from '$lib/data/Flow';
	import { phone } from '$lib/ui/phone.svelte';
	import { spaceStyle } from '$lib/ui/theme/palettes';
	import FormatBar from './FormatBar.svelte';
	import NoteEditor from './NoteEditor.svelte';
	import NoteTimeline from './NoteTimeline.svelte';
	import RenameDialog from './RenameDialog.svelte';
	import { forgetPlaces, keepPlace, mark, placeIn, readPlace, type NotePlace } from './notePlace';
	import { forgetModes, keepMode, readMode, type NoteMode, type Writing } from './noteModes';
	import { outline, type OutlinePoint } from '$lib/logic/notes/outline';
	import type { EditorPlace, FormatCommand } from './codemirror';
	import { NoteWriting } from './NoteWriting.svelte';
	import NoteShortcuts from './NoteShortcuts.svelte';
	import NoteWritingPanels from './NoteWritingPanels.svelte';
	import { printNote } from './printNote';
	import { NoteViewModel } from './NoteViewModel.svelte';
	import NoteHistoryDialog from '$lib/ui/cloud/NoteHistoryDialog.svelte';
	import ConfirmDialog from '$lib/ui/components/ConfirmDialog.svelte';
	import type { TaskId } from '$lib/data/ids';
	import { capTags, type Task } from '$lib/data/tasks/Task';
	import { parseTask } from '$lib/logic/core/sharedCore';
	import { plainText } from '$lib/logic/notes/NoteLanguage';
	import { TASK_REF_OPEN, taskLinesIn, taskRefOf, withRefsAsTodos, withTaskBlockAt, withTaskLines, withoutRef } from '$lib/logic/notes/noteTaskRefs';
	import { dayOfMoment } from '$lib/logic/time';
	import { celebrateDone } from '$lib/ui/components/celebrate';
	import { ALL } from '$lib/ui/navigation';
	import { NoteTaskLookup, provideNoteTasks, type NoteTaskActions } from './noteTasks.svelte';
	import ContextMenu, { type ContextMenuState } from '$lib/ui/components/ContextMenu.svelte';
	import AttachTaskDialog from './AttachTaskDialog.svelte';

	let {
		id,
		onback,
		header,
		startEditing = false
	}: {
		id: NoteId;
		/** The cursor in its text at once: a note just made. */
		startEditing?: boolean;
		onback: () => void;
		header: Snippet<[actions: Snippet, back: () => void]>;
	} = $props();

	const { app, toast, openAdd } = shell();
	// svelte-ignore state_referenced_locally (a pane is made again for another note: see {#key})
	const vm = new NoteViewModel(app, id);
	onDestroy(() => void vm.dispose());
	const s = $derived(vm.uiState);

	/*
	 * How the note is shown (NotesScreen.kt since 0.22): it opens drawn and ready to be written in, Live, or locked (only
	 * read, where its to-dos can still be ticked), as it was left in this browser. The lock at the top switches. The menu offers
	 * Preview, Live and Markdown. Locked, it is the same editor drawn as Live, only read (codemirror.ts, live.ts): the two
	 * look alike by being one, and the lock keeps the place.
	 */
	let mode = $state<NoteMode | null>(null);
	$effect(() => {
		const n = s.note;
		if (n && mode == null) mode = startEditing ? { ...readMode(id), locked: false } : readMode(id);
	});
	const editing = $derived(mode != null && !mode.locked);
	const writing = $derived<Writing>(mode?.writing ?? 'live');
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
		// unlocked to write: the editor is there, where it was read
		if (!locked) autofocus = true;
		mode = { locked, writing: w };
		keepMode(id, mode);
		if (!locked && editor) {
			// the cursor in the text once it can be written in: where it was if in sight, else at what is being read
			if (wasEditing) editor.focus();
			else void tick().then(() => editor?.focusInSight());
		}
	}

	async function back() {
		if (keeping) keepNow();
		if (await vm.flush()) onback();
	}

	// as on the phone, deleting a note asks first (it goes to the trash for 30 days, and Undo brings it back)
	let confirmDelete = $state(false);

	async function remove() {
		confirmDelete = false;
		menuOpen = false;
		const title = s.note?.title ?? '';
		const entry = await vm.delete();
		if (entry == null) return;
		if (keeping) clearTimeout(keeping);
		keeping = null;
		forgetPlaces(id);
		forgetModes(id);
		onback();
		if (entry != null) toast(`Deleted “${title}”`, async () => void (await app.trash.restore(entry)));
	}

	/** A note made from this template, opened to write in it (App.kt, useTemplate). */
	async function useTemplate() {
		if (!(await vm.finishEditing())) return;
		const made = await app.notes.useTemplate(id);
		if (!made) return;
		toast('Note created from template');
		void goto(noteHref(made.id, { edit: '1' }));
	}

	/** A copy of this note kept as a template; the note stays as it is. */
	async function saveAsTemplate() {
		menuOpen = false;
		if (!(await vm.flush())) return;
		const template = await app.notes.saveAsTemplate(id);
		if (template) toast('Template saved', () => void goto(noteHref(template.id)), 'Open');
	}

	async function exportAs(format: 'pallino' | 'md') {
		menuOpen = false;
		// what was typed a moment ago is in the file too
		if (!(await vm.flush())) return;
		const f = await vm.exportFile(format);
		if (!f) return;
		download(f.name, f.data, typeof f.data !== 'string' ? 'application/zip' : format === 'md' ? 'text/markdown' : 'text/plain');
		if (f.missing > 0) toast(`Saved ${withoutPictures(f.missing)}`);
	}

	// ---- Tidy Markdown: AI lays out the note's text, its words the same; there with AI in the cloud (Profile → AI) ----
	let aiCloud = $state(false);
	onDestroy(app.settings.observeSettings().subscribe((x) => (aiCloud = x.aiMode === 'Cloud')));
	let tidying = $state.raw<AbortController | null>(null);
	onDestroy(() => tidying?.abort());

	async function tidyMarkdown() {
		menuOpen = false;
		if (tidying) return;
		const stop = (tidying = new AbortController());
		const text = textHere().text;
		toast('Tidying the Markdown…', () => stop.abort(), 'Cancel');
		try {
			const { tidyNote } = await import('$lib/data/ai/TidyNote');
			const result = await tidyNote(app.aiKey, app.settings, text, stop.signal);
			if (stop.signal.aborted) return;
			if (result.kind === 'problem') toast(result.message, result.profile ? () => void goto('/profile#tidy') : undefined, 'Profile');
			else if (result.text === text) toast('Already tidy');
			// what was written meanwhile isn't the AI's to put back
			else if (!editing || textHere().text !== text) toast('The note changed meanwhile: tidy it again');
			else {
				writeText(result.text);
				toast('Markdown tidied', () => {
					if (textHere().text === result.text) writeText(text);
				});
			}
		} catch (e) {
			if (!stop.signal.aborted) {
				console.error(e);
				toast("Couldn't tidy the note. It stays as it was.");
			}
		} finally {
			if (tidying === stop) tidying = null;
		}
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
		if (document.querySelector('dialog[open]')) return;
		const target = e.target as HTMLElement;
		const inEditor = !!target.closest('.cm-editor');
		const inField = ['INPUT', 'TEXTAREA', 'SELECT'].includes(target.tagName) || inEditor;
		if (e.key === 'Escape') {
			// what the editor took (Ctrl F's panel closed) is done
			if (e.defaultPrevented) return;
			if (menuOpen) menuOpen = false;
			// Leave the text or title first. A second Escape returns to the list.
			else if (inEditor || target.classList.contains('note-title')) (document.activeElement as HTMLElement | null)?.blur();
			else if (!inField) void back();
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

	let editor = $state<{
		replace(from: number, to: number, insert: string): void;
		goTo(line: number): void;
		format(c: FormatCommand): void;
		edit(next: string, cursor?: number, focus?: boolean): void;
		focus(): void;
		current(): { text: string; from: number; to: number } | null;
		search(): void;
		focusInSight(): void;
		focusBeside(x: number, y: number): void;
	}>();
	let formatBar = $state<{ pickPictures(): void }>();
	// ---- tasks in the note (0.25): a task's block is the task itself, ticked and opened from the note ----
	const lookup = new NoteTaskLookup(app);
	onDestroy(() => lookup.destroy());
	/** The menu of a task's block: open it, take it off the note, delete it. */
	let taskMenu = $state.raw<ContextMenuState | null>(null);
	const noteTasks: NoteTaskActions = {
		task: (t) => lookup.byId.get(t),
		today: () => dayOfMoment(app.clock.now()),
		toggle: (t) => {
			const was = lookup.byId.get(t);
			if (!was) return;
			if (!was.done) celebrateDone(was.prio);
			void app.tasks.toggle(t);
		},
		open: (t) => void goto(taskHref(ALL, t)),
		menu: (t, kept, x, y) => {
			const task = lookup.byId.get(t);
			taskMenu = {
				x,
				y,
				label: `Task: ${task?.title ?? kept}`,
				items: [
					...(task ? [{ label: 'Open', icon: 'expand', onclick: () => noteTasks.open(t) }] : []),
					{ label: 'Take off the note', icon: 'close', onclick: () => writeText(withoutRef(textHere().text, t)) },
					...(task ? [{ kind: 'rule' as const }, { label: 'Delete task', icon: 'trash', danger: true, onclick: () => void deleteTask(task) }] : [])
				]
			};
		}
	};

	/** Deletes [t] (to the trash, with its subtasks) and its blocks in the note; Undo brings back both. */
	async function deleteTask(t: Task) {
		const text = textHere().text;
		writeText(withoutRef(text, t.id));
		const entry = await app.tasks.deleteTree(t.id);
		toast(`Deleted “${t.title}”`, async () => {
			if (entry) await app.trash.restore(entry);
			writeText(text);
		});
	}
	provideNoteTasks(noteTasks);

	/**
	 * A click in the room beside the text puts the cursor on that line: out of the text, the words typed next would be
	 * the app's shortcuts ("s" goes to Spaces). A drag that ended there is a selection, and stays.
	 */
	let pressed = { x: 0, y: 0 };
	function besideText(e: MouseEvent) {
		// where the click came through: a box just ticked is drawn again, and its old one is in no page by now
		const within = e.composedPath().some((el) => el instanceof Element && el.matches('.cm-editor, input, button, a'));
		if (!editing || e.button !== 0 || e.defaultPrevented || within || Math.hypot(e.clientX - pressed.x, e.clientY - pressed.y) > 4) return;
		// the scroll bar is the scroller's too
		const scroller = e.currentTarget as HTMLElement;
		if (e.clientX > scroller.getBoundingClientRect().left + scroller.clientWidth) return;
		editor?.focusBeside(e.clientX, e.clientY);
	}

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
		if (t.space !== n.space || (t.projectId ?? null) !== (n.projectId ?? null)) return;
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
		const settings = await first(app.settings.observeSettings());
		const made = new Map<number, { id: TaskId; title: string }>();
		for (const l of lines) {
			const parsed = parseTask(plainText(l.words), app.clock.now(), settings.dayParts).toTask(n.space);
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

	// ---- the editor's mechanics, the same as Add's (NoteWriting): "@", pictures, a list's panel ----
	// its pictures come from its space on Pallino Cloud, when this browser hasn't them
	const w = new NoteWriting({
		app,
		editor: () => editor,
		text: () => s.body,
		space: () => s.note?.space ?? null,
		spaceName: (id) => s.spaces.find((sp) => sp.id === id)?.name,
		canInsert: () => editing,
		writingNow: () => writingNow,
		tasks: noteTasks,
		toast
	});
	onDestroy(w.watchTemplates());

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
		if (!p) editorStart = p;
		else if (p.line >= seen.top && (seen.bottom === 0 || p.line <= seen.bottom)) editorStart = { ...p, top: seen.top };
		else editorStart = { line: seen.top, column: 0, top: seen.top };
		started = true;
		autofocus = true;
	}
	// svelte-ignore state_referenced_locally
	if (startEditing) editorStart = place;

	// Centre the writing column in the window, accounting for the sidebar.
	let pageEl = $state<HTMLDivElement>();
	/** The room left and right of the text, in px, for it to be in the middle of the window; null: in the pane's. */
	let around = $state.raw<{ left: number; right: number } | null>(null);
	$effect(() => {
		const page = pageEl;
		if (!page || phone.current) {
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
	$effect(() => {
		const body = s.body;
		if (phone.current) {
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
		editor?.goTo(line);
	}

	const hint = 'Start writing…';
	const MODES: { locked: boolean; writing: Writing; name: string; what: string; icon: 'lock' | 'eye' | 'edit' }[] = [
		{ locked: true, writing: 'live', name: 'Preview', what: 'Read only, locked', icon: 'lock' },
		{ locked: false, writing: 'live', name: 'Live', what: 'Markdown rendered as you write', icon: 'eye' },
		{ locked: false, writing: 'markdown', name: 'Markdown', what: 'Written as it is', icon: 'edit' }
	];
</script>

<svelte:window onkeydown={onKeydown} onpagehide={() => keeping && keepNow()} />

{#snippet edited()}
	<!-- its room is there before its words: they come at the first change, and would move the text being written -->
	<span class="edited">{s.edited}</span>
{/snippet}

{#snippet commands()}
	{#if s.note && mode}
		<!-- locked, the note is only read: nothing written by a click that meant to select -->
		<button
			class="round"
			class:on={!editing}
			aria-pressed={!editing}
			aria-label={editing ? 'Lock: read only' : 'Unlock to write'}
			title={editing ? 'Lock: read only' : 'Unlock to write (E)'}
			onclick={() => choose(editing)}><Icon name={editing ? 'unlock' : 'lock'} size={20} /></button
		>
		<div class="menu-wrap">
			<button
				class="round"
				aria-label="More"
				title="Note options"
				aria-haspopup="menu"
				aria-expanded={menuOpen}
				onclick={() => {
					if (!menuOpen && editing) settle();
					menuOpen = !menuOpen;
				}}><Icon name="chevronDown" size={18} /></button
			>
			{#if menuOpen}
				<div class="menu" role="menu">
					{#if s.note.type !== 'template'}
						<div class="first">
							<button role="menuitem" onclick={async () => { menuOpen = false; const archive = !s.note!.archived; if (await vm.archive(archive)) toast(!archive ? 'Back from the archive' : 'Archived'); }}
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
					{#if aiCloud && editing}
						<button role="menuitem" disabled={tidying != null} title="AI in the cloud puts the Markdown in order: the words stay the same" onclick={tidyMarkdown}
							><Icon name="sparkle" size={18} />{tidying ? 'Tidying…' : 'Tidy Markdown'}</button
						>
					{/if}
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
	{/if}
{/snippet}

{@render header(commands, back)}

{#if s.loaded && s.missing}
	<article class="pane missing">
		<p>This note isn't here any more.</p>
		<button class="edit" onclick={onback}>Back</button>
	</article>
{:else if s.note && mode}
	<article
		class="pane"
		class:edge={!phone.current}
		style={spaceStyle(s.space)}
		aria-label={s.title || s.note.title}
	>


		{#if s.saveFailed}
			<div class="template" role="alert">
				<p>Couldn’t save this note. Keep it open or copy your text before leaving.</p>
				<button class="use" onclick={() => vm.finishEditing()}>Try again</button>
			</div>
		{/if}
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
			<!-- locked, the note's view to read (.preview), the same editor -->
			<!-- svelte-ignore a11y_no_static_element_interactions, a11y_click_events_have_key_events (the text itself has the keyboard) -->
			<div class="write" class:preview={!editing} data-scroller onpointerdown={(e) => (pressed = { x: e.clientX, y: e.clientY })} onclick={besideText}>
				<div class="meta">
					{#if !s.leadingH1}
						{#if editing}
							<input
								class="note-title"
								type="text"
								aria-label="Note title"
								maxlength="120"
								value={s.title}
								placeholder={s.textTitle}
								oninput={(e) => vm.setTitle(e.currentTarget.value)}
								onblur={() => vm.commitTitle()}
								onkeydown={(e) => {
									if (e.key === 'Enter') {
										e.preventDefault();
										vm.commitTitle();
										editor?.focus();
									}
								}}
							/>
						{:else}
							<span class="note-title">{s.title}</span>
						{/if}
					{/if}
					{@render edited()}
				</div>
				<div
					class="text"
					onfocusin={() => (writingNow = true)}
					onfocusout={(e) => {
						// the text left (not for the bar over it, nor a list's editor): what is written settles
						const pane = e.currentTarget.closest('.pane');
						if (e.relatedTarget instanceof Node && pane?.contains(e.relatedTarget)) return;
						// from a table's cell to another, or to the text, the keyboard is nowhere for a moment
						queueMicrotask(() => {
							if (document.hasFocus() && document.activeElement !== document.body && pane?.contains(document.activeElement)) return;
							writingNow = false;
							if (!w.listPanel) settle();
						});
					}}
				>
					<NoteEditor
						bind:this={editor}
						text={s.body}
						onchange={(t) => vm.setBody(t)}
						placeholder={hint}
						oncursor={w.onCursor}
						start={editorStart}
						onplace={onEditorPlace}
						onformat={(f) => (w.formatting = f)}
						onpictures={w.addPictures}
						live={writing === 'live' || !editing ? w.live : null}
						editable={editing}
						slash={() => w.slash(() => formatBar?.pickPictures(), s.note?.type === 'template' ? [] : [
							{ label: 'New task', icon: 'plus', names: 'nuova task attività', act: () => onTasks('new') },
							{ label: 'Attach task', icon: 'link', names: 'allega collega task attività', act: () => onTasks('attach') }
						])}
						{autofocus}
					/>
				</div>
			</div>
		</div>

		{#if points.length > 0}<NoteTimeline {points} top={seen.top} onpick={goTo} />{/if}

		<!-- over the end of the text, that goes on under it -->
		{#if editing}
			<!-- the bar under the text, as in the middle of the window as it is (--shift) -->
			<div class="foot editing" style:--shift={around ? `${(around.left - around.right) / 2}px` : null}>
				{#if w.shortcuts}<div class="shortcuts"><NoteShortcuts writing={w} /></div>{/if}
				<div class="format">
					<FormatBar bind:this={formatBar} state={w.formatting} busy={w.adding} oncommand={(c) => editor?.format(c)} onpictures={w.addPictures} ontasks={s.note.type === 'template' ? undefined : onTasks} />
				</div>
			</div>
		{/if}
	</article>
{/if}

<NoteWritingPanels writing={w} />

<ContextMenu menu={taskMenu} onclose={() => (taskMenu = null)} />

{#if attachAt != null && s.note}
	{@const at = attachAt}
	{@const note = s.note}
	<AttachTaskDialog
		tasks={[...lookup.byId.values()].filter(
			(t) => t.space === note.space && (t.projectId ?? null) === (note.projectId ?? null) && !textHere().text.includes(`${TASK_REF_OPEN}${t.id}|`)
		)}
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
		kind={s.note.type}
		name={s.autoTitle ? '' : s.title}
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
		display: grid;
		min-width: 0;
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
		background: var(--neutral-container);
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
		/* the page's grey with the page's text; the space's colour is on its dot, a chosen button and Edit */
		background: var(--surface);
		color: var(--text);
		/* the text goes to the bottom edge, under what floats there */
		padding: 0 28px;
		--pad-x: 28px;
		--float: var(--neutral-container);
		/* room under the last line for it to come up to the top: one doesn't write at the foot of the screen, and the
		   last headings of the timeline get there too (56px of the app's bar, 100px of a heading and its first line) */
		--foot: max(112px, calc(100dvh - 156px));
		display: flex;
		flex-direction: column;
		max-width: var(--pane-max, 900px);
		box-shadow: 0 12px 36px rgba(0, 0, 0, 0.14);
		--ground: var(--surface);
		/* the colours of a diagram on it (NoteDiagrams.kt, diagramLook) */
		--diagram-fill: var(--neutral-container);
		--diagram-accent: var(--main);
		--md-size: 17px;
		--md-gap: 10px;
	}
	.pane.edge {
		border-radius: 0;
		max-width: none;
		box-shadow: none;
	}
	.missing {
		align-items: center;
		justify-content: center;
		gap: 16px;
	}
	.round {
		width: 34px;
		height: 34px;
		border-radius: 7px;
		border: 0;
		background: transparent;
		color: var(--muted);
		display: grid;
		place-items: center;
	}
	.round:hover, .round.on {
		background: var(--chip);
		color: var(--text);
	}
	.menu-wrap {
		position: relative;
	}
	.menu {
		position: absolute;
		right: 0;
		top: calc(100% + 8px);
		z-index: 10;
		min-width: 230px;
		max-height: calc(100dvh - 130px - var(--safe-top) - var(--safe-bottom));
		overflow-y: auto;
		overscroll-behavior: contain;
		scrollbar-width: thin;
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
	/* Separate Archive from the editing modes. */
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
		margin-inline: calc(-1 * var(--pad-x));
		display: flex;
		flex-direction: column;
		flex: 1;
		min-height: 0;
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
	/* the text, as tall as it is: what is around it scrolls */
	.text {
		flex: 1 0 auto;
		display: flex;
		flex-direction: column;
	}
	/* a note's small stable title (when there is no leading # H1) and when it was edited, subtle over the text */
	.meta {
		padding: clamp(24px, 7vh, 68px) 0 14px;
		display: flex;
		flex-direction: column;
		gap: 4px;
	}
	.note-title {
		display: block;
		width: 100%;
		padding: 0;
		margin: 0;
		border: 0;
		background: transparent;
		color: var(--muted);
		font: 500 14px/1.35 var(--font);
		letter-spacing: -0.005em;
		outline: none;
		overflow-wrap: anywhere;
	}
	input.note-title:hover,
	input.note-title:focus {
		color: var(--text);
	}
	input.note-title::placeholder {
		color: var(--faint);
	}
	.meta .edited {
		margin-top: 0;
	}
	.edge .page {
		--column: 704px;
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
		border-radius: 14px;
		background: var(--surface);
		color: var(--text);
		box-shadow: 0 0 0 1px color-mix(in srgb, currentColor 8%, transparent), 0 3px 8px #0001, 0 8px 26px #0001;
	}
	@container pane (max-width: 800px) {
		.foot.editing {
			grid-template: 'shortcuts' auto 'format' auto / minmax(0, 1fr);
		}
		.format {
			justify-self: center;
			max-width: 100%;
			transform: none;
		}
	}
	.edited {
		font-size: 13px;
		line-height: 1.3;
		min-height: 1.3em;
		margin-top: -10px;
		color: var(--faint);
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
	@media (max-width: 860px) {
		.pane {
			padding: 0 20px;
			--pad-x: 20px;
			--foot: max(calc(88px + var(--safe-bottom)), 50dvh);
			border-radius: 0;
			max-width: none;
			box-shadow: none;
			--md-size: 17px;
		}
		.round { width: 40px; height: 40px; }

		.meta {
			padding: 26px 0 12px;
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
			justify-self: center;
		}
		.edited {
			font-size: 13px;
			margin-top: -8px;
		}
	}
</style>
