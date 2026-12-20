<script lang="ts">
	import type { Task } from '$lib/data/tasks/Task';
	import { whenLabel } from '$lib/logic/dates';
	import Dialog from '$lib/ui/components/Dialog.svelte';
	import Icon from '$lib/ui/components/Icon.svelte';

	/**
	 * Tasks → Attach task: a task there is already, among the open ones in the note's space and project, searched by its
	 * words, goes in the note where the cursor is ([onpick]). Those in the note already aren't offered.
	 */
	let { tasks, today, onpick, onclose }: { tasks: Task[]; today: number; onpick: (t: Task) => void; onclose: () => void } = $props();

	let words = $state('');
	const shown = $derived.by(() => {
		const w = words.trim().toLowerCase();
		const open = tasks.filter((t) => !t.done && (w === '' || t.title.toLowerCase().includes(w)));
		return open.slice(0, 50);
	});
	let field = $state<HTMLInputElement>();
	$effect(() => field?.focus());
</script>

<Dialog open label="Attach task" {onclose} width={520}>
	<div class="attach">
		<h2>Attach task</h2>
		<input
			bind:this={field}
			bind:value={words}
			type="search"
			placeholder="Search the open tasks"
			aria-label="Search the open tasks"
			autocomplete="off"
			onkeydown={(e) => {
				if (e.key === 'Enter' && shown[0]) {
					e.preventDefault();
					onpick(shown[0]);
				}
			}}
		/>
		<div class="list" role="listbox" aria-label="Open tasks">
			{#each shown as t (t.id)}
				<button role="option" aria-selected="false" onclick={() => onpick(t)}>
					<Icon name="taskCircle" size={18} />
					<span class="title">{t.title}</span>
					{#if whenLabel(t, today)}<span class="when">{whenLabel(t, today)}</span>{/if}
				</button>
			{:else}
				<p class="none">{words.trim() ? 'No open task has these words' : 'No open tasks'}</p>
			{/each}
		</div>
	</div>
</Dialog>

<style>
	.attach {
		display: flex;
		flex-direction: column;
		gap: 12px;
		padding: 20px;
	}
	h2 {
		margin: 0;
		font-size: 18px;
	}
	input {
		height: 44px;
		border-radius: 12px;
		border: 1px solid var(--line);
		background: var(--surface);
		color: var(--text);
		padding: 0 14px;
		font: inherit;
	}
	.list {
		display: flex;
		flex-direction: column;
		max-height: min(420px, 60vh);
		overflow: auto;
	}
	.list button {
		display: flex;
		align-items: center;
		gap: 10px;
		min-height: 44px;
		padding: 0 10px;
		border: 0;
		border-radius: 10px;
		background: none;
		color: var(--text);
		font: inherit;
		text-align: left;
		cursor: pointer;
	}
	.list button:hover,
	.list button:focus-visible {
		background: color-mix(in srgb, var(--text) 8%, transparent);
	}
	.title {
		flex: 1;
		min-width: 0;
		overflow: hidden;
		text-overflow: ellipsis;
		white-space: nowrap;
	}
	.when {
		font-size: 13px;
		opacity: 0.7;
		flex: none;
	}
	.none {
		margin: 8px 10px;
		opacity: 0.7;
	}
</style>
