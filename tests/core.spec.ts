import { expect, test, type Page } from '@playwright/test';
import { CALENDAR_ENABLED } from '../src/lib/ui/navigation';
import { showTasksAs, start, unlockNote } from './helpers';

/* Add, repeats and reminders computed by the shared Kotlin/JS core, the only one: loaded with the database, cached. */

async function openAdd(page: Page) {
	const add = page.getByRole('dialog', { name: 'Add', exact: true });
	await expect(async () => {
		if (!(await add.isVisible())) await page.keyboard.press('a');
		await expect(add).toBeVisible({ timeout: 1_000 });
	}).toPass({ timeout: 8_000 });
	const field = add.getByRole('textbox', { name: 'Task' });
	return { add, field };
}

test('the core loads once with the app, is cached, and Add reads and saves with it', async ({ page }, info) => {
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
	const { add, field } = await openAdd(page);
	await expect(add.getByRole('button', { name: /Core ·/ })).toHaveCount(0);
	await field.fill('Call the notary tomorrow at 5pm !!! #docs');
	await expect(add.locator('.mk[data-mark="Day"]')).toHaveText('tomorrow');
	await expect(add.locator('.mk[data-mark="Tag"]')).toHaveText('#docs');
	await add.screenshot({ path: info.outputPath('add.png') });
	await field.press('Enter');
	await expect(field).toHaveValue('');
	await add.getByRole('button', { name: 'Close' }).click();
	await expect(page.locator('[data-task]')).toHaveCount(1);
	await page.reload();
	await expect(page.locator('[data-task]')).toHaveCount(1);
	await expect(page.locator('[data-task]')).toContainText('5:00 PM');
	await expect(page.locator('[data-task]')).toContainText('#docs');
	expect(errors).toEqual([]);
});

