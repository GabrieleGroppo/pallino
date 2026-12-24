<script lang="ts">
	import type { TaskId } from '$lib/data/ids';
	import { ME } from '$lib/data/tasks/Task';
	import { deadlineLabel, whenLabel } from '$lib/logic/dates';
	import { prioMarks } from '$lib/logic/tasks/TaskLanguage';
	import { isOverdue } from '$lib/logic/tasks/tasks';
	import Icon from '$lib/ui/components/Icon.svelte';
	import type { NoteTaskActions } from './noteTasks.svelte';

	/**
	 * A task in a note (ui/notes/NoteTaskBlock.kt), drawn as the task it is: its round box (done or not), its title,
	 * and under it when it is due, its deadline, its priority and who it is for. [kept]: the title its line keeps, shown
	 * when the task isn't here (deleted, or not come yet from Pallino Cloud). A click on the box ticks the task; on the
	 * rest, goes to it. Its ⋯, or a right click, has the rest: open it, take it off the note, delete it.
	 */
	let { id, kept, actions }: { id: TaskId; kept: string; actions: NoteTaskActions } = $props();

	function onContextMenu(e: MouseEvent) {
		if (e.shiftKey) return;
		e.preventDefault();
		e.stopPropagation();
		// the keyboard's menu key has no pointer: the menu goes under the block's start
		const r = (e.currentTarget as HTMLElement).getBoundingClientRect();
		const inside = e.clientX >= r.left && e.clientX <= r.right && e.clientY >= r.top && e.clientY <= r.bottom;
		actions.menu(id, kept, inside ? e.clientX : r.left + 16, inside ? e.clientY : r.bottom);
	}

	const task = $derived(actions.task(id));
	const done = $derived(task?.done === true);
	const title = $derived(task?.title ?? kept);
	const today = $derived(actions.today());
	const meta = $derived(
		task
			? [whenLabel(task, today), deadlineLabel(task) && `by ${deadlineLabel(task)}`, prioMarks(task.prio) || null, task.who && task.who !== ME ? task.who : null]
					.filter((x) => x)
					.join(' · ')
			: ''
	);
	const overdue = $derived(task ? isOverdue(task, today) : false);
</script>

<!-- svelte-ignore a11y_click_events_have_key_events, a11y_no_static_element_interactions (the block's button is the title, the box its own) -->
<div
	class="task-block"
	class:missing={!task}
	class:done
	data-task-block={id}
	onmousedown={(e) => e.preventDefault()}
	oncontextmenu={onContextMenu}
>
	<button
		class="box"
		role="checkbox"
		aria-checked={done}
		aria-label={(done ? 'Mark as not done: ' : 'Mark as done: ') + title}
		disabled={!task}
		onclick={(e) => {
			e.stopPropagation();
			actions.toggle(id);
		}}><span class="ring">{#if done}<Icon name="check" size={14} strokeWidth={3} />{/if}</span></button
	>
	{#snippet words()}
		<span class="title">{title}</span>
		{#if !task}<span class="meta">Task not here</span>{:else if meta}<span class="meta" class:overdue>{meta}</span>{/if}
	{/snippet}
	{#if task}
		<button class="words" aria-label={`Open task: ${title}`} onclick={() => actions.open(id)}>{@render words()}</button>
	{:else}
		<div class="words still">{@render words()}</div>
	{/if}
	<button
		class="more"
		aria-label={`More for ${title}`}
		aria-haspopup="menu"
		onclick={(e) => {
			e.stopPropagation();
			const r = e.currentTarget.getBoundingClientRect();
			actions.menu(id, kept, r.left, r.bottom);
		}}><Icon name="more" size={18} /></button
	>
</div>

<style>
	.task-block {
		display: flex;
		align-items: center;
		border-radius: 12px;
		background: color-mix(in srgb, var(--text) 6%, transparent);
		padding: 4px 4px 4px 0;
		margin: 2px 0;
		font-family: var(--note-font, inherit);
		-webkit-touch-callout: none;
		user-select: none;
	}
	.box {
		flex: none;
		width: 44px;
		height: 40px;
		display: grid;
		place-items: center;
		border: 0;
		background: none;
		color: var(--text);
		cursor: pointer;
		padding: 0;
	}
	.box:disabled {
		cursor: default;
	}
	.more {
		flex: none;
		width: 40px;
		height: 40px;
		display: grid;
		place-items: center;
		border: 0;
		border-radius: 10px;
		background: none;
		color: var(--muted);
		padding: 0;
	}
	.more:hover {
		color: var(--text);
		background: color-mix(in srgb, var(--text) 8%, transparent);
	}
	.ring {
		width: 20px;
		height: 20px;
		box-sizing: border-box;
		border-radius: 50%;
		border: 2px solid currentColor;
		display: grid;
		place-items: center;
	}
	.missing .ring {
		opacity: 0.4;
	}
	.done .ring {
		background: var(--text);
		color: var(--surface, #fff);
	}
	.words {
		flex: 1;
		min-width: 0;
		display: flex;
		flex-direction: column;
		gap: 1px;
		border: 0;
		background: none;
		color: var(--text);
		text-align: left;
		font: inherit;
		padding: 4px 0;
		cursor: pointer;
	}
	.words.still {
		cursor: default;
		user-select: text;
	}
	.title {
		overflow-wrap: anywhere;
		display: -webkit-box;
		-webkit-line-clamp: 3;
		line-clamp: 3;
		-webkit-box-orient: vertical;
		overflow: hidden;
	}
	.done .title {
		text-decoration: line-through;
		opacity: 0.7;
	}
	.missing .title {
		font-style: italic;
		opacity: 0.7;
	}
	.meta {
		font-size: 13px;
		line-height: 17px;
		opacity: 0.7;
		white-space: nowrap;
		overflow: hidden;
		text-overflow: ellipsis;
	}
	.meta.overdue {
		color: var(--accent, var(--main));
		opacity: 1;
	}
</style>
