<script lang="ts">
	import { page } from '$app/state';
	import { scopeFrom } from '$lib/ui/navigation';
	import WorkspaceBar from '$lib/ui/shell/WorkspaceBar.svelte';
	import TasksScreen from '$lib/ui/tasks/TasksScreen.svelte';
	import { shownView, taskView } from '$lib/ui/tasks/taskView.svelte';

	const view = $derived(shownView(taskView.current));
</script>

<!--
	the tasks as a list or a board, or the third view (the ⋯ of the header, V): the day's timeline on a phone, a calendar on a
	computer, each loaded when it is shown
-->
<svelte:head><title>{view === 'timeline' ? 'Timeline' : view === 'calendar' ? 'Calendar' : 'Tasks'} · Pallino</title></svelte:head>
<WorkspaceBar section="tasks" scope={scopeFrom(page.url)} />
{#if view === 'timeline'}
	{#await import('$lib/ui/timeline/TimelineScreen.svelte') then { default: TimelineScreen }}
		<TimelineScreen />
	{/await}
{:else if view === 'calendar'}
	{#await import('$lib/ui/calendar/CalendarScreen.svelte') then { default: CalendarScreen }}
		<CalendarScreen />
	{/await}
{:else}
	<TasksScreen />
{/if}
