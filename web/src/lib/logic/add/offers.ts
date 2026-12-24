import type { SpaceId } from '$lib/data/ids';
import { personKey, type Space } from '$lib/data/spaces/Space';
import { ME } from '$lib/data/tasks/Task';
import { mentionOf } from '$lib/logic/pool/people';
import type { Pool } from '$lib/logic/pool/Pool';
import { tagKey, type PoolLine } from '$lib/logic/pool/PoolLine';
import { durationLabel, durationSuggestions, durationToken } from '$lib/logic/tasks/durations';
import { reminderSuggestions } from '$lib/logic/tasks/reminders';
import { timeOfMoment, type LocalDateTime } from '$lib/logic/time';
import { cut, spacesMatching, spaceTokenAt, type Cut } from './AddCommands';

/*
 * What the word being typed may be: a project after "#", a person after "@", a reminder after ";", a duration after "~",
 * and after "/" the space to go to.
 */

/** Something to put in place of what is being typed: words ([insert]), or a [space] to go to. */
export interface Offer {
	key: string;
	label: string;
	insert: string | null;
	/** The space it is, or the one a project is only in: its colour. */
	space: SpaceId | null;
}

export interface Offers {
	kind: 'space' | 'project' | 'person' | 'reminder' | 'duration';
	/** Where what they take the place of starts, and ends: the cursor. */
	start: number;
	end: number;
	items: Offer[];
}

const MOST = 8;
const PROJECT = /(?<!\S)[#&]([\p{L}\p{N}_-]*)$/u;
const PERSON = /(?<!\S)@([\p{L}\p{N}_]*)$/u;
const REMINDER = /(?<!\S);([^;\n]{0,24})$/u;
const DURATION = /(?<!\S)~(\S{0,6})$/u;

/** What can take the place of the word before the cursor [at] in [line]; [goes] is the space its task goes to. */
export function offersAt(line: PoolLine, at: number, pool: Pool, goes: Space | null, now: LocalDateTime): Offers | null {
	const { text } = line;
	// in the middle of a word nothing is being chosen
	if (/^\S/u.test(text.slice(at))) return null;
	const before = text.slice(0, at);
	const made = (kind: Offers['kind'], start: number, items: Offer[]) => (items.length === 0 ? null : { kind, start, end: at, items: items.slice(0, MOST) });
	const words = (label: string, insert: string, space: SpaceId | null = null): Offer => ({ key: insert, label, insert, space });

	const slash = spaceTokenAt(text, at);
	if (slash) {
		return made(
			'space',
			slash.start,
			spacesMatching(pool.spaces, slash.typed).map((s) => ({ key: s.id, label: s.name, insert: null, space: s.id }))
		);
	}

	const project = PROJECT.exec(before);
	if (project) {
		// a task is in one project: a second "#" is only a word
		const first = line.marks.find((m) => m.mark === 'Project');
		if (first && first.start !== project.index) return null;
		const typed = project[1] === '' ? '' : tagKey(project[1]);
		return made(
			'project',
			project.index,
			pool.tags.filter((t) => t.key.startsWith(typed) && t.key !== typed).map((t) => words(`#${t.slug}`, `#${t.slug}`, t.spaces.length === 1 ? t.spaces[0] : null))
		);
	}

	const person = PERSON.exec(before);
	if (person) {
		const typed = personKey(person[1]);
		const there = (goes?.people ?? []).map((p) => p.name).filter((n) => n !== ME);
		const all = there.length > 0 ? there : [...new Set(pool.spaces.flatMap((s) => s.people.map((p) => p.name)))];
		return made(
			'person',
			person.index,
			all.filter((name) => name.split(' ').some((w) => personKey(w).startsWith(typed)) && personKey(name) !== typed).map((name) => words(`@${name}`, `@${mentionOf(name, all)}`))
		);
	}

	const reminder = REMINDER.exec(before);
	if (reminder) {
		const typed = reminder[1].trim().toLowerCase();
		return made(
			'reminder',
			reminder.index,
			reminderSuggestions(typed, line.hasDay, timeOfMoment(now))
				.filter((r) => r.token !== typed)
				.map((r) => words(r.label, `;${r.token}`))
		);
	}

	const duration = DURATION.exec(before);
	if (duration) {
		return made(
			'duration',
			duration.index,
			durationSuggestions(duration[1])
				.filter((m) => durationToken(m).toLowerCase() !== duration[1].toLowerCase())
				.map((m) => words(durationLabel(m), `~${durationToken(m)}`))
		);
	}
	return null;
}

/** [text] with [offer] in place of what was being typed, and the cursor after it. */
export function taken(text: string, { start, end }: Offers, offer: Offer): Cut {
	if (offer.insert == null) return cut(text, start, end);
	const rest = text.slice(end).replace(/^ /, '');
	return { text: `${text.slice(0, start)}${offer.insert} ${rest}`, cursor: start + offer.insert.length + 1 };
}
