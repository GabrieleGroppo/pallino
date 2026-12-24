<script lang="ts">
	import { placeOf } from '$lib/logic/pool/folded';

	/** [text] with the [words] found in it standing out. */
	let { text, words }: { text: string; words: string[] } = $props();

	const parts = $derived.by(() => {
		const places = words
			.map((w) => placeOf(w, text))
			.filter((p) => p != null)
			.sort((a, b) => a[0] - b[0]);
		const out: { text: string; on: boolean }[] = [];
		let at = 0;
		for (const [start, end] of places) {
			if (start < at) continue;
			if (start > at) out.push({ text: text.slice(at, start), on: false });
			out.push({ text: text.slice(start, end), on: true });
			at = end;
		}
		if (at < text.length) out.push({ text: text.slice(at), on: false });
		return out;
	});
</script>

{#each parts as p, i (i)}{#if p.on}<mark>{p.text}</mark>{:else}{p.text}{/if}{/each}

<style>
	mark {
		background: rgba(242, 183, 5, 0.35);
		color: inherit;
		font-weight: 700;
		border-radius: 3px;
	}
</style>