test('Add saves and undoes a task offline, with the cached core', async ({ page, context, browserName }) => {
	test.skip(browserName !== 'chromium', 'Offline service worker emulation in Chromium');
	await start(page, false);
	await page.evaluate(async () => { await navigator.serviceWorker.ready; });
	await context.setOffline(true);
	await page.reload();
	await expect(page.locator('.scroller[data-ready="true"]')).toBeVisible();
	const { add, field } = await openAdd(page);
	await field.fill('Pagare domani');
	await expect(page.locator('.mk[data-mark="Day"]')).toHaveText('domani');
	await field.press('Enter');
	await expect(add.getByRole('status')).toContainText('Added to');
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

test('keeps the date seeded by the calendar', async ({ page }) => {
	test.skip(!CALENDAR_ENABLED, 'Calendar temporarily disabled');
	await start(page, false);
	await showTasksAs(page, 'Calendar');
	const day = page.getByRole('gridcell', { name: 'Fri 13 Nov', exact: true });
	await day.click({ position: { x: 60, y: 70 } });
	const add = page.getByRole('dialog', { name: 'Add', exact: true });
	const field = add.getByRole('textbox', { name: 'Task' });
	await expect(field).toHaveValue('13/11 ');
	await field.pressSequentially('Pay the bill');
	await field.press('Enter');
	await expect(add.getByRole('status')).toContainText('Added to');
	await add.getByRole('button', { name: 'Close' }).click();
	await expect(day.getByRole('button', { name: /^Pay the bill/ })).toBeVisible();
});

test('adds one dated task to the open note', async ({ page }) => {
	await start(page);
	await page.goto('/notes');
	await page.locator('[data-note][aria-label="Thesis ideas"]').click();
	await unlockNote(page);
	await page.locator('.cm-content .cm-line').first().click();
	await page.getByRole('button', { name: 'More formatting' }).click();
	await page.getByRole('menuitemcheckbox', { name: /New task/ }).click();
	const { add, field } = await openAdd(page);
	await field.fill('Read the survey domani');
	await field.press('Enter');
	await expect(add).toBeHidden();
	const block = page.locator('[data-task-block]', { hasText: 'Read the survey' });
	await expect(block).toHaveCount(1);
	await expect(block).toContainText('Tomorrow');
});

test('keeps the 31st through February, Undo, an edit and a reload', async ({ page }) => {
	await start(page, false);
	const { add, field } = await openAdd(page);
	await field.fill('Routine 31/01/2027 every month');
	await field.press('Enter');
	await expect(add.getByRole('status')).toContainText('Added to');
	await add.getByRole('button', { name: 'Close' }).click();
	const row = page.locator('[data-task]');
	const list = page.getByRole('listbox', { name: 'Tasks' });
	await expect(list).toContainText('31 Jan');
	const id = await row.getAttribute('data-task');
	const complete = row.getByRole('button', { name: /Complete “Routine/ });
	await complete.click();
	await expect(list).toContainText('28 Feb');
	await page.getByRole('button', { name: 'Undo', exact: true }).click();
	await expect(list).toContainText('31 Jan');
	await complete.click();
	await expect(list).toContainText('28 Feb');
	await row.click();
	await page.getByRole('button', { name: 'Edit task' }).click();
	const editor = page.getByRole('dialog', { name: 'Edit task' });
	await editor.getByLabel('Title').fill('Routine monthly');
	await editor.getByRole('button', { name: 'Save' }).click();
	await page.keyboard.press('Escape');
	await expect(row).toContainText('Routine monthly');
	await complete.click();
	await expect(list).toContainText('31 Mar');
	await page.reload();
	await expect(list).toContainText('31 Mar');
	await expect(row).toHaveCount(1);
	await expect(row).toHaveAttribute('data-task', id!);
});

test('completes a mixed tree once, undoes it and restores it after reload, offline in Chromium', async ({ page, context, browserName }) => {
	await start(page, false);
	await page.evaluate(async () => { await navigator.serviceWorker.ready; });
	const { add, field } = await openAdd(page);
	if (browserName === 'chromium') await context.setOffline(true);
	await field.fill('Checklist every day');
	await field.press('Enter');
	await expect(add.getByRole('status')).toContainText('Added to');
	await add.getByRole('button', { name: 'Close' }).click();
	const row = page.locator('[data-task]').filter({ has: page.getByRole('button', { name: 'Complete “Checklist”' }) });
	await row.click();
	const detail = page.getByRole('dialog', { name: 'Checklist' });
	const sub = detail.getByRole('textbox', { name: 'Add a subtask' });
	for (const text of ['Check meter today', 'Check filter every week']) {
		await sub.fill(text);
		await sub.press('Enter');
	}
	await expect(detail).toContainText('Subtasks · 0/2');
	const meter = detail.locator('.sub').filter({ hasText: 'Check meter' });
	const filter = detail.locator('.sub').filter({ hasText: 'Check filter' });
	await meter.getByRole('button', { name: 'Complete “Check meter”' }).click();
	await expect(detail).toContainText('Subtasks · 1/2');
	await detail.getByRole('button', { name: 'Close (Esc)' }).click();
	await expect(detail).toBeHidden();
	const complete = async () => {
		await row.getByRole('button', { name: 'Complete “Checklist”' }).click();
		await page.getByRole('button', { name: 'Complete all', exact: true }).click();
	};
	await complete();
	await page.getByRole('status').locator('.toast').filter({ hasText: '“Checklist” moved' }).getByRole('button', { name: 'Undo' }).click();
	await row.click();
	await expect(detail).toContainText('Subtasks · 1/2');
	await expect(meter).toContainText('Today');
	await expect(filter).toContainText('Today');
	await detail.getByRole('button', { name: 'Close (Esc)' }).click();
	await complete();
	await row.click();
	await expect(detail).toContainText('Subtasks · 0/2');
	await expect(detail).toContainText('streak 1, best 1');
	await expect(meter).toContainText('Tomorrow');
	await expect(filter).toContainText('11 Nov');
	await detail.getByRole('button', { name: 'Close (Esc)' }).click();
	await expect(detail).toBeHidden();
	await page.reload();
	await row.click();
	await expect(detail).toContainText('Subtasks · 0/2');
	await expect(detail).toContainText('streak 1, best 1');
	await expect(meter).toContainText('Tomorrow');
	await expect(filter).toContainText('11 Nov');
});
