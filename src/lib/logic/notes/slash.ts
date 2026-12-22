import type { Block, LineKind } from './format';

/*
 * "/" while a note is written: a list of the blocks a line can become, as in Notion. It is at the start of a line or
 * after a space, and what follows it filters the list. Pure; the list is drawn by ui/notes/slashMenu.ts.
 */

export interface SlashChoice {
	label: string;
	icon: string;
	/** How it is written by hand. */
	hint?: string;
	/** Other names it is found by, in English and Italian. */
	names: string;
}

export type SlashBlock = SlashChoice & { command: { line: LineKind } | { block: Block } };

export const SLASH_BLOCKS: readonly SlashBlock[] = [
	{ label: 'Text', icon: 'notes', names: 'paragraph plain testo paragrafo', command: { line: 'text' } },
	{ label: 'Heading 1', icon: 'heading', hint: '#', names: 'h1 title titolo 1', command: { line: 'h1' } },
	{ label: 'Heading 2', icon: 'heading', hint: '##', names: 'h2 title titolo 2', command: { line: 'h2' } },
	{ label: 'Heading 3', icon: 'heading', hint: '###', names: 'h3 title titolo 3', command: { line: 'h3' } },
	{ label: 'To-do list', icon: 'checkbox', hint: '- [ ]', names: 'todo checkbox checklist elenco lista', command: { line: 'todo' } },
	{ label: 'Bulleted list', icon: 'lists', hint: '-', names: 'ul points elenco puntato lista', command: { line: 'bullet' } },
	{ label: 'Numbered list', icon: 'numbers', hint: '1.', names: 'ol elenco numerato lista', command: { line: 'number' } },
	{ label: 'Lettered list', icon: 'letters', hint: 'a.', names: 'abc alphabet ol elenco lettere alfabetico lista', command: { line: 'letter' } },
	{ label: 'Formula', icon: 'formula', hint: '$$', names: 'math latex equation equazione matematica', command: { block: 'formula' } },
	{ label: 'Code block', icon: 'codeBlock', hint: '```', names: 'codice', command: { block: 'code' } },
	{ label: 'Table', icon: 'table', names: 'tabella', command: { block: 'table' } },
	{ label: 'Callout', icon: 'info', hint: '> [!NOTE]', names: 'note info box avviso riquadro', command: { block: 'callout' } },
	{ label: 'Quote', icon: 'quote', hint: '>', names: 'citazione', command: { line: 'quote' } },
	{ label: 'Line', icon: 'rule', hint: '---', names: 'divider rule separator linea divisore separatore', command: { block: 'rule' } }
];

const slashRe = /(?:^|\s)\/([\p{L}\p{N}-]*(?: [\p{L}\p{N}]+)?)$/u;

/** The "/" the cursor is after, for its line up to it ([before]): where it is, and what is written after it. */
export function slashAt(before: string): { start: number; query: string } | null {
	const m = slashRe.exec(before);
	return m ? { start: before.length - m[1].length - 1, query: m[1] } : null;
}

const plain = (s: string) => s.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase();
const joined = (s: string) => s.replace(/[\s-]+/g, '');

/** Those of [choices] that [query] can be the start of, or of a word of: by their label first, then by other names. */
export function slashChoices<T extends SlashChoice>(choices: readonly T[], query: string): T[] {
	const q = plain(query).trim();
	if (q === '') return [...choices];
	const starts = (words: string) => {
		const w = plain(words);
		return (' ' + w).includes(' ' + q) || joined(w).startsWith(joined(q));
	};
	const byLabel = choices.filter((c) => starts(c.label));
	return [...byLabel, ...choices.filter((c) => !byLabel.includes(c) && starts(c.names))];
}
