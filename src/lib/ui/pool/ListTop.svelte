<script lang="ts">
	import type { Snippet } from 'svelte';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { shell } from '$lib/ui/context';
	import type { Section } from '$lib/ui/navigation';
	import { phone } from '$lib/ui/phone.svelte';
	import { crumbsOf } from '$lib/ui/shell/crumbs';
	import PathHeader from '$lib/ui/shell/PathHeader.svelte';
	import SpaceButton from '$lib/ui/shell/SpaceButton.svelte';

	/**
	 * What is over a list: where one is, with the search and, on a wide window, the [views] and Add; then the [chips] the
	 * list follows, with its filters at the end.
	 */
	let {
		section,
		said,
		views,
		chips,
		chipsLabel,
		filtering,
		onfilters
	}: { section: Section; said: string; views?: Snippet; chips: Snippet; chipsLabel: string; filtering: boolean; onfilters: () => void } = $props();
	const { vm, openAdd, openSearch } = shell();
	const adds = $derived(section === 'notes' ? 'New note' : 'New task');
</script>

<div class="top">
	<PathHeader crumbs={crumbsOf(section, vm.place, vm.pool)} {said}>
		{#snippet before()}
			{#if phone.current && vm.pool.spaces.length > 1}<SpaceButton {section} />{/if}
		{/snippet}
		{#snippet actions()}
			<button class="search" aria-label="Search" title="Search (/)" aria-keyshortcuts="/ Control+K" onclick={openSearch}><Icon name="search" size={20} /></button>
			{@render views?.()}
			{#if !phone.current}
				<button class="add" aria-label={adds} title={`${adds} (N)`} aria-keyshortcuts="N" onclick={() => openAdd()}><Icon name="plus" size={18} strokeWidth={2.4} /><span>Add</span></button>
			{/if}
		{/snippet}
	</PathHeader>
	<div class="tools">
		<div class="scroll-row" role="group" aria-label={chipsLabel}>{@render chips()}</div>
		<button class="pill filter" class:on={filtering} aria-label={`Filters: ${filtering ? 'on' : 'off'}`} title="Filters" onclick={onfilters}><Icon name="filters" size={17} /><span>Filters</span></button>
	</div>
</div>

<style>
	.top {
		container: top / inline-size;
		display: flex;
		flex-direction: column;
		gap: 14px;
		padding: 18px max(var(--workspace-gutter), calc((100% - var(--workspace-content)) / 2)) 0;
		flex: none;
	}
	.search {
		width: 40px;
		height: 40px;
		border: 0;
		border-radius: 50%;
		background: none;
		color: var(--text);
		display: grid;
		place-items: center;
		flex: none;
	}
	.search:hover {
		background: var(--chip);
	}
	.add {
		height: 38px;
		padding: 0 17px 0 13px;
		border: 0;
		border-radius: 999px;
		background: var(--accent);
		color: var(--on-accent);
		font-size: 14.5px;
		font-weight: 600;
		display: flex;
		align-items: center;
		gap: 7px;
		flex: none;
	}
	.add:hover {
		filter: brightness(1.12);
	}
	.tools {
		display: flex;
		align-items: center;
		gap: 8px;
	}
	.tools .scroll-row {
		flex: 1;
		min-width: 0;
		gap: 6px;
	}
	.filter.on {
		background: var(--accent);
		color: var(--on-accent);
	}
	@container top (max-width: 460px) {
		.filter {
			width: 40px;
			padding: 0;
			justify-content: center;
		}
		.filter span,
		.add span {
			display: none;
		}
		.add {
			width: 38px;
			padding: 0;
			justify-content: center;
		}
		/* the ways to divide the list are all in sight, beside the filters */
		.tools .scroll-row {
			gap: 5px;
		}
		.tools .scroll-row > :global(.pill) {
			padding-inline: 11px;
		}
	}
	@container top (max-width: 379px) {
		.tools .scroll-row {
			gap: 4px;
		}
		.tools .scroll-row > :global(.pill) {
			padding-inline: 9px;
			font-size: 13.5px;
		}
	}
	@media (max-width: 860px) {
		.top {
			gap: 10px;
			padding-top: calc(6px + var(--safe-top));
		}
		.search {
			width: 44px;
			height: 44px;
		}
	}
</style>
