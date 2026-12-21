<script lang="ts">
	import { whenLabel } from '$lib/logic/dates';
	import type { SearchType } from '$lib/logic/search/Search';
	import { snippetPieces } from '$lib/logic/search/snippet';
	import SpaceIcon from '$lib/ui/spaces/SpaceIcon.svelte';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { shell } from '$lib/ui/context';
	import { paletteOf } from '$lib/ui/theme/palettes';
	import { onMount } from 'svelte';
	import { useSearch } from './useSearch.svelte';

	let { query = $bindable(), onclose }: { query: string; onclose: () => void } = $props();
	const { app, vm } = shell();

	let field: HTMLInputElement;
	onMount(() => {
		field.focus({ preventScroll: true });
		field.select();
	});
	let suggestions: HTMLDivElement;
	const search = useSearch({ query: () => query, onresults: () => (suggestions.scrollTop = 0), onleave: () => onclose() });
	const { results, hits, recent, spaces, spaceChoice, active } = $derived(search);
	const { go, spaceOf } = search;

	function keydown(e: KeyboardEvent) {
		if (e.isComposing) return;
		if (e.key === 'Enter') {
			e.preventDefault();
			void search.enter();
		} else if (hits.length && (e.key === 'ArrowDown' || e.key === 'ArrowUp')) {
			e.preventDefault();
			search.active = (active + (e.key === 'ArrowDown' ? 1 : -1) + hits.length) % hits.length;
			document.getElementById('hit-' + search.active)?.scrollIntoView({ block: 'nearest' });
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
				<button tabindex="-1" class:active={i === active} onclick={() => go(hit)} onmousemove={() => (search.active = i)}>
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
</style>
