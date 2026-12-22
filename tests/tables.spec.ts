import { expect, test, type Page } from '@playwright/test';
import { lockNote, start } from './helpers';

/*
 * A table in Live, written in its cells (ui/notes/tables.ts): what is typed goes where the cursor is, the keys and the
 * mouse go from a cell to another and out of the table, rows and columns come, go and move, and the note's text is the
 * same Markdown all along, that Ctrl Z takes back step by step.
 */

/* eslint-disable @typescript-eslint/no-explicit-any */
const view = (page: Page) =>
	page.evaluate(() => {
		const { state } = (document.querySelector('.cm-content') as any).cmTile.root.view;
		return { text: state.doc.toString() as string, head: state.selection.main.head as number, anchor: state.selection.main.anchor as number };
	});
const text = async (page: Page) => (await view(page)).text;

function watchErrors(page: Page): string[] {
	const errors: string[] = [];
	page.on('pageerror', (e) => errors.push(e.message));
	page.on('console', (m) => {
		if (m.type() === 'error' && !/Failed to load resource/.test(m.text())) errors.push(m.text());
	});
	return errors;
}

const TABLE = '| City | Days |\n| --- | --- |\n| Rome | 3 |\n| Milan | 1 |';
const NOTE = `Before\n\n${TABLE}\n\nAfter`;

async function put(page: Page, words: string) {
	await page.locator('.cm-content').evaluate((el, insert) => {
		const v = (el as any).cmTile.root.view;
		v.dispatch({ changes: { from: 0, to: v.state.doc.length, insert }, selection: { anchor: 0 }, userEvent: 'input.paste' });
	}, words);
}
async function open(page: Page, words = NOTE) {
	await start(page);
	await page.goto('/notes');
	await page.locator('[data-note][aria-label="Passport renewal"]').click();
	await page.locator('.cm-content').click();
	await put(page, words);
	if (process.env.TABLE_RESTLESS) await restless(page);
}
/** The editor updated between a key and the next, as when it reads on, a save ends or, on Firefox, at every key. */
async function restless(page: Page) {
	await page.evaluate(() => {
		const update = () => (document.querySelector('.cm-content') as any)?.cmTile.root.view.dispatch({});
		for (const type of ['input', 'keyup', 'mouseup', 'selectionchange']) document.addEventListener(type, update);
	});
}
const cell = (page: Page, r: number, c: number, table = 0) => page.locator('.cm-live-table').nth(table).locator('tr').nth(r).locator('th, td').nth(c);
const field = (page: Page) => page.locator('.cm-live-table textarea');
/** The table's cells as they read, and which one is being written. */
const shown = (page: Page) => page.locator('.cm-live-table').first().evaluate((box) => [...box.querySelectorAll('tr')].map((r) => [...r.children].map((c) => c.querySelector('textarea')?.value ?? c.textContent)));
const at = async (page: Page, r: number, c: number) => {
	await expect(field(page)).toHaveCount(1);
	await expect(cell(page, r, c).locator('textarea')).toBeFocused();
};
const table = (words: string) => `Before\n\n${words}\n\nAfter`;

test('a click puts the cursor in a cell, and what is typed is written there', async ({ page }) => {
	const errors = watchErrors(page);
	await open(page, NOTE.replace('Rome', 'The **old** Rome'));
	const words = cell(page, 1, 0);
	// between "R" and "o" of what is drawn, without its marks
	const point = await words.evaluate((el) => {
		const last = el.lastChild!;
		const range = document.createRange();
		range.setStart(last, last.textContent!.indexOf('o'));
		range.collapse(true);
		const r = range.getBoundingClientRect();
		return { x: r.x, y: r.y + r.height / 2 };
	});
	await page.mouse.click(point.x, point.y);
	await at(page, 1, 0);
	await expect(field(page)).toHaveValue('The **old** Rome');
	await page.keyboard.type('Z');
	expect(await text(page)).toBe(NOTE.replace('Rome', 'The **old** RZome'));
	await cell(page, 2, 1).click();
	await at(page, 2, 1);
	// the one left is drawn again
	await expect(words.locator('.b')).toHaveText('old');
	await page.keyboard.press('End');
	await page.keyboard.type('0 days | nights');
	expect(await text(page)).toBe(NOTE.replace('Rome', 'The **old** RZome').replace('| 1 |', '| 10 days \\| nights |'));
	await expect(field(page)).toHaveValue('10 days | nights');
	// out of the table
	await page.locator('.cm-line', { hasText: 'After' }).click();
	await expect(field(page)).toHaveCount(0);
	await expect(cell(page, 2, 1)).toHaveText('10 days | nights');
	await page.keyboard.press('End');
	await page.keyboard.type('!');
	expect((await text(page)).endsWith('After!')).toBe(true);
	expect(errors).toEqual([]);
});

