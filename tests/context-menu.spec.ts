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
		await menu(page, title).getByRole('menuitem', { name: 'Open' }).click();
		await expect(page.getByRole('article', { name: title })).toBeVisible();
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
		await m.getByRole('menuitemradio', { name: 'Monday' }).click();
		await chosen('Monday');
		await m.getByRole('menuitemradio', { name: 'Tomorrow' }).click();
		await chosen('Tomorrow');
	});

	test('stays inside the window, from the last row too, and the ⋯ of a row opens the same one', async ({ page }) => {
		await start(page);
		const last = rows(page).last();
		const title = (await last.locator('.title').innerText()).trim();
		await last.scrollIntoViewIfNeeded();
		await last.click({ button: 'right', position: { x: 40, y: 20 } });
		const m = menu(page, title);
		await expect(m.getByRole('menuitem', { name: 'Delete' })).toBeInViewport({ ratio: 1 });
		const said = await m.getByRole('menuitem').allInnerTexts();
		await page.keyboard.press('Escape');
		await last.hover();
		await last.getByRole('button', { name: `More for “${title}”` }).click();
		await expect(m).toBeVisible();
		expect(await m.getByRole('menuitem').allInnerTexts()).toEqual(said);
	});

	test('has the keyboard while it is open, and gives it back', async ({ page }) => {
		await start(page);
		const first = await titleOf(page, 0);
		await page.keyboard.press('j');
		await expect(row(page, first)).toBeFocused();
		await row(page, first).click({ button: 'right' });
		const m = menu(page, first);
		await expect(m).toBeFocused();
		// the page's own keys wait: N would open Add, J would move to the next task
		await page.keyboard.press('n');
		await page.keyboard.press('j');
		await expect(page.getByRole('dialog', { name: 'Add' })).toHaveCount(0);
		await page.keyboard.press('ArrowDown');
		await expect(m.getByRole('menuitem', { name: 'Open' })).toBeFocused();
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
		await expect(row(page, title)).toHaveCount(0);
		await page.getByRole('button', { name: 'Undo' }).click();
		await expect(row(page, title)).toHaveCount(1);
	});

	test('on a phone there is none: a task is opened with a tap, and has everything there', async ({ page }) => {
		await page.setViewportSize({ width: 390, height: 844 });
		await start(page);
		const title = await titleOf(page, 0);
		await row(page, title).click({ button: 'right' });
		await expect(menu(page)).toHaveCount(0);
		await row(page, title).click();
		await expect(page.getByRole('article', { name: title }).getByRole('group', { name: 'Priority' })).toBeVisible();
	});
});
