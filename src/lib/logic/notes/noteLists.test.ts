import { describe, expect, it } from 'vitest';
import { allUnticked, doneLast, doneOf, emptyItemStart, isDoneLast, listMove, tickedTodo, movedItem, noteLists, numberOf, todosOf, withList, wordsOf, type NoteListItem } from './noteLists';
import { noteTitleFrom } from './NoteLanguage';

// as NoteListsTest.kt
const text = (items: NoteListItem[] | null) => items!.map((it) => it.lines.join('\n')).join('\n');
const single = (t: string) => {
	const lists = noteLists(t);
	expect(lists).toHaveLength(1);
	return lists[0];
};

describe('the lists of a note', () => {
	it('only exits empty items, preserving any quote prefix', () => {
		for (const item of ['-', '- ', '  *   ', '+\t', '3. ', '42) ', '- [ ]', '- [x]  ', '\t- [X] ']) {
			expect(emptyItemStart(item)).toBe(0);
			expect(emptyItemStart('> ' + item)).toBe(2);
		}
		for (const text of ['', ' ', '> ', '---', '2.5', '- words', '> - [ ] apples', '> [!NOTE]', '+1']) {
			expect(emptyItemStart(text)).toBeNull();
		}
	});

	it('are the runs of items in the text', () => {
		const t = '# Shop\n- milk\n- [x] bread\n  - brown\nwords\n\n1. one\n2. two\n\n- [ ] alone';
		const lists = noteLists(t);
		expect(lists).toHaveLength(3);
		const [shop, numbers, alone] = lists;
		expect(shop.firstLine).toBe(1);
		expect(t.slice(shop.start, shop.end)).toBe('- milk\n- [x] bread\n  - brown');
		expect(shop.items.map((i) => i.depth)).toEqual([0, 0, 1]);
		expect(shop.items.map(wordsOf)).toEqual(['milk', 'bread', 'brown']);
		expect([todosOf(shop), doneOf(shop)]).toEqual([1, 1]);
		expect(numbers.items.map(numberOf)).toEqual([1, 2]);
		expect([todosOf(alone), doneOf(alone)]).toEqual([1, 0]);
		expect(alone.end).toBe(t.length);
	});

	it('leave code, rules and words out', () => {
		const t = '```\n- not an item\n```\n---\n* * *\n**bold**\n-dash\n- real';
		expect(single(t).items.map(wordsOf)).toEqual(['real']);
	});

	it('go on with an item’s words on an indented line', () => {
		const t = '- first\n  more of it\n- second\nnot in the list';
		const list = single(t);
		expect(list.items.map((i) => i.lines)).toEqual([['- first', '  more of it'], ['- second']]);
		expect(t.slice(list.start, list.end)).toBe('- first\n  more of it\n- second');
	});

	it('move an item with the items under it', () => {
		const items = single('- a\n  - a1\n  - a2\n- b\n- c').items;
		expect(text(movedItem(items, 0, true))).toBe('- b\n- a\n  - a1\n  - a2\n- c');
		expect(text(movedItem(items, 3, false))).toBe('- b\n- a\n  - a1\n  - a2\n- c');
		// a sub-item stays under its item
		expect(text(movedItem(items, 1, true))).toBe('- a\n  - a2\n  - a1\n- b\n- c');
		expect(movedItem(items, 2, true)).toBeNull();
		expect(movedItem(items, 1, false)).toBeNull();
		expect(movedItem(items, 0, false)).toBeNull();
		expect(movedItem(items, 4, true)).toBeNull();
	});

	it('say what a moved item went past', () => {
		// a, a1, b, b1, b2, c
		const depths = [0, 1, 0, 1, 1, 0];
		expect(listMove(depths, 0, true)).toEqual({ order: [2, 3, 4, 0, 1, 5], passed: { first: 2, last: 4 } });
		expect(listMove(depths, 2, false)).toEqual({ order: [2, 3, 4, 0, 1, 5], passed: { first: 0, last: 1 } });
		expect(listMove(depths, 3, true)).toEqual({ order: [0, 1, 2, 4, 3, 5], passed: { first: 4, last: 4 } });
	});

	it('keep their numbers in the new order', () => {
		const items = single('1. one\n   1. inner\n   2. other\n2. two\n3. three').items;
		expect(text(movedItem(items, 3, false))).toBe('1. two\n2. one\n   1. inner\n   2. other\n3. three');
		expect(text(movedItem(items, 1, true))).toBe('1. one\n   1. other\n   2. inner\n2. two\n3. three');
		// a list that starts from 3 still does
		expect(text(movedItem(single('3. c\n4. d').items, 0, true))).toBe('3. d\n4. c');
		expect(text(movedItem(single('5) x\n6) y').items, 0, true))).toBe('5) y\n6) x');
	});

	it('untick every box', () => {
		const t = 'Before\n- [x] milk\n- [X] bread\n  - [x] brown\n- eggs\n- [ ] jam\nAfter';
		const list = single(t);
		expect([todosOf(list), doneOf(list)]).toEqual([4, 3]);
		const written = withList(t, list, allUnticked(list.items));
		expect(written).toBe('Before\n- [ ] milk\n- [ ] bread\n  - [ ] brown\n- eggs\n- [ ] jam\nAfter');
		expect(doneOf(single(written))).toBe(0);
	});

	it('count an item with nothing written', () => {
		const list = single('- a\n-\n- [ ]');
		expect(list.items).toHaveLength(3);
		expect(todosOf(list)).toBe(1);
		expect(wordsOf(list.items[2])).toBe('');
	});

	it('are two with a blank line between', () => {
		const t = '- a\n\n- b';
		const [a, b] = noteLists(t);
		expect(t.slice(b.start, b.end)).toBe('- b');
		expect(t.slice(a.start, a.end)).toBe('- a');
	});

	it('leave numbers written the same as they are', () => {
		const ones = single('1. a\n1. b\n1. c').items;
		expect(text(movedItem(movedItem(ones, 2, false)!, 1, false))).toBe('1. c\n1. a\n1. b');
		// numbers out of order stay where they were written: only the words move
		expect(text(movedItem(single('1. a\n3. b\n2. c').items, 0, true))).toBe('1. b\n3. a\n2. c');
		// a dot between numbers keeps its place, the numbers theirs
		expect(text(movedItem(single('1. a\n   - note\n2. b').items, 0, true))).toBe('1. b\n2. a\n   - note');
	});

	it('start another with another mark', () => {
		const t = '- a\n- b\n1. x\n2. y\n* p\n+ q\n3) r';
		const lists = noteLists(t);
		expect(lists.map((l) => l.items.map(wordsOf))).toEqual([['a', 'b'], ['x', 'y'], ['p'], ['q'], ['r']]);
		expect(t.slice(lists[1].start, lists[1].end)).toBe('1. x\n2. y');
		// under an item, another mark is still under it
		expect(single('- a\n  1. x\n  * y').items).toHaveLength(3);
	});

	it('are one with to-dos and dots of the same mark', () => {
		const t = '- [ ] milk\n- bread\n- [x] eggs';
		const list = single(t);
		expect([todosOf(list), doneOf(list)]).toEqual([2, 1]);
		expect(withList(t, list, allUnticked(list.items))).toBe('- [ ] milk\n- bread\n- [ ] eggs');
		expect(text(movedItem(list.items, 0, true))).toBe('- bread\n- [ ] milk\n- [x] eggs');
	});

	it('keep their ticked at the bottom with the line above them', () => {
		const t = 'Shop\n<!-- pallino: done-last -->\n- [ ] milk\n- [ ] bread\n\n- [ ] other';
		const [shop, other] = noteLists(t);
		expect(isDoneLast(shop)).toBe(true);
		expect(shop.markStart).toBe(t.indexOf('<!--'));
		expect(isDoneLast(other)).toBe(false);
		// written any way, it is the same
		expect(isDoneLast(single('<!--Pallino: Done-Last-->\n- [ ] a'))).toBe(true);
		// not right above it, it isn't
		expect(isDoneLast(single('<!-- pallino: done-last -->\n\n- [ ] a'))).toBe(false);
	});

	it('send a to-do ticked to the bottom when they keep them there', () => {
		const t = '<!-- pallino: done-last -->\n- [ ] milk\n  - [ ] whole\n  - [ ] skimmed\n- [ ] bread\n- [x] eggs\nAfter';
		// milk goes down with what is under it, before eggs that was ticked already
		expect(tickedTodo(t, 1)).toBe('<!-- pallino: done-last -->\n- [ ] bread\n- [x] milk\n  - [ ] whole\n  - [ ] skimmed\n- [x] eggs\nAfter');
		// a sub-item goes down under its item
		expect(tickedTodo(t, 2)).toBe('<!-- pallino: done-last -->\n- [ ] milk\n  - [ ] skimmed\n  - [x] whole\n- [ ] bread\n- [x] eggs\nAfter');
		// unticked, it stays where it is
		expect(tickedTodo(t, 5)).toBe(t.replace('[x] eggs', '[ ] eggs'));
		// a list without the line is left in its order
		expect(tickedTodo('- [ ] a\n- [ ] b', 0)).toBe('- [x] a\n- [ ] b');
	});

	it('keep their numbers where they were when the ticked go down', () => {
		expect(text(doneLast(single('1. [x] a\n2. [ ] b\n3. [ ] c').items))).toBe('1. [ ] b\n2. [ ] c\n3. [x] a');
	});

	it('have the line written or taken away by their panel', () => {
		const t = 'Shop\n- [x] milk\n- [ ] bread';
		const list = single(t);
		const on = withList(t, list, doneLast(list.items), true);
		expect(on).toBe('Shop\n<!-- pallino: done-last -->\n- [ ] bread\n- [x] milk');
		const again = single(on);
		expect(withList(on, again, again.items, false)).toBe('Shop\n- [ ] bread\n- [x] milk');
	});

	it('don\'t take the line as a title', () => {
		expect(noteTitleFrom('<!-- pallino: done-last -->\n- [ ] milk\n- [ ] bread')).not.toContain('<!--');
	});
});

// as NoteTitleTest.kt
describe('a list made before', () => {
	it('becomes a note with its title as a heading', async () => {
		const { listAsNote, hasAutoTitle } = await import('./NoteLanguage');
		const named = listAsNote({ title: 'Groceries', type: 'list' as const, body: '- [ ] milk\n- [ ] bread' });
		expect(named).toEqual({ title: 'Groceries', type: 'note', body: '# Groceries\n\n- [ ] milk\n- [ ] bread' });
		expect(hasAutoTitle(named)).toBe(true);
		// a title taken from the items adds nothing: the name is taken from the text, as any note's
		const untitled = listAsNote({ title: 'milk, bread', type: 'list' as const, body: '- [ ] milk\n- [ ] bread' });
		expect([untitled.type, untitled.body]).toEqual(['note', '- [ ] milk\n- [ ] bread']);
		expect(hasAutoTitle(untitled)).toBe(true);
		// a note stays as it is
		const text = { title: 'Plan', type: 'note' as const, body: 'Words' };
		expect(listAsNote(text)).toBe(text);
	});
});
