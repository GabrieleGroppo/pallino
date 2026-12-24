import { expect, test, type Locator, type Page } from '@playwright/test';
import { noteRow, openSpace, start, TODAY } from './helpers';

/* On a phone: Tasks and Notes at the bottom, a + that adds, a button that searches. Everything is a tap: no gestures. */

const WIDTH = 390;
const HEIGHT = 844;
test.use({ viewport: { width: WIDTH, height: HEIGHT }, hasTouch: true });

const bottom = (page: Page) => page.getByRole('navigation', { name: 'Main' });
const row = (page: Page, title: string) => page.locator('[data-task]').filter({ has: page.locator('.title').getByText(title, { exact: true }) });

/** A finger on the middle of [on] that goes by [dx] and [dy], staying [held] ms before it goes. */
async function finger(page: Page, on: Locator, dx: number, dy: number, held = 0) {
	const box = (await on.boundingBox())!;
	const from = { x: box.x + box.width / 2, y: box.y + box.height / 2 };
	const cdp = await page.context().newCDPSession(page);
	await cdp.send('Input.dispatchTouchEvent', { type: 'touchStart', touchPoints: [from] });
	if (held) await page.waitForTimeout(held);
	for (let i = 1; i <= 8 && (dx || dy); i++) {
		await cdp.send('Input.dispatchTouchEvent', { type: 'touchMove', touchPoints: [{ x: from.x + (dx * i) / 8, y: from.y + (dy * i) / 8 }] });
		await page.waitForTimeout(16);
	}
	await cdp.send('Input.dispatchTouchEvent', { type: 'touchEnd', touchPoints: [] });
	await cdp.detach();
	await page.waitForTimeout(400);
}

test('Tasks and Notes are at the bottom, keeping the space and the project; there is no sidebar and no board', async ({ page }) => {
	await start(page);
	await expect(bottom(page).getByRole('link')).toHaveText(['Tasks', 'Notes']);
	const bar = (await bottom(page).boundingBox())!;
	expect(bar.y + bar.height).toBeLessThanOrEqual(HEIGHT + 0.5);
	expect(bar.y).toBeGreaterThan(HEIGHT - 110);
	await expect(page.getByRole('group', { name: 'View' })).toHaveCount(0);
	await page.getByRole('button', { name: 'Space: All spaces' }).click();
	await page.getByRole('menu', { name: 'Spaces' }).getByRole('menuitemradio', { name: 'Personal' }).click();
	await expect(page.getByRole('button', { name: 'Space: Personal' })).toBeVisible();
	await bottom(page).getByRole('link', { name: 'Notes' }).click();
	await expect(page.getByRole('button', { name: 'Space: Personal' })).toBeVisible();
	await page.getByRole('group', { name: 'Notes' }).getByRole('link', { name: '#Paperwork' }).click();
	await expect(noteRow(page, 'Passport renewal')).toBeVisible();
	await bottom(page).getByRole('link', { name: 'Tasks' }).click();
	await expect(page.getByRole('heading', { level: 1 })).toHaveText('#Paperwork');
});