test('words are selected with the mouse in a cell, from the first press', async ({ page }) => {
	await open(page, NOTE.replace('Milan', 'Milan and Turin'));
	const box = (await cell(page, 2, 0).boundingBox())!;
	await page.mouse.move(box.x + 14, box.y + box.height / 2);
	await page.mouse.down();
	await page.mouse.move(box.x + 60, box.y + box.height / 2, { steps: 4 });
	await page.mouse.move(box.x + box.width - 4, box.y + box.height / 2, { steps: 4 });
	await page.mouse.up();
	expect(await field(page).evaluate((el: HTMLTextAreaElement) => el.value.slice(el.selectionStart, el.selectionEnd))).toBe('Milan and Turin');
	// a mark goes around them, as in the text
	await page.keyboard.type('*');
	expect(await text(page)).toContain('| *Milan and Turin* | 1 |');
	await page.keyboard.press('Control+b');
	expect(await text(page)).toContain('| ***Milan and Turin*** | 1 |');
	// a key that comes before the browser has said what is selected
	await page.keyboard.press('Control+z');
	await page.keyboard.press('Control+z');
	await field(page).evaluate((el: HTMLTextAreaElement) => {
		el.setSelectionRange(0, 5);
		el.dispatchEvent(new KeyboardEvent('keydown', { key: 'b', code: 'KeyB', keyCode: 66, ctrlKey: true, bubbles: true, cancelable: true }));
	});
	expect(await text(page)).toContain('| **Milan** and Turin | 1 |');
	await cell(page, 1, 0).dblclick();
	await page.keyboard.type('Naples');
	expect(await text(page)).toContain('| Naples | 3 |');
});

test('a table put in from "/" is written at once, cell after cell, and left from its empty last row', async ({ page }) => {
	const errors = watchErrors(page);
	await open(page, '');
	await page.keyboard.type('/table');
	await page.keyboard.press('Enter');
	await at(page, 0, 0);
	for (const word of ['City', 'Days', 'Rome', '3', 'Milan', '1', 'Turin', '2']) {
		await page.keyboard.type(word);
		await page.keyboard.press('Tab');
	}
	await at(page, 4, 0);
	await page.keyboard.press('Enter');
	await expect(page.locator('.cm-content')).toBeFocused();
	await page.keyboard.type('Then the rest');
	expect(await text(page)).toBe('| City | Days |\n| --- | --- |\n| Rome | 3 |\n| Milan | 1 |\n| Turin | 2 |\nThen the rest');
	// all of it goes back, and comes again
	for (let i = 0; i < 40 && (await text(page)) !== '/table'; i++) await page.keyboard.press('Control+z');
	expect(await text(page)).toBe('/table');
	for (let i = 0; i < 40; i++) await page.keyboard.press('Control+y');
	expect(await text(page)).toBe('| City | Days |\n| --- | --- |\n| Rome | 3 |\n| Milan | 1 |\n| Turin | 2 |\nThen the rest');
	expect(errors).toEqual([]);
});

test('Enter goes down and makes a row, Tab goes on, Backspace takes an empty row', async ({ page }) => {
	await open(page);
	await cell(page, 1, 1).click();
	await page.keyboard.press('Enter');
	await at(page, 2, 1);
	await page.keyboard.press('Enter');
	await at(page, 3, 1);
	expect(await text(page)).toBe(table(`${TABLE}\n|  |  |`));
	await page.keyboard.type('5');
	expect(await text(page)).toBe(table(`${TABLE}\n|  | 5 |`));
	await page.keyboard.press('Shift+Tab');
	await at(page, 3, 0);
	await page.keyboard.press('Shift+Tab');
	await at(page, 2, 1);
	await page.keyboard.press('Tab');
	await page.keyboard.press('Tab');
	// Tab has selected its words: Ctrl A asks for them, not for the note
	await page.keyboard.press('Control+a');
	await page.keyboard.press('Delete');
	await page.keyboard.press('Shift+Tab');
	await page.keyboard.press('Backspace');
	await at(page, 2, 1);
	expect(await text(page)).toBe(NOTE);
	// Ctrl A is the cell's words, then the note
	await page.keyboard.press('Control+a');
	await page.keyboard.press('Control+a');
	await page.keyboard.type('x');
	expect(await text(page)).toBe('x');
});

