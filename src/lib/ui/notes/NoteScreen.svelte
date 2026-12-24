<script lang="ts">
	import { onDestroy, tick } from 'svelte';
	import { goto } from '$app/navigation';
	import { page } from '$app/state';
	import type { NoteId, TaskId } from '$lib/data/ids';
	import { dayOfNote, noteName } from '$lib/logic/notes/dayNote';
	import { withoutRef, withRefsAsTodos } from '$lib/logic/notes/noteTaskRefs';
	import { projectsOfNote } from '$lib/logic/notes/noteProjects';
	import { templateShortcut } from '$lib/logic/notes/templates';
	import NoteHistoryDialog from '$lib/ui/cloud/NoteHistoryDialog.svelte';
	import ContextMenu, { type ContextMenuState, type MenuEntry } from '$lib/ui/components/ContextMenu.svelte';
	import Dialog from '$lib/ui/components/Dialog.svelte';
	import { shell } from '$lib/ui/context';
	import { download, withoutPictures } from '$lib/ui/download';
	import { noteHref, placeHref } from '$lib/ui/navigation';
	import TaskForm from '$lib/ui/tasks/TaskForm.svelte';
	import { spaceStyle } from '$lib/ui/theme/palettes';
	import type { EditorPlace, FormatCommand } from './codemirror';
	import FormatBar from './FormatBar.svelte';
	import LinkedTasks from './LinkedTasks.svelte';
	import NoteEditor from './NoteEditor.svelte';
	import { forgetLocks, isLocked, keepLock } from './noteLocks';
	import { forgetPlaces, keepPlace, mark, placeIn, readPlace, type NotePlace } from './notePlace';
	import NoteShortcuts from './NoteShortcuts.svelte';
	import type { NoteTaskActions } from './noteTasks';
	import NoteTop from './NoteTop.svelte';
	import { NoteViewModel } from './NoteViewModel.svelte';
	import { NoteWriting } from './NoteWriting.svelte';
	import NoteWritingPanels from './NoteWritingPanels.svelte';
	import { printNote } from './printNote';
	import ProjectNameDialog from './ProjectNameDialog.svelte';

	/**
	 * A note (NotePage.kt): its text, and over it only the projects it is in, its tasks, its lock and its menu. It is
	 * written where it is read, its Markdown drawn as it is typed; locked, it is only read.
	 */
	let { id }: { id: NoteId } = $props();
	const { app, vm: frame, tasks, toast } = shell();

	// a note just made opens ready to write
	const isNew = page.url.searchParams.get('edit') === '1';
	// svelte-ignore state_referenced_locally (a page is made again for another note: see {#key})
	const vm = new NoteViewModel(app, id, isNew);
	const s = $derived(vm.uiState);
	const pool = $derived(frame.pool);
	const space = $derived(s.note ? pool.space(s.note.space) : null);
	const projects = $derived(pool.projects.filter((p) => p.space === s.note?.space));
	const inProjects = $derived(s.note ? projectsOfNote(s.note.space, s.note.projectId, s.note.tags, pool.projects) : []);
	const linked = $derived(pool.tasks.filter((t) => t.noteId === id).sort((a, b) => Number(a.done) - Number(b.done)));
	const isTemplate = $derived(s.note?.type === 'template');
	/** A day's note has it over its text, as a page of a diary. */
	const day = $derived(s.note && dayOfNote(s.note.title) != null ? noteName(s.note.title, frame.today) : null);

	// svelte-ignore state_referenced_locally
	let locked = $state(!isNew && isLocked(id));
	let naming = $state(false);
	let showingTasks = $state(false);
	let openTask = $state<TaskId | null>(null);
	let historyOpen = $state(false);
	let writingNow = $state(false);

	// the earlier texts are on Pallino Cloud: only signed in to a server that keeps them
	let versionsOn = $state(false);
	onDestroy(
		app.cloud.observeAccount().subscribe((a) => {
			if (a.kind !== 'signedIn') versionsOn = false;
			else void app.cloud.capabilities().then((c) => (versionsOn = c?.versions === true));
		})
	);

	let leaving = false;
	function leave() {
		if (leaving) return;
		leaving = true;
		void goto(placeHref('notes', frame.place), { replace: true });
	}
	async function back() {
		if (keeping) keepNow();
		if (await vm.flush()) leave();
	}

	/** What is written settled (its #tags, its &project), the page staying as it is. */
	const settle = () => void vm.finishEditing();

	function lock(on: boolean) {
		if (on) settle();
		locked = on;
		keepLock(id, on);
		// the cursor in the text once it can be written in: where it was if in sight, else at what is being read
		if (!on) void tick().then(() => editor?.focusInSight());
	}

	// ---- what the menu has ----
	async function archive(on: boolean) {
		if (!(await vm.archive(on))) return;
		if (!on) return toast('Note back in Notes');
		toast('Note archived', () => app.notes.archive(id, false));
		// out of the way: back to the notes
		leave();
	}

	async function remove() {
		const was = isTemplate ? 'Template' : 'Note';
		const entry = await vm.delete();
		if (entry == null) return;
		if (keeping) clearTimeout(keeping);
		keeping = null;
		forgetPlaces(id);
		forgetLocks(id);
		leave();
		toast(`${was} deleted`, async () => {
			if (await app.trash.restore(entry)) toast('Put back');
		});
	}

	/** A note made from this template, opened to write in it. */
	async function useTemplate() {
		if (!(await vm.finishEditing())) return;
		const made = await app.notes.useTemplate(id);
		if (!made) return;
		toast('Note created from template');
		void goto(noteHref(made.id, { edit: '1' }));
	}

	async function saveMarkdown() {
		const f = await vm.exportFile();
		if (!f) return;
		download(f.name, f.data, typeof f.data !== 'string' ? 'application/zip' : 'text/markdown');
		if (f.missing > 0) toast(`Saved ${withoutPictures(f.missing)}`);
	}

	/** The note as a page of its own, to the browser's print: "Save as PDF" in Chrome. */
	async function print() {
		if (!s.note) return;
		try {
			// a task in it is printed as the to-do it stands for, ticked when the task is done
			await printNote({ title: s.note.title, body: withRefsAsTodos(s.body, (t) => pool.task(t)?.done) });
		} catch {
			toast('Couldn’t prepare the note for printing');
		}
	}

	function menu(): MenuEntry[] {
		if (!locked) settle();
		const archived = s.note!.archived;
		return [
			...(isTemplate ? [{ label: 'New note from it', icon: 'plus', onclick: () => void useTemplate() }] : []),
			{ label: 'Save as Markdown', icon: 'download', onclick: () => void saveMarkdown() },
			{ label: 'Print or PDF', icon: 'printer', hint: 'Ctrl P', onclick: () => void print() },
			...(versionsOn ? [{ label: 'History', icon: 'history', onclick: () => (historyOpen = true) }] : []),
			{ kind: 'rule' },
			...(isTemplate ? [] : [{ label: archived ? 'Take out of the archive' : 'Archive', icon: 'archive', onclick: () => void archive(!archived) }]),
			{ label: 'Delete', icon: 'trash', danger: true, onclick: () => void remove() }
		];
	}

	// ---- the tasks in the note: the same drawn in its text and among the linked ones ----
	let taskMenu = $state.raw<ContextMenuState | null>(null);
	const noteTasks: NoteTaskActions = {
		task: (t) => pool.task(t) ?? undefined,
		today: () => frame.today,
		toggle: (t) => {
			const task = pool.task(t);
			if (task) void tasks.toggle(task);
		},
		// over the note, which stays where it is
		open: (t) => {
			showingTasks = false;
			openTask = t;
		},
		menu: (t, kept, x, y) => {
			const task = pool.task(t);
			taskMenu = {
				x,
				y,
				label: `Task: ${task?.title ?? kept}`,
				items: [
					...(task ? [{ label: 'Open', icon: 'expand', onclick: () => noteTasks.open(t) }] : []),
					{ label: 'Take off the note', icon: 'close', onclick: () => void takeOff(t) },
					...(task ? [{ kind: 'rule' as const }, { label: 'Delete', icon: 'trash', danger: true, onclick: () => tasks.remove(task) }] : [])
				]
			};
		}
	};

	/** Task [t] isn't in the note any more: neither its line in the text, nor linked to it. */
	async function takeOff(t: TaskId) {
		const text = textHere();
		const next = withoutRef(text, t);
		const wasLinked = pool.task(t)?.noteId === id;
		if (next !== text) writeText(next);
		if (wasLinked) await app.tasks.attachToNote(t, null);
		toast('Taken off the note', async () => {
			if (next !== text && textHere() === next) writeText(text);
			if (wasLinked && pool.task(t)?.noteId == null) await app.tasks.attachToNote(t, id);
		});
	}

	let making = false;
	/** The lines selected, or the cursor's, each a task linked to the note. */
	async function makeTask() {
		const here = editor?.current();
		if (!here || making) return;
		const lineOf = (at: number) => here.text.slice(0, at).split('\n').length - 1;
		making = true;
		const said = await vm.makeTasks(here.text, lineOf(here.from), lineOf(here.to > here.from ? here.to - 1 : here.to));
		making = false;
		if (said) toast(said);
	}

	// ---- its text ----
	let editor = $state<{
		replace(from: number, to: number, insert: string): void;
		format(c: FormatCommand): void;
		edit(next: string, cursor?: number, focus?: boolean): void;
		focus(): void;
		current(): { text: string; from: number; to: number } | null;
		search(): void;
		focusInSight(): void;
		focusBeside(x: number, y: number): void;
	}>();
	let formatBar = $state<{ pickPictures(): void }>();

	const textHere = () => editor?.current()?.text ?? s.body;
	/** [next] is the text: in the editor when it is open (one step for Ctrl Z), else saved as it is. */
	function writeText(next: string) {
		if (editor) editor.edit(next, undefined, false);
		else vm.setBody(next);
	}

	const w = new NoteWriting({
		app,
		editor: () => editor,
		text: () => s.body,
		// its pictures come from its space on Pallino Cloud, when this browser hasn't them
		space: () => s.note?.space ?? null,
		spaceName: (sp) => pool.spaces.find((x) => x.id === sp)?.name,
		canInsert: () => !locked,
		writingNow: () => writingNow,
		tasks: noteTasks,
		toast
	});
	onDestroy(w.watchTemplates());

	/**
	 * A click in the room beside the text puts the cursor on that line: out of the text, the words typed next would be
	 * the app's shortcuts. A drag that ended there is a selection, and stays.
	 */
	let pressed = { x: 0, y: 0 };
	function besideText(e: MouseEvent) {
		// where the click came through: a box just ticked is drawn again, and its old one is in no page by now
		const within = e.composedPath().some((el) => el instanceof Element && el.matches('.cm-editor, input, button, a'));
		if (locked || e.button !== 0 || e.defaultPrevented || within || Math.hypot(e.clientX - pressed.x, e.clientY - pressed.y) > 4) return;
		// the scroll bar is the scroller's too
		const scroller = e.currentTarget as HTMLElement;
		if (e.clientX > scroller.getBoundingClientRect().left + scroller.clientWidth) return;
		editor?.focusBeside(e.clientX, e.clientY);
	}

	/** The text left (not for the bar over it, nor a list's panel): what is written settles. */
	function onfocusout(e: FocusEvent) {
		const pane = (e.currentTarget as HTMLElement).closest('.note-page');
		if (e.relatedTarget instanceof Node && pane?.contains(e.relatedTarget)) return;
		writingNow = false;
		if (!w.listPanel) settle();
	}

	// ---- where the note was left: it opens there, to read and to write (notePlace.ts) ----
	// svelte-ignore state_referenced_locally
	let place: NotePlace | null = readPlace(id);
	let keeping: ReturnType<typeof setTimeout> | null = null;
	function onplace(p: EditorPlace) {
		place = { line: p.line, column: p.column, top: p.top, mark: mark(p.words) };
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
		void vm.dispose();
	});
	/** Where the editor starts: where the note was left; one just made, at the end of what it has. */
	function start(): { line: number; column: number; top: number } | null {
		const lines = s.body.split('\n');
		if (place) return placeIn(place, lines);
		return isNew ? { line: lines.length - 1, column: lines[lines.length - 1].length, top: 0 } : null;
	}

	// ---- the keyboard ----
	function onkeydown(e: KeyboardEvent) {
		if (document.querySelector('dialog[open]')) return;
		const target = e.target as HTMLElement;
		const inEditor = !!target.closest('.cm-editor');
		const inField = ['INPUT', 'TEXTAREA', 'SELECT'].includes(target.tagName) || inEditor;
		const ctrl = (e.ctrlKey || e.metaKey) && !e.altKey && !e.shiftKey;
		// what the editor took (Ctrl F's panel closed) is done
		if (e.defaultPrevented || !s.note) return;
		if (e.key === 'Escape') {
			// out of the text first, then back to the list
			if (inEditor) (document.activeElement as HTMLElement | null)?.blur();
			else if (!inField) void back();
		} else if (ctrl && e.key.toLowerCase() === 'f' && editor) {
			// the editor draws only the lines in sight, and the browser's find wouldn't see the others
			e.preventDefault();
			editor.search();
		} else if (ctrl && e.key.toLowerCase() === 'p') {
			// the browser's print would print the app around the note
			e.preventDefault();
			void print();
		} else if (e.key === 'e' && !inField && !e.ctrlKey && !e.metaKey && !e.altKey) {
			e.preventDefault();
			if (locked) lock(false);
			else editor?.focus();
		}
	}
