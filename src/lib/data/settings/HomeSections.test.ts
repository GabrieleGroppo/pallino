import { describe, expect, it } from 'vitest';
import { DESKTOP_HOME, hasHomeFolders, HOME_FOLDERS, PHONE_HOME, readHomeSections, withHomeSection } from './HomeSections';

describe('the parts of Home', () => {
	it('starts with the usual ones, and none is a choice', () => {
		expect(readHomeSections(PHONE_HOME.usual)).toEqual(['overdue', 'today', 'next', 'recent']);
		expect(readHomeSections(DESKTOP_HOME.usual)).toEqual(['today', 'recent']);
		expect(readHomeSections('')).toEqual([]);
	});

	it('keeps the order the phone gave them, without what the web has not', () => {
		expect(readHomeSections('recent,pallino,today,later,recent')).toEqual(['recent', 'today']);
	});

	it('takes one off and puts it back where it was, leaving the phone’s own alone', () => {
		expect(withHomeSection(PHONE_HOME.usual, 'today', false)).toBe('shortcuts,overdue,next,recent');
		expect(withHomeSection('shortcuts,overdue,next,recent', 'today', true)).toBe('shortcuts,overdue,today,next,recent');
		expect(withHomeSection(DESKTOP_HOME.usual, 'overdue', true)).toBe('folders,overdue,today,recent');
		expect(withHomeSection('pallino,later', 'unfinished', true)).toBe('pallino,unfinished,later');
		expect(withHomeSection('', 'recent', true)).toBe('recent');
		expect(withHomeSection('recent', 'recent', true)).toBe('recent');
	});

	it('has the folders on a computer, until they are taken away', () => {
		expect(hasHomeFolders(DESKTOP_HOME.usual)).toBe(true);
		const without = withHomeSection(DESKTOP_HOME.usual, HOME_FOLDERS, false);
		expect(without).toBe('today,recent');
		expect(hasHomeFolders(without)).toBe(false);
		expect(withHomeSection(without, HOME_FOLDERS, true)).toBe(DESKTOP_HOME.usual);
	});
});
