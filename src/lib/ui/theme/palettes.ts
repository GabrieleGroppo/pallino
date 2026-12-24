import type { Space } from '$lib/data/spaces/Space';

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

const hex = (channels: number[]) => `#${channels.map((c) => Math.round(c * 255).toString(16).padStart(2, '0')).join('')}`.toUpperCase();

/**
 * The tones of the [index]th space past the eight colours there are to choose: an import, a restore and shared spaces can
 * bring more of them (Colors.kt, extraPalette).
 */
function extraPalette(index: number): Palette {
	const hue = (index * 137.508 + 195) % 360;
	const saturation = 0.88 - (index % 4) * 0.08;
	const value = 0.45 + (index % 3) * 0.025;
	const main = [5, 3, 1].map((n) => {
		const k = (n + hue / 60) % 6;
		return value - value * saturation * Math.max(0, Math.min(k, 4 - k, 1));
	});
	const toward = (to: number, part: number) => hex(main.map((c) => c + (to - c) * part));
	return { main: hex(main), container: toward(1, 0.82), bg: toward(1, 0.95), dark: toward(0, 0.45) };
}

export function paletteOf(space: Pick<Space, 'palette'> | null | undefined): Palette {
	if (!space) return NEUTRAL;
	return PALETTES[Math.max(0, space.palette)] ?? extraPalette(space.palette - PALETTES.length);
}

/** The CSS variables of a space's tones, for a style attribute: what is inside is drawn in them. */
export function spaceStyle(space: Pick<Space, 'palette'> | null | undefined): string {
	const p = paletteOf(space);
	return `--main:${p.main};--container:${p.container};--bg:${p.bg};--dark:${p.dark}`;
}
