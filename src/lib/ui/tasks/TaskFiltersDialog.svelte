<script lang="ts">
	import type { Project } from '$lib/data/projects/Project';
	import type { Space } from '$lib/data/spaces/Space';
	import { ME } from '$lib/data/tasks/Task';
	import { DAY_FILTER_LABELS, NO_PROJECT, NO_TASK_FILTERS, type DayFilter, type TaskFilters } from '$lib/logic/tasks/TaskFilters';
	import Dialog from '$lib/ui/components/Dialog.svelte';

	let {
		open,
		filters,
		space,
		projects,
		spaces,
		onchange,
		onclose
	}: {
		open: boolean;
		filters: TaskFilters;
		space: Space | null;
		projects: Project[];
		spaces: Space[];
		onchange: (f: TaskFilters) => void;
		onclose: () => void;
	} = $props();

	const people = $derived(space ? space.people.map((p) => p.name) : [...new Set(spaces.flatMap((s) => s.people.map((p) => p.name)))]);
	const spaceProjects = $derived(space ? projects.filter((p) => p.space === space.id) : []);
	const set = (patch: Partial<TaskFilters>) => onchange({ ...filters, ...patch });
	const ANY = '\u0000any';
</script>

<Dialog {open} label="Filters" {onclose} width={480}>
	<div class="sheet">
		<h2>Filters</h2>
		<label
			>When<select value={filters.day} onchange={(e) => set({ day: e.currentTarget.value as DayFilter })}>
				{#each Object.entries(DAY_FILTER_LABELS) as [k, label] (k)}<option value={k}>{label}</option>{/each}
			</select></label
		>
		{#if space}
			<label
				>Project<select
					value={filters.project ?? ANY}
					onchange={(e) => set({ project: e.currentTarget.value === ANY ? null : e.currentTarget.value })}
				>
					<option value={ANY}>Any</option>
					<option value={NO_PROJECT}>No project</option>
					{#each spaceProjects as p (p.id)}<option value={p.id}>{p.name}</option>{/each}
				</select></label
			>
		{/if}
		<label
			>Priority<select value={String(filters.prio)} onchange={(e) => set({ prio: Number(e.currentTarget.value) })}>
				<option value="0">Any</option>
				<option value="1">!!! Urgent</option>
				<option value="2">!! High</option>
				<option value="3">! Medium</option>
				<option value="4">No priority</option>
			</select></label
		>
		<label
			>Assigned to<select value={filters.who ?? ANY} onchange={(e) => set({ who: e.currentTarget.value === ANY ? null : e.currentTarget.value })}>
				<option value={ANY}>Anyone</option>
				<option value={ME}>You</option>
				<option value="">Nobody</option>
				{#each people as p (p)}<option value={p}>{p}</option>{/each}
			</select></label
		>
		<label
			>Status<select
				value={filters.status ?? ''}
				onchange={(e) => set({ status: (e.currentTarget.value || null) as TaskFilters['status'] })}
			>
				<option value="">Any</option>
				<option value="Todo">To do</option>
				<option value="InProgress">In progress</option>
			</select></label
		>
		<label class="check"><input type="checkbox" checked={filters.hideDone} onchange={(e) => set({ hideDone: e.currentTarget.checked })} />Hide completed</label>
		<footer>
			<button class="ghost" onclick={() => onchange(NO_TASK_FILTERS)}>Reset</button>
			<button class="primary" onclick={onclose}>Done</button>
		</footer>
	</div>
</Dialog>

<style>
	.sheet {
		padding: 24px 28px;
		display: flex;
		flex-direction: column;
		gap: 14px;
	}
	h2 {
		margin: 0 0 4px;
		font-size: 22px;
	}
	label {
		display: flex;
		flex-direction: column;
		gap: 6px;
		font-size: 13px;
		color: var(--faint);
	}
	select {
		border: 1px solid var(--line);
		background: var(--surface);
		border-radius: 12px;
		padding: 9px 12px;
		font-size: 15px;
		color: var(--text);
	}
	.check {
		flex-direction: row;
		align-items: center;
		gap: 10px;
		color: var(--text);
		font-size: 15px;
	}
	footer {
		display: flex;
		justify-content: flex-end;
		gap: 10px;
		margin-top: 8px;
	}
	button {
		height: 44px;
		padding: 0 22px;
		border-radius: 999px;
		border: 0;
		font-weight: 500;
		font-size: 15px;
	}
	.primary {
		background: var(--accent);
		color: var(--on-accent);
	}
	.ghost {
		background: var(--chip);
	}
</style>
