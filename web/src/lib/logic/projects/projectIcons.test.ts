import { describe, expect, it } from 'vitest';
import { PROJECT_ICONS, suggestProjectIcon } from './projectIcons';

// as ProjectIconKeysTest.kt
describe('a project icon', () => {
	it('is suggested by the first word of the name that has one', () => {
		expect(suggestProjectIcon('Exams')).toBe('school');
		expect(suggestProjectIcon('Tesi magistrale')).toBe('school');
		expect(suggestProjectIcon('Viaggio a Lisbona')).toBe('travel');
		expect(suggestProjectIcon('charity-dinner budget')).toBe('heart');
		expect(suggestProjectIcon('Budget 2027')).toBe('money');
		expect(suggestProjectIcon('Paperwork')).toBe('briefcase');
		expect(suggestProjectIcon('Rotaract')).toBe('people');
		expect(suggestProjectIcon('Pallino app')).toBe('code');
		expect(suggestProjectIcon('Università')).toBe('school');
		expect(suggestProjectIcon('Misc')).toBeNull();
		expect(suggestProjectIcon('')).toBeNull();
	});

	it('is one of the icons, none twice', () => {
		expect(new Set(PROJECT_ICONS).size).toBe(PROJECT_ICONS.length);
		const words = 'book school work code lab ideas data money team events home health gym garden music photo art travel shopping gift languages startup goals';
		for (const w of words.split(' ')) expect(PROJECT_ICONS).toContain(suggestProjectIcon(w));
	});
});
