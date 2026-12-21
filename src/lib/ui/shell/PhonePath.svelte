<script lang="ts">
	import Icon from '$lib/ui/components/Icon.svelte';
	import SpaceIcon from '$lib/ui/spaces/SpaceIcon.svelte';
	import type { Space } from '$lib/data/spaces/Space';
	import type { Crumb } from './crumbs';
	import PathField from './PathField.svelte';
	import PlaceTile from './PlaceTile.svelte';
	import { placeOf } from './places';

	/**
	 * Where a phone's page is (ui/workspace/WorkspaceBar.kt, PathBar): the path in a field as wide as the page, big, since
	 * it is the page's title too ([heading], unless the page has its own). Each folder before the last is a tap away; a tap
	 * on the page's own, or beside the path, goes to another by its name ([ongo]), Search among them. Nothing else takes room
	 * from it.
	 */
	let { bar = $bindable(), crumbs, space, label, heading, ongo }: { bar?: HTMLElement; crumbs: Crumb[]; space: Space | null; label: string; heading: boolean; ongo: () => void } = $props();

	const last = $derived(crumbs[crumbs.length - 1]);
	const before = $derived(crumbs.length > 1 ? crumbs.slice(0, -1) : []);

	let trail = $state<HTMLOListElement>();
	let width = $state(0);
	let fonts = $state(0);
	$effect(() => void document.fonts?.ready.then(() => fonts++));

	/*
	 * When the folders don't fit, the first ones make way, from the left, each with its icon in place of its name; the
	 * page's own keeps its name, shortened if there is still no room for all of it. Measured with every name whole.
	 */
	$effect(() => {
		void [crumbs, width, fonts];
		if (!trail) return;
		const items = [...trail.children].slice(1, -1) as HTMLElement[];
		for (const item of items) item.removeAttribute('data-small');
		trail.dataset.measuring = '';
		for (const item of items) {
			if (trail.scrollWidth <= trail.clientWidth) break;
			item.dataset.small = '';
		}
		delete trail.dataset.measuring;
	});
</script>

{#snippet mark(crumb: Crumb)}
	{#if crumb.kind === 'space' && crumb.space}<SpaceIcon space={crumb.space} size={18} />
	{:else if crumb.kind === 'folder'}<Icon name={crumb.icon ?? 'folder'} size={18} />
	{:else}
		{@const place = placeOf(crumb.name)}
		<span class="tile">{#if place}<PlaceTile {place} />{:else}<Icon name={crumb.icon ?? 'folder'} size={20} />{/if}</span>
	{/if}
{/snippet}

<PathField bind:bar {space}>
	<!-- the whole field, under the folders that lead somewhere -->
	<button class="go" aria-label="Go to folder" onclick={ongo}></button>
	<nav aria-label={label}>
		<ol bind:this={trail} bind:clientWidth={width}>
			{#each before as crumb, index (crumb.href)}
				<li>
					<a class="segment {crumb.kind}" href={crumb.href} aria-label={index ? crumb.name : 'Home'}>
						{#if index}{@render mark(crumb)}<span class="name">{crumb.name}</span>{:else}~{/if}
					</a>
					<span class="slash" aria-hidden="true">/</span>
				</li>
			{/each}
			<li class="here">
				{#if last.kind === 'root'}
					<span class="segment root" aria-current="location">~</span><span class="slash" aria-hidden="true">/</span>
				{:else}
					<svelte:element this={heading ? 'h1' : 'span'} class="segment {last.kind}" aria-current="location">
						{@render mark(last)}<span class="name">{last.name}</span>
					</svelte:element>
				{/if}
			</li>
		</ol>
	</nav>
	{#if last.kind === 'root'}<span class="hint" aria-hidden="true">Go to folder…</span>{/if}
</PathField>

<style>
	.go {
		position: absolute;
		inset: 0;
		border: 0;
		border-radius: inherit;
		background: none;
	}
	.go:active { background: color-mix(in srgb, var(--field-text) 6%, transparent); }
	/* over the button, which is what a finger finds wherever there is no link */
	nav, .hint { position: relative; pointer-events: none; }
	nav { flex: 0 1 auto; min-width: 0; }
	ol {
		display: flex;
		align-items: center;
		margin: 0;
		padding: 0;
		list-style: none;
		overflow: hidden;
	}
	li { display: flex; align-items: center; flex: none; }
	.here { flex: 0 1 auto; min-width: 0; }
	ol:global([data-measuring]) .here { flex: none; }
	.slash { flex: none; padding: 0 1px; font-size: 20px; color: var(--field-quiet); opacity: .6; }
	.segment {
		display: flex;
		align-items: center;
		gap: 6px;
		min-width: 0;
		min-height: 44px;
		margin: 0;
		padding: 0 5px;
		border-radius: 8px;
		color: var(--field-quiet);
		font-size: 18px;
		font-weight: 500;
		line-height: 1.2;
		text-decoration: none;
	}
	a { pointer-events: auto; }
	a:active { background: color-mix(in srgb, var(--field-text) 8%, transparent); }
	.here .segment { color: var(--field-text); font-size: 20px; font-weight: 700; }
	.segment.place, .segment.library { font-family: var(--code-font); text-transform: lowercase; letter-spacing: -.02em; }
	.segment.root { font: 700 24px/1 var(--code-font); }
	.name { min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
	.segment :global(.shape), .segment :global(.ico) { flex: none; }
	/* a place has its icon only without its name */
	.tile { display: none; }
	li:global([data-small]) .tile { display: grid; }
	li:global([data-small]) .name { display: none; }
	.hint { flex: 1; padding-left: 4px; color: var(--field-quiet); font-size: 16px; white-space: nowrap; overflow: hidden; }
</style>
