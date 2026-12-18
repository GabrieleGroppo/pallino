import type { SpaceId } from '$lib/data/ids';
import type { DayPart, DayParts } from '$lib/data/settings/AppSettings';
import { DEFAULT_DAY_PARTS, dayPartAt } from '$lib/data/settings/AppSettings';
import { ME, capTags, emptyTask, type NewTask, type Recurrence, type Reminder } from '$lib/data/tasks/Task';
import {
	dateLabel,
	dayOfMoment,
	partsOf,
	weekdayName,
	type LocalDate,
	type LocalDateTime,
	type LocalTime
} from '$lib/logic/time';
import { durationLabel, durationToken, findDuration } from './durations';
import { DW, NUMERIC_DAY, WB, WE, cap, dayOffset, isDayWord } from './words';
import { parseRecurrence, parsedFirst, recurrenceLabel } from './recurrence';
import { REMINDER_RE, parseReminder, reminderLabel } from './reminders';

/*
 * Natural-language pick-up for the task field, in English or Italian: a port of logic/TaskLanguage.kt, same
 * patterns, same order of reading, so a task typed here is the task the phone would make.
 *
 * "Call the notary tomorrow at 5pm by friday !!! #docs @luca &paperwork at the office",
 * "Chiamare il notaio domani alle 17 entro venerdì !!! #docs".
 * The deadline is by when, not when the task is done: it never gives the task its day or time. Priority is one to
 * three exclamation marks on their own; &word is the project; ";" starts a reminder; "~" says how long it takes.
 */

const IT_PART = 'mattina|pomeriggio|sera|notte';
/** The parts of the day with a time in [DayParts], after a day: "tomorrow morning", "domani sera". */
const PARTS = 'morning|afternoon|evening|mattina|pomeriggio|sera';
const HOUR = '(?:[01]?\\d|2[0-3])';
const MINUTES = '[0-5]\\d';
/** A time in English: "5pm", "5:30 pm", "17:30". Only hours and minutes that exist: with am or pm an hour from 1 to 12 ("13pm" stays text). */
const EN_TIME = `(?:1[0-2]|0?[1-9])(?::${MINUTES})?\\s?(?:am|pm)|${HOUR}:${MINUTES}`;
/** A deadline's time; four groups: the English time, the Italian hour, minutes and part. */
const DEADLINE_TIME =
	`(?:at\\s+)?(${EN_TIME})` +
	`|(?:alle|le|ore)(?:\\s+ore)?\\s+([01]?\\d|2[0-3])(?:[:.]([0-5]\\d))?(?:\\s+(?:di|del|della)\\s+(${IT_PART}))?`;

const PRIO_NAMES: Record<number, string> = { 1: 'Urgent', 2: 'High', 3: 'Medium', 4: 'None' };

/** "&project": not inside a word ("R&D"), and not an HTML entity ("&amp;"). */
export const PROJECT_RE = '(?<![\\p{L}\\p{N}&])&([\\p{L}\\p{N}][\\p{L}\\p{N}_-]*)(?![\\p{L}\\p{N}_-]*;)';

const re = (source: string, flags = '') => new RegExp(source, 'u' + flags);
const DEADLINE_RE = re(
	`${WB}(?:by|due|deadline|entro(?:\\s+(?:il|la|lo))?|scadenza)\\s+` +
		`(?:(${DW}|${NUMERIC_DAY})(?:\\s+(${PARTS}))?(?:\\s+(?:${DEADLINE_TIME}))?|${DEADLINE_TIME})${WE}`
);
const DATE_RE = re(`${WB}(${DW}|${NUMERIC_DAY})${WE}`);
/** What makes a day after it a deadline's: a second one ("by friday by monday") isn't taken as the task's day. */
const DEADLINE_BEFORE_RE = re(`${WB}(?:by|due|deadline|entro(?:\\s+(?:il|la|lo))?|scadenza)\\s+$`);
const PART_AFTER_RE = re(`\\s+(${PARTS})${WE}`, 'y');
const PART_TODAY_RE = re(`${WB}(?:(?:this|questa|questo)\\s+(${PARTS})|(stamattina|stamani))${WE}`);
const EN_TIME_RE = re(`\\b(?<!:)(${EN_TIME})\\b`);
const IT_TIME_RE = re(`${WB}(?:alle(?:\\s+ore)?|ore)\\s+(\\d{1,2})(?:[:.](\\d{2}))?(?:\\s+(?:di|del|della)\\s+(${IT_PART}))?${WE}`);
const PRIO_RE = re('(?<!\\S)(!{1,3})(?!\\S)');
const TAG_RE = re('#([\\w-]+)', 'g');
// not inside a word: "a@b.com" is an address, not who the task is for
// "@" with nothing before it: "a@b.com" is an address, not a person
const WHO_RE = re('(?<!\\S)@([\\p{L}\\p{N}_]+)');
// a place nobody saved only after "at" ("in homework", "in the morning" aren't places), and never a little word or a
// number ("at the", "check in at 18"); known places also after "in" and the Italian words (TaskParse)
const LOC_RE = re("\\bat\\s+(?!\\d|today|tomorrow|tonight)(?:the\\s+)?(?!(?:the|a|an|at|in|on|by|to)\\b)([a-z][\\w'-]*)", 'i');
const STARTING_RE = re(`${WB}(?:starting|from|a partire da|da)\\s+$`);
const AT_BEFORE_RE = re('\\bat\\s+$');

