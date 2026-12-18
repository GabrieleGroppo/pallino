import { describe, expect, it } from 'vitest';
import type { SpaceId } from '$lib/data/ids';
import { atTime, dateOf, timeOfDay } from '$lib/logic/time';
import { webCore } from '../add/TaskCore';
import { kotlinCore } from '../add/kotlinCore';
import { dateWordLabel, dayOffset, formatTime, italianTime, prioLabel, projectKey, projectNameFrom, projectTokenAtCursor, personTokenAtCursor } from './TaskLanguage';
import { nextOccurrence, parseRecurrence, recurrence } from './recurrence';
import { findDuration, durationLabel } from './durations';
import { parseReminder, reminderLabel, timeOf } from './reminders';

/* Cases from the Kotlin tests (TaskLanguageTest, ItalianTest, RecurrenceTest, ReminderTest): same input, same task. */

// Wednesday 4 November 2026, 12:00, as in the design
const today = dateOf(2026, 11, 4);
const now = atTime(today, timeOfDay(12));
const sid = 's' as SpaceId;
const parsers = describe.each([webCore, kotlinCore]);
const inDays = (n: number) => today + n;

parsers('$name TaskParse', (core) => {
	const parse = (s: string, places: string[] = []) => core.parse(s, places, now);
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

// what is left as written (BUGS.md of the app, D1–D14): a word Add can't read stays in the title, seen
parsers('$name TaskParse leaves as written what it cannot read', (core) => {
	const task = (s: string, places: string[] = []) => core.parse(s, places, now).toTask(sid);

	it('takes a day in figures that exists, with its year if written', () => {
		// D1, D3: no such day, so not today either: it stays in the title
		for (const s of ['Pay 31/02', 'Pay 32/13', 'Pay rent 12/31/2026']) {
			const t = task(s);
			expect(t.title).toBe(s);
			expect(t.day).toBeNull();
		}
		// D2: its year is read, not left in the title
		expect([task('Pay 31/12/2026').title, task('Pay 31/12/2026').day]).toEqual(['Pay', dateOf(2026, 12, 31)]);
		expect(task('Pay 31/12/2025').day).toBe(dateOf(2025, 12, 31));
		expect(task('Due by 29/02/2028').deadline).toBe(dateOf(2028, 2, 29));
		expect(task('Due by 29/02/2027').deadline).toBeNull();
		// D13: a day gone this year is next year's, and its label says so
		expect(task('Overdue thing 01/11').day).toBe(dateOf(2027, 11, 1));
		expect(dateWordLabel('01/11', today)).toBe('Mon 1 Nov 2027');
		expect(dateWordLabel('6/11', today)).toBe('Fri 6 Nov');
	});

	it('leaves an hour that is not one as text', () => {
		// D6: with am or pm an hour from 1 to 12
		expect([task('Meet today at 13pm').title, task('Meet today at 13pm').time]).toEqual(['Meet at 13pm', '']);
		expect(task('Meet today at 5pm').time).toBe('5:00 PM');
		expect(task('Meet today at 12am').time).toBe('12:00 AM');
		// D14: a reminder that isn't one isn't lost without a word
		expect([task('BadRem ;18:75').title, task('BadRem ;18:75').reminders.length]).toEqual(['BadRem ;18:75', 0]);
		expect(parseReminder('13pm', now)).toBeNull();
		expect(parseReminder('31/02', now)).toBeNull();
	});

	it('takes an address for no person, and a little word for no place', () => {
		// D7
		expect([task('email a@b.com about invoice').title, task('email a@b.com about invoice').who]).toEqual(['Email a@b.com about invoice', '']);
		expect(task('Call @luca at home').who).toBe('Luca');
		// D8–D10: a place nobody saved only after "at", and never "the", a number or another little word
		for (const s of ['Hand in homework', 'Scrivere in inglese', 'Check in at 18', 'Task at the', 'Walk in the morning']) {
			const t = task(s);
			expect(t.title).toBe(s);
			expect(t.location).toBe('');
		}
		expect(task('Lunch at the office').location).toBe('Office');
		// a saved place is found after "in" too, and in Italian
		expect(task('Studiare in biblioteca', ['Biblioteca']).location).toBe('Biblioteca');
	});

	it('reads next monday, and only the first deadline', () => {
		// D11: "next" goes with the day; on a Monday "next monday" is a week on, "monday" today
		expect([task('Pay rent next monday').title, task('Pay rent next monday').day]).toEqual(['Pay rent', dateOf(2026, 11, 9)]);
		expect(dayOffset('next monday', dateOf(2026, 11, 9))).toBe(7);
		expect(dayOffset('monday', dateOf(2026, 11, 9))).toBe(0);
		// D12: the first is the deadline; the second "by" stays text, and isn't the task's day
		const t = task('Task by friday by monday');
		expect([t.title, t.deadline]).toEqual(['Task by monday', dateOf(2026, 11, 6)]);
		expect(t.day).toBeNull();
	});
});

parsers('$name What Add reads, coloured, and written anew by its shortcuts (TaskParse.marks, with…)', (core) => {
	const parse = (s: string, places: string[] = []) => core.parse(s, places, now);
	it('marks each thing read, without the spaces around it', () => {
		const text = 'Call Ada tomorrow at 5pm !!! #work &thesis @luca ~30m';
		const marks = parse(text).marks.map((m) => [m.mark, text.slice(m.start, m.end)]);
		expect(marks).toEqual([
			['Day', 'tomorrow'],
			['Time', 'at 5pm'],
			['Priority', '!!!'],
			['Project', '&thesis'],
			['Tag', '#work'],
			['Person', '@luca'],
			['Duration', '~30m']
		]);
	});

	it('writes a day, a time, a priority and a deadline anew, or takes them away', () => {
		expect(parse('Call Ada tomorrow').withDate('friday')).toBe('Call Ada friday');
		expect(parse('Call Ada tomorrow evening').withDate('friday')).toBe('Call Ada friday evening');
		expect(parse('Call Ada tomorrow at 5pm').withoutDate()).toBe('Call Ada');
		expect(parse('Call Ada').withTime('17:30')).toBe('Call Ada at 17:30');
		expect(parse('Call Ada !').withPrio(1)).toBe('Call Ada !!!');
		expect(parse('Call Ada !!').withPrio(null)).toBe('Call Ada');
		expect(parse('Report by monday').withDeadline('fri', '12:00')).toBe('Report by fri 12:00');
		expect(parse('Report by monday').withDeadline(null)).toBe('Report');
	});

	it('writes a reminder, a duration, a repeat, a person, a place and tags', () => {
		expect(parse('Call Ada ;evening').withReminder('30m')).toBe('Call Ada ;30m');
		expect(parse('Run ~1h').withDuration(90)).toBe('Run ~1h30');
		expect(parse('Run every monday').withRepeat('every day')).toBe('Run every day');
		expect(parse('Call @luca').withPerson('me')).toBe('Call @me');
		expect(parse('Print at the library').withPlace('office')).toBe('Print at office');
		expect(parse('Print #docs').withTag('docs')).toBe('Print #docs');
		expect(parse('Print #docs').withTag('work')).toBe('Print #docs #work');
		expect(parse('Print #docs #work').withoutTag('DOCS')).toBe('Print #work');
	});
});

/* 0.27 (f242201): "@" only with nothing before it, "next monday" whole and never today, a day that doesn't exist. */
parsers('$name Add, as on the phone since 0.27', (core) => {
	const monday = atTime(dateOf(2026, 12, 14), timeOfDay(9));
	const mondayDay = dateOf(2026, 12, 14);
	const at = (s: string, m = monday) => core.parse(s, [], m);

	it('reads a person only with nothing before the @', () => {
		expect(at('Call @luca').who).toBe('luca');
		expect(at('@luca call the caterer').who).toBe('luca');
		// an email address is no one: it stays in the title, whole
		const email = at('email a@b.com about invoice');
		expect(email.who).toBeNull();
		expect(email.toTask(sid).title).toBe('Email a@b.com about invoice');
		expect(at('Write to a@b.com @anna').who).toBe('anna');
		expect(personTokenAtCursor('Write to a@b', 12)).toBeNull();
		expect(personTokenAtCursor('Write to @an', 12)).toBe('an');
	});

	it('reads "next monday" whole, and never today', () => {
		const t = at('Pay rent next monday').toTask(sid);
		expect(t.title).toBe('Pay rent');
		expect(t.day).toBe(mondayDay + 7);
		const wednesday = atTime(mondayDay + 2, timeOfDay(9));
		expect(at('Pay rent next monday', wednesday).toTask(sid).day).toBe(mondayDay + 7);
		expect(dayOffset('next monday', mondayDay)).toBe(7);
		expect(dayOffset('next fri', mondayDay)).toBe(4);
		// a weekday alone is still today's
		expect(at('Pay rent monday').toTask(sid).day).toBe(mondayDay);
		// in Italian, both ways round
		for (const written of ["Pagare l'affitto lunedì prossimo", "Pagare l'affitto il prossimo lunedì"]) {
			const it = at(written).toTask(sid);
			expect(it.title, written).toBe("Pagare l'affitto");
			expect(it.day, written).toBe(mondayDay + 7);
		}
		expect(dayOffset('settimana prossima', mondayDay)).toBe(7);
		// a deadline too
		expect(at('Report by next friday').toTask(sid).deadline).toBe(mondayDay + 4);
	});

	it('leaves a day that does not exist in the title', () => {
		for (const written of ['Pay 31/02', 'Pay 32/13', 'Pay 31/04']) {
			const p = at(written);
			expect(p.dateSet, written).toBe(false);
			expect(p.toTask(sid).title, written).toBe(written);
			expect(p.toTask(sid).day, written).toBeNull();
		}
		expect(at('Pay by 30/02').deadlineSet).toBe(false);
		// one that exists is read as before; 29/02 is the next year that has it
		expect(at('Pay 28/02').toTask(sid).day).toBe(dateOf(2027, 2, 28));
		expect(at('Pay 29/02').toTask(sid).day).toBe(dateOf(2028, 2, 29));
		// a valid day after an impossible one is still found
		expect(at('Move 31/02 to 5/1').toTask(sid).day).toBe(dateOf(2027, 1, 5));
	});
});
