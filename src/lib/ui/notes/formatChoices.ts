import type { Mark } from '$lib/logic/notes/format';

/** The styles of words, the same in the bar and in the menu of a right click. */
export const textStyles: Record<Mark, { label: string; icon: string; hint: string }> = {
	bold: { label: 'Bold', icon: 'bold', hint: 'Ctrl B' },
	italic: { label: 'Italic', icon: 'italic', hint: 'Ctrl I' },
	code: { label: 'Code', icon: 'code', hint: '`' }
};
