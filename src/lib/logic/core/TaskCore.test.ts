import { describe, expect, it } from 'vitest';
import contract from '../../../../core/contracts/add.json';
import type { SpaceId } from '$lib/data/ids';
import { dateOf, dayOfMoment, isoDate, parseIsoDateTime, timeOfDay } from '../time';
import { dateWordFor } from '../tasks/TaskLanguage';
import { kotlinCore as core } from './kotlinCore';
import { parseTask, taskCore } from './sharedCore';

const now = parseIsoDateTime(contract.context.localDateTime)!;
const space = contract.context.space as SpaceId;

describe('Add contract', () => {
	it('keeps reminders outside the Android minute range in the title', () => {
		const t = core.parse('Test ;2147483647m ;2147483648m ;999999999d', now).toTask(space);
		expect(t.title).toBe('Test ;2147483648m ;999999999d');
		expect(t.reminders).toEqual([{ kind: 'before', minutes: 2_147_483_647 }]);
	});

	it('round-trips the year of a picked task date and deadline', () => {
		const today = dayOfMoment(now);
		for (const day of [today - 2, today + 2, dateOf(2028, 12, 31)]) {
			const word = dateWordFor(day, today);
			const task = core.parse(`Test ${word} by ${word}`, now).toTask(space);
			expect([task.day, task.deadline]).toEqual([day, day]);
		}
	});

	it.each(contract.cases)('$text', ({ text, expected }) => {
		const t = core.parse(text, now).toTask(space);
		expect({
			title: t.title,
			day: t.day == null ? null : isoDate(t.day),
			time: t.time,
			deadline: t.deadline == null ? null : isoDate(t.deadline),
			who: t.who,
			location: t.location,
			reminderCount: t.reminders.length
		}).toEqual(expected);
	});
});

describe('no places on the web', () => {
	it.each([
		['Meet at the station tomorrow at 5pm #travel', 'Meet at the station', ['Tomorrow · 5pm', '#travel']],
		['Call @luca at home', 'Call at home', ['@Luca']],
		['Lunch at the office.', 'Lunch at the office', []],
		['at home', 'At home', []]
	])('keeps the words of %s in the title, with no chip or colour for them', (text, title, chips) => {
		const p = core.parse(text, now);
		expect(p.title).toBe(title);
		expect(p.toTask(space).title).toBe(title);
		expect(p.toTask(space).location).toBe('');
		expect(p.chips).toEqual(chips);
		expect(p.marks.some((m) => /station|home|office/.test(text.slice(m.start, m.end)))).toBe(false);
	});

	it('reads the same task as the words are typed, one at a time', () => {
		const parts = { morning: timeOfDay(7), afternoon: timeOfDay(13), evening: timeOfDay(19, 30) };
		const line = 'Meet at the station tomorrow at 5pm #travel';
		let text = '';
		for (const character of line) {
			text += character;
			const p = core.parse(text, now, parts);
			expect(p.title, text).not.toBe('Untitled task');
			expect(p.marks.some((m) => text.slice(m.start, m.end).includes('station')), text).toBe(false);
		}
	});
});

it('is the one core the app computes with, once loaded', () => {
	expect(taskCore()).toBe(core);
	expect(parseTask('Call Ada tomorrow', now).toTask(space)).toEqual(core.parse('Call Ada tomorrow', now).toTask(space));
});
