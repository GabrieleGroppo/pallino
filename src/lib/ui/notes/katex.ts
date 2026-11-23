/*
 * KaTeX with its stylesheet and fonts, and mhchem for chemistry (\ce, \pu, which the phone's library reads too):
 * imported only by math.ts, when a note first shows a formula, so it is a chunk of its own and the first visit doesn't
 * load it. vite.config.ts keeps only the woff2 fonts of the stylesheet.
 */
import katex from 'katex';
import 'katex/contrib/mhchem';
import 'katex/dist/katex.min.css';

export default katex;
