<script lang="ts">
	import { tick, untrack } from 'svelte';
	import { goto } from '$app/navigation';
	import type { ProjectId, SpaceId } from '$lib/data/ids';
	import type { NoteType } from '$lib/data/notes/Note';
	import { settingsFromRows } from '$lib/data/settings/AppSettings';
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
	import { TaskParse, personTokenAtCursor, projectSlug, projectTokenAtCursor } from '$lib/logic/tasks/TaskLanguage';
	import Dialog from '$lib/ui/components/Dialog.svelte';
	import { grow } from '$lib/ui/components/grow';
	import Icon from '$lib/ui/components/Icon.svelte';
	import Wordmark from '$lib/ui/components/Wordmark.svelte';
	import { phone } from '$lib/ui/phone.svelte';
	import { wrapMarks } from '$lib/ui/components/wrapMarks';
	import { shell } from '$lib/ui/context';
	import { noteHref, type Scope } from '$lib/ui/navigation';
	import SpaceIcon from '$lib/ui/spaces/SpaceIcon.svelte';
	import { spaceStyle } from '$lib/ui/theme/palettes';
	import AddGuide from './AddGuide.svelte';

	type Mode = AddMode;
	/** [mode] null: Add opens as it was left (N, the Add button); a mode: in that one ("Add one" in Lists). */
	let { open, mode, scope, onclose }: { open: boolean; mode: Mode | null; scope: Scope; onclose: () => void } = $props();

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
	}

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
		});
	});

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
	let switched = $state.raw<{ mode: Mode; word: string; field: Field; at: number; text: string; title: string; url: string } | null>(null);
	/** A word given back: while it is there, it is a word, not a command. */
	let keptWord: { field: Field; at: number; word: string } | null = null;

	function switchKind(f: Field, w: ModeWord) {
		const before = { mode: current, word: w.word, field: f, at: w.cursor + w.word.length, text, title, url };
		// the field as it was before the space: the word back in its place
		const value = valueOf(f);
		before[f] = value.slice(0, w.cursor) + w.word + value.slice(w.cursor + w.word.length + 1);
		const to = firstField(w.mode, w.text);
		current = w.mode;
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
		({ text, title, url } = s);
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
		kind: 'space' | 'project' | 'person';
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
		return null;
	});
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
			oninput: (e: Event) => typed(f, e),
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
			const t = parse.toTask(space.id);
			if (!parse.projectToken) t.projectId = project?.id ?? null;
			const where = `Added to ${space.name}${project && !parse.projectToken ? ` · ${project.name}` : ''}`;
			const made = await app.tasks.add(t, parse.projectToken);
			const undo = async () => void (await app.tasks.deleteTree(made.id));
			text = '';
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
				title: current === 'bookmark' ? '' : kept.title,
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
		current === 'task' ? !!parse : current === 'bookmark' ? bookmarkUrl(url) != null : title.trim() !== '' || body.trim() !== ''
	);
</script>

