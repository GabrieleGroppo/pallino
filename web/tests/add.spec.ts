import { expect, test, type Page } from '@playwright/test';
import { openAdd, start } from './helpers';

/** The rows of the list with [title]. */
const row = (page: Page, title: string) => page.getByRole('listbox', { name: 'Tasks' }).getByRole('option').filter({ hasText: title });
const PHONE = { width: 390, height: 844 };

test('a task is one line, read as it is written, and Enter adds it', async ({ page }) => {
	await start(page);
	const add = await openAdd(page);
	const field = add.getByRole('textbox', { name: 'Task' });
	await field.pressSequentially('Finish the slides tomorrow at 15 !! #thesis ~1h');
	for (const said of ['Date: Tomorrow', 'Time: 3:00 PM', 'Priority: !! High', 'Project: #Thesis', 'Duration: 1 h', 'Reminder: none']) await expect(add.getByRole('button', { name: said, exact: true })).toBeVisible();
	await expect(add.getByRole('button', { name: 'Space: University' })).toBeVisible();
	await field.press('Enter');
	await expect(field).toHaveValue('');
	await expect(field).toBeFocused();
	await expect(row(page, 'Finish the slides')).toContainText('3:00 PM');
	// what was done is said over the window, and taken back from there
	await expect(add.getByText('Added · Tomorrow · #Thesis · University')).toBeVisible();
	await add.locator('.toasts').getByRole('button', { name: 'Undo' }).click();
	await expect(row(page, 'Finish the slides')).toHaveCount(0);
});

test('a button of the bar writes on the line, and Undo takes it back', async ({ page }) => {
	await start(page);
	const add = await openAdd(page);
	const field = add.getByRole('textbox', { name: 'Task' });
	await field.pressSequentially('Call Anna');
	await add.getByRole('button', { name: 'Date: none' }).click();
	await add.getByRole('group', { name: 'Date' }).getByRole('button', { name: 'Tomorrow' }).click();
	await expect(field).toHaveValue('Call Anna tomorrow');
	await expect(field).toBeFocused();
	await field.pressSequentially(' !!');
	await field.press('Control+z');
	await expect(field).toHaveValue('Call Anna tomorrow');
	await field.press('Control+z');
	await expect(field).toHaveValue('Call Anna');
	await field.press('Control+y');
	await expect(field).toHaveValue('Call Anna tomorrow');
	await add.getByRole('button', { name: 'Clear' }).click();
	await expect(field).toHaveValue('');
	await add.getByRole('button', { name: 'Undo clear' }).click();
	await expect(field).toHaveValue('Call Anna tomorrow');
});

test('what is being typed is offered: a project, a person, and "/" for the space', async ({ page }) => {
	await start(page);
	const add = await openAdd(page);
	const field = add.getByRole('textbox', { name: 'Task' });
	await field.pressSequentially('Read #the');
	await expect(add.getByRole('option', { name: '#Thesis' })).toBeVisible();
	await field.press('Tab');
	await expect(field).toHaveValue('Read #Thesis ');
	await field.pressSequentially('/rot');
	await field.press('Enter');
	await expect(field).toHaveValue('Read #Thesis ');
	await expect(add.getByRole('button', { name: 'Space: Rotaract' })).toBeVisible();
	// Esc sends the offers away, and Add stays; then it closes
	await field.pressSequentially('@lu');
	await expect(add.getByRole('option', { name: /@Luca/ })).toBeVisible();
	await field.press('Escape');
	await expect(add.getByRole('option')).toHaveCount(0);
	await expect(add).toBeVisible();
	await field.press('Escape');
	await expect(add).toBeHidden();
});

test('a list pasted is a task for each line, in its order', async ({ page }) => {
	await start(page, false);
	const add = await openAdd(page);
	const field = add.getByRole('textbox', { name: 'Task' });
	await field.evaluate((el: HTMLTextAreaElement) => {
		el.value = 'Milk\nBread tomorrow\n\nEggs !!';
		el.dispatchEvent(new InputEvent('input', { bubbles: true, inputType: 'insertFromPaste' }));
	});
	await expect(add.getByText('3 tasks added')).toBeVisible();
	await expect(field).toHaveValue('');
	for (const title of ['Milk', 'Bread', 'Eggs']) await expect(row(page, title)).toHaveCount(1);
});

