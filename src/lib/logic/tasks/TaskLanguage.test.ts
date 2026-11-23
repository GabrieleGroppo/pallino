import { describe, expect, it } from 'vitest';
import type { SpaceId } from '$lib/data/ids';
import { atTime, dateOf, timeOfDay } from '$lib/logic/time';
import { TaskParse, dayOffset, formatTime, italianTime, prioLabel, projectKey, projectNameFrom, projectTokenAtCursor } from './TaskLanguage';
import { nextOccurrence, parseRecurrence, recurrence } from './recurrence';
import { findDuration, durationLabel } from './durations';
import { parseReminder, reminderLabel, timeOf } from './reminders';

/* Cases from the Kotlin tests (TaskLanguageTest, ItalianTest, RecurrenceTest, ReminderTest): same input, same task. */

// Wednesday 4 November 2026, 12:00, as in the design
const today = dateOf(2026, 11, 4);
const now = atTime(today, timeOfDay(12));
const sid = 's' as SpaceId;
const parse = (s: string, places: string[] = []) => new TaskParse(s, places, now);
const inDays = (n: number) => today + n;

describe('TaskParse', () => {
	const text = 'Call the notary tomorrow at 5pm by friday !!! #docs';

	it('reads priority as exclamation marks on their own', () => {
		expect(parse(text).prio).toBe(1);
		expect(parse('Buy milk !!').prio).toBe(2);
		expect(parse('! Buy milk').prio).toBe(3);
		expect(parse('Say hello! to Luca').prio).toBeNull();
		expect(parse('Buy milk p1').prio).toBeNull();
		expect(parse(text).toTask(sid).title).toBe('Call the notary');
		expect(prioLabel(1)).toBe('!!! Urgent');
	});

	it('reads & as the project', () => {
		const p = parse('Book the venue &charity-dinner tomorrow');
		expect(p.projectToken).toBe('charity-dinner');
		expect(p.toTask(sid).title).toBe('Book the venue');
		expect(projectKey('Charity dinner')).toBe(projectKey(p.projectToken!));
		expect(parse('R&D budget').projectToken).toBeNull();
		expect(parse('Tom & Jerry').projectToken).toBeNull();
		expect(parse('Fish &amp; chips').projectToken).toBeNull();
		expect(projectTokenAtCursor('Book &cha', 9)).toBe('cha');
		expect(projectTokenAtCursor('Book &', 6)).toBe('');
		expect(projectTokenAtCursor('Book &cha now', 13)).toBeNull();
		expect(projectNameFrom('charity-dinner')).toBe('Charity dinner');
	});

	it('knows locations with spaces', () => {
		const places = ['Main library', 'Home'];
		const p = parse('Return the books at the main library tomorrow', places);
		expect(p.locVal).toBe('Main library');
		expect(p.toTask(sid).title).toBe('Return the books');
		expect(parse('Return the books at the main library').locVal).toBe('Main');
		expect(parse('Water plants at home', places).locVal).toBe('Home');
	});

	it('gives no date without one', () => {
		expect(parse('Buy milk #home').toTask(sid).day).toBeNull();
		expect(parse('Buy milk at 6pm').toTask(sid).day).toBe(inDays(0));
		expect(parse('Buy milk by fri').toTask(sid).day).toBeNull();
		expect(parse('Buy milk by fri').toTask(sid).deadline).toBe(inDays(dayOffset('fri', today)));
	});

	it('reads a deadline with a time', () => {
		const p = parse('Submit the report by fri 5pm #uni');
		expect(p.deadlineWord).toBe('fri');
		expect(p.chips).toContain('Deadline Fri · 5pm');
		const t = p.toTask(sid);
		expect(t.title).toBe('Submit the report');
		expect(t.deadline).toBe(inDays(dayOffset('fri', today)));
		expect(t.deadlineTime).toBe('5:00 PM');
		expect(t.day).toBeNull();
		expect(t.time).toBe('');
		expect(parse('Submit the report by friday at 17:30').toTask(sid).deadlineTime).toBe('5:30 PM');
		const q = parse('Call the notary tomorrow at 9am by next week 6pm').toTask(sid);
		expect(q.day).toBe(inDays(1));
		expect(q.time).toBe('9:00 AM');
		expect(q.deadline).toBe(inDays(7));
		expect(q.deadlineTime).toBe('6:00 PM');
		expect(parse(text).toTask(sid).time).toBe('5:00 PM');
		expect(parse(text).toTask(sid).deadlineTime).toBe('');
	});

	it('reads a time alone after "by" as a deadline on the task day', () => {
		const t = parse('Buy milk by 5pm').toTask(sid);
		expect(t.title).toBe('Buy milk');
		expect(t.deadline).toBe(inDays(0));
		expect(t.deadlineTime).toBe('5:00 PM');
		expect(t.day).toBeNull();
		expect(parse('Buy milk by 5pm').chips).toContain('Deadline Today · 5pm');
		const u = parse('Send the form tomorrow by 12:00').toTask(sid);
		expect(u.deadline).toBe(inDays(1));
		expect(u.deadlineTime).toBe('12:00 PM');
		expect(u.day).toBe(inDays(1));
		expect(u.title).toBe('Send the form');
		expect(parse('Read 2 chapters by 5').deadlineSet).toBe(false);
	});

	it('understands a picked date', () => {
		const p = parse('Buy milk 3/11');
		expect(p.dateWord).toBe('3/11');
		expect(p.toTask(sid).title).toBe('Buy milk');
	});

	it('reads Italian', () => {
		const t = parse('Chiamare il notaio domani alle 17 entro venerdì !!! #docs').toTask(sid);
		expect(t.title).toBe('Chiamare il notaio');
		expect(t.day).toBe(inDays(1));
		expect(t.time).toBe('5:00 PM');
		expect(t.deadline).toBe(inDays(dayOffset('venerdì', today)));
		expect(t.prio).toBe(1);
		expect(italianTime(5, null, null)).toBe('17:00');
		expect(italianTime(5, null, 'mattina')).toBe('5:00');
		expect(parse('Palestra domani sera alle 8').toTask(sid).time).toBe('8:00 PM');
	});

	it('gives a part of the day its time', () => {
		expect(parse('Call mum tomorrow morning').toTask(sid).time).toBe('10:00 AM');
		expect(parse('Call mum tomorrow evening').toTask(sid).time).toBe('9:00 PM');
		expect(parse('Leggere stasera').toTask(sid).day).toBe(inDays(0));
		expect(parse('Study this afternoon').toTask(sid).time).toBe('4:00 PM');
		expect(parse('tomorrow evening 8:30 dinner').toTask(sid).time).toBe('8:30 PM');
	});

	it('leaves impossible times in the title', () => {
		expect(parse('Meet at 17:75').toTask(sid).time).toBe('');
		expect(parse('Meet at 25:00').toTask(sid).time).toBe('');
	});

	it('reads people, tags, durations and reminders', () => {
		const p = parse('Plan the trip @luca #travel #fun ~1h30 ;tomorrow morning');
		const t = p.toTask(sid);
		expect(t.who).toBe('Luca');
		expect(t.tags).toEqual(['travel', 'fun']);
		expect(t.durationMinutes).toBe(90);
		expect(t.reminders).toEqual([{ kind: 'at', time: atTime(inDays(1), timeOfDay(9)) }]);
		expect(t.title).toBe('Plan the trip');
		expect(parse('Do it @me').toTask(sid).who).toBe('me');
		expect(parse('Read ~30 pages').toTask(sid).durationMinutes).toBeNull();
	});

	it('reads repeats', () => {
		const t = parse('Palestra ogni lunedì').toTask(sid);
		expect(t.recurrence).toEqual({ unit: 'Week', interval: 1, fromCompletion: false, anchorDay: null });
		expect(t.day).toBe(inDays(dayOffset('mon', today)));
		expect(t.title).toBe('Palestra');
		expect(parse('Clean every! 3 days').toTask(sid).recurrence?.fromCompletion).toBe(true);
		expect(parse('Walk every weekday').toTask(sid).recurrence?.unit).toBe('Weekday');
	});
});

