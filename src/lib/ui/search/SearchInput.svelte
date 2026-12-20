<script lang="ts">
	import { goto } from '$app/navigation';
	import type { Task } from '$lib/data/tasks/Task';
	import { whenLabel } from '$lib/logic/dates';
	import { readSearch, searchResults, searchTasks, searchesNotes, type NoteHit, type SearchResults, type SearchType } from '$lib/logic/search/Search';
	import { snippetPieces } from '$lib/logic/search/snippet';
	import SpaceIcon from '$lib/ui/spaces/SpaceIcon.svelte';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { shell } from '$lib/ui/context';
	import { noteHref, taskHref } from '$lib/ui/navigation';
	import { paletteOf } from '$lib/ui/theme/palettes';
	import { onDestroy, onMount } from 'svelte';

	let { query = $bindable(), onclose }: { query: string; onclose: () => void } = $props();
	const { app, vm } = shell();

	/** How long after the last key the search runs: typing never waits for it. */
	const WAIT_MS = 100;
	/** The results shown of each kind. */
	const SHOWN = 40;

	let field: HTMLInputElement;
	onMount(() => {
		field.focus({ preventScroll: true });
		field.select();
	});
	// the last three searches, as on the phone (the setting recentSearches, in the backups too)
	let recent = $state.raw<string[]>([]);
	const stopValues = app.settings.observeValues().subscribe((v) => {
		try {
			const list = JSON.parse(v.recentSearches ?? '[]');
			recent = Array.isArray(list) ? list.filter((x): x is string => typeof x === 'string').slice(0, 3) : [];
		} catch {
			recent = [];
		}
	});
	onDestroy(stopValues);

	/** [q] at the top of the recent searches, once, three at most. */
	function remember(q: string) {
		const cleaned = q.trim();
		if (cleaned === '') return;
		const next = [cleaned, ...recent.filter((r) => r.toLowerCase() !== cleaned.toLowerCase())].slice(0, 3);
		if (JSON.stringify(next) !== JSON.stringify(recent)) void app.settings.setValues({ recentSearches: JSON.stringify(next) });
	}
	$effect(() => {
		const q = query;
		if (!q.trim()) return;
		const pause = setTimeout(() => remember(q), 1500);
		return () => clearTimeout(pause);
	});

	let tasks = $state.raw<Task[]>([]);
	onDestroy(app.tasks.observeTasks().subscribe((v) => (tasks = v)));
	let suggestions: HTMLDivElement;
	let results = $state.raw<SearchResults | null>(null);
	let active = $state(0);
	const spaces = $derived(vm.uiState.spaces.map((r) => r.space));
	const spaceChoice = $derived(spaces.length > 1 && spaces.some((sp) => sp.id === vm.searchSpace) ? vm.searchSpace : null);

	// Enter can start the pending lookup immediately. Ignore old worker replies after typing or changing mode.
	let lookup: (() => Promise<void>) | undefined;
	let first = true;
	$effect(() => {
		const q = readSearch(query, vm.searchType, spaceChoice, spaces, app.clock.today());
		const all = tasks;
		let pending: Promise<void> | undefined;
		async function run() {
			const notes: NoteHit[] = searchesNotes(q) ? await app.notes.search(q.words, q.space, SHOWN) : [];
			if (lookup === start) {
				results = searchResults(q, searchTasks(q, all).slice(0, SHOWN), notes);
				active = 0;
				suggestions.scrollTop = 0;
			}
		}
		const start = () => pending ??= run();
		lookup = start;
		const timer = setTimeout(start, first ? 0 : WAIT_MS);
		first = false;
		return () => {
			clearTimeout(timer);
			lookup = undefined;
		};
	});

	type Hit = { kind: 'task'; task: Task } | { kind: 'note'; note: NoteHit };
	const hits = $derived.by<Hit[]>(() => {
		if (!results) return [];
		const out: Hit[] = [];
		if (results.showTasks) for (const t of results.taskMatches) out.push({ kind: 'task', task: t });
		if (results.showNotes) for (const n of results.noteMatches) out.push({ kind: 'note', note: n });
		return out;
	});

	/** Enter: the result chosen among the answers to what is written now, even typed a moment ago. */
	async function enter() {
		const current = lookup;
		await current?.();
		if (current && current === lookup) go(hits[active]);
	}

	function go(hit: Hit | undefined) {
		if (!hit) return;
		remember(query);
		onclose();
		if (hit.kind === 'task') void goto(taskHref({ space: null, project: null }, hit.task.id));
		else void goto(noteHref(hit.note.id));
	}

	const spaceOf = (id: string) => spaces.find((s) => s.id === id);
	function keydown(e: KeyboardEvent) {
		if (e.isComposing) return;
		if (e.key === 'Enter') {
			e.preventDefault();
			void enter();
		} else if (hits.length && (e.key === 'ArrowDown' || e.key === 'ArrowUp')) {
			e.preventDefault();
			active = (active + (e.key === 'ArrowDown' ? 1 : -1) + hits.length) % hits.length;
			document.getElementById('hit-' + active)?.scrollIntoView({ block: 'nearest' });
		}
	}
