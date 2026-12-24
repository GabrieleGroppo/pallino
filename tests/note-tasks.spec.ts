import { expect, test, type Page } from '@playwright/test';
import { lockNote, noteRow, noteText, setNote, start, TODAY } from './helpers';

/*
 * The tasks of a note (LinkedTasksSheet.kt): made of its lines, that stay, or written among the linked ones; and a
 * task's line, "[[ts:<id>|Title]]" (logic/notes/noteTaskRefs.ts), drawn as the task.
 */

async function open(page: Page, note = 'Thesis ideas') {
	await start(page);
	await page.goto(`/notes?today=${TODAY}`);
	await noteRow(page, note).click();
	await expect(page.locator('.cm-content')).toBeVisible();
}
const linked = (page: Page) => page.getByRole('dialog', { name: 'Linked tasks' });
const task = (page: Page, title: string) => page.locator('[data-task-block]', { hasText: title });

test.describe('The tasks of a note', () => {
	test('are made of its lines, that stay, and each once', async ({ page }) => {
		await open(page);
		const text = await noteText(page);
		await expect(page.getByRole('button', { name: 'Linked tasks: 2 open' })).toBeVisible();
		await page.locator('.cm-line', { hasText: 'Federated learning' }).click();
		const make = async () => {
			await page.getByRole('button', { name: 'More formatting' }).click();
			await page.getByRole('menuitemcheckbox', { name: /Make task/ }).click();
		};
		await make();
		await expect(page.getByText('Task made: “Federated learning on edge devices”')).toBeVisible();
		await expect(page.getByRole('button', { name: 'Linked tasks: 3 open' })).toBeVisible();
		await make();
		await expect(page.getByText('Already linked to this note')).toBeVisible();
		expect(await noteText(page)).toBe(text);
		// in the space and the project of the note
		await page.goto(`/tasks?today=${TODAY}`);
		await page.getByText('Federated learning on edge devices').first().click();
		await expect(page.getByLabel('Task', { exact: true }).or(page.getByRole('dialog'))).toContainText(/Thesis/i);
	});

	test('are written, ticked, opened over the note, and taken off it', async ({ page }) => {
		await open(page);
		const note = page.url();
		await page.getByRole('button', { name: /^Linked tasks/ }).click();
		await expect(linked(page).getByRole('textbox', { name: 'New task' })).toBeFocused();
		await page.keyboard.type('Read the survey tomorrow');
		await page.keyboard.press('Enter');
		await expect(linked(page).getByRole('textbox', { name: 'New task' })).toHaveValue('');
		const made = task(page, 'Read the survey');
		await expect(made).toContainText('Tomorrow');
		await made.getByRole('checkbox').click();
		await expect(made.getByRole('checkbox')).toHaveAttribute('aria-checked', 'true');
		await made.getByRole('checkbox').click();
		await expect(made.getByRole('checkbox')).toHaveAttribute('aria-checked', 'false');

		await made.getByRole('button', { name: 'Open task: Read the survey' }).click();
		await expect(linked(page)).toBeHidden();
		await expect(page.getByRole('dialog', { name: 'Task' })).toBeVisible();
		expect(page.url()).toBe(note);
		await page.keyboard.press('Escape');
		await expect(page.getByRole('dialog', { name: 'Task' })).toBeHidden();

		await page.getByRole('button', { name: 'Linked tasks: 3 open' }).click();
		await made.click({ button: 'right' });
		await page.getByRole('menuitem', { name: 'Take off the note' }).click();
		await expect(made).toHaveCount(0);
		await page.keyboard.press('Escape');
		await expect(linked(page)).toBeHidden();
		await expect(page.getByRole('button', { name: 'Linked tasks: 2 open' })).toBeVisible();
		await page.goto(`/tasks?today=${TODAY}`);
		await expect(page.getByText('Read the survey').first()).toBeVisible();
	});

	test('one in its text is drawn there: ticked, taken off, and a to-do again once deleted', async ({ page }) => {
		await open(page);
		const title = 'Ask Prof. Rossi about datasets';
		await page.getByRole('button', { name: /^Linked tasks/ }).click();
		const id = await task(page, title).getAttribute('data-task-block');
		await page.keyboard.press('Escape');
		await expect(linked(page)).toBeHidden();
		const text = `Before\n[[ts:${id}|${title}]]\nAfter\n\n#research¦`;
		await setNote(page, text);
		const block = page.locator('.cm-content [data-task-block]');
		await expect(block).toContainText(title);
		await block.getByRole('checkbox').click();
		await expect(block.getByRole('checkbox')).toHaveAttribute('aria-checked', 'true');
		await block.getByRole('checkbox').click();
		await expect(block.getByRole('checkbox')).toHaveAttribute('aria-checked', 'false');

		await block.click({ button: 'right' });
		await page.getByRole('menuitem', { name: 'Take off the note' }).click();
		await expect(block).toHaveCount(0);
		expect(await noteText(page)).toBe('Before\nAfter\n\n#research');
		await expect(page.getByRole('button', { name: 'Linked tasks: 1 open' })).toBeVisible();
		await page.getByRole('button', { name: 'Undo' }).last().click();
		await expect(block).toBeVisible();
		await expect(page.getByRole('button', { name: 'Linked tasks: 2 open' })).toBeVisible();
		// a click on its words opens it over the note
		await block.getByRole('button', { name: `Open task: ${title}` }).click();
		await expect(page.getByRole('dialog', { name: 'Task' })).toBeVisible();
		await page.keyboard.press('Escape');
		await expect(page.getByRole('dialog', { name: 'Task' })).toBeHidden();

		await block.click({ button: 'right' });
		await page.getByRole('menuitem', { name: 'Delete' }).click();
		await expect(block).toHaveCount(0);
		await expect.poll(() => noteText(page)).toBe(`Before\n- [ ] ${title}\nAfter\n\n#research`);
	});

	test('a template has none', async ({ page }) => {
		await start(page);
		await page.goto('/templates');
		await page.getByRole('button', { name: 'New template' }).click();
		await expect(page.locator('.cm-content')).toBeVisible();
		await expect(page.getByRole('button', { name: /^Linked tasks/ })).toHaveCount(0);
		await lockNote(page);
	});
});
