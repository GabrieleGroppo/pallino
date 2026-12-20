import { describe, expect, it } from 'vitest';
import type { NoteId, SpaceId, TaskId } from '$lib/data/ids';
import { NO_HABIT, type Task } from '$lib/data/tasks/Task';
import { parseIsoDate } from '$lib/logic/time';
import { readNoteData, readTaskData, writeNoteData, writeTaskData } from './DataCodecs';
import { SpaceWho } from './SpaceWho';

/* `data` of notes and tasks as DATA.md has it (the app's NoteDataCodecTest, TaskDataCodecTest), and `who`. */

const task: Task = {
	id: 't' as TaskId,
	space: 's' as SpaceId,
	title: 'Scrivere il capitolo 2',
	desc: 'con le figure',
	day: parseIsoDate('2026-11-17'),
	time: '5:00 PM',
	deadline: null,
	deadlineTime: '',
	prio: 2,
	durationMinutes: 90,
	tags: ['tesi'],
	who: 'me',
	location: 'Biblioteca',
	done: false,
	started: true,
	noteId: 'n' as NoteId,
	parentId: null,
	projectId: null,
	reminders: [{ kind: 'before', minutes: 30 }],
	recurrence: { unit: 'Week', interval: 2, fromCompletion: false, anchorDay: null },
	habit: { ...NO_HABIT, total: 3, streak: 2, best: 2, lastCompleted: parseIsoDate('2026-11-10') },
	source: ''
};

describe('task data', () => {
	it('goes with the names of the backups and ISO days, and comes back the same', () => {
		const data = writeTaskData(task, 'membership-id', null);
		expect(data).toMatchObject({
			schema: 1,
			title: 'Scrivere il capitolo 2',
			due: '2026-11-17',
			deadline: null,
			prio: 2,
			durationMinutes: 90,
			who: 'membership-id',
			reminders: ['before 30'],
			recurrence: { unit: 'Week', interval: 2, fromCompletion: false, anchorDay: null },
			habit: { total: 3, streak: 2, best: 2, lastCompleted: '2026-11-10', lastScheduled: null }
		});
		const back = readTaskData(JSON.parse(JSON.stringify(data)), { ...task, title: '', who: '' });
		expect({ ...back, who: task.who }).toEqual(task);
	});

	it('what a newer client wrote goes back as it came; what is missing or odd is its default', () => {
		const data = writeTaskData(task, '', { future: { x: 1 }, title: 'old' });
		expect(data.future).toEqual({ x: 1 });
		expect(data.title).toBe('Scrivere il capitolo 2');
		const odd = readTaskData({ prio: 9, durationMinutes: 99999, done: 'yes', tags: ['a', 3], due: 'tomorrow', recurrence: { unit: 'Fortnight' } }, task);
		expect(odd).toMatchObject({ prio: 4, durationMinutes: null, done: false, tags: ['a'], day: null, recurrence: null, title: '', habit: NO_HABIT });
	});
});

describe('note data', () => {
	it('header only, over what came; an unknown type is a note, three tags at most', () => {
		const data = writeNoteData({ type: 'template', pinned: true, archived: false, tags: ['a'], createdAt: '2026-10-01T08:00:00Z' }, { color: 'blue' });
		expect(data).toEqual({ color: 'blue', schema: 1, type: 'template', pinned: true, archived: false, tags: ['a'], created_at: '2026-10-01T08:00:00Z' });
		expect(readNoteData({ type: 'drawing', tags: ['a', 'b', 'c', 'd'], pinned: 1, created_at: 'never' })).toEqual({
			type: 'note',
			pinned: false,
			archived: false,
			tags: ['a', 'b', 'c'],
			createdAt: null
		});
	});
});

describe('who', () => {
	const who = new SpaceWho('aaaaaaaa-0000-4000-8000-000000000001', [
		{ id: 'aaaaaaaa-0000-4000-8000-000000000001', name: 'Gabriele', role: 'owner' },
		{ id: 'aaaaaaaa-0000-4000-8000-000000000002', name: 'Anna', role: 'member' },
		{ id: 'aaaaaaaa-0000-4000-8000-000000000003', name: 'Luca', role: 'left' }
	]);

	it('"me" never travels: it is this account’s membership, and comes back as "me"', () => {
		expect(who.wire('me')).toBe('aaaaaaaa-0000-4000-8000-000000000001');
		expect(who.here('AAAAAAAA-0000-4000-8000-000000000001')).toBe('me');
	});

	it('a member by name is their membership; a stranger’s membership is nobody; a name stays a name', () => {
		expect(who.wire('anna')).toBe('aaaaaaaa-0000-4000-8000-000000000002');
		expect(who.here('aaaaaaaa-0000-4000-8000-000000000003')).toBe('Luca');
		expect(who.here('bbbbbbbb-0000-4000-8000-000000000009')).toBe('');
		expect(who.wire('Marco')).toBe('Marco');
		expect(who.here('Marco')).toBe('Marco');
		expect(new SpaceWho(null, []).wire('me')).toBeNull();
	});
});
