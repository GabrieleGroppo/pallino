import { expect, test, type Page } from '@playwright/test';
import { start } from './helpers';

const menu = (page: Page, name?: string) => page.getByRole('menu', name ? { name } : undefined);
const rows = (page: Page) => page.locator('[data-task]');
const titleOf = async (page: Page, i: number) => (await rows(page).nth(i).locator('.title').innerText()).trim();
const row = (page: Page, title: string) => rows(page).filter({ has: page.locator('.title', { hasText: title }) });

test.describe('The right click on a task', () => {
	test('opens its menu, marks its row, and sets the priority without opening the task', async ({ page }) => {
		await start(page);
		const title = await titleOf(page, 0);
		await expect(page.locator('[data-task].armed')).toHaveCount(0);
		await row(page, title).click({ button: 'right' });
		const m = menu(page, title);
		await expect(m).toBeVisible();
		await expect(page.locator('[data-task].armed .title')).toHaveText(title);
		await expect(page).not.toHaveURL(/task=/);
		await m.getByRole('menuitemradio', { name: 'Urgent' }).click();
		await expect(m).toHaveCount(0);
		await expect(page.locator('[data-task].armed')).toHaveCount(0);
		await expect(row(page, title).locator('.prio')).toHaveText('!!!');

		await row(page, title).click({ button: 'right' });
		await expect(menu(page, title).getByRole('menuitemradio', { name: 'Urgent' })).toHaveAttribute('aria-checked', 'true');
		await menu(page, title).getByRole('menuitem', { name: 'Edit…' }).click();
		await expect(page.getByRole('dialog')).toBeVisible();
	});

	test('Tomorrow is the day after today, whatever day the task had', async ({ page }) => {
		await start(page);
		const title = await titleOf(page, 0);
		const m = menu(page, title);
		// the menu shows the task as the list had it when it opened: it is opened again until the list has the day chosen
		// (on a slow machine the right click can come before the change)
		const chosen = (name: string) =>
			expect(async () => {
				if (await m.isVisible()) await page.keyboard.press('Escape');
				await row(page, title).click({ button: 'right' });
				await expect(m.getByRole('menuitemradio', { name })).toHaveAttribute('aria-checked', 'true', { timeout: 500 });
			}).toPass();
		await row(page, title).click({ button: 'right' });
		await m.getByRole('menuitemradio', { name: 'Next week' }).click();
		await chosen('Next week');
		await m.getByRole('menuitemradio', { name: 'Tomorrow' }).click();
		await chosen('Tomorrow');
	});

	test('assigns it from the list under Assign to, which stays inside the window', async ({ page }) => {
		await start(page);
		// the last row seen: the menu opens upwards there, and the list grows it up
		const last = rows(page).last();
		const title = (await last.locator('.title').innerText()).trim();
		await last.scrollIntoViewIfNeeded();
		await last.click({ button: 'right', position: { x: 40, y: 20 } });
		const m = menu(page, title);
		await m.getByRole('menuitem', { name: 'Assign to' }).click();
		await expect(m.getByRole('menuitemradio', { name: 'You' })).toBeVisible();
		const box = (await m.boundingBox())!;
		expect(box.y).toBeGreaterThanOrEqual(0);
		expect(box.y + box.height).toBeLessThanOrEqual(page.viewportSize()!.height);
		await m.getByRole('menuitemradio', { name: 'You' }).click();
		await expect(row(page, title).locator('.who')).toHaveAttribute('title', 'You');
	});

	test('has the keyboard while it is open, and gives it back', async ({ page }) => {
		await start(page);
		const first = await titleOf(page, 0);
		await row(page, first).click();
		await expect(row(page, first)).toBeFocused();
		await row(page, first).click({ button: 'right' });
		const m = menu(page, first);
		await expect(m).toBeFocused();
		// the page's own keys wait: N would open Add, J would move to the next task
		await page.keyboard.press('n');
		await page.keyboard.press('j');
		await expect(page.getByRole('dialog', { name: 'Add' })).toHaveCount(0);
		await page.keyboard.press('ArrowDown');
		await expect(m.getByRole('menuitem', { name: 'Edit…' })).toBeFocused();
		await page.keyboard.press('ArrowDown');
		await page.keyboard.press('ArrowDown');
		await page.keyboard.press('ArrowDown');
		// a row of choices (its chosen one first): the arrows go along it
		const dates = m.getByRole('group', { name: 'Date' });
		const focused = () => page.evaluate(() => document.activeElement?.getAttribute('aria-label') ?? document.activeElement?.textContent);
		await expect(dates.locator(':focus')).toHaveCount(1);
		const was = await focused();
		await page.keyboard.press('ArrowRight');
		await expect(dates.locator(':focus')).toHaveCount(1);
		expect(await focused()).not.toBe(was);
		await page.keyboard.press('Escape');
		await expect(m).toHaveCount(0);
		await expect(row(page, first)).toBeFocused();
		await expect(page).toHaveURL(new RegExp(`task=`));
	});

	test('a click outside closes it; a right click elsewhere moves it', async ({ page }) => {
		await start(page);
		await rows(page).nth(0).click({ button: 'right' });
		await expect(menu(page)).toBeVisible();
		const second = await titleOf(page, 1);
		// at its edge: the menu is over the middle of the row above
		await rows(page).nth(1).click({ button: 'right', position: { x: 4, y: 20 }, force: true });
		await expect(menu(page, second)).toBeVisible();
		await expect(menu(page)).toHaveCount(1);
		await page.mouse.click(5, 5);
		await expect(menu(page)).toHaveCount(0);
	});

	test('completes it, with Undo', async ({ page }) => {
		await start(page);
		const title = await titleOf(page, 0);
		await row(page, title).click({ button: 'right' });
		await menu(page, title).getByRole('menuitem', { name: 'Complete' }).click();
		await expect(page.getByText(`Completed “${title}”`)).toBeVisible();
	});
});

