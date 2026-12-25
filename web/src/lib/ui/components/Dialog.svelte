<script lang="ts">
	import { untrack, type Snippet } from 'svelte';
	import { phone } from '$lib/ui/phone.svelte';
	import { topDialog } from './topDialog.svelte';

	/**
	 * A modal on the native <dialog>: the browser keeps the focus inside it and closes it with Esc. [onclose] runs
	 * however it closes. On a phone it is a sheet that comes up from the bottom, or with [full] a page of its own. [high]: near the top
	 * of the window, for what grows as it is written in.
	 */
	let {
		open,
		label,
		onclose,
		width = 560,
		radius = undefined,
		plain = false,
		full = false,
		high = false,
		calm = false,
		children
	}: {
		open: boolean;
		label: string;
		onclose: () => void;
		width?: number;
		radius?: number;
		plain?: boolean;
		full?: boolean;
		high?: boolean;
		/** The focus goes to it, not to the first thing in it, unless that asks for it: as on a phone. */
		calm?: boolean;
		children: Snippet;
	} = $props();

	let el = $state<HTMLDialogElement>();
	let content = $state<HTMLDivElement>();
	/** Closed with Esc: [onclose] was called by the cancel event, the close event that follows says nothing more. */
	let cancelled = false;

	$effect(() => {
		if (!el) return;
		if (open && !el.open) {
			// opened again before the close event of Esc came: that event is not for this opening
			cancelled = false;
			el.showModal();
			// on a phone the focus the browser gives to the first thing in it would bring the keyboard up, or ring a row
			// nobody chose: only what asks for the focus (a search, Add) has it
			const first = document.activeElement;
			if ((phone.current || calm) && first instanceof HTMLElement && el.contains(first) && !first.autofocus) content?.focus({ preventScroll: true });
		} else if (!open && el.open) el.close();
	});

	$effect(() => {
		const box = el;
		if (!open || !box) return;
		untrack(() => topDialog.put(box));
		return () => topDialog.take(box);
	});

	// a phone's keyboard: what it covers (where the page doesn't get shorter for it, as in Safari) is left free
	$effect(() => {
		const view = window.visualViewport;
		const box = el;
		if (!open || !phone.current || !view || !box) return;
		const fit = () => {
			box.style.setProperty('--keyboard', `${Math.max(0, Math.round(window.innerHeight - view.height - view.offsetTop))}px`);
			// and the page moves up with it
			box.style.setProperty('--moved', `${Math.max(0, Math.round(view.offsetTop))}px`);
		};
		fit();
		view.addEventListener('resize', fit);
		view.addEventListener('scroll', fit);
		return () => {
			view.removeEventListener('resize', fit);
			view.removeEventListener('scroll', fit);
		};
	});
</script>

<dialog
	bind:this={el}
	aria-label={label}
	class:plain
	class:full
	class:high
	style:--width={`${width}px`}
	style:--radius={radius != null ? `${radius}px` : undefined}
	oncancel={() => {
		// Esc (or a phone's Back): told at once, not a moment after with the close event; asked for again right away
		// (Ctrl / in Add, as soon as its guide is closed), the dialog opens again instead of staying closed
		cancelled = true;
		onclose();
	}}
	onclose={() => {
		// told already by the cancel event
		if (cancelled) {
			cancelled = false;
			return;
		}
		// the event comes a moment after: the dialog may have been opened again
		if (!el?.open) onclose();
	}}
	onclick={(e) => {
		// a click on the backdrop (the dialog itself, outside its content) closes it
		if (e.target === el) onclose();
	}}
>
	{#if open}
		<div class="content" tabindex="-1" bind:this={content}>{@render children()}</div>
	{/if}
</dialog>

<style>
	dialog {
		width: min(var(--width), calc(100vw - 32px));
		max-height: calc(100vh - 48px);
		padding: 0;
		border: 0;
		border-radius: var(--radius, 28px);
		background: var(--elevated);
		color: var(--text);
		box-shadow: 0 24px 64px rgba(0, 0, 0, 0.45);
		overflow: hidden;
	}
	dialog[open] {
		animation: appear 0.14s ease-out;
	}
	dialog[open]::backdrop {
		animation: fade 0.2s ease-out;
	}
	@keyframes appear {
		from {
			opacity: 0;
			transform: translateY(10px) scale(0.985);
		}
	}
	@keyframes fade {
		from {
			opacity: 0;
		}
	}
	dialog.high {
		margin-top: 9vh;
	}
	dialog.plain {
		background: transparent;
		box-shadow: none;
		overflow: visible;
	}
	dialog::backdrop {
		background: var(--scrim);
	}
	.content {
		max-height: calc(100vh - 48px);
		overflow: auto;
		outline: none;
	}
	.plain .content {
		overflow: visible;
	}
	@media (max-width: 860px) {
		dialog {
			width: 100%;
			max-width: 100%;
			max-height: calc(100dvh - 32px - var(--safe-top) - var(--keyboard, 0px) - var(--moved, 0px));
			margin: auto 0 var(--keyboard, 0px);
			border-radius: 28px 28px 0 0;
			box-shadow: none;
		}
		dialog[open] {
			display: flex;
			flex-direction: column;
			animation: rise 0.24s cubic-bezier(0.2, 0.8, 0.2, 1);
		}
		@keyframes rise {
			from {
				transform: translateY(100%);
			}
		}
		.content {
			flex: 1 1 auto;
			min-height: 0;
			max-height: none;
			overflow: auto;
			overscroll-behavior: contain;
			padding-top: 12px;
			padding-bottom: var(--safe-bottom);
		}
		dialog.plain,
		dialog.full {
			overflow: hidden;
		}
		dialog.full {
			height: calc(var(--screen) - var(--keyboard, 0px) - var(--moved, 0px));
			margin-top: var(--moved, 0px);
			max-height: none;
			border-radius: 0;
			background: var(--surface);
		}
		.full .content {
			padding: 0;
			display: flex;
			flex-direction: column;
		}
		.full .content > :global(*) {
			flex: 1 0 auto;
		}
	}
</style>
