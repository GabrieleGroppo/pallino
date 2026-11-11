import type { SpaceId } from '$lib/data/ids';
import type { Note } from '$lib/data/notes/Note';
import type { Space } from '$lib/data/spaces/Space';
import { ME, type Task } from '$lib/data/tasks/Task';
import type { LocalDate } from '$lib/logic/time';

/* Port of logic/search/Search.kt: keywords plus a few understood phrases (due this week, assigned to me, a space). */

const STOP = new Set([
	'what', 'whats', 'is', 'are', 'the', 'a', 'an', 'about', 'for', 'of', 'in', 'on', 'to', 'me', 'my', 'mine',
	'notes', 'note', 'tasks', 'task', 'todo', 'todos', 'to-do', 'to-dos', 'due', 'this', 'week', 'upcoming',
	'deadline', 'deadlines', 'assigned', 'show', 'all', 'with', 'and', 'i', 'have'
]);

export type SearchType = 'all' | 'tasks' | 'notes';

export interface SearchResults {
	type: SearchType;
	space: SpaceId | null;
	spaceFromQuery: SpaceId | null;
	taskMatches: Task[];
	noteMatches: Note[];
	noQuery: boolean;
	showTasks: boolean;
	showNotes: boolean;
	nothing: boolean;
	/** How a question was understood ("Showing tasks due this week"), or empty. */
	interpretation: string;
}

export function search(
	query: string,
	typeChoice: SearchType,
	spaceChoice: SpaceId | null,
	tasks: Task[],
	notes: Note[],
	spaces: Space[],
	today: LocalDate
): SearchResults {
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
	const hit = (hay: string) => {
		const h = hay.toLowerCase();
		return words.every((w) => h.includes(w));
	};
	const taskMatches =
		type === 'notes'
			? []
			: tasks.filter(
					(t) => (space == null || t.space === space) && (pred?.(t) ?? true) && hit(`${t.title} ${t.desc} ${t.tags.map((x) => '#' + x).join(' ')}`)
				);
	const noteMatches =
		type === 'tasks' || pred != null
			? []
			: notes
					.filter((n) => n.type !== 'template' && (space == null || n.space === space) && hit(`${n.title} ${n.body} ${n.tags.map((x) => '#' + x).join(' ')}`))
					.sort((a, b) => Number(a.archived) - Number(b.archived) || Number(b.pinned) - Number(a.pinned));
	const noQuery = q === '';
	const interpretation =
		q !== '' && (pred != null || qType !== '' || spaceFromQuery != null)
			? 'Showing ' +
				(what || (qType === 'notes' ? 'notes' : qType === 'tasks' ? 'tasks' : 'everything')) +
				(spaceFromQuery ? ` in ${spaces.find((s) => s.id === spaceFromQuery)?.name}` : '') +
				(words.length > 0 ? ` matching “${words.join(' ')}”` : '')
			: '';
	return {
		type,
		space,
		spaceFromQuery,
		taskMatches,
		noteMatches,
		noQuery,
		showTasks: taskMatches.length > 0 && (!noQuery || type === 'tasks'),
		showNotes: noteMatches.length > 0 && (!noQuery || type !== 'tasks'),
		nothing: !noQuery && taskMatches.length === 0 && noteMatches.length === 0,
		interpretation
	};
}
