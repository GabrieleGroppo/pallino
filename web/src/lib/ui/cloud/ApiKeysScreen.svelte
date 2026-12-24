<script lang="ts">
	import { onDestroy } from 'svelte';
	import { errorText, type CloudResult } from '$lib/data/account/CloudAccount';
	import { KEY_KINDS, type ApiKey, type KeyAccess, type KeyKind, type KeyOffer } from '$lib/data/keys/ApiKey';
	import type { Space } from '$lib/data/spaces/Space';
	import { actionLabel, kindLabel, reachOf, sameAccess, toggledAccess, usageOf } from '$lib/logic/keys/keyAccess';
	import ConfirmDialog from '$lib/ui/components/ConfirmDialog.svelte';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { shell } from '$lib/ui/context';
	import Page from '$lib/ui/shell/Page.svelte';

	/**
	 * The API keys of the Pallino Cloud account (the app's ui/keys/ApiKeysScreen.kt): listed, made with what each may do
	 * space by space, its secret shown once, renamed, changed and revoked. Making a key and changing what it may do ask
	 * for the password again: a key outlives the session that makes it.
	 */
	const { app, toast, vm: frame } = shell();
	/** Whether there is an account to have keys: null while it isn't known. */
	let signedIn = $state<boolean | null>(null);
	onDestroy(app.cloud.observeAccount().subscribe((a) => (signedIn = a.kind === 'signedIn')));

	type Expiry = 'never' | '30' | '90' | '365';
	const EXPIRIES: [Expiry, string][] = [
		['never', 'Never'],
		['30', '30 days'],
		['90', '90 days'],
		['365', '1 year']
	];
	/** The server takes a name of 1 to 100 characters on one line. */
	const MAX_NAME = 100;

	interface Editor {
		original: ApiKey | null;
		name: string;
		expiry: Expiry;
		access: KeyAccess;
		password: string;
		working: boolean;
		problem: string | null;
	}

	let loading = $state(true);
	let problem = $state<string | null>(null);
	let keys = $state.raw<ApiKey[]>([]);
	let offer = $state.raw<KeyOffer | null>(null);
	let grantable = $state.raw<string[]>([]);
	let editor = $state<Editor | null>(null);
	let secret = $state<string | null>(null);
	let revoking = $state<ApiKey | null>(null);
	/** The key the confirmation is about: kept apart, as the confirmation closes before it acts. */
	let toRevoke: ApiKey | null = null;
	function askRevoke(key: ApiKey | null) {
		toRevoke = key;
		revoking = key;
	}

	const spaces = $derived<Space[]>(frame.pool.spaces);
	const keySpaces = $derived(spaces.filter((s) => grantable.includes(s.id)));

	function problemOf(r: CloudResult<unknown>): string | null {
		if (r.ok) return null;
		const e = r.error;
		if (e.kind === 'wrongCredentials') return 'Wrong password';
		if (e.kind === 'rejected' && e.code === 'too_many_keys') return 'The account has as many keys as it can: revoke one first';
		if (e.kind === 'rejected' && e.status === 404) return 'The key, or a space it reaches, isn’t on the account any more';
		return errorText(e);
	}

	async function reload() {
		loading = true;
		problem = null;
		const [o, g, r] = await Promise.all([app.cloud.keyOffer(), app.cloud.keySpaces(), app.cloud.keys()]);
		offer = o;
		grantable = g;
		if (r.ok) keys = r.value;
		else problem = problemOf(r);
		loading = false;
	}

	$effect(() => {
		if (signedIn) void reload();
	});

	function edit(key: ApiKey | null) {
		editor = { original: key, name: key?.name ?? '', expiry: 'never', access: key ? key.access : {}, password: '', working: false, problem: null };
	}

	const nameChanged = $derived(!!editor?.original && editor.name.trim() !== editor.original.name);
	const accessChanged = $derived(!!editor?.original && !sameAccess(editor.access, editor.original.access));
	const needsPassword = $derived(!!editor && (editor.original == null || accessChanged));
	const canSave = $derived(
		!!editor && !editor.working && editor.name.trim() !== '' && (editor.original == null || nameChanged || accessChanged) && (!needsPassword || editor.password !== '')
	);

	function toggle(space: string, kind: KeyKind, action: string) {
		if (editor) editor.access = toggledAccess(editor.access, space, kind, action);
	}
	const has = (space: string, kind: KeyKind, action: string) => (editor?.access[space]?.[kind] ?? []).includes(action);

	async function save(e: SubmitEvent) {
		e.preventDefault();
		const ed = editor;
		if (!ed || !canSave) return;
		ed.working = true;
		ed.problem = null;
		if (ed.original == null) {
			const until = ed.expiry === 'never' ? null : new Date(Date.now() + Number(ed.expiry) * 86_400_000).toISOString().replace(/\.\d{3}Z$/, 'Z');
			const r = await app.cloud.createKey(ed.name, until, ed.access, ed.password);
			if (r.ok) {
				keys = [r.value.key, ...keys];
				editor = null;
				secret = r.value.secret;
				return;
			}
			failed(ed, r);
		} else {
			const original = ed.original;
			const r = await app.cloud.editKey(original.id, {
				name: nameChanged ? ed.name : undefined,
				access: accessChanged ? ed.access : undefined,
				password: accessChanged ? ed.password : undefined
			});
			if (r.ok) {
				keys = keys.map((k) => (k.id === original.id ? r.value : k));
				editor = null;
				toast(`“${r.value.name}” saved`);
				return;
			}
			failed(ed, r);
		}
	}

	/** What went wrong stays in the editor; a key no longer there goes from the list. */
	function failed(ed: Editor, r: CloudResult<unknown>) {
		if (!r.ok && r.error.kind === 'rejected' && r.error.status === 404 && ed.original) keys = keys.filter((k) => k.id !== ed.original!.id);
		ed.working = false;
		ed.problem = problemOf(r);
		if (!r.ok && r.error.kind === 'wrongCredentials') ed.password = '';
	}

	async function revoke(key: ApiKey) {
		revoking = null;
		const r = await app.cloud.revokeKey(key.id);
		const gone = r.ok || (r.error.kind === 'rejected' && r.error.status === 404);
		if (gone) {
			keys = keys.filter((k) => k.id !== key.id);
			if (editor?.original?.id === key.id) editor = null;
		}
		toast(gone ? `“${key.name}” revoked` : (problemOf(r) ?? ''));
	}

	async function copy() {
		if (!secret) return;
		try {
			await navigator.clipboard.writeText(secret);
			toast('Copied');
		} catch {
			toast('Select the key and copy it');
		}
	}
