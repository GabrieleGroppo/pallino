<script lang="ts">
	import { tick, untrack } from 'svelte';
	import { goto } from '$app/navigation';
	import type { NoteId, ProjectId, SpaceId } from '$lib/data/ids';
	import type { NoteType } from '$lib/data/notes/Note';
	import { first } from '$lib/data/Flow';
	import { DAY_PART_ORDER, dayPartAt, settingsFromRows } from '$lib/data/settings/AppSettings';
	import type { Space } from '$lib/data/spaces/Space';
	import {
		MODE_WORDS,
		carried,
		cut,
		modeWordAt,
		spaceCommandDone,
		spaceTokenAt,
		spacesMatching,
		type AddMode,
		type ModeWord
	} from '$lib/logic/add/AddCommands';
	import { bookmarkUrl, writeBookmark } from '$lib/logic/notes/bookmarks';
	import { LIST_STYLES, listBody, listItems, type ListStyle } from '$lib/logic/notes/NoteLanguage';
	import { LIST_STYLE_ICON, LIST_STYLE_LABEL } from '$lib/ui/notes/listStyles';
	import { TaskParse, dateWordFor, personTokenAtCursor, prioLabel, projectSlug, projectTokenAtCursor, type TaskMark } from '$lib/logic/tasks/TaskLanguage';
	import { durationLabel, durationSuggestions, durationToken } from '$lib/logic/tasks/durations';
	import { reminderLabel, reminderSuggestions } from '$lib/logic/tasks/reminders';
	import { recurrenceLabel } from '$lib/logic/tasks/recurrence';
	import { dateOf, dayOfMoment, partsOf, timeOfMoment } from '$lib/logic/time';
	import { removed, rewritten, type Embed } from '$lib/logic/notes/liveMarkdown';
	import { fillTemplateDates, noteDate, noteShortcuts, type ShortcutChoice, type TemplateChoice } from '$lib/logic/notes/templates';
	import FormatBar from '$lib/ui/notes/FormatBar.svelte';
	import NoteEditor from '$lib/ui/notes/NoteEditor.svelte';
	import type { FormatCommand, FormatState } from '$lib/ui/notes/codemirror';
	import type { LiveHandlers } from '$lib/ui/notes/live';
	import Dialog from '$lib/ui/components/Dialog.svelte';
	import { grow } from '$lib/ui/components/grow';
	import Icon from '$lib/ui/components/Icon.svelte';
	import Wordmark from '$lib/ui/components/Wordmark.svelte';
	import Mascot from '$lib/ui/components/Mascot.svelte';
	import { TOLD_ON_SAVE, tidyProblemMessage } from '$lib/data/ai/tidyProblems';
	import type { Task } from '$lib/data/tasks/Task';
	import type { Tidied } from '$lib/logic/tasks/Tidied';
	import { phone } from '$lib/ui/phone.svelte';
	import { wrapMarks } from '$lib/ui/components/wrapMarks';
	import { shell } from '$lib/ui/context';
	import { noteHref, type Scope } from '$lib/ui/navigation';
	import SpaceIcon from '$lib/ui/spaces/SpaceIcon.svelte';
	import { spaceStyle } from '$lib/ui/theme/palettes';
	import AddGuide from './AddGuide.svelte';

	type Mode = AddMode;
	/**
	 * [mode] null: Add opens as it was left (N, the Add button); a mode: in that one ("Add one" in Lists). [when]: a task
	 * on that day, at that time (a day of the calendar clicked), written in what is there.
	 */
	let {
		open,
		mode,
		when = null,
		scope,
		onclose
	}: { open: boolean; mode: Mode | null; when?: { day: number; time?: number | null } | null; scope: Scope; onclose: () => void } = $props();

	const { app, vm, toast } = shell();
	const MODES: { id: Mode; label: string; icon: string }[] = [
		{ id: 'task', label: 'Task', icon: 'taskCircle' },
		{ id: 'note', label: 'Note', icon: 'notes' },
		{ id: 'list', label: 'List', icon: 'lists' },
		{ id: 'bookmark', label: 'Bookmark', icon: 'bookmark' }
	];

	let current = $state<Mode>('task');
	let spaceId = $state<SpaceId | null>(null);
	let projectId = $state<ProjectId | null>(null);
	let text = $state('');
	let title = $state('');
	let body = $state('');
	let url = $state('');
	/** How a list's items are written: ticks, dots or numbers (ListDraft.style); ticks to start with, as on the phone. */
	let listStyleChosen = $state<ListStyle>('Checks');
	let places = $state<string[]>([]);
	let values = $state<Record<string, string>>({});

	$effect(() => app.places.observePlaces().subscribe((p) => (places = p.map((x) => x.name))));
	$effect(() => app.settings.observeValues().subscribe((v) => (values = v)));

	const spaces = $derived(vm.uiState.spaces.map((r) => r.space));
	const space = $derived(spaces.find((s) => s.id === spaceId) ?? spaces[0] ?? null);
	/** The projects of the space it goes to, and the one it goes in (none: the space's inbox). */
	const projects = $derived(vm.uiState.spaces.find((r) => r.space.id === space?.id)?.projects ?? []);
	const project = $derived(projects.find((p) => p.id === projectId) ?? null);

	/** What is shown behind Add: where it opens. */
	const shown = $derived(`${scope.space ?? ''}/${scope.project ?? ''}`);

	/** Another space: its own project when it is the one shown, else its inbox. */
	function chooseSpace(id: SpaceId) {
		spaceId = id;
		projectId = scope.space === id ? scope.project : null;
		spaceMenu = false;
	}
	/** The spaces' menu, under the space (CaptureScreen.kt since 0.22): each with its colour. */
	let spaceMenu = $state(false);

	/*
	 * What is written stays until it is saved, as on the phone: closing Add (Esc, a click outside) or reloading the
	 * page keeps it, in its mode, space and project. Kept in this browser only (localStorage), a convenience: without it
	 * Add starts empty.
	 */
	const DRAFT_KEY = 'pallino.addDraft';
	interface Draft {
		mode: Mode;
		space: SpaceId | null;
		project?: ProjectId | null;
		/** What was shown as it was written ([shown]): opened over something else, Add goes there. */
		from?: string;
		text: string;
		title: string;
		body: string;
		url: string;
		listStyle?: ListStyle;
	}
	const hasWords = (d: Pick<Draft, 'text' | 'title' | 'body' | 'url'>) => [d.text, d.title, d.body, d.url].some((x) => x.trim() !== '');
	let restored = false;

	function readDraft(): Draft | null {
		try {
			const d = JSON.parse(localStorage.getItem(DRAFT_KEY) ?? 'null') as Draft | null;
			return d && typeof d === 'object' && hasWords(d) ? d : null;
		} catch {
			return null;
		}
	}

	/** What was shown when Add was opened last. */
	let from = $state('');

	// a note on its way to the database: until it is there, the draft stays as it was (save)
	let saving = $state(false);

	// written as it changes; an empty form leaves nothing behind
	$effect(() => {
		const d: Draft = { mode: current, space: spaceId, project: projectId, from, text, title, body, url, listStyle: listStyleChosen };
		if (!restored || saving) return;
		try {
			if (hasWords(d)) localStorage.setItem(DRAFT_KEY, JSON.stringify(d));
			else localStorage.removeItem(DRAFT_KEY);
		} catch {
			// private window, storage off: the draft lives as long as the page
		}
	});

	// each opening finds what was left, and is in the space and the project shown (or in the space Add used last): what
	// was chosen here for something left stays, opened again over the same page
	$effect(() => {
		if (!open) return;
		const wanted = mode;
		const seed = when;
		// only opening sets the form: what changes meanwhile (counts, another tab) doesn't
		untrack(() => {
			if (!restored) {
				restored = true;
				const d = readDraft();
				if (d) {
					current = d.mode;
					text = d.text;
					title = d.title;
					body = d.body;
					url = d.url;
					if (d.listStyle && LIST_STYLES.includes(d.listStyle)) listStyleChosen = d.listStyle;
					spaceId = d.space;
					projectId = d.project ?? null;
					from = d.from ?? shown;
				}
			}
			const draft = hasWords({ text, title, body, url });
			if (wanted) current = wanted;
			const elsewhere = scope.space != null && from !== shown;
			if (!draft || elsewhere || !spaces.some((s) => s.id === spaceId)) {
				const last = settingsFromRows(values).currentSpace;
				spaceId = scope.space ?? (spaces.some((s) => s.id === last) ? last : (spaces[0]?.id ?? null));
				projectId = scope.project;
			}
			from = shown;
			if (seed) {
				// the day (and time) clicked in the calendar, in place of those written: the words written stay
				current = 'task';
				const read = (t: string) => new TaskParse(t, places, app.clock.now(), settingsFromRows(values).dayParts);
				let next = read(text).withDate(seedDay(seed.day));
				if (seed.time != null) next = read(next).withTime(clockWord(seed.time));
				text = `${next.trim()} `;
			}
		});
	});

	/** A day as the task reads it: with its year when it is gone by, or in another year (else "5/12" is the next one). */
	function seedDay(day: number): string {
		const today = dayOfMoment(app.clock.now());
		const { year, month, dayOfMonth } = partsOf(day);
		return day >= today && year === partsOf(today).year ? dateWordFor(day, today) : `${dayOfMonth}/${month}/${year}`;
	}

	/**
	 * Clear: everything written goes, mode and space stay. Its Undo is in Add itself (a toast would be under the
	 * dialog): the button says "Undo clear" until something is written again.
	 */
	let cleared = $state.raw<{ text: string; title: string; body: string; url: string } | null>(null);
	function clear() {
		cleared = { text, title, body, url };
		text = title = body = url = '';
	}
	function undoClear() {
		if (cleared) ({ text, title, body, url } = cleared);
		cleared = null;
	}
	$effect(() => {
		// writing again, or closing Add, forgets what was cleared
		if (hasWords({ text, title, body, url }) || !open) untrack(() => (cleared = null));
	});

	const parse = $derived(current === 'task' && text.trim() ? new TaskParse(text, places, app.clock.now(), settingsFromRows(values).dayParts) : null);

	// ---- what is typed to steer Add: "tt " and the other kinds, "/space"; and the suggestions after / & @ ----

	/** A kind's first field, which a command can be typed in. The body of a note is its own: none works there. */
	type Field = 'text' | 'title' | 'url';
	let taskField = $state<HTMLTextAreaElement>();
	let titleField = $state<HTMLInputElement>();
	let urlField = $state<HTMLInputElement>();
	/** The field being written in, and where its cursor is. */
	let caret = $state<{ field: Field; at: number } | null>(null);

	const valueOf = (f: Field) => (f === 'text' ? text : f === 'title' ? title : url);
	function setValue(f: Field, v: string) {
		if (f === 'text') text = v;
		else if (f === 'title') title = v;
		else url = v;
	}
	const fieldEl = (f: Field) => (f === 'text' ? taskField : f === 'title' ? titleField : urlField);

	/** The first field of [m]; a bookmark's is its link, unless what comes is no link. */
	function firstField(m: Mode, moved = ''): Field {
		if (m === 'task') return 'text';
		if (m !== 'bookmark') return 'title';
		return moved.trim() === '' || (!/\s/u.test(moved.trim()) && bookmarkUrl(moved.trim()) != null) ? 'url' : 'title';
	}

	/** The cursor of [f] at [at], once the page has what was just written. */
	function place(f: Field, at: number) {
		caret = { field: f, at };
		void tick().then(() => {
			const el = fieldEl(f);
			el?.focus();
			el?.setSelectionRange(at, at);
		});
	}

	function follow(f: Field, e: Event) {
		const el = e.currentTarget as HTMLInputElement | HTMLTextAreaElement;
		caret = { field: f, at: el.selectionStart ?? el.value.length };
	}

	/**
	 * The kind changed by a word ("nn "): what it was, to give it back with Backspace right after, or with Undo
	 * before anything else is written.
	 */
	let switched = $state.raw<{ mode: Mode; word: string; field: Field; at: number; text: string; title: string; url: string; body: string } | null>(null);
	/** A word given back: while it is there, it is a word, not a command. */
	let keptWord: { field: Field; at: number; word: string } | null = null;

	function switchKind(f: Field, w: ModeWord) {
		const before = { mode: current, word: w.word, field: f, at: w.cursor + w.word.length, text, title, url, body };
		// the field as it was before the space: the word back in its place
		const value = valueOf(f);
		before[f] = value.slice(0, w.cursor) + w.word + value.slice(w.cursor + w.word.length + 1);
		current = w.mode;
		if (w.mode === 'note') {
			// a note is its text (since the phone's 0.20): what was written goes on in it, in its editor
			setValue(f, '');
			body = carried(body, w.text);
			void tick().then(() => noteEditor?.focus());
			switched = before;
			return;
		}
		const to = firstField(w.mode, w.text);
		if (to === f) {
			setValue(f, w.text);
			place(f, w.cursor);
		} else {
			setValue(f, '');
			const into = carried(valueOf(to), w.text);
			setValue(to, into);
			place(to, into.length);
		}
		switched = before;
	}

	function undoSwitch() {
		const s = switched;
		if (!s) return;
		switched = null;
		current = s.mode;
		({ text, title, url, body } = s);
		keptWord = { field: s.field, at: s.at - s.word.length, word: s.word };
		place(s.field, s.at);
	}

	/** A field changed: a command just finished with a space does its job. */
	function typed(f: Field, e: Event) {
		follow(f, e);
		const kind = (e as InputEvent).inputType ?? 'insertText';
		switched = null;
		const value = valueOf(f);
		if (keptWord && (keptWord.field !== f || value.slice(keptWord.at, keptWord.at + keptWord.word.length) !== keptWord.word)) keptWord = null;
		if (!kind.startsWith('insert') || kind === 'insertFromPaste' || kind === 'insertFromDrop' || !caret) return;
		if (f !== 'url') {
			const done = spaceCommandDone(value, caret.at, spaces);
			if (done) {
				setValue(f, done.text);
				chooseSpace(done.space.id);
				place(f, done.cursor);
				return;
			}
		}
		const word = modeWordAt(value, caret.at);
		if (!word) return;
		if (keptWord && keptWord.field === f && keptWord.at === word.cursor) return;
		switchKind(f, word);
	}

	interface Suggestion {
		key: string;
		label: string;
		/** A space to go to, or what to write in place of what was typed. */
		space?: Space;
		insert?: string;
	}
	interface Suggestions {
		kind: 'space' | 'project' | 'person' | 'reminder' | 'duration' | 'tag' | 'place';
		/** Where what they take the place of starts (its / & or @), up to the cursor. */
		start: number;
		items: Suggestion[];
		/** Which list this is, to keep the one chosen in it, or to leave it hidden after Esc. */
		id: string;
	}

	const offered = $derived.by((): Suggestions | null => {
		if (!caret || caret.field === 'url') return null;
		const value = valueOf(caret.field);
		const at = caret.at;
		const slash = spaceTokenAt(value, at);
		if (slash) {
			const items = spacesMatching(spaces, slash.typed).map((s) => ({ key: s.id, label: s.name, space: s }));
			return items.length === 0 ? null : { kind: 'space', start: slash.start, items, id: `space:${slash.start}:${slash.typed}` };
		}
		if (current !== 'task') return null;
		const project = projectTokenAtCursor(value, at);
		if (project != null) {
			const items = projects
				.filter((p) => projectSlug(p.name).toLowerCase().startsWith(project.toLowerCase()))
				.slice(0, 6)
				.map((p) => ({ key: p.id, label: p.name, insert: `&${projectSlug(p.name)} ` }));
			return items.length === 0 ? null : { kind: 'project', start: at - project.length - 1, items, id: `project:${at}:${project}` };
		}
		const person = personTokenAtCursor(value, at);
		if (person != null) {
			const people = [{ name: 'me', label: 'You' }, ...(space?.people ?? []).map((p) => ({ name: p.name.split(' ')[0], label: p.name }))];
			const items = people
				.filter((p) => p.name.toLowerCase().startsWith(person.toLowerCase()) || p.label.toLowerCase().startsWith(person.toLowerCase()))
				.slice(0, 6)
				.map((p) => ({ key: p.label, label: p.label, insert: `@${p.name} ` }));
			return items.length === 0 ? null : { kind: 'person', start: at - person.length - 1, items, id: `person:${at}:${person}` };
		}
		// what follows ; ~ # and "at", as Add's shortcuts start them (CaptureScreen.kt since 0.22): the choices follow
		// what is typed after them
		const before = value.slice(0, at);
		const reminder = /(?:^|\s);([^;\n]{0,24})$/u.exec(before);
		if (reminder) {
			// one written whole already is not offered again
			const items = reminderSuggestions(reminder[1], parse?.dateSet ?? false, timeOfMoment(app.clock.now()))
				.filter((r) => r.token !== reminder[1].trim().toLowerCase())
				.map((r) => ({ key: r.token, label: r.label, insert: `;${r.token} ` }));
			return items.length === 0 ? null : { kind: 'reminder', start: at - reminder[1].length - 1, items, id: `reminder:${at}:${reminder[1]}` };
		}
		const duration = /(?:^|\s)~(\S{0,6})$/u.exec(before);
		if (duration) {
			const items = durationSuggestions(duration[1])
				.filter((m) => durationToken(m).toLowerCase() !== duration[1].toLowerCase())
				.map((m) => ({ key: String(m), label: durationLabel(m), insert: `~${durationToken(m)} ` }));
			return items.length === 0 ? null : { kind: 'duration', start: at - duration[1].length - 1, items, id: `duration:${at}:${duration[1]}` };
		}
		const tag = /(?:^|\s)#([\p{L}\p{N}_-]{0,30})$/u.exec(before);
		if (tag) {
			void loadTags();
			const typed = tag[1].toLowerCase();
			const items = knownTags
				.filter((t) => t.toLowerCase().startsWith(typed) && t.toLowerCase() !== typed)
				.slice(0, 8)
				.map((t) => ({ key: t, label: `#${t}`, insert: `#${t} ` }));
			return items.length === 0 ? null : { kind: 'tag', start: at - tag[1].length - 1, items, id: `tag:${at}:${tag[1]}` };
		}
		const where = /(?:^|\s)(at\s+)([^\s\d][^\s]*)?$/iu.exec(before);
		if (where && places.length > 0) {
			const typed = (where[2] ?? '').toLowerCase();
			const items = places
				.filter((p) => p.toLowerCase().startsWith(typed) && p.toLowerCase() !== typed)
				.slice(0, 8)
				.map((p) => ({ key: p, label: p, insert: `at ${p} ` }));
			const start = at - where[1].length - (where[2] ?? '').length;
			return items.length === 0 ? null : { kind: 'place', start, items, id: `place:${at}:${typed}` };
		}
		return null;
	});

	// ---- the tags of the space, the most used first: what Tags offers (read when it is needed, not watched) ----
	let knownTags = $state.raw<string[]>([]);
	let tagsOf: SpaceId | null = null;
	async function loadTags() {
		const sp = space?.id ?? null;
		if (!sp || tagsOf === sp) return;
		tagsOf = sp;
		const [tasks, notes] = await Promise.all([first(app.tasks.observeTasks()), first(app.notes.observeNoteHeaders())]);
		const count = new Map<string, { tag: string; n: number }>();
		for (const t of [...tasks.filter((x) => x.space === sp).map((x) => x.tags), ...notes.filter((x) => x.space === sp).map((x) => x.tags)].flat()) {
			const k = t.toLowerCase();
			const c = count.get(k) ?? { tag: t, n: 0 };
			c.n++;
			count.set(k, c);
		}
		if (tagsOf === sp) knownTags = [...count.values()].sort((a, b) => b.n - a.n).map((c) => c.tag);
	}
	/** Hidden with Esc, until something else is typed. */
	let dismissed = $state<string | null>(null);
	const suggestions = $derived(offered && offered.id !== dismissed ? offered : null);
	/**
	 * The one Tab or Enter takes. A space is chosen from the start (/ means nothing else); a project or a person only
	 * once the arrows choose one, so Enter still adds a task with an &project of its own.
	 */
	let chosen = $state<number | null>(null);
	let chosenIn = '';
	$effect.pre(() => {
		const id = suggestions?.id ?? '';
		if (id === chosenIn) return;
		chosenIn = id;
		chosen = suggestions?.kind === 'space' ? 0 : null;
	});

	function pick(i: number) {
		const list = suggestions;
		const at = caret;
		const item = list?.items[i];
		if (!list || !at || !item) return;
		const value = valueOf(at.field);
		if (item.space) {
			const c = cut(value, list.start, at.at);
			setValue(at.field, c.text);
			chooseSpace(item.space.id);
			place(at.field, c.cursor);
			return;
		}
		const rest = value.slice(at.at);
		const insert = item.insert ?? '';
		setValue(at.field, value.slice(0, list.start) + insert + (insert.endsWith(' ') && rest.startsWith(' ') ? rest.slice(1) : rest));
		place(at.field, list.start + insert.length);
	}

	/** The keys of the suggestions, and Backspace right after a kind changed. True when the key was theirs. */
	function commandKey(e: KeyboardEvent): boolean {
		if (e.isComposing || e.altKey) return false;
		if (switched) {
			if (e.key === 'Backspace' && !e.ctrlKey && !e.metaKey && !e.shiftKey) {
				e.preventDefault();
				undoSwitch();
				return true;
			}
			// right after means right after: any other key, and Backspace is Backspace again
			if (!['Shift', 'Control', 'Meta', 'Alt', 'CapsLock'].includes(e.key)) switched = null;
		}
		const list = suggestions;
		if (!list) return false;
		const n = list.items.length;
		switch (e.key) {
			case 'ArrowDown':
				e.preventDefault();
				chosen = chosen == null ? 0 : (chosen + 1) % n;
				return true;
			case 'ArrowUp':
				e.preventDefault();
				chosen = chosen == null ? n - 1 : (chosen - 1 + n) % n;
				return true;
			case 'Tab':
				if (e.shiftKey || e.ctrlKey || e.metaKey) return false;
				e.preventDefault();
				pick(chosen ?? 0);
				return true;
			case 'Enter':
				if (chosen == null || e.ctrlKey || e.metaKey || e.shiftKey) return false;
				e.preventDefault();
				pick(chosen);
				return true;
			case 'Escape':
				// the suggestions go, Add stays: a cancelled keydown doesn't close the dialog
				e.preventDefault();
				e.stopPropagation();
				dismissed = list.id;
				return true;
		}
		return false;
	}

	/** The fields' own events: where the cursor is, what was typed, the keys of the commands. */
	function field(f: Field) {
		return {
			oninput: (e: Event) => {
				if (f === 'text') rememberTyping((e.currentTarget as HTMLTextAreaElement).value);
				typed(f, e);
			},
			onkeyup: (e: KeyboardEvent) => {
				if (e.key.startsWith('Arrow') && suggestions) return;
				follow(f, e);
			},
			onclick: (e: MouseEvent) => {
				switched = null;
				follow(f, e);
			},
			onfocus: (e: FocusEvent) => follow(f, e),
			onblur: () => {
				if (caret?.field === f) caret = null;
			}
		};
	}

	let guideOpen = $state(false);

	/** The task just added, said in Add itself (a toast would be under it), with its Undo, until the next is written. */
	let added = $state.raw<{ where: string; undo: () => Promise<void> } | null>(null);
	$effect(() => {
		if (hasWords({ text, title, body, url }) || !open) untrack(() => (added = null));
	});
	$effect(() => {
		if (!open) untrack(() => (switched = null));
	});

	async function save() {
		if (!space) return;
		switched = null;
		keptWord = null;
		void app.settings.update((s) => ({ ...s, currentSpace: space.id }));
		if (current === 'task') {
			if (!parse) return;
			const t = rulesTask(space.id);
			// tidied on Add already, it keeps what was written before as its source, seen on its page
			const before = asWritten?.text;
			if (before != null && before !== text) t.source = before;
			const written = text;
			cancelTidy();
			const where = `Added to ${space.name}${project && !parse.projectToken ? ` · ${project.name}` : ''}`;
			const made = await app.tasks.add(t, parse.projectToken);
			const undo = async () => void (await app.tasks.deleteTree(made.id));
			if (before == null) void tidyOnSave(made, written);
			text = '';
			forgetHistory();
			// emptying the field forgets the one before; this one comes after
			await tick();
			if (open) added = { where, undo };
			else toast(where, undo);
			return;
		}
		let noteBody = body;
		const type: NoteType = current === 'bookmark' ? 'bookmark' : current === 'list' ? 'list' : 'note';
		if (current === 'list') {
			// one item a line; one written further in is under the one above, as in the list's editor; each in the style
			// chosen, whatever mark it was written with ("- milk", "1. milk", "- [x] milk" keeps its tick as a tick)
			const lines = body
				.split('\n')
				.filter((l) => l.trim() !== '')
				.map((l) => {
					const item = l.trim();
					const marked = /^([-*+] |\d+[.)]\s)/.test(item) ? item : `- ${item}`;
					return (/^[ \t]/.test(l) ? '  ' : '') + marked;
				});
			noteBody = listBody(listItems(lines.join('\n')), listStyleChosen);
		}
		if (current === 'bookmark') {
			const link = bookmarkUrl(url);
			if (!link) return;
			noteBody = writeBookmark({ url: link, title: title.trim() || link, description: '', imageUrl: null }, body);
		}
		if (!noteBody.trim() && !title.trim()) return;
		// the form empties as the note is saved (a second Ctrl Enter makes nothing), and comes back if it isn't; the
		// draft goes only once the note is in the database, so a page closed or reloaded meanwhile finds it in Add
		const kept = { title, body, url };
		saving = true;
		title = body = url = '';
		const n = await app.notes
			.add({
				space: space.id,
				// a note is its text: its name is taken from it (since the phone's 0.20); a list has its title
				title: current === 'list' ? kept.title : '',
				body: noteBody,
				pinned: false,
				projectId: project?.id ?? null,
				type,
				archived: false
			})
			.catch((e) => {
				// not saved: what was written comes back
				({ title, body, url } = kept);
				throw e;
			})
			.finally(() => (saving = false));
		onclose();
		void goto(noteHref(n.id));
	}

	/** An &project written in the task is the one it goes in: the space's, or one made for it. */
	const written = $derived.by(() => {
		const token = parse?.projectToken;
		if (token == null) return null;
		return projects.find((p) => projectSlug(p.name).toLowerCase() === token.toLowerCase())?.name ?? `&${token}`;
	});

	const canSave = $derived(
		current === 'task' ? !!parse : current === 'bookmark' ? bookmarkUrl(url) != null : current === 'note' ? body.trim() !== '' : title.trim() !== '' || body.trim() !== ''
	);

	// ---- a task's bar (CaptureScreen.kt, AddShortcuts.kt since 0.22): its project and shortcuts, each opening its
	// choices right above the bar, writing in the task what would be typed ----

	type Shortcut = 'project' | 'date' | 'priority' | 'reminder' | 'deadline' | 'duration' | 'tags' | 'person' | 'place' | 'repeat';
	/** The choices open above the bar. */
	let opened = $state<Shortcut | null>(null);
	$effect(() => {
		// another kind, or Add closed or opened: they go
		void current;
		void open;
		untrack(() => {
			opened = null;
			spaceMenu = false;
		});
	});

	// what the task was, for Undo and Redo on its bar: each choice is a step of its own, typing a step a pause long
	let past: string[] = [];
	let future: string[] = [];
	let steps = $state(0);
	let lastTyped = 0;
	/** The task's text as it was before the last key: kept with the step it was. */
	let before = '';
	function forgetHistory() {
		past = [];
		future = [];
		before = text;
		steps++;
	}
	/** A key typed in the task, which is now [value]: what it was is a step back, unless the last key was a moment ago. */
	function rememberTyping(value: string) {
		const now = Date.now();
		if (now - lastTyped > 800 || past.length === 0) past.push(before);
		if (past.length > 100) past.shift();
		lastTyped = now;
		future = [];
		before = value;
		steps++;
	}
	/** Writes [next] as the task, a step of Undo of its own, the cursor at its end. */
	function writeTask(next: string) {
		if (next === text) return;
		past.push(text);
		future = [];
		lastTyped = 0;
		text = next;
		before = next;
		steps++;
		place('text', next.length);
	}
	function undo() {
		const last = past.pop();
		if (last == null) return;
		future.push(text);
		text = before = last;
		steps++;
		place('text', last.length);
	}
	function redo() {
		const next = future.pop();
		if (next == null) return;
		past.push(text);
		text = before = next;
		steps++;
		place('text', next.length);
	}
	const canUndo = $derived(steps >= 0 && past.length > 0);
	const canRedo = $derived(steps >= 0 && future.length > 0);

	// ---- Tidy (CaptureViewModel.kt and CaptureScreen.kt on the Android branch that brings it): AI reads the task,
	// gives it its title as an action and its own reading of when, how urgent and where, and the space and project it
	// belongs in; that becomes the task on Add, in Add's words, to change as any other. As written puts it back ----

	/** The task as the rules of Add read it, in [sp]: an &project written in it wins over the one chosen. */
	function rulesTask(sp: SpaceId) {
		const t = parse!.toTask(sp);
		if (!parse!.projectToken) t.projectId = project?.id ?? null;
		return t;
	}

	let aiKeyReady = $state(app.aiKey.load() != null);
	$effect(() => app.aiKey.observeKey().subscribe((k) => (aiKeyReady = k != null)));

	/** The task being tidied, as it was written when Tidy was pressed, and the way to stop asking. */
	let tidying = $state.raw<{ written: string; stop: AbortController } | null>(null);
	/** The task as it was written (in its space and project) while the one on Add is what Tidy made of it. */
	let asWritten = $state.raw<{ text: string; space: SpaceId | null; project: ProjectId | null } | null>(null);
	/** What Tidy has to say, in Add itself (a toast would be under it): done, with As written, or why not. */
	let tidyNote = $state.raw<{ message: string; kind: 'tidied' | 'problem'; profile?: boolean } | null>(null);
	/** The last task tidied and what the AI made of it: pressed again after As written, it needs no AI. */
	let lastTidied: { key: string; tidied: Tidied } | null = null;

	const tidied = $derived(current === 'task' && asWritten != null);
	const busyTidying = $derived(current === 'task' && tidying != null && tidying.written === text);
	const canTidy = $derived(current === 'task' && !busyTidying && (tidied || !!parse));

	$effect(() => {
		// emptied, or another kind: what was written before Tidy goes with the task
		if (current !== 'task' || text.trim() === '') untrack(() => (asWritten = null));
	});
	$effect(() => {
		// writing again, another kind or Add closed: what Tidy said goes
		void text;
		void current;
		if (!open) untrack(cancelTidy);
		untrack(() => {
			if (tidyNote?.kind === 'problem' || (tidyNote && !asWritten)) tidyNote = null;
		});
	});

	function cancelTidy() {
		tidying?.stop.abort();
		tidying = null;
	}

	/** Tidy pressed: the AI's reading of the task, or, once tidied, the task back as it was written. */
	async function tidyNow() {
		if (current !== 'task') return;
		if (asWritten) return putBackAsWritten();
		if (!parse || !space || tidying) return;
		if (!aiKeyReady) {
			tidyNote = { message: tidyProblemMessage('keyMissing'), kind: 'problem', profile: true };
			return;
		}
		const written = text;
		const key = `${written}\u0000${space.id}\u0000${project?.id ?? ''}`;
		if (lastTidied?.key === key) return becomeTidied(lastTidied.tidied);
		const stop = new AbortController();
		tidying = { written, stop };
		tidyNote = null;
		opened = null;
		let result;
		try {
			const rules = rulesTask(space.id);
			const token = parse.projectToken;
			result = await (await app.tidy()).run(written, rules, places, token, stop.signal);
		} catch {
			// stopped with Cancel, or Add closed
			return;
		} finally {
			if (tidying?.stop === stop) tidying = null;
		}
		if (stop.signal.aborted) return;
		if (result.kind === 'problem') {
			tidyNote = { message: tidyProblemMessage(result.reason), kind: 'problem', profile: result.reason === 'keyMissing' || result.reason === 'keyRejected' };
			return;
		}
		lastTidied = { key, tidied: result.tidied };
		// words changed meanwhile are the user's: the reading is for words gone
		if (current !== 'task' || text !== written) return;
		becomeTidied(result.tidied);
	}

	/** The AI's reading made the task on Add: its words in the field (a step of Undo), Add in its space and project. */
	function becomeTidied(done: Tidied) {
		if (done.disagreements.length === 0 && !done.retitled) {
			tidyNote = { message: 'Already tidy: the AI reads it as written', kind: 'problem' };
			return;
		}
		const was = { text, space: spaceId, project: projectId };
		writeTask(done.textOnAdd(places, app.clock.now(), settingsFromRows(values).dayParts));
		const moved = done.movesProject(true);
		const to = done.disagreements.includes('Space') ? done.aiSpace : null;
		if (to) spaceId = to;
		if (moved) projectId = done.aiProject;
		asWritten = was;
		const where = [to ? done.ai.space : null, moved && done.aiProject ? done.ai.project : null].filter((x) => x != null).join(' › ');
		tidyNote = { message: where ? `Tidied · in ${where}` : 'Tidied', kind: 'tidied' };
	}

	/** The task on Add back as it was written, in its space and project. */
	function putBackAsWritten() {
		const was = asWritten;
		if (!was) return;
		writeTask(was.text);
		spaceId = was.space;
		projectId = was.project;
		asWritten = null;
		tidyNote = null;
	}

	/**
	 * Profile → Tidy as tasks are saved: [saved] tidied in the background once the AI has read [written]; a toast says
	 * what it became, with Undo. A task changed meanwhile is left as it is: the change is the user's. Only the problems
	 * the user can do something about are told.
	 */
	async function tidyOnSave(saved: Task, written: string) {
		// off, or no key: Tidy isn't even loaded
		if (!settingsFromRows(values).tidyOnSave || !aiKeyReady) return;
		const tidy = await app.tidy();
		const { on, aiWins } = await tidy.onSave();
		if (!on) return;
		const result = await tidy.run(written, saved, places, null);
		if (result.kind === 'problem') {
			if (TOLD_ON_SAVE.includes(result.reason)) toast(`Not tidied. ${tidyProblemMessage(result.reason)}`);
			return;
		}
		const done = result.tidied;
		const next = done.applyTo(saved, aiWins);
		const now = async () => (await first(app.tasks.observeTasks())).find((x) => x.id === saved.id);
		if (next === saved || JSON.stringify(await now()) !== JSON.stringify(saved)) return;
		await app.tasks.update(next);
		const kept = await now();
		if (!kept) return;
		const moved = kept.space !== saved.space && done.ai.space ? ` · in ${done.ai.space}` : '';
		toast(`Tidied: ${kept.title}${moved}`, async () => {
			if (JSON.stringify(await now()) === JSON.stringify(kept)) await app.tasks.update(saved);
		});
	}

	/** A shortcut of the bar: what it is, its icon, what it shows when written. */
	interface BarShortcut {
		id: Shortcut;
		label: string;
		icon: string;
		set: boolean;
		value: string;
		/** What it starts in the task while it is written: its choices follow what is typed after it. */
		starts?: string;
	}
	const today = $derived(dayOfMoment(app.clock.now()));
	const shortcuts = $derived.by((): BarShortcut[] => {
		const p = parse;
		const reminder = p?.reminders[0];
		return [
			{ id: 'date', label: 'Date', icon: 'calendar', set: p?.dateSet ?? false, value: p?.dateVal ?? '' },
			{ id: 'priority', label: 'Priority', icon: 'flag', set: p?.prio != null, value: p?.prioVal ?? '' },
			{ id: 'reminder', label: 'Reminder', icon: 'bell', set: reminder != null, value: reminder ? reminderLabel(reminder, today) : '', starts: ';' },
			{ id: 'deadline', label: 'Deadline', icon: 'deadline', set: p?.deadlineSet ?? false, value: p?.deadlineVal ?? '' },
			{ id: 'duration', label: 'Duration', icon: 'hourglass', set: p?.durationMinutes != null, value: p?.durationMinutes != null ? durationLabel(p.durationMinutes) : '', starts: '~' },
			{ id: 'tags', label: 'Tags', icon: 'tag', set: (p?.tags.length ?? 0) > 0, value: p?.tagVal ?? '', starts: '#' },
			{ id: 'person', label: 'Person', icon: 'person', set: p?.who != null, value: p?.whoVal ?? '', starts: '@' },
			{ id: 'place', label: 'Place', icon: 'place', set: p?.location != null, value: p?.locVal ?? '', starts: 'at ' },
			{ id: 'repeat', label: 'Repeat', icon: 'repeat', set: p?.recurrence != null, value: p?.recurrence ? recurrenceLabel(p.recurrence) : '' }
		];
	});

	/**
	 * A shortcut tapped: its choices above the bar, or closed if they were. Reminder, Duration, Tags, Person and Place
	 * not written yet start their ; ~ # @ or "at" in the task, and the choices follow what is typed after it.
	 */
	function tapShortcut(s: BarShortcut) {
		if (opened === s.id) {
			opened = null;
			return;
		}
		if (s.starts && (!s.set || s.id === 'tags')) {
			opened = null;
			const at = caret?.field === 'text' ? caret.at : text.length;
			const lead = at > 0 && !/\s$/u.test(text.slice(0, at)) ? ' ' : '';
			const next = text.slice(0, at) + lead + s.starts + text.slice(at);
			past.push(text);
			future = [];
			text = before = next;
			steps++;
			dismissed = null;
			place('text', at + lead.length + s.starts.length);
			if (s.id === 'tags') void loadTags();
			return;
		}
		if (s.id === 'tags') void loadTags();
		opened = s.id;
	}

	interface Choice {
		label: string;
		icon: string;
		on?: boolean;
		/** What it writes; a day or a time to pick first, from the browser's calendar or clock. */
		act?: () => void;
		pick?: { kind: 'date' | 'time'; then: (value: string) => void };
	}
	interface Choices {
		title: string;
		groups: { name: string | null; items: Choice[] }[];
		/** Takes away what is written. */
		remove?: () => void;
		empty?: string;
		/** Open after a choice, to choose a time after the day. */
		stay?: boolean;
	}
	/** A day picked in the calendar, as a word the task reads ("5/12", "tomorrow"). */
	const dayWord = (iso: string) => {
		const [y, m, d] = iso.split('-').map(Number);
		return dateWordFor(dateOf(y, m, d), today);
	};
	/** "17:30" from the clock, as the task reads it. */
	const timeWord = (hhmm: string) => hhmm.replace(/^0(\d)/u, '$1');
	const clockWord = (minutes: number) => `${Math.floor(minutes / 60)}:${String(minutes % 60).padStart(2, '0')}`;
	const REPEATS = ['every day', 'every weekday', 'every week', 'every month', 'every year'];

	const choices = $derived.by((): Choices | null => {
		const p = parse ?? new TaskParse(text, places, app.clock.now(), settingsFromRows(values).dayParts);
		const write = (next: string) => writeTask(next);
		switch (opened) {
			case 'project':
				return {
					title: 'Project',
					groups: [
						{
							name: null,
							items: [
								{ label: 'Inbox', icon: 'inbox', on: !written && project == null, act: () => setProject(null) },
								...projects.map((x) => ({ label: x.name, icon: 'folder', on: written == null && project?.id === x.id, act: () => setProject(x.id) }))
							]
						}
					]
				};
			case 'date': {
				const days: [string, string][] = [['Today', 'today'], ['Tomorrow', 'tomorrow'], ['This weekend', 'sat'], ['Next week', 'next week']];
				const parts = settingsFromRows(values).dayParts;
				return {
					title: 'Date',
					stay: true,
					remove: p.dateSet ? () => write(p.withoutDate()) : undefined,
					groups: [
						{
							name: 'Day',
							items: [
								...days.map(([label, word]) => ({ label, icon: 'calendar', on: p.dateWord === word, act: () => write(p.withDate(word)) })),
								{ label: 'Pick a date…', icon: 'calendar', pick: { kind: 'date' as const, then: (v: string) => write(p.withDate(dayWord(v))) } }
							]
						},
						{
							name: 'Time',
							items: [
								...DAY_PART_ORDER.map((part) => {
									const at = clockWord(dayPartAt(parts, part));
									return { label: `${part} · ${at}`, icon: 'clock', on: p.time === at, act: () => write(p.withTime(at)) };
								}),
								{ label: 'Pick a time…', icon: 'clock', pick: { kind: 'time' as const, then: (v: string) => write(p.withTime(timeWord(v))) } }
							]
						}
					]
				};
			}
			case 'deadline': {
				const days: [string, string][] = [['Today', 'today'], ['Tomorrow', 'tomorrow'], ['Friday', 'fri'], ['Next week', 'next week']];
				return {
					title: 'Deadline',
					stay: true,
					remove: p.deadlineSet ? () => write(p.withDeadline(null)) : undefined,
					groups: [
						{
							name: 'By',
							items: [
								...days.map(([label, word]) => ({ label, icon: 'deadline', on: p.deadlineWord === word, act: () => write(p.withDeadline(word, p.deadlineAt)) })),
								{ label: 'Pick a date…', icon: 'calendar', pick: { kind: 'date' as const, then: (v: string) => write(p.withDeadline(dayWord(v), p.deadlineAt)) } }
							]
						},
						{
							name: 'Time',
							items: [
								...['12:00', '18:00', '23:59'].map((t) => ({ label: t, icon: 'clock', on: p.deadlineAt === t, act: () => write(p.withDeadline(p.deadlineWord, t)) })),
								{ label: 'Pick a time…', icon: 'clock', pick: { kind: 'time' as const, then: (v: string) => write(p.withDeadline(p.deadlineWord, timeWord(v))) } }
							]
						}
					]
				};
			}
			case 'priority':
				return {
					title: 'Priority',
					remove: p.prio != null ? () => write(p.withPrio(null)) : undefined,
					groups: [{ name: null, items: [1, 2, 3].map((n) => ({ label: prioLabel(n), icon: 'flag', on: p.prio === n, act: () => write(p.withPrio(n)) })) }]
				};
			case 'reminder':
				return {
					title: 'Reminder',
					remove: p.reminders.length > 0 ? () => write(p.withReminder(null)) : undefined,
					groups: [
						{
							name: null,
							items: reminderSuggestions('', p.dateSet, timeOfMoment(app.clock.now())).map((r) => ({ label: r.label, icon: 'bell', act: () => write(p.withReminder(r.token)) }))
						}
					]
				};
			case 'duration':
				return {
					title: 'Duration',
					remove: p.durationMinutes != null ? () => write(p.withDuration(null)) : undefined,
					groups: [{ name: null, items: durationSuggestions('').map((m) => ({ label: durationLabel(m), icon: 'hourglass', on: p.durationMinutes === m, act: () => write(p.withDuration(m)) })) }]
				};
			case 'repeat':
				return {
					title: 'Repeat',
					remove: p.recurrence ? () => write(p.withRepeat(null)) : undefined,
					groups: [{ name: null, items: REPEATS.map((r) => ({ label: r.charAt(0).toUpperCase() + r.slice(1), icon: 'repeat', act: () => write(p.withRepeat(r)) })) }]
				};
			case 'person': {
				const people = space?.people ?? [];
				const who = p.who?.toLowerCase() ?? null;
				return {
					title: 'Person',
					remove: p.who != null ? () => write(p.withPerson(null)) : undefined,
					groups: [
						{
							name: null,
							items: [
								{ label: 'You', icon: 'person', on: who === 'me', act: () => write(p.withPerson('me')) },
								...people.map((x) => {
									const first = x.name.split(' ')[0];
									return { label: x.name, icon: 'person', on: who === first.toLowerCase(), act: () => write(p.withPerson(first)) };
								})
							]
						}
					]
				};
			}
			case 'place':
				return {
					title: 'Place',
					remove: p.location != null ? () => write(p.withPlace(null)) : undefined,
					empty: 'None known yet: type where after “at”',
					groups: [{ name: null, items: places.map((x) => ({ label: x, icon: 'place', on: p.locVal.toLowerCase() === x.toLowerCase(), act: () => write(p.withPlace(x)) })) }]
				};
			case 'tags': {
				const has = (t: string) => p.tagsWritten.some((x) => x.toLowerCase() === t.toLowerCase());
				const all = [...p.tagsWritten, ...knownTags].filter((t, i, a) => a.findIndex((x) => x.toLowerCase() === t.toLowerCase()) === i);
				return {
					title: 'Tags',
					stay: true,
					empty: 'None yet: type one after #',
					groups: [{ name: null, items: all.map((t) => ({ label: `#${t}`, icon: 'tag', on: has(t), act: () => write(has(t) ? p.withoutTag(t) : p.withTag(t)) })) }]
				};
			}
			default:
				return null;
		}
	});

	function choose(c: Choice, stay: boolean) {
		c.act?.();
		if (!stay) opened = null;
	}

	/** The project it goes in: an &project written in a task gives way to the one chosen. */
	function setProject(id: ProjectId | null) {
		projectId = id;
		if (current === 'task' && parse?.projectToken != null) writeTask(parse.withProject(null));
		opened = null;
	}

	// ---- what a task reads, in its colours as it is typed (TaskMarks.kt), drawn under the field ----
	const painted = $derived.by((): { text: string; mark: TaskMark | null }[] => {
		if (current !== 'task' || !parse) return [{ text, mark: null }];
		const at: (TaskMark | null)[] = Array(text.length).fill(null);
		// where two overlap, the later one shows
		for (const m of parse.marks) for (let i = m.start; i < m.end && i < at.length; i++) at[i] = m.mark;
		const out: { text: string; mark: TaskMark | null }[] = [];
		for (let i = 0; i < text.length; i++) {
			const last = out[out.length - 1];
			if (last && last.mark === at[i]) last.text += text[i];
			else out.push({ text: text[i], mark: at[i] });
		}
		return out;
	});

	// ---- a note: written in the editor of its page (since the phone's 0.20), Live, with its bar ----
	let noteEditor = $state<{ focus(): void; replace(from: number, to: number, insert: string): void; format(c: FormatCommand): void; edit(next: string, cursor?: number, focus?: boolean): void }>();
	let formatting = $state.raw<FormatState>({ line: 'text', marks: [] });
	let templates = $state.raw<TemplateChoice[]>([]);
	$effect(() => {
		if (!open || current !== 'note') return;
		return app.notes.observeNoteHeaders().subscribe((all) => {
			templates = all.filter((n) => n.type === 'template').map((n) => ({ id: n.id, title: n.title, space: n.space, hasText: n.preview.trim() !== '' }));
		});
	});
	/** The shortcuts after "@" in a note: the dates and the templates (ui/NoteShortcuts.kt). */
	let noteShortcutsAt = $state.raw<{ from: number; to: number; choices: ShortcutChoice[] } | null>(null);
	function onNoteCursor(lineBefore: string | null, head: number) {
		const found = lineBefore == null ? null : noteShortcuts(lineBefore, templates, (id) => spaces.find((sp) => sp.id === id)?.name);
		noteShortcutsAt = found ? { from: head - lineBefore!.length + found.start, to: head, choices: found.choices } : null;
	}
	async function pickNoteShortcut(c: ShortcutChoice) {
		const at = noteShortcutsAt;
		if (!at) return;
		const now = app.clock.now();
		let insert: string;
		if ('date' in c) insert = noteDate(c.date, now);
		else {
			const template = await first(app.notes.observeNote(c.template as NoteId));
			if (!template) return;
			insert = fillTemplateDates(template.body, now);
		}
		noteShortcutsAt = null;
		noteEditor?.replace(at.from, at.to, insert);
	}
	let adding = $state(false);
	async function addPictures(files: File[]) {
		if (adding) return;
		adding = true;
		try {
			for (const f of files) {
				const picture = await app.attachments.addImage(f);
				if (picture) noteEditor?.format({ insert: `![](${picture.file})` });
			}
		} finally {
			adding = false;
		}
	}
	/** A table drawn whole in Live, in its editor. */
	let panel = $state.raw<{ embed: Embed } | null>(null);
	const live: LiveHandlers = {
		open: (embed) => (panel = { embed })
	};
	function fromPanel(source: string | null, info = '') {
		const p = panel;
		panel = null;
		if (!p || !noteEditor) return;
		const next = source == null ? removed(p.embed, body) : rewritten(p.embed, body, source, info);
		if (next === body) noteEditor.focus();
		else noteEditor.edit(next);
	}
