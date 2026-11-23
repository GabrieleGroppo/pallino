<script lang="ts">
	import { untrack } from 'svelte';
	import { goto } from '$app/navigation';
	import type { SpaceId } from '$lib/data/ids';
	import type { NoteType } from '$lib/data/notes/Note';
	import { settingsFromRows } from '$lib/data/settings/AppSettings';
	import { bookmarkUrl, writeBookmark } from '$lib/logic/notes/bookmarks';
	import { TaskParse } from '$lib/logic/tasks/TaskLanguage';
	import Dialog from '$lib/ui/components/Dialog.svelte';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { wrapMarks } from '$lib/ui/components/wrapMarks';
	import { shell } from '$lib/ui/context';
	import { noteHref, type Scope } from '$lib/ui/navigation';
	import { spaceStyle } from '$lib/ui/theme/palettes';

	type Mode = 'task' | 'note' | 'list' | 'bookmark';
	/** [mode] null: Add opens as it was left (N, the Add button); a mode: in that one ("Add one" in Lists). */
	let { open, mode, scope, onclose }: { open: boolean; mode: Mode | null; scope: Scope; onclose: () => void } = $props();

	const { app, vm, toast } = shell();
	const MODES: { id: Mode; label: string; icon: string }[] = [
		{ id: 'task', label: 'Task', icon: 'tasks' },
		{ id: 'note', label: 'Note', icon: 'notes' },
		{ id: 'list', label: 'List', icon: 'lists' },
		{ id: 'bookmark', label: 'Bookmark', icon: 'bookmark' }
	];

	let current = $state<Mode>('task');
	let spaceId = $state<SpaceId | null>(null);
	let text = $state('');
	let title = $state('');
	let body = $state('');
	let url = $state('');
	let places = $state<string[]>([]);
	let values = $state<Record<string, string>>({});

	$effect(() => app.places.observePlaces().subscribe((p) => (places = p.map((x) => x.name))));
	$effect(() => app.settings.observeValues().subscribe((v) => (values = v)));

	const spaces = $derived(vm.uiState.spaces.map((r) => r.space));
	const space = $derived(spaces.find((s) => s.id === spaceId) ?? spaces[0] ?? null);

	/*
	 * What is written stays until it is saved, as on the phone: closing Add (Esc, a click outside) or reloading the
	 * page keeps it, in its mode and space. Kept in this browser only (localStorage), a convenience: without it Add
	 * starts empty.
	 */
	const DRAFT_KEY = 'pallino.addDraft';
	interface Draft {
		mode: Mode;
		space: SpaceId | null;
		text: string;
		title: string;
		body: string;
		url: string;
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

	// a note on its way to the database: until it is there, the draft stays as it was (save)
	let saving = $state(false);

	// written as it changes; an empty form leaves nothing behind
	$effect(() => {
		const d: Draft = { mode: current, space: spaceId, text, title, body, url };
		if (!restored || saving) return;
		try {
			if (hasWords(d)) localStorage.setItem(DRAFT_KEY, JSON.stringify(d));
			else localStorage.removeItem(DRAFT_KEY);
		} catch {
			// private window, storage off: the draft lives as long as the page
		}
	});

	// each opening finds what was left, or starts in the space shown (or the one Add used last)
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
					spaceId = d.space;
				}
			}
			const draft = hasWords({ text, title, body, url });
			if (wanted) current = wanted;
			if (!draft || !spaces.some((s) => s.id === spaceId)) {
				const last = settingsFromRows(values).currentSpace;
				spaceId = scope.space ?? (spaces.some((s) => s.id === last) ? last : (spaces[0]?.id ?? null));
			}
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

	function cycleSpace() {
		if (spaces.length === 0) return;
		const i = spaces.findIndex((s) => s.id === space?.id);
		spaceId = spaces[(i + 1) % spaces.length].id;
	}

	async function save() {
		if (!space) return;
		void app.settings.update((s) => ({ ...s, currentSpace: space.id }));
		if (current === 'task') {
			if (!parse) return;
			const t = parse.toTask(space.id);
			if (!parse.projectToken && scope.project && scope.space === space.id) t.projectId = scope.project;
			const added = await app.tasks.add(t, parse.projectToken);
			toast(`Added to ${space.name}`, async () => void (await app.tasks.deleteTree(added.id)));
			text = '';
			return;
		}
		let noteBody = body;
		const type: NoteType = current === 'bookmark' ? 'bookmark' : current === 'list' ? 'list' : 'note';
		if (current === 'list') {
			// one item a line; one written further in is under the one above, as in the list's editor
			noteBody = body
				.split('\n')
				.filter((l) => l.trim() !== '')
				.map((l) => {
					const indent = /^[ \t]*/.exec(l)![0];
					const item = l.trim();
					return (indent === '' ? '' : '  ') + (/^[-*+] /.test(item) ? item : `- [ ] ${item}`);
				})
				.join('\n');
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
				projectId: scope.project && scope.space === space.id ? scope.project : null,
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

	const canSave = $derived(
		current === 'task' ? !!parse : current === 'bookmark' ? bookmarkUrl(url) != null : title.trim() !== '' || body.trim() !== ''
	);
</script>

<Dialog {open} label="Add" {onclose} width={640}>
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
			}
		}}
	>
		<div class="top">
			<div class="modes" role="radiogroup" aria-label="What to add">
				{#each MODES as m (m.id)}
					<button type="button" role="radio" aria-checked={current === m.id} onclick={() => (current = m.id)}>
						<Icon name={m.icon} size={18} />{m.label}
					</button>
				{/each}
			</div>
			<button type="button" class="space" onclick={cycleSpace} title="Change space">
				<span class="dot"></span>{space?.name ?? ''}<Icon name="chevronDown" size={16} />
			</button>
		</div>

		<div class="body">
			{#if current === 'task'}
				<!-- svelte-ignore a11y_autofocus -->
				<input
					class="big"
					bind:value={text}
					autofocus
					aria-label="Task"
					placeholder="Call the notary tomorrow at 5pm !!! #docs &paperwork"
					autocomplete="off"
				/>
				<div class="chips">
					{#each parse?.chips ?? [] as c, i (i)}<span>{c}</span>{:else}<span class="help"
							>Dates, times, <b>!!!</b> priority, <b>#tags</b>, <b>&amp;project</b>, <b>@person</b>, <b>~1h</b> duration, <b>;tomorrow</b> reminder, <b>every monday</b></span
						>{/each}
				</div>
			{:else if current === 'bookmark'}
				<!-- svelte-ignore a11y_autofocus -->
				<input class="big" bind:value={url} autofocus aria-label="Link" placeholder="https://…" inputmode="url" />
				<input class="line" bind:value={title} aria-label="Title" placeholder="Title (the page's, if you leave it empty)" />
				<textarea use:wrapMarks bind:value={body} rows="5" aria-label="Notes" placeholder="Your notes"></textarea>
			{:else}
				<!-- svelte-ignore a11y_autofocus -->
				<input class="big" bind:value={title} autofocus aria-label="Title" placeholder={current === 'list' ? 'List title' : 'Title'} />
				<textarea
					use:wrapMarks
					bind:value={body}
					rows="9"
					aria-label={current === 'list' ? 'Items' : 'Text'}
					placeholder={current === 'list' ? 'One item per line' : 'Write in Markdown: # heading, - list, - [ ] to-do, **bold**, #tag, &project'}
				></textarea>
			{/if}
		</div>

		<footer>
			<span class="hint">{current === 'task' ? 'Enter adds it' : 'Ctrl Enter saves'}</span>
			{#if hasWords({ text, title, body, url })}<button type="button" class="ghost" onclick={clear}>Clear</button>
			{:else if cleared}<button type="button" class="ghost" onclick={undoClear}><Icon name="undo" size={16} />Undo clear</button>{/if}
			<button type="button" class="ghost" onclick={onclose}>Close</button>
			<button type="submit" class="primary" disabled={!canSave}>{current === 'task' ? 'Add task' : 'Save'}</button>
		</footer>
	</form>
</Dialog>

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
	}
	.modes {
		display: flex;
		background: var(--pill);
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
		gap: 6px;
		font-weight: 500;
	}
	.modes button[aria-checked='true'] {
		background: #fff;
		color: var(--main);
	}
	.space {
		margin-left: auto;
		height: 42px;
		padding: 0 14px;
		border-radius: 999px;
		border: 0;
		background: var(--pill);
		color: #fff;
		display: flex;
		align-items: center;
		gap: 8px;
		font-weight: 500;
	}
	.dot {
		width: 8px;
		height: 8px;
		border-radius: 50%;
		background: #fff;
	}
	.body {
		padding: 20px 24px 8px;
		display: flex;
		flex-direction: column;
		gap: 12px;
	}
	input,
	textarea {
		border: 0;
		outline: none;
		background: var(--chip);
		border-radius: 16px;
		padding: 14px 16px;
		color: var(--text);
	}
	.big {
		font-size: 18px;
	}
	.line {
		font-size: 15px;
	}
	textarea {
		font-size: 15px;
		resize: vertical;
		line-height: 1.5;
	}
	input:focus,
	textarea:focus {
		box-shadow: inset 0 0 0 2px var(--main);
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
		padding: 4px 12px;
		font-size: 13px;
		font-weight: 500;
	}
	.chips .help {
		background: none;
		color: var(--faint);
		padding: 4px 0;
		font-weight: 400;
		line-height: 1.6;
	}
	footer {
		display: flex;
		align-items: center;
		gap: 10px;
		padding: 12px 24px 22px;
	}
	.hint {
		margin-right: auto;
		color: var(--faint);
		font-size: 13px;
	}
	footer button {
		display: flex;
		align-items: center;
		gap: 6px;
		height: 44px;
		padding: 0 22px;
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
</style>
