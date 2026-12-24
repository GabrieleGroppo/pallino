import { ME, type Task } from '$lib/data/tasks/Task';
import { parseTask } from '$lib/logic/core/sharedCore';
import { durationToken } from '$lib/logic/tasks/durations';
import { recurrenceLabel } from '$lib/logic/tasks/recurrence';
import { timeOf } from '$lib/logic/tasks/reminders';
import { dayOffset, prioMarks, projectSlug } from '$lib/logic/tasks/TaskLanguage';
import { isoTime, monthName, partsOf, weekdayName, type LocalDate, type LocalTime } from '$lib/logic/time';
import type { PoolLine } from './PoolLine';

/* Port of logic/pool/TaskLine.kt. */

/** 9:05 → "9:05", 18:00 → "18:00": an hour as the line has it. */
export function timeWordFor(time: LocalTime): string {
	return isoTime(time).replace(/^0/, '');
}

/** The word for [day] a person would write: "today", "friday" within the week, "5 Jan", "5 Jan 2028" when that isn't the next one. */
export function plainDayWord(day: LocalDate, today: LocalDate): string {
	if (day === today) return 'today';
	if (day === today + 1) return 'tomorrow';
	if (day > today && day < today + 7) return weekdayName(day, true).toLowerCase();
	const { year, month, dayOfMonth } = partsOf(day);
	const next = today + (dayOffset(`${dayOfMonth}/${month}`, today) ?? NaN);
	return `${dayOfMonth} ${monthName(month)}${next === day ? '' : ` ${year}`}`;
}

/**
 * [task] as the one line it could have been written in: "Book the table saturday 20:00 !! #dinner @Luca". What a line can't
 * say (a description, reminders…) isn't in it, and [changed] leaves it as it is.
 */
export function lineOf(task: Task, project: string | null, mention: string | null, today: LocalDate): string {
	const out = [task.title];
	if (task.recurrence) {
		const phrase = recurrenceLabel(task.recurrence).toLowerCase();
		const read = parseTask(phrase, today * 1440).recurrence;
		if (read && recurrenceLabel(read) === recurrenceLabel(task.recurrence)) out.push(phrase);
	}
	if (task.day != null) out.push(plainDayWord(task.day, today));
	const time = timeOf(task.time);
	if (time != null) out.push(timeWordFor(time));
	if (task.durationMinutes) out.push(`~${durationToken(task.durationMinutes)}`);
	if (task.prio < 4) out.push(prioMarks(task.prio));
	if (project) out.push(`#${projectSlug(project)}`);
	if (task.who !== '' && task.who !== ME && mention) out.push(`@${mention}`);
	// last: a time after it would be its own
	if (task.deadline != null) {
		const at = timeOf(task.deadlineTime);
		out.push(`by ${plainDayWord(task.deadline, today)}${at == null ? '' : ` ${timeWordFor(at)}`}`);
	}
	return out.filter((w) => w !== '').join(' ');
}

const LINE_FIELDS = ['day', 'time', 'deadline', 'deadlineTime', 'prio', 'durationMinutes', 'recurrence', 'reminders'] as const;

/**
 * [task] with what changed in its line, from [before] to [after]: only what reads differently is touched, so whatever the
 * line didn't say, or said in its own way, stays. The project and the person are looked up by who asks.
 */
export function changed(task: Task, before: PoolLine, after: PoolLine): Task {
	const a = before.task(task.space);
	const b = after.task(task.space);
	const next: Task = { ...task };
	if (b.title.trim() !== '' && a.title !== b.title) next.title = b.title;
	for (const f of LINE_FIELDS) if (JSON.stringify(a[f]) !== JSON.stringify(b[f])) Object.assign(next, { [f]: b[f] });
	return next;
}
