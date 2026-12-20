<script lang="ts">
	import { onDestroy } from 'svelte';
	import { goto } from '$app/navigation';
	import { errorText } from '$lib/data/account/CloudAccount';
	import ConfirmDialog from '$lib/ui/components/ConfirmDialog.svelte';
	import Dialog from '$lib/ui/components/Dialog.svelte';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { shell } from '$lib/ui/context';
	import { CloudViewModel } from './CloudViewModel.svelte';
	import ApiKeysDialog from './ApiKeysDialog.svelte';

	/** Pallino Cloud in Profile: signing in or making an account, how the sync goes, signing out. */
	const { app, toast } = shell();
	const vm = new CloudViewModel(app);
	onDestroy(() => vm.dispose());
	const s = $derived(vm.uiState);

	let mode = $state<'signIn' | 'register'>('signIn');
	let login = $state('');
	let password = $state('');
	let firstName = $state('');
	let lastName = $state('');
	let email = $state('');
	let username = $state('');
	let joinLink = $state('');
	let confirmSignOut = $state(false);
	let deleting = $state(false);
	let deletePassword = $state('');
	let changing = $state(false);
	let currentPassword = $state('');
	let newPassword = $state('');
	let keysOpen = $state(false);
	// API keys, where the server has them (capabilities.agent)
	let keysOffered = $state(false);
	$effect(() => {
		if (s.account.kind === 'signedIn') void app.cloud.keyOffer().then((o) => (keysOffered = o != null));
		else keysOffered = false;
	});

	const signedIn = $derived(s.account.kind === 'signedIn' ? s.account : null);
	const expired = $derived(s.account.kind === 'expired' ? s.account : null);

	$effect(() => {
		// a session that ended: sign in again as who it was
		if (expired && login === '') login = expired.email;
	});

	function when(ms: number | null) {
		if (ms == null) return '';
		const d = new Date(ms);
		const today = new Date().toDateString() === d.toDateString();
		return today ? d.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' }) : d.toLocaleString([], { dateStyle: 'medium', timeStyle: 'short' });
	}

	const statusText = $derived.by(() => {
		const st = s.status;
		const pending = s.state ? Object.values(s.state.pending).some(Boolean) : false;
		if (st.phase === 'syncing') return 'Syncing…';
		if (st.phase === 'failed' && st.error) return errorText(st.error);
		if (pending) return st.lastSynced ? `Changes waiting to go · last synced ${when(st.lastSynced)}` : 'Changes waiting to go';
		if (st.lastSynced) return `In step with your account · ${when(st.lastSynced)}`;
		return 'Connected';
	});

	async function submit(e: SubmitEvent) {
		e.preventDefault();
		const r =
			mode === 'signIn'
				? await vm.signIn(login, password)
				: await vm.register({ email, firstName, lastName, password, username: username.trim() || undefined });
		if (r.ok) {
			password = '';
			toast('Signed in: syncing with Pallino Cloud');
			// an invitation opened before signing in waits for this: back to it
			let invitation: string | null = null;
			try {
				invitation = sessionStorage.getItem('pallino.invite');
			} catch {
				invitation = null;
			}
			if (invitation) void goto('/invite');
		}
	}

	/** A link of an invitation (…/invite#secret), or the secret alone. */
	function openInvite() {
		const text = joinLink.trim();
		const secret = text.includes('#') ? text.slice(text.indexOf('#') + 1) : text;
		if (!/^[A-Za-z0-9_-]{20,}$/.test(secret)) {
			toast('That isn’t the link of an invitation');
			return;
		}
		joinLink = '';
		void goto(`/invite#${secret}`);
	}
</script>

