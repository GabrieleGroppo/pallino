import { personKey, type Space } from '$lib/data/spaces/Space';
import { clockOf, dayOf, hourLabel } from '$lib/logic/pool/labels';
import { daysOffered } from '$lib/logic/pool/offered';
import { mentionOf } from '$lib/logic/pool/people';
import type { PoolTag } from '$lib/logic/pool/Pool';
import { hourAlone, PoolLine, tagKey } from '$lib/logic/pool/PoolLine';
import { plainDayWord, timeWordFor } from '$lib/logic/pool/taskLine';
import type { TaskMark } from '$lib/logic/tasks/TaskLanguage';
import { prioLabel, prioMarks } from '$lib/logic/tasks/TaskLanguage';
import { durationLabel, durationSuggestions, durationToken } from '$lib/logic/tasks/durations';
import { recurrenceLabel } from '$lib/logic/tasks/recurrence';
import { encodeReminder, reminderLabel, reminderSuggestions, timeOf } from '$lib/logic/tasks/reminders';
import { parseIsoTime, timeOfMoment, type LocalDate, type LocalDateTime, type LocalTime } from '$lib/logic/time';
import type { SpaceId } from '$lib/data/ids';

/* What a task can have, for the chips of a new one. Port of ui/pool/TaskChips.kt. */

/** A choice of a part: what it writes on the line, or the picker it opens. */
export interface PartChoice {
	label: string;
	on: boolean;
	/** The line with it. */
	text?: () => string;
	pick?: { kind: 'date'; value: LocalDate | null; put: (day: LocalDate) => string } | { kind: 'time'; value: LocalTime | null; put: (time: LocalTime) => string };
}

export interface TaskPart {
	label: string;
	icon: string;
	/** The colour its words have on the line. */
	mark: TaskMark;
	/** What the line says of it; null for nothing. */
	said: string | null;
	/** The same where there is little room ("!!"). */
	short?: string;
	choices: () => PartChoice[];
	/** The line without it. */
	without: () => string;
}

const HOURS = ['9:00', '13:00', '18:00', '21:00'];
const REPEATS = ['every day', 'every weekday', 'every week', 'every month', 'every year'];

