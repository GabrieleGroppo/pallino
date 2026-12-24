import { PALETTE_COUNT, type Space } from './Space';

/* Port of data/spaces/SpacePalettes.kt. */

/**
 * [spaces] so that no two look the same: every distinct choice is kept, and a colour that a backup or a shared space
 * brings twice is another one here, in the stable order of the ids, so moving a space never changes its colour. The ones
 * past [PALETTE_COUNT] are only drawn: they are never saved, nor sent to anyone.
 */
export function withDistinctPalettes(spaces: Space[]): Space[] {
	const reserved = new Set(spaces.map((s) => s.palette).filter((p) => p >= 0 && p < PALETTE_COUNT));
	if (reserved.size === spaces.length) return spaces;
	const claimed = new Set<number>();
	let next = 0;
	const resolved = new Map<string, Space>();
	for (const s of [...spaces].sort((a, b) => (a.id < b.id ? -1 : a.id > b.id ? 1 : 0))) {
		if (reserved.has(s.palette) && !claimed.has(s.palette)) {
			claimed.add(s.palette);
			resolved.set(s.id, s);
			continue;
		}
		while (reserved.has(next)) next++;
		resolved.set(s.id, { ...s, palette: next++ });
	}
	return spaces.map((s) => resolved.get(s.id)!);
}

/** The colour for a space added here: [preferred] if no other looks like it, or the first that is free. */
export function availablePalette(spaces: Space[], preferred: number): number {
	const used = new Set(withDistinctPalettes(spaces).map((s) => s.palette));
	const choices = Array.from({ length: PALETTE_COUNT }, (_, i) => i);
	if (choices.includes(preferred) && !used.has(preferred)) return preferred;
	return choices.find((p) => !used.has(p)) ?? Math.min(Math.max(0, preferred), PALETTE_COUNT - 1);
}