<section aria-labelledby="cloud-title">
	<h2 id="cloud-title"><Icon name="cloud" size={20} />Pallino Cloud</h2>
	{#if signedIn}
		<p class="who">
			<strong>{signedIn.profile.firstName} {signedIn.profile.lastName}</strong>
			<span class="faint">@{signedIn.profile.username} · {signedIn.profile.email}</span>
		</p>
		<p class="status" data-phase={s.status.phase} aria-live="polite">
			<span class="dot" class:live={s.status.live}></span>{statusText}
		</p>
		<div class="buttons">
			<button class="secondary" disabled={s.status.phase === 'syncing'} onclick={() => vm.syncNow()}><Icon name="repeat" size={18} />Sync now</button>
			<button class="secondary" onclick={() => (changing = true)}>Change password…</button>
			{#if keysOffered}<button class="secondary" onclick={() => (keysOpen = true)}>API keys…</button>{/if}
			<button class="secondary" onclick={() => (confirmSignOut = true)}><Icon name="logout" size={18} />Sign out</button>
			<button class="secondary danger" onclick={() => (deleting = true)}>Delete the account…</button>
		</div>
		{#if s.state && s.state.refused.length > 0}
			<div class="refused" role="status">
				<p><Icon name="warning" size={16} />Pallino Cloud refused these as they are; they stay here and go again once they change:</p>
				<ul>
					{#each s.state.refused as r (r.kind + r.id)}
						<li>{r.kind === 'project' ? 'Project' : r.kind === 'note' ? 'Note' : 'Task'} “{r.name || 'Untitled'}”: {r.reason}</li>
					{/each}
				</ul>
			</div>
		{/if}
		{#if s.state && s.state.conflicts.length > 0}
			<p class="help">
				{#each s.state.conflicts as c (c.renamed)}The account has another space called “{c.kept}”: this one is “{c.renamed}” here. {/each}Rename or
				delete one to tidy up.
			</p>
		{/if}
		{#if s.capabilities?.sharing}
			<form
				class="join"
				onsubmit={(e) => {
					e.preventDefault();
					openInvite();
				}}
			>
				<label
					>Join a shared space<input
						placeholder="Paste the link of an invitation"
						aria-label="Link of an invitation"
						bind:value={joinLink}
					/></label
				>
				<button class="secondary" disabled={joinLink.trim() === ''}>Open</button>
			</form>
		{/if}
		<p class="help">
			Tasks, notes, projects and spaces stay in step with the phone and with other computers. Everything stays here too: Pallino
			works offline, and what changes meanwhile goes when the network is back.
		</p>
	{:else}
		{#if expired}
			<p class="status" data-phase="failed">The session for {expired.email} has ended: sign in again to go on syncing. Nothing here was touched.</p>
		{:else}
			<p class="help">Sign in to keep this computer in step with the phone and your other computers, and to share spaces.</p>
		{/if}
		<div class="seg" role="tablist" aria-label="Account">
			<button role="tab" aria-selected={mode === 'signIn'} onclick={() => ((mode = 'signIn'), vm.clearError())}>Sign in</button>
			<button role="tab" aria-selected={mode === 'register'} onclick={() => ((mode = 'register'), vm.clearError())}>Create an account</button>
		</div>
		<form class="account" onsubmit={submit}>
			{#if mode === 'signIn'}
				<label>Username or email<input autocomplete="username" required bind:value={login} /></label>
			{:else}
				<div class="row2">
					<label>First name<input autocomplete="given-name" required maxlength="100" bind:value={firstName} /></label>
					<label>Last name<input autocomplete="family-name" required maxlength="100" bind:value={lastName} /></label>
				</div>
				<div class="row2">
					<label>Email<input type="email" autocomplete="email" required bind:value={email} /></label>
					<label>Username (optional)<input autocomplete="username" pattern="[a-z0-9_]{'{'}3,40{'}'}" bind:value={username} /></label>
				</div>
			{/if}
			<label
				>Password<input
					type="password"
					autocomplete={mode === 'signIn' ? 'current-password' : 'new-password'}
					required
					minlength={mode === 'register' ? 15 : undefined}
					bind:value={password}
				/></label
			>
			{#if mode === 'register'}<p class="help">At least 15 characters: a few words you'll remember make a good one.</p>{/if}
			{#if s.error}<p class="error" role="alert">{s.error}</p>{/if}
			<div class="buttons">
				<button class="primary" disabled={s.busy}>{mode === 'signIn' ? 'Sign in' : 'Create the account'}</button>
			</div>
		</form>
		<p class="help">The account is on this Pallino Cloud ({location.host}). What is on this computer stays, and goes to the account.</p>
	{/if}
</section>

{#if confirmSignOut}
	<ConfirmDialog
		open
		title="Sign out of Pallino Cloud?"
		message="Everything stays on this computer. Signing in again brings it in step with the account."
		choices={[{ label: 'Sign out', action: () => void vm.signOut().then(() => toast('Signed out')) }]}
		onclose={() => (confirmSignOut = false)}
	/>
{/if}

<Dialog open={deleting} label="Delete the account" onclose={() => ((deleting = false), (deletePassword = ''), vm.clearError())} width={460}>
	<form
		class="box"
		onsubmit={async (e) => {
			e.preventDefault();
			const r = await vm.deleteAccount(deletePassword);
			if (r.ok) {
				deleting = false;
				deletePassword = '';
				toast('The account is deleted. Everything stays on this computer.');
			}
		}}
	>
		<h2>Delete the account?</h2>
		<p>
			Pallino Cloud forgets everything it keeps for it. Spaces you own disappear for whoever you shared them with. What is on this computer and on
			the phone stays.
		</p>
		<label>Password<input type="password" autocomplete="current-password" required bind:value={deletePassword} /></label>
		{#if s.error}<p class="error" role="alert">{s.error}</p>{/if}
		<div class="buttons end">
			<button type="button" class="secondary" onclick={() => (deleting = false)}>Cancel</button>
			<button class="primary danger-fill" disabled={s.busy || deletePassword === ''}>Delete the account</button>
		</div>
	</form>
</Dialog>

<ApiKeysDialog open={keysOpen} onclose={() => (keysOpen = false)} />

<Dialog open={changing} label="Change password" onclose={() => ((changing = false), (currentPassword = newPassword = ''), vm.clearError())} width={460}>
	<form
		class="box"
		onsubmit={async (e) => {
			e.preventDefault();
			const r = await vm.changePassword(currentPassword, newPassword);
			if (r.ok) {
				changing = false;
				currentPassword = newPassword = '';
				toast('Password changed: the other devices sign in again with it');
			}
		}}
	>
		<h2>Change the password</h2>
		<label>Current password<input type="password" autocomplete="current-password" required bind:value={currentPassword} /></label>
		<label>New password<input type="password" autocomplete="new-password" required minlength="15" bind:value={newPassword} /></label>
		<p class="help">Every device signs in again with the new one.</p>
		{#if s.error}<p class="error" role="alert">{s.error}</p>{/if}
		<div class="buttons end">
			<button type="button" class="secondary" onclick={() => (changing = false)}>Cancel</button>
			<button class="primary" disabled={s.busy}>Change</button>
		</div>
	</form>
</Dialog>

<style>
	section {
		display: flex;
		flex-direction: column;
		gap: 12px;
		padding: 20px 22px;
		border: 1px solid var(--line);
		border-radius: 12px;
		background: var(--workspace-toolbar);
	}
	h2 {
		margin: 0;
		font-size: 15px;
		font-weight: 660;
		letter-spacing: -.012em;
		display: flex;
		align-items: center;
		gap: 8px;
	}
	.box {
		padding: 22px 24px;
	}
	.box h2 {
		font-size: 18px;
	}
	.who {
		margin: 0;
		font-size: 14px;
		display: flex;
		flex-wrap: wrap;
		gap: 4px 10px;
	}
	.faint,
	.help {
		color: var(--faint);
	}
	.help {
		margin: 0;
		font-size: 13px;
		line-height: 1.45;
	}
	.status {
		margin: 0;
		display: flex;
		align-items: center;
		gap: 8px;
		font-size: 14px;
	}
	.status[data-phase='failed'] {
		color: var(--danger);
	}
	.dot {
		width: 9px;
		height: 9px;
		border-radius: 50%;
		background: var(--outline);
		flex: none;
	}
	.dot.live {
		background: #2e9d5b;
	}
	label {
		display: flex;
		flex-direction: column;
		gap: 6px;
		font-size: 13px;
		color: var(--muted);
		flex: 1;
	}
	input {
		border: 1px solid var(--line);
		background: var(--surface);
		border-radius: 9px;
		padding: 9px 12px;
		font-size: 14px;
		color: var(--text);
	}
	input:focus {
		border-color: var(--muted);
	}
	form.account,
	form.box {
		display: flex;
		flex-direction: column;
		gap: 12px;
	}
	form.box p {
		margin: 0;
	}
	.join {
		display: flex;
		align-items: flex-end;
		gap: 8px;
	}
	.row2 {
		display: grid;
		grid-template-columns: repeat(2, minmax(0, 1fr));
		gap: 12px;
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
	.seg button[aria-selected='true'] {
		background: var(--accent);
		border-color: var(--accent);
		color: var(--on-accent);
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
	.secondary,
	.primary {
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
		color: var(--text);
	}
	.secondary:hover {
		background: var(--chip);
	}
	.primary {
		background: var(--accent);
		border-color: var(--accent);
		color: var(--on-accent);
	}
	.primary:hover {
		opacity: 0.88;
	}
	.danger {
		color: var(--danger);
	}
	.danger-fill {
		background: var(--danger);
		border-color: var(--danger);
	}
	.error {
		margin: 0;
		color: var(--danger);
		font-size: 13px;
	}
	.refused {
		border: 1px solid var(--line);
		border-radius: 9px;
		background: var(--surface);
		padding: 10px 14px;
		font-size: 13.5px;
	}
	.refused p {
		margin: 0;
		display: flex;
		align-items: center;
		gap: 6px;
	}
	.refused ul {
		margin: 6px 0 0;
		padding-left: 22px;
	}
	@media (max-width: 700px) {
		section {
			padding: 16px;
		}
		input {
			min-height: 44px;
			font-size: 16px;
		}
	}
	@media (max-width: 600px) {
		.row2 {
			grid-template-columns: minmax(0, 1fr);
		}
		.join {
			flex-direction: column;
			align-items: stretch;
		}
	}
</style>
