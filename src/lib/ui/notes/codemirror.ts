import { defaultKeymap, history, historyKeymap, indentWithTab, isolateHistory } from '@codemirror/commands';
import { markdown, markdownKeymap, markdownLanguage } from '@codemirror/lang-markdown';
import { HighlightStyle, syntaxHighlighting } from '@codemirror/language';
import { Annotation, EditorSelection, EditorState, Transaction } from '@codemirror/state';
import { EditorView, drawSelection, keymap, placeholder } from '@codemirror/view';
import { tags } from '@lezer/highlight';
import { WRAP_MARKS, wrapSelection } from '$lib/logic/notes/wrapMarks';

/*
 * The note editor: CodeMirror 6 draws only the lines in view, so a note of 150 KB types like a short one
 * (docs/WEB.md §2). Enter continues lists, to-dos and quotes, as on the phone (continueLists).
 * Loaded on demand, in its own chunk.
 */

const highlight = HighlightStyle.define([
	{ tag: tags.heading1, fontSize: '1.45em', fontWeight: '700' },
	{ tag: tags.heading2, fontSize: '1.2em', fontWeight: '700' },
	{ tag: [tags.heading3, tags.heading4, tags.heading5, tags.heading6], fontWeight: '700' },
	{ tag: tags.strong, fontWeight: '700' },
	{ tag: tags.emphasis, fontStyle: 'italic' },
	{ tag: tags.strikethrough, textDecoration: 'line-through' },
	{ tag: tags.link, textDecoration: 'underline' },
	{ tag: tags.url, opacity: '0.8' },
	{ tag: [tags.monospace, tags.processingInstruction], fontFamily: 'ui-monospace, monospace', fontSize: '0.9em' },
	{ tag: tags.quote, fontStyle: 'italic', opacity: '0.9' },
	{ tag: [tags.meta, tags.punctuation, tags.contentSeparator], opacity: '0.65' }
]);

const theme = EditorView.theme({
	'&': { color: 'inherit', backgroundColor: 'transparent', fontSize: 'var(--md-size, 19px)', height: '100%' },
	'&.cm-focused': { outline: 'none' },
	'.cm-scroller': { fontFamily: 'inherit', lineHeight: '1.55', overflow: 'auto' },
	'.cm-content': { caretColor: 'currentColor', padding: '0 0 40vh' },
	'.cm-cursor, .cm-dropCursor': { borderLeftColor: 'currentColor', borderLeftWidth: '2px' },
	'&.cm-focused > .cm-scroller > .cm-selectionLayer .cm-selectionBackground, .cm-selectionBackground, ::selection': {
		backgroundColor: 'color-mix(in srgb, currentColor 28%, transparent) !important'
	},
	'.cm-placeholder': { color: 'inherit', opacity: '0.55' },
	'.cm-line': { padding: '0' }
});

/**
 * A mark typed over selected words goes around them (wrapMarks.ts): "*" on "word" makes "*word*", and "word" stays
 * selected, so a second "*" makes it bold. Each selection is wrapped line by line; a cursor with nothing selected
 * gets the character as usual.
 */
const wrapOnType = EditorView.inputHandler.of((view, _from, _to, text) => {
	const marks = WRAP_MARKS[text];
	const { state } = view;
	if (!marks || state.readOnly || state.selection.ranges.every((r) => r.empty)) return false;
	view.dispatch(
		state.changeByRange((range) => {
			// only the lines the selection is on are read, however long the note
			const at = state.doc.lineAt(range.from).from;
			const lines = state.doc.sliceString(at, state.doc.lineAt(range.to).to);
			const wrapped = range.empty ? null : wrapSelection(lines, range.from - at, range.to - at, marks[0], marks[1]);
			if (!wrapped) {
				return { changes: { from: range.from, to: range.to, insert: text }, range: EditorSelection.cursor(range.from + text.length) };
			}
			const start = range.from + wrapped.start;
			const end = range.from + wrapped.end;
			return {
				changes: { from: range.from, to: range.to, insert: wrapped.replacement },
				range: range.anchor <= range.head ? EditorSelection.range(start, end) : EditorSelection.range(end, start)
			};
		}),
		// each mark is a step of its own: Ctrl Z after "**" then "=" takes off the "==" only
		{ userEvent: 'input.type', scrollIntoView: true, annotations: isolateHistory.of('full') }
	);
	return true;
});

/** A change that comes from elsewhere (another tab, the sync): it is not something written here, to be saved. */
const fromElsewhere = Annotation.define<boolean>();

export interface NoteEditorHandle {
	destroy(): void;
	focus(): void;
	/** Takes the text as it is now (another tab changed it), the cursor staying by the words it was in. */
	setText(text: string): void;
	getText(): string;
	/** Puts [insert] in place of [from]..[to], the cursor after it, and the focus back in the editor. */
	replace(from: number, to: number, insert: string): void;
}

/**
 * Where the cursor is, for the shortcuts after "@": the text before it on its line, and where it is in the text; the
 * line is null while words are selected.
 */
export type CursorListener = (lineBefore: string | null, head: number) => void;

export function createEditor(parent: HTMLElement, text: string, onChange: (text: string) => void, hint: string, onCursor?: CursorListener): NoteEditorHandle {
	const view = new EditorView({
		parent,
		state: EditorState.create({
			doc: text,
			extensions: [
				history(),
				drawSelection(),
				EditorView.lineWrapping,
				// no Setext headings, as on the phone (docs/MARKDOWN.md): "Words" with "-" or "---" typed under it
				// stays words, and "---" is a line
				markdown({ base: markdownLanguage, extensions: [{ remove: ['SetextHeading'] }] }),
				syntaxHighlighting(highlight),
				wrapOnType,
				keymap.of([...markdownKeymap, ...defaultKeymap, ...historyKeymap, indentWithTab]),
				placeholder(hint),
				theme,
				EditorView.contentAttributes.of({ 'aria-label': 'Note text', spellcheck: 'true' }),
				EditorView.updateListener.of((u) => {
					if (u.docChanged && !u.transactions.every((t) => !t.docChanged || t.annotation(fromElsewhere))) onChange(u.state.doc.toString());
					if (onCursor && (u.docChanged || u.selectionSet)) {
						const sel = u.state.selection.main;
						if (!sel.empty) onCursor(null, sel.head);
						else {
							const line = u.state.doc.lineAt(sel.head);
							onCursor(u.state.sliceDoc(line.from, sel.head), sel.head);
						}
					}
				})
			]
		})
	});
	return {
		destroy: () => view.destroy(),
		focus: () => view.focus(),
		getText: () => view.state.doc.toString(),
		replace(from, to, insert) {
			const length = view.state.doc.length;
			const f = Math.max(0, Math.min(from, length));
			const t = Math.max(f, Math.min(to, length));
			view.dispatch({ changes: { from: f, to: t, insert }, selection: { anchor: f + insert.length }, userEvent: 'input', scrollIntoView: true });
			view.focus();
		},
		setText(next) {
			const current = view.state.doc.toString();
			if (current === next) return;
			// only what differs is changed: the cursor, the selection and the scroll stay where the rest of the text is
			const most = Math.min(current.length, next.length);
			let start = 0;
			while (start < most && current.charCodeAt(start) === next.charCodeAt(start)) start++;
			let end = 0;
			while (end < most - start && current.charCodeAt(current.length - 1 - end) === next.charCodeAt(next.length - 1 - end)) end++;
			view.dispatch({
				changes: { from: start, to: current.length - end, insert: next.slice(start, next.length - end) },
				annotations: [fromElsewhere.of(true), Transaction.addToHistory.of(false)]
			});
		}
	};
}