/** All that [line] says, or can say, of its task; [space] is where the task goes, for the people in it. */
export function taskParts(line: PoolLine, tags: PoolTag[], space: Space | null, today: LocalDate, now: LocalDateTime): TaskPart[] {
	const t = line.task('' as SpaceId);
	const people = (space?.people ?? []).map((p) => p.name);
	const time = timeOf(t.time);

	const days = (now: LocalDate | null, put: (day: LocalDate) => string): PartChoice[] => {
		const offered = daysOffered(today);
		const other = now != null && !offered.some((d) => d.day === now);
		return [
			...offered.map((d) => ({ label: d.label, on: d.day === now, text: () => put(d.day) })),
			{ label: other ? dayOf(now, today) : 'Pick a day…', on: other, pick: { kind: 'date', value: now, put } }
		];
	};
	const onDay = (day: LocalDate) => line.put({ edit: (l) => l.withDay(plainDayWord(day, today)) });
	const byDay = (day: LocalDate) => line.put({ deadline: { day: plainDayWord(day, today), time: null } });
	const at = (word: string) => hourAlone(line.put({ edit: (l) => l.withTime(word) }));
	const reminder = t.reminders[0];
	const sameReminder = (token: string) => {
		const typed = new PoolLine(`x ;${token}`, now).task('' as SpaceId).reminders[0];
		return reminder != null && typed != null && encodeReminder(typed) === encodeReminder(reminder);
	};

	const parts: (TaskPart | false)[] = [
		{ label: 'Date', icon: 'calendar', mark: 'Day', said: t.day == null ? null : dayOf(t.day, today), choices: () => days(t.day, onDay), without: () => line.put({ edit: (l) => l.withDay(null) }) },
		{
			label: 'Time',
			icon: 'clock',
			mark: 'Time',
			said: t.time ? clockOf(t.time) : null,
			choices: () => {
				const word = time == null ? null : timeWordFor(time);
				const other = word != null && !HOURS.includes(word);
				return [
					...HOURS.map((h) => ({ label: hourLabel(parseIsoTime(h.padStart(5, '0'))!), on: h === word, text: () => at(h) })),
					{ label: other ? clockOf(t.time) : 'Pick a time…', on: other, pick: { kind: 'time', value: time, put: (x) => at(timeWordFor(x)) } }
				];
			},
			without: () => line.put({ edit: (l) => l.withTime(null) })
		},
		{
			label: 'Priority',
			icon: 'flag',
			mark: 'Priority',
			said: t.prio < 4 ? prioLabel(t.prio) : null,
			short: prioMarks(t.prio),
			choices: () => [1, 2, 3].map((p) => ({ label: prioLabel(p), on: t.prio === p, text: () => line.put({ edit: (l) => l.withPriority(p) }) })),
			without: () => line.put({ edit: (l) => l.withPriority(null) })
		},
		tags.length > 0 && {
			label: 'Project',
			icon: 'folder',
			mark: 'Project',
			said: line.name == null ? null : `#${line.name}`,
			choices: () => tags.map((p) => ({ label: `#${p.slug}`, on: line.name != null && tagKey(line.name) === p.key, text: () => line.put({ edit: (l) => l.inProject(p.slug) }) })),
			without: () => line.put({ edit: (l) => l.inProject(null) })
		},
		people.length > 0 && {
			label: 'Person',
			icon: 'person',
			mark: 'Person',
			said: line.who == null ? null : (people.find((n) => personKey(mentionOf(n, people)) === personKey(line.who!)) ?? `@${line.who}`),
			choices: () =>
				people.map((name) => {
					const mention = mentionOf(name, people);
					return { label: name, on: line.who != null && personKey(line.who) === personKey(mention), text: () => line.put({ edit: (l) => l.withPerson(mention) }) };
				}),
			without: () => line.put({ edit: (l) => l.withPerson(null) })
		},
		{
			label: 'Reminder',
			icon: 'bell',
			mark: 'Reminder',
			said: reminder ? reminderLabel(reminder, today) : null,
			choices: () => reminderSuggestions('', line.hasDay, timeOfMoment(now)).map((r) => ({ label: r.label, on: sameReminder(r.token), text: () => line.put({ reminder: r.token }) })),
			without: () => line.put({ reminder: null })
		},
		{
			label: 'Deadline',
			icon: 'deadline',
			mark: 'Deadline',
			said: t.deadline == null ? null : dayOf(t.deadline, today) + (t.deadlineTime ? ` ${clockOf(t.deadlineTime)}` : ''),
			choices: () => days(t.deadline, byDay),
			without: () => line.put({ deadline: null })
		},
		{
			label: 'Duration',
			icon: 'hourglass',
			mark: 'Duration',
			said: t.durationMinutes ? durationLabel(t.durationMinutes) : null,
			choices: () => durationSuggestions('').map((d) => ({ label: durationLabel(d), on: t.durationMinutes === d, text: () => line.put({ edit: (l) => l.withDuration(durationToken(d)) }) })),
			without: () => line.put({ edit: (l) => l.withDuration(null) })
		},
		{
			label: 'Repeat',
			icon: 'repeat',
			mark: 'Repeat',
			said: t.recurrence ? recurrenceLabel(t.recurrence) : null,
			choices: () =>
				REPEATS.map((r) => ({
					label: r[0].toUpperCase() + r.slice(1),
					on: t.recurrence != null && recurrenceLabel(t.recurrence).toLowerCase() === r,
					text: () => line.put({ edit: (l) => l.withRepeat(r) })
				})),
			without: () => line.put({ edit: (l) => l.withRepeat(null) })
		}
	];
	return parts.filter((p) => p !== false);
}

export const MARK_HUES: Record<TaskMark, string> = {
	Day: '#3b82f6',
	Time: '#0ea5e9',
	Priority: '#ef4444',
	Tag: '#8b5cf6',
	Project: '#8b5cf6',
	Person: '#10b981',
	Duration: '#14b8a6',
	Deadline: '#f97316',
	Reminder: '#ec4899',
	Repeat: '#6366f1'
};
