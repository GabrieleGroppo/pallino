import { expect, test, type Page } from '@playwright/test';
import { noteRow, start } from './helpers';

/** The notes of the demo, and the card of one of them. */
async function notes(page: Page) {
	await start(page);
	await page.goto('/notes');
	await expect(page.locator('[data-note]').first()).toBeVisible();
}
/** A note's card, by its name: a note's text has no title over it. */
const card = (page: Page, title: string) => noteRow(page, title);
const pane = (page: Page) => page.locator('article.note-page');

test.describe('A note chosen in the list', () => {
	test('opens on the whole page, and Esc returns to its row in the list', async ({ page }) => {
		await notes(page);
		await card(page, 'Passport renewal').click();
		const note = page.getByRole('article', { name: 'Passport renewal' });
		await expect(note).toBeVisible();
		await expect(page).toHaveURL(/\/note\/[\w-]+$/);
		await expect(page).toHaveTitle('Passport renewal · Pallino');
		await expect(page.locator('[data-note]')).toHaveCount(0);
		const main = (await page.getByRole('main').boundingBox())!;
		expect((await note.boundingBox())!.width).toBe(main.width);
		await page.keyboard.press('Escape');
		await expect(card(page, 'Passport renewal')).toBeFocused();
		await card(page, 'Thesis ideas').click();
		await expect(page.getByRole('article', { name: 'Thesis ideas' })).toBeVisible();
		await expect(pane(page)).toHaveCount(1);
		await page.keyboard.press('Escape');
		await expect(page).toHaveURL(/\/notes$/);
		await expect(page).toHaveTitle('Notes · Pallino');
		await expect(card(page, 'Thesis ideas')).toBeFocused();
	});

	test('its button and browser Back and Forward keep the filters', async ({ page }) => {
		await notes(page);
		await page.getByRole('button', { name: 'Filters: off' }).click();
		const filters = page.getByRole('dialog', { name: 'Filters' });
		await filters.getByRole('radio', { name: 'With something to do' }).click();
		await filters.getByRole('button', { name: /^Show/ }).click();
		await expect(page.getByRole('button', { name: 'Filters: on' })).toBeVisible();
		const count = await page.locator('[data-note]').count();
		expect(count).toBeGreaterThan(0);
		expect(count).toBeLessThan(7);
		const closed = async () => {
			await expect(pane(page)).toHaveCount(0);
			await expect(page.getByRole('button', { name: 'Filters: on' })).toBeVisible();
			await expect(page.locator('[data-note]')).toHaveCount(count);
		};
		await card(page, 'Thesis ideas').click();
		await page.getByRole('button', { name: 'Back to the notes' }).click();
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
		await page.getByRole('button', { name: 'Back to the notes' }).click();
		await expect(card(page, 'Passport renewal')).toBeVisible();
	});

	test('deleted there, its card goes, and Undo brings it back', async ({ page }) => {
		await notes(page);
		await card(page, 'Passport renewal').click();
		await page.getByRole('button', { name: 'More', exact: true }).click();
		await page.getByRole('menuitem', { name: 'Delete' }).click();
		await expect(page.getByText('Note deleted')).toBeVisible();
		await expect(pane(page)).toHaveCount(0);
		await expect(card(page, 'Passport renewal')).toHaveCount(0);
		await page.getByRole('button', { name: 'Undo' }).click();
		await expect(card(page, 'Passport renewal')).toBeVisible();
	});

	test('the sidebar leads to a space, and a narrower window keeps the same note', async ({ page }) => {
		await notes(page);
		await card(page, 'Thesis ideas').click();
		await expect(pane(page)).toBeVisible();
		await page.getByRole('navigation', { name: 'Main' }).getByRole('link', { name: /^Personal/ }).click();
		await expect(page.getByRole('heading', { name: 'Personal', level: 1 })).toBeVisible();
		await expect(pane(page)).toHaveCount(0);
		await card(page, 'Passport renewal').click();
		await expect(pane(page)).toBeVisible();
		await page.setViewportSize({ width: 700, height: 900 });
		await expect(page.locator('article.note-page[aria-label="Passport renewal"]')).toBeVisible();
		await expect(page.locator('[data-note]')).toHaveCount(0);
	});

	test('Ctrl and a click is another tab', async ({ page }) => {
		await notes(page);
		const other = page.context().waitForEvent('page');
		await card(page, 'Thesis ideas').click({ modifiers: ['ControlOrMeta'] });
		await expect((await other).locator('article.note-page[aria-label="Thesis ideas"]')).toBeVisible();
		await expect(pane(page)).toHaveCount(0);
	});
});