/** A match as the Kotlin code reads it: where it is ([start, end)) and its groups, "" for one that didn't take part. */
interface Found {
	start: number;
	end: number;
	value: string;
	g: string[];
}

function found(m: RegExpExecArray | RegExpMatchArray | null): Found | null {
	if (!m) return null;
	const start = m.index ?? 0;
	return { start, end: start + m[0].length, value: m[0], g: Array.from(m, (x) => x ?? '') };
}

function find(r: RegExp, s: string): Found | null {
	r.lastIndex = 0;
	return found(r.exec(s));
}

function findAll(r: RegExp, s: string): Found[] {
	const g = r.flags.includes('g') ? r : new RegExp(r.source, r.flags + 'g');
	return [...s.matchAll(g)].map((m) => found(m)!);
}

function matchAt(r: RegExp, s: string, at: number): Found | null {
	r.lastIndex = at;
	return found(r.exec(s));
}

/** [s] with [start, end) turned into spaces, so the other patterns don't see it and positions stay. */
function blank(s: string, start: number, end: number): string {
	return s.slice(0, start) + ' '.repeat(end - start) + s.slice(end);
}

type Range = [number, number] | null;

/** What a stretch of a task's text is read as (TaskMark.kt): Add shows each in its colour as it is typed. */
export type TaskMark = 'Day' | 'Time' | 'Priority' | 'Tag' | 'Project' | 'Person' | 'Duration' | 'Deadline' | 'Reminder' | 'Repeat' | 'Place';

export { DW, WB, WE, cap, dayOffset };

export class TaskParse {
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
	readonly tagVal: string;
	readonly who: string | null;
	readonly whoVal: string;
	readonly deadlineSet: boolean;
	readonly deadlineWord: string | null;
	readonly deadlineVal: string;
	readonly reminders: Reminder[];
	readonly location: string | null;
	readonly locVal: string;
	/** Feedback chips shown under the field, in the design's order. */
	readonly chips: string[];

	/** The tags as they are written, each once, more than three too. */
	readonly tagsWritten: string[];
	/**
	 * What is read in the text, and where: each stretch with what it is, without the spaces around it (TaskParse.marks).
	 * Add colours them as they are typed, as the guide's legend does; where two overlap, the later one shows.
	 */
	readonly marks: { mark: TaskMark; start: number; end: number }[];

	private readonly today: LocalDate;
	private readonly deadlineTimeRaw: string | null;
	/** Where each thing read is, for the shortcuts to write it anew ([withDate] and the others). */
	private readonly at: {
		repeat: Range;
		repeatPart: Range;
		date: Range;
		part: Range;
		time: Range;
		deadline: Range;
		reminders: Range[];
		prio: Range;
		project: Range;
		tags: { word: string; range: Range }[];
		who: Range;
		loc: Range;
		duration: Range;
	};
	/** The word of the part of the day, without "this" ("morning", "mattina" for "stamattina"), or null. */
	private readonly partWord: string | null;
	private readonly deadlineDay: LocalDate | null;
	private readonly cleanTitle: string;

