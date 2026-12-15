<script lang="ts">
	import { tick } from 'svelte';
	import Icon from '$lib/ui/components/Icon.svelte';
	import type { FormatCommand, FormatState } from './codemirror';

	/**
	 * The bar of the note's editor: what Markdown would be written by hand, by a click. The editor keeps the focus (and a
	 * phone its keyboard). What the cursor is in is lit; a list of choices opens over the bar, that is under the text.
	 */
	let {
		state: now,
		busy = false,
		oncommand,
		onpictures,
		ontasks = undefined
	}: {
		state: FormatState;
		/** Pictures on their way into the note. */
		busy?: boolean;
		oncommand: (c: FormatCommand) => void;
		onpictures: (files: File[]) => void;
		/** Tasks, a button of its own (0.25): a new task, one there is attached, or the lines made tasks, where the cursor is. */
		ontasks?: (what: 'new' | 'attach' | 'make') => void;
	} = $props();
	let picker = $state<HTMLInputElement>();

	interface Choice {
		label: string;
		icon: string;
		/** How it is written, or its keys. */
		hint?: string;
		command?: FormatCommand;
		/** What it does when it isn't a command of the editor. */
		act?: () => void;
		on?: boolean;
	}
	type List = 'heading' | 'lists' | 'marks' | 'more' | 'tasks';

	const mark = (m: FormatState['marks'][number]) => now.marks.includes(m);
	const lists = $derived<Record<List, Choice[]>>({
		heading: [
			{ label: 'Heading 1', icon: 'heading', hint: '#', command: { line: 'h1' }, on: now.line === 'h1' },
			{ label: 'Heading 2', icon: 'heading', hint: '##', command: { line: 'h2' }, on: now.line === 'h2' },
			{ label: 'Heading 3', icon: 'heading', hint: '###', command: { line: 'h3' }, on: now.line === 'h3' },
			{ label: 'Text', icon: 'notes', command: { line: 'text' }, on: now.line === 'text' }
		],
		lists: [
			{ label: 'To-do list', icon: 'checkbox', hint: '- [ ]', command: { line: 'todo' }, on: now.line === 'todo' },
			{ label: 'Bulleted list', icon: 'lists', hint: '-', command: { line: 'bullet' }, on: now.line === 'bullet' },
			{ label: 'Numbered list', icon: 'numbers', hint: '1.', command: { line: 'number' }, on: now.line === 'number' },
			{ label: 'Further in', icon: 'indent', hint: 'Tab', command: { do: 'indent' } },
			{ label: 'Further out', icon: 'outdent', hint: 'Shift Tab', command: { do: 'outdent' } }
		],
		marks: [
			{ label: 'Highlight', icon: 'highlighter', hint: '==', command: { mark: 'highlight' }, on: mark('highlight') },
			{ label: 'Underline', icon: 'underline', hint: 'Ctrl U', command: { mark: 'underline' }, on: mark('underline') },
			{ label: 'Strikethrough', icon: 'strike', hint: '~~', command: { mark: 'strike' }, on: mark('strike') },
			{ label: 'Code', icon: 'code', hint: '`', command: { mark: 'code' }, on: mark('code') }
		],
		tasks: [
			{ label: 'New task', icon: 'plus', hint: 'in Add', act: () => ontasks?.('new') },
			{ label: 'Attach task', icon: 'link', act: () => ontasks?.('attach') },
			{ label: 'Make task', icon: 'taskCircle', hint: 'the lines', act: () => ontasks?.('make') }
		],
		more: [
			{ label: 'Quote', icon: 'quote', hint: '>', command: { line: 'quote' }, on: now.line === 'quote' },
			{ label: 'Callout', icon: 'info', hint: '> [!NOTE]', command: { block: 'callout' } },
			{ label: 'Code block', icon: 'codeBlock', hint: '```', command: { block: 'code' } },
			{ label: 'Formula', icon: 'formula', hint: '$$', command: { block: 'formula' } },
			{ label: 'Line', icon: 'rule', hint: '---', command: { block: 'rule' } },
			{ label: 'Undo', icon: 'undo', hint: 'Ctrl Z', command: { do: 'undo' } },
			{ label: 'Redo', icon: 'redo', hint: 'Ctrl Y', command: { do: 'redo' } }
		]
	});
	const lit = $derived({
		heading: now.line === 'h1' || now.line === 'h2' || now.line === 'h3',
		lists: now.line === 'todo' || now.line === 'bullet' || now.line === 'number',
		marks: mark('highlight') || mark('underline') || mark('strike') || mark('code'),
		more: now.line === 'quote',
		tasks: false
	});

	let open = $state<List | null>(null);
	let bar = $state<HTMLDivElement>();
	let tools = $state<HTMLDivElement>();
	let drop = $state<HTMLDivElement>();
	/** Where the list opens, from the bar's left edge: over its button, inside the bar's width when it can be. */
	let left = $state(0);

	async function toggle(list: List, e: MouseEvent) {
		if (open === list) {
			open = null;
			return;
		}
		open = list;
		await tick();
		place();
		// a click by the keyboard (no place of the mouse): its first choice has the focus
		if (e.detail === 0) drop?.querySelector<HTMLElement>('button')?.focus();
	}

	/** The list over its button, that can have moved under a finger. */
	function place() {
		const button = tools?.querySelector<HTMLElement>(`[data-list="${open}"]`);
		if (!open || !bar || !drop || !button) return;
		const at = button.getBoundingClientRect().left - bar.getBoundingClientRect().left;
		left = Math.max(0, Math.min(at, bar.clientWidth - drop.offsetWidth));
	}

	function run(c: FormatCommand) {
		open = null;
		oncommand(c);
	}

	function choose(c: Choice) {
		if (c.act) {
			open = null;
			c.act();
		} else if (c.command) run(c.command);
	}

	/** Esc closes an open list, wherever the focus is (the editor's, after a click): not the editor with it. */
	function onescape(e: KeyboardEvent) {
		if (!open || e.key !== 'Escape') return;
		e.stopPropagation();
		e.preventDefault();
		const list = open;
		const inBar = bar?.contains(document.activeElement);
		open = null;
		if (inBar) tools?.querySelector<HTMLElement>(`[data-list="${list}"]`)?.focus();
	}

	/** The keys of a toolbar: the arrows go along it, and through an open list. */
	function onkeydown(e: KeyboardEvent) {
		const inDrop = drop?.contains(document.activeElement);
		const [back, on] = inDrop ? ['ArrowUp', 'ArrowDown'] : ['ArrowLeft', 'ArrowRight'];
		if (e.key !== back && e.key !== on) return;
		e.preventDefault();
		const all = [...((inDrop ? drop : tools)?.querySelectorAll<HTMLElement>('button') ?? [])];
		const i = all.indexOf(document.activeElement as HTMLElement);
		all[(i + (e.key === on ? 1 : -1) + all.length) % all.length]?.focus();
	}

	// the editor keeps the focus: a press on the bar doesn't take it
	const stay = (e: Event) => e.preventDefault();
