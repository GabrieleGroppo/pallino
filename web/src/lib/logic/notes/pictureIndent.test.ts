import { describe, expect, it } from 'vitest';
import { captionPicture, imageLine } from './noteImages';
import { parseBlocks } from './markdownBlocks';
import { noteLists, linesOf } from './noteLists';
import { itemsOver, nextItem, pictureInList, pictureStep } from './pictureIndent';

const PIC = imageLine(`${'a'.repeat(64)}.webp`);
const step = (text: string, more: boolean) => {
	const lines = text.split('\n');
	return pictureStep((i) => lines[i], lines.length - 1, more);
};

describe('a picture under an item', () => {
	it('goes in to the words of the items over it, one at a time, and back', () => {
		expect(step(`- a\n  - b\n${PIC}`, true)).toBe('  ');
		expect(step(`- a\n  - b\n  ${PIC}`, true)).toBe('    ');
		expect(step(`- a\n  - b\n    ${PIC}`, true)).toBeNull();
		expect(step(`- a\n  - b\n    ${PIC}`, false)).toBe('  ');
		expect(step(`- a\n  ${PIC}`, false)).toBe('');
		expect(step(`10. a\n${PIC}`, true)).toBe('    ');
		expect(step(`- [ ] a\n\n${PIC}`, true)).toBe('  ');
	});

	it('under a line that is no item is one step in, and no more', () => {
		expect(step(`Words\n${PIC}`, true)).toBe('  ');
		expect(step(`Words\n  ${PIC}`, true)).toBeNull();
		expect(step(`Words\n  ${PIC}`, false)).toBe('');
		expect(step(PIC, false)).toBeNull();
	});

	it('finds the items that are open', () => {
		const lines = ['- old', 'words', '- a', '  - b', '    - c', '  - d', PIC];
		expect(itemsOver((i) => lines[i], 6).map((x) => x.line)).toEqual([2, 5]);
	});

	it('is read with its level, the list going on after it', () => {
		const levels = (text: string) => parseBlocks(text).map((b) => [b.kind, b.level ?? 0]);
		expect(levels(`- a\n  - b\n    ${PIC}\n  - c\n  ${PIC}\n${PIC}`)).toEqual([['Bullet', 0], ['Bullet', 1], ['Image', 2], ['Bullet', 1], ['Image', 1], ['Image', 0]]);
		expect(levels(`Words\n\n    ${PIC}`)).toEqual([['Paragraph', 0], ['Image', 1]]);
	});

	it('moves with its item in the list', () => {
		const text = `- a\n  - b\n  ${PIC}\n- c`;
		const lists = noteLists(text);
		expect(lists).toHaveLength(1);
		expect(linesOf(lists[0]).join('\n')).toBe(text);
	});
});

describe('a picture added in a list', () => {
	const at = (line: string, before: string | null = null) => {
		const e = pictureInList(line, before, PIC);
		if (!e) return null;
		const next = line.slice(0, e.from) + e.insert + line.slice(e.to);
		return `${next.slice(0, e.start)}|${next.slice(e.start)}`;
	};
	it('goes under its item, writing going on in the next', () => {
		expect(at('- milk')).toBe(`- milk\n  ${PIC}\n- |`);
		expect(at('  - [x] milk')).toBe(`  - [x] milk\n    ${PIC}\n  - [ ] |`);
		expect(at('9. milk')).toBe(`9. milk\n   ${PIC}\n10. |`);
	});
	it('in the empty item after another goes under that one', () => {
		expect(at('- ', '- milk')).toBe(`  ${PIC}\n- |`);
		expect(at('- ', `  ${PIC}`)).toBe(`  ${PIC}\n- |`);
	});
	it('out of a list has a line of its own', () => {
		expect(at('words')).toBeNull();
		expect(at('')).toBeNull();
		expect(at('- ', 'words')).toBeNull();
		expect(nextItem('words')).toBe('');
	});
});

it('a caption is written in the picture’s own brackets', () => {
	expect(captionPicture(`  ${PIC} <!-- pallino: width=50% -->`, 'The [old] bridge')).toBe(`  ${PIC.replace('![]', '![The \\[old\\] bridge]')} <!-- pallino: width=50% -->`);
	expect(captionPicture(PIC.replace('![]', '![before]'), 'two\nlines')).toBe(PIC.replace('![]', '![two lines]'));
	expect(captionPicture(PIC.replace('![]', '![before]'), '')).toBe(PIC);
	expect(captionPicture('words', 'x')).toBe('words');
});
