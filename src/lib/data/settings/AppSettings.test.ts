import { describe, expect, it } from 'vitest';
import { DEFAULT_SETTINGS, settingsFromRows, settingsToRows } from './AppSettings';

describe('settings', () => {
	it('keeps low colour under the key Android saves it with, so a backup moves it', () => {
		// how the app looks, unless High colour was chosen
		expect(settingsFromRows({}).colour).toBe('low');
		expect(settingsFromRows({ lowColour: 'true' }).colour).toBe('low');
		expect(settingsFromRows({ lowColour: 'false' }).colour).toBe('high');
		expect(settingsToRows({ ...DEFAULT_SETTINGS, colour: 'high' }).lowColour).toBe('false');
		expect(settingsFromRows(settingsToRows({ ...DEFAULT_SETTINGS, colour: 'high' })).colour).toBe('high');
		// the choice of three (ColourMode.read): the switch is still written, for the versions before
		expect(settingsToRows({ ...DEFAULT_SETTINGS, colour: 'extra' })).toMatchObject({ colour: 'extra', lowColour: 'false' });
		expect(settingsFromRows({ colour: 'extra', lowColour: 'false' }).colour).toBe('extra');
		expect(settingsFromRows({ colour: 'low', lowColour: 'false' }).colour).toBe('low');
		// one from a newer version: the switch
		expect(settingsFromRows({ colour: 'neon', lowColour: 'false' }).colour).toBe('high');
	});
});
