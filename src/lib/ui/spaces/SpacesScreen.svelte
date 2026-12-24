<script lang="ts">
	import { onDestroy, tick } from 'svelte';
	import { goto } from '$app/navigation';
	import { page } from '$app/state';
	import type { SpaceId } from '$lib/data/ids';
	import { MAX_PROJECTS, type Project } from '$lib/data/projects/Project';
	import { MAX_SPACES, type Person, type Space } from '$lib/data/spaces/Space';
	import SpaceSharing from '$lib/ui/cloud/SpaceSharing.svelte';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { placeHref, spacesHref } from '$lib/ui/navigation';
	import { phone } from '$lib/ui/phone.svelte';
	import Page from '$lib/ui/shell/Page.svelte';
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
		// If a space is deleted here or on another device, go back to the list.
		if (asked && s.loaded && !selected) void goto(spacesHref(), { replace: true });
	});

	const sharedOf = (id: SpaceId) => s.shared.find((x) => x.spaceId === id) ?? null;
	const projectsOf = (id: SpaceId) => s.projects.filter((p) => p.space === id);

	let deleting = $state<Space | null>(null);
	let editing = $state<{ space: SpaceId; person: Person } | null>(null);

	async function save(space: Space, patch: Partial<Space>): Promise<boolean> {
		// someone else's space: its colour and shape are for this account alone
		if (patch.palette != null && sharedOf(space.id)?.role === 'member') {
			const ok = await vm.setLook(space.id, patch.palette);
			if (!ok) toast('It wasn’t saved');
			return ok;
		}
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

	const many = (n: number, one: string, more = `${one}s`) => `${n} ${n === 1 ? one : more}`;
	function held(space: Space): string {
		const projects = projectsOf(space.id).length;
		return [
			`${shellVm.countIn('tasks', space.id)} to do`,
			many(shellVm.countIn('notes', space.id), 'note'),
			...(projects > 0 ? [many(projects, 'project')] : []),
			...(space.people.length > 0 ? [many(space.people.length, 'person', 'people')] : [])
		].join(' · ');
	}

	// ---- the list in another order: a space dragged by its handle, or moved a step with ↑ and ↓ on it (their buttons on a phone) ----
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

{#key asked}
	<Page
		title={selected?.name ?? 'Spaces'}
		crumbs={[{ label: 'you', href: '/you' }, { label: 'spaces', href: spacesHref() }, ...(selected ? [{ label: selected.name, space: selected }] : [])]}
		said={selected ? '' : s.loaded ? `${s.spaces.length} of ${MAX_SPACES}` : ''}
	>
		{#snippet actions()}
			{#if !asked && s.loaded && s.spaces.length < MAX_SPACES}
				<button class="pill new" onclick={openNewSpace}><Icon name="plus" size={18} />New space</button>
			{/if}
		{/snippet}
		{#if selected}
			{@const space = selected}
			{@const member = sharedOf(space.id)?.role === 'member'}
			<nav class="open-in" aria-label={`Open ${space.name}`}>
				<a class="pill" href={placeHref('tasks', { space: space.id, tag: null })}>{shellVm.countIn('tasks', space.id)} to do</a>
				<a class="pill" href={placeHref('notes', { space: space.id, tag: null })}>{many(shellVm.countIn('notes', space.id), 'note')}</a>
			</nav>
			<SpaceCard
				{space}
				others={s.spaces.filter((x) => x.id !== space.id)}
				projects={projectsOf(space.id)}
				locked={member}
				look={!member ? 'free' : sharedOf(space.id)?.ownLook ? 'mine' : 'theirs'}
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
			<ul bind:this={list}>
				{#each shown as space, i (space.id)}
					{@const shared = sharedOf(space.id)}
					<li class:dragging={dragId === space.id} data-space={space.id} style={spaceStyle(space)} style:transform={dragId === space.id ? `translateY(${offset}px)` : null}>
						<a href={spacesHref(space.id)} aria-label={space.name}>
							<SpaceIcon {space} size={26} />
							<span class="info">
								<strong>{space.name}</strong>
								<span>{held(space)}{shared?.role === 'member' ? ` · from @${shared.owner ?? '…'}` : ''}</span>
							</span>
						</a>
						{#if shown.length > 1}
							{#if phone.current}
								<button class="step" aria-label={`Move ${space.name} up`} disabled={i === 0} onclick={() => place(space.id, i - 1)}><Icon name="arrowUp" size={18} /></button>
								<button class="step" aria-label={`Move ${space.name} down`} disabled={i === shown.length - 1} onclick={() => place(space.id, i + 1)}><Icon name="arrowDown" size={18} /></button>
							{:else}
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
						{/if}
					</li>
				{/each}
			</ul>
		{/if}
	</Page>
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
	.new {
		background: var(--accent);
		color: var(--on-accent);
	}
	.new:hover {
		background: var(--accent);
		filter: brightness(1.12);
	}
	.open-in {
		display: flex;
		gap: 8px;
	}
	ul {
		list-style: none;
		margin: 0 -12px;
		padding: 0;
		display: flex;
		flex-direction: column;
		gap: 2px;
	}
	li {
		display: flex;
		align-items: center;
		border-radius: 16px;
		background: var(--surface);
	}
	li.dragging {
		position: relative;
		z-index: 1;
		box-shadow: 0 10px 28px color-mix(in srgb, var(--text) 16%, transparent);
	}
	li a {
		flex: 1;
		min-width: 0;
		min-height: 64px;
		padding: 8px 12px;
		border-radius: 16px;
		text-decoration: none;
		display: flex;
		align-items: center;
		gap: 16px;
	}
	li a:hover {
		background: var(--chip);
	}
	.info {
		flex: 1;
		min-width: 0;
		display: flex;
		flex-direction: column;
	}
	.info > * {
		overflow: hidden;
		text-overflow: ellipsis;
		white-space: nowrap;
	}
	.info span {
		font-size: 14px;
		color: var(--muted);
	}
	strong {
		font-size: 16.5px;
		font-weight: 600;
	}
	.handle,
	.step {
		flex: none;
		width: 40px;
		height: 48px;
		border: 0;
		padding: 0;
		border-radius: 12px;
		background: none;
		color: var(--muted);
		display: grid;
		place-items: center;
	}
	.handle {
		cursor: grab;
		touch-action: none;
	}
	.handle:hover,
	.step:hover:enabled {
		background: var(--chip);
		color: var(--text);
	}
	.step:disabled {
		opacity: 0.3;
	}
	.dragging .handle {
		cursor: grabbing;
	}
</style>
