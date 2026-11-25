<script lang="ts">
	import { untrack, type Snippet } from 'svelte';
	import { diagramFits, diagramKind } from '$lib/logic/notes/diagrams';
	import { sameLook, type DiagramLook } from '$lib/logic/notes/diagramTheme';
	import { drawDiagram, knownDiagram, lookOf, watchLook, type DiagramResult } from './diagrams';
	import DiagramViewer from './DiagramViewer.svelte';

	/**
	 * A diagram of a note (NoteDiagrams.kt): in the preview in the middle of the page, at its own size or narrower to fit,
	 * a click opening it on the whole screen; on a [card] a thumbnail. While it is drawn, or when it can't be, its code
	 * shows as it is written ([children]), in the preview with what went wrong under it.
	 */
	let { source, card = false, children }: { source: string; card?: boolean; children: Snippet } = $props();

	let node = $state<HTMLElement>();
	let look = $state.raw<DiagramLook | null>(null);
	let drawn = $state.raw<DiagramResult | null>(null);
	let open = $state(false);

	$effect(() => {
		const el = node;
		if (!el) return;
		const read = () => {
			const now = lookOf(el);
			if (!sameLook(now, look)) look = now;
		};
		untrack(read);
		return watchLook(el, read);
	});

	// a text or colours that change keep the picture before until the new one is drawn: nothing jumps
	$effect(() => {
		const text = source;
		const colours = look;
		if (!colours) return;
		const known = diagramFits(text) ? knownDiagram(text, colours) : null;
		if (known || !diagramFits(text)) {
			drawn = known;
			return;
		}
		const gone = new AbortController();
		void drawDiagram(text, colours, gone.signal).then((d) => {
			if (!gone.signal.aborted) drawn = d;
		});
		return () => gone.abort();
	});

	const what = $derived(`Diagram: ${diagramKind(source)}`);
</script>

<div class="diagram" class:card bind:this={node} data-diagram={drawn?.kind ?? 'code'}>
	{#if drawn?.kind === 'drawn'}
		{#if card}
			<img src={drawn.src} alt={what} width={drawn.width} height={drawn.height} />
		{:else}
			<button title="Open the diagram" onclick={() => (open = true)}><img src={drawn.src} alt={what} width={drawn.width} height={drawn.height} /></button>
			{#if open && look}<DiagramViewer picture={drawn} {what} background={look.paper} ink={look.ink} onclose={() => (open = false)} />{/if}
		{/if}
	{:else}
		{@render children()}
		{#if drawn?.kind === 'failed' && !card}<p class="reason">{drawn.reason}</p>{/if}
	{/if}
</div>

<style>
	.diagram {
		display: flex;
		flex-direction: column;
		gap: 4px;
		min-width: 0;
	}
	button {
		display: block;
		max-width: 100%;
		margin: 4px auto;
		padding: 0;
		border: 0;
		border-radius: 6px;
		background: none;
		cursor: zoom-in;
	}
	img {
		display: block;
		max-width: 100%;
		width: auto;
		height: auto;
	}
	/* the thumbnail, as tall as a picture's band at most (NoteViews.kt) */
	.card img {
		max-height: 140px;
		align-self: flex-start;
	}
	.reason {
		margin: 0;
		padding: 0 4px;
		font-size: 12px;
		line-height: 16px;
		opacity: 0.75;
	}
</style>
