import { expect, test, type Page } from '@playwright/test';
import { start } from './helpers';

/** The notes of the demo, and the card of one of them. */
async function notes(page: Page) {
	await start(page);
	await page.goto('/notes');
	await expect(page.locator('[data-note]').first()).toBeVisible();
}
/** A note's card, by its name: a note's text has no title over it. */
const card = (page: Page, title: string) => page.locator(`[data-note][aria-label="${title}"]`);
const pane = (page: Page) => page.locator('article.pane');

test.describe('A note chosen in the list', () => {
	test('opens directly on its own page, Esc returns to its card', async ({ page }) => {
		await notes(page);
		await card(page, 'Passport renewal').click();
		await expect(page.getByRole('article', { name: 'Passport renewal' })).toBeVisible();
		await expect(page).toHaveURL(/\/note\/[\w-]+$/);
		await expect(page).toHaveTitle('Passport renewal · Pallino');
		await expect(page.locator('[data-note]')).toHaveCount(0);
		await expect(page.getByRole('button', { name: /Quick view|Side by side|Whole page/ })).toHaveCount(0);
		await page.keyboard.press('Escape');
		await expect(page).toHaveURL(/\/notes$/);
		await expect(page).toHaveTitle('Notes · Pallino');
		await expect(card(page, 'Passport renewal')).toBeFocused();
	});

	test('its button and browser Back and Forward keep filters', async ({ page }) => {
		await notes(page);
		await page.getByRole('group', { name: 'Filters' }).getByRole('button', { name: /^Filters/ }).click();
		const sheet = page.getByRole('dialog', { name: 'Filters' });
		await sheet.getByRole('radiogroup', { name: 'Pinned' }).getByRole('radio', { name: 'Pinned', exact: true }).click();
		await sheet.getByRole('button', { name: 'Done' }).click();
		await expect(page).toHaveURL(/pinned=1/);
		await expect(page.locator('[data-note]')).toHaveCount(2);
		const closed = async () => {
			await expect(pane(page)).toHaveCount(0);
			await expect(page).toHaveURL(/\/notes\?pinned=1$/);
			await expect(page.locator('[data-note]')).toHaveCount(2);
		};
		await card(page, 'Thesis ideas').click();
		await page.getByRole('button', { name: 'Back to notes' }).click();
		await closed();
		await card(page, 'Thesis ideas').click();
		await expect(pane(page)).toBeVisible();
		await page.goBack();
		await closed();
		await page.goForward();
		await expect(page.getByRole('article', { name: 'Thesis ideas' })).toBeVisible();
	});

	test('words selected in it, the button let go out of it, leave it open', async ({ page }) => {
		await notes(page);
		await card(page, 'Passport renewal').click();
		const words = (await pane(page).getByText('Book the slot online').boundingBox())!;
		await page.mouse.move(words.x + 60, words.y + 10);
		await page.mouse.down();
		await page.mouse.move(290, words.y + 10, { steps: 5 });
		await page.mouse.up();
		await page.waitForTimeout(200);
		await expect(pane(page)).toBeVisible();
	});

	test('Esc leaves the editor, then saves and returns to the list', async ({ page }) => {
		await notes(page);
		await card(page, 'Passport renewal').click();
		await page.locator('.cm-content').click();
		await page.keyboard.press('Control+End');
		await page.keyboard.type(' Written on the whole page');
		await page.keyboard.press('Escape');
		await expect(page.locator('.cm-content')).not.toBeFocused();
		await page.keyboard.press('Escape');
		await card(page, 'Passport renewal').click();
		await expect(pane(page)).toContainText('Written on the whole page');
		await page.reload();
		await expect(pane(page)).toContainText('Written on the whole page');
		await page.getByRole('button', { name: 'Back to notes' }).click();
		await expect(card(page, 'Passport renewal')).toBeVisible();
	});

	test('deleted there, its card goes, and Undo brings it back', async ({ page }) => {
		await notes(page);
		await card(page, 'Passport renewal').click();
		await pane(page).getByRole('button', { name: 'More', exact: true }).click();
		await page.getByRole('menuitem', { name: 'Delete' }).click();
		await page.getByRole('dialog', { name: /^Delete/ }).getByRole('button', { name: 'Delete' }).click();
		await expect(pane(page)).toHaveCount(0);
		await expect(card(page, 'Passport renewal')).toHaveCount(0);
		await page.getByRole('button', { name: 'Undo' }).click();
		await expect(card(page, 'Passport renewal')).toBeVisible();
	});

	test('the sidebar opens a space, resizing keeps the same note', async ({ page }) => {
		await notes(page);
		await card(page, 'Thesis ideas').click();
		await expect(pane(page)).toBeVisible();
		await page.getByRole('navigation', { name: 'Main' }).getByRole('link', { name: /^Personal/ }).click();
		await expect(page.getByRole('heading', { name: 'Personal', level: 1 })).toBeVisible();
		await expect(pane(page)).toHaveCount(0);
		await page.locator('[data-folder]').filter({ hasText: 'Paperwork' }).click();
		await card(page, 'Passport renewal').click();
		await expect(pane(page)).toBeVisible();
		await page.setViewportSize({ width: 700, height: 900 });
		await expect(page.locator('article.pane[aria-label="Passport renewal"]')).toBeVisible();
		await expect(page.locator('[data-note]')).toHaveCount(0);
	});

	test('Ctrl and a click is another tab', async ({ page }) => {
		await notes(page);
		const other = page.context().waitForEvent('page');
		await card(page, 'Thesis ideas').click({ modifiers: ['ControlOrMeta'] });
		await expect((await other).locator('article.pane[aria-label="Thesis ideas"]')).toBeVisible();
		await expect(pane(page)).toHaveCount(0);
	});
});

