import { expect, test, type Page } from '@playwright/test';
import { lockNote, markdownMode, start } from './helpers';

/* What helps while a note is written: "/" for a block, "$" that closes itself, and room under the last line. */

async function open(page: Page, markdown = true) {
	await start(page);
	await page.goto('/notes');
	await page.locator('[data-note][aria-label="Passport renewal"]').click();
	if (markdown) await markdownMode(page);
	await page.locator('.cm-content').click();
	await page.keyboard.press('Control+a');
	await page.keyboard.press('Delete');
}
const lines = (page: Page) => page.locator('.cm-line').allTextContents();
const menu = (page: Page) => page.locator('.cm-slash');

test.describe('"/" in a note', () => {
	test('lists the blocks, filters them, and makes the line the one chosen, in one step', async ({ page }) => {
		await open(page);
		await page.keyboard.type('/');
		await expect(menu(page).getByRole('option')).toHaveCount(18);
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
		await page.keyboard.type('/formula');
		await menu(page).getByRole('option', { name: 'Formula' }).click();
		await page.keyboard.type('x');
		expect(await lines(page)).toEqual(['# One', '', '$$', 'x', '$$', '']);
		// in a formula "/" is a "/"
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

	test('asks the page for a picture, a date and a task', async ({ page }) => {
		// listened for from the start: a picker opened as the listening begins can be missed by the browser
		const chooser = page.waitForEvent('filechooser');
		await open(page);
		await page.keyboard.type('/date');
		await expect(menu(page)).toBeVisible();
		await page.keyboard.press('Enter');
		await expect.poll(async () => (await lines(page))[0]).toMatch(/^\d{4}-\d\d-\d\d$/);
		await page.keyboard.type(' /pict');
		await expect(menu(page)).toBeVisible();
		await page.keyboard.press('Enter');
		await chooser;
		await page.keyboard.type('/new task');
		await expect(menu(page)).toBeVisible();
		await page.keyboard.press('Enter');
		await expect(page.getByRole('dialog', { name: 'Add' })).toBeVisible();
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

test('"$" closes itself, is typed over, and twice on its own line is a block', async ({ page }) => {
	await open(page);
	await page.keyboard.type('so $');
	expect(await lines(page)).toEqual(['so $$']);
	await page.keyboard.type('x^2$ is');
	expect(await lines(page)).toEqual(['so $x^2$ is']);
	await page.keyboard.type(' $');
	await page.keyboard.press('Backspace');
	expect(await lines(page)).toEqual(['so $x^2$ is ']);
	await page.keyboard.press('Enter');
	await page.keyboard.type('$$a+b');
	expect((await lines(page)).slice(-4)).toEqual(['$$', 'a+b', '$$', '']);
	// a word selected is still put between two
	await page.keyboard.press('Shift+Home');
	await page.keyboard.type('$');
	expect((await lines(page)).slice(-3)[0]).toBe('$a+b$');
});

test('the last line comes up from the foot of the screen, written or locked', async ({ page }) => {
	await open(page, false);
	for (let i = 0; i < 30; i++) {
		await page.keyboard.type(`Line ${i}`);
		await page.keyboard.press('Enter');
	}
	await page.keyboard.type('The end');
	const write = page.locator('.write');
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
