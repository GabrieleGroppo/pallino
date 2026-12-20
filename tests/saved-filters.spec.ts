import { expect, test, type Page } from '@playwright/test';
import { start, TODAY } from './helpers';

const saved = (page: Page) => page.getByRole('group', { name: 'Saved filters' });

/** Keeps checklist notes under a name, from Filters at the top. */
async function keepChecklist(page: Page, name: string) {
	await page.getByRole('button', { name: /^Filters/ }).click();
	const sheet = page.getByRole('dialog', { name: 'Filters' });
	// with nothing chosen there is nothing to keep
	await expect(sheet.getByRole('button', { name: 'Save filter' })).toBeDisabled();
	await sheet.getByRole('radiogroup', { name: 'Checklist' }).getByRole('radio', { name: 'With a checklist', exact: true }).click();
	await sheet.getByRole('button', { name: 'Save filter' }).click();
	const naming = page.getByRole('dialog', { name: 'Save filter' });
	await expect(naming.getByLabel('Name')).toHaveValue('With a checklist');
	await naming.getByLabel('Name').fill(name);
	await naming.getByRole('button', { name: 'Save', exact: true }).click();
	await expect(saved(page).getByRole('button', { name, exact: true })).toHaveAttribute('aria-pressed', 'true');
}

test.describe('The filters kept for Notes', () => {
	test('one is kept, applied, taken off, and there after a reload', async ({ page }) => {
		await start(page);
		await page.goto(`/notes?today=${TODAY}`);
		await expect(page.locator('[data-note]').first()).toBeVisible();
		await keepChecklist(page, 'My checklists');
		await expect(page).toHaveURL(/content=Checklist/);

		const chip = saved(page).getByRole('button', { name: 'My checklists', exact: true });
		await chip.click();
		await expect(page).not.toHaveURL(/content=/);
		await expect(chip).toHaveAttribute('aria-pressed', 'false');

		await page.reload();
		await chip.click();
		await expect(page).toHaveURL(/content=Checklist/);
		await expect(chip).toHaveAttribute('aria-pressed', 'true');
		// the archive and the templates have none
		await page.goto('/notes?archived=1');
		await expect(page.getByRole('heading', { name: 'Archived notes', level: 1 })).toBeVisible();
		await expect(saved(page)).toHaveCount(0);
	});

	test('the project shown stays, and the filter of a tag nothing here has isn’t shown', async ({ page }) => {
		await start(page);
		await page.goto('/notes');
		await keepChecklist(page, 'My checklists');
		await saved(page).getByRole('button', { name: 'My checklists', exact: true }).click();
		await page.locator('[data-folder]').filter({ hasText: 'University' }).click();
		await page.locator('[data-folder]').filter({ hasText: 'Thesis' }).click();
		await expect(page).toHaveURL(/project=/);
		const project = new URL(page.url()).searchParams.get('project');
		await saved(page).getByRole('button', { name: 'My checklists', exact: true }).click();
		await expect(page).toHaveURL(/content=Checklist/);
		expect(new URL(page.url()).searchParams.get('project')).toBe(project);

		// a tag of one space: kept there, not shown in a space without it
		await page.goto('/notes');
		await page.getByRole('button', { name: /^Filters/ }).click();
		const sheet = page.getByRole('dialog', { name: 'Filters' });
		const tag = sheet.getByRole('radiogroup', { name: 'Tag' }).getByRole('radio', { name: /^#/ }).first();
		const words = (await tag.textContent())!.trim();
		await tag.click();
		await sheet.getByRole('button', { name: 'Save filter' }).click();
		await page.getByRole('dialog', { name: 'Save filter' }).getByRole('button', { name: 'Save', exact: true }).click();
		await expect(saved(page).getByRole('button', { name: words, exact: true })).toBeVisible();
		await page.goto('/spaces');
		await page.getByRole('button', { name: 'New space' }).click();
		await page.getByRole('dialog', { name: 'New space' }).getByLabel('Name').fill('Empty one');
		await page.getByRole('dialog', { name: 'New space' }).getByRole('button', { name: 'Create' }).click();
		// made, its page opens; the new folder is available from Notes
		await expect(page.getByRole('dialog', { name: 'New space' })).toBeHidden();
		await page.goto('/notes');
		await page.locator('[data-folder]').filter({ hasText: 'Empty one' }).click();
		await expect(page).toHaveURL(/\/notes\?space=/);
		await expect(saved(page).getByRole('button', { name: 'My checklists', exact: true })).toBeVisible();
		await expect(saved(page).getByRole('button', { name: words, exact: true })).toHaveCount(0);
	});

	test('one is renamed, not to a name that is there, and deleted with Undo, from Filters at the top', async ({ page }) => {
		await start(page);
		await page.goto('/notes');
		await keepChecklist(page, 'My checklists');
		await saved(page).getByRole('button', { name: 'My checklists', exact: true }).click();
		await page.getByRole('button', { name: /^Filters/ }).click();
		const sheet = page.getByRole('dialog', { name: 'Filters' });
		await sheet.getByRole('radiogroup', { name: 'Checklist' }).getByRole('radio', { name: 'With unchecked items' }).click();
		await sheet.getByRole('button', { name: 'Save filter' }).click();
		await page.getByRole('dialog', { name: 'Save filter' }).getByRole('button', { name: 'Save', exact: true }).click();
		await expect(saved(page).getByRole('button', { name: 'With unchecked items', exact: true })).toHaveAttribute('aria-pressed', 'true');

		// the chips only apply them: what is done to them is done in Filters
		await expect(saved(page).getByRole('button')).toHaveText(['My checklists', 'With unchecked items']);
		await page.getByRole('button', { name: /^Filters/ }).click();
		await sheet.getByRole('button', { name: 'Rename “With unchecked items”' }).click();
		const naming = page.getByRole('dialog', { name: 'Rename filter' });
		await naming.getByLabel('Name').fill('my CHECKLISTS');
		await expect(naming.getByText('Another filter has this name.')).toBeVisible();
		await expect(naming.getByRole('button', { name: 'Save', exact: true })).toBeDisabled();
		await naming.getByLabel('Name').fill('Open checklists');
		await naming.getByRole('button', { name: 'Save', exact: true }).click();
		await expect(saved(page).getByRole('button', { name: 'Open checklists', exact: true })).toBeVisible();

		// the one that isn't applied too
		await sheet.getByRole('button', { name: 'Delete “My checklists”' }).click();
		await expect(sheet.getByRole('button', { name: 'Delete “My checklists”' })).toHaveCount(0);
		await sheet.getByRole('button', { name: 'Done' }).click();
		await expect(saved(page).getByRole('button', { name: 'My checklists', exact: true })).toHaveCount(0);
		await page.getByRole('button', { name: 'Undo' }).click();
		await expect(saved(page).getByRole('button').first()).toHaveText(/My checklists/);
	});
});