test('the arrows go in a table, through its cells and out, and the words typed go where they are', async ({ page }) => {
	const errors = watchErrors(page);
	await open(page);
	await page.keyboard.press('Control+Home');
	await page.keyboard.press('ArrowDown');
	await page.keyboard.press('ArrowDown');
	await at(page, 0, 0);
	await page.keyboard.type('A');
	await page.keyboard.press('ArrowDown');
	await at(page, 1, 0);
	await page.keyboard.press('ArrowDown');
	await page.keyboard.press('End');
	await page.keyboard.press('ArrowRight');
	await at(page, 2, 1);
	await page.keyboard.type('B');
	expect(await text(page)).toBe(NOTE.replace('City', 'ACity').replace('| 1 |', '| B1 |'));
	await page.keyboard.press('ArrowDown');
	await expect(page.locator('.cm-content')).toBeFocused();
	await page.keyboard.type('C');
	expect(await text(page)).toBe(NOTE.replace('City', 'ACity').replace('| 1 |\n', '| B1 |\nC'));
	await page.keyboard.press('Backspace');
	await page.keyboard.press('ArrowLeft');
	await at(page, 2, 1);
	await page.keyboard.type('D');
	for (const [r, c] of [[2, 1], [2, 0], [1, 1], [1, 0], [0, 1], [0, 0]]) {
		await at(page, r, c);
		await page.keyboard.press('Home');
		await page.keyboard.press('ArrowLeft');
	}
	await expect(page.locator('.cm-content')).toBeFocused();
	await page.keyboard.type('E');
	expect(await text(page)).toBe(NOTE.replace('City', 'ACity').replace('| 1 |', '| B1D |').replace('Before\n', 'Before\nE'));
	// up from under it, by the column the cursor is over
	await page.keyboard.press('Control+End');
	await page.keyboard.press('ArrowUp');
	await page.keyboard.press('ArrowUp');
	await at(page, 2, 0);
	await page.keyboard.press('Control+Home');
	await page.keyboard.type('F');
	expect((await text(page)).startsWith('FBefore')).toBe(true);
	expect(errors).toEqual([]);
});

test('a note that is only a table can be written over and under it', async ({ page }) => {
	await open(page, TABLE);
	await cell(page, 0, 0).click();
	await page.keyboard.press('ArrowUp');
	await page.keyboard.type('Over');
	expect(await text(page)).toBe(`Over\n${TABLE}`);
	await cell(page, 2, 0).click();
	await page.keyboard.press('ArrowDown');
	await page.keyboard.type('Under');
	expect(await text(page)).toBe(`Over\n${TABLE}\nUnder`);
	await put(page, TABLE);
	const box = (await page.locator('.cm-live-table').boundingBox())!;
	await page.mouse.click(box.x + 100, box.y + box.height + 120);
	await page.keyboard.type('Click');
	expect(await text(page)).toBe(`${TABLE}\nClick`);
});

