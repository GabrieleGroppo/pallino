<script lang="ts">
	import { untrack } from 'svelte';
	import { goto } from '$app/navigation';
	import { page } from '$app/state';
	import { MAX_SPACES } from '$lib/data/spaces/Space';
	import { availablePalette } from '$lib/data/spaces/spacePalettes';
	import Dialog from '$lib/ui/components/Dialog.svelte';
	import { shell } from '$lib/ui/context';
	import { placeHref, spacesHref } from '$lib/ui/navigation';
	import { PALETTES } from '$lib/ui/theme/palettes';
	import LookPicker from './LookPicker.svelte';

	let { open, onclose }: { open: boolean; onclose: () => void } = $props();
	const { app, vm, toast } = shell();

	let name = $state('');
	let palette = $state(0);
	const spaces = $derived(vm.pool.spaces);

	$effect(() => {
		if (!open) return;
		untrack(() => {
			name = '';
			palette = availablePalette(spaces, 0);
		});
	});

	async function create(e: SubmitEvent) {
		e.preventDefault();
		if (!name.trim()) return;
		const made = await app.spaces.add(name, palette);
		onclose();
		// from the page of the spaces, it opens there
		if (made.kind === 'added') void goto(page.url.pathname === '/spaces' ? spacesHref(made.space.id) : placeHref('tasks', { space: made.space.id, tag: null }));
		else toast(`There can be ${MAX_SPACES} spaces at most`);
	}
</script>

<Dialog {open} label="New space" {onclose} width={460}>
	<form class="box" onsubmit={create}>
		<h2>New space</h2>
		{#if spaces.length >= MAX_SPACES}
			<p>There are already {MAX_SPACES} spaces, the most there can be. Delete one in Spaces to make another.</p>
		{:else}
			<!-- svelte-ignore a11y_autofocus -->
			<input bind:value={name} placeholder="University, Work, Home…" aria-label="Name" autocomplete="off" autofocus />
			<LookPicker value={palette} others={spaces} onpick={(i) => (palette = i)} />
		{/if}
		<footer>
			<button type="button" class="ghost" onclick={onclose}>Cancel</button>
			{#if spaces.length < MAX_SPACES}<button type="submit" class="primary" style:background={PALETTES[palette].main} disabled={!name.trim()}>Create</button>{/if}
		</footer>
	</form>
</Dialog>

<style>
	.box {
		padding: 24px 28px;
		display: flex;
		flex-direction: column;
		gap: 16px;
	}
	h2 {
		margin: 0;
		font-size: 22px;
	}
	p {
		margin: 0;
		color: var(--muted);
	}
	input {
		border: 0;
		background: var(--chip);
		border-radius: 14px;
		padding: 12px 14px;
		font-size: 16px;
		outline: none;
	}
	footer {
		display: flex;
		justify-content: flex-end;
		gap: 10px;
	}
	footer button {
		height: 44px;
		padding: 0 22px;
		border-radius: 999px;
		border: 0;
		font-weight: 500;
	}
	.ghost {
		background: var(--chip);
	}
	.primary {
		color: #fff;
	}
	.primary:disabled {
		opacity: 0.5;
	}
</style>
