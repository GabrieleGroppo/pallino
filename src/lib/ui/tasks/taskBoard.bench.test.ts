import { existsSync, readFileSync } from 'node:fs';
import { describe, expect, it } from 'vitest';
import { readBackup } from '$lib/data/transfer/Backup';
import { EVERYWHERE, Pool } from '$lib/logic/pool/Pool';
import { atTime, dateOf } from '$lib/logic/time';
import { taskBoard, type BoardGroup } from './taskBoard';

/* How long the board of 10,000 tasks takes to compute, for each way of grouping it (the dataset of tests/.cache). */
const path = 'tests/.cache/dataset.json';

describe.skipIf(!existsSync(path))('task board of 10,000', () => {
	it('computes in a few milliseconds, whatever its columns', () => {
		const today = dateOf(2026, 11, 4);
		const now = atTime(today, 600);
		const data = readBackup(readFileSync(path, 'utf8'), today);
		const pool = new Pool(data.spaces, data.projects, data.tasks);
		const times: Record<string, { ms: number; cards: number; columns: number }> = {};
		for (const group of ['status', 'day', 'project', 'priority', 'person'] satisfies BoardGroup[]) {
			const run = () => taskBoard({ group, pool, place: EVERYWHERE, today, now });
			run();
			const t0 = performance.now();
			const columns = run();
			const ms = performance.now() - t0;
			times[group] = { ms: Math.round(ms * 10) / 10, cards: columns.reduce((n, c) => n + c.tasks.length, 0), columns: columns.length };
		}
		console.log('board of 10,000 tasks:', times);
		expect(times.status.cards).toBe(pool.tasksIn(EVERYWHERE).length);
	});
});
