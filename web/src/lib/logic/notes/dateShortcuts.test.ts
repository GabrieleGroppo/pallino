import { describe, expect, it } from 'vitest';
import { atTime, parseIsoDate, timeOfDay } from '$lib/logic/time';
import { dateShortcuts, noteDate } from './dateShortcuts';

const NOW = atTime(parseIsoDate('2026-11-05')!, timeOfDay(14, 30));

describe('the dates after @', () => {
	it('writes the day and the day with its time as a note does', () => {
		expect(noteDate('date', NOW)).toBe('2026-11-05');
		expect(noteDate('datetime', NOW)).toBe('2026-11-05 14:30');
	});

	it('offers those whose name starts with what is typed, in any case', () => {
		expect(dateShortcuts('Notes @')).toEqual({ start: 6, choices: ['date', 'datetime'] });
		expect(dateShortcuts('@date')).toEqual({ start: 0, choices: ['date', 'datetime'] });
		expect(dateShortcuts('Today: @DateT')).toEqual({ start: 7, choices: ['datetime'] });
	});

	it('only after a space or at the start of a line, and nothing for another name', () => {
		expect(dateShortcuts('mail@da')).toBeNull();
		expect(dateShortcuts('@zz')).toBeNull();
		expect(dateShortcuts('no shortcut')).toBeNull();
		expect(dateShortcuts('word @da')?.start).toBe(5);
	});
});
