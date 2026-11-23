<script lang="ts">
	import { onDestroy, onMount } from 'svelte';
	import { goto } from '$app/navigation';
	import { SIGNED_OUT, errorText, type CloudAccount } from '$lib/data/account/CloudAccount';
	import type { InvitationPreview } from '$lib/data/sync/remote/SharingApi';
	import PageHeader from '$lib/ui/components/PageHeader.svelte';
	import { shell } from '$lib/ui/context';
	import { PALETTES } from '$lib/ui/theme/palettes';

	/**
	 * The page an invitation's link opens: PUBLIC_URL/invite#<secret> (pallino-cloud's API.md, «Inviti»). The secret is
	 * in the fragment, so it never reaches a server's logs; it is kept for this tab while one signs in.
	 */
	const { app, toast } = shell();
	const KEY = 'pallino.invite';

	let account = $state<CloudAccount>(SIGNED_OUT);
	let secret = $state('');
	let preview = $state<InvitationPreview | null>(null);
	let error = $state<string | null>(null);
	let name = $state('');
	let joining = $state(false);
	const stop = app.cloud.observeAccount().subscribe((a) => (account = a));
	onDestroy(stop);

	onMount(() => {
		const fromLink = decodeURIComponent(location.hash.replace(/^#/, '')).trim();
		if (fromLink) {
			try {
				sessionStorage.setItem(KEY, fromLink);
			} catch {
				// kept in the page only
			}
			// out of the address bar and of the history: it is a secret
			history.replaceState(history.state, '', '/invite');
		}
		try {
			secret = fromLink || sessionStorage.getItem(KEY) || '';
		} catch {
			secret = fromLink;
		}
	});

	$effect(() => {
		if (account.kind !== 'signedIn' || !secret || preview || error) return;
		name = `${account.profile.firstName} ${account.profile.lastName}`.trim();
		void app.cloud.preview(secret).then((r) => {
			if (r.ok) preview = r.value;
			else error = errorText(r.error);
		});
	});

	async function join() {
		joining = true;
		const r = await app.cloud.join(secret, name);
		joining = false;
		if (!r.ok) {
			error = errorText(r.error);
			return;
		}
		try {
			sessionStorage.removeItem(KEY);
		} catch {
			// nothing kept
		}
		toast(`You joined “${preview?.spaceName}”`);
		void goto('/tasks');
	}
</script>

<PageHeader title="Join a space" subtitle="An invitation to a shared space on Pallino Cloud" />

<div class="panel">
	<div class="card">
		{#if !secret}
			<p>This link has no invitation in it. Ask for a new one, or paste it in Profile → Pallino Cloud → Join a shared space.</p>
		{:else if account.kind !== 'signedIn'}
			<h2>Sign in first</h2>
			<p>
				Invitations are for accounts on this Pallino Cloud ({location.host}). Sign in, or make an account, in Profile: then come back here, the
				invitation waits for you.
			</p>
			<a class="primary" href="/profile">Go to Profile</a>
		{:else if error}
			<h2>This invitation can’t be used</h2>
			<p class="error">{error}</p>
			<a class="secondary" href="/tasks">Back to Pallino</a>
		{:else if !preview}
			<p class="faint">Asking Pallino Cloud about the invitation…</p>
		{:else}
			<h2><span class="dot" style:background={PALETTES[preview.palette]?.main ?? PALETTES[0].main}></span>{preview.spaceName}</h2>
			<p>
				{preview.owner.name || preview.owner.username} (@{preview.owner.username}) invites you. {preview.members}
				{preview.members === 1 ? 'person is' : 'people are'} in it.
			</p>
			<p class="faint">You'll see and change everything in it: tasks, notes, projects. It stays the owner's; you can leave it whenever you want.</p>
			<label>Your name in this space<input bind:value={name} maxlength="100" /></label>
			<div class="buttons">
				<a class="secondary" href="/tasks">Not now</a>
				<button class="primary" disabled={joining} onclick={join}>Join “{preview.spaceName}”</button>
			</div>
		{/if}
	</div>
</div>

<style>
	.panel {
		flex: 1;
		min-height: 0;
		background: var(--surface);
		border-radius: var(--radius-page) 0 0 0;
		padding: 28px 40px;
		overflow-y: auto;
	}
	.card {
		max-width: 560px;
		display: flex;
		flex-direction: column;
		gap: 12px;
		font-size: 15px;
	}
	h2 {
		margin: 0;
		font-size: 22px;
		display: flex;
		align-items: center;
		gap: 10px;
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
	.dot {
		width: 14px;
		height: 14px;
		border-radius: 50%;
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
	.buttons {
		display: flex;
		gap: 8px;
		justify-content: flex-end;
	}
	.primary,
	.secondary {
		height: 42px;
		padding: 0 16px;
		border-radius: 999px;
		border: 1px solid var(--line);
		display: inline-flex;
		align-items: center;
		font-weight: 500;
		font-size: 15px;
		text-decoration: none;
		color: var(--text);
		background: var(--surface);
		align-self: flex-start;
	}
	.buttons .primary,
	.buttons .secondary {
		align-self: auto;
	}
	.primary {
		background: var(--accent);
		border-color: var(--accent);
		color: var(--on-accent);
	}
	@media (max-width: 600px) {
		.panel {
			padding: 20px 16px;
		}
	}
</style>
