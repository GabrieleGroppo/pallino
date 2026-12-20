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
		await page.getByRole('button', { name: 'Filters', exact: true }).click();
		const sheet = page.getByRole('dialog', { name: 'Filters' });
		await sheet.getByRole('radiogroup', { name: 'Checklist' }).getByRole('radio', { name: 'With unchecked items', exact: true }).click();
		await sheet.getByRole('button', { name: 'Done' }).click();
		await expect(page).toHaveURL(/content=Open/);
		const count = await page.locator('[data-note]').count();
		expect(count).toBeGreaterThan(0);
		const closed = async () => {
			await expect(pane(page)).toHaveCount(0);
			await expect(page).toHaveURL(/\/notes\?content=Open$/);
			await expect(page.locator('[data-note]')).toHaveCount(count);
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
		await page.getByRole('button', { name: 'More', exact: true }).click();
		await page.getByRole('menuitem', { name: 'Delete' }).click();
		await page.getByRole('dialog', { name: /^Delete/ }).getByRole('button', { name: 'Delete' }).click();
		await expect(pane(page)).toHaveCount(0);
		await expect(card(page, 'Passport renewal')).toHaveCount(0);
		await page.getByRole('button', { name: 'Undo' }).click();
		await expect(card(page, 'Passport renewal')).toBeVisible();
	});

	test('the path bar opens a space, resizing keeps the same note', async ({ page }) => {
		await notes(page);
		await card(page, 'Thesis ideas').click();
		await expect(pane(page)).toBeVisible();
		await page.keyboard.press('Alt+l');
		const path = page.getByRole('combobox', { name: 'Folder path' });
		await path.fill('~/notes/Personal/');
		await path.press('Enter');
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
