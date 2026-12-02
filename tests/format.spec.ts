import { expect, test, type Page } from '@playwright/test';
import { lockNote, markdownMode, start } from './helpers';

/*
 * The bar of the note's editor (FormatBar.svelte): what Markdown would be written by hand, by a click. The note is
 * written as Markdown (⋯ → Markdown), so its lines read as they are written.
 */

async function write(page: Page, text: string) {
	await start(page);
	await page.goto('/notes');
	await page.locator('[data-note][aria-label="Passport renewal"]').click();
	await markdownMode(page);
	await page.locator('.cm-content').click();
	await page.keyboard.press('Control+a');
	await page.keyboard.type(text);
}

const bar = (page: Page) => page.getByRole('toolbar', { name: 'Formatting' });
const button = (page: Page, name: string) => bar(page).getByRole('button', { name, exact: true });
/** The note's text as it is written, a line each. */
const lines = (page: Page) => page.locator('.cm-line').allTextContents();
async function choose(page: Page, list: string, choice: string) {
	await button(page, list).click();
	await bar(page).getByRole('menuitemcheckbox', { name: new RegExp(`^${choice}`) }).click();
}

test.describe('The bar of a note', () => {
	test('puts marks around the words, lit while the cursor is in them, and takes them off', async ({ page }) => {
		await write(page, 'one two');
		await page.keyboard.press('Control+Shift+ArrowLeft');
		await button(page, 'Bold').click();
		expect(await lines(page)).toEqual(['one **two**']);
		await expect(button(page, 'Bold')).toHaveAttribute('aria-pressed', 'true');
		// the editor has the focus: what is typed goes in it
		await expect(page.locator('.cm-content')).toBeFocused();
		await button(page, 'Italic').click();
		expect(await lines(page)).toEqual(['one ***two***']);
		await button(page, 'Bold').click();
		expect(await lines(page)).toEqual(['one *two*']);
		await button(page, 'Italic').click();
		await choose(page, 'Highlight and more', 'Highlight');
		expect(await lines(page)).toEqual(['one ==two==']);
		await page.keyboard.press('Control+b');
		expect(await lines(page)).toEqual(['one ==**two**==']);
		// each is a step of its own
		await page.keyboard.press('Control+z');
		expect(await lines(page)).toEqual(['one ==two==']);
		await page.keyboard.press('End');
		await expect(button(page, 'Bold')).toHaveAttribute('aria-pressed', 'false');
	});

	test('makes headings, to-dos and lists of the lines selected', async ({ page }) => {
		await write(page, 'one');
		await choose(page, 'Heading', 'Heading 2');
		expect(await lines(page)).toEqual(['## one']);
		// a to-do is a list among the others
		await choose(page, 'Lists', 'To-do list');
		expect(await lines(page)).toEqual(['- [ ] one']);
		await button(page, 'Lists').click();
		await expect(bar(page).getByRole('menuitemcheckbox', { name: /^To-do list/ })).toHaveAttribute('aria-checked', 'true');
		await button(page, 'Lists').click();
		// Enter goes on with the list, as it does when it is written by hand
		await page.keyboard.press('End');
		await page.keyboard.press('Enter');
		await page.keyboard.type('two');
		await page.keyboard.press('Control+a');
		await choose(page, 'Lists', 'Numbered list');
		expect(await lines(page)).toEqual(['1. one', '2. two']);
		await choose(page, 'Lists', 'Further in');
		expect((await lines(page)).every((l) => /^\s+\d\. /.test(l))).toBe(true);
		await choose(page, 'Lists', 'Further out');
		await choose(page, 'Lists', 'Numbered list');
		expect(await lines(page)).toEqual(['one', 'two']);
	});

	test('a table, a link and a callout are ready to be written in, and drawn', async ({ page }) => {
		await write(page, 'Before');
		await button(page, 'Table').click();
		await page.keyboard.type('City');
		expect(await lines(page)).toEqual(['Before', '', '| City | Column |', '| --- | --- |', '|  |  |', '']);
		await page.keyboard.press('Control+End');
		await choose(page, 'More formatting', 'Callout');
		await page.keyboard.type('Mind the date');
		await page.keyboard.press('Control+End');
		await page.keyboard.press('Enter');
		await page.keyboard.type('page');
		await page.keyboard.press('Control+Shift+ArrowLeft');
		await button(page, 'Link').click();
		await page.keyboard.type('https://example.com/a');
		await lockNote(page);
		const preview = page.locator('.preview');
		await expect(preview.getByRole('columnheader', { name: 'City' }).or(preview.locator('th').filter({ hasText: 'City' })).first()).toBeVisible();
		await expect(preview.getByText('Mind the date')).toBeVisible();
		await expect(preview.getByRole('link', { name: 'page' })).toHaveAttribute('href', 'https://example.com/a');
	});

	test('Esc closes its list and not the editor; the keyboard goes along it', async ({ page }) => {
		await write(page, 'one');
		await button(page, 'Heading').click();
		await expect(bar(page).getByRole('menu')).toBeVisible();
		await page.keyboard.press('Escape');
		await expect(bar(page).getByRole('menu')).toHaveCount(0);
		await expect(page.locator('.cm-content')).toBeVisible();
		// a click elsewhere too
		await button(page, 'Lists').click();
		await page.locator('.cm-content').click();
		await expect(bar(page).getByRole('menu')).toHaveCount(0);
		await button(page, 'Heading').focus();
		await page.keyboard.press('ArrowRight');
		await expect(button(page, 'Lists')).toBeFocused();
		await page.keyboard.press('ArrowLeft');
		await page.keyboard.press('Enter');
		await expect(bar(page).getByRole('menuitemcheckbox').first()).toBeFocused();
		await page.keyboard.press('ArrowDown');
		await page.keyboard.press('Enter');
		expect(await lines(page)).toEqual(['## one']);
		await expect(page.locator('.cm-content')).toBeFocused();
	});
});

