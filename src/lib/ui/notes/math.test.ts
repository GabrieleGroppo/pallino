import { describe, expect, it } from 'vitest';
import katex from 'katex';
import 'katex/contrib/mhchem';
import { drawTolerantly, formulaFits } from './math';
import { MACROS } from './mathMacros';

const toHtml = (latex: string, display = true) => drawTolerantly((l, o) => katex.renderToString(l, o), latex, display);
/** What the formula reads as, from its MathML: KaTeX's red marks an error. */
const drawnAsError = (html: string) => html.includes('#cc0000');

describe('formulas', () => {
	it('takes what a note writes', () => {
		expect(formulaFits('x^2')).toBe(true);
		expect(formulaFits('\\frac{1}{n}\\sum_{i=1}^n \\ell(f_\\theta(x_i), y_i)')).toBe(true);
	});

	it('leaves as written what would cost a deep recursion (NoteMath.kt)', () => {
		expect(formulaFits('x'.repeat(4001))).toBe(false);
		expect(formulaFits('{'.repeat(101))).toBe(false);
		expect(formulaFits('{'.repeat(100))).toBe(true);
		expect(formulaFits('\\sqrt'.repeat(501))).toBe(false);
		expect(formulaFits('\\sqrt'.repeat(500))).toBe(true);
	});

	it('draws what the phone draws, also what KaTeX alone refuses, never as an error', () => {
		for (const latex of [
			'\\frac{1}{',
			'x^',
			'x_',
			'\\frac',
			'\\sqrt',
			'a^{b',
			'\\left( x',
			'\\left( x \\right',
			'\\left x \\right)',
			'\\right)',
			'\\begin{pmatrix} a & b',
			'\\begin{cases} a',
			'\\end{pmatrix}',
			'\\begin{pmatrix} a \\end{bmatrix}',
			'\\begin{foo} x \\end{foo}',
			'x_1_2',
			'x^1^2',
			'a}',
			'a & b',
			'\\text{abc',
			'\\badcommand{x}',
			'\\newcommand{\\R}{\\mathbb{R}} f: \\R \\to \\R',
			'\\ce{H2O + CO2 -> H2CO3}',
			'\\pu{123 kJ/mol}',
			'\\href{https://example.org}{x}',
			'\\url{https://example.org/a%20b}',
			'E = mc^2 \\label{eq:1}',
			'\\eqref{eq:1}',
			'\\sideset{_a^b}{_c^d}\\sum',
			'\\iiint, \\idotsint',
			'\\overunderset{a}{b}{=}',
			'\\unicode{x263A}',
			'\\htmlClass{x}{y}'
		]) {
			const html = toHtml(latex);
			expect(html, latex).not.toBeNull();
			expect(drawnAsError(html!), latex).toBe(false);
		}
	});

	it('draws a command nobody knows as its name, with what follows it', () => {
		const html = toHtml('\\badcommand{x}')!;
		expect(html).toContain('badcommand');
		expect(html).toContain('<mi>x</mi>');
	});

	it('keeps in a line what only a display formula takes', () => {
		for (const latex of ['\\begin{align} x &= 1 \\\\ y &= 2 \\end{align}', 'E = mc^2 \\tag{1}', '\\begin{equation} x \\end{equation}', '\\begin{split} a &= b \\end{split}']) {
			const html = toHtml(latex, false);
			expect(html, latex).not.toBeNull();
			expect(html!, latex).not.toContain('katex-display');
		}
	});

	it('writes what only the phone knows with what KaTeX has', () => {
		for (const name of Object.keys(MACROS)) {
			const html = toHtml(`${name}{a}{b}{c}`);
			expect(html, name).not.toBeNull();
			// drawn by its definition, not as its name
			if (name !== '\\includegraphics') expect(html!, name).not.toContain('\\' + name.slice(1) + '<');
		}
		expect(toHtml('\\si{\\kilo\\metre\\per\\second}')).toContain('km');
	});
});
