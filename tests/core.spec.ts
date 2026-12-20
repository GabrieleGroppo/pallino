import { expect, test, type Page } from '@playwright/test';
import { start, unlockNote } from './helpers';

async function openAdd(page: Page) {
	const add = page.getByRole('dialog', { name: 'Add', exact: true });
	await expect(async () => {
		if (!(await add.isVisible())) await page.keyboard.press('a');
		await expect(add).toBeVisible({ timeout: 1_000 });
	}).toPass({ timeout: 8_000 });
	const field = add.getByRole('textbox', { name: 'Task' });
	const chooser = page.getByRole('dialog', { name: 'Task core' });
	const button = add.getByRole('button', { name: /Core ·/ });
	await expect(button).toContainText('TypeScript');
	return { add, field, chooser, button };
}

test('Add loads only the chosen parser, compares without writing and saves once', async ({ page }, info) => {
	const errors: Error[] = [];
	page.on('pageerror', e => errors.push(e));
	const requests: string[] = [];
	page.on('request', r => { if (/\/(kotlinCore|CoreChooser)\..*\.js/.test(r.url())) requests.push(r.url()); });
	await start(page, false);
	await page.evaluate(async () => { await navigator.serviceWorker.ready; });
	const cached = await page.evaluate(async () => {
		const files = await Promise.all((await caches.keys()).map(async key => (await caches.open(key)).keys()));
		return files.flat().map(r => r.url).filter(url => /\/(kotlinCore|CoreChooser)\./.test(url));
	});
	expect(cached).toEqual([]);
	const { add, field, chooser, button } = await openAdd(page);
	const task = 'Pagare 31/12/2028';
	await field.fill(task);
	expect(requests).toEqual([]);
	await button.click();
	await expect(chooser).toBeVisible();
	expect(requests).toHaveLength(1);
	expect(requests[0]).toContain('/CoreChooser.');
	await chooser.getByRole('button', { name: 'Compare' }).click();
	await expect(chooser.getByRole('status')).toHaveText('Same result');
	await expect(chooser.getByText('2028-12-31')).toHaveCount(2);
	await chooser.screenshot({ path: info.outputPath('compare.png') });
	await chooser.getByRole('button', { name: 'Kotlin/JS' }).click();
	await expect(button).toContainText('Kotlin/JS');
	await expect(field).toHaveValue(task);
	await button.click();
	await chooser.getByRole('button', { name: 'TypeScript' }).click();
	await expect(button).toContainText('TypeScript');
	await expect(field).toHaveValue(task);
	await button.click();
	await chooser.getByRole('button', { name: 'Kotlin/JS' }).click();
	await expect(button).toContainText('Kotlin/JS');
	expect(requests.filter(url => url.includes('/kotlinCore.'))).toHaveLength(1);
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
	await openAdd(page);
	expect(errors).toEqual([]);
});

test('Add saves offline before the first Kotlin download', async ({ page, context, browserName }) => {
	test.skip(browserName !== 'chromium', 'Offline service worker emulation in Chromium');
	await start(page, false);
	await page.evaluate(async () => { await navigator.serviceWorker.ready; });
	await context.setOffline(true);
	await page.reload();
	await expect(page.locator('.scroller[data-ready="true"]')).toBeVisible();
	const { field, add } = await openAdd(page);
	await field.fill('Offline draft tomorrow #local');
	await field.press('Enter');
	await expect(add.getByRole('status')).toContainText('Added to');
	await page.reload();
	await expect(page.locator('[data-task]')).toHaveCount(1);
	await expect(page.locator('[data-task]')).toContainText('Offline draft');
});

test('a cached Kotlin module saves and undoes a task offline', async ({ page, context, browserName }) => {
	test.skip(browserName !== 'chromium', 'Offline service worker emulation in Chromium');
	await start(page, false);
	await page.evaluate(async () => { await navigator.serviceWorker.ready; });
	for (const offline of [false, true]) {
		await context.setOffline(offline);
		await page.reload();
		await expect(page.locator('.scroller[data-ready="true"]')).toBeVisible();
		const { add, button, chooser, field } = await openAdd(page);
		await button.click();
		await chooser.getByRole('button', { name: 'Kotlin/JS' }).click();
		await expect(button).toContainText('Kotlin/JS');
		await field.fill('Pagare domani');
		await expect(page.locator('.mk[data-mark="Day"]')).toHaveText('domani');
		if (offline) {
			await field.press('Enter');
			await expect(add.getByRole('status')).toContainText('Added to');
			await expect(page.locator('[data-task]')).toHaveCount(1);
			await add.getByRole('button', { name: 'Undo', exact: true }).filter({ hasText: 'Undo' }).click();
			await expect(page.locator('[data-task]')).toHaveCount(0);
			await page.reload();
			await expect(page.locator('.scroller[data-ready="true"]')).toBeVisible();
			await expect(page.locator('[data-task]')).toHaveCount(0);
		}
	}
});

