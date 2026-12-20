<script lang="ts">
	import { onDestroy } from 'svelte';
	import { goto } from '$app/navigation';
	import { page } from '$app/state';
	import type { SpaceId } from '$lib/data/ids';
	import { MAX_PROJECTS, type Project } from '$lib/data/projects/Project';
	import { MAX_SPACES, type Person, type Space } from '$lib/data/spaces/Space';
	import SpaceSharing from '$lib/ui/cloud/SpaceSharing.svelte';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { spacesHref } from '$lib/ui/navigation';
	import WorkspaceBar from '$lib/ui/shell/WorkspaceBar.svelte';
	import { spaceStyle } from '$lib/ui/theme/palettes';
	import SpaceIcon from './SpaceIcon.svelte';
	import { shell } from '$lib/ui/context';
	import DeleteSpaceDialog from './DeleteSpaceDialog.svelte';
	import PersonDialog from './PersonDialog.svelte';
	import SpaceCard from './SpaceCard.svelte';
	import { SpacesViewModel, openKey } from './SpacesViewModel.svelte';

	const { app, toast, openNewSpace, vm: shellVm } = shell();
	const vm = new SpacesViewModel(app);
	onDestroy(() => vm.dispose());
	const s = $derived(vm.uiState);
	const asked = $derived(page.url.searchParams.get('space'));
	const index = $derived(s.spaces.findIndex((space) => space.id === asked));
	const selected = $derived(s.spaces[index]);
	$effect(() => {
		// If a space is deleted here or on another device, return to its parent folder.
		if (asked && s.loaded && !selected) void goto(spacesHref(), { replaceState: true });
	});

	const sharedOf = (id: SpaceId) => s.shared.find((x) => x.spaceId === id) ?? null;
	const projectsOf = (id: SpaceId) => s.projects.filter((p) => p.space === id);

	let deleting = $state<Space | null>(null);
	let editing = $state<{ space: SpaceId; person: Person } | null>(null);

	async function save(space: Space, patch: Partial<Space>): Promise<boolean> {
		const ok = await vm.update({ ...space, ...patch });
		if (!ok) toast(patch.name?.trim() === '' ? 'A space needs a name' : patch.name != null ? 'Another space has that name' : 'It wasn’t saved');
		return ok;
	}

	async function renameProject(p: Project, name: string): Promise<boolean> {
		const ok = await vm.renameProject(p.id, name);
		if (!ok) toast(name.trim() === '' ? 'A project needs a name' : 'This space has a project with that name');
		return ok;
	}

	async function deleteProject(p: Project) {
		const entry = await vm.deleteProject(p.id);
		if (entry != null) toast(`Deleted “${p.name}”`, () => void vm.putBack(entry));
	}

	async function deleteSpace(space: Space, moveTo: SpaceId | null) {
		const entry = await vm.delete(space.id, moveTo);
		if (entry != null) toast(`Deleted “${space.name}”`, () => void vm.putBack(entry));
	}
</script>

<svelte:head><title>{selected?.name ?? 'Spaces'} · Pallino</title></svelte:head>

<WorkspaceBar section="home" utility="spaces" scope={{ space: selected?.id ?? null, project: null }} />

