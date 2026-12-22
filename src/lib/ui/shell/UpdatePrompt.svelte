<script lang="ts">
	import { onMount } from 'svelte';

	/*
	 * The app updates itself (docs/WEB.md, phase 5): a new service worker waits, and "New version" says so. A click
	 * activates it and reloads; the database's migrations run when the new version opens it.
	 */
	let needRefresh = $state(false);
	let registration: ServiceWorkerRegistration | null = null;

	/** A new worker waits. The first one of all isn't a new version: no worker before it has this page. */
	function waiting() {
		if (registration?.waiting && navigator.serviceWorker.controller) needRefresh = true;
	}

	onMount(() => {
		if (!('serviceWorker' in navigator) || import.meta.env.DEV) return;
		// the new version took this page over, asked here or in another tab: one version at a time opens the database
		let reloading = false;
		const had = navigator.serviceWorker.controller != null;
		const taken = () => {
			if (!had || reloading) return;
			reloading = true;
			location.reload();
		};
		navigator.serviceWorker.addEventListener('controllerchange', taken);
		void navigator.serviceWorker
			// from the root, whatever page registers it
			.register('/service-worker.js', { scope: '/' })
			.then((r) => {
				registration = r;
				waiting();
				r.addEventListener('updatefound', () => {
					const coming = r.installing;
					coming?.addEventListener('statechange', () => coming.state === 'installed' && waiting());
				});
			})
			// not allowed (a private window), or offline before the first visit ended: the app works, from the network
			.catch(() => {});
		return () => navigator.serviceWorker.removeEventListener('controllerchange', taken);
	});

	function reload() {
		const worker = registration?.waiting;
		if (worker) worker.postMessage({ type: 'SKIP_WAITING' });
		// it is in charge already: another tab said so
		else location.reload();
	}
</script>

{#if needRefresh}
	<div class="update" role="status">
		<span>New version of Pallino</span>
		<button onclick={reload}>Reload</button>
		<button class="later" onclick={() => (needRefresh = false)}>Later</button>
	</div>
{/if}

<style>
	.update {
		position: fixed;
		right: 24px;
		bottom: 24px;
		z-index: 60;
		display: flex;
		align-items: center;
		gap: 10px;
		padding: 10px 10px 10px 18px;
		border-radius: 16px;
		background: var(--toast);
		color: #fff;
		box-shadow: 0 8px 24px rgba(0, 0, 0, 0.3);
	}
	button {
		border: 0;
		border-radius: 999px;
		padding: 8px 14px;
		background: #fff;
		color: #1b1b21;
		font-weight: 500;
	}
	.later {
		background: transparent;
		color: #fff;
	}
	@media (max-width: 860px) {
		.update {
			left: 16px;
			right: 16px;
			bottom: calc(88px + var(--safe-bottom));
		}
		.update span {
			flex: 1;
		}
	}
</style>
