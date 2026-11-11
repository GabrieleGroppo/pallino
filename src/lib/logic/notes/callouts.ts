import type { Callout } from './markdownBlocks';

/*
 * How a callout looks ("> [!TIP] Title"), as on the phone (ui/notes/CalloutBlock.kt): GitHub's five kinds, Obsidian's
 * others under their names, any other as a note. The colours are in MarkdownBlock.svelte and NoteHtml.ts, one class
 * per tone.
 */

export type CalloutTone = 'blue' | 'green' | 'purple' | 'amber' | 'red' | 'teal' | 'grey';

export interface CalloutLook {
	tone: CalloutTone;
	/** An icon of Icon.svelte. */
	icon: string;
}

export function calloutLook(kind: string): CalloutLook {
	switch (kind) {
		case 'TIP':
		case 'HINT':
			return { tone: 'green', icon: 'lightbulb' };
		case 'SUCCESS':
		case 'CHECK':
		case 'DONE':
			return { tone: 'green', icon: 'success' };
		case 'IMPORTANT':
			return { tone: 'purple', icon: 'important' };
		case 'EXAMPLE':
			return { tone: 'purple', icon: 'lists' };
		case 'WARNING':
		case 'ATTENTION':
			return { tone: 'amber', icon: 'warning' };
		case 'QUESTION':
		case 'HELP':
		case 'FAQ':
			return { tone: 'amber', icon: 'question' };
		case 'CAUTION':
		case 'DANGER':
		case 'ERROR':
		case 'FAILURE':
		case 'FAIL':
		case 'MISSING':
		case 'BUG':
			return { tone: 'red', icon: 'danger' };
		case 'ABSTRACT':
		case 'SUMMARY':
		case 'TLDR':
			return { tone: 'teal', icon: 'noteDoc' };
		case 'QUOTE':
		case 'CITE':
			return { tone: 'grey', icon: 'quote' };
		case 'TODO':
			return { tone: 'blue', icon: 'listCheck' };
		default:
			return { tone: 'blue', icon: 'info' };
	}
}

/** A callout's title: the one written after its kind, or the kind's name ("WARNING" is "Warning", "TO-DO" "To do"). */
export function calloutTitle(c: Callout): string {
	if (c.title.trim() !== '') return c.title;
	const k = c.kind.toLowerCase();
	return (k.charAt(0).toUpperCase() + k.slice(1)).replaceAll('-', ' ');
}

const quoteItemRe = /^(\s*)[-*+] (?!\[)/u;

/** A line of a quote as it reads: an item in it ("- milk") has its dot (quoteLines in NotePreview.kt). */
export function quoteLine(line: string): string {
	return line.replace(quoteItemRe, '$1• ');
}
