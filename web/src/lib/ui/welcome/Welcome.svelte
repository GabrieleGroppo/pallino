<script lang="ts">
	import { shell } from '$lib/ui/context';
	import { phone } from '$lib/ui/phone.svelte';

	/**
	 * The first start on this browser (ui/welcome on Android): who you are, and whether to begin with the demo, empty,
	 * or with a backup from the phone. Signing in instead asks only for the account: its name is the one Profile shows.
	 */
	const { app, toast } = shell();
	let first = $state('');
	let last = $state('');
	let busy = $state(false);
	let error = $state('');
	let fileInput = $state<HTMLInputElement>();
	// a computer new to someone who has an account: everything comes from it
	let signingIn = $state(false);
	let login = $state('');
	let password = $state('');

	// the link of who forgot the password, where the server sends it
	let canReset = $state(false);
	let resetAsked = $state('');
	$effect(() => {
		if (signingIn) void app.cloud.capabilities().then((c) => (canReset = c?.passwordReset === true));
	});

	async function forgotPassword() {
		error = resetAsked = '';
		if (!login.trim()) {
			error = 'Write your username or email first.';
			return;
		}
		busy = true;
		const { RESET_ASKED, errorText } = await import('$lib/data/account/CloudAccount');
		const r = await app.cloud.forgotPassword(login);
		busy = false;
		if (r.ok) resetAsked = RESET_ASKED;
		else error = errorText(r.error);
	}

	async function signIn() {
		busy = true;
		error = resetAsked = '';
		const r = await app.cloud.signIn(login, password);
		busy = false;
		if (!r.ok) {
			const { errorText } = await import('$lib/data/account/CloudAccount');
			error = errorText(r.error);
			return;
		}
		password = '';
		// the account's name is the one Profile shows (signIn put it there); a profile without one asks for it
		toast('Signed in: your tasks and notes are on their way');
	}

	async function start(withDemo: boolean) {
		if (!first.trim()) return;
		busy = true;
		error = '';
		try {
			if (withDemo) {
				const demo = (await import('../../../../demo/pallino-demo.json?raw')).default;
				await app.transfer.importBackup(demo);
			}
			await app.settings.update((s) => ({ ...s, firstName: first.trim(), lastName: last.trim() }));
		} catch (e) {
			error = String((e as Error).message ?? e);
		} finally {
			busy = false;
		}
	}

	async function restore(file: File) {
		busy = true;
		error = '';
		try {
			const r = await app.transfer.importBackup(await file.text());
			// a backup with settings brings the name too; one without keeps what was typed here
			if (first.trim()) await app.settings.update((s) => (s.firstName ? s : { ...s, firstName: first.trim(), lastName: last.trim() }));
			toast(`Added ${r.tasks} tasks and ${r.notes} notes`);
		} catch (e) {
			error = String((e as Error).message ?? e);
		} finally {
			busy = false;
		}
	}
</script>