	constructor(
		private readonly src: string,
		places: string[] = [],
		now: LocalDateTime,
		dayParts: DayParts = DEFAULT_DAY_PARTS
	) {
		const today = dayOfMoment(now);
		this.today = today;
		const durationFound = findDuration(src);
		this.durationMinutes = durationFound?.minutes ?? null;
		const durationRange: Range = durationFound ? [durationFound.start, durationFound.end] : null;
		let low = src.toLowerCase();
		if (durationRange) low = blank(low, durationRange[0], durationRange[1]);
		const repeatMatch = parseRecurrence(src);
		this.recurrence = repeatMatch?.rule ?? null;
		const lowNoRepeat = repeatMatch ? blank(low, repeatMatch.start, repeatMatch.end) : low;

		// one that gives no reminder (";18:75") stays in the title, where it is seen, rather than going without a word
		const reminderMatches = findAll(re(REMINDER_RE, 'g'), lowNoRepeat).filter((m) => parseReminder(m.g[1], now) != null);
		const lowNoReminders = reminderMatches.reduce((acc, m) => blank(acc, m.start, m.end), lowNoRepeat);
		const deadlineMatch = findAll(DEADLINE_RE, lowNoReminders).find((m) => m.g[1] === '' || isDayWord(m.g[1])) ?? null;
		const lowNoDeadline = deadlineMatch ? blank(lowNoReminders, deadlineMatch.start, deadlineMatch.end) : lowNoReminders;
		// a day that exists ("31/02" stays text), and not one after a second "by" ("by friday by monday": friday is the deadline)
		const dateMatch =
			findAll(DATE_RE, lowNoDeadline).find((m) => isDayWord(m.g[1]) && !DEADLINE_BEFORE_RE.test(lowNoDeadline.slice(0, m.start))) ?? null;

		const partMatch: Found | null =
			(dateMatch ? matchAt(PART_AFTER_RE, lowNoDeadline, dateMatch.end) : null) ??
			(repeatMatch ? matchAt(PART_AFTER_RE, lowNoDeadline, repeatMatch.end) : null) ??
			(dateMatch == null ? find(PART_TODAY_RE, lowNoDeadline) : null);
		const part: DayPart | null =
			(partMatch ? (dayPartOf(partMatch.g[1]) ?? dayPartOf(partMatch.g[2])) : null) ?? dayPartOf(dateMatch?.g[1]);

		this.deadlineTimeRaw = (() => {
			if (!deadlineMatch) return null;
			const g = deadlineMatch.g;
			const dPart = dayPartOf(g[2]) ?? dayPartOf(g[1]);
			const t = g[1] !== '' ? g.slice(3, 7) : g.slice(7, 11);
			if (t[0] !== '') return inPart(t[0], dPart);
			if (t[1] !== '') return italianTime(Number(t[1]), t[2] ? Number(t[2]) : null, t[3] || (dPart ? italianPart(dPart) : null));
			return dPart ? hhmm(dayPartAt(dayParts, dPart)) : null;
		})();

		const enTime = find(EN_TIME_RE, lowNoDeadline);
		const itTime = find(IT_TIME_RE, lowNoDeadline);
		const itTimeValue = itTime
			? italianTime(Number(itTime.g[1]), itTime.g[2] ? Number(itTime.g[2]) : null, itTime.g[3] || (part ? italianPart(part) : null))
			: null;
		const italianFirst = itTimeValue != null && (enTime == null || itTime!.start <= enTime.start);
		const timeMatch = italianFirst ? itTime : enTime;
		const prioMatch = find(PRIO_RE, low);
		const projectMatch = find(re(PROJECT_RE), src);
		const tagMatches = findAll(TAG_RE, src);
		const whoMatch = find(WHO_RE, src);
		const names = places.filter((p) => p.trim() !== '').sort((a, b) => b.length - a.length);
		let knownLoc: { m: Found; name: string } | null = null;
		if (names.length > 0) {
			const placeRe = re(
				`${WB}(?:(?:at|in|a|al|alla|allo|presso)\\s+|all')(?:the\\s+)?(` +
					names.map((n) => escapeRegExp(n.trim())).join('|') +
					')(?![\\p{L}\\p{N}])',
				'i'
			);
			const m = find(placeRe, src);
			if (m) knownLoc = { m, name: names.find((n) => n.trim().toLowerCase() === m.g[1].toLowerCase())!.trim() };
		}
		const locMatch = knownLoc?.m ?? find(LOC_RE, src);

		this.dateSet = dateMatch != null || timeMatch != null || this.recurrence != null || partMatch != null;
		this.dateWord = dateMatch?.g[1] ?? null;
		this.time =
			(italianFirst ? itTimeValue : enTime ? inPart(enTime.g[1], part) : null) ?? (part ? hhmm(dayPartAt(dayParts, part)) : null);
		const repeatFirst = repeatMatch ? parsedFirst(repeatMatch, today) : null;
		const repeatDayLabel = repeatFirst != null && repeatFirst !== today ? weekdayName(repeatFirst, true) : null;
		this.dateVal = this.dateSet
			? [this.dateWord ? dateWordLabel(this.dateWord, today) : (repeatDayLabel ?? 'Today'), this.time].filter(Boolean).join(' · ')
			: '';

		this.prio = prioMatch ? 4 - prioMatch.g[1].length : null;
		this.prioVal = this.prio != null ? prioLabel(this.prio) : '';
		this.projectToken = projectMatch?.g[1] ?? null;
		this.tags = capTags(tagMatches.map((m) => m.g[1]).filter((t) => t !== ''));
		this.tagVal = this.tags.length === 0 ? '' : '#' + this.tags[0] + (this.tags.length > 1 ? ` +${this.tags.length - 1}` : '');
		this.who = whoMatch?.g[1] ?? null;
		this.whoVal = this.who ? '@' + cap(this.who) : '';

		this.deadlineSet = deadlineMatch != null;
		this.deadlineWord = deadlineMatch && deadlineMatch.g[1] !== '' ? deadlineMatch.g[1] : null;
		const deadlineDayWord = this.deadlineWord ?? (this.deadlineSet ? this.dateWord : null);
		this.deadlineVal = this.deadlineSet
			? [deadlineDayWord ? cap(deadlineDayWord) : 'Today', this.deadlineTimeRaw].filter(Boolean).join(' · ')
			: '';
		this.deadlineDay = this.deadlineSet ? today + (deadlineDayWord ? dayOffset(deadlineDayWord, today) : 0) : null;

		this.reminders = reminderMatches.map((m) => parseReminder(m.g[1], now)).filter((r): r is Reminder => r != null);
		this.location = locMatch?.g[1] ?? null;
		this.locVal = knownLoc?.name ?? (this.location ? cap(this.location) : '');

		const chips: string[] = [];
		if (this.dateSet) chips.push(this.dateVal);
		if (this.durationMinutes != null) chips.push(durationLabel(this.durationMinutes));
		if (this.recurrence) chips.push(recurrenceLabel(this.recurrence));
		if (this.deadlineSet) chips.push(`Deadline ${this.deadlineVal}`);
		if (this.prio != null) chips.push(this.prioVal);
		if (this.projectToken != null) chips.push(`&${this.projectToken}`);
		if (this.tags.length > 0) chips.push(this.tagVal);
		if (this.who != null) chips.push(this.whoVal);
		if (this.location != null) chips.push(this.locVal);
		for (const r of this.reminders) {
			const l = reminderLabel(r, today);
			chips.push('Remind ' + l.charAt(0).toLowerCase() + l.slice(1));
		}
		this.chips = chips;

		// a start date can have an introductory phrase when the task repeats
		let dateRange: Range = null;
		if (dateMatch) {
			const before = repeatMatch ? find(STARTING_RE, low.slice(0, dateMatch.start)) : null;
			dateRange = [before ? before.start : dateMatch.start, dateMatch.end];
		}
		// the time plus a preceding "at"; an Italian one has its "alle" already
		let timeRange: Range = null;
		if (italianFirst && itTime) timeRange = [itTime.start, itTime.end];
		else if (timeMatch) {
			const before = find(AT_BEFORE_RE, low.slice(0, timeMatch.start));
			timeRange = [before ? before.start : timeMatch.start, timeMatch.end];
		}
		const r = (m: Found | null): Range => (m ? [m.start, m.end] : null);
		const repeatRange: Range = repeatMatch ? [repeatMatch.start, repeatMatch.end] : null;
		this.at = {
			repeat: repeatRange,
			// the part of the day written right after the repeat ("every monday evening") goes with it
			repeatPart: partMatch && repeatMatch && partMatch.start === repeatMatch.end ? r(partMatch) : null,
			date: dateRange,
			part: r(partMatch),
			time: timeRange,
			deadline: r(deadlineMatch),
			reminders: reminderMatches.map(r),
			prio: r(prioMatch),
			project: r(projectMatch),
			tags: tagMatches.map((m) => ({ word: m.g[1], range: r(m) })),
			who: r(whoMatch),
			loc: r(locMatch),
			duration: durationRange
		};
		this.partWord = partMatch ? partMatch.g[1] || 'mattina' : null;
		this.tagsWritten = tagMatches
			.map((m) => m.g[1])
			.filter((t, i, all) => t !== '' && all.findIndex((x) => x.toLowerCase() === t.toLowerCase()) === i);
		const marks: [TaskMark, Range][] = [
			['Repeat', repeatRange],
			['Day', dateRange],
			['Time', r(partMatch)],
			['Time', timeRange],
			['Deadline', r(deadlineMatch)],
			...reminderMatches.map((m): [TaskMark, Range] => ['Reminder', r(m)]),
			['Priority', r(prioMatch)],
			['Project', r(projectMatch)],
			...tagMatches.map((m): [TaskMark, Range] => ['Tag', r(m)]),
			['Person', r(whoMatch)],
			['Place', r(locMatch)],
			['Duration', durationRange]
		];
		this.marks = marks.flatMap(([mark, range]) => {
			if (!range) return [];
			let a = Math.max(0, range[0]);
			let b = Math.min(src.length, range[1]);
			while (a < b && /\s/u.test(src[a])) a++;
			while (b > a && /\s/u.test(src[b - 1])) b--;
			return a < b ? [{ mark, start: a, end: b }] : [];
		});
		this.cleanTitle = cap(
			this.without([
				repeatMatch ? [repeatMatch.start, repeatMatch.end] : null,
				r(deadlineMatch),
				dateRange,
				r(partMatch),
				timeRange,
				r(prioMatch),
				r(whoMatch),
				r(locMatch),
				r(projectMatch),
				durationRange,
				...tagMatches.map(r),
				...reminderMatches.map(r)
			]).replace(/[,.;]+$/u, '')
		);
	}

