import { noteTypeOf, type Note, type NoteType } from '$lib/data/notes/Note';
import { MAX_DURATION_MINUTES, MAX_TAGS, NO_HABIT, type HabitProgress, type Reminder, type Task } from '$lib/data/tasks/Task';
import { readRecurrence, recurrenceJson } from '$lib/logic/tasks/recurrence';
import { decodeReminder, encodeReminder } from '$lib/logic/tasks/reminders';
import { isoDate, parseIsoDate, type LocalDate } from '$lib/logic/time';
import type { Json } from './SyncExchange';

/*
 * Notes and tasks as `data` (pallino-cloud's DATA.md, schema 1), which the account keeps without reading it: the app's
 * NoteDataCodec and TaskDataCodec. Written over what was last received, so that the fields a newer client wrote go
 * back as they came; read tolerantly: what is missing or unknown is its default, never a refused record.
 */

const text = (o: Json, key: string): string => (typeof o[key] === 'string' ? (o[key] as string) : '');
const bool = (o: Json, key: string): boolean => o[key] === true;
const strings = (o: Json, key: string): string[] => (Array.isArray(o[key]) ? (o[key] as unknown[]).filter((x): x is string => typeof x === 'string') : []);
const day = (o: Json, key: string): LocalDate | null => (typeof o[key] === 'string' ? parseIsoDate(o[key] as string) : null);
const isoDay = (d: LocalDate | null) => (d == null ? null : isoDate(d));

/** What of a note goes in `data`: everything of its header but where it is. */
export interface NoteHeader {
	type: NoteType;
	pinned: boolean;
	archived: boolean;
	tags: string[];
	createdAt: string | null;
}

export function noteHeaderOf(n: Note): NoteHeader {
	return { type: n.type, pinned: n.pinned, archived: n.archived, tags: n.tags, createdAt: n.createdAt };
}

export function writeNoteData(h: NoteHeader, raw: Json | null): Json {
	return { ...(raw ?? {}), schema: 1, type: h.type, pinned: h.pinned, archived: h.archived, tags: h.tags, created_at: h.createdAt };
}

export function readNoteData(data: Json): NoteHeader {
	const created = typeof data.created_at === 'string' && !Number.isNaN(Date.parse(data.created_at)) ? data.created_at : null;
	return {
		type: noteTypeOf(typeof data.type === 'string' ? data.type : null),
		pinned: bool(data, 'pinned'),
		archived: bool(data, 'archived'),
		tags: strings(data, 'tags').slice(0, MAX_TAGS),
		createdAt: created
	};
}

function habitJson(h: HabitProgress): Json {
	return { total: h.total, streak: h.streak, best: h.best, lastCompleted: isoDay(h.lastCompleted), lastScheduled: isoDay(h.lastScheduled) };
}

function readHabit(o: unknown): HabitProgress {
	if (o == null || typeof o !== 'object' || Array.isArray(o)) return NO_HABIT;
	const v = o as Json;
	const n = (x: unknown) => (typeof x === 'number' && Number.isFinite(x) && x > 0 ? Math.floor(x) : 0);
	return { total: n(v.total), streak: n(v.streak), best: n(v.best), lastCompleted: day(v, 'lastCompleted'), lastScheduled: day(v, 'lastScheduled') };
}

/** [task]'s data over [raw] (the `data` last received, null: none), with [who] as it travels. */
export function writeTaskData(task: Task, who: string, raw: Json | null): Json {
	return {
		...(raw ?? {}),
		schema: 1,
		title: task.title,
		desc: task.desc,
		due: isoDay(task.day),
		time: task.time,
		deadline: isoDay(task.deadline),
		deadlineTime: task.deadlineTime,
		prio: task.prio,
		durationMinutes: task.durationMinutes,
		tags: task.tags,
		who,
		location: task.location,
		done: task.done,
		started: task.started,
		reminders: task.reminders.map(encodeReminder),
		recurrence: task.recurrence ? recurrenceJson(task.recurrence) : null,
		habit: habitJson(task.habit),
		source: task.source
	};
}

/** The task [data] describes, in [envelope] (its id, space and links, which travel apart); `who` as it came. */
export function readTaskData(data: Json, envelope: Task): Task {
	const prio = typeof data.prio === 'number' && Number.isInteger(data.prio) && data.prio >= 1 && data.prio <= 4 ? data.prio : 4;
	const minutes = data.durationMinutes;
	return {
		...envelope,
		title: text(data, 'title'),
		desc: text(data, 'desc'),
		day: day(data, 'due'),
		time: text(data, 'time'),
		deadline: day(data, 'deadline'),
		deadlineTime: text(data, 'deadlineTime'),
		prio,
		// from a minute to a day, as the app writes them; anything else is no duration
		durationMinutes: typeof minutes === 'number' && Number.isInteger(minutes) && minutes >= 1 && minutes <= MAX_DURATION_MINUTES ? minutes : null,
		tags: strings(data, 'tags'),
		who: text(data, 'who'),
		location: text(data, 'location'),
		done: bool(data, 'done'),
		started: bool(data, 'started'),
		reminders: strings(data, 'reminders')
			.map(decodeReminder)
			.filter((r): r is Reminder => r != null),
		recurrence: readRecurrence(data.recurrence),
		habit: readHabit(data.habit),
		source: text(data, 'source')
	};
}

/** `who` as `data` has it, or empty. */
export function whoOf(data: Json): string {
	return text(data, 'who');
}

/** [raw] as an object, or null (what can't be read is as if nothing had come). */
export function parseRaw(raw: string | null | undefined): Json | null {
	if (!raw) return null;
	try {
		const v = JSON.parse(raw);
		return v && typeof v === 'object' && !Array.isArray(v) ? (v as Json) : null;
	} catch {
		return null;
	}
}
