import { describe, expect, it } from 'vitest';
import type { SpaceId, TaskId } from '$lib/data/ids';
import { emptyTask, type NewTask, type Task } from '$lib/data/tasks/Task';
import { loadTaskCore } from '$lib/logic/core/sharedCore';
import { atTime, dateOf } from '$lib/logic/time';
import { plainWords } from './plainWords';
import { hourAlone, PoolLine } from './PoolLine';
import { changed, lineOf, plainDayWord } from './taskLine';

/* Port of logic/pool/PoolLineTest.kt and PoolLinePutTest.kt. */

await loadTaskCore();

/** A Wednesday. */
const today = dateOf(2026, 12, 23);
const now = atTime(today, 9 * 60);
const line = (text: string) => new PoolLine(text, now);
const task = (text: string): NewTask => line(text).task('s' as SpaceId);

describe('what is written in the line', () => {
	it('takes the hash as the project, and a second one stays written', () => {
		const l = line('Book the table #dinner tomorrow at 8pm #friends !!');
		expect(l.title).toBe('Book the table #friends');
		expect(l.name).toBe('dinner');
		expect(l.task('s' as SpaceId)).toMatchObject({ tags: [], day: dateOf(2026, 12, 24), time: '8:00 PM', prio: 2 });
	});

	it('still reads the old sign for a project', () => {
		expect(line('Read &thesis').name).toBe('thesis');
		expect([line('Read &thesis #exam').name, line('Read &thesis #exam').title]).toEqual(['thesis', 'Read #exam']);
	});

	it('takes accents as letters of a name', () => {
		expect([line('Iscrizione #università').name, line('Iscrizione #università').title]).toEqual(['università', 'Iscrizione']);
		expect(line('Colazione #caffè-bar').name).toBe('caffè-bar');
	});

	it('offers names only for the first hash as it is typed', () => {
		expect(line('Read #the').typing).toBe('the');
		expect(line('Read #thesis #ex').typing).toBeNull();
	});

	it('leaves a number sign and an address alone', () => {
		expect(line('Ticket #12').title).toBe('Ticket #12');
		expect(line('Ticket #12').name).toBeNull();
		expect(line('Read example.com/page#intro').name).toBeNull();
	});

	it('has no title with a project or a day alone', () => {
		for (const text of ['#thesis', 'tomorrow', '  ']) expect(line(text).title, text).toBe('');
	});

	it('reads days written in words', () => {
		const day = (text: string) => task(text).day;
		expect(day('Dentista 5 gennaio')).toBe(dateOf(2027, 1, 5));
		expect(day('Dentist on January 5th')).toBe(dateOf(2027, 1, 5));
		expect(day('Dentist 5 Jan')).toBe(dateOf(2027, 1, 5));
		expect(day('Visita il 3 marzo 2028')).toBe(dateOf(2028, 3, 3));
		expect(day('Festa 1° maggio')).toBe(dateOf(2027, 5, 1));
		expect(day('Buy 3 set of cards')).toBeNull();
		expect(day('Pay 31 february')).toBeNull();
		expect(task('Dentista il 5 gennaio alle 10')).toMatchObject({ title: 'Dentista', time: '10:00 AM' });
		expect(task('Report entro il 15 gennaio')).toMatchObject({ deadline: dateOf(2027, 1, 15), day: null });
	});

	it('reads an hour without minutes', () => {
		expect(task('Call Anna today at 18').time).toBe('6:00 PM');
		expect(task('Run at 8 with Luca').time).toBe('8:00 AM');
		expect(task('Tea at 5').time).toBe('5:00 PM');
		expect(task('Look at 3 houses')).toMatchObject({ time: '', title: 'Look at 3 houses' });
	});

	it('marks the words where they are', () => {
		const text = 'Dentista il 5 gennaio #salute alle 10';
		const marks = Object.fromEntries(line(text).marks.map((m) => [m.mark, text.slice(m.start, m.end)]));
		expect(marks).toMatchObject({ Day: 'il 5 gennaio', Project: '#salute', Time: 'alle 10' });
		expect(plainWords(text).text).toHaveLength(text.length);
	});

	it('keeps the rest as it was written when a part changes', () => {
		const l = line('Dentista 5 gennaio #salute');
		expect(l.withPriority(2)).toBe('Dentista 5 gennaio #salute !!');
		expect(l.withDay('tomorrow')).toBe('Dentista #salute tomorrow');
		expect(l.withDay(null)).toBe('Dentista #salute');
		expect(line('Buy bread #gro').withName('groceries')).toBe('Buy bread #groceries');
		expect(line('Buy bread').withName('groceries')).toBe('Buy bread #groceries');
	});

	it('knows what is being typed', () => {
		expect(line('Bread #gro').typing).toBe('gro');
		expect(line('Bread #').typing).toBe('');
		expect(line('Bread #gro ').typing).toBeNull();
		expect(line('Dinner @lu').typingPerson).toBe('lu');
	});

	it('gives the words of a note, all but its project', () => {
		expect(line('Ask about the cover #thesis tomorrow at 18').words).toBe('Ask about the cover tomorrow at 18');
		expect(line('Call Anna !! &thesis').words).toBe('Call Anna !!');
		expect(line('#thesis').words).toBe('');
		expect(line('Room #12, #one then #two').words).toBe('Room #12, then #two');
	});
});

