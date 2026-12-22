import { describe, expect, it } from 'vitest';
import { tableOf } from './liveMarkdown';
import { cellWords, changeTable, pastedCells, placeAt, placeInCell, placeInLine, placeInTable, withCell } from './tableEdit';
import { tableRow } from './markdownBlocks';

const T = '| City | Days |\n| :-- | --: |\n| Rome | 3 |\n| Milan | 1 |';
const rows = (source: string) => {
	const t = tableOf(source);
	return t && [t.header, ...t.rows];
};

describe('a cell of a table', () => {
	it('changes alone, its row laid out as it was', () => {
		expect(withCell('|  Rome   | 3 |', 0, 'Rome and Naples', 2)).toBe('|  Rome and Naples   | 3 |');
		expect(withCell('|  |  |', 1, 'x', 2)).toBe('|  | x |');
		expect(withCell('| a | b |', 0, '', 2)).toBe('|  | b |');
		expect(withCell('||b|', 0, 'a', 2)).toBe('| a |b|');
		expect(withCell('| a | b |', 0, ' two\nlines ', 2)).toBe('| two lines | b |');
	});

	it('is there even when its row was short, or without its outer "|"', () => {
		expect(withCell('| a |', 2, 'c', 3)).toBe('| a |  | c |');
		expect(withCell('a | b', 0, '', 2)).toBe('|  | b |');
		// a cell past the header's isn't drawn, and stays
		expect(withCell('| a | b | more |', 0, 'x', 2)).toBe('| x | b | more |');
	});

	it('takes a "|", and a "`" or a "$" on its way to be closed, without breaking its row', () => {
		expect(withCell('| a | b |', 0, 'x|y', 2)).toBe('| x\\|y | b |');
		expect(withCell('| a | b |', 0, '`x|y`', 2)).toBe('| `x|y` | b |');
		const half = withCell('| a | b |', 0, 'the `co', 2);
		expect(half).toBe('| the \\`co | b |');
		expect(cellWords(half, 0)).toBe('the `co');
		expect(withCell(half, 0, 'the `code`', 2)).toBe('| the `code` | b |');
		expect(cellWords(withCell('| a | y$ |', 0, '$x', 2), 0)).toBe('$x');
	});

	it('knows where its characters are in the text, and back', () => {
		const line = '| a\\|b | the \\`co |  |';
		expect([0, 1, 2, 3].map((i) => placeInLine(line, 0, i))).toEqual([2, 3, 5, 6]);
		for (const c of [0, 1, 2]) {
			for (let i = 0; i <= cellWords(line, c).length; i++) expect(placeInCell(line, placeInLine(line, c, i), 3)).toEqual({ c, at: i });
		}
		expect(placeInCell(line, 0, 3)).toEqual({ c: 0, at: 0 });
		expect(placeInCell(line, line.length, 3)).toEqual({ c: 2, at: 0 });
	});

	it('knows where it is in the whole table, and back', () => {
		for (let r = 0; r < 3; r++) {
			for (const c of [0, 1]) expect(placeAt(T, placeInTable(T, { r, c, at: 1 }))).toEqual({ r, c, at: 1 });
		}
		expect(placeAt(T, 0)).toEqual({ r: 0, c: 0, at: 0 });
		expect(placeAt(T, T.length)).toEqual({ r: 2, c: 1, at: 1 });
		expect(placeAt(T, T.indexOf(':--'))).toBeNull();
	});

	it('whatever is written in it, one key after the other, the row keeps its cells and the words are those', () => {
		let seed = 3;
		const random = (n: number) => (seed = (seed * 48271) % 2147483647) % n;
		const KEYS = ['a', 'b', ' ', '|', '`', '$', '\\', '*', '_', '5', '==', '[', '](x)', '"', 'è', '🙂'];
		for (let round = 0; round < 150; round++) {
			let line = '|  |  |  |';
			const want = ['', '', ''];
			for (let k = 0; k < 24; k++) {
				const c = random(3);
				want[c] = (want[c] + KEYS[random(KEYS.length)]).trimStart();
				const others = [0, 1, 2].map((i) => cellWords(line, i));
				line = withCell(line, c, want[c], 3);
				const where = `${round}: ${JSON.stringify(want)} in ${line}`;
				expect(tableRow(line), where).toHaveLength(3);
				// the others read as they did; this one as it is written, or with its "\" when nothing else can be
				for (const i of [0, 1, 2]) expect(cellWords(line, i).replace(/\\([`$])/g, '$1'), where).toBe((i === c ? want[c].trim() : others[i]).replace(/\\([`$])/g, '$1'));
				for (const i of [0, 1, 2]) expect(placeInCell(line, placeInLine(line, i, cellWords(line, i).length), 3), where).toEqual({ c: i, at: cellWords(line, i).length });
				if (random(6) === 0) want[c] = '';
			}
		}
	});
});