</script>

<Page title="Connections" crumbs={[{ label: 'you', href: '/you' }, { label: 'connections' }]}>
	<div class="keys">
		{#if secret}
			<h2>Your new key</h2>
			<p>Copy it now: Pallino Cloud keeps only its fingerprint, and it won’t be shown again.</p>
			<code class="secret" aria-label="The new key">{secret}</code>
			<div class="buttons end">
				<button class="secondary" onclick={copy}><Icon name="copy" size={18} />Copy</button>
				<button class="primary" onclick={() => (secret = null)}>Done</button>
			</div>
		{:else if editor}
			<form class="editor" onsubmit={save}>
				<h2>{editor.original ? editor.original.name : 'New key'}</h2>
				<label
					>Name<input
						value={editor.name}
						maxlength={MAX_NAME}
						placeholder="Claude Desktop"
						oninput={(e) => editor && ((editor.name = e.currentTarget.value.replace(/\n/g, ' ')), (editor.problem = null))}
					/></label
				>
				{#if !editor.original}
					<label
						>Expires<select bind:value={editor.expiry}>
							{#each EXPIRIES as [v, label] (v)}<option value={v}>{label}</option>{/each}
						</select></label
					>
				{/if}
				<p class="help">What it may do, space by space. Any action but Read and Create brings Read with it.</p>
				{#if keySpaces.length === 0}
					<p class="help">No space is on the account yet: it gets there with the next sync.</p>
				{/if}
				{#each keySpaces as sp (sp.id)}
					<fieldset>
						<legend>{sp.name}</legend>
						{#each KEY_KINDS.filter((k) => (offer?.actions[k] ?? []).length > 0) as kind (kind)}
							<div class="kind" role="group" aria-label={`${kindLabel(kind)} in ${sp.name}`}>
								<span class="kind-name">{kindLabel(kind)}</span>
								{#each offer?.actions[kind] ?? [] as action (action)}
									<label class="check"
										><input type="checkbox" checked={has(sp.id, kind, action)} onchange={() => toggle(sp.id, kind, action)} />{actionLabel(action)}</label
									>
								{/each}
							</div>
						{/each}
					</fieldset>
				{/each}
				{#if editor.original && editor.original.otherSpaces > 0}
					<p class="help">It reaches {editor.original.otherSpaces === 1 ? 'a space' : `${editor.original.otherSpaces} spaces`} not on this computer too: that stays as it is.</p>
				{/if}
				{#if needsPassword}
					<label
						>Your password<input
							type="password"
							autocomplete="current-password"
							value={editor.password}
							oninput={(e) => editor && ((editor.password = e.currentTarget.value), (editor.problem = null))}
						/></label
					>
				{/if}
				{#if editor.problem}<p class="error" role="alert">{editor.problem}</p>{/if}
				<div class="buttons">
					{#if editor.original}
						<button type="button" class="secondary danger" disabled={editor.working} onclick={() => askRevoke(editor?.original ?? null)}>Revoke…</button>
					{/if}
					<span class="push"></span>
					<button type="button" class="secondary" onclick={() => (editor = null)}>Cancel</button>
					<button class="primary" disabled={!canSave}>{editor.original ? 'Save' : 'Create the key'}</button>
				</div>
			</form>
		{:else}
			<p>For programs that act for you, such as an MCP server: each API key does only what you allow, space by space.</p>
			{#if signedIn === false}
				<p class="help">The keys are on the Pallino Cloud account: <a href="/profile">sign in</a> to make one.</p>
			{:else if loading}
				<p class="help">Loading…</p>
			{:else if problem}
				<p class="error" role="alert">{problem}</p>
				<div class="buttons"><button class="secondary" onclick={reload}>Try again</button></div>
			{:else if !offer}
				<p class="help">This server has no API keys.</p>
			{:else}
				{#if keys.length === 0}<p class="help">No keys yet.</p>{/if}
				<ul class="list">
					{#each keys as key (key.id)}
						<li>
							<button class="key" onclick={() => edit(key)} aria-label={`Edit ${key.name}`}>
								<strong>{key.name}</strong>
								<span>{reachOf(key, spaces)}</span>
								<span class="faint" class:expired={key.expired}>{usageOf(key, new Date())}</span>
							</button>
						</li>
					{/each}
				</ul>
				<div class="buttons">
					<button class="primary" disabled={keys.length >= offer.maxKeys} onclick={() => edit(null)}><Icon name="plus" size={18} />New key</button>
					{#if keys.length >= offer.maxKeys}<span class="help">At most {offer.maxKeys} keys: revoke one first.</span>{/if}
				</div>
			{/if}
		{/if}
	</div>
</Page>

{#if revoking}
	<ConfirmDialog
		open
		title={`Revoke “${revoking.name}”?`}
		message="A program that uses it is refused from its next request. This can’t be undone."
		choices={[{ label: 'Revoke', danger: true, action: () => toRevoke && void revoke(toRevoke) }]}
		onclose={() => (revoking = null)}
	/>
{/if}

<style>
	.keys {
		display: flex;
		flex-direction: column;
		gap: 14px;
	}
	h2 {
		margin: 0;
		font-size: 22px;
	}
	p {
		margin: 0;
	}
	.help,
	.faint {
		color: var(--faint);
		font-size: 14px;
	}
	.expired {
		color: var(--danger);
	}
	.list {
		list-style: none;
		margin: 0;
		padding: 0;
		display: flex;
		flex-direction: column;
		gap: 8px;
	}
	.key {
		width: 100%;
		text-align: left;
		display: flex;
		flex-direction: column;
		gap: 3px;
		border: 1px solid var(--line);
		background: var(--surface);
		border-radius: 14px;
		padding: 12px 14px;
		color: var(--text);
		font-size: 14px;
		cursor: pointer;
	}
	.key:hover {
		background: var(--chip);
	}
	.key strong {
		font-size: 15px;
	}
	.editor {
		display: flex;
		flex-direction: column;
		gap: 12px;
	}
	label {
		display: flex;
		flex-direction: column;
		gap: 6px;
		font-size: 13px;
		color: var(--faint);
	}
	input:not([type='checkbox']),
	select {
		border: 1px solid transparent;
		background: var(--chip);
		border-radius: 12px;
		padding: 10px 14px;
		font-size: 15px;
		color: var(--text);
	}
	fieldset {
		border: 1px solid var(--line);
		border-radius: 14px;
		padding: 8px 14px 12px;
		margin: 0;
		display: flex;
		flex-direction: column;
		gap: 8px;
	}
	legend {
		font-weight: 600;
		padding: 0 6px;
	}
	.kind {
		display: flex;
		flex-wrap: wrap;
		align-items: center;
		gap: 6px 14px;
	}
	.kind-name {
		width: 72px;
		font-size: 14px;
		font-weight: 500;
	}
	label.check {
		flex-direction: row;
		align-items: center;
		gap: 6px;
		font-size: 14px;
		color: var(--text);
	}
	.secret {
		display: block;
		padding: 12px 14px;
		border-radius: 12px;
		background: var(--chip);
		font-size: 14px;
		word-break: break-all;
		user-select: all;
	}
	.buttons {
		display: flex;
		flex-wrap: wrap;
		gap: 8px;
		align-items: center;
	}
	.buttons.end {
		justify-content: flex-end;
	}
	.push {
		flex: 1;
	}
	.secondary,
	.primary {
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
		color: var(--text);
		cursor: pointer;
	}
	.secondary:hover {
		background: var(--chip);
	}
	.primary {
		background: var(--accent);
		border-color: var(--accent);
		color: var(--on-accent);
	}
	button:disabled {
		opacity: 0.5;
		cursor: default;
	}
	.danger {
		color: var(--danger);
	}
	.error {
		color: var(--danger);
		font-size: 14px;
	}
</style>
