import type { AppTheme, NoteFont } from '$lib/data/settings/AppSettings';

/*
 * The themes as Profile shows them (ui/theme/Themes.kt): their names, and what each one's preview is drawn with. The
 * colours the app is drawn with are in app.css, by data-app-theme on the root; these are the same.
 */

/** What a theme's preview is drawn with: its page, its text, a chip, its main colour and a header. */
export interface ThemePreview {
	surface: string;
	text: string;
	chip: string;
	accent: string;
	header: string;
}

interface ThemeLook {
	label: string;
	light: ThemePreview;
	dark: ThemePreview;
}

const COCOA = '#2b2019';

const PALLINO: ThemeLook = {
	label: 'Pallino',
	light: { surface: '#fffcf8', text: '#221a13', chip: '#f3ede5', accent: '#2b2019', header: COCOA },
	dark: { surface: '#16120f', text: '#f4ede5', chip: '#2b241e', accent: '#e9d6bd', header: COCOA }
};

export const THEME_LOOKS: Record<AppTheme, ThemeLook> = {
	pallino: PALLINO,
	typewriter: {
		label: 'Typewriter',
		light: { surface: '#fbfbf8', text: '#141414', chip: '#f0f0eb', accent: '#1b1b1b', header: '#1b1b1b' },
		dark: { surface: '#121212', text: '#ededea', chip: '#232323', accent: '#ededea', header: '#1b1b1b' }
	},
	// the wallpaper's colours are the phone's: on a computer, Pallino's
	you: { ...PALLINO, label: 'Material You' },
	// Pallino with the spaces' colours let loose: a sunny chip, a pink and a blue header
	fireworks: {
		label: 'Fireworks',
		light: { ...PALLINO.light, chip: '#ffd166', accent: '#ef476f', header: '#118ab2' },
		dark: { ...PALLINO.dark, chip: '#ffd166', accent: '#ef476f', header: '#118ab2' }
	},
	// Dracula's palette (draculatheme.com, MIT: static/licenses/Dracula-MIT.txt), Alucard in light; a pink chip
	dracula: {
		label: 'Dracula',
		light: { surface: '#fffbeb', text: '#1f1f1f', chip: '#ff79c6', accent: '#5235b0', header: '#44475a' },
		dark: { surface: '#282a36', text: '#f8f8f2', chip: '#ff79c6', accent: '#bd93f9', header: '#44475a' }
	}
};

/** The themes Profile offers: Material You only where it is chosen already (a computer has no wallpaper's colours). */
export function offeredThemes(chosen: AppTheme): AppTheme[] {
	const all: AppTheme[] = ['pallino', 'typewriter', 'you', 'fireworks', 'dracula'];
	return all.filter((t) => t !== 'you' || chosen === 'you');
}

/** The name of a notes' typeface in Profile, and the font it is shown in there. */
export const NOTE_FONT_LOOKS: Record<NoteFont, { label: string; family: string }> = {
	theme: { label: "Theme's", family: 'var(--theme-note-font)' },
	system: { label: 'System', family: 'system-ui, sans-serif' },
	inter: { label: 'Inter', family: "'Inter Variable', sans-serif" },
	atkinson: { label: 'Atkinson Hyperlegible', family: "'Atkinson Hyperlegible Next Variable', sans-serif" },
	literata: { label: 'Literata', family: "'Literata Variable', serif" },
	quattro: { label: 'iA Writer Quattro', family: "'iA Writer Quattro', monospace" }
};
