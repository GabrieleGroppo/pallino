<script lang="ts">
	import { onDestroy, tick } from 'svelte';
	import { goto } from '$app/navigation';
	import { page } from '$app/state';
	import type { SpaceId } from '$lib/data/ids';
	import { MAX_PROJECTS, type Project } from '$lib/data/projects/Project';
	import { MAX_SPACES, type Person, type Space } from '$lib/data/spaces/Space';
	import SpaceSharing from '$lib/ui/cloud/SpaceSharing.svelte';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { sectionHref, spacesHref } from '$lib/ui/navigation';
	import { phone } from '$lib/ui/phone.svelte';
	import FolderGlyph from '$lib/ui/shell/FolderGlyph.svelte';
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

	// ---- the list in another order: a space dragged by its handle, or moved a step with ↑ and ↓ on it ----
	/** The order shown while it is being written (and while dragging), until the spaces read come in that order. */
	let order = $state<SpaceId[] | null>(null);
	const shown = $derived(order ? order.flatMap((id) => s.spaces.find((x) => x.id === id) ?? []) : s.spaces);
	$effect(() => {
		if (order && dragId == null && s.spaces.map((x) => x.id).join() === order.join()) order = null;
	});
	/** Each move is written after the one before it, as it reads the order that one left. */
	let writing: Promise<void> = Promise.resolve();

	/** [id] to [to] in the order shown, at once, and written. */
	function place(id: SpaceId, to: number) {
		const ids = shown.map((x) => x.id);
		const from = ids.indexOf(id);
		if (from < 0 || to < 0 || to >= ids.length || from === to) return;
		ids.splice(to, 0, ...ids.splice(from, 1));
		order = ids;
		writing = writing.then(() => vm.move(from, to));
	}

	function onHandleKey(e: KeyboardEvent, id: SpaceId) {
		if (e.key !== 'ArrowUp' && e.key !== 'ArrowDown') return;
		e.preventDefault();
		place(id, shown.findIndex((x) => x.id === id) + (e.key === 'ArrowDown' ? 1 : -1));
		void tick().then(() => document.querySelector<HTMLButtonElement>(`button[data-handle="${id}"]`)?.focus());
	}

	let dragId = $state<SpaceId | null>(null);
	let dragFrom = -1;
	let offset = $state(0);
	let lastY = 0;
	let list = $state<HTMLElement>();
	/** A row's height and the gap under it: how far the dragged one goes to take its place. */
	const heights = new Map<string, number>();

	function startDrag(e: PointerEvent, id: SpaceId) {
		if (e.button !== 0) return;
		e.preventDefault();
		(e.currentTarget as HTMLElement).setPointerCapture(e.pointerId);
		const gap = list ? parseFloat(getComputedStyle(list).rowGap) || 0 : 0;
		for (const row of list?.querySelectorAll<HTMLElement>('[data-space]') ?? []) heights.set(row.dataset.space!, row.offsetHeight + gap);
		order = shown.map((x) => x.id);
		dragId = id;
		dragFrom = order.indexOf(id);
		offset = 0;
		lastY = e.clientY;
	}

	/** The dragged row follows the pointer; past half of the one beside it, they change places. */
	function drag(e: PointerEvent) {
		if (dragId == null || !order) return;
		offset += e.clientY - lastY;
		lastY = e.clientY;
		const ids = [...order];
		for (;;) {
			const i = ids.indexOf(dragId);
			const down = offset > 0;
			const j = down ? i + 1 : i - 1;
			const h = j < 0 || j >= ids.length ? 0 : (heights.get(ids[j]) ?? 0);
			if (h === 0 || Math.abs(offset) < h / 2) break;
			[ids[i], ids[j]] = [ids[j], ids[i]];
			offset += down ? -h : h;
		}
		if (ids.join() !== order.join()) order = ids;
	}

	function endDrag() {
		if (dragId == null || !order) return;
		const to = order.indexOf(dragId);
		const from = dragFrom;
		dragId = null;
		offset = 0;
		if (to !== from && to >= 0) writing = writing.then(() => vm.move(from, to));
		else order = null;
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
					only={s.spaces.length === 1}
					onsave={(patch) => save(space, patch)}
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
				{#if !phone.current}
				<header>
					<div>
						<h1>Spaces</h1>
						{#if s.loaded}<p>{s.spaces.length} of {MAX_SPACES} spaces</p>{/if}
					</div>
					{#if s.loaded && s.spaces.length < MAX_SPACES}
						<button class="new" onclick={openNewSpace}><Icon name="plus" size={18} />New space</button>
					{/if}
				</header>
				{/if}
				<nav aria-label="Spaces" class="spaces" bind:this={list}>
					{#each shown as space (space.id)}
						{@const counts = shellVm.uiState.spaces.find((row) => row.space.id === space.id)?.counts}
						{@const projects = projectsOf(space.id).length}
						{@const shared = sharedOf(space.id)}
						<div
							class="row"
							class:dragging={dragId === space.id}
							data-space={space.id}
							style:transform={dragId === space.id ? `translateY(${offset}px)` : null}
						>
						{#if phone.current}
							<!-- a folder, as in the path: a tap goes into it; what it is made of is behind the gear -->
							<a class="open" href={sectionHref('tasks', { space: space.id, project: null })} aria-label={space.name} style={spaceStyle(space)}>
								<FolderGlyph {space} />
								<span class="info">
									<strong>{space.name}</strong>
									{#if counts}<span>{counts.tasks} open · {counts.notes}&nbsp;{counts.notes === 1 ? 'note' : 'notes'} · {projects}&nbsp;{projects === 1 ? 'project' : 'projects'}</span>{/if}
									{#if shared?.role === 'member'}<span>Owned by @{shared.owner ?? '…'}</span>{/if}
								</span>
							</a>
							<a class="gear" href={spacesHref(space.id)} aria-label={`${space.name}: settings`}><Icon name="settings" size={20} /></a>
						{:else}
						<a href={spacesHref(space.id)} aria-label={space.name} style={spaceStyle(space)}>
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
						{/if}
						{#if shown.length > 1}
							<button
								class="handle"
								data-handle={space.id}
								aria-label={`Move ${space.name}`}
								title="Drag to move (↑ ↓)"
								onpointerdown={(e) => startDrag(e, space.id)}
								onpointermove={drag}
								onpointerup={endDrag}
								onpointercancel={endDrag}
								onkeydown={(e) => onHandleKey(e, space.id)}><Icon name="grip" size={18} /></button
							>
						{/if}
						</div>
					{/each}
				</nav>
				{#if phone.current && s.loaded && s.spaces.length < MAX_SPACES}
					<button class="new-row" onclick={openNewSpace}><Icon name="plus" size={20} />New space</button>
				{/if}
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
	.row { display: flex; align-items: center; gap: 6px; min-width: 0; }
	.row.dragging { position: relative; z-index: 1; }
	.row.dragging a { box-shadow: 0 10px 28px color-mix(in srgb, var(--text) 16%, transparent); border-color: var(--main); }
	.handle {
		flex: none;
		width: 40px;
		height: 44px;
		display: grid;
		place-items: center;
		border: 0;
		border-radius: 10px;
		background: none;
		color: var(--text);
		opacity: .5;
		cursor: grab;
		touch-action: none;
	}
	.handle:hover, .handle:focus-visible { opacity: 1; background: color-mix(in srgb, var(--text) 8%, transparent); }
	.row.dragging .handle { cursor: grabbing; opacity: 1; }
	a {
		flex: 1;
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
	@media (max-width: 860px) {
		.scroll { scrollbar-gutter: auto; scrollbar-width: none; }
		.content { padding: 14px 0 32px; }
		.spaces { gap: 8px; }
		.row { gap: 0; }
		.open {
			--glyph: 36px;
			gap: 14px;
			min-height: 66px;
			padding: 10px 14px;
			border-color: color-mix(in srgb, var(--main) 18%, var(--line));
			background: color-mix(in srgb, var(--main) 6%, var(--surface));
			font-size: 12.5px;
		}
		.open:active { background: color-mix(in srgb, var(--main) 12%, var(--surface)); }
		.info { gap: 2px; }
		strong { font-size: 16px; }
		.gear {
			flex: none;
			justify-content: center;
			width: 44px;
			height: 48px;
			margin-left: 4px;
			padding: 0;
			border: 0;
			background: none;
		}
		.handle { width: 32px; margin-right: -8px; }
		.new-row {
			display: flex;
			align-items: center;
			gap: 14px;
			width: 100%;
			min-height: 56px;
			margin-top: 8px;
			padding: 0 21px;
			border: 1px dashed var(--handle);
			border-radius: 12px;
			background: none;
			color: var(--muted);
			font-size: 15px;
			font-weight: 550;
			text-align: left;
		}
		.new-row:active { background: var(--chip); }
	}
</style>
