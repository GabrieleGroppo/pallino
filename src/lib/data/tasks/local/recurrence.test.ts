import { afterEach, describe, expect, it, vi } from 'vitest';
import type { NoteId, SpaceId, TaskId } from '$lib/data/ids';
import { LocalStore } from '$lib/data/local/LocalStore';
import { insertNote, insertTask } from '$lib/data/local/codecs';
import { memoryDb, run } from '$lib/data/local/testing/memoryDb';
import { memoryDatabase } from '$lib/data/local/testing/memoryDatabase';
import { SqliteProjectRepository } from '$lib/data/projects/local/SqliteProjectRepository';
import { SqliteSpaceRepository, spaceStatements } from '$lib/data/spaces/local/SqliteSpaceRepository';
import { dayClock } from '$lib/data/time/Clock';
import { activeCore } from '$lib/logic/add/activeCore.svelte';
import { kotlinCore } from '$lib/logic/add/kotlinCore';
import { webCore } from '$lib/logic/add/TaskCore';
import { recurrence } from '$lib/logic/tasks/recurrence';
import { dateOf } from '$lib/logic/time';
import { emptyTask, type Reminder } from '../Task';
import { SqliteTaskRepository } from './SqliteTaskRepository';

const space = 'test' as SpaceId;
const jan = dateOf(2027, 1, 31);
const feb = dateOf(2027, 2, 28);
const clock = dayClock(jan);

async function fixture() {
	const sql = await memoryDb();
	const noteId = 'note' as NoteId;
	run(sql, [
		...spaceStatements({ id: space, name: 'Test', palette: 1, prompt: '', people: [] }, 0),
		...insertNote({
			id: noteId, title: 'Source', space, body: 'Parent', type: 'note', pinned: false, tags: [],
			archived: false, projectId: null, createdAt: null
		}, 0)
	]);
	const db = memoryDatabase(sql);
	const store = new LocalStore(db, clock);
	const repo = new SqliteTaskRepository(store, new SqliteProjectRepository(store), new SqliteSpaceRepository(store));
	const read = () => new LocalStore(db, clock).tasks.current();
	const reminders: Reminder[] = [{ kind: 'at', time: jan * 1440 + 540 }, { kind: 'before', minutes: 60 }];
	const parent = await repo.add({
		...emptyTask(space), title: 'Parent', day: jan, started: true, recurrence: recurrence('Month'),
		reminders, noteId, source: 'Parent', tags: ['month'], deadline: jan + 4
	}, 'Demo');
	const child = { ...emptyTask(space), parentId: parent.id, reminders };
	const dated = await repo.add({ ...child, title: 'Dated', started: true, day: jan - 1 });
	const undated = await repo.add({ ...child, title: 'Undated', done: true });
	const daily = await repo.add({ ...child, title: 'Independent', day: jan, recurrence: recurrence('Day') });
	const before = await read();
	const transaction = vi.spyOn(db, 'transaction');
	return { sql, db, read, repo, parent, dated, undated, daily, before, transaction };
}

afterEach(() => activeCore.use(webCore));

