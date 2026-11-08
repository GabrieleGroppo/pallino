/*
 * Formulas drawn as the phone draws them, with KaTeX and its fonts (ui/notes/NoteMath.kt). KaTeX loads the first time a
 * note shows a formula; until then, and when one can't be drawn, a formula shows as it is written. KaTeX builds DOM
 * nodes (never HTML from the text), and what could reach outside the note (\href, \url, \includegraphics…) is off.
 */
import type { KatexOptions } from 'katex';

type Render = (latex: string, element: HTMLElement, options: KatexOptions) => void;

let render: Render | null = null;
let loading: Promise<Render> | null = null;

/** More than any formula worth writing (NoteMath.kt): KaTeX reads a formula by recursion. */
const MAX_FORMULA_LENGTH = 4000;
const MAX_FORMULA_DEPTH = 100;
const MAX_FORMULA_COMMANDS = 500;

/**
 * Whether KaTeX can take [latex]: a note with thousands of "{" would otherwise cost a deep recursion each time it
 * shows. Commands count as a whole because "\sqrt\sqrt\sqrt" nests without any brace.
 */
export function formulaFits(latex: string): boolean {
	if (latex.length > MAX_FORMULA_LENGTH) return false;
	let depth = 0;
	let commands = 0;
	for (const c of latex) {
		if (c === '{' && ++depth > MAX_FORMULA_DEPTH) return false;
		else if (c === '}') depth--;
		else if (c === '\\' && ++commands > MAX_FORMULA_COMMANDS) return false;
	}
	return true;
}

const OPTIONS: KatexOptions = {
	throwOnError: true,
	trust: false,
	strict: 'ignore',
	// \rule and the sizes can't make a formula larger than a page
	maxSize: 40,
	maxExpand: 500,
	output: 'htmlAndMathml'
};

function load(): Promise<Render> {
	loading ??= import('./katex').then(
		(m) => (render = (latex, element, options) => m.default.render(latex, element, options)),
		(e) => {
			// offline before the chunk was cached: try again next time
			loading = null;
			throw e;
		}
	);
	return loading;
}

function drawn(r: Render, latex: string, display: boolean): HTMLElement | null {
	const out = document.createElement('span');
	try {
		r(latex, out, { ...OPTIONS, displayMode: display });
	} catch {
		// not LaTeX KaTeX knows: it stays as it is written
		return null;
	}
	return out;
}

/**
 * [latex] drawn, given to [place] now (KaTeX already loaded) or once it has loaded; in a line, or on lines of its own
 * ([display]). Nothing is given when it can't be drawn.
 */
export function drawFormula(latex: string, display: boolean, place: (formula: HTMLElement) => void): void {
	if (!formulaFits(latex)) return;
	if (render) {
		const out = drawn(render, latex, display);
		if (out) place(out);
		return;
	}
	load().then(
		(r) => {
			const out = drawn(r, latex, display);
			if (out) place(out);
		},
		() => {}
	);
}

/**
 * A Svelte action for a formula on lines of its own: [node] holds it as written (its children), and gets the drawn
 * formula next to them, with the class "drawn" to hide them.
 */
export function formula(node: HTMLElement, latex: string) {
	let shown = 0;
	const show = (l: string) => {
		const n = ++shown;
		node.classList.remove('drawn');
		node.querySelector(':scope > .drawn-formula')?.remove();
		drawFormula(l, true, (f) => {
			if (n !== shown) return;
			f.classList.add('drawn-formula');
			node.append(f);
			node.classList.add('drawn');
		});
	};
	show(latex);
	return {
		update: show,
		destroy: () => void shown++
	};
}
