import { describe, expect, it } from 'vitest';
import { mergeText, textChanges } from './mergeText';

const NOTE = '# Trip\n\nBook the hotel.\n\n- [ ] tickets\n- [ ] passport\n\nCall Anna.';

describe('mergeText', () => {
	it('takes the only side that changed', () => {
		expect(mergeText(NOTE, NOTE + ' Soon.', NOTE)).toBe(NOTE + ' Soon.');
		expect(mergeText(NOTE, NOTE, NOTE + ' Soon.')).toBe(NOTE + ' Soon.');
		expect(mergeText(NOTE, 'same', 'same')).toBe('same');
		expect(mergeText('', 'mine', '')).toBe('mine');
	});

	it('joins changes to different lines, also next to each other', () => {
		const mine = NOTE.replace('Book the hotel.', 'Book the hotel in Rome.');
		const theirs = NOTE.replace('- [ ] tickets', '- [x] tickets');
		const both = mine.replace('- [ ] tickets', '- [x] tickets');
		expect(mergeText(NOTE, mine, theirs)).toBe(both);
		expect(mergeText(NOTE, theirs, mine)).toBe(both);
		expect(mergeText('a\nb', 'A\nb', 'a\nB')).toBe('A\nB');
	});

	it('joins lines put in and taken out', () => {
		expect(mergeText('a\nb\nc\nd', 'a\nc\nd', 'a\nb\nc\nnew\nd')).toBe('a\nc\nnew\nd');
		expect(mergeText('a\nb', 'top\na\nb', 'a\nb\nend')).toBe('top\na\nb\nend');
	});

	it('joins two changes to the same line, word by word', () => {
		expect(mergeText('Call Anna on Monday', 'Call Anna and Marco on Monday', 'Call Anna on Tuesday')).toBe('Call Anna and Marco on Tuesday');
		expect(mergeText('- [ ] tickets', '- [ ] tickets for Rome', '- [x] tickets')).toBe('- [x] tickets for Rome');
		expect(mergeText('L’estate è finita 👩🏻‍💻', 'L’estate è finita 👩🏻‍💻 davvero', 'L’estate non è finita 👩🏻‍💻')).toBe('L’estate non è finita 👩🏻‍💻 davvero');
	});

	it('keeps both when both wrote in the same place, theirs first', () => {
		expect(mergeText('a', 'a\nmine', 'a\ntheirs')).toBe('a\ntheirs\nmine');
		expect(mergeText('', 'mine', 'theirs')).toBe('theirs\nmine');
		expect(mergeText('It is red', 'It is green', 'It is blue')).toBe('It is blue\nIt is green');
	});

	it('takes what one side went on writing once', () => {
		expect(mergeText('a', 'a\nhello', 'a\nhello\nworld')).toBe('a\nhello\nworld');
		expect(mergeText('', 'hello wor', 'hello')).toBe('hello wor');
		expect(mergeText('one', 'one two three', 'one two')).toBe('one two three');
	});

	it('keeps what is changed when the other took it out', () => {
		expect(mergeText('a\nb\nc', 'a\nc', 'a\nb, changed\nc')).toBe('a\nb, changed\nc');
		expect(mergeText('a\nb\nc', 'a\nb, changed\nc', 'a\nc')).toBe('a\nb, changed\nc');
		expect(mergeText('a\nb\nc', '', 'a\nb\nc, more')).toContain('c, more');
	});

	it('with random changes, loses no line put in by either side and repeats no other', () => {
		let seed = 7;
		const random = (n: number) => (seed = (seed * 48271) % 2147483647) % n;
		for (let round = 0; round < 4000; round++) {
			const base = Array.from({ length: random(12) }, (_, i) => `line ${i}`);
			const side = (name: string) => {
				const lines = [...base];
				for (let k = random(5); k > 0; k--) {
					const at = random(lines.length + 1);
					if (random(3) === 0 && at < lines.length) lines.splice(at, 1);
					else lines.splice(at, 0, `${name} ${round} ${k}`);
				}
				return lines;
			};
			const mine = side('mine');
			const theirs = side('theirs');
			const merged = mergeText(base.join('\n'), mine.join('\n'), theirs.join('\n')).split('\n');
			for (const l of [...mine, ...theirs]) if (!l.startsWith('line') && l !== '') expect(merged.filter((x) => x === l), `${round}: ${l}`).toHaveLength(1);
			for (const l of base) {
				const kept = merged.filter((x) => x === l).length;
				expect(kept, `${round}: ${l}`).toBeLessThanOrEqual(1);
				if (mine.includes(l) && theirs.includes(l)) expect(kept, `${round}: ${l}`).toBe(1);
			}
		}
	});

	it('is quick on a long note, whatever changed', () => {
		const base = Array.from({ length: 20_000 }, (_, i) => `line ${i} of a long note`);
		const mine = base.map((l, i) => (i % 50 === 0 ? l + ', mine' : l));
		const theirs = base.map((l, i) => (i % 50 === 25 ? l + ', theirs' : l));
		const from = performance.now();
		const merged = mergeText(base.join('\n'), mine.join('\n'), theirs.join('\n')).split('\n');
		expect(merged.filter((l) => l.endsWith('mine'))).toHaveLength(400);
		expect(merged.filter((l) => l.endsWith('theirs'))).toHaveLength(400);
		const other = Array.from({ length: 20_000 }, (_, i) => `another ${i}`).join('\n');
		mergeText(base.join('\n'), other, mine.join('\n'));
		expect(performance.now() - from).toBeLessThan(3000);
	});
});

describe('textChanges', () => {
	const applied = (text: string, changes: { from: number; to: number; insert: string }[]) =>
		[...changes].reverse().reduce((t, c) => t.slice(0, c.from) + c.insert + t.slice(c.to), text);

	it('changes only what differs, line by line', () => {
		expect(textChanges('a\nb\nc', 'a\nb\nc')).toEqual([]);
		expect(textChanges('one\ntwo\nthree', 'one!\ntwo\nthree?')).toEqual([
			{ from: 3, to: 3, insert: '!' },
			{ from: 13, to: 13, insert: '?' }
		]);
	});

	it('makes one text into the other, in changes one after the other', () => {
		let seed = 11;
		const random = (n: number) => (seed = (seed * 48271) % 2147483647) % n;
		const text = () => Array.from({ length: random(7) }, () => ['', 'a', 'b', 'ab', 'abc'][random(5)]).join('\n');
		for (let i = 0; i < 20_000; i++) {
			const a = text();
			const b = text();
			const changes = textChanges(a, b);
			expect(applied(a, changes), JSON.stringify([a, b])).toBe(b);
			for (let k = 1; k < changes.length; k++) expect(changes[k].from, JSON.stringify([a, b])).toBeGreaterThanOrEqual(changes[k - 1].to);
		}
	});
});
