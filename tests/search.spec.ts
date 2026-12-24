import { expect, test, type Page } from '@playwright/test';
import { start } from './helpers';

const PHONE = { width: 390, height: 844 };
const search = (page: Page) => page.getByRole('dialog', { name: 'Search' });
const field = (page: Page) => search(page).getByRole('searchbox');

async function openSearch(page: Page) {
	await expect(async () => {
		if (!(await search(page).isVisible())) await page.keyboard.press('/');
		await expect(field(page)).toBeFocused({ timeout: 1_000 });
	}).toPass();
}

test('finds tasks, notes and projects as it is written; the arrows and Enter open one', async ({ page }) => {
	await start(page);
	await openSearch(page);
	await field(page).pressSequentially('exam');
	const found = search(page).locator('[data-found]');
	await expect(found.getByRole('button', { name: /Exams/ })).toBeVisible();
	await expect(found.getByRole('list', { name: 'Tasks found' }).getByRole('listitem').first()).toContainText('Submit Machine Learning assignment');
	await expect(found.getByRole('list', { name: 'Notes found' })).toContainText('midterm topics');
	await page.keyboard.press('ArrowDown');
	await page.keyboard.press('ArrowDown');
	await page.keyboard.press('Enter');
	await expect(page).toHaveURL(/task=/);
	await expect(search(page)).toBeHidden();
	// the way back leads to what was found
	await page.goBack();
	await expect(field(page)).toHaveValue('exam');
	await page.keyboard.press('Escape');
	await expect(search(page)).toBeHidden();
	await expect(page).not.toHaveURL(/task=/);
});

test('says a piece of the note as it reads, with the words found in it', async ({ page }) => {
	await start(page);
	await openSearch(page);
	await field(page).pressSequentially('photos');
	const note = search(page).getByRole('list', { name: 'Notes found' }).getByRole('listitem').filter({ hasText: 'Passport renewal' });
	await expect(note).toContainText('Bring two photos and the old passport');
	await expect(note.locator('mark')).toHaveText('photos');
});

test('only looks: Enter on words of nothing makes nothing', async ({ page }) => {
	await start(page);
	const before = await page.getByRole('listbox', { name: 'Tasks' }).getByRole('option').count();
	await openSearch(page);
	await field(page).pressSequentially('zebra crossing tomorrow');
	await expect(search(page).getByText('Nothing like it')).toBeVisible();
	await page.keyboard.press('Enter');
	await expect(search(page)).toBeVisible();
	await page.keyboard.press('Escape');
	await expect(page.getByRole('listbox', { name: 'Tasks' }).getByRole('option')).toHaveCount(before);
	// its words are its own, not Add's, and are there the next time, to be written over
	await page.keyboard.press('n');
	await expect(page.getByRole('dialog', { name: 'Add' }).getByRole('textbox', { name: 'Task' })).toHaveValue('');
	await page.keyboard.press('Escape');
	await openSearch(page);
	await expect(field(page)).toHaveValue('zebra crossing tomorrow');
	await page.keyboard.type('exam');
	await expect(field(page)).toHaveValue('exam');
});

test('looks where one is, or everywhere', async ({ page }) => {
	await start(page);
	await page.getByRole('navigation', { name: 'Main' }).getByRole('link', { name: /Personal/ }).click();
	await expect(page).toHaveURL(/space=/);
	await openSearch(page);
	await field(page).pressSequentially('re');
	const tasks = search(page).getByRole('list', { name: 'Tasks found' });
	await expect(tasks).toContainText('Renew passport');
	await expect(tasks).not.toContainText('Prepare slides');
	await search(page).getByRole('button', { name: 'Everywhere' }).click();
	await expect(tasks).toContainText('Prepare slides');
	await expect(field(page)).toBeFocused();
});

test('"#" is for the projects, "@" for the people', async ({ page }) => {
	await start(page);
	await openSearch(page);
	await field(page).fill('#');
	const found = search(page).locator('[data-found]');
	await expect(found.getByRole('button', { name: /Thesis/ })).toBeVisible();
	await field(page).fill('#thesis');
	await expect(found.getByRole('list', { name: 'Tasks found' })).toContainText('Ask Prof. Rossi about datasets');
	await expect(found.getByRole('list', { name: 'Notes found' })).toContainText('Thesis ideas');
	await field(page).fill('@');
	await found.getByRole('button', { name: /Luca/ }).click();
	await expect(field(page)).toHaveValue('@Luca');
	await expect(found.getByRole('list', { name: 'Tasks found' })).toContainText('Finalize charity dinner menu');
	await expect(found.getByRole('list', { name: 'Notes found' })).toHaveCount(0);
});

test('Ctrl K opens it from a note being written; a phone has it whole, and Back closes it', async ({ page }) => {
	await start(page);
	await page.goto('/notes');
	await page.getByRole('link', { name: /Thesis ideas/ }).click();
	await page.locator('.cm-content').click();
	await page.keyboard.press('Control+k');
	await expect(field(page)).toBeFocused();
	await page.keyboard.press('Escape');
	await expect(search(page)).toBeHidden();
	await page.setViewportSize(PHONE);
	await page.goto('/tasks');
	await page.getByRole('button', { name: 'Search' }).click();
	await expect(field(page)).toBeFocused();
	// once it has come up
	await expect.poll(async () => Object.values((await search(page).boundingBox())!).map(Math.round)).toEqual([0, 0, PHONE.width, PHONE.height]);
	await page.goBack();
	await expect(search(page)).toBeHidden();
	await expect(page).toHaveURL(/\/tasks/);
	await page.getByRole('button', { name: 'Search' }).click();
	await search(page).getByRole('button', { name: 'Back' }).click();
	await expect(search(page)).toBeHidden();
});
