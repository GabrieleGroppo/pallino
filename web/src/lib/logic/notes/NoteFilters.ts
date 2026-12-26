import type { NoteHeader } from '$lib/data/notes/Note';

/*
 * Port of logic/NoteFilters.kt. The to-dos of a note are counted where its text is, as it is saved (NoteHeader.todoTotal),
 * so a list never reads the texts for them.
 */

/** Empty is a deliberate "no tags" choice; null means any. */
export const NO_TAG = '';

export type NoteContent = 'Any' | 'Checklist' | 'Open' | 'Done' | 'NoChecklist';

export const NOTE_CONTENT_LABELS: Record<NoteContent, string> = {
	Any: 'Any',
	Checklist: 'With a checklist',
	Open: 'With something to do',
	Done: 'All done',
	NoChecklist: 'No checklist'
};

/** What the notes can be narrowed to, besides a space and a project. A [tag] comes only from filters kept before. */
export interface NoteFilters {
	content: NoteContent;
	tag: string | null;
}

export const NO_NOTE_FILTERS: NoteFilters = { content: 'Any', tag: null };

type Todos = Pick<NoteHeader, 'todoDone' | 'todoTotal'>;

export function contentMatches(c: NoteContent, { todoDone: done, todoTotal: all }: Todos): boolean {
	return { Any: true, Checklist: all > 0, Open: done < all, Done: all > 0 && done === all, NoChecklist: all === 0 }[c];
}

const sameTag = (a: string | null, b: string | null) => (a == null ? b == null : b != null && a.toLowerCase() === b.toLowerCase());

export function noteMatches(f: NoteFilters, note: Todos & Pick<NoteHeader, 'filterTags'>): boolean {
	if (!contentMatches(f.content, note)) return false;
	if (f.tag == null) return true;
	return f.tag === NO_TAG ? note.filterTags.length === 0 : note.filterTags.some((t) => sameTag(t, f.tag));
}

export const anyNoteFilter = (f: NoteFilters) => f.tag != null || f.content !== 'Any';

/** Whether [a] and [b] let the same notes through. */
export const sameNoteFilters = (a: NoteFilters, b: NoteFilters) => a.content === b.content && sameTag(a.tag, b.tag);

export const tagLabel = (tag: string) => (tag === NO_TAG ? 'No tags' : `#${tag}`);

/** What the filters could be called, from what they let through. */
export function suggestedName(f: NoteFilters): string {
	return [f.tag == null ? '' : tagLabel(f.tag), f.content === 'Any' ? '' : NOTE_CONTENT_LABELS[f.content]].filter(Boolean).join(' · ');
}
