<script lang="ts">
	import type { Trashed } from '$lib/data/trash/Trash';
	import { TRASH_DAYS } from '$lib/data/trash/Trash';
	import { dateLabel, dayOfMoment, clockLabel, timeOfMoment } from '$lib/logic/time';
	import ConfirmDialog from '$lib/ui/components/ConfirmDialog.svelte';
	import Icon from '$lib/ui/components/Icon.svelte';
	import Page from '$lib/ui/shell/Page.svelte';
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

{#if confirmEmpty}
	<ConfirmDialog
		open
		title="Empty the trash?"
		message={`${entries.length} ${entries.length === 1 ? 'thing goes' : 'things go'} for good: they can't be put back.`}
		choices={[{ label: 'Empty the trash', danger: true, action: () => void app.trash.empty().then(() => toast('Trash emptied')) }]}
		onclose={() => (confirmEmpty = false)}
	/>
{/if}

<Page title="Trash" crumbs={[{ label: 'you', href: '/you' }, { label: 'trash' }]} said={`The last ${TRASH_DAYS} days`}>
	{#snippet actions()}
		{#if entries.length > 0}<button class="pill danger" onclick={() => (confirmEmpty = true)}>Empty the trash</button>{/if}
	{/snippet}
	<ul>
		{#each entries as e (e.id)}
			<li>
				<div class="what">
					<span class="label">{e.label}</span>
					<span class="sub">{dateLabel(dayOfMoment(e.at))}, {clockLabel(timeOfMoment(e.at))}{what(e) ? ` · ${what(e)}` : ''}</span>
				</div>
				<div class="row-actions">
					<button class="pill" onclick={() => app.trash.restore(e.id).then((ok) => ok && toast(`Put back ${e.label}`))}><Icon name="undo" size={16} />Put back</button>
					<button class="pill forget" aria-label={`Delete ${e.label} for good`} title="Delete for good" onclick={() => app.trash.forget(e.id)}><Icon name="close" size={16} /></button>
				</div>
			</li>
		{:else}
			<li class="nothing-here">The trash is empty.</li>
		{/each}
	</ul>
</Page>

<style>
	ul {
		list-style: none;
		margin: 0;
		padding: 0;
	}
	li:not(.nothing-here) {
		display: flex;
		align-items: center;
		gap: 12px;
		min-height: 62px;
	}
	.what {
		flex: 1;
		min-width: 0;
		display: flex;
		flex-direction: column;
	}
	.label {
		font-size: 15.5px;
		font-weight: 600;
		overflow: hidden;
		text-overflow: ellipsis;
		white-space: nowrap;
	}
	.sub {
		font-size: 14px;
		color: var(--muted);
	}
	.row-actions {
		display: flex;
		gap: 6px;
		flex: none;
	}
	.danger,
	.forget:hover {
		color: var(--danger);
	}
</style>
