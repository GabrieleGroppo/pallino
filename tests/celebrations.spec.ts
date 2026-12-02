import { expect, test } from '@playwright/test';
import { addTasks, start } from './helpers';

/* A task done, as on the phone since 0.18: confetti from the bottom corners; none with less motion. */

test.describe('Celebrations', () => {
	test('a task ticked throws confetti, which takes no click and goes; unticking it throws none', async ({ page }) => {
		await start(page, false);
		await addTasks(page, 'Water the plants today', 'Call the bank today');
		await page.getByRole('button', { name: /^Complete “Water the plants”/ }).first().click();
		const confetti = page.locator('canvas.confetti');
		await expect(confetti).toHaveCount(1);
		await expect(confetti).toHaveCSS('pointer-events', 'none');
		// the page under it goes on working
		await page.getByRole('button', { name: /^Complete “Call the bank”/ }).first().click();
		await expect(confetti).toHaveCount(2);
		await expect(confetti).toHaveCount(0, { timeout: 6_000 });
		await page.getByRole('button', { name: 'Undo' }).last().click();
		await expect(page.getByRole('button', { name: /^Complete “Call the bank”/ }).first()).toBeVisible();
		await expect(confetti).toHaveCount(0);
	});

	test('none with less motion asked of the computer', async ({ page }) => {
		await page.emulateMedia({ reducedMotion: 'reduce' });
		await start(page, false);
		await addTasks(page, 'Water the plants today');
		await page.getByRole('button', { name: /^Complete “Water the plants”/ }).first().click();
		await expect(page.getByText('Completed “Water the plants”')).toBeVisible();
		await expect(page.locator('canvas.confetti')).toHaveCount(0);
	});
});