test('rows and columns: put in, moved, lined up and taken away, each a step for Ctrl Z', async ({ page }) => {
	const errors = watchErrors(page);
	await open(page);
	const choose = async (r: number, c: number, name: string) => {
		await cell(page, r, c).click({ button: 'right' });
		await page.getByRole('menu', { name: 'Table' }).getByRole('button', { name, exact: true }).or(page.getByRole('menu', { name: 'Table' }).getByRole('menuitem', { name, exact: true })).or(page.getByRole('menu', { name: 'Table' }).getByRole('menuitemradio', { name, exact: true })).first().click();
		await expect(page.getByRole('menu', { name: 'Table' })).toHaveCount(0);
	};
	const steps = [NOTE];
	const is = async (rows: string) => {
		steps.push(table(rows));
		expect(await text(page)).toBe(table(rows));
		// drawn as it is written
		expect(await shown(page)).toEqual(rows.split('\n').filter((_, i) => i !== 1).map((l) => l.split('|').slice(1, -1).map((c) => c.trim())));
	};
	await choose(1, 0, 'Insert row below');
	await at(page, 2, 0);
	await is('| City | Days |\n| --- | --- |\n| Rome | 3 |\n|  |  |\n| Milan | 1 |');
	await choose(2, 0, 'Delete row');
	await is(TABLE);
	await choose(1, 0, 'Insert column right');
	await at(page, 1, 1);
	await is('| City |  | Days |\n| --- | --- | --- |\n| Rome |  | 3 |\n| Milan |  | 1 |');
	await choose(0, 1, 'Delete column');
	await is(TABLE);
	await choose(1, 1, 'Right');
	await is('| City | Days |\n| --- | --: |\n| Rome | 3 |\n| Milan | 1 |');
	await expect(cell(page, 1, 1)).toHaveCSS('text-align', 'right');
	await choose(1, 1, 'Move column left');
	await is('| Days | City |\n| --: | --- |\n| 3 | Rome |\n| 1 | Milan |');
	await choose(1, 1, 'Move row down');
	await at(page, 2, 1);
	await is('| Days | City |\n| --: | --- |\n| 1 | Milan |\n| 3 | Rome |');
	await page.locator('.cm-live-table').hover();
	await page.getByRole('button', { name: 'Add a row' }).click();
	await is('| Days | City |\n| --: | --- |\n| 1 | Milan |\n| 3 | Rome |\n|  |  |');
	await page.getByRole('button', { name: 'Add a column' }).click();
	await is('| Days | City |  |\n| --: | --- | --- |\n| 1 | Milan |  |\n| 3 | Rome |  |\n|  |  |  |');
	await at(page, 0, 2);
	await choose(1, 1, 'Delete table');
	steps.push('Before\n\n\n\nAfter');
	expect(await text(page)).toBe(steps[steps.length - 1]);
	await expect(page.locator('.cm-content')).toBeFocused();
	for (let i = steps.length - 2; i >= 0; i--) {
		await page.keyboard.press('Control+z');
		expect(await text(page), `back to ${i}`).toBe(steps[i]);
	}
	for (let i = 1; i < steps.length; i++) {
		await page.keyboard.press('Control+y');
		expect(await text(page), `again to ${i}`).toBe(steps[i]);
	}
	expect(errors).toEqual([]);
});

test('a row and a column are moved by their handles, that open their menus with a click', async ({ page }) => {
	await open(page);
	const drag = async (name: RegExp, r: number, c: number, to: { r: number; c: number }, cancel = false) => {
		await cell(page, r, c).hover();
		const grip = page.getByRole('button', { name });
		const from = (await grip.boundingBox())!;
		const target = (await cell(page, to.r, to.c).boundingBox())!;
		await page.mouse.move(from.x + from.width / 2, from.y + from.height / 2);
		await page.mouse.down();
		await page.mouse.move(target.x + target.width - 4, target.y + target.height - 3, { steps: 6 });
		await expect(page.locator('.cm-table-drop')).toBeVisible();
		if (cancel) await page.keyboard.press('Escape');
		await page.mouse.up();
	};
	await drag(/^Row:/, 1, 0, { r: 2, c: 0 }, true);
	expect(await text(page)).toBe(NOTE);
	await drag(/^Row:/, 1, 0, { r: 2, c: 0 });
	expect(await text(page)).toBe(table('| City | Days |\n| --- | --- |\n| Milan | 1 |\n| Rome | 3 |'));
	await at(page, 2, 0);
	await drag(/^Column:/, 1, 0, { r: 1, c: 1 });
	expect(await text(page)).toBe(table('| Days | City |\n| --- | --- |\n| 1 | Milan |\n| 3 | Rome |'));
	await cell(page, 2, 0).hover();
	await page.getByRole('button', { name: /^Row:/ }).click();
	await expect(page.getByRole('menu', { name: 'Row' })).toBeVisible();
	await page.keyboard.press('Escape');
	await expect(page.getByRole('menu', { name: 'Row' })).toHaveCount(0);
	expect(page.url()).toContain('/note/');
});

