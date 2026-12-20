import { expect, test } from '@playwright/test';
import { fireworks, start, TODAY } from './helpers';

/*
 * A phone's window: the spaces and the settings in a side menu, Search in the header, the sections at the bottom, the +
 * over the list, sheets.
 */

test.use({ viewport: { width: 412, height: 892 } });

test.describe('On a phone', () => {
	test('the sections are at the bottom, and a small + adds in the one shown', async ({ page }) => {
		await start(page);
		const nav = page.getByRole('navigation', { name: 'Main' });
		await expect(nav.getByRole('link')).toHaveText(['Tasks', 'Notes']);
		await page.getByRole('button', { name: 'Add', exact: true }).click();
		const add = page.getByRole('dialog', { name: 'Add' });
		await expect(add.getByRole('radio', { name: 'Task' })).toBeChecked();
		await add.getByRole('textbox', { name: 'Task' }).fill('Water the plants tomorrow !!');
		await add.getByRole('button', { name: 'Add task' }).click();
		await expect(add.getByRole('status')).toContainText('Added to University');
		await add.getByRole('button', { name: 'Close' }).click();
		await expect(page.locator('[data-task]').filter({ hasText: 'Water the plants' })).toContainText('!!');

		await nav.getByRole('link', { name: 'Notes' }).click();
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

	test('the spaces and their projects are in the side menu, and the header takes the colour of the one chosen', async ({ page }) => {
		await start(page);
		// in low colour, as it starts, the header is grey whatever is chosen
		await expect(page.locator('.frame')).toHaveCSS('background-color', 'rgb(244, 238, 230)');
		await fireworks(page);
		await page.goto(`/tasks?today=${TODAY}`);
		const open = page.getByRole('button', { name: 'Menu', exact: true });
		const menu = page.getByRole('dialog', { name: 'Menu' });
		await open.click();
		const tree = menu.getByRole('group', { name: 'Spaces and projects' });
		await expect(tree.getByRole('link')).toHaveText([/All spaces\s*16$/, /University\s*7$/, /Inbox\s*1$/, /Thesis\s*2$/, /Exams\s*4$/, /Personal\s*3$/, /Inbox\s*2$/, /Paperwork\s*1$/, /Rotaract\s*6$/, /Inbox\s*1$/, /Charity dinner\s*5$/]);
		await expect(tree.getByRole('link', { name: /All spaces/ })).toHaveAttribute('aria-current', 'true');
		await tree.getByRole('link', { name: /University/ }).click();
		await expect(menu).toBeHidden();
		await expect(page.getByRole('heading', { name: 'University', level: 1 })).toBeVisible();
		await expect(page.locator('.frame')).toHaveCSS('background-color', 'rgb(47, 95, 208)');
		await expect(page.locator('meta[name="theme-color"]')).toHaveAttribute('content', 'rgb(47, 95, 208)');

		// the view stays, going to a project; the menu counts what the section shown has
		await page.getByRole('group', { name: 'Views' }).getByRole('button', { name: 'Next 7 days' }).click();
		await open.click();
		await expect(tree.getByRole('link', { name: /University/ })).toHaveAttribute('aria-current', 'true');
		await tree.getByRole('link', { name: /Exams/ }).click();
		await expect(page.getByRole('heading', { name: 'Exams', level: 1 })).toBeVisible();
		await expect(page.getByRole('button', { name: 'Next 7 days' })).toHaveAttribute('aria-pressed', 'true');
		await page.getByRole('navigation', { name: 'Main' }).getByRole('link', { name: 'Notes' }).click();
		await open.click();
		await expect(tree.getByRole('link', { name: /All spaces/ })).toHaveText(/7$/);
	});

	test('a space of the side menu closes, and stays closed', async ({ page }) => {
		await start(page);
		const open = page.getByRole('button', { name: 'Menu', exact: true });
		const menu = page.getByRole('dialog', { name: 'Menu' });
		await open.click();
		await menu.getByRole('button', { name: 'Close University' }).click();
		await expect(menu.getByRole('link', { name: /Thesis/ })).toHaveCount(0);
		await expect(menu.getByRole('link', { name: /Paperwork/ })).toBeVisible();
		await page.reload();
		await open.click();
		await expect(menu.getByRole('link', { name: /Paperwork/ })).toBeVisible();
		await expect(menu.getByRole('link', { name: /Thesis/ })).toHaveCount(0);
		await menu.getByRole('button', { name: 'Open University' }).click();
		await expect(menu.getByRole('link', { name: /Thesis/ })).toBeVisible();
	});

	test('the side menu opens and closes: its button, Esc, a touch outside, a finger to the left', async ({ page }) => {
		await start(page);
		const open = page.getByRole('button', { name: 'Menu', exact: true });
		const menu = page.getByRole('dialog', { name: 'Menu' });
		await open.click();
		await menu.getByRole('button', { name: 'Close the menu' }).click();
		await expect(menu).toBeHidden();
		// S has it too; its keys aren't the page's
		await page.keyboard.press('s');
		await expect(menu).toBeVisible();
		await page.keyboard.press('n');
		await expect(page.getByRole('dialog', { name: 'Add' })).toBeHidden();
		await page.keyboard.press('Escape');
		await expect(menu).toBeHidden();
		await open.click();
		await expect(menu).toBeVisible();
		await page.mouse.click(400, 500);
		await expect(menu).toBeHidden();
		await open.click();
		await expect(menu).toBeVisible();
		const finger = (type: string, x: number) =>
			menu.evaluate((el, [type, x]) => el.dispatchEvent(new PointerEvent(type as string, { pointerId: 1, pointerType: 'touch', isPrimary: true, bubbles: true, clientX: x as number, clientY: 400 })), [type, x] as const);
		await menu.evaluate((el) => (el.setPointerCapture = () => {}));
		for (const [type, x] of [['pointerdown', 240], ['pointermove', 180], ['pointermove', 60], ['pointerup', 60]] as const) await finger(type, x);
		await expect(menu).toBeHidden();
		// and it opens whole again
		await open.click();
		await expect.poll(async () => (await menu.boundingBox())?.x).toBe(0);
	});

	test('the settings are in the side menu; Search and the trash in the header', async ({ page }) => {
		await start(page);
		const open = page.getByRole('button', { name: 'Menu', exact: true });
		const menu = page.getByRole('dialog', { name: 'Menu' });
		await open.click();
		await menu.getByRole('link', { name: /Gabriele Groppo/ }).click();
		await expect(page).toHaveURL(/\/profile/);
		await expect(menu).toBeHidden();
		await page.getByRole('navigation', { name: 'Main' }).getByRole('link', { name: 'Tasks' }).click();
		// a touch outside the menu closes it, and opens nothing under it
		await page.getByRole('button', { name: /^More: show as a board, show as a timeline, pomodoro, trash/ }).click();
		await page.mouse.click(150, 500);
		await expect(page.getByRole('menuitem', { name: 'Trash' })).toHaveCount(0);
		await expect(page).not.toHaveURL(/task=/);
		await page.getByRole('button', { name: /^More: show as a board, show as a timeline, pomodoro, trash/ }).click();
		await page.getByRole('menuitem', { name: 'Trash' }).click();
		await expect(page.getByRole('heading', { name: 'Trash', level: 1 })).toBeVisible();
		// with the templates and the archive, in Notes: none of them is in the side menu
		await open.click();
		await expect(menu.getByRole('link', { name: /Trash|Archive|Templates/ })).toHaveCount(0);
		await menu.getByRole('link', { name: /Rotaract/ }).click();
		// the projects are in the menu alone, not under the header too
		await expect(page.getByRole('heading', { name: 'Rotaract', level: 1 })).toBeVisible();
		await expect(page.getByRole('banner').getByText('Charity dinner')).toHaveCount(0);
		await page.getByRole('button', { name: 'Search', exact: true }).click();
		await expect(page.getByRole('dialog', { name: 'Search' })).toBeVisible();
	});

	test('the spaces are changed on their own page, reached from the side menu', async ({ page }) => {
		await start(page);
		await page.getByRole('button', { name: 'Menu', exact: true }).click();
		await page.getByRole('dialog', { name: 'Menu' }).getByRole('link', { name: 'Manage spaces' }).click();
		await expect(page.getByRole('heading', { name: 'Spaces', level: 1 })).toBeVisible();
		await page.getByRole('article', { name: 'Rotaract' }).getByRole('button', { name: /^Rotaract/ }).click();
		// a person's name and role, one under the other, beside their button
		const card = page.getByRole('article', { name: 'Rotaract' });
		const person = await card.getByRole('button', { name: 'Edit Luca' }).boundingBox();
		const remove = await card.getByRole('button', { name: 'Remove Luca' }).boundingBox();
		expect(person!.x + person!.width).toBeLessThanOrEqual(remove!.x + 1);
		expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBe(412);
	});

	test('Add is in the space and the project shown', async ({ page }) => {
		await start(page);
		await page.getByRole('button', { name: 'Menu', exact: true }).click();
		await page.getByRole('dialog', { name: 'Menu' }).getByRole('link', { name: /Charity dinner/ }).click();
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
		const bar = page.locator('.appbar');
		const title = bar.getByRole('heading', { name: 'All tasks', level: 1 });
		await expect(title).toBeVisible();
		await expect(bar).toContainText('16 open · all spaces');
		await expect(page.locator('h1')).toHaveCount(1);
		const top = (await bar.boundingBox())!.y;
		await page.locator('.scroller').evaluate((el) => el.scrollTo(0, 600));
		await expect(title).toBeInViewport();
		expect((await bar.boundingBox())!.y).toBe(top);
		await expect(page.getByRole('button', { name: 'Menu', exact: true })).toBeInViewport();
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
		await page.getByRole('button', { name: 'More: import, show as list, templates, archive, pomodoro, trash' }).click();
		await page.getByRole('menuitem', { name: 'Templates' }).click();
		await expect(page.getByRole('heading', { name: 'Templates', level: 1 })).toBeVisible();
		await page.getByRole('button', { name: 'Close templates' }).click();
		await expect(page.getByRole('heading', { name: 'All notes', level: 1 })).toBeVisible();
	});

	test('a note takes the whole screen, and Back goes to its list', async ({ page }) => {
		await start(page);
		await page.goto('/notes');
		await page.locator('[data-note][aria-label="Thesis ideas"]').click();
		const note = page.getByRole('article', { name: 'Thesis ideas' });
		await expect(note).toBeVisible();
		await expect(page.getByRole('navigation', { name: 'Main' })).toBeHidden();
		expect(await note.boundingBox()).toEqual({ x: 0, y: 0, width: 412, height: 892 });
		await note.getByRole('button', { name: 'Back to notes' }).click();
		await expect(page.getByRole('navigation', { name: 'Main' })).toBeVisible();
	});
});
