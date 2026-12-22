import { liveBlocks } from './liveMarkdown';
import { calloutRe, quoteLineRe } from './markdownBlocks';
import { noteLists } from './noteLists';

/** Source offsets, excluding the line break after the part. Nothing is added to the note. */
export interface NotePart {
	from: number;
	to: number;
}

/** One hard line at a time, keeping compound Markdown and nested list items intact. */
export function noteParts(text: string): NotePart[] {
	const lines = text.split('\n');
	const ends = new Map<number, number>();
	for (const list of noteLists(text)) {
		const last = list.items.at(-1)!;
		let end = last.line + last.lines.length - 1;
		if (list.markStart != null) {
			// The hidden "done last" instruction belongs to the whole list.
			ends.set(list.firstLine - 1, end);
			continue;
		}
		for (let i = list.items.length - 1; i >= 0; i--) {
			const item = list.items[i];
			if (item.depth !== 0) continue;
			ends.set(item.line, end);
			end = item.line - 1;
		}
	}
	let limit = lines.length;
	for (const block of liveBlocks(lines)) {
		// Moving an unfinished fence could turn the following paragraphs into code.
		if (!block.closed) limit = block.from;
		ends.set(block.from, block.to);
	}
	const parts: NotePart[] = [];
	let offset = 0;
	for (let i = 0; i < limit; i++) {
		const from = offset;
		let last = ends.get(i) ?? i;
		if (last === i && quoteLineRe.test(lines[i])) {
			// A new callout can immediately follow another one, without a blank line.
			while (last + 1 < limit && !ends.has(last + 1)) {
				const quote = quoteLineRe.exec(lines[last + 1]);
				if (!quote || calloutRe.test(quote[2].trim())) break;
				last++;
			}
		}
		const blank = !lines[i].trim();
		while (i < last) offset += lines[i++].length + 1;
		offset += lines[i].length + 1;
		if (!blank) parts.push({ from, to: offset - 1 });
	}
	return parts;
}

/** Move parts [first, last] to the gap before [target]. Preserve the exact separators, including blank lines. */
export function moveParts(text: string, parts: NotePart[], first: number, last: number, target: number) {
	if (target >= first && target <= last + 1) return null;
	const up = target < first;
	const from = parts[up ? target : first].from;
	const to = parts[up ? last : target - 1].to;
	const leftEnd = parts[up ? first - 1 : last].to;
	const rightStart = parts[up ? first : last + 1].from;
	const insert = text.slice(rightStart, to) + text.slice(leftEnd, rightStart) + text.slice(from, leftEnd);
	const start = up ? from : to - (parts[last].to - parts[first].from);
	return { changes: { from, to, insert }, start };
}

/** [part] taken away with the empty lines on the side that has fewer, so that what is around it stays as far apart. */
export function withoutPart(text: string, part: NotePart) {
	const before = text.slice(0, part.from).trimEnd().length;
	const gap = /^\s*(?:\n|$)/u.exec(text.slice(part.to))?.[0].length ?? 0;
	const lines = (from: number, to: number) => text.slice(from, to).split('\n').length;
	const cut = part.to + gap === text.length || (before > 0 && lines(before, part.from) < lines(part.to, part.to + gap))
		? { from: before, to: part.to + gap === text.length ? text.length : part.to }
		: { from: part.from, to: part.to + gap };
	return { changes: cut, selection: { anchor: cut.from } };
}
