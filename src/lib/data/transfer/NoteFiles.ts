import type { Note, NoteType } from '$lib/data/notes/Note';
import { noteTypeOf } from '$lib/data/notes/Note';
import type { Task } from '$lib/data/tasks/Task';
import { bookmarkNotes, bookmarkNotesOffset, readBookmark } from '$lib/logic/notes/bookmarks';
import { headingWords, parseBlocks, replaceInProse } from '$lib/logic/notes/markdownBlocks';
import { autoTitle, hasAutoTitle } from '$lib/logic/notes/NoteLanguage';
import { withRefsAsTodos } from '$lib/logic/notes/noteTaskRefs';
import type { TaskId } from '$lib/data/ids';

/*
 * A note as a file (logic/Export.kt): a .pallino file is a front matter block, then the text exactly as written; it
 * imports back as it was. Any Markdown file reads too: its first "# heading" is the title.
 *
 *     ---
 *     Title: Charity dinner – menu
 *     Project: Charity dinner
 *     Tags: dinner, rotaract
 *     Tasks: Finalize charity dinner menu, Choose the vegetarian main
 *     ---
 */

export interface ImportedNote {
	title: string;
	tags: string[];
	tasks: string[];
	body: string;
	project: string | null;
	type: NoteType;
}

/** Whether task [id] is done, among [tasks]; undefined when it isn't one of them. */
const doneAmong = (tasks: Task[]) => {
	const done = new Map(tasks.map((t) => [t.id as TaskId, t.done]));
	return (id: TaskId) => done.get(id);
};

export function notePallino(note: Note, tasks: Task[], project: string | null, allTasks: Task[] = tasks): string {
	const linked = note.type === 'template' ? [] : tasks.filter((t) => t.noteId === note.id);
	let out = '---\n';
	out += `Title: ${note.title.replace(/\n/g, ' ')}\n`;
	if (note.type !== 'note') out += `Type: ${note.type}\n`;
	if (project != null) out += `Project: ${project.replace(/\n/g, ' ')}\n`;
	out += `Tags: ${note.tags.join(', ')}\n`;
	out += `Tasks: ${linked.map((t) => t.title).join(', ')}\n`;
	out += '---\n\n';
	// a task's line is the to-do it stands for: the file may go where the task isn't
	return out + withRefsAsTodos(note.body, doneAmong(allTasks)).trim() + '\n';
}

/** The two ways a note leaves Pallino: plain Markdown for other apps, or .pallino to keep everything. */
export type NoteFormat = 'md' | 'pallino';

const HIGHLIGHT = /(?<![\p{L}\p{N}=])==(?![\s=])[^=\n]+(?<![\s=])==(?![\p{L}\p{N}=])/gu;
const UNDERLINE_MARKS = /(?<![\p{L}\p{N}_])___(?![\s_])[^_\n]+(?<![\s_])___(?![\p{L}\p{N}_])|(?<![\p{L}\p{N}_])_(?![\s_])[^_\n]+(?<![\s_])_(?![\p{L}\p{N}_])/gu;

/**
 * Markdown other apps read the same way (portableMarkdown in Export.kt): ==highlight== and _underline_ keep only
 * their text (elsewhere there is no highlight, and _x_ would be italic), ___both___ stays bold. In code, formulas
 * and web addresses nothing changes.
 */
export function portableMarkdown(body: string): string {
	const highlit = replaceInProse(body, HIGHLIGHT, (m) => m.slice(2, -2));
	return replaceInProse(highlit, UNDERLINE_MARKS, (m) => m.slice(1, -1));
}

/**
 * A note as plain Markdown (noteMarkdown in Export.kt): its text without what only Pallino understands, under
 * "# Title" only when the title is one written apart and the text has no "# heading" of its own.
 */
