import { headingLineRe, headingWords } from './markdownBlocks';

/** A point of a note's timeline: a heading, or in a long note without any, the start of one of its lines. */
export interface OutlinePoint {
	/** The line of the text, from 0, as the preview's blocks have it. */
	line: number;
	/** 1 for "#", 2 for "##", 3 for the others. */
	level: 1 | 2 | 3;
	text: string;
}

const fence = /^[ \t]*(`{3,}|~{3,}|\$\$[ \t]*$)/;

/** A line's words without their Markdown: what a heading says, in a list of headings. */
export function plainWords(line: string): string {
	return line
		.replace(/!?\[([^\]]*)\]\([^)]*\)/g, '$1')
		.replace(/\*\*|__|~~|==|`+/g, '')
		// one mark on its own only at a word's edge: snake_case stays
		.replace(/(^|[\s(])[*_](?=\S)/g, '$1')
		.replace(/(\S)[*_](?=[\s).,;:!?]|$)/g, '$1')
		.replace(/\$([^$]+)\$/g, '$1')
		.replace(/\s+/g, ' ')
		.trim();
}

/**
 * The points a note is moved through by: its headings, outside code and formulas. Too many for the room ([most]), and
 * the smaller ones go first. A long note with none (or one) has a line every so often instead, so that it can be
 * moved through too; a short one has no points. [skip]: the line of the heading that is the note's title.
 */
export function outline(body: string, skip: number | null = null, most = 36): OutlinePoint[] {
	const lines = body.split('\n');
	let points: OutlinePoint[] = [];
	let inside: string | null = null;
	const prose: number[] = [];
	for (let i = 0; i < lines.length; i++) {
		const f = fence.exec(lines[i]);
		if (f) {
			const open = f[1].trim();
			if (inside == null) inside = open;
			else if (open[0] === inside[0] && open.length >= inside.length) inside = null;
			continue;
		}
		if (inside != null || lines[i].trim() === '') continue;
		const h = headingLineRe.exec(lines[i]);
		if (!h) {
			prose.push(i);
			continue;
		}
		const text = plainWords(headingWords(h[2]));
		if (i !== skip && text !== '') points.push({ line: i, level: Math.min(3, h[1].length) as 1 | 2 | 3, text });
	}
	for (const level of [3, 2] as const) if (points.length > most) points = points.filter((p) => p.level < level);
	if (points.length > most) points = every(points, most);
	if (points.length >= 2) return points;
	// no headings to go by: a line here and there, of a note of some screens
	if (prose.length < 50) return [];
	return every(prose, 12).map((line) => ({ line, level: 2, text: start(lines[line]) }));
}

/** [count] of [list], as far from one another as they can be, the first among them. */
function every<T>(list: T[], count: number): T[] {
	if (list.length <= count) return list;
	return Array.from({ length: count }, (_, i) => list[Math.floor((i * list.length) / count)]);
}

/** How a line starts: its first words, without its list mark. */
function start(line: string): string {
	const words = plainWords(line.replace(/^[ \t]*(?:[-*+]|\d+[.)]|>+)[ \t]+(?:\[[ xX]\][ \t]+)?/, ''));
	return words.length > 60 ? `${words.slice(0, 58).replace(/\s+\S*$/, '')}…` : words;
}
