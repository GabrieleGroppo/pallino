<script lang="ts">
	import { qrCode } from '$lib/logic/sharing/qrCode';

	/**
	 * [text] as a QR code (QrImage.kt), with the quiet zone of four modules readers need. Always black on white, in either
	 * theme: a reader looks for dark modules on a light ground.
	 */
	let { text, label, size = 220 }: { text: string; label: string; size?: number } = $props();

	const QUIET = 4;
	const qr = $derived(qrCode(text));
	const side = $derived(qr.size + 2 * QUIET);
	/** One rectangle for each run of dark modules in a row. */
	const path = $derived.by(() => {
		let d = '';
		for (let y = 0; y < qr.size; y++)
			for (let x = 0; x < qr.size; x++) {
				if (!qr.dark(x, y)) continue;
				const from = x;
				while (x + 1 < qr.size && qr.dark(x + 1, y)) x++;
				d += `M${from + QUIET} ${y + QUIET}h${x - from + 1}v1h-${x - from + 1}z`;
			}
		return d;
	});
</script>

<svg role="img" aria-label={label} viewBox={`0 0 ${side} ${side}`} width={size} height={size} shape-rendering="crispEdges">
	<rect width={side} height={side} fill="#fff" />
	<path d={path} fill="#000" />
</svg>

<style>
	svg {
		display: block;
		border-radius: 12px;
		max-width: 100%;
	}
</style>