test('"/" in a cell is a "/": no list of blocks over the table', async ({ page }) => {
	await open(page);
	await cell(page, 1, 0).click();
	await page.keyboard.press('End');
	await page.keyboard.type(' /');
	await page.waitForTimeout(300);
	await expect(page.locator('.cm-slash')).toHaveCount(0);
	await page.keyboard.press('Enter');
	expect(await text(page)).toBe(NOTE.replace('Rome', 'Rome /'));
	await at(page, 2, 0);
});

test('an update of the editor between two keys leaves the cursor of a cell, its spaces and its selection as they are', async ({ page }) => {
	await open(page);
	await restless(page);
	await cell(page, 2, 0).click();
	await page.keyboard.press('End');
	await page.keyboard.type(' and  Turin / Asti ');
	await expect(field(page)).toHaveValue('Milan and  Turin / Asti ');
	expect(await text(page)).toContain('| Milan and  Turin / Asti | 1 |');
	await page.keyboard.press('Home');
	await page.keyboard.type(' x ');
	expect(await text(page)).toContain('| x Milan and  Turin / Asti | 1 |');
	// another device writes in the same cell: the space typed last is still there
	await page.keyboard.press('Tab');
	await page.keyboard.press('End');
	await page.keyboard.type('0 ');
	await page.evaluate(() => {
		const view = (document.querySelector('.cm-content') as any).cmTile.root.view;
		const at = view.state.doc.toString().indexOf('10 |');
		// a transaction out of Ctrl Z, as a change from elsewhere is
		const { addToHistory } = view.state.update({}).constructor;
		view.dispatch({ changes: { from: at, insert: '2' }, annotations: addToHistory.of(false) });
	});
	await page.keyboard.type('days');
	expect(await text(page)).toContain('| 210 days |');
	// selected with Shift, and wrapped twice
	await page.keyboard.press('Shift+Control+ArrowLeft');
	await page.keyboard.type('*');
	expect(await text(page)).toContain('| 210 *days* |');
	await page.keyboard.press('Control+b');
	expect(await text(page)).toContain('| 210 ***days*** |');
});

test('spaces typed at the end of a cell are no step of Ctrl Z', async ({ page }) => {
	await open(page);
	await cell(page, 1, 0).click();
	await page.keyboard.press('End');
	await page.keyboard.type('!');
	await page.keyboard.press('Enter');
	await page.keyboard.press('End');
	await page.keyboard.type('  ');
	expect(await text(page)).toBe(NOTE.replace('Rome', 'Rome!'));
	await page.keyboard.press('Control+z');
	expect(await text(page)).toBe(NOTE);
	await at(page, 1, 0);
});

test('a spreadsheet’s cells are pasted over the ones they fall on, words in the cell', async ({ page }) => {
	await open(page);
	// copied and pasted by the keyboard: a paste made by a script carries nothing in Firefox
	const copy = async (words: string) => {
		await page.evaluate((t) => {
			const from = document.createElement('textarea');
			from.id = 'copy-from';
			from.value = t;
			document.body.append(from);
			from.focus();
			from.select();
		}, words);
		await page.keyboard.press('Control+c');
		await page.evaluate(() => document.getElementById('copy-from')!.remove());
	};
	await copy('2\tNorth\n9\tSouth\n');
	await cell(page, 2, 1).click();
	await page.keyboard.press('Control+v');
	expect(await text(page)).toBe(table('| City | Days |  |\n| --- | --- | --- |\n| Rome | 3 |  |\n| Milan | 2 | North |\n|  | 9 | South |'));
	await at(page, 3, 2);
	await copy('two\nlines');
	await cell(page, 3, 2).click();
	await page.keyboard.press('End');
	await page.keyboard.press('Control+v');
	expect(await text(page)).toContain('|  | 9 | Southtwo lines |');
	await page.keyboard.press('Control+z');
	await page.keyboard.press('Control+z');
	expect(await text(page)).toBe(NOTE);
	await at(page, 2, 1);
});

