import type { Space } from '$lib/data/spaces/Space';
import { byHue } from './spaceShapes';

/**
 * The tones a space is drawn with (ui/theme/Colors.kt): [main] in both themes, a pale [container] and [bg] and a deep
 * [dark] for text on them. The dark theme's tones are mixed in CSS (app.css).
 */
export interface Palette {
	main: string;
	container: string;
	bg: string;
	dark: string;
}

export const PALETTES: Palette[] = [
	{ main: '#2F5FD0', container: '#DCE6FB', bg: '#F4F7FE', dark: '#14307A' }, // blue
	{ main: '#B25400', container: '#FDE5CF', bg: '#FFF8F2', dark: '#5E2C00' }, // orange
	{ main: '#B3135F', container: '#FADCEA', bg: '#FEF6FA', dark: '#670A37' }, // magenta
	{ main: '#1B7F3B', container: '#D5F0DC', bg: '#F3FBF5', dark: '#0B4220' }, // green
	{ main: '#6A3FC8', container: '#E6DDFA', bg: '#F8F5FE', dark: '#341A73' }, // purple
	{ main: '#00787A', container: '#CDEFEF', bg: '#F1FAFA', dark: '#003F40' }, // teal
	{ main: '#C62828', container: '#FADBD8', bg: '#FEF5F4', dark: '#6B1010' }, // red
	{ main: '#505866', container: '#E2E5EA', bg: '#F6F7F9', dark: '#262B33' } // slate
];

export const PALETTE_NAMES = ['Blue', 'Orange', 'Magenta', 'Green', 'Purple', 'Teal', 'Red', 'Slate'];

/** The neutral tones, for "all spaces". */
export const NEUTRAL: Palette = PALETTES[7];

export function paletteOf(space: Pick<Space, 'palette'> | null | undefined): Palette {
	if (!space) return NEUTRAL;
	return PALETTES[Math.min(Math.max(0, space.palette), PALETTES.length - 1)];
}

/**
 * The frame of all the spaces in high colour (app.css, [data-spectrum]): a gradient through their colours, in the order
 * their hues go, as their dot (SpaceIcon). [--spectrum] has their colours, for a phone's header; [--spectrum-deep] the
 * shade of each that is its own frame on the computer (app.css, [data-tint]); [--spectrum-start…] the first of each,
 * the frame's colour where one is wanted. Null for fewer than two colours: the charcoal stays.
 */
export function spectrumStyle(spaces: Pick<Space, 'palette'>[]): string | null {
	const tones = [...new Set(spaces.map((s) => paletteOf(s)))];
	if (tones.length < 2) return null;
	const sorted = byHue(tones.map((p) => p.main)).map((main) => tones.find((p) => p.main === main)!);
	const deep = sorted.map((p) => `color-mix(in srgb,${p.dark} 46%,#241d17)`);
	return `--spectrum:${sorted.map((p) => p.main).join(',')};--spectrum-deep:${deep.join(',')};--spectrum-start:${sorted[0].main};--spectrum-start-deep:${deep[0]}`;
}

/** The CSS variables of a space's tones, for a style attribute: what is inside is drawn in them. */
export function spaceStyle(space: Pick<Space, 'palette'> | null | undefined): string {
	const p = paletteOf(space);
	return `--main:${p.main};--container:${p.container};--bg:${p.bg};--dark:${p.dark}`;
}
