<script lang="ts">
	import type { Snippet } from 'svelte';

	/**
	 * A modal on the native <dialog>: the browser keeps the focus inside it and closes it with Esc. [onclose] runs
	 * however it closes.
	 */
	let {
		open,
		label,
		onclose,
		width = 560,
		plain = false,
		children
	}: { open: boolean; label: string; onclose: () => void; width?: number; plain?: boolean; children: Snippet } = $props();

	let el = $state<HTMLDialogElement>();

	$effect(() => {
		if (!el) return;
		if (open && !el.open) el.showModal();
		else if (!open && el.open) el.close();
	});
</script>

<dialog
	bind:this={el}
	aria-label={label}
	class:plain
	style:--width={`${width}px`}
	onclose={onclose}
	onclick={(e) => {
		// a click on the backdrop (the dialog itself, outside its content) closes it
		if (e.target === el) onclose();
	}}
>
	{#if open}
		<div class="content">{@render children()}</div>
	{/if}
</dialog>

<style>
	dialog {
		width: min(var(--width), calc(100vw - 32px));
		max-height: calc(100vh - 48px);
		padding: 0;
		border: 0;
		border-radius: 28px;
		background: var(--elevated);
		color: var(--text);
		box-shadow: 0 24px 64px rgba(0, 0, 0, 0.45);
		overflow: hidden;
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
	}
	.plain .content {
		overflow: visible;
	}
</style>
