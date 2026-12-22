import { describe, expect, it } from 'vitest';
import { SLASH_BLOCKS, slashAt, slashChoices } from './slash';

const labels = (q: string) => slashChoices(SLASH_BLOCKS, q).map((c) => c.label);

describe('"/" while a note is written', () => {
	it('is at the start of a line or after a space', () => {
		expect(slashAt('/')).toEqual({ start: 0, query: '' });
		expect(slashAt('- [ ] /ta')).toEqual({ start: 6, query: 'ta' });
		expect(slashAt('words /heading 2')).toEqual({ start: 6, query: 'heading 2' });
		for (const s of ['and/or', 'https://', 'a / b c', '/usr/', '1 / ']) expect(slashAt(s), s).toBeNull();
	});

	it('filters by name, in English and in Italian', () => {
		expect(labels('')).toHaveLength(SLASH_BLOCKS.length);
		expect(labels('tab')).toEqual(['Table']);
		expect(labels('h2')).toEqual(['Heading 2']);
		expect(labels('heading2')).toEqual(['Heading 2']);
		expect(labels('titolo 3')).toEqual(['Heading 3']);
		expect(labels('todo')).toEqual(['To-do list']);
		expect(labels('elenco')).toEqual(['To-do list', 'Bulleted list', 'Numbered list', 'Lettered list']);
		expect(labels('math')).toEqual(['Formula']);
		expect(labels('zzz')).toEqual([]);
	});
});
