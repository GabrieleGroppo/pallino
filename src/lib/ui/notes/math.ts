/*
 * Formulas drawn as the phone draws them, with KaTeX and its fonts (ui/notes/NoteMath.kt). KaTeX loads the first time a
 * note shows a formula; until then a formula shows as it is written.
 *
 * The phone's library reads a formula however it is written: it closes what is left open, and draws a command it
 * doesn't know as its name. KaTeX refuses a formula at the first mistake, so here a refused formula is mended the way
 * the phone reads it and drawn again ([mend]): a formula is never shown as an error. The commands only the phone knows
 * are in mathMacros.ts, chemistry (\ce, \pu) comes from KaTeX's mhchem.
 *
 * KaTeX builds DOM nodes, never HTML from the text; the only command allowed to reach outside the note is \href (and
 * \url), and [drawn] turns its link into words that open nothing, as on the phone.
 */
import type { KatexOptions, ParseError } from 'katex';
import { MACROS } from './mathMacros';

/** KaTeX's render into an element, or renderToString: what [drawTolerantly] calls, with the options it chooses. */
export type Render<T> = (latex: string, options: KatexOptions) => T;

let render: Render<HTMLElement> | null = null;
let loading: Promise<Render<HTMLElement>> | null = null;

/** More than any formula worth writing (NoteMath.kt): KaTeX reads a formula by recursion. */
const MAX_FORMULA_LENGTH = 4000;
const MAX_FORMULA_DEPTH = 100;
const MAX_FORMULA_COMMANDS = 500;

/** How many times a refused formula is mended before it stays as written. */
const MAX_MENDS = 24;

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

export const OPTIONS: KatexOptions = {
	throwOnError: true,
	// \href and \url only: their links become words in [drawn]; \includegraphics, \htmlClass… are mathMacros.ts's
	trust: (context) => context.command === '\\href' || context.command === '\\url',
	strict: 'ignore',
	// \rule and the sizes can't make a formula larger than a page
	maxSize: 40,
	maxExpand: 500,
	output: 'htmlAndMathml'
};

/** The environments only a display formula takes, and what holds the same in a line of text. */
const IN_A_LINE: Record<string, string> = {
	align: 'aligned',
	'align*': 'aligned',
	flalign: 'aligned',
	'flalign*': 'aligned',
	split: 'aligned',
	alignat: 'alignedat',
	'alignat*': 'alignedat',
	gather: 'gathered',
	'gather*': 'gathered',
	equation: 'gathered',
	'equation*': 'gathered',
	multline: 'gathered',
	'multline*': 'gathered',
	eqnarray: 'aligned',
	'eqnarray*': 'aligned'
};

/** "{" and "}" not written as "\{" and "\}": how many are still open at the end. */
function openBraces(latex: string): number {
	let open = 0;
	for (let i = 0; i < latex.length; i++) {
		if (latex[i] === '\\') i++;
		else if (latex[i] === '{') open++;
		else if (latex[i] === '}' && open > 0) open--;
	}
	return open;
}

/** The environment still open at the end of [latex], or null. */
function openEnvironment(latex: string): string | null {
	const open: string[] = [];
	for (const m of latex.matchAll(/\\(begin|end)\s*\{([^{}]*)\}/g)) {
		if (m[1] === 'begin') open.push(m[2]);
		else if (open[open.length - 1] === m[2]) open.pop();
	}
	return open.pop() ?? null;
}

const insert = (s: string, at: number, what: string) => s.slice(0, at) + what + s.slice(at);

/**
 * [latex] mended where KaTeX refused it ([error]), as the phone's library reads it: what is left open is closed, a
 * script or an argument that is missing is empty, what is left over goes, a command nobody knows is drawn as its name
 * (added to [macros]). Null when this refusal has no mending.
 */
