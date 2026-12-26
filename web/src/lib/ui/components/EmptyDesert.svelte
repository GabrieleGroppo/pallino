<script lang="ts">
	/**
	 * A desert with nobody in it but Pallino, for a page with nothing to do: no words, its white thought is the sun, and
	 * a tumbleweed rolls in once and stops there. The Android app draws the same scene (ui/common/EmptyDesert.kt).
	 */
	/** Pallino's thoughts, as in the icon (docs/pallino-icon/svg/icon.svg), without the white one: x, y, radius, opacity. */
	const THOUGHTS = [
		[38.81, 55.73, 5.2, 1],
		[81.19, 55.73, 5.2, 1],
		[30.84, 44.22, 3.9, 0.85],
		[89.16, 44.22, 3.9, 0.85],
		[41.9, 26.35, 3.1, 0.7],
		[78.1, 26.35, 3.1, 0.7],
		[60, 16, 2.5, 0.55]
	];
	/** The tumbleweed's twigs, from its middle: x, y, radius. */
	const TWIGS = [
		[0, 0, 14],
		[3, -3, 9.6],
		[-4, 2, 9],
		[2, 5, 8],
		[-2, -5, 7]
	];
	const HEAD = 'M34.1 73H85.9Q88.5 73 88.38 75.6A28.5 28.5 0 0 1 31.62 75.6Q31.5 73 34.1 73Z';
	const id = $props.id();
</script>

<svg viewBox="0 36 320 130" role="img" aria-label="Nothing to do">
	<path class="far" d="M14 142Q62 112 112 132T214 124T306 142Z" />
	<path class="sand" d="M4 150Q4 141 40 139Q160 131 280 139Q316 141 316 150Q316 163 160 163T4 150Z" />
	<g class="cactus">
		<path stroke-width="13" d="M66 142V82" />
		<path stroke-width="8.5" d="M66 120H54Q48 120 48 114V103M66 110H78Q84 110 84 104V95" />
		<path stroke-width="8" d="M292 141V112" />
		<path stroke-width="5.5" d="M292 130H286Q282 130 282 126V121M292 126H298Q302 126 302 122V118" />
	</g>
	<g transform="translate(74 28) scale(1.18)">
		<circle cx="60" cy="40" r="10.5" fill="#edb973" />
		{#each THOUGHTS as [cx, cy, r, opacity], i (i)}<circle {cx} {cy} {r} {opacity} fill="#cbae8b" />{/each}
		<clipPath id="{id}-head"><path d={HEAD} /></clipPath>
		<g clip-path="url(#{id}-head)">
			<rect x="31" y="73" width="58" height="29" fill="#b5946f" />
			<circle cx="58" cy="69.4" r="28" fill="#cbae8b" />
			<rect x="31" y="73" width="58" height="1.73" fill="#dcc4a4" opacity="0.75" />
		</g>
		<!-- it looks at the tumbleweed -->
		{#each [52, 72] as x (x)}
			<ellipse cx={x} cy="80.9" rx="3.6" ry="4.2" fill="#3b2f25" />
			<circle cx={x + 1.3} cy="79.3" r="1.25" fill="#fff" />
		{/each}
		<ellipse cx="60" cy="92.5" rx="2.9" ry="3.5" fill="#3b2f25" />
		{#each [42.8, 77.2] as x (x)}<ellipse cx={x} cy="89.4" rx="3.4" ry="2.3" fill="#e8927c" opacity="0.55" />{/each}
	</g>
	<path class="wind" d="M238 127H250M241 136H258" />
	<g transform="translate(216 133)">
		<g class="roll">
			<g class="weed">{#each TWIGS as [cx, cy, r], i (i)}<circle {cx} {cy} {r} />{/each}</g>
		</g>
	</g>
</svg>

<style>
	svg {
		display: block;
		width: min(360px, 100%);
		margin: clamp(40px, 14vh, 130px) auto 40px;
		fill: none;
		stroke-linecap: round;
		stroke-linejoin: round;
	}
	.far {
		fill: var(--chip);
	}
	.sand {
		fill: var(--neutral-container);
	}
	.cactus {
		stroke: #809a72;
	}
	.weed {
		stroke: #a88a66;
		stroke-width: 1.9;
	}
	.wind {
		stroke: #a88a66;
		stroke-width: 2;
		opacity: 0.55;
	}
	@media (prefers-reduced-motion: no-preference) {
		.roll {
			animation: roll 2.6s cubic-bezier(0, 0, 0.2, 1) backwards;
		}
		.weed {
			animation: turn 2.6s cubic-bezier(0, 0, 0.2, 1) backwards;
		}
		.wind {
			animation: rise 2.6s cubic-bezier(0, 0, 0.2, 1) backwards;
		}
	}
	@keyframes roll {
		from {
			transform: translateX(84px);
		}
	}
	@keyframes turn {
		from {
			transform: rotate(344deg);
		}
	}
	@keyframes rise {
		from {
			opacity: 0;
		}
	}
</style>
