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

		await block.getByRole('button', { name: 'Open task: Privacy budget trade-offs' }).click();
		await expect(page).toHaveURL(/\/tasks\?.*task=/);
		await expect(page.getByRole('dialog', { name: 'Privacy budget trade-offs' })).toBeVisible();
	});

	test('a task attached from the note comes only from its space and project, and is drawn written and read', async ({ page }) => {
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
		// tasks from another space, another project in the same space, or the space's Inbox are not offered
		await expect(dialog.getByRole('option', { name: /Call the dentist/ })).toHaveCount(0);
		await expect(dialog.getByRole('option', { name: /Submit Machine Learning assignment/ })).toHaveCount(0);
		await expect(dialog.getByRole('option', { name: /Prepare slides for the reading group/ })).toHaveCount(0);
		await dialog.getByRole('searchbox').fill('datasets');
		await dialog.getByRole('option', { name: /Ask Prof\. Rossi about datasets/ }).click();
		const block = page.locator('[data-task-block]', { hasText: 'Ask Prof. Rossi about datasets' });
		await expect(block).toBeVisible();

		// locked, the preview draws it too, and ticks it
		await lockNote(page);
		const shown = page.locator('[data-task-block]', { hasText: 'Ask Prof. Rossi about datasets' });
		await shown.getByRole('checkbox').click();
		await expect(shown.getByRole('checkbox')).toHaveAttribute('aria-checked', 'true');

		// an Inbox note (no project) only offers Inbox tasks of the same space
		await page.goto('/notes?view=all');
		await page.locator('[data-note][aria-label="Gift ideas for Marta"]').click();
		await unlockNote(page);
		await page.locator('.cm-content .cm-line').last().click();
		await page.getByRole('button', { name: 'More formatting' }).click();
		await page.getByRole('menuitemcheckbox', { name: /Attach task/ }).click();
		const inboxDialog = page.getByRole('dialog', { name: 'Attach task' });
		await expect(inboxDialog.getByRole('option', { name: /Call the dentist/ })).toBeVisible();
		await expect(inboxDialog.getByRole('option', { name: /Renew passport/ })).toHaveCount(0);
		await expect(inboxDialog.getByRole('option', { name: /Prepare slides for the reading group/ })).toHaveCount(0);
	});

	test('a new task, written on Add from the note, stays locked to the note\'s space and project', async ({ page }) => {
		await start(page);
		await page.goto('/notes');
		await page.locator('[data-note][aria-label="Thesis ideas"]').click();
		await unlockNote(page);
		await page.locator('.cm-content .cm-line').first().click();
		await page.getByRole('button', { name: 'More formatting' }).click();
		await page.getByRole('menuitemcheckbox', { name: /New task/ }).click();
		const add = page.getByRole('dialog', { name: 'Add' });
		await expect(add.getByRole('button', { name: 'Space: University' })).toBeDisabled();
		await expect(add.getByRole('button', { name: 'Project: Thesis' })).toBeDisabled();
		const field = add.getByRole('textbox', { name: 'Task' });
		await field.pressSequentially('/personal Read the survey on federated learning &exams tomorrow');
		await expect(add.getByRole('button', { name: 'Space: University' })).toBeVisible();
		await expect(add.getByRole('button', { name: 'Project: Thesis' })).toBeVisible();
		await field.press('Enter');
		await expect(add).toBeHidden();
		const block = page.locator('[data-task-block]', { hasText: 'Read the survey on federated learning' });
		await expect(block).toBeVisible();
		await expect(block).toContainText('Tomorrow');

		// clicking the task opens it in University / Thesis, never Personal or Exams
		await block.getByRole('button', { name: /Open task:.*Read the survey on federated learning/ }).click();
		const detail = page.getByRole('dialog', { name: 'Read the survey on federated learning' });
		await expect(detail).toContainText('University');
		await expect(detail).toContainText('Thesis');
	});
});