	/** The deadline's time as it is read ("17:00", "5pm"), or null: none, or a deadline for the whole day. */
	get deadlineAt(): string | null {
		return this.deadlineTimeRaw;
	}

	/** The title once every recognised token is out. */
	get title(): string {
		return this.cleanTitle || 'Untitled task';
	}

	// ---- the text with one thing written anew (TaskParse.withDate and the others): what the shortcuts on Add write ----

	private append(base: string, token: string | null | undefined): string {
		return token == null ? base : base === '' ? token : `${base} ${token}`;
	}

	/** The text with the day replaced ("tomorrow", "5/12"; null takes it away); a part of the day goes with the new day. */
	withDate(word: string | null): string {
		return this.append(this.without([this.at.date, this.at.part]), word == null ? null : [word, this.partWord].filter(Boolean).join(' '));
	}

	/** The text with the time replaced ("17:30"; null takes it away); a part of the day, which gave a time, goes too. */
	withTime(t: string | null): string {
		return this.append(this.without([this.at.time, this.at.part]), t == null ? null : `at ${t}`);
	}

	/** The text with the day and time both taken away. */
	withoutDate(): string {
		return this.without([this.at.date, this.at.time, this.at.part]);
	}

	/** The text with the priority replaced (1 to 3; null takes it away). */
	withPrio(p: number | null): string {
		return this.append(this.without([this.at.prio]), p != null && p >= 1 && p <= 3 ? prioMarks(p) : null);
	}