describe('the rows and columns of a table', () => {
	it('come, go and move, the lines that stay as they were written', () => {
		expect(changeTable(T, { do: 'addRow', at: 3 })).toBe(T + '\n|  |  |');
		expect(changeTable(T, { do: 'addRow', at: 1 })).toBe('| City | Days |\n| :-- | --: |\n|  |  |\n| Rome | 3 |\n| Milan | 1 |');
		expect(changeTable(T, { do: 'removeRow', at: 1 })).toBe('| City | Days |\n| :-- | --: |\n| Milan | 1 |');
		expect(rows(changeTable(T, { do: 'moveRow', at: 2, to: 1 }))).toEqual([['City', 'Days'], ['Milan', '1'], ['Rome', '3']]);
		expect(changeTable(T, { do: 'addColumn', at: 1 })).toBe('| City |  | Days |\n| :-- | --- | --: |\n| Rome |  | 3 |\n| Milan |  | 1 |');
		expect(changeTable(T, { do: 'removeColumn', at: 0 })).toBe('| Days |\n| --: |\n| 3 |\n| 1 |');
		expect(changeTable(T, { do: 'moveColumn', at: 0, to: 1 })).toBe('| Days | City |\n| --: | :-- |\n| 3 | Rome |\n| 1 | Milan |');
		expect(tableOf(changeTable(T, { do: 'align', at: 0, align: 'Center' }))!.aligns).toEqual(['Center', 'End']);
	});

	it('keep a header: a row put over it is the new one, and the next takes its place when it goes', () => {
		expect(rows(changeTable(T, { do: 'addRow', at: 0 }))).toEqual([['', ''], ['City', 'Days'], ['Rome', '3'], ['Milan', '1']]);
		expect(rows(changeTable(T, { do: 'removeRow', at: 0 }))).toEqual([['Rome', '3'], ['Milan', '1']]);
		// shorter or longer than the header it takes the place of
		expect(rows(changeTable('| a | b |\n| - | - |\n| c |', { do: 'removeRow', at: 0 }))).toEqual([['c', '']]);
		expect(rows(changeTable('| a | b |\n| - | - |\n| c | d | e |', { do: 'removeRow', at: 0 }))).toEqual([['c', 'd', 'e']]);
	});

	it('are never none', () => {
		expect(changeTable('| a |\n| --- |', { do: 'removeRow', at: 0 })).toBe('| a |\n| --- |');
		expect(changeTable('| a |\n| --- |', { do: 'removeColumn', at: 0 })).toBe('| a |\n| --- |');
	});

	it('are as many as what is pasted needs', () => {
		expect(rows(changeTable(T, { do: 'fill', at: 2, column: 1, cells: [['2', 'x'], ['4', 'y|z']] }))).toEqual([
			['City', 'Days', ''], ['Rome', '3', ''], ['Milan', '2', 'x'], ['', '4', 'y|z']
		]);
	});

	it('stay a table whatever its cells hold', () => {
		let seed = 5;
		const random = (n: number) => (seed = (seed * 48271) % 2147483647) % n;
		const WORDS = ['', 'a', '$x', 'y$', '`c', 'd`', '`e`', '$f$', 'g|h', '\\', '\\`', '**b**', '$1 $2', '|'];
		for (let round = 0; round < 4000; round++) {
			let t = '| a | b |\n| --- | --- |\n| c | d |';
			for (let k = 0; k < 8; k++) {
				const before = tableOf(t)!;
				const at = random(before.rows.length + 1);
				const column = random(before.header.length);
				const kind = random(6);
				t =
					kind === 0 ? changeTable(t, { do: 'addRow', at })
					: kind === 1 ? changeTable(t, { do: 'moveRow', at, to: random(before.rows.length + 1) })
					: kind === 2 ? changeTable(t, { do: 'moveColumn', at: column, to: random(before.header.length) })
					: kind === 3 ? changeTable(t, { do: before.header.length < 4 ? 'addColumn' : 'removeColumn', at: column })
					: changeTable(t, { do: 'fill', at, column, cells: [[WORDS[random(WORDS.length)], WORDS[random(WORDS.length)]]] });
				const after = tableOf(t);
				expect(after, `${round}: ${JSON.stringify(t)}`).not.toBeNull();
				expect(t.split('\n').length, t).toBe(after!.rows.length + 2);
			}
		}
	});
});

describe('what is pasted in a cell', () => {
	it('is words, a spreadsheet’s cells or a table', () => {
		expect(pastedCells('two\nlines')).toBeNull();
		expect(pastedCells('a|b')).toBeNull();
		expect(pastedCells('a\tb\r\nc\t\r\n')).toEqual([['a', 'b'], ['c', '']]);
		expect(pastedCells('"two\nlines"\t"say ""hi"""\n"a" b\tc')).toEqual([['two\nlines', 'say "hi"'], ['"a" b', 'c']]);
		expect(pastedCells(T)).toEqual([['City', 'Days'], ['Rome', '3'], ['Milan', '1']]);
	});
});
