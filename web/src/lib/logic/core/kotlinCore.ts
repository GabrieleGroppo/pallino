import {
	AddReading,
	QrImage,
	RepeatSchedule,
	TaskReminders,
	mergeNoteWords,
	mergeText,
	mostQrBytes,
	numberedItems,
	numberedLine,
	numbersFrom,
	textChanges,
	type Mark
} from '$core/dist/add.mjs';
import { DEFAULT_DAY_PARTS } from '$lib/data/settings/AppSettings';
import { emptyTask, type Recurrence, type Reminder, type RepeatUnit } from '$lib/data/tasks/Task';
import { dateLabel, dateOf, isValidDate, lengthOfMonth, partsOf, weekdayName } from '../time';
import type { TaskMark } from '../tasks/TaskLanguage';
import type { ParsedTask, TaskCore } from './TaskCore';

const yearOf = (day: number) => partsOf(day).year;
const calendarDay = (y: number, m: number, d: number) => (isValidDate(y, m, d) ? dateOf(y, m, d) : null);
const weekday = (day: number) => weekdayName(day, true);

const reminders = TaskReminders.getInstance();
const schedule = new RepeatSchedule(
	(day) => {
		const { year, month } = partsOf(day);
		return year * 12 + month - 1;
	},
	(day) => partsOf(day).dayOfMonth,
	(index, day) => {
		const year = Math.floor(index / 12);
		const month = index - year * 12 + 1;
		return dateOf(year, month, Math.min(day, lengthOfMonth(year, month)));
	}
);

/*
 * The web has no places (yet the shared parser reads "at home" as one): a phrase read as a place stays in the title,
 * with no chip and no colour, as the words around it. The title is the text without what else was read, made as the
 * core makes it (TaskParse.cleanTitle): the stretches blanked, the spaces joined, a trailing , . ; dropped.
 */
const PLACE = 'Place';

function titleWithPlace(text: string, marks: Mark[]): string {
	const chars = text.split('');
	for (const m of marks) if (m.mark !== PLACE) for (let i = m.start; i < m.end && i < chars.length; i++) chars[i] = ' ';
	const title = chars.join('').replace(/\s+/gu, ' ').trim().replace(/[,.;]+$/u, '');
	return title.trim() === '' ? 'Untitled task' : title.charAt(0).toUpperCase() + title.slice(1);
}

/** The place's chip comes after the date, duration, repeat, deadline, priority, project, tags and person (TaskParse.chips). */
function chipsWithoutPlace(p: AddReading): string[] {
	const at = [p.dateSet, p.durationMinutes != null, p.unit != null, p.deadlineSet, p.prio != null, p.projectToken != null, p.tags.length > 0, p.who != null]
		.filter(Boolean).length;
	return p.chips.filter((_, i) => i !== at);
}

