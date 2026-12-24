<script lang="ts">
	import type { Snippet } from 'svelte';
	import PathHeader, { type Crumb } from './PathHeader.svelte';

	/** A page that isn't a list (Profile, the spaces, the trash): the path to it, and what it has, as wide as it is read. */
	let { title, crumbs, said = '', actions, children }: { title: string; crumbs: Crumb[]; said?: string; actions?: Snippet; children: Snippet } = $props();
</script>

<svelte:head><title>{title} · Pallino</title></svelte:head>

<div class="scroll" data-page-scroll>
	<div class="content">
		<PathHeader {crumbs} {said} {actions} />
		{@render children()}
	</div>
</div>

<style>
	.scroll {
		flex: 1;
		min-height: 0;
		overflow-y: auto;
		scrollbar-width: thin;
	}
	.content {
		max-width: calc(760px + var(--workspace-gutter) * 2);
		margin-inline: auto;
		padding: 18px var(--workspace-gutter) 56px;
		display: flex;
		flex-direction: column;
		gap: 22px;
	}
	@media (max-width: 860px) {
		.scroll {
			scrollbar-width: none;
		}
		.content {
			gap: 16px;
			padding-top: calc(6px + var(--safe-top));
			padding-bottom: 32px;
		}
	}
</style>
