/* Port of logic/pool/Folded.kt. */

const ACCENTS = /\p{Mn}+/gu;
const NOT_WORD = /[^\p{L}\p{N}]+/u;
const LETTER = /[\p{L}\p{N}]/u;

/** [text] as it is looked for: no capitals, no accents. Letter for letter, so an index in it is one in [text]. */
export function folded(text: string): string {
	let out = '';
	for (let i = 0; i < text.length; i++) {
		const c = text[i];
		if (c < '\u0080') out += c.toLowerCase();
		else out += c.normalize('NFD').replace(ACCENTS, '').toLowerCase().charAt(0) || c;
	}
	return out;
}

/** The words of [text], [folded]. */
export function wordsOf(text: string): string[] {
	return folded(text)
		.split(NOT_WORD)
		.filter((w) => w !== '');
}

/** Where in [text] the first of its words starting with [word] (folded) is, as [start, end), or null. */
export function placeOf(word: string, text: string): [number, number] | null {
	const t = folded(text);
	for (let at = t.indexOf(word); at >= 0; at = t.indexOf(word, at + 1)) {
		if (at === 0 || !LETTER.test(t[at - 1])) return [at, at + word.length];
	}
	return null;
}
