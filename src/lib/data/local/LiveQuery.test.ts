import { describe, expect, it } from 'vitest';
import { first, mapped } from '$lib/data/Flow';
import type { Database } from './Database';
import { LiveQuery } from './LiveQuery';

/** A table with one number, read a moment after it is asked for. */
function numberTable() {
	let saved = 1;
	const listeners = new Set<(tables: Set<string>) => void>();
	const db = { onChange: (l: (tables: Set<string>) => void) => (listeners.add(l), () => listeners.delete(l)) } as unknown as Database;
	const load = () => new Promise<number>((done) => setTimeout(() => done(saved), 5));
	const write = (n: number) => {
		saved = n;
		for (const l of [...listeners]) l(new Set(['numbers']));
	};
	return { db, load, write, listeners };
}

describe('a query that runs again when its table is written', () => {
	it('gives what was just written to a change that starts from it, not the value on the screen', async () => {
		const { db, load, write } = numberTable();
		const query = new LiveQuery(db, ['numbers'], load);
		const seen: number[] = [];
		query.subscribe((n) => seen.push(n));
		expect(await first(query)).toBe(1);
		// two in a row, each from what the one before left
		write((await first(query)) + 1);
		expect(seen).toEqual([1]);
		write((await first(query)) + 1);
		expect(await first(query)).toBe(3);
		expect(await first(mapped(query, (n) => n * 10))).toBe(30);
		expect(seen).toEqual([1, 2, 3]);
	});

	it('made for one screen, listens no more once read, and reads again the next time', async () => {
		const { db, load, write, listeners } = numberTable();
		const query = new LiveQuery(db, ['numbers'], load, undefined, false);
		expect(await first(query)).toBe(1);
		expect(listeners.size).toBe(0);
		write(5);
		expect(await first(query)).toBe(5);
		const stop = query.subscribe(() => {});
		await first(query);
		expect(listeners.size).toBe(1);
		stop();
		expect(listeners.size).toBe(0);
	});
});
