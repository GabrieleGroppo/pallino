<script lang="ts">
	import type { Space } from '$lib/data/spaces/Space';
	import Icon from '$lib/ui/components/Icon.svelte';
	import SpaceIcon from '$lib/ui/spaces/SpaceIcon.svelte';

	/**
	 * A folder in the colour --main, with [space]'s shape or an [icon] on it (ui/components/FolderGlyph.kt). As wide as
	 * --glyph, which who draws it sets.
	 */
	let { space, icon = '' }: { space?: Space; icon?: string } = $props();
</script>

<span class="folder" aria-hidden="true">
	<span class="face" class:marked={!!space}>
		{#if space}
			<SpaceIcon {space} size={20} />
		{:else if icon && icon !== 'folder'}
			<Icon name={icon} size={20} />
		{/if}
	</span>
</span>

<style>
	.folder {
		position: relative;
		flex: none;
		width: 1em;
		height: .72em;
		margin-top: .11em;
		font-size: var(--glyph, 46px);
		border-radius: .07em .09em .09em .09em;
		background: var(--main);
		box-shadow: 0 2px 3px #241d171a;
	}
	.folder::before, .folder::after {
		content: '';
		position: absolute;
		background: var(--main);
	}
	.folder::before {
		inset: -.11em 52% 80% 0;
		border-radius: .08em .12em 0 0;
		transform: skewX(26deg);
		transform-origin: left bottom;
		left: .055em;
	}
	.folder::after {
		inset: .095em .066em 20%;
		background: #fffdfa;
		border-radius: .045em;
		box-shadow: 0 -.044em color-mix(in srgb, var(--main) 30%, white);
		transition: transform .18s ease;
	}
	.face {
		position: absolute;
		z-index: 1;
		inset: .15em 0 0;
		display: grid;
		place-items: center;
		border-radius: .065em .065em .09em .09em;
		background: linear-gradient(color-mix(in srgb, var(--main) 48%, white), color-mix(in srgb, var(--main) 76%, white));
		box-shadow: inset 0 1px #ffffff42, 0 -1px 2px #241d1714;
		color: color-mix(in srgb, var(--main) 68%, #241d17);
		transform-origin: bottom;
		transition: transform .18s ease;
	}
	.face.marked {
		background: linear-gradient(color-mix(in srgb, var(--main) 22%, white), color-mix(in srgb, var(--main) 45%, white));
	}
	.face :global(.shape) { width: .44em; height: .44em; }
	.face :global(svg) { width: .39em; height: .39em; }
	@media (prefers-reduced-motion: no-preference) {
		:global(a:hover) > .folder .face { transform: perspective(4em) rotateX(-19deg); }
		:global(a:hover) > .folder::after { transform: translateY(-.05em); }
	}
</style>
