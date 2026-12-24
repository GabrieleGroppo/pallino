import { expect, test, type Page } from '@playwright/test';
import { noteRow, start, unlockNote } from './helpers';

async function openList(page: Page, item: string) {
	await page.locator('.cm-line', { hasText: item }).click();
	await page.getByRole('button', { name: 'Lists', exact: true }).click();
	await page.getByRole('menuitemcheckbox', { name: 'Order the list' }).click();
}

test.describe('A list in a note', () => {
	test('its panel ticks, moves and unticks items, in one step of Undo', async ({ page }) => {
		await start(page);
		await page.goto('/notes');
		await noteRow(page, 'Thesis ideas').click();
		await unlockNote(page);
		const content = page.locator('.cm-content');
		await expect(content.locator('.cm-live-list-at')).toHaveCount(0);
		await openList(page, 'Privacy budget trade-offs');

		const panel = page.getByRole('dialog', { name: 'List' });
		await expect(panel.getByRole('listitem')).toHaveText([/Federated learning/, /Privacy budget/, /Ask Prof\. Rossi/]);
		await expect(panel.getByRole('button', { name: 'Uncheck all' })).toBeDisabled();
		await panel.getByRole('checkbox', { name: 'Ask Prof. Rossi about datasets' }).click();
		await expect(panel.getByText('1/1')).toBeVisible();
		// moved by its handle with the keyboard: up two steps
		await panel.getByRole('button', { name: 'Move Ask Prof. Rossi about datasets' }).focus();
		await page.keyboard.press('ArrowUp');
		await page.keyboard.press('ArrowUp');
		await expect(panel.getByRole('listitem')).toHaveText([/Ask Prof\. Rossi/, /Federated learning/, /Privacy budget/]);
		// dragged by its handle: Privacy budget over Federated learning
		const handle = panel.getByRole('button', { name: 'Move Privacy budget trade-offs' });
		const h = (await handle.boundingBox())!;
		await page.mouse.move(h.x + h.width / 2, h.y + h.height / 2);
		await page.mouse.down();
		await page.mouse.move(h.x + h.width / 2, h.y + h.height / 2 - 20, { steps: 4 });
		await page.mouse.move(h.x + h.width / 2, h.y + h.height / 2 - 44, { steps: 4 });
		await page.mouse.up();
		await expect(panel.getByRole('listitem')).toHaveText([/Ask Prof\. Rossi/, /Privacy budget/, /Federated learning/]);
		await panel.getByRole('button', { name: 'Done' }).click();
		await expect(panel).toHaveCount(0);

		await expect(content.locator('.cm-line')).toHaveText([/Ask Prof\. Rossi/, /Privacy budget/, /Federated learning/]);
		await expect(content.getByRole('checkbox', { name: 'Ask Prof. Rossi about datasets' })).toBeChecked();

		// Uncheck all, closed with Esc
		await openList(page, 'Privacy budget trade-offs');
		await panel.getByRole('button', { name: 'Uncheck all' }).click();
		await page.keyboard.press('Escape');
		await expect(panel).toHaveCount(0);
		await expect(content.getByRole('checkbox', { name: 'Ask Prof. Rossi about datasets' })).not.toBeChecked();

		// each panel one step of Undo
		await content.click();
		await page.keyboard.press('Control+z');
		await expect(content.getByRole('checkbox', { name: 'Ask Prof. Rossi about datasets' })).toBeChecked();
		await page.keyboard.press('Control+z');
		await expect(content.locator('.cm-line')).toHaveText([/Federated learning/, /Privacy budget/, /Ask Prof\. Rossi/]);
	});

	test('Checked to the bottom keeps its ticked there, wherever they are ticked, its line out of sight', async ({ page }) => {
		await start(page);
		await page.goto('/profile');
		const chooser = page.waitForEvent('filechooser');
		await page.getByRole('button', { name: 'Import notes…' }).click();
		const file = '---\nTitle: Shop\nType: note\nTags: \nTasks: \n---\n\n# Shop\n- [ ] milk\n- [ ] bread\n- [ ] eggs\n';
		await (await chooser).setFiles({ name: 'Shop.pallino', mimeType: 'text/plain', buffer: Buffer.from(file) });
		await expect(page.getByText(/^Imported 1 note/)).toBeVisible();
		await page.goto('/notes');
		await page.locator('[data-note]').filter({ hasText: 'milk' }).click();
		await unlockNote(page);
		const content = page.locator('.cm-content');
		await openList(page, 'milk');
		const panel = page.getByRole('dialog', { name: 'List' });
		const bottom = panel.getByRole('switch', { name: 'Checked to the bottom' });
		await bottom.click();
		await expect(bottom).toHaveAttribute('aria-checked', 'true');
		// ticked, it goes down by itself
		await panel.getByRole('checkbox', { name: 'milk' }).click();
		await expect(panel.getByRole('listitem')).toHaveText([/bread/, /eggs/, /milk/]);
		await panel.getByRole('button', { name: 'Done' }).click();
		await expect(panel).toHaveCount(0);
		// the marker stays out of sight
		await expect(content).not.toContainText('done-last');
		await expect(content.locator('.cm-line')).toHaveText(['Shop', /bread/, /eggs/, /milk/]);
		// ticked in the text, it goes down too
		await content.getByRole('checkbox', { name: 'bread' }).click();
		await expect(content.locator('.cm-line')).toHaveText(['Shop', /eggs/, /bread/, /milk/]);
		// taken off, the line goes
		await openList(page, 'eggs');
		await expect(bottom).toBeChecked();
		await bottom.click();
		await panel.getByRole('button', { name: 'Done' }).click();
		await openList(page, 'eggs');
		await expect(bottom).not.toBeChecked();
	});

	test('a note can be archived, and taken out of the archive, from its menu', async ({ page }) => {
		await start(page);
		await page.goto('/notes');
		const row = noteRow(page, 'Thesis ideas');
		await row.click();
		await page.getByRole('button', { name: 'More', exact: true }).click();
		await page.getByRole('menuitem', { name: 'Archive', exact: true }).click();
		// out of the way: back to the notes, without it
		await expect(page.getByText('Note archived')).toBeVisible();
		await expect(page).toHaveURL(/\/notes/);
		await expect(row).toHaveCount(0);
		await page.goto('/archive');
		await row.click();
		await expect(page.getByRole('button', { name: /Archived$/ })).toBeVisible();
		await page.getByRole('button', { name: 'More', exact: true }).click();
		await page.getByRole('menuitem', { name: 'Take out of the archive' }).click();
		await expect(page.getByText('Note back in Notes')).toBeVisible();
		await expect(page.getByRole('button', { name: /Archived$/ })).toHaveCount(0);
	});
});
