<script lang="ts">
	import type { Snippet } from 'svelte';
	import type { Space } from '$lib/data/spaces/Space';
	import { spaceStyle } from '$lib/ui/theme/palettes';

	/**
	 * The bar at the top of a phone's page (ui/workspace/WorkspaceBar.kt, PathFrame): one field as wide as it, in the
	 * colours of [space] or the page's own. A path starts it with its ~, Search with its >; only what is in it changes.
	 */
	let { bar = $bindable(), space = null, children }: { bar?: HTMLElement; space?: Space | null; children: Snippet } = $props();
</script>

<header bind:this={bar} class="path-bar" class:tinted={space} style={space ? spaceStyle(space) : undefined}>
	<div class="field">{@render children()}</div>
</header>

<style>
	.path-bar {
		--field: var(--chip);
		--field-line: var(--line);
		--field-text: var(--text);
		--field-quiet: var(--muted);
		position: relative;
		z-index: 15;
		flex: none;
		min-width: 0;
		padding: calc(8px + var(--safe-top)) 12px 8px;
		background: var(--workspace-toolbar);
		border-bottom: 1px solid var(--line);
	}
	.tinted {
		--field: var(--tint);
		--field-line: color-mix(in srgb, var(--main) 35%, var(--tint));
		--field-text: var(--ink);
		--field-quiet: color-mix(in srgb, var(--ink) 75%, var(--tint));
	}
	.field {
		position: relative;
		display: flex;
		align-items: center;
		height: 50px;
		padding: 0 8px;
		border: 1px solid var(--field-line);
		border-radius: 14px;
		background: var(--field);
		color: var(--field-text);
		transition: background-color .2s ease, border-color .2s ease;
	}
</style>