test.describe('The sidebar', () => {
	const main = (page: Page) => page.getByRole('navigation', { name: 'Main' });
	const left = async (page: Page) => (await page.locator('.panel').boundingBox())!.x;

	test('collapses, comes over the page under the pointer, and stays as it was left', async ({ page }) => {
		await notes(page);
		expect(await left(page)).toBe(264);
		await page.getByRole('button', { name: 'Collapse the sidebar' }).click();
		await expect(main(page)).toBeHidden();
		expect(await left(page)).toBe(56);
		await page.reload();
		await expect(page.locator('[data-note]').first()).toBeVisible();
		await expect(main(page)).toBeHidden();

		// a pointer on the strip shows it, over the page, which doesn't move
		await page.mouse.move(20, 500);
		await expect(main(page)).toBeVisible();
		expect(await left(page)).toBe(56);
		await page.mouse.move(180, 500, { steps: 6 });
		await page.waitForTimeout(400);
		await expect(main(page)).toBeVisible();
		await main(page).getByRole('link', { name: /^Tasks/ }).click();
		await expect(page).toHaveURL(/\/tasks/);
		await page.mouse.move(900, 500, { steps: 6 });
		await expect(main(page)).toBeHidden();

		// its button keeps it open, where it was under the pointer too
		const open = page.getByRole('button', { name: 'Keep the sidebar open' });
		await open.hover();
		await expect(main(page)).toBeVisible();
		await open.click();
		await expect(page.getByRole('button', { name: 'Collapse the sidebar' })).toBeVisible();
		await page.mouse.move(900, 500);
		await page.waitForTimeout(400);
		await expect(main(page)).toBeVisible();
		expect(await left(page)).toBe(264);
	});

	test('B collapses it, and S shows the spaces all the same', async ({ page }) => {
		await notes(page);
		await page.mouse.move(900, 500);
		await page.keyboard.press('b');
		await expect(main(page)).toBeHidden();
		await page.keyboard.press('s');
		await expect(page.getByRole('link', { name: /All spaces/ }).first()).toBeFocused();
		await page.keyboard.press('Escape');
		await expect(main(page)).toBeHidden();
		await page.keyboard.press('b');
		await expect(main(page)).toBeVisible();
	});

	test('collapsed, it leaves its room to a note on the whole page', async ({ page }) => {
		await notes(page);
		await card(page, 'Thesis ideas').click();
		await expect(pane(page)).toBeVisible();
		await page.getByRole('button', { name: 'Collapse the sidebar' }).click();
		await expect.poll(async () => (await page.locator('.pane').boundingBox())!.x).toBe(56);
		expect((await page.locator('.pane').boundingBox())!.width).toBe(1440 - 56 - 12);
	});
});
