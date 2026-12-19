import { AddReading, RepeatSchedule, TaskReminders } from '../../../../core/dist/add.mjs';
import { DEFAULT_DAY_PARTS } from '$lib/data/settings/AppSettings';
import { emptyTask, type Recurrence, type Reminder, type RepeatUnit } from '$lib/data/tasks/Task';
import { dateLabel, dateOf, isValidDate, lengthOfMonth, partsOf, weekdayName } from '../time';
import { TaskParse, type TaskMark } from '../tasks/TaskLanguage';
import type { TaskCore } from './TaskCore';

const yearOf = (day: number) => partsOf(day).year;
const calendarDay = (y: number, m: number, d: number) => isValidDate(y, m, d) ? dateOf(y, m, d) : null;
const weekday = (day: number) => weekdayName(day, true);

const reminders = TaskReminders.getInstance();
const schedule = new RepeatSchedule(
	day => {
		const { year, month } = partsOf(day);
		return year * 12 + month - 1;
	},
	day => partsOf(day).dayOfMonth,
	(index, day) => {
		const year = Math.floor(index / 12);
		const month = index - year * 12 + 1;
		return dateOf(year, month, Math.min(day, lengthOfMonth(year, month)));
	}
);

/** No Kotlin objects escape into Svelte state, the SQLite worker, or sync messages. */
export const kotlinCore: TaskCore = {
	name: 'Kotlin/JS',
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
		next: (r, scheduled, completed) =>
			schedule.next(r.unit, r.interval, r.fromCompletion, r.anchorDay, scheduled, completed),
		currentStreak: (t, today) => schedule.currentStreak(t.habit.streak, t.day, t.done, today),
		complete(r, scheduled, today, h) {
			const plan = schedule.complete(r.unit, r.interval, r.fromCompletion, r.anchorDay, scheduled, today,
				h.total, h.streak, h.best, h.lastCompleted, h.lastScheduled);
			const { day, anchorDay, total, streak, best, lastCompleted, lastScheduled } = plan;
			return {
				day, anchorDay,
				habit: { total, streak, best, lastCompleted, lastScheduled },
				resetChild: (date, recurring, reopen) => plan.resetChild(date, recurring, d => reopen(d ?? null))
			};
		}
	},
	parse(text, now, parts = DEFAULT_DAY_PARTS) {
		const p = new AddReading(text, [], now, parts.morning, parts.afternoon, parts.evening,
			yearOf, calendarDay, dateLabel, weekday);
		// The Android parser still extracts "at home" even with no saved places. Keep those
		// words in the web title and use the same reading for highlights and shortcut edits.
		if (p.location != null) return new TaskParse(text, now, parts);
		const recurrence: Recurrence | null = p.unit == null ? null : {
			unit: p.unit as RepeatUnit, interval: p.interval, fromCompletion: p.fromCompletion, anchorDay: null
		};
		const reminders = p.reminders.map((r): Reminder => r.before
			? { kind: 'before', minutes: r.minutes } : { kind: 'at', time: r.minutes });
		return {
			title: p.title,
			durationMinutes: p.durationMinutes ?? null,
			recurrence,
			dateSet: p.dateSet, dateVal: p.dateVal, dateWord: p.dateWord ?? null, time: p.time ?? null,
			prio: p.prio ?? null, prioVal: p.prioVal, projectToken: p.projectToken ?? null,
			tags: p.tags, tagsWritten: p.tagsWritten, tagVal: p.tagVal,
			who: p.who ?? null, whoVal: p.whoVal,
			deadlineSet: p.deadlineSet, deadlineWord: p.deadlineWord ?? null,
			deadlineVal: p.deadlineVal, deadlineAt: p.deadlineAt ?? null,
			reminders, chips: p.chips,
			marks: p.marks.map(({ mark, start, end }) => ({ mark: mark as TaskMark, start, end })),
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
				title: p.title, day: p.day ?? null, time: p.taskTime,
				deadline: p.deadline ?? null, deadlineTime: p.deadlineTime, prio: p.prio ?? 4,
				durationMinutes: p.durationMinutes ?? null, tags: p.tags,
				who: p.assignedTo, reminders, recurrence
			})
		};
	}
};
