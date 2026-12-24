<script lang="ts">
	import type { ProjectId } from '$lib/data/ids';
	import type { Project } from '$lib/data/projects/Project';
	import type { Space } from '$lib/data/spaces/Space';
	import { projectSlug } from '$lib/logic/tasks/TaskLanguage';
	import ContextMenu, { type ContextMenuState, type MenuEntry } from '$lib/ui/components/ContextMenu.svelte';
	import Icon from '$lib/ui/components/Icon.svelte';
	import SmallMenu from '$lib/ui/pool/SmallMenu.svelte';
	import SpaceIcon from '$lib/ui/spaces/SpaceIcon.svelte';
	import { spaceStyle } from '$lib/ui/theme/palettes';

	/** What is over a note (NoteTop.kt): the way back, the project it is in after its space, its open tasks, its lock and its menu. */
	let {
		space,
		projects,
		project,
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
		project: Project | null;
		locked: boolean;
		openTasks: number;
		menu: () => MenuEntry[];
		onback: () => void;
		onproject: (id: ProjectId | null) => void;
		onnewproject: () => void;
		onlock: () => void;
		ontasks?: () => void;
	} = $props();

	let picking = $state<{ anchor: HTMLElement; keys: boolean } | null>(null);
	let more = $state.raw<ContextMenuState | null>(null);
	const name = $derived(project ? `#${projectSlug(project.name)}` : null);
</script>

<header style={space ? spaceStyle(space) : undefined}>
	<button class="round" aria-label="Back to the notes" title="Back (Esc)" onclick={onback}><Icon name="back" size={21} /></button>
	<!-- where it is, as the path of the other pages -->
	<button
		class="where"
		aria-label={`Project: ${name ?? 'none'}${space ? `, in ${space.name}` : ''}`}
		title="Project"
		aria-haspopup="menu"
		aria-expanded={picking != null}
		onclick={(e) => (picking = picking ? null : { anchor: e.currentTarget, keys: e.detail === 0 })}
	>
		{#if space}<SpaceIcon {space} size={16} /><span class="space">{space.name}</span><span class="sep" aria-hidden="true">/</span>{/if}
		<span class="project" class:none={!name}>{name ?? 'No project'}</span>
		<Icon name="chevronDown" size={16} />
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
		label="Project"
		keys={picking.keys}
		choices={[
			...[null, ...projects].map((p) => ({
				label: p ? `#${projectSlug(p.name)}` : 'No project',
				on: p?.id === project?.id,
				quiet: p == null,
				onpick: () => {
					picking = null;
					if (p?.id !== project?.id) onproject(p?.id ?? null);
				}
			})),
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
		/* as wide as the lists' header, in the middle */
		padding: 14px max(14px, calc((100% - 860px) / 2)) 4px;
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
		background: var(--tint);
		color: var(--ink);
	}
	.where {
		flex: 0 1 auto;
		margin-right: auto;
		min-width: 0;
		height: 40px;
		padding: 0 10px;
		border-radius: 10px;
		color: var(--muted);
		font-size: 15px;
		display: flex;
		align-items: center;
		gap: 7px;
	}
	.where > :global(svg) {
		flex: none;
	}
	.space,
	.project {
		min-width: 0;
		overflow: hidden;
		text-overflow: ellipsis;
		white-space: nowrap;
	}
	/* the project stays whole as long as it can */
	.space {
		flex-shrink: 4;
	}
	.sep {
		color: var(--faint);
	}
	.project {
		color: var(--ink);
		font-weight: 600;
	}
	.none {
		color: var(--muted);
		font-weight: 500;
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
		.where,
		.tasks {
			height: 44px;
		}
	}
</style>
