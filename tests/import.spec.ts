import { expect, test, type Page } from '@playwright/test';
import { start, TODAY } from './helpers';

const NOTE = { name: 'Recipe.md', mimeType: 'text/markdown', buffer: Buffer.from('# Tiramisù\n\nMascarpone, eggs, coffee. #food\n') };

async function importNote(page: Page, space: string) {
	await page.goto('/profile');
	await page.getByLabel('Space for imported notes').selectOption({ label: space });
	const chooser = page.waitForEvent('filechooser');
	await page.getByRole('button', { name: 'Import notes…' }).click();
	await (await chooser).setFiles(NOTE);
	await expect(page.getByText('Imported 1 note')).toBeVisible();
}

for (const [where, viewport] of [['a computer', { width: 1440, height: 960 }], ['a phone', { width: 390, height: 844 }]] as const) {
	test(`notes are imported from Profile into the space chosen, on ${where}`, async ({ page }) => {
		await page.setViewportSize(viewport);
		await start(page);
		await importNote(page, 'Rotaract');
		await page.goto(`/notes?today=${TODAY}`);
		const note = page.locator('[data-note]').filter({ hasText: 'Mascarpone, eggs, coffee.' });
		await expect(note.getByRole('img', { name: 'Rotaract' })).toBeVisible();
		await note.click();
		await expect(page.getByRole('article', { name: 'Tiramisù' })).toBeVisible();
	});
}
