<script lang="ts">
	import { onMount } from 'svelte';
	import { goto } from '$app/navigation';
	import { page } from '$app/state';
	import { whenLabel } from '$lib/logic/dates';
	import type { SearchType } from '$lib/logic/search/Search';
	import { snippetPieces } from '$lib/logic/search/snippet';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { shell } from '$lib/ui/context';
	import { noteHref, taskHref, ALL } from '$lib/ui/navigation';
	import PathField from '$lib/ui/shell/PathField.svelte';
	import SpaceIcon from '$lib/ui/spaces/SpaceIcon.svelte';
	import { spaceStyle } from '$lib/ui/theme/palettes';
	import { useSearch, type Hit } from './useSearch.svelte';

	/**
	 * Search as a page of a phone (ui/search/SearchScreen.kt), one of the places of the path: the same field, with > in
	 * place of ~. Its words stay in the address, so that Back from a result finds them again.
	 */
	const { app, vm } = shell();
	let query = $state(page.url.searchParams.get('q') ?? '');
	let field: HTMLInputElement;
	let scroller: HTMLDivElement;

	const search = useSearch({
		query: () => query,
		onresults: () => (scroller.scrollTop = 0),
		onleave: () => goto(asked ? `/search?q=${encodeURIComponent(query.trim())}` : '/search', { replaceState: true, keepFocus: true, noScroll: true })
	});
	const { results, hits, recent, spaces, spaceChoice } = $derived(search);
	const taskHits = $derived(hits.filter((h) => h.kind === 'task'));
	const noteHits = $derived(hits.filter((h) => h.kind === 'note'));
	const asked = $derived(query.trim() !== '');

	onMount(() => {
		// come back to its answers, the keyboard would cover them
		if (query === '') field.focus({ preventScroll: true });
	});

	function open(e: MouseEvent, hit: Hit) {
		if (e.button !== 0 || e.ctrlKey || e.metaKey || e.shiftKey || e.altKey) return;
		e.preventDefault();
		void search.go(hit);
	}

	/** The words go; without any, Search does. */
	function clear() {
		if (query !== '') {
			query = '';
			field.focus({ preventScroll: true });
		} else if (history.length > 1) history.back();
		else void goto('/home');
	}
</script>

<svelte:head><title>Search · Pallino</title></svelte:head>

<h1 class="visually-hidden">Search</h1>
<PathField>
	<span class="prompt" aria-hidden="true">&gt;</span>
	<input
		bind:this={field}
		bind:value={query}
		type="text"
		aria-label="Search"
		placeholder="Search or ask…"
		autocomplete="off"
		autocapitalize="off"
		enterkeyhint="search"
		onkeydown={(e) => {
			if (e.isComposing) return;
			if (e.key === 'Enter') {
				e.preventDefault();
				// the answers are in sight with the keyboard down: which one to open is a tap
				field.blur();
			} else if (e.key === 'Escape') {
				e.preventDefault();
				clear();
			}
		}}
	/>
	<button class="clear" aria-label={query ? 'Clear search' : 'Close search'} onclick={clear}><Icon name="close" size={18} /></button>
</PathField>

