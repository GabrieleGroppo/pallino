import type { SpaceId } from '$lib/data/ids';
import type { DayParts } from '$lib/data/settings/AppSettings';
import type { NewTask } from '$lib/data/tasks/Task';
import { parseTask } from '$lib/logic/core/sharedCore';
import type { ParsedTask } from '$lib/logic/core/TaskCore';
import { projectKey, type TaskMark } from '$lib/logic/tasks/TaskLanguage';
import type { LocalDateTime } from '$lib/logic/time';
import { plainWords } from './plainWords';

/* Port of logic/pool/PoolLine.kt. */

const UNTITLED = 'Untitled task';

/** Stands in for a "#" that calls nothing up, which the shared reading would take out of the title. */
const NUMBER_SIGN = '＃';

/** "#thesis", "#caffè-bar", "#2027-trip": a letter at least, and not inside a word or an address. */
const HASH = /(?<![\p{L}\p{N}#&/])#(?=[\p{N}_-]*\p{L})([\p{L}\p{N}][\p{L}\p{N}_-]*)/u;
const TYPED_HASH = /(?<!\S)#([\p{L}\p{N}_-]*)$/u;
const TYPED_AT = /(?<!\S)@([\p{L}\p{N}_]*)$/u;
const AT_TIME = / at (\d{1,2}:\d{2})/gu;

const escaped = (s: string) => s.replace(/[\\^$.*+?()[\]{}|/]/g, '\\$&');

/** What makes two names after "#" the same project: "Charity dinner", "#charity-dinner" and "#CharityDinner". */
export function tagKey(name: string): string {
	return projectKey(name) || name.trim().toLowerCase();
}

/** "tomorrow at 18:00" → "tomorrow 18:00": the hour a choice writes, as short as it is read. */
export function hourAlone(text: string): string {
	return text.replace(AT_TIME, ' $1');
}

export interface LineMark {
	mark: TaskMark;
	start: number;
	end: number;
}

/**
 * What is written in the one line, read: the shared reading (logic/core) where "#" calls up a project, as "&" does. A
 * task is in one project: another "#" after the first stays in the title, as it is written. Which of the user's
 * projects it is, and where the task goes, is up to [Pool]. Offsets are those of [text].
 */
export class PoolLine {
	readonly text: string;
	private readonly now: LocalDateTime;
	private readonly dayParts: DayParts | undefined;
	private readonly reworded: ReturnType<typeof plainWords>;
	private readonly hash: { start: number; end: number; name: string } | null;
	private readonly parsed: ParsedTask;
	/** The project called up with "#" or "&". */
	readonly name: string | null;
	/** The words left for the title, or "" when there is none: "#thesis" alone, or "tomorrow". */
	readonly title: string;
	/** All that is written but its project. */
	readonly words: string;
	/** What follows a "#" being typed at the end of the text ("Dinner #din" → "din", "#" → ""), or null; not a second one. */
	readonly typing: string | null;
	/** What follows an "@" being typed at the end of the text, or null. */
	readonly typingPerson: string | null;

	constructor(text: string, now: LocalDateTime, dayParts?: DayParts) {
		this.text = text;
		this.now = now;
		this.dayParts = dayParts;
		const m = HASH.exec(text);
		// an "&word" is the project before a "#word" is
		this.hash = m && parseTask(text.replaceAll('#', NUMBER_SIGN), now, dayParts).projectToken == null ? { start: m.index, end: m.index + m[0].length, name: m[1] } : null;
		this.reworded = plainWords(text);
		// the text without its "#word", the same length: the shared reading takes it for a tag, and only in ASCII
		let plain = this.reworded.text;
		if (this.hash) plain = plain.slice(0, this.hash.start) + ' '.repeat(this.hash.end - this.hash.start) + plain.slice(this.hash.end);
		// "#12" is a number, and a second "#word" only words: they stay in the title
		this.parsed = parseTask(plain.replaceAll('#', NUMBER_SIGN), now, dayParts);
		this.name = this.hash?.name ?? this.parsed.projectToken;
		const title = this.parsed.title.replaceAll(NUMBER_SIGN, '#');
		this.title = title === UNTITLED && !text.toLowerCase().includes(UNTITLED.toLowerCase()) ? '' : title;
		this.words = (this.name == null ? text : text.replace(new RegExp(`(?<!\\S)[#&]${escaped(this.name)}(?![\\p{L}\\p{N}_-])\\s*`, 'u'), '')).trim();
		const typed = TYPED_HASH.exec(text);
		this.typing = typed && this.parsed.projectToken == null && (!this.hash || this.hash.start === typed.index) ? typed[1] : null;
		this.typingPerson = TYPED_AT.exec(text)?.[1] ?? null;
	}

	/** Who it is for, as written after "@"; null for nobody said. */
	get who(): string | null {
		return this.parsed.who;
	}
	get hasDay(): boolean {
		return this.parsed.dateSet;
	}
	get hasTime(): boolean {
		return this.parsed.time != null;
	}
	get hasPriority(): boolean {
		return this.parsed.prio != null;
	}
	get hasDuration(): boolean {
		return this.parsed.durationMinutes != null;
	}

	/** What is read, and where in [text], in its order. */
	get marks(): LineMark[] {
		const out: LineMark[] = this.parsed.marks.map(({ mark, start, end }) => {
			// a day written in words covers all of them, not only the "5/1" it was read as
			for (const w of this.reworded.words) {
				if ((w.start >= start && w.start < end) || (start >= w.start && start < w.end)) [start, end] = [Math.min(start, w.start), Math.max(end, w.end)];
			}
			return { mark, start, end };
		});
		if (this.hash) out.push({ mark: 'Project', start: this.hash.start, end: this.hash.end });
		return out.sort((a, b) => a.start - b.start);
	}

	/** The task written, in [space]: with no project yet, and no tags. */
	task(space: SpaceId): NewTask {
		return { ...this.parsed.toTask(space), title: this.title, tags: [] };
	}

	/** The text changed by the shared way of editing it, with the words of the days it doesn't know put back. */
	private edited(edit: (p: ParsedTask) => string): string {
		return this.reworded.words.reduce(
			(t, r) => t.replace(new RegExp(`(?<!\\S)${escaped(r.short)}(?!\\S)`, 'u'), () => this.text.slice(r.start, r.end)),
			edit(parseTask(this.reworded.text, this.now, this.dayParts))
		);
	}

	private again(text: string): PoolLine {
		return new PoolLine(text, this.now, this.dayParts);
	}

	/** The text for another day ([word]: "tomorrow", "sat"), or for none (null: its hour goes too). */
	withDay(word: string | null): string {
		return this.edited((p) => (word == null ? p.withoutDate() : p.withDate(word)));
	}
	withTime(time: string | null): string {
		return this.edited((p) => p.withTime(time));
	}
	withPriority(priority: number | null): string {
		return this.edited((p) => p.withPrio(priority));
	}
	withPerson(mention: string | null): string {
		return this.edited((p) => p.withPerson(mention));
	}
	/** [token]: "15m", "1h30"; null for none. */
	withDuration(token: string | null): string {
		const without = this.edited((p) => p.withDuration(null));
		return token == null ? without : `${without} ~${token}`.trim();
	}
	withRepeat(phrase: string | null): string {
		return this.edited((p) => p.withRepeat(phrase));
	}

	/** What is written after each ";". */
	private get reminderWords(): string | null {
		return (
			this.marks
				.filter((m) => m.mark === 'Reminder')
				.map((m) => this.text.slice(m.start, m.end).trim().replace(/^;/, ''))
				.join(' ;') || null
		);
	}

	/**
	 * The text changed by [edit], with its deadline and reminder after everything else: an hour added behind one of them
	 * would be taken for its own. The two given here change too.
	 */
	put(change: { edit?: (l: PoolLine) => string; deadline?: { day: string; time?: string | null } | null; reminder?: string | null }): string {
		const p = this.parsed;
		const deadline = change.deadline !== undefined ? change.deadline : p.deadlineWord ? { day: p.deadlineWord, time: p.deadlineAt } : null;
		const reminder = change.reminder !== undefined ? change.reminder : this.reminderWords;
		const bare = this.again(this.edited((x) => x.withReminder(null))).edited((x) => x.withDeadline(null));
		let next = this.again(change.edit ? change.edit(this.again(bare)) : bare);
		if (deadline != null) next = this.again(next.edited((x) => x.withDeadline(deadline.day, deadline.time)));
		return reminder != null ? next.edited((x) => x.withReminder(reminder)) : next.text;
	}

	/** The text in the project "#[slug]", in place of the one it calls up; null for none. */
	inProject(slug: string | null): string {
		const without = (
			this.hash ? this.text.slice(0, this.hash.start) + this.text.slice(this.hash.end) : this.name != null ? this.edited((p) => p.withProject(null)) : this.text
		)
			.replace(/\s+/g, ' ')
			.trim();
		return slug == null ? without : `${without} #${slug}`.trim();
	}

	/** The text with "#[slug]" in place of the "#" being typed at its end ([typing]), or added to it. */
	withName(slug: string): string {
		const before = (this.typing == null ? this.text : this.text.slice(0, this.text.lastIndexOf('#'))).trimEnd();
		return before === '' ? `#${slug}` : `${before} #${slug}`;
	}

	/** The text with "@[mention]" in place of the "@" being typed at its end. */
	withPersonTyped(mention: string): string {
		return `${this.text.slice(0, this.text.lastIndexOf('@'))}@${mention}`;
	}
}
