import { describe, expect, it } from 'vitest';
import { sameNote, tidiedNote } from './tidyMarkdown';

const answer = (markdown: string) => JSON.stringify({ version: 1, markdown });

// a note of one's own, its words on lines of their own under the items
const MESSY = `Algoritmo $O\\log n$
1. Si inizializza un intervallo $[L, R]$ uguale a $[1, n]$

  - **(a)** $P < S'$ con $S'$ prefisso di $S[p]$-suffisso  
     si ripete **2)** ponendo $[L, R] = [L, p - 1]$
    - **(c)** $P$ è prefisso di $S[p]$-suffisso  
       $\\Rightarrow P$ occorre in posizione $S[p]$`;
const TIDY = `Algoritmo $O\\log n$

1. Si inizializza un intervallo $[L, R]$ uguale a $[1, n]$
  - **(a)** $P < S'$ con $S'$ prefisso di $S[p]$-suffisso si ripete **2)** ponendo $[L, R] = [L, p - 1]$
  - **(c)** $P$ è prefisso di $S[p]$-suffisso $\\Rightarrow P$ occorre in posizione $S[p]$`;

describe('Tidy Markdown', () => {
	it('takes a note laid out another way', () => {
		expect(tidiedNote(answer(TIDY), MESSY)).toBe(TIDY);
		expect(sameNote('#Title\n* one\n• two\n-[X] done\n1) a', '# Title\n\n- one\n- two\n- [x] done\n\n1. a')).toBe(true);
		expect(sameNote('a **b', 'a **b**')).toBe(true);
		expect(tidiedNote(answer('a\n\n'), 'a')).toBe('a');
	});

	it('refuses other words, formulas, code, links and order', () => {
		for (const [from, to] of [
			['teh cat', 'the cat'],
			['one two', 'one'],
			['one', 'one two'],
			['- a\n- b', '- b\n- a'],
			['in 2026', 'in 2027'],
			['$a < b$', '$a > b$'],
			['$a - b$', '$a b$'],
			['$x_1$', '$x1$'],
			['```py\nif a:\n  b\n```', '```py\nif a:\nb\n```'],
			['[a](https://x.y/z)', '[a](https://x.y/w)'],
			['![](img/ab.webp)\nw', 'w'],
			['a (b)?', 'a b']
		]) expect(sameNote(from, to), `${from} → ${to}`).toBe(false);
	});

	it('refuses what is no answer', () => {
		for (const s of ['', 'a', '{}', '{"version":2,"markdown":"a"}', '{"version":1,"markdown":3}', 'null']) expect(tidiedNote(s, 'a')).toBeNull();
	});
});