test('"nn" makes a note of it, Backspace gives the letters back, and saving opens the note', async ({ page }) => {
	await start(page);
	const add = await openAdd(page);
	await add.getByRole('textbox', { name: 'Task' }).pressSequentially('Ideas for the trip nn ');
	const note = add.getByRole('textbox', { name: 'Note text' });
	await expect(note).toHaveText('Ideas for the trip');
	await expect(note).toBeFocused();
	await note.press('Backspace');
	const field = add.getByRole('textbox', { name: 'Task' });
	await expect(field).toHaveValue('Ideas for the trip nn');
	await field.fill('Ideas for the trip');
	await field.press('End');
	await field.pressSequentially(' nn ');
	await expect(note).toBeFocused();
	await note.press('Control+Enter');
	await expect(add).toBeHidden();
	await expect(page).toHaveURL(/\/note\//);
	await expect(page.locator('.cm-content')).toContainText('Ideas for the trip');
});

test('what is written stays until it is added: Esc, a reload, another width', async ({ page }) => {
	await start(page);
	const add = await openAdd(page);
	await add.getByRole('textbox', { name: 'Task' }).pressSequentially('Water the plants friday #home');
	await page.keyboard.press('Escape');
	await expect(add).toBeHidden();
	await page.reload();
	await expect(page.locator('.scroller[data-ready="true"]')).toBeVisible();
	await openAdd(page);
	await expect(add.getByRole('textbox', { name: 'Task' })).toHaveValue('Water the plants friday #home');
	// the same words on a phone's sheet, and the same task from them
	await page.keyboard.press('Escape');
	await page.setViewportSize(PHONE);
	await page.getByRole('button', { name: 'New task' }).click();
	const sheet = page.getByRole('dialog', { name: 'New task' });
	await expect(sheet.getByRole('textbox')).toHaveValue('Water the plants friday #home');
	await sheet.getByRole('button', { name: 'Add task' }).click();
	await expect(sheet.getByText('Added · Fri 6 Nov · #home')).toBeVisible();
});

test('a column of the board starts a task of its own', async ({ page }) => {
	await start(page);
	await page.getByRole('group', { name: 'View' }).getByRole('button', { name: 'Board' }).click();
	await page.getByRole('group', { name: 'Grouped by' }).getByRole('button', { name: 'Day' }).click();
	await page.getByRole('button', { name: 'New task: Tomorrow' }).click();
	const add = page.getByRole('dialog', { name: 'Add' });
	const field = add.getByRole('textbox', { name: 'Task' });
	await expect(field).toHaveValue('tomorrow ');
	await field.pressSequentially('Buy bread');
	await page.keyboard.press('Escape');
	// a draft of another day takes the column's
	await page.getByRole('button', { name: 'New task: Today' }).click();
	await expect(field).toHaveValue('Buy bread today ');
});

test('N in Notes opens Add on a note, in the project of the page', async ({ page }) => {
	await start(page);
	await page.goto('/notes?tag=thesis');
	await expect(page.getByRole('list', { name: 'Notes' })).toBeVisible();
	const add = await openAdd(page);
	await expect(add.getByRole('radio', { name: 'Note' })).toBeChecked();
	await expect(add.getByRole('button', { name: 'Project: #Thesis' })).toBeVisible();
	await add.getByRole('textbox', { name: 'Note text' }).pressSequentially('Questions for the committee');
	await add.getByRole('button', { name: 'Save note' }).click();
	await expect(page).toHaveURL(/\/note\//);
	// and it is in the list of the project
	await page.getByRole('button', { name: 'Back to the notes' }).click();
	await expect(page.getByRole('link', { name: /Questions for the committee/ })).toBeVisible();
});

test('on a phone the + is what adds: a task on its sheet, a note on its page', async ({ page }) => {
	await page.setViewportSize(PHONE);
	await start(page);
	await expect(page.getByRole('button', { name: /^(New|Add)/ })).toHaveCount(1);
	await page.getByRole('button', { name: 'New task' }).click();
	const sheet = page.getByRole('dialog', { name: 'New task' });
	await sheet.getByRole('textbox').pressSequentially('Buy stamps tomorrow');
	await sheet.getByRole('textbox').press('Enter');
	await expect(sheet.getByRole('textbox')).toHaveValue('');
	await sheet.getByRole('button', { name: 'Close' }).click();
	await expect(row(page, 'Buy stamps')).toHaveCount(1);
	await page.getByRole('navigation', { name: 'Main' }).getByRole('link', { name: 'Notes' }).click();
	await expect(page.getByRole('button', { name: /^(New|Add)/ })).toHaveCount(1);
	await page.getByRole('button', { name: 'New note' }).click();
	await expect(page).toHaveURL(/\/note\//);
	await expect(page.locator('.cm-content')).toBeFocused();
});
