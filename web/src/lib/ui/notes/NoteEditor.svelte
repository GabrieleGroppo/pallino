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
		placeholder = 'Write freely',
		oncursor = undefined,
		start = null,
		onplace = undefined,
		onformat = undefined,
		onpictures = undefined,
		live = {},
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
		/** What the note, drawn as it is written, asks the page for. */
		live?: LiveHandlers;
		/** What "/" offers over the blocks (slashMenu.ts). */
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
		// CodeMirror copies the tasks in it as to-dos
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
				style('bold'),
				style('italic'),
				style('code'),
				{ label: 'Link', icon: 'link', onclick: () => format({ do: 'link' }) },
				{ kind: 'rule' },
				{ label: 'Quote', icon: 'quote', checked: state.line === 'quote', onclick: () => format({ line: 'quote' }) },
				...(state.listTools ? [{ label: 'Order the list', icon: 'listCheck', onclick: () => format({ do: 'list' }) }] : []),
				{ kind: 'rule' },
				{ label: 'Copy', icon: 'copy', hint: 'Ctrl C', onclick: copySelection }
			]
		};
	}

	/** What the bar asked before the editor came (its chunk is on its way, the first time): done as it comes. */
	let asked: FormatCommand[] = [];
	// svelte-ignore state_referenced_locally (what the editor starts with; later changes come through the effect)
	let lastSent = text;
	/**
	 * What went out and hasn't come back yet as [text]. Two changes right after one another (a character composed over a
	 * selection) can bring the first back after the second went out: it is no change from elsewhere, the last is on its way.
	 */
	const onTheWay = new Set<string>();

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
				onTheWay.add(t);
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
		if (!editor || (t !== lastSent && onTheWay.has(t))) return;
		onTheWay.clear();
		if (t === lastSent) return;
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
</style>
