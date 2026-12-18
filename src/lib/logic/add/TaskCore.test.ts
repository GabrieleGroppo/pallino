import { afterEach, describe, expect, it, vi } from 'vitest';
import contract from '../../../../core/contracts/add.json';
import type { SpaceId } from '$lib/data/ids';
import { dateOf, dayOfMoment, isoDate, parseIsoDateTime, timeOfDay } from '../time';
import { dateWordFor } from '../tasks/TaskLanguage';
import { activeCore, parseTask } from './activeCore.svelte';
import { webCore } from './TaskCore';
import { kotlinCore } from './kotlinCore';

const now = parseIsoDateTime(contract.context.localDateTime)!;
const space = contract.context.space as SpaceId;

describe.each([webCore, kotlinCore])('$name Add contract', core => {
	it('keeps reminders outside the Android minute range in the title', () => {
		const t = core.parse('Test ;2147483647m ;2147483648m ;999999999d', [], now).toTask(space);
		expect(t.title).toBe('Test ;2147483648m ;999999999d');
		expect(t.reminders).toEqual([{ kind: 'before', minutes: 2_147_483_647 }]);
	});

	it('round-trips the year of a picked task date and deadline', () => {
		const today = dayOfMoment(now);
		for (const day of [today - 2, today + 2, dateOf(2028, 12, 31)]) {
			const word = dateWordFor(day, today);
			const task = core.parse(`Test ${word} by ${word}`, [], now).toTask(space);
			expect([task.day, task.deadline]).toEqual([day, day]);
		}
	});

	it.each(contract.cases)('$text', ({ text, expected }) => {
		const t = core.parse(text, contract.context.places, now).toTask(space);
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

it.each([
	'📞 Chiamare il notaio domani sera entro venerdì !!! #docs @luca ~30m ;15m',
	'Call Ada tomorrow at 5pm at Studio (A) &office #work',
	'Correre ogni lunedì alle 7 ;20m #città'
])('same saved task, chips and highlight offsets while typing %s', line => {
	const parts = { morning: timeOfDay(7), afternoon: timeOfDay(13), evening: timeOfDay(19, 30) };
	let text = '';
	for (const character of line) {
		text += character;
		const [ts, kt] = [webCore, kotlinCore].map(core => {
			const p = core.parse(text, ['Studio (A)', 'Studio'], now, parts);
			return { task: p.toTask(space), chips: p.chips, marks: p.marks, project: p.projectToken };
		});
		expect(kt, text).toEqual(ts);
	}
});

describe('core selection', () => {
	afterEach(() => activeCore.use(webCore));

	it('runs just the active parser once per request', () => {
		const parse = vi.fn(webCore.parse);
		activeCore.use({ ...webCore, name: 'Test', parse });
		parseTask('A', [], now);
		activeCore.use(webCore);
		parseTask('AB', [], now);
		expect(parse).toHaveBeenCalledOnce();
	});

	it('preserves the input on parser failure and restores TypeScript', async () => {
		activeCore.use({ ...webCore, name: 'Broken', parse() { throw new Error('test'); } });
		expect(parseTask('Call Ada tomorrow', [], now).toTask(space))
			.toEqual(webCore.parse('Call Ada tomorrow', [], now).toTask(space));
		await Promise.resolve();
		expect(activeCore.current).toBe(webCore);
		expect(activeCore.failed).toBe('Broken');
	});
});
