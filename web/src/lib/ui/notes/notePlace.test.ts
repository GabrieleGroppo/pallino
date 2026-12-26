import { beforeEach, describe, expect, it } from 'vitest';
import { forgetPlaces, keepPlace, mark, placeIn, readPlace } from './notePlace';

const store = new Map<string, string>();
beforeEach(() => {
	store.clear();
	(globalThis as { localStorage?: unknown }).localStorage = {
		getItem: (k: string) => store.get(k) ?? null,
		setItem: (k: string, v: string) => void store.set(k, v),
		removeItem: (k: string) => void store.delete(k)
	};
});

describe('where a note was left', () => {
	const text = ['# Title', '', 'first', 'second', 'third'];

	it('is read again as it was kept', () => {
		keepPlace('a', { line: 3, column: 2, top: 1, mark: mark('second') });
		expect(readPlace('a')).toEqual({ line: 3, column: 2, top: 1, mark: mark('second') });
		expect(readPlace('b')).toBeNull();
	});

	it('follows the line of the cursor when lines come above it', () => {
		const place = { line: 3, column: 2, top: 2, mark: mark('second') };
		expect(placeIn(place, ['new', 'also new', ...text])).toMatchObject({ line: 5, column: 2, top: 4 });
		expect(placeIn(place, text)).toMatchObject({ line: 3, top: 2 });
	});

	it('stays inside a text that got shorter', () => {
		expect(placeIn({ line: 40, column: 9, top: 30, mark: mark('gone') }, ['one', 'two'])).toMatchObject({ line: 1, column: 3, top: 1 });
		expect(placeIn({ line: 4, column: 1, top: 4, mark: '' }, [''])).toMatchObject({ line: 0, column: 0, top: 0 });
	});

	it('is let go: one note’s, the oldest over the limit, or all of them', () => {
		for (let i = 0; i < 320; i++) keepPlace(`n${i}`, { line: i, column: 0, top: 0, mark: '' });
		expect(Object.keys(JSON.parse(store.get('pallino.notePlaces')!)).length).toBe(300);
		expect(readPlace('n319')).not.toBeNull();
		forgetPlaces('n319');
		expect(readPlace('n319')).toBeNull();
		forgetPlaces();
		expect(readPlace('n318')).toBeNull();
	});

	it('is nothing when what is stored can’t be read', () => {
		store.set('pallino.notePlaces', '{"a":[1,"x"],"b":7');
		expect(readPlace('a')).toBeNull();
		store.set('pallino.notePlaces', '{"a":[1,"x",2,"m",0]}');
		expect(readPlace('a')).toBeNull();
	});
});
