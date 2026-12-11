import { describe, expect, it } from 'vitest';
import { NO_NOTE_FILTERS, NO_TAG, type NoteFilters } from '$lib/logic/notes/NoteFilters';
import {
	appliesHere,
	encodeSavedFilters,
	readSavedFilters,
	sameFilters,
	suggestedName,
	withFilter,
	withoutFilter,
	type SavedNoteFilter
} from './SavedNoteFilters';

const filter = (id: string, name: string, f: Partial<NoteFilters>): SavedNoteFilter => ({ id, name, filters: { ...NO_NOTE_FILTERS, ...f } });
const shopping = filter('1', 'Shopping', { kind: 'Text', tag: 'shopping' });
const open = filter('2', 'To finish', { pin: 'Pinned', content: 'Open' });
const both = withFilter(withFilter([], shopping), open);

// the cases of SavedNoteFiltersTest.kt
describe('the filters kept for Notes', () => {
	it('are read back as they were', () => {
		const all = withFilter(both, filter('3', 'Untagged', { tag: NO_TAG }));
		expect(readSavedFilters(encodeSavedFilters(all))).toEqual(all);
	});

	it('leave out what can’t be read', () => {
		expect(readSavedFilters(null)).toEqual([]);
		expect(readSavedFilters('not json')).toEqual([]);
		expect(readSavedFilters('{"id":"1"}')).toEqual([]);
		// a kind of a later version counts as any; a filter with no name isn't one
		expect(readSavedFilters('[{"id":"9","name":"New","kind":"Drawings","tag":"x"},{"id":"8","name":" "},3]')).toEqual([filter('9', 'New', { tag: 'x' })]);
		// lists, a kind of their own once, are among the notes
		expect(readSavedFilters('[{"id":"1","name":"Shopping","kind":"Lists","tag":"shopping"}]')).toEqual([shopping]);
	});

	it('don’t keep the project', () => {
		expect(withFilter([], { ...shopping, filters: { ...shopping.filters, project: 'p' } })[0].filters.project).toBeNull();
	});

	it('have a name once, and a blank one changes nothing', () => {
		const again = filter('7', ' shopping ', { tag: 'food' });
		expect(withFilter(both, again).map((f) => [f.name, f.filters.tag])).toEqual([
			['shopping', 'food'],
			['To finish', null]
		]);
		expect(withFilter(both, filter('8', '  ', { tag: 'food' }))).toEqual(both);
	});

	it('keep their place renamed, and go back to it once deleted', () => {
		expect(withFilter(both, { ...shopping, name: 'Food' }).map((f) => f.name)).toEqual(['Food', 'To finish']);
		const without = withoutFilter(both, '1');
		expect(without.map((f) => f.name)).toEqual(['To finish']);
		expect(withFilter(without, shopping, 0)).toEqual(both);
	});

	it('are applied whatever the project, and not shown where no note has their tag', () => {
		expect(sameFilters(shopping.filters, { ...shopping.filters, project: 'p', tag: 'Shopping' })).toBe(true);
		expect(sameFilters(shopping.filters, { ...shopping.filters, tag: null })).toBe(false);
		expect(appliesHere(shopping, ['Shopping'])).toBe(true);
		expect(appliesHere(shopping, ['food'])).toBe(false);
		expect(appliesHere(open, [])).toBe(true);
		expect(appliesHere(filter('3', 'Untagged', { tag: NO_TAG }), [])).toBe(true);
	});

	it('are called after what they let through, unless told', () => {
		expect(suggestedName(shopping.filters)).toBe('Notes · #shopping');
		expect(suggestedName(open.filters)).toBe('Pinned · With unchecked items');
		expect(suggestedName(NO_NOTE_FILTERS)).toBe('');
	});
});
