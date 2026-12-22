import { expect, test, type Page } from '@playwright/test';
import { start, TODAY } from './helpers';

test.use({ viewport: { width: 412, height: 892 } });

/** The sheet of the path, open: Pallino's places and the folders. */
async function goToFolder(page: Page) {
	await page.getByRole('button', { name: 'Go to folder', exact: true }).click();
	const sheet = page.getByRole('dialog', { name: 'Go to folder' });
	await expect(sheet).toBeVisible();
	return sheet;
}

const tab = (page: Page, name: string) => page.getByRole('navigation', { name: 'Main' }).getByRole('link', { name });

/** A finger going down the page by [by], from the middle of [on]. */
async function pull(page: Page, on: string, by: number) {
	await page.locator(on).first().evaluate((el, dy) => {
		const box = el.getBoundingClientRect();
		const x = box.x + box.width / 2;
		const y = box.y + Math.min(20, box.height / 2);
		const send = (type: string, at: number) => el.dispatchEvent(Object.assign(new Event(type, { bubbles: true }), { touches: type === 'touchend' ? [] : [{ clientX: x, clientY: at }] }));
		send('touchstart', y);
		for (let i = 1; i <= 8; i++) send('touchmove', y + (dy * i) / 8);
		send('touchend', y + dy);
	}, by);
}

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
		await expect(page.locator('[data-task]').first()).toBeVisible();
		await expect(page.locator('[data-task]').filter({ hasText: 'A mistake' })).toHaveCount(0);
	});

	test('the space symbol follows the path and its projects keep the selected days', async ({ page }) => {
		await start(page);
		const folders = page.locator('[data-folder]');
		await expect(folders).toHaveText([/University.*7 open tasks/, /Personal.*3 open tasks/, /Rotaract.*6 open tasks/]);
		const symbols = await folders.locator('svg.shape path').evaluateAll((paths) => paths.map((p) => p.getAttribute('d')));
		expect(new Set(symbols).size).toBe(3);
		await folders.filter({ hasText: 'University' }).click();
		await expect(page.locator('h1 .shape path')).toHaveAttribute('d', symbols[0]!);
		await page.getByRole('button', { name: 'Next 7 days' }).click();
		await folders.filter({ hasText: 'Exams' }).click();
		await expect(page.getByRole('heading', { name: 'Exams', level: 1 })).toBeVisible();
		await expect(page.getByRole('button', { name: 'Next 7 days' })).toHaveAttribute('aria-pressed', 'true');
		await page.getByRole('navigation', { name: 'Main' }).getByRole('link', { name: 'Notes' }).click();
		await expect(page.getByRole('navigation', { name: 'Note path' }).locator('.shape path')).toHaveAttribute('d', symbols[0]!);
		await page.getByRole('link', { name: 'University' }).click();
		await expect(page.locator('h1 .shape path')).toHaveAttribute('d', symbols[0]!);
	});

	test('the path bar stays at the top even with the old bottom preference', async ({ page }) => {
		await start(page);
		await page.evaluate(() => localStorage.setItem('pallino.mobileBar', 'bottom'));
		await page.reload();
		const bar = page.locator('.path-bar');
		await expect(bar).toBeVisible();
		expect((await bar.boundingBox())!.y).toBe(0);
		await page.goto('/profile');
		await expect(page.getByRole('radiogroup', { name: 'Path bar position' })).toHaveCount(0);
		// the bar of the other view takes this one's place as the page changes width
		await page.setViewportSize({ width: 1300, height: 900 });
		await expect.poll(async () => (await bar.boundingBox())?.y).toBe(0);
		await page.setViewportSize({ width: 412, height: 892 });
		await expect.poll(async () => (await bar.boundingBox())?.y).toBe(0);
	});

	test('the path opens the folders: a tap goes there, and what is typed finds them', async ({ page }) => {
		await start(page);
		let sheet = await goToFolder(page);
		// a tile or a folder is what is wanted most of the time: the keyboard waits
		const field = sheet.getByRole('textbox', { name: 'Folder path' });
		await expect(field).not.toBeFocused();
		await sheet.getByRole('button', { name: '~/notes/', exact: true }).click();
		await expect(page).toHaveURL('/notes');
		await expect(sheet).toBeHidden();
		// the folders are of the section it is opened from
		sheet = await goToFolder(page);
		await expect(sheet.getByRole('button', { name: '~/notes/University/Thesis/', exact: true })).toBeVisible();
		await field.fill('thes');
		await expect(sheet.getByRole('button')).toHaveCount(1);
		await field.press('Enter');
		await expect(page.getByRole('heading', { name: 'Thesis', level: 1 })).toBeVisible();
		await page.locator('[data-note]').first().click();
		await page.getByRole('button', { name: 'More', exact: true }).click();
		await expect(page.getByRole('menuitem', { name: 'Archive', exact: true })).toBeInViewport();
		await expect(page.getByRole('menuitem', { name: /^Unpin$|^Pin$/ })).toHaveCount(0);
	});

	test('no folder by that name: the same words are searched', async ({ page }) => {
		await start(page);
		const sheet = await goToFolder(page);
		await sheet.getByRole('textbox', { name: 'Folder path' }).fill('dentist');
		await expect(sheet.getByText('No folder by that name.')).toBeVisible();
		await sheet.getByRole('button', { name: 'Search “dentist”' }).click();
		await expect(page).toHaveURL('/search?q=dentist');
		await expect(page.getByRole('link', { name: /Call the dentist/ })).toBeVisible();
	});

	test('Search is a page of the path; Back from a result finds its words again', async ({ page }) => {
		await start(page);
		const sheet = await goToFolder(page);
		await sheet.getByRole('button', { name: '~/search/', exact: true }).click();
		const search = page.getByRole('textbox', { name: 'Search' });
		await expect(search).toBeFocused();
		await search.fill('thesis');
		await expect(page.getByRole('region', { name: 'Tasks' }).getByRole('link')).toHaveCount(1);
		await page.getByRole('radio', { name: 'Notes' }).click();
		await expect(page.getByRole('region', { name: 'Tasks' })).toHaveCount(0);
		await page.getByRole('radio', { name: 'Personal' }).click();
		await expect(page.getByText('Nothing found for “thesis”.')).toBeVisible();
		await page.getByRole('radio', { name: 'Personal' }).click();
		await page.getByRole('region', { name: 'Notes' }).getByRole('link', { name: /Thesis ideas/ }).click();
		await expect(page.getByRole('article', { name: 'Thesis ideas' })).toBeVisible();
		await page.goBack();
		await expect(search).toHaveValue('thesis');
		await expect(page.getByRole('link', { name: /Thesis ideas/ })).toBeVisible();
		await page.getByRole('button', { name: 'Clear search' }).click();
		await expect(page.getByRole('region', { name: 'Recent' }).getByRole('button', { name: 'thesis' })).toBeVisible();
		// a computer has it in its bar
		await page.setViewportSize({ width: 1300, height: 900 });
		await expect(page).toHaveURL('/home');
	});

	test('a pull down at the top of a page opens the path, unless it is off in Profile', async ({ page }) => {
		await start(page);
		const sheet = page.getByRole('dialog', { name: 'Go to folder' });
		await pull(page, '[data-task]', 50);
		await expect(sheet).toBeHidden();
		// further down the list, a finger scrolls
		await page.locator('.scroller').evaluate((el) => el.scrollTo(0, 500));
		await pull(page, '[data-task]', 200);
		await expect(sheet).toBeHidden();
		await page.locator('.scroller').evaluate((el) => el.scrollTo(0, 0));
		await pull(page, '[data-task]', 120);
		await expect(sheet).toBeVisible();
		await page.keyboard.press('Escape');
		await expect(sheet).toBeHidden();
		await page.goto('/profile');
		await page.getByRole('checkbox', { name: 'Pull down for the path' }).uncheck();
		await pull(page, '.page-head', 120);
		await expect(sheet).toBeHidden();
		await page.reload();
		await expect(page.getByRole('checkbox', { name: 'Pull down for the path' })).not.toBeChecked();
	});

	test('the tab shown goes back to the top, then out of the folder', async ({ page }) => {
		await start(page);
		await page.locator('[data-folder]').filter({ hasText: 'University' }).click();
		await expect(page.getByRole('heading', { name: 'University', level: 1 })).toBeVisible();
		const list = page.locator('[data-page-scroll]');
		await list.evaluate((el) => el.scrollTo(0, 400));
		await tab(page, 'Tasks').click();
		await expect.poll(() => list.evaluate((el) => el.scrollTop)).toBe(0);
		await expect(page.getByRole('heading', { name: 'University', level: 1 })).toBeVisible();
		await tab(page, 'Tasks').click();
		await expect(page.getByRole('heading', { name: 'Tasks', level: 1 })).toBeVisible();
		await expect(page).toHaveURL('/tasks');
	});

	test('Home has the day and the notes, in the parts chosen', async ({ page }) => {
		await start(page);
		await page.goto(`/home?today=${TODAY}`);
		const parts = page.getByRole('region');
		await expect(parts.getByRole('heading')).toHaveText(['Today', 'Coming up', 'Recent notes']);
		await expect(page.locator('[data-folder]')).toHaveCount(0);
		await page.getByRole('button', { name: 'Choose what to show' }).click();
		const sheet = page.getByRole('dialog', { name: 'Home shows' });
		await expect(sheet.getByRole('switch', { name: 'Folders' })).toHaveCount(0);
		await sheet.getByRole('switch', { name: 'Coming up' }).click();
		await sheet.getByRole('switch', { name: 'Notes to finish' }).click();
		await page.keyboard.press('Escape');
		await expect(parts.getByRole('heading')).toHaveText(['Today', 'Recent notes', 'Notes to finish']);
		await page.reload();
		await expect(parts.getByRole('heading')).toHaveText(['Today', 'Recent notes', 'Notes to finish']);
		// a computer's Home is chosen apart
		await page.setViewportSize({ width: 1300, height: 900 });
		await expect(page.locator('[data-folder]')).toHaveCount(3);
		await expect(parts.getByRole('heading')).toHaveText([/^Today/, 'Recent notes']);
	});

	test('the settings, Search and the trash are reachable without a sidebar', async ({ page }) => {
		await start(page);
		await tab(page, 'Home').click();
		const avatar = page.getByRole('link', { name: 'Profile & settings' });
		await expect(avatar).toHaveText('GG');
		await avatar.click();
		await expect(page).toHaveURL('/profile');
		await (await goToFolder(page)).getByRole('button', { name: '~/trash/', exact: true }).click();
		await expect(page.getByRole('heading', { name: 'Trash', level: 1 })).toBeVisible();
		await (await goToFolder(page)).getByRole('button', { name: '~/search/', exact: true }).click();
		await expect(page.getByRole('textbox', { name: 'Search' })).toBeVisible();
	});

	test('a space opens from its row, and is changed behind its gear', async ({ page }) => {
		await start(page);
		await (await goToFolder(page)).getByRole('button', { name: '~/spaces/', exact: true }).click();
		await expect(page.getByRole('heading', { name: 'Spaces', level: 1 })).toBeVisible();
		await page.getByRole('link', { name: 'University', exact: true }).click();
		await expect(page.getByRole('navigation', { name: 'Task path' }).getByRole('heading', { name: 'University', level: 1 })).toBeVisible();
		await page.goBack();
		await page.getByRole('link', { name: 'Rotaract: settings' }).click();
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
		const bar = page.locator('.path-bar');
		const title = bar.getByRole('heading', { name: 'Tasks', level: 1 });
		await expect(title).toBeVisible();
		await expect(page.locator('h1')).toHaveCount(1);
		const top = (await bar.boundingBox())!.y;
		await page.locator('.scroller').evaluate((el) => el.scrollTo(0, 600));
		await expect(title).toBeInViewport();
		expect((await bar.boundingBox())!.y).toBe(top);
		await expect(page.getByRole('button', { name: 'Pallino menu', exact: true })).toHaveCount(0);
		// the days stay with it
		await expect(page.getByRole('button', { name: 'Overdue' })).toBeInViewport();
		// the page itself never scrolls: the lists do
		for (const path of ['/home', '/tasks', '/notes', '/profile', '/spaces', '/trash', '/search']) {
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
		for (const path of ['/home', '/tasks', '/notes', '/profile', '/spaces', '/trash', '/search']) {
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
		await expect(page.getByRole('button', { name: 'Add', exact: true })).toHaveCount(0);
		await page.getByRole('button', { name: 'Back to notes' }).click();
		await expect(page.getByRole('navigation', { name: 'Main' })).toBeVisible();
	});
});