describe('time words', () => {
	it('formats times', () => {
		expect(formatTime('5pm')).toBe('5:00 PM');
		expect(formatTime('17:30')).toBe('5:30 PM');
		expect(formatTime('0:15')).toBe('12:15 AM');
		expect(timeOf('5:30 PM')).toBe(timeOfDay(17, 30));
		expect(timeOf('12:00 AM')).toBe(0);
		expect(timeOf('5:75 PM')).toBeNull();
	});
});

describe('recurrence', () => {
	it('skips missed dates and keeps the 31st', () => {
		const monthly = { ...recurrence('Month'), anchorDay: 31 };
		expect(nextOccurrence(monthly, dateOf(2026, 1, 31), dateOf(2026, 1, 31))).toBe(dateOf(2026, 2, 28));
		expect(nextOccurrence(monthly, dateOf(2026, 2, 28), dateOf(2026, 2, 28))).toBe(dateOf(2026, 3, 31));
		const daily = recurrence('Day', 3);
		expect(nextOccurrence(daily, dateOf(2026, 11, 1), dateOf(2026, 11, 8))).toBe(dateOf(2026, 11, 10));
		const fromDone = recurrence('Day', 3, true);
		expect(nextOccurrence(fromDone, dateOf(2026, 11, 1), dateOf(2026, 11, 8))).toBe(dateOf(2026, 11, 11));
		// Friday 6 November → Monday 9
		expect(nextOccurrence(recurrence('Weekday'), dateOf(2026, 11, 6), dateOf(2026, 11, 6))).toBe(dateOf(2026, 11, 9));
	});

	it('parses phrases', () => {
		expect(parseRecurrence('every 2 weeks')?.rule.interval).toBe(2);
		expect(parseRecurrence('ogni mese')?.rule.unit).toBe('Month');
		expect(parseRecurrence('every! monday')).toBeNull();
		expect(parseRecurrence('every 2 weekdays')).toBeNull();
	});
});

describe('durations and reminders', () => {
	it('reads durations', () => {
		expect(findDuration('Study ~1.5h')?.minutes).toBe(90);
		expect(findDuration('Study ~45 min')?.minutes).toBe(45);
		expect(findDuration('Study ~2 ore')?.minutes).toBe(120);
		expect(findDuration('a~1h')).toBeNull();
		expect(durationLabel(90)).toBe('1 h 30 min');
		expect(durationLabel(24 * 60)).toBe('1 day');
	});

	it('reads reminders', () => {
		expect(parseReminder('30m', now)).toEqual({ kind: 'before', minutes: 30 });
		expect(parseReminder('1d', now)).toEqual({ kind: 'before', minutes: 1440 });
		expect(parseReminder('evening', now)).toEqual({ kind: 'at', time: atTime(today, timeOfDay(19)) });
		// 10am has gone by at noon: tomorrow's
		expect(parseReminder('10am', now)).toEqual({ kind: 'at', time: atTime(today + 1, timeOfDay(10)) });
		expect(parseReminder('domani alle 5', now)).toEqual({ kind: 'at', time: atTime(today + 1, timeOfDay(17)) });
		expect(reminderLabel({ kind: 'before', minutes: 0 }, today)).toBe('At its time');
		expect(reminderLabel({ kind: 'at', time: atTime(today + 1, timeOfDay(9)) }, today)).toBe('Tomorrow, 9:00 AM');
	});
});
