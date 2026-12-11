import { NO_NOTE_FILTERS, NO_TAG, NOTE_CONTENT_LABELS, type NoteContent, type NoteFilters, type NoteKind, type NotePin } from '$lib/logic/notes/NoteFilters';

/*
 * The filters kept for Notes (data/settings/SavedNoteFilters.kt), in the settings under the phone's key, so a backup moves
 * them between the two.
 */

/** The key they are saved under. */
export const SAVED_NOTE_FILTERS = 'savedNoteFilters';

/** A set of Notes' filters kept under a [name]. The space and the project aren't in it: those shown stay. */
export interface SavedNoteFilter {
	id: string;
	name: string;
	filters: NoteFilters;
}

/** Every filter kept, in the order they were made; a name is there once, whatever its case. */
export type SavedNoteFilters = readonly SavedNoteFilter[];

const same = (a: string, b: string) => a.toLowerCase() === b.toLowerCase();

/**
 * [all] with [filter], in the place of the one with its id or else of the one with its name, or at [at] when it is new. A
 * blank name changes nothing.
 */
export function withFilter(all: SavedNoteFilters, filter: SavedNoteFilter, at: number = all.length): SavedNoteFilters {
	const kept: SavedNoteFilter = { ...filter, name: filter.name.trim(), filters: { ...filter.filters, project: null } };
	if (kept.name === '') return all;
	const byId = all.findIndex((f) => f.id === kept.id);
	const place = byId >= 0 ? byId : all.findIndex((f) => same(f.name, kept.name));
	const next = [...all];
	if (place >= 0) next[place] = kept;
	else next.splice(Math.min(Math.max(at, 0), all.length), 0, kept);
	return next.filter((f) => f === kept || !same(f.name, kept.name));
}

export function withoutFilter(all: SavedNoteFilters, id: string): SavedNoteFilters {
	return all.filter((f) => f.id !== id);
}

/** As saved: a tag that is any is left out, "no tags" is an empty one. */
export function encodeSavedFilters(all: SavedNoteFilters): string {
	return JSON.stringify(
		all.map(({ id, name, filters: f }) => ({ id, name, kind: f.kind, pin: f.pin, ...(f.tag == null ? {} : { tag: f.tag }), content: f.content }))
	);
}

// a filter kept on lists, a kind of their own once, lets through the notes, where they are now
const KINDS: NoteKind[] = ['Any', 'Text', 'Bookmarks'];
const PINS: NotePin[] = ['Any', 'Pinned', 'Unpinned'];
const CONTENTS = Object.keys(NOTE_CONTENT_LABELS) as NoteContent[];
const oneOf = <T extends string>(choices: T[], v: unknown): T => choices.find((c) => c === v) ?? choices[0];

/** What [encodeSavedFilters] wrote; a filter that can't be read is left out, a choice this version doesn't know counts as any. */
export function readSavedFilters(text: string | null | undefined): SavedNoteFilters {
	let array: unknown;
	try {
		array = JSON.parse(text || '[]');
	} catch {
		return [];
	}
	if (!Array.isArray(array)) return [];
	return array.reduce<SavedNoteFilters>((read, v, i) => {
		if (v == null || typeof v !== 'object' || Array.isArray(v)) return read;
		const o = v as Record<string, unknown>;
		const filters: NoteFilters = {
			...NO_NOTE_FILTERS,
			kind: o.kind === 'Lists' ? 'Text' : oneOf(KINDS, o.kind),
			pin: oneOf(PINS, o.pin),
			tag: typeof o.tag === 'string' ? o.tag : null,
			content: oneOf(CONTENTS, o.content)
		};
		// one without an id has the same one each time it is read: what is done to it finds it again
		const id = typeof o.id === 'string' && o.id !== '' ? o.id : `unnamed-${i}`;
		return withFilter(read, { id, name: typeof o.name === 'string' ? o.name : '', filters });
	}, []);
}

/** Whether [a] and [b] let the same notes through, whatever project is shown. */
export function sameFilters(a: NoteFilters, b: NoteFilters): boolean {
	return a.kind === b.kind && a.pin === b.pin && a.content === b.content && (a.tag == null ? b.tag == null : b.tag != null && same(a.tag, b.tag));
}

/** Whether [f] has something to find here: a filter on a tag none of the [tags] has isn't shown. */
export function appliesHere(f: SavedNoteFilter, tags: string[]): boolean {
	const tag = f.filters.tag;
	return tag == null || tag === NO_TAG || tags.some((t) => same(t, tag));
}

const KIND_NAMES: Record<NoteKind, string> = { Any: '', Text: 'Notes', Bookmarks: 'Bookmarks' };
const PIN_NAMES: Record<NotePin, string> = { Any: '', Pinned: 'Pinned', Unpinned: 'Not pinned' };

/** What a filter could be called, from what it lets through: "Notes · #shopping". */
export function suggestedName(f: NoteFilters): string {
	const tag = f.tag == null ? '' : f.tag === NO_TAG ? 'No tags' : `#${f.tag}`;
	return [KIND_NAMES[f.kind], PIN_NAMES[f.pin], tag, f.content === 'Any' ? '' : NOTE_CONTENT_LABELS[f.content]].filter(Boolean).join(' · ');
}
