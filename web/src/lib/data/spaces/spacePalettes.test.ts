import { describe, expect, it } from 'vitest';
import type { SpaceId } from '$lib/data/ids';
import type { Space } from './Space';
import { availablePalette, withDistinctPalettes } from './spacePalettes';

const space = (id: string, palette: number): Space => ({ id: id as SpaceId, name: id, palette, prompt: '', people: [] });

// SpaceTest.kt, sharedColoursAreResolvedLocallyAndRemainStableWhenMoved
describe('two spaces never look the same', () => {
	it('keeps the choices that are distinct as they are', () => {
		const spaces = [space('b', 3), space('a', 5)];
		expect(withDistinctPalettes(spaces)).toBe(spaces);
	});

	it('gives another colour to a repeated one, the same wherever the space is moved', () => {
		const spaces = Array.from({ length: 12 }, (_, i) => space(`s${String(i).padStart(2, '0')}`, i === 2 ? 5 : 1));
		const shown = withDistinctPalettes(spaces);
		expect(shown[2].palette).toBe(5);
		expect(shown[0].palette).toBe(1);
		expect(new Set(shown.map((s) => s.palette)).size).toBe(12);
		expect(withDistinctPalettes([...spaces].reverse())).toEqual([...shown].reverse());
		// only drawn: what is saved stays
		expect(new Set(spaces.map((s) => s.palette)).size).toBe(2);
	});

	it('gives a new space a colour that is free', () => {
		expect(availablePalette([space('a', 0), space('b', 0)], 1)).toBe(2);
		expect(availablePalette([space('a', 0)], 4)).toBe(4);
		expect(availablePalette(Array.from({ length: 8 }, (_, i) => space(`${i}`, i)), 3)).toBe(3);
	});
});
