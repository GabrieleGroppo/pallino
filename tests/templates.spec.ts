import { expect, test } from '@playwright/test';
import { start } from './helpers';

/* Templates, as on the phone: the library in Notes, Save as template, Use template, "@" and a template's name. */

test.describe('Templates', () => {
	test('a note saved as a template is in Templates, and using it makes a note of its own', async ({ page }) => {
		await start(page);
		await page.goto('/notes');
		await page.locator('[data-note]').filter({ hasText: 'Passport renewal' }).click();
		await page.getByRole('button', { name: 'More' }).click();
		await page.getByRole('menuitem', { name: 'Save as template' }).click();
		await page.getByRole('button', { name: 'Open' }).click();
		await expect(page.getByText(/Type @passport-renewal in a note/)).toBeVisible();
		await expect(page.locator('.edited')).toContainText('Template');

		await page.goto('/notes?templates=1');
		await expect(page.getByRole('heading', { name: 'Templates' })).toBeVisible();
		await expect(page.locator('[data-note]')).toHaveCount(1);
		await page.locator('[data-note]').filter({ hasText: 'Passport renewal' }).click();
		await page.getByRole('button', { name: 'Use template' }).click();
		await expect(page.getByText('Note created from template')).toBeVisible();
		// a note, opened to write in it
		await expect(page.locator('.cm-content')).toBeVisible();
		await expect(page.locator('.edited')).not.toContainText('Template');
		// the notes are as they were, and one more
		await page.goto('/notes');
		await expect(page.locator('[data-note]').filter({ hasText: 'Passport renewal' })).toHaveCount(2);
	});

	test('a new template, then "@" and its name in a note put its text there, with the day', async ({ page }) => {
		await start(page);
		await page.goto('/notes?templates=1');
		await expect(page.getByText(/No templates here yet/)).toBeVisible();
		await page.getByRole('button', { name: 'New template' }).first().click();
		const title = page.getByLabel('Title');
		await expect(title).toBeVisible();
		await title.fill('Standup');
		await page.locator('.cm-content').click();
		await page.keyboard.type('- [ ] Done on @date');
		await page.getByRole('button', { name: 'Done' }).click();
		// the template keeps "@date" as it is written
		await expect(page.locator('.pane')).toContainText('Done on @date');

		await page.goto('/notes');
		await page.locator('[data-note]').filter({ hasText: 'Passport renewal' }).click();
		await page.getByRole('button', { name: 'Edit', exact: true }).click();
		await page.locator('.cm-content').click();
		await page.keyboard.press('Control+End');
		await page.keyboard.type('\n@stan');
		const bar = page.getByRole('toolbar', { name: 'Shortcuts' });
		await expect(bar.getByRole('button', { name: '@standup · Standup' })).toBeVisible();
		await bar.getByRole('button', { name: '@standup · Standup' }).click();
		await expect(page.locator('.cm-content')).toContainText(/- \[ \] Done on \d{4}-\d{2}-\d{2}/);
		await expect(page.locator('.cm-content')).not.toContainText('@stan');
		// and the dates on their own
		await page.keyboard.type(' @dateti');
		await bar.getByRole('button', { name: '@datetime' }).click();
		await expect(page.locator('.cm-content')).toContainText(/\d{4}-\d{2}-\d{2} \d{2}:\d{2}/);
		await page.getByRole('button', { name: 'Done' }).click();
		await expect(page.getByRole('checkbox', { name: /Done on \d{4}-\d{2}-\d{2}/ })).toBeVisible();
	});
});
