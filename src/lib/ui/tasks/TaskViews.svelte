<script lang="ts">
	import Icon from '$lib/ui/components/Icon.svelte';
	import { setTaskView, shownView, taskViews, type TaskView } from './taskView.svelte';

	let { view }: { view: TaskView } = $props();
</script>

<!-- one view alone (a phone with the board and the timeline off) has no tabs -->
{#if taskViews().length > 1}
	<div class="views" role="group" aria-label="Task view">
		{#each taskViews() as item (item.value)}
			<button class="view" aria-pressed={shownView(view) === item.value} onclick={() => setTaskView(item.value)}>
				<Icon name={item.icon} size={16} />{item.label}
			</button>
		{/each}
	</div>
{/if}

<style>
	.views {
		display: flex;
		gap: 13px;
		min-width: 0;
	}
	.view {
		display: flex;
		align-items: center;
		justify-content: center;
		gap: 6px;
		padding: 0 3px;
		min-height: 38px;
		border: 0;
		border-bottom: 2px solid transparent;
		background: transparent;
		color: var(--muted);
		font-size: 13px;
		white-space: nowrap;
	}
	.view:hover, .view[aria-pressed='true'] { color: var(--text); }
	.view[aria-pressed='true'] { border-bottom-color: var(--accent); font-weight: 650; }
	@media (max-width: 460px) {
		.views { gap: 10px; }
		.view { min-height: 42px; }
	}
</style>
