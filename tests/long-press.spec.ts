import { expect, test, type Locator, type Page } from '@playwright/test';
import { lockNote, showTasksAs, start, TODAY, unlockNote } from './helpers';

/*
 * A finger: a long press is the right click (the menu of a task or a note), and on the board it picks a card up to drag
 * it to another column. The finger is told as the browser tells it, with pointer events of a touch.
 */

type Point = { x: number; y: number };

/** A finger put on [el] (where its title is) and held still: where it is. */
async function hold(page: Page, el: Locator): Promise<Point> {
	const box = (await el.boundingBox())!;
	const at = { x: box.x + Math.min(box.width / 2, 120), y: box.y + Math.min(box.height / 2, 24) };
	await finger(el, 'pointerdown', at);
	await page.waitForTimeout(650);
	return at;
}

/** The finger's events go to what it was put on, wherever it is (the browser's capture of a touch). */
async function finger(el: Locator, type: string, at: Point) {
	await el.evaluate(
		(node, { type, at }) => node.dispatchEvent(new PointerEvent(type, { pointerType: 'touch', pointerId: 7, isPrimary: true, clientX: at.x, clientY: at.y, bubbles: true })),
		{ type, at }
	);
}

/** The finger going from [from] to [to], a step at a time. */
async function slide(el: Locator, from: Point, to: Point) {
	for (let i = 1; i <= 8; i++) await finger(el, 'pointermove', { x: from.x + ((to.x - from.x) * i) / 8, y: from.y + ((to.y - from.y) * i) / 8 });
}

test.describe('A long press on a phone', () => {
	test.use({ viewport: { width: 412, height: 892 } });

	test('opens the menu of a task, without opening it', async ({ page }) => {
		await start(page);
		const row = page.locator('[data-task]').first();
		const title = (await row.locator('.title').innerText()).trim();
		const at = await hold(page, row);
		const menu = page.getByRole('menu', { name: title });
		await expect(menu).toBeVisible();
		await finger(row, 'pointerup', at);
		await expect(menu).toBeVisible();
		await expect(page).not.toHaveURL(/task=/);
		await menu.getByRole('menuitemradio', { name: 'Urgent' }).click();
		await expect(menu).toHaveCount(0);
		await expect(page.locator('[data-task]').filter({ hasText: title }).first().locator('.prio')).toHaveText('!!!');
	});

	test('a finger that moves is a scroll, not a press', async ({ page }) => {
		await start(page);
		const row = page.locator('[data-task]').first();
		const box = (await row.boundingBox())!;
		const at = { x: box.x + 60, y: box.y + 20 };
		await finger(row, 'pointerdown', at);
		await finger(row, 'pointermove', { x: at.x, y: at.y + 40 });
		await page.waitForTimeout(650);
		await expect(page.getByRole('menu')).toHaveCount(0);
		await finger(row, 'pointerup', at);
	});

	test('opens the menu of a note; Open and Edit lead to its page', async ({ page }) => {
		await start(page);
		await page.getByRole('navigation', { name: 'Main' }).getByRole('link', { name: 'Notes' }).click();
		const card = page.locator('[data-note][aria-label="Thesis ideas"]');
		const at = await hold(page, card);
		const menu = page.getByRole('menu', { name: 'Thesis ideas' });
		await expect(menu).toBeVisible();
		await finger(card, 'pointerup', at);
		await expect(menu.getByRole('menuitem', { name: 'Open in a new tab' })).toHaveCount(0);
		await menu.getByRole('menuitem', { name: 'Edit' }).click();
		await expect(page).toHaveURL(/\/note\/.+edit=1/);
		await expect(page.locator('.cm-content')).toBeVisible();
	});

	test('opens the menu of a task embedded in a note', async ({ page }) => {
		await start(page);
		await page.goto('/notes');
		await page.locator('[data-note][aria-label="Thesis ideas"]').click();
		await unlockNote(page);
		await page.locator('.cm-content .cm-line', { hasText: 'Privacy budget trade-offs' }).click();
		await page.getByRole('button', { name: 'More formatting' }).click();
		await page.getByRole('menuitemcheckbox', { name: /Make task/ }).click();
		await lockNote(page);
		const block = page.getByRole('button', { name: 'Open task: Privacy budget trade-offs' });
		await expect(block).toBeVisible();
		const at = await hold(page, block);
		const menu = page.getByRole('menu', { name: 'Task: Privacy budget trade-offs' });
		await expect(menu).toBeVisible();
		await finger(block, 'pointerup', at);
		await expect(page).toHaveURL(/\/note\//);
		await menu.getByRole('menuitem', { name: 'Open' }).click();
		await expect(page.getByRole('dialog', { name: 'Privacy budget trade-offs' })).toBeVisible();
	});
});

test.describe('A finger on the board', () => {
	test('a card held is picked up: its menu goes as it moves, and it goes where it is let go', async ({ page }) => {
		await start(page);
		await showTasksAs(page, 'Board');
		const todo = page.getByRole('region', { name: 'To do', exact: true });
		const doing = page.getByRole('region', { name: 'In progress', exact: true });
		const card = todo.locator('[data-task]').filter({ hasNot: page.locator('.count, .parent') }).first();
		const title = (await card.locator('.title').innerText()).trim();
		const at = await hold(page, card);
		await expect(page.getByRole('menu', { name: title })).toBeVisible();

		const target = (await doing.boundingBox())!;
		const to = { x: target.x + target.width / 2, y: target.y + 120 };
		await slide(card, at, to);
		await expect(page.getByRole('menu')).toHaveCount(0);
		await expect(page.locator('.ghost')).toHaveCount(1);
		await expect(doing).toHaveClass(/over/);
		await finger(card, 'pointerup', to);
		await expect(page.locator('.ghost')).toHaveCount(0);
		await expect(doing.locator('[data-task]').filter({ hasText: title })).toHaveCount(1);
		await expect(page.getByText(`Moved “${title}” to In progress`)).toBeVisible();
	});
});