</script>

<svelte:window
	onkeydowncapture={onescape}
	onpointerdown={(e) => {
		if (open && !bar?.contains(e.target as Node)) open = null;
	}}
/>

{#snippet one(label: string, icon: string, command: FormatCommand, on: boolean, keys?: string)}
	<button class:on aria-label={label} aria-pressed={on} title={keys ? `${label} (${keys})` : label} onmousedown={stay} onclick={() => run(command)}><Icon name={icon} size={19} /></button>
{/snippet}
{#snippet many(list: List, label: string, icon: string)}
	<button class="many" class:on={lit[list]} class:open={open === list} data-list={list} aria-label={label} title={label} aria-haspopup="menu" aria-expanded={open === list} onmousedown={stay} onclick={(e) => toggle(list, e)}>
		<Icon name={icon} size={19} />{#if list !== 'more' && list !== 'tasks'}<Icon name="chevronDown" size={14} />{/if}
	</button>
{/snippet}

<!-- svelte-ignore a11y_interactive_supports_focus (its buttons have the focus) -->
<div class="bar" bind:this={bar} role="toolbar" aria-label="Formatting" tabindex="-1" {onkeydown}>
	<div class="tools" bind:this={tools} onscroll={place}>
		<div class="group">
			{@render many('heading', 'Heading', 'heading')}
			{@render many('lists', 'Lists', 'lists')}
		</div>
		<div class="group">
			{@render one('Bold', 'bold', { mark: 'bold' }, mark('bold'), 'Ctrl B')}
			{@render one('Italic', 'italic', { mark: 'italic' }, mark('italic'), 'Ctrl I')}
			{@render many('marks', 'Highlight and more', 'highlighter')}
		</div>
		<div class="group">
			<button aria-label="Link" title="Link" onmousedown={stay} onclick={() => run({ do: 'link' })}><Icon name="link" size={19} /></button>
			<button aria-label="Table" title="Table" onmousedown={stay} onclick={() => run({ block: 'table' })}><Icon name="table" size={19} /></button>
			<button aria-label="Picture" title="Picture" disabled={busy} aria-busy={busy} onmousedown={stay} onclick={() => ((open = null), picker?.click())}><Icon name="image" size={19} /></button>
			{@render many('more', 'More formatting', 'more')}
		</div>
		{#if ontasks}
			<div class="group">{@render many('tasks', 'Tasks', 'taskCircle')}</div>
		{/if}
	</div>
	<input
		bind:this={picker}
		type="file"
		accept="image/*"
		multiple
		hidden
		onchange={(e) => {
			const files = [...(e.currentTarget.files ?? [])];
			// the same one can be chosen again
			e.currentTarget.value = '';
			if (files.length > 0) onpictures(files);
		}}
	/>
	{#if open}
		<div class="drop" role="menu" aria-label={open} bind:this={drop} style:left={`${left}px`}>
			{#each lists[open] as c (c.label)}
				<button role="menuitemcheckbox" aria-checked={c.on ?? false} class:on={c.on} onmousedown={stay} onclick={() => choose(c)}>
					<Icon name={c.icon} size={18} /><span class="label">{c.label}</span>{#if c.hint}<span class="hint">{c.hint}</span>{/if}
				</button>
			{/each}
		</div>
	{/if}
</div>

<style>
	.bar {
		position: relative;
		min-width: 0;
		max-width: 100%;
		outline: none;
	}
	.tools {
		display: flex;
		gap: 12px;
		padding: 4px;
		border-radius: 16px;
		overflow-x: auto;
		scrollbar-width: none;
		overscroll-behavior-x: contain;
	}
	.tools::-webkit-scrollbar {
		display: none;
	}
	.group {
		display: flex;
		gap: 2px;
		flex: none;
	}
	.tools button {
		min-width: 38px;
		height: 38px;
		padding: 0 9px;
		border: 0;
		border-radius: 12px;
		background: none;
		color: inherit;
		display: flex;
		align-items: center;
		justify-content: center;
		gap: 2px;
		flex: none;
	}
	.tools button:disabled {
		opacity: 0.45;
	}
	.tools .many {
		padding: 0 7px 0 9px;
	}
	.tools button:hover,
	.tools .open {
		background: rgba(255, 255, 255, 0.16);
	}
	.tools .on {
		background: rgba(255, 255, 255, 0.26);
	}
	.tools :global(.ico + .ico) {
		opacity: 0.7;
	}
	.drop {
		position: absolute;
		z-index: 12;
		bottom: calc(100% + 8px);
		min-width: 218px;
		padding: 6px;
		border-radius: 18px;
		background: var(--elevated);
		color: var(--text);
		box-shadow: 0 12px 36px rgba(0, 0, 0, 0.3);
		display: flex;
		flex-direction: column;
		animation: rise 0.12s ease-out;
	}
	@keyframes rise {
		from {
			opacity: 0;
			transform: translateY(6px);
		}
	}
	.drop button {
		display: flex;
		align-items: center;
		gap: 12px;
		min-height: 40px;
		padding: 0 12px;
		border: 0;
		border-radius: 12px;
		background: none;
		color: inherit;
		font-size: 15px;
		text-align: left;
	}
	.drop button:hover,
	.drop button:focus-visible {
		background: var(--chip);
		outline-offset: -2px;
	}
	.drop .on {
		background: var(--tint);
		color: var(--ink);
	}
	.label {
		flex: 1;
	}
	.hint {
		color: var(--faint);
		font-size: 13px;
		font-family: var(--code-font);
		font-variant-ligatures: none;
	}
	.drop .on .hint {
		color: inherit;
	}
	/* on the grey of low colour, and of a note on the computer (NotePane, data-quiet) */
	:global(:root[data-colour='low']) .tools button:hover,
	:global(:root[data-colour='low']) .tools .open,
	:global([data-quiet]) .tools button:hover,
	:global([data-quiet]) .tools .open {
		background: color-mix(in srgb, var(--neutral-container) 86%, var(--text));
	}
	:global(:root[data-colour='low']) .tools .on,
	:global([data-quiet]) .tools .on {
		background: var(--main);
		color: #fff;
	}
	@media (max-width: 860px) {
		.tools {
			gap: 8px;
		}
		.tools button {
			min-width: 42px;
			height: 42px;
		}
		.drop button {
			min-height: 46px;
			font-size: 16px;
		}
	}
</style>
