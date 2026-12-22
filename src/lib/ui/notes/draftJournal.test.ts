import { describe, expect, it } from 'vitest';
import { DRAFTS_KEY, draftFate, dropDraft, keepDraft, readDrafts, textHash, type NoteDraft } from './draftJournal';

/** A Storage in memory, as localStorage behaves; [full] refuses every write, as a full one does. */
function memoryStorage(full = false): Storage {
	const m = new Map<string, string>();
	return {
		get length() {
			return m.size;
		},
		clear: () => m.clear(),
		getItem: (k) => m.get(k) ?? null,
		key: (i) => [...m.keys()][i] ?? null,
		removeItem: (k) => void m.delete(k),
		setItem: (k, v) => {
			if (full) throw new DOMException('full', 'QuotaExceededError');
			m.set(k, String(v));
		}
	};
}

const BEFORE = { title: 'Passport', body: 'Renew it.' };
const draft = (over: Partial<NoteDraft> = {}): NoteDraft => ({
	title: 'Passport',
	body: 'Renew it.\nTyped last',
	baseTitle: BEFORE.title,
	baseBody: textHash(BEFORE.body),
	at: 1,
	...over
});

describe('a draft written down as the page went', () => {
	it('is written into its note when the note is as the draft found it: the save never landed', () => {
		expect(draftFate(draft(), BEFORE)).toBe('write');
	});

	it('is let go when the note has it already: the save landed', () => {
		expect(draftFate(draft(), { title: 'Passport', body: 'Renew it.\nTyped last' })).toBe('saved');
	});

	it('recovers the last keys if the previous save landed while the tab closed', () => {
		const store = memoryStorage();
		const middle = { title: 'Passport', body: 'Renew it. Typed' };
		keepDraft(store, 'n', draft({ pending: { title: middle.title, hash: textHash(middle.body) } }));
		const d = readDrafts(store).n;
		expect(draftFate(d, BEFORE)).toBe('write');
		expect(draftFate(d, middle)).toBe('write');
		expect(draftFate(d, { ...middle, title: 'Different' })).toBe('older');
		expect(draftFate(d, { ...middle, body: 'Another tab' })).toBe('older');
	});

	it('never takes the place of something newer: the note changed another way since', () => {
		expect(draftFate(draft(), { title: 'Passport', body: 'Renew it. Written on the phone.' })).toBe('older');
		expect(draftFate(draft(), { title: 'Renamed', body: BEFORE.body })).toBe('older');
	});

	it('is joined with something newer when it says what it started from', () => {
		expect(draftFate(draft({ base: BEFORE.body }), { title: 'Passport', body: 'Renew it. Written on the phone.' })).toBe('join');
		expect(draftFate(draft({ base: BEFORE.body }), BEFORE)).toBe('write');
		const store = memoryStorage();
		keepDraft(store, 'n', draft({ base: BEFORE.body }));
		expect(readDrafts(store).n.base).toBe(BEFORE.body);
	});

	it('gives up what it started from, never what is written, when there is no room for both', () => {
		const store = memoryStorage();
		const small = { ...store, getItem: store.getItem, removeItem: store.removeItem, setItem: (k: string, v: string) => {
			if (v.length > 1500) throw new DOMException('full', 'QuotaExceededError');
			store.setItem(k, v);
		} } as Storage;
		expect(keepDraft(small, 'n', draft({ base: 'x'.repeat(1400), body: 'y'.repeat(1000) }))).toBe(true);
		expect(readDrafts(small).n.body).toBe('y'.repeat(1000));
		expect(readDrafts(small).n.base).toBeUndefined();
	});

	it('has nowhere to go once its note is deleted', () => {
		expect(draftFate(draft(), null)).toBe('gone');
	});

	it('tells texts apart by a hash with their length, the same for the same text', () => {
		expect(textHash('abc')).toBe(textHash('abc'));
		expect(textHash('abc')).not.toBe(textHash('abd'));
		expect(textHash('')).toMatch(/^0:/);
		expect(textHash('x'.repeat(150_000))).toMatch(/^150000:/);
	});
});

describe('the journal', () => {
	it('keeps one draft per note, the newest, and lets it go only as it was saved', () => {
		const s = memoryStorage();
		keepDraft(s, 'n1', draft());
		keepDraft(s, 'n2', draft({ body: 'Other' }));
		keepDraft(s, 'n1', draft({ body: 'Newer' }));
		expect(Object.keys(readDrafts(s))).toEqual(['n1', 'n2']);
		expect(readDrafts(s).n1.body).toBe('Newer');
		// a save of the older text doesn't take the newer draft away
		dropDraft(s, 'n1', { title: 'Passport', body: 'Renew it.\nTyped last' });
		expect(readDrafts(s).n1.body).toBe('Newer');
		dropDraft(s, 'n1', { title: 'Passport', body: 'Newer' });
		dropDraft(s, 'n2');
		expect(readDrafts(s)).toEqual({});
		expect(s.getItem(DRAFTS_KEY)).toBeNull();
	});

	it('reads nothing from what it cannot understand, and never throws', () => {
		const s = memoryStorage();
		s.setItem(DRAFTS_KEY, '{not json');
		expect(readDrafts(s)).toEqual({});
		s.setItem(DRAFTS_KEY, JSON.stringify({ n1: { title: 1 }, n2: draft() }));
		expect(Object.keys(readDrafts(s))).toEqual(['n2']);
		expect(readDrafts(null)).toEqual({});
		expect(keepDraft(memoryStorage(true), 'n1', draft())).toBe(false);
	});
});