test('+ is the only thing that adds: a task on its sheet, a note on its page', async ({ page }) => {
	await start(page);
	await page.getByRole('button', { name: 'New task' }).click();
	const sheet = page.getByRole('dialog', { name: 'New task' });
	const field = sheet.getByRole('textbox', { name: 'The new task' });
	await expect(field).toBeFocused();
	await field.fill('Buy bread today');
	await sheet.getByRole('button', { name: 'Add task' }).click();
	await expect(field).toHaveValue('');
	await sheet.getByRole('button', { name: 'Close' }).click();
	await expect(row(page, 'Buy bread')).toBeVisible();

	await bottom(page).getByRole('link', { name: 'Notes' }).click();
	await page.getByRole('button', { name: 'New note' }).click();
	await expect(page).toHaveURL(/\/note\//);
	await page.locator('.cm-content').click();
	await page.keyboard.type('Shopping list');
	await expect(page.getByRole('article', { name: 'Shopping list' })).toBeVisible();
	await page.getByRole('button', { name: 'Back to the notes' }).click();
	await expect(noteRow(page, 'Shopping list')).toBeVisible();
});

test('the search button only searches, and Back leaves it', async ({ page }) => {
	await start(page);
	await page.getByRole('button', { name: 'Search' }).click();
	const field = page.getByRole('dialog', { name: 'Search' }).getByRole('searchbox');
	await field.fill('passport');
	const search = page.getByRole('dialog', { name: 'Search' });
	await expect(search.getByRole('listitem').first()).toContainText(/passport/i);
	await expect(search.getByRole('button', { name: /^(Add|New)\b/ })).toHaveCount(0);
	await page.goBack();
	await expect(field).toHaveCount(0);
	await expect(page.locator('[data-task]').first()).toBeVisible();
	// words nothing answers aren't added
	await page.getByRole('button', { name: 'Search' }).click();
	await field.fill('quite unheard of');
	await field.press('Enter');
	await page.goBack();
	await expect(row(page, 'quite unheard of')).toHaveCount(0);
});

test('a task opens over the list with everything on it, and closes with its button or Back', async ({ page }) => {
	await start(page);
	await row(page, 'Submit Machine Learning assignment').click();
	const task = page.getByRole('dialog', { name: 'Task' });
	for (const name of ['When', 'Priority']) await expect(task.getByRole('group', { name })).toBeVisible();
	expect((await task.boundingBox())!.width).toBe(WIDTH);
	await task.getByRole('button', { name: 'Close' }).click();
	await expect(page).not.toHaveURL(/task=/);
	await expect(task).toBeHidden();
	await row(page, 'Submit Machine Learning assignment').click();
	await expect(task).toBeVisible();
	await page.goBack();
	await expect(task).toBeHidden();
	await expect(row(page, 'Submit Machine Learning assignment')).toBeVisible();
});

test('a note is the whole screen, and Back goes to its list', async ({ page }) => {
	await start(page);
	await bottom(page).getByRole('link', { name: 'Notes' }).click();
	await noteRow(page, 'Thesis ideas').click();
	const note = page.getByRole('article', { name: 'Thesis ideas' });
	await expect(note).toBeVisible();
	await expect(bottom(page)).toBeHidden();
	await expect(page.getByRole('button', { name: 'New note' })).toHaveCount(0);
	expect((await note.boundingBox())!.width).toBe(WIDTH);
	await page.goBack();
	await expect(bottom(page)).toBeVisible();
	await expect(noteRow(page, 'Thesis ideas')).toBeVisible();
});

test('the initials lead to everything else; no page is wider or taller than the screen', async ({ page }) => {
	await start(page);
	await page.getByRole('link', { name: /^You: / }).click();
	for (const name of [/^Spaces and people/, /^Profile and settings/, /^Connections/, /^About/]) await expect(page.getByRole('navigation', { name: 'Set up' }).getByRole('link', { name })).toBeVisible();
	for (const path of ['/tasks', '/notes', '/you', '/profile', '/spaces', '/connections', '/about', '/archive', '/templates', '/trash']) {
		await page.goto(`${path}?today=${TODAY}`);
		await expect(page.locator('h1'), path).toHaveCount(1);
		await expect(page.locator('h1')).toBeInViewport();
		const { width, height } = await page.evaluate(() => ({ width: document.documentElement.scrollWidth, height: document.documentElement.scrollHeight }));
		expect(width, path).toBeLessThanOrEqual(WIDTH);
		expect(height, path).toBeLessThanOrEqual(HEIGHT);
	}
});

test('the spaces are put in order with their arrows', async ({ page }) => {
	await start(page);
	await page.goto('/spaces');
	const names = page.getByRole('main').getByRole('listitem').locator('strong');
	await expect(names).toHaveText(['University', 'Personal', 'Rotaract']);
	await page.getByRole('button', { name: 'Move Personal up' }).click();
	await expect(names).toHaveText(['Personal', 'University', 'Rotaract']);
	await expect(page.getByRole('button', { name: 'Move Personal up' })).toBeDisabled();
	await page.reload();
	await expect(names).toHaveText(['Personal', 'University', 'Rotaract']);
	const card = await openSpace(page, 'Personal');
	await card.getByRole('radio', { name: 'Teal' }).click();
	await expect(card.getByRole('radio', { name: 'Teal' })).toBeChecked();
});

test.describe('No gestures', () => {
	test.skip(({ browserName }) => browserName !== 'chromium', 'Touch is given through the DevTools protocol');

	test('a finger across a row, a pull down or a long press do nothing', async ({ page }) => {
		await start(page);
		const tasks = await page.locator('[data-task] .title').allInnerTexts();
		const url = page.url();
		const same = async () => {
			expect(page.url()).toBe(url);
			expect(await page.locator('[data-task] .title').allInnerTexts()).toEqual(tasks);
			await expect(page.locator('dialog[open], [role="menu"]')).toHaveCount(0);
		};
		const first = page.locator('[data-task]').first();
		await finger(page, first, 160, 0);
		await same();
		await finger(page, first, -160, 0);
		await same();
		await finger(page, page.locator('h1'), 0, 260);
		await same();
		await finger(page, first, 0, 0, 900);
		await expect(page.locator('[role="menu"]')).toHaveCount(0);
		await expect(row(page, tasks[0].trim())).toHaveCount(1);
	});

	test('nor on a note, nor from one section to the other', async ({ page }) => {
		await start(page);
		await bottom(page).getByRole('link', { name: 'Notes' }).click();
		await expect(page.locator('[data-note]')).toHaveCount(7);
		const url = page.url();
		await finger(page, page.locator('[data-note]').first(), -200, 0);
		await finger(page, page.locator('[data-note]').first(), 200, 0);
		await finger(page, page.locator('h1'), 0, 260);
		expect(page.url()).toBe(url);
		await expect(page.locator('[data-note]')).toHaveCount(7);
		await expect(page.locator('dialog[open], [role="menu"]')).toHaveCount(0);
	});
});
