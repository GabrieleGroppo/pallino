import { describe, expect, it } from 'vitest';
import { DEFAULT_SETTINGS, settingsFromRows, settingsToRows } from './AppSettings';

describe('settings', () => {
	it('keeps the theme under the keys Android saves it with, so a backup moves it (AppTheme.read)', () => {
		expect(settingsFromRows({}).appTheme).toBe('pallino');
		expect(settingsFromRows({ appTheme: 'dracula' }).appTheme).toBe('dracula');
		// one from a newer version: Pallino
		expect(settingsFromRows({ appTheme: 'neon' }).appTheme).toBe('pallino');
		// before themes: Material You's switch. Fireworks, only on the phone now, is Pallino, and so is the extra high colour it was
		expect(settingsFromRows({ materialYou: 'true' }).appTheme).toBe('you');
		expect(settingsFromRows({ appTheme: 'fireworks', colour: 'extra', lowColour: 'false' }).appTheme).toBe('pallino');
		expect(settingsFromRows({ colour: 'extra', lowColour: 'false' }).appTheme).toBe('pallino');
		expect(settingsFromRows({ colour: 'high', lowColour: 'false' }).appTheme).toBe('pallino');
		expect(settingsFromRows({ lowColour: 'false' }).appTheme).toBe('pallino');
		// what the versions before read is written with it
		expect(settingsToRows(DEFAULT_SETTINGS)).toMatchObject({ appTheme: 'pallino', colour: 'low', lowColour: 'true', materialYou: 'false' });
		expect(settingsToRows({ ...DEFAULT_SETTINGS, appTheme: 'you' })).toMatchObject({ appTheme: 'you', colour: 'low', lowColour: 'true', materialYou: 'true' });
		expect(settingsFromRows(settingsToRows({ ...DEFAULT_SETTINGS, appTheme: 'typewriter' })).appTheme).toBe('typewriter');
	});

	it('keeps the service of AI in the cloud, Google unless another is chosen (CloudAi.read)', () => {
		expect(settingsFromRows({ aiMode: 'Cloud' }).cloudAi).toBe('Google');
		expect(settingsFromRows({ cloudAi: 'Mistral' }).cloudAi).toBe('Mistral');
		expect(settingsFromRows({ cloudAi: 'mistral' }).cloudAi).toBe('Google');
		expect(settingsToRows({ ...DEFAULT_SETTINGS, cloudAi: 'Mistral' }).cloudAi).toBe('Mistral');
	});

	it("keeps the notes' typeface, the theme's unless another is chosen (NoteFont.read)", () => {
		expect(settingsFromRows({}).noteFont).toBe('theme');
		expect(settingsFromRows({ noteFont: 'literata' }).noteFont).toBe('literata');
		expect(settingsFromRows({ noteFont: 'comic' }).noteFont).toBe('theme');
		expect(settingsToRows({ ...DEFAULT_SETTINGS, noteFont: 'quattro' }).noteFont).toBe('quattro');
	});
});
