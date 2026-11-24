<script lang="ts">
	import { onMount } from 'svelte';

	/*
	 * The app updates itself (docs/WEB.md, phase 5): a new service worker waits, and "New version" says so. A click
	 * activates it and reloads; the database's migrations run when the new version opens it.
	 */
	let needRefresh = $state(false);
	let update: ((reload?: boolean) => Promise<void>) | null = null;

	onMount(async () => {
		if (!('serviceWorker' in navigator) || import.meta.env.DEV) return;
		const { registerSW } = await import('virtual:pwa-register');
		update = registerSW({
			immediate: true,
			onNeedRefresh() {
				// the first worker, seen on its way to being active (Firefox, a page opened right after the first), isn't a
				// new version: no worker before it has this page
				if (navigator.serviceWorker.controller) needRefresh = true;
			}
		});
	});
</script>

{#if needRefresh}
	<div class="update" role="status">
		<span>New version of Pallino</span>
		<button onclick={() => update?.(true)}>Reload</button>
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
