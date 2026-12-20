<script lang="ts">
	import { untrack } from 'svelte';
	import { goto } from '$app/navigation';
	import { page } from '$app/state';
	import { MAX_SPACES } from '$lib/data/spaces/Space';
	import Dialog from '$lib/ui/components/Dialog.svelte';
	import { shell } from '$lib/ui/context';
	import { sectionHref, spacesHref } from '$lib/ui/navigation';
	import { PALETTES, PALETTE_NAMES } from '$lib/ui/theme/palettes';

	let { open, onclose }: { open: boolean; onclose: () => void } = $props();
	const { vm, toast } = shell();

	let name = $state('');
	let palette = $state(0);
	const count = $derived(vm.uiState.spaces.length);

	$effect(() => {
		if (!open) return;
		untrack(() => {
			name = '';
			// the first colour no space has yet
			const used = new Set(vm.uiState.spaces.map((s) => s.space.palette));
			palette = Math.max(0, PALETTES.findIndex((_, i) => !used.has(i)));
		});
	});

	async function create(e: SubmitEvent) {
		e.preventDefault();
		if (!name.trim()) return;
		const id = await vm.addSpace(name, palette);
		onclose();
		// from the page of the spaces, it opens there
		if (id) void goto(page.url.pathname === '/spaces' ? spacesHref(id) : sectionHref('tasks', { space: id, project: null }));
		else toast(`There can be ${MAX_SPACES} spaces at most`);
	}
</script>

<Dialog {open} label="New space" {onclose} width={460}>
	<form class="box" onsubmit={create}>
		<h2>New space</h2>
		{#if count >= MAX_SPACES}
			<p>There are already {MAX_SPACES} spaces, the most there can be. Delete one in Spaces to make another.</p>
		{:else}
			<!-- svelte-ignore a11y_autofocus -->
			<input bind:value={name} placeholder="University, Work, Home…" aria-label="Name" autofocus />
			<div class="colours" role="radiogroup" aria-label="Colour">
				{#each PALETTES as p, i (i)}
					<button
						type="button"
						role="radio"
						aria-checked={palette === i}
						aria-label={PALETTE_NAMES[i]}
						title={PALETTE_NAMES[i]}
						style:background={p.main}
						onclick={() => (palette = i)}
					></button>
				{/each}
			</div>
		{/if}
		<footer>
			<button type="button" class="ghost" onclick={onclose}>Cancel</button>
			{#if count < MAX_SPACES}<button type="submit" class="primary" style:background={PALETTES[palette].main} disabled={!name.trim()}>Create</button>{/if}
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
	.colours {
		display: flex;
		flex-wrap: wrap;
		gap: 10px;
	}
	.colours button {
		width: 36px;
		height: 36px;
		border-radius: 50%;
		border: 3px solid transparent;
	}
	.colours button[aria-checked='true'] {
		border-color: var(--surface);
		box-shadow: 0 0 0 2px var(--text);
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
