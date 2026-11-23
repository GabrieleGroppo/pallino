import { WRAP_MARKS, wrapSelection } from '$lib/logic/notes/wrapMarks';

/**
 * A Svelte action for a text field: a mark typed over selected words goes around them, as in the note's editor
 * (logic/notes/wrapMarks.ts). The change goes through the browser's own editing, so Ctrl Z undoes it.
 */
export function wrapMarks(node: HTMLTextAreaElement | HTMLInputElement) {
	const onBeforeInput = (event: Event) => {
		const e = event as InputEvent;
		if (e.inputType !== 'insertText' || e.isComposing || !e.data) return;
		const marks = WRAP_MARKS[e.data];
		const from = node.selectionStart ?? 0;
		const to = node.selectionEnd ?? 0;
		if (!marks || from === to) return;
		const wrapped = wrapSelection(node.value, from, to, marks[0], marks[1]);
		if (!wrapped) return;
		e.preventDefault();
		const backward = node.selectionDirection === 'backward';
		if (!document.execCommand('insertText', false, wrapped.replacement)) {
			node.setRangeText(wrapped.replacement, from, to, 'end');
			node.dispatchEvent(new Event('input', { bubbles: true }));
		}
		node.setSelectionRange(from + wrapped.start, from + wrapped.end, backward ? 'backward' : 'forward');
	};
	node.addEventListener('beforeinput', onBeforeInput);
	return { destroy: () => node.removeEventListener('beforeinput', onBeforeInput) };
}