export function mend(latex: string, error: unknown, display: boolean, macros: Record<string, string>): string | null {
	const e = error as Partial<ParseError>;
	const message = e.rawMessage ?? String((error as Error)?.message ?? error);
	const at = Math.min(e.position ?? latex.length, latex.length);
	const end = Math.min(at + (e.length ?? 0), latex.length);
	let m: RegExpMatchArray | null;

	if ((m = message.match(/^Undefined control sequence: \\([A-Za-z@]+)$/))) {
		const name = '\\' + m[1];
		if (name in macros) return null;
		// as the phone draws it: its name, in the formula's colour (the phone's library uses red; here nothing is an error)
		macros[name] = `\\text{\\textbackslash ${m[1]}}`;
		return latex;
	}
	if ((m = message.match(/attempting to redefine (\\\S+); use \\renewcommand/))) {
		const i = latex.indexOf('\\newcommand');
		return i < 0 ? null : latex.slice(0, i) + '\\renewcommand' + latex.slice(i + '\\newcommand'.length);
	}
	if (!display && (m = message.match(/^\{([^}]+)\} can be used only in display mode/))) {
		const name = m[1];
		const inLine = IN_A_LINE[name];
		if (!inLine) return null;
		return latex.replace(/\\(begin|end)\s*\{([^{}]*)\}/g, (all, which, env) => (env === name ? `\\${which}{${inLine}}` : all));
	}
	if (!display && /\\tag works only in display/.test(message)) {
		return latex.replace(/\\tag(\*?)\s*\{([^{}]*)\}/g, (_, star, label) => (star ? `\\qquad\\text{${label}}` : `\\qquad(\\text{${label}})`));
	}
	if (/^Unexpected end of input in a macro argument|^Expected '\}', got 'EOF'/.test(message)) {
		const open = openBraces(latex);
		return latex + (open > 0 ? '}'.repeat(open) : '{}');
	}
	if ((m = message.match(/^Expected group (?:after '[\^_]'|as argument to '(\\\w+)')/))) {
		const delimiter = m[1] === '\\left' || m[1] === '\\right' || m[1] === '\\middle';
		return insert(latex, end, delimiter ? '.' : '{}');
	}
	if ((m = message.match(/^Invalid delimiter .* after '\\(left|right|middle)'/))) return insert(latex, at, '.');
	if (/^Expected '\\right', got 'EOF'/.test(message)) return latex + ' \\right.';
	if (/^Expected & or \\\\ or \\cr or \\end/.test(message)) {
		const env = openEnvironment(latex);
		return env == null ? null : `${latex} \\end{${env}}`;
	}
	if (/^Double (subscript|superscript)/.test(message)) return insert(latex, at, '{}');
	// "\limits" after something that isn't an operator: it goes
	if (/^Limit controls must follow a math operator/.test(message) && end > at) return latex.slice(0, at) + latex.slice(end);
	if ((m = message.match(/^Mismatch: \\begin\{([^}]*)\} matched by \\end\{([^}]*)\}/))) {
		const i = latex.indexOf(`\\end{${m[2]}}`, Math.max(0, at - 5));
		return i < 0 ? null : latex.slice(0, i) + `\\end{${m[1]}}` + latex.slice(i + `\\end{${m[2]}}`.length);
	}
	if ((m = message.match(/^No such environment: (.+)$/))) {
		const env = m[1];
		return latex.replace(/\\(begin|end)\s*\{([^{}]*)\}/g, (all, which, name) => (name === env ? (which === 'begin' ? '{' : '}') : all));
	}
	if (/^Expected 'EOF', got /.test(message)) {
		// what is left over: a "}", a "&" outside a table, a "\right" or "\end{…}" without its start
		const rest = latex.slice(at);
		const endEnv = rest.match(/^\\end\s*\{[^{}]*\}/);
		return latex.slice(0, at) + latex.slice(endEnv ? at + endEnv[0].length : Math.max(end, at + 1));
	}
	return null;
}

/**
 * [latex] drawn by [render], mended until KaTeX takes it ([mend]); null when it can't be, and it stays as written.
 */
export function drawTolerantly<T>(r: Render<T>, latex: string, display: boolean): T | null {
	let text = latex;
	const unknown: Record<string, string> = {};
	for (let i = 0; i <= MAX_MENDS; i++) {
		const before = Object.keys(unknown).length;
		try {
			// a fresh copy each time: \gdef and \newcommand write into it
			return r(text, { ...OPTIONS, displayMode: display, macros: { ...MACROS, ...unknown } });
		} catch (e) {
			const next = mend(text, e, display, unknown);
			if (next == null || (next === text && Object.keys(unknown).length === before)) return null;
			text = next;
		}
	}
	return null;
}

function load(): Promise<Render<HTMLElement>> {
	loading ??= import('./katex').then(
		(m) =>
			(render = (latex, options) => {
				const out = document.createElement('span');
				m.default.render(latex, out, options);
				return out;
			}),
		(e) => {
			// offline before the chunk was cached: try again next time
			loading = null;
			throw e;
		}
	);
	return loading;
}

/** KaTeX loaded: after it, [drawFormula] draws at once (a note printed whole needs its formulas there). */
export function formulasReady(): Promise<void> {
	return render ? Promise.resolve() : load().then(() => undefined);
}

/** A formula as it is shown: a link in it is words that open nothing, as on the phone; one with nothing to see is null. */
function drawn(r: Render<HTMLElement>, latex: string, display: boolean): HTMLElement | null {
	let out: HTMLElement | null;
	try {
		out = drawTolerantly(r, latex, display);
	} catch {
		out = null;
	}
	if (!out) return null;
	for (const a of out.querySelectorAll('a')) {
		const words = document.createElement('span');
		words.className = 'formula-link';
		words.append(...a.childNodes);
		a.replaceWith(words);
	}
	for (const el of out.querySelectorAll('[href]')) el.removeAttribute('href');
	const html = out.querySelector('.katex-html');
	if (html && !html.textContent?.trim() && !html.querySelector('svg, .rule')) return null;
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
