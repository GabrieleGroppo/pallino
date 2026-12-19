import { expect, test } from '@playwright/test';
import { start } from './helpers';

test.describe('Notes as a list', () => {
	test('one note per row, kept after a reload; the grid again', async ({ page }) => {
		await start(page);
		await page.goto('/notes');
		await expect(page.getByRole('group', { name: 'Show notes as' })).toHaveCount(0);
		await expect(page.locator('a.card[data-note]').first()).toBeVisible();
		await page.getByRole('button', { name: 'Notes menu' }).click();
		await page.getByRole('menuitem', { name: 'Show as list' }).click();
		const rows = page.locator('a.row[data-note]');
		await expect(rows.first()).toBeVisible();
		await expect(page.locator('a.card[data-note]')).toHaveCount(0);
		// a note has no title over its text: its row leads with its first line, in bold, and is called by its name
		const thesis = page.locator('a.row[data-note][aria-label="Thesis ideas"]');
		await expect(thesis.locator('.title')).toHaveText('Federated learning on edge devices');
		await expect(thesis).toContainText('Privacy budget');
		// every row is across the page, one under the other
		const [a, b] = [(await rows.nth(0).boundingBox())!, (await rows.nth(1).boundingBox())!];
		expect(b.y).toBeGreaterThan(a.y + a.height - 1);
		expect(a.x).toBe(b.x);
		await page.reload();
		await expect(rows.first()).toBeVisible();
		// the archive follows the same choice
		await page.goto('/notes?archived=1');
		await expect(page.locator('a.card[data-note]')).toHaveCount(0);
		await page.goto('/notes');
		await thesis.click();
		await expect(page.getByRole('article', { name: 'Thesis ideas' })).toBeVisible();
		await page.keyboard.press('Escape');
		await page.getByRole('button', { name: 'Notes menu' }).click();
		await page.getByRole('menuitem', { name: 'Show as grid' }).click();
		await expect(page.locator('a.card[data-note]').first()).toBeVisible();
	});

	test('on a phone, ⋯ has Show as list', async ({ page }) => {
		await page.setViewportSize({ width: 390, height: 844 });
		await start(page);
		await page.goto('/notes');
		await page.getByRole('button', { name: /^More/ }).click();
		await page.getByRole('menuitem', { name: 'Show as list' }).click();
		await expect(page.locator('a.row[data-note]').first()).toBeVisible();
		await page.getByRole('button', { name: /^More/ }).click();
		await expect(page.getByRole('menuitem', { name: 'Show as grid' })).toBeVisible();
	});
});
