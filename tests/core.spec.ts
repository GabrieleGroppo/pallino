import { expect, test } from '@playwright/test';
import { addTasks, openAdd, start } from './helpers';

/* Add, repeats and reminders computed by the shared Kotlin/JS core, the only one: loaded with the database, cached. */

test('the core loads once with the app, is cached, and Add reads and saves with it', async ({ page }) => {
	const errors: Error[] = [];
	page.on('pageerror', e => errors.push(e));
	const requests: string[] = [];
	page.on('request', r => { if (/\/kotlinCore\..*\.js/.test(r.url())) requests.push(r.url()); });
	await start(page, false);
	await page.evaluate(async () => { await navigator.serviceWorker.ready; });
	expect(requests).toHaveLength(1);
	const cached = await page.evaluate(async () => {
		const files = await Promise.all((await caches.keys()).map(async key => (await caches.open(key)).keys()));
		return files.flat().map(r => r.url).filter(url => /\/kotlinCore\./.test(url));
	});
	expect(cached).toHaveLength(1);
	const add = await openAdd(page);
	const field = add.getByRole('textbox', { name: 'Task' });
	await field.fill('Call the notary tomorrow at 5pm !!! #Docs');
	await expect(add.locator('.mk[data-mark="Day"]')).toHaveText('tomorrow');
	await expect(add.getByRole('button', { name: /^Project: / })).toHaveAccessibleName(/Docs/);
	await field.press('Enter');
	await expect(field).toHaveValue('');
	await add.getByRole('button', { name: 'Close', exact: true }).click();
	await expect(page.locator('[data-task]')).toHaveCount(1);
	await page.reload();
	await expect(page.locator('[data-task]')).toHaveCount(1);
	await expect(page.locator('[data-task]')).toContainText('5:00 PM');
	await expect(page.locator('[data-task]')).toContainText('#Docs');
	expect(errors).toEqual([]);
});

test('Add saves and undoes a task offline, with the cached core', async ({ page, context, browserName }) => {
	test.skip(browserName !== 'chromium', 'Offline service worker emulation in Chromium');
	await start(page, false);
	await page.evaluate(async () => { await navigator.serviceWorker.ready; });
	await context.setOffline(true);
	await page.reload();
	await expect(page.locator('.scroller[data-ready="true"]')).toBeVisible();
	const add = await openAdd(page);
	const field = add.getByRole('textbox', { name: 'Task' });
	await field.fill('Pagare domani');
	await expect(page.locator('.mk[data-mark="Day"]')).toHaveText('domani');
	await field.press('Enter');
	await expect(add.getByRole('status')).toContainText('Added');
	await expect(page.locator('[data-task]')).toHaveCount(1);
	await add.getByRole('button', { name: 'Undo', exact: true }).filter({ hasText: 'Undo' }).click();
	await expect(page.locator('[data-task]')).toHaveCount(0);
	await page.reload();
	await expect(page.locator('.scroller[data-ready="true"]')).toBeVisible();
	await expect(page.locator('[data-task]')).toHaveCount(0);
});

test.describe('core not reachable', () => {
	test.use({ serviceWorkers: 'block' });
	test('says so instead of showing screens that cannot compute', async ({ page }) => {
		await page.route('**/kotlinCore.*.js', route => route.abort());
		await page.goto('/tasks');
		await expect(page.getByRole('alert')).toContainText('task engine did not load');
	});
});

test('keeps the 31st through February, Undo, an edit and a reload', async ({ page }) => {
	await start(page, false);
	await addTasks(page, 'Routine 31/01/2027 every month');
	const row = page.locator('[data-task]');
	const list = page.getByRole('listbox', { name: 'Tasks' });
	const side = page.getByRole('complementary', { name: 'Task' });
	const line = side.getByRole('textbox', { name: 'The task, in one line' });
	const id = await row.getAttribute('data-task');
	await row.click();
	await expect(line).toHaveValue(/31\/0?1|31 jan/i);
	const complete = row.getByRole('button', { name: /Complete “Routine/ });
	await complete.click();
	await expect(line).toHaveValue(/28\/0?2|28 feb/i);
	await page.locator('.toast').filter({ hasText: '“Routine” moved' }).getByRole('button', { name: 'Undo' }).click();
	await expect(line).toHaveValue(/31\/0?1|31 jan/i);
	await complete.click();
	await expect(line).toHaveValue(/28\/0?2|28 feb/i);
	await line.fill((await line.inputValue()).replace('Routine', 'Routine check'));
	await line.press('Enter');
	await expect(list).toContainText('Routine check');
	await complete.click();
	await expect(line).toHaveValue(/31\/0?3|31 mar/i);
	await page.reload();
	await expect(line).toHaveValue(/31\/0?3|31 mar/i);
	await expect(row).toHaveCount(1);
	await expect(row).toHaveAttribute('data-task', id!);
});

test('completes a mixed tree once, undoes it and restores it after reload, offline in Chromium', async ({ page, context, browserName }) => {
	await start(page, false);
	await page.evaluate(async () => { await navigator.serviceWorker.ready; });
	const add = await openAdd(page);
	if (browserName === 'chromium') await context.setOffline(true);
	await add.getByRole('textbox', { name: 'Task' }).fill('Checklist every day');
	await add.getByRole('textbox', { name: 'Task' }).press('Enter');
	await expect(add.getByRole('status')).toContainText('Added');
	await add.getByRole('button', { name: 'Close', exact: true }).click();
	const row = page.locator('[data-task]').filter({ has: page.getByRole('button', { name: 'Complete “Checklist”' }) });
	await row.click();
	const side = page.getByRole('complementary', { name: 'Task' });
	await side.getByRole('button', { name: 'Details' }).click();
	const sub = side.getByRole('textbox', { name: 'Add a subtask' });
	for (const text of ['Check meter today', 'Check filter every week']) {
		await sub.fill(text);
		await sub.press('Enter');
		await expect(side.getByRole('group', { name: 'Subtasks' })).toContainText(text.split(' ').slice(0, 2).join(' '));
	}
	await expect(row).toContainText('0/2');
	await side.getByRole('button', { name: 'Complete “Check meter”' }).click();
	await expect(row).toContainText('1/2');
	const complete = async () => {
		await row.getByRole('button', { name: 'Complete “Checklist”' }).click();
		await page.getByRole('dialog').getByRole('button', { name: 'Complete all', exact: true }).click();
	};
	await complete();
	// a new day of the habit: its subtasks are to do again
	await expect(row).toContainText('0/2');
	await expect(side).toContainText('Done 1 time, 1 in a row now, 1 at best');
	await page.getByRole('status').locator('.toast').filter({ hasText: '“Checklist” moved' }).getByRole('button', { name: 'Undo' }).click();
	await expect(row).toContainText('1/2');
	await complete();
	await expect(row).toContainText('0/2');
	await page.reload();
	await expect(row).toContainText('0/2');
	await side.getByRole('button', { name: 'Details' }).click();
	await expect(side).toContainText('Done 1 time, 1 in a row now, 1 at best');
});
