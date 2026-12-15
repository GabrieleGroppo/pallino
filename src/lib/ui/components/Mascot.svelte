<script lang="ts">
	/**
	 * Pallino's mascot as in the icon Pop, as the Android app draws it since 0.25 (res/drawable/pallino_thinking_head.xml,
	 * ui/common/PallinoMascot.kt): the head of the icon, without its background (its shade, the light on its cut, its
	 * eyes looking up, a small round mouth and its blush), and five pallini coming out of it in the colour around it
	 * (--main). It comes up when it is drawn; with reduced motion the pallini stand where the phone's still picture has them.
	 */
	let { size = 96 }: { size?: number } = $props();

	/** Each pallino: its radius, where it flies to from the middle of the head, and when it starts (ms). */
	const DOTS = [
		{ r: 7, dx: -29, dy: -43, delay: 0 },
		{ r: 4, dx: -9, dy: -58, delay: 260 },
		{ r: 5, dx: 24, dy: -48, delay: 520 },
		{ r: 3, dx: -38, dy: -32, delay: 780 },
		{ r: 3.5, dx: 37, dy: -35, delay: 1040 }
	];
</script>

<svg class="mascot" viewBox="0 0 120 120" width={size} height={size} aria-hidden="true">
	{#each DOTS as d, i (i)}
		<g class="fly-x" style:--dx={`${d.dx}px`} style:--delay={`${d.delay}ms`}>
			<g class="fly-y" style:--dy={`${d.dy}px`}>
				<circle class="dot" cx="60" cy="68" r={d.r} />
			</g>
		</g>
	{/each}
	<path class="head" d="M34.1 73H85.9Q88.5 73 88.38 75.6A28.5 28.5 0 0 1 31.62 75.6Q31.5 73 34.1 73Z" />
	<path class="shade" d="M34.42 85.58 L34.89 86.48 L35.63 87.78 L36.16 88.62 L37.01 89.85 L37.61 90.64 L38.24 91.41 L39.24 92.52 L39.93 93.24 L41.02 94.26 L41.77 94.91 L42.55 95.53 L43.75 96.41 L44.58 96.97 L45.42 97.49 L46.29 97.98 L47.61 98.67 L48.97 99.28 L49.9 99.65 L50.83 99.99 L51.78 100.29 L52.74 100.56 L53.7 100.8 L55.17 101.09 L56.15 101.24 L57.14 101.36 L58.13 101.44 L59.62 101.5 L60.62 101.49 L62.11 101.42 L63.1 101.33 L64.08 101.21 L65.55 100.95 L66.53 100.74 L67.49 100.5 L68.92 100.07 L69.86 99.74 L70.79 99.38 L72.15 98.78 L73.04 98.34 L73.92 97.87 L74.78 97.37 L75.62 96.84 L76.85 95.99 L77.64 95.39 L78.79 94.43 L79.52 93.76 L80.24 93.07 L81.26 91.98 L81.91 91.23 L82.53 90.45 L83.41 89.25 L83.97 88.42 L84.49 87.58 L85.22 86.28 L85.67 85.39 L86.28 84.03 L86.65 83.1 L87.14 81.69 L87.43 80.74 L87.8 79.3 L88 78.32 L88.24 76.85 L88.37 75.69 L88.33 75.15 L88.18 74.63 L88.02 74.3 L87.82 74 L87.44 73.61 L86.99 73.3 L86.66 73.16 L86.13 73.03 L85.76 73 L85.6 74.03 L85.31 75.4 L84.96 76.75 L84.54 78.09 L84.23 78.97 L83.71 80.26 L83.12 81.53 L82.47 82.77 L82 83.58 L81.25 84.76 L80.45 85.91 L79.59 87.01 L78.98 87.72 L78.04 88.75 L77.04 89.73 L76 90.66 L75.27 91.25 L74.53 91.82 L73.78 92.36 L73 92.88 L71.81 93.61 L70.99 94.06 L70.16 94.49 L69.32 94.89 L68.46 95.26 L67.6 95.6 L66.72 95.92 L65.83 96.2 L64.93 96.46 L64.03 96.68 L63.12 96.88 L62.2 97.05 L61.28 97.18 L60.35 97.29 L59.42 97.37 L58.02 97.42 L57.09 97.42 L56.16 97.39 L55.23 97.33 L54.3 97.24 L52.91 97.05 L52 96.88 L51.09 96.68 L50.18 96.46 L49.28 96.2 L48.4 95.92 L47.08 95.43 L46.22 95.08 L45.37 94.69 L44.54 94.28 L43.71 93.84 L42.51 93.13 L41.72 92.63 L40.96 92.09 L40.21 91.54 L39.48 90.96 L38.77 90.36 L37.74 89.41 L37.08 88.75 L36.44 88.07 L35.83 87.37 L35.23 86.65 Z" />
	<path class="light" d="M88.22 74.73 L88.02 74.3 L87.82 74 L87.58 73.73 L87.3 73.5 L86.99 73.3 L86.49 73.1 L86.13 73.03 L85.77 73 L34.23 73 L33.7 73.05 L33.35 73.15 L33.02 73.3 L32.71 73.49 L32.43 73.72 L32.19 73.99 L31.98 74.29 L31.78 74.73 Z" />
	<ellipse class="eye" cx="50" cy="80.5" rx="3.6" ry="4.2" />
	<ellipse class="eye" cx="70" cy="80.5" rx="3.6" ry="4.2" />
	<circle class="glint" cx="51.3" cy="78.9" r="1.25" />
	<circle class="glint" cx="71.3" cy="78.9" r="1.25" />
	<ellipse class="mouth" cx="60" cy="92.5" rx="2.9" ry="3.5" />
	<ellipse class="blush" cx="42.8" cy="89.4" rx="3.4" ry="2.3" />
	<ellipse class="blush" cx="77.2" cy="89.4" rx="3.4" ry="2.3" />
</svg>

<style>
	.mascot {
		display: block;
		flex: none;
		overflow: visible;
		transform-origin: 50% 80%;
		animation: pop 0.6s cubic-bezier(0.34, 1.56, 0.64, 1) both;
	}
	.head {
		fill: #cbae8b;
	}
	.eye {
		fill: #3b2f25;
	}
	.shade {
		fill: #b5946f;
	}
	.light {
		fill: #dcc4a4;
		opacity: 0.75;
	}
	.glint {
		fill: #fff;
	}
	.mouth {
		fill: #3b2f25;
	}
	.blush {
		fill: #e8927c;
		opacity: 0.55;
	}
	.dot {
		fill: var(--main);
		opacity: 0.7;
	}
	/* still: halfway, as pallino_thinking_dots.xml */
	.fly-x {
		transform: translateX(calc(var(--dx) / 2));
	}
	.fly-y {
		transform: translateY(calc(var(--dy) / 2));
	}
	/* moving: 1.5 s each, across linearly, up slowing down, seen at once and gone by the end */
	@media (prefers-reduced-motion: no-preference) {
		.fly-x {
			animation: fly-x 1.5s var(--delay) linear infinite backwards;
		}
		.fly-y {
			animation: fly-y 1.5s var(--delay) cubic-bezier(0.25, 0.46, 0.45, 0.94) infinite backwards;
		}
		.dot {
			animation: fade 1.5s var(--delay) linear infinite backwards;
		}
	}
	@keyframes fly-x {
		from {
			transform: translateX(0);
		}
		to {
			transform: translateX(var(--dx));
		}
	}
	@keyframes fly-y {
		from {
			transform: translateY(0);
		}
		to {
			transform: translateY(var(--dy));
		}
	}
	@keyframes fade {
		0% {
			opacity: 0;
		}
		15% {
			opacity: 0.95;
		}
		100% {
			opacity: 0;
		}
	}
	@keyframes pop {
		from {
			transform: translateY(18px) scale(0.4);
			opacity: 0;
		}
		to {
			transform: none;
			opacity: 1;
		}
	}
	@media (prefers-reduced-motion: reduce) {
		.mascot {
			animation: none;
		}
	}
</style>