describe('a task as a line', () => {
	it('reads the same again', () => {
		const t: Task = { ...task('Book the table saturday 20:00 ~1h30 !! #dinner by 5 jan'), who: 'Luca', id: 't' as TaskId };
		const l = lineOf(t, 'Dinner', 'Luca', today);
		expect(l).toBe('Book the table saturday 20:00 ~1h30 !! #Dinner @Luca by 5 Jan');
		expect({ ...task(l), id: 't' }).toEqual(t);
		expect(task(l).durationMinutes).toBe(90);
	});

	it('writes a day gone with its year', () => {
		expect(plainDayWord(dateOf(2026, 12, 20), today)).toBe('20 Dec 2026');
		expect(task('Call ' + plainDayWord(dateOf(2026, 12, 20), today)).day).toBe(dateOf(2026, 12, 20));
	});

	it('changes only what changed in it', () => {
		// a title with a word that reads as a day, and a place and tags the line doesn't say
		const t: Task = { ...emptyTask('s' as SpaceId), id: 't' as TaskId, title: 'Read today news', desc: 'All of it', location: 'Bar', tags: ['x'] };
		const before = line(lineOf(t, null, null, today));
		expect(changed(t, before, before)).toEqual(t);
		expect(changed(t, before, line(before.withPriority(1)))).toEqual({ ...t, prio: 1 });
	});
});

describe('what the new-task surface writes with a click', () => {
	const taps: Record<string, (l: PoolLine) => string> = {
		day: (l) => l.put({ edit: (x) => x.withDay('tomorrow') }),
		time: (l) => l.put({ edit: (x) => hourAlone(x.withTime('18:00')) }),
		priority: (l) => l.put({ edit: (x) => x.withPriority(2) }),
		duration: (l) => l.put({ edit: (x) => x.withDuration('1h') }),
		repeat: (l) => l.put({ edit: (x) => x.withRepeat('every week') }),
		deadline: (l) => l.put({ deadline: { day: '28/12' } }),
		reminder: (l) => l.put({ reminder: '30m' }),
		project: (l) => l.put({ edit: (x) => x.inProject('thesis') }),
		person: (l) => l.put({ edit: (x) => x.withPerson('luca') })
	};
	/** The core on the web reads no places: what is said of one stays in the title, and nothing is lost of it. */
	const START = 'Send the draft at Roma';

	it('is all there, in any order', () => {
		let seed = 1;
		const random = () => (seed = (seed * 48271) % 2147483647) / 2147483647;
		for (let i = 0; i < 300; i++) {
			// an hour goes with a day, which is tapped first; the rest as it comes
			const rest = Object.keys(taps).filter((k) => k !== 'day');
			for (let j = rest.length - 1; j > 0; j--) {
				const k = Math.floor(random() * (j + 1));
				[rest[j], rest[k]] = [rest[k], rest[j]];
			}
			const text = ['day', ...rest].reduce((t, k) => taps[k](line(t)), START);
			const said = `${rest.join()}: ${text}`;
			expect(task(text), said).toMatchObject({ title: START, day: dateOf(2026, 12, 24), time: '6:00 PM', deadline: dateOf(2026, 12, 28), deadlineTime: '', prio: 2, durationMinutes: 60 });
			expect(task(text).reminders, said).toHaveLength(1);
			expect(task(text).recurrence, said).not.toBeNull();
			expect([line(text).name, line(text).who], said).toEqual(['thesis', 'luca']);
		}
	});

	it('is taken away alone', () => {
		const l = line(Object.values(taps).reduce((t, tap) => tap(line(t)), START));
		expect(task(l.put({ deadline: null })).deadline).toBeNull();
		expect(task(l.put({ reminder: null })).reminders).toEqual([]);
		expect(task(l.put({ edit: (x) => x.withRepeat(null) })).recurrence).toBeNull();
		expect(task(l.put({ edit: (x) => x.withDuration(null) })).durationMinutes).toBeNull();
		expect(line(l.put({ edit: (x) => x.inProject(null) })).name).toBeNull();
		for (const text of [l.put({ deadline: null }), l.put({ reminder: null }), l.put({ edit: (x) => x.withDuration(null) })]) {
			expect(task(text), text).toMatchObject({ title: START, time: '6:00 PM' });
		}
	});
});
