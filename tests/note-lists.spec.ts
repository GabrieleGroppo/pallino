import { expect, test } from '@playwright/test';
import { start, unlockNote } from './helpers';

/* A list in a note, from the button beside it in Live (0.23, ui/notes/ListPanel.svelte). */

test.describe('A list in a note', () => {
	test('its button opens it in a panel, where its items are ticked, moved and unticked, in one step of Undo', async ({ page }) => {
		await start(page);
		await page.goto('/notes');
		await page.locator('[data-note][aria-label="Thesis ideas"]').click();
		await unlockNote(page);
		const content = page.locator('.cm-content');
		// the to-dos ticked out of all of them, on the list's first line
		const button = page.getByRole('button', { name: 'List, 0 of 1 done' });
		await expect(button).toHaveText('0/1');
		const first = await content.locator('.cm-line').first().boundingBox();
		const box = await button.boundingBox();
		expect(Math.abs(box!.y + box!.height / 2 - (first!.y + first!.height / 2))).toBeLessThan(6);
		await button.click();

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
		await expect(page.getByRole('button', { name: 'List, 1 of 1 done' })).toHaveText('1/1');

		// Uncheck all, closed with Esc
		await page.getByRole('button', { name: 'List, 1 of 1 done' }).click();
		await panel.getByRole('button', { name: 'Uncheck all' }).click();
		await page.keyboard.press('Escape');
		await expect(panel).toHaveCount(0);
		await expect(page.getByRole('button', { name: 'List, 0 of 1 done' })).toBeVisible();

		// each panel one step of Undo
		await content.click();
		await page.keyboard.press('Control+z');
		await expect(page.getByRole('button', { name: 'List, 1 of 1 done' })).toBeVisible();
		await page.keyboard.press('Control+z');
		await expect(content.locator('.cm-line')).toHaveText([/Federated learning/, /Privacy budget/, /Ask Prof\. Rossi/]);
	});

	test('Checked to the bottom keeps its ticked there, wherever they are ticked, its line out of sight', async ({ page }) => {
		await start(page);
		await page.goto('/notes');
		await page.getByRole('button', { name: 'Notes menu' }).click();
		const chooser = page.waitForEvent('filechooser');
		await page.getByRole('menuitem', { name: 'Import' }).click();
		const file = '---\nTitle: Shop\nType: note\nTags: \nTasks: \n---\n\n# Shop\n- [ ] milk\n- [ ] bread\n- [ ] eggs\n';
		await (await chooser).setFiles({ name: 'Shop.pallino', mimeType: 'text/plain', buffer: Buffer.from(file) });
		await expect(page.getByText(/^Imported 1 note/)).toBeVisible();
		await page.locator('[data-note]').filter({ hasText: 'milk' }).click();
		await unlockNote(page);
		const content = page.locator('.cm-content');
		await page.getByRole('button', { name: 'List, 0 of 3 done' }).click();
		const panel = page.getByRole('dialog', { name: 'List' });
		const bottom = panel.getByRole('switch', { name: 'Checked to the bottom' });
		await bottom.click();
		await expect(bottom).toHaveAttribute('aria-checked', 'true');
		// ticked, it goes down by itself
		await panel.getByRole('checkbox', { name: 'milk' }).click();
		await expect(panel.getByRole('listitem')).toHaveText([/bread/, /eggs/, /milk/]);
		await panel.getByRole('button', { name: 'Done' }).click();
		await expect(panel).toHaveCount(0);
		// the line that keeps them there isn't seen; the button has its arrow
		await expect(content).not.toContainText('done-last');
		await expect(content.locator('.cm-line')).toHaveText(['Shop', /bread/, /eggs/, /milk/]);
		await expect(page.getByRole('button', { name: 'List, 1 of 3 done, checked to the bottom' })).toBeVisible();
		// ticked in the text, it goes down too
		await content.getByRole('checkbox', { name: 'bread' }).click();
		await expect(content.locator('.cm-line')).toHaveText(['Shop', /eggs/, /bread/, /milk/]);
		// taken off, the line goes
		await page.getByRole('button', { name: 'List, 2 of 3 done, checked to the bottom' }).click();
		await bottom.click();
		await panel.getByRole('button', { name: 'Done' }).click();
		await expect(page.getByRole('button', { name: 'List, 2 of 3 done' })).toBeVisible();
	});

	test('Pin and Archive are the first items of a note’s ⋯', async ({ page }) => {
		await start(page);
		await page.goto('/notes');
		await page.locator('[data-note][aria-label="Thesis ideas"]').click();
		const pane = page.getByRole('article', { name: 'Thesis ideas' });
		await expect(pane.getByRole('button', { name: /^(Pin|Unpin)$/ })).toHaveCount(0);
		await pane.getByRole('button', { name: 'More', exact: true }).click();
		const items = pane.getByRole('menu').getByRole('menuitem');
		await expect(items.nth(0)).toHaveText('Unpin');
		await expect(items.nth(1)).toHaveText('Archive');
		await items.nth(0).click();
		await pane.getByRole('button', { name: 'More', exact: true }).click();
		await expect(pane.getByRole('menuitem', { name: 'Pin', exact: true })).toBeVisible();
	});
});

test.describe('A list made before', () => {
	test('opens as a note and is saved as one: its title a heading its name follows, no list style', async ({ page }) => {
		await start(page);
		await page.goto('/notes');
		await page.getByRole('button', { name: 'Notes menu' }).click();
		const chooser = page.waitForEvent('filechooser');
		await page.getByRole('menuitem', { name: 'Import' }).click();
		const file = '---\nTitle: Groceries\nType: list\nTags: \nTasks: \n---\n\n- [ ] milk\n- [x] eggs\n';
		await (await chooser).setFiles({ name: 'Groceries.pallino', mimeType: 'text/plain', buffer: Buffer.from(file) });
		await expect(page.getByText(/^Imported 1 note/)).toBeVisible();
		// among the notes: Lists isn't a kind any more
		await page.getByRole('group', { name: 'Views' }).getByRole('button', { name: 'Notes' }).click();
		await page.locator('[data-note]').filter({ hasText: 'milk' }).click();
		const pane = page.locator('.pane');
		// written in Live, as a note, without a title over its text
		await expect(page.locator('.cm-content')).toBeVisible();
		await expect(pane.getByRole('textbox', { name: 'Title' })).toHaveCount(0);
		await expect(page.getByRole('button', { name: 'List, 1 of 2 done' })).toBeVisible();
		await pane.getByRole('button', { name: 'More', exact: true }).click();
		await expect(pane.getByRole('menuitemradio', { name: /^Live/ })).toHaveAttribute('aria-checked', 'true');
		await expect(pane.getByRole('group', { name: 'List style' })).toHaveCount(0);
		// its title a heading over its items, which its name follows
		await expect(page.locator('.cm-content .cm-line').first()).toHaveText('Groceries');
		await pane.getByRole('menuitem', { name: 'Rename' }).click();
		const name = page.getByRole('dialog', { name: 'Rename note' }).getByLabel('Name');
		await expect(name).toHaveValue('');
		await expect(name).toHaveAttribute('placeholder', 'Groceries');
	});
});
