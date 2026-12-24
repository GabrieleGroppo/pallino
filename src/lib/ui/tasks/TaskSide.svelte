<script lang="ts">
	import type { TaskId } from '$lib/data/ids';
	import type { Task } from '$lib/data/tasks/Task';
	import Dialog from '$lib/ui/components/Dialog.svelte';
	import { phone } from '$lib/ui/phone.svelte';
	import TaskForm from './TaskForm.svelte';

	/** The task open: beside the page on a wide window, a sheet over it on a phone. */
	let { task, onclose, onopen }: { task: Task | null; onclose: () => void; onopen: (id: TaskId) => void } = $props();
</script>

{#if phone.current}
	<Dialog open={task != null} label="Task" {onclose}>
		{#if task}{#key task.id}<TaskForm {task} {onclose} {onopen} />{/key}{/if}
	</Dialog>
{:else if task}
	<aside class="side" aria-label="Task">
		{#key task.id}<TaskForm {task} {onclose} {onopen} />{/key}
	</aside>
{/if}

<style>
	.side {
		flex: 0 0 clamp(320px, 27vw, 420px);
		min-width: 0;
		margin: 12px 12px 12px 0;
		overflow-y: auto;
		border: 1px solid var(--line);
		border-radius: 22px;
		background: var(--elevated);
		scrollbar-width: thin;
	}
</style>
