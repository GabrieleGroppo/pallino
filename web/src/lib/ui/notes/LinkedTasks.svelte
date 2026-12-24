<script lang="ts">
	import type { Task } from '$lib/data/tasks/Task';
	import Dialog from '$lib/ui/components/Dialog.svelte';
	import Icon from '$lib/ui/components/Icon.svelte';
	import NoteTaskBlock from './NoteTaskBlock.svelte';
	import type { NoteTaskActions } from './noteTasks';

	/** The tasks of a note (LinkedTasksSheet.kt), and a line for one more. */
	let { open, tasks, actions, onadd, onclose }: { open: boolean; tasks: Task[]; actions: NoteTaskActions; /** False when it wasn't made. */ onadd: (words: string) => Promise<boolean>; onclose: () => void } = $props();

	let words = $state('');
	let saving = $state(false);

	async function add(e: SubmitEvent) {
		e.preventDefault();
		const text = words;
		if (saving || text.trim() === '') return;
		saving = true;
		if ((await onadd(text)) && words === text) words = '';
		saving = false;
	}
</script>

<Dialog {open} label="Linked tasks" {onclose} width={480} high>
	<div class="linked">
		<h2>Linked tasks</h2>
		<form onsubmit={add}>
			<!-- svelte-ignore a11y_autofocus (it is opened to write in it) -->
			<input bind:value={words} placeholder="New task" aria-label="New task" autocomplete="off" autofocus />
			<button aria-label="Add task" disabled={saving || words.trim() === ''}><Icon name="plus" size={20} strokeWidth={2.2} /></button>
		</form>
		{#if tasks.length > 0}
			<ul>
				{#each tasks as t (t.id)}<li><NoteTaskBlock id={t.id} kept={t.title} {actions} /></li>{/each}
			</ul>
		{/if}
	</div>
</Dialog>

<style>
	.linked {
		padding: 22px 22px 24px;
		display: flex;
		flex-direction: column;
		gap: 14px;
	}
	h2 {
		margin: 0;
		font-size: 19px;
		font-weight: 600;
	}
	form {
		display: flex;
		align-items: center;
		border: 1px solid var(--handle);
		border-radius: 14px;
		background: var(--surface);
	}
	form:focus-within {
		border-color: var(--text);
	}
	input {
		flex: 1;
		min-width: 0;
		height: 46px;
		padding: 0 14px;
		border: 0;
		background: none;
		color: var(--text);
		font-size: 16px;
		outline: none;
	}
	form button {
		width: 44px;
		height: 44px;
		border: 0;
		background: none;
		color: var(--text);
		display: grid;
		place-items: center;
	}
	form button:disabled {
		color: var(--faint);
	}
	ul {
		list-style: none;
		margin: 0;
		padding: 0;
		display: flex;
		flex-direction: column;
		gap: 4px;
	}
</style>
