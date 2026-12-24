<script lang="ts">
	import type { Space } from '$lib/data/spaces/Space';
	import { MODE_WORDS, shortestCommand } from '$lib/logic/add/AddCommands';
	import type { TaskMark } from '$lib/logic/tasks/TaskLanguage';
	import Dialog from '$lib/ui/components/Dialog.svelte';
	import Icon from '$lib/ui/components/Icon.svelte';
	import Mascot from '$lib/ui/components/Mascot.svelte';
	import { shell } from '$lib/ui/context';
	import SpaceIcon from '$lib/ui/spaces/SpaceIcon.svelte';
	import { spaceStyle } from '$lib/ui/theme/palettes';
	import { MARK_HUES } from './taskParts';

	/** How to write in Add, told by Pallino: what a task reads in its words, and the few that move Add itself. */
	let { open, space, onclose }: { open: boolean; space: Space | null; onclose: () => void } = $props();
	const { vm } = shell();

	/** The example, a piece at a time, each marked with what it is. */
	const EXAMPLE: [string, TaskMark | null][] = [
		['Call the notary ', null],
		['tomorrow', 'Day'],
		[' ', null],
		['at 5pm', 'Time'],
		[' ', null],
		['!!!', 'Priority'],
		[' ', null],
		['#paperwork', 'Project'],
		[' ', null],
		['@luca', 'Person'],
		[' ', null],
		['~30m', 'Duration']
	];

	const READS: { mark: TaskMark; icon: string; what: string; words: string[]; it?: string[]; note?: string }[] = [
		{ mark: 'Day', icon: 'calendar', what: 'Day', words: ['tomorrow', 'friday', '3/12'], it: ['domani', '5 gennaio'] },
		{ mark: 'Time', icon: 'clock', what: 'Time', words: ['at 5pm', 'at 18', '17:30'], it: ['alle 17'] },
		{ mark: 'Priority', icon: 'flag', what: 'Priority', words: ['!', '!!', '!!!'], note: '!!! is urgent' },
		{ mark: 'Project', icon: 'folder', what: 'Project', words: ['#thesis'], note: 'A new name makes a new one' },
		{ mark: 'Person', icon: 'person', what: 'Person', words: ['@luca'], note: 'Nobody written? It is yours' },
		{ mark: 'Reminder', icon: 'bell', what: 'Reminder', words: [';evening', ';1h'], it: [';stasera'] },
		{ mark: 'Deadline', icon: 'deadline', what: 'Deadline', words: ['by friday'], it: ['entro venerdì'] },
		{ mark: 'Duration', icon: 'hourglass', what: 'Duration', words: ['~30m', '~1h30'] },
		{ mark: 'Repeat', icon: 'repeat', what: 'Repeat', words: ['every monday'], it: ['ogni lunedì'] }
	];

	const KEYS: [string[], string][] = [
		[['Enter'], 'Adds the task, ready for another'],
		[['Ctrl', 'Enter'], 'Saves the note'],
		[['Tab'], 'Writes what is offered; ↑ ↓ choose'],
		[['Ctrl', 'Z'], 'Undoes; Ctrl Y does it again'],
		[['Esc'], 'Closes: what is written stays'],
		[['N'], 'Opens Add from anywhere']
	];
</script>

