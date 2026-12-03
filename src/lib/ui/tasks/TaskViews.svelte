<script lang="ts">
	import Icon from '$lib/ui/components/Icon.svelte';
	import { setTaskView, shownView, taskViews, type TaskView } from './taskView.svelte';

	/** Tasks as a list, a board or a calendar (the day's timeline on a phone), in the header (V goes through them). */
	let { view }: { view: TaskView } = $props();
</script>

<div class="views" role="group" aria-label="Show tasks as">
	{#each taskViews() as v (v.value)}
		<button aria-pressed={shownView(view) === v.value} title={`As a ${v.label.toLowerCase()} (V)`} onclick={() => setTaskView(v.value)}><Icon name={v.icon} size={18} />{v.label}</button>
	{/each}
</div>

<style>
	.views {
		height: 36px;
		padding: 2px;
		border-radius: 999px;
		border: 1px solid var(--frame-outline);
		display: flex;
		gap: 2px;
	}
	.views button {
		height: 30px;
		padding: 0 13px 0 10px;
		border: 0;
		border-radius: 999px;
		background: transparent;
		color: var(--frame-title);
		font-size: 14px;
		font-weight: 500;
		display: flex;
		align-items: center;
		gap: 6px;
	}
	.views button:hover {
		background: var(--frame-hover);
	}
	.views button[aria-pressed='true'] {
		background: var(--frame-pill);
		color: var(--frame-on-pill);
		font-weight: 700;
	}
</style>
