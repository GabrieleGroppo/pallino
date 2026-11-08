<script lang="ts">
	import type { Trashed } from '$lib/data/trash/Trash';
	import { TRASH_DAYS } from '$lib/data/trash/Trash';
	import { dateLabel, dayOfMoment, clockLabel, timeOfMoment } from '$lib/logic/time';
	import ConfirmDialog from '$lib/ui/components/ConfirmDialog.svelte';
	import Icon from '$lib/ui/components/Icon.svelte';
	import PageHeader from '$lib/ui/components/PageHeader.svelte';
	import { shell } from '$lib/ui/context';

	const { app, toast } = shell();
	let entries = $state.raw<Trashed[]>([]);
	/** Emptying can't be undone: it asks first. */
	let confirmEmpty = $state(false);
	$effect(() => app.trash.observeTrash().subscribe((v) => (entries = v)));

	function what(e: Trashed): string {
		const parts = [];
		if (e.tasks.length) parts.push(`${e.tasks.length} ${e.tasks.length === 1 ? 'task' : 'tasks'}`);
		if (e.notes.length) parts.push(`${e.notes.length} ${e.notes.length === 1 ? 'note' : 'notes'}`);
		if (e.projects.length) parts.push(`${e.projects.length} ${e.projects.length === 1 ? 'project' : 'projects'}`);
		return parts.join(', ');
	}
</script>

<PageHeader title="Trash" subtitle={`What was deleted in the last ${TRASH_DAYS} days`}>
	{#snippet actions()}
		{#if entries.length > 0}
			<button class="empty-btn" onclick={() => (confirmEmpty = true)}><Icon name="trash" size={18} />Empty the trash</button>
		{/if}
	{/snippet}
</PageHeader>

{#if confirmEmpty}
	<ConfirmDialog
		open
		title="Empty the trash?"
		message={`${entries.length} ${entries.length === 1 ? 'thing goes' : 'things go'} for good: they can't be put back.`}
		choices={[{ label: 'Empty the trash', danger: true, action: () => void app.trash.empty().then(() => toast('Trash emptied')) }]}
		onclose={() => (confirmEmpty = false)}
	/>
{/if}

<div class="panel">
	<ul>
		{#each entries as e (e.id)}
			<li>
				<div class="what">
					<span class="label">{e.label}</span>
					<span class="sub">{dateLabel(dayOfMoment(e.at))}, {clockLabel(timeOfMoment(e.at))}{what(e) ? ` · ${what(e)}` : ''}</span>
				</div>
				<button onclick={() => app.trash.restore(e.id).then((ok) => ok && toast(`Put back ${e.label}`))}><Icon name="undo" size={18} />Put back</button>
				<button class="forget" aria-label={`Delete ${e.label} for good`} onclick={() => app.trash.forget(e.id)}><Icon name="close" size={18} /></button>
			</li>
		{:else}
			<li class="none">The trash is empty.</li>
		{/each}
	</ul>
</div>

<style>
	.panel {
		flex: 1;
		min-height: 0;
		overflow-y: auto;
		background: var(--surface);
		border-radius: var(--radius-page) 0 0 0;
		padding: 28px 40px;
	}
	ul {
		list-style: none;
		margin: 0;
		padding: 0;
		max-width: 760px;
	}
	li {
		display: flex;
		align-items: center;
		gap: 10px;
		padding: 14px 4px;
		border-bottom: 1px solid var(--line);
	}
	.what {
		flex: 1;
		display: flex;
		flex-direction: column;
		gap: 2px;
		min-width: 0;
	}
	.label {
		font-size: 16px;
		font-weight: 500;
	}
	.sub {
		font-size: 13px;
		color: var(--faint);
	}
	button {
		border: 1px solid var(--line);
		background: var(--surface);
		border-radius: 999px;
		padding: 8px 14px;
		display: flex;
		align-items: center;
		gap: 6px;
		font-weight: 500;
	}
	.forget {
		padding: 8px;
	}
	.none {
		color: var(--muted);
		justify-content: center;
		padding: 48px;
		border: 0;
	}
	.empty-btn {
		height: 44px;
		border: 0;
		background: var(--frame-strong);
		color: var(--frame-title);
		padding: 0 18px;
	}
</style>
