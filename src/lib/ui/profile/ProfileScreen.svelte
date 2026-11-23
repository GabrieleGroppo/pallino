<script lang="ts">
	import { onDestroy } from 'svelte';
	import type { SpaceId } from '$lib/data/ids';
	import { DAY_PART_ORDER, type DayPart, type ThemeMode } from '$lib/data/settings/AppSettings';
	import { MAX_PROJECTS } from '$lib/data/projects/Project';
	import { MAX_SPACES, type Space } from '$lib/data/spaces/Space';
	import { isoTime, parseIsoTime } from '$lib/logic/time';
	import ConfirmDialog from '$lib/ui/components/ConfirmDialog.svelte';
	import Icon from '$lib/ui/components/Icon.svelte';
	import PageHeader from '$lib/ui/components/PageHeader.svelte';
	import { shell } from '$lib/ui/context';
	import { download } from '$lib/ui/download';
	import { askNotificationPermission } from '$lib/ui/notify/reminders';
	import { phone } from '$lib/ui/phone.svelte';
	import { PALETTES, PALETTE_NAMES } from '$lib/ui/theme/palettes';
	import { ProfileViewModel } from './ProfileViewModel.svelte';
	import CloudSection from '$lib/ui/cloud/CloudSection.svelte';
	import SpaceSharing from '$lib/ui/cloud/SpaceSharing.svelte';
	import DeleteSpaceDialog from '$lib/ui/spaces/DeleteSpaceDialog.svelte';
	import PersonDialog from '$lib/ui/spaces/PersonDialog.svelte';
	import type { Person } from '$lib/data/spaces/Space';
	import { ME } from '$lib/data/tasks/Task';
	import type { SharedSpace } from '$lib/data/sync/local/SqliteSyncStore';

	const { app, toast, vm: shellVm } = shell();
	const vm = new ProfileViewModel(app);
	onDestroy(() => vm.dispose());
	const s = $derived(vm.uiState);

	// how each space is shared on Pallino Cloud, when the server shares
	let sharing = $state.raw<SharedSpace[]>([]);
	let sharingOn = $state(false);
	const stopSharing = app.cloud.observeSharing().subscribe((v) => (sharing = v));
	void app.cloud.capabilities().then((c) => (sharingOn = c?.sharing === true));
	onDestroy(stopSharing);
	// signed in, what is written here goes to the account: the demo would go to every device, Erase would come back
	let signedIn = $state(false);
	onDestroy(app.cloud.observeAccount().subscribe((a) => (signedIn = a.kind === 'signedIn')));
	const sharedOf = (id: SpaceId) => (sharingOn ? (sharing.find((x) => x.spaceId === id) ?? null) : null);
	const memberOf = (id: SpaceId) => sharedOf(id)?.role === 'member';

	let confirm = $state<null | { title: string; message: string; label: string; action: () => void }>(null);
	let backupInput = $state<HTMLInputElement>();
	let notesInput = $state<HTMLInputElement>();
	let notesSpace = $state<SpaceId | ''>('');
	let newPlace = $state('');
	let newPerson = $state<Record<string, string>>({});
	let newProject = $state<Record<string, string>>({});
	let busy = $state(false);
	let deleting = $state<Space | null>(null);
	let editingPerson = $state<{ space: SpaceId; person: Person } | null>(null);
	// open tasks per person, for People (as the phone shows "Prefect · 2 open tasks")
	let openByPerson = $state.raw<Map<string, number>>(new Map());
	onDestroy(
		app.tasks.observeTasks().subscribe((ts) => {
			const m = new Map<string, number>();
			for (const t of ts) if (!t.done && t.who && t.who !== ME) m.set(`${t.space}|${t.who}`, (m.get(`${t.space}|${t.who}`) ?? 0) + 1);
			openByPerson = m;
		})
	);

	const DAY_PART_LABEL: Record<DayPart, string> = { Morning: 'Morning', Afternoon: 'Afternoon', Evening: 'Evening' };
	const partKey = (p: DayPart) => (p === 'Morning' ? 'morning' : p === 'Afternoon' ? 'afternoon' : 'evening') as 'morning' | 'afternoon' | 'evening';

	async function run(label: string, f: () => Promise<string | void>) {
		busy = true;
		try {
			const msg = await f();
			if (msg) toast(msg);
		} catch (e) {
			toast(`${label}: ${String((e as Error).message ?? e)}`);
		} finally {
			busy = false;
		}
	}

	async function toggleReminders(on: boolean) {
		if (on && !(await askNotificationPermission())) {
			toast('The browser said no to notifications: allow them for this site in its settings');
			return;
		}
		await vm.update((x) => ({ ...x, webReminders: on }));
	}

	function saveSpace(space: Space, patch: Partial<Space>) {
		void vm.updateSpace({ ...space, ...patch }).then((ok) => {
			if (!ok) toast('Another space has that name');
		});
	}
