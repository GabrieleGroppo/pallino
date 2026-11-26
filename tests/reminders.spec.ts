import { expect, test } from '@playwright/test';
import { addTasks, start, TODAY } from './helpers';

test.describe('Reminders on this computer', () => {
	test('go off for your tasks only: one assigned to someone else is theirs to be reminded of', async ({ page }) => {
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
