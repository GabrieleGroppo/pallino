<script lang="ts">
	import type { Project } from '$lib/data/projects/Project';
	import type { Space } from '$lib/data/spaces/Space';
	import { ME } from '$lib/data/tasks/Task';
	import { DAY_FILTER_LABELS, NO_PROJECT, NO_TASK_FILTERS, type DayFilter, type TaskFilters } from '$lib/logic/tasks/TaskFilters';
	import Choices from '$lib/ui/components/Choices.svelte';
	import Dialog from '$lib/ui/components/Dialog.svelte';
	import { spaceStyle } from '$lib/ui/theme/palettes';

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

<Dialog {open} label="Filters" {onclose} width={540}>
	<div class="sheet" style={space ? `${spaceStyle(space)};--pick:var(--main);--on-pick:#fff` : undefined}>
		<header>
			<h2>Filters</h2>
			<button class="reset" onclick={() => onchange(NO_TASK_FILTERS)}>Reset</button>
		</header>
		<Choices
			title="Priority"
			value={String(filters.prio)}
			choices={[
				{ value: '0', label: 'Any' },
				{ value: '1', label: '!!! Urgent' },
				{ value: '2', label: '!! High' },
				{ value: '3', label: '! Medium' },
				{ value: '4', label: 'No priority' }
			]}
			onpick={(v) => set({ prio: Number(v) })}
		/>
		<Choices
			title="When"
			value={filters.day}
			choices={Object.entries(DAY_FILTER_LABELS).map(([value, label]) => ({ value: value as DayFilter, label }))}
			onpick={(v) => set({ day: v })}
		/>
		<Choices
			title="Status"
			value={filters.status ?? ''}
			choices={[
				{ value: '', label: 'Any' },
				{ value: 'Todo', label: 'To do' },
				{ value: 'InProgress', label: 'In progress' }
			]}
			onpick={(v) => set({ status: (v || null) as TaskFilters['status'] })}
		/>
		<Choices
			title="Project"
			value={filters.project ?? ANY}
			choices={[{ value: ANY, label: 'Any' }, { value: NO_PROJECT, label: 'No project' }, ...spaceProjects.map((p) => ({ value: p.id as string, label: p.name }))]}
			onpick={(v) => set({ project: v === ANY ? null : v })}
		/>
		<Choices
			title="Assigned to"
			value={filters.who ?? ANY}
			choices={[{ value: ANY, label: 'Anyone' }, { value: ME, label: 'You' }, { value: '', label: 'Nobody' }, ...people.map((p) => ({ value: p, label: p }))]}
			onpick={(v) => set({ who: v === ANY ? null : v })}
		/>
		<label class="check">Hide completed<input class="toggle" type="checkbox" checked={filters.hideDone} onchange={(e) => set({ hideDone: e.currentTarget.checked })} /></label>
		<button class="primary" onclick={onclose}>Done</button>
	</div>
</Dialog>

<style>
	.sheet {
		padding: 24px 28px;
		display: flex;
		flex-direction: column;
		gap: 18px;
	}
	header {
		display: flex;
		align-items: center;
		justify-content: space-between;
	}
	h2 {
		margin: 0;
		font-size: 22px;
		font-weight: 500;
	}
	.reset {
		height: 36px;
		padding: 0 12px;
		border: 0;
		border-radius: 999px;
		background: none;
		color: var(--ink);
		font-weight: 500;
	}
	.reset:hover {
		background: var(--chip);
	}
	.check {
		display: flex;
		align-items: center;
		justify-content: space-between;
		min-height: 44px;
		font-size: 16px;
		cursor: pointer;
	}
	.primary {
		height: 50px;
		border: 0;
		border-radius: 999px;
		background: var(--pick, var(--accent));
		color: var(--on-pick, var(--on-accent));
		font-size: 16px;
		font-weight: 500;
	}
	@media (max-width: 860px) {
		.sheet {
			padding: 4px 24px 24px;
		}
	}
</style>