test.describe('The bar before its editor', () => {
	// the editor's code comes from the network: not from the service worker's cache, that has it at once
	test.use({ serviceWorkers: 'block' });
	test('what is pressed while the editor comes is done as it comes, a picture too', async ({ page }) => {
		await start(page);
		await page.goto('/notes');
		await page.locator('[data-note][aria-label="Passport renewal"]').click();
		// locked, as Markdown, and opened again: its editor isn't there until it is unlocked
		await markdownMode(page);
		await lockNote(page);
		await page.reload();
		await expect(page.getByRole('button', { name: 'Unlock to write' })).toBeVisible();
		await page.waitForTimeout(400);
		await page.route('**/_app/immutable/chunks/*.js', async (route) => {
			await new Promise((go) => setTimeout(go, 1500));
			await route.continue();
		});
		await page.getByRole('button', { name: 'Unlock to write' }).click();
		await choose(page, 'Lists', 'To-do list');
		const png = await page.evaluate(async () => {
			const canvas = new OffscreenCanvas(20, 10);
			canvas.getContext('2d')!.fillRect(0, 0, 20, 10);
			return [...new Uint8Array(await (await canvas.convertToBlob({ type: 'image/png' })).arrayBuffer())];
		});
		const chooser = page.waitForEvent('filechooser');
		await button(page, 'Picture').click();
		await (await chooser).setFiles({ name: 'p.png', mimeType: 'image/png', buffer: Buffer.from(png) });
		await expect(page.locator('.cm-content')).toHaveCount(0);
		await expect(page.locator('.cm-line').first()).toHaveText(/^- \[ \] Book the slot/, { timeout: 15_000 });
		await expect(page.locator('.cm-line').filter({ hasText: '![](img/' })).toHaveCount(1);
	});
});

test.describe('On a phone', () => {
	test.use({ viewport: { width: 360, height: 640 } });
	test('the bar is one row on the screen, and scrolls', async ({ page }) => {
		await write(page, 'one');
		const box = (await bar(page).boundingBox())!;
		expect(box.x).toBeGreaterThanOrEqual(0);
		expect(box.x + box.width).toBeLessThanOrEqual(360);
		expect(box.height).toBeLessThan(60);
		expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBe(360);
		await button(page, 'Table').click();
		expect((await lines(page)).join('\n')).toContain('| Column | Column |');
		// the list at the bar's end stays on the screen
		await button(page, 'More formatting').click();
		const list = (await bar(page).getByRole('menu').boundingBox())!;
		expect(list.x).toBeGreaterThanOrEqual(0);
		expect(list.x + list.width).toBeLessThanOrEqual(360);
	});
});
