<script lang="ts">
	import type { Snippet } from 'svelte';
	import Icon from '$lib/ui/components/Icon.svelte';
	import SpaceIcon from '$lib/ui/spaces/SpaceIcon.svelte';
	import type { Space } from '$lib/data/spaces/Space';
	import { spaceStyle } from '$lib/ui/theme/palettes';
	import type { Crumb } from './crumbs';

	/**
	 * Over a note, which takes a phone's whole screen (ui/notes/NotesScreen.kt): the way back, the folder it is in, and at
	 * the right what is done to it ([actions]).
	 */
	let { folder, space, label, title, onback, actions }: {
		folder: Crumb;
		space: Space | null;
		label: string;
		title: string;
		onback?: () => void;
		actions?: Snippet;
	} = $props();
	/** The archive and the templates' library are said beside the space, a project in its place. */
	const name = $derived(folder.kind === 'library' && space ? `${space.name} · ${folder.name}` : folder.name);
</script>

<header class="path-bar" style={space ? spaceStyle(space) : undefined}>
	{#if onback}<button class="back" aria-label="Back to notes" onclick={onback}><Icon name="back" size={21} /></button>{/if}
	<nav aria-label={label}>
		<a href={folder.href}>
			{#if space}<SpaceIcon {space} size={15} />{:else}<Icon name="notes" size={16} />{/if}
			<span>{name}</span>
		</a>
		<span class="visually-hidden" aria-current="location">{title}</span>
	</nav>
	<div class="actions">{@render actions?.()}</div>
</header>

<style>
	.path-bar {
		position: relative;
		z-index: 15;
		flex: none;
		display: flex;
		align-items: center;
		gap: 8px;
		min-width: 0;
		padding: calc(8px + var(--safe-top)) 14px 8px;
		background: var(--workspace-toolbar);
		color: var(--text);
		border-bottom: 1px solid var(--line);
	}
	.back, .actions :global(.round) {
		display: grid;
		place-items: center;
		flex: none;
		width: 42px;
		height: 42px;
		padding: 0;
		border: 0;
		border-radius: 50%;
		background: var(--chip);
		color: var(--text);
	}
	nav { min-width: 0; }
	a {
		display: flex;
		align-items: center;
		gap: 8px;
		min-width: 0;
		height: 38px;
		padding: 0 14px 0 12px;
		border-radius: 999px;
		background: var(--chip);
		color: var(--ink);
		font-size: 14px;
		font-weight: 600;
		text-decoration: none;
	}
	a :global(svg) { flex: none; }
	a span { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
	.actions { display: flex; align-items: center; gap: 8px; margin-left: auto; }
	.actions :global(.round.on) { background: var(--accent); color: var(--on-accent); }
</style>
