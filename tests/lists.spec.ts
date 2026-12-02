import { expect, test } from '@playwright/test';
import { start } from './helpers';

/* Lists as the phone writes them since 0.22: ticks, dots or numbers. */

test.describe('Lists', () => {
	test('a list from Add can be numbered, and its page writes it again with dots or ticks', async ({ page }) => {
		await start(page);
		await page.keyboard.press('n');
		const add = page.getByRole('dialog', { name: 'Add' });
		await add.getByRole('radio', { name: 'List' }).click();
		const style = add.getByRole('radiogroup', { name: 'List style' });
		await expect(style.getByRole('radio', { name: 'Checks' })).toHaveAttribute('aria-checked', 'true');
		await style.getByRole('radio', { name: 'Numbers' }).click();
		await add.getByLabel('Title').fill('Steps');
		// marks written by hand give way to the style chosen
		await add.getByLabel('Items').fill('- boil water\n  salt it\n3. pasta in');
		await add.getByRole('button', { name: 'Save' }).click();

		const list = page.getByRole('article', { name: 'Steps' });
		await expect(list.locator('.item .num')).toHaveText(['1.', '1.', '2.']);
		await expect(list.locator('.item')).toHaveText([/boil water/, /salt it/, /pasta in/]);
		await expect(list.getByRole('checkbox')).toHaveCount(0);

		await page.getByRole('button', { name: 'More', exact: true }).click();
		const styles = page.getByRole('group', { name: 'List style' });
		await expect(styles.getByRole('menuitemradio', { name: 'Numbers' })).toHaveAttribute('aria-checked', 'true');
		await styles.getByRole('menuitemradio', { name: 'Bullets' }).click();
		await expect(list.locator('.item .bullet')).toHaveCount(3);
		await expect(list.locator('.item .num')).toHaveCount(0);

		await page.getByRole('button', { name: 'More', exact: true }).click();
		await styles.getByRole('menuitemradio', { name: 'Checks' }).click();
		await expect(list.getByRole('checkbox')).toHaveCount(3);
		await list.getByRole('checkbox', { name: 'pasta in' }).check();

		// Add keeps the style for the next list
		await page.evaluate(() => (document.activeElement as HTMLElement | null)?.blur());
		await page.keyboard.press('n');
		await add.getByRole('radio', { name: 'List' }).click();
		await expect(style.getByRole('radio', { name: 'Numbers' })).toHaveAttribute('aria-checked', 'true');
	});
});

test.describe('Notes as a list', () => {
	test('one note per row, kept after a reload; the grid again', async ({ page }) => {
		await start(page);
		await page.goto('/notes');
		const views = page.getByRole('group', { name: 'Show notes as' });
		await expect(views.getByRole('button', { name: 'Grid' })).toHaveAttribute('aria-pressed', 'true');
		await expect(page.locator('a.card[data-note]').first()).toBeVisible();
		await views.getByRole('button', { name: 'List' }).click();
		const rows = page.locator('a.row[data-note]');
		await expect(rows.first()).toBeVisible();
		await expect(page.locator('a.card[data-note]')).toHaveCount(0);
		// a note has no title over its text: its row leads with its first line, in bold, and is called by its name
		const thesis = page.locator('a.row[data-note][aria-label="Thesis ideas"]');
		await expect(thesis.locator('.title')).toHaveText('Federated learning on edge devices');
		await expect(thesis).toContainText('Privacy budget');
		// every row is across the page, one under the other
		const [a, b] = [(await rows.nth(0).boundingBox())!, (await rows.nth(1).boundingBox())!];
		expect(b.y).toBeGreaterThan(a.y + a.height - 1);
		expect(a.x).toBe(b.x);
		await page.reload();
		await expect(rows.first()).toBeVisible();
		// the archive follows the same choice
		await page.goto('/notes?archived=1');
		await expect(page.locator('a.card[data-note]')).toHaveCount(0);
		await page.goto('/notes');
		await thesis.click();
		await expect(page.getByRole('article', { name: 'Thesis ideas' })).toBeVisible();
		await page.keyboard.press('Escape');
		await views.getByRole('button', { name: 'Grid' }).click();
		await expect(page.locator('a.card[data-note]').first()).toBeVisible();
	});

	test('on a phone, ⋯ has Show as list', async ({ page }) => {
		await page.setViewportSize({ width: 390, height: 844 });
		await start(page);
		await page.goto('/notes');
		await page.getByRole('button', { name: /^More/ }).click();
		await page.getByRole('menuitem', { name: 'Show as list' }).click();
		await expect(page.locator('a.row[data-note]').first()).toBeVisible();
		await page.getByRole('button', { name: /^More/ }).click();
		await expect(page.getByRole('menuitem', { name: 'Show as grid' })).toBeVisible();
	});
});
