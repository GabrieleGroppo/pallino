import { expect, test } from '@playwright/test';
import { start } from './helpers';

test.use({ serviceWorkers: 'block' });

test('N during startup opens Add once the saved spaces are ready', async ({ page }) => {
	await start(page, false);
	// Hold SQLite on the next boot so the shortcut arrives before the spaces, even on a fast machine.
	let release!: () => void;
	const ready = new Promise<void>((resolve) => (release = resolve));
	const sqlite = /\.wasm(?:\?|$)/;
	await page.route(sqlite, async (route) => {
		await ready;
		await route.continue();
	});
	const add = page.getByRole('dialog', { name: 'Add', exact: true });
	try {
		const loading = page.waitForRequest(sqlite);
		await page.reload({ waitUntil: 'domcontentloaded' });
		await loading;
		await expect(page.locator('.loading[aria-busy="true"]')).toBeVisible();
		await page.keyboard.press('n');
		await expect(add).toBeHidden();
	} finally {
		release();
	}
	await expect(add.getByRole('button', { name: 'Space: Personal' })).toBeVisible();
	const field = add.getByRole('textbox', { name: 'Task' });
	await field.fill('Startup draft');
	await field.press('Enter');
	await expect(add.getByRole('status')).toContainText('Added to Personal');
	await add.getByRole('button', { name: 'Close', exact: true }).click();
	await expect(page.locator('[data-task]').filter({ hasText: 'Startup draft' })).toHaveCount(1);
});
