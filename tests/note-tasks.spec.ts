import { expect, test } from '@playwright/test';
import { lockNote, start, unlockNote } from './helpers';

/* Tasks in a note (0.25, logic/notes/noteTaskRefs.ts): a task's line, "[[ts:<id>|Title]]", drawn as the task. */

test.describe('Tasks in a note', () => {
	test('a line made a task is drawn as it, ticked from the note, opened and taken off it', async ({ page }) => {
		await start(page);
		await page.goto('/notes');
		await page.locator('[data-note][aria-label="Thesis ideas"]').click();
		await unlockNote(page);
		const content = page.locator('.cm-content');
		await content.locator('.cm-line', { hasText: 'Privacy budget trade-offs' }).click();
		await page.getByRole('button', { name: 'More formatting' }).click();
		await page.getByRole('menuitemcheckbox', { name: /Make task/ }).click();
		await expect(page.getByText('Task made: “Privacy budget trade-offs”')).toBeVisible();

		const block = page.locator('[data-task-block]', { hasText: 'Privacy budget trade-offs' });
		await expect(block).toBeVisible();
		// ticked from the note, the task itself is done
		await block.getByRole('checkbox', { name: 'Mark as done: Privacy budget trade-offs' }).click();
		await expect(block.getByRole('checkbox')).toHaveAttribute('aria-checked', 'true');
		await block.getByRole('checkbox').click();
		await expect(block.getByRole('checkbox')).toHaveAttribute('aria-checked', 'false');

		// a right click has its menu: Take off the note, the task stays
		await block.click({ button: 'right' });
		const menu = page.getByRole('menu', { name: 'Task: Privacy budget trade-offs' });
		await expect(menu.getByRole('menuitem', { name: 'Open' })).toBeVisible();
		await menu.getByRole('menuitem', { name: 'Take off the note' }).click();
		await expect(block).toHaveCount(0);
		await expect(content).not.toContainText('Privacy budget trade-offs');

		await page.goto('/tasks');
		await expect(page.getByText('Privacy budget trade-offs').first()).toBeVisible();
	});

	test('a click on a task of the note goes to it; Delete task deletes it, with its block, and Undo brings both back', async ({ page }) => {
		await start(page);
		await page.goto('/notes');
		await page.locator('[data-note][aria-label="Thesis ideas"]').click();
		await unlockNote(page);
		const content = page.locator('.cm-content');
		await content.locator('.cm-line', { hasText: 'Privacy budget trade-offs' }).click();
		await page.getByRole('button', { name: 'More formatting' }).click();
		await page.getByRole('menuitemcheckbox', { name: /Make task/ }).click();
		const block = page.locator('[data-task-block]', { hasText: 'Privacy budget trade-offs' });
		await expect(block).toBeVisible();

		await block.click({ button: 'right' });
		await page.getByRole('menu', { name: 'Task: Privacy budget trade-offs' }).getByRole('menuitem', { name: 'Delete task' }).click();
		await expect(block).toHaveCount(0);
		await expect(page.getByText('Deleted “Privacy budget trade-offs”')).toBeVisible();
		await page.getByRole('button', { name: 'Undo' }).click();
		await expect(block).toBeVisible();
		await expect(block.getByRole('checkbox')).toBeEnabled();

		// no panel in between: the task itself
		await block.getByRole('button', { name: 'Open task: Privacy budget trade-offs' }).click();
		await expect(page).toHaveURL(/\/tasks\?.*task=/);
		await expect(page.getByRole('dialog', { name: 'Task' })).toHaveCount(0);
	});

	test('a task attached from the note is drawn there, written and read', async ({ page }) => {
		await start(page);
		await page.goto('/notes');
		await page.locator('[data-note][aria-label="Thesis ideas"]').click();
		await unlockNote(page);
		const content = page.locator('.cm-content');
		await content.locator('.cm-line').last().click();
		await page.keyboard.press('End');
		await page.getByRole('button', { name: 'More formatting' }).click();
		await page.getByRole('menuitemcheckbox', { name: /Attach task/ }).click();
		const dialog = page.getByRole('dialog', { name: 'Attach task' });
		await dialog.getByRole('searchbox').fill('dentist');
		await dialog.getByRole('option', { name: /Call the dentist/ }).click();
		const block = page.locator('[data-task-block]', { hasText: 'Call the dentist' });
		await expect(block).toBeVisible();

		// locked, the preview draws it too, and ticks it
		await lockNote(page);
		const shown = page.locator('[data-task-block]', { hasText: 'Call the dentist' });
		await shown.getByRole('checkbox').click();
		await expect(shown.getByRole('checkbox')).toHaveAttribute('aria-checked', 'true');
	});

	test('a new task, written on Add from the note, goes in it where the cursor was, in the note\'s project', async ({ page }) => {
		await start(page);
		await page.goto('/notes');
		await page.locator('[data-note][aria-label="Thesis ideas"]').click();
		await unlockNote(page);
		await page.locator('.cm-content .cm-line').first().click();
		await page.getByRole('button', { name: 'More formatting' }).click();
		await page.getByRole('menuitemcheckbox', { name: /New task/ }).click();
		const add = page.getByRole('dialog', { name: 'Add' });
		await expect(add.getByRole('button', { name: /Thesis/ }).first()).toBeVisible();
		const field = add.getByRole('textbox', { name: 'Task' });
		await field.fill('Read the survey on federated learning tomorrow');
		await field.press('Enter');
		await expect(add).toBeHidden();
		const block = page.locator('[data-task-block]', { hasText: 'Read the survey on federated learning' });
		await expect(block).toBeVisible();
		await expect(block).toContainText('Tomorrow');
	});
});
