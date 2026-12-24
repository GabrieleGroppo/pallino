<script lang="ts">
	import { goto } from '$app/navigation';
	import type { NoteHit } from '$lib/logic/search/Search';
	import { openIn, type PoolPlace } from '$lib/logic/pool/Pool';
	import type { Task } from '$lib/data/tasks/Task';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { shell } from '$lib/ui/context';
	import { noteHref, placeHref, type Section } from '$lib/ui/navigation';
	import SpaceIcon from '$lib/ui/spaces/SpaceIcon.svelte';
	import { spaceStyle } from '$lib/ui/theme/palettes';
	import TaskRow from '$lib/ui/tasks/TaskRow.svelte';
	import Marked from './Marked.svelte';

	/**
	 * What there is like the words on the line: places to open, tasks and notes, those of the page first. The arrows go
	 * through all of it.
	 */
	let { section, onopen }: { section: Section; onopen: (t: Task) => void } = $props();

	const { app, vm, line, tasks } = shell();
	const f = $derived(line.finding);
	const MOST = 60;
	let all = $state(false);
	let box = $state<HTMLDivElement>();
	// other words, another list: from its top
	$effect(() => {
		void f;
		all = false;
		box?.scrollTo(0, 0);
	});

	// the notes are looked through where their text is
	let notes = $state.raw<NoteHit[]>([]);
	const words = $derived(f.words.join(' '));
	const place = $derived(line.place);
	$effect(() => {
		const [asked, space] = [words, place.space];
		if (asked === '') {
			notes = [];
			return;
		}
		let gone = false;
		void app.notes.search(asked.split(' '), space, 20).then((hits) => {
			if (!gone) notes = hits;
		});
		return () => (gone = true);
	});

	const todo = $derived(f.tasks.filter((t) => !t.done).length);
	const said = $derived.by(() => {
		if (f.kind === 'here') return [todo > 0 ? `${todo} to do` : '', todo < f.tasks.length ? `${f.tasks.length - todo} done` : ''].filter(Boolean).join(', ');
		if (f.kind === 'elsewhere') return 'Not here, but elsewhere';
		if (f.kind === 'near') return 'Something like it is already here';
		return '';
	});
	const nothing = $derived(f.kind === 'nothing' && notes.length === 0 && f.tags.length === 0 && f.spaces.length === 0 && f.words.length > 0);

	function go(to: PoolPlace) {
		line.clear();
		void goto(placeHref(section, to));
	}

	function onkeydown(e: KeyboardEvent) {
		if (e.key !== 'ArrowDown' && e.key !== 'ArrowUp') return;
		const rows = [...box!.querySelectorAll<HTMLElement>('[data-go]')];
		const i = rows.indexOf((e.target as HTMLElement).closest<HTMLElement>('[data-go]')!);
		if (i < 0) return;
		e.preventDefault();
		e.stopPropagation();
		const to = i + (e.key === 'ArrowDown' ? 1 : -1);
		if (to < 0) document.querySelector<HTMLElement>('[data-line] textarea')?.focus();
		else rows[to]?.focus();
	}
</script>

{#snippet tasksFound()}
	{#if f.tasks.length > 0}
		<h2>{section === 'notes' ? 'Tasks: ' : ''}{said}</h2>
		<div role="list" aria-label="Tasks found">
			{#each all ? f.tasks : f.tasks.slice(0, MOST) as t (t.id)}
				{@const space = vm.pool.space(t.space)}
				{#if space}
					<TaskRow task={t} {space} today={vm.today} name={vm.pool.nameOf(t)} progress={vm.pool.progressOf(t.id)} words={f.words} found role="listitem" onopen={() => onopen(t)} ontoggle={() => void tasks.toggle(t)} />
				{/if}
			{/each}
		</div>
		{#if !all && f.tasks.length > MOST}<button class="all" onclick={() => (all = true)}>Show all {f.tasks.length}</button>{/if}
	{/if}
{/snippet}

{#snippet notesFound()}
	{#if notes.length > 0}
		<h2>{notes.length === 1 ? '1 note' : `${notes.length} notes`}</h2>
		<div role="list" aria-label="Notes found">
			{#each notes as n (n.id)}
				{@const space = vm.pool.space(n.space)}
				<div role="listitem">
					<a class="note" href={noteHref(n.id)} data-go style={space ? spaceStyle(space) : undefined}>
						{#if space}<SpaceIcon {space} size={14} />{/if}
						<span class="words">
							<span class="title"><Marked text={n.title} words={f.words} /></span>
							{#if n.snippet}<span class="snippet"><Marked text={n.snippet.text} words={f.words} /></span>{/if}
						</span>
						{#if n.archived}<span class="kept">Archive</span>{:else if n.type === 'template'}<span class="kept">Template</span>{/if}
					</a>
				</div>
			{/each}
		</div>
	{/if}
{/snippet}

<!-- svelte-ignore a11y_no_static_element_interactions -->
<div class="found" bind:this={box} data-found data-page-scroll {onkeydown}>
	{#each f.spaces as s (s.id)}
		<button class="place" data-go style={spaceStyle(s)} onclick={() => go({ space: s.id, tag: null })}>
			<SpaceIcon space={s} size={22} /><span>{s.name}</span><small>{vm.countIn('tasks', s.id)} to do</small><Icon name="chevronRight" size={18} />
		</button>
	{/each}
	{#each f.tags as t (t.key)}
		<button class="place" data-go onclick={() => go({ space: null, tag: t.key })}>
			<b aria-hidden="true">#</b><span>{t.slug}</span><small>{openIn(t, null)} to do</small><Icon name="chevronRight" size={18} />
		</button>
	{/each}
	{#if section === 'notes'}{@render notesFound()}{@render tasksFound()}{:else}{@render tasksFound()}{@render notesFound()}{/if}
	{#if nothing}<p class="nothing">Nothing like it yet</p>{/if}
</div>

<style>
	.found {
		flex: 1;
		min-height: 0;
		overflow-y: auto;
		padding: 12px max(var(--workspace-gutter), calc((100% - var(--workspace-content)) / 2)) 48px;
		scrollbar-width: thin;
	}
	h2,
	.nothing {
		margin: 0;
		padding: 14px 10px 4px;
		font-size: 14px;
		font-weight: 500;
		color: var(--muted);
	}
	.place {
		width: 100%;
		min-height: 48px;
		margin-bottom: 6px;
		padding: 0 14px;
		border: 0;
		border-radius: 14px;
		background: var(--chip);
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
		background: var(--neutral-container);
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
	.kept {
		margin-top: 13px;
		font-size: 12.5px;
		color: var(--faint);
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
			padding-block: 8px 96px;
			scrollbar-width: none;
		}
		.place {
			min-height: 54px;
		}
	}
</style>