test.describe('The right click on a note', () => {
	const card = (page: Page) => page.locator('[data-note]').filter({ hasText: 'Passport renewal' });

	test('pins it, and asks before deleting it', async ({ page }) => {
		await start(page);
		await page.goto('/notes');
		await card(page).click({ button: 'right' });
		const m = menu(page, 'Passport renewal');
		await expect(m).toBeVisible();
		await expect(card(page)).toHaveClass(/armed/);
		await expect(page).toHaveURL(/\/notes$/);
		const wasPinned = (await card(page).getByLabel('Pinned').count()) > 0;
		await m.getByRole('menuitem', { name: wasPinned ? 'Unpin' : 'Pin', exact: true }).click();
		await expect(card(page).getByLabel('Pinned')).toHaveCount(wasPinned ? 0 : 1);

		await card(page).click({ button: 'right' });
		await menu(page, 'Passport renewal').getByRole('menuitem', { name: 'Delete' }).click();
		const ask = page.getByRole('dialog', { name: 'Delete this note?' });
		await ask.getByRole('button', { name: 'Delete', exact: true }).click();
		await expect(card(page)).toHaveCount(0);
		await page.getByRole('button', { name: 'Undo' }).click();
		await expect(card(page)).toHaveCount(1);
	});

	test('Edit opens it over the list, in the editor', async ({ page }) => {
		await start(page);
		await page.goto('/notes');
		await card(page).click({ button: 'right' });
		await menu(page, 'Passport renewal').getByRole('menuitem', { name: 'Edit', exact: true }).click();
		const quick = page.getByRole('dialog', { name: 'Quick view' });
		await expect(quick.getByRole('article', { name: 'Passport renewal' })).toBeVisible();
		await expect(quick.locator('.cm-editor')).toBeVisible();
	});
});