	/** The text with the duration replaced (in minutes; null takes it away): "~1h30". */
	withDuration(minutes: number | null): string {
		return this.append(this.without([this.at.duration]), minutes == null ? null : '~' + durationToken(minutes));
	}

	/** The text with the &project replaced (null takes it away). */
	withProject(slug: string | null): string {
		return this.append(this.without([this.at.project]), slug == null ? null : `&${slug}`);
	}

	/** The text with the deadline replaced (both null take it away): "by fri", "by tomorrow 17:00", "by 17:00". */
	withDeadline(day: string | null, time: string | null = null): string {
		return this.append(this.without([this.at.deadline]), day == null && time == null ? null : ['by', day, time].filter(Boolean).join(' '));
	}

	/** The text with its reminders replaced by one (";tomorrow morning", ";30m"; null takes them away). */
	withReminder(token: string | null): string {
		return this.append(this.without(this.at.reminders), token == null ? null : `;${token}`);
	}

	/** The text with the repeat replaced ("every week"; null takes it away). */
	withRepeat(phrase: string | null): string {
		const part = this.at.repeatPart ? this.partWord : null;
		return this.append(this.without([this.at.repeat, this.at.repeatPart]), phrase == null ? null : [phrase, part].filter(Boolean).join(' '));
	}