<div class="page" bind:this={scroller}>
	<div class="chips scroll-row">
		<div role="radiogroup" aria-label="Search in">
			{#each [['all', 'All'], ['tasks', 'Tasks'], ['notes', 'Notes']] as const as [id, label] (id)}
				<button role="radio" aria-checked={vm.searchType === id} onclick={() => (vm.searchType = id as SearchType)}>{label}</button>
			{/each}
		</div>
		{#if spaces.length > 1}
			<span class="between" aria-hidden="true"></span>
			<div role="radiogroup" aria-label="Space">
				{#each spaces as sp (sp.id)}
					<!-- chosen again, it is every space -->
					<button role="radio" aria-checked={spaceChoice === sp.id} class="space" style={spaceStyle(sp)} onclick={() => (vm.searchSpace = spaceChoice === sp.id ? null : sp.id)}
						><SpaceIcon space={sp} size={15} />{sp.name}</button
					>
				{/each}
			</div>
		{/if}
	</div>

	{#if !asked && recent.length > 0}
		<section aria-label="Recent">
			<h2>Recent</h2>
			{#each recent as r (r)}
				<button class="again" onclick={() => (query = r)}><Icon name="history" size={18} /><span>{r}</span></button>
			{/each}
		</section>
	{/if}
	{#if results?.query.interpretation}<p class="hint"><Icon name="sparkle" size={16} />{results.query.interpretation}</p>{/if}
	{#if taskHits.length > 0}
		<section aria-label="Tasks">
			<h2>Tasks{#if asked}<span>{taskHits.length}</span>{/if}</h2>
			{#each taskHits as hit (hit.task.id)}
				{@const sp = search.spaceOf(hit.task.space)}
				{@const when = whenLabel(hit.task, app.clock.today())}
				<a class="hit" href={taskHref(ALL, hit.task.id)} style={spaceStyle(sp)} onclick={(e) => open(e, hit)}>
					<span class="circle" class:ticked={hit.task.done} aria-hidden="true">{#if hit.task.done}<Icon name="check" size={13} strokeWidth={3} />{/if}</span>
					<span class="what">
						<span class="title" class:done={hit.task.done}>{hit.task.title}</span>
						<small>{#if sp}<SpaceIcon space={sp} size={12} />{sp.name}{/if}{when ? ` · ${when}` : ''}</small>
					</span>
				</a>
			{/each}
		</section>
	{/if}
	{#if noteHits.length > 0}
		<section aria-label="Notes">
			<h2>Notes{#if asked}<span>{noteHits.length}</span>{/if}</h2>
			<div class="cards">
				{#each noteHits as hit (hit.note.id)}
					{@const sp = search.spaceOf(hit.note.space)}
					<a class="card" href={noteHref(hit.note.id)} style={spaceStyle(sp)} onclick={(e) => open(e, hit)}>
						<span class="title">{hit.note.title}</span>
						{#if hit.note.snippet}
							<span class="snippet">{#each snippetPieces(hit.note.snippet) as p, i (i)}{#if p.marked}<mark>{p.text}</mark>{:else}{p.text}{/if}{/each}</span>
						{/if}
						<small>{#if sp}<SpaceIcon space={sp} size={12} />{sp.name}{/if}{hit.note.type === 'template' ? ' · template' : ''}{hit.note.archived ? ' · archived' : ''}</small>
					</a>
				{/each}
			</div>
		</section>
	{/if}
	{#if asked && results?.nothing}<p class="nothing">Nothing found for “{query.trim()}”.</p>{/if}
</div>

<style>
	.prompt { flex: none; padding: 0 4px 0 6px; color: var(--field-quiet); font: 700 24px/1 var(--code-font); }
	input {
		flex: 1;
		min-width: 0;
		height: 100%;
		padding: 0 4px;
		border: 0;
		outline: none;
		background: none;
		color: var(--field-text);
		font-size: 18px;
	}
	.clear { flex: none; display: grid; place-items: center; width: 42px; height: 44px; margin-right: -4px; border: 0; border-radius: 10px; background: none; color: var(--field-quiet); }
	.page { flex: 1; min-height: 0; overflow-y: auto; padding: 12px var(--workspace-gutter) 28px; scrollbar-width: none; }
	.chips { align-items: center; margin: 0 calc(-1 * var(--workspace-gutter)); padding: 0 var(--workspace-gutter) 4px; }
	.chips > div { display: flex; gap: 8px; }
	.between { flex: none; width: 1px; height: 22px; background: var(--line); }
	.chips button {
		display: flex;
		align-items: center;
		gap: 7px;
		flex: none;
		height: 38px;
		padding: 0 14px;
		border: 1px solid var(--line);
		border-radius: 999px;
		background: none;
		color: var(--muted);
		font-size: 14px;
		font-weight: 500;
		white-space: nowrap;
	}
	.chips button[aria-checked='true'] { border-color: var(--accent); background: var(--accent); color: var(--on-accent); }
	.chips .space[aria-checked='true'] { border-color: color-mix(in srgb, var(--main) 45%, var(--tint)); background: var(--tint); color: var(--ink); font-weight: 650; }
	section { margin-top: 18px; }
	h2 { margin: 0 0 6px; font-size: 16px; font-weight: 700; }
	h2 span { margin-left: 8px; color: var(--muted); font-size: 13px; font-weight: 400; }
	.again { display: flex; align-items: center; gap: 14px; width: 100%; min-height: 48px; padding: 0 2px; border: 0; background: none; text-align: left; font-size: 15px; }
	.again :global(svg) { flex: none; color: var(--muted); }
	.again span { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
	.hint { display: flex; align-items: center; gap: 8px; margin: 16px 0 0; color: var(--muted); font-size: 14px; }
	.hint :global(svg) { flex: none; }
	.hit { display: flex; align-items: flex-start; gap: 13px; padding: 12px 2px; border-bottom: 1px solid var(--line); text-decoration: none; }
	.circle { flex: none; display: grid; place-items: center; width: 22px; height: 22px; border: 2px solid var(--main); border-radius: 50%; background: var(--tint); color: #fff; }
	.circle.ticked { background: var(--main); }
	.what { min-width: 0; display: grid; gap: 3px; }
	.title { overflow-wrap: anywhere; font-size: 15px; font-weight: 550; }
	.title.done { color: var(--faint); text-decoration: line-through; }
	small { color: var(--muted); font-size: 12.5px; }
	small :global(svg) { margin-right: 5px; vertical-align: -1px; }
	.cards { display: grid; gap: 8px; }
	.card { display: grid; gap: 4px; padding: 12px 14px; border: 1px solid var(--line); border-radius: 16px; background: var(--workspace-toolbar); text-decoration: none; }
	.card:active { background: var(--chip); }
	.card .title { font-weight: 680; }
	.snippet {
		display: -webkit-box;
		-webkit-box-orient: vertical;
		-webkit-line-clamp: 2;
		line-clamp: 2;
		overflow: hidden;
		overflow-wrap: anywhere;
		color: var(--muted);
		font-size: 13px;
	}
	mark { border-radius: 3px; background: color-mix(in srgb, var(--accent) 28%, transparent); color: inherit; }
	.nothing { margin: 0; padding: 48px 16px; color: var(--muted); font-size: 16px; text-align: center; overflow-wrap: anywhere; }
</style>
