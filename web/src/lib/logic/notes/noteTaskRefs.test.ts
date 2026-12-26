import { describe, expect, it } from 'vitest';
import type { TaskId } from '$lib/data/ids';
import {
	caretOffTaskLines,
	refsAsTodosIn,
	taskLinesIn,
	taskRefLine,
	taskRefOf,
	taskRefs,
	withoutRef,
	withRefRetitled,
	withRefsAsTodos,
	withRefUnlinked
} from './noteTaskRefs';

// as NoteTaskRefsTest.kt
const a = 'a1' as TaskId;
const b = 'b2' as TaskId;

describe('a task in a note', () => {
	it('is read with its id and title', () => {
		expect(taskRefOf('[[ts:a1|Call Marco]]', 3)).toEqual({ line: 3, id: a, title: 'Call Marco' });
		// its title can have brackets, a "|" and links of its own
		expect(taskRefOf('[[ts:a1|See [docs](https://x.org) | now]]')?.title).toBe('See [docs](https://x.org) | now');
		expect(taskRefOf('- [ ] Call Marco')).toBeNull();
		expect(taskRefOf('Call [[ts:a1|Marco]] today')).toBeNull();
		// never in a list, never under anything
		expect(taskRefOf('- [[ts:a1|Call Marco]]')).toBeNull();
		expect(taskRefOf('  [[ts:a1|Call Marco]]')).toBeNull();
		// in code, it is code
		expect(taskRefs('[[ts:a1|One]]\n```\n[[ts:b2|Two]]\n```').map((r) => r.id)).toEqual([a]);
	});

	it('is written on one line', () => {
		expect(taskRefLine(a, 'Call Marco')).toBe('[[ts:a1|Call Marco]]');
		expect(taskRefLine(a, 'One\ntwo]]')).toBe('[[ts:a1|One two] ]]]');
		expect(taskRefLine(a, ' ')).toBe('[[ts:a1|Untitled task]]');
	});

	it('is outside Pallino the to-do it stands for', () => {
		const body = '# Call\n[[ts:a1|Call Marco]]\n[[ts:b2|Book]]\n[[ts:zz|Gone]]';
		const done = new Map([
			[a, true],
			[b, false]
		]);
		expect(withRefsAsTodos(body, (id) => done.get(id))).toBe('# Call\n- [x] Call Marco\n- [ ] Book\n- [ ] Gone');
	});

	it('loses its id in a piece copied', () => {
		const done = (id: TaskId) => id === a;
		expect(refsAsTodosIn('[[ts:a1|Call Marco]]\nnext', done)).toBe('- [x] Call Marco\nnext');
		// cut in the middle: what is left of the link goes
		expect(refsAsTodosIn('[[ts:a1|Call Ma', done)).toBe('- [ ] Call Ma');
		expect(refsAsTodosIn('see [[ts:a1|Call Marco]]', done)).toBe('see Call Marco');
	});

	it('is renamed with its task, and a to-do again when the task goes', () => {
		const body = '[[ts:a1|Old]]\n[[ts:b2|Other]]';
		expect(withRefRetitled(body, a, 'New')).toBe('[[ts:a1|New]]\n[[ts:b2|Other]]');
		expect(withRefRetitled(body, a, 'Old')).toBe(body);
		expect(withRefUnlinked(body, a, true)).toBe('- [x] Old\n[[ts:b2|Other]]');
	});

	it('can be made of lines', () => {
		const body = '# Plan\n- [ ] call Marco friday\n  - [x] book\n\n1. pay\n> quote\nplain words\n[[ts:a1|Done]]\n- \n```\ncode\n```';
		expect(taskLinesIn(body, 0, 12)).toEqual([
			{ words: 'call Marco friday', done: false, source: '- [ ] call Marco friday' },
			{ words: 'book', done: true, source: '- [x] book' },
			{ words: 'pay', done: false, source: '1. pay' },
			{ words: 'plain words', done: false, source: 'plain words' }
		]);
		expect(taskLinesIn(body, 2, 2).map((l) => l.words)).toEqual(['book']);
	});

	it('never has the cursor on it', () => {
		const text = 'Plan\n[[ts:a1|One]]\n[[ts:b2|Two]]\nafter';
		const one = text.indexOf('[[ts:a1');
		// at a task's end, or on its line: the first line under it that isn't a task
		expect(caretOffTaskLines(text, one + 5)).toEqual([text, text.indexOf('after')]);
		expect(caretOffTaskLines(text, text.indexOf('\nafter'))).toEqual([text, text.indexOf('after')]);
		// at its start, under words: the end of those words
		expect(caretOffTaskLines(text, one)).toEqual([text, 4]);
		// a task that ends the text: a new line under it
		expect(caretOffTaskLines('[[ts:a1|One]]', 13)).toEqual(['[[ts:a1|One]]\n', 14]);
		expect(caretOffTaskLines('[[ts:a1|One]]', 0)).toEqual(['[[ts:a1|One]]\n', 14]);
		expect(caretOffTaskLines(text, 2)).toBeNull();
	});

	it('taken off the note takes only its lines', () => {
		const body = 'Plan\n[[ts:a1|Call Marco]]\n- [ ] milk\n[[ts:b2|Email Rossi]]\n[[ts:a1|Call Marco]]';
		expect(withoutRef(body, a)).toBe('Plan\n- [ ] milk\n[[ts:b2|Email Rossi]]');
		expect(withoutRef(body, 'zz' as TaskId)).toBe(body);
	});
});

describe('a task in the preview', () => {
	it('is a block of its own between two lists', async () => {
		const { parseBlocks } = await import('./markdownBlocks');
		const all = parseBlocks('- one\n[[ts:a1|Call Marco]]\n- two');
		expect(all.map((b) => b.kind)).toEqual(['Bullet', 'Task', 'Bullet']);
		const t = all.find((b) => b.kind === 'Task')!;
		expect([t.text, t.task]).toEqual(['Call Marco', 'a1']);
	});
});