test('Kotlin preserves the date seeded by the calendar', async ({ page }) => {
	await start(page, false);
	const { add, button, chooser } = await openAdd(page);
	await button.click();
	await chooser.getByRole('button', { name: 'Kotlin/JS' }).click();
	await add.getByRole('button', { name: 'Close' }).click();
	await page.getByRole('group', { name: 'Show tasks as' }).getByRole('button', { name: 'Calendar' }).click();
	const day = page.getByRole('gridcell', { name: 'Fri 13 Nov', exact: true });
	await day.click({ position: { x: 60, y: 70 } });
	await expect(button).toContainText('Kotlin/JS');
	const field = add.getByRole('textbox', { name: 'Task' });
	await expect(field).toHaveValue('13/11 ');
	await field.pressSequentially('Pay the bill');
	await field.press('Enter');
	await expect(add.getByRole('status')).toContainText('Added to');
	await add.getByRole('button', { name: 'Close' }).click();
	await expect(day.getByRole('button', { name: /^Pay the bill/ })).toBeVisible();
});

test('Kotlin adds one dated task to the open note', async ({ page }) => {
	await start(page);
	await page.goto('/notes');
	await page.locator('[data-note][aria-label="Thesis ideas"]').click();
	await unlockNote(page);
	await page.locator('.cm-content .cm-line').first().click();
	await page.getByRole('button', { name: 'More formatting' }).click();
	await page.getByRole('menuitemcheckbox', { name: /New task/ }).click();
	const { add, button, chooser, field } = await openAdd(page);
	await button.click();
	await chooser.getByRole('button', { name: 'Kotlin/JS' }).click();
	await expect(button).toContainText('Kotlin/JS');
	await field.fill('Read the survey domani');
	await field.press('Enter');
	await expect(add).toBeHidden();
	const block = page.locator('[data-task-block]', { hasText: 'Read the survey' });
	await expect(block).toHaveCount(1);
	await expect(block).toContainText('Tomorrow');
});

test.describe('unavailable module', () => {
	test.use({ serviceWorkers: 'block' });
	test('failed import keeps TypeScript and the draft', async ({ page }) => {
		await page.route('**/kotlinCore.*.js', route => route.abort());
		await start(page, false);
		const { button, chooser, field, add } = await openAdd(page);
		await field.fill('Keep this tomorrow');
		await button.click();
		await chooser.getByRole('button', { name: 'Kotlin/JS' }).click();
		await expect(chooser.getByRole('alert')).toBeVisible();
		await chooser.getByRole('button', { name: 'Close' }).click();
		await expect(field).toHaveValue('Keep this tomorrow');
		await expect(button).toContainText('TypeScript');
		await field.press('Enter');
		await expect(add.getByRole('status')).toContainText('Added to');
	});
});

test('the selector fits the task sheet and keeps the mobile draft', async ({ page }, info) => {
	await page.setViewportSize({ width: 390, height: 844 });
	await start(page, false);
	await page.getByRole('button', { name: 'Add', exact: true }).click();
	const add = page.getByRole('dialog', { name: 'Add', exact: true });
	const field = add.getByRole('textbox', { name: 'Task' });
	await field.fill('Chiamare Luca domani alle 17 !!! #docs');
	await add.getByRole('button', { name: /Core · TypeScript/ }).click();
	const chooser = page.getByRole('dialog', { name: 'Task core' });
	await chooser.getByRole('button', { name: 'Compare' }).click();
	await expect(chooser.getByRole('status')).toHaveText('Same result');
	await expect(chooser.getByRole('button', { name: 'Kotlin/JS' })).toBeInViewport();
	await page.screenshot({ path: info.outputPath('mobile-compare.png') });
	await chooser.getByRole('button', { name: 'Kotlin/JS' }).click();
	await expect(add.getByRole('button', { name: /Core · Kotlin/ })).toBeInViewport();
	await expect(field).toHaveValue('Chiamare Luca domani alle 17 !!! #docs');
	await page.screenshot({ path: info.outputPath('mobile-add.png') });
});

