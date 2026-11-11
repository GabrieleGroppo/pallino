<script lang="ts">
	import { goto } from '$app/navigation';
	import type { Note } from '$lib/data/notes/Note';
	import type { Task } from '$lib/data/tasks/Task';
	import { whenLabel } from '$lib/logic/dates';
	import { search, type SearchType } from '$lib/logic/search/Search';
	import Dialog from '$lib/ui/components/Dialog.svelte';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { shell } from '$lib/ui/context';
	import { noteHref, taskHref } from '$lib/ui/navigation';
	import { paletteOf } from '$lib/ui/theme/palettes';

	let { open, text, onclose }: { open: boolean; text: string; onclose: () => void } = $props();
	const { app, vm } = shell();

	let query = $state('');
	let type = $state<SearchType>('all');
	let tasks = $state.raw<Task[]>([]);
	let notes = $state.raw<Note[]>([]);
	let active = $state(0);

	$effect(() => {
		if (!open) return;
		query = text;
		active = 0;
		const a = app.tasks.observeTasks().subscribe((v) => (tasks = v));
		const b = app.notes.observeNotes().subscribe((v) => (notes = v));
		return () => {
			a();
			b();
		};
	});

	const spaces = $derived(vm.uiState.spaces.map((r) => r.space));
	const results = $derived(open ? search(query, type, null, tasks, notes, spaces, app.clock.today()) : null);
	type Hit = { kind: 'task'; task: Task } | { kind: 'note'; note: Note };
	const hits = $derived.by<Hit[]>(() => {
		if (!results) return [];
		const out: Hit[] = [];
		if (results.showTasks) for (const t of results.taskMatches.slice(0, 40)) out.push({ kind: 'task', task: t });
		if (results.showNotes) for (const n of results.noteMatches.slice(0, 40)) out.push({ kind: 'note', note: n });
		return out;
	});

	function go(hit: Hit | undefined) {
		if (!hit) return;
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
				placeholder="Search tasks and notes — “due this week”, “assigned to me”, a space…"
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
						go(hits[active]);
					}
				}}
			/>
		</div>
		<div class="types" role="radiogroup" aria-label="Search in">
			{#each [['all', 'Everything'], ['tasks', 'Tasks'], ['notes', 'Notes']] as [id, label] (id)}
				<button role="radio" aria-checked={type === id} onclick={() => (type = id as SearchType)}>{label}</button>
			{/each}
		</div>
		{#if results?.interpretation}<p class="hint">{results.interpretation}</p>{/if}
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
</style>