function reading(text: string, p: AddReading): ParsedTask {
	const place = p.location != null;
	const title = place ? titleWithPlace(text, p.marks) : p.title;
	const recurrence: Recurrence | null =
		p.unit == null ? null : { unit: p.unit as RepeatUnit, interval: p.interval, fromCompletion: p.fromCompletion, anchorDay: null };
	const taskReminders = p.reminders.map((r): Reminder => (r.before ? { kind: 'before', minutes: r.minutes } : { kind: 'at', time: r.minutes }));
	return {
		title,
		durationMinutes: p.durationMinutes ?? null,
		recurrence,
		dateSet: p.dateSet,
		dateVal: p.dateVal,
		dateWord: p.dateWord ?? null,
		time: p.time ?? null,
		prio: p.prio ?? null,
		prioVal: p.prioVal,
		projectToken: p.projectToken ?? null,
		tags: p.tags,
		tagsWritten: p.tagsWritten,
		tagVal: p.tagVal,
		who: p.who ?? null,
		whoVal: p.whoVal,
		deadlineSet: p.deadlineSet,
		deadlineWord: p.deadlineWord ?? null,
		deadlineVal: p.deadlineVal,
		deadlineAt: p.deadlineAt ?? null,
		reminders: taskReminders,
		chips: place ? chipsWithoutPlace(p) : p.chips,
		marks: p.marks.filter((m) => m.mark !== PLACE).map(({ mark, start, end }) => ({ mark: mark as TaskMark, start, end })),
		withDate: (word) => p.withDate(word),
		withTime: (t) => p.withTime(t),
		withoutDate: () => p.withoutDate(),
		withPrio: (priority) => p.withPrio(priority),
		withDuration: (minutes) => p.withDuration(minutes),
		withProject: (slug) => p.withProject(slug),
		withDeadline: (day, time) => p.withDeadline(day, time ?? null),
		withReminder: (token) => p.withReminder(token),
		withRepeat: (phrase) => p.withRepeat(phrase),
		withTag: (tag) => p.withTag(tag),
		withoutTag: (tag) => p.withoutTag(tag),
		withPerson: (mention) => p.withPerson(mention),
		toTask: (space) => ({
			...emptyTask(space),
			title,
			day: p.day ?? null,
			time: p.taskTime,
			deadline: p.deadline ?? null,
			deadlineTime: p.deadlineTime,
			prio: p.prio ?? 4,
			durationMinutes: p.durationMinutes ?? null,
			tags: p.tags,
			who: p.assignedTo,
			reminders: taskReminders,
			recurrence
		})
	};
}

/** The shared core, as the web's [TaskCore]. */
export const kotlinCore: TaskCore = {
	notes: {
		merge: mergeText,
		mergeWords: mergeNoteWords,
		changes: (current, next) => textChanges(current, next).map(({ from, to, insert }) => ({ from, to, insert })),
		numberedItem(text) {
			const it = numberedLine(text);
			return it == null ? null : { lead: it.lead, number: it.number, from: it.from, to: it.to, delim: it.delimiter };
		},
		numberedList(line, count, at) {
			const items = numberedItems(line, count, at);
			return items.length === 0 ? null : items;
		},
		renumbered: (line, items, start) => numbersFrom(line, items, start).map(({ line: n, from, to, insert }) => ({ line: n, from, to, insert }))
	},
	qr: {
		maxBytes: mostQrBytes,
		code(text, mask) {
			const qr = new QrImage(text, mask);
			return { size: qr.size, version: qr.version, dark: (x, y) => qr.dark(x, y) };
		}
	},
	reminders: {
		times(t, lead) {
			const at: number[] = [];
			const before: number[] = [];
			for (const r of t.reminders) {
				if (r.kind === 'at') at.push(r.time);
				else before.push(r.minutes);
			}
			return reminders.times(t.day, t.time, t.who, t.done, at, before, lead);
		},
		deadlinePassed: (t, now) => reminders.deadlinePassed(t.deadline, t.deadlineTime, now)
	},
	recurrence: {
		next: (r, scheduled, completed) => schedule.next(r.unit, r.interval, r.fromCompletion, r.anchorDay, scheduled, completed),
		currentStreak: (t, today) => schedule.currentStreak(t.habit.streak, t.day, t.done, today),
		complete(r, scheduled, today, h) {
			const plan = schedule.complete(
				r.unit, r.interval, r.fromCompletion, r.anchorDay, scheduled, today,
				h.total, h.streak, h.best, h.lastCompleted, h.lastScheduled
			);
			const { day, anchorDay, total, streak, best, lastCompleted, lastScheduled } = plan;
			return {
				day,
				anchorDay,
				habit: { total, streak, best, lastCompleted, lastScheduled },
				resetChild: (date, recurring, reopen) => plan.resetChild(date, recurring, (d) => reopen(d ?? null))
			};
		}
	},
	parse(text, now, parts = DEFAULT_DAY_PARTS) {
		// no places on the web: the list of known ones is empty
		const p = new AddReading(text, [], now, parts.morning, parts.afternoon, parts.evening, yearOf, calendarDay, dateLabel, weekday);
		return reading(text, p);
	}
};
