import { tableRow, type ColumnAlign } from './markdownBlocks';
import { inlinePieces } from './markdownInline';

/*
 * A table written in its cells (ui/notes/tables.ts), its text staying Markdown: what a cell's words are in its row's
 * line, and what becomes of the table's lines as rows and columns come, go and move. Pure. Only the lines that change are
 * written again, so a table laid out by hand keeps its spaces. Whatever is written in a cell, the row reads back with the
 * same cells: a "`" or a "$" left alone would take the "|" after it, and gets a "\" then.
 */

/** A cell's words as a table's line holds them: a "|" written "\|", but in `code` or a $formula$, where it can stay. */
function cellMarkdown(cell: string): string {
	const s = cell.replace(/\s*\r?\n\s*/g, ' ').trim();
	if (!s.includes('|')) return s;
	const formulas = inlinePieces(s)
		.filter((p) => p.kind === 'Math')
		.map((p) => [p.start, p.end] as const);
	let out = '';
	let code = false;
	for (let i = 0; i < s.length; i++) {
		const c = s[i];
		if (formulas.some(([a, b]) => i >= a && i < b)) out += c;
		else if (c === '\\' && s[i + 1] === '`' && !code) out += c + s[++i];
		else if (c === '`') {
			code = !code;
			out += c;
		} else if (c === '|' && !code) out += '\\|';
		else out += c;
	}
	return out;
}

/** [text] with a "\" before its last "`" when they are odd, and before each "$" of no formula: they open nothing. */
function alone(text: string): string {
	const ticks = [...text.matchAll(/`/g)].map((m) => m.index).filter((i) => text[i - 1] !== '\\');
	const odd = ticks.length % 2 === 1 ? ticks[ticks.length - 1] : -1;
	const formulas = inlinePieces(text).filter((p) => p.kind === 'Math');
	return [...text.matchAll(/[`$]/g)].reduceRight((t, { index: i, 0: c }) => {
		const opens = c === '`' ? i === odd : text[i - 1] !== '\\' && !formulas.some((p) => i >= p.start && i < p.end);
		return opens ? t.slice(0, i) + '\\' + t.slice(i) : t;
	}, text);
}

