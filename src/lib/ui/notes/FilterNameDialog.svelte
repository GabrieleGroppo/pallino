<script lang="ts">
	import Dialog from '$lib/ui/components/Dialog.svelte';

	/**
	 * The name of a filter being kept or renamed (SavedFilters.kt). One of the names [taken] is replaced when it
	 * [replaces], said before Save; otherwise it can't be saved.
	 */
	let {
		title,
		name,
		taken,
		replaces,
		onsave,
		onclose
	}: { title: string; name: string; taken: string[]; replaces: boolean; onsave: (name: string) => void; onclose: () => void } = $props();

	// svelte-ignore state_referenced_locally (the name it starts with: what is typed is this dialog's)
	let text = $state(name);
	const typed = $derived(text.trim());
	const used = $derived(taken.some((t) => t.toLowerCase() === typed.toLowerCase()));
	const id = $props.id();

	function submit(e: SubmitEvent) {
		e.preventDefault();
		if (typed === '' || (used && !replaces)) return;
		onsave(typed);
	}
	function selected(input: HTMLInputElement) {
		input.select();
	}
</script>

<Dialog open label={title} {onclose} width={420}>
	<form onsubmit={submit}>
		<h2>{title}</h2>
		<!-- svelte-ignore a11y_autofocus -->
		<label>Name<input bind:value={text} autofocus autocomplete="off" maxlength="60" aria-describedby={id} aria-invalid={used && !replaces} use:selected /></label>
		<p {id} class:wrong={used && !replaces}>
			{used && replaces
				? 'It takes the place of the filter with this name.'
				: used
					? 'Another filter has this name.'
					: 'It keeps the type, pinned, tag and checklist. The space and the project are those shown.'}
		</p>
		<div class="choices">
			<button type="button" class="ghost" onclick={onclose}>Cancel</button>
			<button class="save" disabled={typed === '' || (used && !replaces)}>Save</button>
		</div>
	</form>
</Dialog>

<style>
	form {
		padding: 24px 28px;
		display: flex;
		flex-direction: column;
		gap: 14px;
	}
	h2 {
		margin: 0;
		font-size: 20px;
		font-weight: 500;
	}
	label {
		display: flex;
		flex-direction: column;
		gap: 6px;
		font-size: 13.5px;
		font-weight: 500;
		color: var(--muted);
	}
	input {
		height: 46px;
		padding: 0 14px;
		border: 1px solid var(--handle);
		border-radius: 12px;
		background: var(--surface);
		color: var(--text);
		font-size: 16px;
	}
	input[aria-invalid='true'] {
		border-color: var(--danger);
	}
	p {
		margin: 0;
		font-size: 13.5px;
		color: var(--muted);
	}
	.wrong {
		color: var(--danger);
	}
	.choices {
		display: flex;
		justify-content: flex-end;
		gap: 8px;
	}
	.choices button {
		height: 42px;
		padding: 0 18px;
		border: 0;
		border-radius: 999px;
		font-weight: 500;
	}
	.ghost {
		background: none;
		color: var(--text);
	}
	.ghost:hover {
		background: var(--chip);
	}
	.save {
		background: var(--accent);
		color: var(--on-accent);
	}
	.save:disabled {
		opacity: 0.4;
	}
</style>
