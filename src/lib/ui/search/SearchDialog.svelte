<script lang="ts">
	import { goto } from '$app/navigation';
	import type { Task } from '$lib/data/tasks/Task';
	import { whenLabel } from '$lib/logic/dates';
	import { readSearch, searchResults, searchTasks, searchesNotes, type NoteHit, type SearchResults, type SearchType } from '$lib/logic/search/Search';
	import { snippetPieces } from '$lib/logic/search/snippet';
	import Dialog from '$lib/ui/components/Dialog.svelte';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { shell } from '$lib/ui/context';
	import { noteHref, taskHref } from '$lib/ui/navigation';
	import { phone } from '$lib/ui/phone.svelte';
	import { paletteOf } from '$lib/ui/theme/palettes';
	import { onDestroy } from 'svelte';
	import type { SpaceId } from '$lib/data/ids';

	let { open, text, onclose }: { open: boolean; text: string; onclose: () => void } = $props();
	const { app, vm } = shell();

	/** How long after the last key the search runs: typing never waits for it. */
	const WAIT_MS = 100;
	/** The results shown of each kind. */
	const SHOWN = 40;

	let query = $state('');
	let type = $state<SearchType>('all');
	let spaceChoice = $state<SpaceId | null>(null);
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
	// a search a moment after one stops typing counts, as one confirmed or left
	let pause: ReturnType<typeof setTimeout> | null = null;
	$effect(() => {
		const q = query;
		if (pause) clearTimeout(pause);
		if (open && q.trim()) pause = setTimeout(() => remember(q), 1500);
	});
	let tasks = $state.raw<Task[] | null>(null);
	let results = $state.raw<SearchResults | null>(null);
	let active = $state(0);

	$effect(() => {
		if (!open) return;
		query = text;
		active = 0;
		results = null;
		const stop = app.tasks.observeTasks().subscribe((v) => (tasks = v));
		return () => {
			stop();
			tasks = null;
		};
	});

	const spaces = $derived(vm.uiState.spaces.map((r) => r.space));

	// the search runs a moment after the last key (at once when the dialog opens): the notes are looked up where
	// their text is, in the database's worker; an answer that comes after a newer question is dropped
	let asked = 0;
	/** The question the results shown answer, and the last one asked, to run at once when Enter can't wait for it. */
	let answered = 0;
	let latest: (() => Promise<void>) | null = null;
	/** The words, kind and space the results shown are for: new ones start the choice at the first result again. */
	let answeredFor = '';
	let first = true;
	$effect(() => {
		if (!open) {
			first = true;
			return;
		}
		const q = readSearch(query, type, spaceChoice, spaces, app.clock.today());
		// the notes don't wait for the tasks to be read: the tasks join the results when they are
		const all = tasks ?? [];
		const id = ++asked;
		const question = JSON.stringify([query, type, spaceChoice]);
		const run = async () => {
			const notes: NoteHit[] = searchesNotes(q) ? await app.notes.search(q.words, q.space, SHOWN) : [];
			if (id === asked) {
				results = searchResults(q, searchTasks(q, all).slice(0, SHOWN), notes);
				answered = id;
				// the result chosen (by the arrows, or the mouse over the list) was one of the answers to other words
				if (question !== answeredFor) {
					answeredFor = question;
					active = 0;
				}
			}
		};
		latest = run;
		if (first) {
			first = false;
			void run();
			return;
		}
		const timer = setTimeout(() => void run(), WAIT_MS);
		return () => clearTimeout(timer);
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
		if (answered !== asked && latest) await latest();
		go(hits[Math.min(active, hits.length - 1)]);
	}

	function go(hit: Hit | undefined) {
		if (!hit) return;
		remember(query);
		onclose();
		if (hit.kind === 'task') void goto(taskHref({ space: null, project: null }, hit.task.id));
		else void goto(noteHref(hit.note.id));
	}

	const spaceOf = (id: string) => spaces.find((s) => s.id === id);
</script>

<Dialog {open} label="Search" {onclose} width={680}>
	<div class="search">
		<div class="field">
			<Icon name="search" />
			<!-- svelte-ignore a11y_autofocus -->
			<input
				bind:value={query}
				autofocus
				placeholder={phone.current ? 'Search tasks and notes' : 'Search tasks and notes — “due this week”, “assigned to me”, a space…'}
				aria-label="Search"
				oninput={() => (active = 0)}
				onkeydown={(e) => {
					if (e.key === 'ArrowDown') {
						e.preventDefault();
						active = Math.min(hits.length - 1, active + 1);
					} else if (e.key === 'ArrowUp') {
						e.preventDefault();
						active = Math.max(0, active - 1);
					} else if (e.key === 'Enter') {
						e.preventDefault();
						void enter();
					}
				}}
			/>
		</div>
		<div class="types" role="radiogroup" aria-label="Search in">
			{#each [['all', 'Everything'], ['tasks', 'Tasks'], ['notes', 'Notes']] as [id, label] (id)}
				<button role="radio" aria-checked={type === id} onclick={() => (type = id as SearchType)}>{label}</button>
			{/each}
		</div>
		{#if spaces.length > 1}
			<div class="types" role="radiogroup" aria-label="Space">
				<button role="radio" aria-checked={spaceChoice == null} onclick={() => (spaceChoice = null)}>Every space</button>
				{#each spaces as sp (sp.id)}
					<button role="radio" aria-checked={spaceChoice === sp.id} onclick={() => (spaceChoice = sp.id)}
						><span class="dot" style:background={paletteOf(sp).main}></span>{sp.name}</button
					>
				{/each}
			</div>
		{/if}
		{#if query.trim() === '' && recent.length > 0}
			<div class="recent" aria-label="Recent">
				<p class="hint">Recent</p>
				{#each recent as r (r)}
					<button class="again" onclick={() => (query = r)}><Icon name="clock" size={16} />{r}</button>
				{/each}
			</div>
		{/if}
		{#if results?.query.interpretation}<p class="hint">{results.query.interpretation}</p>{/if}
		<ul class="hits" role="listbox" aria-label="Results">
			{#each hits as hit, i (hit.kind === 'task' ? hit.task.id : hit.note.id)}
				{@const sp = spaceOf(hit.kind === 'task' ? hit.task.space : hit.note.space)}
				<li role="option" aria-selected={i === active}>
					<button class:active={i === active} onclick={() => go(hit)} onmouseenter={() => (active = i)}>
						<span class="mark" style:background={paletteOf(sp).container} style:color={paletteOf(sp).dark}>
							<Icon name={hit.kind === 'task' ? 'tasks' : hit.note.type === 'list' ? 'lists' : hit.note.type === 'bookmark' ? 'bookmark' : 'notes'} size={16} />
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
</Dialog>

<style>
	.search {
		padding: 18px;
		display: flex;
		flex-direction: column;
		gap: 10px;
	}
	.field {
		display: flex;
		align-items: center;
		gap: 12px;
		height: 54px;
		padding: 0 18px;
		border-radius: 18px;
		background: var(--chip);
		color: var(--muted);
	}
	.field input {
		flex: 1;
		border: 0;
		outline: none;
		background: transparent;
		font-size: 17px;
		min-width: 0;
	}
	.types {
		display: flex;
		gap: 6px;
		flex-wrap: wrap;
	}
	.dot {
		display: inline-block;
		width: 8px;
		height: 8px;
		border-radius: 50%;
		margin-right: 6px;
	}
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
		padding: 6px 14px;
		font-weight: 500;
	}
	.types button[aria-checked='true'] {
		background: var(--accent);
		border-color: var(--accent);
		color: var(--on-accent);
	}
	.hint {
		margin: 0;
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
		max-height: 55vh;
		overflow-y: auto;
	}
	.hits button {
		width: 100%;
		display: flex;
		align-items: center;
		gap: 12px;
		padding: 10px 12px;
		border: 0;
		border-radius: 14px;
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
		.search {
			padding: 2px 16px 0;
			height: 84dvh;
		}
		.field {
			height: 52px;
			border-radius: 26px;
			flex: none;
		}
		.types {
			flex: none;
			flex-wrap: nowrap;
			overflow-x: auto;
			scrollbar-width: none;
			margin: 0 -16px;
			padding: 0 16px;
		}
		.types button {
			flex: none;
			padding: 8px 16px;
		}
		.hits {
			flex: 1;
			min-height: 0;
			max-height: none;
			margin: 0 -4px;
			padding-bottom: 12px;
		}
		.mark {
			width: 38px;
			height: 38px;
			border-radius: 12px;
		}
		.title {
			font-size: 16px;
		}
	}
</style>
