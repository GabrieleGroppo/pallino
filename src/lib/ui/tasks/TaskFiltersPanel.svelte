<script lang="ts">
	import { ME } from '$lib/data/tasks/Task';
	import { tasksSaid } from '$lib/logic/pool/labels';
	import { DAY_FILTER_LABELS, NO_TASK_FILTERS, STATUS_FILTERS, prioName, sameTaskFilters, suggestedName, whoName, type DayFilter, type TaskFilters } from '$lib/logic/tasks/TaskFilters';
	import Choices from '$lib/ui/components/Choices.svelte';
	import { shell } from '$lib/ui/context';
	import FilterPanel from '$lib/ui/pool/FilterPanel.svelte';
	import type { TasksViewModel } from './TasksViewModel.svelte';

	/** Tasks can be narrowed by when they are, how much they matter, how far on they are and who they are for. */
	let { open, list, onclose }: { open: boolean; list: TasksViewModel; onclose: () => void } = $props();
	const { vm, line, toast } = shell();

	const f = $derived(list.filters);
	const people = $derived([...new Set(vm.pool.spaces.filter((s) => line.place.space == null || s.id === line.place.space).flatMap((s) => s.people.map((p) => p.name)))]);
	const days = (Object.keys(DAY_FILTER_LABELS) as DayFilter[]).filter((d) => d !== 'Any').map((value) => ({ value, label: DAY_FILTER_LABELS[value] }));

	/** What is on, chosen again, is taken off. */
	function put<K extends keyof TaskFilters>(key: K, value: TaskFilters[K]) {
		list.filters = { ...f, [key]: f[key] === value ? NO_TASK_FILTERS[key] : value };
	}
</script>

<FilterPanel
	{open}
	kept={list.kept.map((k) => ({ id: k.id, name: k.name, on: sameTaskFilters(k.filters, f) }))}
	on={list.filtering}
	suggested={suggestedName(f)}
	show={`Show ${tasksSaid(list.here.toDo)}`}
	onpick={(id) => {
		const picked = list.kept.find((k) => k.id === id)!.filters;
		list.filters = sameTaskFilters(picked, f) ? NO_TASK_FILTERS : picked;
	}}
	onreset={() => (list.filters = NO_TASK_FILTERS)}
	onkeep={(name) => list.keep(name)}
	onrename={(id, name) => list.renameKept(id, name)}
	ondelete={(id) => {
		const undo = list.dropKept(id);
		toast('Filter deleted', undo);
	}}
	{onclose}
>
	<Choices title="When" value={f.day} choices={days} onpick={(v) => put('day', v)} />
	<Choices title="Priority" value={f.prio} choices={[1, 2, 3, 4].map((value) => ({ value, label: prioName(value) }))} onpick={(v) => put('prio', v)} />
	<Choices title="Status" value={f.status ?? ''} choices={[...STATUS_FILTERS]} onpick={(v) => put('status', v as TaskFilters['status'])} />
	<!-- with nobody else in the spaces, every task is one's own -->
	{#if people.length > 0}
		<Choices title="Who" value={f.who ?? '\u0000any'} choices={[ME, ...people, ''].map((value) => ({ value, label: whoName(value) }))} onpick={(v) => put('who', v)} />
	{/if}
</FilterPanel>
