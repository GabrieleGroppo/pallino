import type { Space } from '$lib/data/spaces/Space';
import { ME, type NewTask, type Task } from '$lib/data/tasks/Task';
import { timeOf } from '$lib/logic/tasks/reminders';
import { recurrenceLabel } from '$lib/logic/tasks/recurrence';
import { prioLabel, prioMarks, projectSlug } from '$lib/logic/tasks/TaskLanguage';
import { clockLabel, dateLabel, mondayOf, partsOf, plusMonths, yearDateLabel, type LocalDate, type LocalTime } from '$lib/logic/time';
import type { NoteWhen } from './noteWhen';
import { firstDay, type PoolTarget } from './Pool';
import type { PoolSection, PoolStats, TaskGrouping } from './sections';
import { timeWordFor } from './taskLine';

/* What the pool says in words. Port of ui/pool/PoolLabels.kt. */

const MONTHS = ['January', 'February', 'March', 'April', 'May', 'June', 'July', 'August', 'September', 'October', 'November', 'December'];
const WEEKDAYS = ['Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday', 'Sunday'];

/** Whether this computer tells the hours up to 24. */
let hours24: boolean | null = null;
const upTo24 = () => (hours24 ??= !new Intl.DateTimeFormat(undefined, { hour: 'numeric' }).resolvedOptions().hour12);

/** An hour as this computer shows them: "18:00", or "6:00 PM". */
export const hourLabel = (time: LocalTime): string => (upTo24() ? timeWordFor(time) : clockLabel(time));

/** An hour as a task keeps it ("6:00 PM"), to be read. */
export function clockOf(time: string): string {
	const at = timeOf(time);
	return at == null ? time : hourLabel(at);
}

/** "February", or "January 2027" once the year is another; [month] is year × 12 + month - 1. */
export function monthLabel(month: number, today: LocalDate): string {
	const year = Math.floor(month / 12);
	return MONTHS[month % 12] + (year === partsOf(today).year ? '' : ` ${year}`);
}

/** "Wednesday 23 December". */
export function longDay(day: LocalDate): string {
	const { month, dayOfMonth } = partsOf(day);
	return `${WEEKDAYS[day - mondayOf(day)]} ${dayOfMonth} ${MONTHS[month - 1]}`;
}

const WHEN = { overdue: 'Overdue', today: 'Today', tomorrow: 'Tomorrow', thisWeek: 'This week', nextWeek: 'Next week', month: '', noDate: 'No date', done: 'Done' };

/** What a section is called: "Today", "#Thesis", "!!! Urgent", "Luca". */
export function sectionLabel({ group: g }: PoolSection, today: LocalDate): string {
	switch (g.by) {
		case 'when':
			return g.month == null ? WHEN[g.time] : monthLabel(g.month, today);
		case 'project':
			return g.tag ? `#${g.tag.slug}` : 'No project';
		case 'priority':
			return prioLabel(g.priority);
		case 'person':
			return g.person ?? 'You';
	}
}

/** The date of the sections that are one day. */
export function sectionDate({ group: g }: PoolSection, today: LocalDate): string | null {
	if (g.by !== 'when') return null;
	return g.time === 'today' ? dateLabel(today) : g.time === 'tomorrow' ? dateLabel(today + 1) : null;
}

/** When the notes of a section were written. */
export function noteWhenLabel(w: NoteWhen, today: LocalDate): string {
	return w.month != null ? monthLabel(w.month, today) : { today: 'Today', yesterday: 'Yesterday', thisWeek: 'This week', month: '', unknown: 'Before' }[w.time];
}

export const GROUPING_LABELS: Record<TaskGrouping, string> = { day: 'Day', project: 'Project', priority: 'Priority', person: 'Person' };

/** The day in few words: "1 overdue, 2 today", "Nothing for today". */
export function statsSaid(s: PoolStats): string {
	return [s.overdue > 0 ? `${s.overdue} overdue` : '', s.today > 0 ? `${s.today} today` : ''].filter(Boolean).join(', ') || 'Nothing for today';
}

export const tasksSaid = (count: number) => (count === 1 ? '1 task' : `${count} tasks`);
export const notesSaid = (count: number) => (count === 0 ? 'No notes' : count === 1 ? '1 note' : `${count} notes`);

/** A day in a list: "Today", "Tomorrow", "Yesterday", "Fri 8 Jan", "8 Jan 2028". */
export function dayOf(day: LocalDate, today: LocalDate): string {
	if (day === today) return 'Today';
	if (day === today + 1) return 'Tomorrow';
	if (day === today - 1) return 'Yesterday';
	const near = partsOf(day).year === partsOf(today).year || (day > today && day <= plusMonths(today, 6));
	return near ? dateLabel(day) : yearDateLabel(day);
}

type When = Pick<Task, 'day' | 'time' | 'deadline' | 'deadlineTime'>;

/** When [t] is: its day unless the list says it ([withDay]), and its hour; a deadline alone is "by". */
export function whenOf(t: When, today: LocalDate, withDay = true): string {
	const day = firstDay(t);
	if (day == null) return clockOf(t.time);
	const due = t.day == null || day !== t.day;
	const hour = clockOf(due ? t.deadlineTime : t.time);
	const said = [withDay ? dayOf(day, today) : '', hour].filter(Boolean).join(' ');
	if (!due) return said;
	return said === '' ? 'due' : `by ${said}`;
}

/** ", with Luca and Marta": who else sees what goes there. */
export function withPeople(names: string[]): string {
	if (names.length === 0) return '';
	if (names.length === 1) return `, with ${names[0]}`;
	return `, with ${names[0]} and ${names.length === 2 ? names[1] : `${names.length - 1} more`}`;
}

const projectSaid = (t: PoolTarget) => (t.name == null ? '' : `#${projectSlug(t.name)}${t.fresh ? ' (new)' : ''}`);
const spaceSaid = (s: Space, manySpaces: boolean) => (manySpaces || s.people.length > 0 ? s.name + withPeople(s.people.map((p) => p.name)) : '');

/** What the line being written will be: "Tomorrow 18:00 · !! · #Dinner · Rotaract, with Luca and Marta". */
export function previewOf(t: NewTask, target: PoolTarget, today: LocalDate, manySpaces: boolean): string {
	return [
		whenOf({ ...t, deadline: null }, today),
		t.recurrence ? recurrenceLabel(t.recurrence) : '',
		t.deadline == null ? '' : `by ${dayOf(t.deadline, today)}${t.deadlineTime ? ` ${clockOf(t.deadlineTime)}` : ''}`,
		prioMarks(t.prio),
		projectSaid(target),
		t.who !== '' && t.who !== ME ? `for ${t.who}` : '',
		spaceSaid(target.space, manySpaces)
	]
		.filter(Boolean)
		.join(' · ');
}
