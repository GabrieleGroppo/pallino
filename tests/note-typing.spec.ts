import { expect, test, type Page } from '@playwright/test';
import { lockNote, noteRow, noteText, start } from './helpers';

/* What helps while a note is written: "/" for a block, and room under the last line. */

async function open(page: Page) {
	await start(page);
	await page.goto('/notes');
	await noteRow(page, 'Passport renewal').click();
	await page.locator('.cm-content').click();
	await page.keyboard.press('Control+a');
	await page.keyboard.press('Delete');
}
const lines = async (page: Page) => (await noteText(page)).split('\n');
const menu = (page: Page) => page.locator('.cm-slash');

test.describe('"/" in a note', () => {
	test('lists the blocks, filters them, and makes the line the one chosen, in one step', async ({ page }) => {
		await open(page);
		await page.keyboard.type('/');
		// as on the phone: the blocks, today's date, then what the page does
		await expect(menu(page).getByRole('option')).toHaveText([/^Text/, /Heading 1/, /Heading 2/, /Heading 3/, /To-do list/, /Bulleted list/, /Numbered list/, /Code block/, /Quote/, /Line/, /Date/, /Task/, /Picture/]);
		await page.keyboard.type('h2');
		await expect(menu(page).getByRole('option')).toHaveText([/Heading 2/]);
		await page.keyboard.press('Enter');
		await expect(menu(page)).toHaveCount(0);
		await page.keyboard.type('Title');
		expect(await lines(page)).toEqual(['## Title']);
		// the words there are kept, in the block
		await page.keyboard.type(' /todo');
		await expect(menu(page)).toBeVisible();
		await page.keyboard.press('Tab');
		expect((await lines(page)).map((l) => l.trimEnd())).toEqual(['- [ ] Title']);
		await page.keyboard.press('Control+z');
		expect(await lines(page)).toEqual(['## Title /todo']);
	});

	test('goes by the arrows and by a click, and Esc leaves what is written', async ({ page }) => {
		await open(page);
		await page.keyboard.type('/');
		await expect(menu(page)).toBeVisible();
		await page.keyboard.press('ArrowDown');
		await page.keyboard.press('Enter');
		await page.keyboard.type('One');
		expect(await lines(page)).toEqual(['# One']);
		await page.keyboard.press('Enter');
		await page.keyboard.type('/code');
		await menu(page).getByRole('option', { name: 'Code block' }).click();
		await page.keyboard.type('x');
		expect(await lines(page)).toEqual(['# One', '', '```', 'x', '```', '']);
		// in code "/" is a "/"
		await page.keyboard.type(' /');
		await page.waitForTimeout(200);
		await expect(menu(page)).toHaveCount(0);
		await page.keyboard.press('Control+Home');
		await page.keyboard.press('End');
		await page.keyboard.type(' /');
		await expect(menu(page)).toBeVisible();
		await page.keyboard.press('Escape');
		await expect(menu(page)).toHaveCount(0);
		await expect(page.locator('.cm-content')).toBeFocused();
		expect((await lines(page))[0]).toBe('# One /');
	});

	test('writes the day it is', async ({ page }) => {
		await open(page);
		await page.keyboard.type('Said /oggi');
		await expect(menu(page).getByRole('option')).toHaveText([/Date/]);
		await page.keyboard.press('Enter');
		await expect.poll(async () => (await lines(page))[0]).toMatch(/^Said \d{4}-\d\d-\d\d$/);
	});

	test('asks the page for a picture, and makes a task of the line, that stays', async ({ page }) => {
		// listened for from the start: a picker opened as the listening begins can be missed by the browser
		const chooser = page.waitForEvent('filechooser');
		await open(page);
		await page.keyboard.type('/pict');
		await expect(menu(page)).toBeVisible();
		await page.keyboard.press('Enter');
		await chooser;
		await page.keyboard.type('- [ ] Call the office tomorrow /task');
		await expect(menu(page)).toBeVisible();
		await page.keyboard.press('Enter');
		await expect(page.getByText('Task made: “Call the office”')).toBeVisible();
		expect((await noteText(page)).trimEnd()).toBe('- [ ] Call the office tomorrow');
	});

	test('is in a note of Add too, inside its window', async ({ page }) => {
		await start(page);
		await page.keyboard.press('n');
		const add = page.getByRole('dialog', { name: 'Add' });
		await add.getByRole('radio', { name: 'Note' }).click();
		await add.getByRole('textbox', { name: 'Note text' }).click();
		await page.keyboard.type('/quo');
		await expect(menu(page).getByRole('option', { name: 'Quote' })).toBeInViewport({ ratio: 1 });
		await page.keyboard.press('Escape');
		await expect(menu(page)).toHaveCount(0);
		await expect(add).toBeVisible();
	});
});

test('the last line comes up from the foot of the screen, written or locked', async ({ page }) => {
	await open(page);
	for (let i = 0; i < 30; i++) {
		await page.keyboard.type(`Line ${i}`);
		await page.keyboard.press('Enter');
	}
	await page.keyboard.type('The end');
	const write = page.locator('.note-page [data-scroller]');
	const last = page.locator('.cm-line').filter({ hasText: 'The end' });
	const from = async () => (await last.boundingBox())!.y - (await write.boundingBox())!.y;
	await write.evaluate((el) => (el.scrollTop = el.scrollHeight));
	await expect.poll(from).toBeLessThan(120);
	await expect(last).toBeInViewport();
	// writing there doesn't take it back down
	await page.keyboard.type('!');
	expect(await from()).toBeLessThan(120);
	await lockNote(page);
	await write.evaluate((el) => (el.scrollTop = el.scrollHeight));
	await expect(last).toBeInViewport();
});
