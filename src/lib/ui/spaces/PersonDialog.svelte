<script lang="ts">
	import type { Person } from '$lib/data/spaces/Space';
	import Dialog from '$lib/ui/components/Dialog.svelte';

	/**
	 * A person of a space, as the phone's People: their name (their tasks follow it) and their role there ("Prefect",
	 * "Treasurer": the same person can have different roles in different spaces), and how many tasks are theirs.
	 */
	let {
		person,
		openTasks,
		onsave,
		onremove,
		onclose
	}: { person: Person; openTasks: number; onsave: (p: Person) => Promise<boolean>; onremove: () => void; onclose: () => void } = $props();

	// svelte-ignore state_referenced_locally (a dialog is made again for another person)
	let name = $state(person.name);
	// svelte-ignore state_referenced_locally
	let role = $state(person.role);
	let error = $state('');
</script>

<Dialog open label={person.name} {onclose} width={420}>
	<form
		class="box"
		onsubmit={async (e) => {
			e.preventDefault();
			if (await onsave({ name, role })) onclose();
			else error = name.trim() === '' ? 'A person needs a name' : 'Someone here has that name';
		}}
	>
		<h2>{person.name}</h2>
		<p class="faint">{openTasks === 0 ? 'No open tasks' : openTasks === 1 ? '1 open task' : `${openTasks} open tasks`}</p>
		<label>Name<input bind:value={name} maxlength="100" /></label>
		<label>Role in this space<input bind:value={role} maxlength="100" placeholder="Prefect, Treasurer…" /></label>
		{#if error}<p class="error" role="alert">{error}</p>{/if}
		<div class="choices">
			<button type="button" class="ghost danger" onclick={onremove}>Remove</button>
			<span class="grow"></span>
			<button type="button" class="ghost" onclick={onclose}>Cancel</button>
			<button class="primary">Save</button>
		</div>
	</form>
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
	.error {
		color: var(--danger);
		font-size: 14px;
	}
	label {
		display: flex;
		flex-direction: column;
		gap: 6px;
		font-size: 13px;
		color: var(--faint);
	}
	input {
		border: 1px solid var(--line);
		background: var(--surface);
		border-radius: 12px;
		padding: 9px 12px;
		font-size: 15px;
		color: var(--text);
	}
	.choices {
		display: flex;
		gap: 8px;
	}
	.grow {
		flex: 1;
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
