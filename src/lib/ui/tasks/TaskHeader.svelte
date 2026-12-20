<script lang="ts">
	import type { Snippet } from 'svelte';
	import SpaceIcon from '$lib/ui/spaces/SpaceIcon.svelte';
	import Icon from '$lib/ui/components/Icon.svelte';
	import type { Space } from '$lib/data/spaces/Space';
	import { shell } from '$lib/ui/context';
	import WorkspaceFolders from '$lib/ui/shell/WorkspaceFolders.svelte';
	import { page } from '$app/state';
	import { scopeFrom } from '$lib/ui/navigation';
	import TaskViews from './TaskViews.svelte';
	import type { TaskView } from './taskView.svelte';

	let { title, space, subtitle = '', view, date, lead, controls, controlsLabel = 'Task filters', actions, rows }: {
		title: string;
		space?: Space | null;
		subtitle?: string;
		view: TaskView;
		date?: number;
		lead?: Snippet;
		controls?: Snippet;
		controlsLabel?: string;
		actions?: Snippet;
		rows?: Snippet;
	} = $props();

	const { openAdd } = shell();
</script>

<header class="task-header" class:wide={view === 'calendar'}>
	<div class="task-heading">
		<div class="title">
			<h1>{#if space}<SpaceIcon {space} size={32} />{/if}{title}</h1>
			{#if subtitle}<p>{subtitle}</p>{/if}
		</div>
		<div class="primary">
			{@render lead?.()}
			<button class="new" onclick={() => openAdd('task', date == null ? null : { day: date })}><Icon name="plus" size={18} />Add</button>
		</div>
	</div>
	<WorkspaceFolders section="tasks" scope={scopeFrom(page.url)} />
	<div class="view-line">
		<TaskViews {view} />
		{#if actions}<div class="actions">{@render actions()}</div>{/if}
	</div>
	{#if controls}<div class="controls scroll-row" role="group" aria-label={controlsLabel}>{@render controls()}</div>{/if}
	{@render rows?.()}
</header>

<style>
	.task-header {
		flex: none;
		width: min(100% - var(--workspace-gutter) * 2, var(--workspace-content));
		margin-inline: auto;
		/* as Home's and Notes': their titles at the same height */
		padding-top: clamp(24px, 5vh, 58px);
	}
	.task-header.wide { width: calc(100% - var(--workspace-gutter) * 2); }
	.task-heading, .view-line, .primary, .actions, .controls {
		display: flex;
		align-items: center;
	}
	.task-heading, .view-line { justify-content: space-between; gap: 12px; }
	.title { min-width: 0; }
	h1 :global(.shape) { width: .82em; height: .82em; margin-right: .26em; }
	h1 {
		font: 560 clamp(31px, 4vw, 46px)/1.07 var(--display-font);
		letter-spacing: -.038em;
		margin: 0 0 8px;
		overflow-wrap: anywhere;
	}
	p { margin: 0; color: var(--faint); font-size: 13px; }
	.primary, .actions { gap: 7px; }
	/* at the end of its line, with or without the tabs of the views */
	.actions { margin-left: auto; }
	.new {
		display: flex;
		align-items: center;
		gap: 7px;
		min-height: 37px;
		padding: 0 12px;
		border: 0;
		border-radius: 8px;
		background: var(--accent);
		color: var(--on-accent);
		font-size: 13px;
		font-weight: 570;
		white-space: nowrap;
	}
	.new:hover { background: color-mix(in srgb, var(--accent) 87%, var(--on-accent)); }
	.view-line { margin-top: 10px; border-bottom: 1px solid var(--line); }
	.controls { gap: 6px; min-height: 46px; }
	.task-header :global(.chip) {
		height: 31px;
		padding-inline: 9px;
		border: 1px solid var(--line);
		border-radius: 8px;
		background: transparent;
		color: var(--muted);
		font-size: 13px;
	}
	.task-header :global(.chip.round) { width: 33px; padding: 0; }
	.task-header :global(.chip:hover), .task-header :global(.chip[aria-pressed='true']) {
		background: var(--chip);
		color: var(--text);
	}
	.task-header :global(.chip .on) { background: var(--accent); box-shadow: none; width: 6px; height: 6px; }
	.task-header :global(.chip .badge) { background: var(--chip); color: var(--text); }
	@media (max-width: 860px) {
		.task-header { padding-top: 22px; }
		.task-heading { align-items: flex-start; }
		.view-line { margin-top: 12px; }
		.primary { flex-wrap: wrap; justify-content: flex-end; flex: none; max-width: 45%; }
		.new { padding-inline: 9px; }
		.task-header :global(.chip) { height: 34px; }
	}
</style>
