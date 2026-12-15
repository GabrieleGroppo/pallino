<script lang="ts">
	import type { TaskId } from '$lib/data/ids';
	import { ME } from '$lib/data/tasks/Task';
	import { deadlineLabel, whenLabel } from '$lib/logic/dates';
	import { prioLabel } from '$lib/logic/tasks/TaskLanguage';
	import Icon from '$lib/ui/components/Icon.svelte';
	import NoteTaskBlock from './NoteTaskBlock.svelte';
	import type { NoteTaskActions } from './noteTasks.svelte';

	/**
	 * A task of the note, in a panel coming down from the top as a list's does (ui/notes/NoteTaskPanel.kt): the task as
	 * its block draws it, to tick, what it has, and Open (its page) and Take off the note (its blocks go, the task
	 * stays). Esc, Done or a click under it close it.
	 */
	let {
		id,
		kept,
		actions,
		onopen,
		ontakeoff,
		onclose
	}: { id: TaskId; kept: string; actions: NoteTaskActions; onopen: () => void; ontakeoff: () => void; onclose: () => void } = $props();

	const task = $derived(actions.task(id));
	const today = $derived(actions.today());
	const fields = $derived.by(() => {
		const t = task;
		if (!t) return [];
		const f: { icon: string; label: string; value: string }[] = [];
		const when = whenLabel(t, today);
		if (when) f.push({ icon: 'calendar', label: 'When', value: when });
		const deadline = deadlineLabel(t);
		if (deadline) f.push({ icon: 'deadline', label: 'Deadline', value: deadline });
		if (t.prio < 4) f.push({ icon: 'flag', label: 'Priority', value: prioLabel(t.prio) });
		if (t.who && t.who !== ME) f.push({ icon: 'person', label: 'Assigned to', value: t.who });
		if (t.location) f.push({ icon: 'place', label: 'Place', value: t.location });
		if (t.tags.length > 0) f.push({ icon: 'tag', label: 'Tags', value: t.tags.map((x) => `#${x}`).join(' ') });
		return f;
	});

	let el = $state<HTMLDialogElement>();
	$effect(() => {
		if (el && !el.open) el.showModal();
	});
</script>

<dialog
	bind:this={el}
	class="panel"
	aria-label="Task"
	oncancel={(e) => {
		e.preventDefault();
		onclose();
	}}
	onclick={(e) => {
		if (e.target === el) onclose();
	}}
>
	<div class="sheet">
		<div class="top">
			<Icon name="taskCircle" size={20} />
			<h2>Task</h2>
			<span class="grow"></span>
			<button class="round strong" aria-label="Done" title="Done (Esc)" onclick={onclose}><Icon name="check" size={18} /></button>
		</div>
		<NoteTaskBlock {id} {kept} {actions} inPanel />
		{#if fields.length > 0}
			<dl class="fields">
				{#each fields as f (f.label)}
					<div class="field"><dt><Icon name={f.icon} size={16} /><span>{f.label}</span></dt><dd>{f.value}</dd></div>
				{/each}
			</dl>
		{/if}
		<div class="foot">
			{#if task}<button class="pill" onclick={onopen}><Icon name="expand" size={16} />Open</button>{/if}
			<button class="pill" onclick={ontakeoff}><Icon name="close" size={16} />Take off the note</button>
		</div>
	</div>
</dialog>

<style>
	.panel {
		margin: 0 auto auto;
		padding: 0;
		border: 0;
		width: min(760px, 100vw);
		max-width: 100vw;
		background: transparent;
		color: var(--text);
		overflow: visible;
		animation: down 0.22s ease-out;
	}
	.panel::backdrop {
		background: rgba(0, 0, 0, 0.28);
	}
	@keyframes down {
		from {
			transform: translateY(-40px);
			opacity: 0;
		}
	}
	.sheet {
		background: var(--elevated);
		border-radius: 0 0 28px 28px;
		box-shadow: 0 12px 36px rgba(0, 0, 0, 0.3);
		padding: calc(10px + var(--safe-top, 0px)) 18px 18px;
		display: flex;
		flex-direction: column;
		gap: 10px;
	}
	.top {
		display: flex;
		align-items: center;
		gap: 8px;
	}
	h2 {
		margin: 0;
		font-size: 17px;
		font-weight: 600;
	}
	.grow {
		flex: 1;
	}
	.round {
		width: 40px;
		height: 40px;
		border-radius: 50%;
		border: 0;
		display: grid;
		place-items: center;
		cursor: pointer;
	}
	.round.strong {
		background: var(--accent, var(--main));
		color: var(--on-accent, #fff);
	}
	.fields {
		margin: 0;
		display: grid;
		gap: 6px;
		padding: 0 6px;
	}
	.field {
		display: flex;
		gap: 12px;
		font-size: 14px;
	}
	dt {
		display: flex;
		align-items: center;
		gap: 6px;
		width: 130px;
		flex: none;
		opacity: 0.7;
	}
	dd {
		margin: 0;
		min-width: 0;
		overflow-wrap: anywhere;
	}
	.foot {
		display: flex;
		flex-wrap: wrap;
		gap: 8px;
	}
	.pill {
		display: inline-flex;
		align-items: center;
		gap: 6px;
		height: 40px;
		padding: 0 14px;
		border-radius: 20px;
		border: 1px solid color-mix(in srgb, var(--text) 24%, transparent);
		background: var(--neutral-container);
		color: var(--text);
		font: inherit;
		font-size: 14px;
		cursor: pointer;
	}
	.pill:hover {
		background: color-mix(in srgb, var(--neutral-container) 82%, var(--text));
	}
</style>
