<script lang="ts">
	import type { SpaceId } from '$lib/data/ids';
	import type { Space } from '$lib/data/spaces/Space';
	import Dialog from '$lib/ui/components/Dialog.svelte';

	/**
	 * Deleting a space, as on the phone: its tasks, notes and projects move to another space (each project joining the
	 * one with its name there, listed before it happens), or go to the trash with it.
	 */
	let {
		space,
		spaces,
		shared = false,
		plan,
		ondelete,
		onclose
	}: {
		space: Space;
		spaces: Space[];
		/** Shared with others: it goes for them too. */
		shared?: boolean;
		plan: (to: SpaceId) => Promise<{ project: string; joins: string | null }[]>;
		ondelete: (moveTo: SpaceId | null) => void;
		onclose: () => void;
	} = $props();

	const others = $derived(spaces.filter((s) => s.id !== space.id));
	let moveTo = $state<SpaceId | ''>('');
	let lines = $state.raw<{ project: string; joins: string | null }[]>([]);
	$effect(() => {
		if (!moveTo) moveTo = others[0]?.id ?? '';
	});
	$effect(() => {
		const to = moveTo;
		lines = [];
		if (to) void plan(to).then((l) => (lines = l));
	});
	const target = $derived(others.find((s) => s.id === moveTo));
</script>

<Dialog open label={`Delete ${space.name}`} {onclose} width={480}>
	<div class="box">
		<h2>Delete “{space.name}”?</h2>
		{#if shared}<p>It goes for everyone you share it with too.</p>{/if}
		<label
			>Move its tasks, notes and projects to<select bind:value={moveTo}>
				{#each others as s (s.id)}<option value={s.id}>{s.name}</option>{/each}
			</select></label
		>
		{#if lines.length > 0 && target}
			<ul>
				{#each lines as l (l.project)}
					<li>
						{l.joins ? `${space.name}.${l.project} joins ${target.name}.${l.joins}` : `${space.name}.${l.project} moves to ${target.name}.${l.project}`}
					</li>
				{/each}
			</ul>
		{/if}
		<p class="faint">Or delete them with the space: they go to the trash for 30 days.</p>
		<div class="choices">
			<button class="ghost" onclick={onclose}>Cancel</button>
			<button class="ghost danger" onclick={() => ondelete(null)}>Delete everything</button>
			<button class="primary" disabled={!moveTo} onclick={() => ondelete(moveTo || null)}>Move and delete</button>
		</div>
	</div>
</Dialog>

<style>
	.box {
		display: flex;
		flex-direction: column;
		gap: 12px;
	}
	h2 {
		margin: 0;
		font-size: 18px;
	}
	p {
		margin: 0;
	}
	.faint {
		color: var(--faint);
		font-size: 14px;
	}
	ul {
		margin: 0;
		padding-left: 20px;
		font-size: 14px;
	}
	label {
		display: flex;
		flex-direction: column;
		gap: 6px;
		font-size: 13px;
		color: var(--faint);
	}
	select {
		border: 1px solid var(--line);
		background: var(--surface);
		border-radius: 12px;
		padding: 9px 12px;
		font-size: 15px;
		color: var(--text);
	}
	.choices {
		display: flex;
		justify-content: flex-end;
		gap: 8px;
		flex-wrap: wrap;
	}
	.choices button {
		height: 40px;
		padding: 0 16px;
		border-radius: 999px;
		border: 1px solid var(--line);
		background: var(--surface);
		font-weight: 500;
		color: var(--text);
	}
	.choices .primary {
		background: var(--accent);
		border-color: var(--accent);
		color: var(--on-accent);
	}
	.choices .danger {
		color: var(--danger);
	}
</style>
