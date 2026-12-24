import { expect, test, type Page } from '@playwright/test';
import { start, TODAY } from './helpers';

const panel = (page: Page) => page.getByRole('dialog', { name: 'Filters' });
const kept = (page: Page, name: string) => panel(page).getByRole('group', { name: 'Yours' }).getByRole('button', { name: `Filter ${name}`, exact: true });

async function openFilters(page: Page) {
	await page.getByRole('main').getByRole('button', { name: /^Filters/ }).click();
	await expect(panel(page)).toBeVisible();
}

/** Keeps the notes with a checklist under [name], from Filters, which stays open. */
async function keepChecklists(page: Page, name: string) {
	await openFilters(page);
	// with nothing chosen there is nothing to keep
	await expect(panel(page).getByRole('button', { name: 'Keep this filter' })).toHaveCount(0);
	await panel(page).getByRole('radio', { name: 'With a checklist', exact: true }).click();
	await panel(page).getByRole('button', { name: 'Keep this filter' }).click();
	const field = panel(page).getByLabel('The filter’s name');
	await expect(field).toHaveValue('With a checklist');
	await field.fill(name);
	await field.press('Enter');
	await expect(kept(page, name)).toHaveAttribute('aria-pressed', 'true');
}

test.beforeEach(async ({ page }) => {
	await start(page);
	await page.goto(`/notes?today=${TODAY}`);
	await expect(page.locator('[data-note]').first()).toBeVisible();
});

test('a filter kept is applied, taken off, and there after a reload', async ({ page }) => {
	const all = await page.locator('[data-note]').count();
	await keepChecklists(page, 'My checklists');
	await panel(page).getByRole('button', { name: /^Show \d+ notes?$/ }).click();
	await expect(panel(page)).toBeHidden();
	await expect.poll(() => page.locator('[data-note]').count()).toBeLessThan(all);

	await page.reload();
	await expect(page.locator('[data-note]')).toHaveCount(all);
	await openFilters(page);
	await expect(kept(page, 'My checklists')).toHaveAttribute('aria-pressed', 'false');
	await kept(page, 'My checklists').click();
	await expect(kept(page, 'My checklists')).toHaveAttribute('aria-pressed', 'true');
	// one that is there isn't kept again
	await expect(panel(page).getByRole('button', { name: 'Keep this filter' })).toHaveCount(0);
	await kept(page, 'My checklists').click();
	await expect(panel(page).getByRole('button', { name: `Show ${all} notes` })).toBeVisible();
});

test('one is renamed, not to a name that is there, and deleted with Undo', async ({ page }) => {
	await keepChecklists(page, 'My checklists');
	await panel(page).getByRole('radio', { name: 'All done', exact: true }).click();
	await panel(page).getByRole('button', { name: 'Keep this filter' }).click();
	await panel(page).getByRole('button', { name: 'Keep', exact: true }).click();
	await expect(kept(page, 'All done')).toHaveAttribute('aria-pressed', 'true');

	const manage = (name: string, what: string) =>
		panel(page).getByRole('button', { name: `Rename or delete ${name}` }).click().then(() => page.getByRole('menuitem', { name: what }).click());
	await manage('All done', 'Rename');
	const field = panel(page).getByLabel('The filter’s name');
	await field.fill('my CHECKLISTS');
	await expect(panel(page).getByText('Another filter has this name.')).toBeVisible();
	await expect(panel(page).getByRole('button', { name: 'Keep', exact: true })).toBeDisabled();
	await field.fill('Open checklists');
	await field.press('Enter');
	await expect(kept(page, 'Open checklists')).toBeVisible();

	// the one that isn't applied too
	await manage('My checklists', 'Delete');
	await expect(kept(page, 'My checklists')).toHaveCount(0);
	await page.getByRole('button', { name: 'Undo' }).click();
	await expect(kept(page, 'My checklists')).toBeVisible();
});

test('Tasks keep theirs apart, and a place keeps the filters on as it changes', async ({ page }) => {
	await keepChecklists(page, 'My checklists');
	await page.goto(`/tasks?today=${TODAY}`);
	await openFilters(page);
	await expect(kept(page, 'My checklists')).toHaveCount(0);
	await panel(page).getByRole('radio', { name: '!! High' }).click();
	await panel(page).getByRole('button', { name: 'Keep this filter' }).click();
	await panel(page).getByLabel('The filter’s name').fill('Hot');
	await panel(page).getByRole('button', { name: 'Keep', exact: true }).click();
	await expect(kept(page, 'Hot')).toHaveAttribute('aria-pressed', 'true');
	await panel(page).getByRole('button', { name: /^Show/ }).click();
	const shown = await page.locator('[data-task]').count();
	await page.getByRole('navigation').getByRole('link', { name: /^University/ }).click();
	await expect(page).toHaveURL(/space=/);
	await expect.poll(() => page.locator('[data-task]').count()).toBeLessThan(shown + 1);
	await openFilters(page);
	await expect(kept(page, 'Hot')).toHaveAttribute('aria-pressed', 'true');
});