test('typed by hand a table is text until the cursor leaves it, and can be again from its menu', async ({ page }) => {
	await open(page, '');
	await page.keyboard.type('| a | b |\n| --- | --- |\n| 1 | 2 |');
	await expect(page.locator('.cm-live-table table')).toHaveCount(0);
	await page.keyboard.type('\n\nout');
	await expect(page.locator('.cm-live-table table')).toHaveCount(1);
	await cell(page, 1, 1).click({ button: 'right' });
	await page.getByRole('menu', { name: 'Table' }).getByText('Write as Markdown').click();
	await expect(page.locator('.cm-live-table table')).toHaveCount(0);
	await expect(page.locator('.cm-content')).toBeFocused();
	await page.keyboard.type('x');
	expect(await text(page)).toBe('| a | b |\n| --- | --- |\n| 1 | x2 |\n\nout');
	await page.keyboard.press('Control+End');
	await expect(cell(page, 1, 1)).toHaveText('x2');
});

test('the bar’s marks, a link and "@" go in the cell, a heading doesn’t, a block goes under the table', async ({ page }) => {
	await open(page);
	const bar = page.getByRole('toolbar', { name: 'Formatting' });
	await cell(page, 1, 0).click();
	await page.keyboard.press('Control+a');
	await bar.getByRole('button', { name: 'Bold', exact: true }).click();
	expect(await text(page)).toContain('| **Rome** | 3 |');
	await expect(bar.getByRole('button', { name: 'Bold', exact: true })).toHaveAttribute('aria-pressed', 'true');
	await page.keyboard.type('Bari');
	expect(await text(page)).toContain('| **Bari** | 3 |');
	const before = await text(page);
	await bar.getByRole('button', { name: 'Heading' }).click();
	await bar.getByRole('menuitemcheckbox', { name: /^Heading 2/ }).click();
	expect(await text(page)).toBe(before);
	await page.keyboard.press('End');
	await page.keyboard.type(' @date');
	await expect(page.locator('.shortcuts').getByRole('button').first()).toBeVisible();
	await page.locator('.shortcuts').getByRole('button').first().click();
	expect(await text(page)).toMatch(/\| \*\*Bari\*\* [^@|]+ \| 3 \|/);
	await expect(field(page)).toBeFocused();
	await bar.getByRole('button', { name: 'More formatting' }).click();
	await bar.getByRole('menuitemcheckbox', { name: /^Code block/ }).click();
	await page.keyboard.type('let a');
	expect(await text(page)).toContain('| Milan | 1 |\n\n```\nlet a\n```');
});

test('another tab changes the table and the text around it while a cell is written: nothing is lost, the cursor stays', async ({ page, context }) => {
	const errors = watchErrors(page);
	await open(page);
	await page.waitForTimeout(1200);
	const other = await context.newPage();
	await other.goto(page.url());
	await expect(cell(other, 1, 0)).toHaveText('Rome');
	await cell(page, 2, 0).click();
	await page.keyboard.press('End');
	await page.keyboard.type(' and');
	await other.locator('.cm-line', { hasText: 'Before' }).click();
	await other.keyboard.press('End');
	await other.keyboard.type(' it\nmore');
	await cell(other, 1, 1).click();
	await other.keyboard.press('End');
	await other.keyboard.type('00');
	await other.keyboard.press('Enter');
	await other.keyboard.press('Enter');
	await other.keyboard.type('new');
	await expect.poll(() => text(page), { timeout: 8000 }).toContain('| 300 |');
	await expect.poll(() => text(page), { timeout: 8000 }).toContain('new');
	await at(page, 2, 0);
	await page.keyboard.type(' Turin');
	const want = 'Before it\nmore\n\n| City | Days |\n| --- | --- |\n| Rome | 300 |\n| Milan and Turin | 1 |\n|  | new |\n\nAfter';
	expect(await text(page)).toBe(want);
	await expect.poll(() => text(other), { timeout: 8000 }).toBe(want);
	expect(errors).toEqual([]);
});

