<script lang="ts">
	import { onDestroy } from 'svelte';
	import { pictureName } from '$lib/logic/notes/noteImages';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { notePictures, type PictureState } from './pictures';

	/**
	 * A picture of a note, as wide as the page, in the room its size keeps (known from the account, or 4:3 until it is)
	 * so that nothing moves when it comes; its caption under it (NotePictures.kt). One not in this browser yet is its
	 * room until it arrives from Pallino Cloud, asked again every half minute while the note is open.
	 */
	let { path, caption }: { path: string; caption: string } = $props();

	const pictures = notePictures();
	const file = $derived(pictureName(path));
	let shown = $state<PictureState>({ kind: 'waiting' });
	let ratio = $state(4 / 3);
	let retry: ReturnType<typeof setTimeout> | null = null;
	let gone = false;

	async function load(f: string) {
		if (!pictures) {
			shown = { kind: 'none' };
			return;
		}
		const size = await pictures.size(f);
		if (size && !gone) ratio = Math.min(4, Math.max(0.3, size.width / size.height));
		const s = await pictures.load(f);
		if (gone || f !== file) return;
		shown = s;
		if (s.kind === 'waiting') retry = setTimeout(() => void load(f), 30_000);
	}

	$effect(() => {
		const f = file;
		if (retry) clearTimeout(retry);
		void load(f);
	});
	onDestroy(() => {
		gone = true;
		if (retry) clearTimeout(retry);
	});
	const label = $derived(caption.trim() || 'Picture');
</script>

<figure class="picture">
	{#if shown.kind === 'here'}
		<a href={shown.url} target="_blank" rel="noopener" title="Open the picture"><img src={shown.url} alt={label} /></a>
	{:else}
		<div class="room" style:aspect-ratio={ratio} role="img" aria-label={shown.kind === 'waiting' ? `${label}, on its way` : `${label}, not on this computer`}>
			<Icon name="fill" size={28} />
			<span>{shown.kind === 'waiting' ? 'On its way from Pallino Cloud' : 'Not on this computer'}</span>
		</div>
	{/if}
	{#if caption.trim()}<figcaption>{caption}</figcaption>{/if}
</figure>

<style>
	.picture {
		margin: 4px 0;
		display: flex;
		flex-direction: column;
		gap: 6px;
	}
	img {
		display: block;
		width: 100%;
		height: auto;
		max-height: 80vh;
		object-fit: contain;
		border-radius: 12px;
		background: rgba(127, 127, 127, 0.08);
	}
	.room {
		width: 100%;
		max-height: 60vh;
		border-radius: 12px;
		background: rgba(127, 127, 127, 0.12);
		display: flex;
		flex-direction: column;
		align-items: center;
		justify-content: center;
		gap: 8px;
		font-size: 14px;
		opacity: 0.8;
	}
	figcaption {
		font-size: 0.8em;
		text-align: center;
		opacity: 0.85;
	}
</style>