for (const engine of ['TypeScript', 'Kotlin/JS']) {
	test(`${engine} keeps the 31st through February, Undo, an edit and a reload`, async ({ page }) => {
		await start(page, false);
		const { add, button, chooser, field } = await openAdd(page);
		await field.fill('Routine 31/01/2027 every month');
		await button.click();
		await chooser.getByRole('button', { name: 'Compare' }).click();
		await expect(chooser.getByRole('status')).toHaveText('Same result');
		await expect(chooser.getByText('2027-02-28')).toHaveCount(2);
		await chooser.getByRole('button', { name: engine }).click();
		await expect(button).toContainText(engine);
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
		await expect(row).toContainText('Routine monthly');
		await complete.click();
		await expect(list).toContainText('31 Mar');
		await page.reload();
		await expect(list).toContainText('31 Mar');
		await expect(row).toHaveCount(1);
		await expect(row).toHaveAttribute('data-task', id!);
	});
}

test('Kotlin completes a mixed tree once, undoes it and restores it after reload, offline in Chromium', async ({ page, context, browserName }) => {
	await start(page, false);
	await page.evaluate(async () => { await navigator.serviceWorker.ready; });
	const { add, button, chooser, field } = await openAdd(page);
	await button.click();
	await chooser.getByRole('button', { name: 'Kotlin/JS' }).click();
	await expect(button).toContainText('Kotlin/JS');
	if (browserName === 'chromium') await context.setOffline(true);
	await field.fill('Checklist every day');
	await field.press('Enter');
	await expect(add.getByRole('status')).toContainText('Added to');
	await add.getByRole('button', { name: 'Close' }).click();
	const row = page.locator('[data-task]').filter({ has: page.getByRole('button', { name: 'Complete “Checklist”' }) });
	await row.click();
	const detail = page.getByRole('complementary', { name: 'Task details' });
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
	const complete = async () => {
		await row.getByRole('button', { name: 'Complete “Checklist”' }).click();
		await page.getByRole('button', { name: 'Complete all', exact: true }).click();
		await expect(detail).toContainText('Subtasks · 0/2');
		await expect(detail).toContainText('streak 1, best 1');
		await expect(meter).toContainText('Tomorrow');
		await expect(filter).toContainText('11 Nov');
	};
	await complete();
	await page.getByRole('status').locator('.toast').filter({ hasText: '“Checklist” moved' }).getByRole('button', { name: 'Undo' }).click();
	await expect(detail).toContainText('Subtasks · 1/2');
	await expect(meter).toContainText('Today');
	await expect(filter).toContainText('Today');
	await complete();
	await detail.getByRole('button', { name: 'Close (Esc)' }).click();
	await expect(detail).toBeHidden();
	await page.reload();
	await row.click();
	await expect(detail).toContainText('Subtasks · 0/2');
	await expect(detail).toContainText('streak 1, best 1');
	await expect(meter).toContainText('Tomorrow');
	await expect(filter).toContainText('11 Nov');
});

test('Compare shows explicit reminder times from the start, excluding the fixed deadline and automatic lead', async ({ page }) => {
	await start(page, false);
	const { add, field, chooser, button } = await openAdd(page);
	const text = 'Call tomorrow at 10am by tomorrow at 7pm ;1h ;tomorrow 9am';
	await field.fill(text);
	await button.click();
	await chooser.getByRole('button', { name: 'Compare' }).click();
	await expect(chooser.getByRole('status')).toHaveText('Same result');
	const row = chooser.getByRole('row').filter({ hasText: 'Explicit reminders at' });
	await expect(row.getByText('2026-11-05T09:00', { exact: true })).toHaveCount(2);
	await chooser.getByRole('button', { name: 'Kotlin/JS' }).click();
	await expect(field).toHaveValue(text);
	await expect(add.getByRole('button', { name: /Core · Kotlin/ })).toBeVisible();
	await expect(page.locator('[data-task]')).toHaveCount(0);
});
