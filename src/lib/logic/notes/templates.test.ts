import { describe, expect, it } from 'vitest';
import { atTime, parseIsoDate, timeOfDay } from '$lib/logic/time';
import { fillTemplateDates, insertBlock, noteDate, noteShortcuts, templateShortcut, type TemplateChoice } from './templates';

/* The cases of TemplateDatesTest.kt and NoteShortcutsTest.kt, and those of the web. */

const NOW = atTime(parseIsoDate('2026-11-05')!, timeOfDay(14, 30));

describe('template dates', () => {
	it('writes the day and the day with its time as a note does', () => {
		expect(noteDate('date', NOW)).toBe('2026-11-05');
		expect(noteDate('datetime', NOW)).toBe('2026-11-05 14:30');
	});

	it('fills @date and @datetime written as words of their own, in any case', () => {
		expect(fillTemplateDates('Meeting @date\nStarted @datetime, @DATE.', NOW)).toBe('Meeting 2026-11-05\nStarted 2026-11-05 14:30, 2026-11-05.');
	});

	it('turns the date shortcuts in a template into the date (TemplateDatesTest.kt)', () => {
		expect(fillTemplateDates('# Meeting @date\n\nStarted @datetime.\n- [ ] Minutes by @DATE', NOW)).toBe(
			'# Meeting 2026-11-05\n\nStarted 2026-11-05 14:30.\n- [ ] Minutes by 2026-11-05'
		);
		expect(fillTemplateDates('@dates, @date-night, ada@date.it and @event stay', NOW)).toBe('@dates, @date-night, ada@date.it and @event stay');
		expect(fillTemplateDates('(@date)', NOW)).toBe('(2026-11-05)');
	});

	it('leaves alone what only looks like them', () => {
		const text = '@dates @date-night x@date @@date mail@date.com @datex';
		expect(fillTemplateDates(text, NOW)).toBe(text);
	});
});

describe('template shortcuts', () => {
	const templates: TemplateChoice[] = [
		{ id: 't1', title: 'Weekly review', space: 's1', hasText: true },
		{ id: 't2', title: 'Meeting', space: 's1', hasText: true },
		{ id: 't3', title: 'Meeting', space: 's2', hasText: true },
		{ id: 't4', title: 'Empty', space: 's1', hasText: false },
		{ id: 't5', title: 'Date', space: 's1', hasText: true }
	];
	const names: Record<string, string> = { s1: 'Personal', s2: 'Work' };
	const at = (before: string) => noteShortcuts(before, templates, (s) => names[s]);

	it('names a template by its title', () => {
		expect(templateShortcut('  Weekly review! ')).toBe('weekly-review');
		expect(templateShortcut('Città & dintorni')).toBe('città-dintorni');
		expect(templateShortcut('---')).toBe('');
	});

	it('offers the dates and the templates whose name starts with what is typed after @', () => {
		expect(at('Notes @')?.choices.map((c) => c.label)).toEqual([
			'@date',
			'@datetime',
			'@weekly-review · Weekly review',
			'@meeting · Meeting · Personal',
			'@meeting · Meeting · Work'
		]);
		expect(at('@we')).toEqual({ start: 0, choices: [{ label: '@weekly-review · Weekly review', template: 't1' }] });
		expect(at('Today: @datet')?.choices).toEqual([{ label: '@datetime', date: 'datetime' }]);
	});

	it('only after a space or at the start of a line, and never an empty template or one named as a date', () => {
		expect(at('mail@we')).toBeNull();
		expect(at('@empty')).toBeNull();
		expect(at('@zz')).toBeNull();
		expect(at('@date')?.choices.map((c) => c.label)).toEqual(['@date', '@datetime']);
		expect(at('word @me')?.start).toBe(5);
	});

	it('puts a template on a line of its own after some text', () => {
		expect(insertBlock('Agenda', 6, 6, '- [ ] one')).toEqual({ text: 'Agenda\n- [ ] one', cursor: 16 });
		expect(insertBlock('Agenda\n', 7, 7, '- [ ] one')).toEqual({ text: 'Agenda\n- [ ] one', cursor: 16 });
		expect(insertBlock('Agenda @me', 7, 10, 'Text')).toEqual({ text: 'Agenda \nText', cursor: 12 });
	});
});
