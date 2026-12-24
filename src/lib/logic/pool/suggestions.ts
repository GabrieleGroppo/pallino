import type { SpaceId } from '$lib/data/ids';
import { personKey, type Space } from '$lib/data/spaces/Space';
import { ME } from '$lib/data/tasks/Task';
import { mentionOf } from './people';
import type { Pool } from './Pool';
import type { PoolLine } from './PoolLine';

/* What of logic/pool/PoolSuggestion.kt is offered over the line: only what a "#" or an "@" being typed may be. */

/** Something to add to the line with a click: what it says, and the [line] it makes. */
export interface PoolSuggestion {
	label: string;
	line: string;
	/** The space of a project that is in one only: its colour. */
	space: SpaceId | null;
}

const MAX_TYPED = 8;

/** The projects, or the people of the space it goes to ([target]), that what is being typed at the end of [line] may be. */
export function typedSuggestions(pool: Pool, line: PoolLine, target: Space | null): PoolSuggestion[] {
	if (line.typing != null) {
		return pool
			.tagsTyped(line.typing)
			.slice(0, MAX_TYPED)
			.map((t) => ({ label: `#${t.slug}`, line: line.withName(t.slug), space: t.spaces.length === 1 ? t.spaces[0] : null }));
	}
	if (line.typingPerson == null) return [];
	const key = personKey(line.typingPerson);
	const people = (target?.people ?? []).map((p) => p.name).filter((n) => n !== ME);
	const all = people.length > 0 ? people : [...new Set(pool.spaces.flatMap((s) => s.people.map((p) => p.name)))];
	return all
		.filter((name) => name.split(' ').some((w) => personKey(w).startsWith(key)) && personKey(name) !== key)
		.slice(0, MAX_TYPED)
		.map((name) => ({ label: `@${name}`, line: line.withPersonTyped(mentionOf(name, all)), space: null }));
}
