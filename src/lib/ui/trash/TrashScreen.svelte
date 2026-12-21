<script lang="ts">
	import type { Trashed } from '$lib/data/trash/Trash';
	import { TRASH_DAYS } from '$lib/data/trash/Trash';
	import { dateLabel, dayOfMoment, clockLabel, timeOfMoment } from '$lib/logic/time';
	import ConfirmDialog from '$lib/ui/components/ConfirmDialog.svelte';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { ALL } from '$lib/ui/navigation';
	import { phone } from '$lib/ui/phone.svelte';
	import WorkspaceBar from '$lib/ui/shell/WorkspaceBar.svelte';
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

<WorkspaceBar scope={ALL} section="home" utility="trash" />

{#if confirmEmpty}
	<ConfirmDialog
		open
		title="Empty the trash?"
		message={`${entries.length} ${entries.length === 1 ? 'thing goes' : 'things go'} for good: they can't be put back.`}
		choices={[{ label: 'Empty the trash', danger: true, action: () => void app.trash.empty().then(() => toast('Trash emptied')) }]}
		onclose={() => (confirmEmpty = false)}
	/>
{/if}

<div class="scroll">
	<div class="content">
		<header class="page-head">
			<div>
				{#if !phone.current}<h1>Trash</h1>{/if}
				<p>What was deleted in the last {TRASH_DAYS} days</p>
			</div>
			{#if entries.length > 0}
				<button class="empty-btn" onclick={() => (confirmEmpty = true)}><Icon name="trash" size={16} />Empty the trash</button>
			{/if}
		</header>

		<ul>
			{#each entries as e (e.id)}
				<li>
					<div class="what">
						<span class="label">{e.label}</span>
						<span class="sub">{dateLabel(dayOfMoment(e.at))}, {clockLabel(timeOfMoment(e.at))}{what(e) ? ` · ${what(e)}` : ''}</span>
					</div>
					<div class="row-actions">
						<button onclick={() => app.trash.restore(e.id).then((ok) => ok && toast(`Put back ${e.label}`))}><Icon name="undo" size={16} />Put back</button>
						<button class="forget" aria-label={`Delete ${e.label} for good`} title="Delete for good" onclick={() => app.trash.forget(e.id)}><Icon name="close" size={16} /></button>
					</div>
				</li>
			{:else}
				<li class="none">The trash is empty.</li>
			{/each}
		</ul>
	</div>
</div>

<style>
	.scroll {
		flex: 1;
		min-height: 0;
		overflow-y: auto;
		scrollbar-width: thin;
		scrollbar-gutter: stable both-edges;
	}
	.content {
		width: min(100% - var(--workspace-gutter) * 2, 900px);
		margin-inline: auto;
		padding: clamp(20px, 4vh, 48px) 0 56px;
	}
	.page-head {
		display: flex;
		align-items: center;
		justify-content: space-between;
		gap: 12px;
		flex-wrap: wrap;
		padding-bottom: 22px;
		margin-bottom: 20px;
		border-bottom: 1px solid var(--line);
	}
	h1 {
		font: 560 clamp(31px, 4vw, 46px)/1.07 var(--display-font);
		letter-spacing: -.038em;
		margin: 0 0 6px;
	}
	.page-head p {
		margin: 0;
		color: var(--faint);
		font-size: 13px;
	}
	ul {
		list-style: none;
		margin: 0;
		padding: 0;
		display: flex;
		flex-direction: column;
		gap: 8px;
	}
	li {
		display: flex;
		align-items: center;
		gap: 12px;
		padding: 13px 16px;
		border: 1px solid var(--line);
		border-radius: 10px;
		background: var(--workspace-toolbar);
	}
	.what {
		flex: 1;
		display: flex;
		flex-direction: column;
		gap: 3px;
		min-width: 0;
	}
	.label {
		font-size: 14.5px;
		font-weight: 620;
		overflow: hidden;
		text-overflow: ellipsis;
		white-space: nowrap;
	}
	.sub {
		font-size: 12.5px;
		color: var(--faint);
	}
	.row-actions {
		display: flex;
		align-items: center;
		gap: 6px;
		flex: none;
	}
	button {
		height: 34px;
		border: 1px solid var(--line);
		background: var(--surface);
		border-radius: 8px;
		padding: 0 12px;
		display: inline-flex;
		align-items: center;
		gap: 6px;
		font-size: 13px;
		font-weight: 560;
		color: var(--text);
	}
	button:hover {
		background: var(--chip);
	}
	.forget {
		width: 34px;
		padding: 0;
		justify-content: center;
		color: var(--muted);
	}
	.forget:hover {
		color: var(--danger);
	}
	.none {
		color: var(--muted);
		justify-content: center;
		padding: 48px 24px;
		border-style: dashed;
		background: transparent;
		font-size: 14px;
	}
	.empty-btn {
		height: 37px;
		padding: 0 13px;
		border: 1px solid var(--line);
		background: var(--workspace-toolbar);
		color: var(--danger);
	}
	.empty-btn:hover {
		background: color-mix(in srgb, var(--danger) 8%, var(--surface));
		border-color: color-mix(in srgb, var(--danger) 30%, var(--line));
	}
	@media (max-width: 660px) {
		.scroll {
			scrollbar-width: none;
		}
		.content {
			padding-top: 10px;
		}
		.page-head {
			min-height: 48px;
			padding-bottom: 14px;
			margin-bottom: 14px;
		}
		.page-head p {
			color: var(--muted);
			font-size: 14px;
		}
		li {
			padding: 12px;
			gap: 8px;
		}
	}
</style>