test('a cell being written keeps the keyboard when its table is scrolled far away', async ({ page }) => {
	const errors = watchErrors(page);
	const long = Array.from({ length: 400 }, (_, i) => `Line ${i} of a long note`).join('\n');
	await open(page, `${NOTE}\n\n${long}`);
	await cell(page, 1, 0).click();
	await page.keyboard.press('End');
	await page.keyboard.type('!');
	const scroller = page.locator('.write');
	await scroller.evaluate((el) => (el.scrollTop = el.scrollHeight));
	await page.waitForTimeout(200);
	await expect(field(page)).toBeFocused();
	await page.keyboard.type('?');
	await expect(field(page)).toBeInViewport();
	await page.keyboard.type('#');
	expect(await text(page)).toContain('| Rome!?# | 3 |');
	// and only looked at, the page stays where it is
	await scroller.evaluate((el) => (el.scrollTop = el.scrollHeight));
	await page.waitForTimeout(200);
	await scroller.evaluate((el) => (el.scrollTop = 0));
	await expect(field(page)).toBeFocused();
	await page.keyboard.type('$');
	expect(await text(page)).toContain('| Rome!?#$ | 3 |');
	expect(errors).toEqual([]);
});

test('a keyboard that composes (accents, Japanese) writes in a cell', async ({ page, browserName }) => {
	test.skip(browserName !== 'chromium', 'compositions are made with Chromium’s own protocol');
	await open(page);
	await cell(page, 1, 0).click();
	await page.keyboard.press('End');
	const cdp = await page.context().newCDPSession(page);
	for (const t of ['k', 'か', 'かん']) await cdp.send('Input.imeSetComposition', { text: t, selectionStart: t.length, selectionEnd: t.length });
	expect(await text(page)).toContain('| Romeかん | 3 |');
	await cdp.send('Input.insertText', { text: '漢' });
	expect(await text(page)).toContain('| Rome漢 | 3 |');
	await page.keyboard.press('Tab');
	await page.keyboard.type('4');
	expect(await text(page)).toContain('| Rome漢 | 4 |');
});

test('locked, a table is only read, and its links open', async ({ page }) => {
	await open(page, NOTE.replace('Rome', '[Rome](https://example.com/rome)'));
	await page.waitForTimeout(800);
	await lockNote(page);
	await cell(page, 1, 1).click();
	await expect(field(page)).toHaveCount(0);
	await expect(page.locator('.cm-table-tool').first()).toBeHidden();
	await expect(cell(page, 1, 0).getByRole('link')).toHaveAttribute('href', 'https://example.com/rome');
	await expect(page.getByRole('columnheader', { name: 'City' }).or(page.locator('th', { hasText: 'City' })).first()).toBeVisible();
});

/** Numbers that look like chance, the same for the same [seed]. */
function chance(seed: number) {
	return (n: number) => {
		seed = (seed + 0x6d2b79f5) | 0;
		let t = Math.imul(seed ^ (seed >>> 15), 1 | seed);
		t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
		return ((t ^ (t >>> 14)) >>> 0) % n;
	};
}
const PIECES = ['word', ' ', 'è', '$', '$x$', '|', '/', '**', '*', '`', '\\', '[', '==', '@', '- ', '# ', '```', '$$', 'a b'];
const KEYS = ['Enter', 'Enter', 'Tab', 'Tab', 'Shift+Tab', 'Backspace', 'Backspace', 'Delete', 'ArrowLeft', 'ArrowRight', 'ArrowUp', 'ArrowDown', 'Home', 'End', 'Shift+ArrowLeft', 'Shift+ArrowUp', 'Control+a', 'Control+b', 'Control+i', 'Control+z', 'Control+z', 'Control+y', 'Control+Home', 'Control+End', 'Control+Backspace'];

