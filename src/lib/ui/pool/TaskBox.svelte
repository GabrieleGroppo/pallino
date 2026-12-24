<script lang="ts">
	import type { Space } from '$lib/data/spaces/Space';
	import type { Task } from '$lib/data/tasks/Task';
	import { spaceShape } from '$lib/ui/theme/spaceShapes';

	/** The box to tick a task with, in the shape and colour of its space, so where it is can be told at a glance. */
	let { task, space, size = 22, ontoggle }: { task: Pick<Task, 'title' | 'done'>; space: Pick<Space, 'palette'>; size?: number; ontoggle: () => void } = $props();

	const shape = $derived(spaceShape(space.palette).solid);
</script>

<button
	type="button"
	class="box"
	class:done={task.done}
	draggable="false"
	aria-label={`${task.done ? 'Reopen' : 'Complete'} “${task.title}”`}
	onclick={(e) => {
		e.stopPropagation();
		ontoggle();
	}}
>
	<svg viewBox="-1 -1 26 26" width={size} height={size} aria-hidden="true">
		<path class="shape" d={shape} />
		<path class="tick" d="M7.6 12.4l3 3 5.8-6.4" />
	</svg>
</button>

<style>
	.box {
		position: relative;
		flex: none;
		display: grid;
		place-items: center;
		padding: 0;
		border: 0;
		background: none;
	}
	/* a finger's room around it */
	.box::after {
		content: '';
		position: absolute;
		inset: -11px;
		border-radius: 50%;
	}
	.shape {
		fill: var(--tint);
		stroke: var(--main);
		stroke-width: 1.7;
		stroke-linejoin: round;
		transition: fill 0.12s ease;
	}
	.tick {
		fill: none;
		stroke: transparent;
		stroke-width: 2.4;
		stroke-linecap: round;
		stroke-linejoin: round;
	}
	.box:hover .tick {
		stroke: var(--main);
	}
	.done .shape {
		fill: var(--main);
	}
	.done .tick,
	.done:hover .tick {
		stroke: #fff;
	}
	:global(:root[data-theme='dark']) .shape {
		stroke: color-mix(in srgb, var(--main) 72%, white);
	}
	:global(:root[data-theme='dark']) .box:not(.done):hover .tick {
		stroke: var(--ink);
	}
</style>
