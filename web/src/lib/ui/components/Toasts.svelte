<script lang="ts" module>
	export interface Toast {
		id: number;
		message: string;
		undo?: () => void | Promise<void>;
		/** What the action says: Undo unless told ("Open"). */
		label?: string;
	}
</script>

<script lang="ts">
	import Icon from './Icon.svelte';
	import { topDialog } from './topDialog.svelte';

	let { toasts, ondismiss }: { toasts: Toast[]; ondismiss: (id: number) => void } = $props();

	// over a dialog, they are in it: outside they would be under it, out of reach
	let el = $state<HTMLDivElement>();
	let home: HTMLElement | null = null;
	$effect(() => {
		if (!el) return;
		home ??= el.parentElement;
		const to = topDialog.current ?? home;
		if (to && el.parentElement !== to) to.append(el);
	});
</script>

<div class="toasts" bind:this={el} role="status" aria-live="polite">
	{#each toasts as t (t.id)}
		<div class="toast">
			<span>{t.message}</span>
			{#if t.undo}
				<button
					class="undo"
					onclick={async () => {
						ondismiss(t.id);
						await t.undo?.();
					}}>{#if (t.label ?? 'Undo') === 'Undo'}<Icon name="undo" size={16} />{/if}{t.label ?? 'Undo'}</button
				>
			{/if}
			<button class="close" aria-label="Dismiss" onclick={() => ondismiss(t.id)}><Icon name="close" size={16} /></button>
		</div>
	{/each}
</div>

<style>
	.toasts {
		position: fixed;
		left: 50%;
		bottom: 24px;
		transform: translateX(-50%);
		display: flex;
		flex-direction: column;
		gap: 8px;
		z-index: 50;
		pointer-events: none;
	}
	.toast {
		pointer-events: auto;
		display: flex;
		align-items: center;
		gap: 12px;
		min-width: 280px;
		max-width: min(560px, calc(100vw - 32px));
		padding: 10px 10px 10px 18px;
		border-radius: 16px;
		background: var(--toast);
		color: #fff;
		font-size: 15px;
		box-shadow: 0 8px 24px rgba(0, 0, 0, 0.3);
	}
	span {
		flex: 1;
	}
	button {
		border: 0;
		background: transparent;
		color: #fff;
		display: flex;
		align-items: center;
		gap: 6px;
		border-radius: 999px;
		padding: 6px 10px;
		font-weight: 500;
	}
	.undo {
		color: #b9cbf3;
	}
	button:hover {
		background: rgba(255, 255, 255, 0.1);
	}
	/* at the top, as on Android: the bottom has the navigation and the + */
	@media (max-width: 860px) {
		.toasts {
			bottom: auto;
			top: calc(84px + var(--safe-top));
			width: calc(100vw - 32px);
		}
		/* over a sheet there is nothing up there */
		:global(dialog:not(.full)) > .toasts {
			top: calc(12px + var(--safe-top));
		}
		.toast {
			max-width: none;
			min-height: 52px;
			animation: drop 0.2s ease-out;
		}
		@keyframes drop {
			from {
				opacity: 0;
				transform: translateY(-12px);
			}
		}
	}
</style>
