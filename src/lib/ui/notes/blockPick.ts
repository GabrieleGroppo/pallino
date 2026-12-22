import { isolateHistory } from '@codemirror/commands';
import { EditorState, Facet, Prec, StateEffect, StateField, Transaction, type Extension } from '@codemirror/state';
import { EditorView, RectangleMarker, keymap, layer } from '@codemirror/view';
import { withoutPart, type NotePart } from '$lib/logic/notes/noteParts';

/*
 * A block of the note selected as a whole by its handle (moveHandle.ts): a paragraph, a callout, an item with what is
 * under it. Its text is what is selected, so the keys and the bar do to it what they do to any words; it is drawn as a
 * picture selected is, with an outline, and a callout stays as it is seen.
 */

const pickEffect = StateEffect.define<NotePart>();

/** The block selected; null as soon as the cursor goes elsewhere, or the text changes. */
export const pickedBlock = StateField.define<NotePart | null>({
	create: () => null,
	update(value, tr) {
		for (const e of tr.effects) if (e.is(pickEffect)) return e.value;
		if (!value || tr.docChanged) return null;
		const { from, to } = tr.newSelection.main;
		return from === value.from && to === value.to ? value : null;
	}
});

/**
 * As the keyboard comes back from the menu the browser gives the selection back in its own words: over a table or a
 * picture, that are no text to it, it may end elsewhere, or be a cursor after them. Until a key or the mouse says
 * something else, the block selected is still the one.
 */
function keptBlock(): Extension {
	let back = false;
	const used = () => {
		back = false;
	};
	return [
		Prec.highest(EditorView.domEventHandlers({
			focus: () => {
				back = true;
			},
			keydown: used,
			mousedown: used,
			beforeinput: used
		})),
		EditorState.transactionFilter.of((tr) =>
			back && tr.selection && !tr.docChanged && tr.annotation(Transaction.userEvent) === 'select' && picked(tr.startState) ? { selection: tr.startState.selection } : tr
		)
	];
}

/** Opens the menu of the block just selected, at a place of the window. */
export const blockMenu = Facet.define<(view: EditorView, at: { x: number; y: number }) => void>();

export function pickBlock(view: EditorView, block: NotePart) {
	// the keyboard first: the browser is then told of the selection
	view.focus();
	view.dispatch({ selection: { anchor: block.from, head: block.to }, effects: pickEffect.of(block) });
}

const picked = (state: EditorState) => state.field(pickedBlock, false) ?? null;

/**
 * The block selected goes away with the empty lines on the side that has fewer: what was apart from what comes next, or
 * from what is before, still is.
 */
export function deletePicked(view: EditorView): boolean {
	const { state } = view;
	const block = picked(state);
	if (!block || state.readOnly) return false;
	view.dispatch({
		...withoutPart(state.doc.toString(), block),
		userEvent: 'delete', annotations: isolateHistory.of('full'), scrollIntoView: true
	});
	return true;
}

/** Enter goes to write at its end, Esc leaves it selected no more: neither writes over it. */
function leave(view: EditorView): boolean {
	const block = picked(view.state);
	if (!block) return false;
	view.dispatch({ selection: { anchor: block.to }, scrollIntoView: true });
	return true;
}

const outline = layer({
	above: true,
	class: 'cm-pickedLayer',
	update: (u) => u.docChanged || u.selectionSet || u.geometryChanged || u.viewportChanged || u.startState.field(pickedBlock) !== u.state.field(pickedBlock),
	markers(view) {
		const block = picked(view.state);
		if (!block) return [];
		const top = view.lineBlockAt(block.from).top;
		const base = view.scrollDOM.getBoundingClientRect();
		const text = view.contentDOM.getBoundingClientRect();
		return [new RectangleMarker('cm-picked', text.left - base.left + view.scrollDOM.scrollLeft, view.documentTop - base.top + top, text.width, view.lineBlockAt(block.to).bottom - top)];
	}
});

export const blockPick = (): Extension => [
	pickedBlock,
	keptBlock(),
	outline,
	EditorView.editorAttributes.compute([pickedBlock], (state) => ({ class: picked(state) ? 'cm-block-picked' : '' })),
	Prec.highest(keymap.of([
		{ key: 'Backspace', run: deletePicked },
		{ key: 'Delete', run: deletePicked },
		{ key: 'Enter', run: leave },
		{ key: 'Escape', run: leave }
	])),
	EditorView.baseTheme({
		// as a picture's (NotePicture)
		'.cm-pickedLayer': { pointerEvents: 'none' },
		'.cm-picked': { borderRadius: '12px', outline: '2px solid var(--main)', outlineOffset: '2px' },
		// a picture has its own
		'&.cm-picture-selected .cm-pickedLayer': { display: 'none' },
		'&.cm-block-picked .cm-selectionLayer': { display: 'none' },
		'&.cm-block-picked .cm-content': { caretColor: 'transparent' },
		'&.cm-block-picked .cm-content ::selection': { backgroundColor: 'transparent' }
	})
];
