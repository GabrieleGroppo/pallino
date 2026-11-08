import { defaultKeymap, history, historyKeymap, indentWithTab } from '@codemirror/commands';
import { markdown, markdownKeymap, markdownLanguage } from '@codemirror/lang-markdown';
import { HighlightStyle, syntaxHighlighting } from '@codemirror/language';
import { EditorState } from '@codemirror/state';
import { EditorView, drawSelection, keymap, placeholder } from '@codemirror/view';
import { tags } from '@lezer/highlight';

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

export interface NoteEditorHandle {
	destroy(): void;
	focus(): void;
	/** Replaces the text (another tab changed it), keeping the cursor where it can. */
	setText(text: string): void;
	getText(): string;
}

export function createEditor(parent: HTMLElement, text: string, onChange: (text: string) => void, hint: string): NoteEditorHandle {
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
				keymap.of([...markdownKeymap, ...defaultKeymap, ...historyKeymap, indentWithTab]),
				placeholder(hint),
				theme,
				EditorView.contentAttributes.of({ 'aria-label': 'Note text', spellcheck: 'true' }),
				EditorView.updateListener.of((u) => {
					if (u.docChanged) onChange(u.state.doc.toString());
				})
			]
		})
	});
	return {
		destroy: () => view.destroy(),
		focus: () => view.focus(),
		getText: () => view.state.doc.toString(),
		setText(next) {
			const current = view.state.doc.toString();
			if (current === next) return;
			const head = Math.min(view.state.selection.main.head, next.length);
			view.dispatch({ changes: { from: 0, to: current.length, insert: next }, selection: { anchor: head } });
		}
	};
}
