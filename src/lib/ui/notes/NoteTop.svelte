<script lang="ts">
	import type { ProjectId } from '$lib/data/ids';
	import type { Project } from '$lib/data/projects/Project';
	import type { Space } from '$lib/data/spaces/Space';
	import { MAX_NOTE_PROJECTS } from '$lib/logic/notes/noteProjects';
	import { projectSlug } from '$lib/logic/tasks/TaskLanguage';
	import ContextMenu, { type ContextMenuState, type MenuEntry } from '$lib/ui/components/ContextMenu.svelte';
	import Icon from '$lib/ui/components/Icon.svelte';
	import SmallMenu from '$lib/ui/pool/SmallMenu.svelte';
	import SpaceIcon from '$lib/ui/spaces/SpaceIcon.svelte';
	import { spaceStyle } from '$lib/ui/theme/palettes';

	/** What is over a note (NoteTop.kt): the way back, the projects it is in, its open tasks, its lock and its menu. */
	let {
		space,
		projects,
		inProjects,
		archived,
		locked,
		openTasks,
		menu,
		onback,
		onproject,
		onnewproject,
		onlock,
		ontasks
	}: {
		space: Space | null;
		/** Those of its space. */
		projects: Project[];
		inProjects: Project[];
		archived: boolean;
		locked: boolean;
		openTasks: number;
		menu: () => MenuEntry[];
		onback: () => void;
		onproject: (id: ProjectId) => void;
		onnewproject: () => void;
		onlock: () => void;
		/** None for a template: it has no tasks. */
		ontasks?: () => void;
	} = $props();

	let picking = $state<{ anchor: HTMLElement; keys: boolean } | null>(null);
	let more = $state.raw<ContextMenuState | null>(null);
	const names = $derived(inProjects.map((p) => `#${projectSlug(p.name)}`).join(', '));
</script>

<header style={space ? spaceStyle(space) : undefined}>
	<button class="round" aria-label="Back to the notes" title="Back (Esc)" onclick={onback}><Icon name="back" size={21} /></button>
	<!-- it stays open: a note can be in more than one -->
	<button
		class="projects"
		aria-label={`Projects: ${names || 'none'}${space ? `, in ${space.name}` : ''}${archived ? '. Archived' : ''}`}
		title="Projects"
		aria-haspopup="menu"
		aria-expanded={picking != null}
		onclick={(e) => (picking = picking ? null : { anchor: e.currentTarget, keys: e.detail === 0 })}
	>
		{#if space}<SpaceIcon {space} size={16} />{/if}
		{#each inProjects as p (p.id)}<span class="tag">#{projectSlug(p.name)}</span>{:else}<span class="none"># Project</span>{/each}
		{#if inProjects.length > 0 && inProjects.length < MAX_NOTE_PROJECTS}<Icon name="plus" size={15} />{/if}
		{#if archived}<small>Archived</small>{/if}
	</button>
	{#if ontasks}
		<button class="tasks" aria-label={`Linked tasks: ${openTasks} open`} title="Linked tasks" onclick={ontasks}><Icon name="taskCircle" size={19} />{openTasks}</button>
	{/if}
	<button class="round" class:on={locked} aria-pressed={locked} aria-label="Locked" title={locked ? 'Locked: only read (E to write)' : 'Lock it: only read'} onclick={onlock}>
		<Icon name={locked ? 'lock' : 'unlock'} size={19} />
	</button>
	<button
		class="round"
		aria-label="More"
		title="More"
		aria-haspopup="menu"
		aria-expanded={more != null}
		onclick={(e) => {
			const r = e.currentTarget.getBoundingClientRect();
			more = { x: r.right, y: r.bottom + 6, label: 'More', items: menu() };
		}}><Icon name="more" size={20} /></button
	>
</header>

{#if picking}
	<SmallMenu
		anchor={picking.anchor}
		label="Projects"
		keys={picking.keys}
		choices={[
			...projects.map((p) => {
				const on = inProjects.includes(p);
				return { label: `#${projectSlug(p.name)}`, on, disabled: !on && inProjects.length >= MAX_NOTE_PROJECTS, onpick: () => onproject(p.id) };
			}),
			{
				label: 'New project',
				icon: 'plus',
				quiet: true,
				onpick: () => {
					picking = null;
					onnewproject();
				}
			}
		]}
		onclose={() => (picking = null)}
	/>
{/if}
<ContextMenu menu={more} onclose={() => (more = null)} />

<style>
	header {
		display: flex;
		align-items: center;
		gap: 4px;
		padding: calc(10px + var(--safe-top)) 14px 4px;
		flex: none;
	}
	button {
		border: 0;
		background: none;
		color: inherit;
		flex: none;
	}
	.round {
		width: 40px;
		height: 40px;
		border-radius: 50%;
		color: var(--muted);
		display: grid;
		place-items: center;
	}
	button:hover {
		background: var(--chip);
	}
	.round:hover {
		color: var(--text);
	}
	.round.on {
		background: var(--container);
		color: var(--ink);
	}
	.projects {
		flex: 0 1 auto;
		margin-right: auto;
		min-width: 0;
		height: 40px;
		padding: 0 8px;
		border-radius: 14px;
		color: var(--muted);
		display: flex;
		align-items: center;
		gap: 6px;
		overflow-x: auto;
		scrollbar-width: none;
	}
	.projects > :global(*) {
		flex: none;
	}
	.tag {
		padding: 4px 11px;
		border-radius: 999px;
		background: var(--container);
		color: var(--ink);
		font-size: 14px;
		font-weight: 500;
	}
	.none {
		font-size: 14.5px;
		font-weight: 500;
	}
	small {
		font-size: 13px;
	}
	.tasks {
		height: 40px;
		padding: 0 10px;
		border-radius: 14px;
		color: var(--ink);
		font-size: 14.5px;
		font-weight: 600;
		display: flex;
		align-items: center;
		gap: 5px;
	}
	@media (max-width: 860px) {
		header {
			gap: 0;
			padding: calc(6px + var(--safe-top)) 8px 2px;
		}
		.round {
			width: 44px;
			height: 44px;
		}
		.projects,
		.tasks {
			height: 44px;
		}
	}
</style>
