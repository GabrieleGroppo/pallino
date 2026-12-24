import { describe, expect, it } from 'vitest';
import type { NoteId, SpaceId, TaskId } from '$lib/data/ids';
import { spaceStatements } from '$lib/data/spaces/local/SqliteSpaceRepository';
import { emptyTask } from '$lib/data/tasks/Task';
import { allRows } from './allRows';
import { NOTE_HEADER_COLUMNS, NOTE_HEADER_SELECT, TASK_SELECT, TASK_SELECT_COLUMNS, insertNote, insertTask } from './codecs';
import { memoryDatabase } from './testing/memoryDatabase';
import { memoryDb, run } from './testing/memoryDb';

const space = 'test' as SpaceId;
const HARD = ['plain', 'with "quotes" and \\ and /', 'two\nlines\tand a tab', '{"json": [1, null]}', '[1]', 'null', '', 'Città 🙂 \u2028 ﷽', '1e5', "it's"];

describe('every row in one go', () => {
	it('gives what reading them one by one gives, in the same order', async () => {
		const sql = await memoryDb();
		run(sql, spaceStatements({ id: space, name: 'Test', palette: 1, prompt: '', people: [] }, 0));
		HARD.forEach((text, i) => {
			// the last one first: their order is the position's, not the one they were written in
			const position = HARD.length - i;
			run(sql, [
				...insertTask(
					{
						...emptyTask(space), id: `t${i}` as TaskId, title: text, desc: text, tags: [text, 'b'], day: i % 2 ? i : null, prio: 1 + (i % 4), done: i % 3 === 0,
						reminders: i % 2 ? [{ kind: 'at', time: 29_000_000 + i }, { kind: 'before', minutes: 10 }] : []
					},
					position
				),
				...insertNote({ id: `n${i}` as NoteId, title: text, space, body: `${text}\n- [ ] a\n- [x] b`, type: 'note', pinned: i === 1, tags: [text], archived: i === 2, projectId: null, createdAt: i ? `2026-11-0${(i % 9) + 1}T10:00:00` : null }, position)
			]);
		});
		const db = memoryDatabase(sql);
		for (const [select, columns] of [[`${TASK_SELECT} ORDER BY t.position`, TASK_SELECT_COLUMNS], [`${NOTE_HEADER_SELECT} ORDER BY n.position`, NOTE_HEADER_COLUMNS]] as const) {
			const oneByOne = await db.query(select);
			expect(oneByOne.columns).toHaveLength(columns);
			expect(oneByOne.rows).toHaveLength(HARD.length);
			expect(await allRows(db, select, columns)).toEqual(oneByOne.rows);
		}
	});

	it('gives none when there are none', async () => {
		expect(await allRows(memoryDatabase(await memoryDb()), `${TASK_SELECT} ORDER BY t.position`, TASK_SELECT_COLUMNS)).toEqual([]);
	});
});
