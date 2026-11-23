import type { SpaceId } from '$lib/data/ids';

/** A person of a space: tasks are assigned to them by [name]; [role] is what they do there, if anything. */
export interface Person {
	name: string;
	role: string;
}

/**
 * A space (University, Personal…), known by its [id]; its place among the spaces is its position in the list.
 * [prompt] says what matters in this space; [people] are the ones its tasks can be assigned to. How it is drawn (its
 * palette's tones) belongs to the UI (`ui/theme`).
 */
export interface Space {
	id: SpaceId;
	name: string;
	palette: number;
	prompt: string;
	people: Person[];
}

/** How many colour palettes a space can have. */
export const PALETTE_COUNT = 8;

/** The most spaces that can be made by hand (an import can bring more). */
export const MAX_SPACES = 5;

/** Two space names are the same one when they differ only in case or in the spaces around them. */
export function sameSpaceName(a: string, b: string): boolean {
	return a.trim().toLowerCase() === b.trim().toLowerCase();
}

/** [name] if none of [taken] is the same name, else "[name] 2", "[name] 3"… whichever is free first. */
export function freeSpaceName(name: string, taken: string[]): string {
	const base = name.trim();
	if (!taken.some((t) => sameSpaceName(t, base))) return base;
	for (let n = 2; ; n++) {
		const candidate = `${base} ${n}`;
		if (!taken.some((t) => sameSpaceName(t, candidate))) return candidate;
	}
}

/** A person's initials for a small badge: "Luca" → "L", "Anna Maria" → "AM". */
export function personInitials(name: string): string {
	return name
		.split(/\s+/)
		.filter((w) => w.length > 0)
		.slice(0, 2)
		.map((w) => w.slice(0, 1).toUpperCase())
		.join('');
}

/** How a name is compared: "@annamaria" finds "Anna Maria". */
export function personKey(name: string): string {
	return name.toLowerCase().replace(/[^\p{L}\p{N}]/gu, '');
}

/**
 * Until database v11 a task kept a code for who it was for: "G" for you, "L" and "M" for the two people the app
 * had built in. They read back as you and as their names; any other value is a name already.
 */
export function legacyWho(code: string): string {
	if (code === 'G') return 'me';
	if (code === 'L') return 'Luca';
	if (code === 'M') return 'Marta';
	return code;
}
