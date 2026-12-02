<script lang="ts">
	import TasksScreen from '$lib/ui/tasks/TasksScreen.svelte';
	import { taskView } from '$lib/ui/tasks/taskView.svelte';
</script>

<!-- the tasks as a list or a board, or the day's timeline (Show tasks as, V): the timeline loaded when it is shown -->
<svelte:head><title>{taskView.current === 'timeline' ? 'Timeline' : 'Tasks'} · Pallino</title></svelte:head>
{#if taskView.current === 'timeline'}
	{#await import('$lib/ui/timeline/TimelineScreen.svelte') then { default: TimelineScreen }}
		<TimelineScreen />
	{/await}
{:else}
	<TasksScreen />
{/if}
