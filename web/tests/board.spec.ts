import { expect, test, type Locator, type Page } from '@playwright/test';
import { showTasksAs, start, TODAY } from './helpers';

const column = (page: Page, name: string) => page.getByRole('region', { name, exact: true });
const cards = (col: Locator) => col.locator('[data-task]');
const card = (page: Page, title: string) => page.locator('[data-column] [data-task]').filter({ has: page.locator('.title').getByText(title, { exact: true }) });
/** A card of [col] with no subtasks: completing one that has some asks first. */
const plainTitle = async (col: Locator) => (await cards(col).filter({ hasNotText: /\d\/\d/ }).first().locator('.title').innerText()).trim();

async function showBoard(page: Page) {
	await showTasksAs(page, 'Board');
	await expect(page.locator('[data-column]').first()).toBeVisible();
}

/** The board's columns by [name], from the chips over it. */
async function groupBy(page: Page, name: string) {
	const chip = page.getByRole('group', { name: 'Grouped by' }).getByRole('button', { name, exact: true });
	await chip.click();
	await expect(chip).toHaveAttribute('aria-pressed', 'true');
}

test.beforeEach(async ({ page }) => {
	// in the morning: once its time has come a task is in progress, and late in the evening To do has none left to drag
	await page.clock.install({ time: new Date(`${TODAY}T10:00:00`) });
	await start(page);
	await showBoard(page);
});

test('shows the tasks in columns by status, and stays a board after a reload', async ({ page }) => {
	await expect(page.locator('[data-column]')).toHaveCount(3);
	for (const name of ['To do', 'In progress', 'Done']) await expect(column(page, name)).toBeVisible();
	await expect(cards(column(page, 'To do')).first()).toBeVisible();
	await groupBy(page, 'Priority');
	await expect(page.locator('[data-column]')).toHaveCount(4);
	await page.reload();
	await expect(column(page, '!!! Urgent')).toBeVisible();
	await showTasksAs(page, 'List');
	await expect(page.locator('[data-column]')).toHaveCount(0);
	await expect(page.locator('.scroller[data-ready="true"] [data-task]').first()).toBeVisible();
});

test('a card dragged to another column takes it, with Undo', async ({ page }) => {
	const [todo, doing] = [column(page, 'To do'), column(page, 'In progress')];
	const title = await plainTitle(todo);
	await card(page, title).dragTo(doing);
	await expect(cards(doing).filter({ hasText: title })).toHaveCount(1);
	await expect(cards(todo).filter({ hasText: title })).toHaveCount(0);
	// its icon says it too: full to the middle
	const going = page.getByRole('button', { name: `Complete “${title}”, in progress` });
	await expect(going.locator('.half')).toBeVisible();
	await page.getByRole('button', { name: 'Undo' }).click();
	await expect(cards(todo).filter({ hasText: title })).toHaveCount(1);
	await expect(going).toHaveCount(0);

	// to Done: completed, as its circle does
	await card(page, title).dragTo(column(page, 'Done'));
	await expect(cards(column(page, 'Done')).filter({ hasText: title })).toHaveCount(1);
	await expect(page.getByText(`Completed “${title}”`)).toBeVisible();
});

test('by priority: a card dropped on Urgent is urgent in the list too', async ({ page }) => {
	await groupBy(page, 'Priority');
	const title = await plainTitle(column(page, 'No priority'));
	await card(page, title).dragTo(column(page, '!!! Urgent'));
	await expect(cards(column(page, '!!! Urgent')).filter({ hasText: title })).toHaveCount(1);
	// V goes to the list, and back
	await page.keyboard.press('v');
	await expect(page.locator('[data-column]')).toHaveCount(0);
	await expect(page.locator('[data-task]').filter({ hasText: title })).toContainText('!!!');
	await page.keyboard.press('v');
	await expect(column(page, '!!! Urgent')).toBeVisible();
});

test('the columns that cannot take a card fade while it is dragged; Move to has the others, for who doesn’t drag', async ({ page }) => {
	await groupBy(page, 'Day');
	const title = await plainTitle(column(page, 'Today'));
	// "This week" is a span of days: nothing is put there
	const week = column(page, 'This week');
	await card(page, title).hover();
	await page.mouse.down();
	await week.hover();
	await week.hover({ position: { x: 40, y: 40 } });
	await expect(week).toHaveClass(/closed/);
	await page.mouse.up();

	// the ⋯ of the card, as the right click
	await card(page, title).hover();
	await card(page, title).getByRole('button', { name: `More for “${title}”` }).click();
	const menu = page.getByRole('menu', { name: title });
	await menu.getByRole('menuitem', { name: 'Move to' }).click();
	const moveTo = menu.getByRole('group', { name: 'Move to' });
	await expect(moveTo.getByRole('menuitemradio', { name: 'Today' })).toHaveAttribute('aria-checked', 'true');
	await expect(moveTo.getByRole('menuitemradio', { name: 'This week' })).toHaveCount(0);
	await moveTo.getByRole('menuitemradio', { name: 'Tomorrow' }).click();
	await expect(cards(column(page, 'Tomorrow')).filter({ hasText: title })).toHaveCount(1);
});

test('the + of a column writes a task that goes there', async ({ page }) => {
	await groupBy(page, 'Priority');
	await page.getByRole('button', { name: 'New task: !!! Urgent' }).click();
	const add = page.getByRole('dialog', { name: 'Add', exact: true });
	const field = add.getByRole('textbox', { name: 'Task' });
	await expect(field).toHaveValue(/!!!/);
	await field.pressSequentially('Pay the rent');
	await field.press('Enter');
	await add.getByRole('button', { name: 'Close', exact: true }).click();
	await expect(cards(column(page, '!!! Urgent')).filter({ hasText: 'Pay the rent' })).toHaveCount(1);
});

test('the arrows go up and down a column and across the columns', async ({ page }) => {
	await groupBy(page, 'Priority');
	const urgent = column(page, '!!! Urgent');
	const title = async (i: number) => (await cards(urgent).nth(i).locator('.title').innerText()).trim();
	const [first, second] = [await title(0), await title(1)];
	await card(page, first).click();
	await expect(page).toHaveURL(/task=/);
	await page.keyboard.press('Escape');
	await expect(page).not.toHaveURL(/task=/);
	await expect(card(page, first)).toHaveAttribute('aria-selected', 'true');
	await page.keyboard.press('ArrowDown');
	await expect(card(page, second)).toHaveAttribute('aria-selected', 'true');
	await page.keyboard.press('ArrowRight');
	await expect(urgent.locator('[aria-selected="true"]')).toHaveCount(0);
	await expect(page.locator('[data-column] [data-task][aria-selected="true"]')).toHaveCount(1);
	await page.keyboard.press('ArrowLeft');
	await expect(urgent.locator('[data-task][aria-selected="true"]')).toHaveCount(1);
});

test('only the board goes sideways, and a phone has the list alone', async ({ page }) => {
	await page.setViewportSize({ width: 900, height: 700 });
	await groupBy(page, 'Day');
	const board = page.locator('.board[data-ready="true"]');
	await expect.poll(() => board.evaluate((el) => el.scrollWidth > el.clientWidth)).toBe(true);
	expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true);
	await page.setViewportSize({ width: 390, height: 844 });
	await expect(page.locator('[data-column]')).toHaveCount(0);
	await expect(page.getByRole('group', { name: 'View' })).toHaveCount(0);
	await expect(page.locator('[data-task]').first()).toBeVisible();
});
