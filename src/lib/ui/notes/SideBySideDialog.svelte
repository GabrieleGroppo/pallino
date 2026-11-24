<script lang="ts">
	import { goto } from '$app/navigation';
	import type { NoteId } from '$lib/data/ids';
	import type { NoteHeader } from '$lib/data/notes/Note';
	import Dialog from '$lib/ui/components/Dialog.svelte';
	import Icon from '$lib/ui/components/Icon.svelte';
	import { shell } from '$lib/ui/context';
	import { noteHref } from '$lib/ui/navigation';
	import { paletteOf } from '$lib/ui/theme/palettes';

	/** Which note to open beside note [id]. */
	let { id, open, onclose }: { id: NoteId; open: boolean; onclose: () => void } = $props();
	const { app, vm } = shell();

	let query = $state('');
	let notes = $state.raw<NoteHeader[]>([]);
	$effect(() => {
		if (open) return app.notes.observeNoteHeaders().subscribe((v) => (notes = v));
	});
	const candidates = $derived(
		notes
			.filter((n) => n.id !== id && n.type !== 'template' && !n.archived && n.title.toLowerCase().includes(query.trim().toLowerCase()))
			.slice(0, 50)
	);

	function pick(other: NoteId) {
		onclose();
		void goto(noteHref(id, { with: other }));
	}
</script>

<Dialog {open} label="Open a note side by side" {onclose} width={520}>
	<div class="picker">
		<h2>Side by side with…</h2>
		<label class="field"
			><Icon name="search" size={18} /><!-- svelte-ignore a11y_autofocus --><input
				bind:value={query}
				autofocus
				placeholder="A note's title"
				aria-label="Find a note"
			/></label
		>
		<ul>
			{#each candidates as n (n.id)}
				{@const sp = vm.uiState.spaces.find((s) => s.space.id === n.space)?.space}
				<li>
					<button onclick={() => pick(n.id)}>
						<span class="dot" style:background={paletteOf(sp).main}></span>{n.title}<span class="sub">{sp?.name ?? ''}</span>
					</button>
				</li>
			{/each}
		</ul>
	</div>
</Dialog>

<style>
	.picker {
		padding: 22px 24px;
		display: flex;
		flex-direction: column;
		gap: 12px;
	}
	h2 {
		margin: 0;
		font-size: 21px;
	}
	.field {
		display: flex;
		align-items: center;
		gap: 10px;
		background: var(--chip);
		border-radius: 14px;
		padding: 0 14px;
		height: 46px;
		color: var(--muted);
	}
	.field input {
		flex: 1;
		border: 0;
		background: none;
		outline: none;
		font-size: 16px;
	}
	ul {
		list-style: none;
		margin: 0;
		padding: 0;
		max-height: 50vh;
		overflow-y: auto;
	}
	li button {
		width: 100%;
		display: flex;
		align-items: center;
		gap: 10px;
		border: 0;
		background: none;
		padding: 10px 12px;
		border-radius: 12px;
		text-align: left;
		font-size: 15px;
	}
	li button:hover {
		background: var(--chip);
	}
	.dot {
		width: 10px;
		height: 10px;
		border-radius: 50%;
		flex: none;
	}
	.sub {
		margin-left: auto;
		color: var(--faint);
		font-size: 13px;
	}
</style>
