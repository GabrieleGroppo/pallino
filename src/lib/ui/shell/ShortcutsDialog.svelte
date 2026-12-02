<script lang="ts">
	import Dialog from '$lib/ui/components/Dialog.svelte';

	let { open, onclose }: { open: boolean; onclose: () => void } = $props();

	const GROUPS: [string, [string, string][]][] = [
		[
			'Everywhere',
			[
				['N', 'Add a task, note, list or bookmark'],
				['Ctrl K  or  /', 'Search'],
				['S', 'Choose the space'],
				['B', 'Collapse the sidebar, or keep it open'],
				['G then T, N, L, B', 'Go to Tasks, Notes, Lists, Bookmarks'],
				['G then D, F', 'Tasks as the timeline (the day), Pomodoro (the focus)'],
				['G then P', 'Profile & settings'],
				['?', 'These shortcuts']
			]
		],
		[
			'Tasks',
			[
				['A', 'Add a task'],
				['J / K  or  ↓ / ↑', 'Next / previous task'],
				['← / →', 'On the board: the next column'],
				['V', 'Show as a list, a board or the timeline'],
				['X  or  Space', 'Complete or reopen'],
				['E  or  Enter', 'Edit'],
				['T', 'Move to tomorrow'],
				['Delete', 'Delete (with Undo)'],
				['Esc', 'Close the task']
			]
		],
		[
			'Add',
			[
				['tt  nn  ll  bb  then Space', 'Make it a task, a note, a list, a bookmark'],
				['/  or  \\  then a space’s name', 'Move it to that space'],
				['& @ /  then Tab', 'Write the project, the person, the space suggested'],
				['Enter  /  Ctrl Enter', 'Add the task / save the note'],
				['Ctrl /', 'How to write in Add, told by Pallino']
			]
		],
		[
			'Notes',
			[
				['E', 'Write in the note shown, where the cursor was (unlocked)'],
				['Ctrl P', 'Export the note as PDF (print)'],
				['Ctrl B / I / U', 'Bold, italic, underlined'],
				['Select, then * _ = ~ ` $ [ (', 'Put the mark around the words (twice * for bold)'],
				['$$', 'A new formula, in its editor (Live)'],
				['Esc', 'Out of the text, then out of the quick view']
			]
		]
	];
</script>

<Dialog {open} label="Keyboard shortcuts" {onclose} width={560}>
	<div class="box">
		<h2>Keyboard shortcuts</h2>
		{#each GROUPS as [title, keys] (title)}
			<h3>{title}</h3>
			<dl>
				{#each keys as [k, what] (k)}
					<dt><span class="kbd">{k}</span></dt>
					<dd>{what}</dd>
				{/each}
			</dl>
		{/each}
	</div>
</Dialog>

<style>
	.box {
		padding: 24px 28px 28px;
	}
	h2 {
		margin: 0 0 8px;
		font-size: 22px;
	}
	h3 {
		margin: 18px 0 8px;
		font-size: 14px;
		color: var(--faint);
		font-weight: 500;
		text-transform: uppercase;
		letter-spacing: 0.4px;
	}
	dl {
		display: grid;
		grid-template-columns: max-content 1fr;
		gap: 8px 16px;
		margin: 0;
	}
	dd {
		margin: 0;
	}
</style>
