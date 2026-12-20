<script lang="ts">
	import type { NoteWriting } from './NoteWriting.svelte';

	/** The choices after "@" in a note being written: the dates and the templates, over the bar. */
	let { writing }: { writing: NoteWriting } = $props();
</script>

{#if writing.shortcuts}
	<div class="shortcuts" role="toolbar" aria-label="Shortcuts">
		{#each writing.shortcuts.choices as c (c.label)}
			<!-- the editor keeps the focus: a click doesn't take it -->
			<button type="button" onmousedown={(e) => e.preventDefault()} onclick={() => void writing.pick(c)}>{c.label}</button>
		{/each}
	</div>
{/if}

<style>
	.shortcuts {
		justify-self: center;
		align-self: center;
		max-width: 100%;
		display: flex;
		gap: 6px;
		overflow-x: auto;
		padding: 6px;
		border-radius: 20px;
		background: var(--float);
		box-shadow: var(--shadow-float);
		scrollbar-width: thin;
	}
	button {
		flex: none;
		border: 0;
		border-radius: 16px;
		height: 32px;
		padding: 0 12px;
		background: rgba(255, 255, 255, 0.16);
		color: inherit;
		font: inherit;
		font-size: 14px;
		cursor: pointer;
	}
	button:hover {
		background: rgba(255, 255, 255, 0.26);
	}
	:global(:root[data-colour='low']) button {
		background: color-mix(in srgb, var(--neutral-container) 88%, var(--text));
	}
</style>