/** Every "`" and "$" of [text] with its "\": what is left when nothing else keeps the row's cells apart. */
const plain = (text: string) => text.replace(/\\?([`$])/g, '\\$1');

const reads = (line: string, cells: string[]) => {
	const read = tableRow(line);
	return read.length === cells.length && read.every((c, i) => c.text === cells[i]);
};

/** A row of [cells]. */
function rowMarkdown(cells: string[]): string {
	const line = (texts: string[]) => `| ${texts.map(cellMarkdown).join(' | ')} |`;
	for (const way of [(t: string) => t, alone]) {
		const texts = cells.map((c) => way(c.replace(/\s*\r?\n\s*/g, ' ').trim()));
		if (reads(line(texts), texts)) return line(texts);
	}
	return line(cells.map(plain));
}

/** Row [line] of a table of [columns] with [words] in its cell [c]: the rest of it stays as it is written. */
export function withCell(line: string, c: number, words: string, columns: number): string {
	const cells = tableRow(line);
	const text = words.replace(/\s*\r?\n\s*/g, ' ').trim();
	const texts = cells.map((x) => x.text);
	const trimmed = line.trim();
	// a row with its "|" at both ends, and this cell in it: its words alone change
	if (c < cells.length && trimmed.startsWith('|') && trimmed.length > 1 && line[cells[cells.length - 1].end] === '|') {
		const { start, end, from, to } = cells[c];
		const before = line.slice(start, from) || ' ';
		const after = (from === to ? line.slice(Math.min(from, end), end) : line.slice(to, end)) || ' ';
		for (const way of [text, alone(text)]) {
			const next = line.slice(0, start) + before + cellMarkdown(way) + after + line.slice(end);
			if (reads(next, texts.with(c, way))) return next;
		}
	}
	return rowMarkdown(Array.from({ length: Math.max(columns, cells.length) }, (_, i) => (i === c ? text : (texts[i] ?? ''))));
}

/** The words of cell [c] of row [line], as they are written in it: without the "\" that only keep the cells apart. */
export function cellWords(line: string, c: number): string {
	const text = tableRow(line)[c]?.text ?? '';
	if (!/\\[`$]/.test(text)) return text;
	const words = text.replace(/\\([`$])/g, '$1');
	return withCell(line, c, words, 0) === line ? words : text;
}

/** Where character [at] of cell [c]'s words (cellWords) is in its row's line. */
export function placeInLine(line: string, c: number, at: number): number {
	const cell = tableRow(line)[c];
	if (!cell) return line.length;
	const words = cellWords(line, c);
	let i = cell.from;
	for (let k = 0; k < Math.min(at, words.length); k++) {
		while (i < cell.to && line[i] !== words[k]) i++;
		i++;
	}
	return Math.min(i, cell.to);
}

/** The cell, of the first [columns], that place [at] of a row's line is in, and which character of its words. */
export function placeInCell(line: string, at: number, columns: number): { c: number; at: number } {
	const cells = tableRow(line);
	let c = 0;
	while (c + 1 < Math.min(cells.length, columns) && cells[c + 1].start <= at) c++;
	const words = cellWords(line, c);
	let k = 0;
	while (k < words.length && placeInLine(line, c, k + 1) <= at) k++;
	return { c, at: k };
}

/** A place in a table: its row (0 the header), its column, and which character of the cell's words. */
export interface TablePlace {
	r: number;
	c: number;
	at: number;
}

/** The line of a table's text row [r] is on: the header, the line of dashes, then the others. */
export const lineOfRow = (r: number) => (r === 0 ? 0 : r + 1);

/** Where [p] is in a table's lines ([source]). */
export function placeInTable(source: string, p: TablePlace): number {
	const lines = source.split('\n');
	const n = Math.min(lineOfRow(p.r), lines.length - 1);
	let start = 0;
	for (let i = 0; i < n; i++) start += lines[i].length + 1;
	return start + placeInLine(lines[n], p.c, p.at);
}

/** The place [offset] of a table's lines is; null on the line of dashes. */
export function placeAt(source: string, offset: number): TablePlace | null {
	const lines = source.split('\n');
	let n = 0;
	let at = offset;
	while (n < lines.length - 1 && at > lines[n].length) at -= lines[n++].length + 1;
	if (n === 1) return null;
	return { r: n === 0 ? 0 : n - 1, ...placeInCell(lines[n], at, tableRow(lines[1]).length) };
}

// ---- rows and columns ----

/** Row 0 is the header; under it the line of dashes, never counted. */
export type TableChange =
	| { do: 'addRow' | 'removeRow' | 'addColumn' | 'removeColumn'; at: number }
	| { do: 'moveRow' | 'moveColumn'; at: number; to: number }
	| { do: 'align'; at: number; align: ColumnAlign }
	/** [cells] written from row [at], column [column], with the rows and columns they need. */
	| { do: 'fill'; at: number; column: number; cells: string[][] };

const DASHES: Record<ColumnAlign, string> = { Start: '---', Center: ':-:', End: '--:' };

const moved = <T>(list: T[], at: number, to: number): T[] => {
	const out = [...list];
	out.splice(to, 0, ...out.splice(at, 1));
	return out;
};

/** The table [source] (its lines) once [change] is made. The header alone, or the only column, doesn't go. */
export function changeTable(source: string, change: TableChange): string {
	const [header, dashes, ...body] = source.split('\n');
	let rows = [header, ...body];
	let line = dashes;
	const texts = (l: string, n: number) => {
		const cells = tableRow(l).map((c) => c.text);
		while (cells.length < n) cells.push('');
		return cells;
	};
	const aligns = tableRow(dashes).map((c) => c.text);
	const columns = aligns.length;
	const withDashes = (all: string[]) => `| ${all.join(' | ')} |`;
	switch (change.do) {
		case 'addRow':
			rows.splice(change.at, 0, rowMarkdown(Array<string>(columns).fill('')));
			break;
		case 'removeRow':
			if (rows.length > 1) rows.splice(change.at, 1);
			break;
		case 'moveRow':
			rows = moved(rows, change.at, change.to);
			break;
		case 'addColumn':
			rows = rows.map((r) => rowMarkdown(texts(r, columns).toSpliced(change.at, 0, '')));
			line = withDashes(aligns.toSpliced(change.at, 0, DASHES.Start));
			break;
		case 'removeColumn':
			if (columns < 2) break;
			rows = rows.map((r) => rowMarkdown(texts(r, columns).toSpliced(change.at, 1)));
			line = withDashes(aligns.toSpliced(change.at, 1));
			break;
		case 'moveColumn':
			rows = rows.map((r) => rowMarkdown(moved(texts(r, columns), change.at, change.to)));
			line = withDashes(moved(aligns, change.at, change.to));
			break;
		case 'align':
			line = withDashes(aligns.with(change.at, DASHES[change.align]));
			break;
		case 'fill': {
			const wide = Math.max(columns, change.column + Math.max(...change.cells.map((r) => r.length)));
			while (rows.length < change.at + change.cells.length) rows.push(rowMarkdown(Array<string>(wide).fill('')));
			change.cells.forEach((cells, i) => {
				rows[change.at + i] = rowMarkdown(texts(rows[change.at + i], wide).map((t, c) => cells[c - change.column] ?? t));
			});
			if (wide > columns) {
				rows = rows.map((r) => rowMarkdown(texts(r, wide)));
				line = withDashes([...aligns, ...Array<string>(wide - columns).fill(DASHES.Start)]);
			}
			break;
		}
	}
	// the header has as many cells as the line of dashes, or it is no table any more
	const named = tableRow(rows[0]);
	const wide = tableRow(line).length;
	if (named.length !== wide || !rows[0].trim().startsWith('|')) rows[0] = rowMarkdown(texts(rows[0], wide));
	if (named.length > wide) line = withDashes([...tableRow(line).map((c) => c.text), ...Array<string>(named.length - wide).fill(DASHES.Start)]);
	return [rows[0], line, ...rows.slice(1)].join('\n');
}

/**
 * What is copied from a spreadsheet or another table, as rows of cells: a tab between the cells, "…" around one with a
 * line break; or a Markdown table. null for words, that go in one cell.
 */
export function pastedCells(text: string): string[][] | null {
	const t = text.replace(/\r\n?/g, '\n').replace(/\n+$/, '');
	if (!t.includes('\t')) {
		const lines = t.trim().split('\n');
		if (lines.length < 2 || !lines.every((l) => l.trim().startsWith('|'))) return null;
		const rows = lines.map((l) => tableRow(l).map((c) => c.text));
		return rows.filter((r, i) => i !== 1 || !r.every((c) => /^:?-+:?$/.test(c)));
	}
	const rows: string[][] = [[]];
	let i = 0;
	while (i <= t.length) {
		const quoted = /^"((?:[^"]|"")*)"(?=[\t\n]|$)/.exec(t.slice(i, i + 20_000));
		let cell: string;
		if (quoted) {
			cell = quoted[1].replaceAll('""', '"');
			i += quoted[0].length;
		} else {
			const end = /[\t\n]|$/.exec(t.slice(i))!.index + i;
			cell = t.slice(i, end);
			i = end;
		}
		rows[rows.length - 1].push(cell);
		if (i >= t.length) break;
		if (t[i] === '\n') rows.push([]);
		i++;
	}
	return rows;
}