</script>
<Dialog {open} label="Add" {onclose} width={780} full>
	<!-- svelte-ignore a11y_no_noninteractive_element_interactions (Ctrl Enter saves from any field) -->
	<form
		class="add"
		class:note={current === 'note'}
		style={spaceStyle(space)}
		onsubmit={(e) => {
			e.preventDefault();
			void save();
		}}
		onkeydown={(e) => {
			if ((e.ctrlKey || e.metaKey) && e.key === 'Enter') {
				e.preventDefault();
				void save();
			} else if ((e.ctrlKey || e.metaKey) && e.key === '/') {
				e.preventDefault();
				guideOpen = true;
			} else if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 'j' && current === 'task') {
				e.preventDefault();
				void tidyNow();
			} else if (e.key === 'Escape' && (opened || spaceMenu)) {
				// the choices go, Add stays
				e.preventDefault();
				e.stopPropagation();
				opened = null;
				spaceMenu = false;
			}
		}}
	>
		{#if phone.current}
			<div class="brand">
				<img src="/icons/logo.svg" alt="" width="38" height="38" />
				<Wordmark height={27} />
				<button type="button" class="close info" aria-label="How to write here" onclick={() => (guideOpen = true)}><Icon name="info" size={22} /></button>
				<button type="button" class="close" aria-label="Close" onclick={onclose}><Icon name="close" size={22} /></button>
			</div>
		{/if}
		<div class="top">
			<!-- the space opens a menu of the spaces, each with its colour (CaptureScreen.kt since 0.22) -->
			<div class="space-wrap">
				<button type="button" class="space" aria-label={`Space: ${space?.name ?? ''}`} aria-haspopup="menu" aria-expanded={spaceMenu} title="Space" onclick={() => (spaceMenu = !spaceMenu)}>
					<span class="dot"></span><span class="space-name">{space?.name ?? ''}</span><Icon name="unfold" size={18} />
				</button>
				{#if spaceMenu}
					<div class="space-menu" role="menu" aria-label="Spaces">
						{#each spaces as sp (sp.id)}
							<button type="button" role="menuitemradio" aria-checked={sp.id === space?.id} style={spaceStyle(sp)} onclick={() => chooseSpace(sp.id)}
								><SpaceIcon space={sp} size={18} /><span class="space-item">{sp.name}</span>{#if sp.id === space?.id}<Icon name="check" size={16} />{/if}</button
							>
						{/each}
					</div>
				{/if}
			</div>
			<div class="modes" role="radiogroup" aria-label="What to add">
				{#each MODES as m (m.id)}
					<button
						type="button"
						role="radio"
						aria-checked={current === m.id}
						aria-label={m.label}
						title={`${m.label} (type “${MODE_WORDS[m.id]}” and a space)`}
						onclick={() => {
							switched = null;
							current = m.id;
						}}
					>
						<Icon name={m.icon} size={18} /><span class="mode-name">{m.label}</span>
					</button>
				{/each}
			</div>
			{#if !phone.current}
				<button type="button" class="info" aria-label="How to write here" title="How to write here (Ctrl /)" aria-keyshortcuts="Control+/" onclick={() => (guideOpen = true)}
					><Icon name="info" size={20} /></button
				>
				<button type="button" class="info" aria-label="Close" title="Close (Esc)" onclick={onclose}><Icon name="close" size={20} /></button>
			{/if}
		</div>

		<div class="body">
			{#if current === 'task'}
				<!-- what is read in the task, in its colours, drawn under what is typed (TaskMarks.kt): no Preview needed -->
				<div class="task-field">
					<div class="paint big" aria-hidden="true">
						{#each painted as seg, i (i)}{#if seg.mark}<span class="mk" data-mark={seg.mark}>{seg.text}</span>{:else}{seg.text}{/if}{/each}{' '}
					</div>
					<!-- svelte-ignore a11y_autofocus -->
					<textarea
						class="big"
						rows="1"
						bind:this={taskField}
						bind:value={text}
						use:grow={text}
						autofocus
						aria-label="Task"
						enterkeyhint="send"
						spellcheck="false"
						placeholder={phone.current ? 'What needs doing?' : 'Call the notary tomorrow at 5pm !!! #docs &paperwork'}
						autocomplete="off"
						{...field('text')}
						onkeydown={(e) => {
							if (commandKey(e)) return;
							if (e.key === 'Enter' && !e.isComposing && !e.ctrlKey && !e.metaKey) {
								e.preventDefault();
								void save();
							}
						}}
					></textarea>
				</div>
			{:else if current === 'bookmark'}
				<!-- svelte-ignore a11y_autofocus -->
				<input class="big" bind:this={urlField} bind:value={url} autofocus aria-label="Link" placeholder="https://…" inputmode="url" {...field('url')} onkeydown={commandKey} />
				<input class="line" bind:this={titleField} bind:value={title} aria-label="Title" placeholder="Title (the page's, if you leave it empty)" {...field('title')} onkeydown={commandKey} />
				<textarea class="text" use:wrapMarks bind:value={body} rows="5" aria-label="Notes" placeholder="Your notes"></textarea>
			{:else if current === 'list'}
				<!-- a list keeps its title over its items, which alone don't say what it is -->
				<!-- svelte-ignore a11y_autofocus -->
				<input class="big" bind:this={titleField} bind:value={title} autofocus aria-label="Title" placeholder="List title" {...field('title')} onkeydown={commandKey} />
				<textarea class="text" use:wrapMarks bind:value={body} rows="9" aria-label="Items" placeholder="One item per line"></textarea>
			{:else}
				<!-- a note is its text, written in the editor of its page (since the phone's 0.20), Live -->
				<!-- Backspace right after "nn " gives the letters back to the task -->
				<div
					class="note-text"
					data-scroller
					onkeydowncapture={(e) => {
						if (!switched) return;
						if (e.key === 'Backspace' && !e.ctrlKey && !e.metaKey && !e.shiftKey && !e.altKey) {
							e.preventDefault();
							e.stopPropagation();
							undoSwitch();
						} else if (!['Shift', 'Control', 'Meta', 'Alt', 'CapsLock'].includes(e.key)) switched = null;
					}}
				>
					<NoteEditor
						bind:this={noteEditor}
						text={body}
						onchange={(t) => (body = t)}
						placeholder="Write in Markdown: # heading, - list, - [ ] to-do, **bold**, #tag, &project"
						oncursor={onNoteCursor}
						onformat={(f) => (formatting = f)}
						onpictures={addPictures}
						{live}
					/>
				</div>
			{/if}
		</div>

		<!-- above the bar: a shortcut's choices, or what can follow what is typed -->
		{#if choices}
			{@render choicesRow(choices)}
		{:else if suggestions && caret && caret.field !== 'url'}
			{@render suggestionRow(suggestions)}
		{:else if current === 'note' && noteShortcutsAt}
			<div class="suggest" role="toolbar" aria-label="Shortcuts">
				{#each noteShortcutsAt.choices as c (c.label)}
					<button type="button" onmousedown={(e) => e.preventDefault()} onclick={() => void pickNoteShortcut(c)}>{c.label}</button>
				{/each}
			</div>
		{/if}

		<div class="status">
			{#if current === 'task' && busyTidying}
				<span class="added tidying" role="status"
					><span class="thinking" aria-hidden="true"><Mascot size={30} /></span>Tidying…<span class="where">In the cloud, with your key</span></span
				>
				<button type="button" class="ghost" onclick={cancelTidy}><Icon name="close" size={16} />Cancel</button>
			{:else if current === 'task' && tidyNote}
				<span class="added" class:problem={tidyNote.kind === 'problem'} role="status"
					><Icon name={tidyNote.kind === 'tidied' ? 'sparkle' : 'info'} size={18} /><span class="note-text-line">{tidyNote.message}</span></span
				>
				{#if tidyNote.kind === 'tidied' && asWritten}
					<button type="button" class="ghost" onclick={putBackAsWritten}><Icon name="undo" size={16} />As written</button>
				{:else if tidyNote.profile}
					<button
						type="button"
						class="ghost"
						onclick={() => {
							onclose();
							void goto('/profile#tidy');
						}}><Icon name="sparkle" size={16} />Profile</button
					>
				{/if}
			{:else if switched}
				<span class="added" role="status"><Icon name={MODES.find((m) => m.id === current)?.icon ?? 'check'} size={18} />Now a {current}</span>
				<button type="button" class="ghost" onclick={undoSwitch}><Icon name="undo" size={16} />Undo</button>
			{:else if added}
				<span class="added" role="status"><Icon name="check" size={18} />{added.where}</span>
				<button
					type="button"
					class="ghost"
					onclick={() => {
						void added?.undo();
						added = null;
					}}><Icon name="undo" size={16} />Undo</button
				>
			{:else}
				<span class="hint">{current === 'task' ? 'Enter adds it' : 'Ctrl Enter saves'}</span>
			{/if}
			{#if hasWords({ text, title, body, url })}<button type="button" class="ghost" onclick={clear}><Icon name="trash" size={16} />Clear</button>
			{:else if cleared}<button type="button" class="ghost" onclick={undoClear}><Icon name="undo" size={16} />Undo clear</button>{/if}
		</div>

		<!-- one bar, with the project and what fits what is written, and the send button beside it -->
		<div class="barrow">
			<div class="bar" role="toolbar" aria-label={current === 'task' ? 'Task shortcuts' : current === 'list' ? 'List' : current === 'note' ? 'Note' : 'Bookmark'}>
				{#if projects.length > 0 || written}
					<button
						type="button"
						class="tool project"
						class:set={project != null || written != null}
						class:open={opened === 'project'}
						aria-label={`Project: ${written ?? project?.name ?? 'Inbox'}`}
						aria-expanded={opened === 'project'}
						title="Project"
						onmousedown={(e) => e.preventDefault()}
						onclick={() => (opened = opened === 'project' ? null : 'project')}
						><Icon name={project || written ? 'folder' : 'inbox'} size={18} /><span class="value">{written ?? project?.name ?? 'Inbox'}</span></button
					>
				{/if}
				{#if current === 'task'}
					{#each shortcuts as sc (sc.id)}
						<button
							type="button"
							class="tool"
							class:set={sc.set}
							class:open={opened === sc.id}
							aria-label={`${sc.label}: ${sc.set ? sc.value : 'None'}`}
							aria-expanded={opened === sc.id}
							title={sc.set ? `${sc.label}: ${sc.value}` : sc.label}
							onmousedown={(e) => e.preventDefault()}
							onclick={() => tapShortcut(sc)}><Icon name={sc.icon} size={18} /></button
						>
					{/each}
					<span class="gap"></span>
					<button type="button" class="tool" aria-label="Undo" title="Undo" disabled={!canUndo} onmousedown={(e) => e.preventDefault()} onclick={undo}><Icon name="undo" size={18} /></button>
					<button type="button" class="tool" aria-label="Redo" title="Redo" disabled={!canRedo} onmousedown={(e) => e.preventDefault()} onclick={redo}><Icon name="redo" size={18} /></button>
				{:else if current === 'list'}
					<div class="list-style" role="radiogroup" aria-label="List style">
						{#each LIST_STYLES as st (st)}
							<button type="button" class="tool" class:set={listStyleChosen === st} role="radio" aria-checked={listStyleChosen === st} onclick={() => (listStyleChosen = st)}
								><Icon name={LIST_STYLE_ICON[st]} size={18} /><span class="value">{LIST_STYLE_LABEL[st]}</span></button
							>
						{/each}
					</div>
				{:else if current === 'note'}
					<div class="format"><FormatBar state={formatting} busy={adding} oncommand={(c) => noteEditor?.format(c)} onpictures={addPictures} /></div>
				{/if}
			</div>
			{#if current === 'task'}
				<!-- Tidy: always on screen, by the send button; lit once the task is what it made of it, then As written -->
				<button
					type="button"
					class="tidy"
					class:on={tidied || busyTidying}
					disabled={!canTidy}
					aria-pressed={tidied}
					aria-label={tidied ? 'As written' : 'Tidy'}
					aria-keyshortcuts="Control+J"
					title={tidied ? 'As written: the task back as you wrote it (Ctrl J)' : 'Tidy: AI puts the task in order and in its place (Ctrl J)'}
					onmousedown={(e) => e.preventDefault()}
					onclick={() => void tidyNow()}
					><Icon name={tidied ? 'undo' : 'sparkle'} size={20} />{#if !phone.current}<span>{tidied ? 'As written' : 'Tidy'}</span>{/if}</button
				>
			{/if}
			<button type="submit" class="send" disabled={!canSave} aria-label={current === 'task' ? 'Add task' : 'Save'} title={current === 'task' ? 'Add task (Enter)' : 'Save (Ctrl Enter)'}>
				<Icon name="send" size={22} />{#if !phone.current}<span>{current === 'task' ? 'Add task' : 'Save'}</span>{/if}
			</button>
		</div>
	</form>
</Dialog>

<AddGuide open={guideOpen} {space} {spaces} onclose={() => (guideOpen = false)} />

{#if panel}
	<!-- a table's editor, loaded when one is opened -->
	{#await import('$lib/ui/notes/EmbedPanel.svelte') then { default: EmbedPanel }}
		{#key panel}
			<EmbedPanel embed={panel.embed} ondone={(source, info) => fromPanel(source, info)} ondelete={() => fromPanel(null)} />
		{/key}
	{/await}
{/if}

{#snippet suggestionRow(list: Suggestions)}
	<div class="suggest" role="listbox" aria-label={{ space: 'Spaces', project: 'Projects', person: 'People', reminder: 'Reminders', duration: 'Durations', tag: 'Tags', place: 'Places' }[list.kind]}>
		{#each list.items as item, i (item.key)}
			<button
				type="button"
				role="option"
				tabindex="-1"
				aria-selected={i === chosen}
				style={item.space ? spaceStyle(item.space) : undefined}
				onmousedown={(e) => e.preventDefault()}
				onclick={() => pick(i)}
				onmouseenter={() => (chosen = i)}
			>
				{#if item.space}<SpaceIcon space={item.space} size={16} />{:else}<Icon
						name={{ project: 'folder', person: 'person', reminder: 'bell', duration: 'hourglass', tag: 'tag', place: 'place', space: 'folder' }[list.kind]}
						size={15}
					/>{/if}{item.label}
			</button>
		{/each}
		<span class="keys"><span class="kbd">Tab</span>{list.kind === 'space' ? 'moves it there' : 'writes it'}</span>
	</div>
{/snippet}

{#snippet choicesRow(c: Choices)}
	<div class="choices" role="group" aria-label={c.title}>
		<div class="choices-head">
			<span class="choices-title">{c.title}</span>
			{#if c.remove}
				<button
					type="button"
					class="remove"
					onmousedown={(e) => e.preventDefault()}
					onclick={() => {
						c.remove?.();
						opened = null;
					}}><Icon name="trash" size={15} />Remove</button
				>
			{/if}
			<button type="button" class="remove" aria-label="Close the choices" onmousedown={(e) => e.preventDefault()} onclick={() => (opened = null)}><Icon name="close" size={15} /></button>
		</div>
		{#each c.groups as g, gi (gi)}
			<div class="choice-group">
				{#if g.name}<span class="group-name">{g.name}</span>{/if}
				{#each g.items as item (item.label)}
					{#if item.pick}
						{@const pick = item.pick}
						<label class="choice"
							><Icon name={item.icon} size={15} />{item.label}<input
								type={pick.kind}
								tabindex="-1"
								onclick={(e) => {
									try {
										e.currentTarget.showPicker();
									} catch {
										// the browser opens its own
									}
								}}
								onchange={(e) => {
									if (e.currentTarget.value) pick.then(e.currentTarget.value);
								}}
							/></label
						>
					{:else}
						<button type="button" class="choice" class:on={item.on} aria-pressed={item.on ?? false} onmousedown={(e) => e.preventDefault()} onclick={() => choose(item, c.stay ?? false)}
							><Icon name={item.icon} size={15} />{item.label}</button
						>
					{/if}
				{/each}
			</div>
		{:else}{/each}
		{#if c.empty && c.groups.every((g) => g.items.length === 0)}<span class="empty">{c.empty}</span>{/if}
	</div>
{/snippet}

<style>
	.add {
		display: flex;
		flex-direction: column;
	}
	.top {
		background: var(--main);
		color: #fff;
		padding: 18px 20px;
		display: flex;
		flex-wrap: wrap;
		gap: 10px;
		align-items: center;
		transition: background-color 0.25s ease;
	}
	.modes {
		margin-left: auto;
		display: flex;
		background: rgba(0, 0, 0, 0.18);
		border-radius: 999px;
		padding: 3px;
		gap: 2px;
	}
	.modes button {
		border: 0;
		background: transparent;
		color: #fff;
		height: 36px;
		padding: 0 14px;
		border-radius: 999px;
		display: flex;
		align-items: center;
		justify-content: center;
		gap: 7px;
		font-weight: 500;
	}
	.modes button[aria-checked='true'] {
		background: #fff;
		color: var(--dark);
	}
	.space-wrap {
		position: relative;
		min-width: 0;
	}
	.space {
		height: 42px;
		max-width: 200px;
		padding: 0 12px 0 16px;
		border: 0;
		border-radius: 999px;
		background: rgba(0, 0, 0, 0.18);
		color: #fff;
		display: flex;
		align-items: center;
		gap: 9px;
		font-size: 15px;
		font-weight: 500;
		cursor: pointer;
	}
	.space:focus-visible {
		outline: 2px solid #fff;
		outline-offset: 1px;
	}
	.space-name {
		overflow: hidden;
		text-overflow: ellipsis;
		white-space: nowrap;
	}
	/* the spaces, each in its colour, the one Add is in ticked */
	.space-menu {
		position: absolute;
		top: 48px;
		left: 0;
		z-index: 20;
		min-width: 220px;
		max-height: 340px;
		overflow-y: auto;
		background: var(--elevated);
		color: var(--text);
		border-radius: 18px;
		box-shadow: 0 12px 36px rgba(0, 0, 0, 0.3);
		padding: 8px;
		display: flex;
		flex-direction: column;
	}
	.space-menu button {
		display: flex;
		align-items: center;
		gap: 12px;
		border: 0;
		background: none;
		color: var(--text);
		padding: 10px 12px;
		border-radius: 12px;
		text-align: left;
		font-size: 15px;
	}
	.space-menu button:hover,
	.space-menu button[aria-checked='true'] {
		background: var(--tint);
		color: var(--ink);
	}
	.space-item {
		flex: 1;
	}
	.dot {
		width: 8px;
		height: 8px;
		border-radius: 50%;
		background: #fff;
		flex: none;
	}
	.body {
		padding: 20px 24px 8px;
		display: flex;
		flex-direction: column;
		gap: 12px;
	}
	.body input,
	.body textarea {
		border: 0;
		outline: none;
		background: var(--chip);
		border-radius: 16px;
		padding: 14px 16px;
		color: var(--text);
	}
	.big {
		font-size: 18px;
		line-height: 1.4;
		resize: none;
		overflow: hidden;
	}
	.line {
		font-size: 15px;
	}
	.text {
		font-size: 15px;
		resize: vertical;
		line-height: 1.5;
	}
	.body input:focus,
	.body textarea:focus {
		box-shadow: inset 0 0 0 2px var(--main);
	}
	/* the task over its colours: the field's words transparent, the same words coloured under them */
	.task-field {
		display: grid;
		border-radius: 16px;
		background: var(--chip);
	}
	.task-field > * {
		grid-area: 1 / 1;
		min-width: 0;
		margin: 0;
		font-family: inherit;
		font-weight: inherit;
		letter-spacing: inherit;
		word-break: normal;
		overflow-wrap: anywhere;
		white-space: pre-wrap;
	}
	.body .task-field textarea {
		background: transparent;
		color: transparent;
		caret-color: var(--text);
	}
	.body .task-field textarea::selection {
		background: color-mix(in srgb, var(--main) 30%, transparent);
	}
	.paint {
		padding: 14px 16px;
		color: var(--text);
		pointer-events: none;
	}
	/* each thing read in its colour, mixed with the text's so it reads on any ground, on a faint one of its own */
	.mk {
		color: color-mix(in srgb, var(--hue) 62%, currentColor);
		background: color-mix(in srgb, var(--hue) 18%, transparent);
		border-radius: 4px;
	}
	.mk[data-mark='Day'] { --hue: #3b82f6; }
	.mk[data-mark='Time'] { --hue: #0ea5e9; }
	.mk[data-mark='Priority'] { --hue: #ef4444; }
	.mk[data-mark='Tag'] { --hue: #8b5cf6; }
	.mk[data-mark='Project'] { --hue: #f59e0b; }
	.mk[data-mark='Person'] { --hue: #10b981; }
	.mk[data-mark='Duration'] { --hue: #14b8a6; }
	.mk[data-mark='Deadline'] { --hue: #f97316; }
	.mk[data-mark='Reminder'] { --hue: #ec4899; }
	.mk[data-mark='Repeat'] { --hue: #6366f1; }
	.mk[data-mark='Place'] { --hue: #84cc16; }
	/* a note's editor, as on its page, on the field's grey */
	.note-text {
		min-height: 240px;
		max-height: min(52vh, 520px);
		overflow-y: auto;
		background: var(--chip);
		border-radius: 16px;
		padding: 12px 18px;
		display: flex;
		flex-direction: column;
		--md-size: 17px;
		scrollbar-width: thin;
	}
	.note-text :global(.cm-content) {
		padding-bottom: 24px;
		min-height: 200px;
	}
	/* above the bar: what can follow what is typed; the one Tab takes is filled */
	.suggest,
	.choices {
		margin: 0 24px;
		display: flex;
		flex-wrap: wrap;
		align-items: center;
		gap: 6px;
		min-height: 28px;
	}
	.suggest button,
	.choice {
		position: relative;
		display: flex;
		align-items: center;
		gap: 7px;
		border: 1px solid var(--line);
		background: var(--surface);
		color: var(--text);
		border-radius: 999px;
		height: 32px;
		padding: 0 13px 0 9px;
		font-size: 14px;
		font-weight: 500;
		animation: offer 0.16s ease-out both;
		cursor: pointer;
	}
	/* a space is chosen in its own colour, its shape white on it */
	.suggest button[aria-selected='true'],
	.choice.on {
		background: var(--main);
		border-color: var(--main);
		color: #fff;
	}
	.suggest button[aria-selected='true'] :global(.shape) {
		fill: #fff;
	}
	@keyframes offer {
		from {
			opacity: 0;
			transform: translateY(-3px);
		}
	}
	.suggest .keys {
		display: flex;
		align-items: center;
		gap: 6px;
		margin-left: 4px;
		font-size: 13px;
		color: var(--faint);
	}
	/* a shortcut's choices: its name, its groups, Remove */
	.choices {
		flex-direction: column;
		align-items: stretch;
		gap: 8px;
		padding: 12px 14px;
		border-radius: 18px;
		background: var(--chip);
	}
	.choices-head {
		display: flex;
		align-items: center;
		gap: 8px;
	}
	.choices-title {
		flex: 1;
		font-weight: 600;
		font-size: 14px;
	}
	.remove {
		display: flex;
		align-items: center;
		gap: 6px;
		border: 0;
		background: none;
		color: var(--muted);
		font-size: 13px;
		height: 28px;
		padding: 0 8px;
		border-radius: 999px;
	}
	.remove:hover {
		background: var(--surface);
		color: var(--text);
	}
	.choice-group {
		display: flex;
		flex-wrap: wrap;
		align-items: center;
		gap: 6px;
	}
	.group-name {
		width: 56px;
		font-size: 12.5px;
		color: var(--muted);
	}
	/* the browser's calendar or clock, opened by the choice it is in */
	.choice input {
		position: absolute;
		inset: 0;
		opacity: 0;
		width: 100%;
		height: 100%;
		border: 0;
		padding: 0;
		cursor: pointer;
	}
	.empty {
		font-size: 13.5px;
		color: var(--muted);
	}
	/* how to write here, and Close: beside the kinds */
	.top .info {
		flex: none;
		width: 42px;
		height: 42px;
		border: 0;
		border-radius: 50%;
		background: rgba(0, 0, 0, 0.18);
		color: #fff;
		display: flex;
		align-items: center;
		justify-content: center;
	}
	.top .info:hover {
		background: rgba(0, 0, 0, 0.26);
	}
	:global(:root[data-colour='low']) .top .info {
		background: var(--neutral-container);
		color: var(--text);
	}
	.status {
		display: flex;
		align-items: center;
		gap: 8px;
		min-height: 32px;
		padding: 6px 24px 0;
	}
	.hint,
	.added {
		margin-right: auto;
		color: var(--faint);
		font-size: 13px;
	}
	.added {
		display: flex;
		align-items: center;
		gap: 6px;
		color: var(--ink);
		font-weight: 500;
	}
	.status .ghost {
		display: flex;
		align-items: center;
		gap: 6px;
		height: 32px;
		padding: 0 12px;
		border: 0;
		border-radius: 999px;
		background: var(--chip);
		font-size: 13.5px;
		font-weight: 500;
	}
	/* the bar, and the send button on its level, always in reach */
	.barrow {
		display: flex;
		align-items: center;
		gap: 10px;
		padding: 10px 24px 22px;
	}
	.bar {
		flex: 1;
		min-width: 0;
		display: flex;
		align-items: center;
		gap: 4px;
		padding: 4px;
		border-radius: 16px;
		background: var(--chip);
		overflow-x: auto;
		scrollbar-width: thin;
	}
	.bar .gap {
		flex: 1;
	}
	.tool {
		flex: none;
		display: flex;
		align-items: center;
		gap: 6px;
		height: 38px;
		min-width: 38px;
		justify-content: center;
		padding: 0 9px;
		border: 0;
		border-radius: 12px;
		background: none;
		color: var(--text);
		font-size: 13.5px;
		font-weight: 500;
		white-space: nowrap;
	}
	.tool:not(.set):hover:not(:disabled) {
		background: var(--surface);
	}
	.tool:disabled {
		opacity: 0.35;
	}
	/* written: lit in the space's colour; its choices open: ringed */
	.tool.set {
		background: var(--tint);
		color: var(--ink);
	}
	.tool.open {
		box-shadow: inset 0 0 0 2px var(--main);
	}
	.value {
		max-width: 160px;
		overflow: hidden;
		text-overflow: ellipsis;
	}
	.list-style {
		display: flex;
		gap: 4px;
	}
	.format {
		min-width: 0;
		display: flex;
	}
	.format :global(.bar) {
		background: none;
		box-shadow: none;
	}
	.send {
		flex: none;
		display: flex;
		align-items: center;
		justify-content: center;
		gap: 8px;
		height: 46px;
		padding: 0 20px 0 16px;
		border: 0;
		border-radius: 999px;
		background: var(--main);
		color: #fff;
		font-weight: 500;
		font-size: 15px;
	}
	.send:disabled {
		opacity: 0.45;
	}
	/* Tidy, by the send button: the space's tint, lit in its colour while it works and once the task is tidied */
	.tidy {
		flex: none;
		display: flex;
		align-items: center;
		justify-content: center;
		gap: 7px;
		height: 46px;
		padding: 0 18px 0 14px;
		border: 0;
		border-radius: 999px;
		background: var(--tint);
		color: var(--ink);
		font-weight: 500;
		font-size: 15px;
	}
	.tidy:hover:not(:disabled) {
		box-shadow: inset 0 0 0 2px var(--main);
	}
	.tidy.on {
		box-shadow: inset 0 0 0 2px var(--main);
	}
	.tidy:disabled {
		opacity: 0.45;
	}
	.added.problem {
		color: var(--text);
		font-weight: 400;
	}
	.note-text-line {
		min-width: 0;
	}
	.tidying .where {
		color: var(--faint);
		font-weight: 400;
		margin-left: 4px;
	}
	.thinking {
		display: flex;
		width: 30px;
		height: 30px;
		margin: -4px 0;
		color: var(--main);
		--main: var(--ink);
	}
	/* low colour: the header on the page's grey (Space.header); the chosen kind and the space's dot in its colour */
	:global(:root[data-colour='low']) .top {
		background: var(--backdrop);
		color: var(--text);
	}
	:global(:root[data-colour='low']) .modes,
	:global(:root[data-colour='low']) .space {
		background: var(--neutral-container);
	}
	:global(:root[data-colour='low']) .modes button,
	:global(:root[data-colour='low']) .space {
		color: var(--text);
	}
	:global(:root[data-colour='low']) .modes button[aria-checked='true'] {
		background: var(--main);
		color: #fff;
	}
	:global(:root[data-colour='low']) .dot {
		background: var(--main);
	}

	/* a page of its own in the space's colour, written on in white, as Add is on Android (CaptureScreen.kt) */
	@media (max-width: 860px) {
		.add {
			--fill: rgba(0, 0, 0, 0.18);
			--on: #fff;
			--on-faint: rgba(255, 255, 255, 0.62);
			--strong: #fff;
			--on-strong: var(--main);
			min-height: 100%;
			padding: calc(14px + var(--safe-top)) 20px calc(16px + var(--safe-bottom));
			background: var(--main);
			color: var(--on);
			transition: background-color 0.25s ease;
		}
		:global(:root[data-colour='low']) .add {
			--fill: var(--neutral-container);
			--on: var(--text);
			--on-faint: var(--faint);
			--strong: var(--main);
			--on-strong: #fff;
			background: var(--backdrop);
		}
		.brand {
			display: flex;
			align-items: center;
			gap: 10px;
			padding-bottom: 14px;
		}
		.brand .info {
			margin-left: auto;
		}
		.close {
			width: 44px;
			height: 44px;
			border: 0;
			border-radius: 50%;
			background: var(--fill);
			color: var(--on);
			display: flex;
			align-items: center;
			justify-content: center;
		}
		.top,
		:global(:root[data-colour='low']) .top {
			display: flex;
			flex-wrap: nowrap;
			padding: 0;
			background: none;
			gap: 8px;
		}
		.space {
			min-width: 0;
			max-width: 100%;
			height: 44px;
			padding: 0 9px 0 13px;
			gap: 7px;
			background: var(--fill);
			color: var(--on);
		}
		.modes {
			flex: none;
			background: var(--fill);
			padding: 3px;
		}
		.modes button {
			height: 38px;
			padding: 0 9px;
			color: var(--on);
		}
		.modes button:not([aria-checked='true']) .mode-name {
			display: none;
		}
		.modes button[aria-checked='true'] {
			padding: 0 13px 0 11px;
			gap: 6px;
		}
		.body {
			flex: 1;
			min-height: 0;
			padding: 22px 0 12px;
			gap: 14px;
		}
		.body input,
		.body textarea,
		.task-field,
		.note-text {
			padding: 0;
			border-radius: 0;
			background: none;
			color: var(--on);
			caret-color: var(--on);
		}
		.paint {
			padding: 0;
			color: var(--on);
		}
		.body .task-field textarea {
			caret-color: var(--on);
		}
		.note-text {
			flex: 1;
			max-height: none;
		}
		.body input:focus,
		.body textarea:focus {
			box-shadow: none;
		}
		.body input::placeholder,
		.body textarea::placeholder {
			color: var(--on-faint);
		}
		.big {
			font-size: 27px;
			line-height: 1.28;
			font-weight: 500;
			letter-spacing: -0.3px;
		}
		.line {
			font-size: 18px;
		}
		.text {
			flex: 1;
			min-height: 120px;
			font-size: 18px;
			resize: none;
		}
		.suggest,
		.choices {
			margin: 0;
		}
		.suggest button,
		.choice {
			height: 36px;
			border: 0;
			background: var(--fill);
			color: var(--on);
		}
		.suggest button[aria-selected='true'],
		.choice.on {
			background: var(--strong);
			color: var(--on-strong);
		}
		.suggest .keys {
			display: none;
		}
		.choices {
			background: var(--fill);
		}
		.remove,
		.group-name,
		.empty {
			color: var(--on-faint);
		}
		.status {
			padding: 6px 0 0;
		}
		.hint {
			visibility: hidden;
		}
		.added {
			color: var(--on);
			font-size: 15px;
		}
		.status .ghost {
			background: var(--fill);
			color: var(--on);
		}
		.barrow {
			padding: 10px 0 0;
		}
		.bar {
			background: var(--fill);
		}
		.tool {
			color: var(--on);
		}
		.tool.set {
			background: var(--strong);
			color: var(--on-strong);
		}
		.tool.open {
			box-shadow: inset 0 0 0 2px var(--on);
		}
		.send {
			width: 52px;
			height: 52px;
			padding: 0;
			background: var(--strong);
			color: var(--on-strong);
			box-shadow: 0 6px 18px rgba(0, 0, 0, 0.22);
		}
		.send:disabled {
			opacity: 0.5;
			box-shadow: none;
		}
		.tidy {
			width: 52px;
			height: 52px;
			padding: 0;
			background: var(--fill);
			color: var(--on);
		}
		.tidy.on {
			background: var(--strong);
			color: var(--on-strong);
			box-shadow: none;
		}
		.tidying .where {
			display: none;
		}
		.added.problem {
			color: var(--on);
			font-size: 14px;
		}
		.mk {
			color: inherit;
			background: color-mix(in srgb, var(--hue) 40%, transparent);
		}
	}
</style>
