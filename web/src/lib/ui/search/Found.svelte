<script lang="ts">
	import { goto } from '$app/navigation';
	import { putAway } from '$lib/data/notes/Note';
	import type { NoteHit } from '$lib/logic/search/Search';
	import { plainText } from '$lib/logic/notes/NoteLanguage';
	import { mentionOf } from '$lib/logic/pool/people';
	import { openIn, type PoolPlace } from '$lib/logic/pool/Pool';
	import { tagKey } from '$lib/logic/pool/PoolLine';
	import type { Task } from '$lib/data/tasks/Task';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { shell } from '$lib/ui/context';
	import { noteHref, placeHref, taskHref, type Section } from '$lib/ui/navigation';
	import Marked from '$lib/ui/pool/Marked.svelte';
	import SpaceIcon from '$lib/ui/spaces/SpaceIcon.svelte';
	import TaskRow from '$lib/ui/tasks/TaskRow.svelte';
	import { spaceStyle } from '$lib/ui/theme/palettes';

	/**
	 * What there is like the words looked for: places to open, tasks and notes, those of the page first, a few of each at
	 * once. The arrows go through all of it.
	 */
	let { section, onback }: { section: Section; /** Gives the cursor back to the words. */ onback: () => void } = $props();

	const { app, vm, search, tasks, notesList } = shell();
	const f = $derived(search.found);
	const FEW = 6;
	/** A piece of a note as it reads, without its marks (one can be cut in two). */
	const excerpt = (text: string) => plainText(text).replaceAll('**', '');
	const MOST_NOTES = 200;
	let allTasks = $state(false);
	let allNotes = $state(false);
	let box = $state<HTMLDivElement>();
	// other words, another list: from its top
	$effect(() => {
		void f;
		allTasks = allNotes = false;
		box?.scrollTo(0, 0);
	});

	// the notes are looked through where their text is; which project each is in, the list of the notes knows
	const list = notesList();
	const inProject = $derived.by(() => {
		const { tag } = search.place;
		const typed = search.project;
		if (tag == null && typed == null) return null;
		const of = (name: string) => (tag == null || tagKey(name) === tag) && (typed == null || tagKey(name).startsWith(typed));
		return new Set(list.all.filter((n) => n.project != null && of(n.project.name)).map((n) => n.note.id));
	});
	let hits = $state.raw<NoteHit[]>([]);
	const words = $derived(f.words.join(' '));
	const space = $derived(search.place.space);
	$effect(() => {
		const [asked, where] = [words, space];
		if (asked === '') {
			hits = [];
			return;
		}
		let gone = false;
		void app.notes.search(asked.split(' '), where, MOST_NOTES).then((found) => {
			if (!gone) hits = found;
		});
		return () => (gone = true);
	});
	type Found = Pick<NoteHit, 'id' | 'title' | 'space' | 'snippet'>;
	const notes = $derived.by((): Found[] => {
		if (search.tasksOnly) return [];
		if (words !== '') return inProject ? hits.filter((n) => inProject.has(n.id)) : hits;
		// a project alone: the notes its list has
		return search.project == null || !inProject ? [] : list.all.filter(({ note: n }) => !putAway(n) && inProject.has(n.id) && (space == null || n.space === space)).map(({ note }) => ({ ...note, snippet: null }));
	});

	const todo = $derived(f.tasks.filter((t) => !t.done).length);
	const tasksSaid = $derived.by(() => {
		if (f.kind === 'near') return 'Something like it';
		const count = [todo > 0 ? `${todo} to do` : '', todo < f.tasks.length ? `${f.tasks.length - todo} done` : ''].filter(Boolean).join(', ');
		return f.kind === 'elsewhere' ? `${count}, none of them here` : count;
	});
	const nothing = $derived(f.tasks.length === 0 && notes.length === 0 && search.projects.length === 0 && f.spaces.length === 0 && search.people.length === 0);

	const go = (to: PoolPlace) => void goto(placeHref(section, to));
	const openTask = (t: Task) => void goto(taskHref(vm.place, t.id));

	function onkeydown(e: KeyboardEvent) {
		if (e.key !== 'ArrowDown' && e.key !== 'ArrowUp') return;
		const rows = [...box!.querySelectorAll<HTMLElement>('[data-go]')];
		const i = rows.indexOf((e.target as HTMLElement).closest<HTMLElement>('[data-go]')!);
		if (i < 0) return;
		e.preventDefault();
		e.stopPropagation();
		const to = i + (e.key === 'ArrowDown' ? 1 : -1);
		if (to < 0) onback();
		else rows[to]?.focus();
	}
</script>

