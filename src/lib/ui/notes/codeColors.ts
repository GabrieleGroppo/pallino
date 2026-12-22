import { TreeFragment, type Parser, type Tree } from '@lezer/common';
import { highlightTree, tagHighlighter, tags as t } from '@lezer/highlight';
import { parserOf } from './codeLanguages';

/*
 * A code block in the colours of its language: what each piece of it is (a keyword, a string…), as the classes app.css
 * gives a colour to in each theme. Only the colour changes, never the width or the height of the letters: the lines
 * stay where they are when a language comes.
 */

const look = tagHighlighter([
	{ tag: [t.keyword, t.operatorKeyword, t.modifier, t.self, t.processingInstruction, t.heading], class: 'code-keyword' },
	{ tag: [t.string, t.special(t.string), t.character, t.attributeValue, t.docString, t.quote, t.inserted], class: 'code-string' },
	{ tag: [t.number, t.bool, t.null, t.atom, t.unit, t.color, t.escape, t.regexp, t.url], class: 'code-number' },
	{ tag: [t.function(t.variableName), t.function(t.propertyName), t.macroName, t.labelName], class: 'code-function' },
	{ tag: [t.typeName, t.className, t.namespace, t.tagName, t.standard(t.variableName), t.standard(t.tagName)], class: 'code-type' },
	{ tag: [t.propertyName, t.attributeName, t.definition(t.propertyName)], class: 'code-property' },
	{ tag: [t.comment, t.lineComment, t.blockComment, t.docComment], class: 'code-comment' },
	{ tag: [t.meta, t.annotation], class: 'code-meta' },
	{ tag: [t.deleted], class: 'code-deleted' }
]);

/** Past this a block stays in one colour: reading it would hold the page. */
const MOST = 200_000;

interface Read {
	parser: Parser;
	source: string;
	tree: Tree;
}

/** The last blocks read, the latest at the end. */
const kept: Read[] = [];

/** The part of [kept] that reads as [source] does, but for one piece in the middle: a key was typed in it. */
function near(parser: Parser, source: string): { read: Read; from: number; toA: number; toB: number } | null {
	for (let i = kept.length - 1; i >= 0; i--) {
		const read = kept[i];
		if (read.parser !== parser) continue;
		const a = read.source;
		const most = Math.min(a.length, source.length);
		let from = 0;
		while (from < most && a.charCodeAt(from) === source.charCodeAt(from)) from++;
		let end = 0;
		while (end < most - from && a.charCodeAt(a.length - 1 - end) === source.charCodeAt(source.length - 1 - end)) end++;
		if (from + end > most * 0.8) return { read, from, toA: a.length - end, toB: source.length - end };
	}
	return null;
}

function treeOf(parser: Parser, source: string): Tree {
	const at = kept.findIndex((r) => r.parser === parser && r.source === source);
	if (at >= 0) {
		const [read] = kept.splice(at, 1);
		kept.push(read);
		return read.tree;
	}
	// what is around the change is taken from the tree of before
	const before = source.length > 500 ? near(parser, source) : null;
	const fragments = before
		? TreeFragment.applyChanges(TreeFragment.addTree(before.read.tree), [{ fromA: before.from, toA: before.toA, fromB: before.from, toB: before.toB }])
		: undefined;
	const tree = parser.parse(source, fragments);
	kept.push({ parser, source, tree });
	if (kept.length > 40) kept.shift();
	return tree;
}

/**
 * Tells [piece] the coloured pieces of [source], in the language its fence says ([info]), from [from] to [to]. Nothing
 * while the language is on its way (codeLanguages.ts, onLanguage), and when there is none.
 */
export function codeColors(source: string, info: string, piece: (from: number, to: number, cls: string) => void, from = 0, to = source.length): void {
	if (info === '' || source.length > MOST) return;
	const parser = parserOf(info);
	if (parser) highlightTree(treeOf(parser, source), look, piece, from, to);
}

/** Puts [source] in [at], in the colours of its language when it is known. */
export function buildCode(at: HTMLElement, source: string, info: string): void {
	const out: Node[] = [];
	let last = 0;
	codeColors(source, info, (from, to, cls) => {
		if (from > last) out.push(document.createTextNode(source.slice(last, from)));
		const span = document.createElement('span');
		span.className = cls;
		span.textContent = source.slice(from, to);
		out.push(span);
		last = to;
	});
	out.push(document.createTextNode(source.slice(last)));
	at.replaceChildren(...out);
}
