import type { SpaceId } from '$lib/data/ids';
import type { DayParts } from '$lib/data/settings/AppSettings';
import type { HabitProgress, NewTask, Recurrence, Reminder, Task } from '$lib/data/tasks/Task';
import type { TaskMark } from '$lib/logic/tasks/TaskLanguage';
import type { LocalDate, LocalDateTime } from '$lib/logic/time';

/*
 * What the shared Kotlin/JS core (core/dist, the `:core` module of the Android repository) does for the web: it reads
 * what is written on Add, it has the rules of repeats, streaks, reminders and deadlines, and Mistral's API. Only plain
 * values cross this boundary: no Kotlin object reaches Svelte state, the SQLite worker or a sync message.
 */

/** A task's text as Add reads it: what it says, where each part is, and the same text with one part written anew. */
export interface ParsedTask {
	/** The text without what was read: the task's title ("Untitled task" when nothing is left). */
	readonly title: string;
	readonly durationMinutes: number | null;
	readonly recurrence: Recurrence | null;
	readonly dateSet: boolean;
	readonly dateWord: string | null;
	/** The time written ("domani sera alle 8" is 20:00), or else the part of the day's, as "20:00" or "5pm". */
	readonly time: string | null;
	readonly dateVal: string;
	readonly prio: number | null;
	readonly prioVal: string;
	/** The word after &, as typed; the store turns it into a project of the space. */
	readonly projectToken: string | null;
	/** The first #tags written, three at most. */
	readonly tags: string[];
	/** Every #tag written, past the first three too. */
	readonly tagsWritten: string[];
	readonly tagVal: string;
	readonly who: string | null;
	readonly whoVal: string;
	readonly deadlineSet: boolean;
	readonly deadlineWord: string | null;
	readonly deadlineVal: string;
	/** The deadline's time as it is read ("17:00", "5pm"), or null: none, or a deadline for the whole day. */
	readonly deadlineAt: string | null;
	readonly reminders: Reminder[];
	/** Feedback chips shown under the field, in the design's order. */
	readonly chips: string[];
	/** Each stretch read, with what it is, without the spaces around it: Add colours them as they are typed. */
	readonly marks: { mark: TaskMark; start: number; end: number }[];
	withDate(word: string | null): string;
	withTime(time: string | null): string;
	withoutDate(): string;
	withPrio(priority: number | null): string;
	withDuration(minutes: number | null): string;
	withProject(slug: string | null): string;
	withDeadline(day: string | null, time?: string | null): string;
	withReminder(token: string | null): string;
	withRepeat(phrase: string | null): string;
	withTag(tag: string): string;
	withoutTag(tag: string): string;
	withPerson(mention: string | null): string;
	/** The task the text describes, in [space]; the store gives it an id, its project and its person. */
	toTask(space: SpaceId): NewTask;
}

/** One occurrence of a repeating task completed: its next day, its statistics, and what happens to its subtasks. */
export interface OccurrencePlan {
	day: LocalDate;
	anchorDay: number;
	habit: HabitProgress;
	resetChild(day: LocalDate | null, recurring: boolean, reopen: (date: LocalDate | null) => void): void;
}

export interface RecurrenceCore {
	/** Strictly after [completed] for a fixed schedule; missed dates are skipped without creating tasks. */
	next(rule: Recurrence, scheduled: LocalDate, completed: LocalDate): LocalDate;
	/** No streak while the current occurrence is overdue; its best and total are never lost. */
	currentStreak(t: Pick<Task, 'habit' | 'day' | 'done'>, today: LocalDate): number;
	complete(rule: Recurrence, scheduled: LocalDate, today: LocalDate, previous: HabitProgress): OccurrencePlan;
}

export interface ReminderCore {
	/** When [t]'s reminders go off, each local minute once, in order; none for a task done or someone else's. */
	times(t: Pick<Task, 'day' | 'time' | 'who' | 'done' | 'reminders'>, lead: number | null): LocalDateTime[];
	/** Whether [t]'s deadline has gone by at [now]: from the minute after its time, or the day after a whole day. */
	deadlinePassed(t: Pick<Task, 'deadline' | 'deadlineTime'>, now: LocalDateTime): boolean;
}

/** Mistral's API: what is asked and what an answer means. The exchange is the browser's (data/ai/mistral.ts). */
export interface MistralCore {
	/** A GET that answers only to a key that may use the model. */
	readonly keyCheck: string;
	/** Where a [question] is posted. */
	readonly questions: string;
	/** The header with the key: its name and its value. */
	authorization(key: string): [string, string];
	/** The body that asks for JSON in [system]'s format about [input]. */
	question(system: string, input: string, maxTokens: number): string;
	/** What an answer comes to; with Ok, its text, null when the model didn't finish by itself. */
	read(status: number, body: string): { status: 'Ok' | 'KeyRejected' | 'NoCredit' | 'RateLimited' | 'Failed'; text: string | null };
}

export interface TaskCore {
	readonly recurrence: RecurrenceCore;
	readonly reminders: ReminderCore;
	readonly mistral: MistralCore;
	parse(text: string, now: LocalDateTime, dayParts?: DayParts): ParsedTask;
}