{#snippet tasksFound()}
	{#if f.tasks.length > 0}
		<h2>Tasks<small>{tasksSaid}</small></h2>
		<div role="list" aria-label="Tasks found">
			{#each allTasks ? f.tasks : f.tasks.slice(0, FEW) as t (t.id)}
				{@const space = vm.pool.space(t.space)}
				{#if space}
					<TaskRow task={t} {space} today={vm.today} now={vm.now} name={vm.pool.nameOf(t)} progress={vm.pool.progressOf(t.id)} words={f.words} found role="listitem" onopen={() => openTask(t)} ontoggle={() => void tasks.toggle(t)} />
				{/if}
			{/each}
		</div>
		{#if !allTasks && f.tasks.length > FEW}<button class="all" onclick={() => (allTasks = true)}>Show all {f.tasks.length}</button>{/if}
	{/if}
{/snippet}

{#snippet notesFound()}
	{#if notes.length > 0}
		<h2>Notes<small>{notes.length}{notes.length === MOST_NOTES ? ' or more' : ''}</small></h2>
		<div role="list" aria-label="Notes found">
			{#each allNotes ? notes : notes.slice(0, FEW) as n (n.id)}
				{@const space = vm.pool.space(n.space)}
				<div role="listitem">
					<a class="note" href={noteHref(n.id)} data-go style={space ? spaceStyle(space) : undefined}>
						{#if space}<SpaceIcon {space} size={16} />{/if}
						<span class="words">
							<span class="title"><Marked text={n.title} words={f.words} /></span>
							{#if n.snippet}<span class="snippet"><Marked text={excerpt(n.snippet.text)} words={f.words} /></span>{/if}
						</span>
					</a>
				</div>
			{/each}
		</div>
		{#if !allNotes && notes.length > FEW}<button class="all" onclick={() => (allNotes = true)}>Show all {notes.length}</button>{/if}
	{/if}
{/snippet}

<!-- svelte-ignore a11y_no_static_element_interactions -->
<div class="found" bind:this={box} data-found {onkeydown}>
	{#each search.people as name (name)}
		<button
			class="place"
			data-go
			onclick={() => {
				search.text = `@${mentionOf(name, search.people)}`;
				onback();
			}}><b aria-hidden="true">@</b><span>{name}</span></button
		>
	{/each}
	{#each f.spaces as s (s.id)}
		<button class="place" data-go style={spaceStyle(s)} onclick={() => go({ space: s.id, tag: null })}>
			<SpaceIcon space={s} size={20} /><span>{s.name}</span><small>{vm.countIn('tasks', s.id)} to do</small><Icon name="chevronRight" size={18} />
		</button>
	{/each}
	{#each search.projects as t (t.key)}
		<button class="place" data-go onclick={() => go({ space: null, tag: t.key })}>
			<b aria-hidden="true">#</b><span>{t.slug}</span><small>{openIn(t, null)} to do</small><Icon name="chevronRight" size={18} />
		</button>
	{/each}
	{#if section === 'notes'}{@render notesFound()}{@render tasksFound()}{:else}{@render tasksFound()}{@render notesFound()}{/if}
	{#if nothing}<p class="nothing">Nothing like it</p>{/if}
</div>

<style>
	.found {
		flex: 1;
		min-height: 0;
		overflow-y: auto;
		padding: 8px 12px 18px;
		border-top: 1px solid var(--line);
		scrollbar-width: thin;
	}
	h2 {
		margin: 0;
		padding: 12px 10px 4px;
		font-size: 14.5px;
		font-weight: 700;
		display: flex;
		align-items: baseline;
		gap: 9px;
	}
	h2 small {
		color: var(--muted);
		font-size: 13.5px;
		font-weight: 400;
	}
	.nothing {
		margin: 0;
		padding: 14px 10px;
		color: var(--muted);
	}
	.place {
		width: 100%;
		min-height: 44px;
		padding: 0 10px;
		border: 0;
		border-radius: 10px;
		background: none;
		display: flex;
		align-items: center;
		gap: 12px;
		font-size: 16px;
		font-weight: 500;
		text-align: left;
	}
	.place b {
		width: 22px;
		text-align: center;
		font-size: 20px;
		color: var(--muted);
	}
	.place span {
		flex: 1;
	}
	.place small {
		font-size: 13.5px;
		font-weight: 400;
	}
	.place small,
	.place > :global(.ico) {
		color: var(--muted);
	}
	.place:hover,
	.place:focus-visible {
		background: var(--chip);
		outline: none;
	}
	.note {
		display: flex;
		align-items: flex-start;
		gap: 14px;
		padding: 0 10px 0 13px;
		border-radius: 10px;
		text-decoration: none;
	}
	.note > :global(.shape) {
		margin-top: 15px;
	}
	.words {
		flex: 1;
		min-width: 0;
		padding: 10px 0 11px;
		border-bottom: 1px solid var(--line);
		display: flex;
		flex-direction: column;
	}
	.title {
		font-size: 15.5px;
		line-height: 23px;
		font-weight: 500;
		overflow-wrap: anywhere;
	}
	.snippet {
		font-size: 13.5px;
		line-height: 20px;
		color: var(--muted);
		overflow: hidden;
		text-overflow: ellipsis;
		white-space: nowrap;
	}
	.note:hover {
		background: var(--chip);
	}
	.note:focus-visible {
		outline: none;
		box-shadow: inset 0 0 0 1.5px var(--main);
	}
	.all {
		margin: 12px 10px;
		height: 36px;
		padding: 0 16px;
		border: 0;
		border-radius: 999px;
		background: var(--chip);
		font-weight: 500;
	}
	@media (max-width: 860px) {
		.found {
			padding: 6px 10px calc(24px + var(--safe-bottom)) 6px;
			border-top: 0;
			scrollbar-width: none;
		}
		.place {
			min-height: 54px;
		}
	}
</style>
