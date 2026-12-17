<script lang="ts">
	import { onDestroy, tick } from 'svelte';
	import { page } from '$app/state';
	import type { SpaceId } from '$lib/data/ids';
	import { MAX_PROJECTS, type Project } from '$lib/data/projects/Project';
	import { MAX_SPACES, type Person, type Space } from '$lib/data/spaces/Space';
	import SpaceSharing from '$lib/ui/cloud/SpaceSharing.svelte';
	import Icon from '$lib/ui/components/Icon.svelte';
	import PageHeader from '$lib/ui/components/PageHeader.svelte';
	import { shell } from '$lib/ui/context';
	import DeleteSpaceDialog from './DeleteSpaceDialog.svelte';
	import PersonDialog from './PersonDialog.svelte';
	import SpaceCard from './SpaceCard.svelte';
	import { SpacesViewModel, openKey } from './SpacesViewModel.svelte';

	/** The spaces, one under the other: one is opened to change it, the others stay a line each. */
	const { app, toast, openNewSpace } = shell();
	const vm = new SpacesViewModel(app);
	onDestroy(() => vm.dispose());
	const s = $derived(vm.uiState);
	const loaded = $derived(s.loaded);

	/** The one open: the one the address says, or the only one there is. */
	let opened = $state<SpaceId | null>(null);
	const asked = $derived(page.url.searchParams.get('space') as SpaceId | null);
	$effect(() => {
		if (!asked || !loaded) return;
		opened = asked;
		void show(asked);
	});
	let list = $state<HTMLDivElement>();
	let known: Set<SpaceId> | null = null;
	$effect(() => {
		if (!s.loaded) return;
		const ids = s.spaces.map((x) => x.id);
		const before = known;
		known = new Set(ids);
		if (before == null) {
			if (ids.length === 1) opened = ids[0];
			return;
		}
		// one made now, from here: it opens
		const made = ids.find((id) => !before.has(id));
		if (made) {
			opened = made;
			void show(made);
		}
	});

	async function show(id: SpaceId) {
		await tick();
		list?.querySelector(`[data-space="${id}"]`)?.scrollIntoView({ block: 'nearest' });
	}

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

<PageHeader title="Spaces" subtitle={s.loaded ? `${s.spaces.length} of ${MAX_SPACES}` : ''} />

<div class="panel">
	<div class="scroll" bind:this={list}>
		{#each s.spaces as space, i (space.id)}
			<div data-space={space.id}>
				<SpaceCard
					{space}
					projects={projectsOf(space.id)}
					open={opened === space.id}
					ontoggle={() => (opened = opened === space.id ? null : space.id)}
					locked={sharedOf(space.id)?.role === 'member'}
					first={i === 0}
					last={i === s.spaces.length - 1}
					onsave={(patch) => save(space, patch)}
					onmove={(by) => void vm.move(i, i + by).then(() => show(space.id))}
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
			</div>
		{/each}
		{#if s.loaded && s.spaces.length < MAX_SPACES}
			<button class="new" onclick={openNewSpace}><Icon name="plus" size={20} />New space</button>
		{/if}
	</div>
</div>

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
		overflow-y: auto;
		padding: 30px max(28px, calc(50% - 380px)) 60px;
		scrollbar-width: thin;
		display: flex;
		flex-direction: column;
		gap: 12px;
	}
	.new {
		min-height: 64px;
		border: 1.5px dashed color-mix(in srgb, var(--outline) 45%, transparent);
		border-radius: 22px;
		background: none;
		color: var(--muted);
		display: flex;
		align-items: center;
		justify-content: center;
		gap: 10px;
		font-size: 15.5px;
		font-weight: 500;
		flex: none;
	}
	.new:hover {
		background: var(--chip);
		color: var(--text);
	}
	@media (max-width: 860px) {
		.scroll {
			padding: 22px 16px 40px;
			scrollbar-width: none;
		}
	}
</style>
