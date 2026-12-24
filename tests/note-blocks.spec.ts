import { expect, test, type Locator, type Page } from '@playwright/test';
import { lockNote, noteText, openNewNote, setNote } from './helpers';

/* A block selected whole by its handle, with its outline and its menu. */

const line = (page: Page, words: string | RegExp) => page.locator('.cm-line').filter({ hasText: words }).first();
const outline = (page: Page) => page.locator('.cm-picked');
const inMenu = (page: Page, name: string) => page.getByRole('menuitem', { name });

/** A click, no drag, on the handle of the block [words] are in. */
async function pick(page: Page, words: Locator) {
	await words.hover();
	await page.getByRole('button', { name: 'Move text', exact: true }).click();
	await expect(page.getByRole('menu', { name: 'Block' })).toBeVisible();
}

const quote = '> [!NOTE]\n> some words\n> after **bold**';

test.describe('The handle of a block', () => {
	test('selects a quote, drawn and outlined as it is, and its menu takes it away in one step', async ({ page }) => {
		await openNewNote(page, 'x');
		await setNote(page, `¦Start\n\n${quote}\n\nEnd`);
		const box = page.locator('.cm-live-quoted');
		await pick(page, line(page, 'some words'));
		await expect(outline(page)).toHaveCount(1);
		await expect(page.locator('.cm-live-quote-mark')).toHaveCount(0);
		// around the whole of it, and the menu under it
		const first = (await box.first().boundingBox())!;
		const last = (await box.last().boundingBox())!;
		const around = (await outline(page).boundingBox())!;
		expect(Math.abs(around.y - first.y)).toBeLessThan(3);
		expect(Math.abs(around.y + around.height - last.y - last.height)).toBeLessThan(3);
		expect((await page.getByRole('menu').boundingBox())!.y).toBeGreaterThan(last.y + last.height);
		await inMenu(page, 'Delete').click();
		expect(await noteText(page)).toBe('Start\n\nEnd');
		await expect(outline(page)).toHaveCount(0);
		await page.keyboard.press('Control+z');
		expect(await noteText(page)).toBe(`Start\n\n${quote}\n\nEnd`);
	});

	test('keeps the block selected as its menu closes: Esc leaves it, Enter writes at its end, Delete takes it away', async ({ page }) => {
		await openNewNote(page, 'x');
		const text = `Start\n\n${quote}\n\nEnd`;
		await setNote(page, text);
		const again = async () => {
			await line(page, /^Start$/).click();
			await pick(page, line(page, 'some words'));
			await page.keyboard.press('Escape');
			await expect(page.getByRole('menu')).toHaveCount(0);
			await expect(outline(page)).toHaveCount(1);
		};
		await again();
		await page.keyboard.press('Escape');
		await expect(outline(page)).toHaveCount(0);
		await expect(page.locator('.cm-content')).toBeFocused();
		await again();
		await page.keyboard.press('Enter');
		expect(await noteText(page)).toBe(text);
		await page.keyboard.type('!');
		expect(await noteText(page)).toBe(text.replace('**bold**', '**bold**!'));
		await page.keyboard.press('Control+z');
		await again();
		await page.keyboard.press('Delete');
		expect(await noteText(page)).toBe('Start\n\nEnd');
		await page.keyboard.press('Control+z');
		expect(await noteText(page)).toBe(text);
		await again();
		await line(page, /^End$/).click();
		await expect(outline(page)).toHaveCount(0);
	});

	test('copies an item with what is under it, as it is written', async ({ page }) => {
		await openNewNote(page, 'x');
		await setNote(page, 'Words\n\n- item\n  - child\n- other');
		await pick(page, line(page, /item/));
		await inMenu(page, 'Copy').click();
		await expect(outline(page)).toHaveCount(1);
		// what was copied, pasted
		await setNote(page, 'Words\n\n');
		await page.keyboard.press('Control+v');
		await expect.poll(() => noteText(page)).toBe('Words\n\n- item\n  - child');
	});

	test('is still selected when its menu closes at once, wherever the keyboard was', async ({ page }) => {
		await openNewNote(page, 'x');
		const code = '```js\nconst a = 1;\n```';
		const text = `Start\n\n${code}\n\nEnd`;
		for (const from of ['the text', 'the code', 'the bar']) for (const [on, left] of [[line(page, 'const a'), 'Start\n\nEnd'], [line(page, /^Start$/), `${code}\n\nEnd`]] as const) {
			await setNote(page, text);
			if (from === 'the code') await line(page, 'const a').click();
			else if (from === 'the bar') await page.getByRole('button', { name: 'More', exact: true }).focus();
			else await line(page, /^End$/).click();
			await on.hover();
			await page.getByRole('button', { name: 'Move text', exact: true }).click();
			await page.keyboard.press('Escape');
			await page.keyboard.press('Delete');
			expect(await noteText(page), from).toBe(left);
		}
	});

	test('an item that ends with a picture goes away alone, however soon after its menu', async ({ page }) => {
		await openNewNote(page, 'x');
		const picture = `![](img/${'a'.repeat(64)}.webp)`;
		for (let i = 0; i < 5; i++) {
			await setNote(page, `Start\n\n- one\n  ${picture}\n- two\n\nEnd`);
			await line(page, /one$/).hover();
			await page.getByRole('button', { name: 'Move text', exact: true }).click();
			await page.keyboard.press('Escape');
			await page.keyboard.press('Delete');
			expect(await noteText(page)).toBe('Start\n\n- two\n\nEnd');
		}
	});

	test('never takes away more than its block, over a block of code still open', async ({ page }) => {
		await openNewNote(page, 'x');
		await setNote(page, 'Words\n\n```js\nconst a = 1;\n\nmore');
		await pick(page, line(page, /^Words$/));
		await inMenu(page, 'Delete').click();
		expect(await noteText(page)).toBe('```js\nconst a = 1;\n\nmore');
	});

	test('works on code, whole, and on a line of what is not drawn: a table, a formula', async ({ page }) => {
		await openNewNote(page, 'x');
		const note = 'Start\n\n| A | B |\n| --- | --- |\n| 1 | 2 |\n\n```js\nconst a = 1;\n```\n\n$$\nx^2\n$$';
		await setNote(page, note);
		for (const [on, gone] of [['| 1 | 2 |', '\n| 1 | 2 |'], ['const a', '```js\nconst a = 1;\n```\n\n'], ['x^2', '\nx^2']]) {
			await pick(page, line(page, on));
			await expect(outline(page)).toHaveCount(1);
			await inMenu(page, 'Delete').click();
			expect(await noteText(page)).toBe(note.replace(gone, ''));
			await page.keyboard.press('Control+z');
		}
	});

	test('is not in a locked note', async ({ page }) => {
		await openNewNote(page, 'x');
		await setNote(page, `${quote}\n\nEnd`);
		await lockNote(page);
		await page.locator('.cm-content').getByText('after').hover();
		await expect(page.locator('.cm-moveHandle')).toHaveCount(0);
	});
});
