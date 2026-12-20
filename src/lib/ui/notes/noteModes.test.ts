import { beforeEach, describe, expect, it } from 'vitest';
import { FIRST_MODE, MODES_KEY, forgetModes, keepMode, readMode } from './noteModes';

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
	it('is written, Live, until one is chosen', () => {
		expect(FIRST_MODE).toEqual({ locked: false, writing: 'live' });
		expect(readMode('a')).toEqual(FIRST_MODE);
	});

	it('keeps the one chosen for each note, and forgets it with the note or with Erase', () => {
		keepMode('a', { locked: false, writing: 'markdown' });
		keepMode('b', { locked: true, writing: 'live' });
		expect(readMode('a')).toEqual({ locked: false, writing: 'markdown' });
		expect(readMode('b')).toEqual({ locked: true, writing: 'live' });
		forgetModes('a');
		expect(readMode('a')).toEqual(FIRST_MODE);
		forgetModes();
		expect(store.has(MODES_KEY)).toBe(false);
	});

	it('takes what it can’t read as never chosen', () => {
		store.set(MODES_KEY, JSON.stringify({ a: ['x', 'l', 1], b: [1, 'q', 1] }));
		expect(readMode('a')).toEqual(FIRST_MODE);
		expect(readMode('b')).toEqual(FIRST_MODE);
		store.set(MODES_KEY, 'not json');
		expect(readMode('a')).toEqual(FIRST_MODE);
	});
});
