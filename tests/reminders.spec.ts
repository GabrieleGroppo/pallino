import { expect, test, type Page } from '@playwright/test';
import { addTasks, start, TODAY } from './helpers';

async function mockNotifications(page: Page) {
	// the browser's notifications, as they would be shown, with the permission given
	await page.addInitScript(() => {
		const shown: { title: string; body: string }[] = [];
		(window as unknown as { shown: typeof shown }).shown = shown;
		class FakeNotification {
			static permission = 'granted';
			static requestPermission = async () => 'granted';
			constructor(title: string, options: { body?: string } = {}) {
				shown.push({ title, body: options.body ?? '' });
			}
			close() {}
		}
		(window as unknown as { Notification: unknown }).Notification = FakeNotification;
	});
}

test.describe('Reminders on this computer', () => {
	test('go off for your tasks only: one assigned to someone else is theirs to be reminded of', async ({ page }) => {
		await mockNotifications(page);
		await page.clock.install({ time: new Date(`${TODAY}T16:00:00`) });
		await start(page);
		await addTasks(page, 'Call the notary today at 4:10pm', 'Book the hall today at 4:10pm @luca', 'Water the plants today at 4:10pm @me');

		await page.goto(`/profile?today=${TODAY}`);
		await page.getByLabel(/Show reminders on this computer/).check();
		await page.getByLabel('For a task with a time').selectOption({ label: 'At its time' });
		await page.clock.runFor('00:11:00');

		const titles = () => page.evaluate(() => (window as unknown as { shown: { title: string }[] }).shown.map((n) => n.title));
		await expect.poll(titles).toContain('Call the notary');
		await expect.poll(titles).toContain('Water the plants');
		expect(await titles()).not.toContain('Book the hall');
	});
});

test.describe('Local reminders through the clock change', () => {
	test.use({ timezoneId: 'Europe/Rome' });

	async function prepare(page: Page, date: string, instant: string, engine: string) {
		await mockNotifications(page);
		await page.clock.install({ time: new Date(instant) });
		await start(page, false);
		await page.goto('/profile?today=' + date);
		await page.getByLabel(/Show reminders on this computer/).check();
		await page.getByLabel('For a task with a time').selectOption({ label: 'At its time' });
		await page.goto('/tasks?today=' + date);
		await expect(page.locator('.scroller[data-ready="true"]')).toBeVisible();
		await page.keyboard.press('a');
		const add = page.getByRole('dialog', { name: 'Add', exact: true });
		const button = add.getByRole('button', { name: /Core ·/ });
		if (engine === 'Kotlin/JS') {
			await button.click();
			await page.getByRole('dialog', { name: 'Task core' }).getByRole('button', { name: engine }).click();
		}
		await expect(button).toContainText(engine);
		await add.getByRole('button', { name: 'Close' }).click();
	}

	const titles = (page: Page) => page.evaluate(() => (window as unknown as { shown: { title: string }[] }).shown.map(n => n.title));

	for (const engine of ['TypeScript', 'Kotlin/JS']) {
		test(engine + ' delivers 03:05 before the skipped 02:30, merging collisions and retaining the deadline', async ({ page }) => {
			await prepare(page, '2026-03-29', '2026-03-29T00:56:00Z', engine);
			await addTasks(page, 'Late today at 3:30am by today at 7pm ;1h ;today 3:30am',
				'Early today at 3:05am by today at 3:04am', 'Delegated today at 3:05am @luca ;0m');
			const row = page.locator('[data-task]').filter({ hasText: 'Early' });
			await expect(row).toContainText('3:04 AM');
			await expect(row.locator('.late')).toHaveCount(0);
			await page.clock.fastForward('00:10:00');
			await expect.poll(() => titles(page)).toEqual(['Early']);
			await expect(row.locator('.late')).toContainText('3:04 AM');
			await page.clock.fastForward('00:25:00');
			await expect.poll(() => titles(page)).toEqual(['Early', 'Late']);
			await page.clock.fastForward('00:01:00');
			expect(await titles(page)).toEqual(['Early', 'Late']);
			await page.reload();
			await expect(page.locator('[data-task]')).toHaveCount(3);
			await page.clock.fastForward('00:01:00');
			expect(await titles(page)).toEqual([]);
		});

		test(engine + ' delivers the first 02:30 once across the repeated hour', async ({ page }) => {
			await prepare(page, '2026-10-25', '2026-10-25T00:24:00Z', engine);
			await addTasks(page, 'Once today at 2:30am ;0m');
			await page.clock.fastForward('00:07:00');
			await expect.poll(() => titles(page)).toEqual(['Once']);
			await page.clock.fastForward('00:55:00');
			await page.clock.fastForward('00:05:00');
			expect(await titles(page)).toEqual(['Once']);
		});
	}
});
