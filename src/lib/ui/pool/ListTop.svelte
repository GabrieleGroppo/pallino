<script lang="ts">
	import type { Snippet } from 'svelte';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { shell } from '$lib/ui/context';
	import type { Section } from '$lib/ui/navigation';
	import { crumbsOf } from '$lib/ui/shell/crumbs';
	import PathHeader from '$lib/ui/shell/PathHeader.svelte';
	import LineBar from './LineBar.svelte';

	/** What is over a list: where one is, the line, and the [chips] the list follows, with its filters at the end. */
	let {
		section,
		said,
		actions,
		chips,
		chipsLabel,
		tools,
		filtering,
		onfilters
	}: { section: Section; said: string; actions?: Snippet; chips: Snippet; chipsLabel: string; tools: boolean; filtering: boolean; onfilters: () => void } = $props();
	const { vm, line } = shell();
</script>

<div class="top">
	<PathHeader crumbs={crumbsOf(section, line.place, vm.pool)} {said} {actions} />
	<LineBar {section} />
	{#if tools}
		<div class="tools">
			<div class="scroll-row" role="group" aria-label={chipsLabel}>{@render chips()}</div>
			<button class="pill filter" class:on={filtering} aria-label={`Filters: ${filtering ? 'on' : 'off'}`} title="Filters" onclick={onfilters}><Icon name="filters" size={17} /><span>Filters</span></button>
		</div>
	{/if}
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
		.filter span {
			display: none;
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
	}
</style>