</script>

<!-- Shift+Tab reaches the filters from the input. Tab switches to folders. -->
<div class="suggestions" bind:this={suggestions}>
	<div class="types" role="radiogroup" aria-label="Search in">
		{#each [['all', 'Everything'], ['tasks', 'Tasks'], ['notes', 'Notes']] as [id, label] (id)}
			<button onmousedown={(e) => e.preventDefault()} role="radio" aria-checked={vm.searchType === id} onclick={() => (vm.searchType = id as SearchType)}>{label}</button>
		{/each}
	</div>
	{#if spaces.length > 1}
		<div class="types" role="radiogroup" aria-label="Space">
			<button onmousedown={(e) => e.preventDefault()} role="radio" aria-checked={spaceChoice == null} onclick={() => (vm.searchSpace = null)}>Every space</button>
			{#each spaces as sp (sp.id)}
				<button onmousedown={(e) => e.preventDefault()} role="radio" aria-checked={spaceChoice === sp.id} onclick={() => (vm.searchSpace = sp.id)}
					><SpaceIcon space={sp} size={15} />{sp.name}</button
				>
			{/each}
		</div>
	{/if}
	{#if query.trim() === '' && recent.length > 0}
		<div class="recent" aria-label="Recent">
			<p class="hint">Recent</p>
			{#each recent as r (r)}
				<button class="again" onclick={() => { query = r; field.focus(); }}><Icon name="clock" size={16} />{r}</button>
			{/each}
		</div>
	{/if}
	{#if results?.query.interpretation}<p class="hint">{results.query.interpretation}</p>{/if}
	<ul id="search-results" class="hits" role="listbox" aria-label="Results">
		{#each hits as hit, i (hit.kind === 'task' ? hit.task.id : hit.note.id)}
			{@const sp = spaceOf(hit.kind === 'task' ? hit.task.space : hit.note.space)}
			<li id={'hit-' + i} role="option" aria-selected={i === active}>
				<button tabindex="-1" class:active={i === active} onclick={() => go(hit)} onmousemove={() => (active = i)}>
					<span class="mark" style:background={paletteOf(sp).container} style:color={paletteOf(sp).dark}>
						<Icon name={hit.kind === 'task' ? 'tasks' : 'notes'} size={16} />
					</span>
					<span class="what">
						<span class="title" class:done={hit.kind === 'task' && hit.task.done}>{hit.kind === 'task' ? hit.task.title : hit.note.title}</span>
						<span class="sub"
							>{sp?.name ?? ''}{hit.kind === 'task' && whenLabel(hit.task, app.clock.today()) ? ` · ${whenLabel(hit.task, app.clock.today())}` : ''}{hit.kind ===
								'note' && hit.note.archived
								? ' · archived'
								: ''}</span
						>
						{#if hit.kind === 'note' && hit.note.snippet}
							<span class="snippet"
								>{#each snippetPieces(hit.note.snippet) as p, pi (pi)}{#if p.marked}<mark>{p.text}</mark>{:else}{p.text}{/if}{/each}</span
							>
						{/if}
					</span>
				</button>
			</li>
		{/each}
	</ul>
	{#if results?.nothing}<p class="hint empty">Nothing found.</p>{/if}
</div>
<input bind:this={field} bind:value={query} aria-label="Search" role="combobox" aria-controls="search-results"
	aria-autocomplete="list" aria-expanded="true" aria-activedescendant={hits[active] ? 'hit-' + active : undefined}
	placeholder="Search tasks and notes" autocomplete="off" enterkeyhint="search" onkeydown={keydown} />

<style>
	input {
		flex: 1;
		height: 100%;
		padding: 0 10px;
		border: 0;
		outline: none;
		background: transparent;
		font-size: 14px;
		min-width: 0;
	}
	.types {
		display: flex;
		gap: 6px;
		flex-wrap: wrap;
		padding: 4px;
	}
	.types :global(.shape) { vertical-align: -2px; margin-right: 6px; }
	.recent {
		display: flex;
		flex-direction: column;
		gap: 2px;
	}
	.again {
		display: flex;
		align-items: center;
		gap: 10px;
		border: 0;
		background: none;
		text-align: left;
		padding: 8px 10px;
		border-radius: 12px;
		color: var(--text);
		font-size: 15px;
	}
	.again:hover {
		background: var(--chip);
	}
	.types button {
		border: 1px solid var(--line);
		background: var(--surface);
		border-radius: 999px;
		padding: 5px 10px;
		font-size: 13px;
		max-width: 100%;
		overflow: hidden;
		text-overflow: ellipsis;
		white-space: nowrap;
		font-weight: 500;
	}
	.types button[aria-checked='true'] {
		background: var(--accent);
		border-color: var(--accent);
		color: var(--on-accent);
	}
	.hint {
		margin: 8px;
		color: var(--faint);
		font-size: 14px;
	}
	.empty {
		padding: 24px;
		text-align: center;
	}
	.hits {
		list-style: none;
		margin: 0;
		padding: 0;
		margin-top: 5px;
	}
	.hits button {
		width: 100%;
		display: flex;
		align-items: center;
		gap: 12px;
		padding: 10px 12px;
		border: 0;
		border-radius: 7px;
		background: transparent;
		text-align: left;
	}
	.hits button.active {
		background: var(--chip);
	}
	.mark {
		width: 32px;
		height: 32px;
		border-radius: 10px;
		display: flex;
		align-items: center;
		justify-content: center;
		flex: none;
	}
	.what {
		display: flex;
		flex-direction: column;
		min-width: 0;
	}
	.title {
		font-size: 15px;
		font-weight: 500;
		overflow: hidden;
		text-overflow: ellipsis;
		white-space: nowrap;
	}
	.title.done {
		text-decoration: line-through;
		color: var(--faint);
	}
	.sub {
		font-size: 13px;
		color: var(--faint);
	}
	/* where a word was found in the note's text */
	.snippet {
		font-size: 13px;
		color: var(--muted);
		overflow: hidden;
		text-overflow: ellipsis;
		white-space: nowrap;
	}
	.snippet mark {
		background: color-mix(in srgb, var(--accent) 28%, transparent);
		color: inherit;
		border-radius: 3px;
	}
	@media (max-width: 860px) {
		input { font-size: 16px; }
		.types {
			flex-wrap: nowrap;
			overflow-x: auto;
			scrollbar-width: none;
		}
		.types button { flex: none; padding: 7px 10px; }
	}
</style>
