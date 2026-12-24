import { personKey, type Space } from '$lib/data/spaces/Space';
import { ME } from '$lib/data/tasks/Task';

/* Port of logic/People.kt. */

const firstWord = (name: string) => name.trim().split(' ')[0];

/**
 * Who [who] (as written after "@") is in [space], without adding anyone: you for your [firstName], the person as
 * written there, the only person whose first name it is ("@anna" for "Anna Maria"), or the name as typed.
 */
export function personFor(space: Pick<Space, 'people'>, firstName: string, who: string): string {
	const name = who.trim();
	if (name === '' || name === ME) return name;
	if (firstName.trim() !== '' && personKey(name) === personKey(firstName)) return ME;
	const people = space.people.map((p) => p.name);
	const same = people.find((p) => personKey(p) === personKey(name));
	if (same) return same;
	const byFirst = people.filter((p) => personKey(firstWord(p)) === personKey(name));
	return byFirst.length === 1 ? byFirst[0] : name;
}

/**
 * What to write after "@" for [name], one of [people]: the first name when no one else has it ("Anna Maria" → "Anna"),
 * or else the whole name without spaces ("AnnaMaria"); [personFor] finds them again from either.
 */
export function mentionOf(name: string, people: string[]): string {
	const word = (s: string) => s.replace(/[^\p{L}\p{N}_]/gu, '');
	const first = firstWord(name);
	const shared = people.filter((p) => personKey(firstWord(p)) === personKey(first)).length > 1;
	return word(shared || first === '' ? name : first);
}
