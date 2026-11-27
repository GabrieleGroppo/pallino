<script lang="ts">
	import { onMount } from 'svelte';
	import type { NoteId } from '$lib/data/ids';
	import type { Space } from '$lib/data/spaces/Space';
	import { spaceStyle } from '$lib/ui/theme/palettes';
	import NotePane from './NotePane.svelte';
	import SideBySideDialog from './SideBySideDialog.svelte';

	/**
	 * A note over the list it was chosen in, on the computer: the quick view, with the list in sight around it through the
	 * frame's colour, or with [full] the whole page. It is the same note in both: what is being written goes on.
	 */
	let {
		id,
		space,
		full,
		startEditing = false,
		onfull,
		onclose
	}: {
		id: NoteId;
		space: Space | null;
		full: boolean;
		startEditing?: boolean;
		onfull: (full: boolean) => void;
		onclose: () => void;
	} = $props();

	let pickerOpen = $state(false);
	// the keyboard is in the note: the list under it can't be reached
	let el = $state<HTMLDivElement>();
	onMount(() => {
		if (!el?.contains(document.activeElement)) el?.focus({ preventScroll: true });
	});
</script>

<div class="over" class:full bind:this={el} tabindex="-1" role={full ? 'group' : 'dialog'} aria-label={full ? 'Note' : 'Quick view'}>
	<!-- beside the note and not around it: words selected in the note, the button let go out of it, don't close it -->
	{#if !full}<button class="scrim" tabindex="-1" aria-label="Back to the list" onclick={onclose}></button>{/if}
	<div class="area" style={spaceStyle(space)}>
		<NotePane
			{id}
			{startEditing}
			view={full ? 'full' : 'quick'}
			onview={(v) => onfull(v === 'full')}
			onback={onclose}
			onsideBySide={() => (pickerOpen = true)}
		/>
	</div>
</div>

<SideBySideDialog {id} open={pickerOpen} onclose={() => (pickerOpen = false)} />

<style>
	.over {
		position: absolute;
		inset: 0;
		/* under the sidebar's lists, that drop over the page */
		z-index: 4;
		display: flex;
		justify-content: center;
		padding: 24px clamp(20px, 5%, 96px);
		outline: none;
		--pane-shadow: 0 0 0 1px rgba(16, 16, 22, 0.06), 0 24px 64px rgba(16, 16, 22, 0.42);
	}
	/* where the note and the list are the same grey, or nearly: its edge */
	:global(:root[data-colour='low']) .over {
		--pane-shadow: 0 0 0 1px rgba(16, 16, 22, 0.08), 0 20px 56px rgba(16, 16, 22, 0.24);
	}
	:global(:root[data-theme='dark']) .over {
		--pane-shadow: 0 0 0 1px rgba(255, 255, 255, 0.12), 0 24px 64px rgba(0, 0, 0, 0.6);
	}
	/* the frame's colour: the list fades into it, and the sidebar stays as it is */
	.scrim {
		position: absolute;
		inset: 0;
		border: 0;
		padding: 0;
		background: color-mix(in srgb, var(--frame) 48%, transparent);
		cursor: default;
		animation: fade 0.16s ease-out;
	}
	.area {
		position: relative;
		flex: 1;
		min-width: 0;
		max-width: 840px;
		display: flex;
	}
	.over:not(.full) .area {
		animation: appear 0.16s ease-out;
	}
	.over.full {
		padding: 0;
		/* the frame's colour, or the gradient of all the spaces (app.css) */
		background: var(--frame-paint, var(--frame));
	}
	/* as a note on its own page (NoteScreen.svelte) */
	.full .area {
		max-width: none;
		margin: 12px 12px 12px 0;
		border-radius: var(--radius-page);
		/* the note's own grey (NotePane, data-quiet); in high colour with its space's colour for edge */
		background: var(--backdrop);
		overflow: hidden;
	}
	:global(:root:not([data-colour='low'])) .full .area {
		border: 3px solid var(--main);
	}
	@keyframes fade {
		from {
			opacity: 0;
		}
	}
	@keyframes appear {
		from {
			opacity: 0;
			transform: translateY(10px) scale(0.985);
		}
	}
</style>
