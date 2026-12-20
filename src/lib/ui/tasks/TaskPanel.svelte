<script lang="ts">
	import type { TaskId } from '$lib/data/ids';
	import type { Task } from '$lib/data/tasks/Task';
	import ConfirmDialog from '$lib/ui/components/ConfirmDialog.svelte';
	import Dialog from '$lib/ui/components/Dialog.svelte';
	import { shell } from '$lib/ui/context';
	import TaskDetail from './TaskDetail.svelte';
	import TaskEditor from './TaskEditor.svelte';
	import type { TaskDetailState, TasksViewModel } from './TasksViewModel.svelte';

	let { vm, onselect }: {
		vm: TasksViewModel;
		onselect: (id: TaskId | null) => void;
	} = $props();

	const { toast } = shell();
	const s = $derived(vm.uiState);

	export function edit(task: Task) {
		editing = task;
	}

	let editing = $state<Task | null>(null);
	let confirm = $state<null | { title: string; message: string; choices: { label: string; danger?: boolean; action: () => void }[] }>(null);

	export async function toggle(t: Task) {
		if (vm.hasOpenSubtasks(t.id)) {
			confirm = {
				title: 'Complete its subtasks too?',
				message: `“${t.title}” has subtasks still open.`,
				choices: [
					{ label: 'Complete all', action: () => void doToggle(t, true) },
					{ label: 'Only this one', action: () => void doToggle(t, false) }
				]
			};
		} else await doToggle(t, false);
	}

	async function doToggle(t: Task, tree: boolean) {
		const undo = await vm.toggle(t.id, tree);
		if (undo) toast(t.recurrence ? `“${t.title}” moved to its next date` : `Completed “${t.title}”`, undo);
	}

	/** Deletes [t] (asking about its subtasks); a selected one leaves the selection to [next]. */
	export function remove(t: Task, next: TaskId | null = null) {
		const run = async (tree: boolean) => {
			if (s.selected?.task.id === t.id) onselect(next);
			const undo = await vm.delete(t.id, tree);
			if (undo) toast(`Deleted “${t.title}”`, undo);
		};
		if (vm.hasSubtasks(t.id)) {
			confirm = {
				title: 'Delete its subtasks too?',
				message: `“${t.title}” has subtasks.`,
				choices: [
					{ label: 'Delete all', danger: true, action: () => void run(true) },
					{ label: 'Keep the subtasks', action: () => void run(false) }
				]
			};
		} else void run(false);
	}
</script>

{#snippet detail(d: TaskDetailState)}
	<TaskDetail
		detail={d}
		today={s.today}
		reminderLead={s.settings.reminderLead}
		onclose={() => onselect(null)}
		onedit={() => edit(d.task)}
		ondelete={() => remove(d.task)}
		ontoggle={() => toggle(d.task)}
		ontoggleSub={toggle}
		onopen={(t) => onselect(t.id)}
		onaddSub={(text) => void vm.addSubtask(d.task, text)}
		onstart={() => void vm.setStarted(d.task.id, !d.task.started)}
		ontomorrow={() => void vm.moveToTomorrow(d.task.id)}
	/>
{/snippet}

{#if s.selected}
	<Dialog open label={s.selected.task.title} onclose={() => onselect(null)} width={780} plain full>
		{@render detail(s.selected)}
	</Dialog>
{/if}

{#if editing}
	<TaskEditor
		task={editing}
		spaces={s.spaces}
		projects={s.projects}
		notes={s.notes}
		allTasks={s.allTasks}
		today={s.today}
		onclose={() => (editing = null)}
		onsave={async (t) => {
			const before = editing;
			editing = null;
			if (before && t.parentId !== before.parentId) await vm.setParent(t.id, t.parentId);
			await vm.update(t);
		}}
	/>
{/if}

{#if confirm}
	<ConfirmDialog open title={confirm.title} message={confirm.message} choices={confirm.choices} onclose={() => (confirm = null)} />
{/if}