<Dialog {open} label="Add" {onclose} width={780} full>
	<!-- svelte-ignore a11y_no_noninteractive_element_interactions (Ctrl Enter saves from any field) -->
	<form
		class="add"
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
			<label class="space">
				<span class="dot"></span><span class="space-name">{space?.name ?? ''}</span><Icon name="unfold" size={18} />
				<select aria-label="Space" value={space?.id} onchange={(e) => chooseSpace(e.currentTarget.value as SpaceId)}>
					{#each spaces as sp (sp.id)}<option value={sp.id}>{sp.name}</option>{/each}
				</select>
			</label>
			{#if projects.length > 0 || written}
				<label class="space project">
					<Icon name={project || written ? 'folder' : 'inbox'} size={18} /><span class="space-name">{written ?? project?.name ?? 'Inbox'}</span><Icon name="unfold" size={18} />
					<select aria-label="Project" value={project?.id ?? ''} onchange={(e) => (projectId = (e.currentTarget.value || null) as ProjectId | null)}>
						<option value="">Inbox</option>
						{#each projects as p (p.id)}<option value={p.id}>{p.name}</option>{/each}
					</select>
				</label>
			{/if}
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
			{/if}
		</div>

		<div class="body">
			{#if current === 'task'}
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
				{#if suggestions && caret?.field === 'text'}
					{@render suggestionRow(suggestions)}
				{:else}
					<div class="chips" aria-label="What Pallino reads">
						{#each parse?.chips ?? [] as c, i (i)}<span><Icon name="check" size={15} />{c}</span>{:else}<span class="help"
								>Dates, times, <b>!!!</b> priority, <b>#tags</b>, <b>&amp;project</b>, <b>@person</b>, <b>~1h</b> duration, <b>;tomorrow</b> reminder, <b>every monday</b> · <b>/</b>space,
								<b>nn</b> note</span
							>{/each}
						{#if parse && parse.chips.length > 0 && parse.who == null}<span class="soft" title="Nobody written: it is yours"><Icon name="person" size={15} />You</span>{/if}
					</div>
				{/if}
			{:else if current === 'bookmark'}
				<!-- svelte-ignore a11y_autofocus -->
				<input class="big" bind:this={urlField} bind:value={url} autofocus aria-label="Link" placeholder="https://…" inputmode="url" {...field('url')} onkeydown={commandKey} />
				<input class="line" bind:this={titleField} bind:value={title} aria-label="Title" placeholder="Title (the page's, if you leave it empty)" {...field('title')} onkeydown={commandKey} />
				{#if suggestions && caret?.field === 'title'}{@render suggestionRow(suggestions)}{/if}
				<textarea class="text" use:wrapMarks bind:value={body} rows="5" aria-label="Notes" placeholder="Your notes"></textarea>
			{:else}
				<!-- svelte-ignore a11y_autofocus -->
				<input
					class="big"
					bind:this={titleField}
					bind:value={title}
					autofocus
					aria-label="Title"
					placeholder={current === 'list' ? 'List title' : 'Title'}
					{...field('title')}
					onkeydown={commandKey}
				/>
				{#if suggestions && caret?.field === 'title'}{@render suggestionRow(suggestions)}{/if}
				<textarea
					class="text"
					use:wrapMarks
					bind:value={body}
					rows="9"
					aria-label={current === 'list' ? 'Items' : 'Text'}
					placeholder={current === 'list' ? 'One item per line' : 'Write in Markdown: # heading, - list, - [ ] to-do, **bold**, #tag, &project'}
				></textarea>
				{#if current === 'list'}
					<div class="list-style" role="radiogroup" aria-label="List style">
						{#each LIST_STYLES as st (st)}
							<button type="button" role="radio" aria-checked={listStyleChosen === st} onclick={() => (listStyleChosen = st)}
								><Icon name={LIST_STYLE_ICON[st]} size={16} />{LIST_STYLE_LABEL[st]}</button
							>
						{/each}
					</div>
				{/if}
			{/if}
		</div>

		<footer>
			{#if switched}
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
			{#if hasWords({ text, title, body, url })}<button type="button" class="ghost" onclick={clear}><Icon name="trash" size={18} />Clear</button>
			{:else if cleared}<button type="button" class="ghost" onclick={undoClear}><Icon name="undo" size={16} />Undo clear</button>{/if}
			{#if !phone.current}<button type="button" class="ghost" onclick={onclose}>Close</button>{/if}
			<button type="submit" class="primary" disabled={!canSave} aria-label={current === 'task' ? 'Add task' : 'Save'}>
				{#if phone.current}<Icon name="send" size={24} />{:else}{current === 'task' ? 'Add task' : 'Save'}{/if}
			</button>
		</footer>
	</form>
</Dialog>

<AddGuide open={guideOpen} {space} {spaces} onclose={() => (guideOpen = false)} />

{#snippet suggestionRow(list: Suggestions)}
	<div class="suggest" role="listbox" aria-label={list.kind === 'space' ? 'Spaces' : list.kind === 'project' ? 'Projects' : 'People'}>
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
				{#if item.space}<SpaceIcon space={item.space} size={16} />{:else}<Icon name={list.kind === 'project' ? 'folder' : 'person'} size={15} />{/if}{item.label}
			</button>
		{/each}
		<span class="keys"><span class="kbd">Tab</span>{list.kind === 'space' ? 'moves it there' : 'writes it'}</span>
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
	.space {
		position: relative;
		height: 42px;
		max-width: 168px;
		padding: 0 12px 0 16px;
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
	.space:focus-within {
		outline: 2px solid #fff;
		outline-offset: 1px;
	}
	.space-name {
		overflow: hidden;
		text-overflow: ellipsis;
		white-space: nowrap;
	}
	/* the whole pill opens the browser's own list */
	.space select {
		position: absolute;
		inset: 0;
		width: 100%;
		opacity: 0;
		cursor: pointer;
		font-size: 16px;
	}
	.space option {
		color: #1b1b21;
		background: #fff;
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
	/* a list's style, under its items: ticks, dots or numbers */
	.list-style {
		display: flex;
		gap: 6px;
		flex-wrap: wrap;
	}
	.list-style button {
		display: flex;
		align-items: center;
		gap: 6px;
		border: 1px solid var(--line);
		background: none;
		color: var(--muted);
		border-radius: 999px;
		padding: 4px 12px 4px 9px;
		font-size: 13px;
		font-weight: 500;
	}
	.list-style button[aria-checked='true'] {
		background: var(--tint);
		border-color: transparent;
		color: var(--ink);
	}
	.chips {
		display: flex;
		flex-wrap: wrap;
		gap: 6px;
		min-height: 28px;
	}
	.chips span {
		background: var(--tint);
		color: var(--ink);
		border-radius: 999px;
		padding: 4px 12px 4px 9px;
		font-size: 13px;
		font-weight: 500;
		display: flex;
		align-items: center;
		gap: 6px;
	}
	.chips .help {
		display: block;
		background: none;
		color: var(--faint);
		padding: 4px 0;
		font-weight: 400;
		line-height: 1.6;
	}
	/* who it is for when nobody is written: you, said softly */
	.chips .soft {
		background: none;
		box-shadow: inset 0 0 0 1px var(--line);
		color: var(--faint);
	}
	/* what can follow a / & or @, under the field; the one Tab takes is filled */
	.suggest {
		display: flex;
		flex-wrap: wrap;
		align-items: center;
		gap: 6px;
		min-height: 28px;
	}
	.suggest button {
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
	}
	/* a space is chosen in its own colour, its shape white on it */
	.suggest button[aria-selected='true'] {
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
	/* how to write here: beside the kinds */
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
	footer {
		display: flex;
		align-items: center;
		gap: 10px;
		padding: 12px 24px 22px;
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
	footer button {
		display: flex;
		align-items: center;
		justify-content: center;
		gap: 8px;
		height: 44px;
		padding: 0 20px;
		border-radius: 999px;
		border: 0;
		font-weight: 500;
		font-size: 15px;
	}
	.ghost {
		background: var(--chip);
	}
	.primary {
		background: var(--main);
		color: #fff;
	}
	.primary:disabled {
		opacity: 0.45;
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
			display: grid;
			grid-template: 'space modes' auto 'project project' auto / minmax(0, 1fr) auto;
			justify-items: start;
			padding: 0;
			background: none;
			gap: 8px;
		}
		.modes {
			grid-area: modes;
		}
		.project {
			grid-area: project;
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
		.body textarea {
			padding: 0;
			border-radius: 0;
			background: none;
			color: var(--on);
			caret-color: var(--on);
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
		.chips {
			margin-top: auto;
			gap: 8px;
		}
		.chips span {
			min-height: 34px;
			padding: 0 14px 0 11px;
			background: var(--fill);
			color: var(--on);
			font-size: 14px;
		}
		.chips .help {
			color: var(--on-faint);
			background: none;
			padding: 0;
			font-size: 14px;
		}
		.chips .help b {
			color: var(--on);
			font-weight: 500;
		}
		.chips .soft {
			background: none;
			box-shadow: inset 0 0 0 1.5px var(--fill);
			color: var(--on-faint);
		}
		.suggest {
			margin-top: auto;
			gap: 8px;
		}
		.suggest button {
			height: 36px;
			border: 0;
			background: var(--fill);
			color: var(--on);
		}
		.suggest button[aria-selected='true'] {
			background: var(--strong);
			color: var(--on-strong);
		}
		.suggest .keys {
			display: none;
		}
		footer {
			padding: 0;
			min-height: 60px;
		}
		.hint {
			visibility: hidden;
			flex: 1;
			margin: 0;
			order: 1;
		}
		.added {
			color: var(--on);
			font-size: 15px;
		}
		footer .ghost {
			background: var(--fill);
			color: var(--on);
		}
		footer .primary {
			order: 2;
			width: 56px;
			height: 56px;
			padding: 0;
			flex: none;
			background: var(--strong);
			color: var(--on-strong);
			box-shadow: 0 6px 18px rgba(0, 0, 0, 0.22);
		}
		footer .primary:disabled {
			opacity: 0.5;
			box-shadow: none;
		}
	}
</style>