</script>

<svelte:window {onkeydown} onpagehide={() => keeping && keepNow()} />
<svelte:head><title>{s.note ? noteName(s.note.title, frame.today) : 'Notes'} · Pallino</title></svelte:head>

{#if s.loaded && s.missing}
	<div class="nothing-here">
		<p>This note isn’t here any more.</p>
		<button class="pill" onclick={leave}>Back to the notes</button>
	</div>
{:else if s.note}
	<article class="note-page" style={space ? spaceStyle(space) : undefined} aria-label={noteName(s.note.title, frame.today)}>
		<NoteTop
			{space}
			{projects}
			{inProjects}
			archived={s.note.archived}
			{locked}
			openTasks={linked.filter((t) => !t.done).length}
			{menu}
			onback={() => void back()}
			onproject={(p) => void vm.finishEditing().then(() => vm.toggleProject(p))}
			onnewproject={() => (naming = true)}
			onlock={() => lock(!locked)}
			ontasks={isTemplate ? undefined : () => (settle(), (showingTasks = true))}
		/>

		{#if s.saveFailed}
			<div class="said" role="alert">
				<p>Couldn’t save this note. Keep it open, or copy your text before leaving.</p>
				<button class="pill" onclick={() => vm.finishEditing()}>Try again</button>
			</div>
		{/if}

		<!-- svelte-ignore a11y_no_static_element_interactions, a11y_click_events_have_key_events (the text itself has the keyboard) -->
		<div class="scroll" class:locked data-scroller onpointerdown={(e) => (pressed = { x: e.clientX, y: e.clientY })} onclick={besideText}>
			{#if day}<h1>{day}</h1>{/if}
			{#if isTemplate}
				<div class="said">
					<p>Write <code>@{templateShortcut(s.note.title)}</code> in a note to put this text in it.</p>
					<button class="pill" onclick={() => void useTemplate()}>New note from it</button>
				</div>
			{/if}
			<div class="text" onfocusin={() => (writingNow = true)} {onfocusout}>
				<NoteEditor
					bind:this={editor}
					text={s.body}
					onchange={(t) => vm.setBody(t)}
					placeholder="Write freely, or / for a title, a list, a to-do"
					oncursor={w.onCursor}
					start={start()}
					{onplace}
					onformat={(f) => (w.formatting = f)}
					onpictures={w.addPictures}
					live={w.live}
					editable={!locked}
					slash={() => w.slash(() => formatBar?.pickPictures(), isTemplate ? [] : [{ label: 'Task', icon: 'taskCircle', names: 'make attività compito', act: () => void makeTask() }])}
					autofocus={isNew}
				/>
			</div>
		</div>

		<!-- over the end of the text, that goes on under it -->
		{#if !locked}
			<div class="foot">
				{#if w.shortcuts}<NoteShortcuts writing={w} />{/if}
				<div class="format">
					<FormatBar bind:this={formatBar} state={w.formatting} busy={w.adding} oncommand={(c) => editor?.format(c)} onpictures={w.addPictures} ontask={isTemplate ? undefined : () => void makeTask()} />
				</div>
			</div>
		{/if}
	</article>
{/if}

<NoteWritingPanels writing={w} />
<ContextMenu menu={taskMenu} onclose={() => (taskMenu = null)} />
<LinkedTasks open={showingTasks} tasks={linked} actions={noteTasks} onadd={(words) => vm.addLinkedTask(words)} onclose={() => (showingTasks = false)} />
<Dialog open={openTask != null && pool.task(openTask) != null} label="Task" onclose={() => (openTask = null)} width={480}>
	{@const task = pool.task(openTask)}
	{#if task}{#key task.id}<TaskForm {task} onclose={() => (openTask = null)} onopen={(t) => (openTask = t)} />{/key}{/if}
</Dialog>
{#if naming}
	<ProjectNameDialog
		onclose={() => (naming = false)}
		onname={async (name) => {
			naming = false;
			await vm.finishEditing();
			if (!(await vm.addProject(name))) toast('There is no room for another project in this space');
		}}
	/>
{/if}
<NoteHistoryDialog noteId={id} open={historyOpen} onclose={() => (historyOpen = false)} />

<style>
	.note-page {
		position: relative;
		flex: 1;
		min-width: 0;
		min-height: 0;
		display: flex;
		flex-direction: column;
		--float: var(--neutral-container);
		--ground: var(--surface);
		--md-size: 17px;
		--pad-x: 28px;
		/* room under the last line for it to come up: one doesn't write at the foot of the screen */
		--foot: max(120px, 45dvh);
	}
	/* what scrolls goes to the page's edges; the text is in the middle, as wide as it is read */
	.scroll {
		flex: 1;
		min-height: 0;
		overflow-y: auto;
		display: flex;
		flex-direction: column;
		padding: 20px max(var(--pad-x), calc((100% - 704px) / 2)) 0;
		scrollbar-width: thin;
		overscroll-behavior: contain;
	}
	.text {
		flex: 1 0 auto;
		display: flex;
		flex-direction: column;
	}
	h1 {
		margin: 0 0 12px;
		color: var(--ink);
		font-size: 24px;
		line-height: 1.25;
		font-weight: 700;
	}
	.said {
		display: flex;
		flex-wrap: wrap;
		align-items: center;
		gap: 8px 14px;
		margin: 0 0 18px;
		padding: 10px 10px 10px 16px;
		border-radius: 14px;
		background: var(--chip);
		font-size: 14.5px;
	}
	.said[role='alert'] {
		margin: 10px var(--pad-x) 0;
		color: var(--danger);
	}
	.said p {
		flex: 1 1 220px;
		margin: 0;
	}
	code {
		font-family: var(--code-font);
		font-size: 0.92em;
	}
	.foot {
		position: absolute;
		z-index: 4;
		inset: auto 16px 20px;
		display: flex;
		flex-direction: column;
		align-items: center;
		gap: 8px;
		/* what is under it can be touched where there is nothing of its own */
		pointer-events: none;
	}
	.foot > :global(*) {
		pointer-events: auto;
	}
	.format {
		max-width: 100%;
		display: flex;
		border-radius: 14px;
		background: var(--elevated);
		box-shadow: var(--shadow-float);
	}
	@media (max-width: 860px) {
		.note-page {
			--pad-x: 20px;
			--foot: max(calc(88px + var(--safe-bottom)), 45dvh);
		}
		.scroll {
			padding-top: 12px;
			scrollbar-width: none;
		}
		h1 {
			font-size: 22px;
		}
		.foot {
			inset: auto 10px calc(10px + var(--safe-bottom));
		}
	}
</style>
