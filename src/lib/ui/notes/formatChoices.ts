import type { Mark } from '$lib/logic/notes/format';

/** Inline styles shared by the toolbar and the text context menu. */
export const textStyles: Record<Mark, { label: string; icon: string; hint: string }> = {
	highlight: { label: 'Highlight', icon: 'highlighter', hint: '==' },
	bold: { label: 'Bold', icon: 'bold', hint: 'Ctrl B' },
	italic: { label: 'Italic', icon: 'italic', hint: 'Ctrl I' },
	underline: { label: 'Underline', icon: 'underline', hint: 'Ctrl U' },
	strike: { label: 'Strikethrough', icon: 'strike', hint: '~~' },
	code: { label: 'Code', icon: 'code', hint: '`' }
};