</script>

<PageHeader
	title={phone.current ? shellVm.uiState.userName || 'Profile' : 'Profile'}
	subtitle={phone.current ? (shellVm.uiState.cloud ?? 'On this browser only') : 'Settings, spaces and your data'}
>
	{#snippet lead()}
		{#if phone.current}<span class="lead avatar">{shellVm.uiState.initials}</span>{/if}
	{/snippet}
	{#snippet rows()}
		{#if phone.current}
			<div class="stats">
				<div><b>{shellVm.uiState.counts.tasks}</b>open</div>
				<div><b>{shellVm.uiState.counts.notes}</b>{shellVm.uiState.counts.notes === 1 ? 'note' : 'notes'}</div>
				<div><b>{shellVm.uiState.spaces.length}</b>{shellVm.uiState.spaces.length === 1 ? 'space' : 'spaces'}</div>
			</div>
		{/if}
	{/snippet}
</PageHeader>

<div class="panel">
	<div class="scroll">
		<section>
			<h2>You</h2>
			<div class="row2">
				<label
					>First name<input
						value={s.settings.firstName}
						onchange={(e) => vm.update((x) => ({ ...x, firstName: e.currentTarget.value.trim() || x.firstName }))}
					/></label
				>
				<label>Last name<input value={s.settings.lastName} onchange={(e) => vm.update((x) => ({ ...x, lastName: e.currentTarget.value.trim() }))} /></label>
			</div>
		</section>

		<CloudSection />

		<section>
			<h2>Appearance</h2>
			<div class="seg" role="radiogroup" aria-label="Theme">
				{#each [['system', phone.current ? 'Like the phone' : 'Like the computer'], ['light', 'Light'], ['dark', 'Dark']] as [id, label] (id)}
					<button role="radio" aria-checked={s.settings.theme === id} onclick={() => vm.update((x) => ({ ...x, theme: id as ThemeMode }))}>{label}</button>
				{/each}
			</div>
			<label class="switch"
				>Low colour<input
					class="toggle"
					type="checkbox"
					checked={s.settings.lowColour}
					onchange={(e) => {
						// read now: the change is applied after a read of the settings, when the event is over
						const on = e.currentTarget.checked;
						void vm.update((x) => ({ ...x, lowColour: on }));
					}}
				/></label
			>
			<p class="help">Grey headers instead of the space's colour. Its name, dots and main buttons keep the colour.</p>
		</section>

		<section>
			<h2>Morning, afternoon, evening</h2>
			<p class="help">The time a task gets from “tomorrow morning”, “this afternoon”, “domani sera”.</p>
			<div class="row3">
				{#each DAY_PART_ORDER as part (part)}
					<label
						>{DAY_PART_LABEL[part]}<input
							type="time"
							value={isoTime(s.settings.dayParts[partKey(part)])}
							onchange={(e) => {
								const t = parseIsoTime(e.currentTarget.value);
								if (t != null) void vm.update((x) => ({ ...x, dayParts: { ...x.dayParts, [partKey(part)]: t } }));
							}}
						/></label
					>
				{/each}
			</div>
		</section>

		<section>
			<h2>Reminders</h2>
			<label class="switch"
				><span>Show reminders on this {phone.current ? 'phone' : 'computer'} while Pallino is open</span><input
					class="toggle"
					type="checkbox"
					checked={s.settings.webReminders}
					onchange={(e) => toggleReminders(e.currentTarget.checked)}
				/></label
			>
			<label
				>For a task with a time<select
					value={s.settings.reminderLead == null ? 'off' : String(s.settings.reminderLead)}
					onchange={(e) => vm.update((x) => ({ ...x, reminderLead: e.currentTarget.value === 'off' ? null : Number(e.currentTarget.value) }))}
				>
					<option value="0">At its time</option>
					<option value="10">10 min before</option>
					<option value="30">30 min before</option>
					<option value="60">1 h before</option>
					<option value="off">No reminder</option>
				</select></label
			>
			<p class="help">
				Browsers show notifications only while they are open. The reminders you can count on stay on the phone; with an account, the server
				will send them here too.
			</p>
		</section>

		<section id="spaces">
			<h2>Spaces</h2>
			{#each s.spaces as space, i (space.id)}
				<div class="space-card" style:--c={PALETTES[space.palette]?.main ?? PALETTES[0].main}>
					<div class="space-head">
						<input
							class="space-name"
							value={space.name}
							aria-label="Space name"
							disabled={memberOf(space.id)}
							onchange={(e) => saveSpace(space, { name: e.currentTarget.value })}
						/>
						<div class="colours" role="radiogroup" aria-label="Colour" class:locked={memberOf(space.id)}>
							{#each PALETTES as p, pi (pi)}
								<button
									role="radio"
									aria-checked={space.palette === pi}
									aria-label={PALETTE_NAMES[pi]}
									title={PALETTE_NAMES[pi]}
									style:background={p.main}
									disabled={memberOf(space.id)}
									onclick={() => saveSpace(space, { palette: pi })}
								></button>
							{/each}
						</div>
						<button class="icon" aria-label="Move up" disabled={i === 0} onclick={() => vm.moveSpace(i, i - 1)}><Icon name="chevronUp" size={18} /></button>
						<button class="icon" aria-label="Move down" disabled={i === s.spaces.length - 1} onclick={() => vm.moveSpace(i, i + 1)}
							><Icon name="chevronDown" size={18} /></button
						>
						{#if !memberOf(space.id)}
							<button
								class="icon danger"
								aria-label={`Delete ${space.name}`}
								disabled={s.spaces.length <= 1}
								onclick={() => (deleting = space)}><Icon name="trash" size={18} /></button
							>
						{/if}
					</div>
					<label
						>What matters here<textarea
							rows="2"
							disabled={memberOf(space.id)}
							value={space.prompt}
							placeholder="The thesis comes first. Exams matter in the weeks before them."
							onchange={(e) => saveSpace(space, { prompt: e.currentTarget.value })}
						></textarea></label
					>
					<SpaceSharing {space} shared={sharedOf(space.id)} />
					<div class="people">
						<span class="label">People</span>
						{#each space.people as p (p.name)}
							<span class="chip"
								><button class="person" aria-label={`Edit ${p.name}`} onclick={() => (editingPerson = { space: space.id, person: p })}
									>{p.name}{p.role ? ` · ${p.role}` : ''}</button
								><button aria-label={`Remove ${p.name}`} onclick={() => vm.removePerson(space.id, p.name)}>×</button></span
							>
						{/each}
						<form
							onsubmit={(e) => {
								e.preventDefault();
								const name = (newPerson[space.id] ?? '').trim();
								if (name) void vm.addPerson(space.id, { name, role: '' }).then((ok) => !ok && toast('Someone here has that name'));
								newPerson = { ...newPerson, [space.id]: '' };
							}}
						>
							<input
								class="small"
								placeholder="Add a person"
								aria-label="Add a person"
								value={newPerson[space.id] ?? ''}
								oninput={(e) => (newPerson = { ...newPerson, [space.id]: e.currentTarget.value })}
							/>
						</form>
					</div>
					<div class="people">
						<span class="label">Projects</span>
						{#each s.projects.filter((p) => p.space === space.id) as p (p.id)}
							<span class="chip"
								><input
									class="inline"
									value={p.name}
									aria-label="Project name"
									onchange={(e) => {
										const field = e.currentTarget;
										const typed = field.value;
										void vm.renameProject(p.id, typed).then((ok) => {
											if (ok) return;
											// an empty name, or one the space has: the project keeps its own
											field.value = p.name;
											toast(typed.trim() === '' ? 'A project needs a name' : 'This space has a project with that name');
										});
									}}
								/><button
									aria-label={`Delete ${p.name}`}
									onclick={() =>
										void vm.deleteProject(p.id).then((entry) => {
											if (entry != null) toast(`Deleted “${p.name}”`, () => void vm.putBack(entry));
										})}>×</button
								></span
							>
						{/each}
						<form
							onsubmit={(e) => {
								e.preventDefault();
								const name = (newProject[space.id] ?? '').trim();
								if (name) void vm.addProject(space.id, name).then((ok) => !ok && toast(`Up to ${MAX_PROJECTS} projects in a space: delete one to make a new one`));
								newProject = { ...newProject, [space.id]: '' };
							}}
						>
							<input
								class="small"
								placeholder="Add a project"
								aria-label="Add a project"
								value={newProject[space.id] ?? ''}
								oninput={(e) => (newProject = { ...newProject, [space.id]: e.currentTarget.value })}
							/>
						</form>
					</div>
				</div>
			{/each}
			{#if s.spaces.length < MAX_SPACES}
				<button
					class="secondary"
					onclick={() => {
						const used = new Set(s.spaces.map((x) => x.palette));
						void vm.addSpace('New space', Math.max(0, PALETTES.findIndex((_, i) => !used.has(i))));
					}}><Icon name="plus" size={18} />New space</button
				>
			{/if}
		</section>

		<section>
			<h2>Known locations</h2>
			<p class="help">“at the main library” in a task finds them, even with more words.</p>
			<div class="people">
				{#each s.places as p (p.id)}
					<span class="chip">{p.name}<button aria-label={`Remove ${p.name}`} onclick={() => vm.removePlace(p.id)}>×</button></span>
				{/each}
				<form
					onsubmit={(e) => {
						e.preventDefault();
						void vm.addPlace(newPlace);
						newPlace = '';
					}}
				>
					<input class="small" placeholder="Add a place" aria-label="Add a place" bind:value={newPlace} />
				</form>
			</div>
		</section>

		<section>
			<h2>Your data</h2>
			<div class="buttons">
				<button
					class="secondary"
					disabled={busy}
					onclick={() =>
						run('Backup', async () => {
							const b = await vm.backup();
							download(b.name, b.text, 'application/json');
							return 'Backup saved';
						})}><Icon name="download" size={18} />Save a backup</button
				>
				<button class="secondary" disabled={busy} onclick={() => backupInput?.click()}><Icon name="upload" size={18} />Import a backup…</button>
				{#each [['md', 'All notes as Markdown (.zip)'], ['pallino', 'All notes as .pallino (.zip)']] as const as [format, label] (format)}
					<button
						class="secondary"
						disabled={busy}
						title={format === 'md' ? 'For other apps: the title and the text, without highlight and underline' : 'To keep everything: project, tags and linked tasks too'}
						onclick={() =>
							run('Export', async () => {
								const z = await vm.exportNotes(format);
								download(z.name, z.bytes, 'application/zip');
								return 'Notes saved';
							})}><Icon name="download" size={18} />{label}</button
					>
				{/each}
				<span class="import">
					<select bind:value={notesSpace} aria-label="Space for imported notes">
						{#each s.spaces as sp (sp.id)}<option value={sp.id}>{sp.name}</option>{/each}
					</select>
					<button class="secondary" disabled={busy} onclick={() => notesInput?.click()}><Icon name="upload" size={18} />Import notes…</button>
				</span>
			</div>
			<p class="help">
				A backup is the same file the phone writes (Profile → Backup there): it moves everything between the two. Notes import from .md,
				.pallino and .zip files.
			</p>
			<input
				bind:this={backupInput}
				type="file"
				accept=".json,application/json"
				hidden
				onchange={async (e) => {
					const f = e.currentTarget.files?.[0];
					e.currentTarget.value = '';
					if (!f) return;
					const text = await f.text();
					confirm = {
						title: 'Import this backup?',
						message:
							'It is added to what is here, as on the phone: its spaces and projects join yours by name, and nothing here changes or goes. What is already here is not added twice.' +
							(signedIn ? ' Signed in, what it adds goes to your Pallino Cloud account too.' : ''),
						label: 'Import',
						action: () =>
							run('Restore', async () => {
								const r = await vm.restore(text);
								return `Added ${r.tasks} tasks and ${r.notes} notes`;
							})
					};
				}}
			/>
			<input
				bind:this={notesInput}
				type="file"
				accept=".md,.markdown,.txt,.pallino,.zip"
				multiple
				hidden
				onchange={async (e) => {
					const list = [...(e.currentTarget.files ?? [])];
					e.currentTarget.value = '';
					const space = (notesSpace || s.spaces[0]?.id) as SpaceId;
					if (list.length === 0 || !space) return;
					await run('Import', async () => {
						const files = await Promise.all(list.map(async (f) => ({ name: f.name, bytes: new Uint8Array(await f.arrayBuffer()) })));
						const n = await vm.importNotes(files, space);
						return `Imported ${n} ${n === 1 ? 'note' : 'notes'}`;
					});
				}}
			/>
			<div class="buttons">
				<a class="secondary" href="/trash"><Icon name="trash" size={18} />Trash</a>
				<button
					class="secondary"
					disabled={busy}
					onclick={() =>
						(confirm = {
							title: 'Add the demo?',
							message:
								'The demo is added to what is here, its dates counting from today; its spaces join yours by name. Your preferences stay.' +
								(signedIn ? ' Signed in, it goes to your Pallino Cloud account and your other devices too.' : ''),
							label: 'Add the demo',
							action: () =>
								run('Demo', async () => {
									const r = await vm.loadDemo();
									return `Added ${r.tasks} tasks and ${r.notes} notes`;
								})
						})}>Add the demo</button
				>
				<button
					class="secondary danger"
					disabled={busy}
					onclick={() =>
						(confirm = {
							title: 'Erase everything?',
							message: signedIn
								? 'Tasks, notes, spaces and preferences go from this browser, and it signs out of Pallino Cloud: the account and what it keeps stay, and come back if you sign in again.'
								: 'Tasks, notes, spaces and preferences go, from this browser. The phone keeps its own.',
							label: 'Erase',
							action: () => run('Erase', async () => void (await vm.erase()))
						})}>Erase everything</button
				>
			</div>
		</section>

		{#if s.storage}
			<section>
				<h2>Storage</h2>
				<dl>
					<dt>Where</dt>
					<dd>{s.storage.where}</dd>
					<dt>Kept by the browser</dt>
					<dd>
						{s.storage.persisted ? 'Yes: it is not cleared to free space' : 'Not yet'}
						{#if !s.storage.persisted}<button class="link" onclick={() => vm.askPersistence()}>Ask to keep it</button>{/if}
					</dd>
					{#if s.storage.usage != null}<dt>Used</dt>
						<dd>{(s.storage.usage / 1024 / 1024).toFixed(1)} MB</dd>{/if}
					<dt>This tab</dt>
					<dd>{s.storage.leader ? 'Holds the database' : 'Uses the database of another Pallino tab'}</dd>
					<dt>SQLite</dt>
					<dd>{s.storage.sqlite}</dd>
				</dl>
				<p class="help">
					Clearing this site's data in the browser erases what is here. Keep a backup, or sign in to Pallino Cloud. Firefox on Linux doesn't install
					web apps yet: Pallino works in a tab, or with the PWAsForFirefox extension.
				</p>
			</section>
		{/if}
	</div>
</div>

{#if deleting}
	{@const sp = deleting}
	<DeleteSpaceDialog
		space={sp}
		spaces={s.spaces}
		shared={(sharedOf(sp.id)?.members.length ?? 0) > 1}
		plan={(to) => vm.movePlan(sp.id, to)}
		onclose={() => (deleting = null)}
		ondelete={(moveTo) => {
			// @const follows `deleting`: what it is now, before it goes
			const { id, name } = sp;
			deleting = null;
			void run('Delete', async () => {
				const entry = await vm.deleteSpace(id, moveTo);
				if (entry == null) return undefined;
				toast(`Deleted “${name}”`, () => void vm.putBack(entry));
				return undefined;
			});
		}}
	/>
{/if}

{#if editingPerson}
	{@const e = editingPerson}
	<PersonDialog
		person={e.person}
		openTasks={openByPerson.get(`${e.space}|${e.person.name}`) ?? 0}
		onsave={(p) => vm.updatePerson(e.space, e.person.name, p)}
		onremove={() => {
			const { space, person } = e;
			editingPerson = null;
			void vm.removePerson(space, person.name);
		}}
		onclose={() => (editingPerson = null)}
	/>
{/if}

{#if confirm}
	<ConfirmDialog
		open
		title={confirm.title}
		message={confirm.message}
		choices={[{ label: confirm.label, danger: true, action: confirm.action }]}
		onclose={() => (confirm = null)}
	/>
{/if}

<style>
	.scroll {
		flex: 1;
		overflow-y: auto;
		padding: 30px max(28px, calc(50% - 380px)) 60px;
		scrollbar-width: thin;
	}
	section {
		margin-bottom: 36px;
		display: flex;
		flex-direction: column;
		gap: 12px;
		scroll-margin-top: 20px;
	}
	h2 {
		margin: 0;
		font-size: 18px;
	}
	.avatar {
		width: 68px;
		height: 68px;
		border-radius: 50%;
		background: var(--frame-pill);
		color: var(--frame-on-pill);
		display: flex;
		align-items: center;
		justify-content: center;
		font-size: 26px;
		font-weight: 700;
	}
	.stats {
		display: grid;
		grid-template-columns: repeat(3, 1fr);
		gap: 10px;
		padding: 16px 20px 0;
	}
	.stats div {
		display: flex;
		flex-direction: column;
		padding: 12px 14px;
		border-radius: 18px;
		background: var(--frame-raised);
		color: var(--frame-muted);
		font-size: 13px;
	}
	.stats b {
		font-size: 22px;
		line-height: 1.2;
		color: var(--frame-title);
	}
	.help {
		margin: 0;
		color: var(--faint);
		font-size: 14px;
	}
	label {
		display: flex;
		flex-direction: column;
		gap: 6px;
		font-size: 13px;
		color: var(--faint);
	}
	input:not(.toggle),
	select,
	textarea {
		border: 1px solid transparent;
		background: var(--chip);
		border-radius: 12px;
		padding: 10px 14px;
		font-size: 15px;
		color: var(--text);
		outline-offset: -1px;
	}
	textarea {
		resize: vertical;
	}
	.row2,
	.row3 {
		display: grid;
		grid-template-columns: repeat(2, minmax(0, 1fr));
		gap: 12px;
	}
	.row3 {
		grid-template-columns: repeat(3, minmax(0, 1fr));
	}
	.switch {
		flex-direction: row;
		align-items: center;
		justify-content: space-between;
		gap: 16px;
		min-height: 44px;
		color: var(--text);
		font-size: 15.5px;
		cursor: pointer;
	}
	.seg {
		display: flex;
		gap: 6px;
		flex-wrap: wrap;
	}
	.seg button {
		border: 1px solid var(--line);
		background: var(--surface);
		border-radius: 999px;
		padding: 8px 16px;
		font-weight: 500;
	}
	.seg button[aria-checked='true'] {
		background: var(--accent);
		border-color: var(--accent);
		color: var(--on-accent);
	}
	.space-card {
		border: 1px solid var(--line);
		border-radius: 20px;
		padding: 16px 18px;
		box-shadow: inset 5px 0 0 var(--c);
		display: flex;
		flex-direction: column;
		gap: 10px;
	}
	.space-head {
		display: flex;
		align-items: center;
		gap: 8px;
		flex-wrap: wrap;
	}
	input.space-name:not(.toggle) {
		font-size: 17px;
		font-weight: 700;
		flex: 1 1 160px;
	}
	.colours.locked {
		opacity: 0.5;
	}
	.colours {
		display: flex;
		gap: 4px;
	}
	.colours button {
		width: 22px;
		height: 22px;
		border-radius: 50%;
		border: 2px solid transparent;
		padding: 0;
	}
	.colours button[aria-checked='true'] {
		box-shadow: 0 0 0 2px var(--text);
	}
	.icon {
		width: 34px;
		height: 34px;
		border-radius: 50%;
		border: 0;
		background: var(--chip);
		display: flex;
		align-items: center;
		justify-content: center;
	}
	.icon:disabled {
		opacity: 0.35;
	}
	.person {
		border: 0;
		background: none;
		padding: 0;
		font: inherit;
		color: inherit;
		cursor: pointer;
	}
	.people {
		display: flex;
		flex-wrap: wrap;
		gap: 6px;
		align-items: center;
	}
	.label {
		font-size: 13px;
		color: var(--faint);
		margin-right: 4px;
	}
	.chip {
		display: flex;
		align-items: center;
		gap: 2px;
		background: var(--chip);
		border-radius: 999px;
		padding: 3px 4px 3px 12px;
		font-size: 14px;
	}
	.chip button {
		border: 0;
		background: none;
		width: 22px;
		height: 22px;
		border-radius: 50%;
		font-size: 16px;
		color: var(--muted);
	}
	input.inline:not(.toggle) {
		border: 0;
		background: transparent;
		padding: 0;
		width: 9em;
		font-size: 14px;
	}
	input.small:not(.toggle) {
		padding: 5px 14px;
		border: 1px dashed color-mix(in srgb, var(--outline) 55%, transparent);
		background: transparent;
		border-radius: 999px;
		font-size: 14px;
		width: 160px;
	}
	.buttons {
		display: flex;
		flex-wrap: wrap;
		gap: 8px;
		align-items: center;
	}
	.import {
		display: flex;
		gap: 6px;
		align-items: center;
	}
	.secondary {
		height: 42px;
		padding: 0 16px;
		border-radius: 999px;
		border: 1px solid var(--line);
		background: var(--surface);
		display: inline-flex;
		align-items: center;
		gap: 8px;
		font-weight: 500;
		font-size: 15px;
		text-decoration: none;
		color: var(--text);
	}
	.secondary:hover {
		background: var(--chip);
	}
	.danger {
		color: var(--danger);
	}
	dl {
		display: grid;
		grid-template-columns: max-content 1fr;
		gap: 6px 16px;
		margin: 0;
		font-size: 15px;
	}
	dt {
		color: var(--faint);
	}
	dd {
		margin: 0;
	}
	.link {
		border: 0;
		background: none;
		text-decoration: underline;
		color: var(--muted);
		padding: 0 0 0 8px;
	}
	@media (max-width: 860px) {
		.scroll {
			padding: 28px 20px 48px;
			scrollbar-width: none;
		}
		input:not(.toggle),
		select,
		textarea {
			min-height: 46px;
			border-radius: 14px;
			font-size: 16px;
		}
		.buttons .secondary {
			flex: 1 1 100%;
			justify-content: flex-start;
			height: 50px;
			border: 0;
			border-radius: 16px;
			background: var(--chip);
		}
		.import {
			flex: 1 1 100%;
			flex-wrap: wrap;
		}
		.import select {
			flex: 1;
		}
		input.small:not(.toggle),
		input.inline:not(.toggle) {
			min-height: 0;
		}
		input.small:not(.toggle) {
			min-height: 36px;
		}
		.row3,
		.row2 {
			grid-template-columns: minmax(0, 1fr);
		}
	}
</style>
