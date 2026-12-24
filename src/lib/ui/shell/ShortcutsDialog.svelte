<script lang="ts">
	import Dialog from '$lib/ui/components/Dialog.svelte';

	let { open, onclose }: { open: boolean; onclose: () => void } = $props();

	const GROUPS: [string, [string, string][]][] = [
		[
			'Everywhere',
			[
				['N', 'A new task; in Notes, a new note'],
				['/  or  Ctrl K', 'Search'],
				['G then T, N, P', 'Go to Tasks, Notes, Profile'],
				['S', 'The spaces'],
				['B', 'Fold the sidebar'],
				['?', 'These shortcuts']
			]
		],
		[
			'Writing a task',
			[
				['Enter', 'Add it, and write another'],
				['# @', 'A project, a person'],
				['! !! !!!', 'Its priority'],
				['Tab', 'To what it can have: day, time, reminder…'],
				['Esc', 'Close; the words stay for the next time']
			]
		],
		[
			'Tasks',
			[
				['A', 'A new task'],
				['J / K  or  ↓ / ↑', 'Next / previous task'],
				['← / →', 'On the board: the next column'],
				['V', 'As a list or as a board'],
				['X  or  Space', 'Done, or to do again'],
				['E  or  Enter', 'Open'],
				['T', 'Move to tomorrow'],
				['M', 'Its menu, on the board'],
				['Delete', 'Delete (with Undo)'],
				['Esc', 'Close the task']
			]
		],
		[
			'Notes',
			[
				['J / K  or  ↓ / ↑', 'Next / previous note'],
				['E', 'Write, where the cursor was; unlocks a locked note'],
				['Ctrl B / I', 'Bold, italic'],
				['/', 'What to put in: headings, lists, code, a task…'],
				['Ctrl F', 'Find in the note'],
				['Ctrl P', 'Print, or save as PDF'],
				['Esc', 'Out of the text, then out of the note']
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
