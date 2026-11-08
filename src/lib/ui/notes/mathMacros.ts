/*
 * The commands the phone's formula library (huarangmeng/latex) knows and KaTeX doesn't, written with what KaTeX has,
 * drawn the way the phone draws them where it can: a note's formula should look alike on both. Any other unknown
 * command is drawn as its name (math.ts), never as an error.
 */

const text = (s: string) => `\\text{${s}}`;

/**
 * What takes arguments and draws nothing: they are read, in an invisible box of no width. A macro has to use each of
 * its arguments, up to the last one it takes.
 */
const hidden = (args: string) => `\\rlap{\\hphantom{${args}}}`;

/** siunitx's units and prefixes, as \si{\kilo\metre} writes them. */
const UNITS: Record<string, string> = {
	ampere: 'A',
	becquerel: 'Bq',
	candela: 'cd',
	coulomb: 'C',
	farad: 'F',
	gram: 'g',
	henry: 'H',
	hertz: 'Hz',
	joule: 'J',
	katal: 'kat',
	kelvin: 'K',
	kilogram: 'kg',
	liter: 'L',
	litre: 'L',
	lumen: 'lm',
	lux: 'lx',
	meter: 'm',
	metre: 'm',
	mole: 'mol',
	newton: 'N',
	ohm: '\\Omega',
	pascal: 'Pa',
	second: 's',
	siemens: 'S',
	sievert: 'Sv',
	tesla: 'T',
	volt: 'V',
	watt: 'W',
	weber: 'Wb',
	giga: 'G',
	mega: 'M',
	kilo: 'k',
	centi: 'c',
	milli: 'm',
	micro: '\\mu',
	nano: 'n'
};

export const MACROS: Record<string, string> = {
	// references: a label isn't drawn, a reference shows its key ("(eq:1)")
	'\\label': hidden('#1'),
	'\\ref': '\\text{#1}',
	'\\eqref': '\\text{(#1)}',
	// links: their words, underlined (math.ts keeps them from opening anything)
	'\\htmlClass': `${hidden('\\text{#1}')}#2`,
	'\\htmlId': `${hidden('\\text{#1}')}#2`,
	'\\htmlStyle': `${hidden('\\text{#1}')}#2`,
	'\\htmlData': `${hidden('\\text{#1}')}#2`,
	'\\includegraphics': text('\\textbackslash includegraphics'),
	// operators and integrals
	'\\idotsint': '\\int\\cdots\\int',
	'\\iiiint': '\\int\\!\\!\\!\\int\\!\\!\\!\\int\\!\\!\\!\\int',
	'\\sideset': '{}#1#3\\nolimits#2',
	'\\sgn': '\\operatorname{sgn}',
	'\\lcm': '\\operatorname{lcm}',
	'\\DeclareMathOperator': '\\gdef#1{\\operatorname{#2}}',
	// physics
	'\\abs': '\\left\\lvert #1 \\right\\rvert',
	'\\norm': '\\left\\lVert #1 \\right\\rVert',
	'\\eval': '\\left. #1 \\right\\rvert',
	'\\dv': '\\frac{\\mathrm{d} #1}{\\mathrm{d} #2}',
	'\\pdv': '\\frac{\\partial #1}{\\partial #2}',
	'\\comm': '\\left[ #1, #2 \\right]',
	'\\anticomm': '\\left\\{ #1, #2 \\right\\}',
	'\\va': '\\vec{#1}',
	'\\vb': '\\mathbf{#1}',
	// fonts and styles
	'\\symbf': '\\boldsymbol{#1}',
	'\\symit': '\\mathit{#1}',
	'\\symrm': '\\mathrm{#1}',
	'\\symsf': '\\mathsf{#1}',
	'\\scr': '\\mathscr',
	'\\mbox': '\\text{#1}',
	'\\textsc': '\\text{#1}',
	'\\textsl': '\\textit{#1}',
	'\\LRE': '\\text{#1}',
	'\\RLE': '\\text{#1}',
	'\\textarabic': '\\text{#1}',
	'\\texthebrew': '\\text{#1}',
	'\\section': '\\textbf{#1}',
	'\\subsection': '\\textbf{#1}',
	'\\subsubsection': '\\textbf{#1}',
	'\\paragraph': '\\textbf{#1}',
	'\\subparagraph': '\\textbf{#1}',
	'\\intertext': '\\text{#1}',
	'\\shortintertext': '\\text{#1}',
	'\\cramped': '#1',
	'\\crampeddisplaystyle': '\\displaystyle',
	'\\crampedtextstyle': '\\textstyle',
	'\\crampedscriptstyle': '\\scriptstyle',
	'\\crampedscriptscriptstyle': '\\scriptscriptstyle',
	'\\Aboxed': '\\boxed{#1}',
	'\\enclose': `${hidden('\\text{#1}')}\\boxed{#2}`,
	'\\circled': '\\textcircled{#1}',
	'\\ring': '\\mathring{#1}',
	'\\MoveEqLeft': '',
	'\\colorlet': hidden('\\text{#1#2}'),
	'\\definecolor': hidden('\\text{#1#2#3}'),
	'\\overparen': '\\overgroup{#1}',
	'\\underparen': '\\undergroup{#1}',
	// relations and arrows
	'\\nsubset': '\\not\\subset',
	'\\nsupset': '\\not\\supset',
	'\\twoheadrightarrowtail': '\\twoheadrightarrow',
	'\\rightarrowback': '\\leftarrow',
	// fractions and scripts
	'\\splitfrac': '\\genfrac{}{}{0pt}{}{#1}{#2}',
	'\\splitdfrac': '\\genfrac{}{}{0pt}{0}{#1}{#2}',
	'\\prescript': '{}^{#1}_{#2}#3',
	'\\squared': '^2',
	'\\cubed': '^3',
	// tables: what only sets the layout up draws nothing
	'\\cr': '\\\\',
	'\\multicolumn': `${hidden('#1#2')}#3`,
	'\\cline': hidden('#1'),
	'\\setlength': hidden('#1#2'),
	'\\arraycolsep': '',
	// siunitx
	'\\SI': '#1\\,\\mathrm{#2}',
	'\\si': '\\mathrm{#1}',
	'\\unit': '\\mathrm{#1}',
	'\\num': '#1',
	'\\numrange': '#1 \\text{ -- } #2',
	'\\qtyrange': '#1 \\text{ -- } #2\\,\\mathrm{#3}',
	'\\quantity': '#1\\,\\mathrm{#2}',
	'\\ang': '#1^\\circ',
	'\\degreeCelsius': '{}^\\circ\\mathrm{C}',
	'\\per': '/',
	'\\minus': '-',
	...Object.fromEntries(Object.entries(UNITS).map(([name, symbol]) => [`\\${name}`, symbol.startsWith('\\') ? symbol : `\\mathrm{${symbol}}`]))
};