	/** The text with #[tag] at its end, unless it is written already. */
	withTag(tag: string): string {
		const has = this.at.tags.some((t) => t.word.toLowerCase() === tag.toLowerCase());
		return this.append(this.without([]), has ? null : `#${tag}`);
	}

	/** The text without #[tag]. */
	withoutTag(tag: string): string {
		return this.without(this.at.tags.filter((t) => t.word.toLowerCase() === tag.toLowerCase()).map((t) => t.range));
	}

	/** The text with "@[mention]" as who it is for (null takes it away). */
	withPerson(mention: string | null): string {
		return this.append(this.without([this.at.who]), mention == null ? null : `@${mention}`);
	}

	/** The text with "at [place]" as where (null takes it away). */
	withPlace(place: string | null): string {
		const p = place?.trim();
		return this.append(this.without([this.at.loc]), p ? `at ${p}` : null);
	}

	private without(ranges: Range[]): string {
		const chars = this.src.split('');
		for (const range of ranges) {
			if (!range) continue;
			for (let i = range[0]; i < range[1] && i < chars.length; i++) chars[i] = ' ';
		}
		return chars.join('').replace(/\s+/gu, ' ').trim();
	}

	/** The task the text describes, in [space]; the store gives it an id, its project and its person. */
	toTask(space: SpaceId): NewTask {
		const day =
			this.dateWord != null
				? this.today + dayOffset(this.dateWord, this.today)
				: this.recurrence != null
					? parsedFirst(parseRecurrence(this.src)!, this.today)
					: this.time != null
						? this.today
						: null;
		const who = this.who;
		return {
			...emptyTask(space),
			title: this.title,
			day,
			time: this.time != null ? formatTime(this.time) : '',
			deadline: this.deadlineDay,
			deadlineTime: this.deadlineTimeRaw != null ? formatTime(this.deadlineTimeRaw) : '',
			prio: this.prio ?? 4,
			durationMinutes: this.durationMinutes,
			tags: this.tags,
			who: who == null ? '' : who.toLowerCase() === 'me' || who.toLowerCase() === 'io' ? ME : cap(who),
			location: this.locVal,
			reminders: this.reminders,
			recurrence: this.recurrence
		};
	}
}

function escapeRegExp(s: string): string {
	return s.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
}

/** "morning", "mattina", "stamattina" → Morning; "afternoon", "pomeriggio" → Afternoon; "evening", "sera", "tonight", "stasera" → Evening. */
export function dayPartOf(word: string | null | undefined): DayPart | null {
	switch ((word ?? '').toLowerCase()) {
		case 'morning':
		case 'mattina':
		case 'stamattina':
		case 'stamani':
			return 'Morning';
		case 'afternoon':
		case 'pomeriggio':
			return 'Afternoon';
		case 'evening':
		case 'sera':
		case 'tonight':
		case 'stasera':
			return 'Evening';
		default:
			return null;
	}
}

function italianPart(part: DayPart): string {
	return part === 'Morning' ? 'mattina' : part === 'Afternoon' ? 'pomeriggio' : 'sera';
}

/** "8:30" in the afternoon or evening is 20:30; "8pm", "20:30" and a morning's times stay as written. */
function inPart(raw: string, part: DayPart | null): string {
	if (part == null || part === 'Morning') return raw;
	const m = /^(\d{1,2}):(\d{2})$/u.exec(raw);
	if (!m) return raw;
	const h = Number(m[1]);
	return h >= 1 && h <= 11 ? `${h + 12}:${m[2]}` : raw;
}

