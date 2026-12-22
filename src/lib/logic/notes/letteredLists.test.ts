import { describe, expect, it } from 'vitest';
import { isLettered, letteredLines, letterOf, letterValue } from './letteredLists';
import { parseBlocks } from './markdownBlocks';
import { noteLists, numberOf, movedItem, linesOf } from './noteLists';
import { numberedItem, numberedList, renumbered } from './numberedLists';
import { lineKind, toggleLines } from './format';
import { itemsOver, nextItem, pictureInList } from './pictureIndent';
import { portableMarkdown } from '$lib/data/transfer/NoteFiles';

const found = (text: string) => {
	const lines = text.split('\n');
	const all = lines.map((_, i) => i).filter((i) => isLettered((n) => lines[n], i));
	expect([...letteredLines(lines)]).toEqual(all);
	return all;
};

describe('a list with letters', () => {
	it('counts past z as a sheet’s columns do', () => {
		expect([1, 2, 26, 27, 52, 53].map(letterOf)).toEqual(['a', 'b', 'z', 'aa', 'az', 'ba']);
		expect(['a', 'b', 'z', 'aa', 'az', 'ba'].map(letterValue)).toEqual([1, 2, 26, 27, 52, 53]);
	});

	it('starts from a, and goes on from it', () => {
		expect(found('a. one\nb. two\nc. three')).toEqual([0, 1, 2]);
		expect(found('a) one\nb) two\nc. other')).toEqual([0, 1]);
		expect(found('1. x\n   a. one\n      more\n   b. two\n2. y')).toEqual([1, 3]);
		expect(found('a. one\n\nb. two\nwords\nc. no')).toEqual([0, 2]);
		expect(found('a. one\n  - in\n  a. in\nb. two')).toEqual([0, 2, 3]);
	});

	it('is read the same line by line and whole', () => {
		// a small generator of its own: the same texts at each run
		let seed = 7;
		const pick = <T,>(of: readonly T[]) => of[(seed = (seed * 1103515245 + 12345) % 2147483648) % of.length];
		const starts = ['a. ', 'b. ', 'c) ', 'a) ', 'b) ', 'e. ', '- ', '1. ', '', 'so. ', 'z. ', 'aa. '];
		for (let k = 0; k < 3000; k++) found(Array.from({ length: 1 + (k % 9) }, () => (pick([0, 0, 0, 1]) ? '' : pick(['', '', '  ', '   ', '\t']) + pick(starts) + pick(['x', 'word', '']))).join('\n'));
	});

	it('is words when nothing says it is a list', () => {
		expect(found('e. g. this\nso. That was it\nb. alone\na.b\nA. Rossi')).toEqual([]);
		expect(found('a. one\nso. That was it')).toEqual([0]);
	});

	it('is drawn as a numbered one, with its letters', () => {
		expect(parseBlocks('1. x\n   a. one\n   b. two\ne. g.').map((b) => [b.kind, b.marker ?? '', b.text, b.level ?? 0])).toEqual([
			['Numbered', '1.', 'x', 0],
			['Numbered', 'a.', 'one', 1],
			['Numbered', 'b.', 'two', 1],
			['Paragraph', '', 'e. g.', 0]
		]);
		// in a code block it is code
		expect(parseBlocks('```\na. one\n```').map((b) => b.kind)).toEqual(['Code']);
	});

	it('takes its letters again from a', () => {
		const lines = ['a. one', 'c. two', 'x. new', '1. not of it'];
		const line = (i: number) => lines[i];
		expect(numberedItem('  b) x')).toMatchObject({ lead: '  ', number: 2, letters: true });
		expect(numberedList(line, 4, 1)).toEqual([0, 1, 2]);
		expect(renumbered(line, [0, 1, 2], 1).map((c) => c.insert)).toEqual(['b', 'c']);
	});

	it('is a list to move and manage', () => {
		const [list] = noteLists('a. one\nb. two\n   more\nc. three\nwords');
		expect(list.items.map(numberOf)).toEqual([1, 2, 3]);
		expect(linesOf({ items: movedItem(list.items, 0, true)! })).toEqual(['a. two', '   more', 'b. one', 'c. three']);
		expect(noteLists('e. g. this\nb. that')).toEqual([]);
		// letters after numbers at one level are another list
		expect(noteLists('1. x\na. y').map((l) => l.items.length)).toEqual([1, 1]);
	});

	it('is what the bar makes of the lines, and takes off', () => {
		const made = toggleLines('one\n- two\n\nthree', 0, 0, 'letter');
		expect(made.insert).toBe('a. one\nb. two\n\nc. three');
		expect(toggleLines('a. one\nb. two', 0, 0, 'letter', () => true).insert).toBe('one\ntwo');
		expect(toggleLines('a. one\nb. two', 0, 0, 'number', () => true).insert).toBe('1. one\n2. two');
		expect(toggleLines('e. g. this', 0, 0, 'bullet').insert).toBe('- e. g. this');
		expect(lineKind('> a. one', true, true)).toBe('letter');
		expect(lineKind('> a. one', true)).toBe('quote');
		expect(lineKind('e. g.')).toBe('text');
	});

	it('has pictures under its items', () => {
		const lines = ['a. one', 'b. two', ''];
		expect(itemsOver((i) => lines[i], 2)).toEqual([{ line: 1, width: 0, under: '   ' }]);
		expect(nextItem('  b) two')).toBe('  c) ');
		expect(pictureInList('b. two', '   ![](img/x.webp)', 'PIC', true)?.insert).toBe('\n   PIC\nc. ');
		expect(pictureInList('e. g. this', 'words', 'PIC')).toBeNull();
	});

	it('keeps each item on its line in other apps', () => {
		expect(portableMarkdown('Like so:\na. one\nb. two\n\nEnd\ne. g.')).toBe('Like so:  \na. one  \nb. two\n\nEnd\ne. g.');
		expect(portableMarkdown('> [!TIP] T\n> a. one\n> b. two\nwords')).toBe('> [!TIP] T  \n> a. one  \n> b. two\nwords');
	});
});
