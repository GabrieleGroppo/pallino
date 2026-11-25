import { describe, expect, it } from 'vitest';
import { DEFAULT_SETTINGS, settingsFromRows, settingsToRows } from './AppSettings';

describe('settings', () => {
	it('keeps low colour under the key Android saves it with, so a backup moves it', () => {
		// how the app looks, unless High colour was chosen
		expect(settingsFromRows({}).lowColour).toBe(true);
		expect(settingsFromRows({ lowColour: 'true' }).lowColour).toBe(true);
		expect(settingsFromRows({ lowColour: 'false' }).lowColour).toBe(false);
		expect(settingsToRows({ ...DEFAULT_SETTINGS, lowColour: false }).lowColour).toBe('false');
		expect(settingsFromRows(settingsToRows({ ...DEFAULT_SETTINGS, lowColour: false })).lowColour).toBe(false);
	});
});
