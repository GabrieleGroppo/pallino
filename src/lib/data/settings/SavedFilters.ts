import { NOTE_CONTENT_LABELS, anyNoteFilter, type NoteContent, type NoteFilters } from '$lib/logic/notes/NoteFilters';
import { DAY_FILTER_LABELS, NO_PRIORITY, NO_TASK_FILTERS, anyTaskFilter, type DayFilter, type TaskFilters } from '$lib/logic/tasks/TaskFilters';

/*
 * The filters kept under a name, as Android saves them (data/settings/SavedTaskFilters.kt): a JSON array, in the order
 * they were made. What an entry says that isn't read here, and an entry that can't be, stay as they were written.
 */

/** A set of filters kept under a [name]. The space and the project aren't in it: those shown stay. */
export interface SavedFilter<F> {
	id: string;
	name: string;
	filters: F;
}

type Entry = Record<string, unknown>;

/** How one kind of filter is written in an entry. */
interface Format<F> {
	/** null when it has nothing to filter by. */
	read: (o: Entry) => F | null;
	write: (f: F) => Entry;
	/** The keys [write] may leave out. */
	keys: string[];
}

function entriesOf(text: string | undefined): Entry[] {
	try {
		const all: unknown = JSON.parse(text || '[]');
		return Array.isArray(all) ? all.filter((o): o is Entry => o != null && typeof o === 'object') : [];
	} catch {
		return [];
	}
}

const said = (v: unknown) => (typeof v === 'string' ? v : '');
const nameOf = (o: Entry) => said(o.name).trim();
/** An entry without an id is known by its name, which is there once. */
const idOf = (o: Entry) => said(o.id) || `name:${nameOf(o)}`;
const sameName = (a: string, b: string) => a.trim().toLowerCase() === b.trim().toLowerCase();

export class SavedFilters<F> {
	constructor(private readonly format: Format<F>) {}

	/** The ones of [text]: without a name, or with nothing to filter by, they aren't shown. */
	read(text: string | undefined): SavedFilter<F>[] {
		return entriesOf(text).flatMap((o) => {
			const filters = this.format.read(o);
			return nameOf(o) && filters ? [{ id: idOf(o), name: nameOf(o), filters }] : [];
		});
	}

	/** [text] with [filters] kept as [name], in the place of the ones with that name. */
	keep(text: string | undefined, name: string, filters: F): string {
		const all = entriesOf(text);
		const at = all.findIndex((o) => sameName(nameOf(o), name));
		const kept: Entry = at >= 0 ? { ...all[at] } : { id: crypto.randomUUID() };
		for (const k of this.format.keys) delete kept[k];
		Object.assign(kept, { name: name.trim() }, this.format.write(filters));
		if (at >= 0) all[at] = kept;
		else all.push(kept);
		return JSON.stringify(all);
	}

	rename(text: string | undefined, id: string, name: string): string {
		return JSON.stringify(entriesOf(text).map((o) => (idOf(o) === id ? { ...o, name: name.trim() } : o)));
	}

	without(text: string | undefined, id: string): string {
		return JSON.stringify(entriesOf(text).filter((o) => idOf(o) !== id));
	}
}

/** The row of the settings they are in. */
export const SAVED_TASK_FILTERS = 'savedTaskFilters';

export const savedTaskFilters = new SavedFilters<TaskFilters>({
	keys: ['day', 'prio', 'who', 'status'],
	read: (o) => {
		const f: TaskFilters = {
			...NO_TASK_FILTERS,
			// a choice this version doesn't know counts as any
			prio: Number.isInteger(o.prio) && (o.prio as number) >= 0 && (o.prio as number) <= NO_PRIORITY ? (o.prio as number) : 0,
			who: typeof o.who === 'string' ? o.who : null,
			day: said(o.day) in DAY_FILTER_LABELS ? (o.day as DayFilter) : 'Any',
			status: o.status === 'Todo' || o.status === 'InProgress' ? o.status : null
		};
		return anyTaskFilter(f) ? f : null;
	},
	write: (f) => ({ day: f.day, prio: f.prio, ...(f.who == null ? {} : { who: f.who }), ...(f.status == null ? {} : { status: f.status }) })
});

export const SAVED_NOTE_FILTERS = 'savedNoteFilters';

export const savedNoteFilters = new SavedFilters<NoteFilters>({
	keys: ['tag', 'content'],
	read: (o) => {
		const f: NoteFilters = { tag: typeof o.tag === 'string' ? o.tag : null, content: said(o.content) in NOTE_CONTENT_LABELS ? (o.content as NoteContent) : 'Any' };
		return anyNoteFilter(f) ? f : null;
	},
	write: (f) => ({ ...(f.tag == null ? {} : { tag: f.tag }), content: f.content })
});
