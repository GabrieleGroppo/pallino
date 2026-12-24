<script lang="ts">
	import Dialog from '$lib/ui/components/Dialog.svelte';

	/** The name of a new project, for the note open (ProjectNameDialog.kt). */
	let { onname, onclose }: { onname: (name: string) => void; onclose: () => void } = $props();
	let name = $state('');
</script>

<Dialog open label="New project" {onclose} width={400}>
	<form
		onsubmit={(e) => {
			e.preventDefault();
			if (name.trim()) onname(name.trim());
		}}
	>
		<h2>New project</h2>
		<!-- svelte-ignore a11y_autofocus (it is opened to write in it) -->
		<input bind:value={name} placeholder="Name" aria-label="Name" autocomplete="off" maxlength="60" autofocus />
		<div>
			<button type="button" class="pill" onclick={onclose}>Cancel</button>
			<button class="pill add" disabled={name.trim() === ''}>Add</button>
		</div>
	</form>
</Dialog>

<style>
	form {
		padding: 22px;
		display: flex;
		flex-direction: column;
		gap: 14px;
	}
	h2 {
		margin: 0;
		font-size: 19px;
		font-weight: 600;
	}
	input {
		height: 46px;
		padding: 0 14px;
		border: 1px solid var(--handle);
		border-radius: 14px;
		background: var(--surface);
		color: var(--text);
		font-size: 16px;
	}
	div {
		display: flex;
		justify-content: flex-end;
		gap: 8px;
	}
	.add {
		background: var(--accent);
		color: var(--on-accent);
	}
	.add:disabled {
		opacity: 0.45;
	}
</style>
