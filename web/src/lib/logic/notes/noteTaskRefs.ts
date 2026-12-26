import type { TaskId } from '$lib/data/ids';
import { headingLineRe, quoteLineRe, ruleLineRe, structuredLines } from './markdownBlocks';
import { imageLineRe } from './noteImages';

/*
 * A task in a note (logic/notes/NoteTaskRefs.kt): a block of its own, never part of a list, written as a line that
 * holds the task's id and nothing else, "[[ts:<id>|Call Marco]]", and drawn as the task itself (its box, title, date).
 * The task is what it shows: done or not, its title, its day are the task's. The title after "|" is a copy the task
 * keeps up to date when it is renamed, never read back: it is there so that the note reads well where the task isn't
 * (an older Pallino, Obsidian, a search) and keeps its words if the task goes. The same task can be in several notes.
 * What leaves Pallino as Markdown (an export, a copy pasted in another app) is the to-do it stands for,
 * "- [ ] Call Marco" ([withRefsAsTodos]).
 */

/** What the line of a task in a note starts its link with: "[[ts:". */
export const TASK_REF_OPEN = '[[ts:';

/** A line that is a task: the task's [id], its [title] as the line holds it. */
export interface TaskRef {
	line: number;
	id: TaskId;
	title: string;
}

/**
 * "[[ts:<id>|title]]" alone on its line, at its start: no list's mark, no indent. The title goes on to the last "]]"
 * ([refTitle] keeps that out of it).
 */
const taskRefLineRe = /^\[\[ts:([0-9A-Za-z_-]+)\|(.*)\]\][ \t]*$/;

/** [line] as a task's line, or null. */
export function taskRefOf(line: string, index = 0): TaskRef | null {
	if (!line.includes(TASK_REF_OPEN)) return null;
	const m = taskRefLineRe.exec(line);
	return m ? { line: index, id: m[1] as TaskId, title: m[2] } : null;
}

/** The task lines of [body], in order; code blocks hold none (what is written there stays as it is). */
export function taskRefs(body: string): TaskRef[] {
	if (!body.includes(TASK_REF_OPEN)) return [];
	const skip = structuredLines(body);
	const out: TaskRef[] = [];
	body.split('\n').forEach((l, i) => {
		if (skip.has(i)) return;
		const r = taskRefOf(l, i);
		if (r) out.push(r);
	});
	return out;
}

/** A title as a task's line can hold it: on one line, without the "]]" that would end its link. */
export function refTitle(title: string): string {
	return title.replace(/[\n\r]/g, ' ').replaceAll(']]', '] ]').trim() || 'Untitled task';
}

/** The line of task [id], titled [title]. */
export function taskRefLine(id: TaskId, title: string): string {
	return `${TASK_REF_OPEN}${id}|${refTitle(title)}]]`;
}

/** The to-do task line [ref] stands for: "- [ ] title", ticked when [done]. */
export function todoLine(ref: Pick<TaskRef, 'title'>, done: boolean): string {
	return `- [${done ? 'x' : ' '}] ${ref.title}`;
}

/** [body] with the lines of [refs] made by [make]. */
function withLines(body: string, refs: TaskRef[], make: (ref: TaskRef) => string): string {
	if (refs.length === 0) return body;
	const lines = body.split('\n');
	for (const r of refs) lines[r.line] = make(r);
	return lines.join('\n');
}

/**
 * [body] with each task line as the to-do it stands for, ticked when its task is done ([done]; null, a task not here:
 * unticked). What a note is outside Pallino: copied, exported as Markdown.
 */
export function withRefsAsTodos(body: string, done: (id: TaskId) => boolean | null | undefined): string {
	return withLines(body, taskRefs(body), (r) => todoLine(r, done(r.id) === true));
}

/** [body] with the lines of task [id] titled [title]; as it was when it has none, or they say that already. */
export function withRefRetitled(body: string, id: TaskId, title: string): string {
	const t = refTitle(title);
	return withLines(
		body,
		taskRefs(body).filter((r) => r.id === id && r.title !== t),
		() => taskRefLine(id, title)
	);
}

/** [body] without the lines of task [id]: its blocks taken off the note, the task staying. */
export function withoutRef(body: string, id: TaskId): string {
	const gone = new Set(taskRefs(body).filter((r) => r.id === id).map((r) => r.line));
	if (gone.size === 0) return body;
	return body
		.split('\n')
		.filter((_, i) => !gone.has(i))
		.join('\n');
}