// TABLE_SEEDS=21,22… looks further
for (const seed of (process.env.TABLE_SEEDS ?? '1,2,3,4').split(',').map(Number)) {
	test(`keys and the mouse at random in a table, seed ${seed}`, async ({ page, browserName }) => {
		test.skip(browserName !== 'chromium' && !!process.env.CI, 'long: in CI, chance is asked of Chromium alone');
		const errors = watchErrors(page);
		await open(page);
		if (seed % 2 === 0) await restless(page);
		const pick = chance(seed);
		const done: string[] = [];
		await cell(page, 1, 0).click();
		for (let i = 0; i < 260 && errors.length === 0; i++) {
			const does = pick(10);
			if (does < 5) {
				const what = PIECES[pick(PIECES.length)];
				done.push(what);
				await page.keyboard.type(what);
			} else if (does < 8) {
				const key = KEYS[pick(KEYS.length)];
				done.push(key);
				await page.keyboard.press(key);
			} else {
				// a cell, a button of the table's, or a choice of its menu
				const tools = page.locator('.cm-live-table :is(td, th, button.cm-table-tool)');
				const n = await tools.count();
				if (n === 0) {
					// the table went: another
					await put(page, NOTE);
					await cell(page, 1, 0).click();
					continue;
				}
				const k = pick(n);
				// the list of "/", over the table, would take the click
				if (done.at(-1) === '/') await page.waitForTimeout(150);
				if (await page.locator('.cm-slash').count()) await page.keyboard.press('Escape');
				done.push(`click ${k}`);
				const box = await tools.nth(k).boundingBox();
				if (box) await page.mouse.click(box.x + box.width * (0.2 + pick(6) / 10), box.y + box.height / 2, { button: pick(4) === 0 ? 'right' : 'left' });
				const items = page.locator('[role=menu] [data-row]');
				if ((await items.count()) > 0) {
					const m = pick(await items.count());
					done.push(`choose ${m}`);
					if (pick(4) === 0) await page.keyboard.press('Escape');
					else await items.nth(m).click();
				}
			}
			// what the cell shows is what the text has, and the keyboard is where the cursor is
			const state = await page.evaluate(() => {
				const el = document.querySelector('.cm-content') as any;
				const { state } = el.cmTile.root.view;
				const area = document.activeElement?.closest('.cm-live-table textarea') as HTMLTextAreaElement | null;
				const line = state.doc.lineAt(state.selection.main.head).text as string;
				return { area: area?.value ?? null, line, inText: !!document.activeElement?.closest('.cm-content'), open: el.querySelectorAll('textarea').length as number, menu: !!document.querySelector('[role=menu]'), active: document.activeElement?.outerHTML.slice(0, 120) };
			});
			const why = `${i}: ${done.slice(-8).join(' · ')}`;
			if (!state.menu) expect(state.inText, `${why}, on ${state.active}`).toBe(true);
			expect(state.open, why).toBeLessThanOrEqual(1);
			// each table drawn is the one written
			const drawn = await page.locator('.cm-live-embed.cm-live-table').evaluateAll((all) => all.map((box) => [...box.querySelectorAll('tr')].map((r) => r.children.length)));
			for (const rows of drawn) expect(new Set(rows).size, why).toBe(1);
			const places = await page.evaluate(() => {
				const view = (document.querySelector('.cm-content') as any).cmTile.root.view;
				return [...document.querySelectorAll('.cm-live-embed.cm-live-table')].map((el) => {
					const { doc } = view.state;
					const first = doc.lineAt(view.posAtDOM(el));
					const rows = [...el.querySelectorAll('tr')];
					const lines = Array.from({ length: rows.length + 1 }, (_, i) => doc.line(first.number + i).text as string);
					const under = first.number + rows.length + 1 <= doc.lines ? (doc.line(first.number + rows.length + 1).text as string) : '';
					return { rows: rows.length, written: lines.filter((l) => l.includes('|')).length - 1, more: under.includes('|') };
				});
			});
			for (const p of places) expect(p, why).toEqual({ rows: p.rows, written: p.rows, more: false });
			const plain = (t: string) => t.replaceAll('\\', '').trim();
			if (state.area != null) expect(plain(state.line), why).toContain(plain(state.area));
		}
		expect(errors, `after ${done.slice(-12).join(' · ')}`).toEqual([]);
		const written = await text(page);
		// all of it goes back by Ctrl Z and comes again by Ctrl Y
		if (await page.locator('[role=menu]').count()) await page.keyboard.press('Escape');
		await page.locator('.cm-content').focus();
		const all = async (key: string) => {
			// a key typed and taken off at once is a step that changes nothing
			for (let i = 0, same = 0, last = ''; i < 500 && same < 5; i++) {
				await page.keyboard.press(key);
				const now = await text(page);
				same = now === last ? same + 1 : 0;
				last = now;
			}
		};
		await all('Control+z');
		expect(await text(page)).toContain('passport');
		await all('Control+y');
		expect(await text(page)).toBe(written);
		await page.waitForTimeout(1500);
		await page.reload();
		await expect(page.locator('.cm-content')).toBeVisible();
		expect((await text(page)).trimEnd()).toBe(written.trimEnd());
		expect(errors).toEqual([]);
	});
}
