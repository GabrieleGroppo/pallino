<script lang="ts">
	import type { TaskId } from '$lib/data/ids';
	import type { Task } from '$lib/data/tasks/Task';
	import Dialog from '$lib/ui/components/Dialog.svelte';
	import { phone } from '$lib/ui/phone.svelte';
	import TaskForm from './TaskForm.svelte';
	import type { TaskOpens } from './taskView.svelte';

	/**
	 * The task open: on a wide window at the side of the page ([beside]) or in the middle, over it, as its button chooses
	 * ([onplace]); what is under it stays where it is. On a phone, a sheet.
	 */
	let {
		task,
		beside,
		room,
		onplace,
		onclose,
		onopen
	}: { task: Task | null; beside: boolean; /** The side of the page is free. */ room: boolean; onplace: (at: TaskOpens) => void; onclose: () => void; onopen: (id: TaskId) => void } = $props();

	const place = $derived(phone.current ? undefined : { beside, onplace });
</script>

{#if phone.current || !beside}
	<Dialog open={task != null} label="Task" {onclose} radius={20} calm>
		{#if task}{#key task.id}<TaskForm {task} {place} {onclose} {onopen} />{/key}{/if}
	</Dialog>
{:else if task}
	<aside class="side" class:over={!room} aria-label="Task">
		{#key task.id}<TaskForm {task} {place} {onclose} {onopen} />{/key}
	</aside>
{/if}

<style>
	/* over the page's free side: the list doesn't make room for it, so it doesn't move */
	.side {
		position: absolute;
		z-index: 5;
		top: 12px;
		right: 12px;
		bottom: 12px;
		width: clamp(340px, calc((100% - 860px) / 2 - 24px), 420px);
		overflow-y: auto;
		border: 1px solid var(--line);
		border-radius: 20px;
		background: var(--elevated);
		scrollbar-width: thin;
	}
	/* with no free side it is over the list, but not over what is above it: the views, Add, Filters */
	.over {
		top: 118px;
		box-shadow: var(--shadow-float);
	}
</style>
