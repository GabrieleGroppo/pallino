import { expect, test, type Page } from '@playwright/test';
import { start, TODAY } from './helpers';

/** Half past ten of the design's day, with a task going on, one to come and one that overlaps it. */
async function open(page: Page) {
	await page.clock.install({ time: new Date(`${TODAY}T10:30:00`) });
	await start(page, false);
	for (const text of ['Thesis today at 10am ~1h30 !!!', 'Lunch today at 1pm ~1h', 'Call Luca today at 1:30pm ~15m', 'Water the plants today', 'Exam tomorrow at 9am ~2h']) {
		const field = page.getByPlaceholder(/Add a task/);
		await field.fill(text);
		await field.press('Enter');
	}
	await expect(page.locator('[data-task]')).toHaveCount(5);
	await page.getByRole('navigation', { name: 'Main' }).getByRole('link', { name: 'Timeline' }).click();
	await expect(page.locator('[data-ready="true"]')).toBeVisible();
}

test.describe('Timeline', () => {
	test('the day from the top down: what goes on, the free time, what overlaps', async ({ page }) => {
		await open(page);
		await expect(page.getByRole('heading', { name: 'Today', level: 1 })).toBeVisible();
		await expect(page.getByText('Wed 4 Nov · 4 to do · 2 h 45 min planned')).toBeVisible();
		await expect(page.getByRole('region', { name: 'Anytime' }).getByRole('listitem')).toHaveText([/Water the plants/]);
		const line = page.getByRole('region', { name: 'Timeline', exact: true }).getByRole('listitem');
		await expect(line).toHaveText([/Thesis.*10:00 – 11:30 AM.*Now · 1 h left/s, /1 h 30 min free/, /Lunch.*1:00 – 2:00 PM/s, /Call Luca.*Overlaps/s]);
		// the thesis is over, and lunch to come: the line of now is between them
		await page.clock.runFor('01:31:00');
		await expect(line).toHaveText([/Thesis/, /12:0\d/, /free/, /Lunch/, /Call Luca/]);
	});

	test('a task is ticked with Undo, and stays in its place; another day has its own', async ({ page }) => {
		await open(page);
		const line = page.getByRole('region', { name: 'Timeline', exact: true });
		await line.getByRole('button', { name: 'Complete “Lunch”' }).click();
		await expect(line.getByRole('button', { name: 'Reopen “Lunch”' })).toBeVisible();
		await expect(page.getByText('3 to do, 1 done')).toBeVisible();
		await page.getByRole('button', { name: 'Undo' }).last().click();
		await expect(line.getByRole('button', { name: 'Complete “Lunch”' })).toBeVisible();

		await page.getByRole('button', { name: /^Thu 5 Nov, 1 to do/ }).click();
		await expect(page.getByRole('heading', { name: 'Tomorrow', level: 1 })).toBeVisible();
		await expect(line.getByRole('listitem')).toHaveText([/Exam/]);
		await page.getByRole('button', { name: /^Fri 6 Nov, 0 to do/ }).click();
		await expect(page.getByText('Nothing to do on this day.')).toBeVisible();
	});

	test('a task opens in Tasks, and a phone has the page too', async ({ page }) => {
		await open(page);
		await page.getByRole('link', { name: /^Thesis/ }).click();
		await expect(page).toHaveURL(/\/tasks\?.*task=/);
		await page.setViewportSize({ width: 390, height: 844 });
		await page.goto(`/tasks?today=${TODAY}`);
		await page.getByRole('button', { name: 'More: timeline, pomodoro, trash' }).click();
		await page.getByRole('menuitem', { name: 'Timeline' }).click();
		await expect(page.getByRole('heading', { name: 'Today', level: 1 })).toBeVisible();
		// nothing wider than the screen
		expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(390);
	});
});
