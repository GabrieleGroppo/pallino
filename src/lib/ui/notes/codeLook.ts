import { StateEffect, type Extension, type Range, type Text } from '@codemirror/state';
import { Decoration, EditorView, ViewPlugin, type DecorationSet, type ViewUpdate } from '@codemirror/view';
import { syntaxTree } from '@codemirror/language';
import { codeColors } from './codeColors';
import { hasLanguage, onLanguage } from './codeLanguages';

/* The colours of the code in the note's editor (codeColors.ts): the blocks Live draws, and those written as Markdown. */

const marks = new Map<string, Decoration>();
const markOf = (cls: string) => {
	let d = marks.get(cls);
	if (!d) marks.set(cls, (d = Decoration.mark({ class: cls })));
	return d;
};

/** A language a block waited for is here: the lines of code are drawn again. */
export const languageCame = StateEffect.define<null>();

/** Draws the code again as its languages come. */
export const languages: Extension = ViewPlugin.fromClass(class {
	private readonly off: () => void;
	constructor(view: EditorView) {
		this.off = onLanguage(() => view.dispatch({ effects: languageCame.of(null) }));
	}
	destroy() {
		this.off();
	}
});

/**
 * The colours of the code in [parts] of the text, one after the other (a block's lines, each after its ">" in a
 * callout), between [from] and [to]: only what is in sight is drawn, however long the block.
 */
export function colourCode(out: Range<Decoration>[], doc: Text, parts: { from: number; to: number }[], join: '\n' | '', info: string, from: number, to: number): void {
	if (parts.length === 0 || !hasLanguage(info)) return;
	const source = parts.map((p) => doc.sliceString(p.from, p.to)).join(join);
	const starts: number[] = [];
	let at = 0;
	for (const p of parts) {
		starts.push(at);
		at += p.to - p.from + join.length;
	}
	// from a place of the note to one of the code
	const into = (pos: number) => {
		let k = 0;
		while (k + 1 < parts.length && parts[k + 1].from <= pos) k++;
		return starts[k] + Math.min(Math.max(pos - parts[k].from, 0), parts[k].to - parts[k].from);
	};
	let k = 0;
	codeColors(source, info, (a, b, cls) => {
		while (k + 1 < parts.length && starts[k + 1] <= a) k++;
		for (let i = k; i < parts.length && starts[i] < b; i++) {
			const x = Math.max(parts[i].from, parts[i].from + a - starts[i]);
			const y = Math.min(parts[i].to, parts[i].from + b - starts[i]);
			if (x < y) out.push(markOf(cls).range(x, y));
		}
	}, into(from), into(to));
}

class Written {
	decorations: DecorationSet;
	constructor(view: EditorView) {
		this.decorations = this.build(view);
	}
	update(u: ViewUpdate) {
		if (u.docChanged || u.viewportChanged || syntaxTree(u.startState) !== syntaxTree(u.state) || u.transactions.some((t) => t.effects.some((e) => e.is(languageCame)))) {
			this.decorations = this.build(u.view);
		}
	}
	build(view: EditorView): DecorationSet {
		const out: Range<Decoration>[] = [];
		const { doc } = view.state;
		for (const { from, to } of view.visibleRanges) {
			syntaxTree(view.state).iterate({
				from,
				to,
				enter(node) {
					if (node.name !== 'FencedCode') return;
					const info = node.node.getChild('CodeInfo');
					if (info) colourCode(out, doc, node.node.getChildren('CodeText'), '', doc.sliceString(info.from, info.to).split(/\s/, 1)[0], from, to);
					return false;
				}
			});
		}
		return Decoration.set(out, true);
	}
}

/** The code of a note written as Markdown, in the colours of its languages. */
export const codeInMarkdown: Extension = [languages, ViewPlugin.fromClass(Written, { decorations: (v) => v.decorations })];
