<script lang="ts">
	import { onDestroy, onMount, tick } from 'svelte';
	import type { SpaceId } from '$lib/data/ids';
	import { DAY_PART_ORDER, NOTE_FONTS, type AppTheme, type DayPart, type ThemeMode } from '$lib/data/settings/AppSettings';
	import { NOTE_FONT_LOOKS, THEME_LOOKS, offeredThemes } from '$lib/ui/theme/themes';
	import { isoTime, parseIsoTime } from '$lib/logic/time';
	import ConfirmDialog from '$lib/ui/components/ConfirmDialog.svelte';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { ALL } from '$lib/ui/navigation';
	import WorkspaceBar from '$lib/ui/shell/WorkspaceBar.svelte';
	import { shell } from '$lib/ui/context';
	import { download, withoutPictures } from '$lib/ui/download';
	import { importNoteFiles, NOTE_FILES } from '$lib/ui/notes/importNotes';
	import { askNotificationPermission } from '$lib/ui/notify/reminders';
	import { phone } from '$lib/ui/phone.svelte';
	import CloudAiLogo from './CloudAiLogo.svelte';
	import { CLOUD_AI_UI } from './cloudAiUi';
	import { ProfileViewModel } from './ProfileViewModel.svelte';
	import CloudSection from '$lib/ui/cloud/CloudSection.svelte';
	import type { AiKeys } from '$lib/data/ai/AiKey';
	import { CLOUD_AIS, type CloudAi } from '$lib/data/ai/CloudAi';
	import { cloudAiApis } from '$lib/data/ai/cloudAiApis';

	const { app, toast, vm: shellVm } = shell();
	const vm = new ProfileViewModel(app);
	onDestroy(() => vm.dispose());
	const s = $derived(vm.uiState);
	/** The themes' previews in light or dark, as the app is now. */
	let dark = $state(document.documentElement.dataset.theme === 'dark');
	$effect(() => {
		const root = document.documentElement;
		const watch = new MutationObserver(() => (dark = root.dataset.theme === 'dark'));
		watch.observe(root, { attributes: true, attributeFilter: ['data-theme'] });
		return () => watch.disconnect();
	});

	// signed in, what is written here goes to the account: the demo would go to every device, Erase would come back
	let signedIn = $state(false);
	onDestroy(app.cloud.observeAccount().subscribe((a) => (signedIn = a.kind === 'signedIn')));

	let confirm = $state<null | { title: string; message: string; label: string; action: () => void }>(null);
	let backupInput = $state<HTMLInputElement>();
	let notesInput = $state<HTMLInputElement>();
	let notesSpace = $state<SpaceId | ''>('');
	let busy = $state(false);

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

	// Only a change to the saved names (e.g. signing in) should replace an edit in progress.
	const savedFirst = $derived(s.settings.firstName);
	const savedLast = $derived(s.settings.lastName);
	let firstName = $derived(savedFirst);
	let lastName = $derived(savedLast);
	const nameError = $derived(!firstName.trim() ? 'Enter a first name.' : signedIn && !lastName.trim() ? 'Pallino Cloud requires a last name.' : '');
	const canSaveName = $derived(!busy && !nameError && (firstName.trim() !== savedFirst || lastName.trim() !== savedLast));

	function saveName(e: SubmitEvent) {
		e.preventDefault();
		if (!canSaveName) return;
		const first = firstName.trim();
		const last = lastName.trim();
		void run('Save name', async () => {
			await vm.update((x) => ({ ...x, firstName: first, lastName: last }));
			if (signedIn) void app.cloud.syncNow();
			return signedIn ? 'Name saved in this browser' : 'Name saved';
		});
	}

	// Add's "Profile" link for Tidy comes here: to its section
	onMount(() => {
		if (location.hash === '#tidy') void tick().then(() => document.getElementById('tidy')?.scrollIntoView({ block: 'start' }));
	});

	// ---- Tidy: the service it runs on, each with its own key, kept in this browser only ----
	let aiKeys = $state.raw<AiKeys>({});
	onDestroy(app.aiKey.observeKeys().subscribe((k) => (aiKeys = k)));
	const cloudAi = $derived(s.settings.cloudAi);
	const aiService = $derived(CLOUD_AI_UI[cloudAi]);
	const aiKey = $derived(aiKeys[cloudAi]);
	let keyInput = $state('');
	let keyBusy = $state(false);
	let keyError = $state('');
	/** Another service: a key half written was for the one before. */
	function pickCloudAi(service: CloudAi) {
		if (service === cloudAi) return;
		keyInput = '';
		keyError = '';
		void vm.update((x) => ({ ...x, cloudAi: service }));
	}
	/** The key written, saved once its service says it may use the model (offline, saved all the same: Tidy will tell). */
	async function saveKey() {
		const k = keyInput.trim();
		if (!k || keyBusy) return;
		keyBusy = true;
		keyError = '';
		const service = cloudAi;
		const { name } = CLOUD_AI_UI[service];
		try {
			const reply = await cloudAiApis[service].checkKey(k);
			// another service was picked meanwhile: its field has nothing to do with this key
			const here = service === cloudAi;
			if (reply.kind === 'keyRejected') {
				if (here) keyError = `${name} refused this key: check that it is whole and allowed to use the model`;
				return;
			}
			app.aiKey.save(service, k);
			if (here) keyInput = '';
			// a key over its quota, or without credit yet, is still a good key
			if (reply.kind === 'offline') toast(`AI key saved, not checked: ${name} could not be reached`);
			else if (reply.kind === 'failed') toast(`AI key saved, not checked: ${name} answered ${reply.status}`);
			else toast('AI key saved: Tidy is on Add');
		} finally {
			keyBusy = false;
		}
	}
	const keyEnd = $derived(aiKey ? aiKey.slice(-4) : '');

	async function toggleReminders(on: boolean) {
		if (on && !(await askNotificationPermission())) {
			toast('The browser said no to notifications: allow them for this site in its settings');
			return;
		}
		await vm.update((x) => ({ ...x, webReminders: on }));
	}
