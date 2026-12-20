import { expect, test } from '@playwright/test';
import { start, TODAY } from './helpers';

test.use({ viewport: { width: 412, height: 892 } });

test.describe('On a phone', () => {
	test('the sections are at the bottom, and a small + adds in the one shown', async ({ page }) => {
		await start(page);
		const nav = page.getByRole('navigation', { name: 'Main' });
		await expect(nav.getByRole('link')).toHaveText(['Home', 'Tasks', 'Notes']);
		await page.getByRole('button', { name: 'Add', exact: true }).click();
		const add = page.getByRole('dialog', { name: 'Add' });
		await expect(add.getByRole('radio', { name: 'Task' })).toBeChecked();
		await add.getByRole('textbox', { name: 'Task' }).fill('Water the plants tomorrow !!');
		await add.getByRole('button', { name: 'Add task' }).click();
		await expect(add.getByRole('status')).toContainText('Added to University');
		await add.getByRole('button', { name: 'Close' }).click();
		await expect(page.locator('[data-task]').filter({ hasText: 'Water the plants' })).toContainText('!!');

		await nav.getByRole('link', { name: 'Notes' }).click();
		await expect(page.getByRole('navigation', { name: 'Note path' })).toBeVisible();
		await page.getByRole('button', { name: 'Add', exact: true }).click();
		await expect(add.getByRole('radio', { name: 'Note' })).toBeChecked();
		await add.getByRole('button', { name: 'Close' }).click();
	});

	test('an added task can be undone from Add', async ({ page }) => {
		await start(page);
		await page.getByRole('button', { name: 'Add', exact: true }).click();
		const add = page.getByRole('dialog', { name: 'Add' });
		await add.getByRole('textbox', { name: 'Task' }).fill('A mistake');
		await page.keyboard.press('Enter');
		// the Undo of the task added, beside what it says; the bar's own takes back what is typed
		await expect(add.getByRole('status')).toContainText('Added to');
		await add.locator('.status').getByRole('button', { name: 'Undo', exact: true }).click();
		await add.getByRole('button', { name: 'Close' }).click();
		await expect(page.getByText('16 open · all spaces')).toBeVisible();
	});

	test('the space symbol follows the path and its projects keep the selected days', async ({ page }) => {
		await start(page);
		const folders = page.locator('[data-folder]');
		await expect(folders).toHaveText([/University.*7 open tasks/, /Personal.*3 open tasks/, /Rotaract.*6 open tasks/]);
		const symbols = await folders.locator('svg.shape path').evaluateAll((paths) => paths.map((p) => p.getAttribute('d')));
		expect(new Set(symbols).size).toBe(3);
		await folders.filter({ hasText: 'University' }).click();
		await expect(page.locator('h1 .shape path')).toHaveAttribute('d', symbols[0]!);
		await expect(page.locator('.path .shape path')).toHaveAttribute('d', symbols[0]!);
		await page.getByRole('button', { name: 'Next 7 days' }).click();
		await folders.filter({ hasText: 'Exams' }).click();
		await expect(page.getByRole('heading', { name: 'Exams', level: 1 })).toBeVisible();
		await expect(page.getByRole('button', { name: 'Next 7 days' })).toHaveAttribute('aria-pressed', 'true');
		await page.getByRole('navigation', { name: 'Main' }).getByRole('link', { name: 'Notes' }).click();
		await expect(page.getByRole('navigation', { name: 'Note path' }).locator('.shape path')).toHaveAttribute('d', symbols[0]!);
		await page.getByRole('link', { name: 'University' }).click();
		await expect(page.locator('.place-icon .shape path')).toHaveAttribute('d', symbols[0]!);
	});

	test('the path bar stays at the top even with the old bottom preference', async ({ page }) => {
		await start(page);
		await page.evaluate(() => localStorage.setItem('pallino.mobileBar', 'bottom'));
		await page.reload();
		const bar = page.locator('.path-bar');
		await expect(bar).toBeVisible();
		expect((await bar.boundingBox())!.y).toBe(0);
		const avatar = page.getByRole('link', { name: 'Profile & settings' });
		await expect(avatar).toHaveText('GG');
		await avatar.click();
		await expect(page).toHaveURL('/profile');
		await expect(page.getByRole('radiogroup', { name: 'Path bar position' })).toHaveCount(0);
		await page.getByRole('button', { name: 'Search', exact: true }).click();
		const results = page.getByRole('listbox', { name: 'Results' });
		await expect(results.getByRole('option').first()).toBeInViewport();
		expect((await results.boundingBox())!.y).toBeGreaterThan((await bar.boundingBox())!.height);
		await page.getByRole('button', { name: 'Close bar' }).click();
		await page.setViewportSize({ width: 1300, height: 900 });
		expect((await bar.boundingBox())!.y).toBe(0);
		await page.setViewportSize({ width: 412, height: 892 });
		expect((await bar.boundingBox())!.y).toBe(0);
	});

	test('the top path opens search and folder suggestions downwards', async ({ page }) => {
		await start(page);
		await page.getByRole('button', { name: 'Search', exact: true }).click();
		const search = page.getByRole('combobox', { name: 'Search' });
		await search.fill('dentist');
		const hit = page.getByRole('listbox', { name: 'Results' }).getByRole('option', { name: /Call the dentist/ });
		await expect(hit).toBeInViewport();
		expect((await hit.boundingBox())!.y).toBeGreaterThan((await search.boundingBox())!.y);
		await page.getByRole('button', { name: 'Switch to folders' }).click();
		const path = page.getByRole('combobox', { name: 'Folder path' });
		await path.fill('~/notes/University');
		const target = page.getByRole('option', { name: '~/notes/University/Thesis/' });
		await expect(target).toBeInViewport();
		expect((await target.boundingBox())!.y).toBeGreaterThan((await path.boundingBox())!.y);
		await target.click();
		await page.locator('[data-note]').first().click();
		await page.getByRole('button', { name: 'More', exact: true }).click();
		await expect(page.getByRole('menuitem', { name: 'Archive', exact: true })).toBeInViewport();
		await expect(page.getByRole('menuitem', { name: /^Unpin$|^Pin$/ })).toHaveCount(0);
	});

	test('the settings, Search and the trash are reachable without a sidebar', async ({ page }) => {
		await start(page);
		await page.getByRole('link', { name: 'Profile & settings' }).click();
		await expect(page).toHaveURL('/profile');
		await page.getByRole('button', { name: 'Go to folder' }).click();
		await page.getByRole('combobox', { name: 'Folder path' }).fill('/trash');
		await page.getByRole('option', { name: '~/trash/' }).click();
		await expect(page.getByRole('heading', { name: 'Trash', level: 1 })).toBeVisible();
		await page.getByRole('button', { name: 'Search', exact: true }).click();
		await expect(page.getByRole('combobox', { name: 'Search' })).toBeVisible();
	});

	test('the spaces are changed on their own page, reached from Home', async ({ page }) => {
		await start(page);
		await page.getByRole('navigation', { name: 'Main' }).getByRole('link', { name: 'Home' }).click();
		await page.getByRole('link', { name: /^Spaces/ }).click();
		await expect(page.getByRole('heading', { name: 'Spaces', level: 1 })).toBeVisible();
		await page.getByRole('link', { name: 'Rotaract' }).click();
		// a person's name and role, one under the other, beside their button
		const card = page.getByRole('article', { name: 'Rotaract' });
		const person = await card.getByRole('button', { name: 'Edit Luca' }).boundingBox();
		const remove = await card.getByRole('button', { name: 'Remove Luca' }).boundingBox();
		expect(person!.x + person!.width).toBeLessThanOrEqual(remove!.x + 1);
		expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBe(412);
	});

	test('Add is in the space and the project shown', async ({ page }) => {
		await start(page);
		await page.locator('[data-folder]').filter({ hasText: 'Rotaract' }).click();
		await page.locator('[data-folder]').filter({ hasText: 'Charity dinner' }).click();
		await expect(page.getByRole('heading', { name: 'Charity dinner', level: 1 })).toBeVisible();
		await page.getByRole('button', { name: 'Add', exact: true }).click();
		const add = page.getByRole('dialog', { name: 'Add' });
		// the space's menu and the project's button of Add's bar say where it goes
		await expect(add.getByRole('button', { name: 'Space: Rotaract' })).toBeVisible();
		await expect(add.getByRole('button', { name: 'Project: Charity dinner' })).toBeVisible();
		await add.getByRole('textbox', { name: 'Task' }).fill('Print the menus');
		await page.keyboard.press('Enter');
		await expect(add.getByRole('status')).toContainText('Added to Rotaract · Charity dinner');
		await add.getByRole('button', { name: 'Close' }).click();
		await expect(page.locator('[data-task]').filter({ hasText: 'Print the menus' })).toBeVisible();
	});

	test('the title is in the bar at the top, which stays as the list scrolls; nothing is taller than the screen', async ({ page }) => {
		await start(page);
		const bar = page.locator('.task-header');
		const title = bar.getByRole('heading', { name: 'All tasks', level: 1 });
		await expect(title).toBeVisible();
		await expect(bar).toContainText('16 open · all spaces');
		await expect(page.locator('h1')).toHaveCount(1);
		const top = (await bar.boundingBox())!.y;
		await page.locator('.scroller').evaluate((el) => el.scrollTo(0, 600));
		await expect(title).toBeInViewport();
		expect((await bar.boundingBox())!.y).toBe(top);
		await expect(page.getByRole('button', { name: 'Pallino menu', exact: true })).toHaveCount(0);
		await expect(page.getByRole('button', { name: 'Search', exact: true })).toBeInViewport();
		// the page itself never scrolls: the lists do
		for (const path of ['/tasks', '/notes', '/profile', '/spaces', '/trash']) {
			await page.goto(path);
			await expect(page.locator('h1').first()).toBeVisible();
			const { height, scroll } = await page.evaluate(() => ({ height: window.innerHeight, scroll: document.documentElement.scrollHeight }));
			expect(scroll, path).toBeLessThanOrEqual(height);
			const nav = await page.locator('nav.bottom').boundingBox();
			if (nav) expect(nav.y + nav.height, path).toBeLessThanOrEqual(height + 0.5);
		}
	});

	test('a task is a page of its own, and Back leaves it', async ({ page }) => {
		await start(page);
		await page.locator('[data-task]').filter({ hasText: 'Submit Machine Learning assignment' }).click();
		const task = page.getByRole('dialog', { name: 'Submit Machine Learning assignment' });
		await expect(task).toBeVisible();
		expect((await task.boundingBox())!.width).toBe(412);
		await task.getByRole('button', { name: 'Back to tasks' }).click();
		await expect(task).toBeHidden();
	});

	test('the templates and the archive are in the menu; nothing is wider than the screen', async ({ page }) => {
		await start(page);
		for (const path of ['/tasks', '/notes', '/profile', '/spaces', '/trash']) {
			await page.goto(`${path}${path.includes('?') ? '&' : '?'}today=${TODAY}`);
			await expect(page.locator('h1')).toBeVisible();
			expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBe(412);
		}
		await page.goto('/notes');
		await page.getByRole('button', { name: 'Notes menu' }).click();
		await page.getByRole('menuitem', { name: 'Templates' }).click();
		await expect(page.getByRole('heading', { name: 'Templates', level: 1 })).toBeVisible();
		await page.getByRole('button', { name: 'Close templates' }).click();
		await expect(page.getByRole('heading', { name: 'Notes', level: 1 })).toBeVisible();
	});

	test('a note takes the whole screen, and Back goes to its list', async ({ page }) => {
		await start(page);
		await page.goto('/notes');
		await page.locator('[data-note][aria-label="Thesis ideas"]').click();
		const note = page.getByRole('article', { name: 'Thesis ideas' });
		await expect(note).toBeVisible();
		await expect(page.getByRole('navigation', { name: 'Main' })).toBeHidden();
		const bounds = (await note.boundingBox())!;
		expect(bounds.width).toBe(412);
		const bar = (await page.locator('.path-bar').boundingBox())!;
		expect(bar.y).toBe(0);
		expect(bounds.y).toBe(bar.height);
		expect(bounds.y + bounds.height).toBe(892);
		await expect(page.getByRole('button', { name: 'Search', exact: true })).toBeInViewport();
		await page.getByRole('button', { name: 'Back to notes' }).click();
		await expect(page.getByRole('navigation', { name: 'Main' })).toBeVisible();
	});
});
