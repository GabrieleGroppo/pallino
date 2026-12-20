import { expect, test, type Locator, type Page } from '@playwright/test';
import { CALENDAR_ENABLED } from '../src/lib/ui/navigation';
import { showTasksAs, start } from './helpers';

const column = (page: Page, name: string) => page.getByRole('region', { name, exact: true });
const cards = (col: Locator) => col.locator('[data-task]');
const card = (page: Page, title: string) => page.locator('[data-task]').filter({ has: page.locator('.title', { hasText: title }) });
/** A card of [col] that is no subtask (the list shows those under their parent) and has none (completing it asks first). */
const plainTitle = async (col: Locator) =>
	(await cards(col).filter({ hasNot: col.page().locator('.count, .parent') }).first().locator('.title').innerText()).trim();

async function showBoard(page: Page) {
	await showTasksAs(page, 'Board');
	await expect(page.locator('[data-column]').first()).toBeVisible();
}

/** The board's columns by [name]: the choice of the Group by chip. */
async function groupBy(page: Page, name: string) {
	await page.getByRole('button', { name: /^Group by:/ }).click();
	await page.getByRole('menu', { name: 'Group by' }).getByRole('menuitemradio', { name }).click();
	await expect(page.getByRole('button', { name: `Group by: ${name}` })).toBeVisible();
}

test.describe('The board of tasks', () => {
	test('shows the tasks in columns by status, and stays a board after a reload', async ({ page }) => {
		await start(page);
		await showBoard(page);
		await expect(page.locator('[data-column]')).toHaveCount(3);
		await expect(column(page, 'To do')).toBeVisible();
		await expect(column(page, 'In progress')).toBeVisible();
		await expect(column(page, 'Completed')).toBeVisible();
		await expect(cards(column(page, 'To do')).first()).toBeVisible();
		// in the row of chips, as the list's: the header is as tall in every view
		await expect(page.getByRole('button', { name: 'Group by: Status' })).toBeVisible();

		await groupBy(page, 'Priority');
		await expect(page.locator('[data-column]')).toHaveCount(4);
		await page.reload();
		await expect(column(page, 'Urgent')).toBeVisible();
		await showTasksAs(page, 'List');
		await expect(page.locator('[data-column]')).toHaveCount(0);
		await expect(page.locator('.scroller[data-ready="true"] [data-task]').first()).toBeVisible();
	});

	test('a card dragged to another column takes it, with Undo', async ({ page }) => {
		await start(page);
		await showBoard(page);
		const todo = column(page, 'To do');
		const doing = column(page, 'In progress');
		const title = await plainTitle(todo);
		await card(page, title).dragTo(doing);
		await expect(cards(doing).filter({ hasText: title })).toHaveCount(1);
		await expect(cards(todo).filter({ hasText: title })).toHaveCount(0);
		await expect(page.getByText(`Moved “${title}” to In progress`)).toBeVisible();
		await page.getByRole('button', { name: 'Undo' }).click();
		await expect(cards(todo).filter({ hasText: title })).toHaveCount(1);

		// to Completed: completed, as its circle does
		await card(page, title).dragTo(column(page, 'Completed'));
		await expect(cards(column(page, 'Completed')).filter({ hasText: title })).toHaveCount(1);
		await expect(page.getByText(`Completed “${title}”`)).toBeVisible();
	});

	test('by priority: a card dropped on Urgent is urgent in the list too', async ({ page }) => {
		await start(page);
		await showBoard(page);
		await groupBy(page, 'Priority');
		const none = column(page, 'No priority');
		const title = await plainTitle(none);
		await card(page, title).dragTo(column(page, 'Urgent'));
		await expect(cards(column(page, 'Urgent')).filter({ hasText: title })).toHaveCount(1);
		// V goes on to the calendar, then the list (while the calendar is off, straight to the list)
		await page.keyboard.press('v');
		if (CALENDAR_ENABLED) {
			await expect(page).toHaveTitle('Calendar · Pallino');
			// the calendar comes in its own chunk: V is its own once it is there
			await expect(page.getByRole('grid', { name: 'Month' })).toBeVisible();
			await page.keyboard.press('v');
		}
		await expect(page.locator('[data-column]')).toHaveCount(0);
		await expect(card(page, title).locator('.prio')).toHaveText('!!!');
	});

	test('the columns that cannot take a card fade while it is dragged; Move to has the others', async ({ page }) => {
		await start(page);
		await showBoard(page);
		await groupBy(page, 'Date');
		await expect(column(page, 'Today')).toBeVisible();
		const today = column(page, 'Today');
		const title = await plainTitle(today);
		// "Next 7 days" is a span of days: nothing is put there
		await card(page, title).hover();
		await page.mouse.down();
		await column(page, 'Next 7 days').hover();
		await column(page, 'Next 7 days').hover({ position: { x: 40, y: 40 } });
		await expect(column(page, 'Next 7 days')).toHaveClass(/closed/);
		await page.mouse.up();

		await card(page, title).click({ button: 'right' });
		const menu = page.getByRole('menu', { name: title });
		await menu.getByRole('menuitem', { name: 'Move to' }).click();
		const moveTo = menu.getByRole('group', { name: 'Move to' });
		await expect(moveTo.getByRole('menuitemradio', { name: 'Today' })).toHaveAttribute('aria-checked', 'true');
		await expect(moveTo.getByRole('menuitemradio', { name: 'Next 7 days' })).toHaveCount(0);
		await moveTo.getByRole('menuitemradio', { name: 'Tomorrow' }).click();
		await expect(cards(column(page, 'Tomorrow')).filter({ hasText: title })).toHaveCount(1);
	});

	test('the arrows go up and down a column and across the columns', async ({ page }) => {
		await start(page);
		await showBoard(page);
		const todo = column(page, 'To do');
		const first = (await cards(todo).first().locator('.title').innerText()).trim();
		const second = (await cards(todo).nth(1).locator('.title').innerText()).trim();
		await card(page, first).click();
		await expect(page).toHaveURL(/task=/);
		await page.keyboard.press('Escape');
		await page.keyboard.press('ArrowDown');
		await expect(cards(todo).first()).toHaveAttribute('aria-selected', 'true');
		await page.keyboard.press('j');
		await expect(card(page, second)).toHaveAttribute('aria-selected', 'true');
		// to the next column with cards
		await page.keyboard.press('ArrowRight');
		await expect(todo.locator('[data-task][aria-selected="true"]')).toHaveCount(0);
		await expect(page.locator('[data-column] [data-task][aria-selected="true"]')).toHaveCount(1);
		await page.keyboard.press('ArrowLeft');
		await expect(todo.locator('[data-task][aria-selected="true"]')).toHaveCount(1);
	});
});