</script>

<WorkspaceBar scope={ALL} section="home" utility="profile" />

<div class="scroll">
	<div class="content">
		<header class="page-head">
			<div class="identity">
				<span class="avatar" aria-hidden="true">{shellVm.uiState.initials || 'P'}</span>
				<div class="heading-text">
					<h1>{phone.current ? shellVm.uiState.userName || 'Profile' : 'Profile'}</h1>
					<p>{phone.current ? (shellVm.uiState.cloud ?? 'On this browser only') : 'Settings and your data'}</p>
				</div>
			</div>
			<div class="stats">
				<div><b>{shellVm.uiState.counts.tasks}</b><span>open</span></div>
				<div><b>{shellVm.uiState.counts.notes}</b><span>{shellVm.uiState.counts.notes === 1 ? 'note' : 'notes'}</span></div>
				<div><b>{shellVm.uiState.spaces.length}</b><span>{shellVm.uiState.spaces.length === 1 ? 'space' : 'spaces'}</span></div>
			</div>
		</header>

		<div class="sections">
		<section>
			<h2>You</h2>
			<form class="name-form" onsubmit={saveName}>
				<label>First name<input autocomplete="given-name" required maxlength={signedIn ? 100 : undefined} bind:value={firstName} /></label>
				<label>Last name<input autocomplete="family-name" required={signedIn} maxlength={signedIn ? 100 : undefined} bind:value={lastName} /></label>
				<button class="secondary" type="submit" disabled={!canSaveName}><Icon name="check" size={18} />Save name</button>
			</form>
			{#if nameError}<p class="help error" role="alert">{nameError}</p>{/if}
		</section>

		<CloudSection />

		<section>
			<h2>Appearance</h2>
			<!-- the themes, each drawn as it looks (ProfileScreen.kt, ThemePicker): its page, text, a chip, its colour and a header -->
			<div class="themes" role="radiogroup" aria-label="Theme">
				{#each offeredThemes(s.settings.appTheme) as id (id)}
					{@const look = THEME_LOOKS[id]}
					{@const p = dark ? look.dark : look.light}
					<button
						class="theme"
						role="radio"
						aria-checked={s.settings.appTheme === id}
						onclick={() => vm.update((x) => ({ ...x, appTheme: id as AppTheme }))}
						style:--p-surface={p.surface}
						style:--p-text={p.text}
						style:--p-chip={p.chip}
						style:--p-accent={p.accent}
						style:--p-header={p.header}
					>
						<span class="preview" aria-hidden="true">
							<span class="p-head"></span>
							<span class="p-body"><span class="p-line"></span><span class="p-line short"></span><span class="p-row"><span class="p-chip"></span><span class="p-dot"></span></span></span>
						</span>
						<span class="theme-name">{look.label}</span>
					</button>
				{/each}
			</div>
			<p class="help">Each theme has its colours and typefaces, in light and dark alike.</p>
			<span class="field" id="light-label">Light or dark</span>
			<div class="seg" role="radiogroup" aria-labelledby="light-label">
				{#each [['system', phone.current ? 'Like the phone' : 'Like the computer'], ['light', 'Light'], ['dark', 'Dark']] as [id, label] (id)}
					<button role="radio" aria-checked={s.settings.theme === id} onclick={() => vm.update((x) => ({ ...x, theme: id as ThemeMode }))}>{label}</button>
				{/each}
			</div>
			<span class="field" id="font-label">Note font</span>
			<div class="seg wrap" role="radiogroup" aria-labelledby="font-label">
				{#each NOTE_FONTS as id (id)}
					<button role="radio" aria-checked={s.settings.noteFont === id} style:font-family={NOTE_FONT_LOOKS[id].family} onclick={() => vm.update((x) => ({ ...x, noteFont: id }))}
						>{NOTE_FONT_LOOKS[id].label}</button
					>
				{/each}
			</div>
			<p class="help">The title and text of notes, written and read. Theme's: the theme's own (Inter, or iA Writer Quattro in Typewriter). Code is always in JetBrains Mono.</p>
		</section>

		{#if phone.current}
			<section>
				<h2>Navigation</h2>
				<label class="switch"
					>Pull down for the path<input
						class="toggle"
						type="checkbox"
						checked={s.settings.pullForPath}
						onchange={(e) => {
							const on = e.currentTarget.checked;
							void vm.update((x) => ({ ...x, pullForPath: on }));
						}}
					/></label
				>
				<p class="help">A pull down at the top of a page opens the path, to go to another folder. Off, only a tap on the path does.</p>
			</section>
		{/if}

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
			<h2>Timeline</h2>
			<label class="switch"
				>Tasks assigned to others<input
					class="toggle"
					type="checkbox"
					checked={s.settings.othersTasks}
					onchange={(e) => {
						const on = e.currentTarget.checked;
						void vm.update((x) => ({ ...x, othersTasks: on }));
					}}
				/></label
			>
			<p class="help">In the spaces you own, Timeline shows the tasks assigned to someone else too. In a space someone else shares with you, it shows only yours and those of nobody.</p>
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

		<section id="tidy">
			<h2>AI</h2>
			<span class="field" id="ai-mode-label">AI</span>
			<div class="seg" role="radiogroup" aria-labelledby="ai-mode-label">
				{#each [['Off', 'Off'], ['OnDevice', 'On the phone'], ['Cloud', 'Cloud']] as const as [id, label] (id)}
					<button role="radio" aria-checked={s.settings.aiMode === id} onclick={() => vm.update((x) => ({ ...x, aiMode: id }))}>{label}</button>
				{/each}
			</div>
			<p class="help">
				One choice for every step, as on the phone.
				{#if s.settings.aiMode === 'OnDevice'}The phone uses its own model; a computer hasn't it, so AI is off here.{:else if s.settings.aiMode === 'Off'}Tasks are read by Add's rules alone.{:else}With your own key, from this browser.{/if}
			</p>
			{#if s.settings.aiMode === 'Cloud'}
			<span class="field" id="cloud-ai-label">Cloud service</span>
			<div class="seg services" role="radiogroup" aria-labelledby="cloud-ai-label">
				{#each CLOUD_AIS as service (service)}
					<button role="radio" aria-checked={cloudAi === service} onclick={() => pickCloudAi(service)}><CloudAiLogo {service} />{CLOUD_AI_UI[service].name}</button>
				{/each}
			</div>
			<p class="help">Only the one picked is used. Each has its own key.</p>
			<p class="help">
				<Icon name="sparkle" size={14} /> <b>Tidy</b>, on Add, has AI put a task in order and in its place: “devo ritirare il pane domani alle 7” becomes
				“Ritira il pane”, tomorrow at 7, in the space and project it belongs in. It runs on {aiService.runsOn} with your own {aiService.keyName}: what
				you wrote, what Add read in it and your spaces (their names, prompts and projects) go to {aiService.name}, from this browser.
			</p>
			{#if aiKey}
				<div class="key-row">
					<span class="key-saved"><Icon name="check" size={18} />Key saved on this {phone.current ? 'phone' : 'computer'} · ends in {keyEnd}</span>
					<button class="secondary" onclick={() => app.aiKey.clear(cloudAi)}><Icon name="trash" size={18} />Remove</button>
				</div>
			{:else}
				<form
					class="key-row"
					onsubmit={(e) => {
						e.preventDefault();
						void saveKey();
					}}
				>
					<label class="grow"
						>{aiService.keyName}<input
							type="password"
							autocomplete="off"
							spellcheck="false"
							placeholder={aiService.keyLike}
							bind:value={keyInput}
							oninput={() => (keyError = '')}
						/></label
					>
					<button class="secondary" type="submit" disabled={keyBusy || keyInput.trim() === ''}><Icon name="check" size={18} />{keyBusy ? 'Checking…' : 'Save'}</button>
				</form>
				{#if keyError}<p class="help error" role="alert">{keyError}</p>{/if}
				<p class="help">
					Make one at <a class="link" href="https://{aiService.keysPage}" target="_blank" rel="noreferrer noopener">{aiService.keysPage}</a>. It stays in this
					browser only: never in your data, a backup or Pallino Cloud.
				</p>
				{#if aiService.note}<p class="help">{aiService.note}</p>{/if}
			{/if}
			<label class="switch"
				><span>Tidy as tasks are saved</span><input
					class="toggle"
					type="checkbox"
					checked={s.settings.tidyOnSave}
					onchange={(e) => {
						const on = e.currentTarget.checked;
						void vm.update((x) => ({ ...x, tidyOnSave: on }));
					}}
				/></label
			>
			<p class="help">AI tidies each task written on Add once it is saved. What you wrote stays on its page; Undo on the toast puts it back.</p>
			{#if s.settings.tidyOnSave}
				<span class="field" id="tidy-wins-label">When AI and rules disagree</span>
				<div class="seg" role="radiogroup" aria-labelledby="tidy-wins-label">
					{#each [[false, 'Rules'], [true, 'AI']] as const as [id, label] (label)}
						<button role="radio" aria-checked={s.settings.tidyAiWins === id} onclick={() => vm.update((x) => ({ ...x, tidyAiWins: id }))}>{label}</button>
					{/each}
				</div>
				<p class="help">The reading a task gets as it is saved (“per lunedì”: a day for the rules, a deadline for the AI). With Rules it stays as you wrote it.</p>
			{/if}
			{/if}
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
						title={format === 'md' ? 'For other apps: the title, the text (without highlight and underline) and the pictures' : 'To keep everything: project, tags, linked tasks and pictures too'}
						onclick={() =>
							run('Export', async () => {
								const z = await vm.exportNotes(format);
								download(z.name, z.bytes, 'application/zip');
								return z.missing > 0 ? `Notes saved, ${withoutPictures(z.missing)}` : 'Notes saved';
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
				accept={NOTE_FILES}
				multiple
				hidden
				onchange={async (e) => {
					const list = [...(e.currentTarget.files ?? [])];
					e.currentTarget.value = '';
					const space = (notesSpace || s.spaces[0]?.id) as SpaceId;
					if (list.length === 0 || !space) return;
					await run('Import', async () => {
						return `Imported ${await importNoteFiles(app, list, space)}`;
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
</div>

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
		gap: 16px;
		flex-wrap: wrap;
		padding-bottom: 22px;
		margin-bottom: 24px;
		border-bottom: 1px solid var(--line);
	}
	.identity {
		display: flex;
		align-items: center;
		gap: 16px;
		min-width: 0;
	}
	.heading-text {
		min-width: 0;
	}
	h1 {
		font: 560 clamp(31px, 4vw, 46px)/1.07 var(--display-font);
		letter-spacing: -.038em;
		margin: 0 0 6px;
		overflow-wrap: anywhere;
	}
	.page-head p {
		margin: 0;
		color: var(--faint);
		font-size: 13px;
	}
	.avatar {
		flex: none;
		width: 52px;
		height: 52px;
		border-radius: 12px;
		border: 1px solid var(--line);
		background: var(--workspace-toolbar);
		color: var(--text);
		display: grid;
		place-items: center;
		font-size: 20px;
		font-weight: 660;
	}
	.stats {
		display: flex;
		align-items: center;
		gap: 8px;
	}
	.stats div {
		display: flex;
		align-items: baseline;
		gap: 6px;
		padding: 7px 12px;
		border: 1px solid var(--line);
		border-radius: 9px;
		background: var(--workspace-toolbar);
		color: var(--muted);
		font-size: 12.5px;
	}
	.stats b {
		font-size: 15px;
		font-weight: 660;
		color: var(--text);
		font-variant-numeric: tabular-nums;
	}
	.sections {
		display: flex;
		flex-direction: column;
		gap: 14px;
	}
	section {
		display: flex;
		flex-direction: column;
		gap: 12px;
		padding: 20px 22px;
		border: 1px solid var(--line);
		border-radius: 12px;
		background: var(--workspace-toolbar);
		scroll-margin-top: 20px;
	}
	h2 {
		margin: 0;
		font-size: 15px;
		font-weight: 660;
		letter-spacing: -.012em;
	}
	.help {
		margin: 0;
		color: var(--faint);
		font-size: 13px;
		line-height: 1.45;
	}
	label {
		display: flex;
		flex-direction: column;
		gap: 6px;
		font-size: 13px;
		color: var(--muted);
	}
	/* the name of a choice that isn't one field: as a label's */
	.field {
		font-size: 13px;
		color: var(--muted);
		margin-bottom: -6px;
	}
	input:not(.toggle),
	select {
		border: 1px solid var(--line);
		background: var(--surface);
		border-radius: 9px;
		padding: 9px 12px;
		font-size: 14px;
		color: var(--text);
		outline-offset: -1px;
	}
	input:not(.toggle):focus,
	select:focus {
		border-color: var(--muted);
	}
	.name-form,
	.row3 {
		display: grid;
		gap: 12px;
	}
	.name-form {
		grid-template-columns: repeat(2, minmax(0, 1fr)) auto;
		align-items: end;
	}
	.name-form button {
		justify-content: center;
	}
	.name-form button:enabled {
		background: var(--accent);
		border-color: var(--accent);
		color: var(--on-accent);
	}
	.name-form button:disabled {
		opacity: 0.55;
	}
	.row3 {
		grid-template-columns: repeat(3, minmax(0, 1fr));
	}
	.key-row {
		display: flex;
		align-items: flex-end;
		gap: 10px;
		flex-wrap: wrap;
	}
	.key-row .grow {
		flex: 1;
		min-width: 220px;
	}
	.key-saved {
		flex: 1;
		display: flex;
		align-items: center;
		gap: 8px;
		min-height: 37px;
		color: var(--text);
		font-size: 14px;
	}
	.help.error {
		color: var(--danger, #c62828);
	}
	.switch {
		flex-direction: row;
		align-items: center;
		justify-content: space-between;
		gap: 16px;
		min-height: 40px;
		color: var(--text);
		font-size: 14.5px;
		cursor: pointer;
	}
	.themes {
		display: grid;
		grid-template-columns: repeat(auto-fill, minmax(112px, 1fr));
		gap: 10px;
		margin-bottom: 4px;
	}
	.theme {
		display: flex;
		flex-direction: column;
		gap: 6px;
		padding: 6px 6px 8px;
		border: 1px solid var(--line);
		border-radius: 11px;
		background: var(--surface);
		color: var(--text);
		font: inherit;
		font-weight: 550;
		cursor: pointer;
	}
	.theme[aria-checked='true'] {
		border-color: var(--accent);
		box-shadow: 0 0 0 1px var(--accent);
	}
	.theme .preview {
		display: flex;
		flex-direction: column;
		height: 70px;
		border-radius: 7px;
		overflow: hidden;
		background: var(--p-surface);
		border: 1px solid color-mix(in srgb, var(--p-text) 12%, transparent);
	}
	.p-head {
		height: 18px;
		background: var(--p-header);
	}
	.p-body {
		flex: 1;
		display: flex;
		flex-direction: column;
		gap: 5px;
		padding: 7px 8px;
	}
	.p-line {
		height: 5px;
		width: 80%;
		border-radius: 3px;
		background: var(--p-text);
		opacity: 0.85;
	}
	.p-line.short {
		width: 55%;
		opacity: 0.5;
	}
	.p-row {
		display: flex;
		align-items: center;
		gap: 6px;
		margin-top: auto;
	}
	.p-chip {
		width: 34px;
		height: 12px;
		border-radius: 5px;
		background: var(--p-chip);
	}
	.p-dot {
		width: 12px;
		height: 12px;
		border-radius: 50%;
		background: var(--p-accent);
	}
	.theme-name {
		font-size: 13px;
	}
	.seg {
		display: flex;
		gap: 6px;
		flex-wrap: wrap;
	}
	.seg button {
		border: 1px solid var(--line);
		background: var(--surface);
		border-radius: 8px;
		padding: 7px 13px;
		font-size: 13px;
		font-weight: 550;
	}
	.seg button:hover {
		background: var(--chip);
	}
	.seg button[aria-checked='true'] {
		background: var(--accent);
		border-color: var(--accent);
		color: var(--on-accent);
	}
	/* on the surface, not filled with the accent: a logo keeps its own colours */
	.services button {
		display: inline-flex;
		align-items: center;
		gap: 8px;
	}
	.services button[aria-checked='true'] {
		background: var(--surface);
		color: var(--text);
		box-shadow: 0 0 0 1px var(--accent);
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
		height: 37px;
		padding: 0 13px;
		border-radius: 8px;
		border: 1px solid var(--line);
		background: var(--surface);
		display: inline-flex;
		align-items: center;
		gap: 7px;
		font-weight: 560;
		font-size: 13px;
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
		font-size: 14px;
	}
	dt {
		color: var(--faint);
	}
	dd {
		margin: 0;
		min-width: 0;
		overflow-wrap: anywhere;
	}
	.link {
		border: 0;
		background: none;
		text-decoration: underline;
		color: var(--muted);
		padding: 0 0 0 8px;
	}
	@media (max-width: 700px) {
		.scroll {
			scrollbar-width: none;
		}
		.page-head {
			flex-direction: column;
			align-items: stretch;
			padding-bottom: 18px;
			margin-bottom: 18px;
		}
		.stats {
			display: grid;
			grid-template-columns: repeat(3, minmax(0, 1fr));
		}
		.stats div {
			flex-direction: column;
			align-items: flex-start;
			gap: 2px;
			padding: 9px 11px;
		}
		section {
			padding: 16px;
		}
		input:not(.toggle),
		select {
			min-height: 44px;
			font-size: 16px;
		}
		.buttons .secondary {
			flex: 1 1 100%;
			justify-content: flex-start;
			height: 44px;
		}
		.import {
			flex: 1 1 100%;
			flex-wrap: wrap;
		}
		.import select {
			flex: 1;
		}
		.row3,
		.name-form {
			grid-template-columns: minmax(0, 1fr);
		}
	}
</style>
