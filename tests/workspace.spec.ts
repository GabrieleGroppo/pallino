import { expect, test, type Page } from '@playwright/test';
import { noteRow, showTasksAs, start, TODAY } from './helpers';

/* The frame on a computer: the sidebar, the path over the page, and the place kept from one section to the other. */

const sidebar = (page: Page) => page.getByRole('navigation', { name: 'Main' });
const path = (page: Page) => page.getByRole('navigation', { name: 'Where you are' });
const title = (page: Page) => page.getByRole('heading', { level: 1 });

test('Tasks and Notes are the only sections, and the space and the project stay from one to the other', async ({ page }) => {
	await start(page);
	const side = sidebar(page);
	await expect(side.getByRole('link', { name: /^(Tasks|Notes|Home|Focus|Timeline)$/ })).toHaveText(['Tasks', 'Notes']);
	await side.getByRole('link', { name: /^Personal/ }).click();
	await side.getByRole('link', { name: /^#Paperwork/ }).click();
	await expect(title(page)).toHaveText('#Paperwork');
	await side.getByRole('link', { name: 'Notes', exact: true }).click();
	await expect(title(page)).toHaveText('#Paperwork');
	await expect(noteRow(page, 'Passport renewal')).toBeVisible();
	await expect(side.getByRole('link', { name: /^#Paperwork/ })).toHaveAttribute('aria-current', /page|true/);
	// a note, and back
	await noteRow(page, 'Passport renewal').click();
	await expect(page.getByRole('article', { name: 'Passport renewal' })).toBeVisible();
	await side.getByRole('link', { name: 'Tasks', exact: true }).click();
	await expect(title(page)).toHaveText('#Paperwork');
	await side.getByRole('link', { name: /^All spaces/ }).click();
	await expect(title(page)).toHaveText('tasks');
});

test('the path is links: each step leads where it says', async ({ page }) => {
	await start(page);
	await sidebar(page).getByRole('link', { name: /^University/ }).click();
	await sidebar(page).getByRole('link', { name: /^#Exams/ }).click();
	await expect(path(page).getByRole('listitem')).toHaveText([/~/, /tasks/, /University/, /#Exams/]);
	await path(page).getByRole('link', { name: 'University' }).click();
	await expect(title(page)).toHaveText('University');
	await path(page).getByRole('link', { name: 'tasks', exact: true }).click();
	await expect(title(page)).toHaveText('tasks');
	await page.goto('/archive');
	await path(page).getByRole('link', { name: 'All tasks' }).click();
	await expect(page).toHaveURL(/\/tasks/);
});

test('the sidebar folds to its icons, and stays so', async ({ page }) => {
	await start(page);
	const width = async () => (await sidebar(page).boundingBox())!.width;
	const open = await width();
	await page.getByRole('button', { name: 'Fold the sidebar' }).click();
	await expect.poll(width).toBeLessThan(open / 2);
	await page.reload();
	await expect(page.locator('[data-task]').first()).toBeVisible();
	expect(await width()).toBeLessThan(open / 2);
	// folded, a space is still one click away, and B opens it again
	await sidebar(page).getByRole('link', { name: /^Personal/ }).click();
	await expect(title(page)).toHaveText('Personal');
	await page.keyboard.press('b');
	await expect.poll(width).toBe(open);
});

test('the pages of before lead to the tasks', async ({ page }) => {
	await start(page);
	for (const old of ['/', '/home', '/timeline', '/pomodoro']) {
		await page.goto(old);
		await expect(page, old).toHaveURL(/\/tasks/);
		await expect(title(page)).toHaveText('tasks');
	}
	// the views that are no longer there are the list
	for (const view of ['calendar', 'timeline']) {
		await page.goto(`/tasks?today=${TODAY}&view=${view}`);
		await expect(page.locator('.scroller[data-ready="true"] [data-task]').first()).toBeVisible();
	}
});

test('the keys lead everywhere, not while one writes', async ({ page }) => {
	await start(page);
	const go = async (keys: string[], to: RegExp) => {
		for (const k of keys) await page.keyboard.press(k);
		await expect(page).toHaveURL(to);
	};
	await go(['g', 'n'], /\/notes/);
	await go(['g', 'p'], /\/profile/);
	await go(['s'], /\/spaces/);
	await go(['g', 't'], /\/tasks/);
	await page.keyboard.press('?');
	await expect(page.getByRole('dialog', { name: /shortcuts/i })).toBeVisible();
	await page.keyboard.press('Escape');
	await page.keyboard.press('/');
	const search = page.getByRole('dialog', { name: 'Search' }).getByRole('searchbox');
	await expect(search).toBeFocused();
	await page.keyboard.type('sgn');
	await expect(search).toHaveValue('sgn');
	await expect(page).toHaveURL(/\/tasks/);
});

test('the task open stays beside the list, and beside the board', async ({ page }) => {
	await start(page);
	const side = page.getByRole('complementary', { name: 'Task' });
	await page.locator('[data-task]').filter({ hasText: 'Call the dentist' }).click();
	await expect(side).toBeVisible();
	const list = (await page.getByRole('listbox', { name: 'Tasks' }).boundingBox())!;
	const beside = (await side.boundingBox())!;
	expect(beside.x).toBeGreaterThanOrEqual(list.x + list.width - 1);
	await showTasksAs(page, 'Board');
	await expect(page.locator('[data-column]').first()).toBeVisible();
	await page.locator('[data-column] [data-task]').filter({ hasText: 'Submit Machine Learning assignment' }).click();
	await expect(side.getByRole('article', { name: 'Submit Machine Learning assignment' })).toBeVisible();
});

test('in a narrower window nothing goes out of it', async ({ page }) => {
	await page.setViewportSize({ width: 1024, height: 768 });
	await start(page);
	for (const at of ['/tasks', '/notes', '/you', '/profile', '/spaces', '/archive', '/templates', '/trash']) {
		await page.goto(`${at}?today=${TODAY}`);
		await expect(title(page)).toBeInViewport();
		expect(await page.evaluate(() => [document.documentElement.scrollWidth <= innerWidth, document.documentElement.scrollHeight <= innerHeight]), at).toEqual([true, true]);
	}
});
