<script lang="ts">
	import type { Space } from '$lib/data/spaces/Space';
	import { paletteOf } from '$lib/ui/theme/palettes';
	import { byHue, spaceShape } from '$lib/ui/theme/spaceShapes';

	/**
	 * A space's icon (SpaceIcon.kt): its shape in its colour, turned when it is the one shown ([on]). With [spaces] instead
	 * it is all of them: a dot that goes through their colours. [frame]: it is drawn on the frame, where in high colour the
	 * space's pale tint is what can be seen.
	 */
	let {
		space = null,
		spaces = [],
		on = false,
		frame = false,
		size = 22
	}: {
		space?: Pick<Space, 'palette'> | null;
		spaces?: Pick<Space, 'palette'>[];
		on?: boolean;
		frame?: boolean;
		size?: number;
	} = $props();

	const colours = $derived(space ? [] : byHue([...new Set(spaces.map((s) => paletteOf(s).main))]));
	// mixed as the eye does, where the browser can: a plain gradient goes through grey
	const dot = $derived.by(() => {
		if (colours.length === 0) return 'background:var(--frame-faint)';
		if (colours.length === 1) return `background:${colours[0]}`;
		const stops = colours.join(',');
		return `background:linear-gradient(135deg,${stops});background:linear-gradient(135deg in oklab,${stops})`;
	});
</script>

{#if space}
	<svg class="shape" class:on class:frame viewBox="0 0 24 24" width={size} height={size} aria-hidden="true" style:--tone={paletteOf(space).main} style:--pale={paletteOf(space).container}>
		<path d={spaceShape(space.palette)} />
	</svg>
{:else}
	<span class="dot" aria-hidden="true" style={`width:${size}px;height:${size}px;${dot}`}></span>
{/if}

<style>
	.shape {
		flex: none;
		fill: var(--tone);
		transition:
			transform 0.32s cubic-bezier(0.3, 1.7, 0.5, 1),
			fill 0.2s ease;
	}
	.on {
		transform: rotate(30deg);
	}
	/* the space's pale tint on the charcoal (or on its own colour, on a phone), its colour on the grey of low colour */
	:global(:root:not([data-colour='low'])) .frame {
		fill: var(--pale);
	}
	:global(:root:not([data-colour='low'])) .frame.on {
		fill: var(--frame-title);
	}
	.dot {
		flex: none;
		display: block;
		border-radius: 50%;
	}
</style>
