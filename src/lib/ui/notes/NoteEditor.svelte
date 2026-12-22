<script lang="ts">
	import { onDestroy, onMount } from 'svelte';
	import type { Mark } from '$lib/logic/notes/format';
	import ContextMenu, { type ContextMenuState, type MenuEntry } from '$lib/ui/components/ContextMenu.svelte';
	import type { CursorListener, EditorPlace, FormatCommand, FormatState, NoteEditorHandle } from './codemirror';
	import { textStyles } from './formatChoices';
	import type { LiveHandlers } from './live';
	import type { SlashAction } from './slashMenu';

	/** The Markdown editor of a note; CodeMirror comes in its own chunk, the first time a note is edited. */
	let {
		text,
		onchange,
		placeholder = 'Write in Markdown…',
		oncursor = undefined,
		start = null,
		onplace = undefined,
		onformat = undefined,
		onpictures = undefined,
		live = null,
		slash = undefined,
		autofocus = true,
		editable = true
	}: {
		text: string;
		onchange: (t: string) => void;
		placeholder?: string;
		oncursor?: CursorListener;
		/** Where the cursor starts, and the line at the top (from 0). */
		start?: { line: number; column: number; top: number } | null;
		onplace?: (p: EditorPlace) => void;
		/** What the cursor is in, for the bar (FormatBar). */
		onformat?: (s: FormatState) => void;
		/** Pictures pasted or dropped in the text. */
		onpictures?: (files: File[]) => void;
		/** Live: the note drawn as it is written, with what it asks the page for; null, its Markdown as it is written. */
		live?: LiveHandlers | null;
		/** What "/" offers after the blocks (slashMenu.ts). */
		slash?: () => SlashAction[];
		/** The cursor in the text as it opens, ready to write. */
		autofocus?: boolean;
		/** False: locked, the note only read, in this same editor (live.ts draws no line's marks). */
		editable?: boolean;
	} = $props();

	let host = $state<HTMLDivElement>();
	let editor: NoteEditorHandle | null = null;
	let menu = $state.raw<ContextMenuState | null>(null);

	function copySelection() {
		// CodeMirror copies the source of formulas and converts task references to to-dos.
		editor?.focus();
		document.execCommand('copy');
	}

	function openFormatMenu(point: { x: number; y: number }, state: FormatState) {
		const style = (mark: Mark): MenuEntry => ({
			...textStyles[mark], checked: state.marks.includes(mark), onclick: () => format({ mark })
		});
		menu = {
			...point,
			label: 'Format text',
			items: [
				style('highlight'),
				style('bold'),
				style('italic'),
				style('underline'),
				style('strike'),
				style('code'),
				{ label: 'Link', icon: 'link', onclick: () => format({ do: 'link' }) },
				{ kind: 'rule' },
				{ label: 'Quote', icon: 'quote', checked: state.line === 'quote', onclick: () => format({ line: 'quote' }) },
				{ label: state.callout ? 'Remove callout' : 'Callout', icon: 'info', onclick: () => format({ block: 'callout' }) },
				...(state.listTools ? [{ label: 'Manage list', icon: 'listCheck', onclick: () => format({ do: 'list' }) }] : []),
				{ kind: 'rule' },
				{ label: 'Copy', icon: 'copy', hint: 'Ctrl C', onclick: copySelection }
			]
		};
	}

	/** What the bar asked before the editor came (its chunk is on its way, the first time): done as it comes. */
	let asked: FormatCommand[] = [];
	// svelte-ignore state_referenced_locally (what the editor starts with; later changes come through the effect)
	let lastSent = text;

	onMount(async () => {
		const { createEditor } = await import('./codemirror');
		if (!host) return;
		// the text as it is now: it can have changed while the editor was loading
		lastSent = text;
		editor = createEditor(
			host,
			text,
			(t) => {
				lastSent = t;
				onchange(t);
			},
			placeholder,
			(before, head) => oncursor?.(before, head),
			start,
			(p) => onplace?.(p),
			(f) => onformat?.(f),
			onpictures ? (files) => onpictures?.(files) : undefined,
			live,
			editable,
			{ open: openFormatMenu, show: (m) => (menu = m), isOpen: () => menu != null },
			() => slash?.() ?? []
		);
		shownLive = live;
		shownEditable = editable;
		if (autofocus && editable) editor.focus();
		for (const command of asked) editor.format(command);
		asked = [];
	});

	/** Puts [insert] in place of [from]..[to] (a shortcut picked), the cursor after it. */
	export function replace(from: number, to: number, insert: string) {
		editor?.replace(from, to, insert);
	}

	/** The text becomes [next] in one step that Ctrl Z takes back, the cursor at [cursor] or where it was. */
	export function edit(next: string, cursor?: number, focus = true) {
		editor?.edit(next, cursor, focus);
	}

	/** The text as the editor has it, and where its selection is (the cursor's place, nothing selected). */
	export function current(): { text: string; from: number; to: number } | null {
		return editor ? { text: editor.getText(), ...editor.selection() } : null;
	}

	/** The cursor in the text, where it was. */
	export function focus() {
		editor?.focus();
	}

	/** Goes to [line] (from 0), the cursor at its start. */
	export function goTo(line: number) {
		editor?.goTo(line);
	}

	/** Ctrl F: what to find in the whole note, the lines out of sight too. */
	export function search() {
		editor?.search();
	}

	/** Unlocked: the cursor in the text, where it was if in sight, else at the first line in sight. */
	export function focusInSight() {
		editor?.focusInSight();
	}

	/** A click beside the text: the cursor on that line. */
	export function focusBeside(x: number, y: number) {
		editor?.focusBeside(x, y);
	}

	/** What the bar asks for, done where the cursor is. */
	export function format(command: FormatCommand) {
		if (editor) editor.format(command);
		else asked.push(command);
	}

	// Live or Markdown, chosen while the editor is open
	let shownLive: LiveHandlers | null = null;
	$effect(() => {
		const l = live;
		if (!editor || l === shownLive) return;
		menu = null;
		shownLive = l;
		editor.setLive(l);
	});

	// locked or not, the same editor where it is
	let shownEditable = true;
	$effect(() => {
		const e = editable;
		if (!editor || e === shownEditable) return;
		menu = null;
		shownEditable = e;
		editor.setEditable(e);
	});

	// a change from elsewhere (another tab, a to-do ticked) comes into the editor; its own echo doesn't
	$effect(() => {
		const t = text;
		if (!editor || t === lastSent) return;
		menu = null;
		lastSent = t;
		editor.setText(t);
	});

	onDestroy(() => editor?.destroy());
</script>

<div class="editor" bind:this={host} data-editor></div>
<ContextMenu {menu} onclose={() => (menu = null)} />

<style>
	/* as tall as its text: what is around it scrolls (data-scroller) */
	.editor {
		flex: 1 0 auto;
		display: flex;
		flex-direction: column;
	}
	.editor :global(.cm-editor) {
		flex: 1 0 auto;
	}
	/* a callout's words, dark on its pale box; light on its deep one in the dark theme (MarkdownBlock's) */
	:global(:root[data-theme='dark']) .editor {
		--callout-text: #ededf2;
	}
</style>
