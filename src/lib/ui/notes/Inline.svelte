<script lang="ts">
	import type { Seg } from '$lib/logic/notes/markdownInline';
	import { inlineNodes } from './inline';

	/** The words of a line of a note, with their styles and links. */
	let { segs }: { segs: Seg[] } = $props();
	let host = $state<HTMLSpanElement>();
	$effect(() => host?.replaceChildren(...inlineNodes(segs)));
</script>

<span bind:this={host}></span>

<style>
	span :global(code) {
		font-family: var(--code-font);
		font-variant-ligatures: none;
		font-size: 0.9em;
	}
	span :global(a) {
		color: inherit;
		text-underline-offset: 2px;
	}
</style>
