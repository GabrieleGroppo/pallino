import { describe, expect, it } from 'vitest';
import { PALETTES } from './palettes';
import { byHue, SHAPE_COUNT, spaceShape } from './spaceShapes';

// the cases of SpaceIconTest.kt
describe('space icons', () => {
	it('gives each colour a shape of its own', () => {
		expect(SHAPE_COUNT).toBe(PALETTES.length);
		expect(new Set(PALETTES.map((_, i) => spaceShape(i))).size).toBe(PALETTES.length);
		// a colour of a later version takes one of these
		expect(spaceShape(PALETTES.length + 1)).toBe(spaceShape(1));
	});

	it('keeps every shape in its box, with a side that fills it', () => {
		for (let i = 0; i < SHAPE_COUNT; i++) {
			const path = spaceShape(i);
			expect(path).toMatch(/^M[\d. ]+A/);
			expect(path.endsWith('Z')).toBe(true);
			expect(path).not.toContain('NaN');
			// the ends of the arcs: all in the 24 × 24 box
			const ends = [...path.matchAll(/(?:[ML]|A\S+ \S+ 0 0 [01] )([\d.-]+) ([\d.-]+)/g)].flatMap((m) => [Number(m[1]), Number(m[2])]);
			expect(Math.min(...ends)).toBeGreaterThanOrEqual(1);
			expect(Math.max(...ends)).toBeLessThanOrEqual(23);
		}
	});

	it('makes the dot of all spaces the same whatever their order', () => {
		const [blue, orange, magenta] = PALETTES.map((p) => p.main);
		// across the widest gap, between orange and blue, there is nothing to blend
		expect(byHue([orange, blue, magenta])).toEqual([blue, magenta, orange]);
		expect(byHue([blue, orange, magenta])).toEqual(byHue([magenta, blue, orange]));
		expect(byHue([blue])).toEqual([blue]);
		expect(byHue([])).toEqual([]);
	});
});
