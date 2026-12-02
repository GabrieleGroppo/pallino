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

		await page.getByRole('button', { name: 'More' }).click();
		const styles = page.getByRole('group', { name: 'List style' });
		await expect(styles.getByRole('menuitemradio', { name: 'Numbers' })).toHaveAttribute('aria-checked', 'true');
		await styles.getByRole('menuitemradio', { name: 'Bullets' }).click();
		await expect(list.locator('.item .bullet')).toHaveCount(3);
		await expect(list.locator('.item .num')).toHaveCount(0);

		await page.getByRole('button', { name: 'More' }).click();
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
