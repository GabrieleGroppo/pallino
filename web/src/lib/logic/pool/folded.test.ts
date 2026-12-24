import { describe, expect, it } from 'vitest';
import { folded, placeOf, wordsOf } from './folded';

describe('text as it is looked for', () => {
	it('has no capitals and no accents, letter for letter', () => {
		expect(folded('Perché il TRAM È qui')).toBe('perche il tram e qui');
		for (const text of ['Città', 'ΟΔΟΣ', 'İstanbul', 'a\u0301e', '🙂 ok', 'ﬁne', 'Straße', '']) expect(folded(text)).toHaveLength(text.length);
		// a sigma is the same wherever it is in a word
		expect(folded('ΟΔΟΣ')).toBe(folded('οδοσ'));
	});

	it('is in words, and a word is found where one starts', () => {
		expect(wordsOf('Call Ms. Rossi – 2nd time')).toEqual(['call', 'ms', 'rossi', '2nd', 'time']);
		expect(placeOf('pre', 'Impresa: Prenota')).toEqual([9, 12]);
		expect(placeOf('zzz', 'Prenota')).toBeNull();
	});
});
