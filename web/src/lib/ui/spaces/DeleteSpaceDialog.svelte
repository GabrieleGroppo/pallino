<script lang="ts">
	import type { SpaceId } from '$lib/data/ids';
	import type { Space } from '$lib/data/spaces/Space';
	import Dialog from '$lib/ui/components/Dialog.svelte';
	import SpaceIcon from './SpaceIcon.svelte';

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
	let action = $state<'move' | 'trash'>('move');
	let moveTo = $state<SpaceId>();
	const target = $derived(moveTo == null ? others[0] : others.find((s) => s.id === moveTo));
	let lines = $state.raw<{ project: string; joins: string | null }[] | null>(null);
	let failed = $state(false);

	$effect(() => {
		const to = target?.id;
		lines = null;
		failed = false;
		if (!to) return;
		// A slower preview for the previous destination must not replace the current one.
		let current = true;
		void plan(to).then(
			(result) => { if (current) lines = result; },
			() => { if (current) failed = true; }
		);
		return () => { current = false; };
	});
</script>

<Dialog open label={`Delete ${space.name}`} {onclose} width={480}>
	<div class="box">
		<h2><SpaceIcon {space} size={26} />Delete “{space.name}”?</h2>
		{#if shared}<p class="warning">This deletes the space for everyone you share it with.</p>{/if}
		<fieldset>
			<legend>What should happen to its tasks, notes and projects?</legend>
			<label>
				<input type="radio" name="contents" value="move" bind:group={action} />
				Move to another space
			</label>
			{#if action === 'move'}
				<div class="destination">
					<select aria-label="Move its tasks, notes and projects to" bind:value={moveTo}>
						{#each others as s (s.id)}<option value={s.id}>{s.name}</option>{/each}
					</select>
					{#if failed}
						<p role="alert" class="warning">Couldn’t load the projects. Try again.</p>
					{:else if target && lines?.length}
						<ul aria-label="Projects" aria-live="polite">
							{#each lines as line (line.project)}
								<li><strong>{line.project}</strong> {line.joins ? `joins “${line.joins}” in ${target.name}` : `moves to ${target.name}`}</li>
							{/each}
						</ul>
					{/if}
				</div>
			{/if}
			<label class="trash">
				<input type="radio" name="contents" value="trash" bind:group={action} />
				<span>Send to Trash<small>You can restore the space and its contents for 30 days.</small></span>
			</label>
		</fieldset>
		<div class="choices">
			<button class="cancel" onclick={onclose}>Cancel</button>
			{#if action === 'trash'}
				<button class="danger" onclick={() => ondelete(null)}>Delete everything</button>
			{:else}
				<button disabled={!target || !lines} onclick={() => target && ondelete(target.id)}>Move and delete</button>
			{/if}
		</div>
	</div>
</Dialog>

<style>
	.box {
		padding: 24px 28px;
		overflow-wrap: anywhere;
	}
	h2, label, .choices {
		display: flex;
		align-items: center;
		gap: 10px;
	}
	h2 {
		margin: 0;
		font-size: 21px;
		line-height: 1.3;
	}
	.warning {
		margin: 8px 0 0;
		color: var(--danger);
	}
	fieldset {
		min-width: 0;
		margin: 12px 0 0;
		padding: 0;
		border: 0;
	}
	legend {
		padding: 0 0 5px;
		color: var(--muted);
	}
	label {
		min-height: 44px;
		font-size: 15px;
		font-weight: 600;
		cursor: pointer;
	}
	input {
		flex: none;
		width: 18px;
		height: 18px;
		margin: 0;
		accent-color: var(--accent);
	}
	.destination {
		margin: 0 0 14px 28px;
	}
	select {
		width: 100%;
		min-height: 44px;
		border: 0;
		background: var(--chip);
		border-radius: 12px;
		padding: 0 12px;
		font-size: 15px;
		text-overflow: ellipsis;
	}
	ul {
		list-style: none;
		margin: 8px 0 0;
		padding: 0;
		max-height: 20dvh;
		overflow-y: auto;
		scrollbar-width: thin;
	}
	li, small {
		display: block;
		font-size: 13.5px;
		font-weight: 400;
		color: var(--muted);
	}
	li + li, small {
		margin-top: 4px;
	}
	strong {
		font-weight: 600;
	}
	.trash {
		border-top: 1px solid var(--line);
		padding-top: 14px;
		align-items: flex-start;
	}
	.trash input {
		margin-top: 2px;
	}
	.choices {
		justify-content: flex-end;
		margin-top: 22px;
	}
	button {
		min-height: 44px;
		padding: 8px 18px;
		border-radius: 999px;
		border: 0;
		font-weight: 600;
		background: var(--accent);
		color: var(--on-accent);
	}
	button:disabled {
		opacity: 0.5;
	}
	.cancel {
		background: transparent;
		color: var(--muted);
	}
	.cancel:hover {
		background: var(--chip);
	}
	.danger {
		background: var(--danger);
	}
	@media (max-width: 860px) {
		.box {
			padding: 6px 20px 20px;
		}
	}
</style>
