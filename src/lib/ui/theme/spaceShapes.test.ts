import { describe, expect, it } from 'vitest';
import type { SpaceId } from '$lib/data/ids';
import { withDistinctPalettes } from '$lib/data/spaces/spacePalettes';
import { PALETTES, paletteOf } from './palettes';
import { byHue, SHAPE_COUNT, spaceShape } from './spaceShapes';

// the cases of SpaceIconTest.kt
describe('space icons', () => {
	it('gives each colour a shape of its own', () => {
		expect(SHAPE_COUNT).toBe(PALETTES.length);
		expect(new Set(PALETTES.map((_, i) => spaceShape(i).solid)).size).toBe(PALETTES.length);
		// the wheel is cut out, but solid under a tick
		expect(spaceShape(2).solid).not.toBe(spaceShape(2).fill);
		expect(spaceShape(5).solid).toBe(spaceShape(5).fill);
	});

	it('tells the spaces apart even past the colours there are to choose', () => {
		const spaces = withDistinctPalettes(Array.from({ length: 12 }, (_, i) => ({ id: `s${i + 10}` as SpaceId, name: `Space ${i}`, palette: i % 4, prompt: '', people: [] })));
		expect(new Set(spaces.map((s) => paletteOf(s).main)).size).toBe(spaces.length);
		expect(new Set(spaces.map((s) => spaceShape(s.palette).solid)).size).toBe(spaces.length);
		for (const s of spaces) for (const tone of Object.values(paletteOf(s))) expect(tone).toMatch(/^#[0-9A-F]{6}$/);
	});

	it('keeps every shape in its box, with a side that fills it', () => {
		for (let i = 0; i < SHAPE_COUNT + 8; i++) {
			const path = spaceShape(i).solid;
			expect(path).toMatch(/^M[\d. ]+[AL]/);
			expect(path.endsWith('Z')).toBe(true);
			expect(path).not.toContain('NaN');
			// the ends of the lines and of the arcs: all in the 24 × 24 box
			const ends = [...path.matchAll(/(?:[ML]|A\S+ \S+ 0 0 [01] )([\d.-]+) ([\d.-]+)/g)].flatMap((m) => [Number(m[1]), Number(m[2])]);
			expect(Math.min(...ends)).toBeGreaterThanOrEqual(0.1);
			expect(Math.max(...ends)).toBeLessThanOrEqual(23.9);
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