describe.each([webCore, kotlinCore])('$name on SQLite', core => {
	it('writes a mixed tree once, preserving links and deadlines, then undoes all changes in one transaction', async ({ onTestFinished }) => {
		activeCore.use(core);
		const { sql, read, repo, parent, dated, undated, daily, before, transaction } = await fixture();
		onTestFinished(() => sql.close());
		expect(parent.projectId).toBeTruthy();
		await repo.completeTree(parent.id);
		expect(transaction).toHaveBeenCalledTimes(1);
		const after = await read();
		expect(after).toHaveLength(4);
		expect(after.every(t => !t.done && !t.started && t.projectId === parent.projectId)).toBe(true);
		for (const t of after) expect(t.reminders).toEqual([{ kind: 'before', minutes: 60 }]);
		expect(after.find(t => t.id === parent.id)).toMatchObject({
			day: feb, recurrence: { anchorDay: 31 }, habit: { total: 1, streak: 1 },
			noteId: parent.noteId, source: 'Parent', deadline: jan + 4, tags: ['month']
		});
		expect(after.find(t => t.id === dated.id)?.day).toBe(feb - 1);
		expect(after.find(t => t.id === undated.id)?.day).toBeNull();
		expect(after.find(t => t.id === daily.id)).toMatchObject({ day: jan + 1, habit: { total: 1 } });
		await repo.restore(before);
		expect(transaction).toHaveBeenCalledTimes(2);
		expect(await read()).toEqual(before);
		expect(activeCore.current).toBe(core);
	});

	it('rolls back earlier child updates on a parent write failure and never retries a write', async ({ onTestFinished }) => {
		activeCore.use(core);
		const { sql, read, repo, parent, before, transaction } = await fixture();
		onTestFinished(() => sql.close());
		sql.exec(`CREATE TEMP TRIGGER fail_completion BEFORE UPDATE ON tasks
			WHEN NEW.title = 'Parent' AND EXISTS (SELECT 1 FROM tasks WHERE title = 'Dated' AND started = 0)
			BEGIN SELECT RAISE(ABORT, 'parent update aborted'); END;`);
		await expect(repo.completeTree(parent.id)).rejects.toThrow(/parent update aborted/);
		expect(await read()).toEqual(before);
		expect(transaction).toHaveBeenCalledTimes(1);
		expect(activeCore.current).toBe(core);
		sql.exec('DROP TRIGGER fail_completion');
		await repo.completeTree(parent.id);
		expect((await read()).find(t => t.id === parent.id)).toMatchObject({ day: feb, habit: { total: 1 } });
	});

	it('keeps an independent child untouched on a single completion, reanchors only on explicit rescheduling', async ({ onTestFinished }) => {
		activeCore.use(core);
		const { sql, read, repo, parent, daily, before } = await fixture();
		onTestFinished(() => sql.close());
		await repo.toggle(parent.id);
		const after = await read();
		expect(after.find(t => t.id === daily.id)).toEqual(before.find(t => t.id === daily.id));
		await repo.update({ ...after.find(t => t.id === parent.id)!, title: 'Edited' });
		await repo.toggle(parent.id);
		const march = (await read()).find(t => t.id === parent.id)!;
		expect(march.day).toBe(dateOf(2027, 3, 31));
		await repo.update({ ...march, day: dateOf(2027, 4, 17) });
		await repo.toggle(parent.id);
		expect((await read()).find(t => t.id === parent.id)).toMatchObject({
			day: dateOf(2027, 5, 17), recurrence: { anchorDay: 17 }
		});
		expect(activeCore.current).toBe(core);
	});

	// Opt in to the full database workload. The normal suite always checks the 10,000-row calculation.
	if (process.env.PALLINO_RECURRENCE_STRESS === '1') {
		it('persists and restores 10,000 rows, including their reminders, in two transactions', async ({ onTestFinished }) => {
			activeCore.use(core);
			const { sql, db, read, repo, parent, transaction } = await fixture();
			onTestFinished(() => sql.close());
			const batch = Array.from({ length: 9996 }, (_, i) => ({
				...emptyTask(space), id: ('batch-' + i) as TaskId, title: 'Batch', parentId: parent.id,
				day: jan, started: true, reminders: parent.reminders, recurrence: i % 2 ? null : recurrence('Day')
			}));
			await db.transaction(batch.flatMap((t, i) => insertTask(t, i + 1)));
			transaction.mockClear();
			const before = await read();
			expect(before).toHaveLength(10_000);
			await repo.completeTree(parent.id);
			expect(transaction).toHaveBeenCalledTimes(1);
			const after = await read();
			expect(new Set(after.map(t => t.id)).size).toBe(10_000);
			const changed = after.filter(t => t.title === 'Batch');
			expect(changed.filter(t => t.day === jan + 1 && t.habit.total === 1)).toHaveLength(4998);
			expect(changed.filter(t => t.day === feb && t.habit.total === 0)).toHaveLength(4998);
			expect(changed.every(t => !t.started && !t.done && t.reminders.length === 1 && t.reminders[0].kind === 'before')).toBe(true);
			await repo.restore(before);
			expect(transaction).toHaveBeenCalledTimes(2);
			expect(await read()).toEqual(before);
			expect(activeCore.current).toBe(core);
		}, 120_000);
	}
});
