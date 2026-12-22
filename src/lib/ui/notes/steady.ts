import { EditorView } from '@codemirror/view';

/*
 * The words being read stay where they are while what is above them turns out taller or shorter than it was thought (a
 * callout, a picture not drawn before). CodeMirror sees to it, but the page of a note scrolls outside of the editor, and
 * there it does only while the editor has the focus or has just seen a wheel or a finger over its text: in a note only
 * read, moved by its keys, its scroll bar or a wheel beside the text, the page jumped. It is told that it is scrolled.
 */

function scrolled(view: EditorView) {
	view.contentDOM.dispatchEvent(new WheelEvent('wheel'));
}

/** Run by the editor for each scroll of the page, before it measures what came in sight. */
export const steadyScroll = EditorView.domEventObservers({ scroll: (_e, view) => scrolled(view) });

/** Something drawn in the text has another size: it is measured, and what is read stays in its place. */
export function remeasure(view: EditorView) {
	scrolled(view);
	view.requestMeasure();
}