/** [body] with the lines of task [id] as plain to-dos again (the task is gone), ticked when it was [done]. */
export function withRefUnlinked(body: string, id: TaskId, done: boolean): string {
	return withLines(
		body,
		taskRefs(body).filter((r) => r.id === id),
		(r) => todoLine(r, done)
	);
}

/** A line a task is made from: its [words] without a list's mark or box, whether it was ticked, and the line itself ([source]). */
export interface TaskLine {
	words: string;
	done: boolean;
	source: string;
}

const anyItemRe = /^[ \t]*(?:[-*+]|\d{1,9}[.)])(?:[ \t]+\[([ xX])\])?[ \t]+(.*)$/;

/**
 * The lines from [fromLine] to [toLine] of [body] that tasks can be made from: to-dos, list items and lines of words,
 * not headings, quotes, rules, code, pictures or lines that are tasks already.
 */
export function taskLinesIn(body: string, fromLine: number, toLine: number): TaskLine[] {
	const lines = body.split('\n');
	const skip = structuredLines(body);
	const out: TaskLine[] = [];
	for (let i = Math.max(0, fromLine); i <= Math.min(toLine, lines.length - 1); i++) {
		const l = lines[i];
		if (skip.has(i) || l.trim() === '' || taskRefOf(l) != null) continue;
		if (headingLineRe.test(l) || ruleLineRe.test(l) || quoteLineRe.test(l) || imageLineRe.test(l)) continue;
		const item = anyItemRe.exec(l);
		if (item) {
			const words = item[2].trim();
			if (words !== '') out.push({ words, done: (item[1] ?? '').trim() !== '', source: l.trim() });
		} else out.push({ words: l.trim(), done: false, source: l.trim() });
	}
	return out;
}

const refInLineRe = /\[\[ts:[0-9A-Za-z_-]+\|(.*?)\]\]/g;
const refOpenRe = /\[\[ts:[0-9A-Za-z_-]+\|/g;
const refLineOpenRe = /^\[\[ts:[0-9A-Za-z_-]+\|/;

/**
 * A piece of a note's text, copied, with its task lines as to-dos ([withRefsAsTodos]) and what is left of one cut in
 * the middle without its id: a line that starts like one, a to-do; a link to a task in a line, its title; a link's
 * opening, nothing.
 */
export function refsAsTodosIn(piece: string, done: (id: TaskId) => boolean | null | undefined): string {
	if (!piece.includes(TASK_REF_OPEN)) return piece;
	return piece
		.split('\n')
		.map((l) => {
			if (!l.includes(TASK_REF_OPEN)) return l;
			if (taskRefOf(l) != null) return withRefsAsTodos(l, done);
			return l
				.replace(refLineOpenRe, '- [ ] ')
				.replace(refInLineRe, (_, title: string) => title)
				.replace(refOpenRe, '');
		})
		.join('\n');
}

/**
 * Where the cursor goes from place [at] of [text] when that is on a task's line, which is drawn whole and has nothing
 * written in it: to the end of the line over it, when it was at the line's start and that line is words; else to the
 * start of the first line under it that isn't a task, a new empty one when the text ends there. The text (with that
 * line) and the place; null when [at] isn't on a task's line.
 */
export function caretOffTaskLines(text: string, at: number): [string, number] | null {
	const a = Math.min(Math.max(at, 0), text.length);
	const startOf = (i: number) => (i === 0 ? 0 : text.lastIndexOf('\n', i - 1) + 1);
	const endOf = (i: number) => {
		const n = text.indexOf('\n', i);
		return n < 0 ? text.length : n;
	};
	const start = startOf(a);
	let end = endOf(a);
	if (taskRefOf(text.slice(start, end)) == null) return null;
	if (a === start && start > 0 && taskRefOf(text.slice(startOf(start - 1), start - 1)) == null) return [text, start - 1];
	for (;;) {
		if (end === text.length) return [text + '\n', text.length + 1];
		const next = end + 1;
		const nextEnd = endOf(next);
		if (taskRefOf(text.slice(next, nextEnd)) == null) return [text, next];
		end = nextEnd;
	}
}
