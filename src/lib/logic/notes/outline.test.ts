import { describe, expect, it } from 'vitest';
import { outline, plainWords } from './outline';

describe('a note’s timeline', () => {
	it('has its headings, with their lines and levels', () => {
		expect(outline('# One\n\ntext\n## Two ##\n#### Deep\n# Three')).toEqual([
			{ line: 0, level: 1, text: 'One' },
			{ line: 3, level: 2, text: 'Two' },
			{ line: 4, level: 3, text: 'Deep' },
			{ line: 5, level: 1, text: 'Three' }
		]);
	});

	it('leaves out the title’s heading, a heading in code or a formula, and what is no heading', () => {
		const body = '# Title\n```\n# not this\n```\n$$\n# nor this\n$$\n#tag\n## A\n~~~~\n## no\n~~~\n## still code\n~~~~\n## B';
		expect(outline(body, 0).map((p) => p.text)).toEqual(['A', 'B']);
	});

	it('says the words without their marks', () => {
		expect(plainWords('**Bold** and ==high== `code` [a link](https://x.y)')).toBe('Bold and high code a link');
		expect(plainWords('snake_case stays, _so_ does *this*')).toBe('snake_case stays, so does this');
	});

	it('keeps the bigger headings when there are too many', () => {
		const body = Array.from({ length: 60 }, (_, i) => (i % 10 === 0 ? `# H${i}` : `### h${i}`)).join('\n');
		expect(outline(body).map((p) => p.text)).toEqual(['H0', 'H10', 'H20', 'H30', 'H40', 'H50']);
		const many = Array.from({ length: 200 }, (_, i) => `# H${i}`).join('\n');
		expect(outline(many).length).toBe(36);
	});

	it('goes by lines in a long note without headings, and is nothing in a short one', () => {
		const long = Array.from({ length: 120 }, (_, i) => `- [ ] item number ${i}`).join('\n');
		const points = outline(long);
		expect(points.length).toBe(12);
		expect(points[0]).toEqual({ line: 0, level: 2, text: 'item number 0' });
		expect(outline('one\ntwo\n# Only one heading')).toEqual([]);
	});

	it('takes a long text in no time', () => {
		const body = Array.from({ length: 6000 }, (_, i) => (i % 40 === 0 ? `## Part ${i}` : `A line of **words** number ${i}, long enough to be read.`)).join('\n');
		const from = performance.now();
		outline(body);
		expect(performance.now() - from).toBeLessThan(60);
	});
});
