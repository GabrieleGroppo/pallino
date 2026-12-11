import { beforeEach, describe, expect, it } from 'vitest';
import { MODES_KEY, forgetModes, keepMode, modeOf, readMode } from './noteModes';

const store = new Map<string, string>();
beforeEach(() => {
	store.clear();
	(globalThis as { localStorage?: unknown }).localStorage = {
		getItem: (k: string) => store.get(k) ?? null,
		setItem: (k: string, v: string) => void store.set(k, v),
		removeItem: (k: string) => void store.delete(k)
	};
});

describe('how a note is shown (NoteModeRepository)', () => {
	it('is its kind’s until one is chosen: bookmarks locked, the rest written, Live (a list made before too, a note now)', () => {
		expect(modeOf('note')).toEqual({ locked: false, writing: 'live' });
		expect(modeOf('template')).toEqual({ locked: false, writing: 'live' });
		expect(modeOf('list')).toEqual({ locked: false, writing: 'live' });
		expect(readMode('b', 'bookmark')).toEqual({ locked: true, writing: 'live' });
	});

	it('keeps the one chosen for each note, and forgets it with the note or with Erase', () => {
		keepMode('a', { locked: false, writing: 'markdown' });
		keepMode('b', { locked: true, writing: 'live' });
		expect(readMode('a', 'note')).toEqual({ locked: false, writing: 'markdown' });
		expect(readMode('b', 'note')).toEqual({ locked: true, writing: 'live' });
		forgetModes('a');
		expect(readMode('a', 'bookmark')).toEqual({ locked: true, writing: 'live' });
		forgetModes();
		expect(store.has(MODES_KEY)).toBe(false);
	});

	it('takes what it can’t read as never chosen', () => {
		store.set(MODES_KEY, JSON.stringify({ a: ['x', 'l', 1], b: [1, 'q', 1] }));
		expect(readMode('a', 'note')).toEqual(modeOf('note'));
		expect(readMode('b', 'note')).toEqual(modeOf('note'));
		store.set(MODES_KEY, 'not json');
		expect(readMode('a', 'list')).toEqual(modeOf('list'));
	});
});
