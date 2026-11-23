import { expect, test } from '@playwright/test';
import { start, TODAY } from './helpers';

/* A phone's window: the frame of the Android app (the sections at the bottom, the + over the list, sheets). */

test.use({ viewport: { width: 412, height: 892 } });

test.describe('On a phone', () => {
	test('the sections are at the bottom, and a small + adds in the one shown', async ({ page }) => {
		await start(page);
		const nav = page.getByRole('navigation', { name: 'Main' });
		await expect(nav.getByRole('link')).toHaveText(['Tasks', 'Notes', 'Profile']);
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
		await page.getByRole('group', { name: 'Views' }).getByRole('button', { name: 'Lists' }).click();
		await page.getByRole('button', { name: 'Add', exact: true }).click();
		await expect(add.getByRole('radio', { name: 'List' })).toBeChecked();
	});

	test('an added task can be undone from Add', async ({ page }) => {
		await start(page);
		await page.getByRole('button', { name: 'Add', exact: true }).click();
		const add = page.getByRole('dialog', { name: 'Add' });
		await add.getByRole('textbox', { name: 'Task' }).fill('A mistake');
		await page.keyboard.press('Enter');
		await add.getByRole('button', { name: 'Undo' }).click();
		await add.getByRole('button', { name: 'Close' }).click();
		await expect(page.getByText('16 open · all spaces')).toBeVisible();
	});

	test('the space is chosen from a sheet, and the header takes its colour', async ({ page }) => {
		await start(page);
		await page.getByRole('button', { name: 'Space: All spaces' }).click();
		await page.getByRole('dialog', { name: 'Choose the space' }).getByRole('link', { name: /University/ }).click();
		await expect(page.getByRole('heading', { name: 'University', level: 1 })).toBeVisible();
		await expect(page.locator('.frame')).toHaveCSS('background-color', 'rgb(47, 95, 208)');
		await expect(page.locator('meta[name="theme-color"]')).toHaveAttribute('content', 'rgb(47, 95, 208)');
		await page.getByRole('group', { name: 'Projects' }).getByRole('button', { name: 'Exams' }).click();
		await expect(page.getByRole('heading', { name: 'Exams', level: 1 })).toBeVisible();
	});

	test('the title goes as the list scrolls, and comes back at the top', async ({ page }) => {
		await start(page);
		const title = page.getByRole('heading', { name: 'All tasks', level: 1 });
		await expect(title).toBeVisible();
		await page.locator('.scroller').evaluate((el) => el.scrollTo(0, 600));
		await expect(title).toBeHidden();
		await expect(page.getByRole('button', { name: 'Space: All spaces' })).toBeVisible();
		await page.getByRole('button', { name: 'Back to the top' }).click();
		await expect(title).toBeVisible();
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
		for (const path of ['/tasks', '/notes', '/notes?kind=bookmarks', '/profile', '/trash']) {
			await page.goto(`${path}${path.includes('?') ? '&' : '?'}today=${TODAY}`);
			await expect(page.locator('h1')).toBeVisible();
			expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBe(412);
		}
		await page.goto('/notes');
		await page.getByRole('button', { name: 'More: templates, archive, trash' }).click();
		await page.getByRole('menuitem', { name: 'Templates' }).click();
		await expect(page.getByRole('heading', { name: 'Templates', level: 1 })).toBeVisible();
		await page.getByRole('button', { name: 'Close templates' }).click();
		await expect(page.getByRole('heading', { name: 'All notes', level: 1 })).toBeVisible();
	});

	test('a note takes the whole screen, and Back goes to its list', async ({ page }) => {
		await start(page);
		await page.goto('/notes');
		await page.locator('[data-note]').filter({ hasText: 'Thesis ideas' }).click();
		const note = page.getByRole('article', { name: 'Thesis ideas' });
		await expect(note).toBeVisible();
		await expect(page.getByRole('navigation', { name: 'Main' })).toBeHidden();
		expect(await note.boundingBox()).toEqual({ x: 0, y: 0, width: 412, height: 892 });
		await note.getByRole('button', { name: 'Back to notes' }).click();
		await expect(page.getByRole('navigation', { name: 'Main' })).toBeVisible();
	});
});