/** "21:00", as [formatTime] reads it. */
function hhmm(t: LocalTime): string {
	return `${Math.floor(t / 60)}:${String(t % 60).padStart(2, '0')}`;
}

/** 1 → "!!!", 2 → "!!", 3 → "!", 4 (none) → "". */
export function prioMarks(p: number): string {
	return p >= 1 && p <= 3 ? '!'.repeat(4 - p) : '';
}

/** "!!! Urgent", or "No priority". */
export function prioLabel(p: number): string {
	return p >= 1 && p <= 3 ? `${prioMarks(p)} ${PRIO_NAMES[p]}` : 'No priority';
}

/** "Charity dinner", "&charity-dinner" and "CharityDinner" are the same project. */
export function projectKey(name: string): string {
	return name.toLowerCase().replace(/[^\p{L}\p{N}]/gu, '');
}

/** "Charity dinner" → "Charity-dinner", to write after &. */
export function projectSlug(name: string): string {
	return name.trim().replace(/\s+/gu, '-');
}

/** A project name from what was typed after &: "charity-dinner" → "Charity dinner". */
export function projectNameFrom(token: string): string {
	return cap(token.replace(/[-_]/g, ' ').trim());
}

/** An & word being typed right before the cursor: what follows & so far, or null. */
export function projectTokenAtCursor(text: string, cursor: number): string | null {
	return re('(?<![\\p{L}\\p{N}&])&([\\p{L}\\p{N}_-]*)$').exec(text.slice(0, Math.max(0, Math.min(cursor, text.length))))?.[1] ?? null;
}

/** An @ word being typed right before the cursor: what follows @ so far, or null. */
export function personTokenAtCursor(text: string, cursor: number): string | null {
	return re('(?<!\\S)@([\\p{L}\\p{N}_]*)$').exec(text.slice(0, Math.max(0, Math.min(cursor, text.length))))?.[1] ?? null;
}

/**
 * "tomorrow" → "Tomorrow", "3/11" → "Tue 3 Nov"; a day in another year says it ("Mon 1 Nov 2027"), or it would look
 * like this year's.
 */
export function dateWordLabel(word: string, today: LocalDate): string {
	if (!/^\d{1,2}\/\d{1,2}(?:\/\d{4})?$/u.test(word)) return cap(word);
	const day = today + dayOffset(word, today);
	const { year } = partsOf(day);
	return dateLabel(day) + (year !== partsOf(today).year ? ` ${year}` : '');
}

/** The word to write for [day]: "today", "tomorrow", or "5/12", which [dayOffset] reads back. */
export function dateWordFor(day: LocalDate, today: LocalDate): string {
	if (day === today) return 'today';
	if (day === today + 1) return 'tomorrow';
	const { year, month, dayOfMonth } = partsOf(day);
	const short = `${dayOfMonth}/${month}`;
	return today + dayOffset(short, today) === day ? short : `${short}/${year}`;
}

/** "5pm" → "5:00 PM", "17:30" → "5:30 PM". */
export function formatTime(raw: string): string {
	const m = /^(\d{1,2})(?::(\d{2}))?\s?(am|pm)?$/u.exec(raw.trim().toLowerCase());
	if (!m) return raw;
	let h = Number(m[1]);
	const min = m[2] || '00';
	const suffix = m[3] || (h >= 12 ? 'pm' : 'am');
	if (h > 12) h -= 12;
	if (h === 0) h = 12;
	return `${h}:${min} ${suffix.toUpperCase()}`;
}

/**
 * An Italian time, as "17:30": "alle 17.30", "alle 5 di pomeriggio". An hour from 1 to 6 with nothing after it is in
 * the afternoon ("alle 5" is 17:00); "di mattina" keeps the morning.
 */
export function italianTime(hour: number, minute: number | null, part: string | null): string | null {
	if (hour > 23 || (minute ?? 0) > 59) return null;
	let h: number;
	if (part === 'mattina') h = hour;
	else if (part != null) h = hour < 12 ? hour + 12 : hour;
	else if (hour >= 1 && hour <= 6) h = hour + 12;
	else h = hour;
	return `${h}:${String(minute ?? 0).padStart(2, '0')}`;
}