<Dialog {open} label="How to write in Add" {onclose} width={860}>
	<div class="guide" style={spaceStyle(space)}>
		<header>
			<Mascot size={104} />
			<div>
				<h2>Write the way you’d say it</h2>
				<p>I’ll pick out the day, the time and the rest, in English or in Italian, in any order.</p>
			</div>
			<button type="button" class="close" aria-label="Close" onclick={onclose}><Icon name="close" size={20} /></button>
		</header>

		<section aria-label="What is read in a task">
			<p class="example" aria-label="An example">
				{#each EXAMPLE as [t, k], i (i)}{#if k}<mark style:--k={MARK_HUES[k]}>{t}</mark>{:else}{t}{/if}{/each}
			</p>
			<dl>
				{#each READS as r (r.mark)}
					<div style:--k={MARK_HUES[r.mark]}>
						<dt><Icon name={r.icon} size={17} />{r.what}</dt>
						<dd>
							{#each [...r.words, ...(r.it ?? [])] as w (w)}<code>{w}</code>{/each}
							{#if r.note}<small>{r.note}</small>{/if}
						</dd>
					</div>
				{/each}
			</dl>
			<p class="aside">A list pasted here is a task for each of its lines.</p>
		</section>

		<section aria-labelledby="guide-move">
			<h3 id="guide-move">Without leaving the keyboard</h3>
			<ul>
				{#each vm.pool.spaces as s (s.id)}
					<li style={spaceStyle(s)}><code>{shortestCommand(vm.pool.spaces, s)}</code><SpaceIcon space={s} size={16} />{s.name}</li>
				{/each}
				<li><code>{MODE_WORDS.note}</code><Icon name="notes" size={16} />A note</li>
				<li><code>{MODE_WORDS.task}</code><Icon name="taskCircle" size={16} />A task</li>
			</ul>
			<p class="aside">Each followed by a space: what is written goes along.</p>
		</section>

		<section aria-labelledby="guide-keys">
			<h3 id="guide-keys">Keys</h3>
			<dl>
				{#each KEYS as [keys, what] (what)}
					<div>
						<dt>{#each keys as k (k)}<span class="kbd">{k}</span>{/each}</dt>
						<dd>{what}</dd>
					</div>
				{/each}
			</dl>
		</section>
	</div>
</Dialog>

<style>
	.guide {
		padding-bottom: 28px;
	}
	header {
		position: relative;
		padding: 10px 68px 14px 18px;
		background: var(--backdrop);
		display: flex;
		align-items: center;
		gap: 16px;
	}
	h2 {
		margin: 0 0 4px;
		font-size: 21px;
	}
	header p {
		margin: 0;
		color: var(--muted);
		line-height: 1.45;
	}
	.close {
		position: absolute;
		top: 14px;
		right: 14px;
		width: 40px;
		height: 40px;
		border: 0;
		border-radius: 10px;
		background: none;
		display: grid;
		place-items: center;
	}
	.close:hover {
		background: var(--neutral-container);
	}
	section {
		padding: 0 26px;
	}
	h3 {
		margin: 24px 0 10px;
		font-size: 15px;
	}
	.example {
		margin: 20px 0 14px;
		padding: 13px 16px;
		border-radius: 12px;
		background: var(--chip);
		font-size: 17px;
		line-height: 1.7;
	}
	mark {
		padding: 2px 3px;
		border-radius: 5px;
		background: color-mix(in srgb, var(--k) 20%, transparent);
		color: inherit;
	}
	dl {
		margin: 0;
		display: grid;
		grid-template-columns: 1fr 1fr;
		gap: 0 26px;
	}
	dl > div {
		padding: 8px 0;
		border-bottom: 1px solid var(--line);
		display: grid;
		grid-template-columns: 112px 1fr;
		align-items: center;
		gap: 10px;
		font-size: 14px;
	}
	dt {
		display: flex;
		align-items: center;
		gap: 7px;
		font-weight: 600;
	}
	dt :global(.ico) {
		color: color-mix(in srgb, var(--k) 70%, var(--text));
	}
	dd {
		margin: 0;
		display: flex;
		flex-wrap: wrap;
		align-items: center;
		gap: 5px;
	}
	code {
		padding: 1px 7px;
		border-radius: 6px;
		background: color-mix(in srgb, var(--k, var(--main)) 14%, transparent);
		font-size: 13px;
		white-space: nowrap;
	}
	small,
	.aside {
		color: var(--muted);
		font-size: 13px;
	}
	.aside {
		margin: 12px 0 0;
	}
	ul {
		margin: 0;
		padding: 0;
		list-style: none;
		display: flex;
		flex-wrap: wrap;
		gap: 8px 20px;
	}
	li {
		display: flex;
		align-items: center;
		gap: 7px;
		font-size: 14px;
	}
</style>
