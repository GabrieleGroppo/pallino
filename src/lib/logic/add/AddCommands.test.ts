import { describe, expect, it } from 'vitest';
import { carried, cut, modeWordAt, shortestCommand, spaceCommandDone, spaceTokenAt, spacesMatching } from './AddCommands';

const spaces = [{ name: 'University' }, { name: 'Rotaract' }, { name: 'Personal' }, { name: 'Side project' }, { name: 'Sport' }];
const at = (text: string) => text.length;

describe('mode words', () => {
	it('turn Add into a kind, on their own and followed by a space', () => {
		expect(modeWordAt('nn ', 3)).toEqual({ mode: 'note', word: 'nn', text: '', cursor: 0 });
		// lists are written in notes now: "ll" is two letters like any others
		expect(modeWordAt('Buy milk ll ', at('Buy milk ll '))).toBeNull();
		expect(modeWordAt('tt ', 3)?.mode).toBe('task');
		expect(modeWordAt('https://pallino.app bb ', at('https://pallino.app bb '))).toMatchObject({ mode: 'bookmark', text: 'https://pallino.app ' });
	});

	it('in any case, for the capital of a phone keyboard', () => {
		expect(modeWordAt('Nn ', 3)).toMatchObject({ mode: 'note', word: 'Nn' });
		expect(modeWordAt('TT ', 3)?.mode).toBe('task');
	});

	it('not inside a word, not before the space, not other words', () => {
		expect(modeWordAt('Ann ', 4)).toBeNull();
		expect(modeWordAt('nn', 2)).toBeNull();
		expect(modeWordAt('Go to the mall ', at('Go to the mall '))).toBeNull();
		expect(modeWordAt('ok ', 3)).toBeNull();
		expect(modeWordAt('so ', 3)).toBeNull();
	});

	it('only right before the cursor', () => {
		expect(modeWordAt('nn milk', 3)).toMatchObject({ mode: 'note', text: 'milk', cursor: 0 });
		expect(modeWordAt('nn milk', 7)).toBeNull();
	});
});

describe('the space command', () => {
	it('is a slash or a backslash at the start of a word', () => {
		expect(spaceTokenAt('/', 1)).toEqual({ typed: '', start: 0 });
		expect(spaceTokenAt('Buy milk /uni', at('Buy milk /uni'))).toEqual({ typed: 'uni', start: 9 });
		expect(spaceTokenAt('Buy milk \\ro', at('Buy milk \\ro'))).toEqual({ typed: 'ro', start: 9 });
		expect(spaceTokenAt('Buy milk\n/se', at('Buy milk\n/se'))).toEqual({ typed: 'se', start: 9 });
	});

	it('is not a date, a path or "and/or"', () => {
		expect(spaceTokenAt('Exam 3/11', at('Exam 3/11'))).toBeNull();
		expect(spaceTokenAt('this and/or', at('this and/or'))).toBeNull();
		expect(spaceTokenAt('Open /usr/bin', at('Open /usr/bin'))).toBeNull();
		expect(spaceTokenAt('/uni done', at('/uni done'))).toBeNull();
	});

	it('offers the spaces whose name starts with it, then those with a word that does', () => {
		expect(spacesMatching(spaces, '').map((s) => s.name)).toEqual(spaces.map((s) => s.name));
		expect(spacesMatching(spaces, 'u').map((s) => s.name)).toEqual(['University']);
		expect(spacesMatching(spaces, 's').map((s) => s.name)).toEqual(['Side project', 'Sport']);
		expect(spacesMatching(spaces, 'PRO').map((s) => s.name)).toEqual(['Side project']);
		expect(spacesMatching(spaces, 'side-p').map((s) => s.name)).toEqual(['Side project']);
		expect(spacesMatching(spaces, 'x')).toEqual([]);
	});

	it('finished with a space, chooses the one space it can be and goes from the text', () => {
		expect(spaceCommandDone('Buy milk /uni ', at('Buy milk /uni '), spaces)).toEqual({ space: spaces[0], text: 'Buy milk ', cursor: 9 });
		expect(spaceCommandDone('/ROTARACT ', 10, spaces)).toEqual({ space: spaces[1], text: '', cursor: 0 });
		expect(spaceCommandDone('Call /pers Luca', 11, spaces)).toEqual({ space: spaces[2], text: 'Call Luca', cursor: 5 });
		expect(spaceCommandDone('Buy \\sp ', 8, spaces)?.space).toBe(spaces[4]);
	});

	it('chooses nothing when two spaces can be it, or none', () => {
		expect(spaceCommandDone('Buy /s ', 7, spaces)).toBeNull();
		expect(spaceCommandDone('Buy /x ', 7, spaces)).toBeNull();
		expect(spaceCommandDone('Buy / ', 6, spaces)).toBeNull();
		expect(spaceCommandDone('Buy /uni', 8, spaces)).toBeNull();
	});

	it('takes the space named exactly so before the others it could be', () => {
		const two = [{ name: 'Home' }, { name: 'Homework' }];
		expect(spaceCommandDone('/home ', 6, two)?.space).toBe(two[0]);
	});
});

describe('shortestCommand', () => {
	it('is the fewest letters that can be only that space', () => {
		expect(spaces.map((s) => shortestCommand(spaces, s))).toEqual(['/u', '/r', '/pe', '/si', '/sp']);
		const two = [{ name: 'Home' }, { name: 'Homework' }];
		expect(two.map((s) => shortestCommand(two, s))).toEqual(['/home', '/homew']);
	});
});

describe('cut', () => {
	it('leaves one space between two words, and the one before the cursor', () => {
		expect(cut('Buy /uni milk', 4, 8)).toEqual({ text: 'Buy milk', cursor: 4 });
		expect(cut('Buy milk /uni', 9, 13)).toEqual({ text: 'Buy milk ', cursor: 9 });
		expect(cut('/uni milk', 0, 4)).toEqual({ text: 'milk', cursor: 0 });
	});
});

describe('carried', () => {
	it('puts what was written after what the field had', () => {
		expect(carried('', ' Buy milk ')).toBe('Buy milk');
		expect(carried('Groceries ', 'Buy milk')).toBe('Groceries Buy milk');
		expect(carried('Groceries', '  ')).toBe('Groceries');
	});
});
