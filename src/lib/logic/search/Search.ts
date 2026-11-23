import type { NoteId, SpaceId } from '$lib/data/ids';
import type { NoteType } from '$lib/data/notes/Note';
import type { Space } from '$lib/data/spaces/Space';
import { ME, type Task } from '$lib/data/tasks/Task';
import type { LocalDate } from '$lib/logic/time';
import type { Snippet } from './snippet';

/*
 * Port of logic/search/Search.kt: keywords plus a few understood phrases (due this week, assigned to me, a space). The
 * tasks are searched here; the notes where their text is, in the database's worker, with the same words and rule
 * ([hits]): every word somewhere in the title, the text or the #tags, in any case.
 */

const STOP = new Set([
	'what', 'whats', 'is', 'are', 'the', 'a', 'an', 'about', 'for', 'of', 'in', 'on', 'to', 'me', 'my', 'mine',
	'notes', 'note', 'tasks', 'task', 'todo', 'todos', 'to-do', 'to-dos', 'due', 'this', 'week', 'upcoming',
	'deadline', 'deadlines', 'assigned', 'show', 'all', 'with', 'and', 'i', 'have'
]);

export type SearchType = 'all' | 'tasks' | 'notes';

/** What was asked: the words to find, where, and how a question was understood. */
export interface SearchQuery {
	type: SearchType;
	space: SpaceId | null;
	spaceFromQuery: SpaceId | null;
	/** In lower case: a result has each of them somewhere in its title, text or #tags. */
	words: string[];
	/** For a question about tasks ("due this week", "assigned to me"): which ones; notes are then not searched. */
	taskWhere: ((t: Task) => boolean) | null;
	noQuery: boolean;
	/** How a question was understood ("Showing tasks due this week"), or empty. */
	interpretation: string;
}

/** A note found: what its line shows, and the excerpt where a word is (null when found in the title or a tag). */
export interface NoteHit {
	id: NoteId;
	space: SpaceId;
	title: string;
	type: NoteType;
	archived: boolean;
	pinned: boolean;
	snippet: Snippet | null;
}

export interface SearchResults {
	query: SearchQuery;
	taskMatches: Task[];
	noteMatches: NoteHit[];
	showTasks: boolean;
	showNotes: boolean;
	nothing: boolean;
}

export function readSearch(query: string, typeChoice: SearchType, spaceChoice: SpaceId | null, spaces: Space[], today: LocalDate): SearchQuery {
	const q = query.trim().toLowerCase();
	const spaceFromQuery = [...spaces].reverse().find((s) => q.includes(s.name.toLowerCase()))?.id ?? null;
	const space = spaceFromQuery ?? spaceChoice;
	let qType: '' | 'notes' | 'tasks' = '';
	let pred: ((t: Task) => boolean) | null = null;
	let what = '';
	if (/\bnotes?\b/u.test(q)) qType = 'notes';
	if (/\btasks?\b|\bto-?dos?\b/u.test(q)) qType = 'tasks';
	if (/\b(due|this week|upcoming|deadlines?)\b/u.test(q)) {
		pred = (t) => [t.day, t.deadline].some((d) => d != null && d - today <= 7);
		what = 'tasks due this week';
		qType = 'tasks';
	}
	if (/assigned to me|\bmine\b|\bmy tasks\b/u.test(q)) {
		pred = (t) => t.who === ME;
		what = 'tasks assigned to you';
		qType = 'tasks';
	}
	const type: SearchType = typeChoice === 'all' && qType !== '' ? qType : typeChoice;
	const spaceNames = new Set(spaces.map((s) => s.name.toLowerCase()));
	const words = q
		.replace(/[?!.,’']/gu, '')
		.split(/\s+/u)
		.filter((w) => w.length > 1 && !STOP.has(w) && !spaceNames.has(w));
	const interpretation =
		q !== '' && (pred != null || qType !== '' || spaceFromQuery != null)
			? 'Showing ' +
				(what || (qType === 'notes' ? 'notes' : qType === 'tasks' ? 'tasks' : 'everything')) +
				(spaceFromQuery ? ` in ${spaces.find((s) => s.id === spaceFromQuery)?.name}` : '') +
				(words.length > 0 ? ` matching “${words.join(' ')}”` : '')
			: '';
	return { type, space, spaceFromQuery, words, taskWhere: pred, noQuery: q === '', interpretation };
}

/** Whether [q] looks among the notes: the database's worker does, with the same words (NoteRepository.search). */
export function searchesNotes(q: SearchQuery): boolean {
	return q.type !== 'tasks' && q.taskWhere == null;
}

export function searchTasks(q: SearchQuery, tasks: Task[]): Task[] {
	if (q.type === 'notes') return [];
	return tasks.filter((t) => (q.space == null || t.space === q.space) && (q.taskWhere?.(t) ?? true) && hits(q.words, `${t.title} ${t.desc} ${t.tags.map((x) => '#' + x).join(' ')}`));
}

/** Whether [hay] has each of [words] (in lower case) in it, in any case: what a search finds, task or note. */
export function hits(words: string[], hay: string): boolean {
	const h = hay.toLowerCase();
	return words.every((w) => h.includes(w));
}

export function searchResults(q: SearchQuery, taskMatches: Task[], noteMatches: NoteHit[]): SearchResults {
	return {
		query: q,
		taskMatches,
		noteMatches,
		showTasks: taskMatches.length > 0 && (!q.noQuery || q.type === 'tasks'),
		showNotes: noteMatches.length > 0 && (!q.noQuery || q.type !== 'tasks'),
		nothing: !q.noQuery && taskMatches.length === 0 && noteMatches.length === 0
	};
}
