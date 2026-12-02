<script lang="ts">
	import Dialog from '$lib/ui/components/Dialog.svelte';

	/**
	 * A note's name (RenameNoteDialog.kt), from its ⋯: never shown over its text, it is the file's name when the note is
	 * saved, and how Search and its tasks call it; a template's is what is typed after "@". Left empty, it is taken from
	 * the text ([fromText]) and follows it.
	 */
	let {
		kind,
		name,
		fromText,
		template,
		onrename,
		onclose
	}: { kind: string; name: string; fromText: string; template: boolean; onrename: (name: string) => void; onclose: () => void } = $props();

	// svelte-ignore state_referenced_locally (the name it starts with: what is typed is this dialog's)
	let text = $state(name);
	const id = $props.id();
	const title = $derived(`Rename ${kind}`);

	function submit(e: SubmitEvent) {
		e.preventDefault();
		onrename(text.trim());
	}
	function selected(input: HTMLInputElement) {
		input.select();
	}
</script>

<Dialog open label={title} {onclose} width={440}>
	<form onsubmit={submit}>
		<h2>{title}</h2>
		<p {id}>
			{template
				? 'Its name is what you type after @ to insert it in a note.'
				: 'The name isn’t shown over the text: it is the file’s name when you save it, and how Search and tasks call it.'}
			Left empty, it follows the text: “{fromText}”.
		</p>
		<!-- svelte-ignore a11y_autofocus -->
		<label>Name<input bind:value={text} placeholder={fromText} autofocus autocomplete="off" maxlength="120" aria-describedby={id} use:selected /></label>
		<div class="choices">
			<button type="button" class="ghost" onclick={onclose}>Cancel</button>
			<button class="save">Save</button>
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
	input::placeholder {
		color: color-mix(in srgb, var(--muted) 70%, transparent);
	}
	p {
		margin: 0;
		font-size: 13.5px;
		line-height: 1.45;
		color: var(--muted);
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
</style>
