<script lang="ts">
	import { onDestroy, onMount } from 'svelte';
	import type { CursorListener, EditorPlace, FormatCommand, FormatState, NoteEditorHandle } from './codemirror';

	/** The Markdown editor of a note; CodeMirror comes in its own chunk, the first time a note is edited. */
	let {
		text,
		onchange,
		placeholder = 'Write in Markdown…',
		oncursor = undefined,
		start = null,
		onplace = undefined,
		onformat = undefined,
		onpictures = undefined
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
	} = $props();

	let host = $state<HTMLDivElement>();
	let editor: NoteEditorHandle | null = null;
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
			onpictures ? (files) => onpictures?.(files) : undefined
		);
		editor.focus();
		for (const command of asked) editor.format(command);
		asked = [];
	});

	/** Puts [insert] in place of [from]..[to] (a shortcut picked), the cursor after it. */
	export function replace(from: number, to: number, insert: string) {
		editor?.replace(from, to, insert);
	}

	/** Goes to [line] (from 0), the cursor at its start. */
	export function goTo(line: number) {
		editor?.goTo(line);
	}

	/** What the bar asks for, done where the cursor is. */
	export function format(command: FormatCommand) {
		if (editor) editor.format(command);
		else asked.push(command);
	}

	// a change from elsewhere (another tab, a to-do ticked) comes into the editor; its own echo doesn't
	$effect(() => {
		const t = text;
		if (!editor || t === lastSent) return;
		lastSent = t;
		editor.setText(t);
	});

	onDestroy(() => editor?.destroy());
</script>

<div class="editor" bind:this={host} data-editor></div>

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