{#key asked}
	<div class="scroll">
		<div class="content">
			{#if selected}
				{@const space = selected}
				<SpaceCard
					{space}
					projects={projectsOf(space.id)}
					locked={sharedOf(space.id)?.role === 'member'}
					first={index === 0}
					last={index === s.spaces.length - 1}
					onsave={(patch) => save(space, patch)}
					onmove={(by) => void vm.move(index, index + by)}
					ondelete={() => (deleting = space)}
					onaddperson={(name) => void vm.addPerson(space.id, { name, role: '' }).then((ok) => !ok && toast('Someone here has that name'))}
					oneditperson={(person) => (editing = { space: space.id, person })}
					onremoveperson={(person) => void vm.removePerson(space.id, person.name)}
					onaddproject={(name) =>
						void vm.addProject(space.id, name).then((ok) => !ok && toast(`Up to ${MAX_PROJECTS} projects in a space: delete one to make a new one`))}
					onrenameproject={renameProject}
					onprojecticon={(p, icon) => void vm.setProjectIcon(p.id, icon)}
					ondeleteproject={(p) => void deleteProject(p)}
				>
					{#snippet sharing()}<SpaceSharing {space} shared={sharedOf(space.id)} />{/snippet}
				</SpaceCard>
			{:else if !asked}
				<header>
					<div>
						<h1>Spaces</h1>
						{#if s.loaded}<p>{s.spaces.length} of {MAX_SPACES} spaces</p>{/if}
					</div>
					{#if s.loaded && s.spaces.length < MAX_SPACES}
						<button class="new" onclick={openNewSpace}><Icon name="plus" size={18} />New space</button>
					{/if}
				</header>
				<nav aria-label="Spaces" class="spaces">
					{#each s.spaces as space (space.id)}
						{@const counts = shellVm.uiState.spaces.find((row) => row.space.id === space.id)?.counts}
						{@const projects = projectsOf(space.id).length}
						{@const shared = sharedOf(space.id)}
						<a href={spacesHref(space.id)} aria-label={space.name} style={spaceStyle(space)} data-space={space.id}>
							<span class="symbol"><SpaceIcon {space} size={29} /></span>
							<span class="info">
								<strong>{space.name}</strong>
								<span>{projects} {projects === 1 ? 'project' : 'projects'} · {space.people.length} {space.people.length === 1 ? 'person' : 'people'}</span>
								{#if shared?.role === 'member'}<span>Owned by @{shared.owner ?? '…'}</span>{/if}
							</span>
							{#if counts}
								<span class="stat"><Icon name="tasks" size={16} />{counts.tasks} open {counts.tasks === 1 ? 'task' : 'tasks'}</span>
								<span class="stat"><Icon name="notes" size={16} />{counts.notes} {counts.notes === 1 ? 'note' : 'notes'}</span>
							{/if}
							<Icon name="chevronRight" size={18} />
						</a>
					{/each}
				</nav>
			{/if}
		</div>
	</div>
{/key}

{#if deleting}
	{@const space = deleting}
	<DeleteSpaceDialog
		{space}
		spaces={s.spaces}
		shared={(sharedOf(space.id)?.members.length ?? 0) > 1}
		plan={(to) => vm.movePlan(space.id, to)}
		onclose={() => (deleting = null)}
		ondelete={(moveTo) => {
			// @const follows `deleting`: what it is now, before it goes
			const gone = space;
			deleting = null;
			void deleteSpace(gone, moveTo);
		}}
	/>
{/if}

{#if editing}
	{@const e = editing}
	<PersonDialog
		person={e.person}
		openTasks={s.openByPerson.get(openKey(e.space, e.person.name)) ?? 0}
		onsave={(p) => vm.updatePerson(e.space, e.person.name, p)}
		onremove={() => {
			const { space, person } = e;
			editing = null;
			void vm.removePerson(space, person.name);
		}}
		onclose={() => (editing = null)}
	/>
{/if}

<style>
	.scroll {
		flex: 1;
		min-height: 0;
		overflow-y: auto;
		scrollbar-gutter: stable both-edges;
	}
	.content {
		width: min(100% - var(--workspace-gutter) * 2, 900px);
		margin-inline: auto;
		padding: clamp(24px, 5vh, 58px) 0 42px;
	}
	header, .new, a, .stat {
		display: flex;
		align-items: center;
	}
	header { justify-content: space-between; gap: 12px; margin-bottom: 28px; }
	h1 {
		font: 560 clamp(31px, 4vw, 46px)/1.07 var(--display-font);
		letter-spacing: -.038em;
		margin: 0 0 8px;
	}
	p { margin: 0; color: var(--faint); font-size: 13px; }
	.new {
		gap: 6px;
		min-height: 37px;
		padding: 0 11px;
		border: 0;
		border-radius: 8px;
		background: var(--accent);
		color: var(--on-accent);
		font-size: 13px;
		font-weight: 570;
	}
	.new:hover { opacity: .88; }
	.spaces { display: grid; gap: 12px; }
	a {
		min-width: 0;
		gap: 18px;
		border: 1px solid var(--line);
		background: var(--workspace-toolbar);
		padding: 18px 22px;
		border-radius: 12px;
		color: var(--muted);
		text-decoration: none;
		font-size: 13px;
	}
	a:hover, a:focus-visible { background: var(--tint-faint); border-color: var(--main); }
	.symbol {
		display: grid;
		place-items: center;
		flex: none;
		width: 50px;
		height: 50px;
		border-radius: 12px;
		background: color-mix(in srgb, var(--main) 12%, var(--surface));
	}
	.info { flex: 1; display: grid; gap: 4px; min-width: 0; overflow-wrap: anywhere; }
	strong {
		color: var(--text);
		font-size: 18px;
		font-weight: 640;
		letter-spacing: -.022em;
	}
	.stat { gap: 7px; width: 110px; }
	@media (max-width: 660px) {
		header { margin-bottom: 21px; }
		a { padding: 14px 12px; gap: 12px; font-size: 12px; }
		strong { font-size: 16px; }
		.stat { display: none; }
		.symbol { width: 42px; height: 42px; }
	}
</style>
