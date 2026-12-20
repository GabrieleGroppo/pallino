import { expect, test } from '@playwright/test';
import { start, TODAY } from './helpers';

const NOTE = { name: 'Recipe.md', mimeType: 'text/markdown', buffer: Buffer.from('# Tiramisù\n\nMascarpone, eggs, coffee. #food\n') };

test.describe('Import from Notes', () => {
	test('a note goes into the space shown', async ({ page }) => {
		await start(page);
		await page.goto(`/notes?today=${TODAY}`);
		await page.getByRole('navigation', { name: 'Main' }).getByRole('link', { name: /^Rotaract/ }).click();
		await expect(page.getByRole('heading', { name: 'Rotaract', level: 1 })).toBeVisible();
		await page.getByRole('button', { name: 'Notes menu' }).click();
		const chooser = page.waitForEvent('filechooser');
		await page.getByRole('menuitem', { name: 'Import' }).click();
		await (await chooser).setFiles(NOTE);
		await expect(page.getByText('Imported 1 note into Rotaract')).toBeVisible();
		// the space shows its folders: the note is in its Inbox
		await page.locator('[data-folder]').filter({ hasText: 'Inbox' }).click();
		await expect(page.locator('[data-note]').filter({ hasText: 'Mascarpone, eggs, coffee.' })).toBeVisible();
	});

	test('of all spaces together, into the one Add writes to; a phone has it too, and the archive doesn’t', async ({ page }) => {
		await start(page);
		await page.setViewportSize({ width: 390, height: 844 });
		await page.goto(`/notes?today=${TODAY}`);
		await page.getByRole('button', { name: 'More: import, show as list, templates, archive, pomodoro, trash' }).click();
		const chooser = page.waitForEvent('filechooser');
		await page.getByRole('menuitem', { name: 'Import' }).click();
		await (await chooser).setFiles(NOTE);
		await expect(page.getByText(/^Imported 1 note into /)).toBeVisible();
		await expect(page.locator('[data-note]').filter({ hasText: 'Mascarpone, eggs, coffee.' })).toBeVisible();
		await page.setViewportSize({ width: 1440, height: 960 });
		await page.goto('/notes?archived=1');
		await expect(page.getByRole('heading', { name: 'Archived notes', level: 1 })).toBeVisible();
		await page.getByRole('button', { name: 'Notes menu' }).click();
		await expect(page.getByRole('menuitem', { name: /Show as/ })).toBeVisible();
		await expect(page.getByRole('menuitem', { name: 'Import' })).toHaveCount(0);
	});
});