export function noteMarkdown(note: Note, tasks: Task[] = []): string {
	// a task's line is the to-do it stands for, ticked when the task is done
	const text = withRefsAsTodos(note.body, doneAmong(tasks)).trim();
	const site = note.type === 'bookmark' && readBookmark(text) ? text.slice(0, bookmarkNotesOffset(text)).trimEnd() : null;
	let body: string;
	if (site != null) {
		const notes = portableMarkdown(bookmarkNotes(text));
		body = notes.trim() === '' ? site : `${site}\n\n${notes}`;
	} else body = portableMarkdown(text);
	const title = note.title.replace(/\n/g, ' ').trim();
	const heading = title !== '' && !hasAutoTitle(note) && (note.type === 'bookmark' || !parseBlocks(body).some((b) => b.kind === 'H1'));
	return (heading ? `# ${title}\n\n` : '') + body + '\n';
}

/** The note in the chosen format. */
export function noteExport(note: Note, tasks: Task[], project: string | null, format: NoteFormat, allTasks: Task[] = tasks): string {
	return format === 'pallino' ? notePallino(note, tasks, project, allTasks) : noteMarkdown(note, allTasks);
}

/** "Charity dinner – menu" → "charity-dinner-menu". */
export function fileSlug(title: string): string {
	return title
		.toLowerCase()
		.replace(/[^\p{L}\p{N}]+/gu, '-')
		.replace(/^-+|-+$/g, '')
		.slice(0, 60);
}

export function noteFileName(note: Note, ext = 'pallino'): string {
	return `${fileSlug(note.title) || `note-${note.id.slice(0, 8)}`}.${ext}`;
}

export function isNoteFile(name: string): boolean {
	return /\.(md|markdown|txt|pallino)$/i.test(name);
}

/** Reads back a note: a .pallino file, or any Markdown file, where the first "# heading", or [fallbackTitle], is the title. */
export function parseNoteMarkdown(text: string, fallbackTitle = 'Imported note'): ImportedNote {
	const lines = text.replace(/\r\n?/g, '\n').split('\n');
	let title: string | null = null;
	let tags: string[] = [];
	let tasks: string[] = [];
	let project: string | null = null;
	let type: NoteType = 'note';
	let bodyStart = 0;
	if (lines[0]?.trim() === '---') {
		const end = lines.slice(1).findIndex((l) => l.trim() === '---');
		if (end >= 0) {
			for (const l of lines.slice(1, end + 1)) {
				const colon = l.indexOf(':');
				const k = (colon < 0 ? l : l.slice(0, colon)).trim().toLowerCase();
				const v = colon < 0 ? '' : l.slice(colon + 1).trim();
				if (k === 'title') title = v || null;
				else if (k === 'project') project = v || null;
				else if (k === 'type') type = noteTypeOf(v);
				else if (k === 'tags') tags = v.split(',').map((t) => t.trim().replace(/^#/, '')).filter(Boolean);
				else if (k === 'tasks') tasks = v.split(',').map((t) => t.trim()).filter(Boolean);
			}
			bodyStart = end + 2;
		}
	}
	let body = lines.slice(bodyStart).join('\n').trim();
	if (title == null) {
		const m = /^#\s+(.+)/u.exec(body.split('\n')[0] ?? '');
		const heading = m ? headingWords(m[1]).trim() : '';
		if (heading) {
			title = heading;
			body = body.split('\n').slice(1).join('\n').trim();
		}
	}
	if (type === 'note' && readBookmark(body)) type = 'bookmark';
	if (title == null && type === 'bookmark') title = readBookmark(body)?.title ?? null;
	if (title == null && fileSlug(fallbackTitle) === fileSlug(autoTitle(type, body))) title = autoTitle(type, body);
	return { title: title ?? fallbackTitle, tags, tasks, body, project, type };
}

/** "charity-dinner-menu.md" → "Charity dinner menu", the title of a file without one. */
export function titleFromFileName(name: string): string {
	const base = name.split('/').pop()!.replace(/\.[^.]+$/, '').replace(/-/g, ' ');
	return base.charAt(0).toUpperCase() + base.slice(1);
}
