import { describe, expect, it } from 'vitest';
import { calloutMarks, calloutOf, calloutsOn } from './calloutOff';

const off = (text: string) => calloutMarks(text).reduceRight((t, { from, to }) => t.slice(0, from) + t.slice(to), text);

describe('a callout taken off', () => {
	it('leaves its words, and nothing of "[!NOTE]"', () => {
		expect(off('> [!NOTE]\n> one\n> two')).toBe('one\ntwo');
		expect(off('> [!TIP] A title\n> one')).toBe('A title\none');
		expect(off('> [!TIP]- Closed\n>one')).toBe('Closed\none');
		expect(off('>[!NOTE]+\n> - a\n>   - b\n> \n> > quote')).toBe('- a\n  - b\n\n> quote');
		expect(off('> [!NOTE]\n> ```java\n> \tint x;\n> ```')).toBe('```java\n\tint x;\n```');
		expect(off('>[!NOTE]\n>```\n>\tx\n>```')).toBe('```\n\tx\n```');
	});
	it('one with nothing in it leaves nothing', () => {
		expect(off('> [!NOTE]')).toBe('');
		expect(off('> [!NOTE]\n> ')).toBe('');
	});
});

describe('the callout a line is in', () => {
	const lines = ['a', '> [!NOTE] T', '> b', '> c', '> [!TIP]', '> d', '', '> quote', '> e'];
	const at = (n: number) => calloutOf((i) => lines[i], lines.length, n);
	it('is from its first line to the next callout, or to the first line that is not of it', () => {
		for (const n of [1, 2, 3]) expect(at(n)).toEqual({ from: 1, to: 3 });
		for (const n of [4, 5]) expect(at(n)).toEqual({ from: 4, to: 5 });
		for (const n of [0, 6, 7, 8]) expect(at(n)).toBeNull();
	});
	it('are all those a selection is on', () => {
		const on = (a: number, b: number) => calloutsOn((i) => lines[i], lines.length, a, b);
		expect(on(0, 8)).toEqual([{ from: 1, to: 3 }, { from: 4, to: 5 }]);
		expect(on(3, 4)).toEqual([{ from: 1, to: 3 }, { from: 4, to: 5 }]);
		expect(on(2, 2)).toEqual([{ from: 1, to: 3 }]);
		expect(on(6, 8)).toEqual([]);
	});
	it('takes a moment in a quote of many lines', () => {
		let read = 0;
		expect(calloutsOn(() => (read++, '> words'), 20000, 0, 19999)).toEqual([]);
		expect(read).toBeLessThan(80000);
	});
});