<div class="welcome" role="dialog" aria-modal="true" aria-label="Welcome to Pallino">
	<form
		class="card"
		onsubmit={(e) => {
			e.preventDefault();
			if (!signingIn) void start(false);
			else if (login.trim() && password && !busy) void signIn();
		}}
	>
		<img src="/icons/icon-192.png" alt="" width="72" height="72" />
		<h1>Welcome to Pallino</h1>
		{#if signingIn}
			<!-- the name comes with the account: only what signs in -->
			<p>Sign in to Pallino Cloud: your name, tasks and notes come from the account.</p>
			<div class="names">
				<!-- svelte-ignore a11y_autofocus -->
				<input bind:value={login} placeholder="Username or email" aria-label="Username or email" autofocus autocomplete="username" />
				<input bind:value={password} type="password" placeholder="Password" aria-label="Password" autocomplete="current-password" />
			</div>
			<div class="actions">
				<button type="submit" class="primary" disabled={busy || !login.trim() || !password}>Sign in to Pallino Cloud</button>
			</div>
			{#if canReset}<button type="button" class="link" disabled={busy} onclick={forgotPassword}>Forgot password?</button>{/if}
			<button type="button" class="link" disabled={busy} onclick={() => ((signingIn = false), (error = resetAsked = ''))}>Start without an account</button>
		{:else}
			<p>Tasks and notes on your {phone.current ? 'phone' : 'computer'}. They stay in this browser, and work offline.</p>
			<div class="names">
				<!-- svelte-ignore a11y_autofocus -->
				<input bind:value={first} placeholder="First name" aria-label="First name" autofocus autocomplete="given-name" />
				<input bind:value={last} placeholder="Last name" aria-label="Last name" autocomplete="family-name" />
			</div>
			<div class="actions">
				<button type="button" class="primary" disabled={!first.trim() || busy} onclick={() => start(true)}>Start with the demo</button>
				<button type="submit" class="secondary" disabled={!first.trim() || busy}>Start empty</button>
			</div>
			<button type="button" class="link" disabled={busy} onclick={() => fileInput?.click()}>Restore a backup from the phone…</button>
			<button type="button" class="link" disabled={busy} onclick={() => ((signingIn = true), (error = ''))}>I have a Pallino Cloud account: sign in…</button>
		{/if}
		<input
			bind:this={fileInput}
			type="file"
			accept=".json,application/json"
			hidden
			onchange={(e) => {
				const f = e.currentTarget.files?.[0];
				if (f) void restore(f);
				e.currentTarget.value = '';
			}}
		/>
		{#if error}<p class="error" role="alert">{error}</p>{/if}
		{#if resetAsked}<p role="status">{resetAsked}</p>{/if}
	</form>
</div>

<style>
	.welcome {
		position: fixed;
		inset: 0;
		z-index: 40;
		background: radial-gradient(circle at 30% 20%, #3b2f25, #2b2019 60%);
		display: flex;
		align-items: center;
		justify-content: center;
		padding: 24px;
	}
	.card {
		width: min(480px, 100%);
		background: var(--surface);
		border-radius: 32px;
		padding: 36px 32px 28px;
		display: flex;
		flex-direction: column;
		gap: 14px;
		align-items: stretch;
		text-align: center;
		box-shadow: 0 24px 64px rgba(0, 0, 0, 0.45);
	}
	img {
		align-self: center;
		border-radius: 18px;
	}
	h1 {
		margin: 6px 0 0;
		font-size: 30px;
		letter-spacing: -0.5px;
	}
	p {
		margin: 0;
		color: var(--muted);
		font-size: 15px;
	}
	.names {
		display: flex;
		gap: 10px;
		margin-top: 8px;
	}
	input {
		flex: 1;
		min-width: 0;
		border: 0;
		background: var(--chip);
		border-radius: 14px;
		padding: 13px 14px;
		font-size: 16px;
		outline: none;
	}
	input:focus {
		box-shadow: inset 0 0 0 2px #cbae8b;
	}
	.actions {
		display: flex;
		gap: 10px;
		margin-top: 6px;
	}
	.actions button {
		flex: 1;
		height: 48px;
		border-radius: 999px;
		border: 0;
		font-size: 15px;
		font-weight: 500;
	}
	.primary {
		background: #2e2014;
		color: #fff;
	}
	.secondary {
		background: #f1e7da;
		color: #2e2014;
	}
	button:disabled {
		opacity: 0.45;
	}
	.link {
		border: 0;
		background: none;
		color: var(--muted);
		text-decoration: underline;
		font-size: 14px;
	}
	.error {
		color: var(--danger);
	}
	/* a page of its own in the brand's colours, as the Android app's first one */
	@media (max-width: 860px) {
		.welcome {
			padding: 0;
			align-items: flex-end;
			background: #cbae8b;
			overflow-y: auto;
		}
		.card {
			width: 100%;
			min-height: 64%;
			border-radius: 32px 32px 0 0;
			padding: 60px 24px calc(28px + var(--safe-bottom));
			box-shadow: none;
			position: relative;
		}
		img {
			position: absolute;
			top: -44px;
			width: 88px;
			height: 88px;
			border-radius: 26px;
			box-shadow: 0 8px 24px rgba(46, 32, 20, 0.28);
		}
		h1 {
			margin: 0;
			font-size: 28px;
		}
		.names {
			flex-direction: column;
		}
		input {
			min-height: 52px;
			border-radius: 16px;
		}
		.actions {
			flex-direction: column;
		}
		.actions button {
			flex: none;
			height: 52px;
			font-size: 16px;
		}
		.link {
			min-height: 40px;
		}
	}
</style>
