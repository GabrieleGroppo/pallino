<script lang="ts">
	import type { Snippet } from 'svelte';
	import Icon from './Icon.svelte';

	/**
	 * A choice on the frame's header: outlined, filled when on. [solid] is the "Filters" button's look; [round] shows only
	 * the icon, its words ([label]) for those who can't see it (a phone's header).
	 */
	let {
		pressed = undefined,
		icon = undefined,
		solid = false,
		round = false,
		small = false,
		label = undefined,
		disabled = false,
		badge = 0,
		count = undefined,
		onclick,
		children
	}: {
		pressed?: boolean;
		icon?: string;
		solid?: boolean;
		round?: boolean;
		small?: boolean;
		label?: string;
		/** Not to be chosen now (a pomodoro going on, for its presets). */
		disabled?: boolean;
		badge?: number;
		count?: number;
		onclick: () => void;
		children?: Snippet;
	} = $props();
</script>

<button class="chip" class:solid class:round class:small aria-pressed={pressed} aria-label={label} title={round ? label : undefined} {disabled} {onclick}>
	{#if icon}<Icon name={icon} size={round ? 22 : 18} />{/if}
	{#if !round}{@render children?.()}{/if}
	{#if count != null}<span class="count" aria-hidden="true">{count}</span>{/if}
	{#if badge > 0}{#if round}<span class="on"></span>{:else}<span class="badge">{badge}</span>{/if}{/if}
</button>

<style>
	.chip {
		position: relative;
		height: 36px;
		padding: 0 15px;
		border-radius: 999px;
		border: 1px solid var(--frame-outline);
		background: transparent;
		color: var(--frame-title);
		font-size: 14.5px;
		font-weight: 500;
		display: flex;
		align-items: center;
		gap: 8px;
		flex: none;
		white-space: nowrap;
		transition: background-color 0.12s ease;
	}
	.chip:hover {
		background: var(--frame-hover);
	}
	.chip[aria-pressed='true'] {
		background: var(--frame-pill);
		border-color: var(--frame-pill);
		color: var(--frame-on-pill);
		font-weight: 700;
	}
	/* (after the pressed one, as specific: a disabled chip under the mouse keeps its own background) */
	.chip:disabled {
		opacity: 0.45;
		cursor: default;
	}
	.chip:disabled:not([aria-pressed='true']) {
		background: transparent;
	}
	.count {
		font-size: 13px;
		font-weight: 400;
		opacity: 0.7;
	}
	.solid {
		border: 0;
		background: var(--frame-strong);
	}
	.solid:hover {
		background: var(--frame-strong-hover);
	}
	.round {
		width: 44px;
		height: 44px;
		padding: 0;
		border: 0;
		justify-content: center;
		background: var(--frame-strong);
	}
	.round:hover {
		background: var(--frame-strong-hover);
	}
	.on {
		position: absolute;
		top: 8px;
		right: 8px;
		width: 10px;
		height: 10px;
		border-radius: 50%;
		background: var(--frame-pill);
		box-shadow: 0 0 0 2px var(--frame);
	}
	.badge {
		min-width: 20px;
		height: 20px;
		border-radius: 999px;
		background: var(--frame-pill);
		color: var(--frame-on-pill);
		font-size: 12px;
		font-weight: 700;
		display: flex;
		align-items: center;
		justify-content: center;
		padding: 0 6px;
	}
	@media (max-width: 860px) {
		.chip:not(.round) {
			height: 40px;
		}
		.chip.small {
			height: 34px;
			padding: 0 14px;
			font-size: 14px;
		}
	}
</style>
