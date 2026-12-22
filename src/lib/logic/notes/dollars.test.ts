import { describe, expect, it } from 'vitest';
import { dollarTyped, emptyDollars, priceDollar } from './dollars';

/** The line with "|" where the cursor is. */
const typed = (s: string) => dollarTyped(s.replace('|', ''), s.indexOf('|'));
const empty = (s: string) => emptyDollars(s.replace('|', ''), s.indexOf('|'));

describe('"$" while a note is written', () => {
	it('closes itself where a formula can start', () => {
		for (const s of ['|', 'so |', 'so | is', '(|)', '- |', '$a$ and |', 'costs $5 and |', 'an open ` and |']) expect(typed(s), s).toBe('pair');
	});

	it('is one character by a word, after a backslash, in code, and closing by hand', () => {
		for (const s of ['US|', '|word', '\\|', '`a |`', '`a |b`', '$x|', '$$x|', '$$|']) expect(typed(s), s).toBeNull();
	});

	it('goes over the one that closes the formula', () => {
		for (const s of ['$x|$', '$$x|$$', '$$x$|$', '$\\alpha |$ is', '$$|$$']) expect(typed(s), s).toBe('over');
	});

	it('twice is a block on a line of its own, a bigger pair among words', () => {
		expect(typed('$|$')).toBe('block');
		expect(typed('  $|$')).toBe('block');
		expect(typed('so $|$')).toBe('pair');
		expect(typed('- $|$')).toBe('pair');
	});

	it('is taken away with its pair while there is nothing in it', () => {
		for (const s of ['$|$', 'a $|$ b', '$$|$$']) expect(empty(s), s).toBe(true);
		for (const s of ['$x|$', '$x$|', '$x$|$y$', '|$', '\\$|$', '$$|$']) expect(empty(s), s).toBe(false);
	});
});

/** [text] typed a character at a time on a line, the pairs put as the editor puts them; the block's "$$|$$" on one line. */
function type(text: string): string {
	let line = '';
	let at = 0;
	const put = (s: string, over = 0) => {
		line = line.slice(0, at) + s + line.slice(at + over);
	};
	for (const c of text) {
		const does = c === '$' ? dollarTyped(line, at) : null;
		if (does === 'pair' || does === 'block') put('$$');
		else if (c === ' ' && priceDollar(line, at)) put(' ', 1);
		else if (does !== 'over') put(c);
		at++;
	}
	expect(line.slice(0, at)).toBe(text);
	return line;
}

describe('what is typed', () => {
	it('stays as it is typed, whole formulas and amounts with nothing more', () => {
		for (const s of [
			'so $x$ is', '$x$', '$x$ and $y$', '$x$, $y$; ($z$).', '$$x$$', 'so $$x + y$$ is', '$\\frac{a}{b}$ is', '$2 + 3$', '$2x$ is', '$2$ is',
			'costs $5 and more', 'from $5 to $10 or so', '$5, $6 and $7 all', 'it is $1,000.50. Then', '`a $x` b', 'US$ 5', '\\$5 is', '$a$$b$', '$\\$5$ is'
		]) expect(type(s), s).toBe(s);
	});

	it('is there whatever it is: all the texts of seven characters', () => {
		const chars = ['a', '5', ' ', '$', '\\', '`'];
		for (let n = 0; n < chars.length ** 7; n++) {
			let s = '';
			for (let k = n, i = 0; i < 7; i++, k = Math.floor(k / chars.length)) s += chars[k % chars.length];
			let line = '';
			let at = 0;
			for (const c of s) {
				const does = c === '$' ? dollarTyped(line, at) : null;
				const over = does === 'over' || (c === ' ' && priceDollar(line, at)) ? 1 : 0;
				line = line.slice(0, at) + (does === 'pair' || does === 'block' ? '$$' : c) + line.slice(at + over);
				at++;
			}
			// what was typed is before the cursor; after it, at most the marks that close it
			if (!line.startsWith(s) || !/^\${0,2}$/.test(line.slice(s.length))) expect.fail(`${JSON.stringify(s)} became ${JSON.stringify(line)}`);
		}
	});
});
