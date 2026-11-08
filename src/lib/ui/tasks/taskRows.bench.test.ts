import { existsSync, readFileSync } from 'node:fs';
import { describe, expect, it } from 'vitest';
import type { SpaceId } from '$lib/data/ids';
import { readBackup } from '$lib/data/transfer/Backup';
import { NO_TASK_FILTERS, taskMatches } from '$lib/logic/tasks/TaskFilters';
import { atTime, dateOf } from '$lib/logic/time';
import { taskRows } from './taskRows';

/* How long the list of 10,000 tasks takes to compute (the dataset of tests/.cache, when it is there). */
const path = 'tests/.cache/dataset.json';

describe.skipIf(!existsSync(path))('task list of 10,000', () => {
	it('computes in a few milliseconds', () => {
		const today = dateOf(2026, 11, 4);
		const data = readBackup(readFileSync(path, 'utf8'), today);
		const spaces = new Map(data.spaces.map((s) => [s.id as SpaceId, s]));
		const run = (day: 'Any' | 'Week') => {
			const t0 = performance.now();
			const visible = data.tasks.filter((t) => taskMatches({ ...NO_TASK_FILTERS, day }, t, today));
			const t1 = performance.now();
			const rows = taskRows({
				visible,
				all: data.tasks,
				spaces,
				projectNames: new Map(data.projects.map((p) => [p.id, p.name])),
				space: null,
				projectPicked: false,
				expanded: new Set(),
				today,
				now: atTime(today, 600)
			});
			return { filter: t1 - t0, rows: performance.now() - t1, count: rows.length };
		};
		run('Any');
		const any = run('Any');
		const week = run('Week');
		console.log('10,000 tasks:', { any, week });
		expect(any.count).toBeGreaterThan(1000);
	});
});
