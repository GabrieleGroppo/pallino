<script lang="ts">
	/**
	 * Pallino's mascot, as the Android app draws it (res/drawable/pallino_thinking_head.xml and
	 * pallino_thinking_animated.xml): the head of the logo, without its background, and five pallini coming out of it in
	 * the colour around it (--main). It comes up when it is drawn; with reduced motion the pallini stand where the
	 * phone's still picture has them.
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
				<circle class="dot" cx="60" cy="60" r={d.r} />
			</g>
		</g>
	{/each}
	<path class="head" d="M32 68A28 28 0 0 0 88 68Z" />
	<circle class="eye" cx="50" cy="78" r="3.5" />
	<circle class="eye" cx="70" cy="78" r="3.5" />
	<circle class="mouth" cx="60" cy="88" r="3.2" />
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
	.mouth {
		fill: none;
		stroke: #3b2f25;
		stroke-width: 2.5;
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
