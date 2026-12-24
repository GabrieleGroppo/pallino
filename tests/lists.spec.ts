import { expect, test } from '@playwright/test';
import { start } from './helpers';

/* The rows of the notes, and the trash. */

for (const [where, viewport] of [['a computer', { width: 1440, height: 900 }], ['a phone', { width: 390, height: 844 }]] as const) {
	test(`the notes are rows, one under the other, on ${where}`, async ({ page }) => {
		await page.setViewportSize(viewport);
		await start(page);
		await page.goto('/notes');
		await expect(page.locator('[data-note]')).toHaveCount(7);
		const boxes = await page.locator('[data-note]').evaluateAll((all) => all.map((el) => el.getBoundingClientRect()).map(({ x, y, width, height }) => ({ x, y, width, height })));
		for (let i = 1; i < boxes.length; i++) {
			expect(boxes[i].x).toBe(boxes[0].x);
			expect(boxes[i].width).toBe(boxes[0].width);
			expect(boxes[i].y).toBeGreaterThanOrEqual(boxes[i - 1].y + boxes[i - 1].height);
		}
		expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true);
	});
}

test('the trash has what was deleted, and puts it back', async ({ page }) => {
	await start(page);
	await page.getByRole('option', { name: /Call the dentist/ }).click();
	await page.getByRole('complementary', { name: 'Task' }).getByRole('button', { name: 'Delete', exact: true }).click();
	await expect(page.locator('[data-task]').filter({ hasText: 'Call the dentist' })).toHaveCount(0);
	await page.goto('/profile');
	await page.getByRole('main').getByRole('link', { name: /trash/i }).click();
	await expect(page.getByRole('heading', { name: 'trash', level: 1 })).toBeVisible();
	const entry = page.getByRole('main').getByRole('listitem').filter({ hasText: 'Call the dentist' });
	await entry.getByRole('button', { name: /restore|put back/i }).click();
	await expect(entry).toHaveCount(0);
	await page.goto('/tasks?today=2026-11-04');
	await expect(page.locator('[data-task]').filter({ hasText: 'Call the dentist' })).toBeVisible();
});
