<script lang="ts">
	import { onMount } from 'svelte';
	import { errorText } from '$lib/data/account/CloudAccount';
	import { shell } from '$lib/ui/context';
	import Page from '$lib/ui/shell/Page.svelte';

	/**
	 * The page the link of a forgotten password opens: PUBLIC_URL/reset#<secret> (pallino-cloud's API.md, «Password
	 * dimenticata»). The secret is in the fragment, so it never reaches a server's logs, and it is kept in this page only.
	 */
	const { app } = shell();
	let secret = $state('');
	let password = $state('');
	let busy = $state(false);
	let error = $state<string | null>(null);
	let outcome = $state<'choosing' | 'done' | 'gone'>('choosing');

	function readLink() {
		const fromLink = location.hash.slice(1);
		if (!fromLink) return;
		secret = fromLink;
		outcome = 'choosing';
		error = null;
		// out of the address bar and of the history: it is a secret
		history.replaceState(history.state, '', '/reset');
	}
	onMount(readLink);

	async function submit(e: SubmitEvent) {
		e.preventDefault();
		busy = true;
		error = null;
		const r = await app.cloud.resetPassword(secret, password);
		busy = false;
		if (r.ok) {
			secret = password = '';
			outcome = 'done';
		} else if (r.error.kind === 'rejected' && r.error.code === 'gone') outcome = 'gone';
		else error = errorText(r.error);
	}
</script>

<svelte:window onhashchange={readLink} />

<Page title="Choose a new password" crumbs={[{ label: 'new password' }]}>
	<div class="card">
		{#if outcome === 'done'}
			<h2>Password changed</h2>
			<p role="status">Sign in with it, here and on your other devices. What is on them stays, and goes on syncing once you are in.</p>
			<a class="primary" href="/profile">Sign in here</a>
		{:else if outcome === 'gone'}
			<h2>This link no longer works</h2>
			<p role="alert">
				It works once, and for an hour. To get another, use <em>Forgot password?</em> where you sign in, and open the latest email.
			</p>
			<a class="primary" href="/profile">Go to sign in</a>
		{:else if !secret}
			<p>
				This page opens from the link in the email. To get one, use <em>Forgot password?</em> where you sign in.
			</p>
			<a class="primary" href="/profile">Go to sign in</a>
		{:else}
			<form onsubmit={submit}>
				<h2>Choose a new password</h2>
				<label>New password<input type="password" autocomplete="new-password" required minlength="15" bind:value={password} /></label>
				<p class="faint">At least 15 characters: a few words you'll remember make a good one. Every device signs in again with it.</p>
				{#if error}<p class="error" role="alert">{error}</p>{/if}
				<button class="primary" disabled={busy}>Change the password</button>
			</form>
		{/if}
	</div>
</Page>

<style>
	.card,
	form {
		max-width: 560px;
		display: flex;
		flex-direction: column;
		gap: 12px;
		font-size: 15px;
	}
	h2 {
		margin: 0;
		font-size: 22px;
	}
	p {
		margin: 0;
	}
	.faint {
		color: var(--faint);
	}
	.error {
		color: var(--danger);
	}
	label {
		display: flex;
		flex-direction: column;
		gap: 6px;
		font-size: 13px;
		color: var(--faint);
	}
	input {
		border: 1px solid var(--line);
		background: var(--surface);
		border-radius: 12px;
		padding: 9px 12px;
		font-size: 15px;
		color: var(--text);
	}
	.primary {
		height: 42px;
		padding: 0 16px;
		border-radius: 999px;
		border: 1px solid var(--accent);
		display: inline-flex;
		align-items: center;
		align-self: flex-start;
		font-weight: 500;
		font-size: 15px;
		text-decoration: none;
		background: var(--accent);
		color: var(--on-accent);
	}
</style>
